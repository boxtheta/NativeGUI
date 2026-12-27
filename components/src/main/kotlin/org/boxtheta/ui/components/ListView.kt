package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.boxtheta.ui.components.primitives.btSelectionMark
import org.boxtheta.ui.components.primitives.revealItem
import org.boxtheta.ui.components.primitives.startEdgeInWindow
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSize
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.LocalBtContentColor
import org.boxtheta.ui.theme.LocalBtTextStyle
import org.boxtheta.ui.theme.animateBtColor
import org.boxtheta.ui.theme.btFocusRing
import kotlin.math.max
import androidx.compose.runtime.key as composeKey

/** ListView's defaults and limits. The design system has no such component: its look is that of [TreeView]'s rows. */
internal object ListViewSpec {
    /** The height of [TreeView]'s rows, `control-sm`. */
    val RowHeight: Dp = BtSize.controlSm

    /** The padding of [DataTable]'s cells. At the end it clears the overlay [Scrollbar] too, by 4 dp. */
    val RowPadding: PaddingValues = PaddingValues(horizontal = BtSpace.space3)

    /** Past how many rows that cannot be selected a key looks for one that can, so that it never goes over all. */
    const val LONGEST_RUN = 10_000

    /** Frames until rows that a key has changed are composed (the first) and laid out (when the second begins). */
    const val LAYOUT_FRAMES = 2
}

/** How a row of a [ListView] stands, for what the application draws in it: what reads one of these follows it. */
@Stable
public class ListRowState internal constructor(private val hover: State<Boolean>) {
    /** Whether this is the selected row. */
    public var selected: Boolean by mutableStateOf(false)
        internal set

    /** Whether the list has the keyboard focus and its keys mean this row: the selected one, else the first. */
    public var focused: Boolean by mutableStateOf(false)
        internal set

    /** Whether the pointer is over the row. Never true of a row that cannot be selected. */
    public val hovered: Boolean get() = hover.value
}

/**
 * A list of [count] rows, which may be a million, with one of them selected: each [row] is drawn by the application,
 * and made only when it comes into view. [label] is the list's accessible name. For rows that have columns with names
 * there is [DataTable], and for a hierarchy that is at hand as a whole [TreeView].
 *
 * **Rows** go by their index, from 0. Nothing here goes over all of them, neither to lay them out nor to find the
 * selected one. [count] is asked when it matters and not only when the list is composed, so that rows that are Compose
 * state can change at any time: give it and [key] from the same rows. [key] names a row for as long as it is there (as
 * for `LazyColumn`): rows that are put in or taken out above those on screen then leave these where they are, up to some
 * hundred at once, which is as far as a lazy list looks for them (for more, scroll [state]). A row is
 * [rowHeight] high (by default as in [TreeView], `control-sm`), or with null as high as its content, inside
 * [rowPadding]; the content is centred in the height, has `body-sm` text in `ink`, and is given the row's
 * [ListRowState]. The list needs a bounded height and is no higher than its rows; [contentPadding] is the room above
 * the first and below the last. Without rows it shows [empty].
 *
 * **Selection** is the application's: it gives [selectedIndex] (null for none), and [onSelect] says which row is to be
 * selected and by what: a click, a key or the row's context menu ([SelectionCause]). An index is what costs nothing to
 * find a row by, but it is not the row: where rows can be put in or taken out above, keep the selected row's own name
 * and give the index it has now. An index past the last row selects none, and the keys go on from the last. A row for
 * which [isSelectable] is false, a heading over a group say, is stepped over by the keys and is the application's
 * alone: it takes no click and has no hover ground.
 *
 * **Keyboard.** The list is one Tab stop. ↑, ↓, Home, End, Page Up and Page Down select another row, from the selected
 * one or without one from the first, and Space selects the row the keys mean; Enter calls [onActivate]. The row is
 * scrolled into view by the least distance, with what lies above the first or below the last row that can be selected.
 * [onRowKey] is asked before all that for each key that goes down, with its modifiers and the row it means: true says
 * that the key was the application's. That is for the keys of a tree whose rows the application lays out one after the
 * other (← and →), for Delete, copying or type-ahead. When it selects another row, that is scrolled into view too. What
 * can be focused in a row is a Tab stop of its own after the list's, and keeps its keys.
 *
 * **Pointer.** A press on a row gives the list the focus, a click selects the row (each click is reported, also on the
 * selected row), and a double-click calls [onActivate] after that. A press that a control in the row takes is the
 * control's. [onRowContextMenu] is called as [DataTable]'s: on a secondary press on a row that can be selected, after
 * the row is selected and the list focused, and on the context-menu key or Shift+F10, with a position in window pixels,
 * that of the pointer or the row's lower corner at its start (the left; the right in a right-to-left layout).
 *
 * **Look.** The list has `surface` for its ground and the overlay [Scrollbar]. It draws what [TreeView] does for a row:
 * the hover ground, the selection mark, and the inset focus ring for the keyboard. With [drawsRowStates] false it draws
 * none of the three, and the row does by its [ListRowState].
 *
 * **From the application.** `state.revealItem(index)` scrolls [state] to a row by the least distance; a selection that
 * the application changes by itself does not scroll. With another [state] the rows are made afresh, and none of the old
 * ones is kept to be used again. [rowsFocus] gives the list the keyboard focus, from a filter field above it say.
 */
