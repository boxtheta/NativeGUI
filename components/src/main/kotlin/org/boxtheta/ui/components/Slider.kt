package org.boxtheta.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.BtStates
import org.boxtheta.ui.components.primitives.FieldFrame
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.forValue
import org.boxtheta.ui.components.primitives.rememberBtCssStrut
import org.boxtheta.ui.components.primitives.rememberBtTextWidth
import org.boxtheta.ui.components.primitives.valueAndUnit
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSize
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.btFocusRing
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/** Slider geometry without a token (bundle.css `.bt-slider*`, the Chrome range input it styles). */
internal object SliderSpec {
    /** `.bt-slider-input { height: 20px }`; the thumb is as tall. */
    val InputHeight = 20.dp
    /** `::-webkit-slider-runnable-track { height: 4px }`, centred in the input. */
    val TrackHeight = 4.dp
    /** `::-webkit-slider-thumb { width: 12px; height: 20px }`. */
    val ThumbWidth = 12.dp
    /** The input's intrinsic width in the reference: Chrome's default `<input type=range>` is 129 px wide. */
    val InputWidth = 129.dp
    /** `.bt-slider-value { min-width: 5ch }`: five zero advances of the value's font. */
    const val VALUE_MIN_CH = "00000"
    /** Chrome's PageUp/PageDown step for a range input: a tenth of the range, at least one step. */
    const val BIG_STEP_FRACTION = 10.0
}

/**
 * The value of a range input with [min], [max] and [step] closest to [v], as the browser sanitises it: clamped
 * to the range, on the step grid from [min], never above the last step at or under [max]. The arithmetic is
 * decimal, so 0.1 steps stay 0.1 steps.
 */
internal fun sliderSnap(v: Double, min: Double, max: Double, step: Double): Double {
    val hi = max(min, max)
    val clamped = v.coerceIn(min, hi)
    if (step <= 0.0 || step.isNaN()) return clamped
    val lo = BigDecimal(min.toString())
    val st = BigDecimal(step.toString())
    val n = BigDecimal((clamped - min) / step).setScale(0, RoundingMode.HALF_UP)
    val last = BigDecimal(floor((hi - min) / step + 1e-9))
    return lo.add(st.multiply(n.min(last))).toDouble()
}

/**
 * A slider for choosing a value by feel within a range: a 4 px square track filled in `ink` up to the value, a
 * square thumb, and the value with its [unit] beside it in the `data` style (hide it with [showValue] false only
 * where the number is shown elsewhere). Controlled with [value] and [onChange]; uncontrolled from [defaultValue]
 * (else [min]) when [value] is null. Values are on the [step] grid from [min] within [min]..[max].
 *
 * Keys as a browser range input: ←/↓ one step down, →/↑ one step up, PageDown/PageUp a tenth of the range (at
 * least a step), Home/End the ends. A press on the track moves the thumb there; dragging follows the pointer.
 * [label], [hint], [error] and [required] frame it like every field; [enabled] false dims and locks it.
 */
