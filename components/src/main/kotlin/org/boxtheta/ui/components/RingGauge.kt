package org.boxtheta.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.btCssLineBox
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.forValue
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtMotion
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.btTween

/** RingGauge sizes (`index.d.ts` RingGaugeProps.size): a 20 / 48 / 80 px dial. */
public enum class RingGaugeSize { Sm, Md, Lg }

/** RingGauge values bundle.js (`RING`) and bundle.css (`.bt-ring-*`) set without a token. */
internal object RingSpec {
    /** bundle.js `RING`: the dial's pixel size (also the SVG viewBox). */
    fun dial(size: RingGaugeSize): Int = when (size) { RingGaugeSize.Sm -> 20; RingGaugeSize.Md -> 48; RingGaugeSize.Lg -> 80 }

    /** bundle.js `RING`: the width of the value band. */
    fun band(size: RingGaugeSize): Float = when (size) { RingGaugeSize.Sm -> 3f; RingGaugeSize.Md -> 4f; RingGaugeSize.Lg -> 6f }

    /** `.bt-ring-track`: `stroke-hairline`, `stroke-bracket` for md and lg. */
    fun track(size: RingGaugeSize): Dp = if (size == RingGaugeSize.Sm) BtStroke.strokeHairline else BtStroke.strokeBracket

    /** bundle.js: `radius = size / 2 − band / 2`, in px. */
    fun radius(size: RingGaugeSize): Float = dial(size) / 2f - band(size) / 2f

    /** bundle.js `p.max || 100`. */
    const val DEFAULT_MAX = 100.0

    /** `.bt-ring-pct` 13/16 (`lg` 20/24), weight 500. */
    fun pctSize(size: RingGaugeSize): Pair<TextUnit, TextUnit> = if (size == RingGaugeSize.Lg) 20.sp to 24.sp else 13.sp to 16.sp
    val PctWeight = FontWeight(500)

    /** `.bt-ring-unit { margin-left: 2px; font-size: 11px; font-weight: 400 }`. */
    val UnitGap = 2.dp
    val UnitFontSize = 11.sp
    val UnitWeight = FontWeight(400)

    /** `.bt-ring-label { font-size: 11px; line-height: 16px; letter-spacing: .08em }`. */
    val LabelFontSize = 11.sp
    val LabelLineHeight = 16.sp
    const val LABEL_TRACKING_EM = 0.08f

    /** `.bt-ring-value` 12/16 (`lg` 14/20). */
    fun valueSize(size: RingGaugeSize): Pair<TextUnit, TextUnit> = if (size == RingGaugeSize.Lg) 14.sp to 20.sp else 12.sp to 16.sp

    const val DASH = "—"
    val NO_READING: String get() = Texts.gauge.noReading
    const val UNIT = "%"

    /** bundle.js: the share of [max] in percent, clamped to 0–100. */
    fun percent(value: Double, max: Double): Double = (value / max * 100.0).coerceIn(0.0, 100.0)

    /** bundle.js `(Math.round(pct * 10) / 10) + ' %'`. */
    fun percentText(pct: Double): String = jsNumber(Math.round(pct * 10) / 10.0) + " %"

    /** bundle.js `Math.round(pct)`: the figure inside md and lg dials. */
    fun figure(pct: Double): String = Math.round(pct).toString()
}

/** The figure shown inside the dial ("76", "—"; empty for `sm`); a test hook, not read by assistive technology. */
internal val RingFigureKey: SemanticsPropertyKey<String> = SemanticsPropertyKey("BtRingFigure")
internal var SemanticsPropertyReceiver.ringFigure: String by RingFigureKey

/**
 * A closed ring for a share of a whole (utilization, coverage, quota used): a thin `line-strong` circle for the
 * whole and a thick band for [value] of [max], filled clockwise from 12 o'clock with square ends. `md` and `lg`
 * print the rounded percentage inside the ring; [label] (uppercase; also the accessible name) and the value
 * ([valueText], or the percentage to one decimal) sit to the right, `sm` always showing the value there.
 * [showValue] = false keeps only the label. [tone] colours the band as on [ProgressBar]; without it the band is
 * `ink`. Without a [value] the ring is empty, the figure a dash and the meter reads "No reading". Value changes
 * move the band over `duration-base`, linearly (at once under reduced motion).
 */
@Composable
public fun RingGauge(
    value: Double? = null,
    modifier: Modifier = Modifier,
    max: Double = RingSpec.DEFAULT_MAX,
    label: String? = null,
    valueText: String? = null,
    size: RingGaugeSize = RingGaugeSize.Md,
    tone: ProgressTone? = null,
    showValue: Boolean = true,
) {
    val c = Bt.colors
    val effectiveMax = if (max == 0.0 || max.isNaN()) RingSpec.DEFAULT_MAX else max
    val pct = if (value != null) RingSpec.percent(value, effectiveMax) else 0.0
    val text = valueText ?: if (value != null) RingSpec.percentText(pct) else RingSpec.DASH
    // bundle.js: `side = p.label || p.valueText || size === 'sm'`.
    val side = label != null || valueText != null || size == RingGaugeSize.Sm
    val band = when (tone) {
        null -> c.ink
        ProgressTone.Nominal -> c.nominal
        ProgressTone.Caution -> c.caution
        ProgressTone.Fault -> c.fault
    }
    // `.bt-ring-fill { transition: stroke-dasharray var(--duration-base) linear }`, none under reduced motion.
    val shown by animateFloatAsState((pct / 100.0).toFloat(), btTween(BtMotion.durationBase), label = "ringFill")
    val figure = if (size == RingGaugeSize.Sm) "" else if (value != null) RingSpec.figure(pct) else RingSpec.DASH

    Row(
        modifier.btProbe("bt-ring"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space2),
    ) {
        val s = RingSpec.dial(size)
        Box(
            Modifier
                .btProbe("bt-ring-dial")
                .size(s.dp)
                // role="meter": the label is the name, aria-valuetext the value; the printed text is aria-hidden.
                .clearAndSetSemantics {
                    if (label != null) contentDescription = label
                    stateDescription = if (value != null) text else RingSpec.NO_READING
                    if (value != null) {
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            value.toFloat().coerceIn(0f, effectiveMax.toFloat().coerceAtLeast(0f)),
                            0f..effectiveMax.toFloat().coerceAtLeast(0f),
                        )
                    }
                    ringFigure = figure
                },
        ) {
            RingDial(size, shown, band, c.lineStrong)
            if (size != RingGaugeSize.Sm) RingFigure(size, figure, unit = value != null && size == RingGaugeSize.Lg)
        }
        if (side) {
            RingText(size, label, if (showValue) text else null)
        }
    }
}

