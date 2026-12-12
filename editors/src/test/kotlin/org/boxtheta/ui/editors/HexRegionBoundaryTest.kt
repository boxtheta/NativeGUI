package org.boxtheta.ui.editors

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.theme.BtColorTokens
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Region boundaries (alpha.3): adjacent regions of one tone read as separate (a start tick in both columns, a gap
 * before the next region), also across a row wrap, crisp at 1x and 2x; Neutral shows on the sunken body.
 */
class HexRegionBoundaryTest {
    private val bytes = ByteArray(40) { (0x41 + it % 26).toByte() }

    /** The runs of colour along the line [y] (device px) of a bare editor drawn with [regions]. */
    private fun runs(dark: Boolean, scale: Int, regions: List<HexRegion>, row: Int = 0): List<Pair<Int, Int>> {
        val png = BtRenderer.render(600, dark, scale) {
            HexEditor(HexEditorState(HexBytes.of(bytes)).apply { view.moveTo(38) }, Modifier.width(560.dp), toolbar = HexEditorToolbar.None, statusBar = false, bytesPerRow = 16, regions = regions)
        }.png
        val img = ImageIO.read(ByteArrayInputStream(png))
        // 1 px into the row (padding space-1 above the first row): above the glyphs, inside the grounds.
        val y = (4 + row * 20 + 1) * scale
        val out = mutableListOf<Pair<Int, Int>>() // colour, length
        for (x in 0 until img.width) {
            val argb = img.getRGB(x, y)
            if (out.isNotEmpty() && out.last().first == argb) out[out.lastIndex] = argb to out.last().second + 1 else out += argb to 1
        }
        return out
    }

    private fun Color.argb() = toArgb()

    @Test fun adjacentNeutralRegionsAreSeparateInBothColumns() {
        val regions = listOf(
            HexRegion(0..0, "A"), HexRegion(1..1, "B"), HexRegion(2..2, "C"),
        )
        for (dark in listOf(false, true)) for (scale in listOf(1, 2)) {
            val t = if (dark) BtColorTokens.dark else BtColorTokens.light
            val r = runs(dark, scale, regions)
            val ticks = r.withIndex().filter { it.value.first == t.lineStrong.argb() }
            // Three starts in the hex column and three in the text column, each one hairline (whole px) wide.
            assertEquals(6, ticks.size, "dark=$dark scale=$scale: $r")
            assertTrue(ticks.all { it.value.second == scale }, "crisp ticks at ${scale}x: $ticks")
            // Before the second and third ticks of each column: the gap (the body's own colour), after a ground.
            for (k in listOf(1, 2, 4, 5)) {
                val before = r[ticks[k].index - 1]
                assertEquals(t.surfaceSunken.argb(), before.first, "gap before tick $k (dark=$dark scale=$scale)")
                assertEquals(scale, before.second, "the gap is one hairline")
                assertEquals(t.line.argb(), r[ticks[k].index - 2].first, "a Neutral ground before the gap")
            }
            // Neutral's ground differs from the body in both themes.
            assertTrue(r.any { it.first == t.line.argb() && it.second > 10 * scale })
        }
    }

    @Test fun aRegionThatStartsOnTheNextRowHasItsTickThere() {
        // 16 per row: A fills the first row, B starts the second.
        val regions = listOf(HexRegion(0..15, "A", HexRegionTone.Nominal), HexRegion(16..19, "B", HexRegionTone.Nominal))
        val t = BtColorTokens.light
        for (scale in listOf(1, 2)) {
            val second = runs(false, scale, regions, row = 1)
            assertEquals(2, second.count { it.first == t.nominal.argb() && it.second == scale }, "B's start, in both columns")
            val first = runs(false, scale, regions, row = 0)
            assertEquals(2, first.count { it.first == t.nominal.argb() && it.second == scale }, "A's start only")
        }
    }
}
