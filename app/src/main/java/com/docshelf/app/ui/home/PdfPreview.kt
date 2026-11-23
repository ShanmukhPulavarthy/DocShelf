package com.docshelf.app.ui.home

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.docshelf.app.R
import com.docshelf.app.data.PdfPages
import com.docshelf.app.domain.Document

/** Quick look at a PDF, page by page, without leaving DocShelf. */
@Composable
fun PdfPreviewDialog(
    document: Document,
    pages: PdfPages,
    onOpen: () -> Unit,
    onPageTurn: () -> Unit,
    onDismiss: () -> Unit,
) {
    var index by remember { mutableIntStateOf(0) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    document.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
                BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    val widthPx = with(LocalDensity.current) { maxWidth.toPx().toInt() }
                    val page by produceState<Pair<Int, Bitmap>?>(null, index) { value = pages.render(document, index, widthPx) }
                    var count by remember { mutableIntStateOf(0) }
                    page?.first?.let { count = it }
                    Column {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 200.dp, max = 520.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White)
                                // Swipe the page sideways to turn it.
                                .pointerInput(count) {
                                    var total = 0f
                                    detectHorizontalDragGestures(
                                        onDragStart = { total = 0f },
                                        onHorizontalDrag = { change, amount ->
                                            change.consume()
                                            total += amount
                                        },
                                        onDragEnd = {
                                            val threshold = 56.dp.toPx()
                                            if (total < -threshold && count > 0 && index < count - 1) {
                                                onPageTurn(); index++
                                            } else if (total > threshold && index > 0) {
                                                onPageTurn(); index--
                                            }
                                        },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            AnimatedContent(page, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "page") { p ->
                                if (p == null) {
                                    LoadingIndicator()
                                } else {
                                    Image(
                                        p.second.asImageBitmap(),
                                        contentDescription = "Page ${index + 1}",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxWidth().aspectRatio(p.second.width.toFloat() / p.second.height),
                                    )
                                }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            IconButton(
                                onClick = { onPageTurn(); index-- },
                                enabled = index > 0,
                                shapes = IconButtonDefaults.shapes(),
                            ) { Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Previous page") }
                            Text(
                                if (count > 0) "Page ${index + 1} of $count" else " ",
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                            IconButton(
                                onClick = { onPageTurn(); index++ },
                                enabled = count > 0 && index < count - 1,
                                shapes = IconButtonDefaults.shapes(),
                            ) { Icon(painterResource(R.drawable.ic_arrow_forward), contentDescription = "Next page") }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text("Close") }
                    Spacer(Modifier.padding(4.dp))
                    Button(onClick = onOpen, shapes = ButtonDefaults.shapes()) { Text("Open") }
                }
            }
        }
    }
}
