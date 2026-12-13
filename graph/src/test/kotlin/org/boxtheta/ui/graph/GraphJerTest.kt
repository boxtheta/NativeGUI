package org.boxtheta.ui.graph

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Graphs and documents shared by the version 3 tests and the asnkitcc tests ([GraphSchemaToolTest]). */
object JerFixtures {
    /** Every kind of JSON value, nested. */
    val nested: JsonValue = jsonObjectOf(
        "null" to JsonNull,
        "yes" to JsonBoolean(true),
        "no" to JsonBoolean(false),
        "number" to JsonNumber("-12.5e-3"),
        "string" to JsonString("text"),
        "array" to JsonArray(
            listOf(
                JsonArray(emptyList()),
                JsonObject.Empty,
                JsonNull,
                JsonArray(listOf(jsonObjectOf("deep" to JsonArray(listOf(JsonNumber.of(1), JsonString("x"), JsonBoolean(false)))))),
            ),
        ),
        "object" to jsonObjectOf("" to JsonString(""), "inner" to jsonObjectOf("k" to JsonArray(listOf(JsonNull)))),
    )

    val strings: List<String> = listOf(
        "",
        "\"quoted\" \\ back\\slash /",
        "tab\tnew\nline\rnul\u0000unit\u001fdel\u007f",
        "é ü € 中文",
        "  ",
        "😀 𝄞",
        "{\"not\": [\"json\"]}",
        " leading and trailing ",
    )

    /** Numbers that are 64-bit floats (as a REAL is in asnkit), so they come back with the same value. */
    val floatNumbers: List<String> = listOf("0", "-0", "-0.0", "1", "-1", "0.1", "1.5e+16", "1E-7", "2.5E3", "1e308", "5e-324", "123.456", "-0.75")

    /** Numbers that are not 64-bit floats: version 3 rounds them (the first two to infinity, which is refused). */
    val exactNumbers: List<String> = listOf("1e400", "-1e400", "12345678901234567890123", "0.1000000000000000000001", "1e-400")

    /** [g] with every number of its values and meta rounded to the 64-bit float nearest it, as version 3 holds it. */
    fun rounded(g: Graph): Graph {
        fun r(v: JsonValue): JsonValue = when (v) {
            is JsonNumber -> jsonNumberOf(v.toDouble())
            is JsonArray -> JsonArray(v.items.map(::r))
            is JsonObject -> JsonObject(v.members.mapValues { r(it.value) })
            else -> v
        }
        fun r(o: JsonObject) = r(o as JsonValue) as JsonObject
        return g.copy(
            nodes = g.nodes.map { n -> n.copy(values = n.values.mapValues { r(it.value) }, meta = r(n.meta)) },
            meta = r(g.meta),
            frames = g.frames.map { it.copy(meta = r(it.meta)) },
        )
    }

    /** A graph with every construct of the format: every value kind, meta at all three levels, frames, odd strings. */
    fun everything(numbers: List<String> = floatNumbers): Graph = Graph(
        nodes = listOf(
            GraphNode(
                "n1", "kitchen", GraphPoint(-0f, 0.1f), "All of it",
                inputs = listOf(GraphPort.input("i", "number"), GraphPort.input("many", GraphSchema.ANY, label = "", multiple = true)),
                outputs = listOf(GraphPort.output("o", "number"), GraphPort.output("single", "text", label = "Single", multiple = false)),
                values = linkedMapOf(
                    "nested" to nested,
                    "numbers" to JsonArray(numbers.map(::JsonNumber)),
                    "strings" to JsonArray(strings.map(::JsonString)),
                    "" to JsonNull,
                    "flag" to JsonBoolean(true),
                ),
                meta = jsonObjectOf("node" to JsonString("meta"), "list" to JsonArray(listOf(JsonNumber.of(1)))),
            ),
            GraphNode("n2", "sink", GraphPoint(Float.MAX_VALUE, -Float.MAX_VALUE), "Ünïcödé \"title\"\n", inputs = listOf(GraphPort.input("in", "number"))),
            GraphNode(
                "n3 with spaces/é", "empty", GraphPoint(Float.MIN_VALUE, 1e-30f), "",
                values = linkedMapOf("empty object" to JsonObject.Empty, "empty array" to JsonArray(emptyList())),
            ),
        ),
        connections = listOf(
            GraphConnection("w1", PortRef("n1", "o"), PortRef("n2", "in")),
            GraphConnection("w 2", PortRef("n1", "single"), PortRef("n1", "many")),
        ),
        meta = jsonObjectOf("app" to jsonObjectOf("revision" to JsonNumber.of(3)), "strings" to JsonArray(strings.map(::JsonString))),
        frames = listOf(
            GraphFrame("f1", "", GraphPoint(-16f, -16f), 240f, 200f),
            GraphFrame("f2", "Frame \"two\"", GraphPoint(0.5f, 0.25f), 1e-3f, 3e38f, meta = jsonObjectOf("color" to JsonString("signal"))),
        ),
    )

