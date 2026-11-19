package com.docshelf.app.ui.navigation

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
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
}

/** Home ↔ Settings. Transitions also drive the predictive back gesture (Android 14+). */
@Composable
fun AppNavHost() {
    val nav = rememberNavController()
    val slide = spring<IntOffset>(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow)

    NavHost(
        navController = nav,
        startDestination = Routes.HOME,
        enterTransition = { slideInHorizontally(slide) { it / 3 } + fadeIn() },
        exitTransition = { slideOutHorizontally(slide) { -it / 6 } + fadeOut() },
        popEnterTransition = { slideInHorizontally(slide) { -it / 6 } + fadeIn() },
        popExitTransition = { slideOutHorizontally(slide) { it / 3 } + fadeOut() + scaleOut(targetScale = 0.92f) },
    ) {
        composable(Routes.HOME) {
            HomeScreen(onOpenSettings = { nav.navigate(Routes.SETTINGS) { launchSingleTop = true } })
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { nav.popBackStack() },
                onOpenTrash = { nav.navigate(Routes.TRASH) { launchSingleTop = true } },
                onOpenCleaner = { nav.navigate(Routes.CLEANER) { launchSingleTop = true } },
                onOpenWhatsNew = { version -> nav.navigate("${Routes.WHATS_NEW}/$version") { launchSingleTop = true } },
            )
        }
        composable(Routes.CLEANER) {
            CleanerScreen(onBack = { nav.popBackStack() })
        }
        composable("${Routes.WHATS_NEW}/{version}") { entry ->
            WhatsNewScreen(version = entry.arguments?.getString("version").orEmpty(), onBack = { nav.popBackStack() })
        }
        composable(Routes.TRASH) {
            TrashScreen(onBack = { nav.popBackStack() })
        }
    }
}
