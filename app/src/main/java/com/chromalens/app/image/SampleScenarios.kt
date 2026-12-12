package com.chromalens.app.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.chromalens.app.model.AmplifySettings
import com.chromalens.app.model.InspectionMode
import com.chromalens.app.model.InspectorState
import com.chromalens.app.model.LevelsSettings
import com.chromalens.app.model.LoadedImage
import com.chromalens.app.model.ToleranceSettings
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

enum class SampleScenario(
    val title: String,
    val tag: String,
    val summary: String,
    val whatToLookFor: String,
) {
    MOTTLING(
        "White-end diffusion mottling",
        "Levels 242-255",
        "Clean #FFFFFF on the left vs 1-5 step cloudy tint drift on the right.",
        "Organic cloudy patches and a vertical splice seam that are invisible on the original white canvas.",
    ),
    INPAINT(
        "Inpainting patch & noise mismatch",
        "Amplify 28x",
        "A smooth light studio backdrop with a feathered rectangular AI-inpainted patch.",
        "A rectangular region on the right with a subtly warmer tint and different grain than the surrounding backdrop.",
    ),
    TEXT_HALO(
        "Edited receipt / text halo",
        "Tolerance map",
        "Clean digital typography except one regenerated total line with a faint off-white halo.",
        "Sky-blue and amber halos hugging only the forged total amount while genuine lines stay crisp #FFFFFF.",
    ),
    SHADOW_DRIFT(
        "Dark backdrop shadow blotches",
        "Levels 0-20",
        "Near-black studio background (#0A0A0A) with wavy diffusion color blotches in the shadows.",
        "Low-frequency green/magenta waves in the dark background when stretching the 0-20 shadow window.",
    );

    fun applyRecommended(state: InspectorState): InspectorState = when (this) {
        MOTTLING -> state.copy(mode = InspectionMode.LEVELS, levels = LevelsSettings(242, 255))
        INPAINT -> state.copy(mode = InspectionMode.AMPLIFY, amplify = AmplifySettings(0xFFF4F4F2.toInt(), 28))
        TEXT_HALO -> state.copy(mode = InspectionMode.TOLERANCE, tolerance = ToleranceSettings(0xFFFFFFFF.toInt(), 3, 10))
        SHADOW_DRIFT -> state.copy(mode = InspectionMode.LEVELS, levels = LevelsSettings(0, 20))
    }
}

private const val W = 960
private const val H = 720

