package org.boxtheta.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.theme.BtSpace
import kotlin.math.max
import kotlin.math.min

// Docking, part 2 of 4: the state a DockLayout shows, the panels, and dragging (hit-testing in screen coordinates).

/**
 * One panel a [DockLayout] can show: [id] (as the layout model names it), its [title] (the tab and the floating
 * window title; a tab shows about 30 letters of it, and the whole in a tooltip) and its [content].
 *
 * [tooltip] is what the tab's tooltip says instead of the title, such as the whole path of a file; it shows whether or not
 * the title is cut. Null or blank: the title, and only when it is cut. [accessibleName] is what assistive technology is told
 * instead of the title, such as "main.c, changed" for "● main.c": as the tab's name, and in the names of its group and of
 * the Float, Dock and Close buttons ("Close main.c, changed"), which show theirs as a tooltip. Null: the title. All else
 * that names the panel is drawn and says its title: the chip of a drag and the title of a floating window.
 *
 * [closable] false: no Close (button, menu, Delete, middle click), and [DockState.close] refuses it; closing the
 * floating window it is in docks it instead. [floatable] false: no Float, no drop into a floating window, and
 * [DockState.float] and [DockState.move] refuse any place in a floating window. [movable] false: no drag and no
 * Move entries, and [DockState.move] refuses it (it can still be closed, shown and docked). These rules hold while a
 * [DockLayout] shows the state, which gives the state its panels; [DockLayoutModel]'s operations, and a model
 * assigned to [DockState.layout], do not know them.
 *
 * [content] in a floating window may be composed once more after the application has closed what it shows, also when
 * the panel was taken out of the list and out of the layout in the same step: a window that loses its last panel keeps
 * it until it closes itself. So it must not fail on data that is closed.
 */
@Immutable
public class DockPanel(
    public val id: String,
    public val title: String,
    public val closable: Boolean = true,
    public val floatable: Boolean = true,
    public val movable: Boolean = true,
    public val tooltip: String? = null,
    public val accessibleName: String? = null,
    public val content: @Composable () -> Unit,
) {
    /** A panel with no tooltip or accessible name of its own, for a call that gives [content] as the sixth argument (as in 0.2.0). */
    public constructor(id: String, title: String, closable: Boolean, floatable: Boolean, movable: Boolean, content: @Composable () -> Unit) :
        this(id, title, closable, floatable, movable, null, null, content)

    /** What assistive technology is told for [title]. */
    internal val spokenName: String get() = accessibleName ?: title
}

/** Dock values without a token, and its words for assistive technology. */
internal object DockSpec {
    /** The tab strip: `control-sm`, denser than Tabs' 40 px, as an IDE's tool window headers are. */
    val StripHeight = org.boxtheta.ui.theme.BtSize.controlSm

    /** Tab labels: 12 px mono, one step below Tabs' 13 px for the denser strip. */
    val TabFontSize = 12.sp

    /**
     * The greatest width of a tab: 30 letters of its title, `space-3` either side. The design system gives tabs none
     * ("Tab labels are mono and short"); this is the width at which it wraps the one other short label in 12 px mono,
     * the Tooltip's (`.bt-tip { max-width: 240px }`).
     */
    val TabMaxWidth = 240.dp

    /** The least width or height a split gives a child: `space-16`, room for the tab strip and a little content. */
    val MinPane = BtSpace.space16

    /** How far into a dock root its outer-edge drop bands reach: `space-2`, thin enough to leave the tab strips their drops. */
    val EdgeBand = BtSpace.space2

    /** The share of a stack's body each side band takes, as a fraction of its width or height. */
    const val SIDE_SHARE = 0.25f

    /** The drop preview's fill: `signal` at this alpha (the design system has no translucent signal token). */
    const val PREVIEW_ALPHA = 0.16f

    /** A new floating window's dock area when the panel's group size is unknown. */
    val FloatSize = DockModelSpec.FloatSize

    /** The smallest floating window dock area a float opens. */
    val FloatMin = DpSize(160.dp, 96.dp)

