package com.docshelf.app.ui.home

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.withTimeoutOrNull
import com.docshelf.app.domain.DragSelect
import com.docshelf.app.domain.ShakeAction
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import com.docshelf.app.R
import com.docshelf.app.data.PageInfo
import com.docshelf.app.domain.Document
import com.docshelf.app.domain.Folder
import com.docshelf.app.domain.SwipeAction
import com.docshelf.app.domain.DocType
import com.docshelf.app.data.ApkInfo
import androidx.compose.foundation.Image
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import android.os.SystemClock
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import com.docshelf.app.ui.components.MorphShape
import com.docshelf.app.ui.theme.docColors
import com.docshelf.app.ui.theme.iconRes
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Everything a document row needs, shared by every list (tabs, Starred, folder view). */
@Stable
class DocumentListController(
    val pageInfo: Map<Long, PageInfo>,
    val selectedIds: Set<Long>,
    val starredIds: Set<Long>,
    /** Folder being viewed: enables "Remove from this folder" for hand-added files. */
    val currentFolder: Folder?,
    /** Key ("<slot><id>") of the row whose compact menu is open. */
    val menuFor: String?,
    val swipe: SwipePrefs,
    /** App name / version / icon for APK cards (loaded lazily). */
    val apkInfo: suspend (Document) -> ApkInfo?,
    val onOpen: (Document) -> Unit,
    /** Press-and-hold; the key identifies the row (the same file can be listed twice). */
    val onLongPress: (Document, String) -> Unit,
    val onToggleStar: (Document) -> Unit,
    val onToggleSelect: (Document) -> Unit,
    val onMenuDismiss: () -> Unit,
    val onAction: (Document, DocumentAction) -> Unit,
    val onSwipe: (Document, SwipeAction) -> Unit,
    val onSwipeThreshold: () -> Unit,
    /** Drag select replaces the whole selection with this set. */
    val onSetSelection: (Set<Long>) -> Unit = {},
    val dragSelect: DragSelect = DragSelect.Both,
    /** A card that glows briefly (the random font you just came back from). */
    val highlightId: Long? = null,
    /** Settings → PDF thumbnails: first page on PDF cards. */
    val pdfThumbnails: Boolean = false,
    val pdfThumbnail: suspend (Document) -> android.graphics.Bitmap? = { null },
    /** Press and hold a PDF's icon: quick look without leaving DocShelf. */
    val onPreview: (Document) -> Unit = {},
) {
    val isSelecting: Boolean get() = selectedIds.isNotEmpty()
}

