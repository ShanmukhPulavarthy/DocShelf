package com.docshelf.app.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.docshelf.app.R
import com.docshelf.app.domain.DocTab
import com.docshelf.app.domain.DocType

@Immutable
data class DocColors(val accent: Color, val container: Color, val onContainer: Color)

private data class Palette(val light: DocColors, val dark: DocColors)

private val PdfPalette = Palette(
    light = DocColors(Color(0xFFD32F2F), Color(0xFFFFDAD6), Color(0xFF410002)),
    dark = DocColors(Color(0xFFFFB4AB), Color(0xFF5C1A16), Color(0xFFFFDAD6)),
)
private val WordPalette = Palette(
    light = DocColors(Color(0xFF1E5BD8), Color(0xFFDAE2FF), Color(0xFF001848)),
    dark = DocColors(Color(0xFFB0C6FF), Color(0xFF0F3A8A), Color(0xFFDAE2FF)),
)
private val PowerPointPalette = Palette(
    light = DocColors(Color(0xFFD9590B), Color(0xFFFFDBCB), Color(0xFF341000)),
    dark = DocColors(Color(0xFFFFB68F), Color(0xFF6E2C00), Color(0xFFFFDBCB)),
)
private val ExcelPalette = Palette(
    light = DocColors(Color(0xFF1E8E3E), Color(0xFFC7F0CF), Color(0xFF00210A)),
    dark = DocColors(Color(0xFF8AD8A0), Color(0xFF0B4F22), Color(0xFFC7F0CF)),
)
private val TextPalette = Palette(
    light = DocColors(Color(0xFF5F6368), Color(0xFFE3E3E8), Color(0xFF1B1C1F)),
    dark = DocColors(Color(0xFFC4C7CC), Color(0xFF3C3F44), Color(0xFFE3E3E8)),
)

private val FontPalette = Palette(
    light = DocColors(Color(0xFF00796B), Color(0xFFB2F0E6), Color(0xFF00201C)),
    dark = DocColors(Color(0xFF7ED9C9), Color(0xFF00504A), Color(0xFFB2F0E6)),
)

private val ApkPalette = Palette(
    light = DocColors(Color(0xFF4E7D18), Color(0xFFD5F0B2), Color(0xFF112000)),
    dark = DocColors(Color(0xFFA6D876), Color(0xFF2F5000), Color(0xFFD5F0B2)),
)

private val StarredPalette = Palette(
    light = DocColors(Color(0xFFB26A00), Color(0xFFFFDDB3), Color(0xFF291800)),
    dark = DocColors(Color(0xFFFFB951), Color(0xFF653E00), Color(0xFFFFDDB3)),
)

/** Tab accent: amber for Starred, theme primary for Folders and All, else the type colour. */
@Composable
fun tabColors(tab: DocTab): DocColors =
    if (tab == DocTab.Starred) paletteColors(StarredPalette) else docColors(tab.type)

/** Type colours outside Compose (home-screen widget): ARGB ints for (accent, container). */
fun staticDocColors(type: DocType, dark: Boolean): Pair<Int, Int> {
    val palette = when (type) {
        DocType.Pdf -> PdfPalette
        DocType.Word -> WordPalette
        DocType.PowerPoint -> PowerPointPalette
        DocType.Excel -> ExcelPalette
        DocType.Text -> TextPalette
        DocType.Font -> FontPalette
        DocType.Apk -> ApkPalette
    }
    val c = if (dark) palette.dark else palette.light
    return c.accent.toArgb() to c.container.toArgb()
}

/** Accent colours per type (PDF red, Word blue, PowerPoint orange, Excel green, Text gray, Fonts teal). */
@Composable
fun docColors(type: DocType?): DocColors {
    val palette = when (type) {
        DocType.Pdf -> PdfPalette
        DocType.Word -> WordPalette
        DocType.PowerPoint -> PowerPointPalette
        DocType.Excel -> ExcelPalette
        DocType.Text -> TextPalette
        DocType.Font -> FontPalette
        DocType.Apk -> ApkPalette
        null -> null
    }
    return paletteColors(palette)
}

@Composable
private fun paletteColors(palette: Palette?): DocColors {
    val dark = LocalDarkTheme.current
    val target = when {
        palette != null -> if (dark) palette.dark else palette.light
        else -> MaterialTheme.colorScheme.let { DocColors(it.primary, it.primaryContainer, it.onPrimaryContainer) }
    }
    // Crossfade together with the rest of the theme.
    val spec = tween<Color>(450)
    return DocColors(
        accent = animateColorAsState(target.accent, spec, label = "accent").value,
        container = animateColorAsState(target.container, spec, label = "container").value,
        onContainer = animateColorAsState(target.onContainer, spec, label = "onContainer").value,
    )
}

@DrawableRes
fun DocType?.iconRes(): Int = when (this) {
    DocType.Pdf -> R.drawable.ic_doc_pdf
    DocType.Word -> R.drawable.ic_doc_word
    DocType.PowerPoint -> R.drawable.ic_doc_slides
    DocType.Excel -> R.drawable.ic_doc_sheet
    DocType.Text -> R.drawable.ic_doc_text
    DocType.Font -> R.drawable.ic_doc_font
    DocType.Apk -> R.drawable.ic_doc_apk
    null -> R.drawable.ic_doc_all
}

@DrawableRes
fun DocTab.iconRes(): Int = when (this) {
    DocTab.Starred -> R.drawable.ic_star
    DocTab.Folders -> R.drawable.ic_folder
    else -> type.iconRes()
}
