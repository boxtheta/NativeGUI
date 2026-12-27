package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.LocalAwtWindow
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.components.primitives.RovingOrientation
import org.boxtheta.ui.components.primitives.btOverlaySurface
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.forValue
import org.boxtheta.ui.components.primitives.hardBreak
import org.boxtheta.ui.components.primitives.mirroredInRtl
import org.boxtheta.ui.components.primitives.rememberRovingFocusState
import org.boxtheta.ui.components.primitives.rovingFocusGroup
import org.boxtheta.ui.components.primitives.rovingFocusItem
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.btFocusRing
import org.boxtheta.ui.theme.btFocusVisibility
import java.awt.GraphicsEnvironment
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import kotlin.math.roundToInt

// Docking, part 3 of 4: the layout, its splits and stacks, the tab strip, dragging and the drop preview.

/**
 * Panels docked as an IDE docks its tool windows: a tree of splits whose leaves are tabbed groups (stacks), as
 * [state]'s layout model describes, and floating windows each holding a tree of their own. [panels] defines the
 * panels the model names (ids the model has but [panels] does not are left out of the tabs); [empty] fills the
 * layout when nothing is docked. [label] names the layout for assistive technology.
 *
 * **Which panel the user means.** [onTabFocus] is told the id of a panel each time the user turns to it by its tab, also when
 * it is in front already: with a press on the tab (the primary or secondary button, or assistive technology's click), with a
 * press on the empty part of its group's strip (the panel in front), with ← → Home or End in the strip, and when the
 * keyboard brings the focus to the tab from elsewhere. It is called once for each of these, after the panel has come to
 * the front, and for the tabs of floating windows too; a press that starts a drag is one press. It is not called for
 * what the application does ([DockState.activate], [DockState.show]), for a panel that is in front because another was
 * closed or moved away, or for a press or the focus inside a panel's content: put `Modifier.onFocusChanged` around the
 * content to learn of that.
 *
 * **Groups.** Each stack has a tab strip (`control-sm` tall; one tab per panel, the active one in `ink`, weight 600,
 * underlined in `signal`, on `signal-soft` while the group holds keyboard focus), scrolling sideways when the tabs
 * do not fit, then Float (Dock in a floating window) and Close buttons for the active panel. A tab is at most 240 dp
 * wide: a longer title ends in an ellipsis and is whole in the tab's tooltip (after the pointer has rested on the tab,
 * or on keyboard focus; Esc hides it) and in what assistive technology is told. [DockPanel.tooltip] and
 * [DockPanel.accessibleName] say something else in these two. Between a split's
 * children is [SplitPane]'s divider, with its look, cursor, keys and semantics; children are at least `space-16`
 * wide or tall; a double-click shares the two neighbours' room equally.
 *
 * **Pointer.** A press on a tab activates it; a drag past the touch slop moves the panel (dragging the empty part of
 * the strip moves the whole group): a chip with its title follows the pointer and a `signal` rectangle previews
 * where it lands. Over a tab strip: insert at that place (a mark shows it); over a group's centre: add as a tab;
 * over its outer quarter on a side: split the group on that side; within `space-2` of the root's edge: dock along
 * that whole edge; on a divider line: as over the nearest group; on an empty root: anywhere. Over a window of the
 * layout but on none of these, or over the panel's own group's centre, a drop does nothing; outside every window it
 * opens a floating window with its first tab under the pointer (moves the window, for the only panel or group of
 * one; not for a panel that is not floatable). Esc cancels, wherever the focus is. A secondary click opens the panel
 * menu; a middle click closes a closable panel. Every control applies [DockPanel]'s rules through [DockState].
 *
 * **Keys.** Each strip is one Tab stop (the active tab): ← → (following the layout direction), Home and End move and
 * activate; Delete closes; Shift+F10 or the Menu key opens the panel menu: Close, Float or Dock, Move to Left / Right
 * / Top / Bottom (along the main root's edge), Move to Next / Previous Group.
 *
 * **Floating windows** are real windows owned by the window this layout is in (so they stay above it), in the
 * caller's theme, titled with their first group's active panel; the model holds each one's dock area (the window
 * is that plus its frame), and moving or resizing one updates the model. [floatingIcons] are their icon in several
 * sizes, as [BtWindow]'s `icons`, shown in the title bar on Windows and Linux. One that would open off every screen is
 * brought onto the screen of the window this layout is in. Closing
 * one hides its closable panels and docks the others. Without an AWT window (a headless scene) floating windows
 * are not shown, though the model keeps them. A panel's content keeps its state as it moves within a window
 * (`movableContentOf`); moving into another window recreates it there, restoring only what it keeps with
 * `rememberSaveable` (Compose gives each window a composition of its own).
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
public fun DockLayout(
    state: DockState,
    panels: List<DockPanel>,
    modifier: Modifier = Modifier,
    label: String = DockSpec.DEFAULT_LABEL,
    onTabFocus: ((panel: String) -> Unit)? = null,
    floatingIcons: List<Painter> = emptyList(),
    empty: @Composable () -> Unit = { DockEmpty() },
) {
    val byId = remember(panels) { panels.associateBy { it.id } }
    val panelsState = rememberUpdatedState(byId)
    SideEffect {
        state.panels = byId
        state.onTabFocus = onTabFocus
    }
    val slots = remember(state) { DockSlots(state, panelsState) }
    val host = remember(state) { DockHost(null, slots) }
    val awtWindow = LocalAwtWindow.current
    LaunchedEffect(state, byId) {
        // Panels no longer in the list: their movable content and saved state go (after their content left).
        for (h in state.hosts) h.slots.retain(byId.keys)
        state.saved.keys.retainAll(byId.keys)
    }
    if (state.drag != null && awtWindow != null && !GraphicsEnvironment.isHeadless()) {
        // Esc ends a drag wherever the keyboard focus is, in any window of the application.
        DisposableEffect(state) {
            val escape = KeyEventDispatcher { e ->
                if (e.id == java.awt.event.KeyEvent.KEY_PRESSED && e.keyCode == java.awt.event.KeyEvent.VK_ESCAPE && state.drag != null) {
                    state.cancelDrag()
                    true
                } else {
                    false
                }
            }
            val manager = KeyboardFocusManager.getCurrentKeyboardFocusManager()
            manager.addKeyEventDispatcher(escape)
            onDispose { manager.removeKeyEventDispatcher(escape) }
        }
    }
    host.window = awtWindow
    host.density = LocalDensity.current.density
    host.rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    DisposableEffect(state, host) {
        state.hosts += host
        onDispose { state.hosts -= host }
    }
    val layout = state.layout
    Box(
        modifier
            .btProbe("bt-dock")
            .background(Bt.colors.surface)
            .onGloballyPositioned { host.frame = it }
            .dockKeys(state)
            .semantics { contentDescription = label },
    ) {
        val root = layout.root
        Box(Modifier.fillMaxSize().onGloballyPositioned { host.root = it }) {
            if (root != null) DockNodeView(state, slots, host, root) else empty()
        }
        DockDragLayer(state, slots, host)
    }
    if (awtWindow != null && !GraphicsEnvironment.isHeadless()) {
        for (f in layout.floating) key(f.id) { DockFloatingWindow(state, f.id, panelsState, awtWindow, floatingIcons) }
    }
}

/** The default empty layout: a muted line in the middle. */
@Composable
private fun DockEmpty() {
    Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
        BtText(DockSpec.EMPTY, style = Bt.type.bodySm, color = Bt.colors.inkMuted)
    }
}

