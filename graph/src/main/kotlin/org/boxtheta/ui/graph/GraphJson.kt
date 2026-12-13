package org.boxtheta.ui.graph

/** What is wrong with a graph document. */
public enum class GraphJsonErrorKind {
    /**
     * Not JSON (RFC 8259): an unexpected character, a trailing comma, a duplicate key, … For XML: not well-formed, or
     * what BASIC-XER does not have (an attribute, a namespace, a comment, a processing instruction, a CDATA section,
     * a document type declaration, another XML declaration than `<?xml version="1.0" encoding="UTF-8"?>`).
     */
    Syntax,
    /** `format` is missing or is not `boxtheta.graph`. */
    Format,
    /** `version` is newer than this reader (or not a positive integer). */
    Version,
    /**
     * A member the format does not define (free-form data belongs in `meta`), or, in version 3, a value tagged
     * with an alternative that is not one of `null`, `boolean`, `number`, `string`, `array` and `object`.
     */
    UnknownField,
    /** A required member is missing (in version 3 also: a value with no alternative). */
    MissingField,
    /** A member has the wrong JSON type (a string where a number belongs, …). */
    WrongType,
    /**
     * A member has the right type but an impossible value (an empty id, a number out of range, `"INF"` where a
     * finite number belongs, a version 3 value with two alternatives, values nested too deep, in XML a member given
     * twice or out of order, …).
     */
    InvalidValue,
    /**
     * Two nodes, two connections, two frames or two ports on one side of a node share an id, or (version 3) two
     * members of one `values`, `meta` or `object` list share a name.
     */
    DuplicateId,
    /** A connection names a node or port that does not exist, or joins two inputs or two outputs. */
    DanglingReference,
}

/**
 * Why a graph document was refused: [kind], a [message] for people, the [path] of the offending member
 * (`nodes[2].position.x`, empty for the document), and where it starts in the text ([offset], [line], [column];
 * lines and columns from 1): in JSON the key or array item that holds the offending value, in XML the start tag of
 * the offending element (or the comment, attribute, … that XER does not have). The position is -1 where it is not
 * known.
 */
public data class GraphJsonError(
    val kind: GraphJsonErrorKind,
    val message: String,
    val path: String,
    val offset: Int,
    val line: Int,
    val column: Int,
) {
    override fun toString(): String {
        val where = if (line < 0) "" else "line $line, column $column"
        val at = if (path.isEmpty()) where else if (where.isEmpty()) path else "$where ($path)"
        return if (at.isEmpty()) message else "$at: $message"
    }
}

/** The result of reading a graph document: the graph, or the first error. */
public sealed interface GraphJsonResult {
    public data class Success(val graph: Graph) : GraphJsonResult
    public data class Failure(val error: GraphJsonError) : GraphJsonResult

    /** The graph, or null. */
    public fun graphOrNull(): Graph? = (this as? Success)?.graph
}

/** A graph document that could not be read ([Graph.parseJson]). */
public class GraphJsonException(public val error: GraphJsonError) : RuntimeException(error.toString())

/**
 * The document format: `format` and the newest `version` this code reads and writes. Version 3 is defined by the
 * ASN.1 module `graph/schema/boxtheta-graph.asn` and is exactly the JER (X.697 JSON encoding) of its
 * `GraphDocument`, read and written with asnkit's runtime: node `values` and the `meta` objects are lists of
 * `{"name": …, "value": …}` pairs whose values are tagged with their kind (`{"number": 2}`, `{"string": "…"}`, …).
 * The XER (X.693 XML encoding) of the same value is [Graph.toXml]. Versions 1 and 2, the earlier JSON encoding
 * with those as plain JSON objects (version 2 added `frames`), are still read; the writer always writes version 3.
 * The module, its compiled form and the JSON Schema and XML Schema generated from it ship in this library
 * ([asn1Module], [jsonSchema], [xmlSchema]).
 */
public object GraphJsonFormat {
    public const val FORMAT: String = "boxtheta.graph"
    public const val VERSION: Int = 3

