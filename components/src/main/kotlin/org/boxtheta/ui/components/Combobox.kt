package org.boxtheta.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.AnchoredOverlay
import org.boxtheta.ui.components.primitives.Caret
import org.boxtheta.ui.components.primitives.FieldBox
import org.boxtheta.ui.components.primitives.FieldFrame
import org.boxtheta.ui.components.primitives.InDirection
import org.boxtheta.ui.components.primitives.LocalFieldMaxWidth
import org.boxtheta.ui.components.primitives.ListBoxRow
import org.boxtheta.ui.components.primitives.OverlayDismissReason
import org.boxtheta.ui.components.primitives.btOverlayEnter
import org.boxtheta.ui.components.primitives.btOverlaySurface
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.forValue
import org.boxtheta.ui.components.primitives.valueDirection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt
import org.boxtheta.ui.theme.LocalBtTextStyle

/** Combobox geometry and text without a token (bundle.css `.bt-combo*`, `.bt-field-input`, `.bt-caret`). */
private object ComboboxSpec {
    /** `.bt-field-input { height: 34px }`. */
    val InputHeight = 34.dp

    /** The browser's default `<input size=20>` width, as for TextField: 174px of 14px mono + `padding: 0 space-3`. */
    val InputWidth = 198.dp

    /** The browser draws an input's text 1px inside its padding box (see TextField). */
    val TextInset = 1.dp

    /**
     * `.bt-caret { margin: -3px 2px 0 2px }`, whose right margin `.bt-combo .bt-caret { margin-right: space-3 }`
     * replaces; [Caret] lays out both 2px margins itself, so this much is added on the right.
     */
    val CaretMarginX = 2.dp

    /** `.bt-caret`: 6px box plus a 1.5px border (floored to device pixels), rotated 45°; its centre sits 1.5px above the layout box's. */
    val CaretContent = 6.dp
    const val CARET_BORDER = 1.5f
    val CaretCentreRaise = 1.5.dp

    /** `.bt-combo-list { max-height: 232px; padding: space-1 0 }` (content box, so 240px in all). */
    val ListMaxContentHeight = 232.dp

    /** `.bt-combo-list { top: calc(100% + 4px); left: -1px; right: -1px }`, from the box's padding edge: 3px below its border. */
    val ListGap = BtSpace.space1 - BtStroke.strokeHairline

    /** Rows PageUp / PageDown move: the rows that fit in the list's 232px. */
    const val PAGE_ROWS = 7

    /** `.bt-combo-hint { font-size: 12px; font-weight: 400 }` in mono `ink-faint`, on the `normal` line of 12px JetBrains Mono (16px). */
    val HintFontSize = 12.sp
    val HintLineHeight = 16.sp
    val HintWeight = FontWeight(400)

    /** `.bt-combo-empty { padding: space-2 space-3; font-size: 13px }` in `ink-faint`. */
    val EmptyFontSize = 13.sp

    /** bundle.js: `emptyText || 'No match'`. */
    val DEFAULT_EMPTY_TEXT: String get() = Texts.controls.combobox.noMatch
}

/**
 * One choice of a [Combobox] (`index.d.ts` Option): the [value] reported by `onChange`, the [label] shown and
 * filtered on, whether it is [enabled], and an optional [hint] shown in mono at the end of its row (a size, a code).
 */
public typealias ComboboxOption = SelectOption

/**
 * A labelled field that filters [options] as the reader types and picks one of them (the ARIA combobox
 * pattern with a list box). The value is always one of the options: it does not accept free text, and text
 * that matches nothing is discarded when the field loses focus or the list closes.
 *
 * Typing filters by any part of the label (case-insensitive) and opens the list on the first enabled match;
 * a click on the field or ↓ opens the list on the current option. While it is open ↓/↑ move the highlighted
 * option (skipping disabled ones, stopping at the ends) and PageDown/PageUp move seven rows; Home and End
 * stay with the text. Enter picks the highlighted option; Esc closes the list and puts back the current
 * option's label (it never clears the value, and on a closed list it is left to the parent); Tab and a
 * click outside close it the same way. Focus stays in the text field throughout (`aria-activedescendant`):
 * the highlighted option is announced as the field's state. The highlighted option carries the selection
 * mark, the chosen one is set in 600, [emptyText] shows when nothing matches.
 *
 * The value is controlled with [value] and [onChange]; uncontrolled from [defaultValue] when [value] is null.
 * The list is open while [open] is true when given (controlled, with [onOpenChange]); otherwise it opens and
 * closes by itself. [placeholder] shows in `ink-faint` while nothing is chosen. [maxWidth] caps the field's
 * width (default [LocalFieldMaxWidth], 320 dp outside a Toolbar; `Dp.Unspecified` or `Dp.Infinity`: as wide as
 * the parent allows).
 */
