package com.flexwall.domain.repository

import android.net.Uri
import com.flexwall.domain.model.AppSettings
import com.flexwall.domain.model.CatalogPage
import com.flexwall.domain.model.CatalogQuery
import com.flexwall.domain.model.Category
import com.flexwall.domain.model.ProfileId
import com.flexwall.domain.model.RemoteWallpaper
import com.flexwall.domain.model.ScreenProfile
import com.flexwall.domain.model.ScreenSize
import com.flexwall.domain.model.Wallpaper
import kotlinx.coroutines.flow.Flow

interface LibraryRepository {
    val wallpapers: Flow<List<Wallpaper>>
    val history: Flow<List<Wallpaper>>
    val profiles: Flow<Map<ProfileId, ScreenProfile>>
    fun observe(id: String): Flow<Wallpaper?>
    suspend fun seedBundled()

    /** Importa el archivo elegido con el selector del sistema. Devuelve el id (existente si ya estaba). */
    suspend fun import(uri: Uri): String
    suspend fun download(remote: RemoteWallpaper, onProgress: (Float) -> Unit): String
    suspend fun rename(id: String, title: String)
    suspend fun setFavorite(id: String, favorite: Boolean)
    suspend fun delete(id: String)
    suspend fun recordViewed(id: String)
    suspend fun clearHistory()
    suspend fun saveProfile(profile: ScreenProfile)
}

interface CatalogRepository {
    suspend fun search(query: CatalogQuery, page: Int): CatalogPage
    suspend fun categories(): List<Category>
    suspend fun featured(): List<RemoteWallpaper>
    suspend fun detail(id: String): RemoteWallpaper
}

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun update(transform: (AppSettings) -> AppSettings)
    suspend fun recordScreen(role: ProfileId, size: ScreenSize)
    suspend fun isBundledSeeded(): Boolean
    suspend fun markBundledSeeded()
}
