package org.boxtheta.ui.gallery

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.gallery.pages.JsonGraph
import org.boxtheta.ui.gallery.pages.JsonGraphEditor
import org.boxtheta.ui.gallery.pages.JsonGraphExample
import org.boxtheta.ui.gallery.pages.JsonGraphPageState
import org.boxtheta.ui.graph.Graph
import org.boxtheta.ui.graph.GraphConnection
import org.boxtheta.ui.graph.GraphEdit
import org.boxtheta.ui.graph.GraphEditorState
import org.boxtheta.ui.graph.GraphGeometry
import org.boxtheta.ui.graph.GraphPoint
import org.boxtheta.ui.graph.apply
import org.boxtheta.ui.graph.fromJson
import org.boxtheta.ui.graph.toJson
import org.boxtheta.ui.graph.JsonArray
import org.boxtheta.ui.graph.JsonNumber
import org.boxtheta.ui.graph.JsonObject
import org.boxtheta.ui.graph.JsonString
import org.boxtheta.ui.graph.JsonValue
import org.boxtheta.ui.graph.JsonWriter
import org.boxtheta.ui.graph.PortDirection
import org.boxtheta.ui.graph.PortRef
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The JSON example's conversion between JSON and graphs, and its page. */
class JsonGraphTest {
    private fun roundTrip(text: String): String {
        val v = JsonValue.parse(text)
        val g = JsonGraph.fromJson(v)
        val r = JsonGraph.toJson(g)
        assertTrue(r.issues.isEmpty(), "$text: ${r.issues}")
        val back = assertNotNull(r.value)
        assertEquals(v, back, text)
        // The graph survives its own document format too (version 3, where numbers are 64-bit floats, so a long
        // integer comes back rounded): the document reads back to a graph that writes the same document.
        val stored = g.toJson()
        val reread = assertNotNull(Graph.fromJson(stored, JsonGraph.schema).graphOrNull())
        assertEquals(stored, reread.toJson())
        assertEquals(g.nodes.map { it.id to it.type }, reread.nodes.map { it.id to it.type })
        assertEquals(g.connections, reread.connections)
        return JsonWriter.write(back, pretty = false)
    }

    @Test fun everyKindOfValueRoundTripsToTheSameText() {
        for (text in listOf(
            """{"a":1,"b":[true,false,null],"c":{"d":"e"}}""",
            """[]""",
            """{}""",
            """[[],{},[[]],{"x":{}}]""",
            """"just a string"""",
            """42""",
            """null""",
            """{"tab\there":"line\nbreak \"quoted\" \\ \u0001 é 𝄞"}""",
            """[0,-0,1.50,-1e3,2E+10,0.000001,123456789012345678901234567890]""",
            """{"z":1,"a":2,"m":3}""", // key order is kept
        )) {
            assertEquals(JsonWriter.write(JsonValue.parse(text), pretty = false), roundTrip(text))
        }
    }

    @Test fun numbersKeepTheirText() {
        val g = JsonGraph.fromJson(JsonValue.parse("""[1.50, -1e3, 100]"""))
        val numbers = g.nodes.filter { it.type == JsonGraph.NUMBER }.map { (it.values[JsonGraph.VALUE] as JsonNumber).text }
        assertEquals(listOf("1.50", "-1e3", "100"), numbers)
        assertEquals("[1.50,-1e3,100]", JsonWriter.write(JsonGraph.toJson(g).value!!, pretty = false))
        assertTrue(JsonGraph.isNumber("-0.5e+7"))
        for (bad in listOf("01", "+1", ".5", "1.", "1e", "NaN", "", "- 1")) assertTrue(!JsonGraph.isNumber(bad), bad)
    }

    @Test fun theLayoutRunsFromTheLeavesOnTheLeftToTheDocumentOnTheRight() {
        val g = JsonGraph.fromJson(JsonGraphExample.value)
        val doc = g.nodes.first()
        assertEquals(JsonGraph.DOCUMENT, doc.type)
        for (c in g.connections) {
            val from = g.node(c.from.nodeId)!!.position
            val to = g.node(c.to.nodeId)!!.position
            assertTrue(from.x < to.x, "${c.id} flows left to right")
        }
        // No two nodes overlap (estimated sizes).
        val geo = GraphGeometry(g, JsonGraph.schema)
        val boxes = g.nodes.map { n -> n.id to geo.nodeBounds(n).let { it.copy(bottom = it.top + JsonGraph.estimatedHeight(n)) } }
        for (i in boxes.indices) for (j in i + 1 until boxes.size) {
            assertTrue(!boxes[i].second.overlaps(boxes[j].second), "${boxes[i].first} and ${boxes[j].first} overlap")
        }
        // Object keys are port labels with stable ids.
        val root = g.node(g.connectionsInto(PortRef("doc", JsonGraph.ROOT)).single().from.nodeId)!!
        assertEquals(listOf("name", "version", "ratio", "tags", "enabled", "owner", "limits"), root.inputs.map { it.label })
        assertEquals((1..7).map { "k$it" }, root.inputs.map { it.id })
    }

