package com.docshelf.app.ui.home

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.zIndex
import com.docshelf.app.data.PageInfo
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.layout.positionInParent
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.height
import com.docshelf.app.R
import com.docshelf.app.domain.DocTab
import com.docshelf.app.domain.Document
import com.docshelf.app.domain.SortField
import com.docshelf.app.domain.SortOption
import com.docshelf.app.ui.components.MorphShape
import com.docshelf.app.ui.theme.docColors
import com.docshelf.app.ui.theme.DocColors
import com.docshelf.app.ui.theme.tabColors
import com.docshelf.app.ui.theme.iconRes

/** Pill-shaped search field + Settings gear. */
@Composable
fun SearchRow(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val focusManager = LocalFocusManager.current
    Row(
        modifier = modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 56.dp)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
            placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
            trailingIcon = {
                AnimatedVisibility(
                    visible = query.isNotEmpty(),
                    enter = scaleIn(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeIn(),
                    exit = scaleOut(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeOut(),
                ) {
                    IconButton(onClick = onClear, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = CircleShape,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        )
        Spacer(Modifier.width(8.dp))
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

/**
 * Document-type tabs with icon, accent colour and count badge.
 * Tap the open tab to jump to the top; press and hold a tab, then drag it to reorder.
 */
@Composable
fun DocTabRow(
    order: List<DocTab>,
    selected: DocTab,
    countFor: (DocTab) -> Int,
    onSelect: (DocTab) -> Unit,
    onDragStart: () -> Unit,
    onDragSwap: () -> Unit,
    /** The whole bar in its new order: [DocTab]s and pinned folder ids (String). */
    onDrop: (List<Any>) -> Unit,
    modifier: Modifier = Modifier,
    /** False in the cleaner and inside folders: same look, but tabs can't be dragged. */
    reorderable: Boolean = true,
    /** Folders pinned to the top bar, shown after the type tabs. */
    pins: List<PinTab> = emptyList(),
    /** Id of the pinned tab that is open; it then wins over [selected]. */
    selectedPin: String? = null,
    onSelectPin: (String) -> Unit = {},
    /** Saved order of the whole bar (type tabs and pin ids mixed); null = types, then pins. */
    barOrder: List<Any>? = null,
) {
    val items: List<Any> = barOrder ?: (order + pins.map { it.id })
    // Local copy while dragging; the saved order comes back through [items].
    var working by remember { mutableStateOf(items) }
    var dragging by remember { mutableStateOf<Any?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val widths = remember { mutableStateMapOf<Any, Int>() }
    val selKey: Any = selectedPin ?: selected
    val currentOrder by rememberUpdatedState(items)
    val currentOnDrop by rememberUpdatedState(onDrop)
    val currentOnSwap by rememberUpdatedState(onDragSwap)
    val currentOnStart by rememberUpdatedState(onDragStart)
    LaunchedEffect(items) { if (dragging == null) working = items }

    // Auto-scroll: when the finger nears either edge while dragging, the row scrolls.
    val scrollState = rememberScrollState()
    val tabX = remember { mutableStateMapOf<Any, Float>() } // window x, without drag offset
    var touchX by remember { mutableFloatStateOf(0f) }
    var rowLeft by remember { mutableFloatStateOf(0f) }
    var rowWidth by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val edgeZone = with(density) { 56.dp.toPx() }
    val maxSpeed = with(density) { 14.dp.toPx() } // per frame

    fun move(tab: Any, to: Int) {
        working = working.toMutableList().apply {
            remove(tab)
            add(to.coerceIn(0, size), tab)
        }
    }

    /** Swaps [tab] with a neighbour once it is dragged past half of that neighbour. */
    fun checkSwap(tab: Any) {
        val i = working.indexOf(tab)
        val next = working.getOrNull(i + 1)
        val prev = working.getOrNull(i - 1)
        if (dragOffset > 0 && next != null) {
            val w = widths[next] ?: Int.MAX_VALUE
            if (dragOffset > w / 2f) {
                move(tab, i + 1)
                dragOffset -= w
                currentOnSwap()
            }
        } else if (dragOffset < 0 && prev != null) {
            val w = widths[prev] ?: Int.MAX_VALUE
            if (-dragOffset > w / 2f) {
                move(tab, i - 1)
                dragOffset += w
                currentOnSwap()
            }
        }
    }

    LaunchedEffect(dragging) {
        val tab = dragging ?: return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val finger = (tabX[tab] ?: continue) + dragOffset + touchX - rowLeft
            val speed = when {
                finger < edgeZone -> -maxSpeed * ((edgeZone - finger) / edgeZone).coerceIn(0f, 1f)
                finger > rowWidth - edgeZone -> maxSpeed * ((finger - (rowWidth - edgeZone)) / edgeZone).coerceIn(0f, 1f)
                else -> 0f
            }
            if (speed != 0f) {
                val scrolled = scrollState.scrollBy(speed)
                // The content moved under the finger; keep the tab under it.
                dragOffset += scrolled
                if (scrolled != 0f) checkSwap(tab)
            }
        }
    }

    fun endDrag() {
        dragging = null
        dragOffset = 0f
        if (working != currentOrder) currentOnDrop(working)
    }

    val selectedIndex = working.indexOf(selected).coerceAtLeast(0)
    val selectedAccent = if (selectedPin != null) MaterialTheme.colorScheme.primary else tabColors(selected).accent
    val motion = MaterialTheme.motionScheme
    // Tab positions inside the scrolling row (for the indicator and "scroll into view").
    val tabLeft = remember { mutableStateMapOf<Any, Int>() }
    val pad = with(density) { 24.dp.toPx() }
    var firstPlacement by remember { mutableStateOf(true) }
    // Only scroll when the chosen tab is partly off-screen, and only briefly. (The Material tab row
    // always slid the chosen tab to the centre; taps during that ~0.5 s slide were swallowed.)
    LaunchedEffect(selKey, tabLeft[selKey], rowWidth) {
        if (dragging != null) return@LaunchedEffect
        val x = tabLeft[selKey] ?: return@LaunchedEffect
        val w = widths[selKey] ?: return@LaunchedEffect
        if (rowWidth <= 0f) return@LaunchedEffect
        val start = scrollState.value
        val target = when {
            x - pad < start -> (x - pad).toInt().coerceAtLeast(0)
            x + w + pad > start + rowWidth -> (x + w + pad - rowWidth).toInt()
            else -> null
        }
        if (target != null) {
            if (firstPlacement) scrollState.scrollTo(target) else scrollState.animateScrollTo(target, tween(180))
        }
        firstPlacement = false
    }
    val indicatorX by animateFloatAsState((tabLeft[selKey] ?: 0).toFloat(), motion.fastSpatialSpec(), label = "indicatorX")
    val indicatorW by animateFloatAsState((widths[selKey] ?: 0).toFloat(), motion.fastSpatialSpec(), label = "indicatorW")
    // Tab positions are measured inside the row, which has 8 dp padding; the underline is drawn
    // from the outer edge, so add it back (it sat 8 dp to the left). A small inset keeps it just
    // inside the tab's width.
    val rowPad = with(density) { 8.dp.toPx() }
    val inset = with(density) { 4.dp.toPx() }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned {
                rowLeft = it.positionInWindow().x
                rowWidth = it.size.width.toFloat()
            }
            .horizontalScroll(scrollState),
    ) {
    Row(Modifier.padding(horizontal = 8.dp)) {
        working.forEach { tab ->
            key(tab) {
                // A type tab, or a pinned folder (its id).
                val pin = (tab as? String)?.let { id -> pins.firstOrNull { it.id == id } }
                // (No early return here: a return out of key { } breaks the release build's R8.)
                if (tab is DocTab || pin != null) {
                val scheme = MaterialTheme.colorScheme
                val colors = if (tab is DocTab) tabColors(tab) else DocColors(scheme.primary, scheme.primaryContainer, scheme.onPrimaryContainer)
                val isSelected = if (tab is DocTab) tab == selected && selectedPin == null else tab == selectedPin
                val isDragged = tab == dragging
                val count = if (tab is DocTab) countFor(tab) else pin!!.count
                val title = if (tab is DocTab) tab.title else pin!!.title
                val icon = if (tab is DocTab) tab.iconRes() else pin!!.icon
                // A plain tween, not the bouncy spring: the spring overshot past 0 after a drop.
                val lift by animateFloatAsState(if (isDragged) 1f else 0f, tween(150), label = "tabLift")
                val liftColor = scheme.surfaceContainerHighest
                // Own press source: the long-press that starts a drag must not leave a ripple behind.
                val interaction = remember { MutableInteractionSource() }
                Tab(
                    selected = isSelected,
                    onClick = { if (tab is DocTab) onSelect(tab) else onSelectPin(tab as String) },
                    interactionSource = interaction,
                    selectedContentColor = colors.accent,
                    unselectedContentColor = scheme.onSurfaceVariant,
                    modifier = Modifier
                        .onSizeChanged { widths[tab] = it.width }
                        .onGloballyPositioned {
                            tabX[tab] = it.positionInWindow().x
                            if (tab != dragging) tabLeft[tab] = it.positionInParent().x.toInt()
                        }
                        .zIndex(if (isDragged) 1f else 0f)
                        .graphicsLayer {
                            translationX = if (isDragged) dragOffset else 0f
                            scaleX = 1f + 0.08f * lift
                            scaleY = 1f + 0.08f * lift
                            // No shadow: in light mode its fade-out after a drop looked like a flicker.
                            shape = RoundedCornerShape(18.dp)
                            clip = true
                        }
                        .background(liftColor.copy(alpha = lift.coerceIn(0f, 1f)))
                        .pointerInput(tab, reorderable) {
                            if (!reorderable) return@pointerInput
                            detectDragGesturesAfterLongPress(
                                onDragStart = { start ->
                                    touchX = start.x
                                    dragging = tab
                                    dragOffset = 0f
                                    currentOnStart()
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragOffset += amount.x
                                    checkSwap(tab)
                                },
                                onDragEnd = ::endDrag,
                                onDragCancel = ::endDrag,
                            )
                        }
                        .semantics {
                            contentDescription = "$title, $count files"
                            customActions = listOf(
                                CustomAccessibilityAction("Move left") {
                                    val i = working.indexOf(tab)
                                    if (i > 0) { move(tab, i - 1); currentOnDrop(working) }
                                    i > 0
                                },
                                CustomAccessibilityAction("Move right") {
                                    val i = working.indexOf(tab)
                                    if (i < working.lastIndex) { move(tab, i + 1); currentOnDrop(working) }
                                    i < working.lastIndex
                                },
                            )
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        Spacer(Modifier.width(6.dp))
                        CountBadge(
                            count = count,
                            container = if (isSelected) colors.accent else colors.container,
                            content = if (isSelected) scheme.surface else colors.onContainer,
                        )
                    }
                }
                }
            }
        }
    }
    // Selected-tab indicator, sliding between tabs.
    Box(
        Modifier
            .align(Alignment.BottomStart)
            .graphicsLayer { translationX = indicatorX + rowPad + inset }
            .width(with(density) { (indicatorW - 2 * inset).coerceAtLeast(0f).toDp() })
            .height(4.dp)
            .background(selectedAccent, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)),
    )
    }
}

@Composable
private fun CountBadge(count: Int, container: Color, content: Color) {
    Box(
        modifier = Modifier
            .heightIn(min = 20.dp)
            .background(container, CircleShape)
            .padding(horizontal = 7.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (count > 999) "999+" else count.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = content,
        )
    }
}

/** Connected Expressive ButtonGroup: Name / Date / Size. Tapping the active one flips direction. */
@Composable
fun SortButtonGroup(
    sort: SortOption,
    onSelect: (SortField) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fields = SortField.entries
    // Appearance → Floating sort buttons: the 3.5 pill (raised, with its own padding).
    val floating = LocalFloatingSort.current
    val outer = if (floating) Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp) else modifier
    androidx.compose.material3.Surface(
        shape = CircleShape,
        color = if (floating) MaterialTheme.colorScheme.surfaceContainerHigh else androidx.compose.ui.graphics.Color.Transparent,
        shadowElevation = if (floating) 3.dp else 0.dp,
        modifier = if (floating) outer.then(modifier) else Modifier,
    ) {
    ButtonGroup(
        overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
        modifier = if (floating) Modifier.fillMaxWidth().padding(4.dp) else modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        fields.forEachIndexed { index, field ->
            val checked = sort.field == field
            val label = sortLabel(field, if (checked) sort.ascending else null)
            customItem(
                buttonGroupContent = {
                    val interaction = remember { MutableInteractionSource() }
                    ToggleButton(
                        checked = checked,
                        onCheckedChange = { onSelect(field) },
                        interactionSource = interaction,
                        // Slim padding so four labels ("Newest", "Largest", …) fit on narrow phones.
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp),
                        shapes = when (index) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            fields.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .animateWidth(interaction)
                            .semantics { contentDescription = "Sort by ${sortDescription(field, sort.ascending, checked)}" },
                    ) {
                        // No arrow: the label already says the direction, and four buttons need the room.
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                menuContent = { menuState ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = {
                            onSelect(field)
                            menuState.dismiss()
                        },
                    )
                },
            )
        }
    }
}
}

/** Label for a sort button; [ascending] is null when the button is not active. */
private fun sortLabel(field: SortField, ascending: Boolean?): String = when (field) {
    SortField.Name -> when (ascending) {
        null -> "Name"
        true -> "A–Z"
        false -> "Z–A"
    }
    SortField.DateModified -> when (ascending) {
        null -> "Date"
        true -> "Oldest"
        false -> "Newest"
    }
    SortField.Size -> when (ascending) {
        null -> "Size"
        true -> "Smallest"
        false -> "Largest"
    }
    SortField.Opened -> when (ascending) {
        null, false -> "Recent"
        true -> "Earliest"
    }
}

private fun sortDescription(field: SortField, ascending: Boolean, active: Boolean): String {
    val name = when (field) {
        SortField.Name -> "name"
        SortField.DateModified -> "date modified"
        SortField.Size -> "size"
        SortField.Opened -> "last opened"
    }
    return if (active) "$name, ${sortLabel(field, ascending)}, tap to reverse" else name
}

/** A folder pinned to the tab bar. */
data class PinTab(val id: String, val title: String, @androidx.annotation.DrawableRes val icon: Int, val count: Int)

/** Appearance → Floating sort buttons (provided by MainActivity). */
val LocalFloatingSort = androidx.compose.runtime.staticCompositionLocalOf { false }
