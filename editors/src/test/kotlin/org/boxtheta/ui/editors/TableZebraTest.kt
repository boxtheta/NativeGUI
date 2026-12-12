package org.boxtheta.ui.editors

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.theme.BtColorTokens
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** TableEditor's `zebra`: rows 0, 2, … on `table-zebra-a`, rows 1, 3, … on `table-zebra-b` (supplement tokens). */
class TableZebraTest {
    /** Long runs (at least a row's half) of colour down a vertical line near the right end of a bare editor. */
    private fun grounds(dark: Boolean, zebra: Boolean, scale: Int = 1): List<Int> {
        val png = BtRenderer.render(560, dark, scale) {
            TableEditor(
                TableEditorState(Table(listOf(TableColumn("v", "Value")), List(5) { listOf("v$it") })),
                Modifier.width(520.dp), toolbar = false, statusBar = false, rowsEditable = false, zebra = zebra,
            )
        }.png
        val img = ImageIO.read(ByteArrayInputStream(png))
        val x = 500 * scale
        val runs = mutableListOf<Pair<Int, Int>>()
        for (y in 0 until img.height) {
            val argb = img.getRGB(x, y)
            if (runs.isNotEmpty() && runs.last().first == argb) runs[runs.lastIndex] = argb to runs.last().second + 1 else runs += argb to 1
        }
        return runs.filter { it.second >= 10 * scale }.map { it.first }
    }

    @Test fun rowsAlternateTheTwoTokensInBothThemes() {
        for (dark in listOf(false, true)) for (scale in listOf(1, 2)) {
            val t = if (dark) BtColorTokens.dark else BtColorTokens.light
            val a = t.tableZebraA.toArgb()
            val b = t.tableZebraB.toArgb()
            val body = grounds(dark, zebra = true, scale).filter { it == a || it == b }
            // The header may share table-zebra-a's value (surface); the five body rows end the list.
            assertEquals(listOf(a, b, a, b, a), body.takeLast(5), "dark=$dark scale=$scale")
        }
    }

    @Test fun inTheDarkThemeTheStripeDiffersFromBlackAndFromTheHoverGround() {
        val d = BtColorTokens.dark
        assertTrue(d.tableZebraB != d.surface && d.tableZebraB != d.surfaceRaised)
        assertTrue(d.tableZebraB.toArgb() in grounds(dark = true, zebra = true))
    }

    @Test fun withoutZebraNoStripeIsDrawn() {
        for (dark in listOf(false, true)) {
            val t = if (dark) BtColorTokens.dark else BtColorTokens.light
            assertFalse(t.tableZebraB.toArgb() in grounds(dark, zebra = false), "dark=$dark")
        }
    }
}
