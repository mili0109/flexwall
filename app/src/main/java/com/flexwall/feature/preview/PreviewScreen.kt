package com.flexwall.feature.preview

import android.net.Uri
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.flexwall.R
import com.flexwall.core.designsystem.ChipRow
import com.flexwall.core.designsystem.Loading
import com.flexwall.core.designsystem.MessageState
import com.flexwall.domain.FramingCalculator
import com.flexwall.domain.model.Framing
import com.flexwall.domain.model.ProfileId
import com.flexwall.domain.model.ScaleMode
import com.flexwall.domain.model.ScreenProfile
import com.flexwall.domain.model.ScreenSize
import com.flexwall.domain.model.Wallpaper
import com.flexwall.domain.repository.LibraryRepository
import com.flexwall.domain.repository.SettingsRepository
import com.flexwall.feature.fold.screenFor
import com.flexwall.media.MediaPlayback
import com.flexwall.media.PlaybackOptions
import com.flexwall.wallpaper.WallpaperController
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PreviewState(
    val loading: Boolean = true,
    val wallpaper: Wallpaper? = null,
    val profile: ScreenProfile = ScreenProfile(ProfileId.COVER),
    val cover: ScreenSize? = null,
    val main: ScreenSize? = null,
)

@HiltViewModel
class PreviewViewModel @Inject constructor(
    private val library: LibraryRepository, settings: SettingsRepository,
    private val controller: WallpaperController, saved: SavedStateHandle,
) : ViewModel() {
    private val id: String = checkNotNull(saved["id"])
    private val initialProfile = saved.get<String>("profile")?.let { name -> ProfileId.entries.firstOrNull { it.name == name } }

    /** Borradores por perfil: cambiar de pantalla en la vista previa no pierde el ajuste de la otra. */
    private val drafts = MutableStateFlow<Map<ProfileId, ScreenProfile>>(emptyMap())
    private val selected = MutableStateFlow(initialProfile ?: ProfileId.COVER)

    val state = combine(library.observe(id), drafts, selected, settings.settings) { wallpaper, drafts, selected, s ->
        PreviewState(drafts.isEmpty(), wallpaper, drafts[selected] ?: ScreenProfile(selected), s.observedCover, s.observedMain)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PreviewState())

    init {
        viewModelScope.launch {
            // Si el fondo ya estaba en el perfil se retoma su encuadre; si es nuevo, se empieza centrado.
            drafts.value = library.profiles.first().mapValues { (_, p) ->
                if (p.wallpaperId == id) p else p.copy(wallpaperId = id, framing = Framing())
            }
            library.recordViewed(id)
        }
    }

    fun selectProfile(profile: ProfileId) { selected.value = profile }
    fun edit(change: (ScreenProfile) -> ScreenProfile) =
        drafts.update { it + (selected.value to change(it[selected.value] ?: ScreenProfile(selected.value, id))) }

    fun toggleFavorite(item: Wallpaper) = viewModelScope.launch { library.setFavorite(item.id, !item.favorite) }
    fun capabilities() = controller.capabilities()
    fun openPicker(context: android.content.Context) = controller.openSystemPicker(context)
    fun save(onSaved: () -> Unit) = viewModelScope.launch {
        library.saveProfile(drafts.value[selected.value] ?: return@launch)
        onSaved()
    }
}

private enum class ApplyDialog { CONFIRM, UPDATED, UNSUPPORTED }

