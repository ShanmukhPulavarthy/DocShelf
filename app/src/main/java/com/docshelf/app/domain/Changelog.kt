package com.docshelf.app.domain

/** One release in Settings → What's new. */
data class Release(val version: String, val date: String, val changes: List<String>)

/** Newest first. Add an entry here for every new APK (see CLAUDE.md, versioning rule). */
val Changelog: List<Release> = listOf(
    Release(
        "2.0", "November 2026",
        listOf(
            "File swipes now start only from the outer edge of a card; the width is adjustable in Settings → Swipe areas.",
            "Swipe across the middle of the list to move to the next or previous tab.",
            "New APKs tab with each app's own icon, name and version. Tap to install; separate swipe actions for APKs.",
            "Back while searching closes the search instead of leaving the app.",
            "The selection bar sits under the search bar, so you can keep searching while selecting. Rename is in it when one file is selected.",
            "Choose the tab DocShelf opens on, and which types \"All Docs\" shows.",
            "Rename shows the whole name. If the name is taken it tells you right away and lets you open or delete the other file.",
            "Folder keywords ignore upper/lower case again; similar keywords (Assignment, assignments) are merged, and matching words from your files are suggested while typing.",
            "Search inside a folder.",
            "Starred → Select all selects only starred files. The Fonts tab counts fonts.",
            "Material You app icon style (Android 12+).",
            "Document cleaner: find duplicate files and send extra copies to the trash.",
            "Shake the phone with files selected to run an action (Delete by default).",
            "What's new pages, like this one.",
        ),
    ),
    Release(
        "1.5", "November 2026",
        listOf(
            "The app icon has a transparent background, so icon themes can fill it in.",
            "Settings → App icon: Theme, White, Purple or Dark.",
        ),
    ),
    Release(
        "1.4", "November 2026",
        listOf(
            "Undo after delete now reliably brings the file back.",
            "Settings → Recently deleted: restore or permanently delete trashed files.",
            "A star on every card: one tap adds it to Starred.",
            "Folders: hold and drag to reorder, no more menus popping up while scrolling, same compact shape for every folder, calmer opening animation.",
            "Add to folder has a Done button and scrolls when there are many folders.",
        ),
    ),
    Release(
        "1.3", "November 2026",
        listOf(
            "Drag folders to reorder them; suggestions moved below your folders.",
            "A compact menu opens where you press and hold.",
            "Select several files (tap the icon on the left) to share, star, add to a folder or delete them together.",
            "Swipe actions on files, chosen in Settings.",
        ),
    ),
    Release(
        "1.2", "November 2026",
        listOf(
            "Rename, delete (to the system trash, with Undo), share and file info for every file.",
            "Page, slide and sheet counts on the cards.",
            "Fonts tab; tap the open tab to jump to the top; hold and drag tabs to reorder.",
            "Starred and Folders: smart folders that fill themselves by keyword, normal folders, and suggestions.",
            "Made by Shanmukh #2, with a little secret.",
            "New app icon.",
        ),
    ),
    Release("1.1", "October 2026", listOf("Haptics work on phones without haptic primitives (Xiaomi, realme…).")),
    Release(
        "1.0", "October 2026",
        listOf(
            "First release: PDF, Word, PowerPoint, Excel and text files in tabs, with search, sorting and pull to refresh.",
            "Light, dark and system themes; crisp haptics.",
        ),
    ),
)
