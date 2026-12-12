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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.FieldBox
import org.boxtheta.ui.components.primitives.FieldFrame
import org.boxtheta.ui.components.primitives.LocalFieldMaxWidth
import org.boxtheta.ui.components.primitives.btProbe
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
 * [unit] (always give one for physical quantities), [hint] and [error] (`fault` border, `■ ` prefix).
 * Controlled with [value] and [onChange]; uncontrolled from [defaultValue] when [value] is null ([onChange]
 * still reports every edit). [placeholder] shows in `ink-faint` while empty; [enabled] false dims the field
 * and blocks input, [readOnly] keeps it selectable. Under an [OnScreenKeyboardProvider] a tap opens the text
 * keyboard window.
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
    val c = Bt.colors
    var inner by remember { mutableStateOf(defaultValue) }
    val current = value ?: inner
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val textStyle = Bt.type.data.merge(TextStyle(color = c.ink))
    FieldFrame(label, modifier, hint = hint, error = error, required = required, enabled = enabled, maxWidth = maxWidth) {
        FieldBox(focused = focused && enabled, error = error != null, unit = unit) {
            CompositionLocalProvider(LocalTextSelectionColors provides btTextSelectionColors()) {
                BasicTextField(
                    value = current,
                    onValueChange = { next ->
                        if (value == null) inner = next
                        onChange(next)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minWidth = TextFieldSpec.InputWidth)
                        .height(TextFieldSpec.InputHeight)
                        .btProbe("bt-field-input")
                        .pointerHoverIcon(PointerIcon.Text)
                        .onScreenKeyboardTap(enabled && !readOnly) {
                            OnScreenKeyboardRequest.Text(label, current, TextEntryOptions()) { next ->
                                if (next != current) {
                                    if (value == null) inner = next
                                    onChange(next)
                                }
                            }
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
                        },
                    enabled = enabled,
                    readOnly = readOnly,
                    textStyle = textStyle,
                    singleLine = true,
                    interactionSource = source,
                    cursorBrush = SolidColor(c.ink),
                    decorationBox = { field ->
                        Box(
                            Modifier.padding(start = BtSpace.space3 + TextFieldSpec.TextInset, end = BtSpace.space3),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (current.isEmpty() && placeholder != null) {
                                BtText(placeholder, style = textStyle, color = c.inkFaint, maxLines = 1)
                            }
                            field()
                        }
                    },
                )
            }
        }
    }
}
