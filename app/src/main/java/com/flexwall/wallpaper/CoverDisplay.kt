package com.flexwall.wallpaper

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.window.area.WindowAreaCapability
import androidx.window.area.WindowAreaController
import androidx.window.area.WindowAreaInfo
import androidx.window.area.WindowAreaPresentationSessionCallback
import androidx.window.area.WindowAreaSessionPresenter
import androidx.window.core.ExperimentalWindowApi
import com.flexwall.domain.ProfileSelector
import com.flexwall.domain.model.ProfileId
import com.flexwall.domain.repository.LibraryRepository
import com.flexwall.domain.repository.SettingsRepository
import com.flexwall.media.MediaPlayback
import com.flexwall.media.PlaybackOptions
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

enum class CoverAvailability { UNKNOWN, UNSUPPORTED, UNAVAILABLE, AVAILABLE, SHOWING, ENDED }

data class CoverDisplayStatus(
    val availability: CoverAvailability = CoverAvailability.UNKNOWN,
    /** Cuánto duró la última sesión que cerró el sistema, y por qué si lo dijo. */
    val lastSessionSeconds: Long? = null,
    val lastError: String? = null,
)

/** Estado compartido: la actividad lo escribe y la pantalla «Pantallas» lo muestra. */
@Singleton
class CoverDisplayMonitor @Inject constructor() {
    val status = MutableStateFlow(CoverDisplayStatus())
}

/**
 * Enciende la pantalla exterior con el fondo de Cover mientras el teléfono está abierto, con la API pública
 * de Jetpack WindowManager. Solo puede pedirlo la app visible y el sistema decide cuándo termina la sesión:
 * aquí no se cierra al salir de la app, para que dure todo lo que el fabricante permita.
 */