    /** The README example as a version 1 document (the format before version 3). */
    val readmeV1 = """
        {
          "format": "boxtheta.graph",
          "version": 1,
          "nodes": [
            {
              "id": "c1", "type": "constant", "title": "Constant", "position": { "x": 40, "y": 40 },
              "inputs": [], "outputs": [ { "id": "value", "label": "value", "type": "number", "multiple": true } ],
              "values": { "value": 2 }
            },
            {
              "id": "fmt", "type": "format", "title": "Format", "position": { "x": 300, "y": 40 },
              "inputs": [ { "id": "value", "label": "value", "type": "number", "multiple": false } ],
              "outputs": [ { "id": "text", "label": "text", "type": "text", "multiple": true } ],
              "values": { "template": "sum = {}" },
              "meta": { "note": "kept as written" }
            }
          ],
          "connections": [
            { "id": "w1", "from": { "node": "c1", "port": "value" }, "to": { "node": "fmt", "port": "value" } }
          ],
          "meta": { "app": { "revision": 3 } }
        }
    """.trimIndent()

    /** The example of graph/README.md, "JSON format" (version 3): the version 1 example plus a frame. */
    val readmeV3 = """
        {
          "format": "boxtheta.graph",
          "version": 3,
          "nodes": [
            {
              "id": "c1",
              "type": "constant",
              "title": "Constant",
              "position": { "x": 40, "y": 40 },
              "inputs": [],
              "outputs": [
                { "id": "value", "label": "value", "type": "number", "multiple": true }
              ],
              "values": [
                { "name": "value", "value": { "number": 2 } }
              ]
            },
            {
              "id": "fmt",
              "type": "format",
              "title": "Format",
              "position": { "x": 300, "y": 40 },
              "inputs": [
                { "id": "value", "label": "value", "type": "number", "multiple": false }
              ],
              "outputs": [
                { "id": "text", "label": "text", "type": "text", "multiple": true }
              ],
              "values": [
                { "name": "template", "value": { "string": "sum = {}" } }
              ],
              "meta": [
                { "name": "note", "value": { "string": "kept as written" } }
              ]
            }
          ],
          "connections": [
            { "id": "w1", "from": { "node": "c1", "port": "value" }, "to": { "node": "fmt", "port": "value" } }
          ],
          "frames": [
            { "id": "f1", "title": "Inputs", "position": { "x": 16, "y": -16 }, "size": { "width": 240, "height": 200 } }
          ],
          "meta": [
            { "name": "app", "value": { "object": [ { "name": "revision", "value": { "number": 3 } } ] } }
          ]
        }
    """.trimIndent()

    /** A version 2 document: frames, meta on a frame, nested values, defaults left out. */
    val v2 = """
        {"format":"boxtheta.graph","version":2,
         "nodes":[{"id":"k","type":"constant","position":{"x":-0.5,"y":1e2},
                   "values":{"value":1.50,"list":[1,"two",null,{"three":[true]}],"big":12345678901234567890123}},
                  {"id":"p","type":"t","title":"","position":{"x":0,"y":0},"inputs":[{"id":"i","type":"number"}],"outputs":[]}],
         "connections":[{"id":"w","from":{"node":"k","port":"value"},"to":{"node":"p","port":"i"}}],
         "frames":[{"id":"f","position":{"x":0,"y":0},"size":{"width":64,"height":64.5},"meta":{"c":"x"}}],
         "meta":{}}
    """.trimIndent()

    /** The checked-in module and schemas (graph/schema), as the build passes them to the tests. */
    fun schemaFile(name: String): File = File(System.getProperty("boxtheta.schemaDir") ?: "schema", name)
}

/** Version 3: the JER of `boxtheta-graph.asn` (and its XER), through asnkit's runtime; versions 1 and 2 still read. */
class GraphJerTest {
    private val s = GraphFixtures.schema()

    private fun failure(text: String, schema: GraphSchema? = null): GraphJsonError {
        val r = Graph.fromJson(text, schema)
        assertIs<GraphJsonResult.Failure>(r, "expected a failure for $text")
        return r.error
    }

    private fun xmlFailure(text: String): GraphJsonError {
        val r = Graph.fromXml(text)
        assertIs<GraphJsonResult.Failure>(r, "expected a failure for $text")
        return r.error
    }

    /** Asserts [e] is of [kind] at [path], positioned at the first [marker] in [text] (after [after], if given). */
    private fun assertAt(e: GraphJsonError, kind: GraphJsonErrorKind, path: String, text: String, marker: String, after: String? = null) {
        val from = after?.let { text.indexOf(it).also { i -> assertTrue(i >= 0, it) } } ?: 0
        val at = text.indexOf(marker, from)
        assertTrue(at >= 0, "no $marker in the text")
        assertEquals(kind to path, e.kind to e.path, e.toString())
        assertEquals(at, e.offset, "offset of $e")
        assertEquals(lineAndColumn(text, at), e.line to e.column, e.toString())
    }

    @Test fun theReadmeExampleIsTheVersionOneExampleWithAFrame() {
        val v3 = Graph.parseJson(JerFixtures.readmeV3)
        val v1 = Graph.parseJson(JerFixtures.readmeV1)
        assertEquals(v1.copy(frames = listOf(GraphFrame("f1", "Inputs", GraphPoint(16f, -16f), 240f, 200f))), v3)
        assertTrue(s.validate(v3).isEmpty())
        assertEquals(v3, Graph.parseJson(v3.toJson()))
    }

