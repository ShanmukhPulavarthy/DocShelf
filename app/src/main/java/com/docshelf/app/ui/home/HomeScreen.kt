package com.docshelf.app.ui.home

import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.SmallFloatingActionButton

import androidx.compose.runtime.collectAsState

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import kotlin.math.abs
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.docshelf.app.R
import com.docshelf.app.data.PageInfo
import com.docshelf.app.domain.DocTab
import com.docshelf.app.domain.Document
import com.docshelf.app.domain.Folder
import com.docshelf.app.domain.ShakeAction
import com.docshelf.app.domain.SwipeAction
import com.docshelf.app.motion.ShakeEffect
import com.docshelf.app.ui.components.EmptyState
import com.docshelf.app.ui.permission.PermissionContent
import com.docshelf.app.ui.permission.rememberStorageAccessState
import com.docshelf.app.ui.theme.docColors
import com.docshelf.app.ui.theme.iconRes
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/** What the create/edit folder sheet is doing. */
private sealed interface FolderForm {
    /** "+" button, or "New folder" from Add to folder ([addDocument] goes straight in). */
    data class Create(val addDocuments: List<Document> = emptyList()) : FolderForm

    data class Edit(val folder: Folder) : FolderForm
}

@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    onOpenWhatsNew: () -> Unit = {},
    onExportFolder: (String) -> Unit = {},
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
) {
    val access = rememberStorageAccessState()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val pageInfo by viewModel.pageInfo.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val snackbarHost = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var searchFocused by remember { mutableStateOf(false) }

    // Press-and-hold menus, sheets and dialogs.
    var menuFor by remember { mutableStateOf<String?>(null) }
    // Files to rename, one after another (one file = normal rename, several = batch rename).
    var renameQueue by remember { mutableStateOf<List<Document>>(emptyList()) }
    var renameIndex by remember { mutableStateOf(0) }
    fun startRename(docs: List<Document>) {
        renameQueue = docs
        renameIndex = 0
    }
    var deleteFor by remember { mutableStateOf<List<Document>?>(null) }
    var infoFor by remember { mutableStateOf<Document?>(null) }
    var addToFolderFor by remember { mutableStateOf<List<Document>?>(null) }
    var folderForm by remember { mutableStateOf<FolderForm?>(null) }
    var deleteFolderFor by remember { mutableStateOf<Folder?>(null) }
    var pinFolderFor by remember { mutableStateOf<Folder?>(null) }
    var addFilesTo by remember { mutableStateOf<FolderEntry?>(null) }
    var dupesFor by remember { mutableStateOf<List<Document>?>(null) }
    var previewFor by remember { mutableStateOf<Document?>(null) }
    var undoPending by remember { mutableStateOf<(() -> Unit)?>(null) }
    // One scroll state per tab (and pinned folder), kept while the home screen lives.
    val listStates = remember { HashMap<Any, LazyListState>() }
    val fontsListState: LazyListState? = listStates.getOrPut(DocTab.Fonts) { LazyListState() }
    // Random font: glow its card for a moment when you come back to DocShelf.
    var highlightPending by remember { mutableStateOf<Long?>(null) }
    var highlightId by remember { mutableStateOf<Long?>(null) }
    val docShelf = LocalContext.current.applicationContext as com.docshelf.app.DocShelfApp
    val appSettings by docShelf.settings.collectAsState()
    val foreground by docShelf.foregroundCount.collectAsState()
    LaunchedEffect(foreground) {
        val id = highlightPending ?: return@LaunchedEffect
        highlightPending = null
        highlightId = id
        kotlinx.coroutines.delay(1_400)
        highlightId = null
    }

    // The "+" button shrinks to an icon while scrolling down and grows back when scrolling up.
    // Scrolling the list by hand also puts the keyboard away.
    var fabExpanded by remember { mutableStateOf(true) }
    val keyboard = LocalSoftwareKeyboardController.current
    val hideKeyboard by rememberUpdatedState {
        if (searchFocused) {
            keyboard?.hide()
            focusManager.clearFocus()
        }
    }
    val fabScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -4f) fabExpanded = false else if (available.y > 4f) fabExpanded = true
                if (source == NestedScrollSource.UserInput && kotlin.math.abs(available.y) > 6f) hideKeyboard()
                return Offset.Zero
            }
        }
    }

    // After an update: the new version's highlights, once (Settings → Show What's new after updates).
    val versionCode = com.docshelf.app.BuildConfig.VERSION_CODE
    val wasUpdated = remember {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.firstInstallTime != info.lastUpdateTime
        }.getOrDefault(false)
    }
    val needsPopup = !state.isLoading && appSettings.lastSeenVersion != versionCode
    val popupShowing = needsPopup && appSettings.whatsNewPopup && !(appSettings.lastSeenVersion == 0 && !wasUpdated)

    // Settings → "Search on start": cursor in the search bar once the files are loaded — but never
    // over the What's new pop-up; it waits until the pop-up is closed and you're on the home screen.
    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(state.isLoading, popupShowing) {
        if (!state.isLoading && !popupShowing && viewModel.takeSearchOnStart()) {
            runCatching { searchFocus.requestFocus() }
            keyboard?.show()
        }
    }

    // Android's own confirmation dialog (only when a direct trash/restore isn't allowed).
    var consentMessage by remember { mutableStateOf("") }
    val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        viewModel.onConsentResult(it.resultCode == Activity.RESULT_OK, consentMessage)
    }

    fun showResult(result: OpenResult, document: Document) {
        val error = when (result) {
            OpenResult.Opened -> null
            OpenResult.NoApp -> "No app found for .${document.extension} files"
            OpenResult.Failed -> "Couldn't open ${document.name}"
        }
        if (error != null) scope.launch { snackbarHost.showSnackbar(error) }
    }

    val onOpen: (Document) -> Unit = { document ->
        focusManager.clearFocus()
        viewModel.onOpenDocument(document)
        showResult(context.openDocument(document), document)
    }
    // App-icon shortcuts and widget taps: Search, Starred or a folder.
    LaunchedEffect(state.isLoading) {
        if (state.isLoading) return@LaunchedEffect
        docShelf.launchTarget.collect { target ->
            if (target == null || target.startsWith("import:")) return@collect // backups: AppNavHost
            docShelf.launchTarget.value = null
            when {
                target == "search" -> {
                    viewModel.closeFolder()
                    runCatching { searchFocus.requestFocus() }
                    keyboard?.show()
                }
                target == "starred" -> {
                    viewModel.closeFolder()
                    viewModel.selectTab(DocTab.Starred)
                }
                target.startsWith("folder:") -> viewModel.openFolderById(target.removePrefix("folder:"))
                target.startsWith("open:") -> target.removePrefix("open:").toLongOrNull()?.let { id ->
                    viewModel.documentById(id)?.let(onOpen)
                }
            }
        }
    }

    val onLongPress: (Document, String) -> Unit = { _, key ->
        focusManager.clearFocus()
        viewModel.onLongPress()
        menuFor = key
    }

    fun addFolderToHome(folder: Folder) {
        viewModel.onMenuAction()
        val ok = com.docshelf.app.data.Shortcuts.pinToHome(context, "folder:${folder.id}", folder.name, pinIconRes(folder.pinIcon))
        if (!ok) scope.launch { snackbarHost.showSnackbar("Your home screen doesn't accept shortcuts") }
    }

    fun onAction(document: Document, action: DocumentAction) {
        menuFor = null
        viewModel.onMenuAction()
        val inFolder = state.openFolder?.folder
        when (action) {
            DocumentAction.Star, DocumentAction.Unstar -> viewModel.toggleStar(document)
            DocumentAction.OpenWith -> showResult(context.openDocumentWith(document), document)
            DocumentAction.Share -> showResult(context.shareDocument(document), document)
            DocumentAction.AddToFolder -> addToFolderFor = listOf(document)
            DocumentAction.RemoveFromFolder -> inFolder?.let { viewModel.removeFromFolder(it, listOf(document)) }
            DocumentAction.Select -> viewModel.toggleSelected(document)
            DocumentAction.Rename -> startRename(listOf(document))
            DocumentAction.Info -> infoFor = document
            DocumentAction.Delete -> deleteFor = listOf(document)
            DocumentAction.AddToHome -> {
                val (accent, container) = com.docshelf.app.ui.theme.staticDocColors(document.type, true)
                val ok = com.docshelf.app.data.Shortcuts.pinToHome(
                    context, "open:${document.id}", document.baseName, document.type.iconRes(), container, accent,
                )
                if (!ok) scope.launch { snackbarHost.showSnackbar("Your home screen doesn't accept shortcuts") }
            }
        }
    }

    fun onSwipe(document: Document, action: SwipeAction) {
        when (action) {
            SwipeAction.None -> Unit
            // With a trash, delete at once and offer Undo; without one, ask first.
            SwipeAction.Delete -> if (viewModel.hasTrash) viewModel.deleteNow(document) else deleteFor = listOf(document)
            SwipeAction.Rename -> startRename(listOf(document))
            SwipeAction.Share -> showResult(context.shareDocument(document), document)
            SwipeAction.Star -> viewModel.toggleStar(document)
            SwipeAction.AddToFolder -> addToFolderFor = listOf(document)
            SwipeAction.Info -> infoFor = document
            SwipeAction.Install -> onOpen(document) // ACTION_VIEW on an APK opens the installer
        }
    }

    val thumbPx = with(LocalDensity.current) { 104.dp.roundToPx() }
    val controller = DocumentListController(
        pageInfo = pageInfo,
        selectedIds = state.selectedIds,
        starredIds = state.starredIds,
        currentFolder = state.openFolder?.folder,
        menuFor = menuFor,
        swipe = state.swipe,
        apkInfo = { (context.applicationContext as com.docshelf.app.DocShelfApp).apkInfo.load(it) },
        onOpen = onOpen,
        onLongPress = onLongPress,
        onToggleStar = viewModel::toggleStar,
        onToggleSelect = viewModel::toggleSelected,
        onMenuDismiss = { menuFor = null },
        onAction = ::onAction,
        onSwipe = ::onSwipe,
        onSwipeThreshold = viewModel::onSwipeThreshold,
        onSetSelection = viewModel::setSelection,
        pdfThumbnails = appSettings.pdfThumbnails,
        dragSelect = appSettings.dragSelect,
        highlightId = highlightId,
        pdfThumbnail = { doc -> docShelf.pdfPages.thumbnail(doc, thumbPx) },
        onPreview = { doc ->
            viewModel.onLongPress()
            previewFor = doc
        },
    )

    // "Copy to…": Android's folder picker, then copy the selected files there.
    var copying by remember { mutableStateOf<List<Document>>(emptyList()) }
    val copyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        val docs = copying
        copying = emptyList()
        if (tree == null || docs.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val n = com.docshelf.app.data.copyToTree(context.contentResolver, tree, docs)
            viewModel.clearSelection()
            snackbarHost.showSnackbar(
                when {
                    n == docs.size -> if (n == 1) "Copied “${docs[0].name}”" else "Copied $n files"
                    n == 0 -> "Couldn't copy to that folder"
                    else -> "Copied $n of ${docs.size} files"
                },
            )
        }
    }
    val selectionBar: @Composable () -> Unit = {
        val selectedDocs = state.selectedIds
        SelectionBar(
            count = selectedDocs.size,
            allStarred = selectedDocs.isNotEmpty() && selectedDocs.all { it in state.starredIds },
            onClose = viewModel::clearSelection,
            onSelectAll = { viewModel.selectAll(state.visibleDocuments()) },
            onStar = viewModel::starSelected,
            onAddToFolder = {
                viewModel.onMenuAction()
                addToFolderFor = viewModel.selectedDocuments()
            },
            // One file: rename it. Several: rename them one by one ("Save & next").
            onRename = {
                viewModel.onMenuAction()
                startRename(viewModel.selectedDocuments())
            },
            onShare = {
                viewModel.onMenuAction()
                val docs = viewModel.selectedDocuments()
                if (docs.isNotEmpty()) showResult(context.shareDocuments(docs), docs[0])
            },
            onDelete = {
                viewModel.onMenuAction()
                deleteFor = viewModel.selectedDocuments().takeIf { it.isNotEmpty() }
            },
            shakeAction = viewModel.shakeAction,
            onFindDuplicates = { viewModel.onMenuAction(); dupesFor = viewModel.selectedDocuments() },
            onRemoveFromFolder = state.openFolder?.folder?.let { folder ->
                { viewModel.onMenuAction(); viewModel.removeFromFolder(folder, viewModel.selectedDocuments()) }
            },
            onCopy = {
                viewModel.onMenuAction()
                copying = viewModel.selectedDocuments()
                if (copying.isNotEmpty()) runCatching { copyLauncher.launch(null) }
            },
        )
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is HomeEvent.Message -> launch {
                    snackbarHost.currentSnackbarData?.dismiss()
                    val undoAction: (() -> Unit)? = event.undo?.let { docs -> { viewModel.restore(docs) } } ?: event.onUndo
                    // Undo lasts 3 s (shown as a countdown ring); shaking in that time undoes too.
                    undoPending = undoAction
                    val timer = launch {
                        kotlinx.coroutines.delay(if (undoAction != null) com.docshelf.app.ui.components.UNDO_WINDOW_MS else 2_500L)
                        snackbarHost.currentSnackbarData?.dismiss()
                    }
                    val result = snackbarHost.showSnackbar(
                        message = event.text,
                        actionLabel = if (undoAction != null) "Undo" else null,
                        duration = SnackbarDuration.Indefinite,
                    )
                    timer.cancel()
                    if (undoPending === undoAction) undoPending = null
                    if (result == SnackbarResult.ActionPerformed) undoAction?.invoke()
                }
                is HomeEvent.Consent -> {
                    consentMessage = event.doneMessage
                    consentLauncher.launch(IntentSenderRequest.Builder(event.intentSender).build())
                }
            }
        }
    }

    // Shake again within the 3-second Undo window → undo (sensor only on during that window).
    ShakeEffect(enabled = undoPending != null && !state.isSelecting) {
        val action = undoPending ?: return@ShakeEffect
        undoPending = null
        viewModel.onShake()
        snackbarHost.currentSnackbarData?.dismiss()
        action()
    }

    // Shake with files selected → the action chosen in Settings. Sensor is off otherwise.
    val shake = viewModel.shakeAction
    ShakeEffect(enabled = state.isSelecting && shake != ShakeAction.Off) {
        val docs = viewModel.selectedDocuments()
        if (docs.isEmpty()) return@ShakeEffect
        viewModel.onShake()
        when (viewModel.shakeAction) {
            ShakeAction.Off -> Unit
            // With a trash: straight away, with Undo. Without one (Android 8–10): ask first.
            ShakeAction.Delete -> if (viewModel.hasTrash) viewModel.deleteSelected() else deleteFor = docs
            ShakeAction.Share -> showResult(context.shareDocuments(docs), docs[0])
            ShakeAction.Star -> viewModel.starSelected()
            ShakeAction.AddToFolder -> addToFolderFor = docs
            ShakeAction.Rename -> startRename(docs)
            ShakeAction.ClearSelection -> viewModel.clearSelection()
        }
    }

    // Re-scan every time the screen resumes, and as soon as access is granted.
    // Re-scan when the app comes to the front (or access was just granted) — but not when coming
    // back from a Settings page: that re-scan made the way back feel slow.
    val app = context.applicationContext as com.docshelf.app.DocShelfApp
    LaunchedEffect(access.isGranted) {
        if (access.isGranted) app.foregroundCount.collect { viewModel.onAppForeground(it) }
    }

    val showMain = access.isGranted && !state.isLoading
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.nestedScroll(fabScroll),

            // Selection bar at the bottom, so selecting never pushes the list down.
            topBar = {
                Column(Modifier.statusBarsPadding()) {
                    if (access.isGranted) {
                        SearchRow(
                            query = query,
                            placeholder = state.selectedTab.searchHint,
                            focusRequester = searchFocus,
                            onQueryChange = viewModel::onQueryChange,
                            onClear = viewModel::clearQuery,
                            onOpenSettings = {
                                viewModel.onMenuAction()
                                onOpenSettings()
                            },
                            modifier = Modifier.onFocusChanged { searchFocused = it.hasFocus },
                        )
                    }
                    if (access.isGranted) {
                        DocTabRow(
                            order = state.tabOrder,
                            selected = state.selectedTab,
                            countFor = state::countFor,
                            onSelect = viewModel::selectTab,
                            onDragStart = viewModel::onTabDragStart,
                            onDragSwap = viewModel::onTabDragSwap,
                            onDrop = viewModel::onTabDrop,
                            pins = state.pins.map { PinTab(it.folder.id, it.folder.name, pinIconRes(it.folder.pinIcon), it.documents.size) },
                            selectedPin = state.selectedPin,
                            onSelectPin = viewModel::selectPin,
                            barOrder = state.barOrder,
                        )
                        if (state.selectedTab != DocTab.Folders || state.selectedPin != null) {
                            SortButtonGroup(sort = state.sort, onSelect = viewModel::selectSort)
                        }
                    } else {
                        TitleRow {
                            viewModel.onMenuAction()
                            onOpenSettings()
                        }
                    }
                }
            },
        ) { padding ->
            val contentModifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())
            when {
                !access.isGranted -> PermissionContent(access.status, access::request, contentModifier)
                state.isLoading -> FirstScanContent(contentModifier)
                else -> TabContent(
                    state = state,
                    controller = controller,
                    bottomPadding = padding.calculateBottomPadding(),
                    onRefresh = { viewModel.refresh(fromPull = true) },
                    onRefreshThreshold = viewModel::onRefreshThresholdReached,
                    onOpenFolder = viewModel::openFolder,
                    onEditFolder = { folderForm = FolderForm.Edit(it) },
                    onPinFolder = { pinFolderFor = it },
                    onAddFolderToHome = ::addFolderToHome,
                    onExportFolder = { onExportFolder(it.id) },
                    onDeleteFolder = { deleteFolderFor = it },
                    onApproveSuggestion = viewModel::approveSuggestion,
                    onDismissSuggestion = viewModel::dismissSuggestion,
                    onFolderDragStart = viewModel::onFolderDragStart,
                    onFolderDragSwap = viewModel::onFolderDragSwap,
                    onReorderFolders = viewModel::reorderFolders,
                    onSwipeTab = viewModel::swipeTab,
                    listStates = listStates,
                    onMenuAction = viewModel::onMenuAction,
                    modifier = contentModifier,
                )
            }
        }

        // "+ New folder" (and, on Fonts, the dice): drawn on the top layer of the screen, not inside
        // the Scaffold, so taps on it can never fall through to the cards underneath.
        val fabScale by animateFloatAsState(
            if (state.isSelecting) 0f else 1f,
            MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "fabScale",
        )
        if (showMain && state.openFolder == null && fabScale > 0.01f) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .zIndex(2f)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 16.dp)
                    .graphicsLayer {
                        scaleX = fabScale
                        scaleY = fabScale
                        alpha = fabScale
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 1f)
                    },
            ) {
                AnimatedVisibility(
                    visible = state.selectedTab == DocTab.Fonts && state.selectedPin == null && appSettings.randomFont &&
                        state.documentsFor(DocTab.Fonts).isNotEmpty(),
                    enter = scaleIn(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(),
                    exit = scaleOut(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeOut(),
                ) {
                    SmallFloatingActionButton(
                        onClick = {
                            val fonts = state.documentsFor(DocTab.Fonts)
                            if (fonts.isNotEmpty()) {
                                val pick = fonts.random()
                                viewModel.onFabClick()
                                // Remember it: when you come back, the list is at this font and it glows.
                                highlightPending = pick.id
                                scope.launch { fontsListState?.scrollToItem(fonts.indexOf(pick).coerceAtLeast(0)) }
                                onOpen(pick)
                            }
                        },
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    ) {
                        Icon(painterResource(R.drawable.ic_shuffle), contentDescription = "Open a random font")
                    }
                }
                ExtendedFloatingActionButton(
                    onClick = {
                        if (state.isSelecting) return@ExtendedFloatingActionButton
                        focusManager.clearFocus()
                        viewModel.onFabClick()
                        folderForm = FolderForm.Create()
                    },
                    expanded = fabExpanded,
                    icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                    text = { Text("New folder") },
                )
            }
        }

        // Messages sit above the "+ New folder" button (never under it).
        if (state.openFolder == null) {
            SnackbarHost(
                snackbarHost,
                Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(3f)
                    .navigationBarsPadding()
                    .padding(bottom = if (showMain && !state.isSelecting) 88.dp else 16.dp),
            ) { com.docshelf.app.ui.components.TimedSnackbar(it) }
        }

        // One folder, full screen, sliding in over the tabs.
        val openFolder = state.openFolder
        BackHandler(enabled = openFolder != null) { viewModel.closeFolder() }
        // Back while searching ends the search instead of leaving the app.
        BackHandler(enabled = openFolder == null && (query.isNotEmpty() || searchFocused)) {
            viewModel.clearQuery()
            focusManager.clearFocus()
        }
        // Registered later, so back first leaves selection mode, then the folder.
        BackHandler(enabled = state.isSelecting) { viewModel.clearSelection() }
        // Standard Material "shared axis" style: a short fade with a small slide, no bounce.
        // The last folder stays drawn while it fades out, so nothing pops away.
        var shownFolder by remember { mutableStateOf<FolderEntry?>(null) }
        if (openFolder != null) shownFolder = openFolder
        AnimatedVisibility(
            visible = openFolder != null,
            enter = fadeIn(tween(220, easing = LinearOutSlowInEasing)) +
                slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { it / 10 },
            exit = fadeOut(tween(180, easing = FastOutLinearInEasing)) +
                slideOutHorizontally(tween(250, easing = FastOutSlowInEasing)) { it / 10 },
        ) {
            val entry = shownFolder
            if (entry != null) {
                Box(Modifier.fillMaxSize()) {
                    FolderDetail(
                        entry = entry,
                        controller = controller,
                        onBack = viewModel::closeFolder,
                        onEdit = { folderForm = FolderForm.Edit(entry.folder) },
                        onDelete = { deleteFolderFor = entry.folder },
                        onPin = { pinFolderFor = entry.folder },
                        onAddToHome = { addFolderToHome(entry.folder) },
                        onExport = { onExportFolder(entry.folder.id) },
                        onAddFiles = { viewModel.onFabClick(); addFilesTo = entry },
                        // This folder's own remembered sort.
                        sort = state.sorts["folder:${entry.folder.id}"] ?: com.docshelf.app.domain.SortOption.Default,
                        onSort = { viewModel.selectFolderSort(entry.folder.id, it) },
                                                onTabTap = viewModel::onSwipeThreshold,
                    )
                    SnackbarHost(snackbarHost, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (state.isSelecting) 16.dp else 88.dp)) {
                        com.docshelf.app.ui.components.TimedSnackbar(it)
                    }
                }
            }
        }
        // Selection bar floats over the bottom of the list, on home and inside folders alike (not a Scaffold bar, so nothing moves).
        AnimatedVisibility(
            visible = access.isGranted && state.isSelecting,
            enter = slideInVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it } + fadeIn(),
            exit = slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) { selectionBar() }
    }

    addToFolderFor?.let { docs ->
        // Read the folders without the search filter, so every folder is listed.
        AddToFolderSheet(
            documents = docs,
            folders = viewModel.allFolders(),
            onDone = { add, remove ->
                addToFolderFor = null
                viewModel.applyFolderChanges(docs, add, remove)
            },
            onNewFolder = {
                addToFolderFor = null
                folderForm = FolderForm.Create(addDocuments = docs)
            },
            onDismiss = { addToFolderFor = null },
        )
    }
    folderForm?.let { form ->
        FolderEditorSheet(
            editing = (form as? FolderForm.Edit)?.folder,
            addingDocuments = (form as? FolderForm.Create)?.addDocuments.orEmpty(),
            countMatches = viewModel::countMatches,
            similar = viewModel::similarKeywords,
            onSave = { name, keywords ->
                folderForm = null
                when (form) {
                    is FolderForm.Create -> {
                        viewModel.createFolder(name, keywords, form.addDocuments)
                        viewModel.clearSelection()
                    }
                    is FolderForm.Edit -> viewModel.updateFolder(form.folder, name, keywords)
                }
            },
            onDismiss = { folderForm = null },
        )
    }
    previewFor?.let { doc ->
        PdfPreviewDialog(
            document = doc,
            pages = docShelf.pdfPages,
            onOpen = {
                previewFor = null
                onOpen(doc)
            },
            onPageTurn = viewModel::onSwipeThreshold,
            onDismiss = { previewFor = null },
        )
    }
    if (needsPopup && !popupShowing) {
        // Fresh install, or pop-up turned off: just remember this version.
        LaunchedEffect(versionCode) { docShelf.settingsRepository.setLastSeenVersion(versionCode) }
    } else if (popupShowing) {
        com.docshelf.app.ui.settings.WhatsNewPopup(
            release = com.docshelf.app.domain.Changelog.first(),
            showAfterUpdates = appSettings.whatsNewPopup,
            onShowAfterUpdates = { on -> scope.launch { docShelf.settingsRepository.setWhatsNewPopup(on) } },
            onSeeAll = {
                scope.launch { docShelf.settingsRepository.setLastSeenVersion(versionCode) }
                onOpenWhatsNew()
            },
            onDismiss = { scope.launch { docShelf.settingsRepository.setLastSeenVersion(versionCode) } },
        )
    }
    dupesFor?.let { docs ->
        DuplicatesDialog(
            selected = docs,
            all = remember(docs) { viewModel.allDocuments() },
            onTrash = { extras ->
                dupesFor = null
                viewModel.clearSelection()
                deleteFor = extras
            },
            onDismiss = { dupesFor = null },
        )
    }
    addFilesTo?.let { entry ->
        val inside = remember(entry) { entry.documents.map { it.id }.toSet() }
        AddFilesSheet(
            folder = entry.folder,
            candidates = remember(entry) { viewModel.allDocuments().filter { it.id !in inside } },
            onTick = viewModel::onSwipeThreshold,
            onAdd = { docs ->
                addFilesTo = null
                viewModel.addToFolder(entry.folder, docs)
            },
            onDismiss = { addFilesTo = null },
        )
    }
    pinFolderFor?.let { folder ->
        PinFolderDialog(
            folder = folder,
            onPin = { icon ->
                pinFolderFor = null
                viewModel.setPin(folder, icon)
            },
            onUnpin = {
                pinFolderFor = null
                viewModel.setPin(folder, null)
            },
            onDismiss = { pinFolderFor = null },
        )
    }
    deleteFolderFor?.let { folder ->
        DeleteFolderDialog(
            folder = folder,
            onConfirm = {
                deleteFolderFor = null
                viewModel.deleteFolder(folder)
            },
            onDismiss = { deleteFolderFor = null },
        )
    }
    renameQueue.getOrNull(renameIndex)?.let { document ->
        val batch = renameQueue.size > 1
        fun next() {
            if (renameIndex + 1 < renameQueue.size) {
                renameIndex++
            } else {
                renameQueue = emptyList()
                if (batch) viewModel.clearSelection()
            }
        }
        // key(): each file gets a fresh dialog with its own name selected.
        key(document.id) {
        RenameDialog(
            document = document,
            step = if (batch) (renameIndex + 1) to renameQueue.size else null,
            onSkip = if (batch) ({ viewModel.onMenuAction(); next() }) else null,
            validate = { viewModel.validateName(document, it) },
            existing = { viewModel.findNameClash(document, it) },
            header = { RenameHeader(document, controller) },
            // All smart folders (not the search-filtered list).
            smartFolders = remember(state.folders) { viewModel.smartFolders() },
            onKeepOut = { folder, out -> viewModel.keepOut(folder, document, out) },
            onTick = viewModel::onSwipeThreshold,
            clashCard = { clash ->
                ClashCard(clash, controller) { other, action ->
                    when (action) {
                        // Rename the other file first, then come back to this one.
                        DocumentAction.Rename -> {
                            renameQueue = listOf(other) + renameQueue.drop(renameIndex)
                            renameIndex = 0
                        }
                        // Trash with Undo; the dialog stays open and the error clears after the re-scan.
                        DocumentAction.Delete -> viewModel.delete(other)
                        DocumentAction.OpenWith -> onOpen(other)
                        else -> onAction(other, action)
                    }
                }
            },
            onConfirm = {
                viewModel.rename(document, it)
                next()
            },
            onDismiss = { renameQueue = emptyList() },
        )
        }
    }
    deleteFor?.let { docs ->
        DeleteDialog(
            documents = docs,
            hasTrash = viewModel.hasTrash,
            onConfirm = {
                deleteFor = null
                when {
                    state.isSelecting -> viewModel.deleteSelected()
                    docs.size > 1 -> viewModel.deleteMany(docs)
                    else -> viewModel.delete(docs[0])
                }
            },
            onDismiss = { deleteFor = null },
        )
    }
    infoFor?.let { document ->
        FileInfoDialog(document = document, pageInfo = pageInfo[document.id]?.label, onDismiss = { infoFor = null })
    }
}

