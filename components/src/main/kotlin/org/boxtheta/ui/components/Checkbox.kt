package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.BtStates
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.fieldDescriptionStyle
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.animateBtColor
import org.boxtheta.ui.theme.btFocusRing

/** Checkbox and radio geometry without a token (bundle.css `.bt-check*`, `.bt-radio`). */
internal object CheckSpec {
    /** `.bt-check { font-size: 14px; line-height: 20px }` (body font). */
    val FontSize = 14.sp
    val LineHeight = 20.sp

    /** `.bt-check-box, .bt-radio { width: 16px; height: 16px; margin: 2px 0 0 }` (border-box, 1px border). */
    val BoxSize = 16.dp
    val BoxMarginTop = 2.dp

    /** `.bt-check-box:checked::before`: an 8×4 content box with 2px left and bottom borders, `translateY(-1px) rotate(-45deg)`. */
    val TickWidth = 8.dp
    val TickHeight = 4.dp
    val TickLift = 1.dp
    const val TICK_ANGLE = -45f

    /** `.bt-check-box:indeterminate::before { width: 8px; height: 2px }`. */
    val BarWidth = 8.dp

    /** `.bt-radio:checked::before { width: 8px; height: 8px; border-radius: 50% }`. */
    val DotSize = 8.dp
}

/** The text style of a check label (`.bt-check`: body font, 14/20). */
@Composable
internal fun checkLabelStyle(): TextStyle = Bt.type.bodySm.merge(TextStyle(fontSize = CheckSpec.FontSize, lineHeight = CheckSpec.LineHeight))

/** The two marks a [CheckRow] can draw. */
internal enum class CheckKind { Checkbox, Radio }

/**
 * The 16 px box of a checkbox or radio (`.bt-check-box` / `.bt-radio`) with its mark: `surface-sunken` with a
 * `line-strong` border; a checked or indeterminate checkbox fills with `signal` and shows the `on-signal` tick
 * or bar; a checked radio gets a `signal` border and an 8 px `signal` dot. [hovered] (the whole label's hover)
 * turns the border `ink`, also over a checked box, as `.bt-check:hover .bt-check-box` outranks `:checked`.
 */
@Composable
internal fun CheckMarkBox(kind: CheckKind, state: ToggleableState, hovered: Boolean, focused: Boolean) {
    val c = Bt.colors
    val on = state != ToggleableState.Off
    val filled = kind == CheckKind.Checkbox && on
    val bg by animateBtColor(if (filled) c.signal else c.surfaceSunken, label = "checkBg")
    val border by animateBtColor(
        when {
            hovered -> c.ink
            on -> c.signal
            else -> c.lineStrong
        },
        label = "checkBorder",
    )
    val radius = if (kind == CheckKind.Radio) CheckSpec.BoxSize / 2 else BtRadius.radiusSm
    val shape = if (kind == CheckKind.Radio) CircleShape else RoundedCornerShape(BtRadius.radiusSm)
    val markColor = if (kind == CheckKind.Radio) c.signal else c.onSignal
    Box(
        Modifier
            .padding(top = CheckSpec.BoxMarginTop)
            .btProbe(if (kind == CheckKind.Radio) "bt-radio" else "bt-check-box")
            .size(CheckSpec.BoxSize)
            .btFocusRing(focused, radius)
            .background(bg, shape)
            .border(BtStroke.strokeHairline, border, shape)
            .drawBehind { drawCheckMark(kind, state, markColor) },
    )
}

/**
 * Library extension: the 16 px checkbox box alone, display only (no label, no focus, no input, no semantics), for
 * a control that handles input and semantics itself, such as a checkbox cell of an editable grid. Drawn exactly
 * as [Checkbox]'s box, without its 2 px top margin.
 */
@Composable
public fun CheckboxMark(checked: Boolean, modifier: Modifier = Modifier, indeterminate: Boolean = false, hovered: Boolean = false) {
    val state = when {
        indeterminate -> ToggleableState.Indeterminate
        checked -> ToggleableState.On
        else -> ToggleableState.Off
    }
    Box(modifier.layout { m, cs ->
        val p = m.measure(cs)
        val top = CheckSpec.BoxMarginTop.roundToPx()
        layout(p.width, p.height - top) { p.place(0, -top) }
    }) { CheckMarkBox(CheckKind.Checkbox, state, hovered, focused = false) }
}

/** The `::before` mark of a 16 px box, centred in its content box as `display: grid; place-content: center` does. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCheckMark(kind: CheckKind, state: ToggleableState, color: Color) {
    val cx = size.width / 2
    val cy = size.height / 2
    when {
        kind == CheckKind.Radio && state == ToggleableState.On -> drawCircle(color, CheckSpec.DotSize.toPx() / 2, Offset(cx, cy))
        kind == CheckKind.Checkbox && state == ToggleableState.Indeterminate -> {
            val w = CheckSpec.BarWidth.toPx()
            val h = BtStroke.strokeBracket.toPx() // height: 2px
            drawRect(color, Offset(cx - w / 2, cy - h / 2), Size(w, h))
        }
        kind == CheckKind.Checkbox && state == ToggleableState.On -> {
            // The border box of the ::before: 8×4 content + the 2px left and bottom borders = 10×6, centred.
            val stroke = BtStroke.strokeBracket.toPx()
            val w = CheckSpec.TickWidth.toPx() + stroke
            val h = CheckSpec.TickHeight.toPx() + stroke
            val left = cx - w / 2
            val top = cy - h / 2
            // transform: translateY(-1px) rotate(-45deg), about the box's centre.
            translate(top = -CheckSpec.TickLift.toPx()) {
                rotate(CheckSpec.TICK_ANGLE, pivot = Offset(cx, cy)) {
                    drawRect(color, Offset(left, top), Size(stroke, h)) // border-left
                    drawRect(color, Offset(left, top + h - stroke), Size(w, stroke)) // border-bottom
                }
            }
        }
    }
}

/**
 * The label row of a checkbox or radio (`.bt-check`): the box 2 px down, `space-2`, then the label (14/20, `ink`)
 * with an optional [hint] under it (13/18, `ink-muted`). [behavior] makes the whole row the hit area; the row is
 * at 40 % when [dimmed].
 */
