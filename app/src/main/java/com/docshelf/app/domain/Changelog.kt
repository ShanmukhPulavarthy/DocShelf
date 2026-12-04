package com.docshelf.app.domain

import androidx.annotation.DrawableRes
import com.docshelf.app.R

/** One change: a short title, a sentence or two, and an icon. */
data class Change(val title: String, val text: String, @param:DrawableRes val icon: Int)

/** One release in Settings → What's new. */
data class Release(val version: String, val date: String, val changes: List<Change>)

/** Newest first; the first entry is the current version. Add one for every new APK (CLAUDE.md). */
val Changelog: List<Release> = listOf(
    Release(
        "4.0", "December 2026",
        listOf(
            Change("Sorting your way", "Every tab, Starred and each folder remember their own sort, starting at Newest. Prefer one sort for everything? Settings → Appearance.", R.drawable.ic_sort),
            Change("Folders that know you", "Folders reopen on the type you last viewed, with the full type bar: swipe between types, reorder them, tap again to jump to the top. The Document cleaner has it too.", R.drawable.ic_folder),
            Change("Add files from inside", "Tap Add files in any folder to pick files for it, or create a folder right from the Save to DocShelf sheet.", R.drawable.ic_add),
            Change("Keep files out", "Remove any file from a folder, even one its keywords found. When renaming, untick a folder to keep the file out of it.", R.drawable.ic_label),
            Change("Imports that keep looking", "Imported folders now catch files you download later, matched by fingerprint. Backups on your phone are listed for one-tap import.", R.drawable.ic_backup),
            Change("Find duplicates", "Select files and choose Find duplicates to spot their copies and clear them out.", R.drawable.ic_cleaner),
            Change("A better preview", "Zoom right where you pinch, a round page bubble, and a livelier opening.", R.drawable.ic_doc_pdf),
            Change("Black theme", "A pure black theme for AMOLED screens, plus an optional floating sort bar.", R.drawable.ic_dark_mode),
            Change("Simpler selecting", "Two-finger selection works everywhere, Starred included, and the old hold-and-drag gesture is gone to make room for what's next.", R.drawable.ic_select_all),
            Change("Fixes and polish", "Quick taps after switching types open the right file, shortcuts can be restored from Settings after an icon change, a crisp vector app icon, and more haptics.", R.drawable.ic_check),
        ),
    ),
    Release(
        "3.6", "December 2026",
        listOf(
            Change("Opens in a blink", "DocShelf starts instantly again: your colours are ready straight away, and slower work waits until you're in.", R.drawable.ic_check),
            Change("Undo with a countdown", "Messages float above New folder with a 3-second ring. Tap Undo, or just shake your phone. Deleted folders can be undone too.", R.drawable.ic_history),
            Change("Backups made easy", "Backups are now .json files that WhatsApp and file managers recognise. Tap one, choose DocShelf, and it opens ready to import.", R.drawable.ic_backup),
            Change("Shortcuts that come back", "A message confirms each new home-screen shortcut, icons are darker, and after changing the app icon you can add them back in a tap.", R.drawable.ic_add_home),
            Change("APKs install again", "Install opens the APK's folder in Files: tap it there and Android's installer works as usual.", R.drawable.ic_doc_apk),
            Change("A calmer PDF preview", "Gentler zoom, a bolder scrubber that works on every PDF, and a soft bounce when it opens.", R.drawable.ic_doc_pdf),
            Change("Only the tabs you need", "Document types with no files on your phone are hidden. Want them all? Settings → Home screen.", R.drawable.ic_doc_all),
            Change("Haptics on every phone", "Phones without crisp taps now get a short, light vibration instead of nothing.", R.drawable.ic_vibration),
            Change("Talk to us", "Report a bug or suggest a feature from Settings, with your phone's details filled in.", R.drawable.ic_pin_bulb),
            Change("Familiar and tidy", "The classic sort buttons are back, folders have their full search bar, Settings icons are centred, sliders snap to dots, and the tab underline lines up.", R.drawable.ic_star),
        ),
    ),
    Release(
        "3.5", "November 2026",
        listOf(
            Change("Backup and sharing", "Save your settings and folders to a file and restore them anytime. Send chosen folders to a friend: their DocShelf finds the same files by fingerprint, even when they're named differently.", R.drawable.ic_backup),
            Change("A real PDF preview", "Pages scroll like a proper viewer, with pinch to zoom, a page scrubber on the side and an Open button. Hold a PDF's icon anywhere, even while selecting or renaming.", R.drawable.ic_doc_pdf),
            Change("On your home screen", "Add any file or folder to your home screen as its own icon, straight from its menu.", R.drawable.ic_add_home),
            Change("Discover DocShelf", "A new Features page shows everything DocShelf can do, and a short summary like this one appears after each update.", R.drawable.ic_palette),
            Change("Random font", "Tap shuffle on the Fonts tab to open a font at random; back in DocShelf, its card lights up.", R.drawable.ic_shuffle),
            Change("Haptics for more phones", "Feel no taps? Turn on Compatible haptics in Settings, made for phones like realme.", R.drawable.ic_vibration),
            Change("Smoother selecting", "Two fingers select from the very first touch on every screen, three-finger screenshots no longer select files, and the selection bar adapts to your shake action.", R.drawable.ic_select_all),
            Change("Cleaner layouts", "A compact folder header, a floating sort bar, softly fading edges, settings that look alike, centred symbols and smoother menus.", R.drawable.ic_star),
            Change("Reliable buttons", "The New folder button always answers your tap now.", R.drawable.ic_check),
        ),
    ),
    Release(
        "3.1", "November 2026",
        listOf(
            Change("Your wallpaper, your colours", "On Xiaomi, Redmi and Poco phones, DocShelf now builds its colours from your wallpaper instead of the fixed blue the system provides. Choose in Settings → Wallpaper colours.", R.drawable.ic_auto_mode),
            Change("Arrange pinned folders", "Pinned folder tabs can be dragged anywhere in the top bar, just like document types.", R.drawable.ic_pin_cap),
            Change("Pinned at a glance", "Pinned folders show their symbol on their card in Folders.", R.drawable.ic_folder),
            Change("More folder symbols", "Many more symbols for pinned folders, neatly grouped by topic.", R.drawable.ic_pin_speech),
            Change("Widget fixed", "The home-screen widget now lists your files on every launcher.", R.drawable.ic_doc_all),
            Change("Steadier tab dragging", "Dragged tabs no longer leave a shadow flickering behind in light mode.", R.drawable.ic_check),
        ),
    ),
    Release(
        "3.0", "November 2026",
        listOf(
            Change("Home-screen widget", "Your recent files, starred files or any folder on your home screen, in your wallpaper's colours. Tap a file to open it.", R.drawable.ic_doc_all),
            Change("Folders in the top bar", "Pin any folder as a tab next to your document types, with a symbol of your choice: book, flask, atom, circuit and more.", R.drawable.ic_pin_cap),
            Change("Select with a slide", "Press and hold a file, then slide over the others to select them all in one go. Two fingers work too, and starting on a selected file unselects.", R.drawable.ic_select_all),
            Change("Quick look", "Press and hold a PDF's icon to flip through its pages without leaving DocShelf. Turn on PDF thumbnails in Settings to see first pages on the cards.", R.drawable.ic_doc_pdf),
            Change("Recent", "A new sort shows the files you opened last at the top, in every tab and inside folders.", R.drawable.ic_history),
            Change("Save to DocShelf", "Share a document from any app and save it straight into a DocShelf folder.", R.drawable.ic_share),
            Change("Shortcuts and copies", "Long-press the app icon for Search, Starred and pinned folders. Copy selected files anywhere with Copy to….", R.drawable.ic_copy),
            Change("Better renaming", "When a name is taken, the other file appears with all its actions, so you can rename it instead. Shake can now rename too.", R.drawable.ic_edit),
            Change("Polished everywhere", "File types sit under their icons, selection bars float in folders too, each tab keeps its scroll position, and the wording across Settings is clearer.", R.drawable.ic_star),
        ),
    ),
    Release(
        "2.6", "November 2026",
        listOf(
            Change("Fast again", "Tapping, switching tabs, opening folders and selecting files are instant again: folders and suggestions are now only worked out when your files change, not on every tap.", R.drawable.ic_check),
            Change("Tabs answer every tap", "The tab bar only scrolls when the tab you pick is off-screen, so quick taps are never missed, and changing tabs is smoother.", R.drawable.ic_arrow_forward),
            Change("Type tabs in folders", "Folders with different kinds of files get the same tabs as the home screen, plus All Docs.", R.drawable.ic_folder),
            Change("Cleaner, same tabs", "The Document cleaner uses the home screen's tab bar too.", R.drawable.ic_cleaner),
            Change("Steady selection bar", "The selection bar floats over the list, always shows how many files are selected, and the + button no longer jumps.", R.drawable.ic_select_all),
        ),
    ),
    Release(
        "2.5", "November 2026",
        listOf(
            Change("Undo really undoes", "Undoing a swipe-delete no longer sends the file straight back to the trash.", R.drawable.ic_check),
            Change("Swipes that make sense", "File actions start only from the edge of a card. Swipe sideways anywhere else, even diagonally, to change tabs. Tune it all in Settings → Swipe areas.", R.drawable.ic_arrow_forward),
            Change("Select across tabs", "Your selection stays when you switch tabs, and the selection bar sits at the bottom so the list never jumps.", R.drawable.ic_select_all),
            Change("Batch rename", "Select several files and tap rename: go through them one by one with Save & next.", R.drawable.ic_edit),
            Change("Smarter keywords", "Keywords match whole words, so AP finds \"AP QB\" but not \"applied\" or .apk files. Each keyword sits in its own box.", R.drawable.ic_label),
            Change("Search that stays put", "The search bar is in the same place everywhere, the keyboard hides when you scroll, and DocShelf can open with search ready.", R.drawable.ic_search),
            Change("Tidier cleaner", "Duplicates are split by type, nothing is ticked until you choose, and results stay until you close the app.", R.drawable.ic_cleaner),
            Change("Snappier and safer", "Going back from Settings is instant, the Settings button ticks, and DocShelf no longer asks to install apps (APKs open in your file manager).", R.drawable.ic_settings),
            Change("Little touches", "A crisp double knock when you shake, real app icons on APK cards, compact folder menus and this new page.", R.drawable.ic_star),
        ),
    ),
    Release(
        "2.0", "November 2026",
        listOf(
            Change("APKs tab", "Every APK with its app icon, name and version.", R.drawable.ic_doc_apk),
            Change("Edge swipes and tab swipes", "File swipes from the card edges; swipe the list to change tabs.", R.drawable.ic_arrow_forward),
            Change("Rename that helps", "See the whole name, and get told right away if it's taken.", R.drawable.ic_edit),
            Change("Home screen your way", "Pick the tab DocShelf opens on and what All Docs shows.", R.drawable.ic_settings),
            Change("Document cleaner", "Find duplicate files and send extra copies to the trash.", R.drawable.ic_cleaner),
            Change("Shake", "Shake with files selected to delete, share or star them.", R.drawable.ic_vibration),
            Change("Material You icon", "An app icon in your wallpaper's colours (Android 12+).", R.drawable.ic_auto_mode),
        ),
    ),
    Release(
        "1.5", "November 2026",
        listOf(
            Change("Icon styles", "Theme, White, Purple or Dark, chosen in Settings. The default lets icon themes fill in the background.", R.drawable.ic_auto_mode),
        ),
    ),
    Release(
        "1.4", "November 2026",
        listOf(
            Change("Recently deleted", "Restore or permanently delete trashed files from Settings.", R.drawable.ic_delete),
            Change("One-tap star", "A star on every card adds it to Starred.", R.drawable.ic_star),
            Change("Better folders", "Drag to reorder, compact shapes and a calmer opening animation.", R.drawable.ic_folder),
        ),
    ),
    Release(
        "1.3", "November 2026",
        listOf(
            Change("Select many", "Tap a file's icon to select it, then share, star or delete several at once.", R.drawable.ic_select_all),
            Change("Compact menu", "Press and hold a file for a small menu right under your finger.", R.drawable.ic_more_vert),
            Change("Swipe actions", "Swipe a file to rename or delete it.", R.drawable.ic_arrow_forward),
        ),
    ),
    Release(
        "1.2", "November 2026",
        listOf(
            Change("File actions", "Rename, delete (with Undo), share and file info for every file.", R.drawable.ic_share),
            Change("Starred and Folders", "Star favourites and make folders that fill themselves by keyword.", R.drawable.ic_folder),
            Change("Page counts and Fonts", "See page counts on cards, and a new Fonts tab.", R.drawable.ic_doc_font),
            Change("Idea by Shanmukh #2", "With a little secret in Settings → About.", R.drawable.ic_star),
        ),
    ),
    Release("1.1", "October 2026", listOf(Change("Haptics everywhere", "Crisp taps on Xiaomi, realme and other phones too.", R.drawable.ic_vibration))),
    Release(
        "1.0", "October 2026",
        listOf(Change("First release", "Your PDFs, Word, PowerPoint, Excel and text files in tabs, with search and sorting.", R.drawable.ic_doc_all)),
    ),
)