@Composable
public fun Combobox(
    label: String,
    options: List<ComboboxOption>,
    modifier: Modifier = Modifier,
    value: String? = null,
    onChange: (String) -> Unit = {},
    defaultValue: String? = null,
    placeholder: String? = null,
    emptyText: String = ComboboxSpec.DEFAULT_EMPTY_TEXT,
    hint: String? = null,
    error: String? = null,
    required: Boolean = false,
    enabled: Boolean = true,
    open: Boolean? = null,
    onOpenChange: (Boolean) -> Unit = {},
    interactionSource: MutableInteractionSource? = null,
    maxWidth: Dp = LocalFieldMaxWidth.current,
) {
    val c = Bt.colors
    var inner by remember { mutableStateOf(defaultValue) }
    val current = value ?: inner
    val chosen = options.firstOrNull { it.value == current }
    // null: not typing, the field shows the chosen label (bundle.js `text`).
    var text by remember { mutableStateOf<String?>(null) }
    var innerOpen by remember { mutableStateOf(false) }
    val isOpen = (open ?: innerOpen) && enabled
    var active by remember { mutableIntStateOf(-1) }
    var boxWidthPx by remember { mutableIntStateOf(0) }
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    var hadFocus by remember { mutableStateOf(false) }
    val pointerOver = remember { BooleanArray(1) }

    val query = text
    val shown = if (query == null) options else options.filter { it.label.contains(query, ignoreCase = true) }

    fun isEnabled(i: Int) = shown.getOrNull(i)?.enabled == true
    fun firstEnabled() = shown.indexOfFirst { it.enabled }

    /** Where the highlight starts when the list opens: the current option if shown and enabled, else the first enabled one. */
    fun startIndex(): Int {
        val i = shown.indexOfFirst { it.value == current }
        return if (isEnabled(i)) i else firstEnabled()
    }

    val activeIndex = if (isEnabled(active)) active else startIndex()

    /** The enabled option [steps] enabled options from [from] in [direction] (±1), stopping at the ends. */
    fun step(from: Int, direction: Int, steps: Int = 1): Int {
        if (from !in shown.indices) return if (direction > 0) firstEnabled() else shown.indexOfLast { it.enabled }
        var at = from
        var i = from
        var left = steps
        while (left > 0) {
            i += direction
            if (i !in shown.indices) break
            if (isEnabled(i)) { at = i; left-- }
        }
        return at
    }

    fun setOpen(next: Boolean) {
        if (next == (open ?: innerOpen)) return
        if (open == null) innerOpen = next
        onOpenChange(next)
    }

    fun show() {
        active = -1 // startIndex()
        setOpen(true)
    }

    fun close() {
        setOpen(false)
        text = null
        active = -1
    }

    fun pick(i: Int) {
        val o = shown.getOrNull(i) ?: return
        if (!o.enabled) return
        if (value == null) inner = o.value
        if (o.value != current) onChange(o.value)
        close()
    }

    fun onKey(e: KeyEvent): Boolean {
        if (e.type != KeyEventType.KeyDown) return false
        return when (e.key) {
            Key.DirectionDown -> { if (!isOpen) show() else active = step(activeIndex, 1); true }
            Key.DirectionUp -> if (isOpen) { active = step(activeIndex, -1); true } else false
            Key.PageDown -> if (isOpen) { active = step(activeIndex, 1, ComboboxSpec.PAGE_ROWS); true } else false
            Key.PageUp -> if (isOpen) { active = step(activeIndex, -1, ComboboxSpec.PAGE_ROWS); true } else false
            Key.Enter, Key.NumPadEnter -> if (isOpen) { pick(activeIndex); true } else false
            Key.Escape -> if (isOpen) { close(); true } else false
            Key.Tab -> { if (isOpen) close(); false } // focus moves on
            else -> false
        }
    }

    val density = LocalDensity.current
    val shownText = query ?: chosen?.label.orEmpty()
    val textStyle = Bt.type.data.merge(TextStyle(color = c.ink)).forValue(shownText)
    val layout = LocalLayoutDirection.current
    val direction = valueDirection(shownText, layout)

    // bundle.js onClick: a click on the field opens the list (it never closes it).
    val onFieldRelease by rememberUpdatedState { if (enabled && !isOpen) show() }

    FieldFrame(label, modifier, hint = hint, error = error, required = required, enabled = enabled, maxWidth = maxWidth) {
        Box(Modifier.fillMaxWidth()) {
            FieldBox(
                focused = focused && enabled,
                error = error != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { boxWidthPx = it.width }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent(PointerEventPass.Initial)
                                when (e.type) {
                                    PointerEventType.Enter -> pointerOver[0] = true
                                    PointerEventType.Exit -> pointerOver[0] = false
                                    PointerEventType.Release -> onFieldRelease()
                                }
                            }
                        }
                    },
            ) {
                CompositionLocalProvider(LocalTextSelectionColors provides btTextSelectionColors()) {
                    InDirection(direction) {
                        BasicTextField(
                            value = shownText,
                            onValueChange = { next ->
                                if (next == shownText) return@BasicTextField
                                text = next
                                active = -1
                                setOpen(true)
                                // The first enabled match is highlighted (bundle.js `setActive(0)`).
                                val matches = options.filter { it.label.contains(next, ignoreCase = true) }
                                active = matches.indexOfFirst { it.enabled }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minWidth = ComboboxSpec.InputWidth)
                                .height(ComboboxSpec.InputHeight)
                                .btProbe("bt-field-input")
                                .pointerHoverIcon(PointerIcon.Text)
                                .onFocusChanged { s ->
                                    // Losing focus closes the list and discards typed text (bundle.js onBlur).
                                    if (hadFocus && !s.isFocused) close()
                                    hadFocus = s.isFocused
                                }
                                .onPreviewKeyEvent { if (enabled) onKey(it) else false }
                                .semantics {
                                    contentDescription = label
                                    role = Role.DropdownList
                                    if (error != null) error(error)
                                    val highlighted = if (isOpen) shown.getOrNull(activeIndex) else null
                                    if (highlighted != null) stateDescription = highlighted.label
                                    if (isOpen) collapse { close(); true } else if (enabled) expand { show(); true }
                                },
                            enabled = enabled,
                            textStyle = textStyle,
                            singleLine = true,
                            interactionSource = source,
                            cursorBrush = SolidColor(c.ink),
                            decorationBox = { field ->
                                InDirection(layout) {
                                    Box(
                                        Modifier.padding(start = BtSpace.space3 + ComboboxSpec.TextInset, end = BtSpace.space3),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        if (shownText.isEmpty() && placeholder != null) {
                                            BtText(placeholder, style = textStyle, color = c.inkFaint, maxLines = 1)
                                        }
                                        InDirection(direction, field)
                                    }
                                }
                            },
                        )
                    }
                }
                ComboCaret()
            }
            AnchoredOverlay(
                open = isOpen,
                onDismissRequest = { reason ->
                    // A press on the field is "outside" the list; the field keeps it open (bundle.js onClick).
                    if (reason != OverlayDismissReason.OutsideClick || !pointerOver[0]) close()
                },
                gap = ComboboxSpec.ListGap,
            ) {
                val scroll = rememberScrollState()
                // Each row's top and bottom in the scrolled content (px), recorded as rows are placed.
                val rowSpans = remember { HashMap<Int, IntArray>() }
                val padPx = with(density) { BtSpace.space1.roundToPx() }
                LaunchedEffect(activeIndex) {
                    if (activeIndex < 0) return@LaunchedEffect
                    if (rowSpans[activeIndex] == null) withFrameNanos { } // not laid out yet
                    val span = rowSpans[activeIndex] ?: return@LaunchedEffect
                    scroll.scrollTo(revealOffset(span[0], span[1], scroll.value, scroll.viewportSize, padPx, scroll.maxValue))
                }
                Column(
                    Modifier
                        .btProbe("bt-combo-list")
                        .width(with(density) { boxWidthPx.toDp() })
                        .heightIn(max = ComboboxSpec.ListMaxContentHeight + BtSpace.space1 * 2)
                        .btOverlayEnter()
                        .btOverlaySurface()
                        .semantics { contentDescription = label }
                        .verticalScroll(scroll)
                        .padding(vertical = BtSpace.space1),
                ) {
                    if (shown.isEmpty()) {
                        BtText(
                            emptyText,
                            Modifier
                                .btProbe("bt-combo-empty")
                                .fillMaxWidth()
                                .padding(horizontal = BtSpace.space3, vertical = BtSpace.space2),
                            style = Bt.type.bodySm.merge(TextStyle(fontSize = ComboboxSpec.EmptyFontSize)),
                            color = c.inkFaint,
                        )
                    }
                    shown.forEachIndexed { i, o ->
                        key(o.value) {
                            ListBoxRow(
                                Modifier
                                    .btProbe("bt-combo-option")
                                    .onPlaced { lc ->
                                        val top = lc.positionInParent().y.roundToInt() + padPx
                                        rowSpans[i] = intArrayOf(top, top + lc.size.height)
                                    },
                                active = i == activeIndex,
                                selected = o.value == current,
                                enabled = o.enabled,
                                onClick = { pick(i) },
                                onHover = { if (o.enabled) active = i },
                                trailing = o.hint?.let { h ->
                                    {
                                        BtText(
                                            h,
                                            Modifier.btProbe("bt-combo-hint"),
                                            style = Bt.type.code.merge(
                                                TextStyle(fontSize = ComboboxSpec.HintFontSize, lineHeight = ComboboxSpec.HintLineHeight, fontWeight = ComboboxSpec.HintWeight),
                                            ).forValue(),
                                            color = c.inkFaint,
                                            maxLines = 1,
                                        )
                                    }
                                },
                            ) {
                                // set as the field will show it
                                BtText(o.label, Modifier.weight(1f), style = LocalBtTextStyle.current!!.forValue(), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The scroll offset that shows a row spanning [top]..[bottom] of the scrolled content in a [viewport]-high
 * list, moving the least (`scrollIntoView({ block: 'nearest' })`) and keeping the list's [pad] in view.
 */
private fun revealOffset(top: Int, bottom: Int, current: Int, viewport: Int, pad: Int, max: Int): Int {
    val target = when {
        top - pad < current -> top - pad
        bottom + pad > current + viewport -> bottom + pad - viewport
        else -> current
    }
    return target.coerceIn(0, max)
}

/** A [Combobox] whose options are plain strings (each is both value and label). */
@JvmName("ComboboxOfStrings")
@Composable
public fun Combobox(
    label: String,
    options: List<String>,
    modifier: Modifier = Modifier,
    value: String? = null,
    onChange: (String) -> Unit = {},
    defaultValue: String? = null,
    placeholder: String? = null,
    emptyText: String = ComboboxSpec.DEFAULT_EMPTY_TEXT,
    hint: String? = null,
    error: String? = null,
    required: Boolean = false,
    enabled: Boolean = true,
    open: Boolean? = null,
    onOpenChange: (Boolean) -> Unit = {},
    interactionSource: MutableInteractionSource? = null,
    maxWidth: Dp = LocalFieldMaxWidth.current,
) {
    val mapped = remember(options) { options.map { ComboboxOption(it) } }
    Combobox(label, mapped, modifier, value, onChange, defaultValue, placeholder, emptyText, hint, error, required, enabled, open, onOpenChange, interactionSource, maxWidth)
}

/**
 * `.bt-combo .bt-caret`: the chevron as a flex item with `space-3` on its right, plus an empty box over it
 * as wide and tall as the rotated border box (what the reference measures as `bt-caret`).
 */
@Composable
private fun ComboCaret() {
    val scale = LocalDensity.current.density
    // Browsers floor border widths to whole device pixels (1px at 1x, 1.5px at 2x), as Caret draws it.
    val border = (floor(ComboboxSpec.CARET_BORDER * scale) / scale).coerceAtLeast(1f / scale)
    val rotated = ((ComboboxSpec.CaretContent.value + border) * sqrt(2f)).dp
    Box(Modifier.padding(end = BtSpace.space3 - ComboboxSpec.CaretMarginX), contentAlignment = Alignment.Center) {
        Caret()
        Spacer(
            Modifier
                .offset(y = -ComboboxSpec.CaretCentreRaise)
                .requiredSize(rotated)
                .clearAndSetSemantics { }
                .btProbe("bt-caret"),
        )
    }
}
