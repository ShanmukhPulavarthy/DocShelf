package com.docshelf.app.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.docshelf.app.R
import com.docshelf.app.data.PageInfo
import com.docshelf.app.domain.Document
import com.docshelf.app.domain.Folder
import com.docshelf.app.domain.FolderSuggestion
import com.docshelf.app.domain.parseKeywords
import com.docshelf.app.ui.components.EmptyState
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------------------
// Starred tab
// ---------------------------------------------------------------------------------------

@Composable
fun StarredContent(
    state: HomeUiState,
    controller: DocumentListController,
    listState: LazyListState,
    bottomPadding: Dp,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding + 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (state.starred.isEmpty() && state.frequent.isEmpty()) {
            item(key = "empty") {
                Column(Modifier.fillParentMaxSize(), verticalArrangement = Arrangement.Center) {
                    EmptyState(
                        icon = if (state.activeQuery.isEmpty()) R.drawable.ic_star_border else R.drawable.ic_search_off,
                        headline = if (state.activeQuery.isEmpty()) "Nothing starred yet" else "No starred results",
                        supporting = "Press and hold any document and tap Star. Files you open often from DocShelf also show up here.",
                    )
                }
            }
            return@LazyColumn
        }
        if (state.starred.isNotEmpty()) {
            item(key = "h-starred") { SectionHeader(R.drawable.ic_star, "Starred", state.starred.size) }
            items(state.starred, key = { "s${it.id}" }) { doc ->
                DocumentItem(doc, controller, Modifier.animateItem())
            }
        }
        if (state.frequent.isNotEmpty()) {
            item(key = "h-frequent") { SectionHeader(R.drawable.ic_trending_up, "Frequently opened", null) }
            items(state.frequent, key = { "f${it.id}" }) { doc ->
                DocumentItem(doc, controller, Modifier.animateItem())
            }
        }
    }
}

@Composable
private fun SectionHeader(@DrawableRes icon: Int, title: String, count: Int?) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        if (count != null) {
            Spacer(Modifier.width(6.dp))
            Text("$count", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------------------------------
// Folders tab
// ---------------------------------------------------------------------------------------

@Composable
fun FoldersContent(
    state: HomeUiState,
    gridState: LazyGridState,
    bottomPadding: Dp,
    onOpenFolder: (Folder) -> Unit,
    onFolderLongPress: (Folder) -> Unit,
    onApprove: (FolderSuggestion) -> Unit,
    onDismiss: (FolderSuggestion) -> Unit,
    onDragStart: () -> Unit,
    onDragSwap: () -> Unit,
    onReorder: (List<String>) -> Unit,
) {
    // Local order while dragging; the saved order comes back through state.folders.
    var working by remember { mutableStateOf(state.folders) }
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var dragDistance by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state.folders) { if (dragId == null) working = state.folders }
    // Reordering a filtered list would be confusing, so it is only allowed without a search.
    val canReorder = state.activeQuery.isEmpty()
    val slop = with(LocalDensity.current) { 12.dp.toPx() }

    fun onDrag(id: String, amount: Offset) {
        dragOffset += amount
        dragDistance += amount.getDistance()
        val items = gridState.layoutInfo.visibleItemsInfo
        val current = items.firstOrNull { it.key == id } ?: return
        val center = Offset(current.offset.x.toFloat(), current.offset.y.toFloat()) +
            Offset(current.size.width / 2f, current.size.height / 2f) + dragOffset
        val target = items.firstOrNull { info ->
            info.key != id && working.any { it.folder.id == info.key } &&
                center.x in info.offset.x.toFloat()..(info.offset.x + info.size.width).toFloat() &&
                center.y in info.offset.y.toFloat()..(info.offset.y + info.size.height).toFloat()
        } ?: return
        val from = working.indexOfFirst { it.folder.id == id }
        val to = working.indexOfFirst { it.folder.id == target.key }
        if (from < 0 || to < 0) return
        working = working.toMutableList().apply { add(to, removeAt(from)) }
        // The card now lives where the target was; keep it under the finger.
        dragOffset += Offset(
            (current.offset.x - target.offset.x).toFloat(),
            (current.offset.y - target.offset.y).toFloat(),
        )
        onDragSwap()
    }

    fun endDrag(folder: Folder) {
        val moved = dragDistance > slop
        dragId = null
        dragOffset = Offset.Zero
        dragDistance = 0f
        if (!moved) {
            onFolderLongPress(folder) // held without moving: folder options
        } else if (working.map { it.folder.id } != state.folders.map { it.folder.id }) {
            onReorder(working.map { it.folder.id })
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 160.dp),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding + 96.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (working.isEmpty()) {
            item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.padding(top = 32.dp)) {
                    EmptyState(
                        icon = if (state.activeQuery.isEmpty()) R.drawable.ic_create_new_folder else R.drawable.ic_search_off,
                        headline = if (state.activeQuery.isEmpty()) "No folders yet" else "No folders match",
                        supporting = "Tap + to make one. Add keywords (like QB or Assignment) and DocShelf fills it for you, or leave them empty and add files yourself.",
                    )
                }
            }
        } else {
            items(working, key = { it.folder.id }) { entry ->
                val id = entry.folder.id
                val isDragged = id == dragId
                val lift by animateFloatAsState(if (isDragged) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "folderLift")
                FolderCard(
                    entry = entry,
                    onClick = { onOpenFolder(entry.folder) },
                    modifier = Modifier
                        .then(if (isDragged) Modifier else Modifier.animateItem())
                        .zIndex(if (isDragged) 1f else 0f)
                        .graphicsLayer {
                            translationX = if (isDragged) dragOffset.x else 0f
                            translationY = if (isDragged) dragOffset.y else 0f
                            scaleX = 1f + 0.06f * lift
                            scaleY = 1f + 0.06f * lift
                            shadowElevation = 12.dp.toPx() * lift
                            shape = RoundedCornerShape(24.dp)
                        }
                        .pointerInput(id, canReorder) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    dragId = id
                                    dragOffset = Offset.Zero
                                    dragDistance = 0f
                                    onDragStart()
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    if (canReorder) onDrag(id, amount) else dragDistance += amount.getDistance()
                                },
                                onDragEnd = { endDrag(entry.folder) },
                                onDragCancel = { endDrag(entry.folder) },
                            )
                        },
                )
            }
        }
        // Suggestions sit below your own folders.
        if (state.suggestions.isNotEmpty()) {
            item(key = "sg-header", span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.animateItem()) { SectionHeader(R.drawable.ic_label, "Suggested folders", null) }
            }
        }
        items(state.suggestions, key = { "sg-${it.keyword}" }, span = { GridItemSpan(maxLineSpan) }) {
            SuggestionCard(it, { onApprove(it) }, { onDismiss(it) }, Modifier.animateItem())
        }
    }
}

