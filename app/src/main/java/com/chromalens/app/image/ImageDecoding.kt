package com.chromalens.app.image

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.net.Uri
import com.chromalens.app.model.LoadedImage
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.roundToInt

/** Caps the longest edge so phones stay responsive, matching the web app's 4096px limit. */
const val MAX_EDGE = 4096

object ImageDecoding {
    fun fromUri(resolver: ContentResolver, uri: Uri, name: String): LoadedImage =
        decode(ImageDecoder.createSource(resolver, uri), name)

    fun fromBytes(bytes: ByteArray, name: String): LoadedImage =
        decode(ImageDecoder.createSource(ByteBuffer.wrap(bytes)), name)

    fun fromBitmap(bitmap: Bitmap, name: String): LoadedImage {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return LoadedImage(name, bitmap, pixels)
    }

    private fun decode(source: ImageDecoder.Source, name: String): LoadedImage {
        val bitmap = try {
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
                // Analyze pixels in sRGB so hex values match what the web inspector reports.
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
                val w = info.size.width
                val h = info.size.height
                val longest = max(w, h)
                if (longest > MAX_EDGE) {
                    val scale = MAX_EDGE.toFloat() / longest
                    decoder.setTargetSize(
                        max(1, (w * scale).roundToInt()),
                        max(1, (h * scale).roundToInt()),
                    )
                }
            }
        } catch (e: Exception) {
            throw IllegalStateException("Could not decode that image.", e)
        }
        val argb = if (bitmap.config == Bitmap.Config.ARGB_8888) bitmap
        else bitmap.copy(Bitmap.Config.ARGB_8888, false).also { bitmap.recycle() }
        return fromBitmap(argb, name)
    }
}
