package com.docshelf.app.ui.home

import android.content.IntentSender
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.docshelf.app.DocShelfApp
import com.docshelf.app.data.DocumentRepository
import com.docshelf.app.data.FileActionResult
import com.docshelf.app.data.FileActions
import com.docshelf.app.data.PageCounter
import com.docshelf.app.data.PageInfo
import com.docshelf.app.data.SettingsRepository
import com.docshelf.app.domain.AppSettings
import com.docshelf.app.domain.DocTab
import com.docshelf.app.domain.DocType
import com.docshelf.app.domain.Document
import com.docshelf.app.domain.SortField
import com.docshelf.app.domain.SortOption
import com.docshelf.app.domain.comparator
import com.docshelf.app.haptics.HapticsManager
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    /** True until the first scan finishes. */
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val selectedTab: DocTab = DocTab.Pdf,
    /** The (debounced) query the lists are filtered by. */
    val activeQuery: String = "",
    val sort: SortOption = SortOption.Default,
    /** Matching documents per tab, already filtered by the search and sorted. */
    val documentsByTab: Map<DocTab, List<Document>> = emptyMap(),
    /** Tabs in the user's order. */
    val tabOrder: List<DocTab> = DocTab.entries,
    /** Increases each time the already-selected tab is tapped (list scrolls to the top). */
    val scrollToTopRequest: Int = 0,
) {
    fun documentsFor(tab: DocTab): List<Document> = documentsByTab[tab].orEmpty()
    fun countFor(tab: DocTab): Int = documentsFor(tab).size
}

/** One-off things the screen shows or launches. */
sealed interface HomeEvent {
    /** Snackbar; [undo] is set when the file can be restored from the trash. */
    data class Message(val text: String, val undo: Document? = null) : HomeEvent

    /** Android asks the user to confirm; [doneMessage] is shown if they agree. */
    data class Consent(val intentSender: IntentSender, val doneMessage: String) : HomeEvent
}

