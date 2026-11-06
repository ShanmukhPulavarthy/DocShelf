package com.docshelf.app.ui.home

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.docshelf.app.R
import com.docshelf.app.data.PageInfo
import com.docshelf.app.domain.DocTab
import com.docshelf.app.domain.Document
import com.docshelf.app.ui.components.EmptyState
import com.docshelf.app.ui.permission.PermissionContent
import com.docshelf.app.ui.permission.rememberStorageAccessState
import com.docshelf.app.ui.theme.docColors
import com.docshelf.app.ui.theme.iconRes
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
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

    // Press-and-hold menu and its dialogs.
    var sheetFor by remember { mutableStateOf<Document?>(null) }
    var renameFor by remember { mutableStateOf<Document?>(null) }
    var deleteFor by remember { mutableStateOf<Document?>(null) }
    var infoFor by remember { mutableStateOf<Document?>(null) }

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

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is HomeEvent.Message -> launch {
                    snackbarHost.currentSnackbarData?.dismiss()
                    val result = snackbarHost.showSnackbar(
                        message = event.text,
                        actionLabel = if (event.undo != null) "Undo" else null,
                        duration = if (event.undo != null) SnackbarDuration.Long else SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) event.undo?.let(viewModel::restore)
                }
                is HomeEvent.Consent -> {
                    consentMessage = event.doneMessage
                    consentLauncher.launch(IntentSenderRequest.Builder(event.intentSender).build())
                }
            }
        }
    }

    // Re-scan every time the screen resumes, and as soon as access is granted.
    LifecycleResumeEffect(access.status) {
        if (access.isGranted) viewModel.refresh()
        onPauseOrDispose { }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHost) },
        topBar = {
            Column(Modifier.statusBarsPadding()) {
                if (access.isGranted) {
                    SearchRow(
                        query = query,
                        placeholder = if (state.selectedTab == DocTab.All) {
                            "Search all documents"
                        } else {
                            "Search ${state.selectedTab.title} files"
                        },
                        onQueryChange = viewModel::onQueryChange,
                        onClear = viewModel::clearQuery,
                        onOpenSettings = onOpenSettings,
                    )
                    DocTabRow(
                        order = state.tabOrder,
                        selected = state.selectedTab,
                        countFor = state::countFor,
                        onSelect = viewModel::selectTab,
                        onDragStart = viewModel::onTabDragStart,
                        onDragSwap = viewModel::onTabDragSwap,
                        onDrop = viewModel::onTabDrop,
                    )
                    SortButtonGroup(sort = state.sort, onSelect = viewModel::selectSort)
                    if (!state.isLoading) ResultCount(state)
                } else {
                    TitleRow(onOpenSettings)
                }
            }
        },
    ) { padding ->
        val contentModifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())
        when {
            !access.isGranted -> PermissionContent(access.status, access::request, contentModifier)
            state.isLoading -> FirstScanContent(contentModifier)
            else -> DocumentLists(
                state = state,
                pageInfo = pageInfo,
                bottomPadding = padding.calculateBottomPadding(),
                onRefresh = { viewModel.refresh(fromPull = true) },
                onRefreshThreshold = viewModel::onRefreshThresholdReached,
                onOpen = { document ->
                    focusManager.clearFocus()
                    viewModel.onOpenDocument()
                    showResult(context.openDocument(document), document)
                },
                onLongPress = { document ->
                    focusManager.clearFocus()
                    viewModel.onLongPress()
                    sheetFor = document
                },
                modifier = contentModifier,
            )
        }
    }

    sheetFor?.let { document ->
        DocumentActionsSheet(
            document = document,
            onDismiss = { sheetFor = null },
            onAction = { action ->
                sheetFor = null
                viewModel.onMenuAction()
                when (action) {
                    DocumentAction.OpenWith -> showResult(context.openDocumentWith(document), document)
                    DocumentAction.Share -> showResult(context.shareDocument(document), document)
                    DocumentAction.Rename -> renameFor = document
                    DocumentAction.Info -> infoFor = document
                    DocumentAction.Delete -> deleteFor = document
                }
            },
        )
    }
    renameFor?.let { document ->
        RenameDialog(
            document = document,
            validate = { viewModel.validateName(document, it) },
            onConfirm = {
                renameFor = null
                viewModel.rename(document, it)
            },
            onDismiss = { renameFor = null },
        )
    }
    deleteFor?.let { document ->
        DeleteDialog(
            document = document,
            hasTrash = viewModel.hasTrash,
            onConfirm = {
                deleteFor = null
                viewModel.delete(document)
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
private fun ResultCount(state: HomeUiState) {
    val count = state.countFor(state.selectedTab)
    val noun = if (count == 1) "document" else "documents"
    val text = if (state.activeQuery.isEmpty()) {
        "$count $noun"
    } else {
        "$count ${if (count == 1) "result" else "results"} for “${state.activeQuery}”"
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
    )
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
private fun DocumentLists(
    state: HomeUiState,
    pageInfo: Map<Long, PageInfo>,
    bottomPadding: Dp,
    onRefresh: () -> Unit,
    onRefreshThreshold: () -> Unit,
    onOpen: (Document) -> Unit,
    onLongPress: (Document) -> Unit,
    modifier: Modifier = Modifier,
) {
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
            targetState = state.selectedTab,
            transitionSpec = {
                val order = state.tabOrder
                val direction = if (order.indexOf(targetState) > order.indexOf(initialState)) 1 else -1
                (slideInHorizontally(motion.defaultSpatialSpec()) { direction * it / 4 } + fadeIn(motion.defaultEffectsSpec()))
                    .togetherWith(
                        slideOutHorizontally(motion.defaultSpatialSpec()) { -direction * it / 4 } + fadeOut(motion.fastEffectsSpec()),
                    )
            },
            label = "tabContent",
        ) { tab ->
            val documents = state.documentsFor(tab)
            val listState = rememberLazyListState()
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
                if (state.scrollToTopRequest > 0 && tab == state.selectedTab) listState.animateScrollToItem(0)
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding + 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (documents.isEmpty()) {
                    item(key = "empty") {
                        TabEmptyState(tab, state.activeQuery, Modifier.fillParentMaxSize())
                    }
                } else {
                    items(documents, key = { it.id }) { document ->
                        DocumentCard(
                            document = document,
                            pageInfo = pageInfo[document.id],
                            onClick = { onOpen(document) },
                            onLongClick = { onLongPress(document) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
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
                supporting = "Documents you download or save on this phone will show up here. Pull down to refresh.",
                accent = colors.accent,
                container = colors.container,
            )
        }
    }
}
