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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.mutableIntStateOf
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.docshelf.app.R
import com.docshelf.app.data.PageInfo
import com.docshelf.app.domain.DocTab
import com.docshelf.app.domain.Document
import com.docshelf.app.domain.Folder
import com.docshelf.app.domain.FolderSuggestion
import com.docshelf.app.domain.mergedKeywords
import com.docshelf.app.domain.parseKeywords
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.InputChip
import com.docshelf.app.domain.keywordKey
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
    val starredIds by rememberUpdatedState(state.starred.map { it.id })
    val currentController by rememberUpdatedState(controller)
    LazyColumn(
        state = listState,
        // Two-finger select over the starred files (rows are keyed "s<id>").
        modifier = Modifier.fillMaxSize().dragSelect(
            currentController.dragSelect, listState, { starredIds }, { currentController },
            idOf = { key -> (key as? String)?.takeIf { it.startsWith("s") }?.drop(1)?.toLongOrNull() },
        ),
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
            // (No "Starred N" header: the tab already shows the count.)
            items(state.starred, key = { "s${it.id}" }) { doc ->
                DocumentItem(doc, controller, Modifier.animateItem())
            }
        }
        if (state.frequent.isNotEmpty()) {
            item(key = "h-frequent") { SectionHeader(R.drawable.ic_trending_up, "Frequently opened", null) }
            items(state.frequent, key = { "f${it.id}" }) { doc ->
                DocumentItem(doc, controller, Modifier.animateItem(), slot = "f")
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
    /** Folder menu (press and hold without moving): Edit / Delete. */
    onEditFolder: (Folder) -> Unit,
    onPinFolder: (Folder) -> Unit,
    onAddToHome: (Folder) -> Unit,
    onExport: (Folder) -> Unit,
    onDeleteFolder: (Folder) -> Unit,
    onMenuAction: () -> Unit,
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
    var finger by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(state.folders) { if (dragId == null) working = state.folders }
    // Reordering a filtered list would be confusing, so it is only allowed without a search.
    val canReorder = state.activeQuery.isEmpty()
    val density = LocalDensity.current
    val slop = with(density) { 12.dp.toPx() }
    val edge = with(density) { 72.dp.toPx() }
    val maxSpeed = with(density) { 16.dp.toPx() }
    val currentWorking by rememberUpdatedState(working)
    val currentSaved by rememberUpdatedState(state.folders)
    val currentOnStart by rememberUpdatedState(onDragStart)
    val currentOnSwap by rememberUpdatedState(onDragSwap)
    val currentOnReorder by rememberUpdatedState(onReorder)
    // Compact menu opened at the finger, like the file menu.
    var menu by remember { mutableStateOf<Pair<Folder, Offset>?>(null) }
    var gridHeight by remember { mutableIntStateOf(0) }
    val currentOnMenu: (Folder, Offset) -> Unit = { f, at -> menu = f to at }

    fun folderAt(position: Offset): String? = gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
        info.key is String && currentWorking.any { it.folder.id == info.key } &&
            position.x.toInt() in info.offset.x..(info.offset.x + info.size.width) &&
            position.y.toInt() in info.offset.y..(info.offset.y + info.size.height)
    }?.key as String?

    /** Swaps the dragged folder with whatever folder is under its centre. */
    fun checkSwap(id: String) {
        val items = gridState.layoutInfo.visibleItemsInfo
        val current = items.firstOrNull { it.key == id } ?: return
        val center = Offset(current.offset.x + current.size.width / 2f, current.offset.y + current.size.height / 2f) + dragOffset
        val targetKey = folderAt(center)?.takeIf { it != id } ?: return
        val target = items.first { it.key == targetKey }
        val from = working.indexOfFirst { it.folder.id == id }
        val to = working.indexOfFirst { it.folder.id == targetKey }
        if (from < 0 || to < 0) return
        working = working.toMutableList().apply { add(to, removeAt(from)) }
        // The card now sits where the target was; keep it under the finger.
        dragOffset += Offset((current.offset.x - target.offset.x).toFloat(), (current.offset.y - target.offset.y).toFloat())
        currentOnSwap()
    }

    // Auto-scroll while dragging near the top or bottom edge.
    LaunchedEffect(dragId) {
        val id = dragId ?: return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val height = gridState.layoutInfo.viewportSize.height.toFloat()
            val speed = when {
                finger.y < edge -> -maxSpeed * ((edge - finger.y) / edge).coerceIn(0f, 1f)
                finger.y > height - edge -> maxSpeed * ((finger.y - (height - edge)) / edge).coerceIn(0f, 1f)
                else -> 0f
            }
            if (speed != 0f) {
                val scrolled = gridState.scrollBy(speed)
                dragOffset += Offset(0f, scrolled)
                if (scrolled != 0f) checkSwap(id)
            }
        }
    }

    Box(Modifier.fillMaxSize().onSizeChanged { gridHeight = it.height }) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 150.dp),
        state = gridState,
        modifier = Modifier
            .fillMaxSize()
            // One gesture handler for the whole grid. It sits OUTSIDE the grid's own scrolling,
            // so a scroll always wins over a press-and-hold (no menu popping up while scrolling).
            .pointerInput(canReorder) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val id = folderAt(down.position) ?: return@awaitEachGesture
                    val hold = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                    dragId = id
                    dragOffset = Offset.Zero
                    finger = hold.position
                    var distance = 0f
                    currentOnStart()
                    // Initial pass: we see (and consume) the moves before the grid and the card,
                    // so the grid doesn't scroll and the card doesn't treat the release as a tap.
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == hold.id } ?: break
                        val delta = change.positionChange()
                        change.consume()
                        if (!change.pressed) break
                        finger = change.position
                        distance += delta.getDistance()
                        if (canReorder && delta != Offset.Zero) {
                            dragOffset += delta
                            checkSwap(id)
                        }
                    }
                    val folder = currentWorking.firstOrNull { it.folder.id == id }?.folder
                    dragId = null
                    dragOffset = Offset.Zero
                    when {
                        distance < slop -> folder?.let { currentOnMenu(it, finger) } // held without moving: options
                        currentWorking.map { it.folder.id } != currentSaved.map { it.folder.id } ->
                            currentOnReorder(currentWorking.map { it.folder.id })
                    }
                }
            },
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
                val isDragged = entry.folder.id == dragId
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
                            scaleX = 1f + 0.05f * lift
                            scaleY = 1f + 0.05f * lift
                            shadowElevation = 12.dp.toPx() * lift
                            shape = RoundedCornerShape(24.dp)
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
    // Keep the last folder and position while the menu fades out: resetting them made the
    // closing menu jump to the corner and collapse.
    var shown by remember { mutableStateOf(menu) }
    if (menu != null) shown = menu
    val offset = with(density) {
        shown?.second?.let { DpOffset(it.x.toDp(), (it.y - gridHeight).toDp()) } ?: DpOffset.Zero
    }
    DropdownMenu(
        expanded = menu != null,
        onDismissRequest = { menu = null },
        offset = offset,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        shown?.let { current ->
            val folder = current.first
            Text(
                folder.name,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).widthIn(max = 220.dp),
            )
            DropdownMenuItem(
                text = { Text("Open") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_folder), null) },
                onClick = {
                    menu = null
                    onOpenFolder(folder)
                },
            )
            DropdownMenuItem(
                text = { Text("Edit folder") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_edit), null) },
                onClick = {
                    menu = null
                    onMenuAction()
                    onEditFolder(folder)
                },
            )
            DropdownMenuItem(
                text = { Text(if (folder.pinIcon == null) "Pin to top bar" else "Pinned tab…") },
                leadingIcon = { Icon(painterResource(pinIconRes(folder.pinIcon)), null) },
                onClick = {
                    menu = null
                    onMenuAction()
                    onPinFolder(folder)
                },
            )
            DropdownMenuItem(
                text = { Text("Add to home screen") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_add_home), null) },
                onClick = {
                    menu = null
                    onAddToHome(folder)
                },
            )
            DropdownMenuItem(
                text = { Text("Export folder…") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_backup), null) },
                onClick = {
                    menu = null
                    onExport(folder)
                },
            )
            DropdownMenuItem(
                text = { Text("Delete folder", color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_delete), null, tint = MaterialTheme.colorScheme.error) },
                onClick = {
                    menu = null
                    onMenuAction()
                    onDeleteFolder(folder)
                },
            )
        }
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

