package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import org.boxtheta.ui.components.primitives.PositionedOverlay
import org.boxtheta.ui.components.primitives.CaretDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.AnchoredOverlay
import org.boxtheta.ui.components.primitives.Caret
import org.boxtheta.ui.components.primitives.ListBoxRow
import org.boxtheta.ui.components.primitives.LocalProbeRecorder
import org.boxtheta.ui.components.primitives.OverlayAlign
import org.boxtheta.ui.components.primitives.OverlayDismissReason
import org.boxtheta.ui.components.primitives.RovingFocusState
import org.boxtheta.ui.components.primitives.RovingOrientation
import org.boxtheta.ui.components.primitives.btOverlayEnter
import org.boxtheta.ui.components.primitives.btOverlaySurface
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.rememberRovingFocusState
import org.boxtheta.ui.components.primitives.rovingFocusGroup
import org.boxtheta.ui.components.primitives.rovingFocusItem
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.btFocusVisibility

/** One entry of a [Menu] or [ContextMenu] (`index.d.ts` MenuItem): an [Action], a [Separator] or a [Submenu]. */
public sealed interface MenuItem {
    /**
     * An action row: [label], an optional [shortcut] shown as a key cap, [danger] for destructive actions
     * (`fault` text), [enabled] false to dim and skip it, and an [onSelect] called once the menu has closed, before the
     * menu's own.
     */
    @Immutable
    public data class Action(
        val id: String,
        val label: String,
        val shortcut: String? = null,
        val danger: Boolean = false,
        val enabled: Boolean = true,
        val onSelect: (() -> Unit)? = null,
    ) : MenuItem

    /** A 1px `line` rule between groups of actions. */
    public data object Separator : MenuItem

    /**
     * A row that opens the list [items] beside it (library extension; [MenuBar]'s submenu behaviour and look):
     * a right chevron instead of a shortcut; → or Enter or Space opens it on its first enabled item, the pointer
     * opens it on entering the row (no delay, as in the menu bar); ← or Esc closes that level only and puts focus
     * back on the row. In a right-to-left layout it opens to the left, and the chevron and the two arrow keys turn
     * round. An action chosen in it runs as one of the menu's own: the whole menu closes, then its `onSelect` runs and the
     * menu's `onSelect` with its id. [enabled] false dims it and the keyboard skips it.
     */
    @Immutable
    public data class Submenu(
        val id: String,
        val label: String,
        val items: List<MenuItem>,
        val enabled: Boolean = true,
    ) : MenuItem
}

/** The rows of a menu list that take focus (actions and submenus, not separators). */
internal val List<MenuItem>.entries: List<MenuItem> get() = filter { it !is MenuItem.Separator }

/** Whether a row of a menu list can be focused and chosen. */
internal val MenuItem.isEnabled: Boolean get() = when (this) {
    is MenuItem.Action -> enabled
    is MenuItem.Submenu -> enabled
    MenuItem.Separator -> false
}

/**
 * Where the pointer is among the open submenus of one [Menu] or [ContextMenu]: a press in a submenu is outside
 * the first list's layer, which must not close the menu for it (as [MenuBar] keeps its `pointerInLevels`).
 */
internal class MenuPointer {
    val inSubmenus = HashSet<Any>()
    val inAny: Boolean get() = inSubmenus.isNotEmpty()
}



/** Menu geometry without a token (bundle.css `.bt-menu*`). */
private object MenuSpec {
    /** `.bt-menu-list { min-width: 200px }`. */
    val ListMinWidth = 200.dp
}

private enum class OpenFocus { None, First, Last }

/**
 * A button labelled [label] that opens a list of actions [items] (the ARIA menu pattern), for secondary
 * actions. Click, Enter, Space or ↓ open it and focus the first enabled item (↑ the last); ↑/↓ move and wrap,
 * skipping disabled items; Home/End go to the first/last; Enter or Space (or a click) activate an item: the menu
 * closes ([onOpenChange]), then the item's own `onSelect` runs and [onSelect] with its id, and focus returns to the
 * trigger. So what is chosen may open a dialog and wait for it: the menu is not in the way behind it.
 * Esc closes and returns focus; Tab closes and moves on from the trigger; a click outside closes. Controlled
 * with [open] and [onOpenChange]; uncontrolled when [open] is null. The list opens under the menu's box,
 * aligned to its [align] edge, on `surface-raised` with `shadow-overlay`; the trigger is a [Button] of
 * [variant] and [size] with a down chevron.
 */
