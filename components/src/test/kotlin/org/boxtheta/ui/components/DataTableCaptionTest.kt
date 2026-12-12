package org.boxtheta.ui.components

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtSpace
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** DataTable's `captionInset` (a library extension): the caption level with the first column's text. */
@OptIn(ExperimentalTestApi::class)
class DataTableCaptionTest {
    private class Row(val id: String, val name: String, val n: Int)

    private val rows = listOf(Row("a", "alpha", 3), Row("b", "bravo", 1))
    private val columns = listOf(
        DataTableColumn<Row>("name", "Name", { it.name }),
        DataTableColumn("n", "N", { it.n }, numeric = true),
    )

    @Test fun theDefaultIsUnchanged() {
        for (dark in listOf(false, true)) {
            for (scale in listOf(1, 2)) {
                val plain = BtRenderer.render(400, dark, scale) { DataTable(columns, rows, { it.id }, caption = "Two values") }
                val off = BtRenderer.render(400, dark, scale) { DataTable(columns, rows, { it.id }, caption = "Two values", captionInset = false) }
                assertContentEquals(plain.png, off.png)
                val on = BtRenderer.render(400, dark, scale) { DataTable(columns, rows, { it.id }, caption = "Two values", captionInset = true) }
                assertFalse(plain.png.contentEquals(on.png))
            }
        }
    }

    @Test fun theInsetCaptionStartsLevelWithTheFirstColumnsText() {
        for (inset in listOf(false, true)) {
            runComposeUiTest {
                setBtContent {
                    DataTable(columns, rows, { it.id }, Modifier.width(400.dp).testTag("t"), caption = "A caption long enough to wrap ".repeat(4), captionInset = inset)
                }
                val table = onNodeWithTag("t").fetchSemanticsNode().boundsInRoot
                // The cell as placed (the table's measuring pass has an unplaced copy of it at the top).
                val cell = onAllNodesWithText("alpha", useUnmergedTree = true).fetchSemanticsNodes().maxBy { it.boundsInRoot.top }.boundsInRoot
                val caption = onNodeWithText("A caption", substring = true, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
                val pad = BtSpace.space3.value // density 1
                assertEquals(table.left + pad, cell.left, "the first column's text")
                if (inset) {
                    assertEquals(cell.left, caption.left, "inset: level with the text")
                    assertEquals(table.right - pad, caption.right, "inset on the right too")
                } else {
                    assertEquals(table.left, caption.left, "default: at the table's edge")
                }
            }
        }
    }
}
