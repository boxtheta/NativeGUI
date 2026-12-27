package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.BtStates
import org.boxtheta.ui.components.primitives.btCssLineBox
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.rememberBtTextWidth
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtMotion
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.animateBtColor
import org.boxtheta.ui.theme.animateBtFloat
import org.boxtheta.ui.theme.btFocusRing
import kotlin.math.roundToInt

/** Switch geometry without a token (bundle.css `.bt-switch*`). */
private object SwitchSpec {
    /** `.bt-switch { width: 34px; height: 20px }` (border-box, 1px border). */
    val TrackWidth = 34.dp
    val TrackHeight = 20.dp

    /** `.bt-switch-thumb { top: 3px; left: 3px; width: 12px; height: 12px; border-radius: 1px }` (inside the border). */
    val ThumbInset = 3.dp
    val ThumbSize = 12.dp
    val ThumbRadius = 1.dp

    /** `[aria-checked=true] .bt-switch-thumb { transform: translateX(14px) }`. */
    val ThumbTravel = 14.dp

    /** `.bt-switch-row { font-size: 14px }` (body font, `line-height: normal`). */
    val LabelFontSize = 14.sp

    /** `.bt-switch-state { font-size: 11px; letter-spacing: .08em; min-width: 3ch }` (mono). */
    val StateFontSize = 11.sp
    const val STATE_TRACKING_EM = 0.08f
    const val STATE_MIN_CH = "000" // 3ch: three advances of "0"

    /** The readout's text, upper case as bundle.js writes it. */
    val ON: String get() = Texts.controls.switch.on
    val OFF: String get() = Texts.controls.switch.off
}

/**
 * An on/off setting that takes effect immediately: a square 34×20 track with a square thumb (`signal` track and
 * `on-signal` thumb when on), the [label] beside it and, with [showState], a mono ON / OFF readout in
 * `ink-faint`, so the state never depends on colour. The track is the control (`role="switch"`): click, Space or
 * Enter toggles it, and a click on the label does too. The thumb slides in `duration-base` with the system's
 * easing (snapping under reduced motion). Controlled with [checked] and [onChange]; uncontrolled from
 * [defaultChecked] when [checked] is null ([onChange] still reports every change). Disabled, the track is at
 * 40 % (as bundle.css dims only the button) and skipped by Tab; inside a disabled [Fieldset] it is disabled
 * too. [interactionSource] receives the track's hover, press and focus.
 *
 * Assistive technology is told the [label], or [accessibleName] in its place: in a list whose switches all say "On",
 * give each the name of what it switches. The label that is drawn is then not read at all.
 */
@Composable
public fun Switch(
    label: String,
    modifier: Modifier = Modifier,
    checked: Boolean? = null,
    onChange: (Boolean) -> Unit = {},
    defaultChecked: Boolean = false,
    enabled: Boolean = true,
    showState: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    accessibleName: String? = null,
) {
    val c = Bt.colors
    var inner by remember { mutableStateOf(defaultChecked) }
    val on = checked ?: inner
    val active = enabled && LocalBtFieldsetEnabled.current
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val toggle by rememberUpdatedState<(Boolean) -> Unit>({ next ->
        if (checked == null) inner = next
        onChange(next)
    })

    // transition: background-color / border-color 160ms linear; the thumb's transform 160ms on the system curve.
    val trackBg by animateBtColor(if (on) c.signal else c.surfaceSunken, BtMotion.durationBase, "switchBg")
    val trackBorder by animateBtColor(if (on) c.signal else c.lineStrong, BtMotion.durationBase, "switchBorder")
    val thumbColor by animateBtColor(if (on) c.onSignal else c.inkMuted, BtMotion.durationBase, "switchThumb")
    val travel by animateBtFloat(if (on) 1f else 0f, label = "switchThumbX")
    val shape = RoundedCornerShape(BtRadius.radiusSm)

    Row(
        modifier.btProbe("bt-switch-row"),
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .btProbe("bt-switch")
                .size(SwitchSpec.TrackWidth, SwitchSpec.TrackHeight)
                .btFocusRing(focused && active, BtRadius.radiusSm)
                .alpha(if (enabled) 1f else BtStates.DISABLED_ALPHA)
                .background(trackBg, shape)
                .border(BtStroke.strokeHairline, trackBorder, shape)
                .pointerHoverIcon(if (active) PointerIcon.Hand else PointerIcon.Default)
                .toggleable(
                    value = on,
                    interactionSource = source,
                    indication = null,
                    enabled = active,
                    role = Role.Switch,
                    onValueChange = { toggle(it) },
                )
                .semantics { contentDescription = accessibleName ?: label },
        ) {
            Box(
                Modifier
                    .offset {
                        val inset = (BtStroke.strokeHairline + SwitchSpec.ThumbInset).toPx()
                        IntOffset((inset + SwitchSpec.ThumbTravel.toPx() * travel).roundToInt(), inset.roundToInt())
                    }
                    .btProbe("bt-switch-thumb")
                    .size(SwitchSpec.ThumbSize)
                    .background(thumbColor, RoundedCornerShape(SwitchSpec.ThumbRadius)),
            )
        }
        val labelStyle = Bt.type.bodySm.merge(TextStyle(fontSize = SwitchSpec.LabelFontSize)).copy(lineHeight = TextUnit.Unspecified)
        BtText(
            label,
            Modifier
                .btProbe("bt-switch-label")
                .oneLineBox(rememberCssNormalLineHeight(labelStyle))
                .btCssOneLineWidth(label, labelStyle)
                .pointerHoverIcon(PointerIcon.Hand) // `.bt-switch-label { cursor: pointer }`
                // <label for>: a click on the label clicks the switch. The switch carries the name for assistive technology.
                .pointerInput(active, on) { if (active) detectTapGestures(onTap = { toggle(!on) }) }
                .clearAndSetSemantics { },
            style = labelStyle,
            color = c.ink,
        )
        if (showState) {
            val stateStyle = Bt.type.code.merge(
                TextStyle(fontSize = SwitchSpec.StateFontSize, letterSpacing = SwitchSpec.STATE_TRACKING_EM.em),
            ).copy(lineHeight = TextUnit.Unspecified)
            val text = if (on) SwitchSpec.ON else SwitchSpec.OFF
            val minWidth = rememberBtTextWidth(SwitchSpec.STATE_MIN_CH, stateStyle.copy(letterSpacing = 0.em))
            BtText(
                text,
                Modifier
                    .btProbe("bt-switch-state")
                    .btCssLineBox(rememberCssNormalLineHeight(stateStyle))
                    .widthIn(min = minWidth)
                    .btCssTextWidth(text, stateStyle)
                    .clearAndSetSemantics { }, // aria-hidden: the switch reports its state
                style = stateStyle,
                color = c.inkFaint,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
            )
        }
    }
}

/**
 * [btCssLineBox] for text that may wrap: one line gets a box exactly [lineHeight] tall (the CSS `normal` line
 * height, below the font's unrounded ascent + descent that Skia keeps); wrapped text keeps its natural height.
 */
private fun Modifier.oneLineBox(lineHeight: TextUnit): Modifier = layout { m, c ->
    val p = m.measure(c.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    if (p[FirstBaseline] != p[LastBaseline]) return@layout layout(p.width, p.height) { p.place(0, 0) }
    val h = lineHeight.roundToPx()
    layout(p.width, h) { p.place(0, (h - p.height) / 2) }
}
