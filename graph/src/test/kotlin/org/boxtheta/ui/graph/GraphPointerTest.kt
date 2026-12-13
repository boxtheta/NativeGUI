package org.boxtheta.ui.graph

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.MouseInjectionScope
import androidx.compose.ui.test.ScrollWheel
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Mouse and touch: the view is at 100 % with no pan, so view pixels are world dp (the test density is 1). */
@OptIn(ExperimentalTestApi::class)
class GraphPointerTest {
    private val schema = GraphFixtures.schema()

    private fun Harness.port(node: String, port: String, dir: PortDirection): Offset =
        viewport.worldToView(GraphGeometry(graph, schema).portCenter(PortKey(PortRef(node, port), dir))!!)

    /** A point on node [id]'s header, clear of its ports and fields. */
    private fun Harness.header(id: String): Offset = graph.node(id)!!.position.let { viewport.worldToView(Offset(it.x + 60f, it.y + 12f)) }

    private fun ComposeUiTest.mouse(block: MouseInjectionScope.() -> Unit) {
        canvas().performMouseInput(block)
        waitForIdle()
    }

    private fun MouseInjectionScope.drag(from: Offset, to: Offset, button: MouseButton = MouseButton.Primary, steps: Int = 8) {
        moveTo(from)
        press(button)
        for (i in 1..steps) moveTo(from + (to - from) * (i / steps.toFloat()))
        release(button)
    }