@Composable
fun PreviewScreen(onBack: () -> Unit, viewModel: PreviewViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val wallpaper = state.wallpaper
    if (state.loading) return Loading()
    if (wallpaper == null) return MessageState("Fondo no disponible", "Se eliminó de la biblioteca.", action = "Volver", onAction = onBack)

    val context = LocalContext.current
    var playing by rememberSaveable { mutableStateOf(true) }
    // El sonido de la vista previa es independiente del ajuste guardado y siempre empieza apagado.
    var sound by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf<ApplyDialog?>(null) }
    val screen = screenFor(state.profile.id, state.cover, state.main)
    var landscape by rememberSaveable { mutableStateOf(false) }
    val aspect = if (landscape) 1 / screen.size.aspect else screen.size.aspect

    val stage: @Composable (Modifier) -> Unit = { modifier ->
        BoxWithConstraints(modifier.background(Color(0xFF15131C)).padding(12.dp), contentAlignment = Alignment.Center) {
            val width = minOf(maxWidth, maxHeight * aspect)
            RenderSurface(
                wallpaper, state.profile, playing, !sound,
                onFraming = { framing -> viewModel.edit { it.copy(framing = framing) } }, onError = { error = it },
                modifier = Modifier.size(width, width / aspect),
            )
            error?.let {
                Text(it, Modifier.background(Color.Black.copy(alpha = .8f)).padding(16.dp), color = Color.White)
            }
        }
    }
    val controls: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Pantalla", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                TextButton({ landscape = !landscape }) { Text(if (landscape) "Ver en vertical" else "Ver en horizontal") }
            }
            ChipRow(ProfileId.entries, state.profile.id, { it.label }, { it?.let(viewModel::selectProfile) })
            Text(screen.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Escala", style = MaterialTheme.typography.titleSmall)
            val framing = state.profile.framing
            ChipRow(ScaleMode.entries, framing.scaleMode, { it.label }, {
                it?.let { mode -> viewModel.edit { p -> p.copy(framing = p.framing.copy(scaleMode = mode)) } }
            })
            Text(
                when (framing.scaleMode) {
                    ScaleMode.FIT -> "Muestra todo el contenido; pueden quedar bandas negras."
                    ScaleMode.FILL -> "Ocupa toda la pantalla y recorta lo que sobra. Arrastra para mover."
                    ScaleMode.STRETCH -> "Ocupa toda la pantalla, pero puede deformar la imagen."
                    ScaleMode.CUSTOM -> "Arrastra para mover y pellizca para ampliar."
                },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            fun frame(change: (Framing) -> Framing) = viewModel.edit { it.copy(framing = change(it.framing)) }
            if (framing.scaleMode == ScaleMode.CUSTOM) {
                LabeledSlider("Zoom", framing.zoom, FramingCalculator.MIN_ZOOM..FramingCalculator.MAX_ZOOM) { v -> frame { it.copy(zoom = v) } }
            }
            if (framing.scaleMode != ScaleMode.STRETCH) {
                LabeledSlider("Posición horizontal", framing.positionX, 0f..1f) { v -> frame { it.copy(positionX = v) } }
                LabeledSlider("Posición vertical", framing.positionY, 0f..1f) { v -> frame { it.copy(positionY = v) } }
                TextButton({ frame { Framing(scaleMode = it.scaleMode) } }) { Text("Centrar") }
            }
            }
            // Fuera del desplazamiento: la acción principal siempre queda a la vista.
            Button({
                val caps = viewModel.capabilities()
                dialog = if (!caps.supported) ApplyDialog.UNSUPPORTED else ApplyDialog.CONFIRM
            }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), enabled = error == null) { Text("Aplicar en ${state.profile.id.label}") }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") }
            Text(wallpaper.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            if (wallpaper.mediaType != com.flexwall.domain.model.MediaType.IMAGE) {
                IconButton({ playing = !playing }) {
                    if (playing) Icon(painterResource(R.drawable.ic_pause), "Pausar") else Icon(Icons.Default.PlayArrow, "Reproducir")
                }
            }
            if (wallpaper.mediaType == com.flexwall.domain.model.MediaType.VIDEO) {
                IconButton({ sound = !sound }) {
                    Icon(painterResource(if (sound) R.drawable.ic_volume_on else R.drawable.ic_volume_off), if (sound) "Silenciar" else "Activar sonido")
                }
            }
            IconButton({ viewModel.toggleFavorite(wallpaper) }) {
                if (wallpaper.favorite) Icon(Icons.Default.Favorite, "Quitar de favoritos", tint = MaterialTheme.colorScheme.tertiary)
                else Icon(Icons.Default.FavoriteBorder, "Añadir a favoritos")
            }
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            val compactHeight = maxHeight * .42f
            if (maxWidth >= 600.dp) Row {
                stage(Modifier.weight(1f).fillMaxHeight())
                controls(Modifier.width(320.dp).fillMaxHeight())
            } else Column {
                stage(Modifier.weight(1f).fillMaxWidth())
                controls(Modifier.heightIn(max = compactHeight).fillMaxWidth())
            }
        }
    }

    val profileName = state.profile.id.label
    when (dialog) {
        ApplyDialog.CONFIRM -> {
            val active = remember { viewModel.capabilities().activeOnHome }
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text(if (active) "¿Actualizar el perfil $profileName?" else "¿Aplicar con el selector del sistema?") },
                text = {
                    Text(
                        if (active) "FLEXWALL ya es tu fondo animado: el cambio se verá en cuanto uses esa pantalla."
                        else "Se guardará en el perfil $profileName y se abrirá el selector de Android. Allí tienes que tocar «Establecer fondo» para terminar.",
                    )
                },
                confirmButton = {
                    TextButton({
                        dialog = null
                        viewModel.save {
                            dialog = if (active) ApplyDialog.UPDATED
                            else if (viewModel.openPicker(context)) null else ApplyDialog.UNSUPPORTED
                        }
                    }) { Text(if (active) "Actualizar" else "Continuar") }
                },
                dismissButton = { TextButton({ dialog = null }) { Text("Cancelar") } },
            )
        }
        ApplyDialog.UPDATED -> AlertDialog(
            onDismissRequest = { dialog = null }, title = { Text("Perfil $profileName guardado") },
            text = { Text("Vuelve a la pantalla de inicio para comprobarlo.") },
            confirmButton = { TextButton({ dialog = null }) { Text("Entendido") } },
        )
        ApplyDialog.UNSUPPORTED -> AlertDialog(
            onDismissRequest = { dialog = null }, title = { Text("Este dispositivo no lo permite") },
            text = { Text("El sistema no admite fondos animados o tiene bloqueado cambiarlos. El fondo sigue en tu biblioteca.") },
            confirmButton = { TextButton({ dialog = null }) { Text("Entendido") } },
        )
        null -> Unit
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) = Column {
    Text(label, style = MaterialTheme.typography.labelMedium)
    Slider(value, onChange, Modifier.semantics { contentDescription = label }, valueRange = range)
}