    @Test fun everyConstructRoundTripsInJsonAndXml() {
        val g = JerFixtures.everything()
        for (pretty in listOf(true, false)) {
            val text = g.toJson(pretty)
            assertEquals(g, Graph.parseJson(text))
            assertEquals(g, Graph.parseJson(text, s))
            // The writer is canonical: what it reads, it writes back the same.
            assertEquals(text, Graph.parseJson(text).toJson(pretty))
            val xml = g.toXml(pretty)
            assertEquals(g, Graph.fromXml(xml).graphOrNull(), xml.take(500))
            assertEquals(g, Graph.fromXml(xml, s).graphOrNull())
            assertEquals(xml, Graph.fromXml(xml).graphOrNull()!!.toXml(pretty))
        }
        assertEquals(Graph.Empty, Graph.parseJson(Graph.Empty.toJson()))
        assertEquals(Graph.Empty, Graph.fromXml(Graph.Empty.toXml()).graphOrNull())
        assertEquals("""{"format":"boxtheta.graph","version":3,"nodes":[],"connections":[]}""", Graph.Empty.toJson(pretty = false))
        assertEquals("<GraphDocument><format>boxtheta.graph</format><version>3</version><nodes /><connections /></GraphDocument>", Graph.Empty.toXml(pretty = false))
        // Everything but ASCII is escaped, as asnkit writes JER and XER.
        assertTrue("\\u00e9" in g.toJson() && "&#233;" in g.toXml())
    }

    @Test fun numbersAre64BitFloatsAndMinusZeroIsTheStringMinusZero() {
        val g = JerFixtures.everything(listOf("-0", "-0.0e7", "0.10", "2", "1E-7", "1.5e16", "12345678901234567890123", "1e-400"))
        val text = g.toJson(pretty = false)
        assertTrue(""""position":{"x":"-0","y":0.10000000149011612}""" in text, text)
        assertTrue("""[{"number":"-0"},{"number":"-0"},{"number":0.1},{"number":2.0},{"number":1e-07},{"number":1.5e+16},{"number":1.2345678901234568e+22},{"number":0.0}]""" in text, text)
        val back = Graph.parseJson(text)
        assertEquals(JerFixtures.rounded(g), back)
        assertEquals((-0f).toBits(), back.node("n1")!!.position.x.toBits())
        val numbers = (back.node("n1")!!.values["numbers"] as JsonArray).items.map { (it as JsonNumber).text }
        assertEquals("-0", numbers[0])
        // Any JSON number reads, as JER has it: 1, 1.0, 1e-05, 1.5e+16; and "-0", also where a coordinate is.
        val any = """{"format":"boxtheta.graph","version":3,"nodes":[{"id":"a","type":"t","position":{"x":"-0","y":1e-05},
            "values":[{"name":"n","value":{"array":[{"number":1},{"number":1.0},{"number":1.5e+16},{"number":"-0"}]}}]}],"connections":[]}"""
        val a = Graph.parseJson(any).node("a")!!
        assertEquals(GraphPoint(-0f, 1e-5f), a.position)
        assertEquals(JsonArray(listOf(JsonNumber.of(1), JsonNumber.of(1), JsonNumber("1.5e16"), JsonNumber.of(0))), a.values["n"])
        // A number beyond the float range becomes infinity, which JER writes "INF" and a value cannot hold.
        val huge = JerFixtures.everything(listOf("1e400")).toJson(pretty = false)
        assertTrue("""{"name":"numbers","value":{"array":[{"number":"INF"}]}}""" in huge, huge)
        val e = failure(huge)
        assertAt(e, GraphJsonErrorKind.InvalidValue, "nodes[0].values[1].value.array[0].number", huge, "\"number\":\"INF\"")
        // Changed with asnkit 2.0.0-rc91: a JSON number beyond the 64-bit float range is an error of the decoder, where
        // rc9 read 1e400 as "INF" (refused all the same, as above) and 1e-400 as 0 (read). It is "number out of range".
        fun literal(x: String, n: String) = """{"format":"boxtheta.graph","version":3,"nodes":[{"id":"a","type":"t","position":{"x":$x,"y":0},""" +
            """"values":[{"name":"v","value":{"number":$n}}]}],"connections":[]}"""
        for (n in listOf("1e400", "-1e400", "1e-400", "1" + "0".repeat(400))) {
            val inValue = literal("0", n)
            val v = failure(inValue)
            assertAt(v, GraphJsonErrorKind.InvalidValue, "nodes[0].values[0].value.number", inValue, "\"number\":$n")
            assertTrue("number out of range: $n" in v.message, v.message)
            val inPosition = literal(n, "1")
            assertAt(failure(inPosition), GraphJsonErrorKind.InvalidValue, "nodes[0].position.x", inPosition, "\"x\"")
        }
        // Changed with rc91: a JSON number is the value it denotes, so -0, -0.0 and -0e0 are plus zero (rc9 read -0.0
        // and -0e0 as minus zero); minus zero is only the string "-0", which is what this library writes.
        for (minus in listOf("-0", "-0.0", "-0e0")) {
            val g = Graph.parseJson(literal(minus, minus))
            assertEquals(0f.toBits(), g.node("a")!!.position.x.toBits(), minus)
            assertEquals(JsonNumber("0").text, (g.node("a")!!.values["v"] as JsonNumber).text, minus)
        }
        val minusZero = Graph.parseJson(literal("\"-0\"", "\"-0\""))
        assertEquals((-0f).toBits(), minusZero.node("a")!!.position.x.toBits())
        assertEquals("-0", (minusZero.node("a")!!.values["v"] as JsonNumber).text)
    }

