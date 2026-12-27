package org.boxtheta.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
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

/** TextField geometry without a token (bundle.css `.bt-field-input`). */
private object TextFieldSpec {
    /** `.bt-field-input { height: 34px }`: the 36px box minus its two borders. */
    val InputHeight = 34.dp

    /**
     * The input's intrinsic width in the reference (`.bt-field-input` sets none, so the browser's default
     * `<input size=20>` applies: 174px of 14px mono plus `padding: 0 space-3`). `flex: 1` grows it when the
     * field is wider, and it shrinks when the field is narrower (`min-width: 0`).
     */
    val InputWidth = 198.dp

    /**
     * The browser draws an `<input>`'s text 1px inside its padding box (the inner editor's own inset), so the
     * value starts 14px from the box edge in the reference: 1px border + 12px padding + this.
     */
    val TextInset = 1.dp
}

/**
 * A key that submits a single-line field (`onSubmit` of TextField and SearchField): Enter, without Ctrl, Alt or
 * Meta, pressed down. The Enter that commits an input method's composition does not reach here: AWT gives it to
 * the input method (which consumes it), not to the window's key listeners.
 */
internal fun isSubmitKey(e: KeyEvent): Boolean =
    e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter) && !e.isCtrlPressed && !e.isAltPressed && !e.isMetaPressed

/** The colours of selected text in fields: `signal-soft` ground, `signal` handles. */
@Composable
internal fun btTextSelectionColors(): TextSelectionColors = TextSelectionColors(handleColor = Bt.colors.signal, backgroundColor = Bt.colors.signalSoft)

/**
 * A labelled single-line input: the value in mono with tabular figures on `surface-sunken`, with an optional
 * [unit] (always give one for physical quantities), [hint] and [error] (`fault` border, `■ ` prefix; under
 * the hint, which stays).
 * Controlled with [value] and [onChange]; uncontrolled from [defaultValue] when [value] is null ([onChange]
 * still reports every edit). [placeholder] shows in `ink-faint` while empty; [enabled] false dims the field
 * and blocks input, [readOnly] keeps it selectable. Under an [OnScreenKeyboardProvider] a tap opens the text
 * keyboard window.
 *
 * In a right-to-left layout the text stands at the right of the field and runs in the direction of its first letter,
 * from left to right when it has none or begins with a signed number or a slash: `-12.1` and `/work/a.csv` are shown as
 * they are typed. So it is in every field of one line and in a [Textarea] in the code face; one for words reads from the
 * right once it has a Hebrew or Arabic letter.
 *
 * [onSubmit] is called on Enter (not with Ctrl, Alt or Meta, and not while disabled), which the field then keeps:
 * use it to submit a form or dialog from its fields. Without it Enter is left as it was (the field does nothing
 * with it). [maxWidth] caps the field's width (default [LocalFieldMaxWidth], 320 dp outside a Toolbar;
 * `Dp.Unspecified` or `Dp.Infinity`: as wide as the parent allows).
 */
@Composable
public fun TextField(
    label: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    onChange: (String) -> Unit = {},
    defaultValue: String = "",
    unit: String? = null,
    hint: String? = null,
    error: String? = null,
    required: Boolean = false,
    placeholder: String? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    interactionSource: MutableInteractionSource? = null,
    onSubmit: (() -> Unit)? = null,
    maxWidth: Dp = LocalFieldMaxWidth.current,
) {
    var inner by remember { mutableStateOf(defaultValue) }
    val current = value ?: inner
    fun set(next: String) {
        if (value == null) inner = next
        onChange(next)
    }
    TextFieldImpl(
        label, modifier, current, onText = ::set, field = null, onField = {},
        unit, hint, error, required, placeholder, enabled, readOnly, interactionSource, onSubmit, maxWidth,
    )
}

/**
 * A [TextField] whose owner holds the text with its selection, e.g. to begin with the old name selected, so that
 * typing replaces it: `TextFieldValue(old, TextRange(0, old.length))`. (In the String form the caret begins before
 * the text.)
 *
 * Controlled with [value] and [onValueChange], which reports every edit and every move of the caret or the
 * selection: compare the texts to react to edits alone. The on-screen keyboard's result is reported through it too,
 * with the caret at the end. A selection that is there before the focus comes is kept when it comes; when the focus
 * leaves, the field lets go of the selection and reports the caret at its end. All else is as in the String form.
 */
