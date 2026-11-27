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
    var pan by remember { mutableStateOf(Offset.Zero) }
    val shownScale by animateFloatAsState(scale, MaterialTheme.motionScheme.fastSpatialSpec(), label = "zoom")

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).fillMaxHeight(0.88f),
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
                                        val zoom = event.calculateZoom()
                                        val newScale = (scale * zoom).coerceIn(1f, 4f)
                                        pan = clampPan(pan + event.calculatePan(), newScale, size.width.toFloat())
                                        scale = newScale
                                        if (newScale == 1f) pan = Offset.Zero
                                        event.changes.forEach { it.consume() }
                                    } else if (scale > 1f) {
                                        // Zoomed in: one finger also moves sideways.
                                        val change = event.changes.first()
                                        val dx = change.position.x - change.previousPosition.x
                                        pan = clampPan(Offset(pan.x + dx, 0f), scale, size.width.toFloat())
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(onDoubleTap = {
                                if (scale > 1f) { scale = 1f; pan = Offset.Zero } else scale = 2f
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
                                translationX = pan.x
                            },
                        ) {
                            items(count, key = { it }) { index ->
                                PreviewPage(document, index, renderPx, pages)
                            }
                        }
                        Scrubber(
                            current = current,
                            count = count,
                            onJump = { scope.launch { listState.scrollToItem(it) } },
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

private fun clampPan(p: Offset, scale: Float, width: Float): Offset {
    val max = (width * (scale - 1f)) / 2f
    return Offset(p.x.coerceIn(-max, max), 0f)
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

/** A slim track on the right edge: drag the handle to jump through the pages. */
@Composable
private fun Scrubber(current: Int, count: Int, onJump: (Int) -> Unit, onStep: () -> Unit, modifier: Modifier = Modifier) {
    if (count < 2) return
    var height by remember { mutableIntStateOf(1) }
    var dragging by remember { mutableStateOf(false) }
    var dragPage by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val handle = with(density) { 44.dp.toPx() }
    val page = if (dragging) dragPage else current
    val y = (page.toFloat() / (count - 1)) * (height - handle)

    fun pageAt(yPx: Float): Int = ((yPx - handle / 2) / (height - handle) * (count - 1)).roundToInt().coerceIn(0, count - 1)

    Box(
        modifier
            .width(28.dp)
            .onSizeChanged { height = it.height.coerceAtLeast(1) }
            .pointerInput(count) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    dragging = true
                    var last = pageAt(down.position.y)
                    dragPage = last
                    onJump(last)
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val c = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        c.consume()
                        val p = pageAt(c.position.y)
                        if (p != last) {
                            last = p
                            dragPage = p
                            onJump(p)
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
                .size(width = 6.dp, height = 40.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
        )
        AnimatedVisibility(
            visible = dragging,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.offset { IntOffset(with(density) { (-72).dp.roundToPx() }, y.roundToInt()) },
        ) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primary) {
                Text(
                    "${page + 1} / $count",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}