    @Test fun absentListsComeFromTheSchemaAndEmptyListsStayEmpty() {
        val absent = """{"format":"boxtheta.graph","version":3,"nodes":[{"id":"k","type":"constant","position":{"x":0,"y":0}}],"connections":[]}"""
        val withSchema = Graph.parseJson(absent, s).node("k")!!
        assertEquals("Constant", withSchema.title)
        assertEquals(GraphFixtures.constant.outputs, withSchema.outputs)
        assertEquals(mapOf("value" to JsonNumber.of(0)), withSchema.values)
        val without = Graph.parseJson(absent).node("k")!!
        assertEquals(GraphNode("k", "constant", GraphPoint.Zero, "constant"), without)
        val empty = """{"format":"boxtheta.graph","version":3,"nodes":[{"id":"k","type":"constant","position":{"x":0,"y":0},
            "inputs":[],"outputs":[],"values":[],"meta":[]}],"connections":[],"frames":[],"meta":[]}"""
        assertEquals(Graph(listOf(GraphNode("k", "constant", GraphPoint.Zero, "Constant"))), Graph.parseJson(empty, s))
        // Port defaults (`label` the id, `multiple` by side) and a frame's empty title, as in versions 1 and 2.
        val ports = """{"format":"boxtheta.graph","version":3,"nodes":[{"id":"k","type":"t","position":{"x":0,"y":0},
            "inputs":[{"id":"i","type":"n"}],"outputs":[{"id":"o","type":"n"}]}],"connections":[],
            "frames":[{"id":"f","position":{"x":0,"y":0},"size":{"width":1,"height":1}}]}"""
        val g = Graph.parseJson(ports)
        assertEquals(GraphPort("i", "i", "n", false), g.node("k")!!.inputs.single())
        assertEquals(GraphPort("o", "o", "n", true), g.node("k")!!.outputs.single())
        assertEquals("", g.frames.single().title)
        // Changed with asnkit 2.0.0-rc91 (X.697 27.3.4): null for an OPTIONAL or DEFAULT member is that member left out,
        // where rc9 refused it as the wrong type. So these read as the documents above; a mandatory member is still
        // refused as null. (The JSON Schema asnkitcc generates does not allow null there: GraphSchemaToolTest.)
        val nulls = """{"format":"boxtheta.graph","version":3,"nodes":[{"id":"k","type":"constant","title":null,"position":{"x":0,"y":0},
            "inputs":null,"outputs":null,"values":null,"meta":null}],"connections":[],"frames":null,"meta":null}"""
        assertEquals(withSchema, Graph.parseJson(nulls, s).node("k"))
        assertEquals(without, Graph.parseJson(nulls).node("k"))
        val portNulls = ports.replace("\"type\":\"n\"}", "\"type\":\"n\",\"label\":null,\"multiple\":null}")
            .replace("\"size\":", "\"title\":null,\"meta\":null,\"size\":")
        assertTrue("\"label\":null" in portNulls && "\"title\":null" in portNulls, portNulls)
        assertEquals(g, Graph.parseJson(portNulls))
        val position = absent.replace("{\"x\":0,\"y\":0}", "null")
        assertAt(failure(position), GraphJsonErrorKind.WrongType, "nodes[0].position", position, "\"position\"")
        val id = absent.replace("\"id\":\"k\"", "\"id\":null")
        assertAt(failure(id), GraphJsonErrorKind.WrongType, "nodes[0].id", id, "\"id\"")
    }

    @Test fun versionOneAndTwoDocumentsReadAsBeforeAndRewriteAsVersionThree() {
        val v2 = Graph.parseJson(JerFixtures.v2, s)
        assertEquals(
            Graph(
                listOf(
                    GraphNode(
                        "k", "constant", GraphPoint(-0.5f, 100f), "Constant", outputs = GraphFixtures.constant.outputs,
                        values = mapOf(
                            "value" to JsonNumber("1.50"),
                            "list" to JsonArray(listOf(JsonNumber.of(1), JsonString("two"), JsonNull, jsonObjectOf("three" to JsonArray(listOf(JsonBoolean(true)))))),
                            "big" to JsonNumber("12345678901234567890123"),
                        ),
                    ),
                    GraphNode("p", "t", GraphPoint.Zero, "", inputs = listOf(GraphPort.input("i", "number"))),
                ),
                listOf(GraphConnection("w", PortRef("k", "value"), PortRef("p", "i"))),
                frames = listOf(GraphFrame("f", "", GraphPoint.Zero, 64f, 64.5f, jsonObjectOf("c" to JsonString("x")))),
            ),
            v2,
        )
        // Version 1 and 2 numbers keep their text; written as version 3 they are rounded to 64-bit floats.
        assertEquals(JsonNumber("12345678901234567890123").text, (v2.node("k")!!.values["big"] as JsonNumber).text)
        val legacy = listOf(
            JerFixtures.readmeV1 to listOf(null, s),
            JerFixtures.v2 to listOf(s), // its constant has its ports from the schema
            GraphFixtures.sample(s).toJson().replace("\"version\": 3", "\"version\": 1").let(::legacyValues) to listOf(null, s),
        )
        for ((text, schemas) in legacy) {
            for (schema in schemas) {
                val g = Graph.parseJson(text, schema)
                val rewritten = g.toJson()
                assertTrue("\"version\": 3" in rewritten)
                assertEquals(JerFixtures.rounded(g), Graph.parseJson(rewritten, schema))
                assertEquals(JerFixtures.rounded(g), Graph.parseJson(g.toJson(pretty = false), schema))
                assertEquals(JerFixtures.rounded(g), Graph.fromXml(g.toXml(), schema).graphOrNull())
            }
        }
        assertEquals(Graph.parseJson(JerFixtures.readmeV1), Graph.parseJson(Graph.parseJson(JerFixtures.readmeV1).toJson()))
    }

