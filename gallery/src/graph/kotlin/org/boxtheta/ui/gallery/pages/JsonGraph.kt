package org.boxtheta.ui.gallery.pages

import org.boxtheta.ui.graph.FieldKind
import org.boxtheta.ui.graph.Graph
import org.boxtheta.ui.graph.GraphConnection
import org.boxtheta.ui.graph.GraphGeometry
import org.boxtheta.ui.graph.GraphNode
import org.boxtheta.ui.graph.GraphPoint
import org.boxtheta.ui.graph.GraphPort
import org.boxtheta.ui.graph.GraphSchema
import org.boxtheta.ui.graph.JsonArray
import org.boxtheta.ui.graph.JsonBoolean
import org.boxtheta.ui.graph.JsonNull
import org.boxtheta.ui.graph.JsonNumber
import org.boxtheta.ui.graph.JsonObject
import org.boxtheta.ui.graph.JsonString
import org.boxtheta.ui.graph.JsonValue
import org.boxtheta.ui.graph.NodeField
import org.boxtheta.ui.graph.NodeType
import org.boxtheta.ui.graph.PortColorRole
import org.boxtheta.ui.graph.PortDirection
import org.boxtheta.ui.graph.PortRef
import org.boxtheta.ui.graph.PortShape
import org.boxtheta.ui.graph.PortType

/**
 * A JSON document as a graph, and back. Values flow left to right into one Document node: each Object has an
 * input per key (the key is the port's label, its id a stable `k1`, `k2`…), each Array an input per item (ids
 * `i1`…, labels their index), and String, Number, Boolean and Null nodes hold literals. Every input takes any
 * kind of value ([GraphSchema.ANY]); outputs are typed by kind, so wires are coloured by what they carry.
 */
object JsonGraph {
    // Node and port type ids.
    const val DOCUMENT = "document"
    const val OBJECT = "object"
    const val ARRAY = "array"
    const val STRING = "string"
    const val NUMBER = "number"
    const val BOOLEAN = "boolean"
    const val NULL = "null"

    /** The value output of every value node, and the Document's one input. */
    const val VALUE = "value"
    const val ROOT = "root"

    /** Prefixes of the ids of object key ports and array item ports. */
    const val KEY_PREFIX = "k"
    const val ITEM_PREFIX = "i"

    private val objectType = PortType(OBJECT, "Object", PortColorRole.Signal, PortShape.Square)
    private val arrayType = PortType(ARRAY, "Array", PortColorRole.Nominal, PortShape.Square)
    private val stringType = PortType(STRING, "String", PortColorRole.Ink, PortShape.Circle)
    private val numberType = PortType(NUMBER, "Number", PortColorRole.Signal, PortShape.Circle)
    private val booleanType = PortType(BOOLEAN, "Boolean", PortColorRole.Caution, PortShape.Diamond)
    private val nullType = PortType(NULL, "Null", PortColorRole.InkMuted, PortShape.Diamond)

    /** Containers are wider than literals: their key fields sit beside a remove button. */
    const val CONTAINER_WIDTH = 280f

    private fun valueNode(id: String, title: String, type: String, accent: PortColorRole, category: String, fields: List<NodeField> = emptyList(), defaults: Map<String, JsonValue> = emptyMap(), width: Float? = null) =
        NodeType(id, title, outputs = listOf(GraphPort.output(VALUE, type, label = "value")), fields = fields, defaults = defaults, category = category, accent = accent, width = width)

    /** The node types: the Document, two containers and four literals. */
    val schema: GraphSchema = GraphSchema(
        portTypes = listOf(objectType, arrayType, stringType, numberType, booleanType, nullType),
        nodeTypes = listOf(
            NodeType(DOCUMENT, "Document", inputs = listOf(GraphPort.input(ROOT, GraphSchema.ANY, label = "root")), category = "Document", accent = PortColorRole.Ink),
            valueNode(OBJECT, "Object", OBJECT, PortColorRole.Signal, "Containers", width = CONTAINER_WIDTH),
            valueNode(ARRAY, "Array", ARRAY, PortColorRole.Nominal, "Containers", width = CONTAINER_WIDTH),
            valueNode(STRING, "String", STRING, PortColorRole.Ink, "Values", listOf(NodeField(VALUE, "Text", FieldKind.Text)), mapOf(VALUE to JsonString(""))),
            valueNode(NUMBER, "Number", NUMBER, PortColorRole.Signal, "Values", listOf(NodeField(VALUE, "Number", FieldKind.Text)), mapOf(VALUE to JsonNumber.of(0))),
            valueNode(BOOLEAN, "Boolean", BOOLEAN, PortColorRole.Caution, "Values", listOf(NodeField(VALUE, "Value", FieldKind.Toggle)), mapOf(VALUE to JsonBoolean(false))),
            valueNode(NULL, "Null", NULL, PortColorRole.InkMuted, "Values"),
        ),
        preventCycles = true,
    )

