package org.boxtheta.ui.graph

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class GraphJsonTest {
    private val s = GraphFixtures.schema()

    /** The version 1 example graph/README.md had before version 3 (README "JSON format" now shows version 3). */
    private val readmeExample = """
        {
          "format": "boxtheta.graph",
          "version": 1,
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
              "values": { "value": 2 }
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

    private fun failure(text: String, schema: GraphSchema? = null): GraphJsonError {
        val r = Graph.fromJson(text, schema)
        assertIs<GraphJsonResult.Failure>(r, "expected a failure for $text")
        return r.error
    }

    @Test fun theReadmeExampleReads() {
        val g = Graph.parseJson(readmeExample)
        assertEquals(listOf("c1", "fmt"), g.nodes.map { it.id })
        assertEquals(GraphPoint(300f, 40f), g.node("fmt")!!.position)
        assertEquals(JsonString("sum = {}"), g.node("fmt")!!.values["template"])
        assertEquals(jsonObjectOf("note" to JsonString("kept as written")), g.node("fmt")!!.meta)
        assertEquals(jsonObjectOf("app" to jsonObjectOf("revision" to JsonNumber.of(3))), g.meta)
        assertEquals(GraphConnection("w1", PortRef("c1", "value"), PortRef("fmt", "value")), g.connections.single())
        assertTrue(s.validate(g).isEmpty())
    }

    @Test fun roundTripKeepsEverything() {
        val g = GraphFixtures.sample(s).apply(GraphEdit.SetNodeValue("c1", "list", JsonArray(listOf(JsonNumber("1e300"), JsonNull))))
            .copy(meta = jsonObjectOf("k" to JsonBoolean(true)))
            .apply(GraphEdit.MoveNodes(mapOf("add" to GraphPoint(12.25f, -3.5f))))
        for (pretty in listOf(true, false)) {
            assertEquals(g, Graph.parseJson(g.toJson(pretty)))
            assertEquals(g, Graph.parseJson(g.toJson(pretty), s))
        }
        assertEquals(Graph.Empty, Graph.parseJson(Graph.Empty.toJson()))
    }

    @Test fun theWriterFormatIsStable() {
        val g = Graph(listOf(GraphNode("a", "t", GraphPoint(1f, 2.5f), "A", outputs = listOf(GraphPort.output("o", "n")), values = mapOf("v" to JsonNumber.of(2)))))
        assertEquals(
            """
            {
              "format": "boxtheta.graph",
              "version": 3,
              "nodes": [
                {
                  "id": "a",
                  "type": "t",
                  "title": "A",
                  "position": {
                    "x": 1.0,
                    "y": 2.5
                  },
                  "inputs": [],
                  "outputs": [
                    {
                      "id": "o",
                      "label": "o",
                      "type": "n",
                      "multiple": true
                    }
                  ],
                  "values": [
                    {
                      "name": "v",
                      "value": {
                        "number": 2.0
                      }
                    }
                  ]
                }
              ],
              "connections": []
            }
            """.trimIndent(),
            g.toJson(),
        )
        assertEquals(
            """{"format":"boxtheta.graph","version":3,"nodes":[{"id":"a","type":"t","title":"A","position":{"x":1.0,"y":2.5},"inputs":[],""" +
                """"outputs":[{"id":"o","label":"o","type":"n","multiple":true}],"values":[{"name":"v","value":{"number":2.0}}]}],"connections":[]}""",
            g.toJson(pretty = false),
        )
    }

    @Test fun missingPortsTitleAndValuesComeFromTheSchema() {
        val text = """{"format":"boxtheta.graph","version":1,"nodes":[{"id":"k","type":"constant","position":{"x":0,"y":0}}],"connections":[]}"""
        val withSchema = Graph.parseJson(text, s).node("k")!!
        assertEquals("Constant", withSchema.title)
        assertEquals(GraphFixtures.constant.outputs, withSchema.outputs)
        assertEquals(mapOf("value" to JsonNumber.of(0)), withSchema.values)
        val without = Graph.parseJson(text).node("k")!!
        assertEquals("constant", without.title)
        assertEquals(emptyList(), without.outputs)
        // Port `multiple` defaults by side; `label` to the id.
        val ports = Graph.parseJson("""{"format":"boxtheta.graph","version":1,"nodes":[{"id":"k","type":"t","position":{"x":0,"y":0},"inputs":[{"id":"i","type":"n"}],"outputs":[{"id":"o","type":"n"}]}],"connections":[]}""").node("k")!!
        assertEquals(GraphPort("i", "i", "n", false), ports.inputs.single())
        assertEquals(GraphPort("o", "o", "n", true), ports.outputs.single())
    }

    @Test fun syntaxErrorsHaveAPosition() {
        val e = failure("{\"format\": \"boxtheta.graph\",\n  \"version\": 1,\n  \"nodes\": [,]\n}")
        assertEquals(GraphJsonErrorKind.Syntax, e.kind)
        assertEquals(3 to 13, e.line to e.column)
        assertEquals("line 3, column 13: unexpected ','", e.toString())
        assertEquals(GraphJsonErrorKind.Syntax, failure("").kind)
        assertEquals(GraphJsonErrorKind.Syntax, failure("[".repeat(5000)).kind)
    }

    @Test fun formatAndVersionAreChecked() {
        assertEquals(GraphJsonErrorKind.Format, failure("""{"version":1,"nodes":[],"connections":[]}""").kind)
        assertEquals(GraphJsonErrorKind.Format, failure("""{"format":"other","version":1,"nodes":[],"connections":[]}""").kind)
        val v = failure("""{"format":"boxtheta.graph","version":4,"nodes":[],"connections":[]}""")
        assertEquals(GraphJsonErrorKind.Version, v.kind)
        assertEquals("version", v.path)
        assertTrue("version 4 is not supported (this reader supports 1 to 3)" in v.message, v.message)
        assertEquals(GraphJsonErrorKind.Version, failure("""{"format":"boxtheta.graph","version":1.5,"nodes":[],"connections":[]}""").kind)
        assertEquals(GraphJsonErrorKind.WrongType, failure("[]").kind)
    }

    @Test fun unknownMembersAreRefusedWithTheirPath() {
        val text = """
            {"format":"boxtheta.graph","version":1,
             "nodes":[{"id":"a","type":"t","position":{"x":0,"y":0},"colour":"red"}],
             "connections":[]}
        """.trimIndent()
        val e = failure(text)
        assertEquals(GraphJsonErrorKind.UnknownField, e.kind)
        assertEquals("nodes[0].colour", e.path)
        assertEquals(2, e.line)
        assertTrue("put free-form data in \"meta\"" in e.message)
        assertEquals("nodes[0].position.z", failure("""{"format":"boxtheta.graph","version":1,"nodes":[{"id":"a","type":"t","position":{"x":0,"y":0,"z":1}}],"connections":[]}""").path)
        assertEquals("extra", failure("""{"format":"boxtheta.graph","version":1,"nodes":[],"connections":[],"extra":1}""").path)
    }

    @Test fun wrongTypesMissingMembersAndBadValues() {
        fun doc(node: String, conns: String = "[]") = """{"format":"boxtheta.graph","version":1,"nodes":[$node],"connections":$conns}"""
        val cases = listOf(
            doc("""{"type":"t","position":{"x":0,"y":0}}""") to (GraphJsonErrorKind.MissingField to "nodes[0]"),
            doc("""{"id":7,"type":"t","position":{"x":0,"y":0}}""") to (GraphJsonErrorKind.WrongType to "nodes[0].id"),
            doc("""{"id":"","type":"t","position":{"x":0,"y":0}}""") to (GraphJsonErrorKind.InvalidValue to "nodes[0].id"),
            doc("""{"id":"a","type":"t","position":{"x":"0","y":0}}""") to (GraphJsonErrorKind.WrongType to "nodes[0].position.x"),
            doc("""{"id":"a","type":"t","position":{"x":1e39,"y":0}}""") to (GraphJsonErrorKind.InvalidValue to "nodes[0].position.x"),
            doc("""{"id":"a","type":"t","position":{"x":0,"y":0},"values":[]}""") to (GraphJsonErrorKind.WrongType to "nodes[0].values"),
            doc("""{"id":"a","type":"t","position":{"x":0,"y":0},"meta":1}""") to (GraphJsonErrorKind.WrongType to "nodes[0].meta"),
            doc("""{"id":"a","type":"t","position":{"x":0,"y":0},"inputs":[{"id":"i","type":"n","multiple":"yes"}]}""") to (GraphJsonErrorKind.WrongType to "nodes[0].inputs[0].multiple"),
            doc("""{"id":"a","type":"t","position":{"x":0,"y":0},"inputs":[{"id":"i","type":"n"},{"id":"i","type":"n"}]}""") to (GraphJsonErrorKind.DuplicateId to "nodes[0].inputs[1].id"),
            """{"format":"boxtheta.graph","version":1,"nodes":{},"connections":[]}""" to (GraphJsonErrorKind.WrongType to "nodes"),
            """{"format":"boxtheta.graph","version":1,"nodes":[]}""" to (GraphJsonErrorKind.MissingField to ""),
        )
        for ((text, expected) in cases) {
            val e = failure(text)
            assertEquals(expected, e.kind to e.path, "for $text: $e")
        }
    }

    @Test fun duplicateIdsAndDanglingReferences() {
        val n = """{"id":"a","type":"t","position":{"x":0,"y":0},"inputs":[{"id":"i","type":"n"}],"outputs":[{"id":"o","type":"n"}]}"""
        val m = n.replace("\"a\"", "\"b\"")
        fun doc(nodes: String, conns: String) = """{"format":"boxtheta.graph","version":1,"nodes":[$nodes],"connections":[$conns]}"""
        val dupNode = failure(doc("$n,$n", ""))
        assertEquals(GraphJsonErrorKind.DuplicateId to "nodes[1].id", dupNode.kind to dupNode.path)
        val c = """{"id":"w","from":{"node":"a","port":"o"},"to":{"node":"b","port":"i"}}"""
        Graph.parseJson(doc("$n,$m", c))
        val dupConn = failure(doc("$n,$m", "$c,$c"))
        assertEquals(GraphJsonErrorKind.DuplicateId to "connections[1].id", dupConn.kind to dupConn.path)
        val noNode = failure(doc(n, c))
        assertEquals(GraphJsonErrorKind.DanglingReference to "connections[0].to.node", noNode.kind to noNode.path)
        val reversed = failure(doc("$n,$m", """{"id":"w","from":{"node":"a","port":"i"},"to":{"node":"b","port":"i"}}"""))
        assertEquals(GraphJsonErrorKind.DanglingReference to "connections[0].from.port", reversed.kind to reversed.path)
        assertTrue("connections go from an output to an input" in reversed.message)
    }

    @Test fun parseJsonThrowsTheTypedError() {
        val e = assertFailsWith<GraphJsonException> { Graph.parseJson("{}") }
        assertEquals(GraphJsonErrorKind.Format, e.error.kind)
    }

    @Test fun fuzzedInputNeverThrowsAnythingButAFailure() {
        val base = GraphFixtures.sample(s).toJson()
        val rnd = java.util.Random(42)
        repeat(2000) {
            val chars = base.toCharArray()
            repeat(1 + rnd.nextInt(4)) { chars[rnd.nextInt(chars.size)] = "{}[],:\"0a- \\".random(kotlin.random.Random(rnd.nextLong())) }
            val cut = String(chars).take(rnd.nextInt(base.length + 1))
            Graph.fromJson(cut, if (it % 2 == 0) s else null) // must return, not throw
        }
    }
}
