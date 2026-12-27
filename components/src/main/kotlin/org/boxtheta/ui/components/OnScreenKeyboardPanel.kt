package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.password
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.FieldBox
import org.boxtheta.ui.components.primitives.FieldFrame
import org.boxtheta.ui.components.primitives.InDirection
import org.boxtheta.ui.components.primitives.LocalFieldMaxWidth
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.forValue
import org.boxtheta.ui.components.primitives.valueDirection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText
import java.math.BigDecimal

// On-screen keyboards, part 3 of 4: the editor panels, a keyboard with its own input box, Cancel and confirm.

/** Editor panel values without a token, and their fixed texts. */
public object OnScreenKeyboardPanelSpec {
    /** Default width of [NumericKeypadPanel]: four keys of about 80 dp. */
    public val NumericWidth: Dp = 360.dp

    /** Default width of [TextKeyboardPanel]: eleven keys of at least 48 dp plus wide keys. */
    public val TextWidth: Dp = 720.dp

    /** Height of a multi-line input box: four 20 px lines of `data` plus padding. */
    public val MultiLineHeight: Dp = 96.dp

    public val NUMERIC_PROMPT: String get() = Texts.keyboard.numericPrompt
    public val TEXT_PROMPT: String get() = Texts.keyboard.textPrompt
    public val CANCEL: String get() = Texts.keyboard.cancelButton
    public val USE_VALUE: String get() = Texts.keyboard.useValueButton
    public val USE_TEXT: String get() = Texts.keyboard.useTextButton
}

/**
 * What a number entered on a [NumericKeypadPanel] must be: at least [min], at most [max], on the grid of [step]
 * from [min] (or 0), with at most [decimals] decimal places; [unit] is shown after the input; empty is allowed
 * unless [required] (it confirms as null). [prompt] is the line above the input.
 */
@Immutable
public data class NumericEntryOptions(
    val min: Double? = null,
    val max: Double? = null,
    val step: Double? = null,
    val decimals: Int? = null,
    val unit: String? = null,
    val required: Boolean = false,
    val prompt: String = OnScreenKeyboardPanelSpec.NUMERIC_PROMPT,
) {
    init {
        require(step == null || step > 0.0) { "step must be positive, was $step" }
        require(decimals == null || decimals >= 0) { "decimals must not be negative, was $decimals" }
    }
}

/**
 * How text is entered on a [TextKeyboardPanel]: at most [maxLength] characters (with an `n / max` count),
 * masked when [password], one line (Enter confirms) or several ([singleLine] false: Enter types a line break).
 * A password has a Show / Hide key and, with [revealLastCharacter], shows the character just typed for
 * [OnScreenKeyboardSpec.REVEAL_LAST_CHARACTER_MS] before masking it; set it false where screens are watched
 * over the operator's shoulder.
 */
@Immutable
public data class TextEntryOptions(
    val maxLength: Int? = null,
    val password: Boolean = false,
    val singleLine: Boolean = true,
    val prompt: String = OnScreenKeyboardPanelSpec.TEXT_PROMPT,
    val revealLastCharacter: Boolean = true,
)

/**
 * Where [next] is [old] with one character (one code point, not a control character) typed at the caret,
 * replacing the selection, and the caret just after it: that character's range in [next]. Null for any other
 * edit (deleting, moving the caret, pasting or inserting several characters).
 */
internal fun typedCharacter(old: TextFieldValue, next: TextFieldValue): TextRange? {
    val start = old.selection.min
    val end = old.selection.max
    val added = next.text.length - (old.text.length - (end - start))
    if (added !in 1..2 || next.selection != TextRange(start + added)) return null
    if (!next.text.regionMatches(0, old.text, 0, start)) return null
    if (!next.text.regionMatches(start + added, old.text, end, old.text.length - end)) return null
    val typed = next.text.substring(start, start + added)
    if (typed.codePointCount(0, typed.length) != 1 || typed.codePointAt(0).let(Character::isISOControl)) return null
    return TextRange(start, start + added)
}

/**
 * Masks every character with [mask], as [PasswordVisualTransformation] does, except those in [revealed], drawn
 * in clear. One character out for each character in, so offsets map one to one and caret and selection are
 * unchanged.
 */
internal data class RevealCharacterTransformation(val revealed: TextRange, val mask: Char = '\u2022') : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val s = text.text
        val out = CharArray(s.length) { i -> if (i >= revealed.min && i < revealed.max) s[i] else mask }
        return TransformedText(AnnotatedString(String(out)), OffsetMapping.Identity)
    }
}

/** A character shown in clear for a moment; a new one is a new object, so its timer starts again. */
private class Reveal(val range: TextRange)

