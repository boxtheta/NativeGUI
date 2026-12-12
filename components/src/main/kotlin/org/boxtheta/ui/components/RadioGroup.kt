package org.boxtheta.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.LayoutDirection
import org.boxtheta.ui.components.primitives.BtStates
import org.boxtheta.ui.components.primitives.RovingFocusState
import org.boxtheta.ui.components.primitives.RovingOrientation
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.rememberRovingFocusState
import org.boxtheta.ui.components.primitives.rovingFocusGroup
import org.boxtheta.ui.components.primitives.rovingFocusItem
import org.boxtheta.ui.theme.BtSpace

/** RadioGroup geometry without a token (bundle.css `.bt-radiogroup*`). */
private object RadioGroupSpec {
    /** `.bt-radiogroup legend { margin-bottom: space-2 }`. */
    val LegendGap = BtSpace.space2

    /** `.bt-radiogroup-items { gap: space-2 }`; inline: `gap: space-2 space-6` (rows, columns). */
    val ItemGap = BtSpace.space2
    val InlineColumnGap = BtSpace.space6
}

/**
 * One choice from a short list ([options], all visible), as a native radio group in a `fieldset`: an optional
 * [label] as its legend in the `label` style, then one round radio per option with its label and optional hint
 * (the option's `hint`), stacked `space-2` apart or, with [inline], in a wrapping row (`space-6` between
 * columns). Radios are round: the one deliberate exception to "square by default". More than five options:
 * use a Select.
 *
 * The group is one Tab stop, on the selected option (else the first enabled one). Every arrow key moves to the
 * next (↓ →) or previous (↑ ←) enabled option and selects it, wrapping at the ends as native radios do;
 * Home/End go to the first/last enabled option; Space selects the focused option; a click anywhere on an
 * option's label selects it. Disabled options are skipped. Controlled with [value] and [onChange]; uncontrolled
 * from [defaultValue] (none selected when null) when [value] is null; [onChange] reports each new selection.
 * [enabled] false disables every option and dims the group to 40 % (the web version leaves it at full
 * opacity, as bundle.css has no rule for a disabled radio group). [name] is the native group name; it has no
 * effect here beyond identifying the group. [interactionSources] receive each option's hover and focus, keyed
 * by option value (galleries force states through them).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
public fun RadioGroup(
    options: List<SelectOption>,
    modifier: Modifier = Modifier,
    label: String? = null,
    value: String? = null,
    onChange: (String) -> Unit = {},
    defaultValue: String? = null,
    name: String? = null,
    inline: Boolean = false,
    enabled: Boolean = true,
    interactionSources: Map<String, MutableInteractionSource> = emptyMap(),
) {
    var inner by remember { mutableStateOf(defaultValue) }
    val current = value ?: inner
    val selectedIndex = options.indexOfFirst { it.value == current }
    val groupActive = enabled && LocalBtFieldsetEnabled.current
    fun isEnabled(i: Int) = groupActive && options.getOrNull(i)?.enabled == true
    val roving = rememberRovingFocusState(selectedIndex.coerceAtLeast(0))
    // The Tab stop follows a new selection (one set by the owner too), not focus that a controlled owner did not follow.
    val synced = remember { intArrayOf(selectedIndex) }
    SideEffect {
        if (selectedIndex != synced[0]) {
            synced[0] = selectedIndex
            if (selectedIndex >= 0) roving.activeIndex = selectedIndex
        }
    }

    fun select(i: Int) {
        if (!isEnabled(i)) return
        val next = options[i].value
        if (value == null) inner = next
        if (next != current) onChange(next)
    }

    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val items: @Composable () -> Unit = {
        options.forEachIndexed { i, o ->
            RadioItem(
                option = o,
                index = i,
                selected = i == selectedIndex,
                active = isEnabled(i),
                dimmed = enabled && !o.enabled,
                roving = roving,
                source = interactionSources[o.value],
                stretch = !inline,
                onSelect = {
                    select(i)
                    roving.focus(i)
                },
            )
        }
    }
    Column(
        modifier
            .width(IntrinsicSize.Max) // shrink-to-fit unless the caller sets a width
            .btProbe("bt-radiogroup")
            .alpha(if (enabled) 1f else BtStates.DISABLED_ALPHA)
            .semantics { if (!groupActive) disabled() },
    ) {
        if (label != null) FieldsetLegend(label, Modifier.padding(bottom = RadioGroupSpec.LegendGap))
        val group = Modifier
            .fillMaxWidth()
            .btProbe("bt-radiogroup-items")
            .selectableGroup()
            // ← and → work in a vertical group too, as for native radios (the roving group handles ↑ ↓ Home End).
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown || e.isCtrlPressed || e.isMetaPressed || e.isAltPressed) return@onKeyEvent false
                val dir = when (e.key) {
                    Key.DirectionRight -> if (rtl) -1 else 1
                    Key.DirectionLeft -> if (rtl) 1 else -1
                    else -> return@onKeyEvent false
                }
                val to = roving.nextEnabled(roving.tabStop, dir)
                if (to >= 0 && roving.focus(to)) select(to)
                true
            }
            .rovingFocusGroup(
                roving,
                itemCount = options.size,
                orientation = RovingOrientation.Vertical,
                wrap = true,
                isEnabled = ::isEnabled,
                selectOnMove = true,
                onSelect = ::select,
            )
        if (inline) {
            FlowRow(
                group,
                horizontalArrangement = Arrangement.spacedBy(RadioGroupSpec.InlineColumnGap),
                verticalArrangement = Arrangement.spacedBy(RadioGroupSpec.ItemGap),
            ) { items() }
        } else {
            Column(group, verticalArrangement = Arrangement.spacedBy(RadioGroupSpec.ItemGap)) { items() }
        }
    }
}

/** A [RadioGroup] whose options are plain strings (each is both value and label). */
@JvmName("RadioGroupOfStrings")
@Composable
public fun RadioGroup(
    options: List<String>,
    modifier: Modifier = Modifier,
    label: String? = null,
    value: String? = null,
    onChange: (String) -> Unit = {},
    defaultValue: String? = null,
    name: String? = null,
    inline: Boolean = false,
    enabled: Boolean = true,
    interactionSources: Map<String, MutableInteractionSource> = emptyMap(),
) {
    val mapped = remember(options) { options.map { SelectOption(it) } }
    RadioGroup(mapped, modifier, label, value, onChange, defaultValue, name, inline, enabled, interactionSources)
}

/** One option of a [RadioGroup]: a `.bt-check` label holding a round `.bt-radio`. */
@Composable
private fun RadioItem(
    option: SelectOption,
    index: Int,
    selected: Boolean,
    active: Boolean,
    dimmed: Boolean,
    roving: RovingFocusState,
    source: MutableInteractionSource?,
    stretch: Boolean,
    onSelect: () -> Unit,
) {
    val src = source ?: remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    val focused by src.collectIsFocusedAsState()
    val state = if (selected) ToggleableState.On else ToggleableState.Off
    CheckRow(
        kind = CheckKind.Radio,
        label = option.label,
        hint = option.hint,
        state = state,
        hovered = hovered,
        focused = focused && active,
        dimmed = dimmed,
        // The items are grid items (stretched to the group's width) unless the group is inline.
        modifier = if (stretch) Modifier.fillMaxWidth() else Modifier,
        behavior = Modifier
            .rovingFocusItem(roving, index)
            .checkBehavior(active, src, Role.RadioButton, null, onSelect)
            .semantics { this.selected = selected },
    )
}