@Composable
public fun Menu(
    label: String,
    items: List<MenuItem>,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit = {},
    open: Boolean? = null,
    onOpenChange: (Boolean) -> Unit = {},
    align: OverlayAlign = OverlayAlign.Start,
    variant: ButtonVariant = ButtonVariant.Secondary,
    size: ButtonSize = ButtonSize.Md,
    interactionSource: MutableInteractionSource? = null,
) {
    var inner by remember { mutableStateOf(false) }
    val isOpen = open ?: inner
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val triggerHovered by source.collectIsHoveredAsState()
    val trigger = remember { FocusRequester() }
    val roving = rememberRovingFocusState()
    val focusManager = LocalFocusManager.current
    val pointer = remember { MenuPointer() }
    var openFocus by remember { mutableStateOf(OpenFocus.None) }
    val focusedIndexState = remember { mutableIntStateOf(-1) }
    var focusedIndex by focusedIndexState
    var moveOn by remember { mutableStateOf<FocusDirection?>(null) }

    fun setOpen(next: Boolean) {
        if (next == isOpen) return
        if (open == null) inner = next
        onOpenChange(next)
    }

    fun openFrom(focus: OpenFocus) {
        openFocus = focus
        setOpen(true)
    }

    fun close(direction: FocusDirection? = null) {
        moveOn = direction
        focusedIndex = -1
        setOpen(false)
    }

    fun activate(action: MenuItem.Action) {
        if (!action.enabled) return
        // Closed first, as MenuBar does it: what is chosen may not return for long (a FileDialog), and may open this menu again.
        close()
        action.onSelect?.invoke()
        onSelect(action.id)
    }

    Box(modifier.btProbe("bt-menu")) {
        Button(
            onClick = { if (isOpen) close() else openFrom(OpenFocus.First) },
            modifier = Modifier
                .focusRequester(trigger)
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown || isOpen) return@onPreviewKeyEvent false
                    when (e.key) {
                        Key.DirectionDown -> { openFrom(OpenFocus.First); true }
                        Key.DirectionUp -> { openFrom(OpenFocus.Last); true }
                        else -> false
                    }
                }
                .semantics { if (isOpen) collapse { close(); true } else expand { openFrom(OpenFocus.First); true } },
            variant = variant,
            size = size,
            interactionSource = source,
        ) {
            BtText(label, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
            Caret() // .bt-caret: ink-muted, always pointing down
        }
        AnchoredOverlay(
            open = isOpen,
            onDismissRequest = { reason ->
                // A press on the trigger is "outside" the list; the trigger's own click then closes it. So is one
                // in an open submenu, which must not close the menu.
                if (reason != OverlayDismissReason.OutsideClick || (!triggerHovered && !pointer.inAny)) close()
            },
            align = align,
            focusable = true,
            returnFocus = trigger,
            onKeyEvent = { e ->
                // Reached only when no item has focus (the item group handles arrows itself).
                if (e.type != KeyEventType.KeyDown) false else when (e.key) {
                    Key.DirectionDown, Key.MoveHome -> { roving.focus(roving.firstEnabled()); true }
                    Key.DirectionUp, Key.MoveEnd -> { roving.focus(roving.lastEnabled()); true }
                    else -> false
                }
            },
        ) {
            LaunchedEffect(Unit) {
                when (openFocus) {
                    OpenFocus.First -> roving.focus(roving.firstEnabled())
                    OpenFocus.Last -> roving.focus(roving.lastEnabled())
                    OpenFocus.None -> Unit
                }
                openFocus = OpenFocus.None
            }
            MenuList(
                items = items,
                roving = roving,
                focusedIndex = focusedIndexState,
                onActivate = ::activate,
                // Here, not in the overlay's key handler: the popup's focus owner would take Tab first.
                onTab = { backward -> close(if (backward) FocusDirection.Previous else FocusDirection.Next) },
                pointer = pointer,
            )
        }
        LaunchedEffect(isOpen) {
            // After the overlay has returned focus to the trigger: Tab moves on from there.
            val direction = moveOn
            if (!isOpen && direction != null) {
                moveOn = null
                runCatching { trigger.requestFocus() }
                focusManager.moveFocus(direction)
            }
        }
    }
}

/**
 * The open submenus of one menu list, as [MenuBar] keeps them: [path] is empty while none is open; else
 * `path[0]` is the first list's row whose submenu is open and `path[k]` (k ≥ 1) the active row of submenu
 * level k (-1: none, as when the pointer opened it); a submenu of level k's active row is open when the path
 * goes on. Focus stays on the first list's row: the keys of the open submenus go through it.
 */
