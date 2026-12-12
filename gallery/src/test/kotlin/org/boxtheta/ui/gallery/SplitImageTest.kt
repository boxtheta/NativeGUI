package org.boxtheta.ui.gallery

import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SplitImageTest {
    private val lightArgb = 0xFFEEF0F2.toInt()
    private val darkArgb = 0xFF000000.toInt()
    private val lineArgb = 0xFF7A808A.toInt()

    private fun filled(w: Int, h: Int, argb: Int) = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB).apply {
        for (y in 0 until h) for (x in 0 until w) setRGB(x, y, argb)
    }

    @Test
    fun cornersOfAWideImage() {
        // 80 × 40: the diagonal crosses the top edge at x = 60 and the bottom edge at x = 20.
        val out = SplitImage.compose(filled(80, 40, lightArgb), filled(80, 40, darkArgb), lineArgb)
        assertEquals(80, out.width)
        assertEquals(40, out.height)
        assertEquals(lightArgb, out.getRGB(0, 0), "top left is light")
        assertEquals(lightArgb, out.getRGB(0, 39), "bottom left is light (it lies above the diagonal on a wide image)")
        assertEquals(darkArgb, out.getRGB(79, 0), "top right is dark (it lies below the diagonal on a wide image)")
        assertEquals(darkArgb, out.getRGB(79, 39), "bottom right is dark")
    }

    @Test
    fun cornersOfATallImage() {
        val out = SplitImage.compose(filled(40, 80, lightArgb), filled(40, 80, darkArgb), lineArgb)
        assertEquals(lightArgb, out.getRGB(0, 0))
        assertEquals(darkArgb, out.getRGB(0, 79), "bottom left is dark on a tall image")
        assertEquals(lightArgb, out.getRGB(39, 0), "top right is light on a tall image")
        assertEquals(darkArgb, out.getRGB(39, 79))
    }

    @Test
    fun withoutTheLineEveryPixelFollowsTheRule() {
        val w = 30
        val h = 18
        val out = SplitImage.compose(filled(w, h, lightArgb), filled(w, h, darkArgb), lineArgb, lineWidthPx = 0f)
        for (y in 0 until h) for (x in 0 until w) {
            val expected = if ((x - w / 2.0) + (y - h / 2.0) < 0) lightArgb else darkArgb
            assertEquals(expected, out.getRGB(x, y), "pixel ($x, $y)")
        }
    }

    @Test
    fun theLineIsDrawnAlongTheDiagonal() {
        val out = SplitImage.compose(filled(40, 40, lightArgb), filled(40, 40, darkArgb), lineArgb)
        // The seam's pixels at the centre are mostly covered by the 2 px stroke; pixels well away from it are not.
        assertTrue(out.getRGB(19, 20) != lightArgb && out.getRGB(20, 20) != darkArgb, "the seam is covered by the line")
        assertEquals(lightArgb, out.getRGB(10, 10))
        assertEquals(darkArgb, out.getRGB(30, 30))
    }

    @Test
    fun sizesMustMatch() {
        val e = assertFailsWith<IllegalArgumentException> {
            SplitImage.compose(filled(40, 20, lightArgb), filled(40, 21, darkArgb), lineArgb)
        }
        assertEquals("light and dark renders must be the same size: light is 40×20 px, dark is 40×21 px", e.message)
    }
}
