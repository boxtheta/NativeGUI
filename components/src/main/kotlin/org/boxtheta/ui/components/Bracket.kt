package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtLabel
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke

/** Bracket values bundle.css sets without a token. */
internal object BracketSpec {
    /**
     * `.bt-bracket::before/::after { width: 14px; border: var(--stroke-bracket) solid }` with the inner side's
     * border removed: content-box, so each arm is 14 + 2 = 16px long.
     */
    val ArmContent = 14.dp
}

/**
 * Frames the single most important figure, requirement or selection on a view in square brackets, the mark's
 * motif. [label] adds an uppercase caption above [content]; [selected] turns the stroke from `ink` to `signal`.
 * One per view; never a card border or a frame around navigation. The brackets run the full height of the
 * frame, so a Bracket stretched by its parent (e.g. `fillMaxHeight` in a row) keeps them at its edges.
 */
@Composable
public fun Bracket(
    modifier: Modifier = Modifier,
    label: String? = null,
    selected: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val stroke = if (selected) Bt.colors.signal else Bt.colors.ink
    Layout(
        content = {
            // `.bt-bracket-label`: the label style, `margin-bottom: var(--space-2)`.
            if (label != null) BtLabel(
                label,
                Modifier.padding(bottom = BtSpace.space2).btProbe("bt-bracket-label")
                    // figcaption, read as written (CSS text-transform does not change the accessible text)
                    .clearAndSetSemantics { text = AnnotatedString(label) },
                maxLines = Int.MAX_VALUE,
            )
            Column(
                Modifier.btProbe("bt-bracket-body").layout { m, c ->
                    // A block box: as wide as the frame's content even when its own content is narrower.
                    val p = m.measure(c.copy(minWidth = 0))
                    layout(maxOf(p.width, c.minWidth), p.height) { p.placeRelative(0, 0) }
                },
                content = content,
            )
        },
        modifier = modifier
            .btProbe("bt-bracket")
            .drawBehind {
                val s = BtStroke.strokeBracket.toPx()
                val arm = (BracketSpec.ArmContent + BtStroke.strokeBracket).toPx()
                val w = size.width
                val h = size.height
                // [ on the left: the stem and its two arms.
                drawRect(stroke, Offset.Zero, Size(s, h))
                drawRect(stroke, Offset.Zero, Size(arm, s))
                drawRect(stroke, Offset(0f, h - s), Size(arm, s))
                // ] on the right.
                drawRect(stroke, Offset(w - s, 0f), Size(s, h))
                drawRect(stroke, Offset(w - arm, 0f), Size(arm, s))
                drawRect(stroke, Offset(w - arm, h - s), Size(arm, s))
            }
            // `.bt-bracket { padding: var(--space-6) var(--space-8) }`
            .padding(horizontal = BtSpace.space8, vertical = BtSpace.space6),
    ) { measurables, constraints ->
        // Shrink-to-fit like the reference's flex item: the width is the wider of the label's one-line width and
        // the body; both blocks then take that width (the label wraps only when the frame is constrained).
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val labelM = if (label != null) measurables[0] else null
        val bodyM = measurables.last()
        val labelWant = labelM?.maxIntrinsicWidth(Constraints.Infinity)?.coerceAtMost(constraints.maxWidth) ?: 0
        val body = bodyM.measure(loose.copy(minWidth = maxOf(labelWant, constraints.minWidth).coerceAtMost(constraints.maxWidth)))
        val labelP = labelM?.measure(Constraints.fixedWidth(body.width))
        val labelH = labelP?.height ?: 0
        val height = (labelH + body.height).coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(body.width, height) {
            labelP?.place(0, 0)
            body.place(0, labelH)
        }
    }
}
