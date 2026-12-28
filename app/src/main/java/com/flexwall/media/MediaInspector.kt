package com.flexwall.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.flexwall.domain.MediaSniffer
import com.flexwall.domain.model.MediaType
import com.flexwall.domain.model.UserFacingException
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject

data class MediaInfo(
    val displayName: String, val type: MediaType, val mimeType: String,
    val width: Int, val height: Int, val durationMs: Long?, val sizeBytes: Long,
)

/** Valida un archivo decodificándolo de verdad y genera su miniatura. */
class MediaInspector @Inject constructor(@ApplicationContext private val context: Context) {

    fun inspect(uri: Uri, thumbnail: File): MediaInfo {
        try {
            val header = context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(MediaSniffer.HEADER_SIZE)
                var read = 0
                while (read < buffer.size) {
                    val n = input.read(buffer, read, buffer.size - read)
                    if (n < 0) break
                    read += n
                }
                buffer.copyOf(read)
            } ?: throw IOException("Sin contenido")
            val sniffed = MediaSniffer.sniff(header)
                ?: throw UserFacingException("Formato no compatible. Usa MP4, WebM, GIF, JPG, PNG o WebP.")
            val (name, size) = describe(uri)
            return if (sniffed.type == MediaType.VIDEO) video(uri, thumbnail, name, size, sniffed.mimeType)
            else image(uri, thumbnail, name, size, sniffed.type, sniffed.mimeType)
        } catch (e: UserFacingException) {
            throw e
        } catch (e: Exception) {
            // IOException, SecurityException y los errores de decodificación de cada plataforma.
            throw UserFacingException("No se pudo leer el archivo. Puede estar dañado o ya no estar disponible.", e)
        }
    }

    private fun image(uri: Uri, thumb: File, name: String, size: Long, type: MediaType, mime: String): MediaInfo {
        var width = 0
        var height = 0
        val drawable = ImageDecoder.decodeDrawable(imageSource(context, uri)) { decoder, info, _ ->
            width = info.size.width
            height = info.size.height
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.limitTo(info, THUMB_SIDE)
        }
        val bitmap = Bitmap.createBitmap(drawable.intrinsicWidth, drawable.intrinsicHeight, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, bitmap.width, bitmap.height)
        drawable.draw(Canvas(bitmap))
        save(bitmap, thumb)
        // Un WebP animado se reproduce con el mismo decodificador que los GIF.
        val real = if (drawable is AnimatedImageDrawable) MediaType.GIF else if (type == MediaType.GIF) MediaType.GIF else MediaType.IMAGE
        return MediaInfo(name, real, mime, width, height, null, size)
    }

    private fun video(uri: Uri, thumb: File, name: String, size: Long, mime: String): MediaInfo {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            fun int(key: Int) = retriever.extractMetadata(key)?.toIntOrNull() ?: 0
            val w = int(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            val h = int(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            val rotated = int(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0
            val frame = retriever.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, THUMB_SIDE, THUMB_SIDE)
            if (w == 0 || h == 0 || frame == null) {
                throw UserFacingException("Este dispositivo no puede decodificar el video. Prueba con MP4 (H.264).")
            }
            save(frame, thumb)
            return MediaInfo(
                name, MediaType.VIDEO, mime, if (rotated) h else w, if (rotated) w else h,
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull(), size,
            )
        } finally {
            retriever.release()
        }
    }

    private fun save(bitmap: Bitmap, file: File) {
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        bitmap.recycle()
    }

    private fun describe(uri: Uri): Pair<String, Long> {
        if (uri.scheme != "content") return (uri.lastPathSegment ?: "Fondo") to 0L
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { c ->
                if (!c.moveToFirst()) null
                else (c.getString(0)?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: "Fondo") to c.getLong(1)
            } ?: ("Fondo" to 0L)
    }

    private companion object { const val THUMB_SIDE = 640 }
}