    /** The first version with comment frames. */
    public const val FRAMES_VERSION: Int = 2

    /** The first version that is the JER of `boxtheta-graph.asn` (values and `meta` as name/value lists). */
    public const val JER_VERSION: Int = 3

    /** The ASN.1 module that defines version 3 (`boxtheta-graph.asn`), the format's specification. */
    public val asn1Module: String by lazy { resource("boxtheta-graph.asn").decodeToString() }

    /** The JSON Schema (draft 2020-12) of a version 3 document, generated from [asn1Module] by asnkitcc. */
    public val jsonSchema: String by lazy { resource("boxtheta-graph.schema.json").decodeToString() }

    /** The XML Schema of the XER of a version 3 document ([Graph.toXml]), generated from [asn1Module] by asnkitcc. */
    public val xmlSchema: String by lazy { resource("boxtheta-graph.xsd").decodeToString() }

    internal fun resource(name: String): ByteArray =
        (GraphJsonFormat::class.java.getResourceAsStream("schema/$name") ?: error("missing resource schema/$name"))
            .use { it.readBytes() }
}

/**
 * This graph as a `boxtheta.graph` document, version 3 (the JER of `boxtheta-graph.asn`; [pretty]: two-space
 * indentation). Nodes, connections and frames keep their order; `values`, `meta` and `frames` are written only
 * when not empty; ports always, so the document reads without a schema. Numbers are 64-bit floats, as asnkit holds
 * a `REAL` (`2` is written `2.0`, minus zero `"-0"`); characters outside ASCII are `\u` escapes.
 *
 * @throws IllegalArgumentException if node values or `meta` nest deeper than asnkit encodes (128 levels of the
 *   whole value: about 40 levels of JSON objects in a node's values).
 */
public fun Graph.toJson(pretty: Boolean = true): String = GraphAsn.write(this, GraphAsn.jer, pretty)

/** This graph as a JSON object: the version 3 document (see [toJson]). */
public fun Graph.toJsonValue(): JsonObject = JsonValue.parse(toJson(pretty = false)) as JsonObject

/**
 * Reads a `boxtheta.graph` document, version 1, 2 or 3, with the same rules for each. Unknown members are refused
 * ([GraphJsonErrorKind.UnknownField]); free-form data goes in the `meta` objects, which are kept as they are. A
 * node without `inputs`, `outputs`, `title` or `values` takes them from [schema]'s node type of the same id (or
 * none, and the type id as title); in version 3 such a member given as `null` is left out, as JER has it (X.697
 * 27.3.4). Never throws: every problem is a [GraphJsonResult.Failure] with its position.
 *
 * A version 3 document is decoded by asnkit's strict JER decoder alone; only one with an error is parsed again by
 * this module's reader, to tell where the error is.
 */
public fun Graph.Companion.fromJson(text: String, schema: GraphSchema? = null): GraphJsonResult {
    // A version 3 document without an error, as almost every document is, is read by asnkit's strict decoder alone.
    // Any other is parsed by this module's reader: versions 1 and 2, and the errors, with their positions.
    GraphAsn.readJerOrNull(text, schema)?.let { return GraphJsonResult.Success(it) }
    val root = try {
        JsonValue.parse(text)
    } catch (e: JsonSyntaxException) {
        val msg = e.message!!.substringBeforeLast(" at line ")
        return GraphJsonResult.Failure(GraphJsonError(GraphJsonErrorKind.Syntax, msg, "", e.offset, e.line, e.column))
    }
    return try {
        val legacy = GraphDecoder(text, schema)
        val version = legacy.formatAndVersion(root)
        GraphJsonResult.Success(if (version < GraphJsonFormat.JER_VERSION) legacy.graph(root, version) else GraphAsn.readJer(text, root, schema))
    } catch (e: GraphJsonException) {
        GraphJsonResult.Failure(e.error)
    }
}

/** As [fromJson], but throws [GraphJsonException] for a document that cannot be read. */
public fun Graph.Companion.parseJson(text: String, schema: GraphSchema? = null): Graph = when (val r = fromJson(text, schema)) {
    is GraphJsonResult.Success -> r.graph
    is GraphJsonResult.Failure -> throw GraphJsonException(r.error)
}