@OptIn(FlowPreview::class)
class HomeViewModel(
    private val settings: StateFlow<AppSettings>,
    private val settingsRepository: SettingsRepository,
    private val documentRepository: DocumentRepository,
    private val haptics: HapticsManager,
    private val fileActions: FileActions,
    private val pageCounter: PageCounter,
) : ViewModel() {

    private val _pageInfo = MutableStateFlow<Map<Long, PageInfo>>(emptyMap())

    /** Page / slide / sheet counts by document id; fills in gradually in the background. */
    val pageInfo: StateFlow<Map<Long, PageInfo>> = _pageInfo.asStateFlow()
    private var countJob: Job? = null
    private val scrollToTop = MutableStateFlow(0)

    private val _events = Channel<HomeEvent>(Channel.BUFFERED)
    val events: Flow<HomeEvent> = _events.receiveAsFlow()

    /** Deleted files go to the 30-day system trash (Android 11+), else permanently. */
    val hasTrash: Boolean get() = fileActions.hasTrash

    private val documents = MutableStateFlow<List<Document>?>(null)
    private val refreshing = MutableStateFlow(false)
    private val selectedTab = MutableStateFlow(DocTab.Pdf)
    private val sort = settings.map { it.sort }.distinctUntilChanged()
    private val tabOrder = settings.map { it.tabOrder }.distinctUntilChanged()
    private var loadJob: Job? = null

    private val _query = MutableStateFlow("")

    /** Raw text in the search field (updates on every keystroke). */
    val query: StateFlow<String> = _query.asStateFlow()

    private val debouncedQuery = _query
        .debounce { if (it.isBlank()) 0L else 150L }
        .map { it.trim() }
        .distinctUntilChanged()

    val uiState: StateFlow<HomeUiState> =
        combine(
            combine(documents, refreshing, selectedTab, ::Triple),
            debouncedQuery,
            sort,
            tabOrder,
            scrollToTop,
        ) { (docs, isRefreshing, tab), q, sortOption, order, scrollRequest ->
            val sorted = docs.orEmpty()
                .let { list -> if (q.isEmpty()) list else list.filter { it.name.contains(q, ignoreCase = true) } }
                .sortedWith(sortOption.comparator())
            HomeUiState(
                isLoading = docs == null,
                isRefreshing = isRefreshing,
                selectedTab = tab,
                activeQuery = q,
                sort = sortOption,
                documentsByTab = DocTab.entries.associateWith { t -> sorted.filter(t::matches) },
                tabOrder = order,
                scrollToTopRequest = scrollRequest,
            )
        }
            .flowOn(Dispatchers.Default)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                HomeUiState(sort = settings.value.sort, tabOrder = settings.value.tabOrder),
            )

    /** Re-scans storage. [fromPull] shows the pull-to-refresh indicator. */
    fun refresh(fromPull: Boolean = false) {
        if (fromPull) refreshing.value = true
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            val started = System.currentTimeMillis()
            val result = try {
                documentRepository.loadDocuments()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // e.g. permission revoked while scanning — show an empty list, not a crash.
                emptyList()
            }
            documents.value = result
            countPages(result)
            if (refreshing.value) {
                // Let the expressive refresh indicator be seen instead of flickering.
                delay((MIN_REFRESH_MS - (System.currentTimeMillis() - started)).coerceAtLeast(0))
                refreshing.value = false
            }
        }
    }

    /** Tapping the tab that is already open scrolls its list back to the top. */
    fun selectTab(tab: DocTab) {
        haptics.tabSwitch()
        if (tab == selectedTab.value) scrollToTop.value++ else selectedTab.value = tab
    }

    /** Tab drag: started (press-and-hold), passed another tab, dropped. */
    fun onTabDragStart() = haptics.longPress()
    fun onTabDragSwap() = haptics.tabSwitch()
    fun onTabDrop(order: List<DocTab>) {
        haptics.confirm()
        viewModelScope.launch { settingsRepository.setTabOrder(order) }
    }

    /** Shows cached counts at once, then reads the rest (PDFs and newest first). */
    private fun countPages(docs: List<Document>) {
        countJob?.cancel()
        countJob = viewModelScope.launch {
            _pageInfo.value = pageCounter.cached(docs)
            val todo = docs.filter { pageCounter.canCount(it) && !pageCounter.isCached(it) }
                .sortedWith(compareBy<Document> { it.type != DocType.Pdf }.thenByDescending { it.modifiedMillis })
            val found = HashMap(_pageInfo.value)
            try {
                todo.forEachIndexed { i, doc ->
                    pageCounter.count(doc)?.let { found[doc.id] = it }
                    if (i % 8 == 7 || i == todo.lastIndex) _pageInfo.value = HashMap(found)
                }
            } finally {
                withContext(NonCancellable) { pageCounter.save() }
            }
        }
    }

    /** Called right before a document is handed to a viewer app. */
    fun onOpenDocument() = haptics.cardOpen()

    /** The pull-to-refresh gesture just crossed the point where releasing will refresh. */
    fun onRefreshThresholdReached() = haptics.refreshThreshold()

    /** Press-and-hold on a document card. */
    fun onLongPress() = haptics.longPress()

    /** Any item in the actions sheet or a dialog button. */
    fun onMenuAction() = haptics.menuAction()

    fun validateName(document: Document, newBaseName: String): String? =
        fileActions.validateName(document, newBaseName)

    fun rename(document: Document, newBaseName: String) {
        viewModelScope.launch {
            val newName = newBaseName.trim() + document.extension.let { if (it.isEmpty()) "" else ".$it" }
            handle(fileActions.rename(document, newBaseName), "Renamed to “$newName”")
        }
    }

    fun delete(document: Document) {
        viewModelScope.launch {
            val trash = fileActions.hasTrash
            // Hide it right away; the re-scan confirms.
            documents.value = documents.value?.filterNot { it.id == document.id }
            handle(
                result = fileActions.delete(document),
                doneMessage = if (trash) "Moved “${document.name}” to the trash" else "Deleted “${document.name}”",
                undo = document.takeIf { trash },
            )
        }
    }

    fun restore(document: Document) {
        viewModelScope.launch { handle(fileActions.restore(document), "Restored “${document.name}”") }
    }

    /** The system confirmation dialog closed. */
    fun onConsentResult(approved: Boolean, doneMessage: String) {
        if (approved) {
            haptics.confirm()
            _events.trySend(HomeEvent.Message(doneMessage))
        }
        refresh()
    }

    private fun handle(result: FileActionResult, doneMessage: String, undo: Document? = null) {
        when (result) {
            FileActionResult.Done -> {
                haptics.confirm()
                _events.trySend(HomeEvent.Message(doneMessage, undo))
            }
            is FileActionResult.NeedsConsent -> _events.trySend(HomeEvent.Consent(result.intentSender, doneMessage))
            is FileActionResult.Failed -> _events.trySend(HomeEvent.Message(result.message))
        }
        refresh()
    }

    fun onQueryChange(text: String) {
        _query.value = text
    }

    fun clearQuery() {
        _query.value = ""
    }

    fun selectSort(field: SortField) {
        haptics.sortToggle()
        val next = settings.value.sort.select(field)
        viewModelScope.launch { settingsRepository.setSort(next) }
    }

    companion object {
        private const val MIN_REFRESH_MS = 700L

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as DocShelfApp
                HomeViewModel(app.settings, app.settingsRepository, app.documentRepository, app.haptics, app.fileActions, app.pageCounter)
            }
        }
    }
}