    /** The sample's version 3 `values` lists as version 1 objects (its values are numbers and strings only). */
    private fun legacyValues(v3: String): String {
        val doc = JsonValue.parse(v3) as JsonObject
        val nodes = (doc["nodes"] as JsonArray).items.map { n ->
            n as JsonObject
            val m = LinkedHashMap(n.members)
            (m["values"] as? JsonArray)?.let { list ->
                m["values"] = JsonObject(list.items.associate { p ->
                    p as JsonObject
                    (p["name"] as JsonString).value to (p["value"] as JsonObject).members.values.single()
                })
            }
            JsonObject(m)
        }
        return JsonWriter.write(JsonObject(LinkedHashMap(doc.members).also { it["nodes"] = JsonArray(nodes) }))
    }

    @Test fun versionThreeShapesAreCheckedWithPathAndPosition() {
        fun doc(values: String) = "{\"format\":\"boxtheta.graph\",\"version\":3,\n\"nodes\":[{\"id\":\"a\",\"type\":\"t\",\"position\":{\"x\":0,\"y\":0},\n" +
            "\"values\":$values}],\n\"connections\":[]}"
        val unknown = doc("""[{"name":"v","value":{"int":1}}]""")
        assertAt(failure(unknown), GraphJsonErrorKind.UnknownField, "nodes[0].values[0].value.int", unknown, "\"int\"")
        val two = doc("""[{"name":"v","value":{"string":"a","number":1}}]""")
        assertAt(failure(two), GraphJsonErrorKind.InvalidValue, "nodes[0].values[0].value.number", two, "\"number\"")
        assertTrue("one alternative" in failure(two).message)
        val none = doc("""[{"name":"v","value":{}}]""")
        assertAt(failure(none), GraphJsonErrorKind.MissingField, "nodes[0].values[0].value", none, "\"value\":{}")
        val wrongMember = doc("""[{"nmae":"v","value":{"null":null}}]""")
        assertAt(failure(wrongMember), GraphJsonErrorKind.UnknownField, "nodes[0].values[0].nmae", wrongMember, "\"nmae\"")
        assertTrue("put free-form data" !in failure(wrongMember).message)
        val missingValue = doc("""[{"name":"v"}]""")
        assertAt(failure(missingValue), GraphJsonErrorKind.MissingField, "nodes[0].values[0]", missingValue, "{\"name\"")
        val dup = doc("""[{"name":"v","value":{"null":null}},{"name":"w","value":{"null":null}},{"name":"v","value":{"boolean":true}}]""")
        assertAt(failure(dup), GraphJsonErrorKind.DuplicateId, "nodes[0].values[2].name", dup, "\"name\":\"v\"", after = "\"w\"")
        val asObject = doc("""{"v":1}""")
        assertAt(failure(asObject), GraphJsonErrorKind.WrongType, "nodes[0].values", asObject, "\"values\"")
        val deep = doc("""[{"name":"v","value":{"array":[{"null":null},{"object":[{"name":"k","value":{"null":0}}]}]}}]""")
        assertAt(failure(deep), GraphJsonErrorKind.WrongType, "nodes[0].values[0].value.array[1].object[0].value.null", deep, "\"null\":0")
        val nameType = doc("""[{"name":1,"value":{"null":null}}]""")
        assertAt(failure(nameType), GraphJsonErrorKind.WrongType, "nodes[0].values[0].name", nameType, "\"name\"")
        val scalar = doc("""[{"name":"v","value":1}]""")
        assertAt(failure(scalar), GraphJsonErrorKind.WrongType, "nodes[0].values[0].value", scalar, "\"value\":1")
        val notList = doc("""[{"name":"v","value":{"array":{}}}]""")
        assertAt(failure(notList), GraphJsonErrorKind.WrongType, "nodes[0].values[0].value.array", notList, "\"array\"")
        // Duplicate names inside a nested object, and in meta at every level.
        val nestedDup = doc("""[{"name":"v","value":{"object":[{"name":"k","value":{"null":null}},{"name":"k","value":{"null":null}}]}}]""")
        assertAt(failure(nestedDup), GraphJsonErrorKind.DuplicateId, "nodes[0].values[0].value.object[1].name", nestedDup, "\"name\":\"k\"", after = "\"value\":{\"null\":null}}")
        val metaDup = """{"format":"boxtheta.graph","version":3,"nodes":[],"connections":[],"meta":[{"name":"m","value":{"null":null}},{"name":"m","value":{"null":null}}]}"""
        assertAt(failure(metaDup), GraphJsonErrorKind.DuplicateId, "meta[1].name", metaDup, "\"name\":\"m\"", after = "}},")
        val frameMeta = """{"format":"boxtheta.graph","version":3,"nodes":[],"connections":[],"frames":[{"id":"f","position":{"x":0,"y":0},"size":{"width":1,"height":1},"meta":{}}]}"""
        assertAt(failure(frameMeta), GraphJsonErrorKind.WrongType, "frames[0].meta", frameMeta, "\"meta\"")
        // The rules of every version: missing members, ids, references, with path and position.
        val noPosition = "{\"format\":\"boxtheta.graph\",\"version\":3,\"nodes\":[{\"id\":\"a\",\"type\":\"t\"}],\"connections\":[]}"
        assertAt(failure(noPosition), GraphJsonErrorKind.MissingField, "nodes[0]", noPosition, "{\"id\"")
        val n = """{"id":"a","type":"t","position":{"x":0,"y":0},"inputs":[{"id":"i","type":"n"}],"outputs":[{"id":"o","type":"n"}]}"""
        val dupNode = """{"format":"boxtheta.graph","version":3,"nodes":[$n,$n],"connections":[]}"""
        assertAt(failure(dupNode), GraphJsonErrorKind.DuplicateId, "nodes[1].id", dupNode, "\"id\":\"a\"", after = "]},")
        val dangling = """{"format":"boxtheta.graph","version":3,"nodes":[$n],"connections":[{"id":"w","from":{"node":"a","port":"i"},"to":{"node":"a","port":"i"}}]}"""
        assertAt(failure(dangling), GraphJsonErrorKind.DanglingReference, "connections[0].from.port", dangling, "\"port\":\"i\"", after = "\"from\"")
        assertTrue("connections go from an output to an input" in failure(dangling).message)
        val emptyId = """{"format":"boxtheta.graph","version":3,"nodes":[{"id":"","type":"t","position":{"x":0,"y":0}}],"connections":[]}"""
        assertEquals(GraphJsonErrorKind.InvalidValue to "nodes[0].id", failure(emptyId).let { it.kind to it.path })
        val dupPort = """{"format":"boxtheta.graph","version":3,"nodes":[{"id":"a","type":"t","position":{"x":0,"y":0},"inputs":[{"id":"i","type":"n"},{"id":"i","type":"n"}]}],"connections":[]}"""
        assertEquals(GraphJsonErrorKind.DuplicateId to "nodes[0].inputs[1].id", failure(dupPort).let { it.kind to it.path })
        val badType = """{"format":"boxtheta.graph","version":3,"nodes":[{"id":"a","type":"t","position":{"x":0,"y":0},"inputs":[{"id":"i","type":"n","multiple":"yes"}]}],"connections":[]}"""
        assertAt(failure(badType), GraphJsonErrorKind.WrongType, "nodes[0].inputs[0].multiple", badType, "\"multiple\"")
    }

