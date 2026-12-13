package org.boxtheta.ui.graph

import java.io.StringReader
import javax.xml.XMLConstants
import javax.xml.parsers.SAXParserFactory
import org.boxtheta.asnkitrt.Codec
import org.boxtheta.asnkitrt.ConstraintsException
import org.boxtheta.asnkitrt.DecodeException
import org.boxtheta.asnkitrt.EncodeException
import org.boxtheta.asnkitrt.Options
import org.boxtheta.asnkitrt.Specification
import org.boxtheta.asnkitrt.Step
import org.boxtheta.asnkitrt.Value
import org.boxtheta.asnkitrt.ValueException
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.Locator
import org.xml.sax.SAXParseException
import org.xml.sax.ext.DefaultHandler2

/*
 * Version 3 of the document format: the JER (JSON) and the XER (XML) of `GraphDocument` of boxtheta-graph.asn,
 * encoded and decoded by asnkit's runtime (org.boxtheta.asnkitrt, 2.0.0) from the compiled module shipped in
 * this jar.
 *
 * The runtime's decoders are strict: a member that a SEQUENCE does not have, a CHOICE with no alternative, an
 * unknown one or two of them, a name or a member given twice, and in XML anything BASIC-XER does not have
 * (attributes, namespaces, comments, processing instructions, CDATA sections, another XML declaration, white space
 * before the document element) are errors of the decoder. So a document is decoded by asnkit alone, and the value
 * then checked for what the module cannot say or the runtime does not check ([GraphFromValue]: unique ids,
 * connections that join existing ports, unique names, finite numbers within range, `format`). Only when either
 * fails is the document read a second time, by this module's JSON reader or the JDK's XML parser, to give the
 * error a message in the terms of the format, with its line and column ([Written]): asnkit tells the path of an
 * error and its offset in the data, but in its own terms.
 *
 * XER written with asnkit 2.0.0-rc9 is read as well ([Rc9Xer]).
 */

/**
 * This graph as the XER (X.693 XML encoding) of the version 3 document ([pretty]: two-space indentation): the same
 * value as [toJson], as XML, which the XML Schema [GraphJsonFormat.xmlSchema] describes. Zero is written `0` and
 * minus zero `-0` (with asnkit 2.0.0-rc9 this library wrote `0.0E0` and `-0.0E0`, which [fromXml] still reads);
 * every other byte is as it was.
 *
 * @throws IllegalArgumentException as [toJson], for values nested deeper than asnkit encodes.
 */
public fun Graph.toXml(pretty: Boolean = true): String = GraphAsn.write(this, GraphAsn.xer, pretty)

/**
 * Reads the XER of a version 3 document ([toXml]) with the rules of [fromJson]. The XML is BASIC-XER as asnkit
 * reads it: no attributes, namespaces, comments, processing instructions, CDATA sections or document type
 * declaration, and nothing before the document element but the declaration `<?xml version="1.0"
 * encoding="UTF-8"?>`. An error has the path of the offending element and the line and column of its start tag
 * (or of the offending comment, attribute, …); one of the XML itself has the XML parser's message and position.
 * XER written by asnkit 2.0.0-rc9 (zero as `0.0E0`) is read too. Never throws.
 */
public fun Graph.Companion.fromXml(text: String, schema: GraphSchema? = null): GraphJsonResult = try {
    GraphJsonResult.Success(GraphAsn.readXer(text, schema))
} catch (e: GraphJsonException) {
    GraphJsonResult.Failure(e.error)
}

internal object GraphAsn {
    private const val TYPE = "GraphDocument"

    private val asni: ByteArray by lazy { GraphJsonFormat.resource("boxtheta-graph.asni") }
    val jer: Specification by lazy { Specification.fromAsni(asni, Options(Codec.JER)) }
    val xer: Specification by lazy { Specification.fromAsni(asni, Options(Codec.XER)) }

    /** The alternatives of `JsonValue`, the one CHOICE of the module. */
    private val alternatives = listOf("null", "boolean", "number", "string", "array", "object")

