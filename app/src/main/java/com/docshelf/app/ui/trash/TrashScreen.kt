package com.docshelf.app.ui.trash

import android.os.Build
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.docshelf.app.DocShelfApp
import com.docshelf.app.R
import com.docshelf.app.data.DocumentRepository
import com.docshelf.app.data.FileActionResult
import com.docshelf.app.data.FileActions
import com.docshelf.app.data.TrashedDocument
import com.docshelf.app.haptics.HapticsManager
import com.docshelf.app.ui.components.EmptyState
import com.docshelf.app.ui.theme.docColors
import com.docshelf.app.ui.theme.iconRes
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

class TrashViewModel(
    private val repository: DocumentRepository,
    private val fileActions: FileActions,
    private val haptics: HapticsManager,
) : ViewModel() {
    private val _items = MutableStateFlow<List<TrashedDocument>?>(null)
    val items: StateFlow<List<TrashedDocument>?> = _items.asStateFlow()
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    fun load() {
        viewModelScope.launch { _items.value = repository.loadTrashed() }
    }

    fun restore(item: TrashedDocument) {
        haptics.confirm()
        viewModelScope.launch {
            when (val r = fileActions.restoreMany(listOf(item.document))) {
                FileActionResult.Done -> _messages.send("Restored “${item.document.name}”")
                is FileActionResult.Failed -> _messages.send(r.message)
                is FileActionResult.NeedsConsent -> _messages.send("Android didn't allow restoring this file")
            }
            load()
        }
    }

    fun deleteForever(items: List<TrashedDocument>) {
        haptics.confirm()
        viewModelScope.launch {
            when (val r = fileActions.deleteForever(items.map { it.document })) {
                FileActionResult.Done -> _messages.send(
                    if (items.size == 1) "Deleted “${items[0].document.name}” for good" else "Trash emptied",
                )
                is FileActionResult.Failed -> _messages.send(r.message)
                is FileActionResult.NeedsConsent -> Unit
            }
            load()
        }
    }

    fun onTap() = haptics.menuAction()

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as DocShelfApp
                TrashViewModel(app.documentRepository, app.fileActions, app.haptics)
            }
        }
    }
}

/** Settings → Recently deleted: documents in the system trash, with Restore and Delete forever. */
@Composable
fun TrashScreen(
    onBack: () -> Unit,
    viewModel: TrashViewModel = viewModel(factory = TrashViewModel.Factory),
) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val snackbar = remember { SnackbarHostState() }
    var confirm by remember { mutableStateOf<List<TrashedDocument>?>(null) }

    LifecycleResumeEffect(Unit) {
        viewModel.load()
        onPauseOrDispose { }
    }
    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Recently deleted") },
                subtitle = { Text("Android removes these permanently after 30 days.") },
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
                    if (!items.isNullOrEmpty()) {
                        TextButton(onClick = { confirm = items }, shapes = ButtonDefaults.shapes()) { Text("Empty trash") }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        val list = items
        when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.R -> Message(
                padding,
                "Not available",
                "Android 10 and older don't have a trash, so deleted files can't be recovered.",
            )
            list == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                ContainedLoadingIndicator()
            }
            list.isEmpty() -> Message(padding, "Nothing here", "Files you delete in DocShelf wait here for 30 days.")
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(list, key = { it.document.id }) { item ->
                    TrashCard(
                        item = item,
                        onRestore = { viewModel.restore(item) },
                        onDelete = { confirm = listOf(item) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }

    confirm?.let { targets ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            icon = { Icon(painterResource(R.drawable.ic_delete), null) },
            title = { Text(if (targets.size == 1) "Delete forever?" else "Empty trash?") },
            text = {
                Text(
                    if (targets.size == 1) {
                        "“${targets[0].document.name}” will be deleted for good. This can't be undone."
                    } else {
                        "All ${targets.size} files will be deleted for good. This can't be undone."
                    },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirm = null
                        viewModel.deleteForever(targets)
                    },
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { Text("Delete forever") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }, shapes = ButtonDefaults.shapes()) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Message(padding: PaddingValues, headline: String, supporting: String) {
    Column(Modifier.fillMaxSize().padding(padding), verticalArrangement = Arrangement.Center) {
        EmptyState(icon = R.drawable.ic_delete, headline = headline, supporting = supporting)
    }
}

@Composable
private fun TrashCard(item: TrashedDocument, onRestore: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val doc = item.document
    val colors = docColors(doc.type)
    val daysLeft = ((item.expiresMillis - System.currentTimeMillis()) / 86_400_000L).coerceAtLeast(0)
    ElevatedCard(modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).background(colors.container, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(doc.type.iconRes()), null, tint = colors.accent, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(doc.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${Formatter.formatShortFileSize(context, doc.sizeBytes)} · " +
                            if (daysLeft <= 1) "deleted for good within a day" else "$daysLeft days left",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDelete, shapes = ButtonDefaults.shapes()) {
                    Text("Delete forever", color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(onClick = onRestore, shapes = ButtonDefaults.shapes()) { Text("Restore") }
            }
        }
    }
}
