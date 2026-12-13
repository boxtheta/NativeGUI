package org.boxtheta.ui.graph

/**
 * One change to a [Graph]. The editor never changes a graph itself: every user action becomes a GraphEdit,
 * delivered to `onEdit`. The owner applies it ([Graph.apply]), changes it, or ignores it (a veto). Each edit has
 * an inverse computed against the graph it applies to ([inverse]), so an undo stack records `edit` and
 * `edit.inverse(before)` ([GraphHistory] does exactly that).
 *
 * Edits name everything they need: applying an edit whose node, port, connection or frame does not exist, or
 * that adds an id already used, throws [IllegalArgumentException].
 */
public sealed interface GraphEdit {
    /** Adds [node] at drawing position [index] (on top when null). It must have no connections yet. */
    public data class AddNode(val node: GraphNode, val index: Int? = null) : GraphEdit

    /** Removes the nodes [ids] and every connection that touches them. */
    public data class RemoveNodes(val ids: Set<String>) : GraphEdit

    /** Moves each node in [positions] (node id → new top-left corner). */
    public data class MoveNodes(val positions: Map<String, GraphPoint>) : GraphEdit

    /** Adds [connection] at position [index] of the connection list (last when null). */
    public data class AddConnection(val connection: GraphConnection, val index: Int? = null) : GraphEdit

    /** Removes the connections [ids]. */
    public data class RemoveConnections(val ids: Set<String>) : GraphEdit

    /** Sets value [key] of node [nodeId] to [value]; null removes the key. */
    public data class SetNodeValue(val nodeId: String, val key: String, val value: JsonValue?) : GraphEdit

    /** Sets the title of node [nodeId]. */
    public data class SetNodeTitle(val nodeId: String, val title: String) : GraphEdit

    /**
     * Adds [port] to side [direction] of node [nodeId] at position [index] of that side (last when null): for
     * nodes whose ports the user adds, such as the keys of an object or the items of a list.
     */
    public data class AddPort(val nodeId: String, val direction: PortDirection, val port: GraphPort, val index: Int? = null) : GraphEdit

    /** Removes port [portId] from side [direction] of node [nodeId], with every connection that touches it. */
    public data class RemovePort(val nodeId: String, val direction: PortDirection, val portId: String) : GraphEdit

    /**
     * Replaces port [portId] on side [direction] of node [nodeId] with [port] (a new label, type or `multiple`;
     * a new id renames it, and its connections follow).
     */
    public data class SetPort(val nodeId: String, val direction: PortDirection, val portId: String, val port: GraphPort) : GraphEdit

    /** Adds comment [frame] at position [index] of the frame list (on top when null). */
    public data class AddFrame(val frame: GraphFrame, val index: Int? = null) : GraphEdit

    /** Removes the frames [ids]; the nodes inside them stay. */
    public data class RemoveFrames(val ids: Set<String>) : GraphEdit

    /** Moves or resizes frame [frameId]: top-left [position], [width] × [height]. */
    public data class SetFrameBounds(val frameId: String, val position: GraphPoint, val width: Float, val height: Float) : GraphEdit

    /** Sets the title of frame [frameId]. */
    public data class SetFrameTitle(val frameId: String, val title: String) : GraphEdit

    /** [edits] in order, as one change (one undo step). */
    public data class Batch(val edits: List<GraphEdit>) : GraphEdit

