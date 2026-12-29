package org.boxtheta.ui.editors

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Every key of editors/README.md, "Table editor", "Keyboard". */
@OptIn(ExperimentalTestApi::class)
class TableKeyboardTest {
    private fun big(rows: Int) = Table(TableFixtures.channelColumns, List(rows) { listOf("ch$it", "1", "auto", "false") })

    @Test fun arrowsShiftArrowsAndEdges() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        focusGrid()
        key(Key.DirectionDown); key(Key.DirectionRight)
        assertEquals(1 to 1, h.view.row to h.view.column)
        key(Key.DirectionDown, Key.ShiftLeft); key(Key.DirectionRight, Key.ShiftLeft)
        assertEquals(TableRange(1, 1, 2, 2), h.view.selection)
        key(Key.DirectionRight, primaryKey)
        assertEquals(3, h.view.column)
        key(Key.DirectionDown, primaryKey)
        assertEquals(4, h.view.row, "the new-row line")
        key(Key.DirectionUp, primaryKey)
        assertEquals(0, h.view.row)
        key(Key.MoveEnd)
        assertEquals(3, h.view.column)
        key(Key.MoveHome)
        assertEquals(0, h.view.column)
        key(Key.MoveEnd, primaryKey)
        assertEquals(3 to 3, h.view.row to h.view.column, "the last cell")
        key(Key.MoveHome, primaryKey)
        assertEquals(0 to 0, h.view.row to h.view.column)
        key(Key.DirectionDown, primaryKey, Key.ShiftLeft)
        assertEquals(TableRange(0, 0, 3, 0), h.view.selection, "Ctrl+Shift extends to the last row (not the new-row line)")
    }

    @Test fun pageUpAndDown() = runComposeUiTest {
        val h = TableHost(big(100))
        showTable(h, maxVisibleRows = 10)
        focusGrid()
        key(Key.PageDown)
        assertTrue(h.view.row in 7..10)
        val r = h.view.row
        key(Key.PageDown)
        assertEquals(2 * r, h.view.row)
        key(Key.PageUp); key(Key.PageUp)
        assertEquals(0, h.view.row)
    }

    @Test fun theGridIsOneTabStop() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        onNodeWithTag("before").requestFocus()
        key(Key.Tab)
        grid().assertIsFocused()
        key(Key.Tab)
        onNodeWithTag("after").assertIsFocused()
        key(Key.Tab, Key.ShiftLeft)
        grid().assertIsFocused()
        key(Key.Tab, Key.ShiftLeft)
        onNodeWithTag("before").assertIsFocused()
    }

    @Test fun typingReplacesEnterCommitsAndMovesDown() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        focusGrid()
        typeKeys("a")
        typeInto("b")
        assertTrue(h.view.editing)
        assertEquals("ab", h.view.draft!!.text)
        key(Key.Enter)
        assertFalse(h.view.editing)
        assertEquals("ab", h.cell(0, 0))
        assertEquals(1, h.view.row)
        grid().assertIsFocused()
    }

    @Test fun f2AndEnterKeepTheTextEscCancels() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        focusGrid()
        key(Key.F2)
        assertEquals("core0.vdd", h.view.draft!!.text)
        typeInto("x")
        assertEquals("core0.vddx", h.view.draft!!.text)
        key(Key.Escape)
        assertFalse(h.view.editing)
        assertEquals("core0.vdd", h.cell(0, 0))
        assertEquals(0, h.escapesSeen)
        key(Key.Enter)
        assertEquals("core0.vdd", h.view.draft!!.text)
        key(Key.Escape)
    }

    @Test fun tabWhileEditingCommitsAndMovesAcrossThenToTheNextRow() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        focusGrid()
        key(Key.DirectionRight) // B1
        typeKeys("2")
        key(Key.Tab)
        assertEquals("2", h.cell(0, 1))
        assertEquals(0 to 2, h.view.row to h.view.column)
        key(Key.DirectionRight) // D1
        key(Key.F2)
        assertFalse(h.view.editing, "a checkbox cell toggles instead of editing")
        assertEquals("false", h.cell(0, 3))
        key(Key.DirectionLeft); key(Key.DirectionLeft) // B1
        typeKeys("3")
        key(Key.Tab, Key.ShiftLeft)
        assertEquals("3", h.cell(0, 1))
        assertEquals(0, h.view.column)
        // Arrows leave a typed-into cell; in an F2 cell Left/Right move the caret.
        typeKeys("z")
        key(Key.DirectionRight)
        assertEquals("z", h.cell(0, 0))
        assertEquals(1, h.view.column)
    }

    @Test fun deleteAndBackspaceClearTheSelection() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        focusGrid()
        key(Key.DirectionRight, Key.ShiftLeft); key(Key.DirectionDown, Key.ShiftLeft)
        key(Key.Delete)
        assertEquals(listOf("", "", "auto"), h.table.rows[0].take(3))
        assertEquals(listOf("", "", "auto"), h.table.rows[1].take(3))
        key(Key.Z, primaryKey)
        assertEquals("core0.vdd", h.cell(0, 0))
        key(Key.Backspace)
        assertEquals("", h.cell(1, 1))
    }

    @Test fun spaceTogglesCheckboxesAndOpensChoices() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        focusGrid()
        key(Key.MoveEnd) // D1, true
        key(Key.DirectionDown, Key.ShiftLeft) // D1:D2
        key(Key.Spacebar)
        assertEquals(listOf("false", "false"), h.table.rows.take(2).map { it[3] })
        key(Key.DirectionLeft) // C1 (choice)
        key(Key.Spacebar)
        assertTrue(h.view.choiceOpen)
        onNodeWithText("manual").assertExists()
        key(Key.DirectionDown)
        key(Key.Enter)
        assertFalse(h.view.choiceOpen)
        assertEquals("manual", h.cell(0, 2))
        key(Key.Enter)
        assertTrue(h.view.choiceOpen, "Enter opens the list too")
        key(Key.Escape)
        assertFalse(h.view.choiceOpen)
        assertEquals(0, h.escapesSeen)
    }

    @Test fun undoRedo() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        focusGrid()
        typeKeys("q"); key(Key.Enter)
        assertEquals("q", h.cell(0, 0))
        key(Key.Z, primaryKey)
        assertEquals("core0.vdd", h.cell(0, 0))
        key(Key.Z, primaryKey, Key.ShiftLeft)
        assertEquals("q", h.cell(0, 0))
        key(Key.Z, primaryKey)
        key(Key.Y, primaryKey)
        assertEquals("q", h.cell(0, 0))
    }

    @Test fun selectAllCopyCutAndPasteSpread() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        focusGrid()
        key(Key.A, primaryKey)
        assertEquals(TableRange(0, 0, 3, 3), h.view.selection)
        key(Key.MoveHome, primaryKey)
        key(Key.DirectionRight, Key.ShiftLeft); key(Key.DirectionDown, Key.ShiftLeft)
        key(Key.C, primaryKey)
        assertEquals("core0.vdd\t0.850\ncore1.vdd\t0.850", h.clipboard.text)
        // One value pasted into a range fills it.
        h.clipboard.text = "x"
        key(Key.V, primaryKey)
        assertEquals(listOf("x", "x"), h.table.rows[0].take(2))
        assertEquals(listOf("x", "x"), h.table.rows[1].take(2))
        // A block pastes from the selection's corner; rows past the end are added.
        key(Key.DirectionDown, primaryKey); key(Key.DirectionUp) // A4
        h.clipboard.text = "p\t1\nq\t2\nr\t3"
        key(Key.V, primaryKey)
        assertEquals(6, h.table.rowCount)
        assertEquals(listOf("p", "1"), h.table.rows[3].take(2))
        assertEquals(listOf("r", "3", "", ""), h.table.rows[5])
        assertEquals(TableRange(3, 0, 5, 1), h.view.selection)
        key(Key.X, primaryKey)
        assertEquals("p\t1\nq\t2\nr\t3", h.clipboard.text)
        assertEquals(listOf("", ""), h.table.rows[5].take(2))
    }

    @Test fun pastePastMaxRowsIsCutAndAnnounced() = runComposeUiTest {
        val h = TableHost()
        showTable(h, maxRows = 5)
        focusGrid()
        key(Key.MoveEnd, primaryKey); key(Key.MoveHome) // A4
        h.clipboard.text = "a\nb\nc"
        key(Key.V, primaryKey)
        assertEquals(5, h.table.rowCount)
        assertTrue(h.view.message!!.contains("past the maximum of 5 rows"))
        assertTrue(grid().stateText().contains("past the maximum"))
    }

    @Test fun typingInTheNewRowLineAppends() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        focusGrid()
        key(Key.DirectionDown, primaryKey)
        assertEquals(4, h.view.row)
        typeKeys("n"); typeInto("ew")
        key(Key.Enter)
        assertEquals(5, h.table.rowCount)
        assertEquals(listOf("new", "", "", ""), h.table.rows[4])
        assertEquals(5, h.view.row, "back on the new-row line")
    }

    @Test fun maxRowsHidesTheNewRowLineAndRefusesAdds() = runComposeUiTest {
        val h = TableHost()
        showTable(h, maxRows = 4, toolbar = true)
        focusGrid()
        key(Key.DirectionDown, primaryKey)
        assertEquals(3, h.view.row, "no new-row line at the maximum")
    }

    @Test fun altArrowsMoveRows() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        focusGrid()
        key(Key.DirectionDown, Key.AltLeft)
        assertEquals(listOf("core1.vdd", "core0.vdd"), h.table.rows.take(2).map { it[0] })
        assertEquals(1, h.view.row)
        key(Key.DirectionDown, Key.ShiftLeft) // rows 1..2 (core0, io)
        key(Key.DirectionUp, Key.AltLeft)
        assertEquals(listOf("core0.vdd", "io.vddq", "core1.vdd", "aux.v3v3"), h.table.rows.map { it[0] })
        assertEquals(TableRange(0, 0, 1, 0), h.view.selection)
        key(Key.Z, primaryKey)
        key(Key.Z, primaryKey)
        assertEquals(TableFixtures.channels, h.table)
    }

    @Test fun locksRefuseWithAnAnnouncement() = runComposeUiTest {
        val h = TableHost()
        showTable(h, rowsEditable = false, columnsEditable = false)
        focusGrid()
        key(Key.DirectionDown, Key.AltLeft)
        assertEquals(TableFixtures.channels, h.table)
        assertEquals(TableWords.ROWS_LOCKED, h.view.message)
        key(Key.DirectionDown, primaryKey)
        assertEquals(3, h.view.row, "no new-row line when rows are locked")
        h.clipboard.text = "a\nb\nc"
        key(Key.V, primaryKey)
        assertEquals(4, h.table.rowCount)
        assertEquals("a", h.cell(3, 0))
        assertTrue(h.view.message!!.contains("did not fit"))
    }

    @Test fun escWithNothingToCancelGoesToTheParent() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        focusGrid()
        key(Key.DirectionDown, Key.ShiftLeft)
        key(Key.Escape)
        assertEquals(0, h.escapesSeen)
        assertEquals(TableRange(0, 0, 0, 0), h.view.selection)
        key(Key.Escape)
        assertEquals(1, h.escapesSeen)
    }

    @Test fun readOnlyRefusesEditsButCopies() = runComposeUiTest {
        val h = TableHost()
        showTable(h, readOnly = true)
        focusGrid()
        typeKeys("x")
        key(Key.Delete)
        key(Key.DirectionDown, Key.AltLeft)
        assertEquals(TableFixtures.channels, h.table)
        assertEquals(TableWords.READ_ONLY, h.view.message)
        key(Key.C, primaryKey)
        assertEquals("core0.vdd", h.clipboard.text)
    }

    @Test fun invalidCellsAreMarkedAndNamed() = runComposeUiTest {
        val h = TableHost()
        showTable(h, statusBar = true)
        val b4 = cellNode("B4").fetchSemanticsNode().config
        assertEquals("not a number", b4.getOrNull(SemanticsProperties.Error))
        onNodeWithText("B4: not a number").assertExists()
        focusGrid()
        key(Key.DirectionDown); key(Key.DirectionRight)
        typeKeys("a"); typeInto("bc"); key(Key.Enter)
        assertEquals("abc", h.cell(1, 1), "invalid text is kept")
        onNodeWithText("B2: not a number").assertExists()
    }

    @Test fun zeroBasedRowNumbers() = runComposeUiTest {
        val h = TableHost()
        showTable(h, statusBar = true, firstRowNumber = 0)
        onNodeWithText("B3: not a number").assertExists()
        onNodeWithText("A0").assertExists()
        cellNode("A0").assertExists()
    }

    @Test fun aRefusedEditIsAnnounced() = runComposeUiTest {
        val h = TableHost(filter = { _, e -> if (e.isStructural) null else e })
        showTable(h)
        focusGrid()
        key(Key.DirectionDown, Key.AltLeft)
        assertEquals(TableFixtures.channels, h.table)
        assertEquals(TableWords.REFUSED, h.view.message)
    }

    @Test fun typingIntoTheCellEditorWithTextInput() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        focusGrid()
        key(Key.F2)
        onNode(isFocused() and hasSetTextAction()).performTextInput("!")
        key(Key.Enter)
        assertTrue(h.cell(0, 0).contains("!"))
    }

    @Test fun aCopiedColumnIsPastedWithItsMarkAndItsEmptyEnd() = runComposeUiTest {
        val h = TableHost(Table(TableFixtures.channelColumns, listOf(listOf("\uFEFFa", "1", "x", "true"), listOf("b", "2", "y", "true"), listOf("", "3", "z", "true"))))
        showTable(h)
        focusGrid()
        key(Key.DirectionDown, Key.ShiftLeft); key(Key.DirectionDown, Key.ShiftLeft)
        key(Key.C, primaryKey)
        key(Key.DirectionRight)
        key(Key.V, primaryKey)
        assertEquals(listOf("\uFEFFa", "b", ""), h.table.rows.map { it[1] })
        assertEquals(TableRange(0, 1, 2, 1), h.view.selection)
    }

    /** As in a window, where AWT reports Shift by itself too, with U+FFFF for its character. */
    @Test fun shiftHeldForARangeOpensNoCell() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        focusGrid()
        assertFalse(awtKey(Key.ShiftLeft, shift = true))
        awtKey(Key.DirectionDown, shift = true)
        assertFalse(h.view.editing)
        assertEquals(TableRange(0, 0, 1, 0), h.view.selection)
    }
}