internal class MenuSubmenus(private val root: List<MenuItem>) {
    val path = mutableStateListOf<Int>()

    /** The rows (no separators) of level [level]: the first list's, or the open submenus' along [path]. */
    fun entriesAt(level: Int): List<MenuItem>? {
        var list = root.entries
        for (k in 0 until level) {
            val sub = list.getOrNull(path.getOrNull(k) ?: return null) as? MenuItem.Submenu ?: return null
            list = sub.items.entries
        }
        return list
    }

    fun isOpen(level: Int, index: Int): Boolean = path.size > level + 1 && path[level] == index

    /** Opens the submenu of row [index] of level [level] (closing deeper ones), on its first row if [first]. */
    fun open(level: Int, index: Int, first: Boolean) {
        val sub = entriesAt(level)?.getOrNull(index) as? MenuItem.Submenu ?: return
        if (!sub.enabled) return
        while (path.size > level) path.removeAt(path.lastIndex)
        path.add(index)
        path.add(if (first) step(sub.items.entries, -1, 1) else -1)
    }

    /** The pointer entered row [index] of level [level] (≥ 1): it becomes active; a submenu opens. */
    fun hover(level: Int, index: Int) {
        if (path.size <= level) return
        if (isOpen(level, index)) return
        while (path.size > level + 1) path.removeAt(path.lastIndex)
        path[level] = index
        val row = entriesAt(level)?.getOrNull(index)
        if (row is MenuItem.Submenu && row.enabled) path.add(-1)
    }

    /** Closes the deepest open level (the first list's row keeps focus when the last one closes). */
    fun back() {
        if (path.isEmpty()) return
        path.removeAt(path.lastIndex)
        if (path.size == 1) path.clear()
    }

    fun closeAll() = path.clear()

    /**
     * Keys while a submenu is open; [choose] runs an action. Every key is taken but Tab. A submenu opens to the right,
     * and to the left in a right-to-left layout ([rtl]): the arrows follow.
     */
    fun onKey(e: KeyEvent, rtl: Boolean, choose: (MenuItem.Action) -> Unit): Boolean {
        val level = path.lastIndex
        val rows = entriesAt(level) ?: run { closeAll(); return true }
        val active = path[level]
        when (e.key) {
            Key.DirectionDown -> path[level] = step(rows, active, 1)
            Key.DirectionUp -> path[level] = step(rows, active, -1)
            Key.MoveHome -> path[level] = step(rows, -1, 1)
            Key.MoveEnd -> path[level] = step(rows, -1, -1)
            submenuKey(rtl) -> if (rows.getOrNull(active) is MenuItem.Submenu) open(level, active, first = true)
            submenuKey(!rtl), Key.Escape -> back()
            Key.Enter, Key.NumPadEnter, Key.Spacebar -> when (val row = rows.getOrNull(active)) {
                is MenuItem.Action -> if (row.enabled) choose(row)
                is MenuItem.Submenu -> open(level, active, first = true)
                else -> Unit
            }
            Key.Tab -> return false
            else -> Unit
        }
        return true
    }

    private companion object {
        /** The next enabled row from [from] in [direction], wrapping (-1: none). */
        fun step(rows: List<MenuItem>, from: Int, direction: Int): Int {
            val n = rows.size
            if (n == 0) return -1
            var i = if (from < 0) (if (direction > 0) -1 else n) else from
            repeat(n) {
                i = ((i + direction) % n + n) % n
                if (rows[i].isEnabled) return i
            }
            return -1
        }
    }
}

/**
 * The list of a [Menu] (`.bt-menu-list`), shared with [ContextMenu]: [items] as 32 px rows and 1 px separators
 * on `surface-raised` with `shadow-overlay`, at least 200 px wide, as one roving-focus group of the enabled
 * rows (↑/↓ wrap, Home/End). [focusedIndex] holds the row that has focus (-1: none, separators not counted);
 * [onActivate] gets an action chosen by click, Enter or Space, here or in a submenu; [onTab] gets Tab (true for
 * Shift+Tab). The focused row carries the selection mark; with [markFocusOnlyWhenVisible] it does so only for
 * keyboard focus (`:focus-visible`) and the hovered row carries it too (`.bt-menu-item:hover`).
 *
 * [MenuItem.Submenu] rows open their list beside them, as [MenuBar]'s do; [pointer] records the pointer in them.
 */
