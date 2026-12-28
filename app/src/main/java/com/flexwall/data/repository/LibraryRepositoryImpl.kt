package com.flexwall.data.repository

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Uri
import com.flexwall.data.database.FavoriteEntity
import com.flexwall.data.database.HistoryEntity
import com.flexwall.data.database.LibraryDao
import com.flexwall.data.database.ScreenProfileEntity
import com.flexwall.data.database.WallpaperEntity
import com.flexwall.data.database.WallpaperRow
import com.flexwall.data.remote.CatalogRepositoryImpl
import com.flexwall.domain.model.Framing
import com.flexwall.domain.model.ProfileId
import com.flexwall.domain.model.RemoteWallpaper
import com.flexwall.domain.model.ScreenProfile
import com.flexwall.domain.model.UserFacingException
import com.flexwall.domain.model.Wallpaper
import com.flexwall.domain.model.WallpaperSource
import com.flexwall.domain.repository.LibraryRepository
import com.flexwall.domain.repository.SettingsRepository
import com.flexwall.media.MediaInspector
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
data class BundledItem(
    val file: String, val thumbnail: String, val title: String, val description: String, val category: String,
    val mediaType: com.flexwall.domain.model.MediaType, val mimeType: String,
    val width: Int, val height: Int, val durationMs: Long? = null,
    val author: String, val license: String,
)

