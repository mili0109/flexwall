package com.flexwall.domain.model

enum class MediaType(val label: String) { VIDEO("Video"), GIF("GIF"), IMAGE("Imagen") }

/** Origen del fondo. BUNDLED son los fondos propios que acompañan al APK. */
enum class WallpaperSource(val label: String) { REMOTE("Descargado"), LOCAL("Importado"), BUNDLED("Incluido") }

enum class ScaleMode(val label: String) {
    FIT("Ajustar"), FILL("Rellenar"), STRETCH("Estirar"), CUSTOM("Personalizado")
}

enum class QualityMode(val label: String, val maxImageSide: Int) {
    SAVER("Ahorro", 1280), BALANCED("Equilibrada", 2560), HIGH("Alta", 4096)
}

enum class ThemeMode(val label: String) { SYSTEM("Automático"), LIGHT("Claro"), DARK("Oscuro") }

/** Identidad lógica de pantalla. Nunca se asocia de forma permanente a un displayId. */
enum class ProfileId(val label: String) { COVER("Cover"), MAIN("Main") }

data class Wallpaper(
    val id: String,
    val title: String,
    val description: String? = null,
    val category: String? = null,
    val mediaType: MediaType,
    val mimeType: String,
    val source: WallpaperSource,
    val thumbnailUri: String?,
    val mediaUri: String,
    val width: Int,
    val height: Int,
    val durationMs: Long? = null,
    val sizeBytes: Long = 0,
    val author: String? = null,
    val license: String? = null,
    val attribution: String? = null,
    val createdAt: Long,
    val favorite: Boolean = false,
)

/** Encuadre normalizado: vale para cualquier tamaño de superficie. */
data class Framing(
    val scaleMode: ScaleMode = ScaleMode.FILL,
    val zoom: Float = 1f,
    val positionX: Float = 0.5f,
    val positionY: Float = 0.5f,
)

data class ScreenProfile(
    val id: ProfileId,
    val wallpaperId: String? = null,
    val framing: Framing = Framing(),
    val muted: Boolean = true,
    val loop: Boolean = true,
    val quality: QualityMode = QualityMode.BALANCED,
)

data class ScreenSize(val width: Int, val height: Int) {
    val aspect: Float get() = width.toFloat() / height
}

data class AppSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** 0 = sin límite. */
    val maxFps: Int = 0,
    val downloadOnMobileData: Boolean = false,
    val pauseOnPowerSave: Boolean = true,
    /** Mostrar el fondo de Cover en la pantalla exterior con el teléfono abierto. */
    val keepCoverOn: Boolean = false,
    val serverUrl: String = "",
    /** Tamaños reales observados; null hasta que esa pantalla se haya usado. */
    val observedCover: ScreenSize? = null,
    val observedMain: ScreenSize? = null,
)

data class Category(val slug: String, val name: String)

data class RemoteWallpaper(
    val id: String,
    val title: String,
    val description: String?,
    val category: Category?,
    val tags: List<String>,
    val mediaType: MediaType,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val durationMs: Long?,
    val sizeBytes: Long,
    val author: String,
    val license: String,
    val licenseUrl: String?,
    val attribution: String?,
    val thumbnailUrl: String,
    val downloads: Int,
)

data class CatalogPage(val items: List<RemoteWallpaper>, val page: Int, val hasMore: Boolean)

data class CatalogQuery(
    val text: String = "",
    val category: String? = null,
    val type: MediaType? = null,
    val orientation: Orientation? = null,
    val sort: Sort = Sort.RECENT,
) {
    enum class Orientation(val label: String, val api: String) {
        PORTRAIT("Vertical", "portrait"), LANDSCAPE("Horizontal", "landscape"), SQUARE("Cuadrado", "square")
    }

    enum class Sort(val label: String, val api: String) { RECENT("Recientes", "recent"), POPULAR("Populares", "popular") }
}

/** Error con un mensaje pensado para mostrarse al usuario. */
class UserFacingException(message: String, cause: Throwable? = null) : Exception(message, cause)
