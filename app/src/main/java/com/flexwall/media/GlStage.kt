package com.flexwall.media

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import com.flexwall.domain.FramingCalculator
import com.flexwall.domain.model.Framing
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Dibuja una textura (video o bitmap) en una Surface con el encuadre pedido.
 * Usar siempre OpenGL evita mezclar productores (CPU/EGL/códec) en la misma Surface, cosa que Android no permite,
 * y hace que video, GIF e imagen compartan exactamente el mismo encuadre.
 * Todos los métodos públicos se pueden llamar desde el hilo principal; GL vive en su propio hilo.
 */
class GlStage {
    private val thread = HandlerThread("flexwall-gl").apply { start() }
    private val handler = Handler(thread.looper)

    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var config: EGLConfig? = null
    private var idle: EGLSurface = EGL14.EGL_NO_SURFACE
    private var window: EGLSurface = EGL14.EGL_NO_SURFACE
    private var target: Surface? = null
    private var surfaceW = 0
    private var surfaceH = 0

    private var bitmapProgram = 0
    private var videoProgram = 0
    private var bitmapTexture = 0
    private var bitmapSize = 0L
    private var video: VideoInput? = null

    private var showing = Showing.NOTHING
    private var contentW = 0f
    private var contentH = 0f
    private var framing = Framing()
    private var minFrameNanos = 0L
    private var lastFrameNanos = 0L

    private enum class Showing { NOTHING, BITMAP, VIDEO }

    private class VideoInput(val textureId: Int, val texture: SurfaceTexture, val surface: Surface) {
        val matrix = FloatArray(16)
    }