/** Esc ends a drag (the focus is in the group the drag started from: a press on a tab or a strip focuses a tab). */
internal fun Modifier.dockKeys(state: DockState): Modifier = onPreviewKeyEvent { e ->
    if (state.drag != null && e.type == KeyEventType.KeyDown && e.key == Key.Escape) {
        state.cancelDrag()
        true
    } else {
        false
    }
}

/**
 * The panels' content for one window's composition: one movable content per panel, so a panel keeps its state as
 * it moves between groups of this window.
 */
internal class DockSlots(val state: DockState, val panels: State<Map<String, DockPanel>>) {
    private val map = HashMap<String, @Composable () -> Unit>()

    fun content(id: String): @Composable () -> Unit = map.getOrPut(id) { movableContentOf { DockPanelBody(state, this, id) } }

    fun ids(): Set<String> = map.keys

    /** Forgets the content of panels not in [keep]. */
    fun retain(keep: Set<String>) {
        map.keys.retainAll(keep)
    }
}

/**
 * A panel's content in [slots]'s window. Across windows (separate compositions with separate recomposers) content
 * cannot move: the window it leaves saves its `rememberSaveable` values when the content is disposed, and the window
 * it enters waits until that happened ([DockState.owners]) and restores them.
 */
@Composable
private fun DockPanelBody(state: DockState, slots: DockSlots, id: String) {
    val owner = state.owners[id]
    if (owner != null && owner !== slots) return
    DisposableEffect(slots) {
        state.owners[id] = slots
        // Forgotten after the save below (effects are forgotten in the reverse order of their remembering).
        onDispose { if (state.owners[id] === slots) state.owners.remove(id) }
    }
    // Restores what the panel saved when its content left a window (or was closed). Not forwarded to an outer
    // registry: the dock's panels keep their state for the dock's moves, not across the application's own saves.
    val registry = remember { SaveableStateRegistry(state.saved[id]) { true } }
    CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
        slots.panels.value[id]?.content?.invoke()
    }
    // After the content: forgotten before the content's own saveable entries unregister.
    DisposableEffect(registry) {
        state.saved.remove(id) // consumed once the content is in place (a composition that is abandoned leaves it)
        onDispose { state.saved[id] = registry.performSave() }
    }
}

