package org.boxtheta.ui.graph

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Windows reports AltGr as Ctrl with Alt: a letter typed so is no shortcut. The presses are made as AWT reports them. */
@OptIn(InternalComposeUiApi::class)
class GraphAltGrTest {
    private class Rig(windows: Boolean) {
        val edits = mutableListOf<GraphEdit>()
        val selection = GraphSelection(nodes = setOf("cmp"))
        var undone = 0
        val ctl = GraphController(GraphViewport(), selection, GraphNodeSizes()).also {
            it.onMac = false
            it.onWindows = windows
            it.graph = GraphFixtures.sample()
            it.schema = GraphFixtures.schema()
            it.onEdit = { e -> edits += e }
            it.onUndo = { undone++; true }
        }

        fun press(key: Key, char: Int, alt: Boolean) =
            ctl.onKey(KeyEvent(key, KeyEventType.KeyDown, codePoint = char, isCtrlPressed = true, isAltPressed = alt))
    }

    @Test fun altGrWithALetterIsNoShortcutOnWindows() {
        for ((key, sign) in listOf(Key.X to 'ź', Key.C to 'ć', Key.A to 'ą', Key.Z to 'ż', Key.D to 'đ', Key.V to '„')) {
            val r = Rig(windows = true)
            assertFalse(r.press(key, sign.code, alt = true), "AltGr+$key goes on to the parent")
            assertTrue(r.edits.isEmpty(), "AltGr+$key: ${r.edits}")
            assertEquals(setOf("cmp"), r.selection.nodes, "AltGr+$key")
            assertEquals(0, r.undone, "AltGr+$key")
            assertEquals("", r.ctl.announcement, "AltGr+$key")
        }
    }

    @Test fun ctrlIsWhatItWas() {
        for (windows in listOf(true, false)) {
            val r = Rig(windows)
            assertTrue(r.press(Key.Z, 0x1A, alt = false))
            assertEquals(1, r.undone)
            assertTrue(r.press(Key.X, 0x18, alt = false))
            assertTrue(r.edits.isNotEmpty(), "Ctrl+X cuts")
            assertTrue(r.press(Key.A, 0x01, alt = false))
            assertEquals(r.ctl.graph.nodes.map { it.id }.toSet(), r.selection.nodes)
        }
    }
}
