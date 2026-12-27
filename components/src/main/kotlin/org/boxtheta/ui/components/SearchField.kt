package org.boxtheta.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.components.primitives.FieldBox
import org.boxtheta.ui.components.primitives.FieldFrame
import org.boxtheta.ui.components.primitives.InDirection
import org.boxtheta.ui.components.primitives.LocalFieldMaxWidth
import org.boxtheta.ui.components.primitives.Glyph
import org.boxtheta.ui.components.primitives.btFocusRing
import org.boxtheta.ui.components.primitives.btIntrinsicWidth
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.forValue
import org.boxtheta.ui.components.primitives.valueDirection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText

/** SearchField geometry without a token (bundle.css `.bt-search*`, `.bt-field-input`). */
private object SearchFieldSpec {
    /** `.bt-field-input { height: 34px }`. */
    val InputHeight = 34.dp

    /** The browser's default `<input size=20>` width, as for TextField: 174px of 14px mono + `padding: 0 space-3`. */
    val InputWidth = 198.dp

    /** The browser draws an input's text 1px inside its padding box (see TextField). */
    val TextInset = 1.dp

    /** `.bt-search-clear { width: 28px; height: 34px; font-size: 16px }`. */
    val ClearWidth = 28.dp
    val ClearHeight = 34.dp
    val ClearFontSize = 16.sp

    /** bundle.js: the clear button's `aria-label`. */
    val CLEAR_LABEL: String get() = Texts.controls.searchField.clearButton
}

/**
 * A text field for a query, in the TextField shell, with a × button that clears it.
 *
 * [label] is required even when [hideLabel] keeps it for assistive technology only (as in a Toolbar). The text
 * is controlled with [value] and [onChange]; uncontrolled from [defaultValue] when [value] is null ([onChange]
 * still reports every edit, the clear included). Use [onChange] to filter as the reader types and [onSearch]
 * (Enter) for a search that costs something. × shows once there is text: a click, or Esc in the field, clears
 * it (Esc on an empty field is left to the parent, e.g. to close a dialog). The × button is a Tab stop, as the
 * web `<button>` is, and a click on it puts focus back in the field. Under an [OnScreenKeyboardProvider] a tap
 * opens the text keyboard window (its result is set as by typing; it does not search).
 *
 * [onSubmit] is for a SearchField used as a form's field (e.g. the text to find in a dialog): Enter (not with
 * Ctrl, Alt or Meta) calls it when there is no [onSearch]. Enter calls one of them, never both: [onSearch] with
 * the text when it is given, else [onSubmit]. [maxWidth] caps the field's width (default [LocalFieldMaxWidth],
 * 320 dp outside a Toolbar; `Dp.Unspecified` or `Dp.Infinity`: as wide as the parent allows).
 */
@Composable
public fun SearchField(
    label: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    onChange: (String) -> Unit = {},
    defaultValue: String = "",
    onSearch: ((String) -> Unit)? = null,
    hideLabel: Boolean = false,
    placeholder: String? = null,
    hint: String? = null,
    error: String? = null,
    required: Boolean = false,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    interactionSource: MutableInteractionSource? = null,
    clearInteractionSource: MutableInteractionSource? = null,
    onSubmit: (() -> Unit)? = null,
    maxWidth: Dp = LocalFieldMaxWidth.current,
) {
    var inner by remember { mutableStateOf(defaultValue) }
    val current = value ?: inner
    fun set(next: String) {
        if (value == null) inner = next
        onChange(next)
    }
    SearchFieldImpl(
        label, modifier, current, onText = ::set, field = null, onField = {},
        onSearch, hideLabel, placeholder, hint, error, required, enabled, readOnly, interactionSource, clearInteractionSource, onSubmit, maxWidth,
    )
}

/**
 * A [SearchField] whose owner holds the text with its selection, e.g. to select the old query when the search is
 * opened again, so that typing replaces it.
 *
 * Controlled with [value] and [onValueChange], which reports every edit and every move of the caret or the
 * selection: compare the texts to react to edits alone. The clear (×, or Esc in the field) and the on-screen
 * keyboard's result are reported through it too, with the caret at the end. All else is as in the String form.
 */
@Composable
public fun SearchField(
    label: String,
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    onSearch: ((String) -> Unit)? = null,
    hideLabel: Boolean = false,
    placeholder: String? = null,
    hint: String? = null,
    error: String? = null,
    required: Boolean = false,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    interactionSource: MutableInteractionSource? = null,
    clearInteractionSource: MutableInteractionSource? = null,
    onSubmit: (() -> Unit)? = null,
    maxWidth: Dp = LocalFieldMaxWidth.current,
) {
    SearchFieldImpl(
        label, modifier, value.text, onText = { onValueChange(TextFieldValue(it, TextRange(it.length))) }, field = value, onField = onValueChange,
        onSearch, hideLabel, placeholder, hint, error, required, enabled, readOnly, interactionSource, clearInteractionSource, onSubmit, maxWidth,
    )
}

/**
 * Both forms: [onText] takes a whole new text (the clear, the on-screen keyboard, and an edit in the String form).
 * [field] is null in the String form, where BasicTextField keeps the selection itself; else it is [current] with the
 * owner's selection, and [onField] takes what the text field reports.
 */