    /**
     * Where the pointer is in a window floated by a drag, from its dock area's top-left corner: over its first tab
     * (`space-4` in, inside the tab's padding whatever its title; `space-3` down, mid-strip), so the window comes up
     * as if that tab had been picked up.
     */
    val FloatGrab = DpOffset(BtSpace.space4, BtSpace.space3)

    /**
     * How long after the model moves a floating window a different report from the window counts as stale (bounds
     * from before the move, which the system can confirm late) rather than a move by the user. Not a token: timing.
     */
    const val SYNC_GRACE_MS = 500L

    /** How far from the panel's place a window floated with the button opens. */
    val FloatOffset = BtSpace.space6

    /** The ghost chip's distance from the pointer. */
    val GhostOffset = BtSpace.space3

    /** The dock glyph (JetBrains Mono's south-west arrow; the design system has none). Float is [BtGlyphs.ARROW_UP_RIGHT]. */
    const val DOCK_GLYPH = "↙"

    val DEFAULT_LABEL: String get() = Texts.dock.defaultLabel
    val EMPTY: String get() = Texts.dock.empty
    val CLOSE: String get() = Texts.dock.close
    val FLOAT: String get() = Texts.dock.float
    val DOCK: String get() = Texts.dock.dock
    val MOVE_LEFT: String get() = Texts.dock.moveLeft
    val MOVE_RIGHT: String get() = Texts.dock.moveRight
    val MOVE_TOP: String get() = Texts.dock.moveTop
    val MOVE_BOTTOM: String get() = Texts.dock.moveBottom
    val MOVE_NEXT: String get() = Texts.dock.moveNext
    val MOVE_PREVIOUS: String get() = Texts.dock.movePrevious
    val MENU_LABEL: String get() = Texts.dock.menuLabel
    fun closeLabel(name: String) = Texts.dock.closePanel(title = name)
    fun floatLabel(name: String) = Texts.dock.floatPanel(title = name)
    fun dockLabel(name: String) = Texts.dock.dockPanel(title = name)
    fun tabsLabel(name: String) = Texts.dock.tabGroup(title = name)
}

/**
 * The arrangement a [DockLayout] shows ([layout], snapshot state: read it to observe changes, set it to restore
 * one) and the operations the layout's own controls use, which apply [DockPanel]'s `closable`, `floatable` and
 * `movable` (an operation they do not allow does nothing). Floating windows' bounds are written back into [layout]
 * when the user moves or resizes them. Setting [layout] ends a drag in progress; so does an operation that takes the
 * dragged panel out of the layout.
 */
@Stable
public class DockState(initial: DockLayoutModel) {
    private var current: DockLayoutModel by mutableStateOf(initial)

    /** The current arrangement. */
    public var layout: DockLayoutModel
        get() = current
        set(value) {
            drag = null
            current = bounded(value)
        }

    /** True while a panel is being dragged. */
    public val isDragging: Boolean get() = drag != null

    /** True if [panel] is shown (docked or floating). */
    public fun isVisible(panel: String): Boolean = panel in current

    /** True if [panel] is in a floating window. */
    public fun isFloating(panel: String): Boolean = current.isFloating(panel)

    /** See [DockLayoutModel.move]; refused for a panel that is not movable, or into a floating window for one that is not floatable. */
    public fun move(panel: String, target: DockTarget) {
        if (allows(panel, target)) update(current.move(panel, target))
    }

    /** See [DockLayoutModel.close]; refused for a panel that is not closable. */
    public fun close(panel: String) {
        if (panels[panel]?.closable != false) update(current.close(panel))
    }

    /** See [DockLayoutModel.show]. */
    public fun show(panel: String) { update(current.show(panel)) }

    /** See [DockLayoutModel.activate]. */
    public fun activate(panel: String) { update(current.activate(panel)) }