    fun write(graph: Graph, spec: Specification, pretty: Boolean): String {
        val value = toValue(graph)
        val bytes = try {
            if (pretty) spec.encodeIndented(TYPE, value, 2) else spec.encode(TYPE, value)
        } catch (e: EncodeException) {
            throw IllegalArgumentException("the graph cannot be written as a version 3 document: ${e.message}", e)
        }
        return bytes.decodeToString()
    }

    /**
     * [text] as a version 3 JSON document read by asnkit alone, or null if it is not one that reads without an error:
     * [fromJson] then reads it again with this module's reader, for versions 1 and 2 and for the error's position.
     */
    fun readJerOrNull(text: String, schema: GraphSchema?): Graph? = try {
        GraphFromValue(schema, null) { -1 }.graph(decodeOrThrow(jer, text.removePrefix("\uFEFF")))
    } catch (_: ValueException) {
        null
    } catch (_: GraphJsonException) {
        null
    }

    /** A version 3 JSON document with an error, [root] being its text parsed by this module's strict reader. */
    fun readJer(text: String, root: JsonValue, schema: GraphSchema?): Graph {
        val written = WrittenJson(text, root)
        val value = decode(jer, text.removePrefix("\uFEFF"), written)
        return GraphFromValue(schema, text, written::offset).graph(value)
    }

    fun readXer(text: String, schema: GraphSchema?): Graph {
        val body = Rc9Xer.normalize(text)
        try {
            return GraphFromValue(schema, null) { -1 }.graph(decodeOrThrow(xer, body))
        } catch (_: ValueException) {
        } catch (_: GraphJsonException) {
        }
        // An error: the XML is parsed by the JDK, which reports XML that is not well-formed with its position, and
        // indexes where each element is, for the error that asnkit or GraphFromValue finds.
        val written = WrittenXml.of(text)
        val value = decode(xer, body, written)
        return GraphFromValue(schema, text, written::offset).graph(value)
    }

    private fun decodeOrThrow(spec: Specification, body: String): Value =
        spec.decode(TYPE, body.encodeToByteArray()).also { spec.checkConstraints(TYPE, it) }

    private fun decode(spec: Specification, body: String, written: Written): Value = try {
        decodeOrThrow(spec, body)
    } catch (e: ValueException) {
        throw problem(e, written)
    }

