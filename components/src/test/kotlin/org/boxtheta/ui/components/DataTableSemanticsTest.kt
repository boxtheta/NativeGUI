package org.boxtheta.ui.components

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The column-sizing pass (the header and up to [DataTableSpec.WIDTH_SAMPLE_ROWS] rows, composed and measured but
 * never placed) is not part of the semantics tree: a consumer's test matched its hidden copy of a cell's text, which
 * reported as not displayed. The visible header and rows keep their semantics.
 */
@OptIn(ExperimentalTestApi::class)
class DataTableSemanticsTest {
    private class Reg(val name: String, val type: String, val bytes: Int)

    private val columns = listOf(
        DataTableColumn<Reg>("name", "Name", { it.name }, mono = true, sortable = true),
        DataTableColumn("type", "Type", { it.type }, mono = true, render = { v, _ -> StatusPill(text = v.toString()) }),
        DataTableColumn("size", "Size", { it.bytes }, numeric = true),
    )
    private val one = listOf(Reg("v00", "u8", 1))
    private val many = List(300) { Reg("v%03d".format(it), "u${it % 4 * 8 + 8}", it) }
    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    private fun ComposeUiTest.table(rows: List<Reg>, virtualize: Boolean) = setBtContent {
        DataTable(
            columns, rows, { it.name }, Modifier.width(400.dp).height(300.dp).testTag("t"),
            virtualize = virtualize, caption = "Regs",
        )
    }

    /**
     * Every node under the table as a test's merged tree and the accessibility tree see it: the unmerged tree without
     * the descendants of a node that clears them (a row's cells, the sort glyph), which neither exposes.
     */
    private fun ComposeUiTest.allNodes(): List<SemanticsNode> {
        val out = ArrayList<SemanticsNode>()
        fun walk(n: SemanticsNode) {
            out += n
            if (!n.config.isClearingSemantics) n.children.forEach(::walk)
        }
        walk(onNodeWithTag("t", useUnmergedTree = true).fetchSemanticsNode())
        return out
    }

    private fun SemanticsNode.texts(): List<String> =
        config.getOrElseNullable(SemanticsProperties.Text) { null }.orEmpty().map { it.text }

    /** Texts carried by nodes that are not placed (none: the measuring pass carries no semantics). */
    private fun ComposeUiTest.hiddenTexts(): List<String> = allNodes().filter { !it.layoutInfo.isPlaced }.flatMap { it.texts() }

    private fun ComposeUiTest.assertNoHiddenCopy() {
        val hidden = hiddenTexts()
        assertTrue(hidden.isEmpty(), "unplaced nodes carry text: $hidden")
        // A header's text matches only the visible header, displayed.
        listOf("NAME", "TYPE", "SIZE").forEach { onAllNodesWithText(it).assertCountEquals(1); onNode(hasText(it)).assertIsDisplayed() }
        // A cell's text is read through its row's description only: no node of its own (visible or hidden).
        listOf("v00", "1").forEach { onAllNodesWithText(it).assertCountEquals(0) }
    }

    private fun ComposeUiTest.assertVisibleSemantics() {
        // The table: one collection of 1 row and 3 columns.
        // (A virtualised body adds its lazy list's own collection of 1 row and 1 column.)
        val tableInfo = SemanticsMatcher("CollectionInfo(1, 3)") {
            it.config.getOrNull(SemanticsProperties.CollectionInfo)?.let { i -> i.rowCount == 1 && i.columnCount == 3 } == true
        }
        onNode(tableInfo and hasAnyAncestor(hasTestTag("t"))).assertIsDisplayed()
        // Three column headings, the sortable one a button with its sort state, each displayed.
        onAllNodes(isHeading() and hasAnyAncestor(hasTestTag("t"))).assertCountEquals(3)
        onNode(isButton and hasText("NAME") and hasStateDescription(DataTableSpec.NOT_SORTED)).assertIsDisplayed()
        onNode(hasText("TYPE") and hasAnyAncestor(isHeading())).assertIsDisplayed()
        onNode(hasText("SIZE") and hasAnyAncestor(isHeading())).assertIsDisplayed()
        // The row: its merged description, displayed, at row 0.
        val row = onNode(hasContentDescription("Name: v00, Type: u8, Size: 1"))
        row.assertIsDisplayed()
        assertEquals(0, row.fetchSemanticsNode().config[SemanticsProperties.CollectionItemInfo].rowIndex)
        onNodeWithText("Regs").assertIsDisplayed()
    }

    @Test fun plainTableHasNoHiddenCopy() = runComposeUiTest {
        table(one, virtualize = false)
        assertNoHiddenCopy()
    }

    @Test fun virtualisedTableHasNoHiddenCopy() = runComposeUiTest {
        table(one, virtualize = true)
        assertNoHiddenCopy()
    }

    @Test fun plainTableKeepsItsVisibleSemantics() = runComposeUiTest {
        table(one, virtualize = false)
        assertVisibleSemantics()
    }

    @Test fun virtualisedTableKeepsItsVisibleSemantics() = runComposeUiTest {
        table(one, virtualize = true)
        assertVisibleSemantics()
    }

    @Test fun sampledRowsOfALargeTableLeaveNoHiddenText() = runComposeUiTest {
        // 300 rows: the sizing pass samples the first 100 (with a rendered column), the view shows a few.
        table(many, virtualize = true)
        assertTrue(hiddenTexts().isEmpty(), "unplaced nodes carry text: ${hiddenTexts().take(10)}")
        // A row past the view has no node (it is not composed); a shown one keeps its description.
        onNode(hasContentDescription("Name: v000", substring = true)).assertIsDisplayed()
        onAllNodes(hasContentDescription("Name: v099", substring = true)).assertCountEquals(0)
        onAllNodesWithText("v099").assertCountEquals(0)
    }

    @Test fun sortedHeaderStateIsUnchanged() = runComposeUiTest {
        setBtContent {
            DataTable(columns, one, { it.name }, Modifier.width(400.dp).testTag("t"), defaultSort = DataTableSort("name"))
        }
        assertTrue(hiddenTexts().isEmpty(), "unplaced nodes carry text: ${hiddenTexts()}")
        onNode(isButton and hasText("NAME") and hasStateDescription(DataTableSpec.SORTED_ASC)).assertIsDisplayed()
    }
}
