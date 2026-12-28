package com.flexwall.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.PorterDuff
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val UNREADABLE = "No se puede abrir el archivo. Puede haberse eliminado o movido, o se revocó el permiso."

data class PlaybackOptions(val muted: Boolean = true, val loop: Boolean = true, val maxImageSide: Int = 2560)

/** Un medio cargado sobre un [GlStage]. Se usa siempre desde el hilo principal. */
interface MediaRenderer {
    fun setPlaying(playing: Boolean)
    fun setMuted(muted: Boolean) = Unit
    fun release()
}

class ImageRenderer(
    context: Context, uri: Uri, stage: GlStage, scope: CoroutineScope, options: PlaybackOptions, onError: (String) -> Unit,
) : MediaRenderer {
    private val job: Job = scope.launch(Dispatchers.Main) {
        try {
            val bitmap = withContext(Dispatchers.IO) {
                ImageDecoder.decodeBitmap(imageSource(context, uri)) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.limitTo(info, options.maxImageSide)
                }
            }
            stage.showBitmap(bitmap) { bitmap.recycle() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onError(UNREADABLE)
        }
    }

    override fun setPlaying(playing: Boolean) = Unit
    override fun release() = job.cancel()
}

/** GIF y WebP animado con el decodificador del sistema: descodifica fotograma a fotograma, sin cargarlos todos. */
class GifRenderer(
    context: Context, uri: Uri, private val stage: GlStage, scope: CoroutineScope,
    options: PlaybackOptions, onError: (String) -> Unit,
) : MediaRenderer, Drawable.Callback {
    private val handler = Handler(Looper.getMainLooper())
    private var drawable: Drawable? = null
    private var frame: Bitmap? = null
    private var canvas: Canvas? = null
    private var playing = true
    private var uploading = false
    private var pending = false
    private var released = false

    private val job = scope.launch(Dispatchers.Main) {
        try {
            val decoded = withContext(Dispatchers.IO) {
                ImageDecoder.decodeDrawable(imageSource(context, uri)) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.limitTo(info, minOf(options.maxImageSide, MAX_GIF_SIDE))
                }
            }
            decoded.setBounds(0, 0, decoded.intrinsicWidth, decoded.intrinsicHeight)
            val bitmap = Bitmap.createBitmap(decoded.intrinsicWidth, decoded.intrinsicHeight, Bitmap.Config.ARGB_8888)
            frame = bitmap
            canvas = Canvas(bitmap)
            drawable = decoded
            decoded.callback = this@GifRenderer
            if (decoded is AnimatedImageDrawable) {
                decoded.repeatCount = if (options.loop) AnimatedImageDrawable.REPEAT_INFINITE else 0
                if (playing) decoded.start()
            }
            render()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onError(UNREADABLE)
        }
    }

    private fun render() {
        val bitmap = frame ?: return
        if (released) return
        if (uploading) { pending = true; return }
        canvas?.drawColor(Color.BLACK, PorterDuff.Mode.SRC)
        drawable?.draw(canvas ?: return)
        uploading = true
        // No se toca el bitmap hasta que la GPU termine de copiarlo.
        stage.showBitmap(bitmap) {
            handler.post {
                uploading = false
                if (released) bitmap.recycle() else if (pending) { pending = false; render() }
            }
        }
    }

    override fun setPlaying(playing: Boolean) {
        this.playing = playing
        (drawable as? AnimatedImageDrawable)?.let {
            if (playing) { it.start(); render() } else it.stop()
        }
    }

    override fun release() {
        job.cancel()
        released = true
        (drawable as? AnimatedImageDrawable)?.stop()
        drawable?.callback = null
        handler.removeCallbacksAndMessages(DRAWABLE_TOKEN)
        if (!uploading) frame?.recycle()
        drawable = null
    }

    override fun invalidateDrawable(who: Drawable) = render()

    override fun scheduleDrawable(who: Drawable, what: Runnable, whenMillis: Long) {
        handler.postAtTime(what, DRAWABLE_TOKEN, maxOf(whenMillis, SystemClock.uptimeMillis()))
    }

    override fun unscheduleDrawable(who: Drawable, what: Runnable) = handler.removeCallbacks(what, DRAWABLE_TOKEN)

    private companion object {
        const val MAX_GIF_SIDE = 1280
        val DRAWABLE_TOKEN = Any()
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
class VideoRenderer(
    private val context: Context, private val uri: Uri, private val stage: GlStage,
    private val options: PlaybackOptions, private val onError: (String) -> Unit,
) : MediaRenderer {
    private val main = Handler(Looper.getMainLooper())
    private var released = false
    private var muted = options.muted
    private var playing = true
    private var softwareOnly = false
    private var player = open()

    private fun open(): ExoPlayer {
        val renderers = DefaultRenderersFactory(context).setEnableDecoderFallback(true)
        if (softwareOnly) renderers.setMediaCodecSelector { mime, secure, tunneling ->
            val all = MediaCodecSelector.DEFAULT.getDecoderInfos(mime, secure, tunneling)
            all.filter { it.softwareOnly }.ifEmpty { all }
        }
        val created = ExoPlayer.Builder(context, renderers).build()
        created.setMediaItem(MediaItem.fromUri(uri))
        created.repeatMode = if (options.loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        created.applyMuted(muted)
        created.playWhenReady = playing
        created.addListener(object : Player.Listener {
            override fun onVideoSizeChanged(size: VideoSize) {
                if (size.width > 0) stage.setVideoSize(size.width * size.pixelWidthHeightRatio, size.height.toFloat())
            }

            override fun onPlayerError(error: PlaybackException) = handle(error)
        })
        stage.openVideoInput { surface ->
            main.post {
                if (!released && player === created) {
                    created.setVideoSurface(surface)
                    created.prepare()
                }
            }
        }
        return created
    }

    private fun handle(error: PlaybackException) {
        val decoding = error.errorCode in 4000..4999
        if (decoding && !softwareOnly) {
            // El decodificador de hardware puede fallar o estar ocupado: se reintenta una vez por software.
            Log.w("VideoRenderer", "Reintento con decodificador por software: ${error.errorCodeName}")
            softwareOnly = true
            player.release()
            player = open()
            return
        }
        onError(
            when {
                decoding -> "Este dispositivo no puede decodificar el video. Prueba con MP4 (H.264)."
                error.errorCode in 2000..2999 -> UNREADABLE
                else -> "No se pudo reproducir el video."
            },
        )
    }

    private fun ExoPlayer.applyMuted(muted: Boolean) {
        volume = if (muted) 0f else 1f
        // Sin la pista de audio se evita decodificarla para nada.
        trackSelectionParameters = trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, muted).build()
    }

    override fun setMuted(muted: Boolean) {
        this.muted = muted
        player.applyMuted(muted)
    }

    override fun setPlaying(playing: Boolean) {
        this.playing = playing
        if (playing && player.playbackState == Player.STATE_ENDED) player.seekTo(0)
        player.playWhenReady = playing
    }

    override fun release() {
        released = true
        player.release()
        stage.closeVideoInput()
    }
}
