package org.boxtheta.ui.graph

/**
 * The token a port type's handle and wires are drawn in. The design system has no data-type colours, so each
 * role names an existing colour token; [Nominal], [Caution] and [Fault] borrow the status hues (see the README's
 * "Port colours"). Every type also has a [PortShape], so hue is never the only difference.
 */
public enum class PortColorRole { Ink, InkMuted, Signal, Nominal, Caution, Fault }

/** The shape of a port handle: with the colour it tells port types apart. */
public enum class PortShape { Circle, Square, Diamond }

/** A data type ports carry: [id] (referenced by [GraphPort.type]), [label] for people, its colour and shape. */
public data class PortType(
    val id: String,
    val label: String = id,
    val color: PortColorRole = PortColorRole.InkMuted,
    val shape: PortShape = PortShape.Circle,
)

/** The kind of an inline value field, and so the control the default node content uses for it. */
public enum class FieldKind {
    /** A text value (`TextField`), stored as a JSON string. */
    Text,
    /** A number (`NumberField`), stored as a JSON number. */
    Number,
    /** On or off (`Switch`), stored as a JSON boolean. */
    Toggle,
    /** One of [NodeField.options] (`Select`), stored as a JSON string. */
    Choice,
}

/**
 * An inline value field of a node type: [key] in [GraphNode.values], [label] shown above the control, its
 * [kind]; [options] for [FieldKind.Choice]; [min], [max], [step] and [unit] for [FieldKind.Number].
 */
public data class NodeField(
    val key: String,
    val label: String,
    val kind: FieldKind,
    val options: List<String> = emptyList(),
    val min: Double? = null,
    val max: Double? = null,
    val step: Double = 1.0,
    val unit: String? = null,
)

/**
 * A kind of node: [id] (referenced by [GraphNode.type]), [title] given to new nodes, its [inputs] and [outputs],
 * inline [fields], [defaults] for new nodes' values, an optional [category] shown in the header (and grouping
 * the add-node menu), the [accent] of its header edge, and the [width] of its nodes in world dp (null: the
 * editor's default, [GraphEditorSpec.NodeWidth]).
 */
public data class NodeType(
    val id: String,
    val title: String,
    val inputs: List<GraphPort> = emptyList(),
    val outputs: List<GraphPort> = emptyList(),
    val fields: List<NodeField> = emptyList(),
    val defaults: Map<String, JsonValue> = emptyMap(),
    val category: String? = null,
    val accent: PortColorRole = PortColorRole.InkMuted,
    val width: Float? = null,
) {
    init {
        require(width == null || (width.isFinite() && width > 0f)) { "node type $id: width must be positive" }
    }
}

/** What happens when a connection is made to a single input that already has one. */
public enum class SingleInputPolicy {
    /** The new connection replaces the old one (one edit removes the old and adds the new). */
    Replace,
    /** The connection is refused. */
    Reject,
}

/** Why a connection is refused. */
public enum class ConnectRejection {
    /** A port of the pair does not exist. */
    MissingPort,
    /** The pair is not one output and one input. */
    WrongDirection,
    /** Both ports are on the same node. */
    SameNode,
    /** The types are not compatible ([GraphSchema.compatible]). */
    TypeMismatch,
    /** The same output is already connected to the same input. */
    Duplicate,
    /** The input takes one connection, has one, and the policy is [SingleInputPolicy.Reject]. */
    InputOccupied,
    /** The connection would close a loop and [GraphSchema.preventCycles] is on. */
    WouldCreateCycle,
}

/** The answer to "may output `from` connect to input `to`?". */
public sealed interface ConnectCheck {
    /** Yes. */
    public data object Allowed : ConnectCheck

    /** Yes, replacing [existing], the input's one connection. */
    public data class Replaces(val existing: GraphConnection) : ConnectCheck

    /** No, because of [reason]. */
    public data class Rejected(val reason: ConnectRejection) : ConnectCheck

