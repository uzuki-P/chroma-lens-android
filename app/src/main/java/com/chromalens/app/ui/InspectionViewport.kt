package com.chromalens.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.chromalens.app.image.InspectionRenderer
import com.chromalens.app.model.LoadedImage
import com.chromalens.app.model.SampledPixel
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val MIN_SCALE = 0.05f
private const val MAX_SCALE = 32f

/** Pan and zoom state for the inspection canvas, in screen pixels. */
@Stable
class ViewportController {
    var offset by mutableStateOf(Offset.Zero)
    var scale by mutableFloatStateOf(1f)
    var containerSize by mutableStateOf(IntSize.Zero)
    var imageSize by mutableStateOf(IntSize.Zero)

    fun fit() {
        if (containerSize == IntSize.Zero || imageSize == IntSize.Zero) return
        val pad = 16f
        val availW = max(80f, containerSize.width - pad * 2)
        val availH = max(80f, containerSize.height - pad * 2)
        val s = min(availW / imageSize.width, availH / imageSize.height).coerceIn(MIN_SCALE, MAX_SCALE)
        scale = s
        offset = Offset(
            (containerSize.width - imageSize.width * s) / 2f,
            (containerSize.height - imageSize.height * s) / 2f,
        )
    }

    fun zoomBy(factor: Float, pivot: Offset = center()) {
        val next = (scale * factor).coerceIn(MIN_SCALE, MAX_SCALE)
        val ratio = next / scale
        offset = pivot - (pivot - offset) * ratio
        scale = next
    }

    fun actualPixels() {
        val c = center()
        val imagePoint = toImage(c)
        scale = 1f
        offset = c - imagePoint
    }

    fun center() = Offset(containerSize.width / 2f, containerSize.height / 2f)

    fun toImage(screen: Offset): Offset = (screen - offset) / scale

    fun toScreen(image: Offset): Offset = image * scale + offset
}

