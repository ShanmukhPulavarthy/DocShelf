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
import com.docshelf.app.data.ShelfStore
import com.docshelf.app.data.SettingsRepository
import com.docshelf.app.domain.AppSettings
import com.docshelf.app.domain.DocTab
import com.docshelf.app.domain.DocType
import com.docshelf.app.domain.Document
import com.docshelf.app.domain.Folder
import com.docshelf.app.domain.FolderSuggestion
import com.docshelf.app.domain.OpenStats
import com.docshelf.app.domain.parseKeywords
import com.docshelf.app.domain.suggestFolders
import com.docshelf.app.domain.folderContents
import com.docshelf.app.domain.nameWords
import android.os.SystemClock
import android.util.Log
import com.docshelf.app.domain.SortField
import com.docshelf.app.domain.SortOption
import com.docshelf.app.domain.ShakeAction
import com.docshelf.app.domain.SwipeAction
import com.docshelf.app.domain.SwipeAreas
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
    /** Starred documents (search applied). */
    val starred: List<Document> = emptyList(),
    val starredIds: Set<Long> = emptySet(),
    /** Most-opened documents from DocShelf, most first (search applied). */
    val frequent: List<Document> = emptyList(),
    /** User folders with their documents (folder list filtered by the search). */
    val folders: List<FolderEntry> = emptyList(),
    /** Smart folders the app proposes; nothing is created until the user approves. */
    val suggestions: List<FolderSuggestion> = emptyList(),
    /** The folder being viewed, or null. */
    val openFolder: FolderEntry? = null,
    /** Multi-select (Gmail style). Empty = not selecting. */
    val selectedIds: Set<Long> = emptySet(),
    val swipe: SwipePrefs = SwipePrefs(),
    /** Folders pinned to the top bar (documents filtered by the search), in folder order. */
    val pins: List<FolderEntry> = emptyList(),
    /** Every place's own sort (see [AppSettings.sorts]). */
    val sorts: Map<String, SortOption> = emptyMap(),
    /** The pinned folder whose tab is open (instead of [selectedTab]), or null. */
    val selectedPin: String? = null,
    /** The whole top bar in order: [DocTab]s and pinned folder ids (String). */
    val barOrder: List<Any> = emptyList(),
) {
    val selectedPinEntry: FolderEntry? get() = selectedPin?.let { id -> pins.firstOrNull { it.folder.id == id } }

    val isSelecting: Boolean get() = selectedIds.isNotEmpty()

    /** Documents visible right now (what "Select all" selects). */
    fun visibleDocuments(): List<Document> = when {
        openFolder != null -> openFolder.documents
        selectedPinEntry != null -> selectedPinEntry!!.documents
        // Select all on Starred means the starred files, not "Frequently opened".
        selectedTab == DocTab.Starred -> starred
        selectedTab == DocTab.Folders -> emptyList()
        else -> documentsFor(selectedTab)
    }

    fun documentsFor(tab: DocTab): List<Document> = documentsByTab[tab].orEmpty()
    fun countFor(tab: DocTab): Int = when (tab) {
        DocTab.Starred -> starred.size
        DocTab.Folders -> folders.size
        else -> documentsFor(tab).size
    }
}

/** Swipe-related settings, bundled for the lists. */
data class SwipePrefs(
    val right: SwipeAction = SwipeAction.Rename,
    val left: SwipeAction = SwipeAction.Delete,
    val apkRight: SwipeAction = SwipeAction.Install,
    val apkLeft: SwipeAction = SwipeAction.Delete,
    val areas: SwipeAreas = SwipeAreas(),
)

data class FolderEntry(val folder: Folder, val documents: List<Document>)

