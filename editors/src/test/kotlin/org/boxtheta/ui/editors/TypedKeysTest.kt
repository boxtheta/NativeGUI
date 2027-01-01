package org.boxtheta.ui.editors

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * What a key press is to the editors, on each system: a sign that is typed, or a shortcut. The presses are made as AWT
 * reports them there and go to the editors' controllers, so that every system's keys are tested on any of them.
 */
@OptIn(InternalComposeUiApi::class)
class TypedKeysTest {
    /** A key without a character, as AWT reports it (`CHAR_UNDEFINED`). */
    private val none = 0xFFFF

    private fun press(key: Key, char: Int = none, ctrl: Boolean = false, meta: Boolean = false, alt: Boolean = false, shift: Boolean = false) =
        KeyEvent(key, KeyEventType.KeyDown, codePoint = char, isCtrlPressed = ctrl, isMetaPressed = meta, isAltPressed = alt, isShiftPressed = shift)

    /** AltGr with [key] on Windows, which reports it as Ctrl with Alt. */
    private fun altGr(key: Key, char: Char, shift: Boolean = false) = press(key, char.code, ctrl = true, alt = true, shift = shift)

    /** Option with [key] on macOS. */
    private fun option(key: Key, char: Char) = press(key, char.code, alt = true)

    /** The primary shortcut modifier of [system] with [key]; Windows gives Ctrl with a letter a control character. */
    private fun primary(system: KeySystem, key: Key, letter: Char, shift: Boolean = false) =
        if (system == KeySystem.Mac) press(key, letter.code, meta = true, shift = shift) else press(key, letter.uppercaseChar() - '@', ctrl = true, shift = shift)

    /**
     * The command key of [system] with Alt and [key], from which no sign comes. On Windows it is also what AltGr gives with a
     * key that has no third sign, such as X on a German keyboard: without a character or with Ctrl's control character.
     */
    private fun withAlt(system: KeySystem, key: Key, letter: Char, shift: Boolean = false): List<KeyEvent> =
        if (system == KeySystem.Mac) listOf(press(key, letter.code, meta = true, alt = true, shift = shift))
        else listOf(none, letter.uppercaseChar() - '@').map { press(key, it, ctrl = true, alt = true, shift = shift) }

    private class TableRig(system: KeySystem) {
        val state = TableEditorState(TableFixtures.channels)
        val view get() = state.view
        val ctl = TableController(state.view).also {
            it.system = system
            it.table = state.table
            it.onEdit = { e -> state.apply(e); it.table = state.table }
            it.onUndo = { state.undo().also { _ -> it.table = state.table } }
            it.onRedo = { state.redo().also { _ -> it.table = state.table } }
        }
        val draft get() = view.draft?.text
    }

    private class HexRig(system: KeySystem) {
        val state = HexEditorState(HexBytes.of(ByteArray(8) { it.toByte() }))
        val view get() = state.view
        val ctl = HexController(state.view).also {
            it.system = system
            it.bytes = state.bytes
            it.onEdit = { e -> state.apply(e); it.bytes = state.bytes }
            it.onUndo = { state.undo().also { _ -> it.bytes = state.bytes } }
            it.onRedo = { state.redo().also { _ -> it.bytes = state.bytes } }
        }
        val bytes: ByteArray get() = state.bytes.toByteArray()
    }

    /** The letters of a Polish keyboard that lie on the keys of shortcuts, and two that lie on none. */
    private val polish = listOf(Key.X to 'ź', Key.C to 'ć', Key.A to 'ą', Key.Z to 'ż', Key.E to 'ę', Key.L to 'ł')

    @Test fun altGrBeginsACellOnWindows() {
        for ((key, sign) in polish) {
            val t = TableRig(KeySystem.Windows)
            assertTrue(t.ctl.onKey(altGr(key, sign)), "AltGr+$key is taken")
            assertEquals(sign.toString(), t.draft, "AltGr+$key begins the cell")
            assertEquals(TableRange(0, 0, 0, 0), t.view.selection, "AltGr+$key selects nothing")
            assertEquals(TableFixtures.channels, t.state.table, "AltGr+$key changes no cell")
            val s = TableRig(KeySystem.Windows)
            s.ctl.onKey(altGr(key, sign.uppercaseChar(), shift = true))
            assertEquals(sign.uppercase(), s.draft, "AltGr+Shift+$key")
        }
    }

    @Test fun altGrUndoesNothingOnWindows() {
        val t = TableRig(KeySystem.Windows)
        t.state.apply(TableEdit.SetCells(0, 0, listOf(listOf("new"))))
        t.ctl.table = t.state.table
        t.ctl.onKey(altGr(Key.Z, 'ż'))
        assertEquals("new", t.state.table.cell(0, 0))
        assertEquals("ż", t.draft)
    }

