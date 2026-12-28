package com.flexwall.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.flexwall.core.designsystem.Loading
import com.flexwall.core.designsystem.MessageState
import com.flexwall.core.designsystem.ScreenTitle
import com.flexwall.core.designsystem.formatBytes
import com.flexwall.data.repository.remoteLibraryId
import com.flexwall.domain.model.RemoteWallpaper
import com.flexwall.domain.repository.CatalogRepository
import com.flexwall.domain.repository.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DetailState(
    val item: RemoteWallpaper? = null, val error: String? = null,
    val inLibrary: Boolean = false, val progress: Float? = null, val downloadError: String? = null,
)

@HiltViewModel
class DetailViewModel @Inject constructor(
    private val catalog: CatalogRepository, private val library: LibraryRepository, saved: SavedStateHandle,
) : ViewModel() {
    private val id: String = checkNotNull(saved["id"])
    private val _state = MutableStateFlow(DetailState())
    val state = _state.asStateFlow()
    val libraryId = remoteLibraryId(id)
    private var download: Job? = null

    init {
        load()
        viewModelScope.launch { library.observe(libraryId).collect { w -> _state.update { it.copy(inLibrary = w != null) } } }
    }

    fun load() = viewModelScope.launch {
        _state.update { it.copy(error = null) }
        try {
            val item = catalog.detail(id)
            _state.update { it.copy(item = item) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(error = e.message) }
        }
    }

    fun download() {
        val item = _state.value.item ?: return
        if (download?.isActive == true) return
        download = viewModelScope.launch {
            _state.update { it.copy(progress = 0f, downloadError = null) }
            try {
                library.download(item) { p -> _state.update { it.copy(progress = p) } }
                _state.update { it.copy(progress = null) }
            } catch (e: CancellationException) {
                _state.update { it.copy(progress = null) }
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(progress = null, downloadError = e.message ?: "La descarga falló.") }
            }
        }
    }

    fun cancel() { download?.cancel() }
}

@Composable
fun DetailScreen(onBack: () -> Unit, onPreview: (String) -> Unit, viewModel: DetailViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        IconButton(onBack, Modifier.padding(4.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") }
        val item = state.item
        when {
            state.error != null -> MessageState("No se pudo cargar", state.error.orEmpty(), action = "Reintentar", onAction = { viewModel.load() })
            item == null -> Loading()
            else -> Column(Modifier.widthIn(max = 640.dp).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AsyncImage(
                    item.thumbnailUrl, "Vista previa de ${item.title}", contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 420.dp).clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                )
                ScreenTitle(item.title)
                item.description?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                val progress = state.progress
                when {
                    state.inLibrary -> Button({ onPreview(viewModel.libraryId) }, Modifier.fillMaxWidth()) { Text("Previsualizar y aplicar") }
                    progress != null -> {
                        LinearProgressIndicator({ progress }, Modifier.fillMaxWidth())
                        OutlinedButton({ viewModel.cancel() }, Modifier.fillMaxWidth()) { Text("Cancelar descarga") }
                    }
                    else -> Button({ viewModel.download() }, Modifier.fillMaxWidth()) { Text("Descargar (${formatBytes(item.sizeBytes)})") }
                }
                state.downloadError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Fact("Formato", "${item.mediaType.label} · ${item.width} × ${item.height}" + (item.durationMs?.let { " · ${it / 1000} s" } ?: ""))
                item.category?.let { Fact("Categoría", it.name) }
                if (item.tags.isNotEmpty()) Fact("Etiquetas", item.tags.joinToString(", "))
                Fact("Autor", item.author)
                Fact("Licencia", item.license + (item.licenseUrl?.let { "\n$it" } ?: ""))
                item.attribution?.let { Fact("Atribución", it) }
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String) = Column {
    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, style = MaterialTheme.typography.bodyMedium)
}
