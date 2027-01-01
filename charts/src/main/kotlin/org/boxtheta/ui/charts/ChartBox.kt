package org.boxtheta.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.btOverlayShadow
import kotlin.math.max

/** A line of the box at the pointer: a [value], what it is of, and the mark of its series. */
internal class BoxLine(val value: String, val name: String = "", val look: SeriesLook? = null, val area: Boolean = false, val point: Boolean = false)

/**
 * The box at the pointer, in the look of a popover: [title], then [lines], then [note]. It stands beside [at] where there is
 * room, and clear of the lines ([busy]: from which to which height they are, for a box over these pixels). It is for the
 * eye alone: a screen reader is told of the marker.
 */
@Composable
internal fun ChartBox(
    at: Offset, top: Float, bottom: Float, ink: ChartInk, title: String, lines: List<BoxLine>, note: String? = null,
    finding: ChartFinding? = null, busy: (Float, Float) -> ClosedFloatingPointRange<Float>? = { _, _ -> null },
) {
    val c = Bt.colors
    val strong = ink.name.merge(TextStyle(fontWeight = ChartSpec.ValueWeight))
    Layout(
        content = {
            val shape = RoundedCornerShape(BtRadius.radiusMd)
            Column(
                Modifier.btProbe("bt-chart-box").btOverlayShadow(BtRadius.radiusMd).background(c.surfaceRaised, shape).border(BtStroke.strokeHairline, c.line, shape)
                    .padding(horizontal = BtSpace.space3, vertical = BtSpace.space2).clearAndSetSemantics { },
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                BtText(title, style = strong, color = c.ink, maxLines = 1, softWrap = false)
                if (finding != null) Row(horizontalArrangement = Arrangement.spacedBy(ChartSpec.KeyGap), verticalAlignment = Alignment.CenterVertically) {
                    if (finding.state == null) Canvas(Modifier.size(8.dp)) {
                        drawPath(Path().apply { lineTo(size.width, 0f); lineTo(size.width / 2, size.height); close() }, c.inkMuted)
                    } else BtText(finding.state.glyph, style = ink.tick, color = ink.states.getValue(finding.state), maxLines = 1, softWrap = false)
                    BtText(finding.name, style = ink.name, color = c.ink, maxLines = 1, softWrap = false)
                }
                for (line in lines) Row(horizontalArrangement = Arrangement.spacedBy(ChartSpec.KeyGap), verticalAlignment = Alignment.CenterVertically) {
                    if (line.look != null) Canvas(Modifier.size(10.dp)) {
                        if (line.area) drawRect(line.look.color, Offset(0f, 1.dp.toPx()), Size(8.dp.toPx(), 8.dp.toPx()))
                        else {
                            drawLine(line.look.color, Offset(0f, center.y), Offset(size.width, center.y), ChartSpec.TableLineWidth.toPx())
                            if (line.point) drawPoint(line.look, center, ChartSpec.Point.toPx(), 0f, c.surfaceRaised)
                        }
                    }
                    if (line.value.isNotEmpty()) BtText(line.value, style = strong, color = c.ink, maxLines = 1, softWrap = false)
                    if (line.name.isNotEmpty()) BtText(line.name, style = ink.name, color = c.inkMuted, maxLines = 1, softWrap = false)
                }
                if (note != null) BtText(note, style = ink.tick, maxLines = 1, softWrap = false)
            }
        },
    ) { measurables, constraints ->
        val box = measurables.single().measure(Constraints(maxWidth = constraints.maxWidth, maxHeight = max(constraints.maxHeight, 0)))
        val apart = ChartSpec.BoxApart.toPx()
        val clear = ChartSpec.BoxClear.toPx()
        layout(constraints.maxWidth, constraints.maxHeight) {
            val after = at.x + apart
            val x = (if (after + box.width <= constraints.maxWidth) after else at.x - apart - box.width).coerceIn(0f, max(0f, (constraints.maxWidth - box.width).toFloat()))
            // In a narrow panel it has room on neither side: then under the pointer, or over it, but not on what it is about.
            val beside = when {
                after + box.width <= constraints.maxWidth || at.x - apart - box.width >= 0 -> at.y - box.height / 3f
                at.y + apart + box.height <= constraints.maxHeight -> at.y + apart
                else -> at.y - apart - box.height
            }
            val taken = busy(x, x + box.width)
            val y = when {
                taken == null || beside + box.height + clear <= taken.start || beside - clear >= taken.endInclusive -> beside
                taken.endInclusive + clear + box.height <= bottom -> taken.endInclusive + clear
                taken.start - clear - box.height >= top -> taken.start - clear - box.height
                else -> beside
            }
            // Places from the left: the charts are not turned round in a right-to-left layout.
            box.place(x.toInt(), y.coerceIn(0f, max(0f, (constraints.maxHeight - box.height).toFloat())).toInt())
        }
    }
}