/** One document: swipe actions around a card with a press-and-hold compact menu. */
@Composable
fun DocumentItem(
    document: Document,
    c: DocumentListController,
    modifier: Modifier = Modifier,
    /** Distinguishes rows when one file appears twice on a screen (Starred + Frequently opened). */
    slot: String = "",
) {
    val isApk = document.type == DocType.Apk
    val right = if (c.isSelecting) SwipeAction.None else if (isApk) c.swipe.apkRight else c.swipe.right
    val left = if (c.isSelecting) SwipeAction.None else if (isApk) c.swipe.apkLeft else c.swipe.left
    val state = rememberSwipeToDismissBoxState()
    // Edge-only swipes: remember where the finger went down. A swipe to the right must start on
    // the left strip, a swipe to the left on the right strip; the middle is left for tab swipes.
    var width by remember { mutableIntStateOf(0) }
    var fromLeftEdge by remember { mutableStateOf(true) }
    var fromRightEdge by remember { mutableStateOf(true) }
    val edgePx = with(LocalDensity.current) { c.swipe.areas.edgeWidthDp.dp.toPx() }
    val edgeOnly = c.swipe.areas.edgeOnly
    var lastTouch by remember { mutableLongStateOf(0L) }
    val scope = rememberCoroutineScope()
    val onSwipe by rememberUpdatedState(c.onSwipe)
    val onThreshold by rememberUpdatedState(c.onSwipeThreshold)

    // A tick when the swipe passes the point where letting go triggers the action.
    LaunchedEffect(state) {
        snapshotFlow { state.targetValue }
            .distinctUntilChanged()
            .collect { if (it != SwipeToDismissBoxValue.Settled) onThreshold() }
    }

    SwipeToDismissBox(
        state = state,
        modifier = modifier
            .onSizeChanged { width = it.width }
            .pointerInput(edgeOnly, edgePx, right, left) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    lastTouch = SystemClock.uptimeMillis()
                    fromLeftEdge = !edgeOnly || down.position.x <= edgePx
                    fromRightEdge = !edgeOnly || down.position.x >= width - edgePx
                    // Tell the tab-swipe detector this gesture belongs to the card.
                    if ((fromLeftEdge && right != SwipeAction.None) || (fromRightEdge && left != SwipeAction.None)) {
                        EdgeSwipe.claimedAt = down.uptimeMillis
                    }
                }
            },
        enableDismissFromStartToEnd = right != SwipeAction.None && fromLeftEdge,
        enableDismissFromEndToStart = left != SwipeAction.None && fromRightEdge,
        onDismiss = { value ->
            scope.launch { state.reset() } // the card slides back; Delete removes it from the list anyway
            // Only a real finger swipe counts. The list remembers each row's swipe state by file,
            // so when Undo brings a swiped-away file back, its old "dismissed" state is restored —
            // without this check that restored state deleted the file a second time.
            if (SystemClock.uptimeMillis() - lastTouch < SWIPE_TOUCH_WINDOW_MS) {
                val action = if (value == SwipeToDismissBoxValue.StartToEnd) right else left
                onSwipe(document, action)
            }
        },
        backgroundContent = {
            val direction = state.dismissDirection
            val action = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> right
                SwipeToDismissBoxValue.EndToStart -> left
                SwipeToDismissBoxValue.Settled -> SwipeAction.None
            }
            SwipeBackground(action, direction, armed = state.targetValue != SwipeToDismissBoxValue.Settled)
        },
    ) {
        DocumentCard(document, c, "$slot${document.id}")
    }
}

@Composable
private fun SwipeBackground(action: SwipeAction, direction: SwipeToDismissBoxValue, armed: Boolean) {
    if (action == SwipeAction.None) return
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (action) {
        SwipeAction.Delete -> scheme.errorContainer to scheme.onErrorContainer
        SwipeAction.Star -> Color(0xFFFFDDB3) to Color(0xFF291800)
        else -> scheme.secondaryContainer to scheme.onSecondaryContainer
    }
    val color by animateColorAsState(if (armed) container else scheme.surfaceContainerHighest, label = "swipeBg")
    val iconScale by animateFloatAsState(if (armed) 1.25f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "swipeIcon")
    Row(
        Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)).background(color).padding(horizontal = 24.dp),
        horizontalArrangement = if (direction == SwipeToDismissBoxValue.StartToEnd) Arrangement.Start else Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(action.iconRes()),
            contentDescription = null,
            tint = content,
            modifier = Modifier.graphicsLayer {
                scaleX = iconScale
                scaleY = iconScale
            },
        )
        Spacer(Modifier.width(10.dp))
        Text(action.label, style = MaterialTheme.typography.labelLarge, color = content)
    }
}

@DrawableRes
fun SwipeAction.iconRes(): Int = when (this) {
    SwipeAction.None -> R.drawable.ic_close
    SwipeAction.Delete -> R.drawable.ic_delete
    SwipeAction.Rename -> R.drawable.ic_edit
    SwipeAction.Share -> R.drawable.ic_share
    SwipeAction.Star -> R.drawable.ic_star
    SwipeAction.AddToFolder -> R.drawable.ic_create_new_folder
    SwipeAction.Info -> R.drawable.ic_info
    SwipeAction.Install -> R.drawable.ic_install
}

private val CardIconMorph = Morph(MaterialShapes.Square, MaterialShapes.Cookie9Sided)

/**
 * Coloured type icon, name, date · size · pages and a type chip.
 * Gmail-style selection: tap the icon to select (it flips to a tick); while selecting, a tap
 * anywhere on the card toggles it.
 */
