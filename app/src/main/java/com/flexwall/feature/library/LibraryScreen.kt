package com.flexwall.feature.library

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.flexwall.core.designsystem.ChipRow
import com.flexwall.core.designsystem.Loading
import com.flexwall.core.designsystem.MessageState
import com.flexwall.core.designsystem.ScreenTitle
import com.flexwall.core.designsystem.WallpaperCard
import com.flexwall.domain.model.MediaType
import com.flexwall.domain.model.Wallpaper
import com.flexwall.domain.model.WallpaperSource
import com.flexwall.domain.repository.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LibrarySection(val label: String) {
    ALL("Todos"), DOWNLOADED("Descargados"), IMPORTED("Importados"), FAVORITES("Favoritos"), HISTORY("Historial")
}

@HiltViewModel
class LibraryViewModel @Inject constructor(private val library: LibraryRepository) : ViewModel() {
    val items = library.wallpapers.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val history = library.history.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val importing = MutableStateFlow(false)
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    fun import(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            importing.value = true
            var ok = 0
            val errors = mutableListOf<String>()
            for (uri in uris) {
                try {
                    library.import(uri)
                    ok++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    errors += e.message ?: "No se pudo importar."
                }
            }
            importing.value = false
            _messages.send(
                when {
                    errors.isEmpty() -> if (ok == 1) "Fondo importado." else "$ok fondos importados."
                    ok == 0 && errors.size == 1 -> errors.first()
                    else -> "$ok importados, ${errors.size} con error. ${errors.first()}"
                },
            )
        }
    }

    fun rename(id: String, title: String) = viewModelScope.launch { library.rename(id, title) }
    fun toggleFavorite(item: Wallpaper) = viewModelScope.launch { library.setFavorite(item.id, !item.favorite) }
    fun delete(id: String) = viewModelScope.launch { library.delete(id) }
    fun clearHistory() = viewModelScope.launch { library.clearHistory() }
}

@Composable
fun LibraryScreen(onOpen: (String) -> Unit, viewModel: LibraryViewModel = hiltViewModel()) {
    val all by viewModel.items.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val importing by viewModel.importing.collectAsStateWithLifecycle()
    var section by rememberSaveable { mutableStateOf(LibrarySection.ALL) }
    var type by rememberSaveable { mutableStateOf<MediaType?>(null) }
    var renaming by remember { mutableStateOf<Wallpaper?>(null) }
    var deleting by remember { mutableStateOf<Wallpaper?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments(), viewModel::import)
    LaunchedEffect(Unit) { viewModel.messages.collect { snackbar.showSnackbar(it) } }

    val source = if (section == LibrarySection.HISTORY) history else all
    val shown = source?.filter {
        (type == null || it.mediaType == type) && when (section) {
            LibrarySection.DOWNLOADED -> it.source == WallpaperSource.REMOTE
            LibrarySection.IMPORTED -> it.source == WallpaperSource.LOCAL
            LibrarySection.FAVORITES -> it.favorite
            LibrarySection.ALL, LibrarySection.HISTORY -> true
        }
    }
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            GridCells.Adaptive(140.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScreenTitle("Mi biblioteca")
                    ChipRow(LibrarySection.entries, section, { it.label }, { it?.let { s -> section = s } })
                    ChipRow(MediaType.entries, type, { it.label }, { type = it }, allLabel = "Cualquier formato")
                    if (section == LibrarySection.HISTORY && !history.isNullOrEmpty()) {
                        TextButton({ viewModel.clearHistory() }) { Text("Borrar historial") }
                    }
                }
            }
            if (shown == null) item(span = { GridItemSpan(maxLineSpan) }) { Loading() }
            else if (shown.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { EmptySection(section) }
            else items(shown, { it.id }) { item ->
                WallpaperCard(item.title, item.thumbnailUri, item.mediaType, { onOpen(item.id) }) {
                    ItemMenu(item, { onOpen(item.id) }, { viewModel.toggleFavorite(item) }, { renaming = item }, { deleting = item })
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { if (!importing) picker.launch(arrayOf("video/mp4", "video/webm", "image/gif", "image/jpeg", "image/png", "image/webp")) },
            icon = { if (importing) CircularProgressIndicator(Modifier.padding(4.dp)) else Icon(Icons.Default.Add, "Importar") },
            text = { Text(if (importing) "Importando…" else "Importar") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 80.dp))
    }

    renaming?.let { item ->
        var text by remember(item.id) { mutableStateOf(item.title) }
        AlertDialog(
            onDismissRequest = { renaming = null }, title = { Text("Renombrar") },
            text = { OutlinedTextField(text, { text = it }, singleLine = true, label = { Text("Título") }) },
            confirmButton = {
                TextButton({ viewModel.rename(item.id, text); renaming = null }, enabled = text.isNotBlank()) { Text("Guardar") }
            },
            dismissButton = { TextButton({ renaming = null }) { Text("Cancelar") } },
        )
    }
    deleting?.let { item ->
        AlertDialog(
            onDismissRequest = { deleting = null }, title = { Text("¿Eliminar «${item.title}»?") },
            text = {
                Text(
                    "Se quitará de la biblioteca y de los perfiles que lo usen. " + when (item.source) {
                        WallpaperSource.LOCAL -> "Tu archivo original no se borra."
                        WallpaperSource.REMOTE -> "Podrás descargarlo de nuevo desde Explorar."
                        WallpaperSource.BUNDLED -> "Este fondo venía con la app y no volverá a aparecer."
                    },
                )
            },
            confirmButton = { TextButton({ viewModel.delete(item.id); deleting = null }) { Text("Eliminar") } },
            dismissButton = { TextButton({ deleting = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun ItemMenu(item: Wallpaper, onOpen: () -> Unit, onFavorite: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) { Icon(Icons.Default.MoreVert, "Opciones de ${item.title}") }
        DropdownMenu(open, { open = false }) {
            listOf(
                "Previsualizar" to onOpen,
                (if (item.favorite) "Quitar de favoritos" else "Añadir a favoritos") to onFavorite,
                "Renombrar" to onRename, "Eliminar" to onDelete,
            ).forEach { (label, action) -> DropdownMenuItem({ Text(label) }, { open = false; action() }) }
        }
    }
}

@Composable
private fun EmptySection(section: LibrarySection) = when (section) {
    LibrarySection.ALL -> MessageState("Nada por aquí", "Toca Importar para añadir un video, GIF o imagen de tu dispositivo.")
    LibrarySection.DOWNLOADED -> MessageState("Sin descargas", "Los fondos que descargues en Explorar quedan aquí, disponibles sin conexión.")
    LibrarySection.IMPORTED -> MessageState("Sin archivos importados", "Toca Importar y elige MP4, WebM, GIF, JPG, PNG o WebP.")
    LibrarySection.FAVORITES -> MessageState("Sin favoritos", "Marca un fondo como favorito desde su menú.")
    LibrarySection.HISTORY -> MessageState("Historial vacío", "Aquí verás los fondos que abras.")
}
