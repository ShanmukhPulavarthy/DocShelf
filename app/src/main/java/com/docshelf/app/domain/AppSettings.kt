package com.docshelf.app.domain

/** [Black]: dark with pure black backgrounds (AMOLED). */
enum class ThemeMode { Light, Dark, System, Black }

/** [Opened]: last opened from DocShelf ("Recent"); never-opened files follow, newest first. */
enum class SortField { Name, DateModified, Size, Opened }

/** [ascending] means A→Z, oldest first, or smallest first. */
data class SortOption(val field: SortField, val ascending: Boolean) {
    /** Tapping the active option flips the direction; a new option starts at its natural default. */
    fun select(newField: SortField): SortOption =
        if (newField == field) copy(ascending = !ascending) else defaultFor(newField)

    companion object {
        val Default = SortOption(SortField.DateModified, ascending = false)

        fun defaultFor(field: SortField) = when (field) {
            SortField.Name -> SortOption(field, ascending = true)
            SortField.DateModified -> SortOption(field, ascending = false)
            SortField.Size -> SortOption(field, ascending = false)
            SortField.Opened -> SortOption(field, ascending = false)
        }
    }
}

/** What a horizontal swipe on a document does (chosen in Settings). */
enum class SwipeAction(val label: String) {
    None("Nothing"),
    Delete("Delete"),
    Rename("Rename"),
    Share("Share"),
    Star("Star / unstar"),
    AddToFolder("Add to folder"),
    Info("File info"),
    /** APKs only: open the system installer. */
    Install("Install"),
}

/** What shaking the phone does while files are selected. */
enum class ShakeAction(val label: String) {
    Off("Nothing (shake off)"),
    Delete("Delete"),
    Share("Share"),
    Star("Star / unstar"),
    AddToFolder("Add to folder"),
    Rename("Rename"),
    ClearSelection("Clear selection"),
}

/**
 * Selecting many files in one go. Starting on a file that is already selected unselects instead.
 * - Hold and drag: press and hold a file, then slide without lifting your finger.
 * - Two fingers: put two fingers on a file and slide.
 */
enum class DragSelect(val label: String) {
    Both("Hold and drag, or two fingers"),
    HoldAndDrag("Hold and drag"),
    TwoFingers("Two fingers"),
    Off("Off"),
}

/** Actions offered for normal documents (Install is APK-only). */
val DocumentSwipeActions: List<SwipeAction> = SwipeAction.entries - SwipeAction.Install

/**
 * File swipes start only on a thin strip at a card's edge; any other horizontal swipe (diagonal
 * too, if allowed) changes the tab. Tab changes win everywhere except those strips.
 */
data class SwipeAreas(
    /** File swipes only from the card edges (off = from anywhere on a card). */
    val edgeOnly: Boolean = true,
    /** Width of each edge strip, in dp (12–56). */
    val edgeWidthDp: Int = 28,
    /** Swipe left/right anywhere else to change tab. */
    val tabSwipes: Boolean = true,
    /** How far the finger must travel sideways to change tab, in dp (48–160). */
    val tabDistanceDp: Int = 80,
    /** Count slanted (diagonal) swipes too, not only flat sideways ones. */
    val diagonal: Boolean = true,
)

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val sort: SortOption = SortOption.Default,
    /**
     * Each place keeps its own sort (4.0): DocTab names ("Pdf"…), "starred" and "folder:<id>".
     * Anything not in the map uses [SortOption.Default] (Newest).
     */
    val sorts: Map<String, SortOption> = emptyMap(),
    val hapticsEnabled: Boolean = true,
    /** Top tabs in the user's order (press-and-hold a tab and drag to change it). */
    val tabOrder: List<DocTab> = DocTab.entries,
    /** About → "Idea by" name font: false = Camphiont, true = Phantasmagoria (easter egg). */
    val altSignature: Boolean = false,
    /** Swipe right (start → end). */
    val swipeRight: SwipeAction = SwipeAction.Rename,
    /** Swipe left (end → start). */
    val swipeLeft: SwipeAction = SwipeAction.Delete,
    /** Tab shown when the app starts (independent of the tab order). */
    val defaultTab: DocTab = DocTab.Pdf,
    /** Types the "All Docs" tab includes. */
    val allDocsTypes: Set<DocType> = DocType.entries.toSet() - DocType.Font - DocType.Apk,
    /** How file swipes and tab swipes share the screen (Settings → Swipe areas). */
    val swipeAreas: SwipeAreas = SwipeAreas(),
    /** Separate swipe actions for APK files. */
    val apkSwipeRight: SwipeAction = SwipeAction.Install,
    val apkSwipeLeft: SwipeAction = SwipeAction.Delete,
    val shakeAction: ShakeAction = ShakeAction.Delete,
    /** Put the cursor in the search bar (keyboard up) when DocShelf starts. */
    val searchOnStart: Boolean = false,
    /** Show the first page of PDFs on their cards instead of the type icon. */
    val pdfThumbnails: Boolean = false,
    val dragSelect: DragSelect = DragSelect.Both,
    /** The whole top bar's order: DocTab names and "pin:<folder id>". Empty = types, then pins. */
    val barOrder: List<String> = emptyList(),
    val colorSource: ColorSource = ColorSource.Auto,
    /** Dice button on the Fonts tab: opens a random font. */
    val randomFont: Boolean = true,
    /** Haptics for phones that don't confirm their crisp effects (e.g. realme). */
    val compatibleHaptics: Boolean = false,
    /** Show a short "What's new" pop-up after an update. */
    val whatsNewPopup: Boolean = true,
    /** versionCode whose What's new the user has seen (0 = fresh install). */
    val lastSeenVersion: Int = 0,
    /** Show tabs for document types that have no files on this phone. */
    val showAllTypes: Boolean = false,
    /** Sort buttons on a floating pill (3.5 look) instead of the classic row. */
    val floatingSort: Boolean = false,
    /** One sort for the whole app (key "all") instead of each tab / folder keeping its own. */
    val universalSort: Boolean = false,
    /** The About easter egg has been found at least once (Features shows it unlocked). */
    val eggFound: Boolean = false,
)

/** Where Material You colours come from. */
enum class ColorSource(val label: String) {
    /** DocShelf's own on phones whose system palette ignores the wallpaper (Xiaomi/Poco), else Android's. */
    Auto("Automatic"),
    System("Android's palette"),
    Wallpaper("From the wallpaper"),
}
