package org.boxtheta.ui.graph

/*
 * The graph model: immutable, pure Kotlin (no Compose), serialisable with Graph.toJson / Graph.fromJson.
 * Every change is a GraphEdit (GraphEdit.kt) applied with Graph.apply; the editor never changes a Graph itself.
 */

/** A point in world coordinates (dp at 100 % zoom; x to the right, y down). Finite. */
public data class GraphPoint(val x: Float, val y: Float) {
    init {
        require(x.isFinite() && y.isFinite()) { "graph positions must be finite: ($x, $y)" }
    }

    public operator fun plus(o: GraphPoint): GraphPoint = GraphPoint(x + o.x, y + o.y)
    public operator fun minus(o: GraphPoint): GraphPoint = GraphPoint(x - o.x, y - o.y)

    public companion object {
        public val Zero: GraphPoint = GraphPoint(0f, 0f)
    }
}

/** Which side of a node a port is on: inputs on the left take connections in, outputs on the right send them. */
public enum class PortDirection { Input, Output }

/**
 * A port of a node: [id] unique among the node's ports on the same side, [label] shown beside the handle, [type]
 * the id of a [PortType] of the schema (unknown ids are drawn neutral and connect only to the same id).
 * [multiple]: an input that takes more than one connection, or an output that may fan out (outputs default to
 * true, inputs to false; see [GraphPort.input] and [GraphPort.output]).
 */
public data class GraphPort(val id: String, val label: String, val type: String, val multiple: Boolean) {
    init {
        require(id.isNotEmpty()) { "port ids must not be empty" }
    }

    public companion object {
        /** An input port: one connection unless [multiple]. */
        public fun input(id: String, type: String, label: String = id, multiple: Boolean = false): GraphPort = GraphPort(id, label, type, multiple)

        /** An output port: any number of connections unless [multiple] is false. */
        public fun output(id: String, type: String, label: String = id, multiple: Boolean = true): GraphPort = GraphPort(id, label, type, multiple)
    }
}

/** A port of a node of a graph: node [nodeId], port [portId]. */
public data class PortRef(val nodeId: String, val portId: String) {
    override fun toString(): String = "$nodeId.$portId"
}

/**
 * A node: stable [id] (unique in the graph), [type] (a [NodeType] id of the schema), [position] of its top-left
 * corner in world coordinates, [title] shown in its header, its [inputs] and [outputs], [values] keyed by field
 * (the node's data: JSON values), and [meta], free-form data the editor keeps but never reads.
 */
public data class GraphNode(
    val id: String,
    val type: String,
    val position: GraphPoint,
    val title: String,
    val inputs: List<GraphPort> = emptyList(),
    val outputs: List<GraphPort> = emptyList(),
    val values: Map<String, JsonValue> = emptyMap(),
    val meta: JsonObject = JsonObject.Empty,
) {
    init {
        require(id.isNotEmpty()) { "node ids must not be empty" }
        require(inputs.map { it.id }.toSet().size == inputs.size) { "node $id: duplicate input port id" }
        require(outputs.map { it.id }.toSet().size == outputs.size) { "node $id: duplicate output port id" }
    }

    /** The port [portId] on side [direction], or null. */
    public fun port(direction: PortDirection, portId: String): GraphPort? =
        (if (direction == PortDirection.Input) inputs else outputs).firstOrNull { it.id == portId }

    /** The number of port rows: inputs and outputs sit side by side, one pair per row. */
    public val portRows: Int get() = maxOf(inputs.size, outputs.size)
}

/**
 * A comment frame: a titled rectangle drawn behind the nodes, to group and annotate part of a graph. [id] is
 * unique among the graph's frames, [position] is its top-left corner and [width] × [height] its size (world dp);
 * [meta] is free-form data the editor keeps but never reads. A frame does not own nodes: the nodes whose centre
 * lies inside it move with it when it is dragged, and deleting it keeps them.
 */
public data class GraphFrame(
    val id: String,
    val title: String,
    val position: GraphPoint,
    val width: Float,
    val height: Float,
    val meta: JsonObject = JsonObject.Empty,
) {
    init {
        require(id.isNotEmpty()) { "frame ids must not be empty" }
        require(width.isFinite() && height.isFinite() && width > 0f && height > 0f) { "frame $id: size must be positive: $width × $height" }
    }
}