@Composable
public fun TextField(
    label: String,
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    unit: String? = null,
    hint: String? = null,
    error: String? = null,
    required: Boolean = false,
    placeholder: String? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    interactionSource: MutableInteractionSource? = null,
    onSubmit: (() -> Unit)? = null,
    maxWidth: Dp = LocalFieldMaxWidth.current,
) {
    TextFieldImpl(
        label, modifier, value.text, onText = { onValueChange(TextFieldValue(it, TextRange(it.length))) }, field = value, onField = onValueChange,
        unit, hint, error, required, placeholder, enabled, readOnly, interactionSource, onSubmit, maxWidth,
    )
}

/**
 * Both forms: [onText] takes a whole new text (the on-screen keyboard, and an edit in the String form). [field] is
 * null in the String form, where BasicTextField keeps the selection itself; else it is [current] with the owner's
 * selection, and [onField] takes what the text field reports.
 */
@Composable
private fun TextFieldImpl(
    label: String,
    modifier: Modifier,
    current: String,
    onText: (String) -> Unit,
    field: TextFieldValue?,
    onField: (TextFieldValue) -> Unit,
    unit: String?,
    hint: String?,
    error: String?,
    required: Boolean,
    placeholder: String?,
    enabled: Boolean,
    readOnly: Boolean,
    interactionSource: MutableInteractionSource?,
    onSubmit: (() -> Unit)?,
    maxWidth: Dp,
) {
    val c = Bt.colors
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val textStyle = Bt.type.data.merge(TextStyle(color = c.ink)).forValue(current)
    val layout = LocalLayoutDirection.current
    val direction = valueDirection(current, layout)
    FieldFrame(label, modifier, hint = hint, error = error, required = required, enabled = enabled, maxWidth = maxWidth) {
        FieldBox(focused = focused && enabled, error = error != null, unit = unit) {
            CompositionLocalProvider(LocalTextSelectionColors provides btTextSelectionColors()) {
                val input = Modifier
                    .weight(1f)
                    .defaultMinSize(minWidth = TextFieldSpec.InputWidth)
                    .height(TextFieldSpec.InputHeight)
                    .btProbe("bt-field-input")
                    .pointerHoverIcon(PointerIcon.Text)
                    .onScreenKeyboardTap(enabled && !readOnly) {
                        OnScreenKeyboardRequest.Text(label, current, TextEntryOptions()) { if (it != current) onText(it) }
                    }
                    .then(
                        if (onSubmit != null) Modifier.onPreviewKeyEvent { e ->
                            if (!enabled || !isSubmitKey(e)) return@onPreviewKeyEvent false
                            onSubmit()
                            true
                        } else Modifier,
                    )
                    .semantics {
                        contentDescription = if (unit != null) "$label, $unit" else label
                        if (error != null) error(error)
                    }
                val cursor = SolidColor(c.ink)
                val decoration: @Composable (@Composable () -> Unit) -> Unit = { inner ->
                    InDirection(layout) {
                        Box(
                            Modifier.padding(start = BtSpace.space3 + TextFieldSpec.TextInset, end = BtSpace.space3),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (current.isEmpty() && placeholder != null) {
                                BtText(placeholder, style = textStyle, color = c.inkFaint, maxLines = 1)
                            }
                            InDirection(direction, inner)
                        }
                    }
                }
                InDirection(direction) {
                    if (field == null) {
                        BasicTextField(
                            value = current,
                            onValueChange = onText,
                            modifier = input,
                            enabled = enabled, readOnly = readOnly, textStyle = textStyle, singleLine = true,
                            interactionSource = source, cursorBrush = cursor, decorationBox = decoration,
                        )
                    } else {
                        BasicTextField(
                            value = field,
                            onValueChange = onField,
                            modifier = input,
                            enabled = enabled, readOnly = readOnly, textStyle = textStyle, singleLine = true,
                            interactionSource = source, cursorBrush = cursor, decorationBox = decoration,
                        )
                    }
                }
            }
        }
    }
}