    public val allowed: Boolean get() = this !is Rejected
}

/** One broken rule found by [GraphSchema.validate]. */
public data class GraphProblem(val connectionId: String?, val nodeId: String?, val message: String)

/**
 * The rules of a graph: its [portTypes] and [nodeTypes], which output types may feed which input types
 * ([compatible]; by default the same type, or either side of type [ANY]), whether loops are refused
 * ([preventCycles]) and what a second connection to a single input does ([singleInputPolicy]).
 * Graphs may hold types the schema does not know: unknown port types connect only to the same id.
 */
public class GraphSchema(
    public val portTypes: List<PortType> = emptyList(),
    public val nodeTypes: List<NodeType> = emptyList(),
    public val preventCycles: Boolean = true,
    public val singleInputPolicy: SingleInputPolicy = SingleInputPolicy.Replace,
    public val compatible: (output: PortType, input: PortType) -> Boolean = ::defaultCompatible,
) {
    private val portTypeById = portTypes.associateBy { it.id }
    private val nodeTypeById = nodeTypes.associateBy { it.id }

    /** The port type [id], or a neutral stand-in for an id the schema does not know. */
    public fun portType(id: String): PortType = portTypeById[id] ?: PortType(id)

    /** The node type [id], or null if the schema does not know it. */
    public fun nodeType(id: String): NodeType? = nodeTypeById[id]

    /** A new node of type [typeId] with id [id] at [position]: the type's title, ports and default values. */
    public fun newNode(typeId: String, id: String, position: GraphPoint): GraphNode {
        val t = nodeType(typeId) ?: throw IllegalArgumentException("no node type $typeId in the schema")
        return GraphNode(id, t.id, position, t.title, t.inputs, t.outputs, t.defaults)
    }

    /** Whether output [from] may connect to input [to] in [graph], and whether that replaces a connection. */
    public fun canConnect(graph: Graph, from: PortRef, to: PortRef): ConnectCheck {
        val out = graph.port(from, PortDirection.Output)
        val inp = graph.port(to, PortDirection.Input)
        if (out == null || inp == null) {
            val swapped = graph.port(from, PortDirection.Input) != null && graph.port(to, PortDirection.Output) != null
            return ConnectCheck.Rejected(if (swapped) ConnectRejection.WrongDirection else ConnectRejection.MissingPort)
        }
        if (from.nodeId == to.nodeId) return ConnectCheck.Rejected(ConnectRejection.SameNode)
        if (!compatible(portType(out.type), portType(inp.type))) return ConnectCheck.Rejected(ConnectRejection.TypeMismatch)
        val existing = graph.connectionsInto(to)
        if (existing.any { it.from == from }) return ConnectCheck.Rejected(ConnectRejection.Duplicate)
        if (preventCycles && graph.reaches(to.nodeId, from.nodeId)) return ConnectCheck.Rejected(ConnectRejection.WouldCreateCycle)
        if (!inp.multiple && existing.isNotEmpty()) {
            return if (singleInputPolicy == SingleInputPolicy.Replace) ConnectCheck.Replaces(existing.first())
            else ConnectCheck.Rejected(ConnectRejection.InputOccupied)
        }
        return ConnectCheck.Allowed
    }

    /**
     * The edit that connects output [from] to input [to] in [graph] with connection id [id] (a new id if null): an
     * [GraphEdit.AddConnection], or a [GraphEdit.Batch] that first removes the connection it replaces. Null if
     * the connection is refused.
     */
    public fun connectEdit(graph: Graph, from: PortRef, to: PortRef, id: String? = null): GraphEdit? {
        val c = GraphConnection(id ?: graph.newConnectionId(), from, to)
        return when (val check = canConnect(graph, from, to)) {
            ConnectCheck.Allowed -> GraphEdit.AddConnection(c)
            is ConnectCheck.Replaces -> GraphEdit.Batch(listOf(GraphEdit.RemoveConnections(setOf(check.existing.id)), GraphEdit.AddConnection(c)))
            is ConnectCheck.Rejected -> null
        }
    }

    /**
     * Every port [from] (an output or an input of [graph]) may connect to, as the other end, in node order:
     * inputs for an output, outputs for an input.
     */
    public fun candidates(graph: Graph, from: PortRef, fromDirection: PortDirection): List<PortRef> {
        val out = ArrayList<PortRef>()
        val own = graph.port(from, fromDirection) ?: return out
        val ownType = portType(own.type)
        // The nodes a wire may not reach, computed once rather than per port: upstream of an output's node
        // (a wire into them would close a loop), or downstream of an input's node.
        val loop: Set<String> = when {
            !preventCycles -> emptySet()
            fromDirection == PortDirection.Output -> graph.upstreamOf(from.nodeId)
            else -> graph.downstreamOf(from.nodeId)
        }
        for (n in graph.nodes) {
            if (n.id == from.nodeId || n.id in loop) continue
            val ports = if (fromDirection == PortDirection.Output) n.inputs else n.outputs
            for (p in ports) {
                val typesFit = if (fromDirection == PortDirection.Output) compatible(ownType, portType(p.type)) else compatible(portType(p.type), ownType)
                if (!typesFit) continue
                val ref = PortRef(n.id, p.id)
                val (o, i) = if (fromDirection == PortDirection.Output) from to ref else ref to from
                val inp = if (fromDirection == PortDirection.Output) p else own
                val existing = graph.connectionsInto(i)
                if (existing.any { it.from == o }) continue
                if (!inp.multiple && existing.isNotEmpty() && singleInputPolicy == SingleInputPolicy.Reject) continue
                out += ref
            }
        }
        return out
    }

    /**
     * Whether a node of type [type] has a port on the side opposite to [direction] that a port of type [portTypeId]
     * on side [direction] could connect to (types only): the add-node menu lists these for a dropped wire.
     */
    public fun accepts(type: NodeType, portTypeId: String, direction: PortDirection): Boolean {
        val t = portType(portTypeId)
        return if (direction == PortDirection.Output) type.inputs.any { compatible(t, portType(it.type)) }
        else type.outputs.any { compatible(portType(it.type), t) }
    }

    /**
     * The schema rules [graph] breaks: type mismatches, more than one connection into a single input, and
     * loops when [preventCycles] is on. Empty for a valid graph.
     */
    public fun validate(graph: Graph): List<GraphProblem> {
        val problems = ArrayList<GraphProblem>()
        for (c in graph.connections) {
            val out = graph.port(c.from, PortDirection.Output)!!
            val inp = graph.port(c.to, PortDirection.Input)!!
            if (!compatible(portType(out.type), portType(inp.type))) {
                problems += GraphProblem(c.id, null, "connection ${c.id}: ${out.type} output ${c.from} cannot feed ${inp.type} input ${c.to}")
            }
        }
        for (n in graph.nodes) for (p in n.inputs) {
            val count = graph.connectionsInto(PortRef(n.id, p.id)).size
            if (!p.multiple && count > 1) problems += GraphProblem(null, n.id, "input ${n.id}.${p.id} takes one connection and has $count")
        }
        if (preventCycles) {
            for (c in graph.connections) {
                if (graph.reaches(c.to.nodeId, c.from.nodeId)) {
                    problems += GraphProblem(c.id, null, "connection ${c.id} closes a loop through ${c.to.nodeId}")
                }
            }
        }
        return problems
    }

    public companion object {
        /** The port type id that is compatible with every type under the default rule. */
        public const val ANY: String = "any"

        /** The default rule: the same type id, or either side of type [ANY]. */
        public fun defaultCompatible(output: PortType, input: PortType): Boolean =
            output.id == input.id || output.id == ANY || input.id == ANY

        /** A schema that knows no types: every type connects to the same type, loops are refused. */
        public val Default: GraphSchema = GraphSchema()
    }
}