@Composable
private fun DocumentCard(document: Document, c: DocumentListController, key: String) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val colors = docColors(document.type)
    val motion = MaterialTheme.motionScheme
    val selected = document.id in c.selectedIds
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, motion.fastSpatialSpec(), label = "cardScale")
    val apkIcon = document.type == DocType.Apk
    // Type tiles morph to a cookie on hold; an APK's own icon would be cut by that, so it
    // only squishes a little (like the card) and morphs only behind the tick.
    val morph by animateFloatAsState(if ((pressed && !apkIcon) || selected) 1f else 0f, motion.defaultSpatialSpec(), label = "iconMorph")
    val iconSquish by animateFloatAsState(if (pressed && apkIcon && !selected) 0.9f else 1f, motion.fastSpatialSpec(), label = "iconSquish")
    val flip by animateFloatAsState(if (selected) 180f else 0f, motion.defaultSpatialSpec(), label = "iconFlip")
    val container by animateColorAsState(
        when {
            selected -> MaterialTheme.colorScheme.secondaryContainer
            document.id == c.highlightId -> MaterialTheme.colorScheme.tertiaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerLow
        },
        motion.defaultEffectsSpec(),
        label = "cardColor",
    )
    var touch by remember { mutableStateOf(Offset.Zero) }
    var cardHeight by remember { mutableStateOf(0) }

    val date = remember(document.modifiedMillis) {
        DateUtils.formatDateTime(context, document.modifiedMillis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)
    }
    val size = remember(document.sizeBytes) { Formatter.formatShortFileSize(context, document.sizeBytes) }
    val cardShape = RoundedCornerShape(24.dp)
    val apk by produceState<ApkInfo?>(null, document.id, document.modifiedMillis) {
        if (document.type == DocType.Apk) value = c.apkInfo(document)
    }
    val isPdf = document.type == DocType.Pdf
    val thumb by produceState<android.graphics.Bitmap?>(null, document.id, document.modifiedMillis, c.pdfThumbnails) {
        value = if (isPdf && c.pdfThumbnails) c.pdfThumbnail(document) else null
    }

    Box {
        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { cardHeight = it.height }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(cardShape)
                // Remember where the finger went down, so the menu opens right there.
                .pointerInput(Unit) {
                    awaitEachGesture { touch = awaitFirstDown(requireUnconsumed = false).position }
                }
                .combinedClickable(
                    interactionSource = interaction,
                    indication = ripple(),
                    onClickLabel = if (c.isSelecting) "Select" else "Open",
                    onLongClickLabel = "More actions",
                    onClick = { if (c.isSelecting) c.onToggleSelect(document) else c.onOpen(document) },
                    onLongClick = { if (c.isSelecting) c.onToggleSelect(document) else c.onLongPress(document, key) },
                )
                .semantics { this.selected = selected },
            shape = cardShape,
            colors = CardDefaults.elevatedCardColors(containerColor = container),
        ) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                // The icon is its own button: tap to select, like Gmail's avatars. The file format
                // sits right under it, so all the type cues are together on the left.
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .graphicsLayer {
                            scaleX = iconSquish
                            scaleY = iconSquish
                            rotationY = flip
                            cameraDistance = 12f * density.density
                        }
                        .clip(MorphShape(CardIconMorph, morph))
                        // APKs show only their own app icon, without the coloured tile behind it.
                        .background(
                            when {
                                flip > 90f -> MaterialTheme.colorScheme.primary
                                apk?.icon != null -> Color.Transparent
                                thumb != null -> Color.White
                                else -> colors.container
                            },
                        )
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = false, radius = 26.dp),
                            onLongClickLabel = if (isPdf) "Preview" else null,
                            // Works while selecting too: the icon's tap selects, its hold previews.
                            onLongClick = if (isPdf) ({ c.onPreview(document) }) else null,
                            onClick = { c.onToggleSelect(document) },
                        )
                        .semantics {
                            role = Role.Checkbox
                            contentDescription = if (selected) "Selected, tap to unselect" else "Select ${document.name}"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (flip > 90f) {
                        Icon(
                            painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            // Counter-rotate so the tick isn't mirrored.
                            modifier = Modifier.size(28.dp).graphicsLayer { rotationY = 180f },
                        )
                    } else if (thumb != null) {
                        Image(
                            thumb!!.asImageBitmap(),
                            contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (apk?.icon != null) {
                        Image(apk!!.icon!!.asImageBitmap(), contentDescription = null, modifier = Modifier.size(48.dp))
                    } else {
                        Icon(
                            painterResource(document.type.iconRes()),
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
                Text(
                    text = document.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (document.type == DocType.Apk) MaterialTheme.colorScheme.onSurfaceVariant else colors.accent,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 2.dp),
                )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = document.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.size(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = listOfNotNull(
                                apk?.let { a -> listOfNotNull(a.label, a.version?.let { "v$it" }).joinToString(" ") },
                                date,
                                size,
                                c.pageInfo[document.id]?.label,
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            // Wraps to a second line (card grows) instead of cutting details off.
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                StarButton(starred = document.id in c.starredIds, onClick = { c.onToggleStar(document) })
            }
        }

        // Compact press-and-hold menu, opened at the finger.
        val offset = with(density) { DpOffset(touch.x.toDp(), (touch.y - cardHeight).toDp()) }
        // Only built while open: a closed menu on every card made each new tab's first frame heavier.
        if (c.menuFor == key) DropdownMenu(
            expanded = true,
            onDismissRequest = c.onMenuDismiss,
            offset = offset,
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            CompactMenu(document, c)
        }
    }
}

/** Four quick icons on top, then a short list: about a third of the old sheet's height. */
@Composable
private fun CompactMenu(document: Document, c: DocumentListController) {
    val starred = document.id in c.starredIds
    Column(Modifier.widthIn(min = 220.dp, max = 260.dp)) {
        Text(
            document.name,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            QuickIcon(if (starred) R.drawable.ic_star else R.drawable.ic_star_border, if (starred) "Unstar" else "Star", if (starred) StarAmber else null) {
                c.onAction(document, if (starred) DocumentAction.Unstar else DocumentAction.Star)
            }
            QuickIcon(R.drawable.ic_share, "Share") { c.onAction(document, DocumentAction.Share) }
            QuickIcon(R.drawable.ic_open_in_new, "Open with") { c.onAction(document, DocumentAction.OpenWith) }
            QuickIcon(R.drawable.ic_info, "File info") { c.onAction(document, DocumentAction.Info) }
        }
        HorizontalDivider(Modifier.padding(vertical = 4.dp, horizontal = 12.dp))
        MenuRow(R.drawable.ic_create_new_folder, "Add to folder") { c.onAction(document, DocumentAction.AddToFolder) }
        // Inside a folder: any file can be taken out, including ones its keywords found.
        if (c.currentFolder != null) {
            MenuRow(R.drawable.ic_close, "Remove from folder") { c.onAction(document, DocumentAction.RemoveFromFolder) }
        }
        MenuRow(R.drawable.ic_check, "Select") { c.onAction(document, DocumentAction.Select) }
        MenuRow(R.drawable.ic_add_home, "Add to home screen") { c.onAction(document, DocumentAction.AddToHome) }
        MenuRow(R.drawable.ic_edit, "Rename") { c.onAction(document, DocumentAction.Rename) }
        MenuRow(R.drawable.ic_delete, "Delete", danger = true) { c.onAction(document, DocumentAction.Delete) }
    }
}

@Composable
private fun QuickIcon(@DrawableRes icon: Int, label: String, tint: Color? = null, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(),
        colors = IconButtonDefaults.filledTonalIconButtonColors(),
        modifier = Modifier.size(44.dp),
    ) {
        Icon(painterResource(icon), contentDescription = label, tint = tint ?: MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

@Composable
private fun MenuRow(@DrawableRes icon: Int, label: String, danger: Boolean = false, onClick: () -> Unit) {
    val tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}

/** Shared between the cards and the tab-swipe detector: when a card's edge strip took a gesture. */
object EdgeSwipe {
    @Volatile
    var claimedAt: Long = -1L
}

/** A swipe must finish within this long after the finger touched the card. */
private const val SWIPE_TOUCH_WINDOW_MS = 4_000L

internal val StarAmber = Color(0xFFE8A000)

/** Always-visible star: yellow outline, filled when starred; one tap toggles it. */
@Composable
private fun StarButton(starred: Boolean, onClick: () -> Unit) {
    val pop by animateFloatAsState(
        if (starred) 1f else 0.85f,
        MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "starPop",
    )
    IconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(),
        modifier = Modifier.padding(start = 4.dp).size(40.dp),
    ) {
        Icon(
            painterResource(if (starred) R.drawable.ic_star else R.drawable.ic_star_border),
            contentDescription = if (starred) "Remove from Starred" else "Add to Starred",
            tint = StarAmber,
            modifier = Modifier.size(24.dp).graphicsLayer {
                scaleX = pop
                scaleY = pop
            },
        )
    }
}

/** Bar that replaces the search row while selecting (Gmail style). */
@Composable
fun SelectionBar(
    count: Int,
    allStarred: Boolean,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onStar: () -> Unit,
    onAddToFolder: () -> Unit,
    /** One file: rename. Several: batch rename, one after another. */
    onRename: (() -> Unit)?,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    /** Copy the files to a folder picked in Android's file picker. */
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
    /** What shaking does; that action moves into ⋮ and Rename takes its place on the bar. */
    shakeAction: ShakeAction = ShakeAction.Off,
    /** Inside a folder: take the selected files out of it (they stay out, even by keyword). */
    onRemoveFromFolder: (() -> Unit)? = null,
    /** Look for copies of the selected files. */
    onFindDuplicates: (() -> Unit)? = null,
) {
    var more by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp)
            .heightIn(min = 60.dp),
        shadowElevation = 6.dp,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(44.dp)) {
                Icon(painterResource(R.drawable.ic_close), contentDescription = "Cancel selection")
            }
            // Standard auto-size text: shrinks to fit whatever space and font size the phone has,
            // so it is never cut off (no per-device tuning).
            BasicText(
                "$count selected",
                style = MaterialTheme.typography.titleMedium.copy(color = MaterialTheme.colorScheme.onSecondaryContainer),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = MaterialTheme.typography.titleMedium.fontSize),
                modifier = Modifier.weight(1f).padding(start = 2.dp),
            )
            // Four actions on the bar, the rest in ⋮. The one you already do by shaking moves into
            // ⋮ and Rename takes its place, so the bar never repeats what shake does.
            val starAct = BarAction("star", if (allStarred) R.drawable.ic_star else R.drawable.ic_star_border, if (allStarred) "Unstar" else "Star", onStar, if (allStarred) StarAmber else null)
            val folderAct = BarAction("folder", R.drawable.ic_create_new_folder, "Add to folder", onAddToFolder)
            val shareAct = BarAction("share", R.drawable.ic_share, "Share", onShare)
            val deleteAct = BarAction("delete", R.drawable.ic_delete, "Delete", onDelete)
            val renameAct = onRename?.let { BarAction("rename", R.drawable.ic_edit, if (count > 1) "Rename one by one" else "Rename", it) }
            val shaken = when (shakeAction) {
                ShakeAction.Delete -> "delete"
                ShakeAction.Share -> "share"
                ShakeAction.Star -> "star"
                ShakeAction.AddToFolder -> "folder"
                else -> null
            }
            val primary = listOf(starAct, folderAct, shareAct, deleteAct)
            val onBar = if (shaken != null && renameAct != null) primary.map { if (it.key == shaken) renameAct else it } else primary
            val inMenu = buildList {
                add(BarAction("all", R.drawable.ic_select_all, "Select all", onSelectAll))
                if (renameAct != null && renameAct !in onBar) add(renameAct)
                primary.filter { it !in onBar }.forEach { add(it) }
                add(BarAction("copy", R.drawable.ic_copy, "Copy to…", onCopy))
                onFindDuplicates?.let { add(BarAction("dupes", R.drawable.ic_cleaner, "Find duplicates", it)) }
                onRemoveFromFolder?.let { add(BarAction("unfolder", R.drawable.ic_close, "Remove from folder", it)) }
            }
            onBar.forEach { a ->
                IconButton(onClick = a.onClick, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(44.dp)) {
                    Icon(painterResource(a.icon), contentDescription = a.label, tint = a.tint ?: MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
            Box {
                IconButton(onClick = { more = true }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(44.dp)) {
                    Icon(painterResource(R.drawable.ic_more_vert), contentDescription = "More actions")
                }
                DropdownMenu(expanded = more, onDismissRequest = { more = false }, shape = RoundedCornerShape(20.dp)) {
                    inMenu.forEach { a ->
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(a.label) },
                            leadingIcon = { Icon(painterResource(a.icon), null, tint = a.tint ?: MaterialTheme.colorScheme.onSurfaceVariant) },
                            onClick = { more = false; a.onClick() },
                        )
                    }
                }
            }
        }
    }
}

