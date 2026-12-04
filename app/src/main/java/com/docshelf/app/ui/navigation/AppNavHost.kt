package com.docshelf.app.ui.navigation

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.docshelf.app.ui.home.HomeScreen
import com.docshelf.app.ui.cleaner.CleanerScreen
import com.docshelf.app.ui.settings.SettingsScreen
import com.docshelf.app.ui.settings.WhatsNewScreen
import com.docshelf.app.ui.trash.TrashScreen

object Routes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val TRASH = "trash"
    const val WHATS_NEW = "whatsnew"
    const val CLEANER = "cleaner"
    const val FEATURES = "features"
    const val BACKUP = "backup?folder={folder}&import={import}"
    fun backup(folder: String? = null) = if (folder == null) "backup" else "backup?folder=$folder"
}

/** Home ↔ Settings. Transitions also drive the predictive back gesture (Android 14+). */
@Composable
fun AppNavHost() {
    val nav = rememberNavController()
    // A shortcut or widget opened while you were in Settings (or deeper): go back to the home
    // screen first, which then opens the folder / file / search.
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as com.docshelf.app.DocShelfApp
    val target by app.launchTarget.collectAsState()
    var importPreview by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<com.docshelf.app.data.Backup.Preview?>(null) }
    importPreview?.let { p ->
        com.docshelf.app.ui.backup.ImportPreviewDialog(p) { message ->
            importPreview = null
            if (message != null) android.widget.Toast.makeText(app, message, android.widget.Toast.LENGTH_LONG).show()
        }
    }
    androidx.compose.runtime.LaunchedEffect(target) {
        val t = target ?: return@LaunchedEffect
        if (t.startsWith("import:")) {
            // A backup file opened with DocShelf: its import preview pops up over whatever
            // screen is showing (handled below), so nothing else gets in its way.
            app.launchTarget.value = null
            val p = com.docshelf.app.data.Backup(app).read(android.net.Uri.parse(t.removePrefix("import:")))
            if (p == null) {
                android.widget.Toast.makeText(app, "That file isn't a DocShelf backup", android.widget.Toast.LENGTH_SHORT).show()
            } else {
                importPreview = p
            }
            return@LaunchedEffect
        }
        if (nav.currentDestination?.route != Routes.HOME) nav.popBackStack(Routes.HOME, inclusive = false)
    }
    // Quick, standard Material slide (no bounce): the page is in place in ~250 ms.
    val slide = tween<IntOffset>(durationMillis = 250, easing = FastOutSlowInEasing)
    val fade = tween<Float>(durationMillis = 200)

    NavHost(
        navController = nav,
        startDestination = Routes.HOME,
        enterTransition = { slideInHorizontally(slide) { it / 4 } + fadeIn(fade) },
        exitTransition = { slideOutHorizontally(slide) { -it / 8 } + fadeOut(fade) },
        popEnterTransition = { slideInHorizontally(slide) { -it / 8 } + fadeIn(fade) },
        popExitTransition = { slideOutHorizontally(slide) { it / 4 } + fadeOut(fade) },
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                onOpenSettings = { nav.navigate(Routes.SETTINGS) { launchSingleTop = true } },
                onOpenWhatsNew = { nav.navigate(Routes.WHATS_NEW) { launchSingleTop = true } },
                onExportFolder = { id -> nav.navigate(Routes.backup(id)) { launchSingleTop = true } },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { nav.popBackStack() },
                onOpenTrash = { nav.navigate(Routes.TRASH) { launchSingleTop = true } },
                onOpenCleaner = { nav.navigate(Routes.CLEANER) { launchSingleTop = true } },
                onOpenWhatsNew = { nav.navigate(Routes.WHATS_NEW) { launchSingleTop = true } },
                onOpenFeatures = { nav.navigate(Routes.FEATURES) { launchSingleTop = true } },
                onOpenBackup = { nav.navigate(Routes.backup()) { launchSingleTop = true } },
            )
        }
        composable(Routes.CLEANER) {
            CleanerScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.WHATS_NEW) {
            WhatsNewScreen(onBack = { nav.popBackStack() })
        }
        composable(
            Routes.BACKUP,
            arguments = listOf(
                androidx.navigation.navArgument("folder") { nullable = true; defaultValue = null },
                androidx.navigation.navArgument("import") { nullable = true; defaultValue = null },
            ),
        ) { entry ->
            com.docshelf.app.ui.backup.BackupScreen(
                onBack = { nav.popBackStack() },
                preselectFolder = entry.arguments?.getString("folder"),
                importUri = entry.arguments?.getString("import"),
            )
        }
        composable(Routes.FEATURES) {
            com.docshelf.app.ui.settings.FeaturesScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.TRASH) {
            TrashScreen(onBack = { nav.popBackStack() })
        }
    }
}
