package com.docshelf.app.ui.cleaner

import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import com.docshelf.app.ui.home.step
import com.docshelf.app.ui.home.typeSwipes
import com.docshelf.app.ui.home.SubsetTypeBar
import android.app.Activity
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.docshelf.app.DocShelfApp
import com.docshelf.app.R
import com.docshelf.app.data.DocumentRepository
import com.docshelf.app.data.DuplicateFinder
import com.docshelf.app.data.DuplicateGroup
import com.docshelf.app.data.FileActionResult
import com.docshelf.app.data.FileActions
import com.docshelf.app.domain.DocTab
import com.docshelf.app.domain.Document
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import com.docshelf.app.haptics.HapticsManager
import com.docshelf.app.ui.components.EmptyState
import com.docshelf.app.ui.home.openDocument
import com.docshelf.app.ui.home.DocTabRow
import com.docshelf.app.ui.theme.docColors
import com.docshelf.app.ui.theme.iconRes
import android.content.IntentSender
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

sealed interface CleanerState {
    data class Scanning(val done: Int, val total: Int) : CleanerState
    data class Done(val groups: List<DuplicateGroup>) : CleanerState
}

sealed interface CleanerEvent {
    data class Message(val text: String) : CleanerEvent
    data class Consent(val sender: IntentSender, val doneText: String) : CleanerEvent
}

class CleanerViewModel(
    private val app: DocShelfApp,
    private val repository: DocumentRepository,
    private val finder: DuplicateFinder,
    private val fileActions: FileActions,
    private val haptics: HapticsManager,
) : ViewModel() {
    private val _state = MutableStateFlow<CleanerState>(CleanerState.Scanning(0, 0))
    val state: StateFlow<CleanerState> = _state.asStateFlow()

    /** Files ticked for removal. Exact copies: everything except the newest is ticked. */
    private val _marked = MutableStateFlow<Set<Long>>(emptySet())
    val marked: StateFlow<Set<Long>> = _marked.asStateFlow()

    private val _events = Channel<CleanerEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    // Starts only when this screen opens — and only the first time while the app is running;
    // after that the remembered results show at once (the refresh button scans again).
    init {
        val cached = app.duplicateCache
        if (cached != null) _state.value = CleanerState.Done(cached) else scan()
    }

    fun scan() {
        _state.value = CleanerState.Scanning(0, 0)
        viewModelScope.launch {
            val docs = repository.loadDocuments()
            val groups = finder.find(docs) { done, total -> _state.value = CleanerState.Scanning(done, total) }
            // Nothing is ticked until the user chooses ("Select all duplicates" or one by one).
            _marked.value = emptySet()
            app.duplicateCache = groups
            _state.value = CleanerState.Done(groups)
            haptics.confirm()
        }
    }

    fun toggle(doc: Document) {
        haptics.tabSwitch()
        _marked.value = _marked.value.let { if (doc.id in it) it - doc.id else it + doc.id }
    }

    fun onTap() = haptics.menuAction()

    /**
     * Ticks every extra copy in [groups] (all but the newest of each identical set); if they are
     * all ticked already, unticks them. "Similar names" groups are never ticked automatically.
     */
    fun selectAllDuplicates(groups: List<DuplicateGroup>) {
        haptics.confirm()
        val extras = groups.filter { it.kind == DuplicateGroup.Kind.Exact }.flatMap { g -> g.documents.drop(1).map { it.id } }.toSet()
        _marked.value = if (extras.isNotEmpty() && _marked.value.containsAll(extras)) _marked.value - extras else _marked.value + extras
    }

    fun trashMarked() {
        val groups = (_state.value as? CleanerState.Done)?.groups ?: return
        val docs = groups.flatMap { it.documents }.distinctBy { it.id }.filter { it.id in _marked.value }
        if (docs.isEmpty()) return
        val text = "Moved ${docs.size} ${if (docs.size == 1) "file" else "files"} to the trash"
        viewModelScope.launch {
            when (val r = fileActions.deleteMany(docs)) {
                FileActionResult.Done -> {
                    haptics.confirm()
                    removeFromResults(docs.map { it.id }.toSet())
                    _events.send(CleanerEvent.Message(text))
                }
                is FileActionResult.NeedsConsent -> _events.send(CleanerEvent.Consent(r.intentSender, text))
                is FileActionResult.Failed -> _events.send(CleanerEvent.Message(r.message))
            }
        }
    }

    fun onConsent(approved: Boolean, text: String) {
        if (approved) {
            _events.trySend(CleanerEvent.Message(text))
            scan()
        }
    }

    private fun removeFromResults(ids: Set<Long>) {
        val groups = (_state.value as? CleanerState.Done)?.groups ?: return
        val left = groups.map { it.copy(documents = it.documents.filterNot { d -> d.id in ids }) }.filter { it.documents.size > 1 }
        app.duplicateCache = left
        _state.value = CleanerState.Done(left)
        _marked.value = _marked.value - ids
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as DocShelfApp
                CleanerViewModel(app, app.documentRepository, DuplicateFinder(app), app.fileActions, app.haptics)
            }
        }
    }
}