/** The file that already has the wanted name: its real card plus every action, in the rename dialog. */
@Composable
fun ClashCard(document: Document, c: DocumentListController, onAction: (Document, DocumentAction) -> Unit) {
    val starred = document.id in c.starredIds
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DocumentCard(document, c, "clash${document.id}")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            QuickIcon(R.drawable.ic_open_in_new, "Open") { onAction(document, DocumentAction.OpenWith) }
            QuickIcon(R.drawable.ic_edit, "Rename this file") { onAction(document, DocumentAction.Rename) }
            QuickIcon(R.drawable.ic_share, "Share") { onAction(document, DocumentAction.Share) }
            QuickIcon(if (starred) R.drawable.ic_star else R.drawable.ic_star_border, if (starred) "Unstar" else "Star", if (starred) StarAmber else null) {
                onAction(document, if (starred) DocumentAction.Unstar else DocumentAction.Star)
            }
            QuickIcon(R.drawable.ic_info, "File info") { onAction(document, DocumentAction.Info) }
            QuickIcon(R.drawable.ic_delete, "Delete", MaterialTheme.colorScheme.error) { onAction(document, DocumentAction.Delete) }
        }
    }
}

/**
 * Select many files in one go (Settings → Select many files):
 * - Hold and drag: press and hold a file, then slide up or down without lifting your finger.
 * - Two fingers: put two fingers on a file and slide.
 * Every file between the first one and the one under your finger is selected; if the first file
 * was already selected, the range is unselected instead. Near the top or bottom edge the list
 * keeps scrolling (even while the finger is still). One-finger scrolling and swipes are untouched.
 */
