package com.flexwall.wallpaper

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.PowerManager
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.SurfaceHolder
import com.flexwall.domain.ProfileSelector
import com.flexwall.domain.model.ProfileId
import com.flexwall.domain.model.ScreenProfile
import com.flexwall.domain.model.ScreenSize
import com.flexwall.domain.model.Wallpaper
import com.flexwall.domain.repository.LibraryRepository
import com.flexwall.domain.repository.SettingsRepository
import com.flexwall.media.MediaPlayback
import com.flexwall.media.PlaybackOptions
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/**
 * Fondo animado de FLEXWALL. Android puede crear varios motores (selector, inicio, bloqueo u otra pantalla);
 * cada uno decide su perfil según el tamaño de su propia superficie y lo recalcula al plegar o desplegar.
 */
@AndroidEntryPoint
class FlexwallWallpaperService : WallpaperService() {
    @Inject lateinit var library: LibraryRepository
    @Inject lateinit var settings: SettingsRepository

    override fun onCreateEngine(): Engine = FlexwallEngine()

    private inner class FlexwallEngine : Engine() {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val role = MutableStateFlow<ProfileId?>(null)
        private lateinit var playback: MediaPlayback
        private var suspendJob: Job? = null
        private var pauseOnPowerSave = true
        private val power by lazy { getSystemService(PowerManager::class.java) }

        private val powerReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = updatePlaying()
        }

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            setTouchEventsEnabled(false)
            playback = MediaPlayback(this@FlexwallWallpaperService) { if (it != null) Log.w(TAG, it) }
            registerReceiver(powerReceiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
            scope.launch {
                combine(role.filterNotNull(), library.profiles, library.wallpapers) { role, profiles, items ->
                    val profile = ProfileSelector.effectiveProfile(role, profiles)
                    profile?.let { p -> items.firstOrNull { it.id == p.wallpaperId }?.let { p to it } }
                }.distinctUntilChanged().collect(::show)
            }
            scope.launch {
                settings.settings.collect {
                    playback.setMaxFps(it.maxFps)
                    pauseOnPowerSave = it.pauseOnPowerSave
                    updatePlaying()
                }
            }
        }

        private fun show(selection: Pair<ScreenProfile, Wallpaper>?) {
            if (selection == null) return playback.unload()
            val (profile, wallpaper) = selection
            playback.setFraming(profile.framing)
            playback.load(
                Uri.parse(wallpaper.mediaUri), wallpaper.mediaType,
                PlaybackOptions(profile.muted, profile.loop, profile.quality.maxImageSide),
            )
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            playback.attachSurface(holder.surface, width, height)
            val current = ProfileSelector.roleFor(width, height)
            role.value = current
            scope.launch { settings.recordScreen(current, ScreenSize(width, height)) }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            playback.detachSurface()
            super.onSurfaceDestroyed(holder)
        }

        override fun onVisibilityChanged(visible: Boolean) = updatePlaying()

        private fun updatePlaying() {
            suspendJob?.cancel()
            playback.setPlaying(isVisible && !(pauseOnPowerSave && power.isPowerSaveMode))
            if (!isVisible) {
                // Una ausencia breve no reinicia el video; una larga libera el decodificador.
                suspendJob = scope.launch {
                    delay(DECODER_RELEASE_DELAY_MS)
                    playback.suspendDecoder()
                }
            }
        }

        override fun onDestroy() {
            unregisterReceiver(powerReceiver)
            scope.cancel()
            playback.release()
            super.onDestroy()
        }
    }

    private companion object {
        const val TAG = "FlexwallWallpaper"
        const val DECODER_RELEASE_DELAY_MS = 10_000L
    }
}
