package org.boxtheta.ui.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import org.boxtheta.ui.components.EmptyState
import org.boxtheta.ui.components.primitives.BtStates
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtLanguage
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.btFocusRingVisible
import org.boxtheta.ui.theme.drawInsetRing
import java.awt.Cursor
import kotlin.math.ceil
import kotlin.math.floor

/** GraphEditor words and defaults. */
public object GraphEditorDefaults {
    /** The accessible name of the canvas when none is given. */
    public val LABEL: String get() = Texts.graph.label
    /** The title of a new comment frame. */
    public val FRAME_TITLE: String get() = Texts.graph.newFrameTitle
    internal val EMPTY_TITLE: String get() = Texts.graph.emptyTitle
    internal val EMPTY_TEXT: String get() = Texts.graph.emptyText
}

/**
 * A node-based graph editor for visual scripting (controlled): the application owns [graph] and receives every
 * change as a [GraphEdit] through [onEdit]. It applies the edit (`graph = graph.apply(edit)`), changes it, or
 * ignores it to refuse it; nothing changes on screen until a new [graph] comes back. [schema] gives port and node
 * types and the connection rules. [viewport] (pan and zoom) and [selection] are hoistable state.
 *
 * The canvas is one Tab stop named [label]. Pointer: drag the background (middle button, or Space+drag) or
 * scroll to pan; Ctrl/Cmd+wheel or pinch to zoom around the pointer; drag a node to move it (with the
 * selection), drag from a port to a compatible port to connect, drag a connected input to move or drop its wire;
 * click or Shift/Cmd+click to select, drag on empty canvas for a marquee; secondary click for the add-node menu
 * or the context menu. Keyboard: see the README. [readOnly] allows looking, selecting, copying and navigating, no
 * edits; [enabled] false dims the editor and takes it out of the Tab order.
 *
 * [history]: with a [GraphHistory] the app records into (see its documentation), Cmd/Ctrl+Z and the redo keys
 * work; without one they do nothing. [snapToGrid] puts dragged and keyboard-moved nodes and frames on the grid
 * (Alt while dragging inverts it). [minimap] shows an overview in the bottom-left corner.
 *
 * A wire dropped on empty canvas opens the add-node menu with the node types that can take it; with
 * [onWireDroppedOnCanvas] the app gets the port and the drop point (world) instead. [nodeContent] draws the
 * fields of a node (default: [GraphNodeFields], one control per [NodeField] of its type).
 */
@Composable
public fun GraphEditor(
    graph: Graph,
    onEdit: (GraphEdit) -> Unit,
    modifier: Modifier = Modifier,
    schema: GraphSchema = GraphSchema.Default,
    label: String = GraphEditorDefaults.LABEL,
    viewport: GraphViewport = rememberGraphViewport(),
    selection: GraphSelection = rememberGraphSelection(),
    enabled: Boolean = true,
    readOnly: Boolean = false,
    onWireDroppedOnCanvas: ((from: PortKey, at: GraphPoint) -> Unit)? = null,
    history: GraphHistory? = null,
    snapToGrid: Boolean = true,
    minimap: Boolean = false,
    nodeContent: (@Composable GraphNodeScope.() -> Unit)? = null,
) {
    GraphEditorImpl(
        graph, onEdit, modifier, schema, label, viewport, selection, enabled, readOnly, onWireDroppedOnCanvas,
        snapToGrid, minimap, nodeContent,
        onUndo = history?.let { h -> { h.undo()?.let { onEdit(it); true } ?: false } },
        onRedo = history?.let { h -> { h.redo()?.let { onEdit(it); true } ?: false } },
        seal = { history?.seal() },
        menuRequest = null,
    )
}

/**
 * The default mode: the editor on a [GraphEditorState] that owns the graph, applies every edit itself (through
 * its filter) and keeps the undo history. Otherwise as the controlled overload.
 */
@Composable
public fun GraphEditor(
    state: GraphEditorState,
    modifier: Modifier = Modifier,
    label: String = GraphEditorDefaults.LABEL,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    onWireDroppedOnCanvas: ((from: PortKey, at: GraphPoint) -> Unit)? = null,
    snapToGrid: Boolean = true,
    minimap: Boolean = false,
    nodeContent: (@Composable GraphNodeScope.() -> Unit)? = null,
) {
    GraphEditorImpl(
        state.graph, { state.apply(it) }, modifier, state.schema, label, state.viewport, state.selection, enabled, readOnly,
        onWireDroppedOnCanvas, snapToGrid, minimap, nodeContent,
        onUndo = { state.undo() },
        onRedo = { state.redo() },
        seal = { state.history.seal() },
        menuRequest = state,
    )
}

