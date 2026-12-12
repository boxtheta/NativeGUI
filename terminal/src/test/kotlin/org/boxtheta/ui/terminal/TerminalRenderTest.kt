package org.boxtheta.ui.terminal

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The headless (offscreen) screen: what JediTerm paints, at the reference's geometry. */
class TerminalRenderTest {
    private fun render(dark: Boolean, scale: Int = 1) = BtRenderer.render(1000, dark = dark, scale = scale) {
        val t = remember { TerminalTransports.loopback(banner = "\u001b[31mred\u001b[0m plain", prompt = "\u001b[34mdma_core\u001b[0m $ ") }
        Terminal(t, Modifier.padding(16.dp), title = "dma_core · sim", height = 240.dp)
    }

    private fun image(png: ByteArray): BufferedImage = ImageIO.read(ByteArrayInputStream(png))

    @Test fun headerAndScreenFollowTheReferenceBoxes() {
        val r = render(dark = false)
        System.getProperty("boxtheta.scratch")?.let { File(it, "terminal-light@1x.png").writeBytes(r.png) }
        val byClass = r.boxes.groupBy { it.cls }
        val term = byClass.getValue("bt-term").single()
        assertEquals(Triple(16f, 16f, 968f), Triple(term.x, term.y, term.w))
        assertEquals(283f, term.h)
        val head = byClass.getValue("bt-term-head").single()
        assertEquals(41f, head.h)
        val screen = byClass.getValue("bt-term-screen").single()
        assertEquals(Triple(58f, 966f, 240f), Triple(screen.y, screen.w, screen.h))
        val keys = byClass.getValue("bt-kbd")
        assertEquals(2, keys.size)
        assertEquals(17f, keys[0].h)
        assertEquals(45f, keys[0].w)
        assertEquals(29f, keys[0].y)
    }

    @Test fun screenShowsTheOutputInTheAnsiTokenColours() {
        val r = render(dark = true)
        val img = image(r.png)
        // The screen's text area starts 12 px right of the screen's left edge and 8 px below its top.
        var red = 0
        for (y in 66 until 86) for (x in 29 until 60) {
            val c = img.getRGB(x, y)
            val rr = (c shr 16) and 255
            val gg = (c shr 8) and 255
            if (rr > 120 && rr > gg + 50) red++
        }
        assertTrue(red > 10, "the banner's first word is drawn in ansi-red ($red reddish pixels)")
    }
}