@Composable
private fun TitleRow(onOpenSettings: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("DocShelf", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
        IconButton(
            onClick = onOpenSettings,
            shapes = IconButtonDefaults.shapes(),
            colors = IconButtonDefaults.filledTonalIconButtonColors(),
            modifier = Modifier.size(52.dp),
        ) {
            Icon(painterResource(R.drawable.ic_settings), contentDescription = "Settings")
        }
    }
}

@Composable
private fun FirstScanContent(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ContainedLoadingIndicator(Modifier.size(72.dp))
        Spacer(Modifier.height(20.dp))
        Text(
            "Looking for documents…",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TabContent(
    state: HomeUiState,
    controller: DocumentListController,
    bottomPadding: Dp,
    onRefresh: () -> Unit,
    onRefreshThreshold: () -> Unit,
    onOpenFolder: (Folder) -> Unit,
    onEditFolder: (Folder) -> Unit,
    onPinFolder: (Folder) -> Unit,
    onAddFolderToHome: (Folder) -> Unit,
    onExportFolder: (Folder) -> Unit,
    onDeleteFolder: (Folder) -> Unit,
    onApproveSuggestion: (com.docshelf.app.domain.FolderSuggestion) -> Unit,
    onDismissSuggestion: (com.docshelf.app.domain.FolderSuggestion) -> Unit,
    onFolderDragStart: () -> Unit,
    onFolderDragSwap: () -> Unit,
    onReorderFolders: (List<String>) -> Unit,
    onSwipeTab: (Int) -> Unit,
    listStates: HashMap<Any, LazyListState>,
    onMenuAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Tab swipes: a sideways (or, if allowed, diagonal) swipe anywhere changes the tab when the
    // finger lifts. It only watches (Final pass, consumes nothing), so scrolling still works.
    // Skipped when the gesture started on a card's edge strip (file swipe) or began with a
    // press-and-hold (menus, dragging folders or tabs).
    val areas = state.swipe.areas
    val tabDistance = with(LocalDensity.current) { areas.tabDistanceDp.dp.toPx() }
    val currentOnSwipeTab by rememberUpdatedState(onSwipeTab)
    val tabSwipeModifier = if (areas.tabSwipes && !state.isSelecting) {
        Modifier.pointerInput(areas) {
            val holdMs = viewConfiguration.longPressTimeoutMillis
            val slop = viewConfiguration.touchSlop
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
                var last = down.position
                var movedAt = -1L
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    last = change.position
                    if (movedAt < 0 && (last - down.position).getDistance() > slop) movedAt = change.uptimeMillis
                    if (!change.pressed) break
                }
                if (EdgeSwipe.claimedAt >= down.uptimeMillis) return@awaitEachGesture
                if (movedAt < 0 || movedAt - down.uptimeMillis > holdMs) return@awaitEachGesture
                val dx = last.x - down.position.x
                val dy = last.y - down.position.y
                val sideways = if (areas.diagonal) abs(dx) >= abs(dy) * 0.7f else abs(dx) >= abs(dy) * 2f
                if (abs(dx) >= tabDistance && sideways) currentOnSwipeTab(if (dx < 0) 1 else -1)
            }
        }
    } else {
        Modifier
    }
    // One scroll state per tab, kept while the home screen lives: coming back to a tab
    // returns to where you left it instead of the top.
    val gridState = rememberLazyGridState()
    val pullState = rememberPullToRefreshState()
    val motion = MaterialTheme.motionScheme
    val isRefreshing by rememberUpdatedState(state.isRefreshing)

    // One low tick when the pull crosses the "release to refresh" point.
    LaunchedEffect(pullState) {
        snapshotFlow { pullState.distanceFraction >= 1f }
            .distinctUntilChanged()
            .filter { it && !isRefreshing }
            .collect { onRefreshThreshold() }
    }

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        state = pullState,
        indicator = {
            PullToRefreshDefaults.LoadingIndicator(
                state = pullState,
                isRefreshing = state.isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        },
    ) {
        AnimatedContent(
            targetState = state.selectedPin ?: state.selectedTab,
            modifier = tabSwipeModifier,
            transitionSpec = {
                val order: List<Any> = state.barOrder
                val direction = if (order.indexOf(targetState) > order.indexOf(initialState)) 1 else -1
                // Short and light: the new tab is usable right away.
                (slideInHorizontally(motion.fastSpatialSpec()) { direction * it / 6 } + fadeIn(motion.fastEffectsSpec()))
                    .togetherWith(
                        slideOutHorizontally(motion.fastSpatialSpec()) { -direction * it / 6 } + fadeOut(motion.fastEffectsSpec()),
                    )
            },
            label = "tabContent",
        ) { target ->
          // While a switch animates, the old list is still on screen: it must not take taps (that
          // opened a file from the old list when you tapped quickly after switching).
          val current = target == (state.selectedPin ?: state.selectedTab)
          Box(if (current) Modifier.fillMaxSize() else Modifier.fillMaxSize().blockTouches()) {
            if (target is String) {
                // A pinned folder: its files, listed like a type tab.
                val entry = state.pins.firstOrNull { it.folder.id == target }
                DocumentList(state, null, entry?.documents.orEmpty(), target == state.selectedPin, controller, bottomPadding, listStates.getOrPut(target) { LazyListState() })
            } else {
            // (No early return here: a labelled return out of an inline composable breaks R8.)
            val tab = target as DocTab
            when (tab) {
                DocTab.Starred -> {
                    val listState = listStates.getOrPut(tab) { LazyListState() }
                    LaunchedEffect(state.scrollToTopRequest) {
                        if (state.scrollToTopRequest > 0 && tab == state.selectedTab) listState.animateScrollToItem(0)
                    }
                    StarredContent(state, controller, listState, bottomPadding)
                }
                DocTab.Folders -> {
                    LaunchedEffect(state.scrollToTopRequest) {
                        if (state.scrollToTopRequest > 0 && tab == state.selectedTab) gridState.animateScrollToItem(0)
                    }
                    FoldersContent(
                        state = state,
                        gridState = gridState,
                        bottomPadding = bottomPadding,
                        onOpenFolder = onOpenFolder,
                        onEditFolder = onEditFolder,
                        onPinFolder = onPinFolder,
                        onAddToHome = onAddFolderToHome,
                        onExport = onExportFolder,
                        onDeleteFolder = onDeleteFolder,
                        onMenuAction = onMenuAction,
                        onApprove = onApproveSuggestion,
                        onDismiss = onDismissSuggestion,
                        onDragStart = onFolderDragStart,
                        onDragSwap = onFolderDragSwap,
                        onReorder = onReorderFolders,
                    )
                }
                else -> DocumentList(state, tab, state.documentsFor(tab), tab == state.selectedTab && state.selectedPin == null, controller, bottomPadding, listStates.getOrPut(tab) { LazyListState() })
            }
            }
          }
        }
    }
}

