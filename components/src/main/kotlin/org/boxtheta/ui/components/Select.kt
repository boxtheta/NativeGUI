package org.boxtheta.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.AnchoredOverlay
import org.boxtheta.ui.components.primitives.Caret
import org.boxtheta.ui.components.primitives.FieldBox
import org.boxtheta.ui.components.primitives.FieldFrame
import org.boxtheta.ui.components.primitives.LocalFieldMaxWidth
import org.boxtheta.ui.components.primitives.ListBoxRow
import org.boxtheta.ui.components.primitives.OverlayDismissReason
import org.boxtheta.ui.components.primitives.TypeAhead
import org.boxtheta.ui.components.primitives.btOverlayEnter
import org.boxtheta.ui.components.primitives.btOverlaySurface
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.forValue
import org.boxtheta.ui.components.primitives.rememberTypeAhead
import org.boxtheta.ui.components.primitives.revealItem
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtTextStyle

/**
 * One choice of a [Select] (`index.d.ts` Option): the [value] reported by `onChange`, the [label] shown,
 * whether it is [enabled], and an optional [hint] shown at the end of its row in the open list.
 */
@Immutable
public data class SelectOption(val value: String, val label: String = value, val enabled: Boolean = true, val hint: String? = null)

/** Select geometry without a token. The open list has no CSS (the web Select is a native `<select>`); it follows `.bt-combo-list`. */
private object SelectSpec {
    /** `.bt-select { padding-right: 32px }`: room for the caret. */
    val PaddingEnd = 32.dp

    /** `.bt-field-input { height: 34px }`. */
    val Height = 34.dp

    /** As for TextField: the browser draws a select's text 1px inside its padding box (14px from the box edge in the reference). */
    val TextInset = 1.dp

    /** `.bt-combo-list { max-height: 232px }`: seven 32px rows plus the `space-1` padding above and below. */
    val ListMaxHeight = 232.dp

    /** Rows PageUp / PageDown move: the rows that fit in [ListMaxHeight]. */
    const val PAGE_ROWS = 7

    /** `.bt-combo-hint { font-size: 12px; font-weight: 400 }` (mono, `ink-faint`). */
    val HintFontSize = 12.sp
    val HintWeight = FontWeight(400)

    /** The open list's content description. */
    fun listDescription(label: String): String = Texts.controls.select.list(label = label)
}

/**
 * A labelled choice from [options] in the TextField frame, with a chevron. The web version is a native
 * `<select>`; this one is a list box popup whose keyboard follows the native control: ↓/↑ open the list on
 * the current option and then move (skipping disabled options), Home/End and PageUp/PageDown move, Enter and
 * Space pick (Space and Enter also open), Esc closes without a change, Tab closes and moves on, typing jumps
 * to the next option starting with the typed text (and picks it directly while closed). Focus stays on the
 * field while the list is open. Controlled with [value] and [onChange]; uncontrolled from [defaultValue]
 * (else the first enabled option, or the [placeholder]) when [value] is null. A value that matches no option
 * shows the [placeholder] (in `ink`, as the native select shows its disabled placeholder option).
 * [hideLabel] keeps the label for assistive technology only (as SearchField's, for a Select in a Toolbar).
 * [maxWidth] caps the field's width (default [LocalFieldMaxWidth], 320 dp outside a Toolbar; `Dp.Unspecified` or `Dp.Infinity`: as wide as the parent allows).
 */
