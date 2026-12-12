package org.boxtheta.ui.components

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** DataTable's `zebra` flag (a library extension): displayed rows alternate `table-zebra-a` and `table-zebra-b` (supplement tokens). */
@OptIn(ExperimentalTestApi::class)
class DataTableZebraTest {
    private class Row(val id: String, val name: String, val n: Int)

    private val rows = listOf(Row("a", "alpha", 3), Row("b", "bravo", 1), Row("c", "charlie", 4), Row("d", "delta", 2))
    private val columns = listOf(
        DataTableColumn<Row>("name", "Name", { it.name }, mono = true),
        DataTableColumn("n", "N", { it.n }, numeric = true, sortable = true),
    )

    /** The colour of a padding pixel near the right end of each displayed row, top to bottom, with the row's name. */
    private fun ComposeUiTest.stripes(): List<Pair<String, Color>> {
        val px = onNodeWithTag("t").captureToImage().toPixelMap()
        return onAllNodes(hasContentDescription("Name: ", substring = true) and hasAnyAncestor(hasTestTag("t"))).fetchSemanticsNodes()
            .sortedBy { it.boundsInRoot.top }
            .map { n ->
                val b = n.boundsInRoot
                val name = n.config[SemanticsProperties.ContentDescription].first().substringAfter("Name: ").substringBefore(",")
                name to px[(b.right - 4).toInt(), (b.top + 3).toInt()]
            }
    }

    @Test fun theDefaultIsUnchanged() {
        for (dark in listOf(false, true)) {
            val plain = BtRenderer.render(400, dark, 1) { DataTable(columns, rows, { it.id }) }
            val off = BtRenderer.render(400, dark, 1) { DataTable(columns, rows, { it.id }, zebra = false) }
            assertContentEquals(plain.png, off.png)
        }
    }

    @Test fun displayedRowsAlternateTheZebraTokensAlsoAfterASort() = runComposeUiTest {
        val l = BtColorTokens.light
        setBtContent {
            DataTable(columns, rows, { it.id }, Modifier.width(400.dp).testTag("t"), zebra = true, defaultSort = DataTableSort("n", SortDirection.Asc))
        }
        val s = stripes()
        assertEquals(listOf("bravo", "delta", "alpha", "charlie"), s.map { it.first }) // sorted by N
        assertEquals(listOf(l.tableZebraA, l.tableZebraB, l.tableZebraA, l.tableZebraB), s.map { it.second })
    }

    @Test fun selectedAndHoveredRowsKeepTheirColoursOnAStripe() = runComposeUiTest {
        val d = BtColorTokens.dark
        setBtContent(dark = true) {
            DataTable(columns, rows, { it.id }, Modifier.width(400.dp).testTag("t"), zebra = true, selectedId = "b", onSelect = {})
        }
        // "bravo" is the 2nd row (striped) and selected: signal-soft, not the stripe.
        assertEquals(d.signalSoft, stripes()[1].second)
        // Hover over "delta", the 4th row (striped): surface-raised.
        val delta = onAllNodes(hasContentDescription("Name: delta", substring = true)).fetchSemanticsNodes().single().boundsInRoot
        onNodeWithTag("t").performMouseInput { moveTo(Offset(delta.left + 20f, delta.center.y)) }
        waitForIdle()
        assertEquals(d.surfaceRaised, stripes()[3].second)
        val after = stripes()
        assertEquals(d.signalSoft, after[1].second)
        assertEquals(d.tableZebraA, after[2].second)
        assertEquals(d.tableZebraA, after[0].second)
    }

    @Test fun inTheDarkThemeTheStripeShowsAndHoverOverItShowsToo() = runComposeUiTest {
        val d = BtColorTokens.dark
        setBtContent(dark = true) {
            DataTable(columns, rows, { it.id }, Modifier.width(400.dp).testTag("t"), zebra = true)
        }
        val s = stripes()
        assertEquals(d.tableZebraA, s[0].second, "an a row")
        assertEquals(d.tableZebraB, s[1].second, "a b row (stripe)")
        assertNotEquals(d.surface, d.tableZebraB, "the stripe differs from black")
        assertNotEquals(d.surfaceRaised, s[1].second, "the stripe differs from the hover ground")
        // Hover over the striped 2nd row: the hover ground replaces the stripe, and it differs from it.
        val bravo = onAllNodes(hasContentDescription("Name: bravo", substring = true)).fetchSemanticsNodes().single().boundsInRoot
        onNodeWithTag("t").performMouseInput { moveTo(Offset(bravo.left + 20f, bravo.center.y)) }
        waitForIdle()
        assertEquals(d.surfaceRaised, stripes()[1].second)
        assertEquals(d.tableZebraB, stripes()[3].second)
    }
}
