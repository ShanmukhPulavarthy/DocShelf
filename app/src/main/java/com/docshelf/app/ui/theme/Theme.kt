package com.docshelf.app.ui.theme

import android.content.res.Configuration
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.docshelf.app.domain.ThemeMode

/** Whether the app is currently drawn dark (after applying the user's theme choice). */
val LocalDarkTheme = staticCompositionLocalOf { false }

/** Resolves the user's [ThemeMode] to light/dark. */
@Composable
fun isAppInDarkTheme(mode: ThemeMode): Boolean {
    // The application's configuration always reflects the real system mode (or, on
    // Android 12+, the app-level night mode we set), even if the Activity overrides it.
    val configuration = LocalConfiguration.current
    val appContext = LocalContext.current.applicationContext
    val systemDark = remember(configuration) {
        (appContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }
    return when (mode) {
        ThemeMode.Light -> false
        ThemeMode.Dark, ThemeMode.Black -> true
        ThemeMode.System -> systemDark
    }
}

@Composable
fun DocShelfTheme(
    darkTheme: Boolean,
    colorSource: com.docshelf.app.domain.ColorSource = com.docshelf.app.domain.ColorSource.Auto,
    /** Black theme: pure black backgrounds (AMOLED), with the same accent colours. */
    black: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as com.docshelf.app.DocShelfApp
    // Re-read the wallpaper colour whenever DocShelf comes to the front.
    val foreground by app.foregroundCount.collectAsState()
    val ownPalette = when (colorSource) {
        com.docshelf.app.domain.ColorSource.Wallpaper -> true
        com.docshelf.app.domain.ColorSource.System -> false
        com.docshelf.app.domain.ColorSource.Auto -> WallpaperScheme.systemPaletteUnreliable
    }
    // The wallpaper colour from last time is shown at once (a tiny local read); the real lookup,
    // which is slow on some phones (HyperOS), runs in the background and updates it if it changed.
    // (Asking the system during start-up made DocShelf take 1.5–2 s to appear.)
    var seed by remember(ownPalette) { mutableStateOf(if (ownPalette) WallpaperScheme.cachedSeed(context) else null) }
    LaunchedEffect(foreground, ownPalette) {
        if (!ownPalette) return@LaunchedEffect
        val fresh = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { WallpaperScheme.seed(context) }
        if (fresh != null && fresh != seed) {
            seed = fresh
            WallpaperScheme.cacheSeed(context, fresh)
        }
    }
    val currentSeed = seed
    val target = when {
        currentSeed != null -> remember(currentSeed, darkTheme) { WallpaperScheme.scheme(currentSeed, darkTheme) }
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialExpressiveTheme(
        colorScheme = animateColorScheme(if (black && darkTheme) target.blackened() else target),
        motionScheme = MotionScheme.expressive(),
        shapes = AppShapes,
        typography = AppTypography,
    ) {
        CompositionLocalProvider(
            LocalDarkTheme provides darkTheme,
            // Silence Compose's built-in haptics (e.g. text-selection long press): DocShelf
            // only ever plays crisp primitives through HapticsManager.
            LocalHapticFeedback provides NoHapticFeedback,
            content = content,
        )
    }
}

/** Smooth crossfade of every colour role when the theme changes. */
@Composable
private fun animateColorScheme(target: ColorScheme): ColorScheme {
    val spec: AnimationSpec<Color> = tween(durationMillis = 450)

    @Composable
    fun Color.animate(): Color = animateColorAsState(this, spec, label = "scheme").value

    return target.copy(
        primary = target.primary.animate(),
        onPrimary = target.onPrimary.animate(),
        primaryContainer = target.primaryContainer.animate(),
        onPrimaryContainer = target.onPrimaryContainer.animate(),
        inversePrimary = target.inversePrimary.animate(),
        secondary = target.secondary.animate(),
        onSecondary = target.onSecondary.animate(),
        secondaryContainer = target.secondaryContainer.animate(),
        onSecondaryContainer = target.onSecondaryContainer.animate(),
        tertiary = target.tertiary.animate(),
        onTertiary = target.onTertiary.animate(),
        tertiaryContainer = target.tertiaryContainer.animate(),
        onTertiaryContainer = target.onTertiaryContainer.animate(),
        background = target.background.animate(),
        onBackground = target.onBackground.animate(),
        surface = target.surface.animate(),
        onSurface = target.onSurface.animate(),
        surfaceVariant = target.surfaceVariant.animate(),
        onSurfaceVariant = target.onSurfaceVariant.animate(),
        surfaceTint = target.surfaceTint.animate(),
        inverseSurface = target.inverseSurface.animate(),
        inverseOnSurface = target.inverseOnSurface.animate(),
        error = target.error.animate(),
        onError = target.onError.animate(),
        errorContainer = target.errorContainer.animate(),
        onErrorContainer = target.onErrorContainer.animate(),
        outline = target.outline.animate(),
        outlineVariant = target.outlineVariant.animate(),
        scrim = target.scrim.animate(),
        surfaceBright = target.surfaceBright.animate(),
        surfaceDim = target.surfaceDim.animate(),
        surfaceContainer = target.surfaceContainer.animate(),
        surfaceContainerHigh = target.surfaceContainerHigh.animate(),
        surfaceContainerHighest = target.surfaceContainerHighest.animate(),
        surfaceContainerLow = target.surfaceContainerLow.animate(),
        surfaceContainerLowest = target.surfaceContainerLowest.animate(),
    )
}

private object NoHapticFeedback : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

/** Pure black surfaces for AMOLED screens; containers step up just enough to stay visible. */
private fun ColorScheme.blackened(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0D0D0F),
    surfaceContainer = Color(0xFF131316),
    surfaceContainerHigh = Color(0xFF1A1A1E),
    surfaceContainerHighest = Color(0xFF222226),
    surfaceBright = Color(0xFF2A2A2E),
)
