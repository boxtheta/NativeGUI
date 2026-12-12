package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * DataTable in a bounded height: the body scrolls by itself at any row count, virtualised or not (alpha.3; the
 * first consumer's report: with fillHeight and no virtualisation, rows past the pane were cut off).
 */
@OptIn(ExperimentalTestApi::class)
class DataTableScrollTest {
    private class Item(val id: String, val name: String, val n: Int)

    private val items = List(50) { Item("r$it", "Value $it", it) }
    private val columns = listOf(
        DataTableColumn<Item>("name", "Name", { it.name }),
        DataTableColumn("n", "N", { it.n }, numeric = true),
    )

    private enum class Mode { FillPlain, FillVirtual, HeightPlain, HeightVirtual }

    private var scope: CoroutineScope? = null

    /** Runs [DataTableScroller.scrollToRow] in the composition's scope (the test clock drives its animation). */
    private fun ComposeUiTest.scrollTo(scroller: DataTableScroller, id: Any): Boolean {
        var result: Boolean? = null
        scope!!.launch { result = scroller.scrollToRow(id) }
        waitForIdle()
        return result!!
    }

    private fun ComposeUiTest.table(mode: Mode, scroller: DataTableScroller? = null, caption: String? = "50 values") = setBtContent {
        scope = rememberCoroutineScope()
        var selected by remember { mutableStateOf<Any?>(null) }
        val fill = mode == Mode.FillPlain || mode == Mode.FillVirtual
        val virtualize = mode == Mode.FillVirtual || mode == Mode.HeightVirtual
        Box(Modifier.width(400.dp).height(if (fill) 300.dp else 600.dp)) {
            DataTable(
                columns, items, { it.id },
                if (fill) Modifier.testTag("t") else Modifier.height(300.dp).testTag("t"),
                selectedId = selected, onSelect = { selected = it },
                caption = caption, fillHeight = fill, virtualize = virtualize, scroller = scroller,
            )
        }
    }

    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
    private fun ComposeUiTest.body() = onNode(isFocusable() and !isButton and hasAnyAncestor(hasTestTag("t")))
    private fun ComposeUiTest.row(name: String) = onNode(hasContentDescription("Name: $name,", substring = true) and hasAnyAncestor(hasTestTag("t")))
    private fun ComposeUiTest.selectedName(): String =
        onNode(isSelected() and hasAnyAncestor(hasTestTag("t"))).fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
            .substringAfter("Name: ").substringBefore(",")

    /** The view the rows show through: under the header, above the caption. */
    private fun ComposeUiTest.view(): Pair<Float, Float> {
        // A header cell's heading is its label's line; the row ends `space-2` and the 1 px rule below it.
        val header = onAllNodes(isHeading() and hasAnyAncestor(hasTestTag("t"))).fetchSemanticsNodes().first().boundsInRoot
        val caption = onNode(hasText("50 values")).fetchSemanticsNode().boundsInRoot
        return header.bottom + 9f to caption.top
    }

    private fun ComposeUiTest.assertRowInView(name: String, mode: Mode) {
        val (top, bottom) = view()
        val r = row(name).fetchSemanticsNode().boundsInRoot
        assertTrue(r.top >= top - 0.5f && r.bottom <= bottom + 0.5f, "$mode: $name at ${r.top}..${r.bottom}, view $top..$bottom")
    }

    @Test fun fiftyRowsInA300DpPaneScrollAndTheLastRowCanBeReached() = runComposeUiTest {
        // The reported case: fillHeight = true, virtualize = false, 50 rows in a 300 dp parent. Before the fix the
        // rows ran past the pane with no scroll, so End selected a row that could not be seen.
        for (mode in Mode.entries) {
            table(mode)
            onNodeWithTag("t").fetchSemanticsNode().boundsInRoot.let { assertEquals(300f, it.height, 0.5f, "$mode") }
            val headerTop = onAllNodes(isHeading() and hasAnyAncestor(hasTestTag("t"))).fetchSemanticsNodes().first().boundsInRoot.top
            body().requestFocus()
            body().performKeyInput { pressKey(Key.MoveEnd) }
            waitForIdle()
            assertEquals("Value 49", selectedName(), "$mode")
            assertRowInView("Value 49", mode)
            // The header stays where it was.
            assertEquals(headerTop, onAllNodes(isHeading() and hasAnyAncestor(hasTestTag("t"))).fetchSemanticsNodes().first().boundsInRoot.top, 0.5f)
            body().performKeyInput { pressKey(Key.MoveHome) }
            waitForIdle()
            assertRowInView("Value 0", mode)
        }
    }

    @Test fun arrowsAndPagesMoveTheSameWhetherOrNotTheBodyIsVirtualised() = runComposeUiTest {
        val seen = mutableMapOf<Mode, List<String>>()
        for (mode in Mode.entries) {
            table(mode)
            body().requestFocus()
            val trail = mutableListOf<String>()
            fun step(key: Key) {
                body().performKeyInput { pressKey(key) }
                waitForIdle()
                trail += selectedName()
                assertRowInView(trail.last(), mode)
            }
            step(Key.PageDown)
            step(Key.PageDown)
            step(Key.DirectionDown)
            repeat(12) { step(Key.DirectionDown) }
            step(Key.PageUp)
            seen[mode] = trail
        }
        // Six rows of 37 px fit in the 300 dp pane (less the header and the caption): a page is five rows, in
        // every mode.
        assertEquals(listOf("Value 5", "Value 10"), seen.getValue(Mode.FillPlain).take(2))
        assertEquals(seen.getValue(Mode.FillPlain), seen.getValue(Mode.FillVirtual))
        assertEquals(seen.getValue(Mode.HeightPlain), seen.getValue(Mode.HeightVirtual))
    }

    @Test fun theScrollerShowsARowByIdInEveryMode() = runComposeUiTest {
        for (mode in Mode.entries) {
            val scroller = DataTableScroller()
            table(mode, scroller)
            waitForIdle()
            assertTrue(scrollTo(scroller, "r40"), "$mode")
            waitForIdle()
            assertRowInView("Value 40", mode)
            assertTrue(scrollTo(scroller, "r2"))
            waitForIdle()
            assertRowInView("Value 2", mode)
            assertFalse(scrollTo(scroller, "missing"))
            // Nothing was selected by scrolling.
            onNode(isSelected() and hasAnyAncestor(hasTestTag("t"))).assertDoesNotExist()
        }
    }

    @Test fun theScrollerScrollsTheSurroundingPageWhenTheTableHasNoHeightOfItsOwn() = runComposeUiTest {
        val scroller = DataTableScroller()
        setBtContent {
            scope = rememberCoroutineScope()
            Column(Modifier.width(400.dp).height(300.dp).verticalScroll(rememberScrollState()).testTag("page")) {
                DataTable(columns, items, { it.id }, Modifier.testTag("t"), scroller = scroller)
            }
        }
        waitForIdle()
        assertTrue(scrollTo(scroller, "r30"))
        waitForIdle()
        val page = onNodeWithTag("page").fetchSemanticsNode().boundsInRoot
        val r = row("Value 30").fetchSemanticsNode().boundsInRoot
        assertTrue(r.top >= page.top && r.bottom <= page.bottom + 0.5f, "row at ${r.top}..${r.bottom}, page ${page.top}..${page.bottom}")
    }

    @Test fun aBoundedTableWhoseRowsFitDrawsAsInAnUnboundedHeight() {
        val few = items.take(3)
        for (dark in listOf(false, true)) for (scale in listOf(1, 2)) {
            val unbounded = BtRenderer.render(400, dark, scale, heightDp = 300) {
                Column(Modifier.verticalScroll(rememberScrollState())) { DataTable(columns, few, { it.id }, selectedId = "r1", caption = "c", zebra = true) }
            }
            val bounded = BtRenderer.render(400, dark, scale, heightDp = 300) {
                DataTable(columns, few, { it.id }, Modifier.height(300.dp), selectedId = "r1", caption = "c", zebra = true)
            }
            val filled = BtRenderer.render(400, dark, scale, heightDp = 300) {
                Box(Modifier.height(300.dp)) { DataTable(columns, few, { it.id }, selectedId = "r1", caption = "c", zebra = true) }
            }
            assertContentEquals(unbounded.png, bounded.png, "dark=$dark scale=$scale")
            assertContentEquals(unbounded.png, filled.png, "dark=$dark scale=$scale")
        }
    }
}