/** `.bt-ring-svg`: the track circle and the value band (`pathLength="100"`, `stroke-dasharray: <pct> 100`), clockwise from 12 o'clock. */
@Composable
private fun RingDial(size: RingGaugeSize, fraction: Float, band: Color, track: Color) {
    val s = RingSpec.dial(size)
    val r = RingSpec.radius(size)
    // The two paths' geometry boxes (`.bt-ring-track`, `.bt-ring-fill`): the circle of radius r, stroke excluded.
    val inset = (s / 2f - r).dp
    Box(Modifier.size(s.dp)) {
        // Offset rather than padding: `sm` sits 1.5 px in, and rounded padding would leave 16 px for the 17 px box.
        Box(Modifier.offset(inset, inset).btProbe("bt-ring-track").requiredSize((r * 2).dp))
        Box(Modifier.offset(inset, inset).btProbe("bt-ring-fill").requiredSize((r * 2).dp))
        Canvas(Modifier.btProbe("bt-ring-svg").size(s.dp)) {
            val u = density // CSS px (viewBox units) → device px
            val radius = r * u
            val topLeft = Offset(s / 2f * u - radius, s / 2f * u - radius)
            val box = Size(radius * 2, radius * 2)
            drawArc(track, 0f, 360f, useCenter = false, topLeft = topLeft, size = box, style = Stroke(RingSpec.track(size).toPx()))
            val sweep = fraction.coerceIn(0f, 1f) * 360f
            if (sweep > 0f) {
                drawArc(band, -90f, sweep, useCenter = false, topLeft = topLeft, size = box, style = Stroke(RingSpec.band(size) * u, cap = StrokeCap.Butt))
            }
        }
    }
}

/** `.bt-ring-pct`: the rounded percentage centred in the dial, with a small `%` on `lg` (each item centred: `align-items: center`). */
@Composable
private fun RingFigure(size: RingGaugeSize, figure: String, unit: Boolean) {
    val (fs, lh) = RingSpec.pctSize(size)
    val style = Bt.type.data.merge(TextStyle(fontSize = fs, lineHeight = lh, fontWeight = RingSpec.PctWeight))
    Row(
        Modifier.btProbe("bt-ring-pct").size(RingSpec.dial(size).dp),
        horizontalArrangement = Arrangement.Absolute.spacedBy(RingSpec.UnitGap, Alignment.CenterHorizontally), // "76%" in any layout
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BtText(
            figure,
            Modifier.btCssLineBox(lh).btCssTextWidth(figure, style),
            style = style, color = Bt.colors.ink, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible,
        )
        if (unit) {
            // The unit inherits the figure's 24 px line height: its box is 24 tall, the 11 px glyph centred in it.
            val unitStyle = Bt.type.data.merge(TextStyle(fontSize = RingSpec.UnitFontSize, lineHeight = lh, fontWeight = RingSpec.UnitWeight))
            BtText(
                RingSpec.UNIT,
                Modifier.btProbe("bt-ring-unit").btCssLineBox(lh).btCssTextWidth(RingSpec.UNIT, unitStyle),
                style = unitStyle, color = Bt.colors.inkFaint, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible,
            )
        }
    }
}

/** `.bt-ring-text`: a one-column grid of the label over the value, as wide as the wider of the two. */
@Composable
private fun RingText(size: RingGaugeSize, label: String?, value: String?) {
    val labelStyle = Bt.type.code.merge(
        TextStyle(fontSize = RingSpec.LabelFontSize, lineHeight = RingSpec.LabelLineHeight, letterSpacing = RingSpec.LABEL_TRACKING_EM.em),
    )
    val (vs, vl) = RingSpec.valueSize(size)
    val valueStyle = Bt.type.data.merge(TextStyle(fontSize = vs, lineHeight = vl)).forValue()
    // aria-hidden: the meter already carries the label and the value.
    Column(Modifier.btProbe("bt-ring-text").width(IntrinsicSize.Max).clearAndSetSemantics { }) {
        if (label != null) {
            val upper = label.uppercase() // text-transform: uppercase
            Box(Modifier.btProbe("bt-ring-label").fillMaxWidth()) {
                BtText(
                    upper, Modifier.btCssTextWidth(upper, labelStyle),
                    style = labelStyle, color = Bt.colors.inkMuted, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible,
                )
            }
        }
        if (value != null) {
            Box(Modifier.btProbe("bt-ring-value").fillMaxWidth()) {
                BtText(
                    value, Modifier.btCssTextWidth(value, valueStyle),
                    style = valueStyle, color = Bt.colors.ink, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible,
                )
            }
        }
    }
}
