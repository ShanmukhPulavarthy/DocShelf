package com.docshelf.app.ui.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.docshelf.app.R
import com.docshelf.app.domain.Release
import kotlinx.coroutines.delay

/**
 * Shown once after DocShelf is updated: the highlights of the new version, sliding in one after
 * another under a slowly turning badge. "See all details" opens the full What's new page.
 */
@Composable
fun WhatsNewPopup(
    release: Release,
    showAfterUpdates: Boolean,
    onShowAfterUpdates: (Boolean) -> Unit,
    onSeeAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val spin = rememberInfiniteTransition(label = "badge")
    val angle by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(14_000, easing = LinearEasing)), label = "angle")
    val pop = remember { Animatable(0.4f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 300f)) }
    var keep by remember { mutableStateOf(showAfterUpdates) }
    val highlights = release.changes.take(5)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        ) {
            Column(Modifier.padding(top = 24.dp, start = 20.dp, end = 20.dp, bottom = 12.dp)) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .size(76.dp)
                            .graphicsLayer {
                                rotationZ = angle
                                scaleX = pop.value
                                scaleY = pop.value
                            }
                            .clip(MaterialShapes.Cookie9Sided.toShape())
                            .background(MaterialTheme.colorScheme.primaryContainer),
                    )
                    Icon(
                        painterResource(R.drawable.ic_star),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(34.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value },
                    )
                }
                Spacer(Modifier.size(14.dp))
                Text(
                    "What's new in ${release.version}",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "DocShelf was just updated. Here are the highlights.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp),
                )
                Column(
                    Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    highlights.forEachIndexed { i, change ->
                        val appear = remember { Animatable(0f) }
                        LaunchedEffect(Unit) {
                            delay(180L + i * 90L)
                            appear.animateTo(1f, tween(380))
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    alpha = appear.value
                                    translationY = (1f - appear.value) * 24.dp.toPx()
                                }
                                // Grouped cards: round at the top and bottom of the group.
                                .clip(
                                    RoundedCornerShape(
                                        topStart = if (i == 0) 20.dp else 6.dp,
                                        topEnd = if (i == 0) 20.dp else 6.dp,
                                        bottomStart = if (i == highlights.lastIndex) 20.dp else 6.dp,
                                        bottomEnd = if (i == highlights.lastIndex) 20.dp else 6.dp,
                                    ),
                                )
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(36.dp)
                                    .clip(MaterialShapes.Cookie6Sided.toShape())
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painterResource(change.icon),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(change.title, style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            keep = !keep
                            onShowAfterUpdates(keep)
                        }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Show this after updates",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = keep, onCheckedChange = {
                        keep = it
                        onShowAfterUpdates(it)
                    })
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onSeeAll, shapes = ButtonDefaults.shapes()) { Text("See all details") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text("Got it") }
                }
            }
        }
    }
}
