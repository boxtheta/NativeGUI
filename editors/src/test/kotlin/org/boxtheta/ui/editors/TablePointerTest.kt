package org.boxtheta.ui.editors

import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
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
}
