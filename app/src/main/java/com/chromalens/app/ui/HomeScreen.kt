package com.chromalens.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.automirrored.filled.ViewQuilt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.chromalens.app.image.SampleScenario

@Composable
fun HomeScreen(
    contentPadding: PaddingValues,
    busy: Boolean,
    onPaste: () -> Unit,
    onOpenImage: () -> Unit,
    onEnterLink: () -> Unit,
    onLoadSample: (SampleScenario) -> Unit,
    canAddTile: Boolean,
    onAddTile: () -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                Surface(
                    shape = MaterialShapes.Cookie9Sided.toShape(),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(112.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Camera, contentDescription = null, modifier = Modifier.size(52.dp))
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text("Inspect hidden pixel drift", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Reveal 1-5 step tint and luminance drift that AI diffusion and inpainting leave behind. Images stay on this device.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onPaste,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(ButtonDefaults.MediumContainerHeight),
                    contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MediumContainerHeight),
                ) {
                    Icon(Icons.Default.ContentPaste, null, Modifier.size(ButtonDefaults.MediumIconSize))
                    Spacer(Modifier.size(ButtonDefaults.iconSpacingFor(ButtonDefaults.MediumContainerHeight)))
                    Text("Paste image or link", style = ButtonDefaults.textStyleFor(ButtonDefaults.MediumContainerHeight))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(onClick = onOpenImage, enabled = !busy, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.PhotoLibrary, null, Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                        Text("Open image")
                    }
                    FilledTonalButton(onClick = onEnterLink, enabled = !busy, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Link, null, Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                        Text("From link")
                    }
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Skip opening the app", style = MaterialTheme.typography.titleMedium)
                    ShortcutRow(Icons.Default.Share, "Share to Chroma Lens", "From X, the gallery, or a browser: share a post, image, or image link. It opens straight in the inspector.")
                    ShortcutRow(Icons.Default.TextFields, "Select a link", "Select any link text, then choose Inspect in Chroma Lens from the selection menu.")
                    ShortcutRow(Icons.AutoMirrored.Filled.ViewQuilt, "Inspect clipboard tile", "Copy an image or link, then tap the Quick Settings tile. Long-press the app icon for the same shortcut.")
                    if (canAddTile) {
                        OutlinedButton(onClick = onAddTile) { Text("Add Quick Settings tile") }
                    }
                }
            }
        }

        item { Text("Practice specimens", style = MaterialTheme.typography.titleMedium) }
        SampleScenario.entries.forEach { s ->
            item(key = s.name) { SampleCard(s) { onLoadSample(s) } }
        }
        item {
            Text(
                "Analysis runs on this device. Links are fetched directly from their source.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ShortcutRow(icon: ImageVector, title: String, body: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Surface(
            shape = MaterialShapes.Circle.toShape(),
            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.1f),
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(20.dp)) }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f))
        }
    }
}
