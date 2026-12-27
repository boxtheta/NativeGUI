package org.boxtheta.ui.components

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.FieldBox
import org.boxtheta.ui.components.primitives.FieldFrame
import org.boxtheta.ui.components.primitives.LocalFieldMaxWidth
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.components.primitives.btIntrinsicWidth
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.forValue
import org.boxtheta.ui.components.primitives.forWords
import org.boxtheta.ui.components.primitives.mirroredInRtl
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText
import java.awt.Cursor
import kotlin.math.max

/** Textarea geometry without a token (bundle.css `.bt-textarea`, `.bt-count`). */
private object TextareaSpec {
    /** `.bt-textarea { line-height: 20px }`, in Public Sans at `.bt-field-input`'s 14px. */
    val LineHeight = 20.sp
    val LineHeightDp = 20.dp

    /**
     * `.bt-textarea { min-height: 88px }` (content box: the textarea is `box-sizing: content-box`, so the 4 default
     * rows, 80px, come out 88 + 2 × 8 = 104px tall in the reference).
     */
    val MinContentHeight = 88.dp

    /**
     * The reference textarea's intrinsic width (`cols` 20, the browser default), 199px with its padding, as the
     * capture measures it. Blink derives it from the font's average character width and the platform scrollbar
     * width, neither of which Compose exposes, so it is taken from the capture. `flex` stretches it in a wider field.
     */
    val IntrinsicWidth = 199.dp

    /** `.bt-count { font-size: 11px }` in mono; its `line-height: normal` is the font's rounded ascent + descent (11 + 3). */
    val CountFontSize = 11.sp
    val CountLineHeight = 14.sp

    /**
     * The browser's resize grip, as Chrome draws it in the reference: two parallel 45° strokes of 1px squares in
     * the textarea's bottom-right corner, 7 and 3 squares long, both from the row 2px above the bottom edge up to
     * the column 2px inside the right edge. Drawn in `ink-muted` (Chrome's own greys are not tokens).
     */
    const val GRIP_LONG = 7
    const val GRIP_SHORT = 3
    val GripInset = 2.dp
    val GripBox = 12.dp
}

/**
 * A labelled multi-line text input in the TextField frame, set in Public Sans at 14/20.
 *
 * [rows] sets the visible height (at least the CSS `min-height` of 88px, so 4 rows and fewer show the same).
 * [maxLength] limits the text and shows a live `n / max` counter under it (announced politely). The text is
 * controlled with [value] and [onChange]; uncontrolled from [defaultValue] when [value] is null ([onChange] still
 * reports every edit). It resizes vertically only, by dragging the grip in its bottom-right corner, down to the
 * CSS minimum; it scrolls when the text is taller. Enter inserts a line break; Tab and Shift+Tab move focus, as
 * in a browser. Under an [OnScreenKeyboardProvider] a tap opens the text keyboard window (multi-line, with
 * [maxLength]).
 *
 * [onSubmit] is called on Ctrl+Enter or Cmd+Enter (not while disabled or while an input method is composing),
 * since Enter is a line break; without it those keys are left as they were. [mono] sets the text in the code
 * face at the same 14/20 (the `data` style a TextField uses), for values such as multi-line strings or lists.
 * [maxWidth] caps the field's width (default [LocalFieldMaxWidth], 320 dp outside a Toolbar; `Dp.Unspecified`
 * or `Dp.Infinity`: as wide as the parent allows).
 */
