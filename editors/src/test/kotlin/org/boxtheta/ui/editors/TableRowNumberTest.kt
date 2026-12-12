package org.boxtheta.ui.editors

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Row numbering as part of the state and view (alpha.3 defect fix: `TableProblem.describe()` said B4 for the
 * fourth row even when the editor numbered rows from 0 and showed B3).
 */
@OptIn(ExperimentalTestApi::class)
class TableRowNumberTest {
    @Test fun aStateNumberedFromZeroDescribesItsProblemsAsTheEditorShowsThem() = runComposeUiTest {
        var state: TableEditorState? = null
        setBtContent {
            state = rememberTableEditorState(TableFixtures.channels, firstRowNumber = 0)
            TableEditor(state!!, Modifier.width(800.dp))
        }
        waitForIdle()
        val s = state!!
        assertEquals(0, s.firstRowNumber)
        // The fourth row holds "abc" in the number column: B3 when rows are numbered from 0.
        assertEquals("B3: not a number", s.firstProblem!!.describe())
        // The status bar and the cells' accessible names agree.
        onNodeWithText("B3: not a number").assertExists()
        onNode(hasContentDescription("B3, Voltage", substring = true)).assertExists()
        onNode(hasContentDescription("B4, Voltage", substring = true)).assertDoesNotExist()
        // The table itself still numbers from 1; an explicit number still wins.
        assertEquals("B4: not a number", s.table.firstProblem!!.describe())
        assertEquals("B13: not a number", s.firstProblem!!.describe(10))
    }

    @Test fun theComposablesParameterSetsTheViewsNumbering() = runComposeUiTest {
        val state = TableEditorState(TableFixtures.channels)
        setBtContent { TableEditor(state, Modifier.width(800.dp), firstRowNumber = 0) }
        waitForIdle()
        assertEquals(0, state.view.firstRowNumber)
        assertEquals("B3: not a number", state.firstProblem!!.describe())
        state.view.focusCell(3, 1)
        waitForIdle()
        val grid = onNode(hasContentDescription("Table editor")).fetchSemanticsNode()
        val said = grid.config.getOrElse(SemanticsProperties.StateDescription) { "" }
        assertTrue("B3" in said && "B4" !in said, said)
    }

    @Test fun withoutAnyNumberingTheDefaultIsOne() = runComposeUiTest {
        val state = TableEditorState(TableFixtures.channels)
        setBtContent { TableEditor(state, Modifier.width(800.dp)) }
        waitForIdle()
        assertEquals(1, state.firstRowNumber)
        assertEquals("B4: not a number", state.firstProblem!!.describe())
        onNodeWithText("B4: not a number").assertExists()
    }
}