private fun fract(v: Double) = v - floor(v)
private fun argb(r: Int, g: Int, b: Int) =
    (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

/** Generates synthetic specimens with subtle 1-5 step artifacts for practicing each mode. */
object SampleGenerator {
    fun generate(scenario: SampleScenario): LoadedImage {
        val bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val name = when (scenario) {
            SampleScenario.MOTTLING -> mottling(bitmap, canvas).let { "sample-mottling-test.png" }
            SampleScenario.INPAINT -> inpaint(bitmap, canvas).let { "sample-inpaint-patch.png" }
            SampleScenario.TEXT_HALO -> textHalo(bitmap, canvas).let { "sample-edited-receipt.png" }
            SampleScenario.SHADOW_DRIFT -> shadowDrift(bitmap, canvas).let { "sample-shadow-drift.png" }
        }
        return ImageDecoding.fromBitmap(bitmap, name)
    }

    private fun caption(canvas: Canvas, text: String, y: Float, color: Int = 0xFF6B6F76.toInt()) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, 500, false)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(text, W / 2f, y, paint)
    }

    private fun fillPixels(bitmap: Bitmap, fn: (x: Int, y: Int, current: Int) -> Int) {
        val px = IntArray(W * H)
        bitmap.getPixels(px, 0, W, 0, 0, W, H)
        for (y in 0 until H) for (x in 0 until W) {
            val i = y * W + x
            px[i] = fn(x, y, px[i])
        }
        bitmap.setPixels(px, 0, W, 0, 0, W, H)
    }

    private fun mottling(bitmap: Bitmap, canvas: Canvas) {
        canvas.drawColor(0xFFFFFFFF.toInt())
        fillPixels(bitmap) { x, y, c ->
            when {
                x > W * 0.34 -> {
                    val wave1 = sin(x * 0.022 + y * 0.017) * cos(y * 0.019 - x * 0.011)
                    val wave2 = sin(x * 0.071 - y * 0.053) * 0.5
                    val grain = (fract(sin(x * 12.9898 + y * 78.233) * 43758.5453) - 0.5) * 2
                    val rD = max(0, (1.6 + wave1 * 2.1 + grain * 0.8).roundToInt())
                    val gD = max(0, (1.1 + wave2 * 1.8 + grain * 0.7).roundToInt())
                    val bD = max(0, (2.4 - wave1 * 1.9 + wave2 * 1.4 + grain * 0.9).roundToInt())
                    argb(255 - rD, 255 - gD, 255 - bD)
                }
                x > W * 0.335 -> argb(253, 254, 252)
                else -> c
            }
        }
        canvas.save()
        canvas.translate(W / 2f, H / 2f)
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(0f, 118f, 175f, 0x241F1E1C, 0x001F1E1C, Shader.TileMode.CLAMP)
        }
        canvas.drawOval(RectF(-175f, 90f, 175f, 146f), shadow)
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                -90f, -110f, 95f, 110f,
                intArrayOf(0xFF6BA8D9.toInt(), 0xFF3071A1.toInt(), 0xFF1E5780.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(RectF(-84f, -104f, 84f, 108f), 52f, 52f, body)
        canvas.drawRoundRect(RectF(-58f, -84f, -34f, 76f), 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x3DFFFFFF })
        canvas.restore()
        caption(canvas, "Left: clean #FFFFFF   |   Right: 1-5 step diffusion mottling", H / 2f + 188f)
    }

    private fun inpaint(bitmap: Bitmap, canvas: Canvas) {
        val left = 510; val right = 790; val top = 180; val bottom = 460; val feather = 26.0
        fillPixels(bitmap) { x, y, _ ->
            val baseNoise = ((fract(sin(x * 19.19 + y * 47.73) * 43758.5453) - 0.5) * 1.6).roundToInt()
            var r = 244 + baseNoise
            var g = 244 + baseNoise
            var b = 242 + baseNoise
            val dx = max(max(left - x, 0), x - right).toDouble()
            val dy = max(max(top - y, 0), y - bottom).toDouble()
            val edge = hypot(dx, dy)
            if (edge < feather) {
                val w = 1 - edge / feather
                val swirl = sin(x * 0.045 + y * 0.032) * cos(y * 0.041 - x * 0.025)
                val grain = (fract(sin(x * 91.3 + y * 13.7) * 29183.12) - 0.5) * 4.5
                r += ((2.6 + swirl * 1.8 + grain) * w).roundToInt()
                g += ((0.8 - swirl * 1.4 + grain * 0.7) * w).roundToInt()
                b += ((-2.4 + swirl * 2.1 + grain) * w).roundToInt()
            }
            argb(r, g, b)
        }
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = 0xFF1F1E1C.toInt(); canvas.drawRoundRect(RectF(140f, 170f, 400f, 490f), 12f, 12f, p)
        p.color = 0xFF3071A1.toInt(); canvas.drawRoundRect(RectF(160f, 190f, 380f, 470f), 6f, 6f, p)
        p.color = 0xFFF0F8FE.toInt(); canvas.drawCircle(270f, 330f, 58f, p)
        caption(canvas, "Look right of the frame: feathered AI object-removal patch (+2R / -2B)", 620f)
    }

    private fun textHalo(bitmap: Bitmap, canvas: Canvas) {
        canvas.drawColor(0xFFFFFFFF.toInt())
        fillPixels(bitmap) { x, y, c ->
            if (y !in 415 until 495 || x !in 210 until 750) return@fillPixels c
            val dist = hypot((x - 480) / 260.0, (y - 455) / 36.0)
            if (dist >= 1) return@fillPixels c
            val falloff = (1 - dist) * (1 - dist)
            val wave = sin(x * 0.08 + y * 0.06) * 0.5 + 0.5
            argb(
                255 - ((2 + wave * 3) * falloff).roundToInt(),
                255 - ((1 + (1 - wave) * 2.5) * falloff).roundToInt(),
                255 - ((3 + wave * 3.5) * falloff).roundToInt(),
            )
        }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = 0xFFDAD6CD.toInt() }
        canvas.drawRect(200f, 120f, 760f, 560f, stroke)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1F1E1C.toInt(); textSize = 24f; typeface = Typeface.create(Typeface.DEFAULT, 700, false)
        }
        canvas.drawText("STUDIO SUPPLY CO.", 240f, 180f, text)
        text.apply { color = 0xFF6B6F76.toInt(); textSize = 15f; typeface = Typeface.MONOSPACE }
        canvas.drawText("RECEIPT #4091-B   2026-11-30", 240f, 212f, text)
        stroke.color = 0xFFE5E2DA.toInt(); stroke.strokeWidth = 1f
        canvas.drawLine(240f, 236f, 720f, 236f, stroke)
        text.apply { color = 0xFF1F1E1C.toInt(); textSize = 18f }
        listOf("Optical Loupe 10x" to "\$42.00", "Archival Paper Pack" to "\$18.50", "Calibration Target" to "\$29.00")
            .forEachIndexed { i, (label, price) ->
                val y = 284f + i * 42
                text.textAlign = Paint.Align.LEFT; canvas.drawText(label, 240f, y, text)
                text.textAlign = Paint.Align.RIGHT; canvas.drawText(price, 720f, y, text)
            }
        stroke.color = 0xFF1F1E1C.toInt()
        canvas.drawLine(240f, 412f, 720f, 412f, stroke)
        text.apply { textSize = 22f; typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) }
        text.textAlign = Paint.Align.LEFT; canvas.drawText("TOTAL PAID", 240f, 462f, text)
        text.textAlign = Paint.Align.RIGHT; canvas.drawText("\$890.50", 720f, 462f, text)
        caption(canvas, "Genuine lines sit on pure #FFFFFF; the edited total has a 2-5 step halo", 620f)
    }

    private fun shadowDrift(bitmap: Bitmap, canvas: Canvas) {
        canvas.drawColor(0xFF0A0A0A.toInt())
        fillPixels(bitmap) { x, y, c ->
            if (x <= W * 0.48) return@fillPixels c
            val w1 = sin(x * 0.018 + y * 0.024) * cos(y * 0.016 - x * 0.014)
            val w2 = sin(x * 0.055 - y * 0.042)
            argb(
                max(0, (10 + w1 * 4.2 + w2 * 1.5).roundToInt()),
                max(0, (10 - w1 * 2.5 + w2 * 3.0).roundToInt()),
                max(0, (10 + w1 * 3.5 - w2 * 2.4).roundToInt()),
            )
        }
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 8f; color = 0xFF6BA8D9.toInt()
        }
        canvas.drawCircle(W / 2f, H / 2f - 20f, 96f, ring)
        caption(canvas, "Left: clean #0A0A0A shadow   |   Right: 1-5 step dark diffusion blotches", 620f, 0xFF8EC4F1.toInt())
    }
}