/** One-off things the screen shows or launches. */
sealed interface HomeEvent {
    /** Snackbar; [undo] is set when the file can be restored from the trash. */
    data class Message(
        val text: String,
        val undo: List<Document>? = null,
        /** Undo that isn't a file restore (e.g. a deleted folder). */
        val onUndo: (() -> Unit)? = null,
    ) : HomeEvent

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
    private val shelf: ShelfStore,
    /** Looks for files imported folders are still waiting for (see Backup.matchPending). */
    private val pendingMatcher: suspend (List<Document>) -> Unit = {},
) : ViewModel() {

    private val openFolderId = MutableStateFlow<String?>(null)
    private val selectedPin = MutableStateFlow<String?>(null)
    private val selection = MutableStateFlow<Set<Long>>(emptySet())
    private val swipes = settings.map {
        Pair(
            SwipePrefs(
                right = it.swipeRight,
                left = it.swipeLeft,
                apkRight = it.apkSwipeRight,
                apkLeft = it.apkSwipeLeft,
                areas = it.swipeAreas,
            ),
            it.allDocsTypes,
        )
    }.distinctUntilChanged()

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
    private val selectedTab = MutableStateFlow(settings.value.defaultTab)
    /** Each place's sort; with "Same sort everywhere" every key resolves to the shared "all" sort. */
    private val sorts = settings.map { s ->
        if (!s.universalSort) s.sorts else {
            val one = s.sorts[UNIVERSAL_KEY] ?: SortOption.Default
            UniversalSorts(one)
        }
    }.distinctUntilChanged()
    private val tabOrder = settings.map { Triple(it.tabOrder, it.barOrder, it.showAllTypes) }.distinctUntilChanged()
    private var loadJob: Job? = null

    private val _query = MutableStateFlow("")

    /** Raw text in the search field (updates on every keystroke). */
    val query: StateFlow<String> = _query.asStateFlow()

    private val debouncedQuery = _query
        .debounce { if (it.isBlank()) 0L else 150L }
        .map { it.trim() }
        .distinctUntilChanged()

    /**
     * The expensive part — sorting, folder contents, suggestions — recomputed only when the files,
     * the sort or the folders change. Tab switches, selection and search reuse it, so they stay
     * instant. (In 2.5 all of this ran on every tap, which made everything feel slow.)
     */
    private class Library(
        val loaded: Boolean,
        val all: List<Document>,
        val byId: Map<Long, Document>,
        val folders: List<FolderEntry>,
        val suggestions: List<FolderSuggestion>,
        /** Each type tab sorted by its own sort (before search). */
        val byTab: Map<DocTab, List<Document>> = emptyMap(),
        /** Everything sorted by Starred's sort (filtered to stars later). */
        val starredOrder: List<Document> = emptyList(),
        val sorts: Map<String, SortOption> = emptyMap(),
    )

    private val library = combine(documents, sorts, shelf.data) { docs, sortMap, shelfData ->
        val started = SystemClock.elapsedRealtime()
        val opened = { id: Long -> shelfData.opens[id]?.lastMillis ?: 0L }
        fun sortOf(key: String) = sortMap[key] ?: SortOption.Default
        // Base order: Newest. Each tab, Starred and every folder then gets its own sort.
        val all = docs.orEmpty().sortedWith(SortOption.Default.comparator(opened))
        val words = all.associate { it.id to nameWords(it.name) }
        val contents = folderContents(shelfData.folders, all, words)
        val types = DocTab.entries.filter { it.kind == DocTab.Kind.Type || it == DocTab.All }
        Library(
            loaded = docs != null,
            all = all,
            byId = all.associateBy { it.id },
            folders = shelfData.folders.mapIndexed { i, f ->
                val s = sortOf("folder:${f.id}")
                FolderEntry(f, if (s == SortOption.Default) contents[i] else contents[i].sortedWith(s.comparator(opened)))
            },
            suggestions = if (docs != null) suggestFolders(all, shelfData) else emptyList(),
            byTab = types.associateWith { t ->
                val s = sortOf(t.name)
                val list = if (t == DocTab.All) all else all.filter(t::matches)
                if (s == SortOption.Default) list else list.sortedWith(s.comparator(opened))
            },
            starredOrder = sortOf("starred").let { s -> if (s == SortOption.Default) all else all.sortedWith(s.comparator(opened)) },
            sorts = sortMap,
        ).also { Log.d("DocShelfPerf", "library: ${all.size} files in ${SystemClock.elapsedRealtime() - started} ms") }
    }.flowOn(Dispatchers.Default)

    val uiState: StateFlow<HomeUiState> =
        combine(
            combine(library, refreshing, combine(selectedTab, selectedPin, ::Pair), ::Triple),
            combine(debouncedQuery, sorts, tabOrder, ::Triple),
            scrollToTop,
            combine(shelf.data, selection, swipes, ::Triple),
            openFolderId,
        ) { (lib, isRefreshing, tabs), (q, sortMap, orders), scrollRequest, (shelfData, selected, swipe), folderId ->
            val all = lib.all
            val sorted = if (q.isEmpty()) all else all.filter { it.name.contains(q, ignoreCase = true) }
            val byId = lib.byId
            val folders = lib.folders
            val tab = tabs.first
            val pins = folders.filter { it.folder.pinIcon != null }.map { e ->
                if (q.isEmpty()) e else e.copy(documents = e.documents.filter { it.name.contains(q, ignoreCase = true) })
            }
            // Types with no files on this phone (e.g. no APKs) are left out of the bar, unless
            // Settings → Show all document types is on, or that tab is the one open right now.
            val present = lib.all.mapTo(HashSet()) { it.type }
            fun shown(t: DocTab) = orders.third || t.kind != DocTab.Kind.Type || t.type in present || t == tab
            val order = orders.first.filter(::shown)
            HomeUiState(
                barOrder = barOrder(order, pins.map { it.folder.id }, orders.second),
                pins = pins,
                selectedPin = tabs.second?.takeIf { id -> pins.any { it.folder.id == id } },
                starred = lib.starredOrder.filter { it.id in shelfData.starred && (q.isEmpty() || it.name.contains(q, ignoreCase = true)) },
                starredIds = shelfData.starred,
                frequent = shelfData.opens.entries
                    .sortedWith(compareByDescending<Map.Entry<Long, OpenStats>> { it.value.count }.thenByDescending { it.value.lastMillis })
                    .mapNotNull { byId[it.key] }
                    .filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }
                    .take(FREQUENT_LIMIT),
                folders = if (q.isEmpty()) {
                    folders
                } else {
                    folders.filter { e ->
                        e.folder.name.contains(q, ignoreCase = true) ||
                            e.folder.keywords.any { it.contains(q, ignoreCase = true) }
                    }
                },
                suggestions = if (q.isEmpty()) lib.suggestions else emptyList(),
                openFolder = folders.firstOrNull { it.folder.id == folderId },
                selectedIds = selected.filterTo(HashSet()) { it in byId },
                swipe = swipe.first,
                isLoading = !lib.loaded,
                isRefreshing = isRefreshing,
                selectedTab = tab,
                activeQuery = q,
                sorts = sortMap,
                sort = sortMap[sortKey(tab, tabs.second)] ?: SortOption.Default,
                documentsByTab = DocTab.entries.associateWith { t ->
                    val base = lib.byTab[t].orEmpty()
                    val searched = if (q.isEmpty()) base else base.filter { it.name.contains(q, ignoreCase = true) }
                    if (t == DocTab.All) searched.filter { it.type in swipe.second } else searched
                },
                tabOrder = order,
                scrollToTopRequest = scrollRequest,
            )
        }
            .flowOn(Dispatchers.Default)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                HomeUiState(tabOrder = settings.value.tabOrder),
            )

    private var lastForeground = -1
    private var searchOnStartUsed = false

    /** True once per app start when "Search on start" is on. */
    fun takeSearchOnStart(): Boolean {
        if (searchOnStartUsed) return false
        searchOnStartUsed = true
        return settings.value.searchOnStart
    }

    /** Called with the app's foreground counter; each value triggers at most one scan. */
    fun onAppForeground(count: Int) {
        if (count == lastForeground && documents.value != null) return
        lastForeground = count
        refresh()
    }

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
            // Files an imported folder is still waiting for (downloaded after the import).
            launch { runCatching { pendingMatcher(result) } }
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
        // The selection is kept: pick files in several tabs, then act on all of them together.
        if (tab == selectedTab.value && selectedPin.value == null) scrollToTop.value++ else {
            selectedTab.value = tab
            selectedPin.value = null
        }
    }

    /** A pinned folder's tab. */
    fun selectPin(id: String) {
        haptics.tabSwitch()
        if (selectedPin.value == id) scrollToTop.value++ else selectedPin.value = id
    }

    fun setPin(folder: Folder, icon: String?) {
        haptics.confirm()
        shelf.setPin(folder.id, icon)
        if (icon == null && selectedPin.value == folder.id) selectedPin.value = null
    }

    /** Swipe across the middle of the list: next (+1) or previous (-1) tab in the user's order. */
    fun swipeTab(direction: Int) {
        val order: List<Any> = uiState.value.barOrder
        val current: Any = uiState.value.selectedPin ?: selectedTab.value
        when (val next = order.getOrNull(order.indexOf(current) + direction) ?: return) {
            is DocTab -> selectTab(next)
            is String -> selectPin(next)
        }
    }

    /** Tab drag: started (press-and-hold), passed another tab, dropped. */
    fun onTabDragStart() = haptics.longPress()
    fun onTabDragSwap() = haptics.tabSwitch()
    fun onTabDrop(order: List<Any>) {
        haptics.confirm()
        val keys = order.map { if (it is DocTab) it.name else "pin:$it" }
        viewModelScope.launch { settingsRepository.setBarOrder(keys, order.filterIsInstance<DocTab>()) }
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
    fun onOpenDocument(document: Document) {
        haptics.cardOpen()
        shelf.recordOpen(document.id)
    }

    // ---- Starred & folders -------------------------------------------------------------

    fun toggleStar(document: Document) {
        haptics.confirm()
        val wasStarred = document.id in shelf.data.value.starred
        shelf.toggleStar(document.id)
        _events.trySend(HomeEvent.Message(if (wasStarred) "Removed from Starred" else "Added to Starred"))
    }

    fun openFolder(folder: Folder) {
        haptics.cardOpen()
        openFolderId.value = folder.id
    }

    /** From a shortcut or widget: a pinned folder opens as its tab, any other in the folder view. */
    fun openFolderById(id: String) {
        val folder = shelf.data.value.folders.firstOrNull { it.id == id } ?: return
        openFolderId.value = null
        if (folder.pinIcon != null) selectPin(id) else openFolder(folder)
    }

    fun documentById(id: Long): Document? = documents.value?.firstOrNull { it.id == id }

    fun closeFolder() {
        openFolderId.value = null
    }

    /** Keywords given → smart folder; none → normal folder. [addDoc] goes straight in. */
    fun createFolder(name: String, keywordsText: String, addDocs: List<Document> = emptyList()) {
        val keywords = parseKeywords(keywordsText)
        val finalName = name.trim().ifEmpty { keywords.firstOrNull() ?: "New folder" }
        haptics.confirm()
        shelf.createFolder(finalName, keywords, addDocs.map { it.id }.toSet())
        _events.trySend(
            HomeEvent.Message(
                when {
                    addDocs.isNotEmpty() -> "Added to “$finalName”"
                    keywords.isEmpty() -> "Folder “$finalName” created"
                    else -> "Smart folder “$finalName” created"
                },
            ),
        )
    }

    fun updateFolder(folder: Folder, name: String, keywordsText: String) {
        val keywords = parseKeywords(keywordsText)
        haptics.confirm()
        shelf.updateFolder(folder.id, name.trim().ifEmpty { keywords.firstOrNull() ?: folder.name }, keywords)
    }

    fun deleteFolder(folder: Folder) {
        haptics.confirm()
        if (openFolderId.value == folder.id) openFolderId.value = null
        val index = shelf.data.value.folders.indexOfFirst { it.id == folder.id }
        shelf.deleteFolder(folder.id)
        _events.trySend(
            HomeEvent.Message("Folder “${folder.name}” deleted. Your files were not touched.", onUndo = {
                haptics.confirm()
                shelf.insertFolder(folder, index)
            }),
        )
    }

    /**
     * Takes files out of a folder. Hand-added links are dropped; files the folder's keywords match
     * are kept out from now on (so "AC circuit" stays out of an Applied Chemistry "AC" folder).
     */
    fun removeFromFolder(folder: Folder, docs: List<Document>) {
        if (docs.isEmpty()) return
        haptics.confirm()
        selection.value = emptySet()
        docs.forEach { shelf.setExcluded(folder.id, it.id, keepOut = true) }
        val before = folder
        _events.trySend(
            HomeEvent.Message(
                if (docs.size == 1) "Removed “${docs[0].name}” from “${folder.name}”" else "Removed ${docs.size} files from “${folder.name}”",
                onUndo = {
                    haptics.confirm()
                    docs.forEach { d ->
                        shelf.setExcluded(folder.id, d.id, keepOut = false)
                        if (d.id in before.docIds) shelf.setInFolder(folder.id, d.id, true)
                    }
                },
            ),
        )
    }

    fun smartFolders(): List<Folder> = shelf.data.value.folders.filter { it.isSmart }

    /** From the rename dialog: keep a file out of (or let it back into) a smart folder. */
    fun keepOut(folder: Folder, document: Document, out: Boolean) = shelf.setExcluded(folder.id, document.id, out)

    fun setInFolder(folder: Folder, document: Document, inFolder: Boolean) {
        haptics.menuAction()
        shelf.setInFolder(folder.id, document.id, inFolder)
        _events.trySend(
            HomeEvent.Message(if (inFolder) "Added to “${folder.name}”" else "Removed from “${folder.name}”"),
        )
    }

    fun approveSuggestion(suggestion: FolderSuggestion) = createFolder(suggestion.keyword, suggestion.keyword)

    fun dismissSuggestion(suggestion: FolderSuggestion) {
        haptics.menuAction()
        shelf.dismissSuggestion(suggestion.keyword)
    }

    /** Live count for the create/edit form ("Matches 14 files"). */
    fun similarKeywords(typed: String, already: List<String>) =
        com.docshelf.app.domain.similarKeywords(documents.value.orEmpty(), typed, already)

    fun countMatches(keywordsText: String): Int {
        val keywords = parseKeywords(keywordsText)
        if (keywords.isEmpty()) return 0
        val probe = Folder("", "", keywords)
        return documents.value.orEmpty().count(probe::contains)
    }

    fun onFabClick() = haptics.menuAction()

    fun onFolderDragStart() = haptics.longPress()
    fun onFolderDragSwap() = haptics.tabSwitch()
    fun reorderFolders(ids: List<String>) {
        haptics.confirm()
        shelf.reorderFolders(ids)
    }

    /** Every folder with its documents, ignoring the search (for "Add to folder"). */
    /** Every file DocShelf found (newest first), for the "add files to this folder" picker. */
    fun allDocuments(): List<Document> = documents.value.orEmpty().sortedByDescending { it.modifiedMillis }

    /** Adds files to a folder by hand (the "+" inside a folder). */
    fun addToFolder(folder: Folder, docs: List<Document>) {
        if (docs.isEmpty()) return
        haptics.confirm()
        docs.forEach { shelf.setInFolder(folder.id, it.id, true) }
        _events.trySend(HomeEvent.Message("Added ${docs.size} ${if (docs.size == 1) "file" else "files"} to “${folder.name}”"))
    }

    fun allFolders(): List<FolderEntry> {
        val all = documents.value.orEmpty()
        return shelf.data.value.folders.map { f -> FolderEntry(f, all.filter(f::contains)) }
    }

    /** The pull-to-refresh gesture just crossed the point where releasing will refresh. */
    fun onRefreshThresholdReached() = haptics.refreshThreshold()

    /** Press-and-hold on a document card. */
    fun onLongPress() = haptics.longPress()

    /** Any item in the actions sheet or a dialog button. */
    fun onMenuAction() = haptics.menuAction()

    /** The listed document that already uses this name in the same folder, if any. */
    fun findNameClash(document: Document, newBaseName: String): Document? {
        val base = newBaseName.trim()
        if (base.isEmpty()) return null
        val newName = if (document.extension.isEmpty()) base else "$base.${document.extension}"
        if (newName.equals(document.name, ignoreCase = true)) return null
        return documents.value.orEmpty().firstOrNull {
            it.id != document.id && it.folder == document.folder && it.name.equals(newName, ignoreCase = true)
        }
    }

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
                undo = listOf(document).takeIf { trash },
            )
        }
    }

    fun restore(documents: List<Document>) {
        viewModelScope.launch {
            val message = if (documents.size == 1) "Restored “${documents[0].name}”" else "Restored ${documents.size} files"
            handle(fileActions.restoreMany(documents), message)
        }
    }

    /** Swipe-to-delete: straight to the trash with Undo (no dialog), like Gmail. */
    fun deleteNow(document: Document) = delete(document)

    // ---- Multi-select ---------------------------------------------------------------------

    fun toggleSelected(document: Document) {
        haptics.tabSwitch()
        selection.value = selection.value.let { if (document.id in it) it - document.id else it + document.id }
    }

    /** Two-finger drag select: the selection becomes [ids]; a tick each time it grows or shrinks. */
    fun setSelection(ids: Set<Long>) {
        if (ids == selection.value) return
        haptics.tabSwitch()
        selection.value = ids
    }

    fun selectAll(documents: List<Document>) {
        haptics.menuAction()
        selection.value = selection.value + documents.map { it.id }
    }

    fun clearSelection() {
        if (selection.value.isEmpty()) return
        haptics.menuAction()
        selection.value = emptySet()
    }

    fun selectedDocuments(): List<Document> {
        val ids = selection.value
        return documents.value.orEmpty().filter { it.id in ids }
    }

    fun deleteSelected() = deleteMany(selectedDocuments())

    /** Several files to the trash (one Undo), e.g. the extra copies from Find duplicates. */
    fun deleteMany(docs: List<Document>) {
        if (docs.isEmpty()) return
        selection.value = emptySet()
        viewModelScope.launch {
            val trash = fileActions.hasTrash
            val ids = docs.map { it.id }.toSet()
            documents.value = documents.value?.filterNot { it.id in ids }
            val n = docs.size
            handle(
                result = fileActions.deleteMany(docs),
                doneMessage = if (trash) "Moved $n ${if (n == 1) "file" else "files"} to the trash" else "Deleted $n ${if (n == 1) "file" else "files"}",
                undo = docs.takeIf { trash },
            )
        }
    }

    /** Stars all selected files, or unstars them if they are all starred already. */
    fun starSelected() {
        val ids = selection.value
        if (ids.isEmpty()) return
        val allStarred = ids.all { it in shelf.data.value.starred }
        haptics.confirm()
        ids.forEach { id -> if ((id in shelf.data.value.starred) == allStarred) shelf.toggleStar(id) }
        selection.value = emptySet()
        _events.trySend(HomeEvent.Message(if (allStarred) "Removed ${ids.size} from Starred" else "Starred ${ids.size} ${if (ids.size == 1) "file" else "files"}"))
    }

    fun setManyInFolder(folder: Folder, docs: List<Document>, inFolder: Boolean) {
        haptics.menuAction()
        docs.forEach { shelf.setInFolder(folder.id, it.id, inFolder) }
        val n = docs.size
        _events.trySend(
            HomeEvent.Message(
                if (inFolder) "Added $n ${if (n == 1) "file" else "files"} to “${folder.name}”" else "Removed $n from “${folder.name}”",
            ),
        )
    }

    fun onSwipeThreshold() = haptics.tabSwitch()

    /** Current shake setting (read when a shake happens). */
    val shakeAction: ShakeAction get() = settings.value.shakeAction

    fun onShake() = haptics.shake()

    /** "Add to folder" → Done: puts the files into [add] and takes them out of [remove]. */
    fun applyFolderChanges(docs: List<Document>, add: List<Folder>, remove: List<Folder>) {
        selection.value = emptySet()
        if (add.isEmpty() && remove.isEmpty()) return
        haptics.confirm()
        add.forEach { f -> docs.forEach { shelf.setInFolder(f.id, it.id, true) } }
        remove.forEach { f -> docs.forEach { shelf.setInFolder(f.id, it.id, false) } }
        val what = if (docs.size == 1) "“${docs[0].name}”" else "${docs.size} files"
        val text = when {
            remove.isEmpty() && add.size == 1 -> "Added $what to “${add[0].name}”"
            remove.isEmpty() -> "Added $what to ${add.size} folders"
            add.isEmpty() -> "Removed $what from ${if (remove.size == 1) "“${remove[0].name}”" else "${remove.size} folders"}"
            else -> "Updated folders for $what"
        }
        _events.trySend(HomeEvent.Message(text))
    }

    /** The system confirmation dialog closed. */
    fun onConsentResult(approved: Boolean, doneMessage: String) {
        if (approved) {
            haptics.confirm()
            _events.trySend(HomeEvent.Message(doneMessage))
        }
        refresh()
    }

    private fun handle(result: FileActionResult, doneMessage: String, undo: List<Document>? = null) {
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

    /** Sort for the open tab (or pinned folder / Starred); other places keep their own. */
    fun selectSort(field: SortField) = selectSortFor(sortKey(selectedTab.value, uiState.value.selectedPin), field)

    /** Sort inside one folder (remembered for that folder only). */
    fun selectFolderSort(folderId: String, field: SortField) = selectSortFor("folder:$folderId", field)

    private fun selectSortFor(place: String, field: SortField) {
        haptics.sortToggle()
        val key = if (settings.value.universalSort) UNIVERSAL_KEY else place
        val next = (settings.value.sorts[key] ?: SortOption.Default).select(field)
        viewModelScope.launch { settingsRepository.setSortFor(key, next) }
    }

    companion object {
        private const val MIN_REFRESH_MS = 700L
        private const val FREQUENT_LIMIT = 10

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as DocShelfApp
                HomeViewModel(app.settings, app.settingsRepository, app.documentRepository, app.haptics, app.fileActions, app.pageCounter, app.shelf, app.backup::matchPending)
            }
        }
    }
}

