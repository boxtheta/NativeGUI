package org.boxtheta.ui.components.primitives

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/** Which arrow keys move a [RovingFocusState]. */
public enum class RovingOrientation { Horizontal, Vertical }

/**
 * Roving tab index for a group of items (Tabs, Toolbar, SegmentedControl, RadioGroup, menus): the group is one
 * Tab stop (the active item), arrows move focus between enabled items, Home/End go to the first/last enabled
 * item. Configure it with [rovingFocusGroup] on the container and [rovingFocusItem] on each item.
 */
@Stable
public class RovingFocusState(initialIndex: Int = 0) {
    /** The item that holds the group's Tab stop (and that focus returns to when Tab enters the group). */
    public var activeIndex: Int by mutableIntStateOf(initialIndex)

    internal var itemCount: Int = 0
    internal var isEnabled: (Int) -> Boolean = { true }
    internal var orientation: RovingOrientation = RovingOrientation.Horizontal
    internal var wrap: Boolean = false
    internal var onMove: ((Int) -> Unit)? = null
    internal val requesters = HashMap<Int, FocusRequester>()

    /** The index that can take focus by Tab: the active item if enabled, else the first enabled item. */
    public val tabStop: Int
        get() = if (activeIndex in 0 until itemCount && isEnabled(activeIndex)) activeIndex else firstEnabled()

    /** First enabled index, or -1. */
    public fun firstEnabled(): Int = (0 until itemCount).firstOrNull { isEnabled(it) } ?: -1

    /** Last enabled index, or -1. */
    public fun lastEnabled(): Int = (itemCount - 1 downTo 0).firstOrNull { isEnabled(it) } ?: -1

    /** The next enabled index from [from] in [direction] (±1), wrapping if configured; [from] itself if none. */
    public fun nextEnabled(from: Int, direction: Int): Int {
        if (itemCount == 0) return -1
        var i = from
        repeat(itemCount) {
            i += direction
            if (i < 0 || i >= itemCount) {
                if (!wrap) return from
                i = (i + itemCount) % itemCount
            }
            if (isEnabled(i)) return i
        }
        return from
    }

    /** Makes [index] the active item and focuses it. Returns false if it is disabled or not composed. */
    public fun focus(index: Int): Boolean {
        if (index !in 0 until itemCount || !isEnabled(index)) return false
        val requester = requesters[index] ?: return false
        activeIndex = index
        return runCatching { requester.requestFocus() }.isSuccess
    }

    internal fun moveTo(index: Int): Boolean {
        if (index < 0) return false
        val moved = index != activeIndex
        if (!focus(index)) return false
        if (moved) onMove?.invoke(index)
        return true
    }
}

/** Remembers a [RovingFocusState] whose Tab stop starts at [initialIndex]. */
@Composable
public fun rememberRovingFocusState(initialIndex: Int = 0): RovingFocusState = remember { RovingFocusState(initialIndex) }

/**
 * Makes this container a roving-focus group of [itemCount] items: arrows along [orientation] (←/→ follow the
 * layout direction), Home and End move focus, skipping items for which [isEnabled] is false; [wrap] continues
 * from the other end. With [selectOnMove], [onSelect] is called for every item focus moves to (automatic
 * activation, as Tabs and RadioGroup do).
 */
@Composable
public fun Modifier.rovingFocusGroup(
    state: RovingFocusState,
    itemCount: Int,
    orientation: RovingOrientation = RovingOrientation.Horizontal,
    wrap: Boolean = false,
    isEnabled: (Int) -> Boolean = { true },
    selectOnMove: Boolean = false,
    onSelect: (Int) -> Unit = {},
): Modifier {
    state.itemCount = itemCount
    state.isEnabled = isEnabled
    state.orientation = orientation
    state.wrap = wrap
    state.onMove = if (selectOnMove) onSelect else null
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return this.onKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown || e.isCtrlPressed || e.isMetaPressed || e.isAltPressed) return@onKeyEvent false
        val from = state.tabStop
        val horizontal = state.orientation == RovingOrientation.Horizontal
        val forward = if (horizontal) (if (rtl) Key.DirectionLeft else Key.DirectionRight) else Key.DirectionDown
        val backward = if (horizontal) (if (rtl) Key.DirectionRight else Key.DirectionLeft) else Key.DirectionUp
        when (e.key) {
            forward -> { state.moveTo(state.nextEnabled(from, 1)); true }
            backward -> { state.moveTo(state.nextEnabled(from, -1)); true }
            Key.MoveHome -> { state.moveTo(state.firstEnabled()); true }
            Key.MoveEnd -> { state.moveTo(state.lastEnabled()); true }
            else -> false
        }
    }
}

/**
 * Item [index] of a roving-focus group. Put it before the item's `focusable`/`clickable` modifier: only the
 * group's Tab stop can take focus by Tab, and an item that gains focus (e.g. by click) becomes the active one.
 */
@Composable
public fun Modifier.rovingFocusItem(state: RovingFocusState, index: Int): Modifier {
    val requester = remember { FocusRequester() }
    DisposableEffect(state, index, requester) {
        state.requesters[index] = requester
        onDispose { if (state.requesters[index] === requester) state.requesters.remove(index) }
    }
    return this
        .focusRequester(requester)
        .focusProperties { canFocus = state.tabStop == index }
        .onFocusChanged { if (it.isFocused && state.activeIndex != index) state.activeIndex = index }
}