@Composable
private fun GraphEditorImpl(
    graph: Graph,
    onEdit: (GraphEdit) -> Unit,
    modifier: Modifier,
    schema: GraphSchema,
    label: String,
    viewport: GraphViewport,
    selection: GraphSelection,
    enabled: Boolean,
    readOnly: Boolean,
    onWireDroppedOnCanvas: ((from: PortKey, at: GraphPoint) -> Unit)?,
    snapToGrid: Boolean,
    minimap: Boolean,
    nodeContent: (@Composable GraphNodeScope.() -> Unit)?,
    onUndo: (() -> Boolean)?,
    onRedo: (() -> Boolean)?,
    seal: () -> Unit,
    menuRequest: GraphEditorState?,
) {
    val c = Bt.colors
    val density = LocalDensity.current.density
    val sizes = remember { GraphNodeSizes() }
    val ctl = remember(viewport, selection) { GraphController(viewport, selection, sizes) }
    ctl.graph = graph
    ctl.schema = schema
    ctl.onEdit = onEdit
    ctl.readOnly = readOnly
    ctl.enabled = enabled
    ctl.onWireDroppedOnCanvas = onWireDroppedOnCanvas
    ctl.hasCustomContent = nodeContent != null
    ctl.density = density
    ctl.focusManager = LocalFocusManager.current
    ctl.snapToGrid = snapToGrid
    ctl.onUndo = onUndo
    ctl.onRedo = onRedo
    ctl.sealHistory = seal
    ctl.clipboard = LocalClipboard.current
    ctl.scope = rememberCoroutineScope()
    val index = remember(graph, schema) { GraphIndex(graph, schema) }
    val geometryState = remember(graph, schema, index) {
        derivedStateOf {
            val base = GraphGeometry.of(graph, schema, sizes, index)
            when (val d = ctl.drag) {
                is GraphDrag.Move -> base.dragged(d.ids, d.frames, d.delta, null)
                is GraphDrag.Resize -> base.dragged(emptySet(), emptySet(), Offset.Zero, d.frameId to d.rect)
                else -> base
            }
        }
    }
    ctl.geometryState = geometryState
    LaunchedEffect(graph) {
        ctl.retain(graph)
        sizes.retain(graph.nodes.mapTo(HashSet()) { it.id })
    }
    if (menuRequest != null) {
        val request = menuRequest.addNodeMenuRequest
        LaunchedEffect(request) {
            if (request != null) {
                menuRequest.addNodeMenuRequest = null
                ctl.openAddMenu(Offset(request.x, request.y))
            }
        }
    }
    // Its descriptions are words, so another language makes new ones.
    val links = remember(graph, BtLanguage.current) { GraphLinks(graph) }

    // Culling: the nodes near the view are composed (in chunks, so panning rarely changes the set), plus the
    // focused node, nodes being dragged and the node a keyboard connection points at. Below the level-of-detail
    // zoom nothing is composed but a node whose fields have focus: the rest are drawn.
    val composed by remember(graph, schema) {
        derivedStateOf {
            if (ctl.lod) {
                val f = ctl.focusNode
                return@derivedStateOf if (f != null && (ctl.entered || ctl.fieldsFocused)) listOf(f) else emptyList()
            }
            val keep = HashSet<String>(geometryState.value.visible(cullArea(viewport.visibleWorld)).nodeIds)
            ctl.focusNode?.let { keep += it }
            (ctl.drag as? GraphDrag.Move)?.let { keep += it.ids }
            ctl.connect?.target?.let { keep += it.ref.nodeId }
            graph.nodes.filter { it.id in keep }.map { it.id }
        }
    }
    val composedFrames by remember(graph) {
        derivedStateOf {
            val geo = geometryState.value
            val v = cullArea(viewport.visibleWorld)
            graph.frames.filter { it.id == ctl.editingFrame || it.id == ctl.focusFrame || geo.frameBounds(it).overlaps(v) }.map { it.id }
        }
    }

    val summary = Texts.graph.counts.nodes(graph.nodes.size) + ", " +
        Texts.graph.counts.connections(graph.connections.size) +
        (if (graph.frames.isNotEmpty()) ", " + Texts.graph.counts.frames(graph.frames.size) else "") +
        (if (selection.nodes.isNotEmpty()) ", " + Texts.graph.counts.selected(selection.nodes.size) else "")
    val announcement = ctl.announcement
    val canvasSource = remember { MutableInteractionSource() }
    val canvasRing = btFocusRingVisible(ctl.canvasFocused && ctl.focusNode == null && ctl.focusFrame == null)
    val focusColor = c.focus
    val titles = rememberTextMeasurer()
    val type = Bt.type
    val ring = Bt.shadows.focusRing
    val lodStyle = remember(c, schema, type, ring) { LodStyle.of(c, schema, type, ring) }
    val edgeCursor = ctl.hoverFrameEdge?.let { e ->
        PointerIcon(Cursor(when {
            (e.left && e.top) || (e.right && e.bottom) -> Cursor.NW_RESIZE_CURSOR
            (e.right && e.top) || (e.left && e.bottom) -> Cursor.NE_RESIZE_CURSOR
            e.left || e.right -> Cursor.E_RESIZE_CURSOR
            else -> Cursor.N_RESIZE_CURSOR
        }))
    }

    Box(
        modifier
            .alpha(if (enabled) 1f else BtStates.DISABLED_ALPHA)
            .clipToBounds()
            .onSizeChanged { viewport.viewSize = Size(it.width / density, it.height / density) }
            .onGloballyPositioned { ctl.coordinates = it }
            .drawBehind {
                drawRect(c.surfaceSunken)
                drawGrid(viewport, c.line, c.lineStrong)
            }
            .semantics {
                contentDescription = label
                stateDescription = if (announcement.isEmpty()) summary else "$summary. $announcement"
                liveRegion = LiveRegionMode.Polite
                if (!enabled) disabled()
            }
            .focusRequester(ctl.canvasRequester)
            .onFocusChanged {
                ctl.canvasFocused = it.isFocused
                ctl.fieldsFocused = it.hasFocus && !it.isFocused
                if (it.isFocused) seal()
                if (!it.hasFocus && !ctl.refocusing) {
                    ctl.entered = false
                    ctl.connect = null
                }
            }
            .onKeyEvent { ctl.onKey(it) }
            .focusable(enabled, canvasSource)
            // Always there: when it goes while a button is held, Compose takes the press from everything after it.
            .pointerHoverIcon(edgeCursor ?: PointerIcon.Default)
            .pointerInput(ctl, enabled) {
                if (!enabled) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        when (e.type) {
                            PointerEventType.Scroll -> ctl.onScroll(e)
                            PointerEventType.Press -> if (e.changes.none { it.isConsumed }) with(ctl) { gesture(e) } else ctl.hover(null)
                            PointerEventType.Exit -> ctl.hover(null)
                            else -> if (ctl.drag == null) ctl.hover(e.changes.first().position)
                        }
                    }
                }
            },
    ) {
        // Frames, under everything else.
        FrameLayer(composedFrames, graph, ctl)
        // Wires: one Canvas for every wire, under the nodes.
        Spacer(
            Modifier.fillMaxSize().drawBehind {
                val geo = geometryState.value
                val ids = geo.visible(viewport.visibleWorld).connectionIds
                val hidden = (ctl.drag as? GraphDrag.Wire)?.regrab?.id
                drawWires(geo, ids, viewport, WireColors(c, schema), selection.connections, ctl.hoverWire, hidden)
            },
        )
        // Zoomed out: nodes drawn in a simplified level of detail.
        if (ctl.lod) {
            Spacer(
                Modifier.fillMaxSize().drawBehind {
                    val geo = geometryState.value
                    drawLodNodes(geo, geo.visible(viewport.visibleWorld).nodeIds, composed.toSet(), viewport, ctl, lodStyle, titles)
                },
            )
        }
        NodeLayer(composed, graph, links, ctl, readOnly || !enabled, nodeContent)
        // The wire being made and the marquee, over the nodes.
        Spacer(
            Modifier.fillMaxSize().drawBehind {
                val geo = geometryState.value
                val colors = WireColors(c, schema)
                when (val d = ctl.drag) {
                    is GraphDrag.Wire -> {
                        val from = geo.portCenter(d.from) ?: return@drawBehind
                        val to = d.target?.let { geo.portCenter(it) } ?: d.pointer
                        val type = graph.port(d.from.ref, d.from.direction)?.type ?: return@drawBehind
                        drawPreviewWire(d.from, from, to, d.target != null, colors.of(type), viewport)
                    }
                    is GraphDrag.Marquee -> drawMarquee(Rect(d.start, d.end), viewport, c.signalSoft, c.signal, BtStroke.strokeHairline.toPx())
                    else -> {}
                }
                val k = ctl.connect
                val target = k?.target
                if (k != null && target != null) {
                    val from = geo.portCenter(k.from)
                    val to = geo.portCenter(target)
                    val type = graph.port(k.from.ref, k.from.direction)?.type
                    if (from != null && to != null && type != null) drawPreviewWire(k.from, from, to, true, colors.of(type), viewport)
                }
            }.then(if (canvasRing) Modifier.drawInsetRing(focusColor, BtRadius.radius0) else Modifier),
        )
        if (minimap) GraphMinimap(ctl, geometryState, Modifier.align(Alignment.BottomStart).padding(BtSpace.space3))
        ZoomControls(ctl, Modifier.align(Alignment.BottomEnd).padding(BtSpace.space3))
        if (graph.nodes.isEmpty() && graph.frames.isEmpty()) {
            Box(Modifier.align(Alignment.Center).widthIn(max = GraphEditorSpec.EmptyStateMaxWidth).padding(BtSpace.space4)) {
                EmptyState(GraphEditorDefaults.EMPTY_TITLE) { BtText(GraphEditorDefaults.EMPTY_TEXT) }
            }
        }
        ctl.addMenu?.let { menu -> key(menu) { GraphAddNodeMenu(ctl, menu) } }
        ctl.contextMenu?.let { target -> GraphContextMenu(ctl, target) }
    }
}