/** The result of checking a number's text against [NumericEntryOptions]. */
internal sealed interface NumericCheck {
    data class Valid(val value: Double?) : NumericCheck
    data class Invalid(val message: String) : NumericCheck
}

/** [text] checked against [o]: a number (scientific notation accepted: 1.2e-3, -4E+6) within its limits. */
internal fun checkNumber(text: String, o: NumericEntryOptions): NumericCheck {
    if (text.isEmpty()) return if (o.required) NumericCheck.Invalid(Texts.keyboard.error.noValue) else NumericCheck.Valid(null)
    val v = parseNumber(text) ?: return NumericCheck.Invalid(Texts.keyboard.error.notANumber)
    val d = runCatching { BigDecimal(text) }.getOrNull() ?: return NumericCheck.Invalid(Texts.keyboard.error.notANumber)
    val unit = o.unit?.let { " $it" }.orEmpty()
    if (o.min != null && v < o.min) return NumericCheck.Invalid(Texts.keyboard.error.atLeast(min = formatNumber(o.min) + unit))
    if (o.max != null && v > o.max) return NumericCheck.Invalid(Texts.keyboard.error.atMost(max = formatNumber(o.max) + unit))
    if (o.decimals != null && d.stripTrailingZeros().scale() > o.decimals) {
        return NumericCheck.Invalid(if (o.decimals == 0) Texts.keyboard.error.wholeNumbersOnly else Texts.keyboard.error.atMostDecimals(o.decimals))
    }
    if (o.step != null) {
        val base = BigDecimal.valueOf(o.min ?: 0.0)
        if (d.subtract(base).remainder(BigDecimal.valueOf(o.step)).signum() != 0) {
            return NumericCheck.Invalid(Texts.keyboard.error.steps(step = formatNumber(o.step), base = formatNumber(o.min ?: 0.0)))
        }
    }
    return NumericCheck.Valid(v)
}

