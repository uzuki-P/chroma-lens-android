package com.chromalens.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chromalens.app.InspectorViewModel
import com.chromalens.app.settings.AppSettings
import kotlinx.coroutines.flow.collectLatest

@Composable
fun ChromaLensApp(
    viewModel: InspectorViewModel,
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    supportsWallpaper: Boolean,
    supportsVibration: Boolean,
    onVibrationPreview: (Int) -> Unit,
    haptic: () -> Unit,
    onPasteClipboard: () -> Unit,
    canAddTile: Boolean,
    onAddTile: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showGuide by rememberSaveable { mutableStateOf(false) }
    var showLinkDialog by rememberSaveable { mutableStateOf(false) }
    var showLeaveDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.messages.collectLatest { message ->
            snackbar.showSnackbar(message)
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { viewModel.loadUris(listOf(it)) }
    }
    val openPicker = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    BackHandler(enabled = showSettings) { showSettings = false }
    BackHandler(enabled = !showSettings && state.image != null) { showLeaveDialog = true }

    AnimatedContent(
        targetState = showSettings,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "settings",
    ) { settingsVisible ->
        if (settingsVisible) {
            SettingsScreen(
                settings = settings,
                onSettingsChange = onSettingsChange,
                supportsWallpaper = supportsWallpaper,
                supportsVibration = supportsVibration,
                onVibrationPreview = onVibrationPreview,
                canAddTile = canAddTile,
                onAddTile = onAddTile,
                onBack = { showSettings = false },
                snackbarHost = { SnackbarHost(snackbar) },
            )
            return@AnimatedContent
        }

        val image = state.image
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    navigationIcon = {
                        if (image != null) {
                            IconButton(onClick = viewModel::closeImage) { Icon(Icons.Default.Close, "Close image") }
                        }
                    },
                    title = {
                        if (image == null) {
                            Text("Chroma Lens")
                        } else {
                            Column {
                                Text(image.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${image.width} x ${image.height}",
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    actions = {
                        if (image != null) {
                            IconButton(onClick = onPasteClipboard, enabled = state.loadingMessage == null) {
                                Icon(Icons.Default.ContentPaste, "Paste image or link")
                            }
                            IconButton(onClick = { showLinkDialog = true }) { Icon(Icons.Default.Link, "Load from link") }
                            OverflowMenu(
                                onOpenImage = openPicker,
                                onGuide = { showGuide = true },
                                onSettings = { showSettings = true },
                            )
                        } else {
                            IconButton(onClick = { showGuide = true }) { Icon(Icons.AutoMirrored.Filled.MenuBook, "Field guide") }
                            IconButton(onClick = { showSettings = true }) { Icon(Icons.Default.Settings, "Settings") }
                        }
                    },
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize()) {
                if (image == null) {
                    HomeScreen(
                        contentPadding = padding,
                        busy = state.loadingMessage != null,
                        onPaste = onPasteClipboard,
                        onOpenImage = openPicker,
                        onEnterLink = { showLinkDialog = true },
                        onLoadSample = viewModel::loadSample,
                        canAddTile = canAddTile,
                        onAddTile = onAddTile,
                    )
                    AnimatedVisibility(
                        visible = state.loadingMessage != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.Center),
                    ) { LoadingCard(state.loadingMessage ?: "") }
                } else {
                    InspectorScreen(
                        state = state,
                        contentPadding = padding,
                        onModeChange = viewModel::setMode,
                        onInspectorChange = viewModel::updateInspector,
                        onSelectGallery = viewModel::selectGalleryItem,
                        onDismissScenario = viewModel::dismissScenario,
                        onLivePixel = viewModel::setLivePixel,
                        onCommitPixel = viewModel::commitPixel,
                        onOpenGuide = { showGuide = true },
                        haptic = haptic,
                    )
                }
            }
        }
    }

    if (showGuide) {
        GuideSheet(onDismiss = { showGuide = false }, onLoadSample = viewModel::loadSample)
    }
    if (showLeaveDialog && state.image != null) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            title = { Text("Back to home?") },
            text = { Text("This closes the current image.") },
            confirmButton = {
                TextButton(onClick = {
                    showLeaveDialog = false
                    viewModel.closeImage()
                }) { Text("Go home") }
            },
            dismissButton = { TextButton(onClick = { showLeaveDialog = false }) { Text("Stay") } },
        )
    }
    if (showLinkDialog) {
        LinkDialog(
            onDismiss = { showLinkDialog = false },
            onSubmit = {
                showLinkDialog = false
                viewModel.loadFromText(it)
            },
        )
    }
}

@Composable
private fun OverflowMenu(onOpenImage: () -> Unit, onGuide: () -> Unit, onSettings: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, "More options") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Open image") },
                leadingIcon = { Icon(Icons.Default.PhotoLibrary, null) },
                onClick = { open = false; onOpenImage() },
            )
            DropdownMenuItem(
                text = { Text("Field guide & specimens") },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.MenuBook, null) },
                onClick = { open = false; onGuide() },
            )
            DropdownMenuItem(
                text = { Text("Settings") },
                leadingIcon = { Icon(Icons.Default.Settings, null) },
                onClick = { open = false; onSettings() },
            )
        }
    }
}

@Composable
private fun LinkDialog(onDismiss: () -> Unit, onSubmit: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Load from link") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("X post or image URL") },
                placeholder = { Text("https://x.com/.../status/...") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { if (text.isNotBlank()) onSubmit(text) }),
                modifier = Modifier.padding(top = 4.dp),
            )
        },
        confirmButton = { TextButton(onClick = { onSubmit(text) }, enabled = text.isNotBlank()) { Text("Load") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
