package com.chromalens.app.model

import android.graphics.Bitmap

enum class InspectionMode(val label: String) {
    LEVELS("Levels"),
    TOLERANCE("Tolerance"),
    AMPLIFY("Amplify"),
    OVERLAY("Overlay"),
}

enum class OverlayBlend(val label: String) {
    COLOR_BURN("Color burn"),
    MULTIPLY("Multiply"),
    DIFFERENCE("Difference"),
    EXCLUSION("Exclusion"),
    NORMAL("Normal"),
}

data class OverlaySettings(
    val color: Int = 0xFF3071A1.toInt(),
    val opacity: Float = 0.65f,
    val blend: OverlayBlend = OverlayBlend.COLOR_BURN,
)

data class LevelsSettings(val low: Int = 242, val high: Int = 255)

data class ToleranceSettings(
    val refColor: Int = 0xFFFFFFFF.toInt(),
    val tinyMax: Int = 3,
    val mildMax: Int = 10,
)

data class AmplifySettings(val refColor: Int = 0xFFFFFFFF.toInt(), val gain: Int = 20)

data class InspectorState(
    val mode: InspectionMode = InspectionMode.LEVELS,
    val overlay: OverlaySettings = OverlaySettings(),
    val levels: LevelsSettings = LevelsSettings(),
    val tolerance: ToleranceSettings = ToleranceSettings(),
    val amplify: AmplifySettings = AmplifySettings(),
) {
    val activeRefColor: Int
        get() = when (mode) {
            InspectionMode.TOLERANCE -> tolerance.refColor
            InspectionMode.AMPLIFY -> amplify.refColor
            else -> 0xFFFFFFFF.toInt()
        }

    fun resetCurrentMode(): InspectorState = when (mode) {
        InspectionMode.OVERLAY -> copy(overlay = OverlaySettings())
        InspectionMode.LEVELS -> copy(levels = LevelsSettings())
        InspectionMode.TOLERANCE -> copy(tolerance = ToleranceSettings())
        InspectionMode.AMPLIFY -> copy(amplify = AmplifySettings())
    }
}

data class SampledPixel(
    val x: Int,
    val y: Int,
    val color: Int,
    val luminance: Int,
    val deltaFromRef: Int,
) {
    val r: Int get() = (color shr 16) and 0xFF
    val g: Int get() = (color shr 8) and 0xFF
    val b: Int get() = color and 0xFF
    val hex: String get() = color.toHex()
}

data class ToleranceStats(
    val exactPct: Float,
    val tinyPct: Float,
    val mildPct: Float,
    val largePct: Float,
)

/** A decoded image: the display bitmap plus its raw ARGB pixels for analysis. */
class LoadedImage(
    val name: String,
    val bitmap: Bitmap,
    val pixels: IntArray,
) {
    val width: Int get() = bitmap.width
    val height: Int get() = bitmap.height
}

fun Int.toHex(): String = "#%06X".format(this and 0xFFFFFF)

fun parseHexColor(input: String): Int? {
    val cleaned = input.trim().removePrefix("#")
    val full = when (cleaned.length) {
        3 -> cleaned.map { "$it$it" }.joinToString("")
        6 -> cleaned
        else -> return null
    }
    return full.toLongOrNull(16)?.let { (0xFF000000 or it).toInt() }
}