    @Test fun numbersAreCheckedLikeJerReals() {
        fun doc(x: String, value: String = "{\"null\":null}") =
            """{"format":"boxtheta.graph","version":3,"nodes":[{"id":"a","type":"t","position":{"x":$x,"y":0},"values":[{"name":"v","value":$value}]}],"connections":[]}"""
        for (special in listOf("\"INF\"", "\"-INF\"", "\"NaN\"")) {
            val t = doc(special)
            assertAt(failure(t), GraphJsonErrorKind.InvalidValue, "nodes[0].position.x", t, "\"x\"")
            val v = doc("0", "{\"number\":$special}")
            assertAt(failure(v), GraphJsonErrorKind.InvalidValue, "nodes[0].values[0].value.number", v, "\"number\"")
        }
        for (wrong in listOf("\"1\"", "\"0\"", "\"inf\"", "true", "null", "[]")) {
            assertEquals(GraphJsonErrorKind.WrongType to "nodes[0].position.x", failure(doc(wrong)).let { it.kind to it.path }, wrong)
            assertEquals(GraphJsonErrorKind.WrongType to "nodes[0].values[0].value.number", failure(doc("0", "{\"number\":$wrong}")).let { it.kind to it.path }, wrong)
        }
        assertEquals(GraphJsonErrorKind.InvalidValue to "nodes[0].position.x", failure(doc("1e39")).let { it.kind to it.path })
        val zeroSize = """{"format":"boxtheta.graph","version":3,"nodes":[],"connections":[],"frames":[{"id":"f","position":{"x":0,"y":0},"size":{"width":"-0","height":1}}]}"""
        assertEquals(GraphJsonErrorKind.InvalidValue to "frames[0].size.width", failure(zeroSize).let { it.kind to it.path })
        // "-0" is a JER REAL in version 3 only; versions 1 and 2 are plain JSON numbers.
        assertEquals(GraphJsonErrorKind.WrongType, failure("""{"format":"boxtheta.graph","version":2,"nodes":[{"id":"a","type":"t","position":{"x":"-0","y":0}}],"connections":[]}""").kind)
        // Version 3 is the JER of the module: the integer 3, nothing else.
        assertEquals(GraphJsonErrorKind.Version, failure("""{"format":"boxtheta.graph","version":3.0,"nodes":[],"connections":[]}""").kind)
        assertEquals(GraphJsonErrorKind.Version, failure("""{"format":"boxtheta.graph","version":"3","nodes":[],"connections":[]}""").kind)
    }