    /** asnkit's error as one of the format: its kind, the path of what is wrong, and a message in the format's terms. */
    private fun problem(e: ValueException, w: Written): GraphJsonException {
        val path: List<Any> = e.location.drop(1).map { if (it is Step.Index) it.index else (it as Step.Name).name }
        val what = e.message.orEmpty().removePrefix(e.path + ": ").removePrefix(e.path + ":")
        val last = path.lastOrNull()
        var at = path
        var kind = GraphJsonErrorKind.WrongType
        var message = what
        var offset: Int? = null
        when {
            e is ConstraintsException -> {
                kind = GraphJsonErrorKind.InvalidValue
                when {
                    path == listOf("version") -> message = "version ${w.scalar(path)?.trim()} is not supported (this encoding is version ${GraphJsonFormat.VERSION})"
                    what.startsWith("Expected a number of characters") -> message = "must not be empty"
                }
            }
            e !is DecodeException -> kind = GraphJsonErrorKind.InvalidValue
            what.startsWith("The type has no member") -> {
                kind = GraphJsonErrorKind.UnknownField
                val inList = path.size >= 3 && path[path.size - 2] is Int && path[path.size - 3] in setOf("values", "meta", "object")
                message = "unknown member \"$last\"" + if (inList) " (a member of a list of values has \"name\" and \"value\")" else " (put free-form data in \"meta\")"
            }
            what.startsWith("Expected a name of an alternative") -> {
                kind = GraphJsonErrorKind.UnknownField
                val name = w.names(path).firstOrNull { it !in alternatives }
                if (name != null) at = path + name
                message = "unknown alternative${name?.let { " \"$it\"" }.orEmpty()} (a value is one of ${alternatives.joinToString()})"
            }
            what.startsWith("Expected one alternative") -> {
                kind = GraphJsonErrorKind.InvalidValue
                val names = w.names(path)
                if (names.size >= 2) {
                    at = path + names[1]
                    message = "a value has one alternative, found \"${names[0]}\" and \"${names[1]}\""
                } else {
                    message = "a value has one alternative"
                }
            }
            what.startsWith("Expected an alternative") -> {
                kind = GraphJsonErrorKind.MissingField
                message = "missing the value: one of ${alternatives.joinToString()}"
            }
            what.startsWith("A member is not found") -> {
                kind = GraphJsonErrorKind.MissingField
                at = path.dropLast(1)
                message = "missing member \"$last\""
            }
            "nested too deeply" in what -> kind = GraphJsonErrorKind.InvalidValue
            "too large for a REAL" in what || "too close to 0" in what -> {
                kind = GraphJsonErrorKind.InvalidValue
                message = "number out of range: ${w.scalar(path)?.trim()} (a number is held as a 64-bit float)"
            }
            what.startsWith("The member is given more than once") || what.startsWith("The member is out of the order") ->
                kind = GraphJsonErrorKind.InvalidValue
            what.startsWith("The document element is not named") || what.startsWith("Expected an element named") ->
                kind = GraphJsonErrorKind.UnknownField
            w is WrittenXml && path.isEmpty() -> {
                // What BASIC-XER does not have of XML: where it is, from the JDK's parse.
                kind = if (what == "Bad XML." && w.depth > XML_DEPTH) GraphJsonErrorKind.InvalidValue else GraphJsonErrorKind.Syntax
                if (kind == GraphJsonErrorKind.InvalidValue) message = "the XML is nested deeper than asnkit reads ($XML_DEPTH elements)"
                offset = w.foreign(what)
            }
        }
        // As for every version, a wrong `format` or `version` is of that kind, whatever is wrong with it.
        when (at.firstOrNull()) {
            "format" -> kind = GraphJsonErrorKind.Format
            "version" -> kind = GraphJsonErrorKind.Version
        }
        return error(kind, at, message, w.text, offset?.let { o -> { _: List<Any> -> o } } ?: w::offset)
    }

    /** asnkit's XER reader stops at 128 levels of elements. */
    private const val XML_DEPTH = 128

    fun error(kind: GraphJsonErrorKind, path: List<Any>, message: String, text: String?, locate: (List<Any>) -> Int): GraphJsonException {
        val offset = locate(path)
        val (line, column) = if (text != null && offset >= 0) lineAndColumn(text, offset) else -1 to -1
        return GraphJsonException(GraphJsonError(kind, message, pathText(path), if (line < 0) -1 else offset, line, column))
    }

    /** `nodes[2].position.x` of `["nodes", 2, "position", "x"]`. */
    fun pathText(path: List<Any>): String = buildString {
        for (step in path) {
            if (step is Int) append('[').append(step).append(']') else {
                if (isNotEmpty()) append('.')
                append(step)
            }
        }
    }

    // Graph → Value

    private fun toValue(g: Graph): Value {
        fun real(v: Float) = Value.Real(v.toDouble())
        fun point(p: GraphPoint) = Value.Map("x" to real(p.x), "y" to real(p.y))
        fun port(p: GraphPort) = Value.Map(
            "id" to Value.Text(p.id),
            "label" to Value.Text(p.label),
            "type" to Value.Text(p.type),
            "multiple" to Value.Boolean(p.multiple),
        )
        fun ref(r: PortRef) = Value.Map("node" to Value.Text(r.nodeId), "port" to Value.Text(r.portId))
        val root = linkedMapOf<String, Value>(
            "format" to Value.Text(GraphJsonFormat.FORMAT),
            "version" to Value.Integer(GraphJsonFormat.VERSION.toLong()),
            "nodes" to Value.List(g.nodes.map { n ->
                val m = linkedMapOf<String, Value>(
                    "id" to Value.Text(n.id),
                    "type" to Value.Text(n.type),
                    "title" to Value.Text(n.title),
                    "position" to point(n.position),
                    "inputs" to Value.List(n.inputs.map(::port)),
                    "outputs" to Value.List(n.outputs.map(::port)),
                )
                if (n.values.isNotEmpty()) m["values"] = members(n.values)
                if (n.meta.members.isNotEmpty()) m["meta"] = members(n.meta.members)
                Value.Map(m)
            }),
            "connections" to Value.List(g.connections.map { c ->
                Value.Map("id" to Value.Text(c.id), "from" to ref(c.from), "to" to ref(c.to))
            }),
        )
        if (g.frames.isNotEmpty()) {
            root["frames"] = Value.List(g.frames.map { f ->
                val m = linkedMapOf<String, Value>(
                    "id" to Value.Text(f.id),
                    "title" to Value.Text(f.title),
                    "position" to point(f.position),
                    "size" to Value.Map("width" to real(f.width), "height" to real(f.height)),
                )
                if (f.meta.members.isNotEmpty()) m["meta"] = members(f.meta.members)
                Value.Map(m)
            })
        }
        if (g.meta.members.isNotEmpty()) root["meta"] = members(g.meta.members)
        return Value.Map(root)
    }

    /** A `JsonObject` of the module: a list of `JsonMember`s. */
    private fun members(m: Map<String, JsonValue>): Value =
        Value.List(m.map { (k, v) -> Value.Map("name" to Value.Text(k), "value" to json(v)) })

    /** A `JsonValue` of the module: the alternative of its kind. A number is the 64-bit float nearest its text. */
    private fun json(v: JsonValue): Value = when (v) {
        JsonNull -> Value.Choice("null", Value.Null)
        is JsonBoolean -> Value.Choice("boolean", Value.Boolean(v.value))
        is JsonNumber -> Value.Choice("number", Value.Real(v.toDouble()))
        is JsonString -> Value.Choice("string", Value.Text(v.value))
        is JsonArray -> Value.Choice("array", Value.List(v.items.map(::json)))
        is JsonObject -> Value.Choice("object", members(v.members))
    }
}

