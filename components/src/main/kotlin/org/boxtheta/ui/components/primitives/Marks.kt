package org.boxtheta.ui.components.primitives

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtTextStyle
import org.boxtheta.ui.theme.btContentColor
import kotlin.math.floor

/**
 * The selection mark of rows (`.bt-row-selected`, `.bt-combo-option[data-active]`, `.bt-menu-item:hover`,
 * `.bt-treeview-item[aria-selected]`, `.bt-sidebar-link[aria-current]`): `signal-soft` ground and a
 * `stroke-bracket` `signal` edge at the start, the left (`box-shadow: inset 2px 0 0 var(--signal)`) or in a
 * right-to-left layout the right.
 */
@Composable
public fun Modifier.btSelectionMark(active: Boolean): Modifier {
    if (!active) return this
    val edge = Bt.colors.signal
    return this
        .background(Bt.colors.signalSoft)
        .drawBehind {
            val w = BtStroke.strokeBracket.toPx()
            drawRect(edge, startOffset(0f, w), Size(w, size.height))
        }
}

/** The system's glyphs, all from JetBrains Mono (design-system README, Iconography). */
public object BtGlyphs {
    public const val NOMINAL: String = "●"
    public const val CAUTION: String = "▲"
    public const val FAULT: String = "■"
    public const val STANDBY: String = "○"
    public const val ARROW_RIGHT: String = "→"
    public const val ARROW_UP_RIGHT: String = "↗"
    public const val ARROW_DOWN: String = "↓"
    public const val ARROW_UP: String = "↑"
    public const val TIMES: String = "×"
    public const val PLUS: String = "+"
    public const val MINUS: String = "−"
    public const val ALARM: String = "!"
    public const val DISCLOSURE_CLOSED: String = "▸"
    public const val DISCLOSURE_OPEN: String = "▾"
}

/**
 * One glyph from [BtGlyphs] (or any text) set in JetBrains Mono with `line-height: 1`, as bundle.css sets
 * glyph spans (e.g. `.bt-pill-glyph`). [fontSize] defaults to the surrounding text size; decorative, so it
 * carries no semantics (the component states the meaning in words). One that points to the right points to the left
 * in a right-to-left layout: [BtGlyphs.ARROW_RIGHT], [BtGlyphs.ARROW_UP_RIGHT] and [BtGlyphs.DISCLOSURE_CLOSED].
 */
@Composable
public fun Glyph(glyph: String, modifier: Modifier = Modifier, fontSize: TextUnit = TextUnit.Unspecified, color: Color = Color.Unspecified) {
    val base = LocalBtTextStyle.current ?: Bt.type.body
    val size = if (fontSize.isSpecified) fontSize else base.fontSize
    BtText(
        glyph,
        modifier
            .clearAndSetSemantics { }
            .then(if (glyph in pointingRight) Modifier.mirroredInRtl() else Modifier)
            // Skia keeps the font's ascent + descent when line-height is below it; CSS gives a line box of
            // exactly line-height with the glyph centred (negative half-leading), so clip the box to it.
            .layout { measurable, constraints ->
                val p = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                val h = size.roundToPx()
                layout(p.width, h) { p.place(0, (h - p.height) / 2) }
            },
        style = Bt.type.code.merge(TextStyle(fontSize = size, lineHeight = size)),
        color = color.takeOrElse { btContentColor() },
        maxLines = 1,
        softWrap = false,
    )
}

private val pointingRight = setOf(BtGlyphs.ARROW_RIGHT, BtGlyphs.ARROW_UP_RIGHT, BtGlyphs.DISCLOSURE_CLOSED)

/**
 * Caret directions as the CSS `rotate()` of `.bt-caret` (down is the default 45deg), in a left-to-right layout: in a
 * right-to-left one a [Caret] is mirrored, so that [Right], towards the end, points to the left.
 */
public enum class CaretDirection(public val cssAngle: Float) { Down(45f), Right(-45f), Up(225f), Left(135f) }

/** `.bt-caret` geometry (bundle.css): a 6×6 box with 1.5px right and bottom borders, rotated; margin -3px 2px 0 2px. */
private object CaretSpec {
    val Content = 6.dp // width: 6px; height: 6px
    val Border = 1.5.dp // border-width: 0 1.5px 1.5px 0
    val MarginTop = (-3).dp // margin: -3px 2px 0 2px
    val MarginX = 2.dp
}

/**
 * The chevron of `.bt-caret`: an L of two 1.5px borders rotated by [angle] (CSS degrees; see [CaretDirection]),
 * about 10×6 px of ink. Its layout box is the CSS margin box (11.5 × 4.5 px; 11 × 4 at 1x, where the border is
 * 1px as in the browser), so it lines up with text like the reference; animate [angle] to turn it (Sidebar groups, Select open state).
 * It is mirrored in a right-to-left layout: the caret of a closed group or a submenu then points to the left.
 */
@Composable
public fun Caret(modifier: Modifier = Modifier, color: Color = Bt.colors.inkMuted, angle: Float = CaretDirection.Down.cssAngle) {
    // Browsers floor border widths to whole device pixels: the 1.5px border is 1px at 1x and 1.5px at 2x.
    val density = LocalDensity.current.density
    val border = (floor(CaretSpec.Border.value * density) / density).coerceAtLeast(1f / density).dp
    val boxSize = CaretSpec.Content + border
    Spacer(
        modifier
            .padding(horizontal = CaretSpec.MarginX)
            .size(width = boxSize, height = boxSize + CaretSpec.MarginTop)
            .drawBehind {
                val s = boxSize.toPx()
                val b = border.toPx()
                val top = CaretSpec.MarginTop.toPx()
                val path = Path().apply {
                    moveTo(s - b, top)
                    lineTo(s, top)
                    lineTo(s, top + s)
                    lineTo(0f, top + s)
                    lineTo(0f, top + s - b)
                    lineTo(s - b, top + s - b)
                    close()
                }
                mirroredInRtl { rotate(angle, pivot = Offset(s / 2, top + s / 2)) { drawPath(path, color) } }
            },
    )
}
