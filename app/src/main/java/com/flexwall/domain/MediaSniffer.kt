package com.flexwall.domain

import com.flexwall.domain.model.MediaType

data class SniffedMedia(val type: MediaType, val mimeType: String)

/** Identifica el formato por su cabecera real, no por la extensión. */
object MediaSniffer {
    const val HEADER_SIZE = 32

    fun sniff(b: ByteArray): SniffedMedia? = when {
        b.hasAt(0, 0xFF, 0xD8, 0xFF) -> SniffedMedia(MediaType.IMAGE, "image/jpeg")
        b.hasAt(0, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) -> SniffedMedia(MediaType.IMAGE, "image/png")
        b.asciiAt(0, "GIF87a") || b.asciiAt(0, "GIF89a") -> SniffedMedia(MediaType.GIF, "image/gif")
        b.asciiAt(0, "RIFF") && b.asciiAt(8, "WEBP") -> SniffedMedia(MediaType.IMAGE, "image/webp")
        b.asciiAt(4, "ftyp") && !isHeif(b) -> SniffedMedia(MediaType.VIDEO, "video/mp4")
        b.hasAt(0, 0x1A, 0x45, 0xDF, 0xA3) -> SniffedMedia(MediaType.VIDEO, "video/webm")
        else -> null
    }

    private fun isHeif(b: ByteArray) = listOf("heic", "heix", "mif1", "msf1", "avif").any { b.asciiAt(8, it) }

    private fun ByteArray.hasAt(offset: Int, vararg values: Int): Boolean =
        size >= offset + values.size && values.indices.all { this[offset + it] == values[it].toByte() }

    private fun ByteArray.asciiAt(offset: Int, text: String) = hasAt(offset, *text.map { it.code }.toIntArray())
}