/**
 * A finite 64-bit float as a [JsonNumber]: the fewest digits that read back as it, as asnkit writes a REAL (`0.1`,
 * `5e-324`, `1.5e+16`; whole numbers below 10^16 without a fraction, minus zero `-0`). [Double.toString] is not
 * always that short (`4.9E-324`), and the decimal it gives is then another value.
 */
internal fun jsonNumberOf(d: Double): JsonNumber {
    require(d.isFinite()) { "not finite: $d" }
    if (d == 0.0) return JsonNumber(if (1.0 / d < 0) "-0" else "0")
    if (d == Math.rint(d) && kotlin.math.abs(d) < 1e16) return JsonNumber(d.toLong().toString())
    for (digits in 1..17) {
        val text = String.format(java.util.Locale.ROOT, "%.${digits - 1}e", d)
        if (text.toDouble() != d) continue
        val decimal = java.math.BigDecimal(text)
        val plain = kotlin.math.abs(d) >= 1e-4 && kotlin.math.abs(d) < 1e16
        // The fewest digits never end in 0, so the text has no trailing zeros to drop.
        return JsonNumber(if (plain) decimal.stripTrailingZeros().toPlainString() else text)
    }
    return JsonNumber.of(d)
}

/**
 * A decoded `GraphDocument` value as a [Graph], with the checks the module cannot express. [locate] gives the
 * offset in [text] of a path (or -1, for XER).
 */
private class GraphFromValue(private val schema: GraphSchema?, private val text: String?, private val locate: (List<Any>) -> Int) {

    private fun fail(kind: GraphJsonErrorKind, path: List<Any>, message: String): Nothing =
        throw GraphAsn.error(kind, path, message, text, locate)

    private fun map(v: Value?, path: List<Any>): Value.Map = v as? Value.Map ?: fail(GraphJsonErrorKind.WrongType, path, "expected an object")
    private fun list(v: Value?, path: List<Any>): List<Value> = (v as? Value.List)?.items ?: fail(GraphJsonErrorKind.WrongType, path, "expected an array")
    private fun text(v: Value?, path: List<Any>, nonEmpty: Boolean = false): String {
        val s = (v as? Value.Text)?.value ?: fail(GraphJsonErrorKind.WrongType, path, "expected a string")
        if (nonEmpty && s.isEmpty()) fail(GraphJsonErrorKind.InvalidValue, path, "must not be empty")
        return s
    }

