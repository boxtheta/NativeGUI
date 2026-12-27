package org.boxtheta.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.awtRole
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.components.primitives.FieldBox
import org.boxtheta.ui.components.primitives.FieldFrame
import org.boxtheta.ui.components.primitives.InDirection
import org.boxtheta.ui.components.primitives.LocalFieldMaxWidth
import org.boxtheta.ui.components.primitives.Glyph
import org.boxtheta.ui.components.primitives.btCssTextAdvance
import org.boxtheta.ui.components.primitives.btIntrinsicWidth
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.forValue
import org.boxtheta.ui.components.primitives.startOffset
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.animateBtColor
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import javax.accessibility.AccessibleRole
import kotlin.math.ceil

/** NumberField geometry without a token (bundle.css `.bt-numfield*`, `.bt-field-input`). */
private object NumberFieldSpec {
    /** `.bt-field-input { height: 34px }`. */
    val InputHeight = 34.dp

    /** The browser's default `<input size=20>`: 20 characters wide. */
    const val DEFAULT_SIZE = 20

    /**
     * Blink widens a text input by its font's maximum character width minus its average one: 6px for JetBrains
     * Mono at 14px (the TextField capture: 174px for 20 characters of 8.4px).
     */
    val MaxCharCorrection = 6.dp

    /** `.bt-numfield-step { width: 28px; height: 34px }` (border-box, its 1px `line` border on the left included). */
    val StepWidth = 28.dp
    val StepHeight = 34.dp

    /** bundle.js: the step buttons' `aria-label`s. */
    val DECREASE_LABEL: String get() = Texts.controls.numberField.decreaseButton
    val INCREASE_LABEL: String get() = Texts.controls.numberField.increaseButton

    /** What a native number input lets the reader type: digits, sign, decimal point and exponent. */
    fun isAllowed(ch: Char): Boolean = ch in '0'..'9' || ch == '.' || ch == '-' || ch == '+' || ch == 'e' || ch == 'E'
}

/**
 * A field for one number, with its [unit] and step buttons: mono, tabular figures, right-aligned so digits line
 * up down a form (in a right-to-left layout too), the unit after the value in `ink-faint`.
 *
 * The value is controlled with [value] and [onChange]; uncontrolled from [defaultValue] when [value] is null.
 * [onChange] reports a number, or null when the field is empty or its text is not a number. − and + (and ↑ and
 * ↓ from the keyboard) step by [step] from [min] (or 0) and keep within [min] and [max], as a native
 * `type="number"` input does: a value off the step grid goes to the next grid value in that direction, and an
 * empty field steps from 0. The buttons are not Tab stops; a click on one leaves focus in the field. Typing is
 * not clamped: report a value outside the range with [error]. Only number characters can be typed; text that
 * is still not a number when the field loses focus is cleared. [enabled] false disables the buttons too;
 * [readOnly] keeps the value from changing by keyboard or buttons.
 *
 * Without both [min] and [max] the input is the browser's default 20 characters wide; with both, it is as wide
 * as the longer of them (with [step]'s decimals), as Blink sizes a number input.
 *
 * Under an [OnScreenKeyboardProvider] a tap opens the numeric keyboard window, which checks the value against
 * [min], [max] and [required] before it can be used. [maxWidth] caps the field's width (default [LocalFieldMaxWidth], 320 dp outside a Toolbar; `Dp.Unspecified` or `Dp.Infinity`: as wide as the parent allows).
 */