@Composable
private fun SuggestionCard(
    suggestion: FolderSuggestion,
    onApprove: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(R.drawable.ic_label),
                null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Make a folder for “${suggestion.keyword}”?",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    "${suggestion.matchCount} files have it in their name",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            IconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes()) {
                Icon(painterResource(R.drawable.ic_close), contentDescription = "No thanks")
            }
            IconButton(
                onClick = onApprove,
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.filledIconButtonColors(),
            ) {
                Icon(painterResource(R.drawable.ic_check), contentDescription = "Create folder")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FolderCard(entry: FolderEntry, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val folder = entry.folder
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val motion = MaterialTheme.motionScheme
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, motion.fastSpatialSpec(), label = "folderScale")
    val shape = RoundedCornerShape(24.dp)
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .combinedClickable(
                interactionSource = interaction,
                indication = ripple(),
                onLongClickLabel = "Folder options, or drag to reorder",
                onClick = onClick,
                // Press-and-hold is handled by the drag detector (menu if you don't move).
                // Declared so that releasing after a hold is not treated as a tap.
                onLongClick = {},
            ),
        shape = shape,
    ) {
        Column(Modifier.padding(16.dp)) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip((if (folder.isSmart) MaterialShapes.Cookie7Sided else MaterialShapes.Pill).toShape())
                    .background(
                        if (folder.isSmart) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(if (folder.isSmart) R.drawable.ic_label else R.drawable.ic_folder),
                    null,
                    tint = if (folder.isSmart) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(folder.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "${entry.documents.size} ${if (entry.documents.size == 1) "file" else "files"}" +
                    if (folder.isSmart) " · smart" else "",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (folder.isSmart) {
                Spacer(Modifier.height(8.dp))
                KeywordChips(folder.keywords.take(4))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeywordChips(keywords: List<String>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        keywords.forEach {
            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    maxLines = 1,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------
// One folder, full screen
// ---------------------------------------------------------------------------------------

@Composable
fun FolderDetail(
    entry: FolderEntry,
    controller: DocumentListController,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    /** Shown instead of the folder header while selecting files. */
    selectionBar: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val folder = entry.folder
    var menu by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.statusBarsPadding()) {
            if (selectionBar != null) selectionBar() else Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                    Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
                }
                Column(Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(folder.name, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${entry.documents.size} ${if (entry.documents.size == 1) "file" else "files"}" +
                            if (folder.isSmart) " · smart folder" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box {
                    IconButton(onClick = { menu = true }, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(R.drawable.ic_more_vert), contentDescription = "Folder options")
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = RoundedCornerShape(16.dp)) {
                        DropdownMenuItem(
                            text = { Text("Edit folder") },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_edit), null) },
                            onClick = {
                                menu = false
                                onEdit()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete folder") },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_delete), null) },
                            onClick = {
                                menu = false
                                onDelete()
                            },
                        )
                    }
                }
            }
            if (folder.isSmart) {
                Box(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) { KeywordChips(folder.keywords) }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (entry.documents.isEmpty()) {
                    item(key = "empty") {
                        Column(Modifier.fillParentMaxSize(), verticalArrangement = Arrangement.Center) {
                            EmptyState(
                                icon = R.drawable.ic_folder,
                                headline = "This folder is empty",
                                supporting = if (folder.isSmart) {
                                    "No file names contain these keywords yet. You can also add files by hand: press and hold a document and tap Add to folder."
                                } else {
                                    "Press and hold any document and tap Add to folder."
                                },
                            )
                        }
                    }
                } else {
                    items(entry.documents, key = { it.id }) { doc ->
                        DocumentItem(doc, controller, Modifier.animateItem())
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------
// Create / edit folder (the "+" button opens this directly)
// ---------------------------------------------------------------------------------------

@Composable
fun FolderEditorSheet(
    editing: Folder?,
    addingDocuments: List<Document>,
    countMatches: (String) -> Int,
    onSave: (name: String, keywords: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(editing?.name.orEmpty()) }
    var keywords by remember { mutableStateOf(editing?.keywords?.joinToString(", ").orEmpty()) }
    // The name follows the first keyword until the user types their own name.
    var nameTouched by remember { mutableStateOf(editing != null) }
    val parsed = parseKeywords(keywords)
    val matches = remember(keywords) { countMatches(keywords) }
    val canSave = name.isNotBlank() || parsed.isNotEmpty()

    fun save() {
        if (!canSave) return
        scope.launch { sheetState.hide() }.invokeOnCompletion { onSave(name, keywords) }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier.navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (editing != null) "Edit folder" else "New folder",
                style = MaterialTheme.typography.headlineSmall,
            )
            OutlinedTextField(
                value = keywords,
                onValueChange = {
                    keywords = it
                    if (!nameTouched) name = parseKeywords(it).firstOrNull().orEmpty()
                },
                label = { Text("Keywords (optional)") },
                placeholder = { Text("e.g. QB, Assignment, Rubrics") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_label), null) },
                supportingText = {
                    Text(
                        when {
                            parsed.isEmpty() -> "Leave empty for a normal folder you fill by hand."
                            else -> "Smart folder · $matches ${if (matches == 1) "file matches" else "files match"} now (upper/lower case must match). New ones join automatically."
                        },
                    )
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, capitalization = KeyboardCapitalization.None),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    nameTouched = true
                },
                label = { Text("Folder name") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_folder), null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, capitalization = KeyboardCapitalization.Sentences),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { save() }),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            if (addingDocuments.isNotEmpty()) {
                Text(
                    if (addingDocuments.size == 1) "“${addingDocuments[0].name}” will be added to it." else "${addingDocuments.size} files will be added to it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = ::save, enabled = canSave, shapes = ButtonDefaults.shapes()) {
                    Text(if (editing != null) "Save" else "Create")
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------
// Add a document to folders
// ---------------------------------------------------------------------------------------

@Composable
fun AddToFolderSheet(
    documents: List<Document>,
    folders: List<FolderEntry>,
    onToggle: (Folder, Boolean) -> Unit,
    onNewFolder: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(
                "Add to folder",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Text(
                if (documents.size == 1) documents[0].name else "${documents.size} files",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            HorizontalDivider(Modifier.padding(vertical = 8.dp, horizontal = 24.dp))
            folders.forEach { entry ->
                val folder = entry.folder
                // Ticked when every file is in it; locked when they are all in by keyword.
                val byKeyword = documents.all { folder.matchesKeywords(it.name) }
                val checked = documents.all { folder.contains(it) }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !byKeyword) { onToggle(folder, !checked) }
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = checked, onCheckedChange = { onToggle(folder, it) }, enabled = !byKeyword)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(folder.name, style = MaterialTheme.typography.titleMedium)
                        if (byKeyword) {
                            Text(
                                if (documents.size == 1) "In it automatically (name matches a keyword)" else "All in it automatically (keyword)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            FilledTonalButton(
                onClick = { scope.launch { sheetState.hide() }.invokeOnCompletion { onNewFolder() } },
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            ) {
                Icon(painterResource(R.drawable.ic_create_new_folder), null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("New folder")
            }
        }
    }
}

// ---------------------------------------------------------------------------------------
// Folder options (press and hold a folder card)
// ---------------------------------------------------------------------------------------

@Composable
fun FolderActionsSheet(
    folder: Folder,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun then(action: () -> Unit) {
        scope.launch { sheetState.hide() }.invokeOnCompletion { action() }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(folder.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            HorizontalDivider(Modifier.padding(vertical = 8.dp, horizontal = 24.dp))
            SheetRow(R.drawable.ic_folder, "Open") { then(onOpen) }
            SheetRow(R.drawable.ic_edit, "Edit folder") { then(onEdit) }
            SheetRow(R.drawable.ic_delete, "Delete folder", danger = true) { then(onDelete) }
        }
    }
}

@Composable
private fun SheetRow(@DrawableRes icon: Int, label: String, danger: Boolean = false, onClick: () -> Unit) {
    val tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .background(
                    if (danger) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                    RoundedCornerShape(14.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, color = tint)
    }
}

@Composable
fun DeleteFolderDialog(folder: Folder, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.ic_delete), null) },
        title = { Text("Delete “${folder.name}”?") },
        text = { Text("Only the folder is removed. The files inside stay on your phone and in DocShelf.") },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) { Text("Delete folder") }
        },
        dismissButton = { TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text("Cancel") } },
    )
}