/** Settings → Document cleaner: duplicates and likely copies, with one button to trash extras. */
@Composable
fun CleanerScreen(
    onBack: () -> Unit,
    viewModel: CleanerViewModel = viewModel(factory = CleanerViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val marked by viewModel.marked.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val snackbar = remember { SnackbarHostState() }
    var confirm by remember { mutableStateOf(false) }
    var consentText by remember { mutableStateOf("") }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        viewModel.onConsent(it.resultCode == Activity.RESULT_OK, consentText)
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { e ->
            when (e) {
                is CleanerEvent.Message -> snackbar.showSnackbar(e.text)
                is CleanerEvent.Consent -> {
                    consentText = e.doneText
                    consent.launch(IntentSenderRequest.Builder(e.sender).build())
                }
            }
        }
    }

    val groups = (state as? CleanerState.Done)?.groups.orEmpty()
    val markedDocs = groups.flatMap { it.documents }.distinctBy { it.id }.filter { it.id in marked }
    val freed = markedDocs.sumOf { it.sizeBytes }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Document cleaner") },
                subtitle = { Text("Duplicate and copied files") },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            viewModel.onTap()
                            onBack()
                        },
                        shapes = IconButtonDefaults.shapes(),
                    ) { Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back") }
                },
                actions = {
                    if (state is CleanerState.Done) {
                        IconButton(
                            onClick = {
                                viewModel.onTap()
                                viewModel.scan()
                            },
                            shapes = IconButtonDefaults.shapes(),
                        ) { Icon(painterResource(R.drawable.ic_refresh), contentDescription = "Scan again") }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
            if (markedDocs.isNotEmpty()) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Button(
                        onClick = {
                            viewModel.onTap()
                            confirm = true
                        },
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(56.dp),
                    ) {
                        Text("Move ${markedDocs.size} to trash · frees ${Formatter.formatShortFileSize(context, freed)}")
                    }
                }
            }
        },
    ) { padding ->
        when (val s = state) {
            is CleanerState.Scanning -> Column(
                Modifier.fillMaxSize().padding(padding).padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ContainedLoadingIndicator(Modifier.size(72.dp))
                Spacer(Modifier.height(20.dp))
                Text(
                    if (s.total == 0) "Looking for files with the same size…" else "Comparing files ${s.done} of ${s.total}",
                    style = MaterialTheme.typography.titleMedium,
                )
                if (s.total > 0) {
                    Spacer(Modifier.height(16.dp))
                    LinearWavyProgressIndicator(progress = { s.done / s.total.toFloat() }, modifier = Modifier.fillMaxWidth())
                }
            }
            is CleanerState.Done -> if (s.groups.isEmpty()) {
                Column(Modifier.fillMaxSize().padding(padding), verticalArrangement = Arrangement.Center) {
                    EmptyState(icon = R.drawable.ic_check, headline = "No duplicates", supporting = "Every document on this phone is one of a kind.")
                }
            } else {
                // One page per type, like the home screen tabs, plus All Docs at the end.
                val tabs = DocTab.entries.filter { t ->
                    t.kind == DocTab.Kind.Type && s.groups.any { g -> g.documents.first().type == t.type }
                } + DocTab.All
                var tabName by rememberSaveable { mutableStateOf(tabs.first().name) }
                val cleanerList = androidx.compose.foundation.lazy.rememberLazyListState()
                val cleanerScope = rememberCoroutineScope()
                val cleanerApp = androidx.compose.ui.platform.LocalContext.current.applicationContext as com.docshelf.app.DocShelfApp
                val orderedTabs = cleanerApp.settings.collectAsState().value.tabOrder.filter { it in tabs }
                val tab = tabs.firstOrNull { it.name == tabName } ?: tabs.first()
                val shown = if (tab == DocTab.All) s.groups else s.groups.filter { it.documents.first().type == tab.type }
                val extras = shown.filter { it.kind == DuplicateGroup.Kind.Exact }.flatMap { g -> g.documents.drop(1).map { it.id } }
                val allTicked = extras.isNotEmpty() && marked.containsAll(extras)
                Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
                    // The same tab bar as the home screen (colours, icons, count badges).
                    // Same type bar as the home screen: reorder, tap again for the top, haptics.
                    SubsetTypeBar(
                        present = tabs.toSet(),
                        selected = tab,
                        countFor = { t -> if (t == DocTab.All) s.groups.size else s.groups.count { it.documents.first().type == t.type } },
                        onSelect = { t -> tabName = t.name },
                        onReselect = { cleanerScope.launch { cleanerList.animateScrollToItem(0) } },
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${shown.size} ${if (shown.size == 1) "group" else "groups"}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        if (extras.isNotEmpty()) {
                            FilledTonalButton(onClick = { viewModel.selectAllDuplicates(shown) }, shapes = ButtonDefaults.shapes()) {
                                Text(if (allTicked) "Unselect duplicates" else "Select all duplicates")
                            }
                        }
                    }
                    LazyColumn(
                        state = cleanerList,
                        // Swipe sideways to the next / previous type.
                        modifier = Modifier.fillMaxWidth().weight(1f).typeSwipes { dir ->
                            orderedTabs.step(tab, dir)?.let { cleanerApp.haptics.tabSwitch(); tabName = it.name }
                        },
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = padding.calculateBottomPadding() + 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(shown, key = { g -> g.kind.name + g.documents.joinToString(",") { it.id.toString() } }) { group ->
                            GroupCard(
                                group = group,
                                marked = marked,
                                onToggle = viewModel::toggle,
                                onOpen = { context.openDocument(it) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            icon = { Icon(painterResource(R.drawable.ic_delete), null) },
            title = { Text("Move ${markedDocs.size} files to the trash?") },
            text = { Text("You can restore them from Settings → Recently deleted for 30 days.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirm = false
                        viewModel.trashMarked()
                    },
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { Text("Move to trash") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }, shapes = ButtonDefaults.shapes()) { Text("Cancel") } },
        )
    }
}

@Composable
private fun GroupCard(
    group: DuplicateGroup,
    marked: Set<Long>,
    onToggle: (Document) -> Unit,
    onOpen: (Document) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val exact = group.kind == DuplicateGroup.Kind.Exact
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(vertical = 12.dp)) {
            Text(
                if (exact) {
                    "Identical · ${group.documents.size} copies · ${Formatter.formatShortFileSize(context, group.documents.first().sizeBytes)} each"
                } else {
                    "Similar names · different content, so check before deleting"
                },
                style = MaterialTheme.typography.titleSmall,
                color = if (exact) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(6.dp))
            group.documents.forEachIndexed { i, doc ->
                val colors = docColors(doc.type)
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(doc) }.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(36.dp).background(colors.container, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(doc.type.iconRes()), null, tint = colors.accent, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(doc.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(
                                if (i == 0) "Newest" else null,
                                DateUtils.formatDateTime(context, doc.modifiedMillis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH),
                                if (!exact) Formatter.formatShortFileSize(context, doc.sizeBytes) else null,
                                doc.folder?.substringAfterLast('/'),
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Checkbox(checked = doc.id in marked, onCheckedChange = { onToggle(doc) })
                }
            }
        }
    }
}