/**
 * Reads versions 1 and 2 (the JSON encoding before version 3) into a [Graph], failing with the offending member's
 * path and position; and, for every version, the document's `format` and `version`.
 */
internal class GraphDecoder(private val text: String, private val schema: GraphSchema?) {

    /** A value and where it is: its path, and the offset of the member key or array item that holds it. */
    private class At(val value: JsonValue, val path: String, val offset: Int)

    private fun fail(kind: GraphJsonErrorKind, at: Int, path: String, message: String): Nothing {
        val (l, c) = lineAndColumn(text, at)
        throw GraphJsonException(GraphJsonError(kind, message, path, at, l, c))
    }

    private fun obj(a: At, allowed: Set<String>): JsonObject {
        val o = a.value as? JsonObject ?: fail(GraphJsonErrorKind.WrongType, a.offset, a.path, "expected an object, found ${describe(a.value)}")
        for (k in o.members.keys) {
            if (k !in allowed) {
                val at = o.keyOffsets?.get(k) ?: a.offset
                fail(GraphJsonErrorKind.UnknownField, at, join(a.path, k), "unknown member \"$k\" (allowed: ${allowed.joinToString()}; put free-form data in \"meta\")")
            }
        }
        return o
    }

    private fun member(o: JsonObject, owner: At, key: String): At? {
        val v = o.members[key] ?: return null
        return At(v, join(owner.path, key), o.keyOffsets?.get(key) ?: owner.offset)
    }

    private fun required(o: JsonObject, owner: At, key: String): At =
        member(o, owner, key) ?: fail(GraphJsonErrorKind.MissingField, owner.offset, owner.path, "missing member \"$key\"")

    private fun string(a: At, nonEmpty: Boolean = false): String {
        val s = (a.value as? JsonString)?.value ?: fail(GraphJsonErrorKind.WrongType, a.offset, a.path, "expected a string, found ${describe(a.value)}")
        if (nonEmpty && s.isEmpty()) fail(GraphJsonErrorKind.InvalidValue, a.offset, a.path, "must not be empty")
        return s
    }

    private fun number(a: At): Double {
        val n = a.value as? JsonNumber ?: fail(GraphJsonErrorKind.WrongType, a.offset, a.path, "expected a number, found ${describe(a.value)}")
        val d = n.toDouble()
        if (!d.isFinite() || !d.toFloat().isFinite()) fail(GraphJsonErrorKind.InvalidValue, a.offset, a.path, "number out of range: ${n.text}")
        return d
    }

    private fun bool(a: At): Boolean =
        (a.value as? JsonBoolean)?.value ?: fail(GraphJsonErrorKind.WrongType, a.offset, a.path, "expected true or false, found ${describe(a.value)}")

    private fun array(a: At): List<At> {
        val arr = a.value as? JsonArray ?: fail(GraphJsonErrorKind.WrongType, a.offset, a.path, "expected an array, found ${describe(a.value)}")
        return arr.items.mapIndexed { i, v -> At(v, "${a.path}[$i]", arr.itemOffsets?.getOrNull(i) ?: a.offset) }
    }

    private fun meta(o: JsonObject, owner: At): JsonObject {
        val a = member(o, owner, "meta") ?: return JsonObject.Empty
        return a.value as? JsonObject ?: fail(GraphJsonErrorKind.WrongType, a.offset, a.path, "expected an object, found ${describe(a.value)}")
    }

    private fun rootAt(value: JsonValue) = At(value, "", (value as? JsonObject)?.offset?.coerceAtLeast(0) ?: 0)

