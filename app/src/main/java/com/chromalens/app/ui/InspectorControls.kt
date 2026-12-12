package com.chromalens.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chromalens.app.image.SampleScenario
import com.chromalens.app.image.TolerancePalette
import com.chromalens.app.model.InspectionMode
import com.chromalens.app.model.InspectorState
import com.chromalens.app.model.LevelsSettings
import com.chromalens.app.model.LoadedImage
import com.chromalens.app.model.OverlayBlend
import com.chromalens.app.model.SampledPixel
import com.chromalens.app.model.ToleranceStats
import com.chromalens.app.model.toHex
import kotlin.math.roundToInt

private val OVERLAY_PRESETS = listOf(
    0xFF3071A1, 0xFF1F1E1C, 0xFFE2664B, 0xFFE0A23A, 0xFF6E8A6A, 0xFFC23B3B, 0xFF7C3AED, 0xFF0EA5E9,
).map { it.toInt() }

private val REF_PRESETS = listOf(
    0xFFFFFFFF, 0xFFF4F4F2, 0xFFFAFAFA, 0xFFF3F1EC, 0xFF0A0A0A, 0xFF000000, 0xFF808080,
).map { it.toInt() }

private data class LevelPreset(val label: String, val low: Int, val high: Int)

private val LEVEL_PRESETS = listOf(
    LevelPreset("White 242-255", 242, 255),
    LevelPreset("Near 230-255", 230, 255),
    LevelPreset("High 205-255", 205, 255),
    LevelPreset("Shadows 0-20", 0, 20),
)

private val GAIN_PRESETS = listOf(8, 16, 28, 44)

val MODE_CLUES = mapOf(
    InspectionMode.LEVELS to "Flat digital white stays solid. AI diffusion often reveals cloudy blotches, faint halos around text, or soft splice lines.",
    InspectionMode.TOLERANCE to "Sample the background first. Organic sky-blue (1-3) and amber (4-10) islands on a flat backdrop signal tint drift.",
    InspectionMode.AMPLIFY to "Exact matches turn pure black. Bright colored noise reveals tint direction; rectangular texture shifts point to local inpainting.",
    InspectionMode.OVERLAY to "Color burn and Difference exaggerate subtle luminance waves while keeping the original subject recognizable.",
)

private fun InspectionMode.title() = when (this) {
    InspectionMode.OVERLAY -> "Color overlay"
    InspectionMode.LEVELS -> "Levels stretch"
    InspectionMode.TOLERANCE -> "Tolerance map"
    InspectionMode.AMPLIFY -> "Amplified difference"
}

