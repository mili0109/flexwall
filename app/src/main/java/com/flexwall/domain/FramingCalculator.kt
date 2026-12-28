package com.flexwall.domain

import com.flexwall.domain.model.Framing
import com.flexwall.domain.model.ScaleMode
import kotlin.math.max
import kotlin.math.min

data class Placement(val left: Float, val top: Float, val width: Float, val height: Float)

/** Cálculo de encuadre compartido por la vista previa y el fondo real. */
object FramingCalculator {
    const val MIN_ZOOM = 0.5f
    const val MAX_ZOOM = 4f

    fun place(contentW: Float, contentH: Float, surfaceW: Float, surfaceH: Float, framing: Framing): Placement {
        if (contentW <= 0 || contentH <= 0 || surfaceW <= 0 || surfaceH <= 0) return Placement(0f, 0f, surfaceW, surfaceH)
        val sx = surfaceW / contentW
        val sy = surfaceH / contentH
        val scale = when (framing.scaleMode) {
            ScaleMode.STRETCH -> return Placement(0f, 0f, surfaceW, surfaceH)
            ScaleMode.FIT -> min(sx, sy)
            ScaleMode.FILL -> max(sx, sy)
            ScaleMode.CUSTOM -> max(sx, sy) * framing.zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        }
        val w = contentW * scale
        val h = contentH * scale
        return Placement(
            left = (surfaceW - w) * framing.positionX.coerceIn(0f, 1f),
            top = (surfaceH - h) * framing.positionY.coerceIn(0f, 1f),
            width = w,
            height = h,
        )
    }

    /** Devuelve el encuadre tras arrastrar (dx, dy) píxeles y aplicar un factor de zoom. */
    fun drag(
        framing: Framing, dx: Float, dy: Float, zoomBy: Float,
        contentW: Float, contentH: Float, surfaceW: Float, surfaceH: Float,
    ): Framing {
        val zoomed = if (framing.scaleMode == ScaleMode.CUSTOM) {
            framing.copy(zoom = (framing.zoom * zoomBy).coerceIn(MIN_ZOOM, MAX_ZOOM))
        } else framing
        val p = place(contentW, contentH, surfaceW, surfaceH, zoomed)
        return zoomed.copy(
            positionX = shift(zoomed.positionX, dx, surfaceW - p.width),
            positionY = shift(zoomed.positionY, dy, surfaceH - p.height),
        )
    }

    private fun shift(position: Float, delta: Float, slack: Float): Float =
        if (kotlin.math.abs(slack) < 1f) position else (position + delta / slack).coerceIn(0f, 1f)
}