@Composable
fun Modifier.dragSelect(
    mode: DragSelect,
    listState: LazyListState,
    ids: () -> List<Long>,
    c: () -> DocumentListController,
    /** Turns a list item key into a file id (plain lists use the id itself). */
    idOf: (Any) -> Long? = { it as? Long },
): Modifier {
    if (mode == DragSelect.Off) return this
    // Shared between the gesture and the auto-scroll loop.
    val drag = remember { DragSelectState() }
    LaunchedEffect(listState) {
        while (true) {
            withFrameNanos { }
            if (drag.speed != 0f) {
                listState.dispatchRawDelta(drag.speed)
                drag.update?.invoke()
            }
        }
    }
    // 4.0: only the two-finger gesture (hold-and-drag was removed to leave room for drag & drop).
    val hold = false
    val twoFingers = true
    return pointerInput(mode, listState) {
        val edge = 72.dp.toPx()
        val maxSpeed = 22.dp.toPx()
        val slop = viewConfiguration.touchSlop
        // Item offsets start after the list's top padding; pointer y starts at the list's edge.
        fun idAt(y: Float): Long? {
            val info = listState.layoutInfo
            val yy = y - info.beforeContentPadding
            return info.visibleItemsInfo.firstOrNull { yy >= it.offset && yy < it.offset + it.size }?.key?.let(idOf)
        }
        fun PointerEvent.uptimeMillis(): Long = changes.maxOf { it.uptimeMillis }
        fun avgY(e: PointerEvent): Float? {
            val down = e.changes.filter { it.pressed }
            return if (down.isEmpty()) null else down.map { it.position.y }.average().toFloat()
        }
        awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val base = c().selectedIds
            var started = false
            var startY = first.position.y
            // Phase 1: decide whether this gesture is a drag-select.
            val deadline = first.uptimeMillis + viewConfiguration.longPressTimeoutMillis
            var held = false
            var lastTime = first.uptimeMillis
            while (!started) {
                val event = if (hold && !held) {
                    withTimeoutOrNull((deadline - lastTime).coerceAtLeast(1L)) { awaitPointerEvent(PointerEventPass.Initial) }
                } else {
                    awaitPointerEvent(PointerEventPass.Initial)
                }
                if (event == null) { // finger stayed down without moving: it's a hold
                    held = true
                    continue
                }
                lastTime = event.changes.maxOf { it.uptimeMillis }
                val pressed = event.changes.count { it.pressed }
                if (pressed == 0) return@awaitEachGesture
                // Three or more fingers: a system gesture (e.g. 3-finger screenshot), not ours.
                if (pressed >= 3) return@awaitEachGesture
                if (twoFingers && pressed == 2) {
                    // Start right away, even if the first finger already moved a bit or the list
                    // began to scroll: that used to cancel it on the home screen.
                    started = true
                    startY = avgY(event) ?: startY
                } else if (pressed == 1) {
                    val ch = event.changes.firstOrNull { it.id == first.id } ?: event.changes.first { it.pressed }
                    val dist = maxOf(kotlin.math.abs(ch.position.y - first.position.y), kotlin.math.abs(ch.position.x - first.position.x))
                    if (held && dist > slop) {
                        started = true // hold, then slide
                        c().onMenuDismiss()
                    } else if (!held && dist > slop * 4 && !twoFingers) {
                        return@awaitEachGesture // ordinary scroll or swipe
                    } else if (!held && dist > slop * 4 && event.uptimeMillis() - first.uptimeMillis > 250) {
                        return@awaitEachGesture // a one-finger scroll; no second finger came
                    }
                }
                if (started) event.changes.forEach { it.consume() }
            }
            val all = ids()
            val anchor = idAt(startY) ?: return@awaitEachGesture
            val unselect = anchor in base
            var y = startY
            var lastHere: Long? = null
            fun apply() {
                val here = idAt(y) ?: return
                if (here == lastHere) return
                lastHere = here
                val a = all.indexOf(anchor)
                val b = all.indexOf(here)
                if (a < 0 || b < 0) return
                val range = all.subList(minOf(a, b), maxOf(a, b) + 1)
                c().onSetSelection(if (unselect) base - range.toSet() else base + range)
            }
            drag.update = { lastHere = null; apply() }
            apply()
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.count { it.pressed } >= 3) {
                        c().onSetSelection(base) // a 3-finger gesture after all: undo
                        break
                    }
                    val now = avgY(event) ?: break
                    event.changes.forEach { it.consume() } // the list doesn't scroll under the finger
                    y = now
                    val h = size.height
                    drag.speed = when {
                        y < edge -> -maxSpeed * ((edge - y) / edge).coerceIn(0f, 1f)
                        y > h - edge -> maxSpeed * ((y - (h - edge)) / edge).coerceIn(0f, 1f)
                        else -> 0f
                    }
                    apply()
                }
            } finally {
                drag.speed = 0f
                drag.update = null
            }
        }
    }
}

private class DragSelectState {
    @Volatile var speed = 0f
    @Volatile var update: (() -> Unit)? = null
}

/** The file being renamed, as its card (no menu, no swipes); hold a PDF's icon to preview it. */
@Composable
fun RenameHeader(document: Document, c: DocumentListController) {
    // Selection taps would change the selection behind the dialog, so they're switched off here.
    val quiet = remember(c) {
        DocumentListController(
            pageInfo = c.pageInfo, selectedIds = emptySet(), starredIds = c.starredIds, currentFolder = null,
            menuFor = null, swipe = c.swipe, apkInfo = c.apkInfo, onOpen = c.onOpen,
            onLongPress = { _, _ -> }, onToggleStar = c.onToggleStar, onToggleSelect = {}, onMenuDismiss = {},
            onAction = { _, _ -> }, onSwipe = { _, _ -> }, onSwipeThreshold = {},
            pdfThumbnails = true, pdfThumbnail = c.pdfThumbnail, onPreview = c.onPreview,
        )
    }
    DocumentCard(document, quiet, "rename${document.id}")
}

private data class BarAction(val key: String, @DrawableRes val icon: Int, val label: String, val onClick: () -> Unit, val tint: Color? = null)