    @Test fun editingKeysAndItemsWithPortEdits() {
        val state = GraphEditorState(JsonGraph.fromJson(JsonValue.parse("""{"a":1,"b":[2]}""")), JsonGraph.schema)
        val obj = state.graph.nodes.first { it.type == JsonGraph.OBJECT }
        val arr = state.graph.nodes.first { it.type == JsonGraph.ARRAY }
        val a = obj.inputs.first()
        state.apply(GraphEdit.SetPort(obj.id, PortDirection.Input, a.id, a.copy(label = "renamed")))
        state.apply(GraphEdit.RemovePort(arr.id, PortDirection.Input, arr.inputs.single().id))
        val lit = state.graph.nodes.first { it.type == JsonGraph.STRING || it.type == JsonGraph.NUMBER }
        state.apply(GraphEdit.AddPort(arr.id, PortDirection.Input, JsonGraph.itemPort("i9", 0)))
        state.apply(GraphEdit.AddConnection(GraphConnection("x", PortRef(lit.id, JsonGraph.VALUE), PortRef(arr.id, "i9"))))
        assertEquals(JsonValue.parse("""{"renamed":1,"b":[1]}"""), JsonGraph.toJson(state.graph).value)
        repeat(4) { state.undo() }
        assertEquals(JsonValue.parse("""{"a":1,"b":[2]}"""), JsonGraph.toJson(state.graph).value)
    }

    @Test fun problemsAreReported() {
        val g = JsonGraph.fromJson(JsonValue.parse("""{"a":[1]}"""))
        val obj = g.nodes.first { it.type == JsonGraph.OBJECT }
        val arr = g.nodes.first { it.type == JsonGraph.ARRAY }
        // An unconnected key: null, with an issue.
        val open = g.apply(GraphEdit.AddPort(obj.id, PortDirection.Input, JsonGraph.keyPort("k9", "b")))
        val r1 = JsonGraph.toJson(open)
        assertEquals(JsonObject(linkedMapOf("a" to JsonArray(listOf(JsonNumber.of(1))), "b" to org.boxtheta.ui.graph.JsonNull)), r1.value)
        assertTrue(r1.issues.single().message.contains("\"b\" has no value"), r1.issues.toString())
        // A duplicate key.
        val dup = open.apply(GraphEdit.SetPort(obj.id, PortDirection.Input, "k9", JsonGraph.keyPort("k9", "a")))
        assertTrue(JsonGraph.toJson(dup).issues.any { "appears twice" in it.message })
        // A cycle (the schema refuses one, so build it directly): fatal.
        val loop = g.apply(GraphEdit.AddPort(arr.id, PortDirection.Input, JsonGraph.itemPort("i9", 1)))
            .let { it.copy(connections = it.connections + GraphConnection("loop", PortRef(obj.id, JsonGraph.VALUE), PortRef(arr.id, "i9"))) }
        val r2 = JsonGraph.toJson(loop)
        assertNull(r2.value)
        assertTrue(r2.issues.any { it.fatal && "feeds into itself" in it.message })
        // No document, two documents, an empty document.
        assertTrue(JsonGraph.toJson(g.apply(GraphEdit.RemoveNodes(setOf("doc")))).issues.single().fatal)
        val two = g.apply(GraphEdit.AddNode(JsonGraph.schema.newNode(JsonGraph.DOCUMENT, "doc2", GraphPoint.Zero)))
        assertTrue("2 Document" in JsonGraph.toJson(two).issues.single().message)
        val empty = g.apply(GraphEdit.RemoveConnections(g.connectionsInto(PortRef("doc", JsonGraph.ROOT)).map { it.id }.toSet()))
        assertTrue("no value" in JsonGraph.toJson(empty).issues.single().message)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun applyingTextRebuildsTheGraphAndSyntaxErrorsGiveLineAndColumn() = runComposeUiTest {
        val state = JsonGraphPageState(JsonGraphExample.value)
        setBtContent { Box(Modifier.size(1000.dp, 560.dp)) { JsonGraphEditor(state) } }
        waitForIdle()
        runOnIdle { state.draft = "{\n  \"a\": [1,\n  2,]\n}" }
        onNodeWithText("Apply").performClick()
        waitForIdle()
        val error = assertNotNull(state.parseError)
        assertTrue("line 3, column 5" in error, error)
        onNode(hasText(error, substring = true), useUnmergedTree = true).assertExists()
        runOnIdle { state.draft = """{"x": "y", "list": []}""" }
        onNodeWithText("Apply").performClick()
        waitForIdle()
        assertNull(state.draft)
        assertEquals(JsonValue.parse("""{"x": "y", "list": []}"""), JsonGraph.toJson(state.editor.graph).value)
        assertTrue(state.editor.graph.nodes.size == 4)
        assertTrue(JsonString("y") in state.editor.graph.nodes.mapNotNull { it.values[JsonGraph.VALUE] })
        // The second tab shows the graph's own document.
        onNodeWithText("boxtheta.graph").performClick()
        waitForIdle()
        onNode(hasText("\"format\": \"boxtheta.graph\"", substring = true), useUnmergedTree = true).assertExists()
        onNode(hasText("\"version\": 3", substring = true), useUnmergedTree = true).assertExists()
        onNode(hasText("\"string\": \"y\"", substring = true), useUnmergedTree = true).assertExists()
    }
}
