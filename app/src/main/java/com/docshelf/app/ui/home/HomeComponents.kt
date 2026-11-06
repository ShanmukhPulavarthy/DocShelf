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
import com.docshelf.app.R
import com.docshelf.app.domain.DocTab
import com.docshelf.app.domain.Document
import com.docshelf.app.domain.SortField
import com.docshelf.app.domain.SortOption
import com.docshelf.app.ui.components.MorphShape
import com.docshelf.app.ui.theme.docColors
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
) {
    val focusManager = LocalFocusManager.current
    Row(
        modifier = modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f).heightIn(min = 56.dp),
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
    onDrop: (List<DocTab>) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Local copy while dragging; the saved order comes back through [order].
    var working by remember { mutableStateOf(order) }
    var dragging by remember { mutableStateOf<DocTab?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val widths = remember { mutableStateMapOf<DocTab, Int>() }
    val currentOrder by rememberUpdatedState(order)
    val currentOnDrop by rememberUpdatedState(onDrop)
    val currentOnSwap by rememberUpdatedState(onDragSwap)
    val currentOnStart by rememberUpdatedState(onDragStart)
    LaunchedEffect(order) { if (dragging == null) working = order }

    // Auto-scroll: when the finger nears either edge while dragging, the row scrolls.
    val scrollState = rememberScrollState()
    val tabX = remember { mutableStateMapOf<DocTab, Float>() } // window x, without drag offset
    var touchX by remember { mutableFloatStateOf(0f) }
    var rowLeft by remember { mutableFloatStateOf(0f) }
    var rowWidth by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val edgeZone = with(density) { 56.dp.toPx() }
    val maxSpeed = with(density) { 14.dp.toPx() } // per frame

    fun move(tab: DocTab, to: Int) {
        working = working.toMutableList().apply {
            remove(tab)
            add(to.coerceIn(0, size), tab)
        }
    }

    /** Swaps [tab] with a neighbour once it is dragged past half of that neighbour. */
    fun checkSwap(tab: DocTab) {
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
    val selectedAccent = tabColors(selected).accent
    val motion = MaterialTheme.motionScheme
    PrimaryScrollableTabRow(
        selectedTabIndex = selectedIndex,
        modifier = modifier.onGloballyPositioned {
            rowLeft = it.positionInWindow().x
            rowWidth = it.size.width.toFloat()
        },
        scrollState = scrollState,
        containerColor = Color.Transparent,
        edgePadding = 8.dp,
        indicator = {
            TabRowDefaults.PrimaryIndicator(
                modifier = Modifier.tabIndicatorOffset(selectedIndex, matchContentSize = true),
                width = Dp.Unspecified,
                height = 4.dp,
                color = selectedAccent,
                shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
            )
        },
        divider = {},
    ) {
        working.forEach { tab ->
            key(tab) {
                val colors = tabColors(tab)
                val isSelected = tab == selected
                val isDragged = tab == dragging
                val count = countFor(tab)
                val lift by animateFloatAsState(if (isDragged) 1f else 0f, motion.fastSpatialSpec(), label = "tabLift")
                val liftColor = MaterialTheme.colorScheme.surfaceContainerHighest
                Tab(
                    selected = isSelected,
                    onClick = { onSelect(tab) },
                    selectedContentColor = colors.accent,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .onSizeChanged { widths[tab] = it.width }
                        .onGloballyPositioned { tabX[tab] = it.positionInWindow().x }
                        .zIndex(if (isDragged) 1f else 0f)
                        .graphicsLayer {
                            translationX = if (isDragged) dragOffset else 0f
                            scaleX = 1f + 0.08f * lift
                            scaleY = 1f + 0.08f * lift
                            shadowElevation = 6.dp.toPx() * lift
                            shape = RoundedCornerShape(18.dp)
                            clip = lift > 0f
                        }
                        .background(liftColor.copy(alpha = lift))
                        .pointerInput(tab) {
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
                            contentDescription = "${tab.title}, $count files"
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
                        Icon(painterResource(tab.iconRes()), contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tab.title, style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.width(6.dp))
                        CountBadge(
                            count = count,
                            container = if (isSelected) colors.accent else colors.container,
                            content = if (isSelected) MaterialTheme.colorScheme.surface else colors.onContainer,
                        )
                    }
                }
            }
        }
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
    ButtonGroup(
        overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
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
                        AnimatedVisibility(visible = checked) {
                            Icon(
                                painterResource(if (sort.ascending) R.drawable.ic_arrow_upward else R.drawable.ic_arrow_downward),
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp).size(18.dp),
                            )
                        }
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
}

private fun sortDescription(field: SortField, ascending: Boolean, active: Boolean): String {
    val name = when (field) {
        SortField.Name -> "name"
        SortField.DateModified -> "date modified"
        SortField.Size -> "size"
    }
    return if (active) "$name, ${sortLabel(field, ascending)}, tap to reverse" else name
}

private val CardIconMorph = Morph(MaterialShapes.Square, MaterialShapes.Cookie9Sided)

/** One document: coloured type icon, name, date · size and a type chip. */
@Composable
fun DocumentCard(
    document: Document,
    pageInfo: PageInfo?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = docColors(document.type)
    val motion = MaterialTheme.motionScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, motion.fastSpatialSpec(), label = "cardScale")
    val morph by animateFloatAsState(if (pressed) 1f else 0f, motion.defaultSpatialSpec(), label = "iconMorph")

    val date = remember(document.modifiedMillis) {
        DateUtils.formatDateTime(
            context,
            document.modifiedMillis,
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH,
        )
    }
    val size = remember(document.sizeBytes) { Formatter.formatShortFileSize(context, document.sizeBytes) }

    val cardShape = RoundedCornerShape(24.dp)
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(cardShape)
            .combinedClickable(
                interactionSource = interaction,
                indication = ripple(),
                onClickLabel = "Open",
                onLongClickLabel = "More actions",
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        shape = cardShape,
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(MorphShape(CardIconMorph, morph))
                    .background(colors.container),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(document.type.iconRes()),
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(28.dp),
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
                        text = listOfNotNull(date, size, pageInfo?.label).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(shape = RoundedCornerShape(8.dp), color = colors.container) {
                        Text(
                            text = document.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
    }
}
