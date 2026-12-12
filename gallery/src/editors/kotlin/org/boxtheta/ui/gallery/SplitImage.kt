package org.boxtheta.ui.gallery

import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.Line2D
import java.awt.image.BufferedImage

/**
 * Joins a light and a dark render of the same composition along a 45° diagonal through the image centre, for the
 * design system's light-and-dark screenshots (`screenshots/split/`, written by `splitScreenshots`, SplitScreenshots.kt).
 */
object SplitImage {
    /**
     * A new image the size of [light] and [dark] (which must be the same size): pixel (x, y) is taken from [light]
     * where `(x - w/2) + (y - h/2) < 0` (above and left of the diagonal), otherwise from [dark]. Then, unless
     * [lineWidthPx] is 0, the diagonal itself is drawn [lineWidthPx] device pixels wide, antialiased, in
     * [lineColor] (ARGB). Deterministic: the same inputs give the same pixels.
     */
    fun compose(light: BufferedImage, dark: BufferedImage, lineColor: Int, lineWidthPx: Float = 2f): BufferedImage {
        require(light.width == dark.width && light.height == dark.height) {
            "light and dark renders must be the same size: light is ${light.width}×${light.height} px, dark is ${dark.width}×${dark.height} px"
        }
        require(lineWidthPx >= 0f) { "line width must not be negative, was $lineWidthPx" }
        val w = light.width
        val h = light.height
        val out = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        // (x - w/2) + (y - h/2) < 0, in integers: 2x + 2y < w + h.
        for (y in 0 until h) for (x in 0 until w) {
            out.setRGB(x, y, if (2 * x + 2 * y < w + h) light.getRGB(x, y) else dark.getRGB(x, y))
        }
        if (lineWidthPx > 0f) {
            val g = out.createGraphics()
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
                g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
                g.color = Color(lineColor, true)
                g.stroke = BasicStroke(lineWidthPx, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER)
                // Pixel (x, y) covers [x, x+1] × [y, y+1] in Java2D's coordinates, so the staircase between the
                // last light pixels (x + y = s - 1, s = (w + h) / 2) and the first dark ones (x + y = s) runs
                // along X + Y = s + 1/2 there: the stroke is centred on it.
                val c = (w + h) / 2.0 + 0.5
                val m = (w + h).toDouble() // far enough past every edge that the stroke crosses the whole image
                g.draw(Line2D.Double(c + m, -m, -m, c + m))
            } finally {
                g.dispose()
            }
        }
        return out
    }
}