@Composable
internal fun DockNodeView(state: DockState, slots: DockSlots, host: DockHost, node: DockNode) {
    when (node) {
        is DockSplit -> DockSplitView(state, slots, host, node)
        is DockStack -> DockStackView(state, slots, host, node)
    }
}

/** The last measured sizes of a split's children (px), for its dividers. */
private class DockSplitSizes {
    var sizes by mutableStateOf(IntArray(0))
}

/** Children sizes along a split: [weights] of [avail] px, each at least [min] px when there is room for that. */
internal fun dockDistribute(weights: List<Float>, avail: Int, min: Int): IntArray {
    val n = weights.size
    if (n == 0) return IntArray(0)
    val total = weights.sum().takeIf { it > 0f } ?: n.toFloat()
    val raw = FloatArray(n) { weights[it] / total * avail }
    if (avail >= n * min) {
        // Children below the minimum get it; the others share what is left by weight. Fixing one can push another
        // below, so repeat until a pass fixes none (at most n passes: each fixes at least one more).
        val fixed = BooleanArray(n)
        var changed = true
        while (changed) {
            changed = false
            val free = avail - min * fixed.count { it }
            val w = (0 until n).filter { !fixed[it] }.sumOf { weights[it].toDouble() }.toFloat().takeIf { it > 0f } ?: 1f
            for (i in 0 until n) if (!fixed[i]) {
                raw[i] = weights[i] / w * free
                if (raw[i] < min) { fixed[i] = true; changed = true }
            }
            for (i in 0 until n) if (fixed[i]) raw[i] = min.toFloat()
        }
    }
    val out = IntArray(n) { raw[it].toInt() }
    out[n - 1] += avail - out.sum()
    return out
}

