package com.chromalens.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.chromalens.app.image.SampleScenario

private data class Pattern(val name: String, val mode: String, val tell: String, val genuine: String)

private val PATTERNS = listOf(
    Pattern(
        "Cloudy near-white mottling", "Levels 242-255",
        "Diffusion models predict continuous latent noise rather than exact flat RGB values. Areas that look pure white often oscillate between 250 and 255 in soft clouds.",
        "Genuine screenshots, vector exports, and studio cutouts stay completely flat #FFFFFF.",
    ),
    Pattern(
        "Tinted halos around regenerated text", "Tolerance (#FFFFFF)",
        "When an AI model edits receipts, labels, or logos, the area hugging the glyphs often carries a 1-5 step warm or cool cloud while untouched regions stay clean.",
        "Real anti-aliased text only transitions within 1-2 pixels of the letter edge.",
    ),
    Pattern(
        "Inpainting seams & mismatched noise", "Amplify 24x-40x",
        "Local object removal or generative fill leaves a feathered rectangle or brush stroke whose grain size or color cast disagrees with the rest of the photo.",
        "Unedited camera photos have consistent sensor grain across similar luminance zones.",
    ),
    Pattern(
        "Wavy blotches in dark shadows", "Levels 0-20",
        "Low-key AI images often show low-frequency green or magenta waves hiding inside near-black (#080808-#141414) backdrops.",
        "Clean dark UI or studio blacks stay uniform or show fine isotropic sensor noise.",
    ),
)

private val FALSE_POSITIVES = listOf(
    "JPEG 8x8 compression blocks" to "Shows up as a repeating square grid or ringing strictly around high-contrast edges. That indicates re-saving as JPEG, not AI generation.",
    "Real camera ISO grain" to "Appears as uniform, fine high-frequency speckles spread evenly across the whole frame rather than localized blotches or patch boundaries.",
    "Intentional gradients & vignette" to "Produces smooth, mathematically continuous contour bands when stretched in Levels, without irregular cloudy pockets.",
)

private val WORKFLOW = listOf(
    "01 · Levels stretch" to "Start in Levels with 242-255 for light backgrounds or 0-20 for dark backdrops. Look for cloudy mottling or sudden texture changes.",
    "02 · Tolerance map" to "Switch to Tolerance and pick a clean background pixel. Watch whether drift bands hug edited text or form organic islands.",
    "03 · Amplify color cast" to "Switch to Amplify at 20x-40x. Tint shifts stand out immediately against black exact matches.",
    "04 · Verify against original" to "Hold Original or turn on Split to confirm the anomaly sits on a region that looks uniform in the original photo.",
)

@Composable
fun GuideSheet(onDismiss: () -> Unit, onLoadSample: (SampleScenario) -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Patterns", "Workflow", "Specimens")
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Artifact field guide", style = MaterialTheme.typography.headlineSmall)
            Text(
                "How to read subtle pixel drift and avoid false positives. Everything runs on this device.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ConnectedChoiceRow(tabs, tabs[tab], { it }, { tab = tabs.indexOf(it) })
            when (tab) {
                0 -> {
                    PATTERNS.forEach { p ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(p.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                }
                                Text(p.mode, style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                                Text(p.tell, style = MaterialTheme.typography.bodyMedium)
                                Text("Genuine: ${p.genuine}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Text("Common false positives (not AI)", style = MaterialTheme.typography.titleMedium)
                    FALSE_POSITIVES.forEach { (title, note) ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(title, style = MaterialTheme.typography.titleSmall)
                            Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                1 -> {
                    Text("Follow this sequence whenever you want to audit a suspicious image quickly:", style = MaterialTheme.typography.bodyMedium)
                    WORKFLOW.forEach { (title, body) ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                            Column(Modifier.padding(16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(title, style = MaterialTheme.typography.titleSmall)
                                Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                else -> {
                    Text(
                        "Load a synthetic specimen. Chroma Lens switches to the recommended mode so the hidden artifact shows right away.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    SampleScenario.entries.forEach { s ->
                        SampleCard(s) { onLoadSample(s); onDismiss() }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun SampleCard(scenario: SampleScenario, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(scenario.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                AssistChip(onClick = onClick, label = { Text(scenario.tag, fontFamily = FontFamily.Monospace) })
            }
            Text(scenario.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
