package com.docshelf.app.ui.home

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.docshelf.app.DocShelfApp
import com.docshelf.app.domain.DocTab
import com.docshelf.app.domain.SwipeAreas
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * The home screen's type bar for places that show a subset of types (a folder, the Document
 * cleaner): same look, drag to reorder (saved in the app-wide type order, so every bar matches),
 * tap the open tab again to jump to the top, and haptics. Only types in [present] are shown,
 * in the user's order, with All Docs where the user put it.
 */
@Composable
fun SubsetTypeBar(
    present: Set<DocTab>,
    selected: DocTab,
    countFor: (DocTab) -> Int,
    onSelect: (DocTab) -> Unit,
    onReselect: () -> Unit,
) {
    val app = LocalContext.current.applicationContext as DocShelfApp
    val settings by app.settings.collectAsState()
    val scope = rememberCoroutineScope()
    val order = settings.tabOrder.filter { it in present }
    DocTabRow(
        order = order,
        selected = selected,
        countFor = countFor,
        onSelect = { t ->
            app.haptics.tabSwitch()
            if (t == selected) onReselect() else onSelect(t)
        },
        onDragStart = app.haptics::longPress,
        onDragSwap = app.haptics::tabSwitch,
        onDrop = { newOrder ->
            app.haptics.confirm()
            scope.launch { saveSubsetOrder(app, newOrder.filterIsInstance<DocTab>()) }
        },
    )
}

/**
 * Puts the reordered [subset] back into the app-wide order: the slots those types held keep their
 * positions, and are filled in the new order (other tabs and pinned folders don't move).
 */
private suspend fun saveSubsetOrder(app: DocShelfApp, subset: List<DocTab>) {
    val s = app.settings.value
    val set = subset.toSet()
    fun merge(list: List<DocTab>): List<DocTab> {
        val it = subset.iterator()
        return list.map { t -> if (t in set && it.hasNext()) it.next() else t }
    }
    val types = merge(s.tabOrder)
    val keys = if (s.barOrder.isEmpty()) types.map { it.name } else {
        val it = subset.iterator()
        s.barOrder.map { k -> if (DocTab.entries.any { t -> t.name == k && t in set } && it.hasNext()) it.next().name else k }
    }
    app.settingsRepository.setBarOrder(keys, types)
}

/**
 * Swipe left / right over a list to move to the next / previous type, with the same rules as the
 * home screen (Settings → Swipe areas): card edges belong to file swipes, a press-and-hold is not
 * a swipe, and it only watches (never blocks scrolling).
 */
@Composable
fun Modifier.typeSwipes(onSwipe: (Int) -> Unit): Modifier {
    val app = LocalContext.current.applicationContext as DocShelfApp
    val areas: SwipeAreas = app.settings.collectAsState().value.swipeAreas
    if (!areas.tabSwipes) return this
    val distance = with(LocalDensity.current) { areas.tabDistanceDp.dp.toPx() }
    val current by rememberUpdatedState(onSwipe)
    return pointerInput(areas) {
        val holdMs = viewConfiguration.longPressTimeoutMillis
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
            var last = down.position
            var movedAt = -1L
            var fingers = 1
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                fingers = maxOf(fingers, event.changes.count { it.pressed })
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                last = change.position
                if (movedAt < 0 && (last - down.position).getDistance() > slop) movedAt = change.uptimeMillis
                if (!change.pressed) break
            }
            if (fingers > 1) return@awaitEachGesture // two-finger select, not a swipe
            if (EdgeSwipe.claimedAt >= down.uptimeMillis) return@awaitEachGesture
            if (movedAt < 0 || movedAt - down.uptimeMillis > holdMs) return@awaitEachGesture
            val dx = last.x - down.position.x
            val dy = last.y - down.position.y
            val sideways = if (areas.diagonal) abs(dx) >= abs(dy) * 0.7f else abs(dx) >= abs(dy) * 2f
            if (abs(dx) >= distance && sideways) current(if (dx < 0) 1 else -1)
        }
    }
}

/** The next / previous tab in [tabs] from [from], or null at either end. */
fun List<DocTab>.step(from: DocTab, direction: Int): DocTab? = getOrNull(indexOf(from) + direction)
