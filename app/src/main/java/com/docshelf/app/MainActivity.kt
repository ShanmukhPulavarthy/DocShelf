package com.docshelf.app

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docshelf.app.domain.ThemeMode
import com.docshelf.app.ui.navigation.AppNavHost
import com.docshelf.app.ui.theme.DocShelfTheme
import com.docshelf.app.ui.theme.isAppInDarkTheme

class MainActivity : ComponentActivity() {

    private val app get() = application as DocShelfApp

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        // Android 8–11: make this Activity's resources (window background, splash) match the
        // saved theme from the very first frame. Android 12+ uses the app-level night mode.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            val mode = (newBase.applicationContext as DocShelfApp).settings.value.themeMode
            if (mode != ThemeMode.System) {
                val night = if (mode == ThemeMode.Dark || mode == ThemeMode.Black) {
                    Configuration.UI_MODE_NIGHT_YES
                } else {
                    Configuration.UI_MODE_NIGHT_NO
                }
                val base = newBase.resources.configuration.uiMode
                applyOverrideConfiguration(
                    Configuration().apply {
                        uiMode = (base and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handleLaunch(intent)
    }

    /** Shortcut / widget taps carry where to go; Home picks it up from [DocShelfApp.launchTarget]. */
    private fun handleLaunch(intent: android.content.Intent?) {
        intent?.getStringExtra(com.docshelf.app.data.Shortcuts.EXTRA_TARGET)?.let { app.launchTarget.value = it }
        // A backup opened from another app: show the import screen for it.
        if (intent?.action == android.content.Intent.ACTION_VIEW && intent.data != null) {
            app.launchTarget.value = "import:" + intent.data.toString()
        }
    }

    override fun onStop() {
        super.onStop()
        // Leaving DocShelf: home-screen widgets pick up new files and recent opens.
        com.docshelf.app.widget.DocShelfWidget.refreshAll(this)
    }

    override fun onResume() {
        super.onResume()
        // Home re-scans the files only when the app itself comes back, not after Settings.
        (application as DocShelfApp).foregroundCount.value++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        applyAppNightMode(app.settings.value.themeMode)
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleLaunch(intent)

        setContent {
            val settings by app.settings.collectAsStateWithLifecycle()
            val dark = isAppInDarkTheme(settings.themeMode)

            LaunchedEffect(settings.themeMode) { applyAppNightMode(settings.themeMode) }
            LaunchedEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                )
            }

            DocShelfTheme(darkTheme = dark, colorSource = settings.colorSource, black = settings.themeMode == ThemeMode.Black) {
                androidx.compose.runtime.CompositionLocalProvider(com.docshelf.app.ui.home.LocalFloatingSort provides settings.floatingSort) {
                    AppNavHost()
                }
            }
        }
    }

    /**
     * Android 12+: store the choice with the system so even the system splash screen on the
     * next cold start uses the right light/dark colours.
     */
    private fun applyAppNightMode(mode: ThemeMode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val uiModeManager = getSystemService(UiModeManager::class.java) ?: return
        val target = when (mode) {
            ThemeMode.Light -> UiModeManager.MODE_NIGHT_NO
            ThemeMode.Dark, ThemeMode.Black -> UiModeManager.MODE_NIGHT_YES
            ThemeMode.System -> UiModeManager.MODE_NIGHT_AUTO
        }
        // No-op when unchanged; uiMode is in configChanges, so no Activity restart.
        uiModeManager.setApplicationNightMode(target)
    }
}
