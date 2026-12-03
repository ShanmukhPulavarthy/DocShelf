package com.docshelf.app.ui.theme

import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * DocShelf's own Material You palette, made from the wallpaper's main colour.
 *
 * Why: some phones (Xiaomi / Redmi / Poco on HyperOS) hand apps a fixed blue system palette
 * instead of one generated from the wallpaper, so every "dynamic" app looks blue there. This
 * follows Material's "tonal spot" recipe: five tonal palettes from one seed colour (tone =
 * CIE L*, hue and chroma in CIE LCh, chroma reduced until the colour fits in sRGB).
 */
object WallpaperScheme {

    /** Phones whose system palette doesn't follow the wallpaper. */
    val systemPaletteUnreliable: Boolean
        get() = Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco")

    /** The wallpaper's main colour, or null (no wallpaper colours on this phone). */
    fun seed(context: Context): Int? = runCatching {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return null
        WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)?.primaryColor?.toArgb()
    }.getOrNull()

    private fun prefs(context: Context) = context.getSharedPreferences("wallpaper_colour", Context.MODE_PRIVATE)

    /** The wallpaper colour seen last time (instant), or null the very first time. */
    fun cachedSeed(context: Context): Int? = prefs(context).let { if (it.contains("seed")) it.getInt("seed", 0) else null }

    fun cacheSeed(context: Context, seed: Int) = prefs(context).edit().putInt("seed", seed).apply()

    fun scheme(seed: Int, dark: Boolean): ColorScheme {
        val (h, c) = hueChroma(seed)
        val a1 = Palette(h, maxOf(c, 36.0))
        val a2 = Palette(h, 16.0)
        val a3 = Palette(h + 60.0, 24.0)
        val n1 = Palette(h, 4.0)
        val n2 = Palette(h, 8.0)
        return if (!dark) {
            lightColorScheme(
                primary = a1(40), onPrimary = a1(100), primaryContainer = a1(90), onPrimaryContainer = a1(10),
                inversePrimary = a1(80),
                secondary = a2(40), onSecondary = a2(100), secondaryContainer = a2(90), onSecondaryContainer = a2(10),
                tertiary = a3(40), onTertiary = a3(100), tertiaryContainer = a3(90), onTertiaryContainer = a3(10),
                background = n1(98), onBackground = n1(10),
                surface = n1(98), onSurface = n1(10),
                surfaceVariant = n2(90), onSurfaceVariant = n2(30),
                surfaceTint = a1(40),
                inverseSurface = n1(20), inverseOnSurface = n1(95),
                outline = n2(50), outlineVariant = n2(80),
                surfaceBright = n1(98), surfaceDim = n1(87),
                surfaceContainerLowest = n1(100), surfaceContainerLow = n1(96), surfaceContainer = n1(94),
                surfaceContainerHigh = n1(92), surfaceContainerHighest = n1(90),
            )
        } else {
            darkColorScheme(
                primary = a1(80), onPrimary = a1(20), primaryContainer = a1(30), onPrimaryContainer = a1(90),
                inversePrimary = a1(40),
                secondary = a2(80), onSecondary = a2(20), secondaryContainer = a2(30), onSecondaryContainer = a2(90),
                tertiary = a3(80), onTertiary = a3(20), tertiaryContainer = a3(30), onTertiaryContainer = a3(90),
                background = n1(6), onBackground = n1(90),
                surface = n1(6), onSurface = n1(90),
                surfaceVariant = n2(30), onSurfaceVariant = n2(80),
                surfaceTint = a1(80),
                inverseSurface = n1(90), inverseOnSurface = n1(20),
                outline = n2(60), outlineVariant = n2(30),
                surfaceBright = n1(24), surfaceDim = n1(6),
                surfaceContainerLowest = n1(4), surfaceContainerLow = n1(10), surfaceContainer = n1(12),
                surfaceContainerHigh = n1(17), surfaceContainerHighest = n1(22),
            )
        }
    }

    /** One hue/chroma at any tone (0 = black … 100 = white). */
    private class Palette(val hue: Double, val chroma: Double) {
        operator fun invoke(tone: Int): Color = Color(fromLch(tone.toDouble(), chroma, hue))
    }

    // ---- CIE colour maths (sRGB, D65) ----

    private fun hueChroma(argb: Int): Pair<Double, Double> {
        val (l, a, b) = toLab(argb)
        var h = Math.toDegrees(atan2(b, a))
        if (h < 0) h += 360.0
        return h to sqrt(a * a + b * b).also { if (l <= 0) return h to 0.0 }
    }

    private fun lin(c: Int): Double {
        val v = c / 255.0
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    private fun toLab(argb: Int): Triple<Double, Double, Double> {
        val r = lin((argb shr 16) and 0xFF)
        val g = lin((argb shr 8) and 0xFF)
        val bl = lin(argb and 0xFF)
        val x = (0.4124 * r + 0.3576 * g + 0.1805 * bl) / 0.95047
        val y = 0.2126 * r + 0.7152 * g + 0.0722 * bl
        val z = (0.0193 * r + 0.1192 * g + 0.9505 * bl) / 1.08883
        fun f(t: Double) = if (t > 216.0 / 24389.0) cbrt(t) else (24389.0 / 27.0 * t + 16) / 116
        val fx = f(x)
        val fy = f(y)
        val fz = f(z)
        return Triple(116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz))
    }

    /** LCh → ARGB; chroma is lowered step by step until the colour fits in sRGB. */
    private fun fromLch(l: Double, chroma: Double, hue: Double): Int {
        if (l >= 100) return 0xFFFFFFFF.toInt()
        if (l <= 0) return 0xFF000000.toInt()
        var c = chroma
        while (true) {
            val rgb = labToRgb(l, c * cos(Math.toRadians(hue)), c * sin(Math.toRadians(hue)))
            if (rgb != null || c <= 0) return rgb ?: grey(l)
            c -= 1.0
        }
    }

    private fun grey(l: Double): Int = labToRgb(l, 0.0, 0.0) ?: 0xFF808080.toInt()

    private fun labToRgb(l: Double, a: Double, b: Double): Int? {
        val fy = (l + 16) / 116
        val fx = fy + a / 500
        val fz = fy - b / 200
        fun inv(t: Double) = if (t * t * t > 216.0 / 24389.0) t * t * t else (116 * t - 16) / (24389.0 / 27.0)
        val x = inv(fx) * 0.95047
        val y = inv(fy)
        val z = inv(fz) * 1.08883
        val r = 3.2406 * x - 1.5372 * y - 0.4986 * z
        val g = -0.9689 * x + 1.8758 * y + 0.0415 * z
        val bl = 0.0557 * x - 0.2040 * y + 1.0570 * z
        val eps = 0.0005
        if (r < -eps || g < -eps || bl < -eps || r > 1 + eps || g > 1 + eps || bl > 1 + eps) return null
        fun enc(v: Double): Int {
            val c = v.coerceIn(0.0, 1.0)
            val s = if (c <= 0.0031308) 12.92 * c else 1.055 * c.pow(1 / 2.4) - 0.055
            return (s * 255 + 0.5).toInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (enc(r) shl 16) or (enc(g) shl 8) or enc(bl)
    }
}
