package com.chromalens.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerticalSplit
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chromalens.app.UiState
import com.chromalens.app.model.InspectionMode
import com.chromalens.app.model.InspectorState
import com.chromalens.app.model.SampledPixel
import kotlin.math.roundToInt

@Composable
fun InspectorScreen(
    state: UiState,
    contentPadding: PaddingValues,
    onModeChange: (InspectionMode) -> Unit,
    onInspectorChange: ((InspectorState) -> InspectorState) -> Unit,
    onSelectGallery: (Int) -> Unit,
    onDismissScenario: () -> Unit,
    onLivePixel: (SampledPixel?) -> Unit,
    onCommitPixel: (SampledPixel, Boolean) -> Unit,
    onOpenGuide: () -> Unit,
    haptic: () -> Unit,
) {
    val image = state.image ?: return
    val controller = remember { ViewportController() }
    var eyedropper by rememberSaveable { mutableStateOf(false) }
    var split by rememberSaveable { mutableStateOf(false) }
    var tuneOpen by rememberSaveable { mutableStateOf(false) }
    val holdSource = remember { MutableInteractionSource() }
    val holding by holdSource.collectIsPressedAsState()

    LaunchedEffect(holding) { if (holding) haptic() }

    Column(Modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding())) {
        if (state.gallery.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(state.gallery) { index, item ->
                    FilterChip(
                        selected = index == state.galleryIndex,
                        onClick = { onSelectGallery(index) },
                        enabled = state.loadingMessage == null,
                        label = { Text("#${index + 1}", fontFamily = FontFamily.Monospace) },
                    )
                }
            }
        }

        state.scenario?.let { scenario ->
            Card(
                onClick = onDismissScenario,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Row(Modifier.padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${scenario.title}: ${scenario.whatToLookFor}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismissScenario) { Icon(Icons.Default.Close, "Dismiss specimen hint") }
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            InspectionViewport(
                image = image,
                processed = state.processed,
                renderTick = state.renderTick,
                showOriginal = holding,
                splitCompare = split,
                eyedropper = eyedropper,
                refColor = state.inspector.activeRefColor,
                markedPixel = state.displayPixel,
                controller = controller,
                onLivePixel = onLivePixel,
                onCommitPixel = { pixel, asRef ->
                    haptic()
                    onCommitPixel(pixel, asRef)
                },
            )

            // Pixel readout, with a live loupe while dragging the eyedropper.
            state.displayPixel?.let { pixel ->
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                    shadowElevation = 2.dp,
                    modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
                ) {
                    Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (state.livePixel != null) PixelLoupe(image, pixel)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ColorSwatch(pixel.color, size = 12)
                                Text(pixel.hex, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                            }
                            Text(
                                "d=${pixel.deltaFromRef} · ${pixel.r},${pixel.g},${pixel.b}",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
            ) {
                Text(
                    "${(controller.scale * 100).roundToInt()}%",
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }

            HorizontalFloatingToolbar(
                expanded = true,
                floatingActionButton = {
                    FloatingToolbarDefaults.VibrantFloatingActionButton(onClick = { tuneOpen = true }) {
                        Icon(Icons.Default.Tune, contentDescription = "Tune inspector controls")
                    }
                },
                colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
            ) {
                FilledIconToggleButton(
                    checked = eyedropper,
                    onCheckedChange = { eyedropper = it; haptic() },
                    shapes = IconButtonDefaults.toggleableShapes(),
                ) { Icon(Icons.Default.Colorize, contentDescription = "Eyedropper") }
                IconButton(onClick = {}, interactionSource = holdSource) {
                    Icon(Icons.Default.Visibility, contentDescription = "Hold to view original")
                }
                FilledIconToggleButton(
                    checked = split,
                    onCheckedChange = { split = it; haptic() },
                    shapes = IconButtonDefaults.toggleableShapes(),
                ) { Icon(Icons.Default.VerticalSplit, contentDescription = "Split compare") }
                IconButton(onClick = { controller.fit() }) {
                    Icon(Icons.Default.FitScreen, contentDescription = "Fit image to screen")
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = state.loadingMessage != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center),
            ) {
                LoadingCard(state.loadingMessage ?: "")
            }
        }

        // Mode switcher in thumb reach.
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            ConnectedChoiceRow(
                options = InspectionMode.entries,
                selected = state.inspector.mode,
                label = { it.label },
                onSelect = { onModeChange(it); haptic() },
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
    }

    if (tuneOpen) {
        ModalBottomSheet(
            onDismissRequest = { tuneOpen = false },
            sheetState = rememberBottomSheetState(SheetValue.Hidden),
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) {
                ConnectedChoiceRow(
                    options = InspectionMode.entries,
                    selected = state.inspector.mode,
                    label = { it.label },
                    onSelect = { onModeChange(it); haptic() },
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 16.dp),
                )
                InspectorControls(
                    image = image,
                    state = state.inspector,
                    onStateChange = onInspectorChange,
                    pixel = state.displayPixel,
                    toleranceStats = state.toleranceStats,
                    eyedropperActive = eyedropper,
                    scenario = state.scenario,
                    onToggleEyedropper = {
                        eyedropper = !eyedropper
                        if (eyedropper) tuneOpen = false
                    },
                    onOpenGuide = { tuneOpen = false; onOpenGuide() },
                )
            }
        }
    }
}

@Composable
fun LoadingCard(message: String) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
    ) {
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ContainedLoadingIndicator(Modifier.size(44.dp))
            Text(message, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