@Composable
private fun DocumentList(
    state: HomeUiState,
    /** Null for a pinned folder. */
    tab: DocTab?,
    documents: List<Document>,
    isCurrent: Boolean,
    controller: DocumentListController,
    bottomPadding: Dp,
    listState: LazyListState,
) {
    val currentDocs by rememberUpdatedState(documents)
    val currentController by rememberUpdatedState(controller)
    // After a sort change, bring the new first item into view (cards animate into place).
    var lastSort by remember { mutableStateOf(state.sort) }
    LaunchedEffect(state.sort) {
        if (state.sort != lastSort) {
            lastSort = state.sort
            listState.animateScrollToItem(0)
        }
    }
    // Tapping the open tab again scrolls back to the top.
    LaunchedEffect(state.scrollToTopRequest) {
        if (state.scrollToTopRequest > 0 && isCurrent) listState.animateScrollToItem(0)
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().dragSelect(currentController.dragSelect, listState, { currentDocs.map { it.id } }, { currentController }),
        // Extra bottom space so the "+" button never covers the last card.
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding + 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (documents.isEmpty()) {
            item(key = "empty") {
                if (tab != null) {
                    TabEmptyState(tab, state.activeQuery, Modifier.fillParentMaxSize())
                } else {
                    Column(Modifier.fillParentMaxSize(), verticalArrangement = Arrangement.Center) {
                        EmptyState(
                            icon = R.drawable.ic_folder,
                            headline = if (state.activeQuery.isEmpty()) "This folder is empty" else "No results for “${state.activeQuery}”",
                            supporting = "Files that belong in this folder will show up here.",
                        )
                    }
                }
            }
        } else {
            items(documents, key = { it.id }) { document ->
                DocumentItem(document, controller, Modifier.animateItem())
            }
        }
    }
}

@Composable
private fun TabEmptyState(tab: DocTab, query: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.Center) {
        if (query.isNotEmpty()) {
            EmptyState(
                icon = R.drawable.ic_search_off,
                headline = "No results for “$query”",
                supporting = if (tab == DocTab.All) {
                    "No document names match your search."
                } else {
                    "No ${tab.title} files match. Try another tab or a different name."
                },
            )
        } else {
            val colors = docColors(tab.type)
            EmptyState(
                icon = tab.iconRes(),
                headline = if (tab == DocTab.All) "No documents yet" else "No ${tab.title} files yet",
                supporting = if (tab == DocTab.Fonts) {
                    ".ttf and .otf font files on this phone will show up here. Pull down to refresh."
                } else {
                    "Documents you download or save on this phone will show up here. Pull down to refresh."
                },
                accent = colors.accent,
                container = colors.container,
            )
        }
    }
}

/** Swallows every touch (for content that is animating away). */
private fun Modifier.blockTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}
