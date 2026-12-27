package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import org.boxtheta.ui.components.primitives.BtStates
import org.boxtheta.ui.components.primitives.RovingOrientation
import org.boxtheta.ui.components.primitives.btCssTextAdvance
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.rememberRovingFocusState
import org.boxtheta.ui.components.primitives.rovingFocusGroup
import org.boxtheta.ui.components.primitives.rovingFocusItem
import org.boxtheta.ui.components.primitives.startOffset
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.animateBtColor
import org.boxtheta.ui.theme.btFocusRing
import kotlin.math.roundToInt

/** SegmentedControl sizes (`index.d.ts` SegmentedControlProps.size): `md` 36 px, `sm` 28 px for dense toolbars. */
public enum class SegmentedControlSize { Sm, Md }

/** SegmentedControl values bundle.css sets without a token (`.bt-segment`, `.bt-segmented-sm .bt-segment`). */
internal object SegmentedSpec {
    /** Segment height inside the control's 1px border: 34 px (`sm` 26 px), so the control is `control-md` (`control-sm`) tall. */
    fun segmentHeight(size: SegmentedControlSize): Dp = when (size) {
        SegmentedControlSize.Md -> 34.dp
        SegmentedControlSize.Sm -> 26.dp
    }

    /** `padding: 0 var(--space-3)` (`sm`: `space-2`). */
    fun padding(size: SegmentedControlSize): Dp = when (size) {
        SegmentedControlSize.Md -> BtSpace.space3
        SegmentedControlSize.Sm -> BtSpace.space2
    }

    /** `font-size: 13px` (`sm`: 12px); mono, weight 500. */
    fun fontSize(size: SegmentedControlSize): TextUnit = when (size) {
        SegmentedControlSize.Md -> 13.sp
        SegmentedControlSize.Sm -> 12.sp
    }
}

/**
 * One choice out of two to four, every option visible: a radio group drawn as joined square segments, the chosen
 * one filled in `ink`. [label] is the group's accessible name. [options] are the choices ([SelectOption]: value,
 * label, enabled; `hint` is not shown). Controlled with [value] and [onChange]; uncontrolled from [defaultValue]
 * (else the first option) when [value] is null. One Tab stop (the chosen segment); ←/→ (and ↑/↓), Home and End
 * move and choose at once, wrapping and skipping disabled options; click, Space or Enter choose. [enabled] false
 * disables every segment.
 */
@Composable
public fun SegmentedControl(
    label: String,
    options: List<SelectOption>,
    modifier: Modifier = Modifier,
    value: String? = null,
    onChange: (String) -> Unit = {},
    defaultValue: String? = null,
    size: SegmentedControlSize = SegmentedControlSize.Md,
    enabled: Boolean = true,
) {
    val c = Bt.colors
    var inner by remember { mutableStateOf(defaultValue ?: options.firstOrNull()?.value) }
    val current = value ?: inner
    val selectedIndex = options.indexOfFirst { it.value == current }
    fun isEnabled(i: Int) = enabled && options.getOrNull(i)?.enabled == true
    fun select(i: Int) {
        val o = options.getOrNull(i) ?: return
        if (!isEnabled(i)) return
        if (value == null) inner = o.value
        onChange(o.value)
    }
    val roving = rememberRovingFocusState(selectedIndex.coerceAtLeast(0))
    // The Tab stop is the chosen segment (bundle.js: tabIndex 0 on the checked radio), also after an outside change.
    LaunchedEffect(selectedIndex) { if (selectedIndex >= 0) roving.activeIndex = selectedIndex }

    val textStyle = Bt.type.code.merge(TextStyle(fontSize = SegmentedSpec.fontSize(size), fontWeight = ButtonSpec.Weight))
        .copy(lineHeight = TextUnit.Unspecified) // a button's line-height: normal
    val pad = SegmentedSpec.padding(size)
    val line = BtStroke.strokeHairline
    // Each segment's CSS width, unrounded: text advance + padding + its 1px left border (all but the first).
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val widths = remember(options, textStyle, density, measurer, size) {
        options.mapIndexed { i, o ->
            val text = with(density) { btCssTextAdvance(measurer, o.label, textStyle, density).toDp() }
            text + pad * 2 + if (i > 0) line else 0.dp
        }
    }
    val shape = RoundedCornerShape(BtRadius.radiusSm)

    Layout(
        content = {
            options.forEachIndexed { i, o ->
                Segment(
                    label = o.label,
                    index = i,
                    selected = i == selectedIndex,
                    enabled = isEnabled(i),
                    height = SegmentedSpec.segmentHeight(size),
                    textStyle = textStyle,
                    modifier = Modifier.rovingFocusItem(roving, i),
                    onSelect = { select(i) },
                )
            }
        },
        modifier = modifier
            .btProbe("bt-segmented")
            .background(c.surface, shape)
            .border(line, c.lineStrong, shape)
            .padding(line)
            .semantics { contentDescription = label }
            .selectableGroup()
            .onKeyEvent { e ->
                // bundle.js also takes ↓ / ↑ as next / previous, which the horizontal roving group does not.
                if (e.type != KeyEventType.KeyDown || e.isCtrlPressed || e.isMetaPressed || e.isAltPressed) return@onKeyEvent false
                val direction = when (e.key) {
                    Key.DirectionDown -> 1
                    Key.DirectionUp -> -1
                    else -> return@onKeyEvent false
                }
                roving.moveTo(roving.nextEnabled(roving.tabStop, direction))
                true
            }
            .rovingFocusGroup(
                roving, options.size, RovingOrientation.Horizontal, wrap = true,
                isEnabled = ::isEnabled, selectOnMove = true, onSelect = ::select,
            ),
    ) { measurables, constraints ->
        // The browser lays the segments out at fractional widths (47.41, 48.41, …) and paints their edges on whole
        // CSS px (at 2x too); rounding each width would add up. Place every edge at its cumulative position rounded
        // to a whole dp instead.
        val edges = IntArray(measurables.size + 1)
        var x = 0f
        widths.forEachIndexed { i, w ->
            x += w.value
            edges[i + 1] = x.roundToInt().dp.roundToPx()
        }
        val placeables = measurables.mapIndexed { i, m ->
            val w = (edges[i + 1] - edges[i]).coerceAtLeast(0)
            m.measure(Constraints.fixed(w, SegmentedSpec.segmentHeight(size).roundToPx()))
        }
        val h = placeables.maxOfOrNull { it.height } ?: 0
        layout(edges.last(), h) { placeables.forEachIndexed { i, p -> p.placeRelative(edges[i], 0) } }
    }
}