    @Test fun clickingANodeSelectsItAndShiftOrPrimaryClickAdds() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        mouse { moveTo(h.header("add")); press(); release() }
        assertEquals(setOf("add"), h.selection.nodes)
        canvas().assertIsFocused()
        canvas().performKeyInput { keyDown(Key.ShiftLeft) }
        mouse { moveTo(h.header("fmt")); press(); release() }
        canvas().performKeyInput { keyUp(Key.ShiftLeft) }
        assertEquals(setOf("add", "fmt"), h.selection.nodes)
        canvas().performKeyInput { keyDown(primaryKey) }
        mouse { moveTo(h.header("add")); press(); release() }
        canvas().performKeyInput { keyUp(primaryKey) }
        assertEquals(setOf("fmt"), h.selection.nodes)
        mouse { moveTo(Offset(880f, 480f)); press(); release() } // empty canvas
        assertTrue(h.selection.isEmpty)
    }

    @Test fun draggingANodeMovesItWithOneEditOnRelease() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        mouse { drag(h.header("add"), h.header("add") + Offset(50f, 30f)) }
        assertEquals(GraphEdit.MoveNodes(mapOf("add" to GraphPoint(350f, 150f))), h.edits.single())
        assertEquals(GraphPoint(350f, 150f), h.graph.node("add")!!.position)
        assertTrue("Moved Add" in announced())
    }

    @Test fun draggingASelectedNodeMovesTheWholeSelection() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        h.selection.set(nodes = setOf("c1", "c2"))
        mouse { drag(h.header("c1"), h.header("c1") + Offset(20f, 10f)) }
        assertEquals(GraphEdit.MoveNodes(mapOf("c1" to GraphPoint(60f, 50f), "c2" to GraphPoint(60f, 210f))), h.edits.single())
    }

    @Test fun escapeCancelsADragInProgress() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        mouse { moveTo(h.header("add")); press(); moveBy(Offset(40f, 0f)); moveBy(Offset(40f, 0f)) }
        canvas().performKeyInput { pressKey(Key.Escape) }
        mouse { release() }
        assertTrue(h.edits.isEmpty())
        assertEquals(GraphPoint(300f, 120f), h.graph.node("add")!!.position)
    }

    @Test fun marqueeSelectsTheNodesItTouches() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        mouse { drag(Offset(10f, 10f), Offset(280f, 300f)) } // around both constants
        assertEquals(setOf("c1", "c2"), h.selection.nodes)
        assertTrue("Selected 2 nodes" in announced())
        canvas().performKeyInput { keyDown(Key.ShiftLeft) }
        mouse { drag(Offset(880f, 150f), Offset(760f, 170f)) } // touches Log
        canvas().performKeyInput { keyUp(Key.ShiftLeft) }
        assertEquals(setOf("c1", "c2", "log"), h.selection.nodes)
        assertTrue(h.edits.isEmpty())
    }

    @Test fun draggingFromAPortToACompatiblePortConnects() = runComposeUiTest {
        val h = Harness(GraphFixtures.sample().apply(GraphEdit.RemoveConnections(setOf("w4"))))
        showEditor(h)
        mouse { drag(h.port("c2", "value", PortDirection.Output), h.port("cmp", "value", PortDirection.Input)) }
        val e = h.edits.single() as GraphEdit.AddConnection
        assertEquals(PortRef("c2", "value") to PortRef("cmp", "value"), e.connection.from to e.connection.to)
        assertTrue("Connected Constant.value to Compare.value" in announced(), announced())
    }

    @Test fun draggingFromAnInputWorksBackwards() = runComposeUiTest {
        val h = Harness(GraphFixtures.sample().apply(GraphEdit.RemoveConnections(setOf("w4"))))
        showEditor(h)
        mouse { drag(h.port("cmp", "value", PortDirection.Input), h.port("c2", "value", PortDirection.Output)) }
        val e = h.edits.single() as GraphEdit.AddConnection
        assertEquals(PortRef("c2", "value") to PortRef("cmp", "value"), e.connection.from to e.connection.to)
    }

    @Test fun droppingOnAnOccupiedInputReplacesItsWire() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        mouse { drag(h.port("c2", "value", PortDirection.Output), h.port("add", "a", PortDirection.Input)) }
        assertNull(h.graph.connection("w1"))
        assertEquals(listOf(PortRef("c2", "value")), h.graph.connectionsInto(PortRef("add", "a")).map { it.from })
    }

    @Test fun droppingOnAnIncompatiblePortDoesNothing() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        mouse { drag(h.port("fmt", "text", PortDirection.Output), h.port("cmp", "value", PortDirection.Input)) }
        assertTrue(h.edits.isEmpty())
        assertTrue(h.drops.isEmpty()) // it landed on a node, not the canvas
    }

    @Test fun droppingOnEmptyCanvasCallsTheHook() = runComposeUiTest {
        val h = Harness(GraphFixtures.sample().apply(GraphEdit.RemoveConnections(setOf("w5"))))
        showEditor(h)
        // A free input: the wire starts there (a connected input would pick up its wire instead).
        mouse { drag(h.port("log", "message", PortDirection.Input), Offset(880f, 500f)) }
        assertTrue(h.edits.isEmpty())
        val (from, at) = h.drops.single()
        assertEquals(PortKey(PortRef("log", "message"), PortDirection.Input), from)
        assertEquals(GraphPoint(880f, 500f), at)
    }

    @Test fun clickingAWireSelectsItAndDeleteRemovesIt() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        // w6 runs from Compare.above (732, 294) to Log.when (780, 228): its middle is on the curve.
        val a = h.port("cmp", "above", PortDirection.Output)
        val b = h.port("log", "when", PortDirection.Input)
        mouse { moveTo((a + b) / 2f); press(); release() }
        assertEquals(setOf("w6"), h.selection.connections)
        canvas().performKeyInput { pressKey(Key.Delete) }
        waitForIdle()
        assertEquals(GraphEdit.RemoveConnections(setOf("w6")), h.edits.single())
    }

    @Test fun middleDragPans() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        mouse { drag(Offset(700f, 480f), Offset(600f, 450f), MouseButton.Tertiary) }
        assertEquals(Offset(-100f, -30f), h.viewport.pan)
        assertTrue(h.edits.isEmpty())
        assertTrue(h.selection.isEmpty)
    }

    @Test fun spaceDragPansAndSpaceAloneStillToggles() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        canvas().requestFocus() // key events go to the focused canvas
        canvas().performKeyInput { keyDown(Key.Spacebar) }
        mouse { drag(h.header("add"), h.header("add") + Offset(40f, 40f)) }
        canvas().performKeyInput { keyUp(Key.Spacebar) }
        waitForIdle()
        assertEquals(Offset(40f, 40f), h.viewport.pan)
        assertTrue(h.edits.isEmpty()) // the node under the pointer did not move
        assertTrue(h.selection.isEmpty) // and the Space key-up after a pan did not toggle
    }

    @Test fun scrollPansAndPrimaryScrollZoomsAroundThePointer() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        val unit = GraphEditorSpec.ScrollPanPerUnit.value
        mouse { moveTo(Offset(400f, 300f)); scroll(2f, ScrollWheel.Vertical) }
        assertEquals(Offset(0f, -2f * unit), h.viewport.pan)
        mouse { scroll(1f, ScrollWheel.Horizontal) }
        assertEquals(Offset(-unit, -2f * unit), h.viewport.pan)
        canvas().performKeyInput { keyDown(Key.ShiftLeft) }
        mouse { scroll(1f, ScrollWheel.Vertical) }
        canvas().performKeyInput { keyUp(Key.ShiftLeft) }
        assertEquals(Offset(-2f * unit, -2f * unit), h.viewport.pan)

        val anchorWorld = h.viewport.viewToWorld(Offset(400f, 300f))
        canvas().performKeyInput { keyDown(primaryKey) }
        mouse { scroll(-2f, ScrollWheel.Vertical) } // wheel up: zoom in
        canvas().performKeyInput { keyUp(primaryKey) }
        assertTrue(h.viewport.zoom > 1f, "zoom ${h.viewport.zoom}")
        val after = h.viewport.worldToView(anchorWorld)
        assertEquals(400f, after.x, 0.5f)
        assertEquals(300f, after.y, 0.5f)
        canvas().performKeyInput { keyDown(primaryKey) }
        mouse { scroll(100f, ScrollWheel.Vertical) }
        canvas().performKeyInput { keyUp(primaryKey) }
        assertEquals(GraphEditorSpec.ZOOM_MIN, h.viewport.zoom)
        assertEquals("25 %", h.viewport.let { "${Math.round(it.zoom * 100)} %" })
    }

    @Test fun pinchZoomsAndPans() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        canvas().performTouchInput {
            down(0, Offset(400f, 300f))
            down(1, Offset(500f, 300f))
            for (i in 1..10) {
                moveTo(0, Offset(400f - 5f * i, 300f))
                moveTo(1, Offset(500f + 5f * i, 300f))
            }
            up(0)
            up(1)
        }
        waitForIdle()
        assertEquals(2f, h.viewport.zoom, 0.05f) // the fingers spread from 100 to 200 px apart
        val mid = h.viewport.worldToView(Offset(450f, 300f))
        assertEquals(450f, mid.x, 1f)
        assertTrue(h.edits.isEmpty())
    }

    @Test fun readOnlySelectsAndPansButNeverEdits() = runComposeUiTest {
        val h = Harness()
        showEditor(h, readOnly = true)
        mouse { drag(h.header("add"), h.header("add") + Offset(50f, 30f)) }
        assertEquals(setOf("add"), h.selection.nodes)
        canvas().performKeyInput { pressKey(Key.Delete) }
        waitForIdle()
        // Ports do not start wires: this drag from a port is a marquee.
        mouse { drag(h.port("c2", "value", PortDirection.Output), h.port("add", "a", PortDirection.Input)) }
        assertTrue(h.edits.isEmpty())
        mouse { drag(Offset(700f, 480f), Offset(690f, 470f), MouseButton.Tertiary) }
        assertNotEquals(Offset.Zero, h.viewport.pan)
    }

    @Test fun aVetoingOwnerKeepsTheGraph() = runComposeUiTest {
        val h = Harness(veto = true)
        val before = h.graph
        showEditor(h)
        mouse { drag(h.header("add"), h.header("add") + Offset(50f, 30f)) }
        mouse { drag(h.port("c2", "value", PortDirection.Output), h.port("add", "a", PortDirection.Input)) }
        h.selection.set(nodes = setOf("fmt"))
        canvas().performKeyInput { pressKey(Key.Delete) }
        waitForIdle()
        assertEquals(3, h.edits.size) // the editor asked three times
        assertEquals(before, h.graph) // and the owner said no each time
    }
}