    @Test fun optionBeginsACellOnMacOS() {
        for ((key, sign) in polish) {
            val t = TableRig(KeySystem.Mac)
            assertTrue(t.ctl.onKey(option(key, sign)), "Option+$key is taken")
            assertEquals(sign.toString(), t.draft)
        }
    }

    @Test fun aLetterTypedWithAltGrOrOptionBeforeTheCellHasTheFocusIsKept() {
        for ((system, second) in listOf(KeySystem.Windows to altGr(Key.L, 'ł'), KeySystem.Mac to option(Key.L, 'ł'))) {
            val t = TableRig(system)
            t.ctl.onKey(press(Key.Z, 'z'.code))
            assertTrue(t.ctl.onEarlyEditKey(second), "$system")
            assertEquals("zł", t.draft, "$system")
        }
    }

    /** What is held with Alt and types nothing, or types what cannot be seen, begins no cell. */
    @Test fun altThatTypesNoSignBeginsNoCell() {
        val quiet = listOf(
            KeySystem.Windows to press(Key.AltRight, none, ctrl = true, alt = true), // AltGr itself
            KeySystem.Windows to press(Key.X, 'x'.code, alt = true), // Alt+X: a menu's letter
            KeySystem.Windows to altGr(Key.Spacebar, '\u00A0'),
            KeySystem.Other to press(Key.X, 'x'.code, alt = true),
            KeySystem.Mac to press(Key.AltLeft, none, alt = true),
            KeySystem.Mac to option(Key.Spacebar, '\u00A0'),
            KeySystem.Mac to option(Key(java.awt.event.KeyEvent.VK_DEAD_ACUTE), '´'), // waits for the letter it stands on
        )
        for ((system, e) in quiet) {
            val t = TableRig(system)
            t.ctl.onKey(e)
            assertNull(t.draft, "$system $e")
            assertEquals(TableFixtures.channels, t.state.table, "$system $e")
        }
    }

    @Test fun shortcutsAreWhatTheyWere() {
        for (system in KeySystem.entries) {
            val t = TableRig(system)
            assertTrue(t.ctl.onKey(primary(system, Key.A, 'a')))
            assertEquals(TableRange(0, 0, 3, 3), t.view.selection, "$system: all")
            t.ctl.onKey(press(Key.Escape, 0x1B))
            assertTrue(t.ctl.onKey(primary(system, Key.X, 'x')))
            assertEquals("", t.state.table.cell(0, 0), "$system: cut")
            assertTrue(t.ctl.onKey(primary(system, Key.Z, 'z')))
            assertEquals("core0.vdd", t.state.table.cell(0, 0), "$system: undo")
            assertTrue(t.ctl.onKey(primary(system, Key.Y, 'y')))
            assertEquals("", t.state.table.cell(0, 0), "$system: redo")
            assertTrue(t.ctl.onKey(primary(system, Key.Z, 'z')))
            assertTrue(t.ctl.onKey(primary(system, Key.Z, 'z', shift = true)))
            assertEquals("", t.state.table.cell(0, 0), "$system: redo with Shift")
            assertTrue(t.ctl.onKey(primary(system, Key.C, 'c')), "$system: copy")
            assertNull(t.draft)
            assertTrue(t.ctl.onKey(press(Key.DirectionDown, alt = true)))
            assertEquals("core1.vdd", t.state.table.cell(0, 0), "$system: Alt and an arrow move the row")
            assertEquals(1, t.view.row)
        }
    }

    @Test fun altWithTheCommandKeyAndALetterIsNoShortcutOfTheTable() {
        fun isTaken(system: KeySystem, e: KeyEvent): Boolean {
            val t = TableRig(system)
            // A change to undo and one to do again.
            for (text in listOf("one", "two")) t.state.apply(TableEdit.SetCells(0, 0, listOf(listOf(text))))
            t.state.undo()
            t.ctl.table = t.state.table
            val used = t.ctl.onKey(e)
            return used || t.state.table.cell(0, 0) != "one" || t.view.selection != TableRange(0, 0, 0, 0) || t.draft != null || t.view.announcement != ""
        }
        val letters = listOf(Key.Z to 'z', Key.Y to 'y', Key.A to 'a', Key.C to 'c', Key.X to 'x', Key.V to 'v')
        val taken = KeySystem.entries.associateWith { system ->
            letters.filter { (key, letter) -> listOf(false, true).any { shift -> withAlt(system, key, letter, shift).any { isTaken(system, it) } } }.map { it.second }
        }
        assertEquals(KeySystem.entries.associateWith { emptyList() }, taken)
    }