    /** A coordinate or a size: finite, and within the float range. */
    private fun float(v: Value?, path: List<Any>): Float {
        val d = (v as? Value.Real)?.value ?: fail(GraphJsonErrorKind.WrongType, path, "expected a number")
        if (!d.isFinite()) fail(GraphJsonErrorKind.InvalidValue, path, "must be finite, found ${special(d)}")
        val f = d.toFloat()
        if (!f.isFinite()) fail(GraphJsonErrorKind.InvalidValue, path, "number out of range: $d")
        return f
    }

    private fun special(d: Double) = when {
        d.isNaN() -> "\"NaN\""
        d > 0 -> "\"INF\""
        else -> "\"-INF\""
    }

    fun graph(v: Value): Graph {
        val root = map(v, emptyList())
        if (root["format"] != Value.Text(GraphJsonFormat.FORMAT)) {
            fail(GraphJsonErrorKind.Format, listOf("format"), "format must be \"${GraphJsonFormat.FORMAT}\", found \"${(root["format"] as? Value.Text)?.value}\"")
        }
        val version = (root["version"] as? Value.Integer)?.value
        if (version == null || version.toLong() != GraphJsonFormat.VERSION.toLong()) {
            fail(GraphJsonErrorKind.Version, listOf("version"), "version $version is not supported (this encoding is version ${GraphJsonFormat.VERSION})")
        }
        val nodes = list(root["nodes"], listOf("nodes")).mapIndexed { i, n -> node(n, listOf("nodes", i)) }
        val byId = HashMap<String, GraphNode>()
        nodes.forEachIndexed { i, n ->
            if (byId.put(n.id, n) != null) fail(GraphJsonErrorKind.DuplicateId, listOf("nodes", i, "id"), "duplicate node id \"${n.id}\"")
        }
        val seenConnections = HashSet<String>()
        val connections = list(root["connections"], listOf("connections")).mapIndexed { i, c ->
            val at = listOf("connections", i)
            val m = map(c, at)
            val id = text(m["id"], at + "id", nonEmpty = true)
            val from = ref(m["from"], at + "from", byId, PortDirection.Output)
            val to = ref(m["to"], at + "to", byId, PortDirection.Input)
            if (!seenConnections.add(id)) fail(GraphJsonErrorKind.DuplicateId, at + "id", "duplicate connection id \"$id\"")
            GraphConnection(id, from, to)
        }
        val seenFrames = HashSet<String>()
        val frames = (root["frames"]?.let { list(it, listOf("frames")) } ?: emptyList()).mapIndexed { i, f ->
            val frame = frame(f, listOf("frames", i))
            if (!seenFrames.add(frame.id)) fail(GraphJsonErrorKind.DuplicateId, listOf("frames", i, "id"), "duplicate frame id \"${frame.id}\"")
            frame
        }
        return Graph(nodes, connections, obj(root["meta"], listOf("meta")), frames)
    }

    private fun point(v: Value?, path: List<Any>): GraphPoint {
        val m = map(v, path)
        return GraphPoint(float(m["x"], path + "x"), float(m["y"], path + "y"))
    }

    private fun node(v: Value, path: List<Any>): GraphNode {
        val m = map(v, path)
        val id = text(m["id"], path + "id", nonEmpty = true)
        val type = text(m["type"], path + "type", nonEmpty = true)
        val known = schema?.nodeType(type)
        val title = m["title"]?.let { text(it, path + "title") } ?: known?.title ?: type
        val position = point(m["position"], path + "position")
        val inputs = m["inputs"]?.let { ports(it, path + "inputs", PortDirection.Input) } ?: known?.inputs ?: emptyList()
        val outputs = m["outputs"]?.let { ports(it, path + "outputs", PortDirection.Output) } ?: known?.outputs ?: emptyList()
        val values = m["values"]?.let { obj(it, path + "values").members } ?: known?.defaults ?: emptyMap()
        return GraphNode(id, type, position, title, inputs, outputs, LinkedHashMap(values), obj(m["meta"], path + "meta"))
    }

