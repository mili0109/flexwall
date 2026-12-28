package com.flexwall

import com.flexwall.data.remote.parseServerUrl
import com.flexwall.domain.FramingCalculator
import com.flexwall.domain.MediaSniffer
import com.flexwall.domain.ProfileSelector
import com.flexwall.domain.model.Framing
import com.flexwall.domain.model.MediaType
import com.flexwall.domain.model.ProfileId
import com.flexwall.domain.model.ScaleMode
import com.flexwall.domain.model.ScreenProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainTest {
    private fun place(mode: ScaleMode, x: Float = .5f, zoom: Float = 1f) =
        FramingCalculator.place(200f, 100f, 100f, 100f, Framing(mode, zoom, x, .5f))

    @Test fun `ajustar muestra todo y centra`() = place(ScaleMode.FIT).run {
        assertEquals(100f, width, .01f); assertEquals(50f, height, .01f); assertEquals(25f, top, .01f)
    }

    @Test fun `rellenar cubre y la posicion elige el recorte`() {
        assertEquals(-50f, place(ScaleMode.FILL).left, .01f)
        assertEquals(0f, place(ScaleMode.FILL, 0f).left, .01f)
        assertEquals(-100f, place(ScaleMode.FILL, 1f).left, .01f)
    }

    @Test fun `estirar ignora la proporcion`() = place(ScaleMode.STRETCH).run {
        assertEquals(100f, width, .01f); assertEquals(100f, height, .01f)
    }

    @Test fun `el zoom personalizado se limita`() =
        assertEquals(200f * FramingCalculator.MAX_ZOOM, place(ScaleMode.CUSTOM, zoom = 99f).width, .01f)

    @Test fun `medidas vacias no producen valores infinitos`() =
        assertEquals(100f, FramingCalculator.place(0f, 0f, 100f, 100f, Framing()).width, .01f)

    @Test fun `arrastrar mueve el contenido lo mismo que el dedo`() {
        val before = Framing(ScaleMode.FILL)
        val after = FramingCalculator.drag(before, 20f, 0f, 1f, 200f, 100f, 100f, 100f)
        assertEquals(-30f, FramingCalculator.place(200f, 100f, 100f, 100f, after).left, .01f)
        val far = FramingCalculator.drag(before, 999f, 0f, 1f, 200f, 100f, 100f, 100f)
        assertEquals(0f, FramingCalculator.place(200f, 100f, 100f, 100f, far).left, .01f)
    }

    @Test fun `el perfil depende de la forma y no de la orientacion`() {
        assertEquals(ProfileId.COVER, ProfileSelector.roleFor(1080, 2400))
        assertEquals(ProfileId.COVER, ProfileSelector.roleFor(2400, 1080))
        assertEquals(ProfileId.MAIN, ProfileSelector.roleFor(2000, 2200))
        assertEquals(ProfileId.MAIN, ProfileSelector.roleFor(2200, 2000))
        assertEquals(ProfileId.COVER, ProfileSelector.roleFor(0, 0))
    }

    @Test fun `un perfil vacio usa el otro`() {
        val cover = ScreenProfile(ProfileId.COVER, "a")
        val main = ScreenProfile(ProfileId.MAIN, "b")
        assertEquals(main, ProfileSelector.effectiveProfile(ProfileId.MAIN, mapOf(cover.id to cover, main.id to main)))
        assertEquals(cover, ProfileSelector.effectiveProfile(ProfileId.MAIN, mapOf(cover.id to cover)))
        assertNull(ProfileSelector.effectiveProfile(ProfileId.MAIN, emptyMap()))
    }

    @Test fun `el formato se reconoce por la cabecera`() {
        assertEquals(MediaType.GIF, MediaSniffer.sniff("GIF89a....".toByteArray())?.type)
        assertEquals("video/mp4", MediaSniffer.sniff("\u0000\u0000\u0000\u0018ftypisom".toByteArray())?.mimeType)
        assertEquals("image/webp", MediaSniffer.sniff("RIFF1234WEBPVP8 ".toByteArray())?.mimeType)
        assertNull(MediaSniffer.sniff("\u0000\u0000\u0000\u0018ftypheic".toByteArray()))
        assertNull(MediaSniffer.sniff("<html>".toByteArray()))
        assertNull(MediaSniffer.sniff(ByteArray(0)))
    }

    @Test fun `la direccion del servidor asume https`() {
        assertTrue(parseServerUrl("api.ejemplo.com")!!.isHttps)
        assertEquals("http://10.0.2.2:3000/", parseServerUrl(" http://10.0.2.2:3000/ ").toString())
        assertNull(parseServerUrl("ftp://x"))
        assertNull(parseServerUrl("https://"))
    }
}