/** A connection (a wire) from output [from] to input [to], with a stable [id] unique in the graph. */
public data class GraphConnection(val id: String, val from: PortRef, val to: PortRef) {
    init {
        require(id.isNotEmpty()) { "connection ids must not be empty" }
    }
}

/**
 * A graph: [nodes] (their order is the drawing order, the last on top) and [connections], plus [meta], free-form
 * data the editor keeps but never reads, and comment [frames] (drawn behind everything, in order). Ids are unique
 * within nodes, within connections and within frames; every connection
 * joins an existing output port to an existing input port (checked on construction). Schema rules (types,
 * one connection per input, cycles) are checked by [GraphSchema.validate], not here, so a graph that breaks them
 * can still be loaded and shown.
 */
public class Graph(
    public val nodes: List<GraphNode> = emptyList(),
    public val connections: List<GraphConnection> = emptyList(),
    public val meta: JsonObject = JsonObject.Empty,
    public val frames: List<GraphFrame> = emptyList(),
) {
    private val nodeIndex: Map<String, Int> = HashMap<String, Int>(nodes.size * 2).also { m ->
        nodes.forEachIndexed { i, n -> require(m.put(n.id, i) == null) { "duplicate node id ${n.id}" } }
    }
    private val connectionIndex: Map<String, Int> = HashMap<String, Int>(connections.size * 2).also { m ->
        connections.forEachIndexed { i, c -> require(m.put(c.id, i) == null) { "duplicate connection id ${c.id}" } }
    }

    private val frameIndex: Map<String, Int> = HashMap<String, Int>(frames.size * 2).also { m ->
        frames.forEachIndexed { i, f -> require(m.put(f.id, i) == null) { "duplicate frame id ${f.id}" } }
    }

    init {
        for (c in connections) {
            val from = node(c.from.nodeId) ?: throw IllegalArgumentException("connection ${c.id}: no node ${c.from.nodeId}")
            val to = node(c.to.nodeId) ?: throw IllegalArgumentException("connection ${c.id}: no node ${c.to.nodeId}")
            require(from.port(PortDirection.Output, c.from.portId) != null) { "connection ${c.id}: node ${from.id} has no output ${c.from.portId}" }
            require(to.port(PortDirection.Input, c.to.portId) != null) { "connection ${c.id}: node ${to.id} has no input ${c.to.portId}" }
        }
    }

    public fun node(id: String): GraphNode? = nodeIndex[id]?.let { nodes[it] }
    public fun connection(id: String): GraphConnection? = connectionIndex[id]?.let { connections[it] }
    public fun indexOfNode(id: String): Int = nodeIndex[id] ?: -1
    public fun indexOfConnection(id: String): Int = connectionIndex[id] ?: -1
    public fun frame(id: String): GraphFrame? = frameIndex[id]?.let { frames[it] }
    public fun indexOfFrame(id: String): Int = frameIndex[id] ?: -1

    private val byInput: Map<PortRef, List<GraphConnection>> by lazy { connections.groupBy { it.to } }
    private val byOutput: Map<PortRef, List<GraphConnection>> by lazy { connections.groupBy { it.from } }
    /** Downstream neighbours of each node (by connection), built once per graph for [reaches]. */
    private val downstream: Map<String, List<String>> by lazy { connections.groupBy({ it.from.nodeId }, { it.to.nodeId }) }
    private val upstream: Map<String, List<String>> by lazy { connections.groupBy({ it.to.nodeId }, { it.from.nodeId }) }

    private val byNode: Map<String, List<GraphConnection>> by lazy {
        HashMap<String, MutableList<GraphConnection>>().also { m ->
            for (c in connections) {
                m.getOrPut(c.from.nodeId) { ArrayList() } += c
                if (c.to.nodeId != c.from.nodeId) m.getOrPut(c.to.nodeId) { ArrayList() } += c
            }
        }
    }

    /** Connections that end at input [ref]. */
    public fun connectionsInto(ref: PortRef): List<GraphConnection> = byInput[ref].orEmpty()

    /** Connections that start at output [ref]. */
    public fun connectionsFrom(ref: PortRef): List<GraphConnection> = byOutput[ref].orEmpty()

    /** Connections that touch node [nodeId] on either side. */
    public fun connectionsOf(nodeId: String): List<GraphConnection> = byNode[nodeId].orEmpty()

    /** The port that [ref] names on side [direction], or null. */
    public fun port(ref: PortRef, direction: PortDirection): GraphPort? = node(ref.nodeId)?.port(direction, ref.portId)

    /** Whether node [to] can be reached from node [from] by following connections downstream (a node reaches itself). */
    public fun reaches(from: String, to: String): Boolean {
        if (from == to) return true
        val seen = HashSet<String>()
        val stack = ArrayDeque<String>().apply { add(from) }
        while (stack.isNotEmpty()) {
            val n = stack.removeLast()
            if (!seen.add(n)) continue
            for (next in downstream[n].orEmpty()) {
                if (next == to) return true
                stack.add(next)
            }
        }
        return false
    }

    /** Every node from which node [id] can be reached (itself included): the nodes a new wire out of [id] must not enter. */
    public fun upstreamOf(id: String): Set<String> {
        val seen = LinkedHashSet<String>()
        val stack = ArrayDeque<String>().apply { add(id) }
        while (stack.isNotEmpty()) {
            val n = stack.removeLast()
            if (!seen.add(n)) continue
            stack.addAll(upstream[n].orEmpty())
        }
        return seen
    }

    /** Every node reachable from node [id] (itself included). */
    public fun downstreamOf(id: String): Set<String> {
        val seen = LinkedHashSet<String>()
        val stack = ArrayDeque<String>().apply { add(id) }
        while (stack.isNotEmpty()) {
            val n = stack.removeLast()
            if (!seen.add(n)) continue
            stack.addAll(downstream[n].orEmpty())
        }
        return seen
    }

    /** A node id not used yet: [prefix] followed by the smallest number above every `prefix<number>` id. */
    public fun newNodeId(prefix: String = "n"): String = nextId(prefix, nodes.map { it.id })

    /** A connection id not used yet: [prefix] followed by the smallest number above every `prefix<number>` id. */
    public fun newConnectionId(prefix: String = "c"): String = nextId(prefix, connections.map { it.id })

    /** A frame id not used yet: [prefix] followed by the smallest number above every `prefix<number>` id. */
    public fun newFrameId(prefix: String = "f"): String = nextId(prefix, frames.map { it.id })

    /**
     * A copy with ids renamed: [nodeIds] maps old node ids to new ones (connections follow), [connectionIds] old
     * connection ids to new ones, [frameIds] old frame ids to new ones; ids not in a map keep their name. For
     * pasting a copy next to its original.
     */
    public fun renameIds(
        nodeIds: Map<String, String> = emptyMap(),
        connectionIds: Map<String, String> = emptyMap(),
        frameIds: Map<String, String> = emptyMap(),
    ): Graph {
        fun n(id: String) = nodeIds[id] ?: id
        return Graph(
            nodes.map { it.copy(id = n(it.id)) },
            connections.map { c ->
                c.copy(id = connectionIds[c.id] ?: c.id, from = c.from.copy(nodeId = n(c.from.nodeId)), to = c.to.copy(nodeId = n(c.to.nodeId)))
            },
            meta,
            frames.map { f -> f.copy(id = frameIds[f.id] ?: f.id) },
        )
    }

    /** A copy with [nodes], [connections], [meta] or [frames] replaced. */
    public fun copy(
        nodes: List<GraphNode> = this.nodes,
        connections: List<GraphConnection> = this.connections,
        meta: JsonObject = this.meta,
        frames: List<GraphFrame> = this.frames,
    ): Graph = Graph(nodes, connections, meta, frames)

    override fun equals(other: Any?): Boolean =
        other is Graph && other.nodes == nodes && other.connections == connections && other.meta == meta && other.frames == frames

    override fun hashCode(): Int = ((nodes.hashCode() * 31 + connections.hashCode()) * 31 + meta.hashCode()) * 31 + frames.hashCode()
    override fun toString(): String = "Graph(${nodes.size} nodes, ${connections.size} connections" + (if (frames.isEmpty()) ")" else ", ${frames.size} frames)")

    public companion object {
        public val Empty: Graph = Graph()

        internal fun nextId(prefix: String, used: List<String>): String {
            var max = 0L
            for (id in used) {
                if (id.length > prefix.length && id.startsWith(prefix)) {
                    id.substring(prefix.length).toLongOrNull()?.let { if (it > max) max = it }
                }
            }
            val taken = used.toHashSet()
            var n = max + 1
            while ("$prefix$n" in taken) n++
            return "$prefix$n"
        }
    }
}