    /**
     * Floats [panel] into a window of its own whose dock area is at [position] (screen, dp) and of [size]; by default
     * as large as its group is now, a little below and after it. Refused for a panel that is not floatable or not
     * movable.
     */
    public fun float(panel: String, position: DpOffset? = null, size: DpSize? = null) {
        val (p, z) = defaultFloatBounds(panel)
        val target = DockTarget.Floating(finitePosition(position ?: p), positiveSize(size ?: z))
        if (allows(panel, target)) update(current.move(panel, target))
    }

    /** See [DockLayoutModel.dock]. */
    public fun dock(panel: String) { update(current.dock(panel)) }

    /** Ends a drag without moving anything. */
    public fun cancelDrag() { drag = null }

    // ---- shared between the layout's windows ----

    /** The panels the layout shows, by id (set by [DockLayout]); the source of the rules in [allows]. */
    internal var panels: Map<String, DockPanel> = emptyMap()

    /** The layout's `onTabFocus` (set by [DockLayout]), here for the tabs of its floating windows as well. */
    internal var onTabFocus: ((panel: String) -> Unit)? = null

    internal var drag: DockDrag? by mutableStateOf(null)

    /** Every dock root shown now: the main one and one per floating window. */
    internal val hosts = ArrayList<DockHost>()

    /** Which window's composition holds each panel's content now (see `DockPanelBody`). */
    internal val owners = mutableStateMapOf<String, Any>()

    /** Saved `rememberSaveable` values of panels whose content left a window's composition. */
    internal val saved = HashMap<String, Map<String, List<Any?>>>()

    /** Floating window ids, the most recently active first: the order drops are hit-tested in. */
    internal val windowOrder = ArrayList<String>()

    /** Sets the model from inside: a drag goes on unless its panels left the layout. */
    internal fun update(m: DockLayoutModel) {
        val d = drag
        if (d != null && !d.panels.all { it in m }) drag = null
        current = bounded(m)
    }

    /** [m] without the oldest closed panels that no [DockPanel] is there for, once a layout has said which there are. */
    private fun bounded(m: DockLayoutModel): DockLayoutModel = if (panels.isEmpty()) m else m.forgettingTheOldest(panels.keys)

    /** True if [panel]'s rules let it go to [target] (a panel with no [DockPanel] has none). */
    internal fun allows(panel: String, target: DockTarget): Boolean {
        val def = panels[panel] ?: return true
        if (!def.movable && panel in current) return false
        if (!def.floatable && landsInFloating(target)) return false
        return true
    }

    private fun landsInFloating(target: DockTarget): Boolean = when (target) {
        is DockTarget.Floating -> true
        is DockTarget.Edge -> target.floatingId != null
        is DockTarget.Tab -> current.floatingOfStack(target.stackId) != null
        is DockTarget.Split -> current.floatingOfStack(target.stackId) != null
    }

    /** The group Move to Next / Previous Group sends [panel] to, or null. */
    internal fun nextGroup(panel: String, forward: Boolean): DockStack? =
        current.nextStack(panel, forward) { allows(panel, DockTarget.Tab(it.id)) }

    internal fun moveToNextGroup(panel: String, forward: Boolean) {
        val next = nextGroup(panel, forward) ?: return
        move(panel, DockTarget.Tab(next.id))
    }

    internal fun setWeights(splitId: String, weights: List<Float>) { update(current.setWeights(splitId, weights)) }

    internal fun raise(floatingId: String) {
        windowOrder.remove(floatingId)
        windowOrder.add(0, floatingId)
    }

    /** The floating window [floatingId] was closed: closable panels are hidden, the others docked. */
    internal fun closeFloating(floatingId: String) {
        update(current.closeFloating(floatingId) { panels[it]?.closable != false })
    }

