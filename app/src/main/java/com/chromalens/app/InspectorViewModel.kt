package com.chromalens.app

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chromalens.app.data.Links
import com.chromalens.app.data.RemoteImage
import com.chromalens.app.data.RemoteImages
import com.chromalens.app.image.ImageDecoding
import com.chromalens.app.image.InspectionRenderer
import com.chromalens.app.image.SampleGenerator
import com.chromalens.app.image.SampleScenario
import com.chromalens.app.model.InspectionMode
import com.chromalens.app.model.InspectorState
import com.chromalens.app.model.LoadedImage
import com.chromalens.app.model.SampledPixel
import com.chromalens.app.model.ToleranceStats
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One image in a multi-image source: an X post's photos or several shared files. */
sealed interface GalleryItem {
    val label: String

    data class Remote(val image: RemoteImage) : GalleryItem {
        override val label: String get() = image.label
    }

    data class Local(val uri: Uri, override val label: String) : GalleryItem
}

data class UiState(
    val image: LoadedImage? = null,
    val processed: Bitmap? = null,
    val renderTick: Int = 0,
    val inspector: InspectorState = InspectorState(),
    val toleranceStats: ToleranceStats? = null,
    val gallery: List<GalleryItem> = emptyList(),
    val galleryIndex: Int = 0,
    val loadingMessage: String? = null,
    val scenario: SampleScenario? = null,
    val livePixel: SampledPixel? = null,
    val lockedPixel: SampledPixel? = null,
) {
    val displayPixel: SampledPixel? get() = livePixel ?: lockedPixel
}

private data class RenderKey(val image: LoadedImage?, val inspector: InspectorState)

class InspectorViewModel(app: Application) : AndroidViewModel(app) {
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var loadJob: Job? = null

    // Two output buffers so the one on screen is never written while it is drawn.
    private var buffers: Array<Bitmap>? = null
    private var scratch: IntArray? = null
    private var nextBuffer = 0

    init {
        viewModelScope.launch {
            _state.map { RenderKey(it.image, it.inspector) }
                .distinctUntilChanged()
                .collectLatest { render(it) }
        }
    }

    private suspend fun render(key: RenderKey) {
        val image = key.image ?: return
        withContext(Dispatchers.Default) {
            val pool = buffers?.takeIf { it[0].width == image.width && it[0].height == image.height }
                ?: Array(2) { Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888) }
                    .also { buffers = it; scratch = IntArray(image.width * image.height) }
            val out = scratch!!
            val stats = InspectionRenderer.render(image, key.inspector, out)
            val target = pool[nextBuffer]
            target.setPixels(out, 0, image.width, 0, 0, image.width, image.height)
            withContext(Dispatchers.Main) {
                if (_state.value.image !== image) return@withContext
                nextBuffer = 1 - nextBuffer
                _state.update {
                    it.copy(
                        processed = target,
                        renderTick = it.renderTick + 1,
                        toleranceStats = stats,
                    )
                }
            }
        }
    }

    fun updateInspector(transform: (InspectorState) -> InspectorState) {
        _state.update { it.copy(inspector = transform(it.inspector)) }
    }

    fun setMode(mode: InspectionMode) = updateInspector { it.copy(mode = mode) }

    fun dismissScenario() = _state.update { it.copy(scenario = null) }

    fun setLivePixel(pixel: SampledPixel?) = _state.update { it.copy(livePixel = pixel) }

    /** Locks a sampled pixel. When [asReference] is set, tolerance and amplify adopt it as the reference color. */
    fun commitPixel(pixel: SampledPixel, asReference: Boolean) {
        val mode = _state.value.inspector.mode
        _state.update { s ->
            val inspector = if (!asReference) s.inspector else when (mode) {
                InspectionMode.TOLERANCE -> s.inspector.copy(tolerance = s.inspector.tolerance.copy(refColor = pixel.color))
                InspectionMode.AMPLIFY -> s.inspector.copy(amplify = s.inspector.amplify.copy(refColor = pixel.color))
                else -> s.inspector
            }
            s.copy(lockedPixel = pixel, livePixel = null, inspector = inspector)
        }
        if (asReference && (mode == InspectionMode.TOLERANCE || mode == InspectionMode.AMPLIFY)) {
            emit("Reference color set to ${pixel.hex}")
        }
    }

    // ---- Sources ---------------------------------------------------------------------------

    /** Handles shared or pasted text: X/Twitter post links, direct image links, or pages with a preview image. */
    fun loadFromText(text: String) {
        val url = Links.extractHttpUrl(text)
        if (url == null) {
            emit("No link found in the shared text.")
            return
        }
        launchLoad("Fetching image from link...") {
            val resolved = RemoteImages.resolve(url)
            val items = resolved.images.map { GalleryItem.Remote(it) }
            loadGalleryItem(items, 0)
        }
    }

    fun loadUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        launchLoad("Opening image...") {
            val items = uris.map { GalleryItem.Local(it, displayName(it)) }
            loadGalleryItem(items, 0)
        }
    }

    fun selectGalleryItem(index: Int) {
        val items = _state.value.gallery
        if (index !in items.indices || index == _state.value.galleryIndex) return
        launchLoad("Loading ${items[index].label}...") { loadGalleryItem(items, index) }
    }

    fun loadSample(scenario: SampleScenario) {
        launchLoad("Generating specimen...") {
            val image = withContext(Dispatchers.Default) { SampleGenerator.generate(scenario) }
            _state.update {
                it.copy(
                    image = image,
                    processed = null,
                    gallery = emptyList(),
                    galleryIndex = 0,
                    scenario = scenario,
                    inspector = scenario.applyRecommended(it.inspector),
                    livePixel = null,
                    lockedPixel = null,
                )
            }
            emit("Loaded specimen: ${scenario.title}")
        }
    }

    fun closeImage() {
        loadJob?.cancel()
        _state.update {
            it.copy(image = null, processed = null, gallery = emptyList(), scenario = null, livePixel = null, lockedPixel = null, loadingMessage = null)
        }
    }

    private suspend fun loadGalleryItem(items: List<GalleryItem>, index: Int) {
        val item = items[index]
        val image = when (item) {
            is GalleryItem.Remote -> {
                val downloaded = RemoteImages.download(item.image)
                withContext(Dispatchers.Default) { ImageDecoding.fromBytes(downloaded.bytes, downloaded.label) }
            }
            is GalleryItem.Local -> withContext(Dispatchers.IO) {
                ImageDecoding.fromUri(getApplication<Application>().contentResolver, item.uri, item.label)
            }
        }
        _state.update {
            it.copy(
                image = image,
                processed = null,
                gallery = items,
                galleryIndex = index,
                scenario = null,
                livePixel = null,
                lockedPixel = null,
            )
        }
        val position = if (items.size > 1) " (${index + 1}/${items.size})" else ""
        emit("${item.label}$position: ${image.width}x${image.height}")
    }

    private fun launchLoad(message: String, block: suspend () -> Unit) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(loadingMessage = message) }
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                emit(e.message ?: "Could not load that image.")
            } finally {
                _state.update { it.copy(loadingMessage = null) }
            }
        }
    }

    private fun displayName(uri: Uri): String = runCatching {
        getApplication<Application>().contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment ?: "shared-image"

    fun emit(message: String) {
        _messages.tryEmit(message)
    }
}
