package com.docshelf.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.docshelf.app.R
import com.docshelf.app.domain.Change

/** Everything DocShelf can do, so it's easy to discover (Settings → Features). */
val Features: List<Change> = listOf(
    Change("Preview without leaving", "Press and hold a PDF's icon for a quick look: scroll the pages, pinch to zoom, jump with the scrubber. It works while you're selecting files and in the rename dialog too.", R.drawable.ic_doc_pdf),
    Change("Smart folders", "Give a folder a few keywords and it fills itself with every file whose name contains them, now and in future.", R.drawable.ic_label),
    Change("Pinned folders", "Pin any folder as its own tab in the top bar with a symbol of your choice, and arrange it among the document types.", R.drawable.ic_pin_cap),
    Change("Home-screen shortcuts", "Put a folder or a single file straight on your home screen, or long-press the app icon for Search, Starred and pinned folders.", R.drawable.ic_add_home),
    Change("Select with a slide", "Press and hold a file and slide over the others, or use two fingers, to select many in one go. Start on a selected file to unselect.", R.drawable.ic_select_all),
    Change("Shake to act", "With files selected, shake your phone to delete, share, star, file or rename them. Deleted something by mistake? Shake again within 3 seconds to undo.", R.drawable.ic_vibration),
    Change("Batch renaming", "Select several files and rename them one after another, with the full name always visible and clashes caught as you type.", R.drawable.ic_edit),
    Change("Save from any app", "Share a document from WhatsApp, Gmail or anywhere else to DocShelf and drop it straight into a folder.", R.drawable.ic_share),
    Change("Backup and sharing", "Save your settings and folders to a file, restore them later, or send your folders to a friend with the same subjects.", R.drawable.ic_backup),
    Change("Crisp haptics", "Every tap, tab and toggle answers with a short, precise tick, never a buzz.", R.drawable.ic_vibration),
    Change("Material 3 Expressive", "Shapes, motion and colours follow Google's latest design, in your wallpaper's colours.", R.drawable.ic_palette),
    Change("Tidy storage", "The Document cleaner finds duplicate files, and Recently deleted keeps anything you remove for 30 days.", R.drawable.ic_cleaner),
    Change("Recent and starred", "Star what matters, and sort by Recent to see what you opened last.", R.drawable.ic_star),
    Change("A little secret", "There's something hidden in DocShelf. Can you find it?", R.drawable.ic_egg),
)

/** Shown in place of "A little secret" once it's found. */
private val UnlockedEgg = Change("Secret unlocked ✦", "You found DocShelf's hidden surprise. Well spotted!", R.drawable.ic_sparkle)

@Composable
fun FeaturesScreen(onBack: () -> Unit) {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as com.docshelf.app.DocShelfApp
    val eggFound = app.settings.collectAsState().value.eggFound
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Features") },
                subtitle = { Text("Everything DocShelf can do") },
                navigationIcon = {
                    IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // The secret card changes once the easter egg has been found.
            val list = if (eggFound) Features.map { if (it.icon == R.drawable.ic_egg) UnlockedEgg else it } else Features
            itemsIndexed(list) { i, f -> ChangeCard(f, i, list.size) }
        }
    }
}