@OptIn(ExperimentalComposeUiApi::class) // awtRole
@Composable
public fun NumberField(
    label: String,
    modifier: Modifier = Modifier,
    value: Double? = null,
    onChange: (Double?) -> Unit = {},
    defaultValue: Double? = null,
    min: Double? = null,
    max: Double? = null,
    step: Double = 1.0,
    unit: String? = null,
    hint: String? = null,
    error: String? = null,
    required: Boolean = false,
    placeholder: String? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    interactionSource: MutableInteractionSource? = null,
    decreaseInteractionSource: MutableInteractionSource? = null,
    increaseInteractionSource: MutableInteractionSource? = null,
    maxWidth: Dp = LocalFieldMaxWidth.current,
) {
    require(step > 0.0) { "step must be positive, was $step" }
    val c = Bt.colors
    var inner by remember { mutableStateOf(defaultValue) }
    val current = value ?: inner
    var text by remember { mutableStateOf(formatNumber(current).let { TextFieldValue(it, TextRange(it.length)) }) }
    // Follow the owner: a new controlled value replaces the text unless the text already says it ("5.0" for 5).
    val seen = remember { arrayOf(value) }
    if (value != seen[0]) {
        seen[0] = value
        if (value != null && parseNumber(text.text) != value) text = formatNumber(value).let { TextFieldValue(it, TextRange(it.length)) }
    }

    fun commit(n: Double?) {
        val before = current
        inner = n // also when controlled, so an owner that hands back null shows what the reader left
        if (n != before) onChange(n)
    }

    fun stepBy(direction: Int) {
        if (!enabled || readOnly) return
        val next = stepNumber(parseNumber(text.text), direction, min, max, step) ?: return
        val s = formatNumber(next)
        text = TextFieldValue(s, TextRange(s.length))
        commit(next)
    }

    val source = interactionSource ?: remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    LaunchedEffect(focused) {
        // Leaving the field with text that is not a number: clear it (its value is already null).
        if (!focused && text.text.isNotEmpty() && parseNumber(text.text) == null) text = TextFieldValue("")
    }
    val focusRequester = remember { FocusRequester() }
    val layout = LocalLayoutDirection.current
    // A number runs from left to right in any layout, and its last digit is at the right.
    val textStyle = Bt.type.data.merge(TextStyle(color = c.ink, textAlign = TextAlign.Right, textDirection = TextDirection.Ltr))
    val inputWidth = rememberNumberInputWidth(min, max, step, Bt.type.data)

    FieldFrame(label, modifier, hint = hint, error = error, required = required, enabled = enabled, maxWidth = maxWidth) {
        FieldBox(
            focused = focused && enabled,
            error = error != null,
            unit = unit,
            trailing = {
                StepButton(BtGlyphs.MINUS, NumberFieldSpec.DECREASE_LABEL, enabled, decreaseInteractionSource) { stepBy(-1); focusRequester.requestFocus() }
                StepButton(BtGlyphs.PLUS, NumberFieldSpec.INCREASE_LABEL, enabled, increaseInteractionSource) { stepBy(1); focusRequester.requestFocus() }
            },
        ) {
            CompositionLocalProvider(LocalTextSelectionColors provides btTextSelectionColors()) {
                InDirection(LayoutDirection.Ltr) {
                    BasicTextField(
                        value = text,
                        onValueChange = { next ->
                            val clean = if (next.text.all(NumberFieldSpec::isAllowed)) next else next.filtered()
                            text = clean
                            commit(parseNumber(clean.text))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minWidth = inputWidth)
                            .btIntrinsicWidth(inputWidth)
                            .height(NumberFieldSpec.InputHeight)
                            .btProbe("bt-field-input")
                            .focusRequester(focusRequester)
                            .pointerHoverIcon(PointerIcon.Text)
                            .onScreenKeyboardTap(enabled && !readOnly) {
                                OnScreenKeyboardRequest.Numeric(label, parseNumber(text.text), NumericEntryOptions(min = min, max = max, unit = unit, required = required)) { n ->
                                    val s = formatNumber(n)
                                    text = TextFieldValue(s, TextRange(s.length))
                                    commit(n)
                                }
                            }
                            .onPreviewKeyEvent { e ->
                                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (e.key) {
                                    Key.DirectionUp -> { stepBy(1); true }
                                    Key.DirectionDown -> { stepBy(-1); true }
                                    else -> false
                                }
                            }
                            .semantics {
                                contentDescription = if (unit != null) "$label, $unit" else label
                                awtRole = AccessibleRole.SPIN_BOX
                                val lo = min?.toFloat() ?: -Float.MAX_VALUE
                                val hi = max?.toFloat() ?: Float.MAX_VALUE
                                progressBarRangeInfo = ProgressBarRangeInfo((current?.toFloat() ?: lo.coerceAtLeast(0f).coerceAtMost(hi)), lo..hi)
                                if (enabled && !readOnly) {
                                    setProgress { target ->
                                        val n = target.toDouble()
                                        val s = formatNumber(n)
                                        text = TextFieldValue(s, TextRange(s.length))
                                        commit(n)
                                        true
                                    }
                                }
                                if (error != null) error(error)
                            },
                        enabled = enabled,
                        readOnly = readOnly,
                        textStyle = textStyle,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        interactionSource = source,
                        cursorBrush = SolidColor(c.ink),
                        decorationBox = { field ->
                            Box(
                                Modifier.padding(horizontal = BtSpace.space3),
                                contentAlignment = AbsoluteAlignment.CenterRight,
                            ) {
                                if (text.text.isEmpty() && placeholder != null) {
                                    BtText(placeholder, style = textStyle.forValue(placeholder, layout), color = c.inkFaint, maxLines = 1)
                                }
                                field()
                            }
                        },
                    )
                }
            }
        }
    }
}

/**
 * `.bt-numfield-step`: 28 × 34, a 1px `line` rule at the start, [glyph] in 14px mono `ink-muted`; on hover
 * `surface-raised` and `ink` (80 ms). Not focusable (`tabIndex: -1`); a button named [label] for assistive technology.
 */