    private val quad = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        .apply { put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); position(0) }

    fun attach(surface: Surface, width: Int, height: Int) = post {
        destroyWindow()
        target = surface
        surfaceW = width
        surfaceH = height
        ensureContext()
        createWindow()
        draw()
    }

    /** Bloquea hasta soltar la Surface: al volver, el sistema ya puede destruirla. */
    fun detach() {
        val done = CountDownLatch(1)
        if (!handler.post { guarded { destroyWindow(); target = null }; done.countDown() }) return
        done.await(1, TimeUnit.SECONDS)
    }

    fun setFraming(value: Framing) = post { framing = value; draw() }

    fun setMaxFps(fps: Int) = post { minFrameNanos = if (fps <= 0) 0 else 1_000_000_000L / fps }

    fun setVideoSize(width: Float, height: Float) = post {
        contentW = width
        contentH = height
        if (showing == Showing.VIDEO) draw()
    }

    /** Copia el bitmap a la GPU. [onUploaded] se ejecuta en el hilo GL cuando ya se puede reutilizar. */
    fun showBitmap(bitmap: Bitmap, onUploaded: () -> Unit = {}) {
        val posted = post {
            ensureContext()
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bitmapTexture)
            val size = bitmap.width.toLong() shl 32 or bitmap.height.toLong()
            if (size == bitmapSize) GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, bitmap)
            else GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
            bitmapSize = size
            contentW = bitmap.width.toFloat()
            contentH = bitmap.height.toFloat()
            showing = Showing.BITMAP
            draw()
            onUploaded()
        }
        if (!posted) onUploaded()
    }

    /** Crea la Surface donde escribirá el decodificador de video; se entrega en el hilo GL. */
    fun openVideoInput(onReady: (Surface) -> Unit) = post {
        ensureContext()
        closeVideo()
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        configureTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, ids[0])
        val texture = SurfaceTexture(ids[0])
        val input = VideoInput(ids[0], texture, Surface(texture))
        texture.setOnFrameAvailableListener({ guarded { onVideoFrame(input) } }, handler)
        video = input
        onReady(input.surface)
    }

    fun closeVideoInput() = post { closeVideo() }

    fun clear() = post { showing = Showing.NOTHING; draw() }

    fun release() {
        val done = CountDownLatch(1)
        handler.post {
            guarded {
                destroyWindow()
                closeVideo()
                if (display != EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                    EGL14.eglDestroySurface(display, idle)
                    EGL14.eglDestroyContext(display, context)
                    EGL14.eglReleaseThread()
                    display = EGL14.EGL_NO_DISPLAY
                }
            }
            done.countDown()
        }
        thread.quitSafely()
        done.await(1, TimeUnit.SECONDS)
    }

    private fun post(block: () -> Unit): Boolean = handler.post { guarded(block) }

    /** Un fallo de GL (p. ej. Surface destruida a mitad) no debe tumbar el proceso del fondo. */
    private inline fun guarded(block: () -> Unit) {
        try { block() } catch (e: RuntimeException) { Log.w(TAG, "Operación GL descartada", e) }
    }

    private fun onVideoFrame(input: VideoInput) {
        if (input !== video) return
        input.texture.updateTexImage()
        input.texture.getTransformMatrix(input.matrix)
        val first = showing != Showing.VIDEO
        showing = Showing.VIDEO
        val now = SystemClock.elapsedRealtimeNanos()
        // Tolerancia de 2 ms para no saltar fotogramas que llegan apenas antes de tiempo.
        if (!first && now - lastFrameNanos < minFrameNanos - 2_000_000) return
        lastFrameNanos = now
        draw()
    }

    private fun draw() {
        if (window == EGL14.EGL_NO_SURFACE) return
        GLES20.glViewport(0, 0, surfaceW, surfaceH)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        val input = video
        if (contentW > 0 && contentH > 0) {
            when {
                showing == Showing.BITMAP -> drawQuad(bitmapProgram, GLES20.GL_TEXTURE_2D, bitmapTexture, FLIP_Y)
                showing == Showing.VIDEO && input != null ->
                    drawQuad(videoProgram, GLES11Ext.GL_TEXTURE_EXTERNAL_OES, input.textureId, input.matrix)
            }
        }
        if (!EGL14.eglSwapBuffers(display, window)) Log.w(TAG, "eglSwapBuffers: ${EGL14.eglGetError()}")
    }

    private fun drawQuad(program: Int, textureTarget: Int, texture: Int, matrix: FloatArray) {
        val p = FramingCalculator.place(contentW, contentH, surfaceW.toFloat(), surfaceH.toFloat(), framing)
        // El viewport coloca el contenido; GL recorta solo lo que queda fuera de la superficie.
        GLES20.glViewport(
            p.left.roundToInt(), (surfaceH - p.top - p.height).roundToInt(), p.width.roundToInt(), p.height.roundToInt(),
        )
        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(textureTarget, texture)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uTexture"), 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uMatrix"), 1, false, matrix, 0)
        val position = GLES20.glGetAttribLocation(program, "aPosition")
        GLES20.glEnableVertexAttribArray(position)
        GLES20.glVertexAttribPointer(position, 2, GLES20.GL_FLOAT, false, 0, quad)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun ensureContext() {
        if (display != EGL14.EGL_NO_DISPLAY) return
        val d = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        check(EGL14.eglInitialize(d, version, 0, version, 1)) { "eglInitialize" }
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        val attributes = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE,
        )
        check(EGL14.eglChooseConfig(d, attributes, 0, configs, 0, 1, count, 0) && count[0] > 0) { "eglChooseConfig" }
        config = configs[0]
        context = EGL14.eglCreateContext(
            d, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0,
        )
        check(context != EGL14.EGL_NO_CONTEXT) { "eglCreateContext" }
        // Superficie de 1x1 para conservar las texturas mientras no hay ventana.
        idle = EGL14.eglCreatePbufferSurface(d, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
        check(EGL14.eglMakeCurrent(d, idle, idle, context)) { "eglMakeCurrent" }
        display = d
        bitmapProgram = buildProgram(FRAGMENT_2D)
        videoProgram = buildProgram(FRAGMENT_OES)
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        bitmapTexture = ids[0]
        configureTexture(GLES20.GL_TEXTURE_2D, bitmapTexture)
    }

    private fun createWindow() {
        val surface = target?.takeIf { it.isValid } ?: return
        val created = EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
        check(created != null && created != EGL14.EGL_NO_SURFACE) { "eglCreateWindowSurface ${EGL14.eglGetError()}" }
        window = created
        check(EGL14.eglMakeCurrent(display, window, window, context)) { "eglMakeCurrent" }
    }

    private fun destroyWindow() {
        if (window == EGL14.EGL_NO_SURFACE) return
        EGL14.eglMakeCurrent(display, idle, idle, context)
        EGL14.eglDestroySurface(display, window)
        window = EGL14.EGL_NO_SURFACE
    }

    private fun closeVideo() {
        val input = video ?: return
        video = null
        if (showing == Showing.VIDEO) showing = Showing.NOTHING
        input.surface.release()
        input.texture.release()
        GLES20.glDeleteTextures(1, intArrayOf(input.textureId), 0)
    }

    private fun configureTexture(textureTarget: Int, id: Int) {
        GLES20.glBindTexture(textureTarget, id)
        GLES20.glTexParameteri(textureTarget, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(textureTarget, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(textureTarget, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(textureTarget, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    }

    private fun buildProgram(fragment: String): Int {
        fun shader(type: Int, source: String) = GLES20.glCreateShader(type).also {
            GLES20.glShaderSource(it, source)
            GLES20.glCompileShader(it)
            val ok = IntArray(1)
            GLES20.glGetShaderiv(it, GLES20.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { GLES20.glGetShaderInfoLog(it) }
        }
        return GLES20.glCreateProgram().also {
            GLES20.glAttachShader(it, shader(GLES20.GL_VERTEX_SHADER, VERTEX))
            GLES20.glAttachShader(it, shader(GLES20.GL_FRAGMENT_SHADER, fragment))
            GLES20.glLinkProgram(it)
            val ok = IntArray(1)
            GLES20.glGetProgramiv(it, GLES20.GL_LINK_STATUS, ok, 0)
            check(ok[0] != 0) { GLES20.glGetProgramInfoLog(it) }
        }
    }

    private companion object {
        const val TAG = "GlStage"

        /** Los bitmaps empiezan por arriba y las texturas GL por abajo: v' = 1 - v. */
        val FLIP_Y = floatArrayOf(1f, 0f, 0f, 0f, 0f, -1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 1f)

        const val VERTEX = """
            attribute vec2 aPosition;
            uniform mat4 uMatrix;
            varying vec2 vTexture;
            void main() {
                gl_Position = vec4(aPosition, 0.0, 1.0);
                vTexture = (uMatrix * vec4(aPosition * 0.5 + 0.5, 0.0, 1.0)).xy;
            }"""
        const val FRAGMENT_2D = """
            precision mediump float;
            varying vec2 vTexture;
            uniform sampler2D uTexture;
            void main() { gl_FragColor = vec4(texture2D(uTexture, vTexture).rgb, 1.0); }"""
        const val FRAGMENT_OES = """#extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vTexture;
            uniform samplerExternalOES uTexture;
            void main() { gl_FragColor = vec4(texture2D(uTexture, vTexture).rgb, 1.0); }"""
    }
}
