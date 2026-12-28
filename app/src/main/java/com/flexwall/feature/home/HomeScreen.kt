package com.flexwall.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.flexwall.R
import com.flexwall.core.designsystem.MessageState
import com.flexwall.core.designsystem.ScreenTitle
import com.flexwall.core.designsystem.SectionTitle
import com.flexwall.core.designsystem.WallpaperCard
import com.flexwall.domain.model.Category
import com.flexwall.domain.model.RemoteWallpaper
import com.flexwall.domain.model.Wallpaper
import com.flexwall.domain.model.WallpaperSource
import com.flexwall.domain.repository.CatalogRepository
import com.flexwall.domain.repository.LibraryRepository
import com.flexwall.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest

data class HomeState(
    val featured: List<RemoteWallpaper> = emptyList(),
    val categories: List<Category> = emptyList(),
    val library: List<Wallpaper>? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    library: LibraryRepository, private val catalog: CatalogRepository, settings: SettingsRepository,
) : ViewModel() {
    // El catálogo es un extra en Inicio: si falla, la biblioteca local se sigue mostrando.
    private val online = settings.settings.map { it.serverUrl }.distinctUntilChanged().transformLatest {
        emit(emptyList<RemoteWallpaper>() to emptyList<Category>())
        try {
            emit(catalog.featured() to catalog.categories())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) { /* Explorar explica el error; aquí se omite la sección. */ }
    }

    val state = combine(online, library.wallpapers) { (featured, categories), items ->
        HomeState(featured, categories, items)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())
}

@Composable
fun HomeScreen(
    onOpen: (String) -> Unit, onOpenRemote: (String) -> Unit, onCategory: (String) -> Unit,
    onLibrary: () -> Unit, onScreens: () -> Unit, viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(painterResource(R.drawable.logo), contentDescription = null, Modifier.size(56.dp))
            ScreenTitle("FLEXWALL")
        }
        if (state.featured.isNotEmpty()) {
            Shelf("Destacados del catálogo", state.featured, { it.id }, large = true) {
                WallpaperCard(it.title, it.thumbnailUrl, it.mediaType, { onOpenRemote(it.id) })
            }
        }
        val items = state.library
        val bundled = items.orEmpty().filter { it.source == WallpaperSource.BUNDLED }
        val recent = items.orEmpty().filter { it.source != WallpaperSource.BUNDLED }.take(12)
        if (recent.isNotEmpty()) {
            Shelf("Añadidos recientemente", recent, { it.id }) {
                WallpaperCard(it.title, it.thumbnailUri, it.mediaType, { onOpen(it.id) })
            }
        }
        if (bundled.isNotEmpty()) {
            Shelf("Selección FLEXWALL", bundled, { it.id }, large = state.featured.isEmpty()) {
                WallpaperCard(it.title, it.thumbnailUri, it.mediaType, { onOpen(it.id) })
            }
        }
        if (items != null && items.isEmpty()) {
            MessageState("Tu biblioteca está vacía", "Importa un video, GIF o imagen para empezar.", action = "Ir a Mi biblioteca", onAction = onLibrary)
        }
        if (state.categories.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("Categorías", Modifier.padding(horizontal = 16.dp))
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) { items(state.categories, { it.slug }) { AssistChip({ onCategory(it.slug) }, { Text(it.name) }) } }
            }
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Shortcut("Mi biblioteca", "Importar y organizar", R.drawable.ic_library, onLibrary, Modifier.weight(1f))
            Shortcut("Mis pantallas", "Perfiles Cover y Main", R.drawable.ic_screens, onScreens, Modifier.weight(1f))
        }
    }
}

@Composable
private fun <T> Shelf(title: String, items: List<T>, key: (T) -> Any, large: Boolean = false, card: @Composable (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(title, Modifier.padding(horizontal = 16.dp))
        LazyRow(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key) { Column(Modifier.width(if (large) 220.dp else 140.dp)) { card(it) } }
        }
    }
}

@Composable
private fun Shortcut(title: String, subtitle: String, icon: Int, onClick: () -> Unit, modifier: Modifier) {
    Card(onClick, modifier) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
