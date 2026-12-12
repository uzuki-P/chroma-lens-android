package com.chromalens.app.image

import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Paint
import com.chromalens.app.model.InspectionMode
import com.chromalens.app.model.InspectorState
import com.chromalens.app.model.LoadedImage
import com.chromalens.app.model.OverlayBlend
import com.chromalens.app.model.SampledPixel
import com.chromalens.app.model.ToleranceStats
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Tolerance map palette, matching the web app. */
object TolerancePalette {
    const val EXACT = 0xFFF0F8FE.toInt()
    const val TINY = 0xFF4C93C9.toInt()
    const val MILD = 0xFFE0A23A.toInt()
    const val LARGE = 0xFFC23B3B.toInt()
}

object InspectionRenderer {
    private val workers = Runtime.getRuntime().availableProcessors().coerceIn(1, 8)

    /**
     * Renders the active inspection filter into [out] (same size as the image).
     * Returns tolerance statistics in tolerance mode, otherwise null.
     */
    suspend fun render(image: LoadedImage, state: InspectorState, out: IntArray): ToleranceStats? {
        val src = image.pixels
        return when (state.mode) {
            InspectionMode.LEVELS -> {
                val low = state.levels.low.coerceIn(0, 254)
                val high = state.levels.high.coerceIn(low + 1, 255)
                val span = 255f / (high - low)
                val lut = IntArray(256) { i ->
                    when {
                        i <= low -> 0
                        i >= high -> 255
                        else -> ((i - low) * span).roundToInt()
                    }
                }
                parallelRows(image) { start, end ->
                    for (i in start until end) {
                        val c = src[i]
                        out[i] = (c and -0x1000000) or
                            (lut[(c shr 16) and 0xFF] shl 16) or
                            (lut[(c shr 8) and 0xFF] shl 8) or
                            lut[c and 0xFF]
                    }
                    null
                }
                null
            }

            InspectionMode.TOLERANCE -> {
                val ref = state.tolerance.refColor
                val rr = (ref shr 16) and 0xFF
                val rg = (ref shr 8) and 0xFF
                val rb = ref and 0xFF
                val tinyMax = max(1, state.tolerance.tinyMax)
                val mildMax = max(tinyMax + 1, state.tolerance.mildMax)
                val counts = parallelRows(image) { start, end ->
                    val local = LongArray(4)
                    for (i in start until end) {
                        val c = src[i]
                        val dr = abs(((c shr 16) and 0xFF) - rr)
                        val dg = abs(((c shr 8) and 0xFF) - rg)
                        val db = abs((c and 0xFF) - rb)
                        val delta = max(dr, max(dg, db))
                        val (bucket, color) = when {
                            delta == 0 -> 0 to TolerancePalette.EXACT
                            delta <= tinyMax -> 1 to TolerancePalette.TINY
                            delta <= mildMax -> 2 to TolerancePalette.MILD
                            else -> 3 to TolerancePalette.LARGE
                        }
                        local[bucket]++
                        out[i] = (c and -0x1000000) or (color and 0xFFFFFF)
                    }
                    local
                }
                val total = LongArray(4)
                counts.forEach { arr -> arr.forEachIndexed { idx, v -> total[idx] += v } }
                val n = src.size.toFloat()
                ToleranceStats(
                    exactPct = total[0] / n * 100f,
                    tinyPct = total[1] / n * 100f,
                    mildPct = total[2] / n * 100f,
                    largePct = total[3] / n * 100f,
                )
            }

            InspectionMode.AMPLIFY -> {
                val ref = state.amplify.refColor
                val rr = (ref shr 16) and 0xFF
                val rg = (ref shr 8) and 0xFF
                val rb = ref and 0xFF
                val gain = max(1, state.amplify.gain)
                parallelRows(image) { start, end ->
                    for (i in start until end) {
                        val c = src[i]
                        val dr = min(255, abs(((c shr 16) and 0xFF) - rr) * gain)
                        val dg = min(255, abs(((c shr 8) and 0xFF) - rg) * gain)
                        val db = min(255, abs((c and 0xFF) - rb) * gain)
                        out[i] = (c and -0x1000000) or (dr shl 16) or (dg shl 8) or db
                    }
                    null
                }
                null
            }

            InspectionMode.OVERLAY -> {
                val bitmap = image.bitmap.copy(android.graphics.Bitmap.Config.ARGB_8888, true)
                val canvas = Canvas(bitmap)
                val paint = Paint().apply {
                    color = state.overlay.color
                    alpha = (state.overlay.opacity.coerceIn(0f, 1f) * 255).roundToInt()
                    blendMode = state.overlay.blend.toBlendMode()
                }
                canvas.drawRect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), paint)
                bitmap.getPixels(out, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                bitmap.recycle()
                null
            }
        }
    }

    private suspend fun <T> parallelRows(
        image: LoadedImage,
        block: (start: Int, end: Int) -> T,
    ): List<T> = coroutineScope {
        val rowsPerChunk = (image.height + workers - 1) / workers
        (0 until workers).mapNotNull { w ->
            val rowStart = w * rowsPerChunk
            if (rowStart >= image.height) return@mapNotNull null
            val rowEnd = min(image.height, rowStart + rowsPerChunk)
            async {
                ensureActive()
                block(rowStart * image.width, rowEnd * image.width)
            }
        }.awaitAll()
    }

    fun sample(image: LoadedImage, x: Float, y: Float, refColor: Int): SampledPixel? {
        val px = x.toInt()
        val py = y.toInt()
        if (x < 0 || y < 0 || px >= image.width || py >= image.height) return null
        val c = image.pixels[py * image.width + px]
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        val delta = max(
            abs(r - ((refColor shr 16) and 0xFF)),
            max(abs(g - ((refColor shr 8) and 0xFF)), abs(b - (refColor and 0xFF))),
        )
        val lum = (0.2126 * r + 0.7152 * g + 0.0722 * b).roundToInt()
        return SampledPixel(px, py, c, lum, delta)
    }
}

private fun OverlayBlend.toBlendMode(): BlendMode = when (this) {
    OverlayBlend.COLOR_BURN -> BlendMode.COLOR_BURN
    OverlayBlend.MULTIPLY -> BlendMode.MULTIPLY
    OverlayBlend.DIFFERENCE -> BlendMode.DIFFERENCE
    OverlayBlend.EXCLUSION -> BlendMode.EXCLUSION
    OverlayBlend.NORMAL -> BlendMode.SRC_OVER
}
