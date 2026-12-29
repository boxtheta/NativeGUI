package org.boxtheta.ui.graph

import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.center
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.asAwtTransferable
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.boxtheta.ui.theme.BtPlatform
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.event.KeyEvent.CHAR_UNDEFINED
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.round

/** A pointer drag in progress. */
internal sealed interface GraphDrag {
    /**
     * Nodes [ids] and frames [frames] follow the pointer by [delta] (world), committed as one edit on release;
     * [anchor] is the top-left corner of what was pressed, which snaps to the grid.
     */
    data class Move(val ids: Set<String>, val frames: Set<String>, val delta: Offset, val anchor: Offset) : GraphDrag

    /**
     * A wire from [from] to the pointer at [pointer] (world); [target] is the port that would take it. A wire
     * picked up from its input end is [regrab], and [base] is the graph without it.
     */
    data class Wire(
        val from: PortKey,
        val pointer: Offset,
        val target: PortKey?,
        val candidates: Set<PortKey>,
        val regrab: GraphConnection? = null,
        val base: Graph? = null,
    ) : GraphDrag

    /** A marquee from [start] to [end] (world); [base] was selected before it ([additive]: Shift held). */
    data class Marquee(val start: Offset, val end: Offset, val additive: Boolean, val base: Set<String>) : GraphDrag

    /** Frame [frameId] being resized by its [edges]: [rect] is its new box (world). */
    data class Resize(val frameId: String, val edges: FrameEdges, val start: Rect, val rect: Rect) : GraphDrag

    /** The view follows the pointer. */
    data object Pan : GraphDrag
}

/** Keyboard connection in progress: from [from], cycling through [candidates] (nearest first) at [index]. */
internal data class KeyConnect(val from: PortKey, val candidates: List<PortKey>, val index: Int) {
    val target: PortKey? get() = candidates.getOrNull(index)
}

/** One stop of the keyboard cursor inside an entered node. */
internal sealed interface NodeItem {
    data class Port(val key: PortKey) : NodeItem
    data object Fields : NodeItem
}

/** How a port handle is drawn while a wire is being made. */
internal enum class PortMark { Rest, Source, Compatible, Incompatible, Target }

/** The add-node menu: open at [world] (shown at [view], dp in the editor); [from] is a dropped wire's port. */
internal data class AddMenu(val world: Offset, val view: Offset, val from: PortKey?)

/** What a context menu is about: the selected nodes, one wire, or one frame; open at [window] (window dp). */
internal sealed interface ContextTarget {
    val window: DpOffset

    data class Nodes(override val window: DpOffset) : ContextTarget
    data class Wire(val id: String, override val window: DpOffset) : ContextTarget
    data class Frame(val id: String, override val window: DpOffset) : ContextTarget
}

/**
 * The editor's interaction state and logic: hover, drags, the keyboard cursor, connect mode, menus, the
 * clipboard and announcements. The composables read it; pointer and key handlers call into it. Every change to
 * the graph leaves through [emit] as a [GraphEdit].
 */