/** Vista previa real: usa el mismo motor que el fondo del sistema. */
@Composable
private fun RenderSurface(
    wallpaper: Wallpaper, profile: ScreenProfile, playing: Boolean, muted: Boolean,
    onFraming: (Framing) -> Unit, onError: (String?) -> Unit, modifier: Modifier,
) {
    val context = LocalContext.current
    val currentOnError by rememberUpdatedState(onError)
    val currentOnFraming by rememberUpdatedState(onFraming)
    val framing by rememberUpdatedState(profile.framing)
    val playback = remember { MediaPlayback(context.applicationContext) { currentOnError(it) } }
    DisposableEffect(playback) { onDispose { playback.release() } }
    LaunchedEffect(wallpaper.mediaUri, profile.loop, profile.quality, muted) {
        playback.load(Uri.parse(wallpaper.mediaUri), wallpaper.mediaType, PlaybackOptions(muted, profile.loop, profile.quality.maxImageSide))
    }
    LaunchedEffect(profile.framing) { playback.setFraming(profile.framing) }
    LifecycleStartEffect(playing) {
        playback.setPlaying(playing)
        onStopOrDispose { playback.setPlaying(false) }
    }
    AndroidView(
        factory = {
            SurfaceView(it).apply {
                holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) = Unit
                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                        playback.attachSurface(holder.surface, width, height)
                    }
                    override fun surfaceDestroyed(holder: SurfaceHolder) = playback.detachSurface()
                })
            }
        },
        modifier = modifier
            .semantics { contentDescription = "Vista previa de ${wallpaper.title}" }
            .pointerInput(wallpaper.id) {
                detectTransformGestures { _, pan, zoom, _ ->
                    currentOnFraming(
                        FramingCalculator.drag(
                            framing, pan.x, pan.y, zoom, wallpaper.width.toFloat(), wallpaper.height.toFloat(),
                            size.width.toFloat(), size.height.toFloat(),
                        ),
                    )
                }
            },
    )
}