@Composable
private fun SearchFieldImpl(
    label: String,
    modifier: Modifier,
    current: String,
    onText: (String) -> Unit,
    field: TextFieldValue?,
    onField: (TextFieldValue) -> Unit,
    onSearch: ((String) -> Unit)?,
    hideLabel: Boolean,
    placeholder: String?,
    hint: String?,
    error: String?,
    required: Boolean,
    enabled: Boolean,
    readOnly: Boolean,
    interactionSource: MutableInteractionSource?,
    clearInteractionSource: MutableInteractionSource?,
    onSubmit: (() -> Unit)?,
    maxWidth: Dp,
) {
    val c = Bt.colors
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val clearSource = clearInteractionSource ?: remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val clearFocused by clearSource.collectIsFocusedAsState()
    val focusRequester = remember { FocusRequester() }
    val textStyle = Bt.type.data.merge(TextStyle(color = c.ink)).forValue(current)
    val layout = LocalLayoutDirection.current
    val direction = valueDirection(current, layout)
    FieldFrame(label, modifier, hint = hint, error = error, required = required, enabled = enabled, hideLabel = hideLabel, maxWidth = maxWidth) {
        FieldBox(focused = (focused || clearFocused) && enabled, error = error != null) {
            if (hideLabel) HiddenLabelBox()
            CompositionLocalProvider(LocalTextSelectionColors provides btTextSelectionColors()) {
                val input = Modifier
                    .weight(1f)
                    .defaultMinSize(minWidth = SearchFieldSpec.InputWidth)
                    .btIntrinsicWidth(SearchFieldSpec.InputWidth)
                    .height(SearchFieldSpec.InputHeight)
                    .btProbe("bt-field-input")
                    .focusRequester(focusRequester)
                    .pointerHoverIcon(PointerIcon.Text)
                    .onScreenKeyboardTap(enabled && !readOnly) {
                        OnScreenKeyboardRequest.Text(label, current, TextEntryOptions()) { if (it != current) onText(it) }
                    }
                    .onPreviewKeyEvent { e ->
                        if (e.type != KeyEventType.KeyDown || !enabled) return@onPreviewKeyEvent false
                        when (e.key) {
                            Key.Enter, Key.NumPadEnter -> when {
                                onSearch != null -> { onSearch(current); true }
                                onSubmit != null && isSubmitKey(e) -> { onSubmit(); true }
                                else -> false
                            }
                            Key.Escape -> if (current.isNotEmpty() && !readOnly) { onText(""); true } else false
                            else -> false
                        }
                    }
                    .semantics {
                        contentDescription = label
                        if (error != null) error(error)
                    }
                val keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
                val keyboardActions = KeyboardActions(onSearch = { if (onSearch != null) onSearch(current) else onSubmit?.invoke() })
                val cursor = SolidColor(c.ink)
                val decoration: @Composable (@Composable () -> Unit) -> Unit = { inner ->
                    InDirection(layout) {
                        Box(
                            Modifier.padding(start = BtSpace.space3 + SearchFieldSpec.TextInset, end = BtSpace.space3),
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
                            onValueChange = { if (it != current) onText(it) },
                            modifier = input,
                            enabled = enabled, readOnly = readOnly, textStyle = textStyle, singleLine = true,
                            keyboardOptions = keyboardOptions, keyboardActions = keyboardActions, interactionSource = source,
                            cursorBrush = cursor, decorationBox = decoration,
                        )
                    } else {
                        BasicTextField(
                            value = field,
                            onValueChange = onField,
                            modifier = input,
                            enabled = enabled, readOnly = readOnly, textStyle = textStyle, singleLine = true,
                            keyboardOptions = keyboardOptions, keyboardActions = keyboardActions, interactionSource = source,
                            cursorBrush = cursor, decorationBox = decoration,
                        )
                    }
                }
            }
            if (current.isNotEmpty()) {
                ClearButton(enabled = enabled && !readOnly, source = clearSource) {
                    onText("")
                    focusRequester.requestFocus()
                }
            }
        }
    }
}

/**
 * The visually hidden label of `.bt-field-hidelabel` (`position: absolute; width: 1px; height: 1px; margin: -1px;
 * clip`): an empty 1px box just outside the field's top corner at the start, which takes no room. It is here so the
 * geometry probe finds the element the reference has; the label itself reaches assistive technology as the
 * input's content description.
 */
@Composable
private fun RowScope.HiddenLabelBox() {
    Spacer(
        Modifier
            .align(Alignment.Top)
            .clearAndSetSemantics { }
            // Takes no room; draws nothing. The row's content starts inside the box's 1px border, so the label
            // box sits 2px up and left of it: 1px outside the field's corner, as `margin: -1px` puts it.
            .layout { measurable, _ ->
                val one = BtStroke.strokeHairline.roundToPx()
                val p = measurable.measure(Constraints.fixed(one, one))
                layout(0, 0) { p.place(if (layoutDirection == LayoutDirection.Rtl) one else -2 * one, -2 * one) } // placeRelative needs a width
            }
            .btProbe("bt-field-label"),
    )
}

/** `.bt-search-clear`: a 28 × 34 × in `ink-muted` (`ink` on hover), no ground, the outer focus ring for keyboard focus. */
@Composable
private fun ClearButton(enabled: Boolean, source: MutableInteractionSource, onClear: () -> Unit) {
    val c = Bt.colors
    val hovered by source.collectIsHoveredAsState()
    val fg = if (hovered && enabled) c.ink else c.inkMuted // no transition in bundle.css
    Box(
        Modifier
            .btProbe("bt-search-clear")
            .width(SearchFieldSpec.ClearWidth)
            .height(SearchFieldSpec.ClearHeight)
            .btFocusRing(source, BtRadius.radius0)
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClear)
            .clearAndSetSemantics {
                contentDescription = SearchFieldSpec.CLEAR_LABEL
                role = Role.Button
                if (enabled) onClick { onClear(); true } else disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        Glyph(BtGlyphs.TIMES, fontSize = SearchFieldSpec.ClearFontSize, color = fg)
    }
}
