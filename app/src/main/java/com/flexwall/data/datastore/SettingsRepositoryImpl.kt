package com.flexwall.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.flexwall.BuildConfig
import com.flexwall.domain.model.AppSettings
import com.flexwall.domain.model.ProfileId
import com.flexwall.domain.model.ScreenSize
import com.flexwall.domain.model.ThemeMode
import com.flexwall.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore("settings")

@Singleton
class SettingsRepositoryImpl @Inject constructor(@ApplicationContext context: Context) : SettingsRepository {
    private val store = context.dataStore

    private object Keys {
        val theme = stringPreferencesKey("theme")
        val fps = intPreferencesKey("max_fps")
        val mobile = booleanPreferencesKey("download_mobile")
        val powerSave = booleanPreferencesKey("pause_power_save")
        val keepCover = booleanPreferencesKey("keep_cover_on")
        val server = stringPreferencesKey("server_url")
        val cover = stringPreferencesKey("observed_cover")
        val main = stringPreferencesKey("observed_main")
        val seeded = booleanPreferencesKey("bundled_seeded")
    }

    override val settings: Flow<AppSettings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map(::read)
        .distinctUntilChanged()

    private fun read(p: Preferences) = AppSettings(
        theme = ThemeMode.entries.firstOrNull { it.name == p[Keys.theme] } ?: ThemeMode.SYSTEM,
        maxFps = p[Keys.fps] ?: 0,
        downloadOnMobileData = p[Keys.mobile] ?: false,
        pauseOnPowerSave = p[Keys.powerSave] ?: true,
        keepCoverOn = p[Keys.keepCover] ?: false,
        serverUrl = p[Keys.server] ?: BuildConfig.DEFAULT_API_URL,
        observedCover = parseSize(p[Keys.cover]),
        observedMain = parseSize(p[Keys.main]),
    )

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        store.edit { p ->
            val next = transform(read(p))
            p[Keys.theme] = next.theme.name
            p[Keys.fps] = next.maxFps
            p[Keys.mobile] = next.downloadOnMobileData
            p[Keys.powerSave] = next.pauseOnPowerSave
            p[Keys.keepCover] = next.keepCoverOn
            p[Keys.server] = next.serverUrl
        }
    }

    override suspend fun recordScreen(role: ProfileId, size: ScreenSize) {
        // Se guarda siempre en vertical para que girar el equipo no altere la vista previa.
        val value = "${minOf(size.width, size.height)}x${maxOf(size.width, size.height)}"
        val key = if (role == ProfileId.MAIN) Keys.main else Keys.cover
        if (store.data.first()[key] != value) store.edit { it[key] = value }
    }

    override suspend fun isBundledSeeded() = store.data.first()[Keys.seeded] ?: false
    override suspend fun markBundledSeeded() { store.edit { it[Keys.seeded] = true } }

    private fun parseSize(value: String?): ScreenSize? {
        val (w, h) = value?.split("x")?.mapNotNull(String::toIntOrNull)?.takeIf { it.size == 2 } ?: return null
        return if (w > 0 && h > 0) ScreenSize(w, h) else null
    }
}