private fun InspectionMode.subtitle() = when (this) {
    InspectionMode.OVERLAY -> "Blend a solid tint to separate faint background shifts."
    InspectionMode.LEVELS -> "Stretch a narrow tonal window across 0-255."
    InspectionMode.TOLERANCE -> "Map max RGB channel drift from a reference tone."
    InspectionMode.AMPLIFY -> "Multiply abs(pixel - ref) by gain to expose micro-tint."
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InspectorControls(
    image: LoadedImage?,
    state: InspectorState,
    onStateChange: ((InspectorState) -> InspectorState) -> Unit,
    pixel: SampledPixel?,
    toleranceStats: ToleranceStats?,
    eyedropperActive: Boolean,
    scenario: SampleScenario?,
    onToggleEyedropper: () -> Unit,
    onOpenGuide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pickerFor by remember { mutableStateOf<String?>(null) }

    Column(modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        scenario?.let {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(it.title, style = MaterialTheme.typography.titleSmall)
                    Text(it.whatToLookFor, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(state.mode.title(), style = MaterialTheme.typography.titleLarge)
                Text(state.mode.subtitle(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilledTonalIconButton(onClick = { onStateChange { it.resetCurrentMode() } }) {
                Icon(Icons.Default.RestartAlt, contentDescription = "Reset mode settings")
            }
        }

        when (state.mode) {
            InspectionMode.OVERLAY -> {
                Labeled("Blend mode") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OverlayBlend.entries.forEach { blend ->
                            FilterChip(
                                selected = state.overlay.blend == blend,
                                onClick = { onStateChange { it.copy(overlay = it.overlay.copy(blend = blend)) } },
                                label = { Text(blend.label) },
                            )
                        }
                    }
                }
                ColorRow("Overlay color", state.overlay.color) { pickerFor = "overlay" }
                Labeled("Opacity", "${(state.overlay.opacity * 100).roundToInt()}%") {
                    Slider(
                        value = state.overlay.opacity,
                        onValueChange = { v -> onStateChange { it.copy(overlay = it.overlay.copy(opacity = v)) } },
                    )
                }
            }

            InspectionMode.LEVELS -> {
                Labeled("Tonal window", "${state.levels.low} - ${state.levels.high}") {
                    RangeSlider(
                        value = state.levels.low.toFloat()..state.levels.high.toFloat(),
                        onValueChange = { range ->
                            val low = minOf(range.start.roundToInt(), range.endInclusive.roundToInt() - 1).coerceIn(0, 254)
                            val high = maxOf(range.endInclusive.roundToInt(), low + 1).coerceIn(1, 255)
                            onStateChange { it.copy(levels = LevelsSettings(low, high)) }
                        },
                        valueRange = 0f..255f,
                    )
                    TonalWindowBar(state.levels.low, state.levels.high)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LEVEL_PRESETS.forEach { preset ->
                        ToggleButton(
                            checked = state.levels.low == preset.low && state.levels.high == preset.high,
                            onCheckedChange = { onStateChange { it.copy(levels = LevelsSettings(preset.low, preset.high)) } },
                        ) { Text(preset.label, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium) }
                    }
                }
            }

            InspectionMode.TOLERANCE -> {
                ColorRow("Reference color", state.tolerance.refColor, eyedropperActive, onToggleEyedropper) { pickerFor = "tolerance" }
                Labeled(
                    "Drift thresholds",
                    "1-${state.tolerance.tinyMax} / ${state.tolerance.tinyMax + 1}-${state.tolerance.mildMax}",
                ) {
                    RangeSlider(
                        value = state.tolerance.tinyMax.toFloat()..state.tolerance.mildMax.toFloat(),
                        onValueChange = { range ->
                            val tiny = minOf(range.start.roundToInt(), range.endInclusive.roundToInt() - 1).coerceAtLeast(1)
                            val mild = maxOf(range.endInclusive.roundToInt(), tiny + 1)
                            onStateChange { it.copy(tolerance = it.tolerance.copy(tinyMax = tiny, mildMax = mild)) }
                        },
                        valueRange = 1f..40f,
                    )
                }
                ToleranceLegend(state, toleranceStats)
            }

            InspectionMode.AMPLIFY -> {
                ColorRow("Reference color", state.amplify.refColor, eyedropperActive, onToggleEyedropper) { pickerFor = "amplify" }
                Labeled("Gain multiplier", "${state.amplify.gain}x") {
                    Slider(
                        value = state.amplify.gain.toFloat(),
                        onValueChange = { v -> onStateChange { it.copy(amplify = it.amplify.copy(gain = v.roundToInt())) } },
                        valueRange = 1f..64f,
                    )
                }
                ConnectedChoiceRow(
                    options = GAIN_PRESETS,
                    selected = state.amplify.gain,
                    label = { "${it}x" },
                    onSelect = { gain -> onStateChange { it.copy(amplify = it.amplify.copy(gain = gain)) } },
                )
            }
        }

        HorizontalDivider()

        // Loupe and pixel readout
        Text("Optical loupe", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            PixelLoupe(image, pixel)
            if (pixel != null) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ColorSwatch(pixel.color)
                        Text(pixel.hex, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        Text("d=${pixel.deltaFromRef}", fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    ChannelBar("R", pixel.r, Color(0xFFC23B3B))
                    ChannelBar("G", pixel.g, Color(0xFF6E8A6A))
                    ChannelBar("B", pixel.b, Color(0xFF3071A1))
                    Text("x ${pixel.x}, y ${pixel.y} · L ${pixel.luminance}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Text(
                    "Tap the image, or turn on Pick and drag across it, to read exact RGB values and channel drift.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (pixel != null && state.mode != InspectionMode.LEVELS) {
            OutlinedButton(
                onClick = {
                    onStateChange {
                        when (it.mode) {
                            InspectionMode.TOLERANCE -> it.copy(tolerance = it.tolerance.copy(refColor = pixel.color))
                            InspectionMode.AMPLIFY -> it.copy(amplify = it.amplify.copy(refColor = pixel.color))
                            InspectionMode.OVERLAY -> it.copy(overlay = it.overlay.copy(color = pixel.color))
                            else -> it
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (state.mode == InspectionMode.OVERLAY) "Use ${pixel.hex} as overlay" else "Set ${pixel.hex} as reference")
            }
        }

        HorizontalDivider()

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("What to look for", style = MaterialTheme.typography.titleSmall)
                Text(MODE_CLUES.getValue(state.mode), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = onOpenGuide, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, null, Modifier.padding(end = 8.dp))
                    Text("Open artifact field guide")
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    pickerFor?.let { target ->
        val (title, initial, presets) = when (target) {
            "overlay" -> Triple("Overlay color", state.overlay.color, OVERLAY_PRESETS)
            "tolerance" -> Triple("Reference color", state.tolerance.refColor, REF_PRESETS)
            else -> Triple("Reference color", state.amplify.refColor, REF_PRESETS)
        }
        ColorPickerDialog(
            title = title,
            initial = initial,
            presets = presets,
            onDismiss = { pickerFor = null },
            onConfirm = { color ->
                onStateChange {
                    when (target) {
                        "overlay" -> it.copy(overlay = it.overlay.copy(color = color))
                        "tolerance" -> it.copy(tolerance = it.tolerance.copy(refColor = color))
                        else -> it.copy(amplify = it.amplify.copy(refColor = color))
                    }
                }
                pickerFor = null
            },
        )
    }
}

@Composable
private fun Labeled(label: String, value: String? = null, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            value?.let { Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        content()
    }
}

@Composable
private fun ColorRow(
    label: String,
    color: Int,
    eyedropperActive: Boolean = false,
    onToggleEyedropper: (() -> Unit)? = null,
    onPick: () -> Unit,
) {
    Labeled(label) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = onPick, modifier = Modifier.weight(1f)) {
                ColorSwatch(color, size = 18)
                Spacer(Modifier.width(10.dp))
                Text(color.toHex(), fontFamily = FontFamily.Monospace)
            }
            if (onToggleEyedropper != null) {
                ToggleButton(checked = eyedropperActive, onCheckedChange = { onToggleEyedropper() }) {
                    Icon(Icons.Default.Colorize, null, Modifier.padding(end = 6.dp))
                    Text(if (eyedropperActive) "Picking" else "Pick")
                }
            }
        }
    }
}

@Composable
private fun TonalWindowBar(low: Int, high: Int) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFF1F1E1C), Color(0xFF80848B), Color.White))),
    ) {
        Row(Modifier.fillMaxHeight()) {
            if (low > 0) Spacer(Modifier.weight(low.toFloat()))
            Box(
                Modifier
                    .weight((high - low).coerceAtLeast(1).toFloat())
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            )
            if (high < 255) Spacer(Modifier.weight((255 - high).toFloat()))
        }
    }
}