@Composable
public fun ListView(
    count: () -> Int,
    key: (index: Int) -> Any,
    label: String,
    selectedIndex: Int?,
    onSelect: (index: Int, cause: SelectionCause) -> Unit,
    modifier: Modifier = Modifier,
    onActivate: ((index: Int) -> Unit)? = null,
    onRowKey: ((index: Int, event: KeyEvent) -> Boolean)? = null,
    onRowContextMenu: ((index: Int, position: Offset) -> Unit)? = null,
    isSelectable: (index: Int) -> Boolean = { true },
    rowHeight: Dp? = ListViewSpec.RowHeight,
    rowPadding: PaddingValues = ListViewSpec.RowPadding,
    contentPadding: PaddingValues = PaddingValues(),
    drawsRowStates: Boolean = true,
    state: LazyListState = rememberLazyListState(),
    rowsFocus: FocusRequester? = null,
    empty: (@Composable () -> Unit)? = null,
    row: @Composable (index: Int, state: ListRowState) -> Unit,
) {
    val rows = ListRows(count, key, selectedIndex, isSelectable, onSelect, onActivate, onRowKey, onRowContextMenu)
    val latest = rememberUpdatedState(rows)
    val scope = rememberCoroutineScope()
    val control = remember(state, scope) { ListControl(state, scope) { latest.value } }
    control.layout = LocalLayoutDirection.current
    var focused by remember { mutableStateOf(false) }
    val focusIndex = if (focused) rows.focusIndex else -1
    val size = rows.count
    Box(
        modifier
            .background(Bt.colors.surface)
            // With no row to show it on, the focus is shown on the list.
            .btFocusRing(focused && focusIndex < 0, BtRadius.radius0, inset = true)
            .focusRequester(control.focus)
            .then(if (rowsFocus != null) Modifier.focusRequester(rowsFocus) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            // The keys of a control in a row are its own.
            .onKeyEvent { focused && control.onKey(it) }
            .focusable()
            .semantics {
                contentDescription = label
                collectionInfo = CollectionInfo(rowCount = size, columnCount = 1)
            },
    ) {
        if (size == 0) empty?.invoke()
        composeKey(state) {
            LazyColumn(Modifier.fillMaxWidth().onPlaced { control.coordinates = it }, state, contentPadding) {
                items(count(), key, contentType = isSelectable) { i ->
                    ListViewRow(
                        i, remember { key(i) }, control, isSelectable(i), onRowContextMenu != null, i == selectedIndex, i == focusIndex,
                        rowHeight, rowPadding, drawsRowStates, row,
                    )
                }
            }
        }
        // As high as the rows are, which this must not decide.
        Box(Modifier.matchParentSize()) {
            Scrollbar(state, Orientation.Vertical, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
    }
}

/** What a [ListView] was last called with, as its keys and its rows need it. */
private class ListRows(
    private val counted: () -> Int,
    val key: (Int) -> Any,
    val selectedIndex: Int?,
    val isSelectable: (Int) -> Boolean,
    val onSelect: (Int, SelectionCause) -> Unit,
    val onActivate: ((Int) -> Unit)?,
    val onRowKey: ((Int, KeyEvent) -> Boolean)?,
    val onRowContextMenu: ((Int, Offset) -> Unit)?,
) {
    /** How many there are at this moment, which those that were composed last need not be. */
    val count: Int get() = counted()

    /** The next row that can be selected from [from] in the [direction], 1 for down and -1 for up; -1 for none. */
    fun next(from: Int, direction: Int): Int {
        var i = from
        repeat(ListViewSpec.LONGEST_RUN) {
            i += direction
            if (i !in 0 until count) return -1
            if (isSelectable(i)) return i
        }
        return -1
    }

    /** The row the keys mean: the selected one, else the first, or the last for an index past it. -1 for none. */
    val focusIndex: Int
        get() = when {
            selectedIndex == null || selectedIndex < 0 -> next(-1, 1)
            selectedIndex < count -> selectedIndex
            else -> next(count, -1)
        }

    /**
     * Whether row [index] is still the one with the key [name]. The rows can have changed since they were composed, and by
     * what the application does in one call before the next: it is never given the index of a row it does not have, nor
     * of another one than was meant.
     */
    fun has(index: Int, name: Any): Boolean = index in 0 until count && key(index) == name

    val selectedKey: Any? get() = selectedIndex?.takeIf { it in 0 until count }?.let(key)
}

/** The keys and clicks of a [ListView] whose rows are [rows] now. It stays the same, so that rows can be skipped. */
@Stable
private class ListControl(
    private val state: LazyListState,
    private val scope: CoroutineScope,
    private val rows: () -> ListRows,
) {
    val focus = FocusRequester()

    /** Those of the lazy list. */
    var coordinates: LayoutCoordinates? = null
    var layout: LayoutDirection = LayoutDirection.Ltr

    fun takeFocus() {
        runCatching { focus.requestFocus() }
    }

    fun click(index: Int, name: Any) {
        val r = rows()
        if (!r.has(index, name)) return
        r.onSelect(index, SelectionCause.Click)
        scope.launch { if (rows().has(index, name)) state.revealItem(index) }
    }

    fun doubleClick(index: Int, name: Any) {
        val r = rows()
        if (r.has(index, name)) r.onActivate?.invoke(index)
    }

    fun openMenu(index: Int, name: Any, at: Offset) {
        takeFocus()
        val r = rows()
        if (!r.has(index, name)) return
        if (index != r.selectedIndex) r.onSelect(index, SelectionCause.ContextMenu)
        if (r.has(index, name)) r.onRowContextMenu?.invoke(index, at)
    }

    fun onKey(e: KeyEvent): Boolean {
        if (e.type != KeyEventType.KeyDown) return false
        val r = rows()
        val asked = r.focusIndex
        if (asked < 0) return false
        val before = r.selectedKey
        if (r.onRowKey?.invoke(asked, e) == true) {
            followFrom(before)
            return true
        }
        // Again: the application may have taken rows out and left the key to the list all the same.
        val at = r.focusIndex
        if (at < 0) return false
        if (e.isCtrlPressed || e.isMetaPressed || e.isAltPressed) return false
        when (e.key) {
            Key.DirectionDown -> select(r, r.next(at, 1), at, 1)
            Key.DirectionUp -> select(r, r.next(at, -1), at, -1)
            Key.MoveHome -> select(r, r.next(-1, 1), at, -1)
            Key.MoveEnd -> select(r, r.next(r.count, -1), at, 1)
            Key.PageDown -> select(r, r.pageFrom(at, 1), at, 1)
            Key.PageUp -> select(r, r.pageFrom(at, -1), at, -1)
            Key.Spacebar -> select(r, at, at, 0)
            Key.Enter, Key.NumPadEnter -> (r.onActivate ?: return false).invoke(at)
            Key.Menu -> return openMenuByKey(r, at)
            Key.F10 -> return e.isShiftPressed && openMenuByKey(r, at)
            else -> return false
        }
        return true
    }

    /**
     * Selects row [to], or with -1 stays at row [at], and shows it. When no row that can be selected follows in the
     * [direction], no key leads to those that do follow, the heading over the first group say: they are shown with it.
     */
    private fun select(r: ListRows, to: Int, at: Int, direction: Int) {
        val shown = if (to >= 0) to else at
        val end = if (direction == 0 || r.next(shown, direction) >= 0) shown else if (direction < 0) 0 else r.count - 1
        if (to >= 0) r.onSelect(to, SelectionCause.Keyboard)
        scope.launch {
            if (end != shown) state.revealItem(end)
            state.revealItem(shown)
        }
    }

    /** The row a page from [at] in the [direction], or the nearest to that which can be selected, [at] at the least. */
    private fun ListRows.pageFrom(at: Int, direction: Int): Int {
        val info = state.layoutInfo
        val whole = info.visibleItemsInfo.count {
            it.offset >= info.viewportStartOffset && it.offset + it.size <= info.viewportEndOffset
        }
        val to = (at + direction * max(1, whole - 1)).coerceIn(0, count - 1)
        if (isSelectable(to)) return to
        val beyond = next(to, direction)
        return if (beyond >= 0) beyond else next(to, -direction).takeIf { (it - at) * direction >= 0 } ?: -1
    }

    /** Shows the selected row when a key of the application has made it another than the one named [before]. */
    private fun followFrom(before: Any?) {
        scope.launch {
            repeat(ListViewSpec.LAYOUT_FRAMES) { withFrameNanos { } }
            val now = rows()
            val selected = now.selectedKey
            if (selected != null && selected != before) state.revealItem(now.selectedIndex!!)
        }
    }

    private fun openMenuByKey(r: ListRows, at: Int): Boolean {
        val open = r.onRowContextMenu ?: return false
        val name = r.key(at)
        if (at != r.selectedIndex) r.onSelect(at, SelectionCause.ContextMenu)
        scope.launch {
            if (!rows().has(at, name)) return@launch
            state.revealItem(at)
            if (rows().has(at, name)) open(at, cornerInWindow(at))
        }
        return true
    }

    private fun cornerInWindow(index: Int): Offset {
        val list = coordinates?.takeIf { it.isAttached } ?: return Offset.Zero
        val info = state.layoutInfo
        val row = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return list.startEdgeInWindow(0f, layout)
        return list.startEdgeInWindow((row.offset + row.size - info.viewportStartOffset).toFloat(), layout)
    }
}

@Composable
private fun ListViewRow(
    index: Int,
    name: Any,
    control: ListControl,
    selectable: Boolean,
    hasMenu: Boolean,
    selected: Boolean,
    focused: Boolean,
    height: Dp?,
    padding: PaddingValues,
    drawsStates: Boolean,
    content: @Composable (Int, ListRowState) -> Unit,
) {
    val c = Bt.colors
    val hover = remember { MutableInteractionSource() }
    val hovered = hover.collectIsHoveredAsState()
    val state = remember { ListRowState(hovered) }
    state.selected = selected
    state.focused = focused
    var holdsFocus by remember { mutableStateOf(false) }
    val states = if (!drawsStates) Modifier else {
        val ground by animateBtColor(if (hovered.value) c.surfaceRaised else Color.Transparent, label = "listViewRowBg")
        Modifier.background(ground).btSelectionMark(selected).btFocusRing(focused, BtRadius.radius0, inset = true)
    }
    Box(
        Modifier
            // Over the rows beside it while a control in it has the focus: its ring can reach out of the row.
            .onFocusChanged { holdsFocus = it.hasFocus }
            .zIndex(if (holdsFocus) 1f else 0f)
            .fillMaxWidth()
            .then(if (height != null) Modifier.height(height) else Modifier)
            .then(states)
            .then(if (selectable) Modifier.hoverable(hover).rowClicks(index, name, control) else Modifier)
            .then(if (selectable && hasMenu) Modifier.secondaryPress { control.openMenu(index, name, it) } else Modifier)
            .semantics(mergeDescendants = true) {
                collectionItemInfo = CollectionItemInfo(rowIndex = index, rowSpan = 1, columnIndex = 0, columnSpan = 1)
                if (selectable) {
                    this.selected = selected
                    onClick {
                        control.takeFocus()
                        control.click(index, name)
                        true
                    }
                }
            }
            .padding(padding),
        contentAlignment = Alignment.CenterStart,
    ) {
        CompositionLocalProvider(LocalBtTextStyle provides Bt.type.bodySm, LocalBtContentColor provides c.ink) {
            content(index, state)
        }
    }
}

/**
 * Primary-button clicks on a row, as in [DataTable]: the focus on the press, the click on a release over the row, and a
 * second click within the double-tap timeout as a double-click. A press that a control in the row has taken is left to
 * it.
 */
@Composable
private fun Modifier.rowClicks(index: Int, name: Any, control: ListControl): Modifier {
    val row by rememberUpdatedState(index)
    return pointerInput(control, name) {
        var lastUp: Long? = null
        awaitEachGesture {
            val down = awaitFirstDown()
            val buttons = currentEvent.buttons
            if (buttons.isSecondaryPressed || buttons.isTertiaryPressed) return@awaitEachGesture
            control.takeFocus()
            val isSecond = lastUp?.let { down.uptimeMillis - it <= viewConfiguration.doubleTapTimeoutMillis } == true
            val up = waitForUpOrCancellation() ?: return@awaitEachGesture
            up.consume()
            control.click(row, name)
            if (isSecond) control.doubleClick(row, name)
            lastUp = if (isSecond) null else up.uptimeMillis
        }
    }
}
