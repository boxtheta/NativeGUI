package org.boxtheta.ui.graph

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseInjectionScope
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Comment frames, fitting, the zoom controls, the minimap and culling. */
@OptIn(ExperimentalTestApi::class)
class GraphFramesAndViewTest {
    private val schema = GraphFixtures.schema()

    /** The sample with Constant 40 moved down to (40, 380) and a frame around it, clear of every other node. */
    private fun framed(): Graph = GraphFixtures.sample(schema)
        .apply(GraphEdit.MoveNodes(mapOf("c2" to GraphPoint(40f, 380f))))
        .copy(frames = listOf(GraphFrame("f1", "Inputs", GraphPoint(24f, 330f), 260f, 200f)))

    private fun ComposeUiTest.mouse(block: MouseInjectionScope.() -> Unit) {
        canvas().performMouseInput(block)
        waitForIdle()
    }

    private fun MouseInjectionScope.drag(from: Offset, to: Offset, steps: Int = 8) {
        moveTo(from)
        press()
        for (i in 1..steps) moveTo(from + (to - from) * (i / steps.toFloat()))
        release()
    }

    // ------------------------------------------------------------------ frames

    @Test fun framingTheSelectionThenRenamingItWithTheKeyboard() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        runOnIdle { h.selection.set(nodes = setOf("c1", "c2")) }
        canvas().requestFocus()
        press(Key.G, primaryKey)
        val add = assertIs<GraphEdit.AddFrame>(h.edits.single())
        assertEquals(0, add.index) // under any existing frame
        val f = h.graph.frames.single()
        assertEquals(GraphEditorDefaults.FRAME_TITLE, f.title)
        val geo = GraphGeometry(h.graph, schema)
        val box = geo.frameBounds(f)
        for (id in listOf("c1", "c2")) {
            val b = geo.nodeBounds(h.graph.node(id)!!)
            assertTrue(box.contains(b.topLeft) && box.contains(b.bottomRight - Offset(1f, 1f)), "$id inside")
        }
        assertEquals(setOf("c1", "c2"), geo.nodesInFrame(f))
        assertEquals(setOf(f.id), h.selection.frames)
        // Enter renames the focused frame; Enter in the field keeps the new title.
        press(Key.Enter)
        val field = onNode(hasContentDescription("Frame title") and isFocused())
        field.performTextReplacement("Sources")
        field.performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals("Sources", h.graph.frames.single().title)
        canvas().assertExists()
        // Esc while renaming keeps the old title.
        press(Key.F2)
        onNode(hasContentDescription("Frame title") and isFocused()).run {
            performTextReplacement("Nope")
            performKeyInput { pressKey(Key.Escape) }
        }
        waitForIdle()
        assertEquals("Sources", h.graph.frames.single().title)
        // Every frame edit undoes.
        press(Key.Z, primaryKey)
        assertEquals(GraphEditorDefaults.FRAME_TITLE, h.graph.frames.single().title)
        press(Key.Z, primaryKey)
        assertTrue(h.graph.frames.isEmpty())
    }

    @Test fun keyboardMovesAFrameWithItsNodesResizesAndDeletesIt() = runComposeUiTest {
        val h = Harness(framed())
        showEditor(h)
        canvas().requestFocus()
        // Arrows visit frames (by their title strip) as well as nodes.
        press(Key.DirectionRight) // c1
        press(Key.DirectionDown)
        assertEquals(setOf("f1"), h.selection.frames)
        press(Key.DirectionRight, Key.AltLeft)
        assertEquals(GraphPoint(40f, 330f), h.graph.frame("f1")!!.position)
        assertEquals(GraphPoint(56f, 380f), h.graph.node("c2")!!.position) // inside: moved along
        assertEquals(GraphPoint(40f, 40f), h.graph.node("c1")!!.position) // outside: stays
        press(Key.DirectionDown, primaryKey, Key.AltLeft)
        assertEquals(216f, h.graph.frame("f1")!!.height)
        press(Key.Delete)
        assertNull(h.graph.frame("f1"))
        assertEquals(6, h.graph.nodes.size) // the nodes stay
        press(Key.Z, primaryKey)
        assertEquals(216f, h.graph.frame("f1")!!.height)
    }

    @Test fun draggingAFrameHeaderMovesItsNodesAndItsEdgeResizesIt() = runComposeUiTest {
        val h = Harness(framed())
        showEditor(h)
        mouse { drag(Offset(100f, 344f), Offset(140f, 364f)) }
        assertEquals(GraphPoint(64f, 350f), h.graph.frame("f1")!!.position)
        assertEquals(GraphPoint(80f, 400f), h.graph.node("c2")!!.position)
        assertEquals(1, h.state.history.undoCount)
        // The right edge, now at x = 324.
        mouse { drag(Offset(324f, 470f), Offset(364f, 500f)) }
        val f = h.graph.frame("f1")!!
        assertEquals(300f, f.width)
        assertEquals(200f, f.height)
        assertEquals(GraphPoint(64f, 350f), f.position)
    }

    /**
     * The cursor over a frame's edge comes and goes with the pointer. A press that is made before the next frame is drawn
     * counts all the same, whether the cursor comes with that frame or goes.
     */
    @Test fun aPressCountsWhileTheCursorOfAnEdgeComesOrGoes() {
        val edge = Offset(284f, 430f)
        val header = Offset(100f, 344f)
        val away = Offset(700f, 560f)
        for (isDrawn in listOf(true, false)) for ((from, before) in listOf(edge to away, header to edge, header to away)) runComposeUiTest {
            val h = Harness(framed())
            showEditor(h)
            mainClock.autoAdvance = isDrawn
            // One call for each step: what the one before it changed is composed by then, or only while the button is held.
            for (step in listOf<MouseInjectionScope.() -> Unit>(
                { moveTo(before) }, { moveTo(from) }, { press() }, { moveTo(from + Offset(20f, 20f)) }, { moveTo(from + Offset(40f, 40f)) }, { release() },
            )) canvas().performMouseInput(step)
            mainClock.autoAdvance = true
            waitForIdle()
            val f = h.graph.frame("f1")!!
            val case = "from $before to $from, ${if (isDrawn) "drawn" else "not drawn"} before the press"
            if (from == edge) assertEquals(300f, f.width, case) else assertEquals(GraphPoint(64f, 370f), f.position, case)
        }
    }

    @Test fun aButtonOverTheEdgeOfAFrameIsPressed() = runComposeUiTest {
        val h = Harness(framed())
        showEditor(h)
        val zoomIn = onNodeWithContentDescription(GraphMenuText.ZOOM_IN, useUnmergedTree = true)
        val at = zoomIn.fetchSemanticsNode().boundsInRoot.center - canvas().fetchSemanticsNode().boundsInRoot.topLeft
        runOnIdle { h.viewport.pan = at - Offset(284f, 430f) } // the right edge of the frame runs under the middle of the button
        waitForIdle()
        canvas().performMouseInput { moveTo(at - Offset(0f, 60f)) }
        canvas().performMouseInput { moveTo(at) }
        canvas().performMouseInput { press() }
        canvas().performMouseInput { release() }
        waitForIdle()
        assertTrue(h.viewport.zoom > 1f, "zoom ${h.viewport.zoom}")
        assertTrue(h.edits.isEmpty())
    }

    @Test fun clickingTheFrameBodyIsTheCanvasAndDoubleClickingTheHeaderRenames() = runComposeUiTest {
        val h = Harness(framed())
        showEditor(h)
        mouse { moveTo(Offset(100f, 344f)); press(); release() }
        assertEquals(setOf("f1"), h.selection.frames)
        mouse { moveTo(Offset(30f, 520f)); press(); release() } // inside the frame, beside c2
        assertTrue(h.selection.isEmpty)
        mouse { moveTo(Offset(100f, 344f)); press(); release(); press(); release() }
        onNode(hasContentDescription("Frame title") and isFocused()).assertExists()
    }

    @Test fun framesRoundTripThroughJsonAndVersionOneStillLoads() {
        val g = framed().copy(frames = framed().frames + GraphFrame("f2", "", GraphPoint(500f, -20f), 100.5f, 64f, JsonObject(mapOf("color" to JsonString("x")))))
        val text = g.toJson()
        assertTrue("\"version\": 3" in text, text)
        assertEquals(g, Graph.fromJson(text, schema).graphOrNull())
        // Without frames the writer writes version 3 too (it no longer falls back to version 1), without "frames".
        val plain = GraphFixtures.sample(schema).toJson()
        assertTrue("\"version\": 3" in plain && "\"frames\"" !in plain, plain)
        assertEquals(GraphFixtures.sample(schema), Graph.fromJson(plain, schema).graphOrNull())
        // A version 1 document cannot have frames.
        val bad = Graph.fromJson("""{"format":"boxtheta.graph","version":1,"nodes":[],"connections":[],"frames":[]}""", schema)
        assertEquals(GraphJsonErrorKind.UnknownField, (bad as GraphJsonResult.Failure).error.kind)
        // Frames need a positive size.
        val zero = Graph.fromJson("""{"format":"boxtheta.graph","version":2,"nodes":[],"connections":[],"frames":[{"id":"f","title":"","position":{"x":0,"y":0},"size":{"width":0,"height":10}}]}""", schema)
        assertEquals(GraphJsonErrorKind.InvalidValue, (zero as GraphJsonResult.Failure).error.kind)
    }

    @Test fun copyingAFrameCopiesItsSelectedNodesAndFrame() = runComposeUiTest {
        val h = Harness(framed())
        showEditor(h)
        runOnIdle { h.selection.set(nodes = setOf("c2"), frames = setOf("f1")) }
        canvas().requestFocus()
        press(Key.D, primaryKey)
        assertEquals(2, h.graph.frames.size)
        assertEquals(7, h.graph.nodes.size)
        val copy = h.graph.frames.first { it.id != "f1" }
        assertEquals(GraphPoint(56f, 362f), copy.position)
        assertEquals(setOf(copy.id), h.selection.frames)
    }

    // ------------------------------------------------------------------ fit and zoom controls

    private fun assertShows(h: Harness, r: Rect) {
        val v = h.viewport.visibleWorld
        assertTrue(v.left <= r.left + 0.5f && v.top <= r.top + 0.5f && v.right >= r.right - 0.5f && v.bottom >= r.bottom - 0.5f, "$v shows $r")
    }

    @Test fun fitShowsTheSelectionOrEverything() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        canvas().requestFocus()
        runOnIdle { h.viewport.zoomTo(2f, Offset.Zero); h.viewport.pan = Offset(-3000f, -3000f) }
        press(Key.F)
        val all = GraphGeometry(h.graph, schema).bounds()!!
        assertShows(h, all)
        assertTrue("Fit the graph" in announced(), announced())
        runOnIdle { h.selection.set(nodes = setOf("cmp")) }
        press(Key.F)
        val cmp = GraphGeometry(h.graph, schema).nodeBounds(h.graph.node("cmp")!!)
        assertShows(h, cmp)
        assertEquals(1f, h.viewport.zoom) // fitting never zooms past 100 %
        val centre = h.viewport.viewToWorld(Offset(VIEW_W / 2f, VIEW_H / 2f))
        // (Heights here are estimates; the editor fits the measured node.)
        assertTrue(abs(centre.x - cmp.center.x) < 1f && abs(centre.y - cmp.center.y) < 16f, "$centre vs ${cmp.center}")
        press(Key.One, Key.ShiftLeft) // everything, whatever is selected
        assertShows(h, all)
    }

    @Test fun theZoomControlsZoomAndFit() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        onNodeWithContentDescription(GraphMenuText.ZOOM_IN, useUnmergedTree = true).performClick()
        waitForIdle()
        assertTrue(h.viewport.zoom > 1f)
        onNodeWithContentDescription(GraphMenuText.ZOOM_OUT, useUnmergedTree = true).performClick()
        onNodeWithContentDescription(GraphMenuText.ZOOM_OUT, useUnmergedTree = true).performClick()
        waitForIdle()
        assertTrue(h.viewport.zoom < 1f)
        runOnIdle { h.viewport.pan = Offset(5000f, 0f) }
        onNodeWithContentDescription(GraphMenuText.FIT, useUnmergedTree = true).performClick()
        waitForIdle()
        assertShows(h, GraphGeometry(h.graph, schema).bounds()!!)
        // They are not Tab stops: Tab from the canvas does not land on them.
        canvas().requestFocus()
        canvas().performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        for (l in listOf(GraphMenuText.ZOOM_IN, GraphMenuText.ZOOM_OUT, GraphMenuText.FIT)) onNodeWithContentDescription(l, useUnmergedTree = true).assertIsNotFocused()
    }

    // ------------------------------------------------------------------ minimap

    @Test fun theMinimapNavigatesByPointer() = runComposeUiTest {
        val h = Harness()
        showEditor(h, minimap = true)
        val map = onNodeWithContentDescription(GraphMenuText.MINIMAP)
        map.assertExists()
        runOnIdle { h.viewport.pan = Offset(4000f, 4000f) } // far off
        map.performMouseInput { click(center) }
        waitForIdle()
        // A click centres the view on that point: the map's centre is the graph's centre.
        val all = GraphGeometry(h.graph, schema).bounds()!!
        val centre = h.viewport.viewToWorld(Offset(VIEW_W / 2f, VIEW_H / 2f))
        // (The test works out the bounds from estimated node heights, the editor from measured ones.)
        assertTrue(abs(centre.x - all.center.x) < 2f && abs(centre.y - all.center.y) < 16f, "$centre vs ${all.center}")
        // Dragging on it moves the view along.
        map.performMouseInput { moveTo(center); press(); moveTo(center + Offset(20f, 0f)); release() }
        waitForIdle()
        val after = h.viewport.viewToWorld(Offset(VIEW_W / 2f, VIEW_H / 2f))
        assertTrue(after.x > centre.x + 20f, "$after")
        // It never takes focus and is one image.
        map.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Focused))
    }

    // ------------------------------------------------------------------ culling

    private fun grid(cols: Int, rows: Int): Graph {
        val nodes = ArrayList<GraphNode>()
        val wires = ArrayList<GraphConnection>()
        for (r in 0 until rows) for (c in 0 until cols) {
            val id = "n${r}_$c"
            nodes += schema.newNode(if (c == 0) "constant" else "add", id, GraphPoint(c * 400f, r * 300f)).copy(title = id)
            if (c > 0) wires += GraphConnection("w$id", PortRef(if (c == 1) "n${r}_0" else "n${r}_${c - 1}", if (c == 1) "value" else "result"), PortRef(id, "a"))
        }
        return Graph(nodes, wires)
    }

    private fun ComposeUiTest.composedNodes(): Int = onAllNodes(SemanticsMatcher("a node") { n ->
        n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.endsWith(" node") } == true
    }).fetchSemanticsNodes().size

    @Test fun onlyNodesNearTheViewAreComposedAndOneEnteringTheViewAppears() = runComposeUiTest {
        val h = Harness(grid(30, 30))
        showEditor(h)
        val composed = composedNodes()
        assertTrue(composed in 1..40, "$composed of 900 composed")
        onNodeWithContentDescription("n0_0, Constant node").assertExists()
        onAllNodes(hasContentDescription("n20_20, Add node")).assertCountEquals(0)
        runOnIdle { h.viewport.pan = Offset(-20 * 400f + 100f, -20 * 300f + 100f) }
        waitForIdle()
        onNodeWithContentDescription("n20_20, Add node").assertExists()
        onAllNodes(hasContentDescription("n0_0, Constant node")).assertCountEquals(0)
    }

    @Test fun wiresBetweenOffScreenNodesAreDrawnWhenTheyCrossTheView() {
        val g = Graph(
            listOf(schema.newNode("constant", "a", GraphPoint(-3000f, 100f)), schema.newNode("add", "b", GraphPoint(3000f, 100f)), schema.newNode("add", "c", GraphPoint(400f, 100f))),
            listOf(GraphConnection("long", PortRef("a", "value"), PortRef("b", "a")), GraphConnection("half", PortRef("a", "value"), PortRef("c", "a"))),
        )
        val view = Rect(0f, 0f, 900f, 560f)
        val v = GraphGeometry(g, schema).visible(view)
        assertEquals(listOf("c"), v.nodeIds)
        assertEquals(setOf("long", "half"), v.connectionIds.toSet())
        // Far away from both.
        assertTrue(GraphGeometry(g, schema).visible(Rect(0f, 5000f, 900f, 5560f)).connectionIds.isEmpty())
    }

    @Test fun zoomedOutNodesAreDrawnNotComposed() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        runOnIdle { h.viewport.zoomTo(GraphEditorSpec.LOD_ZOOM * 0.8f, Offset.Zero) }
        waitForIdle()
        assertEquals(0, composedNodes())
        // The keyboard still works and Enter zooms back in to the node it enters.
        canvas().requestFocus()
        press(Key.DirectionRight)
        assertEquals(setOf("c1"), h.selection.nodes)
        press(Key.Enter)
        assertEquals(1f, h.viewport.zoom)
        assertNotNull(onAllNodes(hasContentDescription("Constant node")).fetchSemanticsNodes().firstOrNull())
    }
}
