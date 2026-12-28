package com.flexwall.feature.fold

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import coil3.compose.AsyncImage
import com.flexwall.core.designsystem.ChipRow
import com.flexwall.core.designsystem.MessageState
import com.flexwall.core.designsystem.ScreenTitle
import com.flexwall.core.designsystem.SectionTitle
import com.flexwall.core.designsystem.WallpaperCard
import com.flexwall.domain.model.ProfileId
import com.flexwall.domain.model.QualityMode
import com.flexwall.domain.model.ScreenProfile
import com.flexwall.domain.model.ScreenSize
import com.flexwall.domain.model.Wallpaper
import com.flexwall.domain.repository.LibraryRepository
import com.flexwall.domain.repository.SettingsRepository
import com.flexwall.wallpaper.CoverAvailability
import com.flexwall.wallpaper.CoverDisplayMonitor
import com.flexwall.wallpaper.CoverDisplayStatus
import com.flexwall.wallpaper.WallpaperController
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PreviewScreenSpec(val size: ScreenSize, val description: String)

/** Usa el tamaño real si esa pantalla ya se vio; si no, una proporción orientativa y lo dice. */
fun screenFor(profile: ProfileId, cover: ScreenSize?, main: ScreenSize?): PreviewScreenSpec {
    val (observed, fallback, name) = when (profile) {
        ProfileId.COVER -> Triple(cover, ScreenSize(9, 21), "Pantalla exterior, o la única en un teléfono normal")
        ProfileId.MAIN -> Triple(main, ScreenSize(9, 10), "Pantalla interior desplegada")
    }
    return if (observed != null) PreviewScreenSpec(observed, "$name · ${observed.width} × ${observed.height}")
    else PreviewScreenSpec(fallback, "$name · proporción aproximada hasta que la uses con FLEXWALL")
}

data class ScreensState(
    val profiles: Map<ProfileId, ScreenProfile> = emptyMap(), val library: List<Wallpaper> = emptyList(),
    val cover: ScreenSize? = null, val main: ScreenSize? = null,
    val keepCoverOn: Boolean = false,
)

