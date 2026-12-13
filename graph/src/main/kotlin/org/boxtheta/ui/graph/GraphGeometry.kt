package org.boxtheta.ui.graph

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** One port: [ref] on side [direction]. */
public data class PortKey(val ref: PortRef, val direction: PortDirection) {
    override fun toString(): String = "$ref(${direction.name.lowercase()})"
}

/**
 * The measured height of every node (world dp), by node id: written once when a node is laid out and again only
 * when its content changes height. Bounds for hit testing, the marquee and culling come from here (estimated from
 * the node type until a node has been measured); a minimap can read it too.
 */
@Stable
public class GraphNodeSizes {
    private val heights = mutableStateMapOf<String, Float>()

    /** The tallest height ever measured (never lowered: culling only needs an upper bound). Not observable. */
    internal var maxHeight: Float = 0f
        private set

    /** The measured height of node [id], or null if it has not been laid out. */
    public fun height(id: String): Float? = heights[id]

    internal fun set(id: String, height: Float) {
        if (heights[id] != height) heights[id] = height
        if (height > maxHeight) maxHeight = height
    }

    internal fun retain(ids: Set<String>) {
        heights.keys.retainAll(ids)
    }

    internal fun snapshot(): Map<String, Float> = heights
}

/** A wire's cubic Bézier, in world coordinates: from [p0] (an output) to [p3] (an input). */
public data class WireCurve(val p0: Offset, val c1: Offset, val c2: Offset, val p3: Offset) {
    public fun point(t: Float): Offset {
        val u = 1 - t
        return p0 * (u * u * u) + c1 * (3 * u * u * t) + c2 * (3 * u * t * t) + p3 * (t * t * t)
    }

    /** A box that contains the curve (that of its control points). */
    public val bounds: Rect
        get() = Rect(
            min(min(p0.x, c1.x), min(c2.x, p3.x)), min(min(p0.y, c1.y), min(c2.y, p3.y)),
            max(max(p0.x, c1.x), max(c2.x, p3.x)), max(max(p0.y, c1.y), max(c2.y, p3.y)),
        )

    /** The distance from [p] to the curve, measured on [GraphEditorSpec.WIRE_HIT_SEGMENTS] straight pieces. */
    public fun distanceTo(p: Offset): Float {
        var best = Float.MAX_VALUE
        var a = p0
        val n = GraphEditorSpec.WIRE_HIT_SEGMENTS
        for (i in 1..n) {
            val b = point(i / n.toFloat())
            best = min(best, segmentDistance(p, a, b))
            a = b
        }
        return best
    }

    public companion object {
        /** The curve from [from] to [to]: control points reach right of the output and left of the input. */
        public fun between(from: Offset, to: Offset): WireCurve {
            val reach = max(GraphEditorSpec.WireMinReach.value, abs(to.x - from.x) / 2)
            return WireCurve(from, from + Offset(reach, 0f), to - Offset(reach, 0f), to)
        }
    }
}

private fun segmentDistance(p: Offset, a: Offset, b: Offset): Float {
    val ab = b - a
    val len2 = ab.x * ab.x + ab.y * ab.y
    val t = if (len2 == 0f) 0f else (((p.x - a.x) * ab.x + (p.y - a.y) * ab.y) / len2).coerceIn(0f, 1f)
    val q = a + ab * t
    val d = p - q
    return sqrt(d.x * d.x + d.y * d.y)
}

/** What intersects a world rectangle: node ids in drawing order and connection ids (and frame ids, in order). */
public data class GraphVisibleSet(val nodeIds: List<String>, val connectionIds: List<String>, val frameIds: List<String> = emptyList())

/** Which edges of a frame a resize drag moves (a corner moves two). */
public data class FrameEdges(val left: Boolean, val top: Boolean, val right: Boolean, val bottom: Boolean) {
    val any: Boolean get() = left || top || right || bottom
}

/**
 * A grid of cells over the world for one graph: which nodes have their top-left corner in each cell, and which
 * wires' boxes touch it. Built once per graph (positions at rest); [GraphGeometry] checks the nodes of a drag
 * in progress separately. With it, culling and hit testing look at a few cells, not the whole graph.
 */
internal class GraphIndex(val graph: Graph, schema: GraphSchema) {
    private val cell = GraphEditorSpec.INDEX_CELL
    private val nodeCells = HashMap<Long, MutableList<Int>>()
    private val wireCells = HashMap<Long, MutableList<Int>>()
    private val bigWires = ArrayList<Int>()

    /** The widest node and the tallest estimated node, for turning a node query into a corner query. */
    val maxWidth: Float
    val maxEstimatedHeight: Float

