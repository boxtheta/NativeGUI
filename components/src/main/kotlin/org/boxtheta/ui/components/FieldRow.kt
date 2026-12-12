package org.boxtheta.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ParentDataModifierNode
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import org.boxtheta.ui.components.primitives.FieldBoxCarrier
import org.boxtheta.ui.components.primitives.FieldBoxPresence
import org.boxtheta.ui.components.primitives.controlBox
import org.boxtheta.ui.components.primitives.hasFieldBox
import org.boxtheta.ui.theme.BtSpace
import kotlin.math.max
import kotlin.math.round

/** The content of a [FieldRow]. */
@Stable
public interface FieldRowScope {
    /**
     * Makes this control take a share of the row's free width, by [weight] among the row's weighted controls (the
     * width the others leave, less the spacing). Put it first in the control's modifier, e.g.
     * `TextField("File", Modifier.weight(1f))`. A field keeps its own `maxWidth` ([LocalFieldMaxWidth][org.boxtheta.ui.components.primitives.LocalFieldMaxWidth],
     * 320 dp in a plain form): pass `maxWidth = Dp.Unspecified` to the field, or provide it around the row, to let it
     * grow past it.
     */
    public fun Modifier.weight(weight: Float = 1f): Modifier {
        require(weight > 0f) { "weight must be positive, was $weight" }
        return this.then(FieldRowWeightElement(weight))
    }
}

private object FieldRowScopeImpl : FieldRowScope

/** What [FieldRowScope.weight] sets on a control, and a field's [FieldBoxPresence] (parent data). */
private class FieldRowItemData(var weight: Float = 0f, override var fieldBox: FieldBoxPresence? = null) : FieldBoxCarrier

private class FieldRowWeightElement(val weight: Float) : ModifierNodeElement<FieldRowWeightNode>() {
    override fun create() = FieldRowWeightNode(weight)
    override fun update(node: FieldRowWeightNode) { node.weight = weight }
    override fun equals(other: Any?) = other is FieldRowWeightElement && other.weight == weight
    override fun hashCode() = weight.hashCode()
}

private class FieldRowWeightNode(var weight: Float) : Modifier.Node(), ParentDataModifierNode {
    override fun Density.modifyParentData(parentData: Any?): Any =
        (parentData as? FieldRowItemData ?: FieldRowItemData(fieldBox = (parentData as? FieldBoxCarrier)?.fieldBox)).also { it.weight = weight }
}

/**
 * A row of form controls lined up on their fields' boxes (library extension), for a field with a button beside it
 * (`FieldRow { TextField("File", Modifier.weight(1f), error = err); Button("Browse…", ::browse) }`) or fields side
 * by side. Every field's box ([org.boxtheta.ui.components.primitives.FieldBox]: the input well, between the label
 * and the hint or error) starts on one line, below the tallest label; any other control (a Button, an IconButton,
 * a Switch) is centred on the band the boxes make, so a `md` button sits level with a field's box whatever the
 * labels, hints and errors around it. A hint or error hangs below its own field and makes the row taller, without
 * moving anything. Without fields the controls are centred on the row. This is the same control band a
 * [Toolbar] lines its controls up by.
 *
 * The controls are laid out left to right with [spacing] between them (`space-2` by default, a Toolbar's gap), in
 * one row: they do not wrap. [FieldRowScope.weight] lets a control take the free width. A field must be the row's
 * direct child (as for `weight`): a field wrapped in a Box is lined up as a plain control, by its whole height.
 */
@Composable
public fun FieldRow(
    modifier: Modifier = Modifier,
    spacing: Dp = BtSpace.space2,
    content: @Composable FieldRowScope.() -> Unit,
) {
    Layout(content = { FieldRowScopeImpl.content() }, modifier = modifier) { measurables, constraints ->
        val gap = spacing.roundToPx()
        val data = measurables.map { it.parentData as? FieldRowItemData }
        val fields = BooleanArray(measurables.size) { hasFieldBox(measurables[it].parentData) }
        fun weightOf(i: Int) = data[i]?.weight ?: 0f
        val bounded = constraints.hasBoundedWidth
        val placeables = arrayOfNulls<Placeable>(measurables.size)
        var remaining = if (bounded) max(0, constraints.maxWidth - gap * max(0, measurables.size - 1)) else Constraints.Infinity
        // Controls without a weight first, at their own width; then the weighted ones share what is left.
        measurables.forEachIndexed { i, m ->
            if (bounded && weightOf(i) > 0f) return@forEachIndexed
            val p = m.measure(Constraints(maxWidth = remaining))
            placeables[i] = p
            if (remaining != Constraints.Infinity) remaining = max(0, remaining - p.width)
        }
        if (bounded) {
            val weighted = measurables.indices.filter { weightOf(it) > 0f }
            val total = weighted.sumOf { weightOf(it).toDouble() }
            var acc = 0.0
            var given = 0
            weighted.forEach { i ->
                acc += remaining * weightOf(i) / total // cumulative rounding: no pixel lost
                val w = round(acc).toInt() - given
                given += w
                placeables[i] = measurables[i].measure(Constraints(minWidth = w, maxWidth = w))
            }
        }
        val ps = placeables.map { it!! }
        val boxes = ps.mapIndexed { i, p -> p.controlBox(fields[i]) }
        // The band: from below the tallest label, as tall as the tallest box.
        val bandTop = boxes.maxOfOrNull { it.top } ?: 0
        val band = boxes.maxOfOrNull { it.height } ?: 0
        val ys = IntArray(ps.size) { i ->
            if (fields[i]) bandTop - boxes[i].top else max(0, bandTop + (band - ps[i].height) / 2)
        }
        val contentWidth = ps.sumOf { it.width } + gap * max(0, ps.size - 1)
        val contentHeight = ps.indices.maxOfOrNull { ys[it] + ps[it].height } ?: 0
        val width = contentWidth.coerceIn(constraints.minWidth, max(constraints.minWidth, constraints.maxWidth))
        val height = contentHeight.coerceIn(constraints.minHeight, max(constraints.minHeight, constraints.maxHeight))
        layout(width, height) {
            var x = 0
            ps.forEachIndexed { i, p ->
                p.placeRelative(x, ys[i])
                x += p.width + gap
            }
        }
    }
}