/** The world area whose nodes are composed: the view plus a margin, rounded out to whole chunks. */
private fun cullArea(v: Rect): Rect {
    val chunk = GraphEditorSpec.CULL_CHUNK
    val margin = GraphEditorSpec.CULL_MARGIN
    return Rect(
        floor((v.left - margin) / chunk) * chunk, floor((v.top - margin) / chunk) * chunk,
        ceil((v.right + margin) / chunk) * chunk, ceil((v.bottom + margin) / chunk) * chunk,
    )
}

/**
 * The nodes in [ids], each measured once at its world size and placed at its view position with a layer that
 * scales it by the zoom: panning and zooming re-place and re-scale, they do not recompose or re-measure.
 */
@Composable
private fun NodeLayer(
    ids: List<String>,
    graph: Graph,
    links: GraphLinks,
    ctl: GraphController,
    readOnly: Boolean,
    nodeContent: (@Composable GraphNodeScope.() -> Unit)?,
) {
    Layout(
        content = {
            for (id in ids) {
                key(id) {
                    val n = graph.node(id)
                    if (n != null) GraphNodeView(n, links.of(id), ctl, readOnly, nodeContent, Modifier.layoutId(id))
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val overhang = NodeOverhang.toPx()
        val geo0 = ctl.geometry
        val placed = measurables.map { m ->
            val id = m.layoutId as String
            val w = (graph.node(id)?.let { geo0.nodeWidth(it) } ?: GraphEditorSpec.NodeWidth.value) * density + overhang * 2
            id to m.measure(Constraints.fixedWidth(kotlin.math.ceil(w).toInt()))
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            val geo = ctl.geometry
            val zoom = ctl.viewport.zoom
            val pan = ctl.viewport.pan
            for ((id, p) in placed) {
                val n = geo.graph.node(id) ?: continue
                val pos = geo.position(n)
                val x = (pos.x * zoom + pan.x) * density - overhang * zoom
                val y = (pos.y * zoom + pan.y) * density
                val ix = floor(x).toInt()
                val iy = floor(y).toInt()
                p.placeWithLayer(ix, iy) {
                    translationX = x - ix
                    translationY = y - iy
                    scaleX = zoom
                    scaleY = zoom
                    transformOrigin = TransformOrigin(0f, 0f)
                }
            }
        }
    }
}

/** The composed frames in [ids], placed like nodes (world size, scaled by a layer). */
@Composable
private fun FrameLayer(ids: List<String>, graph: Graph, ctl: GraphController) {
    Layout(
        content = {
            for (id in ids) {
                key(id) {
                    val f = graph.frame(id)
                    if (f != null) GraphFrameView(f, ctl, Modifier.layoutId(id))
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val geo0 = ctl.geometry
        val placed = measurables.mapNotNull { m ->
            val f = graph.frame(m.layoutId as String) ?: return@mapNotNull null
            val b = geo0.frameBounds(f)
            f.id to m.measure(Constraints.fixed(ceil(b.width * density).toInt(), ceil(b.height * density).toInt()))
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            val geo = ctl.geometry
            val zoom = ctl.viewport.zoom
            val pan = ctl.viewport.pan
            for ((id, p) in placed) {
                val f = geo.graph.frame(id) ?: continue
                val b = geo.frameBounds(f)
                val x = (b.left * zoom + pan.x) * density
                val y = (b.top * zoom + pan.y) * density
                val ix = floor(x).toInt()
                val iy = floor(y).toInt()
                p.placeWithLayer(ix, iy) {
                    translationX = x - ix
                    translationY = y - iy
                    scaleX = zoom
                    scaleY = zoom
                    transformOrigin = TransformOrigin(0f, 0f)
                }
            }
        }
    }
}

/**
 * The zoom controls in the bottom-right corner: zoom out, the zoom readout ("100 %" in the `label` face), zoom in
 * and fit, as ghost IconButtons with their tooltips on a `surface-raised` strip. They are pointer controls: the
 * same commands are keys of the canvas (− + F), so they stay out of the Tab order and the canvas keeps one stop.
 */
@Composable
private fun ZoomControls(ctl: GraphController, modifier: Modifier) {
    GraphZoomToolbar(ctl, modifier)
}