    /** An object key port: [key] is its label. */
    fun keyPort(id: String, key: String): GraphPort = GraphPort.input(id, GraphSchema.ANY, label = key)

    /** An array item port at [index]. */
    fun itemPort(id: String, index: Int): GraphPort = GraphPort.input(id, GraphSchema.ANY, label = index.toString())

    /** A port id with [prefix] that [node] does not use yet. */
    fun freshPortId(node: GraphNode, prefix: String): String {
        val used = node.inputs.mapTo(HashSet()) { it.id }
        var i = node.inputs.size + 1
        while ("$prefix$i" in used) i++
        return "$prefix$i"
    }

    private val numberSyntax = Regex("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?")

    /** Whether [text] is a JSON number exactly (RFC 8259: no leading +, no leading zeros, no bare dot). */
    fun isNumber(text: String): Boolean = numberSyntax.matches(text)

    // ------------------------------------------------------------------ graph → JSON

    /** Something wrong with the graph as a document: a [message], about [nodeId] when there is one. */
    data class Issue(val message: String, val nodeId: String? = null, val fatal: Boolean = false)

    /** The document a graph describes ([value] null when it cannot be built) and what is wrong with it. */
    data class Result(val value: JsonValue?, val issues: List<Issue>)

    /**
     * The JSON value of [graph]'s Document. Unconnected inputs are issues and read as `null`; duplicate keys are
     * issues (the last one wins); a cycle, no Document or more than one are fatal.
     */
    fun toJson(graph: Graph): Result {
        val issues = ArrayList<Issue>()
        val docs = graph.nodes.filter { it.type == DOCUMENT }
        if (docs.isEmpty()) return Result(null, listOf(Issue("There is no Document node: add one and connect the root value to it.", fatal = true)))
        if (docs.size > 1) return Result(null, listOf(Issue("There are ${docs.size} Document nodes: keep one.", docs[1].id, fatal = true)))
        val onPath = HashSet<String>()
        var cycle = false

        fun source(node: GraphNode, port: GraphPort): GraphNode? =
            graph.connectionsInto(PortRef(node.id, port.id)).lastOrNull()?.let { graph.node(it.from.nodeId) }

        fun value(n: GraphNode): JsonValue {
            if (!onPath.add(n.id)) {
                cycle = true
                issues += Issue("${n.title} feeds into itself.", n.id, fatal = true)
                return JsonNull
            }
            fun input(p: GraphPort, what: String): JsonValue {
                val from = source(n, p)
                if (from == null) {
                    issues += Issue("$what has no value: it is written as null.", n.id)
                    return JsonNull
                }
                return value(from)
            }
            val out: JsonValue = when (n.type) {
                OBJECT -> {
                    val members = LinkedHashMap<String, JsonValue>()
                    for (p in n.inputs) {
                        val v = input(p, "${n.title}: key \"${p.label}\"")
                        if (p.label in members) issues += Issue("${n.title}: key \"${p.label}\" appears twice; the last one is kept.", n.id)
                        members.remove(p.label)
                        members[p.label] = v
                    }
                    JsonObject(members)
                }
                ARRAY -> JsonArray(n.inputs.mapIndexed { i, p -> input(p, "${n.title}: item $i") })
                STRING -> n.values[VALUE] as? JsonString ?: JsonString("")
                NUMBER -> n.values[VALUE] as? JsonNumber ?: JsonNumber.of(0)
                BOOLEAN -> n.values[VALUE] as? JsonBoolean ?: JsonBoolean(false)
                NULL -> JsonNull
                else -> {
                    issues += Issue("${n.title} is not a JSON value node.", n.id)
                    JsonNull
                }
            }
            onPath.remove(n.id)
            return out
        }

        val doc = docs.single()
        val root = doc.inputs.firstOrNull()?.let { source(doc, it) }
        if (root == null) return Result(null, listOf(Issue("The Document has no value: connect one to its root input.", doc.id, fatal = true)))
        val v = value(root)
        return Result(if (cycle) null else v, issues)
    }

    // ------------------------------------------------------------------ JSON → graph

    /** Horizontal distance between columns of the layout, and the gap between nodes in a column. */
    const val COLUMN_STEP = 320f
    const val ROW_GAP = 24f

