package com.docshelf.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.docshelf.app.DocShelfApp
import com.docshelf.app.data.DocumentRepository
import com.docshelf.app.data.SettingsRepository
import com.docshelf.app.domain.AppSettings
import com.docshelf.app.domain.DocTab
import com.docshelf.app.domain.Document
import com.docshelf.app.domain.SortField
import com.docshelf.app.domain.SortOption
import com.docshelf.app.domain.comparator
import com.docshelf.app.haptics.HapticsManager
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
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
) {
    fun documentsFor(tab: DocTab): List<Document> = documentsByTab[tab].orEmpty()
    fun countFor(tab: DocTab): Int = documentsFor(tab).size
}

@OptIn(FlowPreview::class)
class HomeViewModel(
    private val settings: StateFlow<AppSettings>,
    private val settingsRepository: SettingsRepository,
    private val documentRepository: DocumentRepository,
    private val haptics: HapticsManager,
) : ViewModel() {

    private val documents = MutableStateFlow<List<Document>?>(null)
    private val refreshing = MutableStateFlow(false)
    private val selectedTab = MutableStateFlow(DocTab.Pdf)
    private val sort = settings.map { it.sort }.distinctUntilChanged()
    private var loadJob: Job? = null

    private val _query = MutableStateFlow("")

    /** Raw text in the search field (updates on every keystroke). */
    val query: StateFlow<String> = _query.asStateFlow()

    private val debouncedQuery = _query
        .debounce { if (it.isBlank()) 0L else 150L }
        .map { it.trim() }
        .distinctUntilChanged()

    val uiState: StateFlow<HomeUiState> =
        combine(documents, refreshing, selectedTab, debouncedQuery, sort) { docs, isRefreshing, tab, q, sortOption ->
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
            )
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState(sort = settings.value.sort))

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
            if (refreshing.value) {
                // Let the expressive refresh indicator be seen instead of flickering.
                delay((MIN_REFRESH_MS - (System.currentTimeMillis() - started)).coerceAtLeast(0))
                refreshing.value = false
            }
        }
    }

    fun selectTab(tab: DocTab) {
        if (tab == selectedTab.value) return
        haptics.tabSwitch()
        selectedTab.value = tab
    }

    /** Called right before a document is handed to a viewer app. */
    fun onOpenDocument() = haptics.cardOpen()

    /** The pull-to-refresh gesture just crossed the point where releasing will refresh. */
    fun onRefreshThresholdReached() = haptics.refreshThreshold()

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
                HomeViewModel(app.settings, app.settingsRepository, app.documentRepository, app.haptics)
            }
        }
    }
}
