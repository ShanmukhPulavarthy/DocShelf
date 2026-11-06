package com.docshelf.app.ui.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposePath
import androidx.graphics.shapes.toPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.docshelf.app.R
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Camphiont = FontFamily(Font(R.font.camphiont))
private val Phantasmagoria = FontFamily(Font(R.font.phantasmagoria))

private const val NAME = "Shanmukh #2"
private const val TAPS_TO_UNLOCK = 8
private const val TAP_WINDOW_MS = 1_500L

/**
 * "Made by Shanmukh #2". The name is drawn in Camphiont.
 * Easter egg (like Android's build-number trick): tap the name 8 times in a row. Each tap gives
 * a light tick and a little squish; from the 4th tap a countdown appears. On the 8th the name
 * swaps to Phantasmagoria (and back next time) with a "ta-da" haptic and a burst of
 * Material shapes.
 */
@Composable
fun MadeByCard(
    alternate: Boolean,
    onTap: () -> Unit,
    onUnlocked: () -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    val scope = rememberCoroutineScope()
    var taps by remember { mutableIntStateOf(0) }
    var lastTap by remember { mutableLongStateOf(0L) }
    var burst by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    val squish = remember { Animatable(1f) }
    val wiggle = remember { Animatable(0f) }

    // The streak ends if the user pauses.
    LaunchedEffect(lastTap) {
        if (lastTap == 0L) return@LaunchedEffect
        delay(TAP_WINDOW_MS)
        taps = 0
    }
    LaunchedEffect(message) {
        if (message != null) {
            delay(2_800)
            message = null
        }
    }

    fun tap() {
        val now = System.currentTimeMillis()
        if (now - lastTap > TAP_WINDOW_MS) taps = 0
        lastTap = now
        taps++
        if (taps >= TAPS_TO_UNLOCK) {
            taps = 0
            onUnlocked()
            burst++
            message = if (!alternate) "Secret signature unlocked ✦" else "Classic signature is back ✦"
            scope.launch {
                squish.snapTo(1.25f)
                squish.animateTo(1f, motion.slowSpatialSpec())
            }
            scope.launch {
                wiggle.snapTo(-8f)
                wiggle.animateTo(0f, motion.slowSpatialSpec())
            }
        } else {
            onTap()
            scope.launch {
                squish.snapTo(0.9f)
                squish.animateTo(1f, motion.fastSpatialSpec())
            }
        }
    }

    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Box(Modifier.fillMaxWidth().heightIn(min = 170.dp), contentAlignment = Alignment.Center) {
            ShapeBurst(burst, Modifier.matchParentSize())
            Column(
                Modifier.padding(vertical = 20.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "Made by",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AnimatedContent(
                    targetState = alternate,
                    transitionSpec = {
                        (scaleIn(motion.slowSpatialSpec(), initialScale = 0.6f) + fadeIn(motion.defaultEffectsSpec()))
                            .togetherWith(scaleOut(motion.fastSpatialSpec(), targetScale = 1.3f) + fadeOut(motion.fastEffectsSpec()))
                    },
                    label = "signatureFont",
                ) { alt ->
                    Text(
                        text = NAME,
                        fontFamily = if (alt) Phantasmagoria else Camphiont,
                        fontSize = if (alt) 34.sp else 42.sp,
                        lineHeight = 56.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .graphicsLayer {
                                scaleX = squish.value
                                scaleY = squish.value
                                rotationZ = wiggle.value
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = ::tap,
                            )
                            .semantics { contentDescription = NAME },
                    )
                }
                Box(Modifier.height(22.dp), contentAlignment = Alignment.Center) {
                    val hint = when {
                        message != null -> message
                        taps >= 4 -> "${TAPS_TO_UNLOCK - taps} more ${if (TAPS_TO_UNLOCK - taps == 1) "tap" else "taps"}…"
                        else -> null
                    }
                    AnimatedContent(
                        targetState = hint,
                        transitionSpec = {
                            (slideInVertically(motion.fastSpatialSpec()) { it / 2 } + fadeIn(motion.fastEffectsSpec()))
                                .togetherWith(slideOutVertically(motion.fastSpatialSpec()) { -it / 2 } + fadeOut(motion.fastEffectsSpec()))
                        },
                        label = "hint",
                    ) { text ->
                        if (text != null) {
                            Text(
                                text,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (message != null) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

private class Particle(
    val path: Path,
    val color: Color,
    val angle: Float,
    val speed: Float,
    val sizePx: Float,
    val spin: Float,
    val startRotation: Float,
)

/** A one-second burst of expressive Material shapes, fired each time [trigger] increases. */
@Composable
private fun ShapeBurst(trigger: Int, modifier: Modifier = Modifier) {
    if (trigger == 0) return
    val density = LocalDensity.current
    val scheme = MaterialTheme.colorScheme
    val colors = listOf(
        scheme.primary, scheme.tertiary, scheme.secondary,
        Color(0xFFFFB300), Color(0xFFD32F2F), Color(0xFF1E5BD8), Color(0xFF1E8E3E),
    )
    val polygons = listOf(
        MaterialShapes.Sunny, MaterialShapes.Cookie4Sided, MaterialShapes.Clover4Leaf, MaterialShapes.Heart,
        MaterialShapes.Flower, MaterialShapes.Pill, MaterialShapes.SoftBurst, MaterialShapes.Diamond,
    )
    val shapes = remember { polygons.map { it.toPath().asComposePath() } }
    val particles = remember(trigger) {
        val rnd = Random(trigger * 7919L + System.nanoTime())
        List(30) {
            Particle(
                path = shapes[rnd.nextInt(shapes.size)],
                color = colors[rnd.nextInt(colors.size)],
                angle = rnd.nextFloat() * 2f * Math.PI.toFloat(),
                speed = with(density) { (140 + rnd.nextInt(260)).dp.toPx() },
                sizePx = with(density) { (9 + rnd.nextInt(10)).dp.toPx() },
                spin = rnd.nextFloat() * 720f - 360f,
                startRotation = rnd.nextFloat() * 360f,
            )
        }
    }
    val progress = remember(trigger) { Animatable(0f) }
    LaunchedEffect(trigger) { progress.animateTo(1f, tween(1_300, easing = LinearEasing)) }
    val gravity = with(density) { 420.dp.toPx() }

    Canvas(modifier) {
        val p = progress.value
        if (p >= 1f) return@Canvas
        val t = p * 1.3f // seconds
        val alpha = if (p < 0.6f) 1f else (1f - (p - 0.6f) / 0.4f)
        val pop = (p * 10f).coerceAtMost(1f)
        particles.forEach { particle ->
            val x = center.x + cos(particle.angle) * particle.speed * t
            val y = center.y + sin(particle.angle) * particle.speed * t + 0.5f * gravity * t * t
            val s = particle.sizePx * pop
            translate(x, y) {
                rotate(particle.startRotation + particle.spin * t, pivot = Offset.Zero) {
                    scale(s, s, pivot = Offset.Zero) {
                        translate(-0.5f, -0.5f) {
                            drawPath(particle.path, particle.color.copy(alpha = alpha.coerceIn(0f, 1f)))
                        }
                    }
                }
            }
        }
    }
}
