package org.boxtheta.ui.editors

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Every key of editors/README.md, "Hex editor", "Keyboard". */
@OptIn(ExperimentalTestApi::class)
class HexKeyboardTest {
    private fun b(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    private fun seq(n: Int) = ByteArray(n) { it.toByte() }

    @Test fun arrowsHomeEndAndPages() = runComposeUiTest {
        val h = HexHost(seq(200))
        showHex(h)
        focusHex()
        key(Key.DirectionRight); assertEquals(1, h.view.cursor)
        key(Key.DirectionDown); assertEquals(17, h.view.cursor)
        key(Key.DirectionLeft); assertEquals(16, h.view.cursor)
        key(Key.DirectionUp); assertEquals(0, h.view.cursor)
        key(Key.DirectionUp); assertEquals(0, h.view.cursor)
        key(Key.MoveEnd); assertEquals(15, h.view.cursor)
        key(Key.MoveHome); assertEquals(0, h.view.cursor)
        key(Key.MoveEnd, primaryKey); assertEquals(200, h.view.cursor, "the append position")
        key(Key.MoveHome, primaryKey); assertEquals(0, h.view.cursor)
        key(Key.PageDown); assertTrue(h.view.cursor >= 16 && h.view.cursor % 16 == 0)
        val down = h.view.cursor
        key(Key.PageUp); assertEquals(0, h.view.cursor)
        assertTrue(down > 0)
    }

    @Test fun shiftExtendsTheSelectionAndEscClearsIt() = runComposeUiTest {
        val h = HexHost(seq(64))
        showHex(h)
        focusHex()
        key(Key.DirectionRight, Key.ShiftLeft)
        key(Key.DirectionRight, Key.ShiftLeft)
        assertEquals(0..2, h.view.selection)
        key(Key.DirectionDown, Key.ShiftLeft)
        assertEquals(0..18, h.view.selection)
        key(Key.Escape)
        assertNull(h.view.selection)
        assertEquals(0, h.escapesSeen)
        key(Key.Escape)
        assertEquals(1, h.escapesSeen, "with nothing to cancel Esc goes on to the parent (a dialog closes)")
    }

    @Test fun theEditorIsOneTabStopAndTabSwitchesColumnsFirst() = runComposeUiTest {
        val h = HexHost(seq(16))
        showHex(h, toolbar = false)
        onNodeWithTag("before").requestFocus()
        key(Key.Tab)
        hexBody().assertIsFocused()
        assertEquals(HexColumn.Hex, h.view.column)
        key(Key.Tab)
        assertEquals(HexColumn.Text, h.view.column)
        hexBody().assertIsFocused()
        key(Key.Tab)
        onNodeWithTag("after").assertIsFocused()
        key(Key.Tab, Key.ShiftLeft)
        hexBody().assertIsFocused()
        key(Key.Tab, Key.ShiftLeft)
        assertEquals(HexColumn.Hex, h.view.column)
        key(Key.Tab, Key.ShiftLeft)
        onNodeWithTag("before").assertIsFocused()
        // Ctrl+Tab leaves at once, from either column.
        hexBody().requestFocus(); waitForIdle()
        key(Key.Tab, Key.CtrlLeft)
        onNodeWithTag("after").assertIsFocused()
    }

    @Test fun twoHexDigitsWriteAByteAndEscAbandonsAHalfTypedOne() = runComposeUiTest {
        val h = HexHost(seq(8))
        showHex(h)
        focusHex()
        typeKeys("a")
        assertEquals(10, h.view.pendingNibble, "half-typed")
        assertEquals(0, h.bytes[0].toInt())
        typeKeys("b")
        assertEquals(0xAB.toByte(), h.bytes[0])
        assertEquals(1, h.view.cursor)
        typeKeys("c")
        key(Key.Escape)
        assertEquals(-1, h.view.pendingNibble)
        assertEquals(1, h.bytes[1].toInt())
        typeKeys("g") // not a hex digit: ignored
        assertEquals(-1, h.view.pendingNibble)
        assertEquals(8, h.bytes.size)
        assertEquals(1, h.state.changedCount)
    }

    /**
     * Presses [key] as AWT reports it, with [char] for its character: U+FFFF (`CHAR_UNDEFINED`) for a key that types
     * none, which the test's own key input never sends. Returns whether anything consumed the press.
     */
    @OptIn(InternalComposeUiApi::class)
    private fun ComposeUiTest.awtKey(key: Key, char: Int = 0xFFFF, shift: Boolean = false): Boolean {
        val e = KeyEvent(key, KeyEventType.KeyDown, codePoint = char, isShiftPressed = shift)
        return runOnUiThread { (this as SkikoComposeUiTest).scene.sendKeyEvent(e) }.also { waitForIdle() }
    }

    @Test fun aKeyWithoutACharacterTypesNothing() = runComposeUiTest {
        val h = HexHost(seq(8))
        showHex(h)
        focusHex()
        for (column in HexColumn.entries) {
            h.view.column = column
            for (key in listOf(Key.ShiftLeft, Key.CapsLock, Key.F1)) {
                val consumed = awtKey(key, shift = key == Key.ShiftLeft)
                assertContentEquals(seq(8), h.bytes, "$key in the $column column")
                assertFalse(consumed, "$key in the $column column goes on to the parent")
            }
        }
        assertTrue(awtKey(Key.A, 'A'.code, shift = true))
        assertContentEquals(b('A'.code, 1, 2, 3, 4, 5, 6, 7), h.bytes)
    }

    @Test fun aReadOnlyEditorLeavesAKeyWithoutACharacterToOthers() = runComposeUiTest {
        val h = HexHost(seq(8))
        showHex(h, readOnly = true)
        focusHex()
        for (column in HexColumn.entries) {
            h.view.column = column
            assertFalse(awtKey(Key.ShiftLeft, shift = true), "$column column")
        }
    }

    @Test fun aKeyWithoutACharacterIsNotRefusedPastTheEnd() = runComposeUiTest {
        val h = HexHost(seq(1))
        showHex(h, resizable = false)
        focusHex()
        h.view.column = HexColumn.Text
        awtKey(Key.A, 'a'.code)
        awtKey(Key.ShiftLeft, shift = true)
        assertNull(h.view.message)
        awtKey(Key.B, 'b'.code)
        assertEquals(HexWords.PAST_END, h.view.message)
    }

    @Test fun charactersTypedInTheTextColumn() = runComposeUiTest {
        val h = HexHost(seq(8))
        showHex(h)
        focusHex()
        key(Key.Tab)
        typeKeys("Hi")
        assertContentEquals(b('H'.code, 'i'.code, 2, 3, 4, 5, 6, 7), h.bytes)
    }

    @Test fun insertTogglesTheModeAndInsertModeInserts() = runComposeUiTest {
        val h = HexHost(seq(4))
        showHex(h)
        focusHex()
        key(Key.Insert)
        assertEquals(HexMode.Insert, h.view.mode)
        typeKeys("ff")
        assertContentEquals(b(0xFF, 0, 1, 2, 3), h.bytes)
        key(Key.Insert)
        assertEquals(HexMode.Overwrite, h.view.mode)
    }

    @Test fun backspaceAndDeleteInBothModes() = runComposeUiTest {
        val h = HexHost(seq(6))
        showHex(h)
        focusHex()
        key(Key.DirectionRight); key(Key.DirectionRight)
        // Overwrite: Backspace steps back without changing anything; Delete writes 00.
        key(Key.Backspace)
        assertEquals(1, h.view.cursor)
        assertContentEquals(seq(6), h.bytes)
        key(Key.Delete)
        assertContentEquals(b(0, 0, 2, 3, 4, 5), h.bytes)
        // Insert: Backspace removes the byte before, Delete the byte under the cursor.
        key(Key.Insert)
        key(Key.DirectionRight); key(Key.DirectionRight) // cursor 3
        key(Key.Backspace)
        assertContentEquals(b(0, 0, 3, 4, 5), h.bytes)
        assertEquals(2, h.view.cursor)
        key(Key.Delete)
        assertContentEquals(b(0, 0, 4, 5), h.bytes)
        // A selection goes with either key.
        key(Key.DirectionRight, Key.ShiftLeft)
        key(Key.Delete)
        assertContentEquals(b(0, 0), h.bytes)
    }

    @Test fun undoAndRedo() = runComposeUiTest {
        val h = HexHost(seq(4))
        showHex(h)
        focusHex()
        typeKeys("1122")
        assertContentEquals(b(0x11, 0x22, 2, 3), h.bytes)
        key(Key.Z, primaryKey)
        assertContentEquals(seq(4), h.bytes, "a typed run is one step")
        key(Key.Z, primaryKey, Key.ShiftLeft)
        assertContentEquals(b(0x11, 0x22, 2, 3), h.bytes)
        key(Key.Z, primaryKey)
        key(Key.Y, Key.CtrlLeft)
        assertContentEquals(b(0x11, 0x22, 2, 3), h.bytes)
    }

    @Test fun selectAllCopyAndPaste() = runComposeUiTest {
        val h = HexHost(b(0x41, 0x42, 0x00, 0xFF))
        showHex(h)
        focusHex()
        key(Key.A, primaryKey)
        assertEquals(0..3, h.view.selection)
        key(Key.C, primaryKey)
        assertEquals("41 42 00 FF", h.clipboard.text)
        key(Key.Tab)
        key(Key.C, primaryKey)
        assertEquals("AB..", h.clipboard.text, "the text column copies its characters")
        key(Key.Tab, Key.ShiftLeft)
        key(Key.MoveHome, primaryKey)
        h.clipboard.text = "de ad"
        key(Key.V, primaryKey)
        assertContentEquals(b(0xDE, 0xAD, 0x00, 0xFF), h.bytes)
        h.clipboard.text = "not hex!"
        key(Key.V, primaryKey)
        assertContentEquals(b(0xDE, 0xAD, 0x00, 0xFF), h.bytes)
        assertTrue(hexBody().stateText().contains("Paste refused"))
        assertEquals(HexWords.NOT_HEX, h.view.message)
        // In the text column the clipboard text is written as UTF-8.
        key(Key.Tab)
        key(Key.MoveHome, primaryKey)
        h.clipboard.text = "ok"
        key(Key.V, primaryKey)
        assertContentEquals(b('o'.code, 'k'.code, 0x00, 0xFF), h.bytes)
    }

    @Test fun cutOnlyRemovesInInsertMode() = runComposeUiTest {
        val h = HexHost(seq(4))
        showHex(h)
        focusHex()
        key(Key.DirectionRight, Key.ShiftLeft)
        key(Key.X, primaryKey)
        assertEquals("00 01", h.clipboard.text)
        assertContentEquals(seq(4), h.bytes, "overwrite mode never changes the size: cut copies")
        key(Key.Insert)
        key(Key.DirectionRight, Key.ShiftLeft) // the selection now runs 0..2
        key(Key.X, primaryKey)
        assertEquals("00 01 02", h.clipboard.text)
        assertContentEquals(b(3), h.bytes)
    }

    @Test fun goToTakesHexOrDecimalAndReportsOutOfRange() = runComposeUiTest {
        val h = HexHost(seq(100))
        showHex(h)
        focusHex()
        key(Key.G, primaryKey)
        onNode(isFocused() and hasSetTextAction()).performTextInput("0x20")
        key(Key.Enter)
        assertEquals(0x20, h.view.cursor)
        hexBody().assertIsFocused()
        key(Key.G, primaryKey)
        val field = onNode(isFocused() and hasSetTextAction())
        h.view.gotoText = ""
        waitForIdle()
        field.performTextInput("50")
        key(Key.Enter)
        assertEquals(50, h.view.cursor)
        key(Key.G, primaryKey)
        h.view.gotoText = ""
        waitForIdle()
        onNode(isFocused() and hasSetTextAction()).performTextInput("0x1000")
        key(Key.Enter)
        assertEquals(50, h.view.cursor)
        assertTrue(h.view.gotoError!!.contains("past the end"))
        onNodeWithText(h.view.gotoError!!, substring = true).assertExists()
    }

    @Test fun findHexOrTextNextPreviousWrapsAndNotFound() = runComposeUiTest {
        val h = HexHost("..xy..xy..xy".toByteArray())
        showHex(h)
        focusHex()
        key(Key.F, primaryKey)
        onNode(isFocused() and hasSetTextAction()).performTextInput("xy")
        key(Key.Enter)
        assertEquals(2..3, h.view.selection)
        key(Key.Enter)
        assertEquals(6..7, h.view.selection)
        key(Key.Enter)
        assertEquals(10..11, h.view.selection)
        key(Key.Enter)
        assertEquals(2..3, h.view.selection)
        assertEquals(HexWords.WRAPPED, h.view.findMessage)
        key(Key.Enter, Key.ShiftLeft)
        assertEquals(10..11, h.view.selection)
        assertEquals(HexWords.WRAPPED_BACK, h.view.findMessage)
        // Hex bytes: 2E 78 is ".x".
        h.view.findQuery = "2E 78"
        key(Key.Enter)
        assertEquals(1..2, h.view.selection)
        // A quoted query is text even when it reads as hex.
        h.view.findQuery = "\"ab\""
        key(Key.Enter)
        assertEquals(HexWords.NOT_FOUND, h.view.findMessage)
        onNodeWithText(HexWords.NOT_FOUND).assertExists()
        // F3 and Shift+F3 from the body.
        h.view.findQuery = "xy"
        focusHex()
        key(Key.F3)
        assertEquals(2..3, h.view.selection, "the next match after the selection's start (1)")
        key(Key.F3)
        assertEquals(6..7, h.view.selection)
        key(Key.F3, Key.ShiftLeft)
        assertEquals(2..3, h.view.selection)
    }

    @Test fun withoutTheToolbarFindOpensABarThatEscCloses() = runComposeUiTest {
        val h = HexHost("xyz".toByteArray())
        showHex(h, toolbar = false)
        focusHex()
        key(Key.F, primaryKey)
        assertEquals(HexSearchField.Find, h.view.searchBar)
        onNode(isFocused() and hasSetTextAction()).performTextInput("z")
        key(Key.Enter)
        assertEquals(2..2, h.view.selection)
        key(Key.Escape)
        assertNull(h.view.searchBar)
        hexBody().assertIsFocused()
    }

    @Test fun maxSizeRefusesGrowthWithAnAnnouncement() = runComposeUiTest {
        val h = HexHost(seq(4))
        showHex(h, maxSize = 4)
        focusHex()
        key(Key.Insert)
        typeKeys("ff")
        assertEquals(4, h.bytes.size)
        assertEquals(HexWords.tooBig(4), h.view.message)
        assertTrue(hexBody().stateText().contains("maximum"))
    }

    @Test fun fixedSizeIsOverwriteOnly() = runComposeUiTest {
        val h = HexHost(seq(2))
        showHex(h, resizable = false)
        focusHex()
        key(Key.Insert)
        assertEquals(HexWords.FIXED, h.view.message)
        typeKeys("aabbcc")
        assertContentEquals(b(0xAA, 0xBB), h.bytes)
        assertEquals(1, h.view.cursor, "the cursor stays on the last byte")
        h.clipboard.text = "01 02 03"
        key(Key.MoveHome, primaryKey)
        key(Key.V, primaryKey)
        assertContentEquals(b(0xAA, 0xBB), h.bytes)
        assertEquals(HexWords.PAST_END, h.view.message)
    }

    @Test fun readOnlyIsAWorkingViewer() = runComposeUiTest {
        val h = HexHost("hello".toByteArray())
        showHex(h, readOnly = true)
        focusHex()
        typeKeys("aa")
        key(Key.Delete)
        h.clipboard.text = "00"
        key(Key.V, primaryKey)
        assertContentEquals("hello".toByteArray(), h.bytes)
        key(Key.DirectionRight, Key.ShiftLeft)
        key(Key.C, primaryKey)
        assertEquals("68 65", h.clipboard.text)
        key(Key.F, primaryKey)
        onNode(isFocused() and hasSetTextAction()).performTextInput("llo")
        key(Key.Enter)
        assertEquals(2..4, h.view.selection)
    }
}
