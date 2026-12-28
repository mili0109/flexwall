package com.flexwall.media

import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

private const val ASSET_PREFIX = "file:///android_asset/"

/** Fuente de ImageDecoder para archivos propios, del usuario (SAF) o incluidos en el APK. */
fun imageSource(context: Context, uri: Uri): ImageDecoder.Source {
    val text = uri.toString()
    return when {
        text.startsWith(ASSET_PREFIX) -> ImageDecoder.createSource(context.assets, text.removePrefix(ASSET_PREFIX))
        uri.scheme == "file" -> ImageDecoder.createSource(File(requireNotNull(uri.path)))
        else -> ImageDecoder.createSource(context.contentResolver, uri)
    }
}

/** Reduce durante la decodificación para que el bitmap nunca supere [maxSide]. */
fun ImageDecoder.limitTo(info: ImageDecoder.ImageInfo, maxSide: Int) {
    val largest = max(info.size.width, info.size.height)
    if (largest > maxSide) {
        val k = maxSide.toFloat() / largest
        setTargetSize(max(1, (info.size.width * k).roundToInt()), max(1, (info.size.height * k).roundToInt()))
    }
}