    @Test fun altWithTheCommandKeyAndZUndoesNothingInATableWithoutColumns() {
        for (system in KeySystem.entries) {
            val t = TableRig(system)
            t.state.apply(TableEdit.RemoveColumns(0, 4))
            t.ctl.table = t.state.table
            for (e in withAlt(system, Key.Z, 'z')) assertFalse(t.ctl.onKey(e), "$system")
            assertEquals(0, t.state.table.columnCount, "$system")
            assertTrue(t.ctl.onKey(primary(system, Key.Z, 'z')))
            assertEquals(4, t.state.table.columnCount, "$system: undo without Alt")
        }
    }

    @Test fun aKeyWithoutACharacterBeginsNoCell() {
        for (system in KeySystem.entries) for (key in listOf(Key.ShiftLeft, Key.CapsLock, Key.F1, Key.CtrlLeft, Key.MetaLeft)) {
            val t = TableRig(system)
            assertFalse(t.ctl.onKey(press(key, shift = key == Key.ShiftLeft)), "$system $key goes on to the parent")
            assertNull(t.draft, "$system $key")
            t.ctl.onKey(press(Key.A, 'a'.code))
            t.ctl.onEarlyEditKey(press(key, shift = key == Key.ShiftLeft))
            assertEquals("a", t.draft, "$system $key while the cell opens")
        }
    }

    @Test fun altGrAndOptionTypeInTheHexEditorsText() {
        for ((system, make) in listOf(KeySystem.Windows to { k: Key, c: Char -> altGr(k, c) }, KeySystem.Mac to { k: Key, c: Char -> option(k, c) })) for ((key, sign) in polish) {
            val h = HexRig(system)
            h.view.column = HexColumn.Text
            assertTrue(h.ctl.onKey(make(key, sign)), "$system $key")
            val typed = sign.toString().toByteArray()
            assertContentEquals(typed + ByteArray(8) { it.toByte() }.drop(typed.size), h.bytes, "$system $key")
            assertNull(h.view.anchor, "$system $key selects nothing")
        }
    }

    @Test fun altGrIsNoShortcutInTheHexEditorsBytes() {
        for ((key, sign) in polish) {
            val h = HexRig(KeySystem.Windows)
            h.ctl.onKey(altGr(key, sign))
            assertContentEquals(ByteArray(8) { it.toByte() }, h.bytes, "$key")
            assertNull(h.view.anchor, "$key selects nothing")
        }
    }

    @Test fun altWithTheCommandKeyAndALetterIsNoShortcutOfTheHexEditor() {
        val letters = listOf(
            Key.Z to 'z', Key.Y to 'y', Key.A to 'a', Key.C to 'c', Key.X to 'x', Key.V to 'v', Key.F to 'f', Key.G to 'g', Key.I to 'i',
        )
        fun isTaken(system: KeySystem, column: HexColumn, e: KeyEvent): Boolean {
            val h = HexRig(system)
            h.view.column = column
            for (b in 1..2) h.state.apply(HexEdit.Overwrite(0, HexBytes.of(byteArrayOf(b.toByte()))))
            h.state.undo()
            h.ctl.bytes = h.state.bytes
            val used = h.ctl.onKey(e)
            return used || h.bytes[0] != 1.toByte() || h.view.anchor != null || h.view.mode != HexMode.Overwrite || h.view.searchBar != null || h.view.announcement != ""
        }
        for (column in HexColumn.entries) {
            val taken = KeySystem.entries.associateWith { system ->
                letters.filter { (key, letter) ->
                    listOf(false, true).any { shift -> withAlt(system, key, letter, shift).any { isTaken(system, column, it) } }
                }.map { it.second }
            }
            assertEquals(KeySystem.entries.associateWith { emptyList() }, taken, "$column")
        }
        // Ctrl+Y is redo on macOS too, beside Cmd+Y.
        assertFalse(isTaken(KeySystem.Mac, HexColumn.Hex, press(Key.Y, 0x19, ctrl = true, alt = true)), "Ctrl+Option+Y")
    }

    @Test fun shortcutsOfTheHexEditorAreWhatTheyWere() {
        for (system in KeySystem.entries) {
            val h = HexRig(system)
            h.view.column = HexColumn.Text
            h.ctl.onKey(press(Key.Q, 'q'.code))
            assertTrue(h.ctl.onKey(primary(system, Key.Z, 'z')))
            assertContentEquals(ByteArray(8) { it.toByte() }, h.bytes, "$system: undo")
            assertTrue(h.ctl.onKey(primary(system, Key.Y, 'y')))
            assertEquals('q'.code.toByte(), h.bytes[0], "$system: redo")
            assertTrue(h.ctl.onKey(primary(system, Key.A, 'a')))
            assertEquals(8, h.view.selection?.count(), "$system: all")
        }
    }
}
