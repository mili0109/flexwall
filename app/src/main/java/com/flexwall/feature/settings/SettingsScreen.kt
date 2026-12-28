package com.flexwall.feature.settings

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.SingletonImageLoader
import com.flexwall.BuildConfig
import com.flexwall.core.designsystem.ChipRow
import com.flexwall.core.designsystem.ScreenTitle
import com.flexwall.core.designsystem.SectionTitle
import com.flexwall.core.designsystem.formatBytes
import com.flexwall.data.remote.parseServerUrl
import com.flexwall.domain.model.AppSettings
import com.flexwall.domain.model.ThemeMode
import com.flexwall.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StorageUse(val library: Long = 0, val cache: Long = 0)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context, private val repository: SettingsRepository,
) : ViewModel() {
    val settings = repository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val storage = MutableStateFlow(StorageUse())

    init { measure() }

    fun update(change: (AppSettings) -> AppSettings) = viewModelScope.launch { repository.update(change) }

    private fun measure() = viewModelScope.launch(Dispatchers.IO) {
        fun size(dir: File) = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        storage.value = StorageUse(size(context.filesDir), size(context.cacheDir))
    }

    fun clearCache() = viewModelScope.launch(Dispatchers.IO) {
        SingletonImageLoader.get(context).apply { memoryCache?.clear(); diskCache?.clear() }
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        measure()
    }
}

@Composable
fun SettingsScreen(viewModel: SettingsViewModel = hiltViewModel()) {
    val loaded by viewModel.settings.collectAsStateWithLifecycle()
    val storage by viewModel.storage.collectAsStateWithLifecycle()
    val settings = loaded ?: return
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).widthIn(max = 640.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle("Ajustes")
        SectionTitle("Tema")
        ChipRow(ThemeMode.entries, settings.theme, { it.label }, { it?.let { t -> viewModel.update { s -> s.copy(theme = t) } } })
        HorizontalDivider()
        SectionTitle("Reproducción del fondo")
        Text("Límite de FPS para video", style = MaterialTheme.typography.bodyMedium)
        ChipRow(listOf(0, 60, 30, 24), settings.maxFps, { if (it == 0) "Original" else "$it" }, { it?.let { f -> viewModel.update { s -> s.copy(maxFps = f) } } })
        SwitchRow("Pausar con ahorro de batería", settings.pauseOnPowerSave) { viewModel.update { s -> s.copy(pauseOnPowerSave = it) } }
        HorizontalDivider()
        SectionTitle("Catálogo")
        ServerField(settings.serverUrl) { url -> viewModel.update { it.copy(serverUrl = url) } }
        SwitchRow("Descargar con datos móviles", settings.downloadOnMobileData) { viewModel.update { s -> s.copy(downloadOnMobileData = it) } }
        HorizontalDivider()
        SectionTitle("Almacenamiento")
        Text("Biblioteca: ${formatBytes(storage.library)} · Caché: ${formatBytes(storage.cache)}")
        OutlinedButton({ viewModel.clearCache() }) { Text("Vaciar caché") }
        HorizontalDivider()
        SectionTitle("Información y licencias")
        Text("FLEXWALL ${BuildConfig.VERSION_NAME}")
        Text(
            "Los fondos incluidos son obra original del proyecto bajo CC0 1.0. La app usa AndroidX, Jetpack Compose, Media3, Room, " +
                "Hilt, Kotlin, Coil, Retrofit y OkHttp, todos bajo licencia Apache 2.0.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ServerField(saved: String, onSave: (String) -> Unit) {
    var text by remember(saved) { mutableStateOf(saved) }
    val parsed = parseServerUrl(text)
    val problem = when {
        text.isBlank() -> null
        parsed == null -> "Dirección no válida."
        !BuildConfig.DEBUG && !parsed.isHttps -> "Se requiere HTTPS."
        else -> null
    }
    val focus = LocalFocusManager.current
    val save = { if (problem == null) { onSave(text.trim()); focus.clearFocus() } }
    OutlinedTextField(
        text, { text = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Servidor FLEXWALL") },
        placeholder = { Text("https://api.ejemplo.com") }, isError = problem != null, supportingText = problem?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { save() }),
    )
    if (text.trim() != saved) Button(save, enabled = problem == null) { Text("Guardar servidor") }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onChange)
    }
