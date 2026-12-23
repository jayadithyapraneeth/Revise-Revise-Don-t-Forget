package com.reviserevise.enhanced.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.reviserevise.enhanced.data.media.TopicImageStore
import kotlin.math.abs

@Composable
fun TopicImageStrip(
    imagePaths: List<String>,
    imageStore: TopicImageStore,
    onImageClick: (Int) -> Unit,
    onRemoveClick: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (imagePaths.isEmpty()) return

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(imagePaths, key = { index, path -> "$index:$path" }) { index, path ->
            val bitmap by produceState<Bitmap?>(initialValue = null, path) {
                value = imageStore.decodeDownsampled(path, maxEdgePx = 400)
            }
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onImageClick(index) }
            ) {
                val decoded = bitmap
                if (decoded != null) {
                    Image(
                        bitmap = decoded.asImageBitmap(),
                        contentDescription = "Attached image ${index + 1}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.BrokenImage,
                        contentDescription = "Loading or unavailable image",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                if (onRemoveClick != null) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(24.dp)
                            .clickable { onRemoveClick(index) }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Remove image",
                            tint = Color.White,
                            modifier = Modifier.padding(4.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Full-screen pinch-to-zoom, double-tap zoom, and swipeable image pager using file paths directly
 * (no Fragment Bundle Bitmaps).
 *
 * Gesture fix: at 1x zoom, single-finger horizontal drags are NOT consumed so HorizontalPager
 * can swipe freely. When zoomed in, panning stops at image edges and hands further horizontal
 * drag back to HorizontalPager to switch images naturally.
 */
@Composable
fun FullScreenImageViewerDialog(
    imagePaths: List<String>,
    initialIndex: Int,
    imageStore: TopicImageStore,
    title: String,
    onDismiss: () -> Unit
) {
    if (imagePaths.isEmpty()) return
    val clampedStart = initialIndex.coerceIn(0, imagePaths.lastIndex)
    val pagerState = rememberPagerState(initialPage = clampedStart, pageCount = { imagePaths.size })

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val path = imagePaths[page]
                val bitmap by produceState<Bitmap?>(initialValue = null, path) {
                    value = imageStore.decodeDownsampled(path, maxEdgePx = 1600)
                }
                var scale by remember(page) { mutableFloatStateOf(1f) }
                var offset by remember(page) { mutableStateOf(Offset.Zero) }
                var containerSize by remember(page) { mutableStateOf(IntSize.Zero) }

                // Reset zoom/pan when user swipes to another page so returning always starts clean.
                LaunchedEffect(pagerState.currentPage) {
                    if (pagerState.currentPage != page) {
                        scale = 1f
                        offset = Offset.Zero
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { containerSize = it }
                        .pointerInput(page) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.05f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.5f
                                    }
                                }
                            )
                        }
                        .pointerInput(page) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent()
                                    val activePointers = event.changes.count { it.pressed }
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()

                                    val isPinching = activePointers >= 2 || abs(zoomChange - 1f) > 0.001f

                                    if (isPinching) {
                                        val newScale = (scale * zoomChange).coerceIn(1f, 4f)
                                        val maxX = ((containerSize.width * (newScale - 1f)) / 2f).coerceAtLeast(0f)
                                        val maxY = ((containerSize.height * (newScale - 1f)) / 2f).coerceAtLeast(0f)
                                        val rawOffset = if (newScale > 1.01f) offset + panChange else Offset.Zero
                                        scale = newScale
                                        offset = Offset(
                                            x = rawOffset.x.coerceIn(-maxX, maxX),
                                            y = rawOffset.y.coerceIn(-maxY, maxY)
                                        )
                                        event.changes.forEach { change ->
                                            if (change.positionChanged()) change.consume()
                                        }
                                    } else if (scale > 1.01f) {
                                        val maxX = ((containerSize.width * (scale - 1f)) / 2f).coerceAtLeast(0f)
                                        val maxY = ((containerSize.height * (scale - 1f)) / 2f).coerceAtLeast(0f)
                                        val targetX = offset.x + panChange.x
                                        val targetY = offset.y + panChange.y
                                        val clampedX = targetX.coerceIn(-maxX, maxX)
                                        val clampedY = targetY.coerceIn(-maxY, maxY)
                                        val canPanHorizontally = abs(clampedX - offset.x) > 0.5f
                                        val canPanVertically = abs(clampedY - offset.y) > 0.5f
                                        val isMostlyHorizontal = abs(panChange.x) > abs(panChange.y)

                                        if (canPanHorizontally || (!isMostlyHorizontal && canPanVertically)) {
                                            offset = Offset(clampedX, clampedY)
                                            event.changes.forEach { change ->
                                                if (change.positionChanged()) change.consume()
                                            }
                                        }
                                        // Otherwise leave horizontal drag unconsumed so HorizontalPager switches pages.
                                    }
                                    // At 1x zoom with a single finger, leave drag unconsumed for HorizontalPager swiping.
                                } while (event.changes.any { it.pressed })
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val decoded = bitmap
                    if (decoded != null) {
                        Image(
                            bitmap = decoded.asImageBitmap(),
                            contentDescription = "Zoomable image ${page + 1} (swipe to switch, double-tap to zoom)",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = offset.x
                                    translationY = offset.y
                                }
                        )
                    } else {
                        Text("Image unavailable", color = Color.White.copy(alpha = 0.7f))
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .align(Alignment.TopCenter),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title.ifBlank { "Image Viewer" },
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${pagerState.currentPage + 1} / ${imagePaths.size}",
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(end = 8.dp)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close viewer", tint = Color.White)
                }
            }
        }
    }
}