@Composable
internal fun MenuList(
    items: List<MenuItem>,
    roving: RovingFocusState,
    focusedIndex: MutableIntState,
    onActivate: (MenuItem.Action) -> Unit,
    onTab: (backward: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    markFocusOnlyWhenVisible: Boolean = false,
    pointer: MenuPointer? = null,
) {
    val entries = items.entries
    val keyboardFocus = btFocusVisibility.keyboardModality
    val subs = remember(items) { MenuSubmenus(items) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    MenuListFrame(
        modifier
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    e.key == Key.Tab -> { onTab(e.isShiftPressed); true }
                    subs.path.isNotEmpty() -> subs.onKey(e, rtl, onActivate)
                    e.key == submenuKey(rtl) && entries.getOrNull(focusedIndex.intValue) is MenuItem.Submenu -> {
                        subs.open(0, focusedIndex.intValue, first = true)
                        true
                    }
                    else -> false
                }
            },
        inner = Modifier.rovingFocusGroup(roving, entries.size, RovingOrientation.Vertical, wrap = true, isEnabled = { entries[it].isEnabled }),
    ) {
        var index = 0
        items.forEach { item ->
            when (item) {
                MenuItem.Separator -> MenuSeparator()
                is MenuItem.Action -> {
                    val i = index++
                    val source = remember { MutableInteractionSource() }
                    val hovered by source.collectIsHoveredAsState()
                    val focused = focusedIndex.intValue == i
                    ListBoxRow(
                        Modifier
                            .btProbe("bt-menu-item")
                            .rovingFocusItem(roving, i)
                            .onFocusChanged { s -> if (s.isFocused) focusedIndex.intValue = i else if (focusedIndex.intValue == i) focusedIndex.intValue = -1 },
                        active = if (markFocusOnlyWhenVisible) (focused && keyboardFocus) || hovered else focused,
                        enabled = item.enabled,
                        danger = item.danger,
                        onClick = { onActivate(item) },
                        onHover = {
                            if (subs.path.isNotEmpty()) subs.closeAll()
                            if (item.enabled) roving.focus(i)
                        },
                        role = Role.Button,
                        interactionSource = if (markFocusOnlyWhenVisible) source else null,
                        trailing = item.shortcut?.let { s -> { MenuShortcut(s) } },
                    ) {
                        BtText(item.label, Modifier.weight(1f), maxLines = 1)
                    }
                }
                is MenuItem.Submenu -> {
                    val i = index++
                    val source = remember { MutableInteractionSource() }
                    val hovered by source.collectIsHoveredAsState()
                    val focused = focusedIndex.intValue == i
                    val isOpen = subs.isOpen(0, i)
                    Box {
                        ListBoxRow(
                            Modifier
                                .btProbe("bt-menu-item")
                                .rovingFocusItem(roving, i)
                                .onFocusChanged { s -> if (s.isFocused) focusedIndex.intValue = i else if (focusedIndex.intValue == i) focusedIndex.intValue = -1 }
                                .semantics { if (isOpen) collapse { subs.closeAll(); true } else expand { subs.open(0, i, first = true); true } },
                            active = isOpen || if (markFocusOnlyWhenVisible) (focused && keyboardFocus) || hovered else focused,
                            enabled = item.enabled,
                            onClick = { subs.open(0, i, first = true) },
                            onHover = {
                                if (item.enabled) {
                                    roving.focus(i)
                                    if (!subs.isOpen(0, i)) subs.open(0, i, first = false)
                                } else if (subs.path.isNotEmpty()) {
                                    subs.closeAll()
                                }
                            },
                            role = Role.Button,
                            interactionSource = if (markFocusOnlyWhenVisible) source else null,
                            trailing = { SubmenuChevron() },
                        ) {
                            BtText(item.label, Modifier.weight(1f), maxLines = 1)
                        }
                        if (isOpen) SubmenuOverlay(subs, 1, item, onActivate, pointer)
                    }
                }
            }
        }
    }
}

/** The arrow key that opens a submenu: → where they open to the right, ← in a right-to-left layout ([rtl]). */
private fun submenuKey(rtl: Boolean): Key = if (rtl) Key.DirectionLeft else Key.DirectionRight

/** The chevron of a submenu row: [MenuBar]'s right caret in `ink-muted`. */
@Composable
private fun SubmenuChevron() = Caret(color = Bt.colors.inkMuted, angle = CaretDirection.Right.cssAngle)

/**
 * Submenu level [level] ([submenu]'s list) beside its row, as [MenuBar] places and draws its submenus: it takes
 * no focus (the first list's row keeps it and passes the keys on), its active row is `subs.path[level]`.
 */
