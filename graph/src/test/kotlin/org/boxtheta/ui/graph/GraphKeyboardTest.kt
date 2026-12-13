package org.boxtheta.ui.graph

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Button
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Every key of graph/README.md, "Keyboard". */
@OptIn(ExperimentalTestApi::class)
class GraphKeyboardTest {
    private fun focused(h: Harness) = h.selection.nodes

    @Composable
    private fun Between(h: Harness) {
        Column {
            Button("Before", {}, Modifier.testTag("before"))
            androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(400.dp)) {
                GraphEditor(h.state, Modifier.fillMaxWidth().height(400.dp))
            }
            Button("After", {}, Modifier.testTag("after"))
        }
    }

    @Test fun theCanvasIsOneTabStopAndNodeFieldsAreNotInTheTabOrder() = runComposeUiTest {
        val h = Harness()
        showEditor(h) { Between(h) }
        onNodeWithTag("before").requestFocus()
        onRoot().performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        canvas().assertIsFocused()
        onRoot().performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("after").assertIsFocused()
        onRoot().performKeyInput { withKeyDownShiftTab() }
        waitForIdle()
        canvas().assertIsFocused()
    }

    private fun androidx.compose.ui.test.KeyInjectionScope.withKeyDownShiftTab() {
        keyDown(Key.ShiftLeft)
        pressKey(Key.Tab)
        keyUp(Key.ShiftLeft)
    }

    @Test fun arrowsMoveFocusSpatiallyAndSelectionFollows() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        canvas().requestFocus()
        press(Key.DirectionRight) // nothing focused yet: the node nearest the top-left
        assertEquals(setOf("c1"), focused(h))
        press(Key.DirectionRight)
        assertEquals(setOf("add"), focused(h))
        press(Key.DirectionRight)
        assertEquals(setOf("fmt"), focused(h))
        press(Key.DirectionDown)
        assertEquals(setOf("cmp"), focused(h))
        press(Key.DirectionRight)
        assertEquals(setOf("log"), focused(h))
        press(Key.DirectionRight) // nothing further right: stays
        assertEquals(setOf("log"), focused(h))
        press(Key.DirectionLeft)
        press(Key.DirectionLeft)
        press(Key.DirectionLeft)
        assertEquals(setOf("c1"), focused(h))
        press(Key.DirectionDown)
        assertEquals(setOf("c2"), focused(h))
        canvas().assert(SemanticsMatcher("announces the node") { "Constant" in (it.config.getOrElseNullable(SemanticsProperties.StateDescription) { null } ?: "") })
        onNode(hasContentDescription("Constant node") and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)).assertExists()
    }

    @Test fun primaryArrowsMoveFocusOnlyAndSpaceTogglesSelection() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        canvas().requestFocus()
        press(Key.DirectionRight)
        press(Key.DirectionRight, primaryKey)
        assertEquals(setOf("c1"), focused(h)) // focus is on Add, selection stayed
        press(Key.Spacebar)
        assertEquals(setOf("c1", "add"), focused(h))
        assertTrue("Add selected" in announced())
        press(Key.Spacebar)
        assertEquals(setOf("c1"), focused(h))
    }

    @Test fun selectAllAndEscapeClears() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        canvas().requestFocus()
        press(Key.A, primaryKey)
        assertEquals(h.graph.nodes.map { it.id }.toSet(), h.selection.nodes)
        assertEquals(h.graph.connections.map { it.id }.toSet(), h.selection.connections)
        press(Key.Escape)
        assertTrue(h.selection.isEmpty)
    }

    @Test fun altArrowsMoveTheFocusedNodeByTheGridStepAndShiftByFour() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        canvas().requestFocus()
        press(Key.DirectionRight) // c1 at (40, 40)
        press(Key.DirectionRight, Key.AltLeft)
        press(Key.DirectionDown, Key.AltLeft, Key.ShiftLeft)
        press(Key.DirectionLeft, Key.AltLeft)
        press(Key.DirectionUp, Key.AltLeft)
        assertEquals<List<GraphEdit>>(
            listOf(
                GraphEdit.MoveNodes(mapOf("c1" to GraphPoint(56f, 40f))),
                GraphEdit.MoveNodes(mapOf("c1" to GraphPoint(56f, 104f))),
                GraphEdit.MoveNodes(mapOf("c1" to GraphPoint(40f, 104f))),
                GraphEdit.MoveNodes(mapOf("c1" to GraphPoint(40f, 88f))),
            ),
            h.edits,
        )
        assertEquals(GraphPoint(40f, 88f), h.graph.node("c1")!!.position)
    }

    @Test fun altArrowsMoveTheWholeSelectionWhenTheFocusedNodeIsInIt() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        canvas().requestFocus()
        press(Key.DirectionRight) // c1
        press(Key.DirectionDown, primaryKey) // focus c2, selection {c1}
        press(Key.Spacebar) // {c1, c2}
        press(Key.DirectionRight, Key.AltLeft)
        assertEquals(GraphEdit.MoveNodes(mapOf("c1" to GraphPoint(56f, 40f), "c2" to GraphPoint(56f, 200f))), h.edits.single())
    }

    @Test fun deleteAndBackspaceRemoveTheSelection() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        canvas().requestFocus()
        press(Key.DirectionRight)
        press(Key.DirectionRight) // Add
        press(Key.Delete)
        assertEquals(GraphEdit.RemoveNodes(setOf("add")), h.edits.single())
        assertEquals(null, h.graph.node("add"))
        assertEquals(listOf("w5", "w6"), h.graph.connections.map { it.id })
        assertTrue("Deleted 1 node" in announced())
        press(Key.DirectionRight) // the focus left with the node: the nearest to the top-left again
        press(Key.Backspace)
        assertEquals(2, h.edits.size)
        assertEquals(4, h.graph.nodes.size)
    }

    @Test fun plusMinusAndZeroZoom() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        canvas().requestFocus()
        press(Key.Equals)
        assertEquals(1.25f, h.viewport.zoom)
        press(Key.NumPadAdd)
        assertEquals(1.5625f, h.viewport.zoom)
        press(Key.Minus)
        press(Key.Minus)
        press(Key.Minus)
        assertEquals(0.8f, h.viewport.zoom, 1e-4f)
        assertTrue("Zoom 80 %" in announced())
        repeat(10) { press(Key.Minus) }
        assertEquals(GraphEditorSpec.ZOOM_MIN, h.viewport.zoom)
        press(Key.Zero)
        assertEquals(1f, h.viewport.zoom)
        repeat(10) { press(Key.Equals) }
        assertEquals(GraphEditorSpec.ZOOM_MAX, h.viewport.zoom)
    }

    private fun portCursor(label: String) = SemanticsMatcher("port $label has the cursor") {
        (it.config.getOrElseNullable(SemanticsProperties.ContentDescription) { null }?.firstOrNull()?.startsWith(label) == true) &&
            it.config.getOrElseNullable(SemanticsProperties.Selected) { null } == true
    }

    @Test fun enterEntersANodeAndArrowsTabAndSidesMoveBetweenPorts() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        canvas().requestFocus()
        pressAll(Key.DirectionRight, Key.DirectionRight) // Add: inputs a, b; output result
        press(Key.Enter)
        assertTrue("In Add: input a" in announced(), announced())
        onNode(portCursor("Input a")).assertExists()
        press(Key.DirectionDown)
        onNode(portCursor("Input b")).assertExists()
        press(Key.Tab)
        onNode(portCursor("Output result")).assertExists()
        press(Key.Tab) // wraps
        onNode(portCursor("Input a")).assertExists()
        press(Key.Tab, Key.ShiftLeft)
        onNode(portCursor("Output result")).assertExists()
        press(Key.DirectionLeft) // the input on the same row
        onNode(portCursor("Input a")).assertExists()
        press(Key.DirectionRight)
        onNode(portCursor("Output result")).assertExists()
        press(Key.DirectionUp)
        onNode(portCursor("Input b")).assertExists()
        press(Key.Escape)
        assertTrue("Left Add" in announced())
        onNode(portCursor("Input")).assertDoesNotExist()
        canvas().assertIsFocused()
        // Arrows navigate nodes again.
        press(Key.DirectionRight)
        assertEquals(setOf("fmt"), h.selection.nodes)
    }

    @Test fun enterOnAPortConnectsThroughTheCompatiblePorts() = runComposeUiTest {
        val h = Harness(GraphFixtures.sample().apply(GraphEdit.RemoveConnections(setOf("w4"))))
        showEditor(h)
        canvas().requestFocus()
        pressAll(Key.DirectionRight) // c1
        press(Key.Enter) // its output "value"
        press(Key.Enter) // connect mode: candidates nearest first
        val first = announced()
        assertTrue("Connecting Constant.value:" in first, first)
        // Candidates: Add.b, Format.value, Compare.value (Add.a is c1's own wire already).
        val seen = mutableListOf<String>()
        repeat(3) {
            seen += announced().substringAfterLast(". ").substringBefore(",").substringAfter(": ")
            press(Key.DirectionRight)
        }
        assertEquals(setOf("Add.b", "Format.value", "Compare.value"), seen.toSet())
        assertTrue(announced().contains("1 of 3"), announced()) // wrapped around
        press(Key.DirectionLeft)
        assertTrue(announced().contains("3 of 3"), announced())
        val target = announced().substringAfterLast(". ").substringBefore(",")
        press(Key.Enter)
        val edit = h.edits.single()
        val added = when (edit) {
            is GraphEdit.AddConnection -> edit.connection
            is GraphEdit.Batch -> (edit.edits.last() as GraphEdit.AddConnection).connection
            else -> error("unexpected $edit")
        }
        assertEquals(PortRef("c1", "value"), added.from)
        assertEquals(target, "${h.graph.node(added.to.nodeId)!!.title}.${added.to.portId}")
        assertTrue("Connected Constant.value to $target" in announced(), announced())
    }

    @Test fun tabAndUpDownAlsoCycleTargetsWhileConnecting() = runComposeUiTest {
        val h = Harness(GraphFixtures.sample().apply(GraphEdit.RemoveConnections(setOf("w4"))))
        showEditor(h)
        canvas().requestFocus()
        pressAll(Key.DirectionRight, Key.Enter, Key.Enter) // c1.value, connect mode, target 1 of 3
        press(Key.Tab)
        assertTrue("2 of 3" in announced(), announced())
        press(Key.DirectionDown)
        assertTrue("3 of 3" in announced(), announced())
        press(Key.Tab, Key.ShiftLeft)
        assertTrue("2 of 3" in announced(), announced())
        press(Key.DirectionUp)
        assertTrue("1 of 3" in announced(), announced())
        press(Key.Escape)
        assertTrue(h.edits.isEmpty())
    }

    @Test fun escapeCancelsAConnectionAndDeleteDisconnectsAPort() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        canvas().requestFocus()
        pressAll(Key.DirectionRight, Key.DirectionRight, Key.Enter) // Add, input a
        press(Key.Enter)
        press(Key.Escape)
        assertTrue("Connection cancelled" in announced())
        assertTrue(h.edits.isEmpty())
        press(Key.Delete) // Add.a is fed by c1 (w1)
        assertEquals(GraphEdit.RemoveConnections(setOf("w1")), h.edits.single())
        assertTrue("Disconnected Add.a" in announced())
        press(Key.Delete)
        assertTrue("Add.a is not connected" in announced())
        assertEquals(1, h.edits.size)
    }

    @Test fun aPortWithNoCandidatesSaysSo() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        canvas().requestFocus()
        repeat(8) { if (h.selection.nodes != setOf("log")) press(Key.DirectionRight) }
        assertEquals(setOf("log"), h.selection.nodes)
        // Log.message: the one text output already feeds it.
        press(Key.Enter)
        press(Key.Enter)
        assertTrue("No compatible ports for Log.message" in announced(), announced())
    }

    @Test fun tabReachesTheFieldsEscapeComesBackAndTypingIsAnEdit() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        canvas().requestFocus()
        pressAll(Key.DirectionRight, Key.DirectionRight, Key.DirectionRight) // Format: input value, output text, fields
        press(Key.Enter)
        press(Key.Tab)
        press(Key.Tab) // onto the fields: focus moves into the Template field
        waitForIdle()
        val field = onNode(hasSetTextAction() and isFocused())
        field.assertExists()
        canvas().assertIsNotFocused()
        field.performTextInput("!") // the test input types at the caret, which focus put at the start
        waitForIdle()
        assertEquals(GraphEdit.SetNodeValue("fmt", "template", JsonString("!sum = {}")), h.edits.last())
        assertEquals(JsonString("!sum = {}"), h.graph.node("fmt")!!.values["template"])
        // Keys typed in a field do not reach the canvas: Backspace edits the text, not the graph.
        field.performKeyInput { pressKey(Key.Backspace) }
        waitForIdle()
        assertEquals(6, h.graph.nodes.size)
        field.performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        canvas().assertIsFocused()
        press(Key.Escape) // leaves the node
        assertTrue("Left Format" in announced())
    }

    @Test fun tabPastTheLastFieldWrapsToTheFirstPort() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        canvas().requestFocus()
        pressAll(Key.DirectionRight, Key.DirectionRight, Key.DirectionRight) // Format
        pressAll(Key.Enter, Key.Tab, Key.Tab)
        onNode(hasSetTextAction() and isFocused()).assertExists()
        onRoot().performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        canvas().assertIsFocused()
        assertTrue(announced().endsWith("input value"), announced())
        onNode(portCursor("Input value")).assertExists()
    }

    @Test fun readOnlyNavigatesButDoesNotEdit() = runComposeUiTest {
        val h = Harness()
        showEditor(h, readOnly = true)
        canvas().requestFocus()
        pressAll(Key.DirectionRight, Key.DirectionRight)
        assertEquals(setOf("add"), h.selection.nodes)
        press(Key.DirectionRight, Key.AltLeft)
        press(Key.Delete)
        press(Key.Enter)
        press(Key.Enter) // no connect mode
        press(Key.Delete) // no disconnect
        assertTrue(h.edits.isEmpty())
        onNode(portCursor("Input a")).assertExists()
    }

    @Test fun nodesAndPortsDescribeTheirConnections() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        onNode(hasContentDescription("Add node")).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "2 of 2 inputs connected; output result to Format.value, Compare.value"),
        )
        onNode(hasContentDescription("Log node")).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "2 of 2 inputs connected"),
        )
        onNode(hasContentDescription("Input a, Number")).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "connected to Constant.value"))
        onNode(hasContentDescription("Output text, Text")).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "connected to Log.message"))
        assertTrue(announced().startsWith("6 nodes, 6 connections"), announced())
        h.selection.set(setOf("add"))
        waitForIdle()
        onNode(hasContentDescription("Add node")).assertIsSelected()
        assertTrue(announced().startsWith("6 nodes, 6 connections, 1 selected"), announced())
    }
}
