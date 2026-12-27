package org.boxtheta.ui.editors

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtStroke
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The rows' text: one line per row, cut off at the panel's edge, and one character per byte. */
class HexRowTextTest {
    private lateinit var geo: HexGeometry

    /** A bare editor [width] dp wide on [bytes]; sets [geo]. */
    private fun render(bytes: ByteArray, width: Int, bytesPerRow: Int, scale: Int = 1): BufferedImage {
        val png = BtRenderer.render(width, dark = false, scale = scale) {
            val m = rememberTextMeasurer()
            val style = Bt.type.code
            geo = with(LocalDensity.current) {
                HexGeometry(
                    m.measure("0".repeat(64), style).size.width / 64f, style.lineHeight.toPx(), HexEditorSpec.BodyPaddingH.toPx(),
                    HexEditorSpec.BodyPaddingV.toPx(), HexEditorSpec.ColumnGap.toPx(), BtStroke.strokeHairline.toPx(), bytesPerRow,
                )
            }
            HexEditor(
                HexEditorState(HexBytes.of(bytes)), Modifier.width(width.dp), toolbar = HexEditorToolbar.None,
                statusBar = false, resizable = false, bytesPerRow = bytesPerRow,
            )
        }.png
        return ImageIO.read(ByteArrayInputStream(png))
    }

    private fun BufferedImage.pixels(x: IntRange, y: IntRange) = y.flatMap { yy -> x.map { getRGB(it, yy) } }

    /** Four rows at the width [at] gives must look like the same rows in a panel with room for them, cut off there. */
    private fun assertCutOff(at: HexGeometry.() -> Float) {
        for (bytesPerRow in listOf(16, 32)) {
            val bytes = ByteArray(4 * bytesPerRow) { (0x41 + it % 26).toByte() }
            val whole = render(bytes, 1400, bytesPerRow)
            val width = geo.at().toInt()
            val img = render(bytes, width, bytesPerRow)
            assertEquals((4 * geo.rowPx + 2 * geo.padV).toInt(), img.height)
            val differing = (0 until 4).map { row ->
                val y = (geo.padV + row * geo.rowPx).toInt() until (geo.padV + (row + 1) * geo.rowPx).toInt()
                whole.pixels(0 until width, y).zip(img.pixels(0 until width, y)).count { (a, b) -> a != b }
            }
            assertEquals(listOf(0, 0, 0, 0), differing, "pixels of each row unlike the whole row's, $bytesPerRow per row at $width dp")
        }
    }

    @Test fun aRowIsCutOffInTheTextColumn() = assertCutOff { charX(bpr / 2) }

    @Test fun aRowIsCutOffInTheHexColumn() = assertCutOff { cellX(4) + cw }

    @Test fun aRowIsCutOffBeforeTheHexColumn() = assertCutOff { sep1 + 4 }

    @Test fun everyByteIsACharacterOfItsOwn() {
        val differing = mutableListOf<String>()
        for (scale in listOf(1, 2)) for (pair in listOf("!=", "->", "..", "==", "//")) {
            /** The cell of byte [i] in the text column without its edges, where a neighbour's antialiasing may reach. */
            fun cell(text: String, i: Int): List<Int> {
                val img = render(text.toByteArray(), 700, 16, scale)
                val x = ceil(geo.charX(i)).toInt() + 1..floor(geo.charX(i + 1)).toInt() - 2
                return img.pixels(x, geo.padV.toInt() until (geo.padV + geo.rowPx).toInt())
            }
            val together = "aaaa${pair}aa"
            assertTrue(cell(together, 4).toSet().size > 1, "the cell holds a character")
            if (cell(together, 4) != cell("aaaa${pair[0]}aaa", 4)) differing += "first of $pair at ${scale}x"
            if (cell(together, 5) != cell("aaaaa${pair[1]}aa", 5)) differing += "second of $pair at ${scale}x"
        }
        assertEquals(emptyList(), differing, "characters drawn unlike the same one apart")
    }
}