@Composable
private fun DockSplitView(state: DockState, slots: DockSlots, host: DockHost, split: DockSplit) {
    val vertical = split.orientation == SplitPaneOrientation.Vertical
    val holder = remember(split.id) { DockSplitSizes() }
    val density = LocalDensity.current
    val n = split.children.size
    val min = DockSpec.MinPane
    Layout(
        content = {
            for (child in split.children) key(child.id) {
                Box(Modifier.clipToBounds()) { DockNodeView(state, slots, host, child) }
            }
            for (i in 0 until n - 1) key("divider", split.children[i].id) {
                val sizes = holder.sizes
                val a = sizes.getOrNull(i) ?: 0
                val b = sizes.getOrNull(i + 1) ?: 0
                val current = with(density) { a.toDp() }
                val max = with(density) { (a + b).toDp() } - min
                fun apply(firstPx: Int) {
                    val s = holder.sizes.copyOf()
                    if (s.size != n) return
                    val pair = s[i] + s[i + 1]
                    val first = firstPx.coerceIn(minOf(with(density) { min.roundToPx() }, pair / 2), maxOf(pair - with(density) { min.roundToPx() }, pair / 2))
                    if (first == s[i]) return
                    s[i] = first
                    s[i + 1] = pair - first
                    val sum = s.sum().toFloat().takeIf { it > 0f } ?: return
                    state.setWeights(split.id, s.map { it / sum })
                }
                SplitHandle(
                    vertical = vertical,
                    current = current,
                    min = min,
                    max = max,
                    label = SplitPaneSpec.DEFAULT_LABEL,
                    source = remember { MutableInteractionSource() },
                    onChange = { dp -> apply(with(density) { dp.roundToPx() }) },
                    onDoubleClick = { val s = holder.sizes; if (s.size == n) apply((s[i] + s[i + 1]) / 2) },
                )
            }
        },
    ) { measurables, constraints ->
        val line = BtStroke.strokeHairline.roundToPx()
        val outset = SplitPaneSpec.GrabOutset.roundToPx()
        val along = if (vertical) constraints.maxHeight else constraints.maxWidth
        val across = if (vertical) constraints.maxWidth else constraints.maxHeight
        val avail = (along - (n - 1) * line).coerceAtLeast(0)
        val sizes = dockDistribute(split.weights, avail, min.roundToPx())
        if (!sizes.contentEquals(holder.sizes)) holder.sizes = sizes
        fun cons(a: Int) = if (vertical) Constraints.fixed(across, a) else Constraints.fixed(a, across)
        val children = (0 until n).map { measurables[it].measure(cons(sizes[it])) }
        val handles = (0 until n - 1).map { measurables[n + it].measure(cons(line + 2 * outset)) }
        layout(if (vertical) across else along, if (vertical) along else across) {
            var pos = 0
            children.forEachIndexed { i, p ->
                if (vertical) p.placeRelative(0, pos) else p.placeRelative(pos, 0)
                pos += sizes[i]
                if (i < n - 1) {
                    if (vertical) handles[i].placeRelative(0, pos - outset, zIndex = 1f) else handles[i].placeRelative(pos - outset, 0, zIndex = 1f)
                    pos += line
                }
            }
        }
    }
}