@Composable
public fun Slider(
    label: String,
    modifier: Modifier = Modifier,
    value: Double? = null,
    onChange: (Double) -> Unit = {},
    defaultValue: Double? = null,
    min: Double = 0.0,
    max: Double = 100.0,
    step: Double = 1.0,
    unit: String? = null,
    showValue: Boolean = true,
    hint: String? = null,
    error: String? = null,
    required: Boolean = false,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
) {
    val c = Bt.colors
    val hi = max(min, max)
    var inner by remember { mutableStateOf(defaultValue ?: min) }
    val current = sliderSnap(value ?: inner, min, hi, step)
    val latest by rememberUpdatedState(current)
    val emit by rememberUpdatedState<(Double) -> Unit>({ next ->
        val v = sliderSnap(next, min, hi, step)
        if (v != latest) {
            if (value == null) inner = v
            onChange(v)
        }
    })
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val focus = remember { FocusRequester() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val fraction = if (hi > min) ((current - min) / (hi - min)).toFloat().coerceIn(0f, 1f) else 0f
    val text = jsNumber(current)
    val stepCount = if (step > 0.0 && hi > min) floor((hi - min) / step + 1e-9).toInt() else 0
    val bigStep = max(step, (hi - min) / SliderSpec.BIG_STEP_FRACTION)

    FieldFrame(label, modifier, hint = hint, error = error, required = required, enabled = enabled) {
        Row(
            Modifier.fillMaxWidth().height(BtSize.controlMd).btProbe("bt-slider"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(BtSpace.space3),
        ) {
            val ink = c.ink
            val rail = c.lineStrong
            val thumbFill = c.surface
            Box(
                Modifier
                    .weight(1f)
                    .defaultMinSize(minWidth = SliderSpec.InputWidth)
                    .height(SliderSpec.InputHeight)
                    .btProbe("bt-slider-input")
                    .btFocusRing(focused && enabled, BtRadius.radiusSm)
                    .alpha(if (enabled) 1f else BtStates.DISABLED_ALPHA) // .bt-slider-input:disabled, inside the field's own .4
                    .drawBehind { drawSlider(fraction, rtl, ink, rail, thumbFill) }
                    .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
                    .semantics {
                        contentDescription = label
                        stateDescription = if (unit != null) "$text $unit" else text
                        progressBarRangeInfo = ProgressBarRangeInfo(current.toFloat(), min.toFloat()..hi.toFloat(), (stepCount - 1).coerceAtLeast(0))
                        if (error != null) error(error)
                        if (enabled) {
                            setProgress { target -> emit(target.toDouble()); true }
                        } else {
                            disabled()
                        }
                    }
                    .focusRequester(focus)
                    .onKeyEvent { e ->
                        if (!enabled || e.type != KeyEventType.KeyDown || e.isCtrlPressed || e.isMetaPressed || e.isAltPressed) return@onKeyEvent false
                        val left = if (rtl) step else -step
                        val next = when (e.key) {
                            Key.DirectionLeft -> current + left
                            Key.DirectionRight -> current - left
                            Key.DirectionDown -> current - step
                            Key.DirectionUp -> current + step
                            Key.PageDown -> current - bigStep
                            Key.PageUp -> current + bigStep
                            Key.MoveHome -> min
                            Key.MoveEnd -> hi
                            else -> return@onKeyEvent false
                        }
                        emit(next)
                        true
                    }
                    .focusable(enabled, source)
                    .pointerInput(enabled, rtl) {
                        if (!enabled) return@pointerInput
                        // The thumb's centre travels from half a thumb inside one end to half a thumb inside the other.
                        fun valueAt(x: Float): Double {
                            val thumb = SliderSpec.ThumbWidth.toPx()
                            val travel = (size.width - thumb).coerceAtLeast(1f)
                            var f = ((x - thumb / 2f) / travel).coerceIn(0f, 1f)
                            if (rtl) f = 1f - f
                            return min + f * (hi - min)
                        }
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            runCatching { focus.requestFocus() }
                            emit(valueAt(down.position.x))
                            down.consume()
                            drag(down.id) { change ->
                                emit(valueAt(change.position.x))
                                change.consume()
                            }
                        }
                    },
            )
            if (showValue) SliderValue(text, unit)
        }
    }
}

/**
 * The track and thumb of `.bt-slider-input` in a box of the input's size: a 4 px rail across the full width,
 * `ink` up to [fraction] of it and `line-strong` after (the CSS gradient), and the 12×20 thumb (`surface`, 1px
 * `ink` border, `radius-sm`) at [fraction] of the travel, its position rounded to whole CSS px as the browser lays it out.
 */
private fun DrawScope.drawSlider(fraction: Float, rtl: Boolean, ink: Color, rail: Color, thumbFill: Color) {
    val w = size.width
    val trackH = SliderSpec.TrackHeight.toPx()
    val top = ((size.height - trackH) / 2f).roundToInt().toFloat()
    val fill = w * fraction
    if (rtl) {
        drawRect(rail, Offset(0f, top), Size(w - fill, trackH))
        drawRect(ink, Offset(w - fill, top), Size(fill, trackH))
    } else {
        drawRect(ink, Offset(0f, top), Size(fill, trackH))
        drawRect(rail, Offset(fill, top), Size(w - fill, trackH))
    }
    val thumbW = SliderSpec.ThumbWidth.toPx()
    val travel = (w - thumbW).coerceAtLeast(0f)
    // Chrome places the thumb on whole CSS px (152.4 → 152 at 1x and 2x alike), not on device pixels.
    val x = ((if (rtl) travel * (1f - fraction) else travel * fraction) / density).roundToInt() * density
    val r = BtRadius.radiusSm.toPx()
    val b = BtStroke.strokeHairline.toPx()
    drawRoundRect(thumbFill, Offset(x, 0f), Size(thumbW, size.height), CornerRadius(r))
    drawRoundRect(ink, Offset(x + b / 2f, b / 2f), Size(thumbW - b, size.height - b), CornerRadius(r - b / 2f), style = Stroke(b))
}

/**
 * `.bt-slider-value`: the value in `data` (mono 14/20, tabular figures), at least 5ch wide and right-aligned
 * (in either layout direction, as numbers are), then the unit after `space-1` in `ink-faint`. The unit's box is its
 * inline content area (the font's ascent + descent), as the browser reports the `<span>`.
 */
@Composable
private fun SliderValue(text: String, unit: String?) {
    val c = Bt.colors
    val style = Bt.type.data.forValue()
    val minWidth = rememberBtTextWidth(SliderSpec.VALUE_MIN_CH, style)
    Row(
        Modifier.btProbe("bt-slider-value").widthIn(min = minWidth).height(SliderSpec.InputHeight)
            .clearAndSetSemantics { }, // the input's state description carries the value (an <output> for the same input)
        horizontalArrangement = valueAndUnit(text, unit, BtSpace.space1, AbsoluteAlignment.Right),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BtText(text, Modifier.btCssTextWidth(text, style), style = style, color = c.ink, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
        if (unit != null) {
            val line = rememberBtCssStrut(style)
            val content = rememberBtCssStrut(style.copy(lineHeight = TextUnit.Unspecified))
            Box {
                BtText(unit, Modifier.btCssTextWidth(unit, style), style = style, color = c.inkFaint, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
                Box(
                    Modifier
                        .matchParentSize()
                        .padding(top = (line.above - content.above).coerceAtLeast(0f).dp, bottom = (line.below - content.below).coerceAtLeast(0f).dp)
                        .btProbe("bt-slider-unit"),
                )
            }
        }
    }
}
