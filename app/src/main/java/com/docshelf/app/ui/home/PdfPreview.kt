package com.docshelf.app.ui.home

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.docshelf.app.R
import com.docshelf.app.data.PdfPages
import com.docshelf.app.domain.Document
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Quick look at a PDF without leaving DocShelf, laid out like a standard viewer:
 * pages scroll up and down, pinch (or double-tap) to zoom, drag the scrubber on the right
 * to jump, and Open hands it to your PDF app.
 */
@Composable
fun PdfPreviewDialog(
    document: Document,
    pages: PdfPages,
    onOpen: () -> Unit,
    onPageTurn: () -> Unit,
    onDismiss: () -> Unit,
) {
    val count by produceState(0, document.id) { value = pages.pageCount(document) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // The page in the middle of the view; a light tick as it changes.
    val current by remember { derivedStateOf { listState.firstVisibleItemIndex } }
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }.distinctUntilChanged().collect { if (it > 0) onPageTurn() }
    }
    var scale by remember { mutableFloatStateOf(1f) }
    // Opening: grows from 60 % with a clear bounce (it was too subtle at 85 %).
    val appear = remember { androidx.compose.animation.core.Animatable(0.6f) }
    LaunchedEffect(Unit) {
        appear.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 380f))
    }
    // Zoom anchors where your fingers are (fractions of the view), not always the centre.
    var origin by remember { mutableStateOf(androidx.compose.ui.graphics.TransformOrigin.Center) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val shownScale by animateFloatAsState(scale, MaterialTheme.motionScheme.fastSpatialSpec(), label = "zoom")

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .fillMaxHeight(0.88f)
                // A soft bounce as it opens.
                .graphicsLayer {
                    scaleX = appear.value
                    scaleY = appear.value
                    alpha = ((appear.value - 0.6f) / 0.25f).coerceIn(0f, 1f)
                },
        ) {
            Column {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 6.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        document.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = "Close")
                    }
                }
                BoxWithConstraints(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        // Pinch to zoom (two fingers) and double-tap; one finger still scrolls.
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent()
                                    if (event.changes.count { it.pressed } >= 2) {
                                        // Damped like a standard PDF viewer: the raw pinch ratio felt jumpy.
                                        val zoom = 1f + (event.calculateZoom() - 1f) * 0.55f
                                        val newScale = (scale * zoom).coerceIn(1f, 3f)
                                        if (scale == 1f) {
                                            // A new pinch: zoom around the point between the fingers.
                                            val c = event.calculateCentroid()
                                            origin = androidx.compose.ui.graphics.TransformOrigin(
                                                (c.x / size.width).coerceIn(0f, 1f),
                                                (c.y / size.height).coerceIn(0f, 1f),
                                            )
                                        }
                                        pan = clampPan(pan + event.calculatePan(), newScale, size.width.toFloat(), origin.pivotFractionX)
                                        scale = newScale
                                        if (newScale == 1f) pan = Offset.Zero
                                        event.changes.forEach { it.consume() }
                                    } else if (scale > 1f) {
                                        // Zoomed in: one finger also moves sideways.
                                        val change = event.changes.first()
                                        val dx = change.position.x - change.previousPosition.x
                                        pan = clampPan(Offset(pan.x + dx, 0f), scale, size.width.toFloat(), origin.pivotFractionX)
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(onDoubleTap = {
                                if (scale > 1f) {
                                    scale = 1f
                                    pan = Offset.Zero
                                } else {
                                    origin = androidx.compose.ui.graphics.TransformOrigin(
                                        (it.x / size.width).coerceIn(0f, 1f),
                                        (it.y / size.height).coerceIn(0f, 1f),
                                    )
                                    scale = 2f
                                }
                            })
                        },
                ) {
                    val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
                    // Rendered a bit sharper than the screen so zooming in stays readable.
                    val renderPx = (widthPx * 1.6f).roundToInt().coerceAtMost(1800)
                    if (count == 0) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
                    } else {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(start = 12.dp, end = 28.dp, top = 4.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                scaleX = shownScale
                                scaleY = shownScale
                                transformOrigin = origin
                                translationX = pan.x
                            },
                        ) {
                            items(count, key = { it }) { index ->
                                PreviewPage(document, index, renderPx, pages)
                            }
                        }
                        Scrubber(
                            listState = listState,
                            count = count,
                            onStep = onPageTurn,
                            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 6.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (count > 0) "Page ${current + 1} of $count" else "Loading…",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Button(onClick = onOpen, shapes = ButtonDefaults.shapes()) {
                        Icon(painterResource(R.drawable.ic_open_in_new), contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Open", modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
}

/** Sideways pan limits for a zoom anchored at [ox] (0 = left edge, 1 = right edge). */
private fun clampPan(p: Offset, scale: Float, width: Float, ox: Float = 0.5f): Offset {
    val extra = width * (scale - 1f)
    return Offset(p.x.coerceIn(-(1f - ox) * extra, ox * extra), 0f)
}

@Composable
private fun PreviewPage(document: Document, index: Int, widthPx: Int, pages: PdfPages) {
    val bitmap by produceState<Bitmap?>(null, document.id, index, widthPx) { value = pages.page(document, index, widthPx) }
    val ratio = bitmap?.let { it.width.toFloat() / it.height } ?: (1f / 1.414f) // A4 until loaded
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        val b = bitmap
        if (b == null) {
            LoadingIndicator(Modifier.size(40.dp))
        } else {
            Image(b.asImageBitmap(), contentDescription = "Page ${index + 1}", modifier = Modifier.fillMaxSize())
        }
    }
}

/**
 * A track on the right edge. The handle follows how far you've scrolled (not page numbers, so it
 * also works when two pages are on screen at once); drag it to scroll, with a "page / pages"
 * bubble. Hidden when everything already fits on screen.
 */
@Composable
private fun Scrubber(
    listState: androidx.compose.foundation.lazy.LazyListState,
    count: Int,
    onStep: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (count < 2) return
    val canScroll by remember { derivedStateOf { listState.canScrollForward || listState.canScrollBackward } }
    if (!canScroll) return
    var height by remember { mutableIntStateOf(1) }
    var dragging by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val handle = with(density) { 48.dp.toPx() }
    // 0..1: how far down the document the view is.
    val fraction by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val first = info.visibleItemsInfo.firstOrNull() ?: return@derivedStateOf 0f
            if (!listState.canScrollForward) return@derivedStateOf 1f
            val itemFrac = if (first.size > 0) listState.firstVisibleItemScrollOffset.toFloat() / first.size else 0f
            ((first.index + itemFrac) / (count - 1).coerceAtLeast(1)).coerceIn(0f, 1f)
        }
    }
    val page by remember { derivedStateOf { listState.firstVisibleItemIndex } }
    val y = fraction * (height - handle)

    fun scrollTo(yPx: Float) {
        val f = ((yPx - handle / 2) / (height - handle)).coerceIn(0f, 1f)
        val exact = f * (count - 1)
        val index = exact.toInt().coerceIn(0, count - 1)
        val itemSize = listState.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 0
        scope.launch { listState.scrollToItem(index, ((exact - index) * itemSize).toInt()) }
    }

    Box(
        modifier
            .width(32.dp)
            .onSizeChanged { height = it.height.coerceAtLeast(1) }
            .pointerInput(count) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    dragging = true
                    var lastPage = page
                    scrollTo(down.position.y)
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val c = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        c.consume()
                        scrollTo(c.position.y)
                        if (page != lastPage) {
                            lastPage = page
                            onStep()
                        }
                    }
                    dragging = false
                }
            },
    ) {
        Box(
            Modifier
                .offset { IntOffset(0, y.roundToInt()) }
                .align(Alignment.TopCenter)
                .padding(vertical = 2.dp)
                .size(width = 10.dp, height = 44.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
        )
        AnimatedVisibility(
            visible = dragging,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.offset { IntOffset(with(density) { (-56).dp.roundToPx() }, y.roundToInt() - with(density) { 2.dp.roundToPx() }) },
        ) {
            // A circle with the page number centred (the total is in the bottom row).
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, shadowElevation = 4.dp, modifier = Modifier.size(48.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        "${page + 1}",
                        style = if (page + 1 >= 100) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
