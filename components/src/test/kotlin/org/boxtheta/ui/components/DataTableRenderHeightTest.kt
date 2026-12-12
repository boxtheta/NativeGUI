package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The row height of [DataTableColumn.render] cells (the first consumer's "a Row with a Badge makes rows taller"):
 * the cause is text given its own style, whose line is taller than the table's 20 px line, not the Row or the
 * Badge. [DataTableCellText] keeps the cell's style.
 */
class DataTableRenderHeightTest {
    private class V(val name: String)

    private fun table(render: (@Composable (Any?, V) -> Unit)?) = BtRenderer.render(500, dark = false, scale = 1) {
        DataTable(
            listOf(DataTableColumn("n", "Name", { it.name }), DataTableColumn("t", "Type", { it.name }, render = render)),
            listOf(V("a"), V("b"), V("c")), rowId = { it.name }, modifier = Modifier.width(400.dp),
        )
    }

    private fun height(render: (@Composable (Any?, V) -> Unit)?) = table(render).heightDp

    @Test fun aRowWithABadgeAndCellTextKeepsThePlainRowHeight() {
        val plain = height(null)
        assertEquals(plain, height { v, _ -> Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space2), verticalAlignment = Alignment.CenterVertically) { Badge("S"); DataTableCellText(v.toString()) } })
        assertEquals(plain, height { v, _ -> Row(verticalAlignment = Alignment.CenterVertically) { Badge("S"); BtText(v.toString()) } })
        assertEquals(plain, height { v, _ -> DataTableCellText(v.toString(), fontWeight = FontWeight.SemiBold) })
    }

    @Test fun textGivenItsOwnTallerStyleMakesEveryRowTaller() {
        val plain = height(null)
        val styled = height { v, _ -> Row(verticalAlignment = Alignment.CenterVertically) { Badge("S"); BtText(v.toString(), style = Bt.type.bodySm) } }
        assertTrue(styled > plain, "$styled vs $plain")
    }

    @Test fun cellTextDrawsAsAPlainCell() {
        val plain = table(null)
        val text = table { v, _ -> DataTableCellText(v.toString()) }
        assertContentEquals(plain.png, text.png)
    }
}