/**
 * The top bar's order from the saved keys; anything not saved yet (a new pin, a type missing from
 * an older order) goes at the end, and keys for unpinned folders are skipped.
 */
private fun barOrder(types: List<DocTab>, pinIds: List<String>, saved: List<String>): List<Any> {
    val out = ArrayList<Any>()
    saved.forEach { key ->
        if (key.startsWith("pin:")) {
            val id = key.removePrefix("pin:")
            if (id in pinIds && id !in out) out += id
        } else {
            types.firstOrNull { it.name == key }?.let { if (it !in out) out += it }
        }
    }
    types.forEach { if (it !in out) out += it }
    pinIds.forEach { if (it !in out) out += it }
    return out
}

/** Which saved sort the open place uses: a pinned folder, Starred, or the type tab. */
internal fun sortKey(tab: DocTab, pin: String?): String = when {
    pin != null -> "folder:$pin"
    tab == DocTab.Starred -> "starred"
    else -> tab.name
}

private const val UNIVERSAL_KEY = "all"

/** A sort map that answers every place with the same sort ("Same sort everywhere"). */
private data class UniversalSorts(val sort: SortOption) : Map<String, SortOption> by emptyMap() {
    override fun get(key: String): SortOption = sort
    override fun containsKey(key: String) = true
}
