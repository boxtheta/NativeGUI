package org.boxtheta.ui.editors

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextRange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Every pointer action of editors/README.md, "Table editor", "Pointer", and the semantics. */
@OptIn(ExperimentalTestApi::class)
class TablePointerTest {
    /** The centre of cell [name] in grid coordinates. */
    private fun ComposeUiTest.centre(name: String): Offset {
        val g = grid().fetchSemanticsNode().boundsInRoot
        val c = cellNode(name).fetchSemanticsNode().boundsInRoot
        return c.center - g.topLeft
    }

    private fun ComposeUiTest.bounds(name: String) = cellNode(name).fetchSemanticsNode().boundsInRoot.let { it.translate(-grid().fetchSemanticsNode().boundsInRoot.topLeft) }

    @Test fun clickSelectsAndFocuses() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        grid().performMouseInput { click(centre("B3")) }
        waitForIdle()
        assertEquals(2 to 1, h.view.row to h.view.column)
        grid().assertIsFocused()
    }

    @Test fun dragAndShiftClickSelectRanges() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        val a1 = centre("A1"); val b2 = centre("B2"); val c3 = centre("C3")
        grid().performMouseInput { moveTo(a1); press(); moveTo(b2); moveTo(c3); release() }
        waitForIdle()
        assertEquals(TableRange(0, 0, 2, 2), h.view.selection)
        grid().performMouseInput { click(centre("B2")) }
        grid().performKeyInput { keyDown(Key.ShiftLeft) }
        grid().performMouseInput { click(centre("D4")) }
        grid().performKeyInput { keyUp(Key.ShiftLeft) }
        waitForIdle()
        assertEquals(TableRange(1, 1, 3, 3), h.view.selection)
    }

    @Test fun doubleClickEdits() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        grid().performMouseInput { doubleClick(centre("A2")) }
        waitForIdle()
        assertEquals("core1.vdd", h.view.draft?.text)
    }

    @Test fun rowNumbersAndHeadersSelectRowsAndColumns() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        val a2 = bounds("A2")
        grid().performMouseInput { click(Offset(4f, a2.center.y)) }
        waitForIdle()
        assertEquals(TableRange(1, 0, 1, 3), h.view.selection)
        val b1 = bounds("B1")
        grid().performMouseInput { click(Offset(b1.center.x, 6f)) }
        waitForIdle()
        assertEquals(TableRange(0, 1, 3, 1), h.view.selection)
        grid().performKeyInput { keyDown(Key.ShiftLeft) }
        grid().performMouseInput { click(Offset(bounds("C1").center.x, 6f)) }
        grid().performKeyInput { keyUp(Key.ShiftLeft) }
        waitForIdle()
        assertEquals(TableRange(0, 1, 3, 2), h.view.selection)
    }

    @Test fun doubleClickOnAHeaderRenames() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        grid().performMouseInput { doubleClick(Offset(bounds("A1").center.x, 6f)) }
        waitForIdle()
        assertEquals(0, h.view.renaming)
        typeInto("Rail ")
        key(Key.Enter)
        assertTrue(h.table.columns[0].name.startsWith("Rail"), h.table.columns[0].name)
    }

    @Test fun dragAHeaderBorderResizes() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        val a = bounds("A1")
        val border = Offset(a.right, 6f)
        grid().performMouseInput { moveTo(border); press(); moveTo(border + Offset(40f, 0f)); release() }
        waitForIdle()
        val w = assertNotNull(h.view.widths["name"])
        assertEquals(200f, w.value, 2f)
        assertEquals(TableFixtures.channels, h.table, "resizing is not an edit")
    }

    @Test fun clickingACheckboxToggles() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        val d1 = bounds("D1")
        assertEquals(ToggleableState.On, cellNode("D1").fetchSemanticsNode().config.getOrNull(SemanticsProperties.ToggleableState))
        grid().performMouseInput { click(Offset(d1.left + 8f + 8f, d1.center.y)) }
        waitForIdle()
        assertEquals("false", h.cell(0, 3))
        mainClock.advanceTimeBy(1000) // not a double-click (which would toggle too)
        grid().performMouseInput { click(Offset(d1.right - 10f, d1.center.y)) }
        waitForIdle()
        assertEquals("false", h.cell(0, 3), "a click beside the box only selects")
    }

    @Test fun clickingTheActiveChoiceCellOpensItsList() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        grid().performMouseInput { click(centre("C1")) }
        waitForIdle()
        mainClock.advanceTimeBy(1000)
        grid().performMouseInput { click(centre("C1")) }
        waitForIdle()
        assertTrue(h.view.choiceOpen)
        onNodeWithText("off").performClick()
        waitForIdle()
        assertEquals("off", h.cell(0, 2))
    }

    @Test fun contextMenuInsertsAndDeletes() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        grid().performMouseInput { click(centre("A2"), MouseButton.Secondary) }
        waitForIdle()
        onNodeWithText("Insert row above").performClick()
        waitForIdle()
        assertEquals(5, h.table.rowCount)
        assertEquals(listOf("", "", "", ""), h.table.rows[1])
        grid().performMouseInput { click(centre("B1"), MouseButton.Secondary) }
        waitForIdle()
        onNodeWithText("Type: text").performClick()
        waitForIdle()
        assertEquals(TableColumnType.Text, h.table.columns[1].type)
        grid().performMouseInput { click(centre("A1"), MouseButton.Secondary) }
        waitForIdle()
        onNodeWithText("Delete columns").performClick()
        waitForIdle()
        assertEquals(3, h.table.columnCount)
    }

    @Test fun lockedColumnsLeaveTheirMenuEntriesOut() = runComposeUiTest {
        val h = TableHost()
        showTable(h, columnsEditable = false)
        grid().performMouseInput { click(centre("A2"), MouseButton.Secondary) }
        waitForIdle()
        onNodeWithText("Insert row above").assertExists()
        onNodeWithText("Move rows down").assertExists()
        onNodeWithText("Insert column left").assertDoesNotExist()
        onNodeWithText("Rename column…").assertDoesNotExist()
        onNodeWithText("Delete columns").assertDoesNotExist()
    }

    @Test fun gridSemantics() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        val info = grid().fetchSemanticsNode().config.getOrNull(SemanticsProperties.CollectionInfo)!!
        assertEquals(5, info.rowCount, "the header row and four rows")
        assertEquals(4, info.columnCount)
        val b3 = cellNode("B3").fetchSemanticsNode().config
        assertEquals("B3, Voltage: 1.200", b3.getOrNull(SemanticsProperties.ContentDescription)?.single())
        assertEquals(3, b3.getOrNull(SemanticsProperties.CollectionItemInfo)!!.rowIndex)
        assertEquals(1, b3.getOrNull(SemanticsProperties.CollectionItemInfo)!!.columnIndex)
        onNode(hasContentDescription("Voltage, number")).assertExists()
        assertTrue(grid().stateText().startsWith("4 rows, 4 columns; A1, Channel: core0.vdd"))
    }

    @Test fun wheelScrolls() = runComposeUiTest {
        val h = TableHost(Table(TableFixtures.channelColumns, List(200) { listOf("r$it", "1", "auto", "true") }))
        showTable(h, maxVisibleRows = 8)
        grid().performMouseInput { moveTo(centre("B3")); scroll(5f) }
        waitForIdle()
        assertTrue(h.view.scrollY > 0f, "scrollY ${h.view.scrollY}")
        cellNode("A1").assertDoesNotExist()
    }

    /** Opens [name] with F2 and gives the bounds of the cell in grid coordinates. */
    private fun ComposeUiTest.opened(h: TableHost, name: String): Rect {
        grid().performMouseInput { click(centre(name)) }
        waitForIdle()
        mainClock.advanceTimeBy(1000) // the next press is no double-click
        val b = bounds(name)
        key(Key.F2)
        assertTrue(h.view.editing)
        return b
    }

    @Test fun aPressInsideTheOpenCellPlacesTheCursor() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        val a2 = opened(h, "A2")
        assertEquals(TextRange(9), h.view.draft?.selection)
        for (at in listOf(Offset(a2.left + 9f, a2.center.y), Offset(a2.left + 2f, a2.center.y), Offset(a2.left + 9f, a2.top + 2f))) {
            grid().performMouseInput { click(Offset(a2.right - 3f, a2.center.y)) }
            waitForIdle()
            assertEquals(TextRange(9), h.view.draft?.selection, "a press behind the text goes to its end")
            mainClock.advanceTimeBy(1000)
            grid().performMouseInput { click(at) }
            waitForIdle()
            assertEquals("core1.vdd", h.view.draft?.text, "open after a press at $at")
            assertEquals(TextRange(0), h.view.draft?.selection, "the cursor at the start after a press at $at")
            mainClock.advanceTimeBy(1000)
        }
        assertFalse(h.state.canUndo, "nothing was committed")
        typeInto("x")
        key(Key.Enter)
        assertEquals("xcore1.vdd", h.cell(1, 0))
    }

    /** A number stands at the right of its cell, open or not: the press finds the digits where they are drawn. */
    @Test fun aPressInAnOpenNumberFindsItsDigitsAtTheRight() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        val b2 = opened(h, "B2")
        for ((x, cursor) in listOf(b2.right - 8f - 6f to 4, b2.right - 8f - 2f to 5, b2.left + 12f to 0)) {
            grid().performMouseInput { click(Offset(x, b2.center.y)) }
            waitForIdle()
            assertEquals(TextRange(cursor), h.view.draft?.selection, "a press ${b2.right - x} px from the right")
            mainClock.advanceTimeBy(1000)
        }
    }

    @Test fun aPressInATextLongerThanItsCellFindsWhatIsShownThere() = runComposeUiTest {
        val text = (0 until 30).joinToString("") { "%02d".format(it) }
        val h = TableHost(Table(TableFixtures.channelColumns, listOf(listOf(text, "1", "auto", "true"))))
        showTable(h)
        val a1 = opened(h, "A1") // the cursor at the end: the text's end is shown
        grid().performMouseInput { click(Offset(a1.left + 9f, a1.center.y)) }
        waitForIdle()
        val cursor = h.view.draft!!.selection.start
        assertTrue(cursor in 30..50, "the first sign shown is number $cursor of ${text.length}")
        assertEquals(text, h.view.draft?.text)
    }

    @Test fun aDragInsideTheOpenCellSelectsText() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        val a2 = opened(h, "A2")
        grid().performMouseInput { moveTo(Offset(a2.left + 9f, a2.center.y)); press(); moveTo(a2.center); moveTo(Offset(a2.right - 3f, a2.center.y)); release() }
        waitForIdle()
        assertEquals(TextRange(0, 9), h.view.draft?.selection)
        assertEquals(TableRange(1, 0, 1, 0), h.view.selection, "the cells' selection is as it was")
        // On out of the cell: still the text's selection, and no other cell's.
        grid().performMouseInput { moveTo(Offset(a2.right - 3f, a2.center.y)); press(); moveTo(a2.center); moveTo(Offset(a2.left + 9f, a2.bottom + 40f)); release() }
        waitForIdle()
        assertTrue(h.view.editing)
        assertEquals(TableRange(1, 0, 1, 0), h.view.selection)
        assertFalse(h.state.canUndo)
    }

    @Test fun aDoubleClickInsideTheOpenCellSelectsAWord() = runComposeUiTest {
        val h = TableHost(Table(TableFixtures.channelColumns, listOf(listOf("one two", "1", "auto", "true"))))
        showTable(h)
        val a1 = opened(h, "A1")
        grid().performMouseInput { doubleClick(Offset(a1.left + 14f, a1.center.y)) }
        waitForIdle()
        assertEquals(TextRange(0, 3), h.view.draft?.selection)
        assertEquals("one two", h.view.draft?.text)
    }

    @Test fun aPressOutsideTheOpenCellCommits() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        for ((name, goesTo) in listOf("A3" to (2 to 0), "B2" to (1 to 1))) {
            opened(h, "A2")
            typeInto("!")
            grid().performMouseInput { click(centre(name)) }
            waitForIdle()
            assertFalse(h.view.editing)
            assertEquals(goesTo, h.view.row to h.view.column)
            mainClock.advanceTimeBy(1000)
        }
        assertEquals("core1.vdd!!", h.cell(1, 0))
        // The row's number and the column's header are outside too.
        val a2 = opened(h, "A2")
        typeInto("?")
        grid().performMouseInput { click(Offset(4f, a2.center.y)) }
        waitForIdle()
        assertEquals("core1.vdd!!?", h.cell(1, 0))
        assertEquals(TableRange(1, 0, 1, 3), h.view.selection)
    }

    @Test fun afterAPressTheArrowsMoveTheCursorInACellBegunByTyping() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        val a2 = bounds("A2")
        grid().performMouseInput { click(a2.center) }
        waitForIdle()
        mainClock.advanceTimeBy(1000)
        typeKeys("a")
        typeInto("bc")
        assertEquals("abc", h.view.draft?.text)
        grid().performMouseInput { click(Offset(a2.right - 3f, a2.center.y)) }
        waitForIdle()
        key(Key.DirectionLeft)
        assertTrue(h.view.editing, "← moves the cursor and does not leave the cell")
        assertEquals(TextRange(2), h.view.draft?.selection)
    }

    @Test fun aSecondaryClickInsideTheOpenCellOpensTheTextsMenu() = runComposeUiTest {
        val h = TableHost()
        h.clipboard.text = "x"
        showTable(h)
        val a2 = opened(h, "A2")
        grid().performMouseInput { click(a2.center, MouseButton.Secondary) }
        waitForIdle()
        assertTrue(h.view.editing)
        onNodeWithText("Insert row above").assertDoesNotExist()
        // Compose's menu for a text: Cut, Copy, Paste and, last, Select all, in the words of the computer's language.
        onAllNodes(hasClickAction() and hasAnyAncestor(isPopup())).onLast().performClick()
        waitForIdle()
        assertTrue(h.view.editing, "the menu does not close the cell")
        assertEquals(TextRange(0, 9), h.view.draft?.selection)
        assertFalse(h.state.canUndo)
        // Beside the open cell it is the table's menu, and the cell is committed.
        typeInto("new")
        mainClock.advanceTimeBy(1000)
        grid().performMouseInput { click(centre("A3"), MouseButton.Secondary) }
        waitForIdle()
        onNodeWithText("Insert row above").assertExists()
        assertEquals("new", h.cell(1, 0))
    }

    @Test fun thePlaceOfTheOpenCellIsKnownInAScrolledTable() = runComposeUiTest {
        val h = TableHost(Table(TableFixtures.channelColumns, List(200) { listOf("row number $it", "1", "auto", "true") }))
        showTable(h, maxVisibleRows = 8, width = 400)
        runOnUiThread { h.state.focusCell(120, 0) }
        waitForIdle()
        assertTrue(h.view.scrollY > 0f)
        val b = opened(h, "A121")
        grid().performMouseInput { click(Offset(b.left + 9f, b.center.y)) }
        waitForIdle()
        assertTrue(h.view.editing)
        assertEquals(TextRange(0), h.view.draft?.selection)
        mainClock.advanceTimeBy(1000)
        // The cell above it, where the open one would be without the scrolling's fraction, is another cell.
        grid().performMouseInput { click(b.center - Offset(0f, b.height)) }
        waitForIdle()
        assertFalse(h.view.editing)
        assertEquals(119, h.view.row)
    }

    // ---- the field that renames a column ----

    /** Double-clicks the header of the column of [cell] and gives the bounds of that header cell in grid coordinates. */
    private fun ComposeUiTest.renamed(h: TableHost, cell: String): Rect {
        val b = bounds(cell)
        val header = Rect(b.left, 0f, b.right, TableEditorSpec.HeaderHeight.value)
        grid().performMouseInput { doubleClick(header.center) }
        waitForIdle()
        assertNotNull(h.view.renaming)
        mainClock.advanceTimeBy(1000)
        return header
    }

    @Test fun aPressInsideTheNameFieldPlacesTheCursor() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        val a = renamed(h, "A1")
        assertEquals(TextRange(0, 7), h.view.renameDraft.selection, "all of the name is selected at first")
        for (at in listOf(Offset(a.left + 9f, a.center.y), Offset(a.left + 2f, a.center.y), Offset(a.left + 9f, a.top + 2f))) {
            grid().performMouseInput { click(Offset(a.right - 6f, a.center.y)) }
            waitForIdle()
            assertEquals(0, h.view.renaming, "open after a press behind the name")
            assertEquals(TextRange(7), h.view.renameDraft.selection, "a press behind the name goes to its end")
            mainClock.advanceTimeBy(1000)
            grid().performMouseInput { click(at) }
            waitForIdle()
            assertEquals(0, h.view.renaming, "open after a press at $at")
            assertEquals(TextRange(0), h.view.renameDraft.selection, "the cursor at the start after a press at $at")
            mainClock.advanceTimeBy(1000)
        }
        assertFalse(h.state.canUndo, "nothing was committed")
        typeInto("x")
        key(Key.Enter)
        assertEquals("xChannel", h.table.columns[0].name)
    }

    @Test fun aDragAndADoubleClickInsideTheNameFieldSelectText() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        val a = renamed(h, "A1")
        val before = h.view.selection
        grid().performMouseInput { moveTo(Offset(a.left + 9f, a.center.y)); press(); moveTo(a.center); moveTo(Offset(a.right - 6f, a.center.y)); release() }
        waitForIdle()
        assertEquals(TextRange(0, 7), h.view.renameDraft.selection)
        // On out of the field: still the text's selection, and no column's.
        grid().performMouseInput { moveTo(Offset(a.right - 6f, a.center.y)); press(); moveTo(a.center); moveTo(Offset(a.right + 60f, a.bottom + 40f)); release() }
        waitForIdle()
        assertEquals(0, h.view.renaming)
        assertEquals(before, h.view.selection)
        key(Key.DirectionRight)
        typeInto(" two")
        mainClock.advanceTimeBy(1000)
        grid().performMouseInput { doubleClick(Offset(a.left + 14f, a.center.y)) }
        waitForIdle()
        assertEquals("Channel two", h.view.renameDraft.text)
        assertEquals(TextRange(0, 7), h.view.renameDraft.selection, "the word")
        assertFalse(h.state.canUndo)
    }

    @Test fun aPressOutsideTheNameFieldTakesTheName() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        renamed(h, "A1")
        typeInto("Rail")
        grid().performMouseInput { click(centre("B2")) }
        waitForIdle()
        assertEquals("Rail", h.table.columns[0].name)
        assertNull(h.view.renaming)
        assertEquals(1 to 1, h.view.row to h.view.column)
        mainClock.advanceTimeBy(1000)
        // Another header, and the border to the next column just beside the field, which resizes as ever.
        val a = renamed(h, "A1")
        typeInto("Net")
        grid().performMouseInput { click(Offset(bounds("C1").center.x, a.center.y)) }
        waitForIdle()
        assertEquals("Net", h.table.columns[0].name)
        assertEquals(TableRange(0, 2, 3, 2), h.view.selection)
        mainClock.advanceTimeBy(1000)
        renamed(h, "A1")
        typeInto("Line")
        val border = Offset(a.right + 1f, a.center.y)
        grid().performMouseInput { moveTo(border); press(); moveTo(border + Offset(40f, 0f)); release() }
        waitForIdle()
        assertEquals("Line", h.table.columns[0].name)
        assertEquals(200f, assertNotNull(h.view.widths["name"]).value, 2f)
    }

    @Test fun aSecondaryClickInsideTheNameFieldOpensTheTextsMenu() = runComposeUiTest {
        val h = TableHost()
        h.clipboard.text = "x"
        showTable(h)
        val a = renamed(h, "A1")
        grid().performMouseInput { click(Offset(a.right - 6f, a.center.y)) }
        waitForIdle()
        mainClock.advanceTimeBy(1000)
        grid().performMouseInput { click(a.center, MouseButton.Secondary) }
        waitForIdle()
        assertEquals(0, h.view.renaming)
        onNodeWithText("Insert row above").assertDoesNotExist()
        onAllNodes(hasClickAction() and hasAnyAncestor(isPopup())).onLast().performClick()
        waitForIdle()
        assertEquals(0, h.view.renaming, "the menu does not close the field")
        assertEquals(TextRange(0, 7), h.view.renameDraft.selection)
    }

    @Test fun thePlaceOfTheNameFieldIsKnownInAScrolledTable() = runComposeUiTest {
        val h = TableHost()
        showTable(h, width = 300)
        runOnUiThread { h.state.focusCell(0, 2) }
        waitForIdle()
        assertTrue(h.view.scrollX > 0f)
        val c = renamed(h, "C1")
        grid().performMouseInput { click(Offset(c.left + 9f, c.center.y)) }
        waitForIdle()
        assertEquals(2, h.view.renaming)
        assertEquals(TextRange(0), h.view.renameDraft.selection)
        mainClock.advanceTimeBy(1000)
        grid().performMouseInput { click(Offset(c.right + 30f, c.center.y)) }
        waitForIdle()
        assertNull(h.view.renaming, "beside it is another column")
        assertEquals(TableRange(0, 3, 3, 3), h.view.selection)
    }

    // ---- while the table changes ----

    /** As by hand: the table is drawn anew between the movements, with the width it has by then. */
    @Test fun aHeaderBorderFollowsADragOfManySteps() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        val a = bounds("A1")
        val border = Offset(a.right, 6f)
        grid().performMouseInput { moveTo(border); press() }
        waitForIdle()
        for (i in 1..8) {
            grid().performMouseInput { moveTo(border + Offset(5f * i, 0f)) }
            waitForIdle()
            assertEquals(160f + 5 * i, assertNotNull(h.view.widths["name"]).value, 1f)
        }
        grid().performMouseInput { moveTo(border - Offset(30f, 0f)) }
        waitForIdle()
        assertEquals(130f, assertNotNull(h.view.widths["name"]).value, 1f)
        grid().performMouseInput { release(); moveTo(border + Offset(60f, 0f)) }
        waitForIdle()
        assertEquals(130f, assertNotNull(h.view.widths["name"]).value, 1f, "released")
    }

    @Test fun aResizeWhoseColumnGoesMeanwhileDoesNothingMore() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        val d = bounds("D1")
        val border = Offset(d.right, 6f)
        grid().performMouseInput { moveTo(border); press(); moveTo(border - Offset(20f, 0f)) }
        waitForIdle()
        runOnUiThread { h.state.apply(TableEdit.RemoveColumns(3, 1)) }
        waitForIdle()
        grid().performMouseInput { moveTo(border - Offset(40f, 0f)); release() }
        waitForIdle()
        assertEquals(3, h.table.columnCount)
        assertEquals(emptySet(), h.view.widths.keys - "on", "no other column was resized")
    }

    @Test fun rowsAddedSinceTheTableWasFirstShownTakeEveryPress() = runComposeUiTest {
        val h = TableHost()
        showTable(h)
        grid().performMouseInput { click(centre("A1")) }
        waitForIdle()
        for (i in 0 until 3) runOnUiThread { h.state.apply(TableEdit.InsertRows(4 + i, listOf(listOf("new$i", "1", "auto", "true")))) }
        waitForIdle()
        mainClock.advanceTimeBy(1000)
        // The box of a new row.
        val d6 = bounds("D6")
        grid().performMouseInput { click(Offset(d6.left + 16f, d6.center.y)) }
        waitForIdle()
        assertEquals("false", h.cell(5, 3))
        // Its number selects the row, and a drag selects cells.
        grid().performMouseInput { click(Offset(4f, d6.center.y)) }
        waitForIdle()
        assertEquals(TableRange(5, 0, 5, 3), h.view.selection)
        val a5 = centre("A5"); val b7 = centre("B7")
        grid().performMouseInput { moveTo(a5); press(); moveTo(b7); release() }
        waitForIdle()
        assertEquals(TableRange(4, 0, 6, 1), h.view.selection)
    }

    // ---- the scrollbars ----

    private val many = List(200) { listOf("r$it", "1", "auto", "true") }

    /** The middle of the vertical bar at [y] below the header, and of the horizontal one at [x] beside the gutter. */
    private fun ComposeUiTest.barV(y: Float) = Offset(grid().fetchSemanticsNode().size.width - TableEditorSpec.ScrollbarThickness.value / 2, TableEditorSpec.HeaderHeight.value + y)
    private fun ComposeUiTest.barH(x: Float) = Offset(bounds("A1").left + x, grid().fetchSemanticsNode().size.height - TableEditorSpec.ScrollbarThickness.value / 2)

    @Test fun draggingTheScrollbarOnlyScrolls() = runComposeUiTest {
        val h = TableHost(Table(TableFixtures.channelColumns, many))
        showTable(h, maxVisibleRows = 8)
        runOnUiThread { h.state.view.row = 2; h.state.view.column = 1; h.state.view.extentRow = 3; h.state.view.extentColumn = 2 }
        waitForIdle()
        val was = TableRange(2, 1, 3, 2)
        val thumb = barV(6f)
        grid().performMouseInput { moveTo(thumb); press() }
        waitForIdle()
        assertEquals(was, h.view.selection, "pressed")
        grid().performMouseInput { for (i in 1..10) moveTo(Offset(thumb.x - 40 * i, thumb.y + 5 * i)) }
        waitForIdle()
        assertTrue(h.view.scrollY > 500f, "scrolled to ${h.view.scrollY}")
        assertEquals(was, h.view.selection, "dragged, with the pointer over the cells by now")
        // Over the header's borders and with a second button the pointer is still the bar's.
        val border = Offset(TableEditorSpec.HeaderHeight.value + 160f, 6f)
        grid().performMouseInput { moveTo(border); press(MouseButton.Secondary); release(MouseButton.Secondary); release() }
        waitForIdle()
        assertEquals(was, h.view.selection)
        assertNull(h.view.menuAt)
        assertTrue(h.view.widths.isEmpty())
        // Released, the cells have the pointer again, for a click and for a drag.
        val first = (h.view.scrollY / TableEditorSpec.RowHeight.value).toInt()
        val from = Offset(bounds("A${first + 3}").center.x, bounds("A${first + 3}").center.y)
        val to = bounds("B${first + 5}").center
        grid().performMouseInput { moveTo(from); press(); moveTo(to); release() }
        waitForIdle()
        assertEquals(TableRange(first + 2, 0, first + 4, 1), h.view.selection)
    }

    @Test fun theScrollbarLeavesAnOpenCellOpen() = runComposeUiTest {
        val h = TableHost(Table(TableFixtures.channelColumns, many))
        showTable(h, maxVisibleRows = 8)
        opened(h, "A2")
        typeInto("!")
        val thumb = barV(6f)
        grid().performMouseInput { moveTo(thumb); press(); for (i in 1..10) moveTo(thumb + Offset(0f, 10f * i)); release() }
        waitForIdle()
        assertTrue(h.view.scrollY > 500f, "scrolled to ${h.view.scrollY}")
        assertEquals("r1!", h.view.draft?.text)
        assertFalse(h.state.canUndo, "nothing was committed")
        typeInto("?")
        key(Key.Enter)
        assertEquals("r1!?", h.cell(1, 0))
        assertEquals(2, h.view.row)
    }

    @Test fun aPressBesideTheThumbOnlyPages() = runComposeUiTest {
        val h = TableHost(Table(TableFixtures.channelColumns, many))
        showTable(h, maxVisibleRows = 8)
        grid().performMouseInput { click(centre("B3")) }
        waitForIdle()
        val below = barV(TableEditorSpec.RowHeight.value * 8 - 12f)
        mainClock.autoAdvance = false
        grid().performMouseInput { moveTo(below); press() }
        mainClock.advanceTimeBy(100) // shorter than it takes to repeat
        grid().performMouseInput { release() }
        mainClock.autoAdvance = true
        waitForIdle()
        assertTrue(h.view.scrollY > 100f, "paged to ${h.view.scrollY}")
        assertEquals(TableRange(2, 1, 2, 1), h.view.selection)
    }

    @Test fun afterTheScrollbarIsReleasedTheMouseMovesFreely() = runComposeUiTest {
        val h = TableHost(Table(TableFixtures.channelColumns, many))
        showTable(h, maxVisibleRows = 8)
        val thumb = barV(6f)
        grid().performMouseInput { moveTo(thumb); press(); moveTo(thumb + Offset(0f, 20f)); release(); moveTo(Offset(200f, 60f)) }
        waitForIdle()
        val scrolled = h.view.scrollY
        grid().performMouseInput { moveTo(Offset(300f, 120f)) }
        waitForIdle()
        assertEquals(scrolled, h.view.scrollY)
        assertEquals(TableRange(0, 0, 0, 0), h.view.selection)
    }

    /** The table itself is not made for these layouts yet, but its bar stands at the left there. */
    @Test fun rightToLeftTheScrollbarIsOnTheLeft() = runComposeUiTest {
        val h = TableHost(Table(TableFixtures.channelColumns, many))
        showTable(h, maxVisibleRows = 8, rtl = true)
        val thumb = Offset(TableEditorSpec.ScrollbarThickness.value / 2, barV(6f).y)
        grid().performMouseInput { moveTo(thumb); press(); for (i in 1..10) moveTo(thumb + Offset(20f * i, 5f * i)); release() }
        waitForIdle()
        assertTrue(h.view.scrollY > 500f, "scrolled to ${h.view.scrollY}")
        assertEquals(TableRange(0, 0, 0, 0), h.view.selection)
    }

    @Test fun aSecondaryClickOnTheScrollbarDoesNothing() = runComposeUiTest {
        val h = TableHost(Table(TableFixtures.channelColumns, many))
        showTable(h, maxVisibleRows = 8)
        grid().performMouseInput { click(barV(60f), MouseButton.Secondary) }
        waitForIdle()
        assertNull(h.view.menuAt)
        assertEquals(TableRange(0, 0, 0, 0), h.view.selection)
    }

    @Test fun theHorizontalScrollbarOnlyScrollsToo() = runComposeUiTest {
        val h = TableHost()
        showTable(h, width = 300)
        renamed(h, "A1")
        typeInto("Rail")
        val was = h.view.selection
        val thumb = barH(10f)
        grid().performMouseInput { moveTo(thumb); press(); for (i in 1..10) moveTo(thumb + Offset(4f * i, -4f * i)) }
        waitForIdle()
        assertTrue(h.view.scrollX > 20f, "scrolled to ${h.view.scrollX}")
        assertEquals(0, h.view.renaming, "the name field stays open")
        assertEquals(was, h.view.selection)
        grid().performMouseInput { release() }
        key(Key.Enter)
        assertEquals("Rail", h.table.columns[0].name)
    }

    @Test fun aPressOnTheScrollbarBetweenTwoClicksMakesNoDoubleClick() = runComposeUiTest {
        val h = TableHost(Table(TableFixtures.channelColumns, many))
        showTable(h, maxVisibleRows = 8)
        val a2 = centre("A2")
        val bar = barV(6f)
        grid().performMouseInput { click(a2); advanceEventTime(60); click(bar); advanceEventTime(60); click(a2) }
        waitForIdle()
        assertFalse(h.view.editing)
        assertEquals(1 to 0, h.view.row to h.view.column)
    }

    @Test fun aSelectionDragCrossesTheScrollbar() = runComposeUiTest {
        val h = TableHost(Table(TableFixtures.channelColumns, many))
        showTable(h, maxVisibleRows = 8)
        val b2 = centre("B2"); val d4 = bounds("D4")
        val across = Offset(barV(0f).x, d4.center.y)
        grid().performMouseInput { moveTo(b2); press(); moveTo(d4.center); moveTo(across) }
        waitForIdle()
        assertEquals(TableRange(1, 1, 3, 3), h.view.selection)
        grid().performMouseInput { moveTo(centre("C3")); release() }
        waitForIdle()
        assertEquals(TableRange(1, 1, 2, 2), h.view.selection)
    }
}
