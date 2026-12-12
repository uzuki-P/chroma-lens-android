package com.chromalens.app

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.content.IntentCompat
import com.chromalens.app.platform.AndroidHaptics
import com.chromalens.app.platform.ClipContent
import com.chromalens.app.platform.MatchSystemBarsToTheme
import com.chromalens.app.platform.readClipboard
import com.chromalens.app.platform.wallpaperColorScheme
import com.chromalens.app.settings.AndroidSettingsStore
import com.chromalens.app.settings.AppSettings
import com.chromalens.app.ui.ChromaLensApp
import com.chromalens.app.ui.theme.ExpressiveAppTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class MainActivity : ComponentActivity() {
    private val viewModel: InspectorViewModel by viewModels()
    private var pendingClipboardRead = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIntent(intent)

        val store = AndroidSettingsStore(this)
        val haptics = AndroidHaptics(this)
        // Load settings before the first frame so the theme does not flash.
        val initialSettings = runBlocking { store.settings.first() }

        setContent {
            val settings by store.settings.collectAsState(initial = initialSettings)
            val systemDark = isSystemInDarkTheme()
            val dark = settings.isDark(systemDark)
            val scope = rememberCoroutineScope()
            val currentSettings by rememberUpdatedState(settings)
            MatchSystemBarsToTheme(this, dark)
            ExpressiveAppTheme(settings, systemDark, wallpaperColorScheme(dark)) {
                ChromaLensApp(
                    viewModel = viewModel,
                    settings = settings,
                    onSettingsChange = { next: AppSettings -> scope.launch { store.save(next) } },
                    supportsWallpaper = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                    supportsVibration = haptics.isSupported,
                    onVibrationPreview = haptics::preview,
                    haptic = { haptics.feedback(currentSettings) },
                    onPasteClipboard = ::pasteFromClipboard,
                    canAddTile = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                    onAddTile = ::requestAddTile,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Android only exposes the clipboard to the focused app, so the tile and shortcut wait for focus.
        if (hasFocus && pendingClipboardRead) {
            pendingClipboardRead = false
            pasteFromClipboard()
        }
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val stream = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                val text = listOfNotNull(
                    intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
                    intent.getStringExtra(Intent.EXTRA_SUBJECT),
                ).joinToString("\n")
                when {
                    stream != null -> viewModel.loadUris(listOf(stream))
                    text.isNotBlank() -> viewModel.loadFromText(text)
                    else -> clipDataUris(intent).takeIf { it.isNotEmpty() }?.let(viewModel::loadUris)
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?.filterNotNull().orEmpty().ifEmpty { clipDataUris(intent) }
                viewModel.loadUris(uris)
            }
            Intent.ACTION_PROCESS_TEXT -> {
                intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.let(viewModel::loadFromText)
            }
            Intent.ACTION_VIEW -> intent.dataString?.let(viewModel::loadFromText)
            ACTION_INSPECT_CLIPBOARD -> {
                if (hasWindowFocus()) pasteFromClipboard() else pendingClipboardRead = true
            }
        }
    }

    private fun clipDataUris(intent: Intent): List<Uri> {
        val clip = intent.clipData ?: return emptyList()
        return (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
    }

    private fun pasteFromClipboard() {
        when (val content = readClipboard(this)) {
            is ClipContent.Images -> viewModel.loadUris(content.uris)
            is ClipContent.Text -> viewModel.loadFromText(content.text)
            null -> viewModel.emit("Clipboard has no image or link.")
        }
    }

    private fun requestAddTile() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val manager = getSystemService(StatusBarManager::class.java) ?: return
        manager.requestAddTileService(
            ComponentName(this, ClipboardTileService::class.java),
            getString(R.string.tile_label),
            Icon.createWithResource(this, R.drawable.ic_tile_inspect),
            mainExecutor,
        ) { result ->
            val message = when (result) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "Tile added to Quick Settings."
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "The tile is already in Quick Settings."
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> null
                else -> "Could not add the tile. Add it from the Quick Settings editor."
            }
            message?.let(viewModel::emit)
        }
    }

    companion object {
        const val ACTION_INSPECT_CLIPBOARD = "com.chromalens.app.action.INSPECT_CLIPBOARD"
    }
}