    /** Checks the document's members, `format` and `version` (the same for every version) and returns the version. */
    fun formatAndVersion(value: JsonValue): Long {
        val rootAt = rootAt(value)
        val root = obj(rootAt, setOf("format", "version", "nodes", "connections", "frames", "meta"))
        val format = member(root, rootAt, "format") ?: fail(GraphJsonErrorKind.Format, rootAt.offset, "", "missing \"format\": \"${GraphJsonFormat.FORMAT}\"")
        if (format.value != JsonString(GraphJsonFormat.FORMAT)) {
            fail(GraphJsonErrorKind.Format, format.offset, format.path, "format must be \"${GraphJsonFormat.FORMAT}\", found ${describe(format.value)}")
        }
        val versionAt = member(root, rootAt, "version") ?: fail(GraphJsonErrorKind.Version, rootAt.offset, "", "missing \"version\"")
        val version = (versionAt.value as? JsonNumber)?.toLongOrNull()
            ?: fail(GraphJsonErrorKind.Version, versionAt.offset, versionAt.path, "version must be a whole number, found ${describe(versionAt.value)}")
        if (version < 1 || version > GraphJsonFormat.VERSION) {
            fail(GraphJsonErrorKind.Version, versionAt.offset, versionAt.path, "version $version is not supported (this reader supports 1 to ${GraphJsonFormat.VERSION})")
        }
        return version
    }

    /** A version 1 or 2 document (its format and version already checked). */
    fun graph(value: JsonValue, version: Long): Graph {
        val rootAt = rootAt(value)
        val root = value as JsonObject
        val nodes = array(required(root, rootAt, "nodes")).map(::node)
        val seenNodes = HashMap<String, GraphNode>()
        nodes.forEachIndexed { i, (n, at) ->
            if (seenNodes.put(n.id, n) != null) fail(GraphJsonErrorKind.DuplicateId, at.offset, "nodes[$i].id", "duplicate node id \"${n.id}\"")
        }
        val seenConnections = HashSet<String>()
        val connections = array(required(root, rootAt, "connections")).map { a ->
            val c = connection(a, seenNodes)
            if (!seenConnections.add(c.id)) fail(GraphJsonErrorKind.DuplicateId, a.offset, "${a.path}.id", "duplicate connection id \"${c.id}\"")
            c
        }
        val framesAt = member(root, rootAt, "frames")
        if (framesAt != null && version < GraphJsonFormat.FRAMES_VERSION) {
            fail(GraphJsonErrorKind.UnknownField, framesAt.offset, framesAt.path, "\"frames\" needs version ${GraphJsonFormat.FRAMES_VERSION} or later (this document is version $version)")
        }
        val seenFrames = HashSet<String>()
        val frames = framesAt?.let { array(it) }.orEmpty().map { a ->
            val f = frame(a)
            if (!seenFrames.add(f.id)) fail(GraphJsonErrorKind.DuplicateId, a.offset, "${a.path}.id", "duplicate frame id \"${f.id}\"")
            f
        }
        return Graph(nodes.map { it.first }, connections, meta(root, rootAt), frames)
    }

    private fun frame(a: At): GraphFrame {
        val o = obj(a, setOf("id", "title", "position", "size", "meta"))
        val id = string(required(o, a, "id"), nonEmpty = true)
        val title = member(o, a, "title")?.let { string(it) } ?: ""
        val posAt = required(o, a, "position")
        val pos = obj(posAt, setOf("x", "y"))
        val position = GraphPoint(number(required(pos, posAt, "x")).toFloat(), number(required(pos, posAt, "y")).toFloat())
        val sizeAt = required(o, a, "size")
        val size = obj(sizeAt, setOf("width", "height"))
        fun positive(key: String): Float {
            val at = required(size, sizeAt, key)
            val v = number(at).toFloat()
            if (v <= 0f) fail(GraphJsonErrorKind.InvalidValue, at.offset, at.path, "must be greater than 0")
            return v
        }
        return GraphFrame(id, title, position, positive("width"), positive("height"), meta(o, a))
    }