@Singleton
class LibraryRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: LibraryDao,
    private val inspector: MediaInspector,
    private val catalog: Lazy<CatalogRepositoryImpl>,
    private val settings: SettingsRepository,
    private val client: Lazy<OkHttpClient>,
    private val json: Lazy<Json>,
) : LibraryRepository {
    private val mediaDir get() = File(context.filesDir, "media").apply { mkdirs() }
    private val thumbDir get() = File(context.filesDir, "thumbs").apply { mkdirs() }

    override val wallpapers = dao.observeAll().map { rows -> rows.map { it.toDomain() } }
    override val history = dao.observeHistory().map { rows -> rows.map { it.toDomain() } }
    override val profiles: Flow<Map<ProfileId, ScreenProfile>> = dao.observeProfiles().map { rows ->
        val saved = rows.associate { it.profileId to it.toDomain() }
        ProfileId.entries.associateWith { saved[it] ?: ScreenProfile(it) }
    }

    override fun observe(id: String) = dao.observe(id).map { it?.toDomain() }

    override suspend fun seedBundled() = withContext(Dispatchers.IO) {
        if (settings.isBundledSeeded()) return@withContext
        val items: List<BundledItem> = json.get().decodeFromString(
            context.assets.open("demo/index.json").bufferedReader().use { it.readText() },
        )
        val now = System.currentTimeMillis()
        dao.insert(items.mapIndexed { i, it ->
            WallpaperEntity(
                id = "bundled-${it.file.substringBeforeLast('.')}", title = it.title, description = it.description,
                category = it.category, mediaType = it.mediaType, mimeType = it.mimeType, source = WallpaperSource.BUNDLED,
                thumbnailUri = "file:///android_asset/demo/${it.thumbnail}", mediaUri = "file:///android_asset/demo/${it.file}",
                width = it.width, height = it.height, durationMs = it.durationMs,
                sizeBytes = context.assets.openFd("demo/${it.file}").use { fd -> fd.length },
                author = it.author, license = it.license, attribution = null, createdAt = now - i,
            )
        })
        settings.markBundledSeeded()
    }

    override suspend fun import(uri: Uri): String = withContext(Dispatchers.IO) {
        dao.findIdByUri(uri.toString())?.let { return@withContext it }
        val id = UUID.randomUUID().toString()
        // Se inspecciona antes de pedir el permiso persistente para no retener archivos no válidos.
        val info = inspector.inspect(uri, File(thumbDir, "$id.jpg"))
        try {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            File(thumbDir, "$id.jpg").delete()
            throw UserFacingException("La app de origen no permite conservar el acceso a este archivo. Guárdalo en el dispositivo e impórtalo desde ahí.", e)
        }
        dao.insert(
            listOf(
                WallpaperEntity(
                    id = id, title = info.displayName, description = null, category = null, mediaType = info.type,
                    mimeType = info.mimeType, source = WallpaperSource.LOCAL,
                    thumbnailUri = Uri.fromFile(File(thumbDir, "$id.jpg")).toString(), mediaUri = uri.toString(),
                    width = info.width, height = info.height, durationMs = info.durationMs, sizeBytes = info.sizeBytes,
                    author = null, license = null, attribution = null, createdAt = System.currentTimeMillis(),
                ),
            ),
        )
        id
    }

    override suspend fun download(remote: RemoteWallpaper, onProgress: (Float) -> Unit): String = withContext(Dispatchers.IO) {
        val id = remoteLibraryId(remote.id)
        if (dao.find(id) != null) return@withContext id
        val metered = context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered
        if (metered && !settings.settings.first().downloadOnMobileData) {
            throw UserFacingException("Estás usando datos móviles. Conéctate a Wi‑Fi o permite estas descargas en Ajustes.")
        }
        val target = File(mediaDir, "$id.media")
        val partial = File(mediaDir, "$id.part")
        val thumb = File(thumbDir, "$id.jpg")
        try {
            val url = catalog.get().downloadUrl(remote.id)
            client.get().newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) throw UserFacingException("La descarga falló (${response.code}). Reintenta.")
                val total = response.body.contentLength()
                if (total > mediaDir.usableSpace) throw UserFacingException("No hay espacio suficiente para esta descarga.")
                response.body.byteStream().use { input ->
                    partial.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            done += n
                            if (total > 0) onProgress(done.toFloat() / total)
                        }
                    }
                }
            }
            val info = inspector.inspect(Uri.fromFile(partial), thumb)
            if (!partial.renameTo(target)) throw IOException("No se pudo guardar el archivo")
            dao.insert(
                listOf(
                    WallpaperEntity(
                        id = id, title = remote.title, description = remote.description, category = remote.category?.name,
                        mediaType = info.type, mimeType = info.mimeType, source = WallpaperSource.REMOTE,
                        thumbnailUri = Uri.fromFile(thumb).toString(), mediaUri = Uri.fromFile(target).toString(),
                        width = info.width, height = info.height, durationMs = info.durationMs, sizeBytes = target.length(),
                        author = remote.author, license = remote.license, attribution = remote.attribution,
                        createdAt = System.currentTimeMillis(),
                    ),
                ),
            )
            id
        } catch (e: IOException) {
            throw UserFacingException("Se interrumpió la descarga. Revisa la conexión y reintenta.", e)
        } finally {
            partial.delete()
        }
    }

    override suspend fun rename(id: String, title: String) = dao.rename(id, title.trim())

    override suspend fun setFavorite(id: String, favorite: Boolean) =
        if (favorite) dao.addFavorite(FavoriteEntity(id, System.currentTimeMillis())) else dao.removeFavorite(id)

    override suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        val item = dao.find(id) ?: return@withContext
        dao.delete(id)
        when (item.source) {
            // Un archivo importado es del usuario: solo se devuelve el permiso, nunca se borra el original.
            WallpaperSource.LOCAL -> try {
                context.contentResolver.releasePersistableUriPermission(
                    Uri.parse(item.mediaUri), Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (_: SecurityException) { /* El permiso ya no existía. */ }
            WallpaperSource.REMOTE -> File(mediaDir, "$id.media").delete()
            WallpaperSource.BUNDLED -> Unit
        }
        File(thumbDir, "$id.jpg").delete()
        Unit
    }

    override suspend fun recordViewed(id: String) {
        if (dao.find(id) != null) dao.addHistory(HistoryEntity(id, System.currentTimeMillis()))
    }

    override suspend fun clearHistory() = dao.clearHistory()

    override suspend fun saveProfile(profile: ScreenProfile) = dao.saveProfile(
        ScreenProfileEntity(
            profile.id, profile.wallpaperId, profile.framing.scaleMode, profile.framing.zoom,
            profile.framing.positionX, profile.framing.positionY, profile.muted, profile.loop, profile.quality,
        ),
    )
}

fun remoteLibraryId(remoteId: String) = "remote-$remoteId"

private fun WallpaperRow.toDomain() = with(wallpaper) {
    Wallpaper(
        id, title, description, category, mediaType, mimeType, source, thumbnailUri, mediaUri, width, height,
        durationMs, sizeBytes, author, license, attribution, createdAt, favorite,
    )
}

private fun ScreenProfileEntity.toDomain() =
    ScreenProfile(profileId, wallpaperId, Framing(scaleMode, zoom, positionX, positionY), muted, loopEnabled, qualityMode)