/** The hint under a numeric input: its range, step and decimals, or null when there are none. */
internal fun numericHint(o: NumericEntryOptions): String? {
    val unit = o.unit?.let { " $it" }.orEmpty()
    val parts = buildList {
        when {
            o.min != null && o.max != null -> add(Texts.keyboard.hint.fromTo(min = formatNumber(o.min), max = formatNumber(o.max) + unit))
            o.min != null -> add(Texts.keyboard.hint.atLeast(min = formatNumber(o.min) + unit))
            o.max != null -> add(Texts.keyboard.hint.atMost(max = formatNumber(o.max) + unit))
        }
        if (o.step != null) add(Texts.keyboard.hint.step(step = formatNumber(o.step)))
        if (o.decimals != null) add(if (o.decimals == 0) Texts.keyboard.hint.wholeNumbers else Texts.keyboard.hint.decimals(o.decimals))
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

/** The characters a number's text may hold (typed on a hardware keyboard into the input box). */
private fun isNumberChar(ch: Char) = ch in '0'..'9' || ch == '.' || ch == '-' || ch == '+' || ch == 'e' || ch == 'E'

/**
 * Masks a password. BasicTextField turns copy and cut off only for this class; that is safe with
 * [RevealCharacterTransformation] too, because a character is shown only while the selection is collapsed (any
 * selection change masks it).
 */
private val PasswordTransformation = PasswordVisualTransformation()

/** [text] with its whole text selected, so the first key replaces it (the reference pad's behaviour). */
private fun selectedAll(text: String) = TextFieldValue(text, TextRange(0, text.length))

/**
 * A numeric editor: a [title] (optional: a window shows it in its title bar), the prompt line, an input box
 * holding [value] with all of it selected (so the first key replaces it), the [layout]'s keys, and Cancel and
 * "Use value". The text is checked against [options] as it changes; an invalid value is flagged under the input
 * and "Use value" is disabled. [onConfirm] gets the number (null when empty is allowed and the box is empty);
 * [onCancel] runs on Cancel or Esc. The input box also takes a hardware keyboard: Enter confirms, Esc cancels.
 * With [autoFocus] the input box takes focus when shown (the windows do). [title] also names the input box for
 * assistive technology; [showTitle] false leaves it out of the panel (a window shows it in its title bar).
 * [keyboardState] holds the keys' layer. Usable in any container.
 */
@Composable
public fun NumericKeypadPanel(
    value: Double?,
    onConfirm: (Double?) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    options: NumericEntryOptions = NumericEntryOptions(),
    layout: KeyboardLayout = KeyboardLayouts.Numeric,
    autoFocus: Boolean = false,
    showTitle: Boolean = true,
    keyboardState: KeyboardState = rememberKeyboardState(layout),
) {
    var field by remember(value) { mutableStateOf(selectedAll(formatNumber(value))) }
    val check = checkNumber(field.text, options)
    val error = (check as? NumericCheck.Invalid)?.message
    fun confirm() {
        (check as? NumericCheck.Valid)?.let { onConfirm(it.value) }
    }
    EntryPanel(
        modifier = modifier.width(OnScreenKeyboardPanelSpec.NumericWidth).btProbe("bt-osk-panel"),
        title = title,
        showTitle = showTitle,
        prompt = options.prompt,
        field = field,
        onFieldChange = { next -> field = if (next.text.all(::isNumberChar)) next else field },
        textStyle = Bt.type.dataLg,
        singleLine = true,
        visualTransformation = VisualTransformation.None,
        masked = false,
        onBlur = {},
        unit = options.unit,
        hint = numericHint(options),
        error = error,
        confirmLabel = OnScreenKeyboardPanelSpec.USE_VALUE,
        canConfirm = check is NumericCheck.Valid,
        onConfirm = ::confirm,
        onCancel = onCancel,
        autoFocus = autoFocus,
    ) {
        NumericKeypad(
            onKey = { a ->
                when (a) {
                    KeyboardAction.Enter -> confirm()
                    else -> field = field.applyKeyboardAction(a)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            layout = layout,
            state = keyboardState,
        )
    }
}

/**
 * A text editor: a [title] (optional, as on [NumericKeypadPanel]), the prompt line, an input box holding
 * [value] with all of it selected, the [layout]'s keys, and Cancel and "Use text". [options] sets the length
 * limit, password masking and single or multiple lines: on one line Enter confirms; on several it types a line
 * break (Ctrl or Cmd + Enter on a hardware keyboard confirms). Cancel and Esc cancel. [onConfirm] gets the text.
 * [keyboardState] holds the keyboard's layer and Shift.
 *
 * A password ([TextEntryOptions.password]) starts masked each time the panel is shown; the Show / Hide key at
 * the end of the bottom row shows it and masks it again. While masked, a character just typed (on the keys or a
 * hardware keyboard) is shown in clear for [OnScreenKeyboardSpec.REVEAL_LAST_CHARACTER_MS], unless
 * [TextEntryOptions.revealLastCharacter] is false. Only the latest character is ever shown, and any other edit,
 * a caret move, Show / Hide, confirm, cancel or the input box losing focus masks it at once; pasted or longer
 * inserts are never shown.
 */
@Composable
public fun TextKeyboardPanel(
    value: String,
    onConfirm: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    options: TextEntryOptions = TextEntryOptions(),
    layout: KeyboardLayout = KeyboardLayouts.Qwerty,
    autoFocus: Boolean = false,
    showTitle: Boolean = true,
    keyboardState: KeyboardState = rememberKeyboardState(layout),
) {
    val direction = LocalLayoutDirection.current
    val max = options.maxLength
    var field by remember(value) { mutableStateOf(selectedAll(if (max != null) value.take(max) else value)) }
    var masked by remember(value) { mutableStateOf(true) }
    var reveal by remember(value) { mutableStateOf<Reveal?>(null) }
    val hidden = options.password && masked
    fun edit(next: TextFieldValue) {
        if (next.text == field.text && next.selection == field.selection) {
            field = next // the same edit state (e.g. a composition change): the reveal stays
            return
        }
        val revealing = options.password && masked && options.revealLastCharacter
        reveal = if (revealing) typedCharacter(field, next)?.let(::Reveal) else null
        field = next
    }
    fun confirm() {
        reveal = null
        onConfirm(field.text)
    }
    fun cancel() {
        reveal = null
        onCancel()
    }
    // Timed on the frame clock, not wall time, so tests and the headless renderer drive it.
    LaunchedEffect(reveal) {
        val r = reveal ?: return@LaunchedEffect
        val start = withFrameMillis { it }
        while (withFrameMillis { it } - start < OnScreenKeyboardSpec.REVEAL_LAST_CHARACTER_MS) Unit
        if (reveal === r) reveal = null
    }
    val shownReveal = reveal
    EntryPanel(
        modifier = modifier.width(OnScreenKeyboardPanelSpec.TextWidth).btProbe("bt-osk-panel"),
        title = title,
        showTitle = showTitle,
        prompt = options.prompt,
        field = field,
        onFieldChange = { next ->
            if (max == null || next.text.length <= max || next.text.length <= field.text.length) edit(next)
        },
        textStyle = if (options.singleLine) Bt.type.dataLg else Bt.type.data,
        singleLine = options.singleLine,
        visualTransformation = when {
            !hidden -> VisualTransformation.None
            shownReveal != null -> RevealCharacterTransformation(shownReveal.range)
            else -> PasswordTransformation
        },
        masked = hidden,
        onBlur = { reveal = null },
        unit = null,
        hint = max?.let { "${field.text.length} / $it" },
        error = null,
        confirmLabel = OnScreenKeyboardPanelSpec.USE_TEXT,
        canConfirm = true,
        onConfirm = ::confirm,
        onCancel = ::cancel,
        autoFocus = autoFocus,
    ) {
        TextKeyboard(
            onKey = { a ->
                when (a) {
                    KeyboardAction.Enter -> if (options.singleLine) confirm() else edit(field.applyKeyboardAction(KeyboardAction.Insert("\n"), max))
                    KeyboardAction.ToggleMask -> {
                        reveal = null
                        masked = !masked
                    }
                    else -> {
                        if (a !is KeyboardAction.Insert) reveal = null // also a caret key with nowhere to go
                        // ◀ and ▶ go to where they point, also in a Hebrew text, whose characters follow each other to the left.
                        val turned = a is KeyboardAction.MoveCaret && valueDirection(field.text, direction) == LayoutDirection.Rtl
                        edit(field.applyKeyboardAction(if (turned) KeyboardAction.MoveCaret(-a.delta) else a, max))
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            layout = layout,
            state = keyboardState,
            masked = if (options.password) masked else null,
        )
    }
}

/** The frame both panels share: title, prompt, input box with hint or error, [keys], then Cancel and confirm. */
@Composable
private fun EntryPanel(
    modifier: Modifier,
    title: String?,
    showTitle: Boolean,
    prompt: String,
    field: TextFieldValue,
    onFieldChange: (TextFieldValue) -> Unit,
    textStyle: TextStyle,
    singleLine: Boolean,
    visualTransformation: VisualTransformation,
    masked: Boolean,
    onBlur: () -> Unit,
    unit: String?,
    hint: String?,
    error: String?,
    confirmLabel: String,
    canConfirm: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    autoFocus: Boolean,
    keys: @Composable () -> Unit,
) {
    val c = Bt.colors
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val currentOnBlur by rememberUpdatedState(onBlur)
    val focusRequester = remember { FocusRequester() }
    if (autoFocus) LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val style = textStyle.merge(TextStyle(color = c.ink)).forValue(field.text)
    val layout = LocalLayoutDirection.current
    val direction = valueDirection(field.text, layout)
    Column(
        modifier
            .background(c.surface)
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.Escape -> { onCancel(); true }
                    Key.Enter, Key.NumPadEnter -> if (singleLine || e.isCtrlPressed || e.isMetaPressed) {
                        if (canConfirm) onConfirm()
                        true
                    } else {
                        false
                    }
                    else -> false
                }
            }
            .padding(BtSpace.space4),
        verticalArrangement = Arrangement.spacedBy(BtSpace.space3),
    ) {
        if (title != null && showTitle) BtText(title, style = Bt.type.h3, color = c.ink, maxLines = 1)
        BtText(prompt, style = Bt.type.bodySm, color = c.inkMuted)
        CompositionLocalProvider(LocalFieldMaxWidth provides Dp.Unspecified) {
            // The error in the hint's place, unlike in a field: a line more would push the keys from under the finger,
            // and the buttons out of a window that was sized to the panel when it opened.
            FieldFrame(null, Modifier.fillMaxWidth(), hint = hint.takeIf { error == null }, error = error) {
                FieldBox(focused = focused, error = error != null, unit = unit) {
                    CompositionLocalProvider(LocalTextSelectionColors provides btTextSelectionColors()) {
                        InDirection(direction) {
                            BasicTextField(
                                value = field,
                                onValueChange = onFieldChange,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(if (singleLine) OnScreenKeyboardSpec.KeyHeight else OnScreenKeyboardPanelSpec.MultiLineHeight)
                                    .focusRequester(focusRequester)
                                    .onFocusChanged { if (!it.isFocused) currentOnBlur() }
                                    .btProbe("bt-osk-input")
                                    .semantics {
                                        contentDescription = title ?: prompt
                                        // Also while one character is shown, which is not a
                                        // PasswordVisualTransformation.
                                        if (masked) password()
                                    },
                                textStyle = style,
                                singleLine = singleLine,
                                visualTransformation = visualTransformation,
                                interactionSource = source,
                                cursorBrush = SolidColor(c.ink),
                                decorationBox = { inner ->
                                    InDirection(layout) {
                                        Box(
                                            Modifier.padding(horizontal = BtSpace.space3, vertical = if (singleLine) 0.dp else BtSpace.space2),
                                            contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
                                        ) { InDirection(direction, inner) }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
        keys()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(BtSpace.space2, Alignment.End)) {
            Button(OnScreenKeyboardPanelSpec.CANCEL, onCancel, size = ButtonSize.Lg)
            Button(confirmLabel, onConfirm, variant = ButtonVariant.Primary, size = ButtonSize.Lg, enabled = canConfirm)
        }
    }
}