@Stable
internal class GraphController(
    val viewport: GraphViewport,
    val selection: GraphSelection,
    val sizes: GraphNodeSizes,
) {
    // Inputs, refreshed on every composition (read by event handlers only).
    var graph: Graph = Graph.Empty
    var schema: GraphSchema = GraphSchema.Default
    var onEdit: (GraphEdit) -> Unit = {}
    var readOnly: Boolean = false
    var enabled: Boolean = true
    var onWireDroppedOnCanvas: ((PortKey, GraphPoint) -> Unit)? = null
    var hasCustomContent: Boolean = false
    var density: Float = 1f
    var focusManager: FocusManager? = null
    var onMac = BtPlatform.isMac
    var onWindows = System.getProperty("os.name").startsWith("Windows")
    var snapToGrid: Boolean = true
    var onUndo: (() -> Boolean)? = null
    var onRedo: (() -> Boolean)? = null
    var sealHistory: () -> Unit = {}
    var clipboard: Clipboard? = null
    var scope: CoroutineScope? = null
    var coordinates: LayoutCoordinates? = null
    lateinit var geometryState: State<GraphGeometry>
    val geometry: GraphGeometry get() = geometryState.value
    val canvasRequester = FocusRequester()

    // Interaction state.
    var hoverNode by mutableStateOf<String?>(null)
    var hoverPort by mutableStateOf<PortKey?>(null)
    var hoverWire by mutableStateOf<String?>(null)
    var hoverFrameEdge by mutableStateOf<FrameEdges?>(null)
    var drag by mutableStateOf<GraphDrag?>(null)
    var focusNode by mutableStateOf<String?>(null)
    var focusFrame by mutableStateOf<String?>(null)
    var editingFrame by mutableStateOf<String?>(null)
    var entered by mutableStateOf(false)
    var item by mutableIntStateOf(0)
    var connect by mutableStateOf<KeyConnect?>(null)
    var announcement by mutableStateOf("")
    var canvasFocused by mutableStateOf(false)
    var fieldsFocused by mutableStateOf(false)
    var addMenu by mutableStateOf<AddMenu?>(null)
    var contextMenu by mutableStateOf<ContextTarget?>(null)

    /** The pointer's last world position over the canvas (null when it is outside): where Paste puts things. */
    var pointerWorld: Offset? = null
        private set
    private var spaceHeld = false
    private var spacePanned = false
    private var gesture = 0
    private var lastClick: Pair<String, Long>? = null

    val editable: Boolean get() = enabled && !readOnly
    private val step: Float get() = GraphEditorSpec.GridStep.value
    val lod: Boolean get() = viewport.zoom < GraphEditorSpec.LOD_ZOOM

    fun emit(edit: GraphEdit, announce: String? = null) {
        if (announce != null) announcement = announce
        onEdit(edit)
    }

    /** Drops state that names nodes, ports, connections or frames no longer in [g]. */
    fun retain(g: Graph) {
        selection.retain(g)
        if (focusNode != null && g.node(focusNode!!) == null) {
            focusNode = null
            entered = false
            connect = null
        }
        if (focusFrame != null && g.frame(focusFrame!!) == null) focusFrame = null
        if (editingFrame != null && g.frame(editingFrame!!) == null) editingFrame = null
        if (hoverNode?.let { g.node(it) } == null) hoverNode = null
        if (hoverWire?.let { g.connection(it) } == null) hoverWire = null
        val c = connect
        if (c != null && (g.port(c.from.ref, c.from.direction) == null)) connect = null
        val m = addMenu?.from
        if (m != null && g.port(m.ref, m.direction) == null) addMenu = null
    }

    // ------------------------------------------------------------------ descriptions

    fun nodeName(id: String): String = graph.node(id)?.title ?: id
    fun portName(key: PortKey): String = "${nodeName(key.ref.nodeId)}.${graph.port(key.ref, key.direction)?.label ?: key.ref.portId}"
    private fun frameName(id: String): String = graph.frame(id)?.title?.ifEmpty { null } ?: Texts.graph.frame.fallbackName

    // ------------------------------------------------------------------ ports

    fun candidatesFor(from: PortKey, g: Graph = graph): List<PortKey> {
        val other = if (from.direction == PortDirection.Output) PortDirection.Input else PortDirection.Output
        return schema.candidates(g, from.ref, from.direction).map { PortKey(it, other) }
    }

    fun portMark(key: PortKey): PortMark {
        val d = drag
        val k = connect
        val source: PortKey
        val target: PortKey?
        val inSet: (PortKey) -> Boolean
        when {
            d is GraphDrag.Wire -> { source = d.from; target = d.target; inSet = { it in d.candidates } }
            k != null -> { source = k.from; target = k.target; inSet = { it in k.candidates } }
            else -> return PortMark.Rest
        }
        return when {
            key == source -> PortMark.Source
            key == target -> PortMark.Target
            inSet(key) -> PortMark.Compatible
            else -> PortMark.Incompatible
        }
    }

    fun isConnected(key: PortKey): Boolean =
        if (key.direction == PortDirection.Input) graph.connectionsInto(key.ref).isNotEmpty() else graph.connectionsFrom(key.ref).isNotEmpty()

    /** The edit connecting [a] and [b] (either order), or null if refused. */
    private fun connectEdit(a: PortKey, b: PortKey, g: Graph = graph, id: String? = null): GraphEdit? {
        val (out, inp) = if (a.direction == PortDirection.Output) a to b else b to a
        return schema.connectEdit(g, out.ref, inp.ref, id)
    }

    private fun connect(a: PortKey, b: PortKey) {
        val (out, inp) = if (a.direction == PortDirection.Output) a to b else b to a
        val e = connectEdit(a, b) ?: return
        emit(e, Texts.graph.announce.connected(from = portName(out), to = portName(inp)))
    }

    // ------------------------------------------------------------------ cursor

    fun items(n: GraphNode): List<NodeItem> = buildList {
        n.inputs.forEach { add(NodeItem.Port(PortKey(PortRef(n.id, it.id), PortDirection.Input))) }
        n.outputs.forEach { add(NodeItem.Port(PortKey(PortRef(n.id, it.id), PortDirection.Output))) }
        if (hasFields(n)) add(NodeItem.Fields)
    }

    fun hasFields(n: GraphNode): Boolean = hasCustomContent || schema.nodeType(n.type)?.fields?.isNotEmpty() == true

    /** The port the keyboard cursor is on, if any. */
    val cursorPort: PortKey?
        get() {
            if (!entered) return null
            val n = focusNode?.let { graph.node(it) } ?: return null
            return (items(n).getOrNull(item) as? NodeItem.Port)?.key
        }

    private fun reveal(id: String) {
        val n = graph.node(id) ?: return
        viewport.reveal(geometry.nodeBounds(n))
    }

    private fun focusOn(id: String, select: Boolean) {
        focusNode = id
        focusFrame = null
        entered = false
        if (select) selection.set(nodes = setOf(id))
        reveal(id)
        announcement = ""
    }

    private fun focusOnFrame(id: String, select: Boolean) {
        val f = graph.frame(id) ?: return
        focusFrame = id
        focusNode = null
        entered = false
        if (select) selection.set(frames = setOf(id))
        viewport.reveal(geometry.frameHeader(f))
        announcement = Texts.graph.announce.frame(name = frameName(id))
    }

    /** A place the arrow keys stop at: a node or a frame (by its title strip). */
    private data class Stop(val nodeId: String?, val frameId: String?, val box: Rect)

    private fun stops(): List<Stop> {
        val geo = geometry
        return graph.nodes.map { Stop(it.id, null, geo.nodeBounds(it)) } + graph.frames.map { Stop(null, it.id, geo.frameHeader(it)) }
    }

    /** Where the arrow keys start from: the focused node or frame, or the stop nearest the top-left of the view. */
    private fun startStop(): Stop? {
        val geo = geometry
        focusNode?.let { id -> graph.node(id)?.let { return Stop(id, null, geo.nodeBounds(it)) } }
        focusFrame?.let { id -> graph.frame(id)?.let { return Stop(null, id, geo.frameHeader(it)) } }
        val origin = viewport.visibleWorld.topLeft
        return stops().minByOrNull { (it.box.topLeft - origin).getDistance() }
    }

    /** The node the keyboard acts on: the focused one, or the nearest to the top-left of the view. */
    private fun startNode(): GraphNode? {
        focusNode?.let { id -> graph.node(id)?.let { return it } }
        val origin = viewport.visibleWorld.topLeft
        return graph.nodes.minByOrNull { (geometry.nodeBounds(it).topLeft - origin).getDistance() }
    }

    /** The nearest stop from [from] in direction ([dx], [dy]): in a 90° cone first, else anywhere on that side. */
    private fun neighbour(from: Stop, dx: Int, dy: Int): Stop? {
        val c = from.box.center
        var best: Stop? = null
        var bestScore = Float.MAX_VALUE
        var bestInCone = false
        for (s in stops()) {
            if (s.nodeId == from.nodeId && s.frameId == from.frameId) continue
            val v = s.box.center - c
            val along = v.x * dx + v.y * dy
            if (along <= 0f) continue
            val across = abs(v.x * dy) + abs(v.y * dx)
            val inCone = across <= along
            val score = along + 2 * across
            if ((inCone && !bestInCone) || (inCone == bestInCone && score < bestScore)) {
                best = s
                bestScore = score
                bestInCone = inCone
            }
        }
        return best
    }

    // ------------------------------------------------------------------ commands

    fun deleteSelection() {
        if (!editable) return
        val e = graph.deleteEdit(selection.nodes, selection.connections, selection.frames) ?: return
        val n = selection.nodes.count { graph.node(it) != null }
        val w = selection.connections.count { graph.connection(it) != null }
        val f = selection.frames.count { graph.frame(it) != null }
        val items = listOfNotNull(
            if (n > 0) Texts.graph.counts.nodes(n) else null,
            if (w > 0) Texts.graph.counts.connections(w) else null,
            if (f > 0) Texts.graph.counts.frames(f) else null,
        )
        val said = when (items.size) {
            3 -> Texts.graph.announce.deletedThree(first = items[0], second = items[1], third = items[2])
            2 -> Texts.graph.announce.deletedTwo(first = items[0], second = items[1])
            else -> Texts.graph.announce.deleted(items = items.joinToString())
        }
        emit(e, said)
    }

    fun selectAll() {
        selection.set(
            graph.nodes.mapTo(LinkedHashSet()) { it.id },
            graph.connections.mapTo(LinkedHashSet()) { it.id },
            graph.frames.mapTo(LinkedHashSet()) { it.id },
        )
        announcement = Texts.graph.announce.selectedNodes(graph.nodes.size)
    }

    /** Removes every connection of the selected nodes and the selected connections. */
    fun disconnectSelection() {
        if (!editable) return
        val ids = LinkedHashSet<String>()
        for (id in selection.nodes) graph.connectionsOf(id).forEach { ids += it.id }
        selection.connections.filterTo(ids) { graph.connection(it) != null }
        if (ids.isEmpty()) {
            announcement = Texts.graph.announce.nothingToDisconnect
            return
        }
        emit(GraphEdit.RemoveConnections(ids), Texts.graph.announce.removedConnections(ids.size))
    }

    /** Nodes [nodes] plus every node inside frames [frames]: what moves together. */
    private fun moveSet(nodes: Set<String>, frames: Set<String>): Set<String> {
        val out = LinkedHashSet<String>()
        nodes.filterTo(out) { graph.node(it) != null }
        for (id in frames) graph.frame(id)?.let { out += geometry.nodesInFrame(it) }
        return out
    }

    private fun moveEdit(ids: Set<String>, frames: Set<String>, delta: Offset): GraphEdit? {
        if (delta == Offset.Zero) return null
        val edits = ArrayList<GraphEdit>()
        val positions = LinkedHashMap<String, GraphPoint>()
        for (id in ids) {
            val n = graph.node(id) ?: continue
            positions[id] = GraphPoint(n.position.x + delta.x, n.position.y + delta.y)
        }
        if (positions.isNotEmpty()) edits += GraphEdit.MoveNodes(positions)
        for (id in frames) {
            val f = graph.frame(id) ?: continue
            edits += GraphEdit.SetFrameBounds(id, GraphPoint(f.position.x + delta.x, f.position.y + delta.y), f.width, f.height)
        }
        return when (edits.size) {
            0 -> null
            1 -> edits[0]
            else -> GraphEdit.Batch(edits)
        }
    }

    private fun moveAnnouncement(ids: Set<String>, frames: Set<String>): String = when {
        frames.size == 1 && ids.isEmpty() -> Texts.graph.announce.moved(name = frameName(frames.first()))
        frames.size == 1 -> Texts.graph.announce.movedWith(name = frameName(frames.first()), nodes = Texts.graph.counts.nodes(ids.size))
        frames.isEmpty() && ids.size == 1 -> Texts.graph.announce.moved(name = nodeName(ids.first()))
        frames.isEmpty() -> Texts.graph.announce.moved(name = Texts.graph.counts.nodes(ids.size))
        else -> Texts.graph.announce.movedBoth(nodes = Texts.graph.counts.nodes(ids.size), frames = Texts.graph.counts.frames(frames.size))
    }

    /** [v] on the grid of [size], to the nearest line. */
    private fun snap(v: Float, size: Float = step): Float = round(v / size) * size

    /** The delta that brings [anchor] + [raw] onto the grid when [on]. */
    private fun snapDelta(anchor: Offset, raw: Offset, on: Boolean): Offset =
        if (!on) raw else Offset(snap(anchor.x + raw.x) - anchor.x, snap(anchor.y + raw.y) - anchor.y)

    /** The next grid line of [size] from [v] in direction [dir] (±1): a value already on a line moves one line. */
    private fun nextLine(v: Float, dir: Int, size: Float): Float {
        val q = v / size
        val near = round(q)
        val on = abs(q - near) < SNAP_EPSILON
        return if (dir > 0) (if (on) near + 1 else ceil(q)) * size else (if (on) near - 1 else floor(q)) * size
    }

    /** Alt+arrow: moves [anchor]'s owner (with [ids] and [frames]) one step, onto the next grid line when snapping. */
    private fun keyMove(ids: Set<String>, frames: Set<String>, anchor: Offset, dx: Int, dy: Int, major: Boolean) {
        val size = step * (if (major) GraphEditorSpec.GRID_MAJOR_EVERY else 1)
        val delta = if (snapToGrid) {
            Offset(if (dx == 0) 0f else nextLine(anchor.x, dx, size) - anchor.x, if (dy == 0) 0f else nextLine(anchor.y, dy, size) - anchor.y)
        } else Offset(dx * size, dy * size)
        val e = moveEdit(ids, frames, delta) ?: return
        emit(e, moveAnnouncement(ids, frames))
    }

    private fun zoomKey(factor: Float?) {
        val anchor = focusNode?.let { graph.node(it) }?.let { viewport.worldToView(geometry.nodeBounds(it).center) } ?: viewport.viewSize.center
        if (factor == null) viewport.zoomTo(1f, anchor) else viewport.zoomBy(factor, anchor)
        announcement = Texts.graph.announce.zoom(percent = zoomPercent())
    }

    fun zoomIn() = zoomKey(GraphEditorSpec.ZOOM_KEY_FACTOR)
    fun zoomOut() = zoomKey(1f / GraphEditorSpec.ZOOM_KEY_FACTOR)

    fun zoomPercent(): String = "${(viewport.zoom * 100).let { round(it).toInt() }} %"

    /** Fits the selection (nodes and frames), or everything when [all] or when nothing is selected. */
    fun fit(all: Boolean) {
        val geo = geometry
        val picked = if (all) null else {
            val boxes = selection.nodes.mapNotNull { graph.node(it)?.let(geo::nodeBounds) } + selection.frames.mapNotNull { graph.frame(it)?.let(geo::frameBounds) }
            boxes.reduceOrNull { a, b -> a.union(b) }
        }
        val r = picked ?: geo.bounds() ?: return
        viewport.fit(r)
        val zoom = zoomPercent()
        announcement = if (picked != null) Texts.graph.announce.fitSelection(percent = zoom) else Texts.graph.announce.fitGraph(percent = zoom)
    }

    fun undo() {
        val done = onUndo?.invoke() ?: return
        announcement = if (done) Texts.graph.announce.undone else Texts.graph.announce.nothingToUndo
    }

    fun redo() {
        val done = onRedo?.invoke() ?: return
        announcement = if (done) Texts.graph.announce.redone else Texts.graph.announce.nothingToRedo
    }

    fun enterNode(id: String) {
        val n = graph.node(id) ?: return
        if (lod) viewport.zoomTo(1f, viewport.worldToView(geometry.nodeBounds(n).center))
        focusNode = id
        focusFrame = null
        entered = true
        item = 0
        connect = null
        announcement = if (items(n).isEmpty()) Texts.graph.announce.nodeEmpty(title = n.title) else describeEntry(n)
    }

    fun leaveNode() {
        entered = false
        connect = null
        focusNode?.let { announcement = Texts.graph.announce.leftNode(name = nodeName(it)) }
    }

    private fun describeItem(n: GraphNode, i: Int): String = when (val it = items(n).getOrNull(i)) {
        is NodeItem.Port -> {
            val port = itemName(it.key)
            if (it.key.direction == PortDirection.Input) Texts.graph.announce.input(port = port) else Texts.graph.announce.output(port = port)
        }
        NodeItem.Fields -> Texts.graph.announce.fields
        null -> ""
    }

    /** What is said on going into a node: the node and its first item. */
    private fun describeEntry(n: GraphNode): String = when (val it = items(n).first()) {
        is NodeItem.Port -> {
            val port = itemName(it.key)
            if (it.key.direction == PortDirection.Input) Texts.graph.announce.enteredInput(title = n.title, port = port)
            else Texts.graph.announce.enteredOutput(title = n.title, port = port)
        }
        NodeItem.Fields -> Texts.graph.announce.enteredFields(title = n.title)
    }

    private fun itemName(key: PortKey): String = graph.port(key.ref, key.direction)?.label ?: key.ref.portId

    /** Moves real focus into the entered node's fields (the first focusable one). */
    fun enterFields() {
        val fm = focusManager ?: return
        runCatching { canvasRequester.requestFocus() }
        if (!fm.moveFocus(FocusDirection.Enter)) announcement = Texts.graph.announce.noFields
    }

    /** Back from a field to the canvas, the cursor on the node's fields stop. */
    fun leaveFields() {
        // Focus passes through "nothing focused" on its way from a field back to the canvas: keep the cursor.
        refocusing = true
        try {
            runCatching { canvasRequester.requestFocus() }
        } finally {
            refocusing = false
        }
    }

    /** True while [leaveFields] moves focus back to the canvas. */
    var refocusing = false
        private set

    /** A pointer press inside node [id]'s fields: the node is entered at its fields stop. */
    fun pointerIntoFields(id: String) {
        val n = graph.node(id) ?: return
        if (focusNode != id || !entered) {
            focusNode = id
            focusFrame = null
            entered = true
            connect = null
        }
        item = items(n).indexOf(NodeItem.Fields).coerceAtLeast(0)
    }

    /** Called when Tab or Shift+Tab tries to leave the entered node's fields: the cursor wraps to a port. */
    fun fieldsExit(next: Boolean) {
        val n = focusNode?.let { graph.node(it) } ?: return
        val items = items(n)
        val fieldsAt = items.indexOf(NodeItem.Fields)
        item = if (next) 0 else (fieldsAt - 1).coerceAtLeast(0)
        announcement = describeItem(n, item)
    }

    private fun startConnect(from: PortKey) {
        if (!editable) return
        val geo = geometry
        val origin = geo.portCenter(from) ?: return
        val list = candidatesFor(from).sortedBy { k -> geo.portCenter(k)?.let { (it - origin).getDistance() } ?: Float.MAX_VALUE }
        if (list.isEmpty()) {
            announcement = Texts.graph.announce.noCompatiblePorts(port = portName(from))
            return
        }
        connect = KeyConnect(from, list, 0)
        announcement = Texts.graph.announce.connecting(from = portName(from), to = portName(list[0]), count = list.size)
        reveal(list[0].ref.nodeId)
    }

    // ------------------------------------------------------------------ frames

    /** Puts a frame around the selected nodes (and frames). */
    fun frameSelection() {
        if (!editable) return
        val geo = geometry
        val boxes = selection.nodes.mapNotNull { graph.node(it)?.let(geo::nodeBounds) } + selection.frames.mapNotNull { graph.frame(it)?.let(geo::frameBounds) }
        val r = boxes.reduceOrNull { a, b -> a.union(b) }
        if (r == null) {
            announcement = Texts.graph.announce.selectToFrame
            return
        }
        val pad = GraphEditorSpec.FramePadding.value
        var left = r.left - pad
        var top = r.top - pad - GraphEditorSpec.FrameHeaderHeight.value
        var right = r.right + pad
        var bottom = r.bottom + pad
        if (snapToGrid) {
            left = floor(left / step) * step
            top = floor(top / step) * step
            right = ceil(right / step) * step
            bottom = ceil(bottom / step) * step
        }
        val id = graph.newFrameId()
        val frame = GraphFrame(id, GraphEditorDefaults.FRAME_TITLE, GraphPoint(left, top), right - left, bottom - top)
        // New frames go under the existing ones: a frame drawn around others must not cover them.
        emit(GraphEdit.AddFrame(frame, 0), Texts.graph.announce.framed(selection.nodes.size))
        selection.set(frames = setOf(id))
        focusFrame = id
        focusNode = null
        entered = false
    }

    fun startRename(id: String) {
        if (!editable || graph.frame(id) == null) return
        focusFrame = id
        focusNode = null
        editingFrame = id
    }

    /** Ends a rename: [title] is set when not null and different. Focus goes back to the canvas. */
    fun finishRename(id: String, title: String?) {
        if (editingFrame != id) return
        editingFrame = null
        val f = graph.frame(id)
        if (title != null && f != null && title != f.title) emit(GraphEdit.SetFrameTitle(id, title), Texts.graph.announce.renamedFrame(title = title))
        leaveFields()
    }

    // ------------------------------------------------------------------ clipboard

    /** The selected nodes, the wires among them and the selected frames, as a graph of their own; null if none. */
    fun selectionPiece(): Graph? {
        val ids = selection.nodes.filter { graph.node(it) != null }.toSet()
        val frames = graph.frames.filter { it.id in selection.frames }
        if (ids.isEmpty() && frames.isEmpty()) return null
        return Graph(
            graph.nodes.filter { it.id in ids },
            graph.connections.filter { it.from.nodeId in ids && it.to.nodeId in ids },
            JsonObject.Empty,
            frames,
        )
    }

    @OptIn(ExperimentalComposeUiApi::class)
    fun copy(): Boolean {
        val piece = selectionPiece()
        if (piece == null) {
            announcement = Texts.graph.announce.nothingToCopy
            return false
        }
        // Values nested deeper than the format allows cannot be written (Graph.toJson): nothing is copied then.
        val text = try {
            piece.toJson(pretty = true)
        } catch (e: IllegalArgumentException) {
            announcement = Texts.graph.announce.tooDeepToCopy
            return false
        }
        val cb = clipboard
        scope?.launch { runCatching { cb?.setClipEntry(ClipEntry(StringSelection(text))) } }
        announcement = said(Done.Copied, piece)
        return true
    }

    fun cut() {
        if (!editable) return
        val piece = selectionPiece()
        if (copy() && piece != null) {
            deleteSelection()
            announcement = said(Done.Cut, piece)
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    fun paste() {
        if (!editable) return
        val cb = clipboard ?: return
        val at = pointerWorld
        scope?.launch {
            val text = runCatching {
                val t = cb.getClipEntry()?.asAwtTransferable
                if (t != null && t.isDataFlavorSupported(DataFlavor.stringFlavor)) t.getTransferData(DataFlavor.stringFlavor) as? String else null
            }.getOrNull()
            // Anything that is not a graph document (text from elsewhere, a broken document) is ignored.
            val piece = text?.let { Graph.fromJson(it, schema).graphOrNull() }
            if (piece == null || (piece.nodes.isEmpty() && piece.frames.isEmpty())) {
                announcement = Texts.graph.announce.nothingToPaste
                return@launch
            }
            insert(piece, at, Done.Pasted)
        }
    }

    fun duplicate() {
        if (!editable) return
        val piece = selectionPiece() ?: run {
            announcement = Texts.graph.announce.nothingToDuplicate
            return
        }
        insert(piece, null, Done.Duplicated)
    }

    /** What happened to a piece of the graph, for its announcement. */
    private enum class Done { Copied, Cut, Pasted, Duplicated }

    private fun said(done: Done, piece: Graph): String {
        val nodes = if (piece.nodes.isNotEmpty()) Texts.graph.counts.nodes(piece.nodes.size) else null
        val frames = if (piece.frames.isNotEmpty()) Texts.graph.counts.frames(piece.frames.size) else null
        if (nodes != null && frames != null) {
            return when (done) {
                Done.Copied -> Texts.graph.announce.copiedTwo(nodes = nodes, frames = frames)
                Done.Cut -> Texts.graph.announce.cutTwo(nodes = nodes, frames = frames)
                Done.Pasted -> Texts.graph.announce.pastedTwo(nodes = nodes, frames = frames)
                Done.Duplicated -> Texts.graph.announce.duplicatedTwo(nodes = nodes, frames = frames)
            }
        }
        val items = nodes ?: frames.orEmpty()
        return when (done) {
            Done.Copied -> Texts.graph.announce.copied(items = items)
            Done.Cut -> Texts.graph.announce.cut(items = items)
            Done.Pasted -> Texts.graph.announce.pasted(items = items)
            Done.Duplicated -> Texts.graph.announce.duplicated(items = items)
        }
    }

    /**
     * Adds [piece] to the graph with fresh ids, its top-left corner at [at] (world) or, when null, offset from
     * where it was; then selects it.
     */
    private fun insert(piece: Graph, at: Offset?, done: Done) {
        val usedNodes = graph.nodes.mapTo(HashSet()) { it.id }
        val usedWires = graph.connections.mapTo(HashSet()) { it.id }
        val usedFrames = graph.frames.mapTo(HashSet()) { it.id }
        fun fresh(id: String, used: MutableSet<String>, fallback: String): String {
            val out = if (id !in used) id else Graph.nextId(id.trimEnd { it.isDigit() }.ifEmpty { fallback }, used.toList())
            used += out
            return out
        }
        val nodeIds = piece.nodes.associate { it.id to fresh(it.id, usedNodes, "n") }
        val wireIds = piece.connections.associate { it.id to fresh(it.id, usedWires, "c") }
        val frameIds = piece.frames.associate { it.id to fresh(it.id, usedFrames, "f") }
        val renamed = piece.renameIds(nodeIds, wireIds, frameIds)
        val origin = Offset(
            (renamed.nodes.map { it.position.x } + renamed.frames.map { it.position.x }).min(),
            (renamed.nodes.map { it.position.y } + renamed.frames.map { it.position.y }).min(),
        )
        val raw = if (at != null) at - origin else Offset(step, step) * GraphEditorSpec.PASTE_OFFSET_STEPS.toFloat()
        val d = snapDelta(origin, raw, snapToGrid)
        val edits = ArrayList<GraphEdit>()
        renamed.frames.forEachIndexed { i, f -> edits += GraphEdit.AddFrame(f.copy(position = GraphPoint(f.position.x + d.x, f.position.y + d.y)), i) }
        renamed.nodes.forEach { n -> edits += GraphEdit.AddNode(n.copy(position = GraphPoint(n.position.x + d.x, n.position.y + d.y))) }
        renamed.connections.forEach { edits += GraphEdit.AddConnection(it) }
        emit(if (edits.size == 1) edits[0] else GraphEdit.Batch(edits), said(done, piece))
        selection.set(nodes = renamed.nodes.mapTo(LinkedHashSet()) { it.id }, frames = renamed.frames.mapTo(LinkedHashSet()) { it.id })
        focusNode = renamed.nodes.firstOrNull()?.id
        focusFrame = if (focusNode == null) renamed.frames.firstOrNull()?.id else null
        entered = false
    }

    // ------------------------------------------------------------------ menus

    /** Node types the add-node menu offers: all, or those with a port that takes a wire from [from]. */
    fun menuTypes(from: PortKey?): List<NodeType> {
        if (from == null) return schema.nodeTypes
        val type = graph.port(from.ref, from.direction)?.type ?: return emptyList()
        return schema.nodeTypes.filter { schema.accepts(it, type, from.direction) }
    }

    /** Opens the add-node menu at [world]; with [from], for a wire dropped there. */
    fun openAddMenu(world: Offset, from: PortKey? = null) {
        if (!editable) return
        if (schema.nodeTypes.isEmpty()) {
            announcement = Texts.graph.announce.noNodeTypes
            return
        }
        contextMenu = null
        addMenu = AddMenu(world, viewport.worldToView(world), from)
        announcement = if (from == null) Texts.graph.announce.addNode else Texts.graph.announce.addNodeFor(port = portName(from))
    }

    /** Adds a node of [type] where [menu] was opened, connected to its wire if it came from one. */
    fun addFromMenu(type: NodeType, menu: AddMenu) {
        addMenu = null
        if (!editable) return
        val id = graph.newNodeId(type.id.filter { it.isLetterOrDigit() }.trimEnd { it.isDigit() }.ifEmpty { "n" })
        val probe = schema.newNode(type.id, id, GraphPoint.Zero)
        val from = menu.from
        val fromType = from?.let { graph.port(it.ref, it.direction)?.type }
        // A node made for a wire puts its matching port at the drop point.
        val port = if (from == null || fromType == null) null else {
            val t = schema.portType(fromType)
            if (from.direction == PortDirection.Output) probe.inputs.firstOrNull { schema.compatible(t, schema.portType(it.type)) }?.let { PortKey(PortRef(id, it.id), PortDirection.Input) }
            else probe.outputs.firstOrNull { schema.compatible(schema.portType(it.type), t) }?.let { PortKey(PortRef(id, it.id), PortDirection.Output) }
        }
        val offset = port?.let { GraphGeometry(Graph(listOf(probe)), schema, indexed = false).portCenter(it) } ?: Offset.Zero
        var p = menu.world - offset
        if (snapToGrid) p = Offset(snap(p.x), snap(p.y))
        val node = probe.copy(position = GraphPoint(p.x, p.y))
        val add = GraphEdit.AddNode(node)
        val wire = if (from != null && port != null) connectEdit(from, port, graph.apply(add)) else null
        val added = if (wire == null) Texts.graph.announce.added(title = node.title)
        else Texts.graph.announce.addedConnected(title = node.title, port = portName(from!!))
        emit(if (wire == null) add else GraphEdit.Batch(listOf(add, wire)), added)
        selection.set(nodes = setOf(id))
        focusNode = id
        focusFrame = null
        entered = false
        runCatching { canvasRequester.requestFocus() }
    }

    private fun windowDp(view: Offset): DpOffset {
        val c = coordinates
        val px = view * density
        val w = if (c != null && c.isAttached) c.localToWindow(px) else px
        return DpOffset((w.x / density).dp, (w.y / density).dp)
    }

    /** Opens the context menu for the selection, a wire or a frame at [view] (dp in the editor). */
    private fun openContext(target: (DpOffset) -> ContextTarget, view: Offset) {
        addMenu = null
        contextMenu = target(windowDp(view))
    }

    /** The Menu key or Shift+F10: the menu of what the cursor is on, or the add-node menu. */
    private fun contextKey() {
        val geo = geometry
        val frame = focusFrame?.let { graph.frame(it) }
        val node = focusNode?.let { graph.node(it) }
        when {
            frame != null -> openContext({ ContextTarget.Frame(frame.id, it) }, viewport.worldToView(geo.frameHeader(frame).bottomLeft))
            node != null || selection.nodes.isNotEmpty() -> {
                val n = node ?: graph.node(selection.nodes.first())!!
                if (selection.nodes.isEmpty()) selection.set(nodes = setOf(n.id))
                openContext({ ContextTarget.Nodes(it) }, viewport.worldToView(geo.nodeBounds(n).topRight))
            }
            selection.connections.size == 1 -> {
                val c = graph.connection(selection.connections.first()) ?: return
                val mid = geo.wire(c)?.point(0.5f) ?: return
                openContext({ ContextTarget.Wire(c.id, it) }, viewport.worldToView(mid))
            }
            else -> openAddMenu(viewport.visibleWorld.center)
        }
    }

    // ------------------------------------------------------------------ keys

    /** Key handling of the canvas (after any focused field had its chance). */
    fun onKey(e: KeyEvent): Boolean {
        if (!enabled) return false
        if (fieldsFocused) {
            if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) {
                leaveFields()
                return true
            }
            return false
        }
        if (e.key == Key.Spacebar && !entered && connect == null) {
            if (e.type == KeyEventType.KeyDown) {
                if (!spaceHeld) {
                    spaceHeld = true
                    spacePanned = false
                }
            } else if (e.type == KeyEventType.KeyUp) {
                spaceHeld = false
                if (!spacePanned) toggleFocused()
            }
            return true
        }
        if (e.type != KeyEventType.KeyDown) return false
        if (drag != null && e.key == Key.Escape) {
            cancelDrag()
            return true
        }
        connect?.let { return connectKey(e, it) }
        if (entered) return enteredKey(e)
        return canvasKey(e)
    }

    private fun isPrimary(e: KeyEvent): Boolean = if (onMac) e.isMetaPressed else e.isCtrlPressed

    /** Windows reports AltGr as Ctrl with Alt. What types a sign with them (ź is AltGr+X on a Polish keyboard) is no shortcut. */
    private fun typesWithAltGr(e: KeyEvent): Boolean = onWindows && e.isCtrlPressed && e.isAltPressed &&
        e.utf16CodePoint.let { it != CHAR_UNDEFINED.code && !Character.isISOControl(it) }

    private fun direction(key: Key): Pair<Int, Int>? = when (key) {
        Key.DirectionLeft -> -1 to 0
        Key.DirectionRight -> 1 to 0
        Key.DirectionUp -> 0 to -1
        Key.DirectionDown -> 0 to 1
        else -> null
    }

    private fun selectedOrNot(name: String, on: Boolean): String =
        if (on) Texts.graph.announce.selected(name = name) else Texts.graph.announce.notSelected(name = name)

    private fun toggleFocused() {
        focusFrame?.let { id ->
            if (graph.frame(id) == null) return
            val on = id !in selection.frames
            selection.frames = if (on) selection.frames + id else selection.frames - id
            announcement = selectedOrNot(frameName(id), on)
            return
        }
        val id = focusNode ?: return
        if (graph.node(id) == null) return
        val on = id !in selection.nodes
        selection.nodes = if (on) selection.nodes + id else selection.nodes - id
        announcement = selectedOrNot(nodeName(id), on)
    }

    /** Commands that work wherever the cursor is (shortcuts with the primary modifier, and a few letters). */
    private fun commandKey(e: KeyEvent): Boolean {
        if (typesWithAltGr(e)) return false
        val primary = isPrimary(e)
        when {
            primary && e.key == Key.Z -> if (e.isShiftPressed) redo() else undo()
            (primary || e.isCtrlPressed) && e.key == Key.Y -> redo()
            primary && e.key == Key.C -> copy()
            primary && e.key == Key.X -> cut()
            primary && e.key == Key.V -> paste()
            primary && e.key == Key.D -> duplicate()
            primary && e.key == Key.G -> frameSelection()
            primary && e.key == Key.A -> selectAll()
            primary -> return false
            e.key == Key.Menu || (e.key == Key.F10 && e.isShiftPressed) -> contextKey()
            e.key == Key.A && e.isShiftPressed && !e.isAltPressed -> openAddMenu(
                focusNode?.let { graph.node(it) }?.let { geometry.nodeBounds(it).topRight + Offset(GraphEditorSpec.GridStep.value * 2, 0f) }
                    ?: viewport.visibleWorld.center,
            )
            e.key == Key.F && !e.isShiftPressed && !e.isAltPressed -> fit(all = false)
            e.key == Key.One && e.isShiftPressed -> fit(all = true)
            else -> return false
        }
        return true
    }

    private fun canvasKey(e: KeyEvent): Boolean {
        if (commandKey(e)) return true
        val dir = direction(e.key)
        val frame = focusFrame?.let { graph.frame(it) }
        when {
            dir != null && e.isAltPressed && frame != null && isPrimary(e) -> resizeFrameKey(frame, dir.first, dir.second)
            dir != null && e.isAltPressed && frame != null -> {
                if (!editable) return true
                val frames = if (frame.id in selection.frames) selection.frames else setOf(frame.id)
                val nodes = if (frame.id in selection.frames) selection.nodes else emptySet()
                keyMove(moveSet(nodes, frames), frames, Offset(frame.position.x, frame.position.y), dir.first, dir.second, e.isShiftPressed)
            }
            dir != null && e.isAltPressed -> {
                val n = startNode() ?: return true
                if (focusNode == null) focusOn(n.id, select = true)
                if (!editable) return true
                val inSelection = n.id in selection.nodes
                val frames = if (inSelection) selection.frames else emptySet()
                val ids = moveSet(if (inSelection) selection.nodes else setOf(n.id), frames)
                keyMove(ids, frames, Offset(n.position.x, n.position.y), dir.first, dir.second, e.isShiftPressed)
            }
            dir != null -> {
                val select = !isPrimary(e)
                val from = startStop() ?: return true
                val target = if (focusNode == null && focusFrame == null) from else neighbour(from, dir.first, dir.second) ?: from
                if (target.nodeId != null) {
                    focusOn(target.nodeId, select)
                    announcement = nodeName(target.nodeId)
                } else if (target.frameId != null) {
                    focusOnFrame(target.frameId, select)
                }
            }
            (e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.F2) && frame != null -> startRename(frame.id)
            e.key == Key.Enter || e.key == Key.NumPadEnter -> {
                val n = startNode() ?: return true
                enterNode(n.id)
            }
            e.key == Key.Delete || e.key == Key.Backspace -> deleteSelection()
            e.key == Key.Escape -> {
                if (selection.isEmpty) return false
                selection.clear()
                announcement = Texts.graph.announce.selectionCleared
            }
            e.key == Key.Equals || e.key == Key.Plus || e.key == Key.NumPadAdd -> zoomIn()
            e.key == Key.Minus || e.key == Key.NumPadSubtract -> zoomOut()
            e.key == Key.Zero || e.key == Key.NumPad0 -> zoomKey(null)
            else -> return false
        }
        return true
    }

    /** Primary+Alt+arrow on a frame: moves its right or bottom edge one grid step. */
    private fun resizeFrameKey(f: GraphFrame, dx: Int, dy: Int) {
        if (!editable) return
        val min = GraphEditorSpec.FrameMinSize.value
        val right = f.position.x + f.width
        val bottom = f.position.y + f.height
        val newRight = if (dx == 0) right else if (snapToGrid) nextLine(right, dx, step) else right + dx * step
        val newBottom = if (dy == 0) bottom else if (snapToGrid) nextLine(bottom, dy, step) else bottom + dy * step
        val w = max(min, newRight - f.position.x)
        val h = max(min, newBottom - f.position.y)
        if (w == f.width && h == f.height) return
        val size = Texts.graph.announce.frameSize(name = frameName(f.id), width = round(w).toInt(), height = round(h).toInt())
        emit(GraphEdit.SetFrameBounds(f.id, f.position, w, h), size)
    }

    private fun enteredKey(e: KeyEvent): Boolean {
        val n = focusNode?.let { graph.node(it) } ?: run { entered = false; return false }
        val items = items(n)
        if (e.key == Key.Escape) {
            leaveNode()
            return true
        }
        if (isPrimary(e) && (e.key == Key.Z || e.key == Key.Y)) return commandKey(e)
        if (items.isEmpty()) return e.key != Key.Tab
        fun go(i: Int) {
            item = (i + items.size) % items.size
            if (items[item] == NodeItem.Fields) enterFields() else announcement = describeItem(n, item)
        }
        val current = items.getOrNull(item)
        when (e.key) {
            Key.DirectionDown -> go(item + 1)
            Key.DirectionUp -> go(item - 1)
            Key.Tab -> go(if (e.isShiftPressed) item - 1 else item + 1)
            Key.DirectionLeft, Key.DirectionRight -> {
                val want = if (e.key == Key.DirectionLeft) PortDirection.Input else PortDirection.Output
                val key = (current as? NodeItem.Port)?.key ?: return true
                if (key.direction == want) return true
                val row = (if (key.direction == PortDirection.Input) n.inputs else n.outputs).indexOfFirst { it.id == key.ref.portId }
                val side = if (want == PortDirection.Input) n.inputs else n.outputs
                if (side.isEmpty()) return true
                val target = side[row.coerceAtMost(side.lastIndex)]
                go(items.indexOf(NodeItem.Port(PortKey(PortRef(n.id, target.id), want))))
            }
            Key.Enter, Key.NumPadEnter -> when (current) {
                is NodeItem.Port -> startConnect(current.key)
                NodeItem.Fields -> enterFields()
                null -> {}
            }
            Key.Delete, Key.Backspace -> {
                val key = (current as? NodeItem.Port)?.key ?: return true
                if (!editable) return true
                val wires = if (key.direction == PortDirection.Input) graph.connectionsInto(key.ref) else graph.connectionsFrom(key.ref)
                if (wires.isEmpty()) {
                    announcement = Texts.graph.announce.portNotConnected(port = portName(key))
                } else {
                    emit(GraphEdit.RemoveConnections(wires.mapTo(LinkedHashSet()) { it.id }), Texts.graph.announce.disconnected(port = portName(key)))
                }
            }
            else -> return false
        }
        return true
    }

    private fun connectKey(e: KeyEvent, k: KeyConnect): Boolean {
        fun go(i: Int) {
            val next = k.copy(index = (i + k.candidates.size) % k.candidates.size)
            connect = next
            announcement = Texts.graph.announce.candidate(port = portName(next.target!!), index = next.index + 1, count = next.candidates.size)
            reveal(next.target!!.ref.nodeId)
        }
        when (e.key) {
            Key.DirectionRight, Key.DirectionDown, Key.Tab -> go(if (e.key == Key.Tab && e.isShiftPressed) k.index - 1 else k.index + 1)
            Key.DirectionLeft, Key.DirectionUp -> go(k.index - 1)
            Key.Enter, Key.NumPadEnter -> {
                connect = null
                k.target?.let { connect(k.from, it) }
                k.from.ref.nodeId.let { reveal(it) }
            }
            Key.Escape -> {
                connect = null
                announcement = Texts.graph.announce.connectionCancelled
            }
            else -> return false
        }
        return true
    }

    // ------------------------------------------------------------------ pointer

    private fun toWorld(px: Offset): Offset = viewport.viewToWorld(px / density)

    fun cancelDrag() {
        val d = drag ?: return
        if (d is GraphDrag.Marquee) selection.nodes = d.base
        drag = null
        gesture++
        announcement = Texts.graph.announce.cancelled
    }

    fun hover(px: Offset?) {
        if (px == null || !enabled) {
            hoverNode = null; hoverPort = null; hoverWire = null; hoverFrameEdge = null
            pointerWorld = null
            return
        }
        val w = toWorld(px)
        pointerWorld = w
        val geo = geometry
        val port = if (editable) geo.portAt(w, GraphEditorSpec.PortHitSize.value / 2 / viewport.zoom) else null
        hoverPort = port
        hoverNode = port?.ref?.nodeId ?: geo.nodeAt(w)?.id
        hoverWire = if (port == null && hoverNode == null) geo.wireAt(w, GraphEditorSpec.WireHitTolerance.value / viewport.zoom)?.id else null
        hoverFrameEdge = if (editable && port == null && hoverNode == null && hoverWire == null) {
            geo.frameEdgeAt(w, GraphEditorSpec.FrameEdgeTolerance.value / viewport.zoom)?.second
        } else null
    }

    fun onScroll(e: PointerEvent) {
        val ch = e.changes.firstOrNull() ?: return
        val d = ch.scrollDelta
        if (d == Offset.Zero) return
        val mods = e.keyboardModifiers
        if (mods.isCtrlPressed || mods.isMetaPressed) {
            viewport.zoomBy(2f.pow(-d.y * GraphEditorSpec.ZOOM_WHEEL_PER_UNIT), ch.position / density)
        } else {
            val delta = if (mods.isShiftPressed && d.x == 0f) Offset(d.y, 0f) else d
            viewport.panBy(-delta * GraphEditorSpec.ScrollPanPerUnit.value)
        }
        ch.consume()
    }

    /** A secondary press at [px]: the context menu of what is under it, or the add-node menu on empty canvas. */
    private fun secondaryPress(px: Offset) {
        val w = toWorld(px)
        val view = px / density
        val geo = geometry
        val node = geo.portAt(w, GraphEditorSpec.PortHitSize.value / 2 / viewport.zoom)?.let { graph.node(it.ref.nodeId) } ?: geo.nodeAt(w)
        val wire = if (node == null) geo.wireAt(w, GraphEditorSpec.WireHitTolerance.value / viewport.zoom) else null
        val frame = if (node == null && wire == null) geo.frameHeaderAt(w) else null
        when {
            node != null -> {
                if (node.id !in selection.nodes) selection.set(nodes = setOf(node.id))
                focusNode = node.id
                focusFrame = null
                openContext({ ContextTarget.Nodes(it) }, view)
            }
            wire != null -> {
                selection.set(connections = setOf(wire.id))
                openContext({ ContextTarget.Wire(wire.id, it) }, view)
            }
            frame != null -> {
                if (frame.id !in selection.frames) selection.set(frames = setOf(frame.id))
                focusFrame = frame.id
                focusNode = null
                openContext({ ContextTarget.Frame(frame.id, it) }, view)
            }
            else -> openAddMenu(w)
        }
    }

    /** One press-to-release gesture that started with [down] (not consumed by a node's field). */
    suspend fun AwaitPointerEventScope.gesture(down: PointerEvent) {
        val token = ++gesture
        val first = down.changes.first()
        val start = first.position
        val startWorld = toWorld(start)
        val mods = down.keyboardModifiers
        val additive = mods.isShiftPressed || (if (BtPlatform.isMac) mods.isMetaPressed else mods.isCtrlPressed)
        val buttons = down.buttons
        val slop = GraphEditorSpec.DragSlop.value * density
        runCatching { canvasRequester.requestFocus() }
        if (entered && connect == null) entered = false
        connect = null

        if (buttons.isSecondaryPressed && enabled) {
            first.consume()
            secondaryPress(start)
            while (true) {
                val e = awaitPointerEvent()
                e.changes.forEach { it.consume() }
                if (e.changes.none { it.pressed }) return
            }
        }

        // What the press is on.
        // A touch or pen press has no buttons: it counts as the primary one.
        val primary = buttons.isPrimaryPressed || first.type == PointerType.Touch || first.type == PointerType.Stylus
        val pan = buttons.isTertiaryPressed || (primary && spaceHeld)
        if (!pan && !primary) return
        val geo = geometry
        val zoom = viewport.zoom
        val port = if (pan || !editable) null else geo.portAt(startWorld, GraphEditorSpec.PortHitSize.value / 2 / zoom)
        val node = if (pan || port != null) null else geo.nodeAt(startWorld)
        val wire = if (pan || port != null || node != null) null else geo.wireAt(startWorld, GraphEditorSpec.WireHitTolerance.value / zoom)
        val edge = if (pan || port != null || node != null || wire != null || !editable) null else geo.frameEdgeAt(startWorld, GraphEditorSpec.FrameEdgeTolerance.value / zoom)
        val frame = if (pan || port != null || node != null || wire != null || edge != null) null else geo.frameHeaderAt(startWorld)

        when {
            node != null -> {
                focusNode = node.id
                focusFrame = null
                if (additive) {
                    val on = node.id !in selection.nodes
                    selection.nodes = if (on) selection.nodes + node.id else selection.nodes - node.id
                } else if (node.id !in selection.nodes) {
                    selection.set(nodes = setOf(node.id))
                }
            }
            wire != null -> {
                if (additive) {
                    selection.connections = if (wire.id in selection.connections) selection.connections - wire.id else selection.connections + wire.id
                } else {
                    selection.set(connections = setOf(wire.id))
                }
            }
            frame != null || edge != null -> {
                val f = frame ?: edge!!.first
                focusFrame = f.id
                focusNode = null
                if (additive) {
                    val on = f.id !in selection.frames
                    selection.frames = if (on) selection.frames + f.id else selection.frames - f.id
                } else if (f.id !in selection.frames) {
                    selection.set(frames = setOf(f.id))
                }
            }
        }
        first.consume()

        var started = false
        var last = start
        while (true) {
            val e = awaitPointerEvent()
            if (gesture != token) {
                // Cancelled with Esc: swallow the rest of the gesture.
                if (e.changes.none { it.pressed }) return
                e.changes.forEach { it.consume() }
                continue
            }
            // Two fingers: pinch to zoom and pan, whatever the press started.
            if (e.changes.count { it.pressed } >= 2) {
                if (drag !is GraphDrag.Pan) {
                    if (drag is GraphDrag.Marquee) selection.nodes = (drag as GraphDrag.Marquee).base
                    drag = GraphDrag.Pan
                }
                val z = e.calculateZoom()
                val panBy = e.calculatePan()
                val centroid = e.calculateCentroid(useCurrent = true)
                if (z != 1f && centroid != Offset.Unspecified) viewport.zoomBy(z, centroid / density)
                viewport.panBy(panBy / density)
                started = true
                e.changes.forEach { it.consume() }
                continue
            }
            val ch = e.changes.firstOrNull { it.id == first.id } ?: e.changes.first()
            if (!ch.pressed || e.type == PointerEventType.Release) {
                if (started) finishDrag(toWorld(ch.position)) else click(node, wire, frame, additive, port, pan, ch.uptimeMillis, viewConfiguration.doubleTapTimeoutMillis)
                drag = null
                ch.consume()
                return
            }
            val pos = ch.position
            if (!started && (pos - start).getDistance() > slop) {
                started = true
                drag = when {
                    pan -> GraphDrag.Pan
                    port != null -> {
                        hoverPort = null
                        wireDrag(port, toWorld(pos))
                    }
                    node != null -> if (editable && node.id in selection.nodes) {
                        GraphDrag.Move(moveSet(selection.nodes, selection.frames), selection.frames, Offset.Zero, Offset(node.position.x, node.position.y))
                    } else null
                    wire != null -> null
                    edge != null -> geo.frameBounds(edge.first).let { GraphDrag.Resize(edge.first.id, edge.second, it, it) }
                    frame != null -> if (!editable) null else {
                        val frames = if (frame.id in selection.frames) selection.frames else setOf(frame.id)
                        val nodes = if (frame.id in selection.frames) selection.nodes else emptySet()
                        GraphDrag.Move(moveSet(nodes, frames), frames, Offset.Zero, Offset(frame.position.x, frame.position.y))
                    }
                    else -> GraphDrag.Marquee(startWorld, startWorld, additive, if (additive) selection.nodes else emptySet())
                }
                if (drag is GraphDrag.Marquee && !additive) {
                    selection.connections = emptySet()
                    selection.frames = emptySet()
                }
            }
            if (started) {
                // Holding Alt while dragging inverts snapping.
                val snapping = snapToGrid != e.keyboardModifiers.isAltPressed
                when (val d = drag) {
                    GraphDrag.Pan -> {
                        viewport.panBy((pos - last) / density)
                        spacePanned = true
                    }
                    is GraphDrag.Move -> drag = d.copy(delta = snapDelta(d.anchor, toWorld(pos) - startWorld, snapping))
                    is GraphDrag.Wire -> {
                        val w = toWorld(pos)
                        val hit = geometry.portAt(w, GraphEditorSpec.PortHitSize.value / 2 / viewport.zoom)
                        drag = d.copy(pointer = w, target = hit?.takeIf { it in d.candidates || (d.regrab != null && it == PortKey(d.regrab.to, PortDirection.Input)) })
                    }
                    is GraphDrag.Marquee -> {
                        val w = toWorld(pos)
                        drag = d.copy(end = w)
                        val inside = geometry.nodesIn(Rect(d.start, w).normalized())
                        selection.nodes = if (d.additive) d.base + inside else inside
                    }
                    is GraphDrag.Resize -> drag = d.copy(rect = resized(d, toWorld(pos) - startWorld, snapping))
                    null -> {}
                }
            }
            last = pos
            ch.consume()
        }
    }

    /** The drag that starts from [port]: a new wire, or the wire of a connected input picked up from its end. */
    private fun wireDrag(port: PortKey, pointer: Offset): GraphDrag.Wire {
        val existing = if (port.direction == PortDirection.Input) graph.connectionsInto(port.ref).lastOrNull() else null
        if (existing == null) return GraphDrag.Wire(port, pointer, null, candidatesFor(port).toSet())
        val base = graph.apply(GraphEdit.RemoveConnections(setOf(existing.id)))
        val from = PortKey(existing.from, PortDirection.Output)
        announcement = Texts.graph.announce.movingConnection(port = portName(from))
        return GraphDrag.Wire(from, pointer, null, candidatesFor(from, base).toSet(), existing, base)
    }

    /** [d]'s box with its edges moved by [delta], snapped when [snapping], never below the minimum size. */
    private fun resized(d: GraphDrag.Resize, delta: Offset, snapping: Boolean): Rect {
        val min = GraphEditorSpec.FrameMinSize.value
        fun s(v: Float) = if (snapping) snap(v) else v
        var l = d.start.left
        var t = d.start.top
        var r = d.start.right
        var b = d.start.bottom
        if (d.edges.left) l = minOf(s(l + delta.x), r - min)
        if (d.edges.right) r = maxOf(s(r + delta.x), l + min)
        if (d.edges.top) t = minOf(s(t + delta.y), b - min)
        if (d.edges.bottom) b = maxOf(s(b + delta.y), t + min)
        return Rect(l, t, r, b)
    }

    private fun click(
        node: GraphNode?,
        wire: GraphConnection?,
        frame: GraphFrame?,
        additive: Boolean,
        port: PortKey?,
        pan: Boolean,
        time: Long,
        doubleClickMillis: Long,
    ) {
        if (pan) return
        when {
            port != null -> {
                focusNode = port.ref.nodeId
                focusFrame = null
                if (port.ref.nodeId !in selection.nodes && !additive) selection.set(nodes = setOf(port.ref.nodeId))
            }
            node != null -> if (!additive && selection.nodes != setOf(node.id)) selection.set(nodes = setOf(node.id))
            wire != null -> {}
            frame != null -> {
                if (!additive && selection.frames != setOf(frame.id)) selection.set(frames = setOf(frame.id))
                val prev = lastClick
                if (prev != null && prev.first == frame.id && time - prev.second <= doubleClickMillis) {
                    lastClick = null
                    startRename(frame.id)
                    return
                }
                lastClick = frame.id to time
                return
            }
            !additive -> selection.clear()
        }
        lastClick = null
    }

    private fun finishDrag(world: Offset) {
        when (val d = drag) {
            is GraphDrag.Move -> {
                if (!editable) return
                val e = moveEdit(d.ids, d.frames, d.delta) ?: return
                emit(e, moveAnnouncement(d.ids, d.frames))
            }
            is GraphDrag.Wire -> {
                val t = d.target
                val regrab = d.regrab
                when {
                    regrab != null -> {
                        val back = PortKey(regrab.to, PortDirection.Input)
                        when {
                            t == back -> announcement = Texts.graph.announce.connectionKept
                            t != null -> {
                                val e = connectEdit(d.from, t, d.base!!, regrab.id) ?: return
                                val moved = Texts.graph.announce.movedConnection(port = portName(t))
                                emit(GraphEdit.Batch(listOf(GraphEdit.RemoveConnections(setOf(regrab.id)), e)), moved)
                            }
                            onCanvas(world) -> emit(GraphEdit.RemoveConnections(setOf(regrab.id)), Texts.graph.announce.disconnected(port = portName(back)))
                        }
                    }
                    t != null -> connect(d.from, t)
                    onCanvas(world) -> {
                        val hook = onWireDroppedOnCanvas
                        if (hook != null) hook(d.from, GraphPoint(world.x, world.y)) else openAddMenu(world, d.from)
                    }
                }
            }
            is GraphDrag.Marquee -> announcement = Texts.graph.announce.selectedNodes(selection.nodes.size)
            is GraphDrag.Resize -> {
                val r = d.rect
                if (r != d.start && editable) {
                    val resized = Texts.graph.announce.resized(name = frameName(d.frameId))
                    emit(GraphEdit.SetFrameBounds(d.frameId, GraphPoint(r.left, r.top), r.width, r.height), resized)
                }
            }
            else -> {}
        }
    }

    /** Whether [world] is empty canvas: on no node and no port handle (handles stick out of their node). */
    private fun onCanvas(world: Offset): Boolean =
        geometry.nodeAt(world) == null && geometry.portAt(world, GraphEditorSpec.PortHitSize.value / 2 / viewport.zoom) == null

    private companion object {
        /** A coordinate this close to a grid line (in grid steps) counts as on it. */
        const val SNAP_EPSILON = 1e-3f
    }
}

private fun Rect.normalized(): Rect = Rect(minOf(left, right), minOf(top, bottom), maxOf(left, right), maxOf(top, bottom))