    private fun ports(v: Value, path: List<Any>, direction: PortDirection): List<GraphPort> {
        val seen = HashSet<String>()
        return list(v, path).mapIndexed { i, p ->
            val at = path + i
            val m = map(p, at)
            val id = text(m["id"], at + "id", nonEmpty = true)
            if (!seen.add(id)) fail(GraphJsonErrorKind.DuplicateId, at + "id", "duplicate port id \"$id\"")
            val label = m["label"]?.let { text(it, at + "label") } ?: id
            val type = text(m["type"], at + "type", nonEmpty = true)
            val multiple = (m["multiple"] as? Value.Boolean)?.value ?: (direction == PortDirection.Output)
            GraphPort(id, label, type, multiple)
        }
    }

    private fun ref(v: Value?, path: List<Any>, nodes: Map<String, GraphNode>, direction: PortDirection): PortRef {
        val m = map(v, path)
        val nodeId = text(m["node"], path + "node", nonEmpty = true)
        val portId = text(m["port"], path + "port", nonEmpty = true)
        val n = nodes[nodeId] ?: fail(GraphJsonErrorKind.DanglingReference, path + "node", "no node \"$nodeId\"")
        if (n.port(direction, portId) == null) fail(GraphJsonErrorKind.DanglingReference, path + "port", missingPortMessage(n, direction, portId))
        return PortRef(nodeId, portId)
    }

    private fun frame(v: Value, path: List<Any>): GraphFrame {
        val m = map(v, path)
        val id = text(m["id"], path + "id", nonEmpty = true)
        val title = m["title"]?.let { text(it, path + "title") } ?: ""
        val position = point(m["position"], path + "position")
        val size = map(m["size"], path + "size")
        fun positive(key: String): Float {
            val f = float(size[key], path + "size" + key)
            if (f <= 0f) fail(GraphJsonErrorKind.InvalidValue, path + "size" + key, "must be greater than 0")
            return f
        }
        return GraphFrame(id, title, position, positive("width"), positive("height"), obj(m["meta"], path + "meta"))
    }

    /** A `JsonObject` of the module (absent: empty) as a [JsonObject]: names unique. */
    private fun obj(v: Value?, path: List<Any>): JsonObject {
        if (v == null) return JsonObject.Empty
        val members = LinkedHashMap<String, JsonValue>()
        list(v, path).forEachIndexed { i, item ->
            val m = map(item, path + i)
            val name = text(m["name"], path + i + "name")
            if (name in members) fail(GraphJsonErrorKind.DuplicateId, path + i + "name", "duplicate name \"$name\" (names are unique within an object)")
            members[name] = json(m["value"], path + i + "value")
        }
        return JsonObject(members)
    }

    private fun json(v: Value?, path: List<Any>): JsonValue {
        val c = v as? Value.Choice ?: fail(GraphJsonErrorKind.WrongType, path, "expected a value")
        val at = path + c.name
        return when (c.name) {
            "null" -> JsonNull
            "boolean" -> JsonBoolean((c.value as? Value.Boolean)?.value ?: fail(GraphJsonErrorKind.WrongType, at, "expected true or false"))
            "number" -> {
                val d = (c.value as? Value.Real)?.value ?: fail(GraphJsonErrorKind.WrongType, at, "expected a number")
                when {
                    !d.isFinite() -> fail(GraphJsonErrorKind.InvalidValue, at, "a JSON value has no infinity or NaN, found ${special(d)}")
                    else -> jsonNumberOf(d)
                }
            }
            "string" -> JsonString(text(c.value, at))
            "array" -> JsonArray(list(c.value, at).mapIndexed { i, item -> json(item, at + i) })
            "object" -> obj(c.value, at)
            else -> fail(GraphJsonErrorKind.UnknownField, at, "unknown alternative \"${c.name}\"")
        }
    }
}

/**
 * A document as it was written, for the errors of a version 3 document: where a path is in the text, the names of
 * the members (JSON) or child elements (XML) at a path, and the text of a number or string there.
 */