    @Test fun versionOneAndTwoShapesAreRefusedInVersionThreeAndTheOtherWayRound() {
        val v1values = """{"format":"boxtheta.graph","version":1,"nodes":[{"id":"a","type":"t","position":{"x":0,"y":0},"values":[{"name":"v","value":{"null":null}}]}],"connections":[]}"""
        assertEquals(GraphJsonErrorKind.WrongType to "nodes[0].values", failure(v1values).let { it.kind to it.path })
        val v3meta = """{"format":"boxtheta.graph","version":3,"nodes":[],"connections":[],"meta":{"a":1}}"""
        assertEquals(GraphJsonErrorKind.WrongType to "meta", failure(v3meta).let { it.kind to it.path })
        // Unknown members stay errors in version 3 (asnkit 2.0.0-rc91 refuses them; rc9 dropped them), with the hint about meta.
        val unknown = failure("""{"format":"boxtheta.graph","version":3,"nodes":[{"id":"a","type":"t","position":{"x":0,"y":0},"titel":"A"}],"connections":[]}""")
        assertEquals(GraphJsonErrorKind.UnknownField to "nodes[0].titel", unknown.kind to unknown.path)
        assertTrue("put free-form data in \"meta\"" in unknown.message)
        assertEquals(GraphJsonErrorKind.Syntax, failure("""{"format":"boxtheta.graph","version":3,"version":3,"nodes":[],"connections":[]}""").kind)
    }

    @Test fun valuesNestAsDeepAsAsnkitAllows() {
        fun nested(depth: Int, obj: Boolean): JsonValue {
            var v: JsonValue = JsonString("bottom")
            repeat(depth) { v = if (obj) jsonObjectOf("k" to v) else JsonArray(listOf(v)) }
            return v
        }
        fun graph(v: JsonValue) = Graph(listOf(GraphNode("a", "t", GraphPoint.Zero, "A", values = mapOf("deep" to v))))
        for ((depth, obj) in listOf(40 to true, 61 to false)) {
            val g = graph(nested(depth, obj))
            assertEquals(g, Graph.parseJson(g.toJson(pretty = false)))
            assertEquals(g, Graph.fromXml(g.toXml()).graphOrNull(), Graph.fromXml(g.toXml()).toString())
            assertFailsWith<IllegalArgumentException> { graph(nested(depth + 1, obj)).toJson() }
            assertFailsWith<IllegalArgumentException> { graph(nested(depth + 1, obj)).toXml() }
        }
        // Deeper JSON than asnkit decodes is refused, not a crash.
        val deep = """{"format":"boxtheta.graph","version":3,"nodes":[],"connections":[],"meta":[{"name":"d","value":""" +
            "{\"array\":[".repeat(80) + "{\"null\":null}" + "]}".repeat(80) + "}]}"
        val e = failure(deep)
        assertEquals(GraphJsonErrorKind.InvalidValue, e.kind, e.toString())
        assertTrue("nested too deeply" in e.message, e.message)
    }