@Composable
private fun ToleranceLegend(state: InspectorState, stats: ToleranceStats?) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (stats != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp)),
            ) {
                listOf(
                    stats.exactPct to TolerancePalette.EXACT,
                    stats.tinyPct to TolerancePalette.TINY,
                    stats.mildPct to TolerancePalette.MILD,
                    stats.largePct to TolerancePalette.LARGE,
                ).forEach { (pct, c) ->
                    if (pct > 0f) Box(Modifier.weight(pct).fillMaxHeight().background(Color(c)))
                }
            }
        }
        LegendRow(TolerancePalette.EXACT, "Exact match (0)", stats?.exactPct)
        LegendRow(TolerancePalette.TINY, "Tiny drift (1-${state.tolerance.tinyMax})", stats?.tinyPct)
        LegendRow(TolerancePalette.MILD, "Mild drift (${state.tolerance.tinyMax + 1}-${state.tolerance.mildMax})", stats?.mildPct)
        LegendRow(TolerancePalette.LARGE, "Larger (> ${state.tolerance.mildMax})", stats?.largePct)
    }
}

@Composable
private fun LegendRow(color: Int, label: String, pct: Float?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ColorSwatch(color, size = 12)
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(pct?.let { "%.1f%%".format(it) } ?: "-", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ChannelBar(label: String, value: Int, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(12.dp))
        LinearProgressIndicator(
            progress = { value / 255f },
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            drawStopIndicator = {},
            gapSize = 0.dp,
            modifier = Modifier.weight(1f).height(6.dp),
        )
        Text(value.toString(), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(28.dp))
    }
}
