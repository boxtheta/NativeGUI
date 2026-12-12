package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.btUppercase
import kotlin.math.max
import kotlin.math.roundToInt

/** DescriptionList layouts (`index.d.ts` DescriptionListProps.layout). */
public enum class DescriptionListLayout {
    /** Term beside value (the default). */
    Rows,

    /** Term above value, for narrow panels. */
    Stacked,
}

/**
 * One fact: [term] and its [description]; [mono] sets the description in the code face with tabular figures
 * (identifiers, numbers, paths). [id] is the stable identity of the row (defaults to its position).
 */
@Immutable
public data class DescriptionItem(
    val term: String,
    val description: String,
    val mono: Boolean = false,
    val id: String? = null,
)

/** DescriptionList values bundle.css sets without a token. */
internal object DescriptionListSpec {
    /** `.bt-dl { font-size: 14px; line-height: 20px }` and `.bt-dl dt { line-height: 20px }`. */
    val LineHeight = 20.sp

    /** `.bt-dl-row { grid-template-columns: minmax(120px, 30%) 1fr }`. */
    val TermMinWidth = 120.dp
    const val TERM_FRACTION = 0.3f
}

/**
 * Facts about one thing, as name and value pairs (a native `dl`): terms in the label style, values in the reading
 * face (or the code face with `mono`). An `ink` rule on top, `line` rules under every row, square. [layout] Rows
 * puts the term in a column of max(120px, 30%) beside the value; Stacked puts it above. Each row reads as
 * "term: description". Fills the width it is given. For several objects use DataTable; for one figure, Readout.
 */
@Composable
public fun DescriptionList(
    items: List<DescriptionItem>,
    modifier: Modifier = Modifier,
    layout: DescriptionListLayout = DescriptionListLayout.Rows,
) {
    val termStyle = Bt.type.label.merge(TextStyle(lineHeight = DescriptionListSpec.LineHeight))
    val textStyle = Bt.type.bodySm.merge(TextStyle(lineHeight = DescriptionListSpec.LineHeight))
    // `.bt-dl-mono { font-family: var(--font-mono); font-size: 13px; font-variant-numeric: tabular-nums }`
    val monoStyle = Bt.type.code.merge(TextStyle(lineHeight = DescriptionListSpec.LineHeight, fontFeatureSettings = "tnum"))
    val top = Bt.colors.ink
    val rule = Bt.colors.line
    Column(modifier.fillMaxWidth().btProbe("bt-dl")) {
        items.forEachIndexed { i, item ->
            key(item.id ?: i) {
                DescriptionRow(
                    item,
                    first = i == 0,
                    stacked = layout == DescriptionListLayout.Stacked,
                    termStyle = termStyle,
                    valueStyle = if (item.mono) monoStyle else textStyle,
                    topColor = top,
                    ruleColor = rule,
                )
            }
        }
    }
}

/**
 * `.bt-dl-row`: `padding: space-2 0`, a `line` rule below (and an `ink` rule above the first row); the term
 * column is max(120px, 30% of the row) with a `space-4` gap, or, stacked, the term above the value with no gap.
 */
@Composable
private fun DescriptionRow(
    item: DescriptionItem,
    first: Boolean,
    stacked: Boolean,
    termStyle: TextStyle,
    valueStyle: TextStyle,
    topColor: Color,
    ruleColor: Color,
) {
    Layout(
        content = {
            BtText(btUppercase("label", item.term), style = termStyle, color = Bt.colors.inkMuted)
            BtText(
                item.description,
                if (item.mono) Modifier.btProbe("bt-dl-mono") else Modifier,
                style = valueStyle,
                color = Bt.colors.ink,
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .btProbe("bt-dl-row")
            // `dt` and `dd` read as one line, "term: description" (the term as written, not upper-cased).
            .clearAndSetSemantics { text = AnnotatedString("${item.term}: ${item.description}") }
            .drawBehind {
                val hair = BtStroke.strokeHairline.toPx()
                if (first) drawRect(topColor, Offset.Zero, Size(size.width, hair))
                drawRect(ruleColor, Offset(0f, size.height - hair), Size(size.width, hair))
            },
    ) { measurables, constraints ->
        // With no width limit (an intrinsic-width query, a popover sizing to its content) the row takes the
        // width at which neither column wraps.
        val w = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            val termN = measurables[0].maxIntrinsicWidth(Constraints.Infinity)
            val valueN = measurables[1].maxIntrinsicWidth(Constraints.Infinity)
            if (stacked) {
                max(termN, valueN)
            } else {
                val f = DescriptionListSpec.TERM_FRACTION
                val termW = max(DescriptionListSpec.TermMinWidth.toPx(), termN.toFloat())
                val gap = BtSpace.space4.toPx()
                kotlin.math.ceil(max(termW / f, max(termW + gap + valueN, (valueN + gap) / (1 - f)))).toInt()
            }
        }
        val hair = BtStroke.strokeHairline.roundToPx()
        val pad = BtSpace.space2.roundToPx()
        val topBorder = if (first) hair else 0
        val termP: Placeable
        val valueP: Placeable
        val valueX: Int
        val valueY: Int
        if (stacked) {
            termP = measurables[0].measure(Constraints(minWidth = w, maxWidth = w))
            valueP = measurables[1].measure(Constraints(minWidth = w, maxWidth = w))
            valueX = 0
            valueY = termP.height
        } else {
            val termW = max(DescriptionListSpec.TermMinWidth.toPx(), w * DescriptionListSpec.TERM_FRACTION).roundToInt().coerceAtMost(w)
            val gap = BtSpace.space4.roundToPx()
            val valueW = (w - termW - gap).coerceAtLeast(0)
            termP = measurables[0].measure(Constraints(minWidth = termW, maxWidth = termW))
            valueP = measurables[1].measure(Constraints(minWidth = valueW, maxWidth = valueW))
            valueX = termW + gap
            valueY = 0
        }
        val contentH = if (stacked) termP.height + valueP.height else max(termP.height, valueP.height)
        val h = topBorder + pad + contentH + pad + hair
        layout(w, h) {
            termP.place(0, topBorder + pad)
            valueP.place(valueX, topBorder + pad + valueY)
        }
    }
}