    @Test fun xmlErrorsHaveAPathAndAPosition() {
        val xml = Graph.parseJson(JerFixtures.readmeV3).toXml()
        fun at(e: GraphJsonError, kind: GraphJsonErrorKind, path: String, line: Int) {
            assertEquals(kind to path, e.kind to e.path, e.toString())
            assertEquals(line, e.line, e.toString())
            assertTrue(e.column > 0 && e.offset >= 0, e.toString())
        }
        fun lineOf(marker: String) = lineAndColumn(xml, xml.indexOf(marker)).first
        at(xmlFailure(xml.replace("<title>Format</title>", "<title>Format</title><colour>red</colour>")), GraphJsonErrorKind.UnknownField, "nodes[1].colour", lineOf("<title>Format"))
        at(xmlFailure(xml.replace("<version>3</version>", "<version>2</version>")), GraphJsonErrorKind.Version, "version", lineOf("<version>"))
        at(xmlFailure(xml.replace("<format>boxtheta.graph</format>", "<format>other</format>")), GraphJsonErrorKind.Format, "format", lineOf("<format>"))
        val noTitle = xml.replace(Regex("<position>\\s*<x>4.0E1</x>\\s*<y>4.0E1</y>\\s*</position>"), "")
        assertEquals(GraphJsonErrorKind.MissingField, xmlFailure(noTitle).kind, xmlFailure(noTitle).toString())
        // Changed with asnkit 2.0.0-rc91, whose decoder now refuses it (the XML Schema did before): two alternatives
        // are InvalidValue at the second, as in JSON (it was UnknownField, the XML Schema's view of it).
        val twoAlternatives = xml.replace("<string>sum = {}</string>", "<string>sum = {}</string><number>1.0E0</number>")
        at(xmlFailure(twoAlternatives), GraphJsonErrorKind.InvalidValue, "nodes[1].values[0].value.number", lineOf("<string>sum"))
        assertEquals(GraphJsonErrorKind.Syntax, xmlFailure(xml.replace("</nodes>", "</nodez>")).kind)
        assertEquals(GraphJsonErrorKind.Syntax, xmlFailure("<!DOCTYPE GraphDocument [<!ENTITY x \"y\">]>$xml").kind)
        // What the module cannot say is checked after decoding. Changed with rc91: these errors have a position too
        // (they had none), the start tag of the element, as the document is parsed again for any error.
        val dupXml = xml.replace("<id>fmt</id>", "<id>c1</id>")
        val dup = xmlFailure(dupXml)
        at(dup, GraphJsonErrorKind.DuplicateId, "nodes[1].id", lineOf("<id>fmt"))
        assertEquals(dupXml.indexOf("<id>c1</id>", dupXml.indexOf("<title>Constant")), dup.offset)
        assertEquals("line ${dup.line}, column 7 (nodes[1].id): duplicate node id \"c1\"", dup.toString())
        val inf = xmlFailure(xml.replace("<x>4.0E1</x>", "<x><PLUS-INFINITY /></x>"))
        at(inf, GraphJsonErrorKind.InvalidValue, "nodes[0].position.x", lineOf("<x>4.0E1"))
        // Unknown and missing elements and alternatives, as asnkit's decoder now refuses them, with their position.
        at(xmlFailure(xml.replace("<string>sum = {}</string>", "<int>1</int>")), GraphJsonErrorKind.UnknownField, "nodes[1].values[0].value.int", lineOf("<string>sum"))
        at(xmlFailure(xml.replace("<string>sum = {}</string>", "")), GraphJsonErrorKind.MissingField, "nodes[1].values[0].value", lineOf("<string>sum") - 1)
        val noName = xmlFailure(xml.replace("<name>template</name>", ""))
        at(noName, GraphJsonErrorKind.MissingField, "nodes[1].values[0]", lineOf("<name>template") - 1)
        assertEquals("missing member \"name\"", noName.message)
        at(xmlFailure(xml.replace("<title>Format</title>", "<title>Format</title><title>F</title>")), GraphJsonErrorKind.InvalidValue, "nodes[1].title", lineOf("<title>Format"))
        val multiple = Regex("<multiple>\\s*<false />\\s*</multiple>")
        at(xmlFailure(xml.replace(multiple, "<multiple>yes</multiple>")), GraphJsonErrorKind.WrongType, "nodes[1].inputs[0].multiple", lineOf("<false />") - 1)
        at(xmlFailure(xml.replace("<Node>", "<Nod>").replace("</Node>", "</Nod>")), GraphJsonErrorKind.UnknownField, "nodes[0]", lineOf("<Node>"))
        at(xmlFailure(xml.replace("<format>boxtheta.graph</format>", "<format>boxtheta.grahp</format>")), GraphJsonErrorKind.Format, "format", lineOf("<format>"))
        // What BASIC-XER does not have is refused by rc91's decoder (the XML Schema check before it took comments,
        // processing instructions, CDATA sections, any XML declaration and white space before the document element):
        // a Syntax error, at the first of them.
        val foreign = listOf(
            xml.replace("<nodes>", "<nodes><!-- c -->") to "<!--",
            xml.replace("<nodes>", "<nodes><?pi x?>") to "<?pi",
            xml.replace("<title>Format</title>", "<title><![CDATA[Format]]></title>") to "<![CDATA[",
            xml.replace("<nodes>", "<nodes a=\"1\">") to "<nodes",
            xml.replace("<GraphDocument>", "<GraphDocument xmlns:p=\"urn:x\">") to "<GraphDocument",
            "<?xml version=\"1.0\"?>$xml" to "<?xml",
            "\n$xml" to "\n",
            "${xml}<!-- c -->" to "<!--",
        )
        for ((text, marker) in foreign) {
            val e = xmlFailure(text)
            assertEquals(GraphJsonErrorKind.Syntax, e.kind, e.toString())
            assertEquals(text.indexOf(marker), e.offset, e.toString())
        }
        // The declaration of XER, and white space after the document element, are XER.
        assertEquals(Graph.parseJson(JerFixtures.readmeV3), Graph.fromXml("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n$xml\n").graphOrNull())
        // Deeper than asnkit reads.
        val deep = "<GraphDocument><format>boxtheta.graph</format><version>3</version><nodes /><connections /><meta><JsonMember><name>d</name><value>" +
            "<array>".repeat(130) + "<null />" + "</array>".repeat(130) + "</value></JsonMember></meta></GraphDocument>"
        assertEquals(GraphJsonErrorKind.InvalidValue, xmlFailure(deep).kind, xmlFailure(deep).toString())
    }

    @Test fun theModuleAndSchemasShipInTheJar() {
        assertEquals(JerFixtures.schemaFile("boxtheta-graph.schema.json").readText(), GraphJsonFormat.jsonSchema)
        assertEquals(JerFixtures.schemaFile("boxtheta-graph.xsd").readText(), GraphJsonFormat.xmlSchema)
        assertEquals(JerFixtures.schemaFile("boxtheta-graph.asn").readText(), GraphJsonFormat.asn1Module)
        assertTrue(JerFixtures.schemaFile("boxtheta-graph.asni").readBytes().contentEquals(GraphJsonFormat.resource("boxtheta-graph.asni")))
        assertTrue("\"\$ref\": \"#/\$defs/GraphDocument\"" in GraphJsonFormat.jsonSchema)
        assertTrue("GraphDocument ::= SEQUENCE" in GraphJsonFormat.asn1Module)
    }

    @Test fun theEditorStateReadsAndWritesXml() {
        val state = GraphEditorState(Graph.Empty, s)
        assertEquals(null, state.loadXml(GraphFixtures.sample(s).toXml()))
        assertEquals(GraphFixtures.sample(s), state.graph)
        assertEquals(GraphFixtures.sample(s).toXml(), state.toXml())
        val e = state.loadXml("<GraphDocument/>")
        assertEquals(e, state.loadError)
        assertEquals(GraphFixtures.sample(s), state.graph)
    }
}