    /** The edit that undoes this one when applied to `before.apply(this)`; [before] is the graph this applies to. */
    public fun inverse(before: Graph): GraphEdit = when (this) {
        is AddNode -> RemoveNodes(setOf(node.id))
        is RemoveNodes -> {
            val removed = before.nodes.withIndex().filter { it.value.id in ids }
            val wires = before.connections.withIndex().filter { it.value.from.nodeId in ids || it.value.to.nodeId in ids }
            Batch(removed.map { AddNode(it.value, it.index) } + wires.map { AddConnection(it.value, it.index) })
        }
        is MoveNodes -> MoveNodes(positions.keys.associateWith { id -> requireNode(before, id).position })
        is AddConnection -> RemoveConnections(setOf(connection.id))
        is RemoveConnections -> Batch(before.connections.withIndex().filter { it.value.id in ids }.map { AddConnection(it.value, it.index) })
        is SetNodeValue -> SetNodeValue(nodeId, key, requireNode(before, nodeId).values[key])
        is SetNodeTitle -> SetNodeTitle(nodeId, requireNode(before, nodeId).title)
        is AddPort -> RemovePort(nodeId, direction, port.id)
        is RemovePort -> {
            val n = requireNode(before, nodeId)
            val side = n.side(direction)
            val at = side.indexOfFirst { it.id == portId }
            require(at >= 0) { "node $nodeId has no ${direction.name.lowercase()} $portId" }
            val ref = PortRef(nodeId, portId)
            val wires = before.connections.withIndex().filter { (_, c) -> if (direction == PortDirection.Input) c.to == ref else c.from == ref }
            Batch(listOf(AddPort(nodeId, direction, side[at], at)) + wires.map { AddConnection(it.value, it.index) })
        }
        is SetPort -> {
            val old = requireNode(before, nodeId).port(direction, portId) ?: throw IllegalArgumentException("node $nodeId has no ${direction.name.lowercase()} $portId")
            SetPort(nodeId, direction, port.id, old)
        }
        is AddFrame -> RemoveFrames(setOf(frame.id))
        is RemoveFrames -> Batch(before.frames.withIndex().filter { it.value.id in ids }.map { AddFrame(it.value, it.index) })
        is SetFrameBounds -> requireFrame(before, frameId).let { SetFrameBounds(frameId, it.position, it.width, it.height) }
        is SetFrameTitle -> SetFrameTitle(frameId, requireFrame(before, frameId).title)
        is Batch -> {
            var g = before
            val inverses = ArrayList<GraphEdit>(edits.size)
            for (e in edits) {
                inverses += e.inverse(g)
                g = g.apply(e)
            }
            Batch(inverses.asReversed().toList())
        }
    }
}

private fun requireNode(g: Graph, id: String): GraphNode = g.node(id) ?: throw IllegalArgumentException("no node $id")
private fun requireFrame(g: Graph, id: String): GraphFrame = g.frame(id) ?: throw IllegalArgumentException("no frame $id")

/** The ports on side [direction]. */
internal fun GraphNode.side(direction: PortDirection): List<GraphPort> = if (direction == PortDirection.Input) inputs else outputs

private fun GraphNode.withSide(direction: PortDirection, ports: List<GraphPort>): GraphNode =
    if (direction == PortDirection.Input) copy(inputs = ports) else copy(outputs = ports)

private fun Graph.replaceNode(id: String, f: (GraphNode) -> GraphNode): List<GraphNode> = nodes.map { if (it.id == id) f(it) else it }