    init {
        val base = GraphGeometry(graph, schema, indexed = false)
        var w = 0f
        var h = 0f
        graph.nodes.forEachIndexed { i, n ->
            nodeCells.getOrPut(key(cellOf(n.position.x), cellOf(n.position.y))) { ArrayList(4) } += i
            w = max(w, base.nodeWidth(n))
            h = max(h, base.estimatedHeight(n))
        }
        maxWidth = w
        maxEstimatedHeight = h
        graph.connections.forEachIndexed { i, c ->
            val b = base.wire(c)?.bounds ?: return@forEachIndexed
            val x0 = cellOf(b.left)
            val x1 = cellOf(b.right)
            val y0 = cellOf(b.top)
            val y1 = cellOf(b.bottom)
            if ((x1 - x0 + 1).toLong() * (y1 - y0 + 1) > GraphEditorSpec.INDEX_MAX_WIRE_CELLS) {
                bigWires += i
            } else {
                for (x in x0..x1) for (y in y0..y1) wireCells.getOrPut(key(x, y)) { ArrayList(4) } += i
            }
        }
    }

    private fun cellOf(v: Float): Int = floor(v / cell).toInt()
    private fun key(x: Int, y: Int): Long = (x.toLong() shl 32) or (y.toLong() and 0xffffffffL)

    /** Indices of nodes whose top-left corner lies in [r], in drawing order. */
    fun nodeCorners(r: Rect): List<Int> {
        val out = ArrayList<Int>()
        for (x in cellOf(r.left)..cellOf(r.right)) for (y in cellOf(r.top)..cellOf(r.bottom)) {
            nodeCells[key(x, y)]?.forEach { i ->
                val p = graph.nodes[i].position
                if (p.x >= r.left && p.x <= r.right && p.y >= r.top && p.y <= r.bottom) out += i
            }
        }
        out.sort()
        return out
    }

    /** Indices of wires whose box may touch [r] (a superset), in order, without repeats. */
    fun wires(r: Rect): List<Int> {
        val seen = HashSet<Int>()
        for (x in cellOf(r.left)..cellOf(r.right)) for (y in cellOf(r.top)..cellOf(r.bottom)) {
            wireCells[key(x, y)]?.let { seen.addAll(it) }
        }
        seen.addAll(bigWires)
        return seen.sorted()
    }
}

/**
 * Where everything is, in world coordinates (dp at 100 %): node bounds, port centres, wires and frames of
 * [graph], with the nodes in [moved] shifted by [moveDelta] (a drag in progress). Node layout is fixed by
 * [GraphEditorSpec] (header, port rows) and the node type's width, so port positions need no measuring; heights
 * come from [heights] or an estimate. Culling and hit testing use a spatial index built once per graph.
 */