@Composable
private fun DockStackView(state: DockState, slots: DockSlots, host: DockHost, stack: DockStack) {
    val c = Bt.colors
    val defs = slots.panels.value
    val known = stack.panels.filter { it in defs }
    val active = inFront(stack, defs)
    val geometry = remember(stack.id) { DockStackGeometry() }
    geometry.order = known
    geometry.panels = stack.panels
    DisposableEffect(host, stack.id) {
        host.stacks[stack.id] = geometry
        onDispose { if (host.stacks[stack.id] === geometry) host.stacks.remove(stack.id) }
    }
    var hasFocus by remember { mutableStateOf(false) }
    val focused = hasFocus && LocalWindowInfo.current.isWindowFocused
    var menu by remember { mutableStateOf<Pair<String, DpOffset>?>(null) }
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val inFloating = host.floatingId != null

    fun openMenu(panel: String, windowPx: Offset) {
        menu = panel to with(density) { DpOffset(windowPx.x.toDp(), windowPx.y.toDp()) }
    }

    Column(Modifier.fillMaxSize().btProbe("bt-dock-stack").onFocusChanged { hasFocus = it.hasFocus }) {
        DockTabStrip(state, host, stack, known, active, focused, menuOpen = menu != null, geometry, defs, ::openMenu)
        Layout(
            content = {
                for (id in known) key(id) { Box { slots.content(id)() } }
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clipToBounds()
                .background(c.surface)
                .onGloballyPositioned { geometry.body = it }
                .semantics { if (active != null) tabPanelOf = active },
        ) { measurables, constraints ->
            val i = known.indexOf(active)
            val p = measurables.getOrNull(i)?.measure(Constraints.fixed(constraints.maxWidth, constraints.maxHeight))
            layout(constraints.maxWidth, constraints.maxHeight) { p?.place(0, 0) }
        }
    }

    val open = menu
    val target = open?.first?.let { defs[it] }
    val items = if (target == null) emptyList() else dockMenuItems(state, target, inFloating, rtl)
    ContextMenu(items, if (target == null) null else open.second, onClose = { menu = null }, label = DockSpec.MENU_LABEL)
}

/** The panel of [stack] whose tab is in front: the active one, or the first with a tab if that has none. */
private fun inFront(stack: DockStack, defs: Map<String, DockPanel>): String? =
    stack.active?.takeIf { it in defs } ?: stack.panels.firstOrNull { it in defs }

/** The panel menu's entries for [panel] (see [DockLayout]); an entry the panel's rules refuse is disabled. */
private fun dockMenuItems(state: DockState, panel: DockPanel, floating: Boolean, rtl: Boolean): List<MenuItem> {
    val id = panel.id
    fun edge(side: DockSide) = DockTarget.Edge(side)
    fun move(label: String, key: String, side: DockSide) =
        MenuItem.Action(key, label, enabled = state.allows(id, edge(side)), onSelect = { state.move(id, edge(side)) })
    return listOf(
        MenuItem.Action("close", DockSpec.CLOSE, enabled = panel.closable, onSelect = { state.close(id) }),
        if (floating) {
            MenuItem.Action("dock", DockSpec.DOCK, onSelect = { state.dock(id) })
        } else {
            MenuItem.Action("float", DockSpec.FLOAT, enabled = state.allows(id, DockTarget.Floating(DpOffset.Zero, DockSpec.FloatSize)), onSelect = { state.float(id) })
        },
        MenuItem.Separator,
        move(DockSpec.MOVE_LEFT, "left", if (rtl) DockSide.End else DockSide.Start),
        move(DockSpec.MOVE_RIGHT, "right", if (rtl) DockSide.Start else DockSide.End),
        move(DockSpec.MOVE_TOP, "top", DockSide.Top),
        move(DockSpec.MOVE_BOTTOM, "bottom", DockSide.Bottom),
        MenuItem.Separator,
        MenuItem.Action("next", DockSpec.MOVE_NEXT, enabled = state.nextGroup(id, true) != null, onSelect = { state.moveToNextGroup(id, true) }),
        MenuItem.Action("previous", DockSpec.MOVE_PREVIOUS, enabled = state.nextGroup(id, false) != null, onSelect = { state.moveToNextGroup(id, false) }),
    )
}

@Composable
private fun DockTabStrip(
    state: DockState,
    host: DockHost,
    stack: DockStack,
    known: List<String>,
    active: String?,
    focused: Boolean,
    menuOpen: Boolean,
    geometry: DockStackGeometry,
    defs: Map<String, DockPanel>,
    openMenu: (String, Offset) -> Unit,
) {
    val c = Bt.colors
    val activeIndex = known.indexOf(active)
    val roving = rememberRovingFocusState(activeIndex.coerceAtLeast(0))
    LaunchedEffect(activeIndex) { if (activeIndex >= 0) roving.activeIndex = activeIndex }
    val scroll = rememberScrollState()
    val edges = remember { mutableStateMapOf<String, Pair<Int, Int>>() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    LaunchedEffect(scroll, active, rtl) {
        // Scroll the active tab into view (only the strip's own scroll, as Tabs does).
        snapshotFlow { edges[active] to scroll.viewportSize }.collect { (edge, viewport) ->
            if (edge == null || viewport <= 0) return@collect
            // The scroll counts from the start of the content, which is its right edge in a right-to-left layout.
            val content = viewport + scroll.maxValue
            val (start, end) = if (rtl) content - edge.second to content - edge.first else edge
            when {
                end - start > viewport || start < scroll.value -> scroll.scrollTo(start)
                end > scroll.value + viewport -> scroll.scrollTo(end - viewport)
            }
        }
    }
    val activePanel = active?.let { defs[it] }
    val inFloating = host.floatingId != null
    val wholeStack = known.isNotEmpty() && known.all { defs[it]?.movable == true }
    val stackFloatable = known.all { defs[it]?.floatable == true }
    val stripCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val focusVisibility = btFocusVisibility
    // True while a press moves the focus to a tab: the press is told of, not the focus it brings.
    val pressing = remember { booleanArrayOf(false) }
    fun focusByPress(i: Int) {
        pressing[0] = true
        try {
            roving.focus(i)
        } finally {
            pressing[0] = false
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(DockSpec.StripHeight)
            .btProbe("bt-dock-tabstrip")
            .background(c.surface)
            .bottomRule(c.line)
            .onGloballyPositioned { geometry.strip = it },
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .onGloballyPositioned { stripCoords[0] = it }
                .dockPointer(
                    state, host, stripCoords,
                    // The active tab takes the focus, so the group's keys (Esc during the drag) reach the dock.
                    onPrimaryPress = {
                        if (activeIndex >= 0) {
                            focusByPress(activeIndex)
                            state.onTabFocus?.invoke(known[activeIndex])
                        }
                    },
                    onSecondary = null,
                    onMiddle = null,
                    dragOf = {
                        if (!wholeStack) null
                        else DockDrag(known, stack.id, activePanel?.title ?: "", stackFloatable, floatSizeOf(geometry, host))
                    },
                ),
        ) {
            Row(
                Modifier
                    .fillMaxHeight()
                    .horizontalScroll(scroll)
                    .selectableGroup()
                    .semantics { if (activePanel != null) contentDescription = DockSpec.tabsLabel(activePanel.spokenName) }
                    .rovingFocusGroup(
                        roving, known.size, RovingOrientation.Horizontal, wrap = true,
                        selectOnMove = true,
                        onSelect = { i ->
                            known.getOrNull(i)?.let {
                                state.activate(it)
                                state.onTabFocus?.invoke(it)
                            }
                        },
                    ),
            ) {
                known.forEachIndexed { i, id ->
                    val panel = defs.getValue(id)
                    key(id) {
                        var cut by remember { mutableStateOf(false) }
                        // The panel's own tooltip, or a cut title, whole: not while the panel menu is open or a tab is
                        // dragged, which it would lie over.
                        val tip = panel.tooltip?.takeIf { it.isNotBlank() }
                        TooltipHost(
                            tip ?: panel.title,
                            Modifier.onPlaced { edges[id] = it.positionInParent().x.toInt().let { x -> x to x + it.size.width } },
                            TooltipSide.Bottom,
                            forcedOpen = if ((tip != null || cut) && !menuOpen && state.drag == null) null else false,
                            delayMillis = IconButtonSpec.TIP_DELAY_MILLIS.toLong(),
                            showOnFocus = true,
                            probe = false,
                            keyboardFocusOnly = true,
                        ) {
                            DockTab(
                                state, host, panel,
                                selected = id == active,
                                stackFocused = focused,
                                modifier = Modifier.rovingFocusItem(roving, i).onFocusChanged {
                                    // The keyboard's way in, to the tab in front. Along the strip it goes to one that is not in front
                                    // yet: that is told of once it is (onSelect above).
                                    val here = state.layout.stackOf(id)?.let { s -> inFront(s, defs) } == id
                                    if (it.isFocused && here && !pressing[0] && focusVisibility.keyboardModality) state.onTabFocus?.invoke(id)
                                },
                                geometry = geometry,
                                onPress = {
                                    focusByPress(i)
                                    state.activate(id)
                                    state.onTabFocus?.invoke(id)
                                },
                                openMenu = { openMenu(id, it) },
                                dragOf = { DockDrag(listOf(id), null, panel.title, panel.floatable, floatSizeOf(geometry, host)) },
                                onCut = { cut = it },
                            )
                        }
                    }
                }
            }
        }
        if (activePanel != null) {
            if (inFloating) {
                IconButton(DockSpec.dockLabel(activePanel.spokenName), { state.dock(activePanel.id) }, size = ButtonSize.Sm) { BtText(DockSpec.DOCK_GLYPH, Modifier.mirroredInRtl()) }
            } else if (activePanel.floatable && activePanel.movable) {
                IconButton(DockSpec.floatLabel(activePanel.spokenName), { state.float(activePanel.id) }, size = ButtonSize.Sm) { BtText(BtGlyphs.ARROW_UP_RIGHT, Modifier.mirroredInRtl()) }
            }
            if (activePanel.closable) {
                IconButton(DockSpec.closeLabel(activePanel.spokenName), { state.close(activePanel.id) }, size = ButtonSize.Sm) { BtText(BtGlyphs.TIMES) }
            }
        }
    }
}

/** The size a window floated from this stack gets: its body's size now, at least [DockSpec.FloatMin]. */
private fun floatSizeOf(geometry: DockStackGeometry, host: DockHost): DpSize {
    val body = geometry.body?.takeIf { it.isAttached } ?: return DockSpec.FloatSize
    val strip = geometry.strip?.takeIf { it.isAttached }?.size?.height ?: 0
    return DpSize(
        (body.size.width / host.density).coerceAtLeast(DockSpec.FloatMin.width.value).dp,
        ((body.size.height + strip) / host.density).coerceAtLeast(DockSpec.FloatMin.height.value).dp,
    )
}

/**
 * One tab: the panel's title, a Tab named after it or by its accessible name; see [DockLayout] for its pointer and keys. A title wider than the
 * tab may be ends in an ellipsis; [onCut] says whether it does.
 */
@Composable
private fun DockTab(
    state: DockState,
    host: DockHost,
    panel: DockPanel,
    selected: Boolean,
    stackFocused: Boolean,
    modifier: Modifier,
    geometry: DockStackGeometry,
    onPress: () -> Unit,
    openMenu: (Offset) -> Unit,
    dragOf: () -> DockDrag,
    onCut: (Boolean) -> Unit,
) {
    val c = Bt.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val focused by source.collectIsFocusedAsState()
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(geometry, panel.id) {
        onDispose { geometry.tabs.remove(panel.id) }
    }
    val base = Bt.type.code.merge(TextStyle(fontSize = DockSpec.TabFontSize)).copy(lineHeight = TextUnit.Unspecified)
    val style = if (selected) base.merge(TextStyle(fontWeight = FontWeight(600))) else base
    val signal = c.signal
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    fun menuAtCorner() {
        val k = coords[0]?.takeIf { it.isAttached } ?: return
        val b = k.boundsInWindow()
        openMenu(Offset(if (rtl) b.right else b.left, b.bottom))
    }
    Row(
        modifier
            .fillMaxHeight()
            .widthIn(max = DockSpec.TabMaxWidth)
            .btProbe("bt-dock-tab")
            .onGloballyPositioned { coords[0] = it; geometry.tabs[panel.id] = it }
            .then(if (selected && stackFocused) Modifier.background(c.signalSoft) else Modifier)
            .drawWithContent {
                drawContent()
                // As Tabs: the stroke-bracket underline less the hairline the strip's rule takes.
                if (selected) {
                    val h = (BtStroke.strokeBracket - BtStroke.strokeHairline).toPx()
                    drawRect(signal, Offset(0f, size.height - h - BtStroke.strokeHairline.toPx()), Size(size.width, h))
                }
            }
            .btFocusRing(focused, BtRadius.radius0, inset = true)
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when {
                    e.key == Key.Delete && panel.closable -> { state.close(panel.id); true }
                    e.key == Key.Menu || (e.key == Key.F10 && e.isShiftPressed) -> { menuAtCorner(); true }
                    else -> false
                }
            }
            .semantics {
                role = Role.Tab
                this.selected = selected
                contentDescription = panel.spokenName
                onClick { onPress(); true }
            }
            .focusable(interactionSource = source)
            .hoverable(source)
            .dockPointer(
                state, host, coords,
                onPrimaryPress = onPress,
                onSecondary = { onPress(); openMenu(it) },
                onMiddle = if (panel.closable) ({ state.close(panel.id) }) else null,
                dragOf = { if (panel.movable) dragOf() else null },
            )
            .padding(horizontal = BtSpace.space3),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        BasicText(
            // On one line: a line break is a space, or the tab would show the first line as if it were all of the title.
            remember(panel.title) { panel.title.replace(hardBreak, " ") },
            Modifier.clearAndSetSemantics { },
            style = style.merge(TextStyle(color = if (selected || hovered) c.ink else c.inkMuted)).forValue(panel.title),
            onTextLayout = { onCut(it.didOverflowWidth || it.multiParagraph.didExceedMaxLines) },
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The pointer on a tab or a strip: a primary press calls [onPrimaryPress], then a move past the touch slop starts
 * the drag [dragOf] gives (none when it gives null) and the release drops it; a secondary press calls [onSecondary]
 * with its window position; a middle click calls [onMiddle]. Positions go to the [DockState] in screen
 * coordinates, so a drag goes on outside the window it started in.
 */
@Composable
private fun Modifier.dockPointer(
    state: DockState,
    host: DockHost,
    coords: Array<LayoutCoordinates?>,
    onPrimaryPress: () -> Unit,
    onSecondary: ((Offset) -> Unit)?,
    onMiddle: (() -> Unit)?,
    dragOf: () -> DockDrag?,
): Modifier {
    val press by rememberUpdatedState(onPrimaryPress)
    val secondary by rememberUpdatedState(onSecondary)
    val middle by rememberUpdatedState(onMiddle)
    val drag by rememberUpdatedState(dragOf)
    return pointerInput(state, host) {
        fun toWindow(p: Offset): Offset {
            val k = coords[0]
            return if (k != null && k.isAttached) k.localToWindow(p) else p
        }
        awaitEachGesture {
            // Raw press events: a secondary or middle press is not a "down" to awaitFirstDown on desktop.
            var e = awaitPointerEvent()
            while (e.type != PointerEventType.Press) e = awaitPointerEvent()
            val down = e.changes.firstOrNull() ?: return@awaitEachGesture
            if (down.isConsumed) return@awaitEachGesture
            val buttons = e.buttons
            if (buttons.isSecondaryPressed) {
                val s = secondary ?: return@awaitEachGesture
                down.consume()
                s(toWindow(down.position))
                return@awaitEachGesture
            }
            if (buttons.isTertiaryPressed) {
                val m = middle ?: return@awaitEachGesture
                down.consume()
                if (waitForUpOrCancellation() != null) m()
                return@awaitEachGesture
            }
            // A touch has no buttons: it counts as the primary one.
            if (!buttons.isPrimaryPressed && down.type == PointerType.Mouse) return@awaitEachGesture
            down.consume()
            press()
            var session: DockDrag? = null
            try {
                while (true) {
                    val ev = awaitPointerEvent()
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) {
                        ch.consume()
                        if (session != null && state.drag === session) state.drop()
                        break
                    }
                    if (session == null && (ch.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                        val d = drag() ?: continue
                        session = d
                        state.beginDrag(d)
                    }
                    if (session != null) {
                        ch.consume()
                        if (state.drag === session) state.dragTo(host.toScreen(toWindow(ch.position)))
                    }
                }
            } finally {
                if (session != null && state.drag === session) state.cancelDrag()
            }
        }
    }
}

/** The drop preview and insertion mark of a hover in this window ([slots]), and the chip that follows the pointer. */
@Composable
internal fun DockDragLayer(state: DockState, slots: DockSlots, host: DockHost) {
    val d = state.drag ?: return
    val c = Bt.colors
    val hover = d.hover
    val pointer = d.pointer
    var layer by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val fill = c.signal.copy(alpha = DockSpec.PREVIEW_ALPHA)
    val outline = c.signal
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { layer = it }
            .drawBehind {
                val k = layer?.takeIf { it.isAttached } ?: return@drawBehind
                if (hover == null || hover.slots !== slots) return@drawBehind
                val tl = k.windowToLocal(hover.preview.topLeft)
                val size = hover.preview.size
                drawRect(fill, tl, size)
                val w = BtStroke.strokeHairline.toPx()
                drawRect(outline, tl + Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w))
                hover.mark?.let { m -> drawRect(outline, k.windowToLocal(m.topLeft), m.size) }
            },
    ) {
        val k = layer
        if (pointer != null && k != null && k.isAttached) {
            val local = k.windowToLocal(host.toWindow(pointer))
            val off = with(LocalDensity.current) { DockSpec.GhostOffset.roundToPx() }
            if (local.x >= 0f && local.y >= 0f && local.x < k.size.width && local.y < k.size.height) {
                Box(
                    Modifier
                        .align(AbsoluteAlignment.TopLeft)
                        .absoluteOffset { IntOffset(local.x.roundToInt() + off, local.y.roundToInt() + off) } // at the pointer, in any layout
                        .btProbe("bt-dock-ghost")
                        .btOverlaySurface(BtRadius.radiusSm)
                        .padding(horizontal = BtSpace.space2, vertical = BtSpace.space1),
                ) {
                    BtText(d.title, style = Bt.type.code.merge(TextStyle(fontSize = DockSpec.TabFontSize)), color = c.ink, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