    private fun defaultFloatBounds(panel: String): Pair<DpOffset, DpSize> {
        val stack = current.stackOf(panel)
        val host = stack?.let { s -> hosts.firstOrNull { s.id in it.stacks } }
        val g = stack?.let { host?.stacks?.get(it.id) }
        val body = g?.body?.takeIf { it.isAttached }
        val strip = g?.strip?.takeIf { it.isAttached }
        val off = DockSpec.FloatOffset.value
        if (host != null && body != null) {
            val b = body.boundsInWindow()
            val top = strip?.boundsInWindow()?.top ?: b.top
            val tl = host.toScreen(Offset(b.left, top))
            val size = DpSize(
                (b.width / host.density).coerceAtLeast(DockSpec.FloatMin.width.value).dp,
                ((b.bottom - top) / host.density).coerceAtLeast(DockSpec.FloatMin.height.value).dp,
            )
            return DpOffset((tl.x + off).dp, (tl.y + off).dp) to size
        }
        val main = hosts.firstOrNull { it.floatingId == null }
        val o = main?.toScreen(Offset.Zero) ?: Offset.Zero
        return DpOffset((o.x + off * 4).dp, (o.y + off * 4).dp) to DockSpec.FloatSize
    }

    // ---- dragging ----

    internal fun beginDrag(d: DockDrag) {
        drag = d
    }

    /** True if every panel of [d] may go to [target]. */
    private fun allows(d: DockDrag, target: DockTarget): Boolean = d.panels.all { allows(it, target) }

    /** The pointer is at [screen] (AWT logical pixels): find what is under it. */
    internal fun dragTo(screen: Offset) {
        val d = drag ?: return
        d.pointer = screen
        val hover = when (val hit = hitTest(screen, d)) {
            is DockHit.Zone -> hit.hover
            DockHit.Blocked -> null
            DockHit.Outside -> DockHover(null, DockTarget.Floating(DpOffset((screen.x - DockSpec.FloatGrab.x.value).dp, (screen.y - DockSpec.FloatGrab.y.value).dp), d.size), Rect.Zero, null)
        }
        d.hover = hover?.takeIf { allows(d, it.target) }
    }

    /** The button was released: move the dragged panels to what is under the pointer (nothing if there is no target). */
    internal fun drop() {
        val d = drag ?: return
        drag = null
        val target = d.hover?.target ?: return
        if (!allows(d, target)) return
        update(if (d.stackId != null) current.moveStack(d.stackId, target) else current.move(d.panels.single(), target))
    }

    /**
     * What is at [screen]: floating windows first (most recently active first), then the main layout. Over a window
     * but on no zone (its title bar, the main window outside the layout) there is nothing to drop on; outside every
     * window a drop floats.
     */
    private fun hitTest(screen: Offset, d: DockDrag): DockHit {
        val floats = hosts.filter { it.floatingId != null }
            .sortedBy { h -> windowOrder.indexOf(h.floatingId).let { if (it < 0) Int.MAX_VALUE else it } }
        for (h in floats) if (h.windowContains(screen)) return h.zoneAt(screen, d)?.let { DockHit.Zone(it) } ?: DockHit.Blocked
        val main = hosts.firstOrNull { it.floatingId == null } ?: return DockHit.Outside
        main.zoneAt(screen, d)?.let { return DockHit.Zone(it) }
        return if (main.windowContains(screen) || main.layoutContains(screen)) DockHit.Blocked else DockHit.Outside
    }
}

/** What a drag is over: a drop [Zone], a window with no zone there ([Blocked]), or no window ([Outside]). */
internal sealed interface DockHit {
    class Zone(val hover: DockHover) : DockHit
    data object Blocked : DockHit
    data object Outside : DockHit
}

/** Remembers a [DockState] that starts with [initial]. */
@Composable
public fun rememberDockState(initial: DockLayoutModel): DockState = remember { DockState(initial) }

/** A drag in progress: [panels] (a whole stack when [stackId] is set) titled [title]; [size] is the window a float would open. */
internal class DockDrag(
    val panels: List<String>,
    val stackId: String?,
    val title: String,
    val floatable: Boolean,
    val size: DpSize,
) {
    /** The pointer, in screen coordinates (AWT logical pixels). */
    var pointer: Offset? by mutableStateOf(null)

    /** What a drop would do here, and where its preview goes. */
    var hover: DockHover? by mutableStateOf(null)
}

/** A drop [target]; [slots] names the window that draws the [preview] and insertion [mark] (window px), null for none. */
internal class DockHover(val slots: DockSlots?, val target: DockTarget, val preview: Rect, val mark: Rect?)