    /** What the custom content of an object or array node adds below its ports: one key field row each, then the add button. */
    const val KEY_ROW_HEIGHT = 44f
    const val ADD_ROW_HEIGHT = 36f

    /** The estimated height of [n] as the JSON page shows it (fields and key rows included). */
    fun estimatedHeight(n: GraphNode): Float {
        val base = GraphGeometry(Graph(listOf(n)), schema).estimatedHeight(n)
        return when (n.type) {
            OBJECT -> base + n.inputs.size * KEY_ROW_HEIGHT + ADD_ROW_HEIGHT
            ARRAY -> base + ADD_ROW_HEIGHT
            else -> base
        }
    }

    /**
     * The graph of [value]: a node per value, laid out as a tree from left (leaves) to right (the Document), each
     * subtree in its own band of rows, parents level with their first child.
     */
    fun fromJson(value: JsonValue): Graph {
        val nodes = ArrayList<GraphNode>()
        val wires = ArrayList<GraphConnection>()
        var next = 0
        fun newId(prefix: String) = "$prefix${++next}"

        // First the nodes and wires, with each node's depth; positions after, once the depth is known.
        class Placed(val node: GraphNode, val depth: Int, val children: List<Placed>)

        fun build(v: JsonValue, depth: Int): Placed {
            return when (v) {
                is JsonObject -> {
                    val id = newId("o")
                    val ports = ArrayList<GraphPort>()
                    val kids = ArrayList<Placed>()
                    v.members.entries.forEachIndexed { i, (k, child) ->
                        val port = keyPort("$KEY_PREFIX${i + 1}", k)
                        ports += port
                        val c = build(child, depth + 1)
                        kids += c
                        wires += GraphConnection("w${wires.size + 1}", PortRef(c.node.id, VALUE), PortRef(id, port.id))
                    }
                    Placed(schema.newNode(OBJECT, id, GraphPoint.Zero).copy(inputs = ports), depth, kids)
                }
                is JsonArray -> {
                    val id = newId("a")
                    val ports = ArrayList<GraphPort>()
                    val kids = ArrayList<Placed>()
                    v.items.forEachIndexed { i, child ->
                        val port = itemPort("$ITEM_PREFIX${i + 1}", i)
                        ports += port
                        val c = build(child, depth + 1)
                        kids += c
                        wires += GraphConnection("w${wires.size + 1}", PortRef(c.node.id, VALUE), PortRef(id, port.id))
                    }
                    Placed(schema.newNode(ARRAY, id, GraphPoint.Zero).copy(inputs = ports), depth, kids)
                }
                is JsonString -> Placed(schema.newNode(STRING, newId("s"), GraphPoint.Zero).let { it.copy(values = it.values + (VALUE to v)) }, depth, emptyList())
                is JsonNumber -> Placed(schema.newNode(NUMBER, newId("n"), GraphPoint.Zero).let { it.copy(values = it.values + (VALUE to v)) }, depth, emptyList())
                is JsonBoolean -> Placed(schema.newNode(BOOLEAN, newId("b"), GraphPoint.Zero).let { it.copy(values = it.values + (VALUE to v)) }, depth, emptyList())
                JsonNull -> Placed(schema.newNode(NULL, newId("z"), GraphPoint.Zero), depth, emptyList())
            }
        }

        val root = build(value, 1)
        val doc = schema.newNode(DOCUMENT, "doc", GraphPoint.Zero)
        wires += GraphConnection("w${wires.size + 1}", PortRef(root.node.id, VALUE), PortRef(doc.id, ROOT))
        fun maxDepth(p: Placed): Int = maxOf(p.depth, p.children.maxOfOrNull(::maxDepth) ?: 0)
        val deepest = maxDepth(root)
        fun x(depth: Int) = (deepest - depth) * COLUMN_STEP

        // Each subtree takes the rows from [top]: its children one under another, the node itself level with the
        // first; returns the bottom of the band.
        fun place(p: Placed, top: Float): Float {
            nodes += p.node.copy(position = GraphPoint(x(p.depth), top))
            var y = top
            for (c in p.children) y = place(c, y) + ROW_GAP
            val ownBottom = top + estimatedHeight(p.node)
            return maxOf(ownBottom, if (p.children.isEmpty()) ownBottom else y - ROW_GAP)
        }
        place(root, 0f)
        nodes += doc.copy(position = GraphPoint(x(0), 0f))
        // The node list in reading order: the Document first, then depth-first as the JSON reads.
        val order = listOf(doc.id) + nodes.filter { it.id != doc.id }.map { it.id }
        val byId = nodes.associateBy { it.id }
        return Graph(order.map { byId.getValue(it) }, wires)
    }
}
