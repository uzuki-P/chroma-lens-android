package com.chromalens.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chromalens.app.model.LoadedImage
import com.chromalens.app.model.SampledPixel
import com.chromalens.app.model.parseHexColor
import com.chromalens.app.model.toHex

/** Connected single-choice toggle buttons, the Expressive replacement for segmented buttons. */
@Composable
fun <T> ConnectedChoiceRow(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { index, option ->
            val shapes: ToggleButtonShapes = when (index) {
                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            ToggleButton(
                checked = option == selected,
                onCheckedChange = { onSelect(option) },
                shapes = shapes,
                modifier = Modifier
                    .weight(1f)
                    .semantics { role = Role.RadioButton },
            ) {
                Text(label(option), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun ColorSwatch(color: Int, modifier: Modifier = Modifier, size: Int = 14) {
    Box(
        modifier
            .size(size.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(color))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(4.dp)),
    )
}

/** 9x9 pixel magnifier around the sampled pixel. */
@Composable
fun PixelLoupe(image: LoadedImage?, pixel: SampledPixel?, modifier: Modifier = Modifier, cells: Int = 9) {
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    val accent = MaterialTheme.colorScheme.primary
    Canvas(
        modifier
            .size(84.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .semantics { contentDescription = "9 by 9 pixel magnifier" },
    ) {
        val cell = size.width / cells
        if (image == null || pixel == null) {
            drawRect(empty)
            return@Canvas
        }
        val half = cells / 2
        for (dy in -half..half) for (dx in -half..half) {
            val sx = pixel.x + dx
            val sy = pixel.y + dy
            val color = if (sx < 0 || sy < 0 || sx >= image.width || sy >= image.height) empty
            else Color(image.pixels[sy * image.width + sx])
            drawRect(color, Offset((dx + half) * cell, (dy + half) * cell), Size(cell + 0.5f, cell + 0.5f))
        }
        for (i in 1 until cells) {
            val p = i * cell
            drawLine(Color.Black.copy(alpha = 0.1f), Offset(p, 0f), Offset(p, size.height))
            drawLine(Color.Black.copy(alpha = 0.1f), Offset(0f, p), Offset(size.width, p))
        }
        drawRect(accent, Offset(half * cell + 1, half * cell + 1), Size(cell - 2, cell - 2), style = Stroke(2.5f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPickerDialog(
    title: String,
    initial: Int,
    presets: List<Int>,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var r by remember { mutableIntStateOf((initial shr 16) and 0xFF) }
    var g by remember { mutableIntStateOf((initial shr 8) and 0xFF) }
    var b by remember { mutableIntStateOf(initial and 0xFF) }
    val color = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    var hexText by remember(color) { mutableStateOf(color.toHex()) }

    fun set(c: Int) {
        r = (c shr 16) and 0xFF; g = (c shr 8) and 0xFF; b = c and 0xFF
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp)
                        .height(56.dp)
                        .clip(MaterialTheme.shapes.large)
                        .background(Color(color)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        color.toHex(),
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (Color(color).luminance() > 0.5f) Color.Black else Color.White,
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { preset ->
                        val selected = preset == color
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(preset))
                                .border(
                                    if (selected) 3.dp else 1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    CircleShape,
                                )
                                .clickable { set(preset) }
                                .semantics { contentDescription = "Preset ${preset.toHex()}" },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(
                                    Icons.Default.Check, null, Modifier.size(18.dp),
                                    tint = if (Color(preset).luminance() > 0.5f) Color.Black else Color.White,
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = hexText,
                    onValueChange = { text ->
                        hexText = text
                        parseHexColor(text)?.let(::set)
                    },
                    label = { Text("Hex") },
                    singleLine = true,
                    isError = parseHexColor(hexText) == null,
                    modifier = Modifier.fillMaxWidth(),
                )
                ChannelSlider("R", r, Color(0xFFC23B3B)) { r = it }
                ChannelSlider("G", g, Color(0xFF6E8A6A)) { g = it }
                ChannelSlider("B", b, Color(0xFF3071A1)) { b = it }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(color) }) { Text("Apply") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ChannelSlider(label: String, value: Int, tint: Color, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, fontFamily = FontFamily.Monospace, modifier = Modifier.size(width = 14.dp, height = 20.dp))
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt()) },
            valueRange = 0f..255f,
            modifier = Modifier.weight(1f),
            colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = tint, activeTrackColor = tint),
        )
        Text(value.toString(), fontFamily = FontFamily.Monospace, modifier = Modifier.size(width = 32.dp, height = 20.dp))
    }
}
