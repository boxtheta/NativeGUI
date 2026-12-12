package org.boxtheta.ui.components.primitives

import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.LayoutModifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp

/**
 * Reports [width] as this element's min and max intrinsic width, whatever its content, and measures it as
 * usual. For a form control whose CSS intrinsic width comes from its `size`/`cols` attribute, not from its value:
 * a text field's own intrinsic width follows its text, which would widen a shrink-to-fit field as the reader types.
 */
@Stable
public fun Modifier.btIntrinsicWidth(width: Dp): Modifier = this then IntrinsicWidthModifier(width)

private data class IntrinsicWidthModifier(val width: Dp) : LayoutModifier {
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val p = measurable.measure(constraints)
        return layout(p.width, p.height) { p.place(0, 0) }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int = width.roundToPx()
    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int = width.roundToPx()
}
