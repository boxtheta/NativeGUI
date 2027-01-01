package org.boxtheta.ui.graph

import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Alt with the command key and a letter is no shortcut of the graph editor; on Windows that is also what AltGr gives. The
 * presses are made as AWT reports them.
 */
@OptIn(InternalComposeUiApi::class)
class GraphAltGrTest {
    private class Rig(private val mac: Boolean) {
        val edits = mutableListOf<GraphEdit>()
        val selection = GraphSelection(nodes = setOf("cmp"))
        var undone = 0
        var redone = 0
        val ctl = GraphController(GraphViewport(), selection, GraphNodeSizes()).also {
            it.onMac = mac
            it.graph = GraphFixtures.sample()
            it.schema = GraphFixtures.schema()
            it.geometryState = derivedStateOf { GraphGeometry(it.graph, it.schema) }
            it.onEdit = { e -> edits += e }
            it.onUndo = { undone++; true }
            it.onRedo = { redone++; true }
        }

        fun press(key: Key, char: Int, alt: Boolean) =
            ctl.onKey(KeyEvent(key, KeyEventType.KeyDown, codePoint = char, isCtrlPressed = true, isAltPressed = alt))

        /** The system's command key with Alt. [char] is what comes of it: nothing (U+FFFF) as a rule. */
        fun pressWithAlt(key: Key, shift: Boolean = false, char: Int = 0xFFFF) = ctl.onKey(
            KeyEvent(key, KeyEventType.KeyDown, codePoint = char, isCtrlPressed = !mac, isMetaPressed = mac, isAltPressed = true, isShiftPressed = shift),
        )

        /** What a key did, if it did anything. */
        val isUntouched get() = edits.isEmpty() && undone == 0 && redone == 0 && selection.nodes == setOf("cmp") && selection.frames.isEmpty() && ctl.addMenu == null
    }

    /** Whether the command key is Cmd, as on macOS, or Ctrl, as on Windows and Linux. */
    private val systems = mapOf("Cmd" to { Rig(mac = true) }, "Ctrl" to { Rig(mac = false) })

    @Test fun altGrWithALetterIsNoShortcut() {
        for ((key, sign) in listOf(Key.X to 'ź', Key.C to 'ć', Key.A to 'ą', Key.Z to 'ż', Key.D to 'đ', Key.V to '„')) {
            val r = Rig(mac = false)
            assertFalse(r.press(key, sign.code, alt = true), "AltGr+$key goes on to the parent")
            assertTrue(r.edits.isEmpty(), "AltGr+$key: ${r.edits}")
            assertEquals(setOf("cmp"), r.selection.nodes, "AltGr+$key")
            assertEquals(0, r.undone, "AltGr+$key")
            assertEquals("", r.ctl.announcement, "AltGr+$key")
        }
    }

    @Test fun altWithTheCommandKeyAndALetterIsNoShortcut() {
        val letters = mapOf('z' to Key.Z, 'y' to Key.Y, 'c' to Key.C, 'x' to Key.X, 'v' to Key.V, 'd' to Key.D, 'g' to Key.G, 'a' to Key.A, 'f' to Key.F)
        val taken = systems.mapValues { (_, rig) ->
            letters.filterValues { key ->
                listOf(false, true).any { shift ->
                    val r = rig()
                    r.pressWithAlt(key, shift) || !r.isUntouched || r.ctl.announcement != ""
                }
            }.keys
        }
        assertEquals(systems.mapValues { emptySet() }, taken)
        // Ctrl+Y is redo on macOS too, beside Cmd+Y.
        val mac = Rig(mac = true)
        assertFalse(mac.press(Key.Y, 0x19, alt = true), "Ctrl+Option+Y")
        assertEquals(0, mac.redone)
    }

    @Test fun altWithTheCommandKeyUndoesNothingInsideANode() {
        for ((system, rig) in systems) for (key in listOf(Key.Z, Key.Y)) {
            val r = rig()
            r.ctl.enterNode("cmp")
            assertFalse(r.pressWithAlt(key), "$system $key goes on to the parent")
            assertTrue(r.isUntouched, "$system $key")
        }
    }

    /** AltGr with 0 types } on a German keyboard, and AltGr with + a tilde: no zoom. */
    @Test fun altWithTheCommandKeyDoesNotZoom() {
        for ((system, rig) in systems) for ((key, sign) in listOf(Key.Zero to '}', Key.Plus to '~', Key.Equals to '=', Key.Minus to '\\')) {
            for (char in listOf(sign.code, 0xFFFF)) {
                val r = rig()
                r.ctl.viewport.zoomTo(0.75f, Offset.Zero)
                assertFalse(r.pressWithAlt(key, char = char), "$system $key goes on to the parent")
                assertEquals(0.75f, r.ctl.viewport.zoom, "$system $key")
            }
        }
    }

    @Test fun whatIsMeantToHaveAltKeepsIt() {
        for ((system, rig) in systems) {
            val r = rig()
            r.ctl.graph = r.ctl.graph.copy(frames = listOf(GraphFrame("f", "Frame", GraphPoint(0f, 0f), 320f, 160f)))
            r.ctl.focusFrame = "f"
            assertTrue(r.pressWithAlt(Key.DirectionRight), system)
            assertEquals(336f, (r.edits.single() as GraphEdit.SetFrameBounds).width, "$system: the frame is wider")
        }
    }

    @Test fun ctrlIsWhatItWas() {
        val r = Rig(mac = false)
        assertTrue(r.press(Key.Z, 0x1A, alt = false))
        assertEquals(1, r.undone)
        assertTrue(r.press(Key.X, 0x18, alt = false))
        assertTrue(r.edits.isNotEmpty(), "Ctrl+X cuts")
        assertTrue(r.press(Key.A, 0x01, alt = false))
        assertEquals(r.ctl.graph.nodes.map { it.id }.toSet(), r.selection.nodes)
    }
}
