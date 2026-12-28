package com.flexwall.data.remote

import com.flexwall.domain.model.CatalogPage
import com.flexwall.domain.model.CatalogQuery
import com.flexwall.domain.model.Category
import com.flexwall.domain.model.MediaType
import com.flexwall.domain.model.RemoteWallpaper
import com.flexwall.domain.model.UserFacingException
import com.flexwall.domain.repository.CatalogRepository
import com.flexwall.domain.repository.SettingsRepository
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import retrofit2.HttpException
import retrofit2.http.GET
import retrofit2.http.Url

@Serializable data class CategoryDto(val slug: String, val name: String)
@Serializable data class CategoriesDto(val items: List<CategoryDto>)
@Serializable data class DownloadDto(val url: String)
@Serializable data class PageDto(val items: List<WallpaperDto>, val page: Int = 1, val hasMore: Boolean = false)

@Serializable
data class WallpaperDto(
    val id: String,
    val title: String,
    val description: String? = null,
    val category: CategoryDto? = null,
    val tags: List<String> = emptyList(),
    val mediaType: MediaType,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val durationMs: Long? = null,
    val sizeBytes: Long = 0,
    val author: String,
    val license: String,
    val licenseUrl: String? = null,
    val attribution: String? = null,
    val thumbnailUrl: String,
    val downloads: Int = 0,
)

/** La URL base la elige el usuario en Ajustes, por eso cada llamada recibe la URL completa. */
interface CatalogApi {
    @GET suspend fun page(@Url url: HttpUrl): PageDto
    @GET suspend fun categories(@Url url: HttpUrl): CategoriesDto
    @GET suspend fun wallpaper(@Url url: HttpUrl): WallpaperDto
    @GET suspend fun download(@Url url: HttpUrl): DownloadDto
}

@Singleton
class CatalogRepositoryImpl @Inject constructor(
    private val api: CatalogApi,
    private val settings: SettingsRepository,
) : CatalogRepository {

    override suspend fun search(query: CatalogQuery, page: Int): CatalogPage = call { base ->
        val url = base.path("api/v1/wallpapers").newBuilder().apply {
            addQueryParameter("page", page.toString())
            addQueryParameter("sort", query.sort.api)
            query.text.trim().takeIf { it.isNotEmpty() }?.let { addQueryParameter("q", it) }
            query.category?.let { addQueryParameter("category", it) }
            query.type?.let { addQueryParameter("type", it.name) }
            query.orientation?.let { addQueryParameter("orientation", it.api) }
        }.build()
        val dto = api.page(url)
        CatalogPage(dto.items.map { it.toDomain(base) }, dto.page, dto.hasMore)
    }

    override suspend fun categories() = call { base ->
        api.categories(base.path("api/v1/categories")).items.map { Category(it.slug, it.name) }
    }

    override suspend fun featured() = call { base ->
        api.page(base.path("api/v1/featured")).items.map { it.toDomain(base) }
    }

    override suspend fun detail(id: String) = call { base ->
        api.wallpaper(base.path("api/v1/wallpapers/$id")).toDomain(base)
    }

    /** Pide al servidor el enlace temporal de descarga. */
    suspend fun downloadUrl(id: String): HttpUrl = call { base ->
        base.resolve(api.download(base.path("api/v1/wallpapers/$id/download")).url)
            ?: throw UserFacingException("El servidor devolvió un enlace de descarga no válido.")
    }

    private suspend fun <T> call(block: suspend (HttpUrl) -> T): T {
        val raw = settings.settings.first().serverUrl.trim()
        if (raw.isEmpty()) throw CatalogNotConfiguredException()
        val base = parseServerUrl(raw) ?: throw UserFacingException("La dirección del servidor no es válida. Revísala en Ajustes.")
        try {
            return block(base)
        } catch (e: HttpException) {
            throw UserFacingException(
                when (e.code()) {
                    404 -> "Este contenido ya no está disponible en el catálogo."
                    429 -> "Demasiadas peticiones. Espera un momento y reintenta."
                    else -> "El servidor respondió con un error (${e.code()}). Reintenta más tarde."
                }, e,
            )
        } catch (e: IOException) {
            throw UserFacingException("No se pudo conectar con el catálogo. Revisa tu conexión; tu biblioteca sigue disponible.", e)
        } catch (e: SerializationException) {
            throw UserFacingException("La respuesta del servidor no es la de un catálogo FLEXWALL. Revisa la dirección en Ajustes.", e)
        }
    }

    private fun HttpUrl.path(path: String) = newBuilder().addPathSegments(path).build()

    private fun WallpaperDto.toDomain(base: HttpUrl) = RemoteWallpaper(
        id, title, description, category?.let { Category(it.slug, it.name) }, tags, mediaType, mimeType,
        width, height, durationMs, sizeBytes, author, license, licenseUrl, attribution,
        base.resolve(thumbnailUrl)?.toString() ?: thumbnailUrl, downloads,
    )
}

class CatalogNotConfiguredException : Exception("Aún no hay un servidor de catálogo configurado.")

fun parseServerUrl(raw: String): HttpUrl? {
    val text = raw.trim()
    return (if ("://" in text) text else "https://$text").toHttpUrlOrNull()?.takeIf { it.query == null && it.fragment == null }
}