/** This graph with [edit] applied. Throws [IllegalArgumentException] for an edit that does not fit the graph. */
public fun Graph.apply(edit: GraphEdit): Graph = when (edit) {
    is GraphEdit.AddNode -> {
        require(node(edit.node.id) == null) { "node id ${edit.node.id} is already used" }
        val i = (edit.index ?: nodes.size).coerceIn(0, nodes.size)
        copy(nodes = nodes.toMutableList().apply { add(i, edit.node) })
    }
    is GraphEdit.RemoveNodes -> {
        edit.ids.forEach { requireNode(this, it) }
        copy(
            nodes = nodes.filter { it.id !in edit.ids },
            connections = connections.filter { it.from.nodeId !in edit.ids && it.to.nodeId !in edit.ids },
        )
    }
    is GraphEdit.MoveNodes -> {
        edit.positions.keys.forEach { requireNode(this, it) }
        copy(nodes = nodes.map { n -> edit.positions[n.id]?.let { n.copy(position = it) } ?: n })
    }
    is GraphEdit.AddConnection -> {
        require(connection(edit.connection.id) == null) { "connection id ${edit.connection.id} is already used" }
        val i = (edit.index ?: connections.size).coerceIn(0, connections.size)
        copy(connections = connections.toMutableList().apply { add(i, edit.connection) })
    }
    is GraphEdit.RemoveConnections -> {
        edit.ids.forEach { require(connection(it) != null) { "no connection $it" } }
        copy(connections = connections.filter { it.id !in edit.ids })
    }
    is GraphEdit.SetNodeValue -> {
        requireNode(this, edit.nodeId)
        copy(nodes = replaceNode(edit.nodeId) { n -> n.copy(values = if (edit.value == null) n.values - edit.key else n.values + (edit.key to edit.value)) })
    }
    is GraphEdit.SetNodeTitle -> {
        requireNode(this, edit.nodeId)
        copy(nodes = replaceNode(edit.nodeId) { it.copy(title = edit.title) })
    }
    is GraphEdit.AddPort -> {
        val n = requireNode(this, edit.nodeId)
        val side = n.side(edit.direction)
        require(side.none { it.id == edit.port.id }) { "node ${n.id} already has ${edit.direction.name.lowercase()} ${edit.port.id}" }
        val i = (edit.index ?: side.size).coerceIn(0, side.size)
        copy(nodes = replaceNode(n.id) { it.withSide(edit.direction, side.toMutableList().apply { add(i, edit.port) }) })
    }
    is GraphEdit.RemovePort -> {
        val n = requireNode(this, edit.nodeId)
        require(n.port(edit.direction, edit.portId) != null) { "node ${n.id} has no ${edit.direction.name.lowercase()} ${edit.portId}" }
        val ref = PortRef(n.id, edit.portId)
        copy(
            nodes = replaceNode(n.id) { it.withSide(edit.direction, it.side(edit.direction).filter { p -> p.id != edit.portId }) },
            connections = connections.filter { c -> if (edit.direction == PortDirection.Input) c.to != ref else c.from != ref },
        )
    }
    is GraphEdit.SetPort -> {
        val n = requireNode(this, edit.nodeId)
        require(n.port(edit.direction, edit.portId) != null) { "node ${n.id} has no ${edit.direction.name.lowercase()} ${edit.portId}" }
        val renamed = edit.port.id != edit.portId
        require(!renamed || n.port(edit.direction, edit.port.id) == null) { "node ${n.id} already has ${edit.direction.name.lowercase()} ${edit.port.id}" }
        val old = PortRef(n.id, edit.portId)
        val new = PortRef(n.id, edit.port.id)
        copy(
            nodes = replaceNode(n.id) { it.withSide(edit.direction, it.side(edit.direction).map { p -> if (p.id == edit.portId) edit.port else p }) },
            connections = if (!renamed) connections else connections.map { c ->
                when {
                    edit.direction == PortDirection.Input && c.to == old -> c.copy(to = new)
                    edit.direction == PortDirection.Output && c.from == old -> c.copy(from = new)
                    else -> c
                }
            },
        )
    }
    is GraphEdit.AddFrame -> {
        require(frame(edit.frame.id) == null) { "frame id ${edit.frame.id} is already used" }
        val i = (edit.index ?: frames.size).coerceIn(0, frames.size)
        copy(frames = frames.toMutableList().apply { add(i, edit.frame) })
    }
    is GraphEdit.RemoveFrames -> {
        edit.ids.forEach { requireFrame(this, it) }
        copy(frames = frames.filter { it.id !in edit.ids })
    }
    is GraphEdit.SetFrameBounds -> {
        requireFrame(this, edit.frameId)
        copy(frames = frames.map { if (it.id == edit.frameId) it.copy(position = edit.position, width = edit.width, height = edit.height) else it })
    }
    is GraphEdit.SetFrameTitle -> {
        requireFrame(this, edit.frameId)
        copy(frames = frames.map { if (it.id == edit.frameId) it.copy(title = edit.title) else it })
    }
    is GraphEdit.Batch -> edit.edits.fold(this) { g, e -> g.apply(e) }
}

/**
 * The edit that deletes nodes [nodeIds] (with their connections), connections [connectionIds] and frames
 * [frameIds] (keeping the nodes inside them): one edit, or a [GraphEdit.Batch] of them; null when there is nothing
 * to delete. Ids that do not exist are ignored.
 */
public fun Graph.deleteEdit(nodeIds: Set<String>, connectionIds: Set<String>, frameIds: Set<String> = emptySet()): GraphEdit? {
    val ns = nodeIds.filter { node(it) != null }.toSet()
    val cs = connectionIds.filter { id ->
        val c = connection(id) ?: return@filter false
        c.from.nodeId !in ns && c.to.nodeId !in ns
    }.toSet()
    val fs = frameIds.filter { frame(it) != null }.toSet()
    val edits = buildList {
        if (cs.isNotEmpty()) add(GraphEdit.RemoveConnections(cs))
        if (ns.isNotEmpty()) add(GraphEdit.RemoveNodes(ns))
        if (fs.isNotEmpty()) add(GraphEdit.RemoveFrames(fs))
    }
    return when (edits.size) {
        0 -> null
        1 -> edits[0]
        else -> GraphEdit.Batch(edits)
    }
}
