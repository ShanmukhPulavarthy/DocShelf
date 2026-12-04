package com.docshelf.app

import android.app.Application
import com.docshelf.app.data.ApkInfoLoader
import com.docshelf.app.data.DocumentRepository
import com.docshelf.app.data.FileActions
import com.docshelf.app.data.PageCounter
import com.docshelf.app.data.ShelfStore
import com.docshelf.app.data.SettingsRepository
import com.docshelf.app.domain.AppSettings
import com.docshelf.app.haptics.HapticsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking

/** Simple manual dependency container — no DI framework needed for an app this size. */
class DocShelfApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var documentRepository: DocumentRepository
        private set
    lateinit var haptics: HapticsManager
        private set
    lateinit var fileActions: FileActions
        private set
    lateinit var pageCounter: PageCounter
        private set
    lateinit var shelf: ShelfStore
        private set

    /** Document cleaner results, kept in memory until the app process ends (no re-scan on reopen). */
    @Volatile
    var duplicateCache: List<com.docshelf.app.data.DuplicateGroup>? = null

    /** Increases every time the app comes to the front (MainActivity.onResume). */
    val foregroundCount = MutableStateFlow(0)

    /** Set by an app-icon shortcut or a widget ("search", "starred", "folder:<id>"); Home consumes it. */
    val launchTarget = MutableStateFlow<String?>(null)

    /** Created on first use (only when an APK card is shown). */
    val apkInfo: ApkInfoLoader by lazy { ApkInfoLoader(this) }
    val pdfPages: com.docshelf.app.data.PdfPages by lazy { com.docshelf.app.data.PdfPages(this) }
    /** One backup helper for the app (it remembers which files it already checked). */
    val backup: com.docshelf.app.data.Backup by lazy { com.docshelf.app.data.Backup(this) }

    /**
     * Current settings. The first value is read synchronously, before any Activity starts,
     * so the saved theme is applied to the very first frame (no light flash when starting
     * in dark mode). The preferences file is tiny, so this takes a few milliseconds.
     */
    lateinit var settings: StateFlow<AppSettings>
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        documentRepository = DocumentRepository(this)
        haptics = HapticsManager(this)
        fileActions = FileActions(this)
        pageCounter = PageCounter(this)
        shelf = ShelfStore(this, appScope)
        // App-icon shortcuts follow the pinned folders.
        // Shortcuts and widgets wait until the first screen is up, so start-up stays instant.
        shelf.data
            .onStart { kotlinx.coroutines.delay(STARTUP_GRACE_MS) }
            .map { d -> d.folders.filter { it.pinIcon != null } }
            .distinctUntilChanged()
            .onEach { com.docshelf.app.data.Shortcuts.publish(this, it) }
            .launchIn(appScope)
        // Widgets follow stars, opens and folders (debounced: a burst of changes = one reload).
        shelf.data
            .onStart { kotlinx.coroutines.delay(STARTUP_GRACE_MS) }
            .debounce(800)
            .onEach { com.docshelf.app.widget.DocShelfWidget.refreshAll(this) }
            .launchIn(appScope)
        val initial = runBlocking { settingsRepository.current() }
        settings = settingsRepository.settings.stateIn(appScope, SharingStarted.Eagerly, initial)
        settings.onEach {
            haptics.enabled = it.hapticsEnabled
        }.launchIn(appScope)
    }
}

private const val STARTUP_GRACE_MS = 2_500L
