package com.reviserevise.enhanced.ui.components

import android.app.Activity
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.view.ViewTreeObserver
import android.view.WindowManager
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.reviserevise.enhanced.data.media.TopicImageStore
import kotlinx.coroutines.delay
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
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogView = LocalView.current
        val density = LocalDensity.current
        val dialogWindow = (dialogView.parent as? DialogWindowProvider)?.window
        @Suppress("DEPRECATION")
        SideEffect {
            dialogWindow?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }

        // Compose Dialog windows can report 0 system-bar insets on some OEM skins;
        // read real insets from both the Dialog and host Activity decorView as a rock-solid fallback.
        val activityDecorView = remember(dialogView) {
            var ctx = dialogView.context
            var foundActivity: Activity? = null
            while (ctx is ContextWrapper) {
                if (ctx is Activity) {
                    foundActivity = ctx
                    break
                }
                ctx = ctx.baseContext
            }
            foundActivity?.window?.decorView
        }

        var fallbackStatusTopPx by remember { mutableIntStateOf(0) }
        var fallbackNavBottomPx by remember { mutableIntStateOf(0) }
        var fallbackImeBottomPx by remember { mutableIntStateOf(0) }

        DisposableEffect(dialogView, activityDecorView) {
            val updateInsets = {
                val activityInsets = activityDecorView?.let { ViewCompat.getRootWindowInsets(it) }
                val dialogInsets = ViewCompat.getRootWindowInsets(dialogView)
                fallbackStatusTopPx = maxOf(
                    activityInsets?.getInsets(WindowInsetsCompat.Type.statusBars())?.top ?: 0,
                    dialogInsets?.getInsets(WindowInsetsCompat.Type.statusBars())?.top ?: 0
                )
                fallbackNavBottomPx = maxOf(
                    activityInsets?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0,
                    dialogInsets?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
                )
                fallbackImeBottomPx = maxOf(
                    activityInsets?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0,
                    dialogInsets?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
                )
            }
            updateInsets()
            val listener = ViewTreeObserver.OnGlobalLayoutListener { updateInsets() }
            activityDecorView?.viewTreeObserver?.addOnGlobalLayoutListener(listener)
            dialogView.viewTreeObserver.addOnGlobalLayoutListener(listener)
            onDispose {
                activityDecorView?.viewTreeObserver?.takeIf { it.isAlive }?.removeOnGlobalLayoutListener(listener)
                dialogView.viewTreeObserver.takeIf { it.isAlive }?.removeOnGlobalLayoutListener(listener)
            }
        }

        val statusTopDp = with(density) {
            maxOf(WindowInsets.statusBars.getTop(density), fallbackStatusTopPx).toDp()
        }
        val navBottomDp = with(density) {
            maxOf(WindowInsets.navigationBars.getBottom(density), fallbackNavBottomPx).toDp()
        }
        val imeBottomDp = with(density) {
            maxOf(WindowInsets.ime.getBottom(density), fallbackImeBottomPx).toDp()
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            val usableHeight = (maxHeight - statusTopDp - navBottomDp).coerceAtLeast(240.dp)
            // Reserve at least 1/4th+ of the usable screen height (excluding status & nav bars)
            val maxCaptionHeight = (usableHeight * 0.28f).coerceAtLeast(160.dp)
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

            val currentPath = imagePaths[pagerState.currentPage.coerceIn(0, imagePaths.lastIndex)]
            var captionText by remember(currentPath) { mutableStateOf(imageStore.getCaption(currentPath)) }
            var isEditingCaption by remember(currentPath) { mutableStateOf(false) }
            var draftFieldValue by remember(currentPath) {
                mutableStateOf(TextFieldValue(text = captionText, selection = TextRange(captionText.length)))
            }
            val captionFocusRequester = remember { FocusRequester() }
            val keyboardController = LocalSoftwareKeyboardController.current
            val overlayTextShadow = remember {
                Shadow(
                    color = Color.Black.copy(alpha = 0.95f),
                    offset = Offset(0f, 1.5f),
                    blurRadius = 6f
                )
            }

            LaunchedEffect(currentPath) {
                keyboardController?.hide()
            }

            LaunchedEffect(isEditingCaption, currentPath) {
                if (isEditingCaption) {
                    delay(80)
                    captionFocusRequester.requestFocus()
                    keyboardController?.show()
                }
            }

            val commitCaption: (String) -> Unit = { raw ->
                val saved = imageStore.saveCaption(currentPath, raw)
                captionText = saved
                draftFieldValue = TextFieldValue(text = saved, selection = TextRange(saved.length))
                isEditingCaption = false
                keyboardController?.hide()
            }

            // Clean top bar: title, page counter, transparent pencil button, close button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(top = statusTopDp, start = 12.dp, end = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title.ifBlank { "Image Viewer" },
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${pagerState.currentPage + 1} / ${imagePaths.size}",
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(end = 4.dp)
                )
                IconButton(onClick = {
                    draftFieldValue = TextFieldValue(
                        text = captionText,
                        selection = TextRange(captionText.length)
                    )
                    isEditingCaption = true
                }) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = if (captionText.isBlank()) "Add image caption" else "Edit image caption",
                        tint = Color.White
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close viewer", tint = Color.White)
                }
            }

            // Bottom caption overlay: elevated strictly above navigation panel / keyboard,
            // expands up to ~28% of usable screen height with full text visible & scrollable.
            if (isEditingCaption) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.5f))
                            )
                        )
                        .padding(
                            start = 12.dp,
                            end = 8.dp,
                            top = 10.dp,
                            bottom = maxOf(navBottomDp, imeBottomDp) + 12.dp
                        ),
                    verticalAlignment = Alignment.Bottom
                ) {
                    TextField(
                        value = draftFieldValue,
                        onValueChange = { updated ->
                            if (updated.text.contains('\n') || updated.text.contains('\r')) {
                                val cleaned = updated.text.replace('\r', ' ').replace('\n', ' ')
                                commitCaption(cleaned)
                            } else if (updated.text.length <= TopicImageStore.MAX_CAPTION_LENGTH) {
                                draftFieldValue = updated
                            } else {
                                val trimmed = updated.text.take(TopicImageStore.MAX_CAPTION_LENGTH)
                                draftFieldValue = updated.copy(
                                    text = trimmed,
                                    selection = TextRange(
                                        updated.selection.start.coerceAtMost(trimmed.length),
                                        updated.selection.end.coerceAtMost(trimmed.length)
                                    )
                                )
                            }
                        },
                        placeholder = {
                            Text(
                                text = "Add image caption...",
                                color = Color.White.copy(alpha = 0.72f),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        singleLine = false,
                        maxLines = Int.MAX_VALUE,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = Color.White,
                            focusedIndicatorColor = Color.White.copy(alpha = 0.85f),
                            unfocusedIndicatorColor = Color.White.copy(alpha = 0.55f),
                            focusedPlaceholderColor = Color.White.copy(alpha = 0.72f),
                            unfocusedPlaceholderColor = Color.White.copy(alpha = 0.72f)
                        ),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { commitCaption(draftFieldValue.text) }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(max = maxCaptionHeight)
                            .focusRequester(captionFocusRequester)
                    )
                    IconButton(
                        onClick = {
                            draftFieldValue = TextFieldValue(
                                text = captionText,
                                selection = TextRange(captionText.length)
                            )
                            isEditingCaption = false
                            keyboardController?.hide()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cancel caption edit",
                            tint = Color.White
                        )
                    }
                }
            } else if (captionText.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = navBottomDp + 16.dp
                        )
                        .heightIn(max = maxCaptionHeight)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = captionText,
                        softWrap = true,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = Color.White,
                            shadow = overlayTextShadow
                        )
                    )
                }
            }
        }
    }
}