@Composable
private fun FolderCard(entry: FolderEntry, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val folder = entry.folder
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "folderScale")
    val shape = RoundedCornerShape(24.dp)
    val scheme = MaterialTheme.colorScheme
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            // Tap only. Press-and-hold (menu) and dragging are handled by the grid.
            .clickable(interactionSource = interaction, indication = ripple(), onClick = onClick),
        shape = shape,
    ) {
        // Same shape and height for smart and normal folders; only icon and colour differ.
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .background(
                        if (folder.isSmart) scheme.tertiaryContainer else scheme.primaryContainer,
                        RoundedCornerShape(12.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(if (folder.isSmart) R.drawable.ic_label else R.drawable.ic_folder),
                    null,
                    tint = if (folder.isSmart) scheme.onTertiaryContainer else scheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            // Pinned to the top bar: its tab symbol, so you can tell at a glance.
            if (folder.pinIcon != null) {
                Box(
                    Modifier
                        .size(30.dp)
                        .background(scheme.primary, CircleShape)
                        .semantics { contentDescription = "Pinned to the top bar" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(pinIconRes(folder.pinIcon)), null, tint = scheme.onPrimary, modifier = Modifier.size(17.dp))
                }
            }
            }
            Spacer(Modifier.height(10.dp))
            Text(folder.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${entry.documents.size} ${if (entry.documents.size == 1) "file" else "files"}",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                if (folder.isSmart) folder.keywords.joinToString(", ") else "Folder",
                style = MaterialTheme.typography.labelMedium,
                color = if (folder.isSmart) scheme.tertiary else scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
    onPin: () -> Unit,
    onAddToHome: () -> Unit,
    onExport: () -> Unit,
    /** The "+" button: pick files to add to this folder. */
    onAddFiles: () -> Unit = {},
    /** Same sort as the home screen (one setting for the whole app). */
    sort: com.docshelf.app.domain.SortOption,
    onSort: (com.docshelf.app.domain.SortField) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    /** Haptic tick for the type tabs. */
    onTabTap: () -> Unit = {},
) {
    val folder = entry.folder
    var menu by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    // Search inside this folder only.
    var query by remember(folder.id) { mutableStateOf("") }
    // Type tabs inside the folder (only types it contains, plus All Docs), like the home screen.
    // Just a filter over the folder's files, so it costs nothing extra.
    val typeTabs = remember(entry.documents) {
        DocTab.entries.filter { t -> t.kind == DocTab.Kind.Type && entry.documents.any { it.type == t.type } } + DocTab.All
    }
    // Each folder reopens on the type you last looked at in it.
    val context = androidx.compose.ui.platform.LocalContext.current
    val tabPrefs = remember { context.getSharedPreferences("folder_tabs", android.content.Context.MODE_PRIVATE) }
    var typeTabName by remember(folder.id) { mutableStateOf(tabPrefs.getString(folder.id, DocTab.All.name) ?: DocTab.All.name) }
    val folderScope = rememberCoroutineScope()
    val shelfApp = context.applicationContext as com.docshelf.app.DocShelfApp
    val appSettingsNow by shelfApp.settings.collectAsState()
    fun pickType(t: DocTab) {
        if (t.name != typeTabName) shelfApp.haptics.tabSwitch()
        typeTabName = t.name
        tabPrefs.edit().putString(folder.id, t.name).apply()
    }
    val typeTab = typeTabs.firstOrNull { it.name == typeTabName } ?: DocTab.All
    val orderedTabs = appSettingsNow.tabOrder.filter { it in typeTabs }
    val shown = remember(entry.documents, query, typeTab) {
        val q = query.trim()
        entry.documents
            .filter { typeTab == DocTab.All || it.type == typeTab.type }
            .filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }
    }
    val currentShown by rememberUpdatedState(shown)
    val currentController by rememberUpdatedState(controller)
    val focusManager = LocalFocusManager.current
    BackHandler(enabled = query.isNotEmpty()) {
        query = ""
        focusManager.clearFocus()
    }
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
      Box(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding()) {
            // The full search bar at the top (same place as on the home screen), and the folder's
            // name and details in one compact line under it.
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                    Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
                }
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search in ${folder.name}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = { query = "" }, shapes = IconButtonDefaults.shapes()) {
                                Icon(painterResource(R.drawable.ic_close), "Clear search")
                            }
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    shape = CircleShape,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                )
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
                            text = { Text(if (folder.pinIcon == null) "Pin to top bar" else "Pinned tab…") },
                            leadingIcon = { Icon(painterResource(pinIconRes(folder.pinIcon)), null) },
                            onClick = {
                                menu = false
                                onPin()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Add to home screen") },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_add_home), null) },
                            onClick = {
                                menu = false
                                onAddToHome()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Export folder…") },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_backup), null) },
                            onClick = {
                                menu = false
                                onExport()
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
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(folder.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text(
                    buildString {
                        append("  ·  ${entry.documents.size} ${if (entry.documents.size == 1) "file" else "files"}")
                        if (folder.isSmart) append(" · ").append(folder.keywords.joinToString(", "))
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            }
            if (typeTabs.size > 2) {
                // The same type bar as the home screen: reorder, tap again for the top, haptics.
                SubsetTypeBar(
                    present = typeTabs.toSet(),
                    selected = typeTab,
                    countFor = { t -> if (t == DocTab.All) entry.documents.size else entry.documents.count { it.type == t.type } },
                    onSelect = ::pickType,
                    onReselect = { folderScope.launch { listState.animateScrollToItem(0) } },
                )
            }
            SortButtonGroup(sort = sort, onSelect = onSort)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f)
                    // Swipe sideways to the next / previous type, like on the home screen.
                    .then(
                        if (typeTabs.size > 2) Modifier.typeSwipes { dir -> orderedTabs.step(typeTab, dir)?.let(::pickType) } else Modifier,
                    )
                    .dragSelect(currentController.dragSelect, listState, { currentShown.map { it.id } }, { currentController }),
                // Room at the bottom for the floating selection bar.
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (shown.isEmpty() && query.isNotBlank()) {
                    item(key = "no-results") {
                        Column(Modifier.fillParentMaxSize(), verticalArrangement = Arrangement.Center) {
                            EmptyState(
                                icon = R.drawable.ic_search_off,
                                headline = "No results for “${query.trim()}”",
                                supporting = "No file in this folder has that in its name.",
                            )
                        }
                    }
                } else if (entry.documents.isEmpty()) {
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
                    items(shown, key = { it.id }) { doc ->
                        DocumentItem(doc, controller, Modifier.animateItem())
                    }
                }
            }
        }
        // "+": pick files to add to this folder.
        androidx.compose.animation.AnimatedVisibility(
            visible = !controller.isSelecting,
            enter = androidx.compose.animation.scaleIn() + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.scaleOut() + androidx.compose.animation.fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp),
        ) {
            androidx.compose.material3.ExtendedFloatingActionButton(
                onClick = onAddFiles,
                icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                text = { Text("Add files") },
            )
        }
      }
    }
}