@OptIn(ExperimentalWindowApi::class, FlowPreview::class)
class CoverDisplayPresenter(
    private val activity: ComponentActivity,
    private val library: LibraryRepository,
    private val settings: SettingsRepository,
    private val monitor: CoverDisplayMonitor,
) : WindowAreaPresentationSessionCallback, DefaultLifecycleObserver {
    private val controller = WindowAreaController.getOrCreate()
    private var session: WindowAreaSessionPresenter? = null
    private var content: CoverWallpaperView? = null
    private var requested = false
    private var closing = false
    private var startedAt = 0L

    /** El sistema cerró la sesión: no se insiste hasta volver a la app o plegar y desplegar. */
    private var endedBySystem = false

    fun start() {
        activity.lifecycle.addObserver(this)
        activity.lifecycleScope.launch {
            settings.settings.map { it.keepCoverOn }.distinctUntilChanged().collect { if (!it) close() }
        }
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                endedBySystem = false
                val enabled = settings.settings.map { it.keepCoverOn }.distinctUntilChanged()
                // Al plegar, el sistema informa estados falsos durante unos milisegundos.
                val area = controller.windowAreaInfos.map(::rearArea).distinctUntilChanged().debounce(STABLE_MS)
                combine(enabled, area) { on, info -> on to info }.collect { (on, info) -> update(on, info) }
            }
        }
    }

    private fun rearArea(areas: List<WindowAreaInfo>): Pair<WindowAreaInfo?, WindowAreaCapability.Status?> {
        val info = areas.firstOrNull { it.type == WindowAreaInfo.Type.TYPE_REAR_FACING }
        return info to info?.getCapability(OPERATION)?.status
    }

    private fun update(on: Boolean, area: Pair<WindowAreaInfo?, WindowAreaCapability.Status?>) {
        val (info, status) = area
        val available = status == WindowAreaCapability.Status.WINDOW_AREA_STATUS_AVAILABLE
        if (session == null) {
            report(
                when (status) {
                    WindowAreaCapability.Status.WINDOW_AREA_STATUS_AVAILABLE ->
                        if (on && endedBySystem) CoverAvailability.ENDED else CoverAvailability.AVAILABLE
                    WindowAreaCapability.Status.WINDOW_AREA_STATUS_UNAVAILABLE,
                    WindowAreaCapability.Status.WINDOW_AREA_STATUS_ACTIVE -> CoverAvailability.UNAVAILABLE
                    WindowAreaCapability.Status.WINDOW_AREA_STATUS_UNSUPPORTED, null -> CoverAvailability.UNSUPPORTED
                    else -> CoverAvailability.UNKNOWN
                },
            )
        }
        if (status == WindowAreaCapability.Status.WINDOW_AREA_STATUS_UNAVAILABLE) endedBySystem = false
        if (!on || !available || info == null || requested || endedBySystem) return
        requested = true
        closing = false
        try {
            controller.presentContentOnWindowArea(info.token, activity, activity.mainExecutor, this)
        } catch (e: RuntimeException) {
            onSessionEnded(e)
        }
    }

    override fun onSessionStarted(session: WindowAreaSessionPresenter) {
        this.session = session
        // Se desactivó o se destruyó la actividad mientras el sistema encendía la pantalla.
        if (closing || activity.isDestroyed) return session.close()
        startedAt = SystemClock.elapsedRealtime()
        content = CoverWallpaperView(session.context, library, settings).also(session::setContentView)
        report(CoverAvailability.SHOWING)
    }

    override fun onContainerVisibilityChanged(isVisible: Boolean) {
        content?.setPlaying(isVisible)
    }

    override fun onSessionEnded(t: Throwable?) {
        if (t != null) Log.w(TAG, "La pantalla exterior se cerró", t)
        val seconds = if (session != null && startedAt > 0) (SystemClock.elapsedRealtime() - startedAt) / 1000 else null
        val byUs = closing
        content?.release()
        content = null
        session = null
        requested = false
        closing = false
        startedAt = 0
        endedBySystem = !byUs
        monitor.status.value =
            if (byUs) CoverDisplayStatus(CoverAvailability.AVAILABLE)
            else CoverDisplayStatus(CoverAvailability.ENDED, seconds, t?.message)
    }

    private fun report(availability: CoverAvailability) {
        monitor.status.value = monitor.status.value.copy(availability = availability)
    }

    private fun close() {
        if (!requested) return
        closing = true
        session?.close()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        close()
        content?.release()
        content = null
    }

    private companion object {
        const val TAG = "FlexwallCover"
        const val STABLE_MS = 300L
        val OPERATION = WindowAreaCapability.Operation.OPERATION_PRESENT_ON_AREA
    }
}

/** El fondo del perfil Cover a pantalla completa, con el mismo motor que el fondo del sistema. */
private class CoverWallpaperView(context: Context, library: LibraryRepository, settings: SettingsRepository) : SurfaceView(context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val playback = MediaPlayback(context.applicationContext ?: context) { if (it != null) Log.w("FlexwallCover", it) }
    private var released = false

    init {
        keepScreenOn = true
        holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) = Unit
            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                if (!released) playback.attachSurface(holder.surface, width, height)
            }
            override fun surfaceDestroyed(holder: SurfaceHolder) { if (!released) playback.detachSurface() }
        })
        scope.launch {
            combine(library.profiles, library.wallpapers) { profiles, items ->
                ProfileSelector.effectiveProfile(ProfileId.COVER, profiles)
                    ?.let { p -> items.firstOrNull { it.id == p.wallpaperId }?.let { p to it } }
            }.distinctUntilChanged().collect { selection ->
                if (selection == null) return@collect playback.unload()
                val (profile, wallpaper) = selection
                playback.setFraming(profile.framing)
                // Siempre sin sonido: el del fondo principal ya puede estar sonando.
                playback.load(
                    Uri.parse(wallpaper.mediaUri), wallpaper.mediaType,
                    PlaybackOptions(true, profile.loop, profile.quality.maxImageSide),
                )
            }
        }
        scope.launch { settings.settings.collect { playback.setMaxFps(it.maxFps) } }
    }

    fun setPlaying(value: Boolean) { if (!released) playback.setPlaying(value) }

    fun release() {
        if (released) return
        released = true
        scope.cancel()
        playback.release()
    }
}