/** Where a stack's parts are, for hit-testing. */
internal class DockStackGeometry {
    var strip: LayoutCoordinates? = null
    var body: LayoutCoordinates? = null

    /** The panels with a tab, in order. */
    var order: List<String> = emptyList()

    /** The stack's panels in the model (with those that have no [DockPanel]), which a [DockTarget.Tab] index counts. */
    var panels: List<String> = emptyList()
    val tabs = HashMap<String, LayoutCoordinates>()
}

/**
 * One dock root on screen: the main tree ([floatingId] null) or a floating window's. Positions it records are in
 * its window's pixels (Compose's window: the component Compose draws in); [toScreen] and [toWindow] convert with that
 * component's place on the screen, which Compose gives in device pixels, and the density (AWT screen coordinates are
 * logical pixels). Without a screen (a headless scene) the screen is the window.
 */
internal class DockHost(val floatingId: String?, val slots: DockSlots) {
    var root: LayoutCoordinates? = null
    var frame: LayoutCoordinates? = null
    var window: java.awt.Window? = null
    var density: Float = 1f
    var rtl: Boolean = false
    val stacks = LinkedHashMap<String, DockStackGeometry>()

    private fun origin(): Offset {
        val k = (frame ?: root)?.takeIf { it.isAttached } ?: return Offset.Zero
        return runCatching { (k.localToScreen(Offset.Zero) - k.positionInWindow()) / density }.getOrDefault(Offset.Zero)
    }

    fun toScreen(windowPx: Offset): Offset = origin() + windowPx / density
    fun toWindow(screen: Offset): Offset = (screen - origin()) * density

    /** True if [screen] is over this root's AWT window (title bar and frame included). */
    fun windowContains(screen: Offset): Boolean {
        val w = window ?: return false
        return runCatching { w.isShowing && w.bounds.contains(screen.x.toDouble(), screen.y.toDouble()) }.getOrDefault(false)
    }

    /** True if [screen] is over the layout itself. */
    fun layoutContains(screen: Offset): Boolean {
        val f = (frame ?: root)?.takeIf { it.isAttached } ?: return false
        return f.boundsInWindow().contains(toWindow(screen))
    }