public class GraphGeometry internal constructor(
    public val graph: Graph,
    public val schema: GraphSchema,
    private val heights: Map<String, Float>,
    private val moved: Set<String>,
    private val moveDelta: Offset,
    private val movedFrames: Set<String>,
    private val resized: Pair<String, Rect>?,
    private val sharedIndex: GraphIndex?,
    private val measuredMax: () -> Float,
    indexed: Boolean,
) {
    public constructor(
        graph: Graph,
        schema: GraphSchema,
        heights: Map<String, Float> = emptyMap(),
        moved: Set<String> = emptySet(),
        moveDelta: Offset = Offset.Zero,
    ) : this(graph, schema, heights, moved, moveDelta, emptySet(), null, null, { heights.values.maxOrNull() ?: 0f }, indexed = true)

    internal constructor(graph: Graph, schema: GraphSchema, indexed: Boolean) :
        this(graph, schema, emptyMap(), emptySet(), Offset.Zero, emptySet(), null, null, { 0f }, indexed)

    private val index: GraphIndex? by lazy { if (!indexed) null else sharedIndex ?: GraphIndex(graph, schema) }

    public fun position(n: GraphNode): Offset {
        val p = Offset(n.position.x, n.position.y)
        return if (n.id in moved) p + moveDelta else p
    }

    /** The width of [n]: its type's width, or [GraphEditorSpec.NodeWidth]. */
    public fun nodeWidth(n: GraphNode): Float = schema.nodeType(n.type)?.width ?: GraphEditorSpec.NodeWidth.value

    /** The height of [n] before it has been measured. */
    public fun estimatedHeight(n: GraphNode): Float {
        val fields = schema.nodeType(n.type)?.fields?.size ?: 0
        val ports = if (n.portRows == 0) 0f else n.portRows * GraphEditorSpec.PortRowHeight.value + 2 * GraphEditorSpec.PortsPadding.value
        return GraphEditorSpec.HeaderHeight.value + ports + fields * GraphEditorSpec.FieldEstimate.value
    }

    public fun nodeHeight(n: GraphNode): Float = heights[n.id] ?: estimatedHeight(n)

    public fun nodeBounds(n: GraphNode): Rect = Rect(position(n), Size(nodeWidth(n), nodeHeight(n)))

    /** The centre of the port at [index] on side [direction] of [n]. */
    public fun portCenter(n: GraphNode, direction: PortDirection, index: Int): Offset {
        val p = position(n)
        val x = if (direction == PortDirection.Input) p.x else p.x + nodeWidth(n)
        val y = p.y + GraphEditorSpec.HeaderHeight.value + GraphEditorSpec.PortsPadding.value + (index + 0.5f) * GraphEditorSpec.PortRowHeight.value
        return Offset(x, y)
    }

    public fun portCenter(key: PortKey): Offset? {
        val n = graph.node(key.ref.nodeId) ?: return null
        val ports = if (key.direction == PortDirection.Input) n.inputs else n.outputs
        val i = ports.indexOfFirst { it.id == key.ref.portId }
        return if (i < 0) null else portCenter(n, key.direction, i)
    }

    public fun wire(c: GraphConnection): WireCurve? {
        val a = portCenter(PortKey(c.from, PortDirection.Output)) ?: return null
        val b = portCenter(PortKey(c.to, PortDirection.Input)) ?: return null
        return WireCurve.between(a, b)
    }

    /** The bounds of frame [f], with a drag or resize in progress applied. */
    public fun frameBounds(f: GraphFrame): Rect {
        resized?.let { (id, r) -> if (id == f.id) return r }
        val p = Offset(f.position.x, f.position.y) + if (f.id in movedFrames) moveDelta else Offset.Zero
        return Rect(p, Size(f.width, f.height))
    }

    /** The title strip of frame [f]: the part that drags it. */
    public fun frameHeader(f: GraphFrame): Rect = frameBounds(f).let { Rect(it.left, it.top, it.right, it.top + GraphEditorSpec.FrameHeaderHeight.value) }

    private val maxNodeHeight: Float get() = max(index?.maxEstimatedHeight ?: 0f, measuredMax())

    /** Nodes whose box may intersect [world] (a superset from the index, at rest), as graph indices in order. */
    private fun nodeCandidates(world: Rect): List<Int> {
        val idx = index ?: return graph.nodes.indices.toList()
        return idx.nodeCorners(Rect(world.left - idx.maxWidth, world.top - maxNodeHeight, world.right, world.bottom))
    }

    /** Ids of nodes whose box intersects [world], in drawing order. */
    private fun nodesTouching(world: Rect): List<GraphNode> {
        val out = ArrayList<Int>()
        for (i in nodeCandidates(world)) {
            val n = graph.nodes[i]
            if (n.id !in moved && nodeBounds(n).overlaps(world)) out += i
        }
        if (moved.isNotEmpty()) {
            for (id in moved) {
                val i = graph.indexOfNode(id)
                if (i >= 0 && nodeBounds(graph.nodes[i]).overlaps(world)) out += i
            }
            out.sort()
        }
        return out.map { graph.nodes[it] }
    }

    /** Connections whose wire box intersects [world], in order. */
    private fun wiresTouching(world: Rect): List<GraphConnection> {
        val idx = index
        val candidates: List<Int> = idx?.wires(world) ?: graph.connections.indices.toList()
        val out = ArrayList<Int>()
        for (i in candidates) {
            val c = graph.connections[i]
            if (c.from.nodeId in moved || c.to.nodeId in moved) continue
            if (wire(c)?.bounds?.overlaps(world) == true) out += i
        }
        if (moved.isNotEmpty()) {
            val extra = HashSet<Int>()
            for (id in moved) for (c in graph.connectionsOf(id)) {
                if (wire(c)?.bounds?.overlaps(world) == true) extra += graph.indexOfConnection(c.id)
            }
            out += extra
            out.sort()
        }
        return out.map { graph.connections[it] }
    }

    /**
     * The nodes, wires and frames that intersect [world]: the one function rendering asks, so culling lives
     * here. Nodes in drawing order.
     */
    public fun visible(world: Rect): GraphVisibleSet = GraphVisibleSet(
        nodesTouching(world).map { it.id },
        wiresTouching(world).map { it.id },
        graph.frames.filter { frameBounds(it).overlaps(world) }.map { it.id },
    )

    /** The topmost node whose box contains [world], or null. */
    public fun nodeAt(world: Offset): GraphNode? = nodesTouching(Rect(world, Size(0f, 0f))).lastOrNull { nodeBounds(it).contains(world) }

    /** The port whose hit square (side [radius] × 2) contains [world], nearest first, topmost node first; or null. */
    public fun portAt(world: Offset, radius: Float): PortKey? {
        var best: PortKey? = null
        var bestD = Float.MAX_VALUE
        for (n in nodesTouching(Rect(world.x - radius, world.y - radius, world.x + radius, world.y + radius)).asReversed()) {
            val b = nodeBounds(n)
            if (world.x < b.left - radius || world.x > b.right + radius || world.y < b.top || world.y > b.bottom) continue
            for (dir in PortDirection.entries) {
                val ports = if (dir == PortDirection.Input) n.inputs else n.outputs
                ports.forEachIndexed { i, p ->
                    val c = portCenter(n, dir, i)
                    if (abs(world.x - c.x) <= radius && abs(world.y - c.y) <= radius) {
                        val d = (world - c).getDistance()
                        if (d < bestD) {
                            bestD = d
                            best = PortKey(PortRef(n.id, p.id), dir)
                        }
                    }
                }
            }
            if (best != null) return best
        }
        return null
    }

    /** The wire nearest to [world] within [tolerance], or null; the last-drawn wins a tie. */
    public fun wireAt(world: Offset, tolerance: Float): GraphConnection? {
        var best: GraphConnection? = null
        var bestD = tolerance
        for (c in wiresTouching(Rect(world.x - tolerance, world.y - tolerance, world.x + tolerance, world.y + tolerance))) {
            val w = wire(c) ?: continue
            if (!w.bounds.inflate(tolerance).contains(world)) continue
            val d = w.distanceTo(world)
            if (d <= bestD) {
                bestD = d
                best = c
            }
        }
        return best
    }

    /** Ids of the nodes whose box intersects [world] (the marquee). */
    public fun nodesIn(world: Rect): Set<String> = nodesTouching(world).mapTo(LinkedHashSet()) { it.id }

    /** The topmost frame whose title strip contains [world], or null. */
    public fun frameHeaderAt(world: Offset): GraphFrame? = graph.frames.lastOrNull { frameHeader(it).contains(world) }

    /** The topmost frame with an edge within [tolerance] of [world], and which edges; or null. */
    public fun frameEdgeAt(world: Offset, tolerance: Float): Pair<GraphFrame, FrameEdges>? {
        for (f in graph.frames.asReversed()) {
            val b = frameBounds(f)
            if (!b.inflate(tolerance).contains(world)) continue
            val e = FrameEdges(
                left = abs(world.x - b.left) <= tolerance,
                top = abs(world.y - b.top) <= tolerance,
                right = abs(world.x - b.right) <= tolerance,
                bottom = abs(world.y - b.bottom) <= tolerance,
            )
            if (e.any) return f to e
        }
        return null
    }

    /** Ids of the nodes inside frame [f]: those whose centre lies in it. They move with it. */
    public fun nodesInFrame(f: GraphFrame): Set<String> {
        val b = frameBounds(f)
        return nodesTouching(b).filter { b.contains(nodeBounds(it).center) }.mapTo(LinkedHashSet()) { it.id }
    }

    /** The box around every node and frame, or null for an empty graph. */
    public fun bounds(): Rect? {
        var r: Rect? = null
        for (n in graph.nodes) r = r?.union(nodeBounds(n)) ?: nodeBounds(n)
        for (f in graph.frames) r = r?.union(frameBounds(f)) ?: frameBounds(f)
        return r
    }

    /** A copy for a drag in progress: nodes [ids] and frames [frames] shifted by [delta], or frame [resize] reshaped. */
    internal fun dragged(ids: Set<String>, frames: Set<String>, delta: Offset, resize: Pair<String, Rect>?): GraphGeometry =
        GraphGeometry(graph, schema, heights, ids, delta, frames, resize, index, measuredMax, indexed = true)

    internal companion object {
        /** The geometry the editor uses: heights from [sizes], the [index] shared by every geometry of this graph. */
        fun of(graph: Graph, schema: GraphSchema, sizes: GraphNodeSizes, index: GraphIndex): GraphGeometry =
            GraphGeometry(graph, schema, sizes.snapshot(), emptySet(), Offset.Zero, emptySet(), null, index, { sizes.maxHeight }, indexed = true)
    }
}

internal fun Rect.union(o: Rect): Rect = Rect(min(left, o.left), min(top, o.top), max(right, o.right), max(bottom, o.bottom))