private sealed interface Written {
    val text: String

    /** The offset of the key, item or start tag that holds [path], or of the deepest of its steps found. */
    fun offset(path: List<Any>): Int
    fun names(path: List<Any>): List<String>
    fun scalar(path: List<Any>): String?
}

/** A JSON document parsed by this module's reader ([root]), which keeps the offset of every key and item. */
private class WrittenJson(override val text: String, private val root: JsonValue) : Written {
    override fun offset(path: List<Any>): Int = walk(path).second

    override fun names(path: List<Any>): List<String> = (walk(path).first as? JsonObject)?.members?.keys?.toList().orEmpty()

    override fun scalar(path: List<Any>): String? = when (val v = walk(path).first) {
        is JsonNumber -> v.text
        is JsonString -> v.value
        else -> null
    }

    /** The value at [path] (null if there is none) and the offset of the deepest step found. */
    private fun walk(path: List<Any>): Pair<JsonValue?, Int> {
        var at = (root as? JsonObject)?.offset?.coerceAtLeast(0) ?: 0
        var current: JsonValue? = root
        for (step in path) {
            when {
                step is Int && current is JsonArray -> {
                    at = current.itemOffsets?.getOrNull(step) ?: at
                    current = current.items.getOrNull(step)
                }
                step is String && current is JsonObject -> {
                    at = current.keyOffsets?.get(step) ?: at
                    current = current.members[step]
                }
                else -> return null to at
            }
        }
        return current to at
    }
}

/**
 * An XML document as the JDK's parser reads it (no document type declaration, no external entities): the offset of
 * the start tag of the element at each path, its child elements and its text, and where the first comment,
 * processing instruction, CDATA section and attribute (or namespace) are, which BASIC-XER does not have.
 */
private class WrittenXml private constructor(override val text: String) : Written {
    private val starts = HashMap<List<Any>, Int>()
    private val children = HashMap<List<Any>, MutableList<String>>()
    private val texts = HashMap<List<Any>, String>()
    private var comment = -1
    private var instruction = -1
    private var cdata = -1
    private var attribute = -1

    /** How deep the elements nest. */
    var depth = 0
        private set

    override fun offset(path: List<Any>): Int {
        for (n in path.size downTo 0) starts[path.subList(0, n)]?.let { return it }
        return 0
    }

    override fun names(path: List<Any>): List<String> = children[path].orEmpty()
    override fun scalar(path: List<Any>): String? = texts[path]

    /** Where what asnkit's error [what] is about is: the first comment, attribute, …; the start of the text for the rest. */
    fun foreign(what: String): Int = when {
        "comments" in what -> comment
        "processing instructions" in what -> instruction
        "CDATA" in what -> cdata
        "attributes" in what || "namespaces" in what -> attribute
        else -> 0
    }.coerceAtLeast(0)

    companion object {
        /** Elements whose children are the items of a SEQUENCE OF: indexed in a path. */
        private val lists = setOf("nodes", "connections", "frames", "inputs", "outputs", "values", "meta", "object", "array")

        /** Parses [text], or throws the [GraphJsonErrorKind.Syntax] error of XML that is not well-formed. */
        fun of(text: String): WrittenXml {
            val w = WrittenXml(text)
            val parser = SAXParserFactory.newDefaultInstance().apply {
                // Not namespace-aware: a namespace declaration is an attribute, and a prefix part of the name.
                isNamespaceAware = false
                setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                setFeature("http://xml.org/sax/features/external-general-entities", false)
                setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            }.newSAXParser()
            // The secure default (100 levels) is below what asnkit reads (128): parse deeper, to tell which it is.
            parser.setProperty("jdk.xml.maxElementDepth", "1000")
            val handler = w.Handler()
            parser.setProperty("http://xml.org/sax/properties/lexical-handler", handler)
            try {
                parser.parse(InputSource(StringReader(text)), handler)
            } catch (e: SAXParseException) {
                val line = e.lineNumber.coerceAtLeast(1)
                val column = e.columnNumber.coerceAtLeast(1)
                val offset = w.offsetOf(line, column)
                throw GraphJsonException(GraphJsonError(GraphJsonErrorKind.Syntax, e.message.orEmpty(), "", offset, line, column))
            }
            return w
        }
    }