@Composable
public fun Select(
    label: String,
    options: List<SelectOption>,
    modifier: Modifier = Modifier,
    value: String? = null,
    onChange: (String) -> Unit = {},
    defaultValue: String? = null,
    placeholder: String? = null,
    hint: String? = null,
    error: String? = null,
    required: Boolean = false,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    hideLabel: Boolean = false,
    maxWidth: Dp = LocalFieldMaxWidth.current,
) {
    val c = Bt.colors
    var inner by remember { mutableStateOf(defaultValue ?: if (placeholder != null) "" else options.firstOrNull { it.enabled }?.value ?: "") }
    val current = value ?: inner
    val selectedIndex = options.indexOfFirst { it.value == current }
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    // Whether the pointer is over the field, updated as pointer events arrive (a hover interaction lands a frame
    // later, after the popup has already seen the press that follows a move).
    val pointerOver = remember { BooleanArray(1) }
    var open by remember { mutableStateOf(false) }
    var active by remember { mutableIntStateOf(-1) }
    var boxWidthPx by remember { mutableIntStateOf(0) }
    val typeAhead = rememberTypeAhead()
    val labels = options.map { it.label }

    fun isEnabled(i: Int) = options.getOrNull(i)?.enabled == true
    fun firstEnabled() = options.indexOfFirst { it.enabled }
    fun lastEnabled() = options.indexOfLast { it.enabled }

    /** The enabled option [steps] enabled options from [from] in [direction] (±1), stopping at the ends; from none, the first or last. */
    fun step(from: Int, direction: Int, steps: Int = 1): Int {
        if (from !in options.indices) return if (direction > 0) firstEnabled() else lastEnabled()
        var at = from
        var i = from
        var left = steps
        while (left > 0) {
            i += direction
            if (i !in options.indices) break
            if (isEnabled(i)) { at = i; left-- }
        }
        return at
    }

    fun choose(next: String) {
        if (value == null) inner = next
        if (next != current) onChange(next)
    }

    fun openList() {
        typeAhead.clear()
        active = if (isEnabled(selectedIndex)) selectedIndex else firstEnabled()
        open = true
    }

    fun close() {
        typeAhead.clear()
        open = false
    }

    fun pick(i: Int) {
        if (isEnabled(i)) choose(options[i].value)
        close()
    }

    fun onKey(e: KeyEvent): Boolean {
        val down = e.type == KeyEventType.KeyDown
        val activation = e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.Spacebar
        // The clickable below would turn an Enter/Space release into a click: the key-down handler owns them.
        if (!down) return activation
        if (!open) {
            return when {
                e.key == Key.DirectionDown || e.key == Key.DirectionUp || activation -> { openList(); true }
                else -> {
                    val i = typeAhead.onKey(e, labels, selectedIndex, ::isEnabled)
                    if (i >= 0) choose(options[i].value)
                    TypeAhead.typeAheadChar(e) != null
                }
            }
        }
        when (e.key) {
            Key.DirectionDown -> active = step(active, 1)
            Key.DirectionUp -> active = step(active, -1)
            Key.MoveHome -> active = firstEnabled()
            Key.MoveEnd -> active = lastEnabled()
            Key.PageDown -> active = step(active, 1, SelectSpec.PAGE_ROWS)
            Key.PageUp -> active = step(active, -1, SelectSpec.PAGE_ROWS)
            Key.Enter, Key.NumPadEnter, Key.Spacebar -> pick(active)
            Key.Escape -> close()
            Key.Tab -> { close(); return false } // focus moves on
            else -> {
                val i = typeAhead.onKey(e, labels, active, ::isEnabled)
                if (i >= 0) active = i
                return TypeAhead.typeAheadChar(e) != null
            }
        }
        return true
    }

    // The box is as wide as the widest option, like a native select (`padding-right` leaves room for the caret).
    val textStyle = Bt.type.data.forValue()
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val widest = remember(labels, placeholder, textStyle, density) {
        val all = labels + listOfNotNull(placeholder)
        with(density) { (all.maxOfOrNull { measurer.measure(it, textStyle, maxLines = 1, softWrap = false).size.width } ?: 0).toDp() }
    }

    val shown = options.getOrNull(selectedIndex)
    FieldFrame(label, modifier, hint = hint, error = error, required = required, enabled = enabled, hideLabel = hideLabel, maxWidth = maxWidth) {
        Box(Modifier.fillMaxWidth()) {
            FieldBox(focused = focused && enabled, error = error != null, modifier = Modifier.fillMaxWidth().onSizeChanged { boxWidthPx = it.width }) {
                Box(
                    Modifier
                        .weight(1f)
                        .btProbe("bt-field-input")
                        .heightIn(min = SelectSpec.Height)
                        .onPreviewKeyEvent { if (enabled) onKey(it) else false }
                        .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val e = awaitPointerEvent(PointerEventPass.Initial)
                                    when (e.type) {
                                        PointerEventType.Enter -> pointerOver[0] = true
                                        PointerEventType.Exit -> pointerOver[0] = false
                                    }
                                }
                            }
                        }
                        .clickable(source, indication = null, enabled = enabled, role = Role.DropdownList) {
                            if (open) close() else openList()
                        }
                        .semantics {
                            contentDescription = label
                            stateDescription = shown?.label ?: placeholder.orEmpty()
                            if (error != null) error(error)
                            if (open) collapse { close(); true } else expand { openList(); true }
                        }
                        .padding(start = BtSpace.space3 + SelectSpec.TextInset, end = SelectSpec.PaddingEnd),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BtText(
                        shown?.label ?: placeholder.orEmpty(),
                        Modifier.defaultMinSize(minWidth = widest),
                        style = textStyle,
                        // The placeholder is bundle.js's selected disabled <option>: drawn in the select's own ink.
                        color = c.ink,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
            // .bt-select-box .bt-caret { position: absolute; right: space-3 } (inside the 1px border)
            Caret(Modifier.align(Alignment.CenterEnd).padding(end = BtSpace.space3 + BtStroke.strokeHairline))
            AnchoredOverlay(
                open = open && enabled,
                onDismissRequest = { reason ->
                    // A press on the field itself is "outside" the list; its click toggles the list closed.
                    if (reason != OverlayDismissReason.OutsideClick || !pointerOver[0]) close()
                },
            ) {
                val listState = rememberLazyListState()
                LaunchedEffect(active) { if (active >= 0) listState.revealItem(active) }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .width(with(density) { boxWidthPx.toDp() })
                        .heightIn(max = SelectSpec.ListMaxHeight)
                        .btOverlayEnter()
                        .btOverlaySurface()
                        .semantics { contentDescription = SelectSpec.listDescription(label) },
                    contentPadding = PaddingValues(vertical = BtSpace.space1),
                ) {
                    itemsIndexed(options) { i, o ->
                        ListBoxRow(
                            active = i == active,
                            selected = i == selectedIndex,
                            enabled = o.enabled,
                            onClick = { pick(i) },
                            onHover = { if (o.enabled) active = i },
                            trailing = o.hint?.let { h ->
                                {
                                    BtText(
                                        h,
                                        style = Bt.type.code.merge(TextStyle(fontSize = SelectSpec.HintFontSize, fontWeight = SelectSpec.HintWeight)).forValue(),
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

/** A [Select] whose options are plain strings (each is both value and label). */
@JvmName("SelectOfStrings")
@Composable
public fun Select(
    label: String,
    options: List<String>,
    modifier: Modifier = Modifier,
    value: String? = null,
    onChange: (String) -> Unit = {},
    defaultValue: String? = null,
    placeholder: String? = null,
    hint: String? = null,
    error: String? = null,
    required: Boolean = false,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    hideLabel: Boolean = false,
    maxWidth: Dp = LocalFieldMaxWidth.current,
) {
    val mapped = remember(options) { options.map { SelectOption(it) } }
    Select(label, mapped, modifier, value, onChange, defaultValue, placeholder, hint, error, required, enabled, interactionSource, hideLabel, maxWidth)
}