@Composable
fun InspectionViewport(
    image: LoadedImage,
    processed: Bitmap?,
    renderTick: Int,
    showOriginal: Boolean,
    splitCompare: Boolean,
    eyedropper: Boolean,
    refColor: Int,
    markedPixel: SampledPixel?,
    controller: ViewportController,
    onLivePixel: (SampledPixel?) -> Unit,
    onCommitPixel: (SampledPixel, asReference: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val original = remember(image) { image.bitmap.asImageBitmap() }
    val processedImage = remember(processed, renderTick) { processed?.asImageBitmap() }
    var splitRatio by remember(image) { mutableFloatStateOf(0.5f) }

    LaunchedEffect(image, controller.containerSize) {
        val newImage = controller.imageSize != IntSize(image.width, image.height)
        controller.imageSize = IntSize(image.width, image.height)
        if (newImage || controller.scale == 1f && controller.offset == Offset.Zero) controller.fit()
    }

    val currentEyedropper by rememberUpdatedState(eyedropper)
    val currentRef by rememberUpdatedState(refColor)
    val currentLive by rememberUpdatedState(onLivePixel)
    val currentCommit by rememberUpdatedState(onCommitPixel)
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val doubleTapTimeout = LocalViewConfiguration.current.doubleTapTimeoutMillis

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .onSizeChanged { controller.containerSize = it }
            .semantics { contentDescription = "Inspection canvas. Pinch to zoom, drag to pan." },
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(image) {
                    var lastTapAt = 0L
                    var lastTapPos = Offset.Zero
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downAt = down.uptimeMillis
                        var moved = false
                        var multiTouch = false
                        var sampledLive: SampledPixel? = null
                        val sampling = currentEyedropper

                        fun sampleAt(pos: Offset): SampledPixel? {
                            val p = controller.toImage(pos)
                            return InspectionRenderer.sample(image, p.x, p.y, currentRef)
                        }

                        if (sampling) {
                            sampledLive = sampleAt(down.position)
                            currentLive(sampledLive)
                        }

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) multiTouch = true
                            if (!moved && (event.changes.first().position - down.position).getDistance() > touchSlop) moved = true

                            if (pressed.size >= 2 || (!sampling && moved)) {
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = true)
                                if (zoom != 1f) controller.zoomBy(zoom, centroid)
                                controller.offset += pan
                                if (sampling && sampledLive != null) {
                                    sampledLive = null
                                    currentLive(null)
                                }
                            } else if (sampling && pressed.size == 1 && !multiTouch) {
                                sampledLive = sampleAt(pressed[0].position)
                                currentLive(sampledLive)
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }

                        when {
                            sampling && !multiTouch -> {
                                sampledLive?.let { currentCommit(it, true) } ?: currentLive(null)
                            }
                            !moved && !multiTouch -> {
                                val isDoubleTap = down.uptimeMillis - lastTapAt < doubleTapTimeout &&
                                    (down.position - lastTapPos).getDistance() < touchSlop * 4
                                if (isDoubleTap) {
                                    // Zoomed in: return to fit. At or below fit: zoom 4x into the tapped point.
                                    val before = controller.scale
                                    controller.fit()
                                    if (before <= controller.scale * 1.02f) controller.zoomBy(4f, down.position)
                                    lastTapAt = 0L
                                } else {
                                    sampleAt(down.position)?.let { currentCommit(it, false) }
                                    lastTapAt = downAt
                                    lastTapPos = down.position
                                }
                            }
                        }
                    }
                },
        ) {
            val pixelated = controller.scale >= 2f
            val shown = if (showOriginal) original else (processedImage ?: original)
            if (splitCompare && !showOriginal) {
                val splitX = size.width * splitRatio
                clipRect(right = splitX) { drawBitmap(original, controller, pixelated) }
                clipRect(left = splitX) { drawBitmap(shown, controller, pixelated) }
            } else {
                drawBitmap(shown, controller, pixelated)
            }
            markedPixel?.let { drawPixelMarker(it, controller) }
        }

        if (splitCompare && !showOriginal) {
            val density = LocalDensity.current
            val handleWidth = 48.dp
            val widthPx = constraints.maxWidth.toFloat()
            val handleOffset = with(density) { (widthPx * splitRatio).toDp() - handleWidth / 2 }
            Box(
                Modifier
                    .offset(x = handleOffset)
                    .width(handleWidth)
                    .fillMaxHeight()
                    .pointerInput(widthPx) {
                        detectHorizontalDragGestures { change, dragAmount ->
                            change.consume()
                            splitRatio = (splitRatio + dragAmount / widthPx).coerceIn(0.02f, 0.98f)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary),
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 3.dp,
                    modifier = Modifier.size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Filled.CompareArrows, contentDescription = "Drag to move split", modifier = Modifier.size(20.dp))
                    }
                }
            }
            // Bottom corners keep clear of the pixel readout and zoom chips, above the floating toolbar.
            SplitLabel("Original", Modifier.align(Alignment.BottomStart).offset(12.dp, (-104).dp))
            SplitLabel("Filtered", Modifier.align(Alignment.BottomEnd).offset((-12).dp, (-104).dp))
        }
    }
}

@Composable
private fun SplitLabel(text: String, modifier: Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.85f),
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
    }
}

private fun DrawScope.drawBitmap(bitmap: ImageBitmap, controller: ViewportController, pixelated: Boolean) {
    val s = controller.scale
    drawImage(
        image = bitmap,
        dstOffset = IntOffset(controller.offset.x.roundToInt(), controller.offset.y.roundToInt()),
        dstSize = IntSize(max(1, (bitmap.width * s).roundToInt()), max(1, (bitmap.height * s).roundToInt())),
        filterQuality = if (pixelated) FilterQuality.None else FilterQuality.Low,
    )
}

private fun DrawScope.drawPixelMarker(pixel: SampledPixel, controller: ViewportController) {
    val topLeft = controller.toScreen(Offset(pixel.x.toFloat(), pixel.y.toFloat()))
    val cell = max(controller.scale, 10f)
    val center = topLeft + Offset(controller.scale / 2f, controller.scale / 2f)
    val boxTopLeft = center - Offset(cell / 2f, cell / 2f)
    drawRect(Color.Black.copy(alpha = 0.7f), boxTopLeft - Offset(1f, 1f), Size(cell + 2f, cell + 2f), style = Stroke(3f))
    drawRect(Color.White, boxTopLeft, Size(cell, cell), style = Stroke(1.5f))
}