    private fun offsetOf(line: Int, column: Int): Int {
        var l = 1
        var i = 0
        while (l < line && i < text.length) {
            if (text[i] == '\n') l++
            i++
        }
        return (i + column - 1).coerceIn(0, text.length)
    }

    private inner class Handler : DefaultHandler2() {
        /** Each open element: its path and how many children it has had. */
        private val open = ArrayList<Pair<List<Any>, IntArray>>()
        private val names = ArrayList<String>()
        private val textOf = ArrayList<StringBuilder>()
        private var locator: Locator? = null

        override fun setDocumentLocator(locator: Locator) {
            this.locator = locator
        }

        /** The offset where the parser is. */
        private fun here(): Int = locator?.let { offsetOf(it.lineNumber.coerceAtLeast(1), it.columnNumber.coerceAtLeast(1)) } ?: 0

        /** The offset of the last [marker] before where the parser is: the start of what it has just read. */
        private fun back(marker: String): Int = text.lastIndexOf(marker, (here() - 1).coerceAtLeast(0)).coerceAtLeast(0)

        override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
            val start = back("<")
            if (attribute < 0 && (attributes.length > 0 || ':' in qName)) attribute = start
            val path: List<Any> = when (val parent = open.lastOrNull()) {
                null -> emptyList()
                else -> {
                    val index = parent.second[0]++
                    children.getOrPut(parent.first) { ArrayList() } += qName
                    when (names.last()) {
                        // The items of an array are the alternatives themselves: the item, then the alternative.
                        "array" -> (parent.first + index).also {
                            starts.putIfAbsent(it, start)
                            children.getOrPut(it) { ArrayList() } += qName
                        } + qName
                        in lists -> parent.first + index
                        else -> parent.first + qName
                    }
                }
            }
            starts.putIfAbsent(path, start)
            open += path to intArrayOf(0)
            names += qName
            textOf += StringBuilder()
            depth = maxOf(depth, open.size)
        }

        override fun endElement(uri: String, localName: String, qName: String) {
            val (path, count) = open.removeAt(open.lastIndex)
            names.removeAt(names.lastIndex)
            val content = textOf.removeAt(textOf.lastIndex)
            if (count[0] == 0) texts.putIfAbsent(path, content.toString())
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            textOf.lastOrNull()?.appendRange(ch, start, start + length)
        }

        override fun comment(ch: CharArray, start: Int, length: Int) {
            if (comment < 0) comment = back("<!--")
        }

        override fun processingInstruction(target: String, data: String) {
            if (instruction < 0) instruction = back("<?")
        }

        override fun startCDATA() {
            if (cdata < 0) cdata = back("<![CDATA[")
        }
    }
}

/**
 * XER as asnkit 2.0.0-rc9 wrote it, which asnkit 2.0.0 does not read: a REAL zero was `0.0E0` and minus zero
 * `-0.0E0`, which are not X.680 realnumbers (2.0.0 writes `0` and `-0`, and reads the others only when lenient, a
 * mode that would take much else too). The XML this library wrote with rc9 has them wherever a position, a size or a
 * number is 0, so exactly these two texts are rewritten before decoding, as 2.0.0 writes them, and only as the whole
 * text of an element of a REAL of the module (`x`, `y`, `width`, `height`, `number`): no element of a string has
 * those names, and markup cannot appear in text. Every other REAL that rc9 wrote (`4.0E1`, `0.1E0`, `-1.6E1`,
 * `5.0E-324`, …) is a realnumber that 2.0.0 reads as it is.
 */
internal object Rc9Xer {
    private val zero = Regex("<(x|y|width|height|number)>(-?)0\\.0E0</\\1>")

    fun normalize(text: String): String =
        if ("0.0E0</" !in text) text else zero.replace(text) { m -> "<${m.groupValues[1]}>${m.groupValues[2]}0</${m.groupValues[1]}>" }
}
