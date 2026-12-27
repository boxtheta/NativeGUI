package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.absoluteStart
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.forValue
import org.boxtheta.ui.components.primitives.valueAndUnit
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtLabel
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText

/** Readout values bundle.css sets without a token. */
internal object ReadoutSpec {
    /** `.bt-readout-unit { font-size: 14px; font-weight: 400; letter-spacing: 0; margin-left: 6px }`. */
    val UnitFontSize = 14.sp
    val UnitWeight = FontWeight(400)
    val UnitGap = 6.dp
    /** `.bt-readout-detail { font-size: 12px; line-height: 16px }`. */
    val DetailFontSize = 12.sp
    val DetailLineHeight = 16.sp
}

/**
 * A console tile for one live value: [label], the pre-formatted [value] (fixed decimals, tabular figures, so it
 * does not jitter while updating) with its [unit], an optional [state] pill and a [detail] line (limits,
 * timestamp). [live] sets the value in `signal`; use it on the one value the operator is watching.
 */
@Composable
public fun Readout(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
    state: Status? = null,
    detail: String? = null,
    live: Boolean = false,
) {
    val c = Bt.colors
    val shape = RoundedCornerShape(BtRadius.radiusMd)
    val valueStyle = Bt.type.dataLg.forValue()
    Column(
        modifier
            .btProbe("bt-readout")
            .background(c.surfaceRaised, shape)
            .border(BtStroke.strokeHairline, c.line, shape)
            .semantics(mergeDescendants = true) { }
            .padding(BtSpace.space4 + BtStroke.strokeHairline),
        verticalArrangement = Arrangement.spacedBy(BtSpace.space2),
    ) {
        // `.bt-readout-head`: space-between, centred, gap space-2; the pill keeps its width and the label gives way.
        Row(
            Modifier.btProbe("bt-readout-head").fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BtLabel(
                label,
                Modifier.weight(1f, fill = false).padding(end = if (state != null) BtSpace.space2 else 0.dp).btProbe("bt-readout-label")
                    // read as written: CSS text-transform does not change the accessible text
                    .clearAndSetSemantics { text = AnnotatedString(label) },
            )
            if (state != null) StatusPill(state)
        }
        Row(
            Modifier.btProbe("bt-readout-value").fillMaxWidth(),
            horizontalArrangement = valueAndUnit(value, unit, ReadoutSpec.UnitGap, absoluteStart()),
        ) {
            BtText(
                value,
                Modifier.alignByBaseline(),
                style = valueStyle,
                color = if (live) c.signal else c.ink,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
            if (unit != null) {
                BtText(
                    unit,
                    Modifier
                        .alignByBaseline()
                        .cssInlineLineBox(valueStyle.lineHeight)
                        .btProbe("bt-readout-unit"),
                    style = valueStyle.merge(
                        TextStyle(fontSize = ReadoutSpec.UnitFontSize, fontWeight = ReadoutSpec.UnitWeight, letterSpacing = 0.em),
                    ).copy(lineHeight = TextUnit.Unspecified),
                    color = c.inkFaint,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        if (detail != null) {
            BtText(
                detail,
                Modifier.btProbe("bt-readout-detail").fillMaxWidth(),
                style = Bt.type.code.merge(TextStyle(fontSize = ReadoutSpec.DetailFontSize, lineHeight = ReadoutSpec.DetailLineHeight)).forValue(),
                color = c.inkFaint,
            )
        }
    }
}

/**
 * The CSS inline box of a span inside a line of [lineHeight] (`.bt-readout-unit` inherits the value's 32px):
 * the span's own glyph box, centred in a box [lineHeight] tall. Its baseline sits lower than the larger value's,
 * which is why the value line grows past 32px, as it does in the browser.
 */
private fun Modifier.cssInlineLineBox(lineHeight: TextUnit): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(constraints.copy(minHeight = 0))
    val lh = lineHeight.roundToPx()
    layout(p.width, lh) { p.place(0, (lh - p.height) / 2) }
}
