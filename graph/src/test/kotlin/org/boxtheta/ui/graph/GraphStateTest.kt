package org.boxtheta.ui.graph

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class GraphStateTest {
    private val schema = GraphFixtures.schema()

    // ------------------------------------------------------------------ viewport

    private fun viewport(pan: Offset = Offset.Zero, zoom: Float = 1f) = GraphViewport(pan, zoom).also { it.viewSize = Size(800f, 600f) }

    @Test fun transformsAreInverse() {
        val v = viewport(Offset(30f, -20f), 1.5f)
        assertEquals(Offset(180f, 130f), v.worldToView(Offset(100f, 100f)))
        assertEquals(Offset(100f, 100f), v.viewToWorld(Offset(180f, 130f)))
        assertEquals(-20f, v.visibleWorld.left)
        assertEquals(800f / 1.5f - 20f, v.visibleWorld.right, 1e-3f)
    }

    @Test fun zoomIsClampedAndKeepsTheAnchorStill() {
        val v = viewport()
        v.zoomTo(10f)
        assertEquals(GraphEditorSpec.ZOOM_MAX, v.zoom)
        v.zoom = 0.01f
        assertEquals(GraphEditorSpec.ZOOM_MIN, v.zoom)
        v.zoom = Float.NaN
        assertEquals(1f, v.zoom)
        val anchor = Offset(123f, 456f)
        val world = v.viewToWorld(anchor)
        v.zoomBy(1.7f, anchor)
        assertEquals(anchor.x, v.worldToView(world).x, 1e-3f)
        assertEquals(anchor.y, v.worldToView(world).y, 1e-3f)
    }

    @Test fun fitCentresAndNeverEnlargesPast100() {
        val v = viewport()
        v.fit(Rect(0f, 0f, 100f, 100f))
        assertEquals(1f, v.zoom)
        assertEquals(Offset(350f, 250f), v.pan)
        v.fit(Rect(-1000f, 0f, 3000f, 1000f), padding = 0f)
        assertEquals(0.25f, v.zoom) // 800 / 4000 = 0.2, clamped to the minimum
        val unsized = GraphViewport()
        unsized.fit(Rect(0f, 0f, 10f, 10f))
        assertEquals(Offset.Zero, unsized.pan)
    }

    @Test fun revealPansAsLittleAsNeeded() {
        val v = viewport()
        v.reveal(Rect(100f, 100f, 200f, 200f), margin = 10f)
        assertEquals(Offset.Zero, v.pan)
        v.reveal(Rect(850f, 100f, 900f, 150f), margin = 10f)
        assertEquals(Offset(-110f, 0f), v.pan)
        v.reveal(Rect(0f, -50f, 50f, 0f), margin = 10f)
        assertEquals(Offset(10f, 60f), v.pan)
    }

    // ------------------------------------------------------------------ default mode

    @Test fun stateAppliesFiltersAndRoundTripsJson() {
        val moves = mutableListOf<GraphEdit>()
        val st = GraphEditorState(GraphFixtures.sample(schema), schema, filter = { _, e ->
            when (e) {
                is GraphEdit.RemoveNodes -> null // the app refuses deletes
                is GraphEdit.MoveNodes -> GraphEdit.MoveNodes(e.positions.mapValues { (_, p) -> GraphPoint(Math.round(p.x / 16f) * 16f, p.y) }).also { moves += it }
                else -> e
            }
        })
        assertFalse(st.apply(GraphEdit.RemoveNodes(setOf("add"))))
        assertNotNull(st.graph.node("add"))
        assertTrue(st.apply(GraphEdit.MoveNodes(mapOf("add" to GraphPoint(301f, 5f)))))
        assertEquals(GraphPoint(304f, 5f), st.graph.node("add")!!.position) // transformed
        val json = st.toJson()
        st.selection.set(setOf("add"))
        assertNull(st.loadJson(Graph.Empty.toJson()))
        assertTrue(st.graph.nodes.isEmpty())
        assertTrue(st.selection.isEmpty)
        assertNull(st.loadJson(json))
        assertEquals(GraphPoint(304f, 5f), st.graph.node("add")!!.position)
    }

    @Test fun aFailedLoadKeepsTheGraphAndReportsWhere() {
        val st = GraphEditorState(GraphFixtures.sample(schema), schema)
        val err = st.loadJson("{\n  \"format\": \"boxtheta.graph\",\n  \"version\": 1,\n  \"nodes\": [1],\n  \"connections\": []\n}")
        assertNotNull(err)
        assertEquals(GraphJsonErrorKind.WrongType, err.kind)
        assertEquals("nodes[0]", err.path)
        assertEquals(4, err.line)
        assertEquals(err, st.loadError)
        assertEquals(6, st.graph.nodes.size)
        assertNull(st.loadJson(st.toJson()))
        assertNull(st.loadError)
    }

    @Test fun rememberFromJsonNeverThrows() = runComposeUiTest {
        var good: GraphEditorState? = null
        var bad: GraphEditorState? = null
        setBtContent {
            good = rememberGraphEditorState(GraphFixtures.sample(schema).toJson(), schema)
            bad = rememberGraphEditorState("{ not json", schema)
            Box(Modifier.size(400.dp, 300.dp)) { GraphEditor(bad!!, Modifier.fillMaxSize()) }
        }
        waitForIdle()
        assertEquals(6, good!!.graph.nodes.size)
        assertTrue(bad!!.graph.nodes.isEmpty())
        assertEquals(GraphJsonErrorKind.Syntax, bad!!.loadError!!.kind)
        onNode(hasText(GraphEditorDefaults.EMPTY_TITLE)).assertExists() // the empty state shows
    }

    // ------------------------------------------------------------------ controlled mode

    @Test fun controlledModeShowsOnlyWhatTheOwnerApplies() = runComposeUiTest {
        var graph by mutableStateOf(GraphFixtures.sample(schema))
        val asked = mutableListOf<GraphEdit>()
        var accept = false
        setBtContent {
            Box(Modifier.size(VIEW_W.dp, VIEW_H.dp)) {
                GraphEditor(graph, onEdit = { e -> asked += e; if (accept) graph = graph.apply(e) }, Modifier.fillMaxSize(), schema = schema, snapToGrid = false)
            }
        }
        waitForIdle()
        val header = Offset(360f, 132f) // on Add's header
        canvas().performMouseInput { moveTo(header); press(); moveBy(Offset(30f, 0f)); moveBy(Offset(30f, 0f)); release() }
        waitForIdle()
        assertEquals(1, asked.size)
        assertEquals(GraphPoint(300f, 120f), graph.node("add")!!.position) // refused: nothing moved
        accept = true
        canvas().performMouseInput { moveTo(header); press(); moveBy(Offset(30f, 0f)); moveBy(Offset(30f, 0f)); release() }
        waitForIdle()
        assertEquals(GraphPoint(360f, 120f), graph.node("add")!!.position)
        // The owner replacing the graph is followed: the removed node's selection goes.
        canvas().requestFocus()
        press(Key.A, primaryKey)
        graph = graph.apply(GraphEdit.RemoveNodes(setOf("log")))
        waitForIdle()
        canvas().assert(SemanticsMatcher("summary follows the new graph") {
            (it.config.getOrElseNullable(SemanticsProperties.StateDescription) { null } ?: "").startsWith("5 nodes, 4 connections, 5 selected")
        })
    }

    @Test fun disabledIgnoresInputAndLeavesTheTabOrder() = runComposeUiTest {
        val h = Harness()
        setBtContent {
            Box(Modifier.size(VIEW_W.dp, VIEW_H.dp)) { GraphEditor(h.state, Modifier.fillMaxSize(), enabled = false) }
        }
        waitForIdle()
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Disabled)).assertExists()
        onAllNodes(androidx.compose.ui.test.isFocusable() and androidx.compose.ui.test.hasContentDescription(GraphEditorDefaults.LABEL)).assertCountEquals(0)
    }
}
