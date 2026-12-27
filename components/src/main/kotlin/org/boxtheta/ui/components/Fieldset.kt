package org.boxtheta.ui.components

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import org.boxtheta.ui.components.primitives.BtStates
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.fieldDescriptionStyle
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.btUppercase
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import kotlin.math.max

/**
 * False inside a disabled [Fieldset] (the native `fieldset[disabled]` disables every control inside). Controls
 * read it as part of their `enabled` state: [Checkbox], [RadioGroup] and [Switch] do. The fieldset also blocks
 * pointer input, keys and Tab for every control inside, so controls that do not read it are inert as well.
 */
public val LocalBtFieldsetEnabled: ProvidableCompositionLocal<Boolean> = compositionLocalOf { true }

/** Fieldset geometry without a token (bundle.css `.bt-fieldset*`, `legend`). */
private object FieldsetSpec {
    /** `.bt-fieldset > legend { margin-bottom: space-2 }`; `.bt-fieldset > .bt-field-desc { margin: 0 0 space-3 }`. */
    val LegendGap = BtSpace.space2
    val HintGap = BtSpace.space3

    /** `.bt-fieldset-body { gap: space-4 }` (and the inline flex row's row and column gaps). */
    val BodyGap = BtSpace.space4
}

/**
 * The legend of a fieldset (`legend.bt-field-label`): the `label` style, UPPERCASE, `ink-muted`, as wide as its
 * text. Read as written and marked as a heading, so the group name is announced with the controls under it.
 */
@Composable
internal fun FieldsetLegend(text: String, modifier: Modifier = Modifier) {
    BtText(
        btUppercase("label", text),
        modifier
            .btProbe("bt-field-label")
            .clearAndSetSemantics { this.text = AnnotatedString(text); heading() },
        style = Bt.type.label,
        color = Bt.colors.inkMuted,
    )
}

/**
 * A named group of form controls (a native `fieldset`): an optional [legend] in the `label` style, an optional
 * [hint] under it (`.bt-field-desc`), then the controls of [content] stacked with `space-4` between them, each
 * stretched to the group's width as a grid stretches its items (a field still stops at its 320 px cap). With
 * [inline] they flow in a wrapping row instead, `space-4` apart, aligned on their bottom edges (bundle.css
 * `align-items: flex-end`). No border and no ground. Like the block-level `fieldset` it fills the width it is
 * given; pass a width in [modifier] to narrow it.
 *
 * [enabled] false dims the whole group to 40 % and disables every control inside: pointer input and keys are
 * blocked, Tab passes over the group, and controls that read [LocalBtFieldsetEnabled] report themselves
 * disabled. A [RadioGroup] already is a fieldset: do not wrap one in another.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
public fun Fieldset(
    modifier: Modifier = Modifier,
    legend: String? = null,
    hint: String? = null,
    inline: Boolean = false,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val parentEnabled = LocalBtFieldsetEnabled.current
    val active = enabled && parentEnabled
    Box(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .btProbe("bt-fieldset")
                .alpha(if (enabled) 1f else BtStates.DISABLED_ALPHA)
                .then(if (active) Modifier else Modifier.inertGroup()),
        ) {
            if (legend != null) FieldsetLegend(legend, Modifier.padding(bottom = FieldsetSpec.LegendGap))
            if (hint != null) {
                BtText(
                    hint,
                    Modifier.fillMaxWidth().padding(bottom = FieldsetSpec.HintGap).btProbe("bt-field-desc"),
                    style = fieldDescriptionStyle(),
                    color = Bt.colors.inkMuted,
                )
            }
            CompositionLocalProvider(LocalBtFieldsetEnabled provides active) {
                if (inline) {
                    FlowRow(
                        Modifier.fillMaxWidth().btProbe("bt-fieldset-body"),
                        horizontalArrangement = Arrangement.spacedBy(FieldsetSpec.BodyGap),
                        verticalArrangement = Arrangement.spacedBy(FieldsetSpec.BodyGap),
                        itemVerticalAlignment = Alignment.Bottom,
                    ) { content() }
                } else {
                    StretchColumn(Modifier.fillMaxWidth().btProbe("bt-fieldset-body"), FieldsetSpec.BodyGap, content)
                }
            }
        }
        // Over the group, so no control inside sees a press or the hover (`fieldset:disabled` controls ignore both).
        if (!active) Box(Modifier.matchParentSize().blockPointer())
    }
}

/** Blocks keys (except Tab, so focus can leave), focus entry by Tab, and reports the group disabled. */
private fun Modifier.inertGroup(): Modifier = this
    .semantics { disabled() }
    .onPreviewKeyEvent { it.key != Key.Tab }
    .focusProperties { onEnter = { cancelFocusChange() } }
    .focusGroup()

/** Consumes every pointer event that reaches this element. */
private fun Modifier.blockPointer(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}

/**
 * A grid column (`display: grid; gap`): children one under the other, [gap] apart, each measured at the full
 * width (`justify-items: stretch`) when the width is bounded; a child with its own max width keeps it.
 */
@Composable
private fun StretchColumn(modifier: Modifier, gap: Dp, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val childConstraints = Constraints(
            minWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else 0,
            maxWidth = constraints.maxWidth,
        )
        val placeables = measurables.map { it.measure(childConstraints) }
        val width = max(constraints.minWidth, placeables.maxOfOrNull { it.width } ?: 0).coerceAtMost(constraints.maxWidth)
        val height = (placeables.sumOf { it.height } + gapPx * (placeables.size - 1).coerceAtLeast(0))
            .coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            var y = 0
            placeables.forEach { p ->
                p.placeRelative(0, y)
                y += p.height + gapPx
            }
        }
    }
}
