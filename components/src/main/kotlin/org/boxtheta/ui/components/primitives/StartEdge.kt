package org.boxtheta.ui.components.primitives

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.LayoutDirection

// Right to left. A layout is mirrored by Compose where it is told of starts and ends: placeRelative, padding(start,
// end), Alignment.Start, a Row. A drawing is not, and counts from the left in any layout; nor is a glyph that points
// somewhere.

/**
 * Where something [width] px wide is drawn that begins [fromStart] px from the start of the layout: from the left edge,
 * or from the right one in a right-to-left layout. [y] counts from the top. For every line, edge and mark that a
 * component draws at one of its sides.
 */
internal fun DrawScope.startOffset(fromStart: Float, width: Float, y: Float = 0f): Offset =
    Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - fromStart - width else fromStart, y)

/** Draws [draw], made for a left-to-right layout, as its mirror image in a right-to-left one. */
internal inline fun DrawScope.mirroredInRtl(crossinline draw: DrawScope.() -> Unit) {
    if (layoutDirection == LayoutDirection.Rtl) scale(-1f, 1f) { draw() } else draw()
}

/** Mirrors what this element draws in a right-to-left layout: for a glyph that points to the end, such as → or ▸. */
internal fun Modifier.mirroredInRtl(): Modifier = drawWithContent { mirroredInRtl { this@drawWithContent.drawContent() } }

/**
 * The point [y] px from this element's top on its edge at the start of [layout], in the window: where a menu that a key
 * opens has its corner.
 */
internal fun LayoutCoordinates.startEdgeInWindow(y: Float, layout: LayoutDirection): Offset =
    localToWindow(Offset(if (layout == LayoutDirection.Rtl) size.width.toFloat() else 0f, y))
