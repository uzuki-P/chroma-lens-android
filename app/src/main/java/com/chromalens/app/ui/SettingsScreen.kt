package com.chromalens.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.chromalens.app.model.parseHexColor
import com.chromalens.app.model.toHex
import com.chromalens.app.settings.AppSettings
import com.chromalens.app.settings.ColorSource
import com.chromalens.app.settings.ThemeMode
import com.chromalens.app.settings.VibrationStrength

private val SEED_PRESETS = listOf(0xFF3071A1, 0xFF6750A4, 0xFF006A6A, 0xFF8C4A00, 0xFFB3261E, 0xFF386A20, 0xFF7D5260)

private fun String.titleCase() = lowercase().replaceFirstChar { it.uppercase() }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    supportsWallpaper: Boolean,
    supportsVibration: Boolean,
    onVibrationPreview: (Int) -> Unit,
    canAddTile: Boolean,
    onAddTile: () -> Unit,
    onBack: () -> Unit,
    snackbarHost: @Composable () -> Unit = {},
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = snackbarHost,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Group("Theme") {
                ConnectedChoiceRow(ThemeMode.entries, settings.themeMode, { it.name.titleCase() }, {
                    onSettingsChange(settings.copy(themeMode = it))
                })
            }

            Group("Color") {
                val sources = ColorSource.entries.filter { supportsWallpaper || it != ColorSource.WALLPAPER }
                ConnectedChoiceRow(sources, settings.colorSource, { it.name.titleCase() }, {
                    onSettingsChange(settings.copy(colorSource = it))
                })
                if (!supportsWallpaper) {
                    Text(
                        "Wallpaper colors need Android 12 or newer.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (settings.colorSource == ColorSource.CUSTOM) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SEED_PRESETS.forEach { seed ->
                            val selected = settings.seedArgb == seed
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(seed.toInt()))
                                    .border(if (selected) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    .clickable { onSettingsChange(settings.copy(seedArgb = seed)) }
                                    .semantics { contentDescription = "Seed ${seed.toInt().toHex()}" },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(Icons.Default.Check, null, tint = if (Color(seed.toInt()).luminance() > 0.5f) Color.Black else Color.White)
                                }
                            }
                        }
                    }
                    var hex by remember(settings.seedArgb) { mutableStateOf(settings.seedArgb.toInt().toHex()) }
                    val parsed = parseHexColor(hex)
                    OutlinedTextField(
                        value = hex,
                        onValueChange = {
                            hex = it
                            parseHexColor(it)?.let { c -> onSettingsChange(settings.copy(seedArgb = c.toLong() and 0xFFFFFFFFL)) }
                        },
                        label = { Text("Seed color hex") },
                        isError = parsed == null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (supportsVibration) {
                Group("Vibration") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        VibrationStrength.entries.forEach { strength ->
                            ToggleButton(
                                checked = settings.vibrationStrength == strength,
                                onCheckedChange = {
                                    val next = settings.copy(vibrationStrength = strength)
                                    onSettingsChange(next)
                                    onVibrationPreview(next.vibrationMs)
                                },
                            ) { Text(strength.name.titleCase()) }
                        }
                    }
                    if (settings.vibrationStrength == VibrationStrength.CUSTOM) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Duration", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                            Text("${settings.vibrationMs} ms", style = MaterialTheme.typography.labelLarge)
                        }
                        Slider(
                            value = settings.vibrationMs.toFloat(),
                            onValueChange = { onSettingsChange(settings.copy(customVibrationMs = it.toInt())) },
                            valueRange = 1f..200f,
                            onValueChangeFinished = { onVibrationPreview(settings.vibrationMs) },
                        )
                    }
                }
            }

            Group("Sharing shortcuts") {
                Text(
                    "Share an X post, image, or image link to Chroma Lens from any app. Select link text and choose Inspect in Chroma Lens. " +
                        "For copied images or links, use the Inspect clipboard tile or long-press the app icon.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (canAddTile) {
                    OutlinedButton(onClick = onAddTile) { Text("Add Quick Settings tile") }
                }
            }

            Group("About") {
                Text(
                    "Chroma Lens ${appVersion()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun appVersion(): String {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "${info.versionName} (${info.longVersionCode})"
        }.getOrDefault("unknown")
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(Modifier.padding(20.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