    /**
     * The drop target at [screen] in this root, or null where there is none (outside it; anywhere in a floating
     * window for a drag that cannot float; the dragged panel's own group's middle). An empty root takes a drop
     * anywhere; a point between groups (a divider line) counts for the nearest group.
     */
    fun zoneAt(screen: Offset, d: DockDrag): DockHover? {
        if (!d.floatable && floatingId != null) return null
        val r = root?.takeIf { it.isAttached } ?: return null
        val p = toWindow(screen)
        val rr = r.boundsInWindow()
        if (!rr.contains(p)) return null
        val areas = stacks.mapNotNull { (id, g) ->
            val strip = g.strip?.takeIf { it.isAttached }?.boundsInWindow()
            val body = g.body?.takeIf { it.isAttached }?.boundsInWindow()
            val all = when {
                strip != null && body != null -> Rect(min(strip.left, body.left), min(strip.top, body.top), max(strip.right, body.right), max(strip.bottom, body.bottom))
                else -> strip ?: body
            }
            all?.takeIf { it.width > 0f && it.height > 0f }?.let { Triple(id, g, it) }
        }
        if (areas.isEmpty()) return DockHover(slots, DockTarget.Edge(DockSide.Start, floatingId), rr, null)
        val band = DockSpec.EdgeBand.value * density
        val share = DockModelSpec.EDGE_SHARE
        fun sideOf(physicalLeft: Boolean) = if (physicalLeft != rtl) DockSide.Start else DockSide.End
        when {
            p.x < rr.left + band -> return DockHover(slots, DockTarget.Edge(sideOf(true), floatingId), Rect(rr.left, rr.top, rr.left + rr.width * share, rr.bottom), null)
            p.x >= rr.right - band -> return DockHover(slots, DockTarget.Edge(sideOf(false), floatingId), Rect(rr.right - rr.width * share, rr.top, rr.right, rr.bottom), null)
            p.y < rr.top + band -> return DockHover(slots, DockTarget.Edge(DockSide.Top, floatingId), Rect(rr.left, rr.top, rr.right, rr.top + rr.height * share), null)
            p.y >= rr.bottom - band -> return DockHover(slots, DockTarget.Edge(DockSide.Bottom, floatingId), Rect(rr.left, rr.bottom - rr.height * share, rr.right, rr.bottom), null)
        }
        // The group under the point, else the nearest (the point is on a divider line).
        val (id, g, area) = areas.firstOrNull { it.third.contains(p) } ?: areas.minBy { distance(it.third, p) }
        val q = Offset(p.x.coerceIn(area.left, area.right - 0.5f), p.y.coerceIn(area.top, area.bottom - 0.5f))
        val strip = g.strip?.takeIf { it.isAttached }?.boundsInWindow()
        val body = g.body?.takeIf { it.isAttached }?.boundsInWindow()
        if (strip != null && strip.contains(q)) {
            // Unclipped tab bounds: tabs scrolled out of the strip count too.
            val tabs = g.order.mapNotNull { t ->
                g.tabs[t]?.takeIf { it.isAttached }?.let { k -> t to Rect(k.positionInWindow(), k.size.toSize()) }?.takeIf { it.second.width > 0f }
            }
            val i = if (rtl) tabs.count { it.second.center.x > q.x } else tabs.count { it.second.center.x < q.x }
            // The index among the tabs, as an index in the model's list (which has panels with no tab).
            val index = when {
                tabs.isEmpty() -> g.panels.size
                i < tabs.size -> g.panels.indexOf(tabs[i].first).let { if (it < 0) g.panels.size else it }
                else -> g.panels.indexOf(tabs.last().first).let { if (it < 0) g.panels.size else it + 1 }
            }
            val x = when {
                tabs.isEmpty() -> if (rtl) strip.right else strip.left
                i < tabs.size -> if (rtl) tabs[i].second.right else tabs[i].second.left
                else -> if (rtl) tabs.last().second.left else tabs.last().second.right
            }.coerceIn(strip.left, strip.right)
            val w = org.boxtheta.ui.theme.BtStroke.strokeBracket.value * density
            val mark = Rect(x - w / 2, strip.top, x + w / 2, strip.bottom)
            return DockHover(slots, DockTarget.Tab(id, index), body ?: strip, mark)
        }
        if (body != null) {
            val b = body
            val fx = ((q.x - b.left) / b.width).coerceIn(0f, 1f)
            val fy = ((q.y - b.top) / b.height).coerceIn(0f, 1f)
            val nearest = min(min(fx, 1 - fx), min(fy, 1 - fy))
            if (nearest >= DockSpec.SIDE_SHARE) {
                // The dragged panel's own group: its middle is where it is already (reordering is a strip drop).
                val own = d.stackId == id || (d.stackId == null && d.panels.singleOrNull() in g.panels)
                return if (own) null else DockHover(slots, DockTarget.Tab(id), b, null)
            }
            return when (nearest) {
                fx -> DockHover(slots, DockTarget.Split(id, sideOf(true)), Rect(b.left, b.top, b.center.x, b.bottom), null)
                1 - fx -> DockHover(slots, DockTarget.Split(id, sideOf(false)), Rect(b.center.x, b.top, b.right, b.bottom), null)
                fy -> DockHover(slots, DockTarget.Split(id, DockSide.Top), Rect(b.left, b.top, b.right, b.center.y), null)
                else -> DockHover(slots, DockTarget.Split(id, DockSide.Bottom), Rect(b.left, b.center.y, b.right, b.bottom), null)
            }
        }
        return null
    }

    private fun distance(r: Rect, p: Offset): Float {
        val dx = max(max(r.left - p.x, 0f), p.x - r.right)
        val dy = max(max(r.top - p.y, 0f), p.y - r.bottom)
        return dx * dx + dy * dy
    }
}