@HiltViewModel
class ScreensViewModel @Inject constructor(
    private val library: LibraryRepository, private val settings: SettingsRepository,
    private val controller: WallpaperController, coverMonitor: CoverDisplayMonitor,
) : ViewModel() {
    val state = combine(library.profiles, library.wallpapers, settings.settings) { p, w, s ->
        ScreensState(p, w, s.observedCover, s.observedMain, s.keepCoverOn)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ScreensState())

    val coverStatus = coverMonitor.status.asStateFlow()

    fun setKeepCoverOn(on: Boolean) = viewModelScope.launch { settings.update { it.copy(keepCoverOn = on) } }
    fun capabilities() = controller.capabilities()
    fun openPicker(context: android.content.Context) = controller.openSystemPicker(context)
    fun save(profile: ScreenProfile) = viewModelScope.launch { library.saveProfile(profile) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreensScreen(onEdit: (String, ProfileId) -> Unit, viewModel: ScreensViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val coverStatus by viewModel.coverStatus.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var capabilities by remember { mutableStateOf(viewModel.capabilities()) }
    var choosing by remember { mutableStateOf<ProfileId?>(null) }
    var pickerFailed by remember { mutableStateOf(false) }
    // Al volver del selector del sistema se consulta de nuevo el estado real.
    LifecycleResumeEffect(Unit) { capabilities = viewModel.capabilities(); onPauseOrDispose { } }
    val fold by produceState<FoldingFeature?>(null, context) {
        val activity = context as? Activity ?: return@produceState
        WindowInfoTracker.getOrCreate(context).windowLayoutInfo(activity).collect { info ->
            value = info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()
        }
    }

    LazyVerticalGrid(
        GridCells.Adaptive(300.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { ScreenTitle("Mis pantallas") }
        items(ProfileId.entries) { id ->
            val profile = state.profiles[id] ?: ScreenProfile(id)
            val wallpaper = state.library.firstOrNull { it.id == profile.wallpaperId }
            ProfileCard(
                profile, wallpaper, screenFor(id, state.cover, state.main),
                onChoose = { choosing = id }, onEdit = { wallpaper?.let { onEdit(it.id, id) } }, onSave = { viewModel.save(it) },
            )
        }
        if (capabilities.hasHinge || coverStatus.availability in setOf(CoverAvailability.AVAILABLE, CoverAvailability.SHOWING, CoverAvailability.ENDED)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                CoverWhileOpenCard(state.keepCoverOn, coverStatus, viewModel::setKeepCoverOn)
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("Estado")
                    Text(
                        when {
                            !capabilities.supported -> "Este dispositivo no permite fondos animados de terceros."
                            capabilities.activeOnHome -> "Activo: Android confirma que FLEXWALL es el fondo de inicio de la pantalla actual."
                            else -> "Inactivo: los perfiles están guardados, pero falta establecer FLEXWALL en el selector del sistema."
                        },
                    )
                    val hint = when {
                        fold != null -> "Se detecta el pliegue: estás en la pantalla interior."
                        capabilities.hasHinge -> "Dispositivo plegable: ahora estás en la pantalla exterior."
                        else -> "No se detecta bisagra: se usará el perfil según la forma de la pantalla (Cover en teléfonos, Main en tabletas)."
                    }
                    Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (capabilities.hasHinge) {
                        Text(
                            "FLEXWALL cambia de perfil cuando el sistema cambia de pantalla. En algunos Galaxy, One UI guarda un fondo " +
                                "por pantalla: si en una no aparece FLEXWALL, ábrela y establece el fondo también desde ahí. " +
                                "Este comportamiento aún no se ha verificado en Fold 6 ni Fold 7.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (capabilities.supported) {
                        OutlinedButton({ pickerFailed = !viewModel.openPicker(context) }) { Text("Abrir selector del sistema") }
                    }
                    if (pickerFailed) Text("No se encontró el selector de fondos animados en este dispositivo.", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    choosing?.let { id ->
        ModalBottomSheet({ choosing = null }) {
            Text("Fondo para ${id.label}", Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
            if (state.library.isEmpty()) MessageState("Biblioteca vacía", "Importa o descarga un fondo primero.")
            LazyVerticalGrid(
                GridCells.Adaptive(110.dp), contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.library, { it.id }) {
                    WallpaperCard(it.title, it.thumbnailUri, it.mediaType, { choosing = null; onEdit(it.id, id) })
                }
            }
        }
    }
}

@Composable
private fun CoverWhileOpenCard(on: Boolean, status: CoverDisplayStatus, onChange: (Boolean) -> Unit) = Card(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Las dos pantallas a la vez")
        Toggle("Encender la exterior con el teléfono abierto", on, onChange)
        Text(
            when (status.availability) {
                CoverAvailability.SHOWING -> "Encendida: la pantalla exterior muestra el fondo de Cover."
                CoverAvailability.AVAILABLE -> if (on) "Encendiendo…" else "Disponible en este teléfono."
                CoverAvailability.ENDED -> "El sistema la ha apagado. Vuelve a entrar en FLEXWALL, o pliega y abre el teléfono, para reintentarlo."
                CoverAvailability.UNAVAILABLE -> "Ahora no está disponible. Abre el teléfono del todo y desactiva el ahorro de batería."
                CoverAvailability.UNSUPPORTED -> "Este teléfono no permite a las apps usar la pantalla exterior mientras está abierto."
                CoverAvailability.UNKNOWN -> "Comprobando si el teléfono lo permite…"
            },
        )
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        if (status.lastSessionSeconds != null || status.lastError != null) {
            val time = status.lastSessionSeconds?.let { "La última vez, el sistema la apagó tras $it s." } ?: "La última vez, el sistema no la encendió."
            Text(listOfNotNull(time, status.lastError).joinToString(" "), style = MaterialTheme.typography.bodySmall, color = muted)
        }
        Text(
            "Se enciende con FLEXWALL en pantalla. Android puede apagarla al salir de la app, al bloquear o si el teléfono se calienta. Gasta más batería.",
            style = MaterialTheme.typography.bodySmall, color = muted,
        )
    }
}

@Composable
private fun ProfileCard(
    profile: ScreenProfile, wallpaper: Wallpaper?, screen: PreviewScreenSpec,
    onChoose: () -> Unit, onEdit: () -> Unit, onSave: (ScreenProfile) -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(profile.id.label)
            Text(screen.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.aspectRatio(screen.size.aspect, matchHeightConstraintsFirst = true).clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow),
                    contentAlignment = Alignment.Center,
                ) {
                    if (wallpaper != null) AsyncImage(wallpaper.thumbnailUri, wallpaper.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Text("Sin fondo", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (wallpaper == null) {
                Button(onChoose, Modifier.fillMaxWidth()) { Text("Elegir fondo") }
            } else {
                Text("${wallpaper.title} · ${profile.framing.scaleMode.label}", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onEdit, Modifier.weight(1f)) { Text("Ajustar") }
                    OutlinedButton(onChoose, Modifier.weight(1f)) { Text("Cambiar") }
                }
                Toggle("Repetir en bucle", profile.loop) { onSave(profile.copy(loop = it)) }
                Toggle("Sin sonido", profile.muted) { onSave(profile.copy(muted = it)) }
                Text("Calidad de imagen y GIF", style = MaterialTheme.typography.bodyMedium)
                ChipRow(QualityMode.entries, profile.quality, { it.label }, { it?.let { q -> onSave(profile.copy(quality = q)) } })
                TextButton({ onSave(profile.copy(wallpaperId = null)) }) { Text("Quitar fondo del perfil") }
            }
        }
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked, onChange)
    }