@Composable
public fun Textarea(
    label: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    onChange: (String) -> Unit = {},
    defaultValue: String = "",
    rows: Int = 4,
    maxLength: Int? = null,
    hint: String? = null,
    error: String? = null,
    required: Boolean = false,
    placeholder: String? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    interactionSource: MutableInteractionSource? = null,
    onSubmit: (() -> Unit)? = null,
    mono: Boolean = false,
    maxWidth: Dp = LocalFieldMaxWidth.current,
) {
    val c = Bt.colors
    var inner by remember { mutableStateOf(defaultValue.limitTo(maxLength)) }
    val current = value ?: inner
    // The edit buffer keeps the selection; its text follows [current] when the owner changes the value.
    var buffer by remember { mutableStateOf(TextFieldValue(current, TextRange.Zero)) } // caret at the start, as a browser leaves it: the text shows from its first line
    if (buffer.text != current) buffer = buffer.copy(text = current, selection = TextRange(minOf(buffer.selection.end, current.length)))

    val source = interactionSource ?: remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val textStyle = (if (mono) Bt.type.data.forValue(current) else Bt.type.bodySm.forWords(current)).merge(TextStyle(lineHeight = TextareaSpec.LineHeight, color = c.ink))

    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val baseContent = max(TextareaSpec.LineHeightDp.value * rows.coerceAtLeast(1), TextareaSpec.MinContentHeight.value).dp
    var resizeBy by remember { mutableFloatStateOf(0f) } // dp added (or removed) by dragging the grip
    val contentHeight = max(baseContent.value + resizeBy, TextareaSpec.MinContentHeight.value).dp

    FieldFrame(label, modifier, hint = hint, error = error, required = required, enabled = enabled, maxWidth = maxWidth) {
        FieldBox(focused = focused && enabled, error = error != null) {
            Column(Modifier.weight(1f)) {
                Box {
                    CompositionLocalProvider(LocalTextSelectionColors provides btTextSelectionColors()) {
                        BasicTextField(
                            value = buffer,
                            onValueChange = { next ->
                                val limited = limitEdit(buffer, next, maxLength)
                                buffer = limited
                                if (limited.text != current) {
                                    if (value == null) inner = limited.text
                                    onChange(limited.text)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minWidth = TextareaSpec.IntrinsicWidth)
                                .btIntrinsicWidth(TextareaSpec.IntrinsicWidth)
                                .height(contentHeight + BtSpace.space2 * 2)
                                .btProbe("bt-field-input")
                                .pointerHoverIcon(PointerIcon.Text)
                                .onScreenKeyboardTap(enabled && !readOnly) {
                                    OnScreenKeyboardRequest.Text(label, current, TextEntryOptions(maxLength = maxLength, singleLine = false)) { next ->
                                        val limited = next.limitTo(maxLength)
                                        buffer = TextFieldValue(limited, TextRange(limited.length))
                                        if (limited != current) {
                                            if (value == null) inner = limited
                                            onChange(limited)
                                        }
                                    }
                                }
                                // Tab and Shift+Tab move focus, as in a browser textarea (Compose would type a tab).
                                .onPreviewKeyEvent { e ->
                                    if (e.key != Key.Tab || e.isCtrlPressed || e.isMetaPressed || e.isAltPressed) return@onPreviewKeyEvent false
                                    if (e.type == KeyEventType.KeyDown) focusManager.moveFocus(if (e.isShiftPressed) FocusDirection.Previous else FocusDirection.Next)
                                    true
                                }
                                .then(
                                    if (onSubmit != null) Modifier.onPreviewKeyEvent { e ->
                                        val submit = e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter) &&
                                            (e.isCtrlPressed || e.isMetaPressed) && !e.isAltPressed
                                        if (!submit || !enabled || buffer.composition != null) return@onPreviewKeyEvent false
                                        onSubmit()
                                        true
                                    } else Modifier,
                                )
                                .semantics {
                                    contentDescription = label
                                    if (error != null) error(error)
                                },
                            enabled = enabled,
                            readOnly = readOnly,
                            textStyle = textStyle,
                            singleLine = false,
                            interactionSource = source,
                            cursorBrush = SolidColor(c.ink),
                            decorationBox = { field ->
                                Box(Modifier.padding(horizontal = BtSpace.space3, vertical = BtSpace.space2)) {
                                    if (current.isEmpty() && placeholder != null) {
                                        BtText(placeholder, style = textStyle, color = c.inkFaint)
                                    }
                                    field()
                                }
                            },
                        )
                    }
                    if (enabled) {
                        ResizeGrip(
                            Modifier.align(Alignment.BottomEnd),
                            onDrag = { px -> resizeBy = max(resizeBy + with(density) { px.toDp().value }, TextareaSpec.MinContentHeight.value - baseContent.value) },
                        )
                    }
                }
                if (maxLength != null) {
                    val count = "${current.length} / $maxLength"
                    val countStyle = Bt.type.code.merge(TextStyle(fontSize = TextareaSpec.CountFontSize, lineHeight = TextareaSpec.CountLineHeight)).forValue()
                    BtText(
                        count,
                        Modifier
                            .align(Alignment.End)
                            .btProbe("bt-count")
                            .semantics { liveRegion = LiveRegionMode.Polite }
                            .padding(start = BtSpace.space2, end = BtSpace.space2, bottom = BtSpace.space1)
                            .btCssTextWidth(count, countStyle),
                        style = countStyle,
                        color = c.inkFaint,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Visible,
                    )
                }
            }
        }
    }
}

/**
 * The resize grip in the bottom corner at the end (`resize: vertical`): drag it to change the height; the pointer shows
 * a resize cursor.
 */
@Composable
private fun ResizeGrip(modifier: Modifier, onDrag: (Float) -> Unit) {
    val ink = Bt.colors.inkMuted
    Box(
        modifier
            .size(TextareaSpec.GripBox)
            .clearAndSetSemantics { }
            .pointerHoverIcon(PointerIcon(Cursor(Cursor.S_RESIZE_CURSOR)))
            .draggable(rememberDraggableState(onDrag), Orientation.Vertical)
            .drawBehind {
                val px = 1.dp.toPx()
                val right = size.width - TextareaSpec.GripInset.toPx() // right edge of the strokes' last square
                val bottom = size.height - TextareaSpec.GripInset.toPx() // bottom edge of their first square
                fun stroke(squares: Int, endX: Float) {
                    for (i in 0 until squares) {
                        drawRect(ink, Offset(endX - (squares - i) * px, bottom - (i + 1) * px), Size(px, px))
                    }
                }
                mirroredInRtl {
                    stroke(TextareaSpec.GRIP_LONG, right)
                    stroke(TextareaSpec.GRIP_SHORT, right)
                }
            },
    )
}

/** [this] cut to [max] characters (no limit when null). */
private fun String.limitTo(max: Int?): String = if (max == null || length <= max) this else substring(0, max)

/**
 * The edit [next] limited to [max] characters, as a native `maxlength` does: an insertion that would pass the
 * limit is cut to what fits (a paste keeps its start); deletions and edits that stay within the limit pass.
 */
private fun limitEdit(previous: TextFieldValue, next: TextFieldValue, max: Int?): TextFieldValue {
    if (max == null || next.text.length <= max || next.text.length <= previous.text.length) return next
    val old = previous.text
    val new = next.text
    var prefix = 0
    while (prefix < old.length && prefix < new.length && old[prefix] == new[prefix]) prefix++
    var suffix = 0
    while (suffix < old.length - prefix && suffix < new.length - prefix && old[old.length - 1 - suffix] == new[new.length - 1 - suffix]) suffix++
    val inserted = new.substring(prefix, new.length - suffix)
    val kept = prefix + suffix // the old text that stays
    val room = (max - kept).coerceAtLeast(0)
    val fit = inserted.take(room)
    val text = old.substring(0, prefix) + fit + old.substring(old.length - suffix)
    return TextFieldValue(text, TextRange(prefix + fit.length))
}
