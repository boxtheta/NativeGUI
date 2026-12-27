package org.boxtheta.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.btCssLineBox
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.forValue
import org.boxtheta.ui.components.primitives.rememberBtCssStrut
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtMotion
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.btTween
import org.boxtheta.ui.theme.btUppercase
import org.boxtheta.ui.theme.rememberBtAnimationClock
import kotlin.math.floor
import kotlin.math.roundToInt

/** ProgressBar tones (`index.d.ts` ProgressBarProps.tone): the state colours; without a tone the bar is `signal`. */
public enum class ProgressTone { Nominal, Caution, Fault }

/** ProgressBar values bundle.css and bundle.js set without a token. */
internal object ProgressSpec {
    /** `.bt-progress-track { height: 6px; border: 1px solid }`: 8 px outside. */
    val TrackHeight = 6.dp
    /** `.bt-progress-head { gap: var(--space-2); font-size: 12px }`, `.bt-progress-label { font-size: 11px; letter-spacing: .08em }`. */
    val HeadGap = BtSpace.space2
    val HeadFontSize = 12.sp
    val LabelFontSize = 11.sp
    const val LABEL_TRACKING_EM = 0.08f
    /** bundle.js: `p.max || 100`. */
    const val DEFAULT_MAX = 100f

    /** `.bt-progress-ind .bt-progress-fill { width: 30%; animation: bt-slide 1.2s linear infinite }`. */
    const val IND_WIDTH_FRACTION = 0.3f
    const val SLIDE_PERIOD_MILLIS = 1200
    /** `@keyframes bt-slide { from { translateX(-100%) } to { translateX(340%) } }`, in widths of the fill. */
    const val SLIDE_FROM = -1f
    const val SLIDE_TO = 3.4f
    /** Reduced motion: `.bt-progress-ind .bt-progress-fill { animation: none; width: 100%; opacity: .4 }`. */
    const val REDUCED_IND_ALPHA = 0.4f

    /** The indeterminate fill's offset, in fill widths, [elapsedMillis] into the slide (linear). */
    fun slide(elapsedMillis: Long): Float {
        val t = (elapsedMillis % SLIDE_PERIOD_MILLIS) / SLIDE_PERIOD_MILLIS.toFloat()
        return SLIDE_FROM + (SLIDE_TO - SLIDE_FROM) * t
    }

    /** bundle.js: the share of [max], clamped to 0–100. */
    fun percent(value: Float, max: Float): Float = (value / max * 100f).coerceIn(0f, 100f)

    /** bundle.js: `(Math.round(pct * 10) / 10) + ' %'`, as JavaScript prints the number ("67 %", "71.5 %"). */
    fun defaultValueText(percent: Float): String {
        val r = (percent * 10f).roundToInt() / 10.0
        return if (r == floor(r)) "${r.toLong()} %" else "$r %"
    }
}

/**
 * Progress of a task with a known end (`.bt-progress`): a square 6 px track on `surface-sunken` filled to
 * [value] of [max], under a head with the [label] (uppercase, `ink-muted`; also the accessible name) and the
 * value, [valueText] or else the percentage. Without [value] it is indeterminate: a block slides along the track,
 * or, under reduced motion, the track is filled at 40 %. [tone] colours the fill with a state; by default it is
 * `signal`. Value changes move the fill over `duration-base`, linearly (at once under reduced motion). It fills
 * its container's width.
 */
@Composable
public fun ProgressBar(
    value: Float? = null,
    modifier: Modifier = Modifier,
    max: Float = ProgressSpec.DEFAULT_MAX,
    label: String? = null,
    valueText: String? = null,
    tone: ProgressTone? = null,
) {
    require(max > 0f) { "max must be positive" }
    val c = Bt.colors
    val indeterminate = value == null
    val fillColor = when (tone) {
        null -> c.signal
        ProgressTone.Nominal -> c.nominal
        ProgressTone.Caution -> c.caution
        ProgressTone.Fault -> c.fault
    }
    val pct = if (value == null) 0f else ProgressSpec.percent(value, max)
    Column(
        modifier.btProbe("bt-progress").fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(BtSpace.space1),
    ) {
        if (label != null || !indeterminate) ProgressHead(label, if (indeterminate) null else valueText ?: ProgressSpec.defaultValueText(pct))
        Box(
            Modifier
                .btProbe("bt-progress-track")
                .fillMaxWidth()
                .height(ProgressSpec.TrackHeight + BtStroke.strokeHairline * 2)
                .background(c.surfaceSunken)
                .border(BtStroke.strokeHairline, c.line)
                .semantics {
                    // role="progressbar" with aria-label, aria-valuemin/-max/-now (only when determinate) and aria-valuetext.
                    if (label != null) contentDescription = label
                    if (valueText != null) stateDescription = valueText
                    progressBarRangeInfo = if (value == null) ProgressBarRangeInfo.Indeterminate
                    else ProgressBarRangeInfo(value.coerceIn(0f, max), 0f..max)
                }
                .padding(BtStroke.strokeHairline)
                .clipToBounds(), // overflow: hidden
        ) {
            if (indeterminate) IndeterminateFill(fillColor) else DeterminateFill(pct, fillColor)
        }
    }
}