// ---------------------------------------------------------------------------------------
// Create / edit folder (the "+" button opens this directly)
// ---------------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FolderEditorSheet(
    editing: Folder?,
    addingDocuments: List<Document>,
    countMatches: (String) -> Int,
    /** Words from file names similar to what is being typed (typed text, keywords already in). */
    similar: (String, List<String>) -> List<FolderSuggestion>,
    onSave: (name: String, keywords: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(editing?.name.orEmpty()) }
    // Each keyword is its own box; the "+" box at the end takes the next one.
    var chips by remember { mutableStateOf(editing?.keywords.orEmpty()) }
    var draft by remember { mutableStateOf("") }
    var mergedNote by remember { mutableStateOf<String?>(null) }
    // The name follows the first keyword until the user types their own name.
    var nameTouched by remember { mutableStateOf(editing != null) }
    val keywords = (chips + draft.trim()).filter { it.isNotEmpty() }.joinToString(", ")
    val parsed = parseKeywords(keywords)
    val matches = remember(keywords) { countMatches(keywords) }
    val canSave = name.isNotBlank() || parsed.isNotEmpty()
    val suggestions = remember(draft, chips) { similar(draft.trim(), chips) }

    fun syncName() {
        if (!nameTouched) name = parseKeywords((chips + draft.trim()).joinToString(",")).firstOrNull().orEmpty()
    }

    /** Adds [word] as a box; a similar existing one (case, plural) is kept instead. */
    fun addKeyword(word: String) {
        val w = word.trim().trim(',')
        draft = ""
        if (w.isEmpty()) return
        val same = chips.firstOrNull { keywordKey(it) == keywordKey(w) }
        if (same != null) {
            mergedNote = if (same == w) null else "“$w” merged with “$same”"
        } else {
            chips = chips + w
            mergedNote = null
        }
        syncName()
    }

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
            Text("Keywords (optional)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                chips.forEach { word ->
                    InputChip(
                        selected = true,
                        onClick = {
                            chips = chips - word
                            syncName()
                        },
                        label = { Text(word) },
                        trailingIcon = { Icon(painterResource(R.drawable.ic_close), "Remove $word", Modifier.size(16.dp)) },
                        shape = RoundedCornerShape(10.dp),
                    )
                }
                // The "+" box: type a keyword, then + / comma / Done adds it.
                OutlinedTextField(
                    value = draft,
                    onValueChange = {
                        if (it.contains(',')) {
                            it.split(',').dropLast(1).forEach(::addKeyword)
                            draft = it.substringAfterLast(',')
                        } else {
                            draft = it
                        }
                        syncName()
                    },
                    placeholder = { Text(if (chips.isEmpty()) "e.g. QB" else "Add") },
                    trailingIcon = {
                        IconButton(onClick = { addKeyword(draft) }, enabled = draft.isNotBlank(), shapes = IconButtonDefaults.shapes()) {
                            Icon(painterResource(R.drawable.ic_add), contentDescription = "Add keyword")
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, capitalization = KeyboardCapitalization.None),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { addKeyword(draft) }),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.width(168.dp),
                )
            }
            Text(
                when {
                    parsed.isEmpty() -> "No keywords: a normal folder you fill by hand."
                    else -> "Smart folder · $matches ${if (matches == 1) "file matches" else "files match"} now. Keywords match whole words in file names; new files join automatically."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (mergedNote != null) {
                Text(mergedNote!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
            }
            if (suggestions.isNotEmpty()) {
                // Tap to add: similar words already used in your file names.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    suggestions.forEach { sug ->
                        SuggestionChip(
                            onClick = { addKeyword(sug.keyword) },
                            label = { Text("${sug.keyword} · ${sug.matchCount}") },
                            icon = { Icon(painterResource(R.drawable.ic_add), null, Modifier.size(16.dp)) },
                            shape = RoundedCornerShape(10.dp),
                        )
                    }
                }
            }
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
    /** Folders to add the files to, and folders to take them out of. */
    onDone: (add: List<Folder>, remove: List<Folder>) -> Unit,
    onNewFolder: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // What is ticked now (starts as "every file already in it"); applied only on Done.
    val initial = remember(folders, documents) {
        folders.filter { e -> documents.all { e.folder.contains(it) } }.map { it.folder.id }.toSet()
    }
    var ticked by remember(initial) { mutableStateOf(initial) }

    fun close(then: () -> Unit) {
        scope.launch { sheetState.hide() }.invokeOnCompletion { then() }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            Text("Add to folder", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 24.dp))
            Text(
                if (documents.size == 1) documents[0].name else "${documents.size} files",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            HorizontalDivider(Modifier.padding(vertical = 8.dp, horizontal = 24.dp))
            // Scrolls when there are many folders; the buttons below always stay visible.
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                items(folders, key = { it.folder.id }) { entry ->
                    val folder = entry.folder
                    // Locked when every file is in it by keyword (can't be taken out by hand).
                    val byKeyword = documents.all { folder.matchesKeywords(it.name) }
                    val checked = byKeyword || folder.id in ticked
                    fun toggle() {
                        ticked = if (folder.id in ticked) ticked - folder.id else ticked + folder.id
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !byKeyword, onClick = ::toggle)
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { toggle() }, enabled = !byKeyword)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(folder.name, style = MaterialTheme.typography.titleMedium)
                            if (byKeyword) {
                                Text(
                                    "In it automatically (keyword in the name)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(onClick = { close(onNewFolder) }, shapes = ButtonDefaults.shapes()) {
                    Icon(painterResource(R.drawable.ic_create_new_folder), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("New folder")
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = {
                        val add = folders.filter { it.folder.id in ticked && it.folder.id !in initial }.map { it.folder }
                        val remove = folders.filter { it.folder.id !in ticked && it.folder.id in initial }.map { it.folder }
                        close { onDone(add, remove) }
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text("Done") }
            }
        }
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
