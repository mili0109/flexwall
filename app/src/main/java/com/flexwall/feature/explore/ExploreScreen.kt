package com.flexwall.feature.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.flexwall.core.designsystem.ChipRow
import com.flexwall.core.designsystem.Loading
import com.flexwall.core.designsystem.MessageState
import com.flexwall.core.designsystem.ScreenTitle
import com.flexwall.core.designsystem.WallpaperCard
import com.flexwall.data.remote.CatalogNotConfiguredException
import com.flexwall.domain.model.CatalogQuery
import com.flexwall.domain.model.Category
import com.flexwall.domain.model.MediaType
import com.flexwall.domain.model.RemoteWallpaper
import com.flexwall.domain.repository.CatalogRepository
import com.flexwall.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExploreState(
    val query: CatalogQuery = CatalogQuery(),
    val categories: List<Category> = emptyList(),
    val items: List<RemoteWallpaper> = emptyList(),
    val page: Int = 0,
    val hasMore: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null,
    val notConfigured: Boolean = false,
)

@HiltViewModel
class ExploreViewModel @Inject constructor(
    private val catalog: CatalogRepository, settings: SettingsRepository, saved: SavedStateHandle,
) : ViewModel() {
    private val _state = MutableStateFlow(ExploreState(CatalogQuery(category = saved.get<String>("category"))))
    val state = _state.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch { settings.settings.map { it.serverUrl }.distinctUntilChanged().collect { reload() } }
    }

    fun search(query: CatalogQuery) {
        val typing = query.text != _state.value.query.text
        _state.update { it.copy(query = query) }
        reload(if (typing) 350 else 0)
    }

    fun reload(delayMs: Long = 0) = load(1, delayMs)
    fun loadMore() { if (_state.value.run { hasMore && !loading }) load(_state.value.page + 1) }

    private fun load(page: Int, delayMs: Long = 0) {
        job?.cancel()
        job = viewModelScope.launch {
            delay(delayMs)
            _state.update { it.copy(loading = true, error = null, notConfigured = false) }
            try {
                if (_state.value.categories.isEmpty()) {
                    val categories = catalog.categories()
                    _state.update { it.copy(categories = categories) }
                }
                val result = catalog.search(_state.value.query, page)
                _state.update {
                    it.copy(
                        items = if (page == 1) result.items else (it.items + result.items).distinctBy { w -> w.id },
                        page = page, hasMore = result.hasMore, loading = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        loading = false, hasMore = false, notConfigured = e is CatalogNotConfiguredException,
                        error = e.message ?: "Error inesperado", items = if (page == 1) emptyList() else it.items,
                    )
                }
            }
        }
    }
}

@Composable
fun ExploreScreen(onOpen: (String) -> Unit, onSettings: () -> Unit, viewModel: ExploreViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val query = state.query
    LazyVerticalGrid(
        GridCells.Adaptive(140.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ScreenTitle("Explorar")
                if (!state.notConfigured) {
                    OutlinedTextField(
                        query.text, { viewModel.search(query.copy(text = it)) }, Modifier.fillMaxWidth(), singleLine = true,
                        placeholder = { Text("Buscar por título o etiqueta") }, leadingIcon = { Icon(Icons.Default.Search, null) },
                    )
                    if (state.categories.isNotEmpty()) {
                        ChipRow(
                            state.categories, state.categories.firstOrNull { it.slug == query.category }, { it.name },
                            { viewModel.search(query.copy(category = it?.slug)) }, allLabel = "Todas",
                        )
                    }
                    ChipRow(MediaType.entries, query.type, { it.label }, { viewModel.search(query.copy(type = it)) }, allLabel = "Cualquier formato")
                    ChipRow(
                        CatalogQuery.Orientation.entries, query.orientation, { it.label },
                        { viewModel.search(query.copy(orientation = it)) }, allLabel = "Cualquier orientación",
                    )
                    ChipRow(CatalogQuery.Sort.entries, query.sort, { it.label }, { it?.let { s -> viewModel.search(query.copy(sort = s)) } })
                }
            }
        }
        items(state.items, { it.id }) { WallpaperCard(it.title, it.thumbnailUrl, it.mediaType, { onOpen(it.id) }) }
        item(span = { GridItemSpan(maxLineSpan) }) {
            when {
                state.notConfigured -> MessageState(
                    "Catálogo sin configurar",
                    "Indica en Ajustes la dirección de tu servidor FLEXWALL. Mientras tanto puedes usar los fondos incluidos y los tuyos.",
                    action = "Abrir Ajustes", onAction = onSettings,
                )
                state.error != null -> MessageState("No se pudo cargar", state.error.orEmpty(), action = "Reintentar", onAction = { viewModel.reload() })
                state.loading -> Loading()
                state.items.isEmpty() -> MessageState("Sin resultados", "Prueba con otra búsqueda o quita algún filtro.")
                state.hasMore -> { Loading(); LaunchedEffect(state.page) { viewModel.loadMore() } }
            }
        }
    }
}