/** `.bt-progress-head`: the label at the start, the value at the end, each with its own CSS `normal` line height. */
@Composable
private fun ProgressHead(label: String?, valueText: String?) {
    val c = Bt.colors
    val labelStyle = Bt.type.code.merge(
        TextStyle(fontSize = ProgressSpec.LabelFontSize, letterSpacing = ProgressSpec.LABEL_TRACKING_EM.em),
    ).copy(lineHeight = TextUnit.Unspecified)
    val valueStyle = Bt.type.data.merge(TextStyle(fontSize = ProgressSpec.HeadFontSize)).copy(lineHeight = TextUnit.Unspecified).forValue()
    // Each span is a flex item whose height is its font's `line-height: normal` (11 px → 14, 12 px → 16); the
    // shorter one is stretched to the taller (align-items: stretch), its text at the top.
    val labelLine = rememberBtCssStrut(labelStyle).lineHeight
    val valueLine = rememberBtCssStrut(valueStyle).lineHeight
    Row(
        Modifier.btProbe("bt-progress-head").fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(ProgressSpec.HeadGap),
    ) {
        val shown = btUppercase("label", label.orEmpty())
        BtText(
            shown,
            Modifier
                .btProbe("bt-progress-label")
                .fillMaxHeight()
                .wrapContentHeight(Alignment.Top)
                .btCssLineBox(labelLine.sp)
                .btCssTextWidth(shown, labelStyle)
                // The accessible text is the label as written (text-transform leaves it unchanged).
                .clearAndSetSemantics { if (label != null) text = AnnotatedString(label) },
            style = labelStyle,
            color = c.inkMuted,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
        )
        if (valueText != null) {
            Spacer(Modifier.weight(1f)) // justify-content: space-between
            BtText(
                valueText,
                Modifier.btProbe("bt-progress-value").btCssLineBox(valueLine.sp).btCssTextWidth(valueText, valueStyle),
                style = valueStyle,
                color = c.ink,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
            )
        }
    }
}

/** `.bt-progress-fill` at [percent] of the track, moving with `transition: width 160ms linear` (none under reduced motion). */
@Composable
private fun DeterminateFill(percent: Float, color: Color) {
    val fraction by animateFloatAsState(percent / 100f, btTween(BtMotion.durationBase), label = "progressFill")
    // The browser keeps the fractional width (279.97 px); here it is rounded to the nearest device pixel.
    Box(Modifier.btProbe("bt-progress-fill").fillMaxHeight().fillMaxWidth(fraction).background(color))
}

/** The indeterminate `.bt-progress-fill`: 30 % of the track sliding across it, or the whole track at 40 % under reduced motion. */
@Composable
private fun IndeterminateFill(color: Color) {
    val reduced = Bt.reducedMotion
    val clock = rememberBtAnimationClock(running = !reduced)
    Box(
        Modifier
            .fillMaxHeight()
            .fillMaxWidth(if (reduced) 1f else ProgressSpec.IND_WIDTH_FRACTION)
            .layout { measurable, constraints ->
                val p = measurable.measure(constraints)
                layout(p.width, p.height) {
                    // translateX(n%) moves by the fill's own width; read in placement so each frame only re-places.
                    val dx = if (reduced) 0 else (ProgressSpec.slide(clock.value) * p.width).roundToInt()
                    p.placeRelative(dx, 0)
                }
            }
            .btProbe("bt-progress-fill") // after the shift: the browser's box includes the transform
            .background(color.copy(alpha = if (reduced) ProgressSpec.REDUCED_IND_ALPHA * color.alpha else color.alpha)),
    )
}
