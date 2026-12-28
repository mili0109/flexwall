package com.flexwall.media

import android.content.Context
import android.net.Uri
import android.view.Surface
import com.flexwall.domain.model.Framing
import com.flexwall.domain.model.MediaType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/** Une superficie, medio y encuadre. Lo usan igual la vista previa y el servicio de fondo. */
class MediaPlayback(private val context: Context, private val onError: (String?) -> Unit) {
    private data class Loaded(val uri: Uri, val type: MediaType, val options: PlaybackOptions)

    private val stage = GlStage()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wanted: Loaded? = null
    private var renderer: MediaRenderer? = null
    private var playing = true

    fun attachSurface(surface: Surface, width: Int, height: Int) = stage.attach(surface, width, height)
    fun detachSurface() = stage.detach()
    fun setFraming(framing: Framing) { stage.setFraming(framing) }
    fun setMaxFps(fps: Int) { stage.setMaxFps(fps) }

    /** Carga el medio; si solo cambia el silencio no reinicia la reproducción. */
    fun load(uri: Uri, type: MediaType, options: PlaybackOptions) {
        val next = Loaded(uri, type, options)
        val current = wanted
        wanted = next
        if (renderer != null && current != null && current.copy(options = current.options.copy(muted = options.muted)) == next) {
            if (current.options.muted != options.muted) renderer?.setMuted(options.muted)
            return
        }
        start(next)
    }

    private fun start(media: Loaded) {
        renderer?.release()
        onError(null)
        renderer = when (media.type) {
            MediaType.VIDEO -> VideoRenderer(context, media.uri, stage, media.options, onError)
            MediaType.GIF -> GifRenderer(context, media.uri, stage, scope, media.options, onError)
            MediaType.IMAGE -> ImageRenderer(context, media.uri, stage, scope, media.options, onError)
        }.also { it.setPlaying(playing) }
    }

    fun unload() {
        wanted = null
        renderer?.release()
        renderer = null
        stage.clear()
    }

    fun setPlaying(value: Boolean) {
        playing = value
        if (value && renderer == null) wanted?.let(::start) else renderer?.setPlaying(value)
    }

    /** Libera el decodificador pero recuerda el medio: [setPlaying] lo vuelve a crear. */
    fun suspendDecoder() {
        if (wanted?.type != MediaType.VIDEO) return
        renderer?.release()
        renderer = null
    }

    fun release() {
        renderer?.release()
        renderer = null
        scope.cancel()
        stage.release()
    }
}