@Composable
internal fun CheckRow(
    kind: CheckKind,
    label: String,
    hint: String?,
    state: ToggleableState,
    hovered: Boolean,
    focused: Boolean,
    dimmed: Boolean,
    modifier: Modifier,
    behavior: Modifier,
) {
    val c = Bt.colors
    Row(
        modifier
            .btProbe("bt-check")
            .alpha(if (dimmed) BtStates.DISABLED_ALPHA else 1f)
            .then(behavior),
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space2),
        verticalAlignment = Alignment.Top,
    ) {
        CheckMarkBox(kind, state, hovered, focused)
        Column(Modifier.weight(1f, fill = false).btProbe("bt-check-text")) {
            BtText(label, style = checkLabelStyle(), color = c.ink)
            if (hint != null) BtText(hint, Modifier.btProbe("bt-check-hint"), style = fieldDescriptionStyle(), color = c.inkMuted)
        }
    }
}

/**
 * The input behaviour of a check row: a Tab stop when [active] that [onActivate]s on a click anywhere on the row
 * or on Space (Enter does nothing, as for a native checkbox or radio, and is left to the parent); hover is
 * reported to [source] even when inactive (`:hover` matches disabled labels too). [state] is the checkbox's
 * toggleable state (null for a radio, which reports `selected` instead).
 */
@Composable
internal fun Modifier.checkBehavior(
    active: Boolean,
    source: MutableInteractionSource,
    role: Role,
    state: ToggleableState?,
    onActivate: () -> Unit,
): Modifier {
    val action by rememberUpdatedState(onActivate)
    return this
        .pointerHoverIcon(if (active) PointerIcon.Hand else PointerIcon.Default)
        .hoverable(source)
        .onKeyEvent { e ->
            val plain = !e.isCtrlPressed && !e.isMetaPressed && !e.isAltPressed
            if (active && plain && e.key == Key.Spacebar) {
                if (e.type == KeyEventType.KeyDown) action()
                true
            } else {
                false
            }
        }
        .focusable(enabled = active, interactionSource = source)
        .pointerInput(active) { if (active) detectTapGestures(onTap = { action() }) }
        .semantics(mergeDescendants = true) {
            this.role = role
            if (state != null) toggleableState = state
            if (active) onClick { action(); true } else disabled()
        }
}

/**
 * A single on/off choice, or one of many independent ones: a 16 px square box (`radius-sm`), filled with
 * `signal` and an `on-signal` tick when checked, beside a [label] and an optional [hint]. The whole label is the
 * hit area; Space toggles when it has focus (Enter does not, as for a native checkbox). Controlled with
 * [checked] and [onChange]; uncontrolled from [defaultChecked] when [checked] is null ([onChange] still reports
 * every change). [indeterminate] shows a bar instead of the tick (a parent of partly selected children); as on
 * the web, a click clears it until [indeterminate] changes again and reports `!checked`. Disabled, the row is
 * at 40 % and skipped by Tab; inside a disabled [Fieldset] it is disabled too. [interactionSource] receives the
 * row's hover and focus (galleries force states through it).
 *
 * Use a [Switch] when the change takes effect immediately, a Checkbox when it is submitted with a form.
 */
@Composable
public fun Checkbox(
    label: String,
    modifier: Modifier = Modifier,
    checked: Boolean? = null,
    onChange: (Boolean) -> Unit = {},
    defaultChecked: Boolean = false,
    indeterminate: Boolean = false,
    hint: String? = null,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
) {
    var inner by remember { mutableStateOf(defaultChecked) }
    val current = checked ?: inner
    // The DOM `indeterminate` flag: set from the prop when it changes, cleared by a click.
    var showIndeterminate by remember(indeterminate) { mutableStateOf(indeterminate) }
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val focused by source.collectIsFocusedAsState()
    val active = enabled && LocalBtFieldsetEnabled.current
    val state = when {
        showIndeterminate -> ToggleableState.Indeterminate
        current -> ToggleableState.On
        else -> ToggleableState.Off
    }
    CheckRow(
        kind = CheckKind.Checkbox,
        label = label,
        hint = hint,
        state = state,
        hovered = hovered,
        focused = focused && active,
        dimmed = !enabled,
        modifier = modifier,
        behavior = Modifier.checkBehavior(active, source, Role.Checkbox, state) {
            val next = !current
            if (checked == null) inner = next
            showIndeterminate = false
            onChange(next)
        },
    )
}