@Composable
private fun RowScope.StepButton(glyph: String, label: String, enabled: Boolean, interactionSource: MutableInteractionSource?, onClick: () -> Unit) {
    val c = Bt.colors
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val hot = hovered && enabled
    val bg by animateBtColor(if (hot) c.surfaceRaised else c.surfaceRaised.copy(alpha = 0f))
    val fg by animateBtColor(if (hot) c.ink else c.inkMuted)
    val line = c.line
    Box(
        Modifier
            .btProbe("bt-numfield-step")
            .width(NumberFieldSpec.StepWidth)
            .height(NumberFieldSpec.StepHeight)
            .drawBehind {
                drawRect(bg)
                val w = BtStroke.strokeHairline.toPx()
                drawRect(line, startOffset(0f, w), Size(w, size.height))
            }
            .pointerHoverIcon(PointerIcon.Hand)
            // before clickable, so its focus semantics go too: the button is not focusable
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                if (enabled) onClick { onClick(); true } else disabled()
            }
            .focusProperties { canFocus = false }
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(start = BtStroke.strokeHairline),
        contentAlignment = Alignment.Center,
    ) {
        Glyph(glyph, color = fg, fontSize = Bt.type.data.fontSize)
    }
}

/** The input's width: [NumberFieldSpec.DEFAULT_SIZE] characters, or as many as [min] or [max] needs when both are set. */
@Composable
private fun rememberNumberInputWidth(min: Double?, max: Double?, step: Double, style: TextStyle): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(min, max, step, style, density, measurer) {
        val chars = numberInputSize(min, max, step)
        val advance = btCssTextAdvance(measurer, "0", style, density) / density.density // one tabular digit, in dp
        // less a hair: 20 × 8.4 must stay 168 when the measured advance carries float noise (8.4000001)
        (ceil(chars * advance - 0.01f) + NumberFieldSpec.MaxCharCorrection.value + 2 * BtSpace.space3.value).dp
    }
}

/**
 * The number of characters Blink sizes a number input for: with both [min] and [max], the longer of the two
 * written with [step]'s decimals (sign included); otherwise the default `size` of 20.
 */
internal fun numberInputSize(min: Double?, max: Double?, step: Double): Int {
    if (min == null || max == null) return NumberFieldSpec.DEFAULT_SIZE
    val decimals = BigDecimal.valueOf(step).stripTrailingZeros().scale().coerceAtLeast(0)
    fun size(v: Double): Int {
        val d = BigDecimal.valueOf(v).stripTrailingZeros()
        return d.setScale(maxOf(d.scale(), decimals, 0), RoundingMode.HALF_UP).toPlainString().length
    }
    return maxOf(size(min), size(max))
}

/** [value] as a number input shows it: plain decimal, no exponent, no trailing zeros ("50", "0.25", "-3"). Null is empty. */
internal fun formatNumber(value: Double?): String =
    if (value == null) "" else BigDecimal.valueOf(value).stripTrailingZeros().toPlainString().let { if (it == "-0") "0" else it }

private val NUMBER = Regex("""^[-+]?(\d+(\.\d*)?|\.\d+)([eE][-+]?\d+)?$""")

/** [text] as a number, or null when it is empty or not a finite number. */
internal fun parseNumber(text: String): Double? =
    if (!NUMBER.matches(text)) null else text.toDoubleOrNull()?.takeIf { it.isFinite() }

/**
 * One step of a native number input (`stepUp()`/`stepDown()`) in [direction] (+1 or −1) from [current] (empty
 * steps from 0), in decimal arithmetic: off the grid of [step] from [min] (or 0), go to the next grid value in
 * [direction]; on it, add [step]; then keep within [min] and the highest grid value up to [max]. Returns null
 * when nothing changes (already at the limit, or the result would move against [direction]).
 */
internal fun stepNumber(current: Double?, direction: Int, min: Double?, max: Double?, step: Double): Double? {
    val lo = min?.let(BigDecimal::valueOf)
    val hi = max?.let(BigDecimal::valueOf)
    if (lo != null && hi != null && lo > hi) return null
    val s = BigDecimal.valueOf(step)
    val base = lo ?: BigDecimal.ZERO
    val before = current?.let(BigDecimal::valueOf) ?: BigDecimal.ZERO
    val k = (before - base).divide(s, MathContext.DECIMAL128)
    val aligned = k.stripTrailingZeros().scale() <= 0
    var v = when {
        aligned -> before + s * BigDecimal(direction)
        direction > 0 -> base + s * (k.setScale(0, RoundingMode.FLOOR) + BigDecimal.ONE)
        else -> base + s * (k.setScale(0, RoundingMode.CEILING) - BigDecimal.ONE)
    }
    if (lo != null && v < lo) v = lo
    if (hi != null && v > hi) v = base + s * (hi - base).divide(s, MathContext.DECIMAL128).setScale(0, RoundingMode.FLOOR)
    if ((direction > 0 && v < before) || (direction < 0 && v > before)) return null
    val result = v.toDouble()
    return if (current != null && result == current) null else result
}

/** [this] with every character a number input refuses removed; the caret keeps its place among the rest. */
private fun TextFieldValue.filtered(): TextFieldValue {
    val kept = text.filter(NumberFieldSpec::isAllowed)
    fun map(i: Int) = text.substring(0, i.coerceIn(0, text.length)).count(NumberFieldSpec::isAllowed)
    return TextFieldValue(kept, TextRange(map(selection.start), map(selection.end)))
}
