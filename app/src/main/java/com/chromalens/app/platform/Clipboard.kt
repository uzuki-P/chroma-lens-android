package com.chromalens.app.platform

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri

sealed interface ClipContent {
    data class Images(val uris: List<Uri>) : ClipContent
    data class Text(val text: String) : ClipContent
}

/**
 * Reads the primary clip. Android 10+ only returns it while this app has window focus, so call it
 * from a click or after the window gains focus.
 */
fun readClipboard(context: Context): ClipContent? {
    val manager = context.getSystemService(ClipboardManager::class.java) ?: return null
    val clip = manager.primaryClip ?: return null
    val items = (0 until clip.itemCount).map { clip.getItemAt(it) }
    val imageUris = items.mapNotNull { it.uri }.filter { uri ->
        val type = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        type?.startsWith("image/") == true || clip.description.hasMimeType("image/*")
    }
    if (imageUris.isNotEmpty()) return ClipContent.Images(imageUris)
    val text = items.joinToString("\n") { it.coerceToText(context)?.toString().orEmpty() }.trim()
    return text.takeIf { it.isNotEmpty() }?.let { ClipContent.Text(it) }
}
