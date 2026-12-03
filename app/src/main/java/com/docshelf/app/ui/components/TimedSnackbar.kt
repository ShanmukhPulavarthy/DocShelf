package com.docshelf.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** How long a message with Undo stays (also the shake-to-undo window). */
const val UNDO_WINDOW_MS = 3_000L

/**
 * DocShelf's message pill: a rounded bar with the text and, for Undo, a small ring that runs out
 * in [UNDO_WINDOW_MS] with the seconds left inside it.
 */
@Composable
fun TimedSnackbar(data: SnackbarData, modifier: Modifier = Modifier) {
    val undo = data.visuals.actionLabel
    val left = remember(data) { Animatable(1f) }
    LaunchedEffect(data) { if (undo != null) left.animateTo(0f, tween(UNDO_WINDOW_MS.toInt(), easing = LinearEasing)) }
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) {
        Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                data.visuals.message,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(vertical = 8.dp),
            )
            if (undo != null) {
                Spacer(Modifier.width(8.dp))
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp)) {
                    CircularProgressIndicator(
                        progress = { left.value },
                        color = MaterialTheme.colorScheme.inversePrimary,
                        trackColor = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.2f),
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(30.dp),
                    )
                    Text(
                        // Seconds left, rounded up: 3, 2, 1.
                        "${kotlin.math.ceil(left.value * UNDO_WINDOW_MS / 1000f).toInt().coerceAtLeast(1)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                TextButton(onClick = { data.performAction() }, shapes = ButtonDefaults.shapes()) {
                    Text(undo, color = MaterialTheme.colorScheme.inversePrimary, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