/** [SegmentedControl] with plain string options (value = label). */
@JvmName("SegmentedControlOfStrings")
@Composable
public fun SegmentedControl(
    label: String,
    options: List<String>,
    modifier: Modifier = Modifier,
    value: String? = null,
    onChange: (String) -> Unit = {},
    defaultValue: String? = null,
    size: SegmentedControlSize = SegmentedControlSize.Md,
    enabled: Boolean = true,
) {
    val mapped = remember(options) { options.map { SelectOption(it) } }
    SegmentedControl(label, mapped, modifier, value, onChange, defaultValue, size, enabled)
}

/** One `.bt-segment`: `role="radio"` button; `ink` fill when [selected], `surface-raised` on hover, 40 % when disabled. */
@Composable
private fun Segment(
    label: String,
    index: Int,
    selected: Boolean,
    enabled: Boolean,
    height: Dp,
    textStyle: TextStyle,
    modifier: Modifier,
    onSelect: () -> Unit,
) {
    val c = Bt.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val focused by source.collectIsFocusedAsState()
    // `[aria-checked=true]` comes after `:hover` in bundle.css, so the chosen segment stays ink on hover.
    val bg by animateBtColor(
        when {
            selected -> c.ink
            hovered -> c.surfaceRaised
            else -> Color.Transparent
        },
        label = "segmentBg",
    )
    val fg by animateBtColor(
        when {
            selected -> c.surface
            hovered -> c.ink
            else -> c.inkMuted
        },
        label = "segmentFg",
    )
    val border = c.lineStrong
    Box(
        modifier
            .btProbe("bt-segment")
            .zIndex(if (focused) 1f else 0f) // :focus-visible { position: relative; z-index: 1 }: the ring over the neighbours
            .height(height)
            .btFocusRing(focused && enabled, BtRadius.radius0)
            .alpha(if (enabled) 1f else BtStates.DISABLED_ALPHA)
            .background(bg)
            // border-left (at the start): 1px solid line-strong on every segment but the first, painted over the
            // background
            .drawBehind {
                val w = BtStroke.strokeHairline.toPx()
                if (index > 0) drawRect(border, startOffset(0f, w), Size(w, size.height))
            }
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .then(if (enabled) Modifier else Modifier.hoverable(source)) // :hover also matches a disabled button
            .selectable(
                selected = selected,
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onSelect,
            )
            .padding(start = if (index > 0) BtStroke.strokeHairline else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        BtText(label, style = textStyle, color = fg, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
    }
}