@Composable
private fun SubmenuOverlay(subs: MenuSubmenus, level: Int, submenu: MenuItem.Submenu, onActivate: (MenuItem.Action) -> Unit, pointer: MenuPointer?) {
    val padding = with(LocalDensity.current) { BtSpace.space1.roundToPx() }
    val parent = LocalParentSubmenu.current
    val provider = remember(padding, parent) { SubmenuPositionProvider(padding, parent) }
    val key = remember { Any() }
    DisposableEffect(pointer) { onDispose { pointer?.inSubmenus?.remove(key) } }
    PositionedOverlay(open = true, positionProvider = provider, onDismissRequest = {}, dismissOnOutsideClick = false) {
        CompositionLocalProvider(LocalParentSubmenu provides provider) { SubmenuList(subs, level, submenu, onActivate, pointer, key) }
    }
}

/** The list of [SubmenuOverlay]. */
@Composable
private fun SubmenuList(subs: MenuSubmenus, level: Int, submenu: MenuItem.Submenu, onActivate: (MenuItem.Action) -> Unit, pointer: MenuPointer?, key: Any) {
    run {
        MenuListFrame(
            Modifier
                .trackPointer { inside -> if (inside) pointer?.inSubmenus?.add(key) else pointer?.inSubmenus?.remove(key) }
                .semantics { contentDescription = submenu.label },
        ) {
            var index = 0
            submenu.items.forEach { item ->
                if (item == MenuItem.Separator) {
                    MenuSeparator()
                } else {
                    val i = index++
                    val sub = item as? MenuItem.Submenu
                    val action = item as? MenuItem.Action
                    val isOpen = sub != null && subs.isOpen(level, i)
                    Box {
                        ListBoxRow(
                            Modifier
                                .btProbe("bt-menu-item")
                                .focusProperties { canFocus = false }
                                .semantics { if (sub != null) { if (isOpen) collapse { subs.back(); true } else expand { subs.open(level, i, first = true); true } } },
                            active = subs.path.getOrNull(level) == i,
                            enabled = item.isEnabled,
                            danger = action?.danger == true,
                            onClick = { if (action != null) onActivate(action) else subs.open(level, i, first = false) },
                            onHover = { subs.hover(level, i) },
                            role = Role.Button,
                            trailing = when {
                                sub != null -> { { SubmenuChevron() } }
                                action?.shortcut != null -> { { MenuShortcut(action.shortcut) } }
                                else -> null
                            },
                        ) {
                            BtText(if (sub != null) sub.label else action!!.label, Modifier.weight(1f), maxLines = 1)
                        }
                        if (isOpen) SubmenuOverlay(subs, level + 1, sub!!, onActivate, pointer)
                    }
                }
            }
        }
    }
}

/**
 * The surface of a menu list (`.bt-menu-list`), shared by [MenuList] and the [MenuBar]'s menus: at least 200 px
 * wide and as wide as its widest row, faded in, on `surface-raised` with `shadow-overlay`, `space-1` above and
 * below the rows. [modifier] goes outside (before the probe), [inner] inside the padding (a roving-focus group).
 */
@Composable
internal fun MenuListFrame(modifier: Modifier, inner: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .btProbe("bt-menu-list")
            .widthIn(min = MenuSpec.ListMinWidth)
            .width(IntrinsicSize.Max)
            .btOverlayEnter()
            .btOverlaySurface()
            .padding(vertical = BtSpace.space1)
            .then(inner),
        content = content,
    )
}

/** A 1px `line` rule between groups of menu rows (`.bt-menu-sep { margin: space-1 0 }`). */
@Composable
internal fun MenuSeparator() {
    Box(
        Modifier
            .padding(vertical = BtSpace.space1) // .bt-menu-sep { margin: space-1 0 }
            .btProbe("bt-menu-sep")
            .fillMaxWidth()
            .height(BtStroke.strokeHairline)
            .background(Bt.colors.line),
    )
}

/**
 * The shortcut of a menu item: the bare key cap (`<kbd class="bt-kbd">` in bundle.js), drawn by [Kbd]. Its
 * box is recorded as `bt-kbd` here because the reference has no `.bt-kbd-seq` wrapper around it.
 */
@Composable
internal fun MenuShortcut(shortcut: String) {
    Box(Modifier.btProbe("bt-kbd")) {
        CompositionLocalProvider(LocalProbeRecorder provides null) { Kbd(shortcut) }
    }
}