    private fun node(a: At): Pair<GraphNode, At> {
        val o = obj(a, setOf("id", "type", "title", "position", "inputs", "outputs", "values", "meta"))
        val idAt = required(o, a, "id")
        val id = string(idAt, nonEmpty = true)
        val type = string(required(o, a, "type"), nonEmpty = true)
        val known = schema?.nodeType(type)
        val title = member(o, a, "title")?.let { string(it) } ?: known?.title ?: type
        val posAt = required(o, a, "position")
        val pos = obj(posAt, setOf("x", "y"))
        val position = GraphPoint(number(required(pos, posAt, "x")).toFloat(), number(required(pos, posAt, "y")).toFloat())
        val inputs = member(o, a, "inputs")?.let { ports(it, PortDirection.Input) } ?: known?.inputs ?: emptyList()
        val outputs = member(o, a, "outputs")?.let { ports(it, PortDirection.Output) } ?: known?.outputs ?: emptyList()
        val values = member(o, a, "values")?.let { v ->
            (v.value as? JsonObject)?.members ?: fail(GraphJsonErrorKind.WrongType, v.offset, v.path, "expected an object, found ${describe(v.value)}")
        } ?: known?.defaults ?: emptyMap()
        return GraphNode(id, type, position, title, inputs, outputs, LinkedHashMap(values), meta(o, a)) to idAt
    }

    private fun ports(a: At, direction: PortDirection): List<GraphPort> {
        val seen = HashSet<String>()
        return array(a).map { p ->
            val o = obj(p, setOf("id", "label", "type", "multiple"))
            val idAt = required(o, p, "id")
            val id = string(idAt, nonEmpty = true)
            if (!seen.add(id)) fail(GraphJsonErrorKind.DuplicateId, idAt.offset, idAt.path, "duplicate port id \"$id\"")
            val label = member(o, p, "label")?.let { string(it) } ?: id
            val type = string(required(o, p, "type"), nonEmpty = true)
            val multiple = member(o, p, "multiple")?.let { bool(it) } ?: (direction == PortDirection.Output)
            GraphPort(id, label, type, multiple)
        }
    }

    private fun ref(a: At, nodes: Map<String, GraphNode>, direction: PortDirection): PortRef {
        val o = obj(a, setOf("node", "port"))
        val nodeAt = required(o, a, "node")
        val nodeId = string(nodeAt, nonEmpty = true)
        val portAt = required(o, a, "port")
        val portId = string(portAt, nonEmpty = true)
        val n = nodes[nodeId] ?: fail(GraphJsonErrorKind.DanglingReference, nodeAt.offset, nodeAt.path, "no node \"$nodeId\"")
        if (n.port(direction, portId) == null) {
            fail(GraphJsonErrorKind.DanglingReference, portAt.offset, portAt.path, missingPortMessage(n, direction, portId))
        }
        return PortRef(nodeId, portId)
    }

    private fun connection(a: At, nodes: Map<String, GraphNode>): GraphConnection {
        val o = obj(a, setOf("id", "from", "to"))
        val id = string(required(o, a, "id"), nonEmpty = true)
        val from = ref(required(o, a, "from"), nodes, PortDirection.Output)
        val to = ref(required(o, a, "to"), nodes, PortDirection.Input)
        return GraphConnection(id, from, to)
    }

    private fun join(path: String, key: String) = if (path.isEmpty()) key else "$path.$key"

    private fun describe(v: JsonValue): String = when (v) {
        JsonNull -> "null"
        is JsonBoolean -> v.value.toString()
        is JsonNumber -> "the number ${v.text}"
        is JsonString -> "the string \"${v.value.take(40)}\""
        is JsonArray -> "an array"
        is JsonObject -> "an object"
    }
}

/** Why a connection end names no port of node [n]: "node "a" has no output "x"", with a hint when it is on the other side. */
internal fun missingPortMessage(n: GraphNode, direction: PortDirection, portId: String): String {
    val side = if (direction == PortDirection.Output) "output" else "input"
    val other = n.port(if (direction == PortDirection.Output) PortDirection.Input else PortDirection.Output, portId) != null
    val hint = if (other) " (it is an ${if (direction == PortDirection.Output) "input" else "output"}: connections go from an output to an input)" else ""
    return "node \"${n.id}\" has no $side \"$portId\"$hint"
}
