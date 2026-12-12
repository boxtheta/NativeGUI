package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtContentColor
import org.boxtheta.ui.theme.LocalBtTextStyle
import kotlin.math.abs
import kotlin.math.floor

/** EmptyState values bundle.css and bundle.js set without a token. */
internal object EmptyStateSpec {
    /** bundle.js: `h('div', { className: 'bt-empty-mark', 'aria-hidden': 'true' }, '[ ∅ ]')`. */
    const val MARK = "[ ∅ ]"

    /** `.bt-empty-mark { font-size: 22px; font-weight: 600 }` (mono, `line-height: normal`). */
    val MarkSize = 22.sp
    val MarkWeight = FontWeight(600)

    /**
     * `.bt-empty-body { max-width: 52ch }` of Public Sans 14px. Chrome's `ch` for Public Sans is 0.61182em
     * (reference/captures.json: `bt-empty-body` 445.41 px = 52ch at 14px; `bt-bracket-body` 352.41 px = 36ch at
     * 16px); Skia's advance of "0" in the bundled font is 0.6059em, so the browser's value is used.
     */
    const val BODY_MAX_CH = 52
    const val PUBLIC_SANS_CH_EM = 0.61182f

    /**
     * `border: 1px dashed var(--line-strong)` as Chrome draws it: per side, dashes 3 × and gaps 2 × the border
     * width (reference screenshots: 3 px / 2 px at 1x, 6 / 4 device px at 2x), the gap stretched so each straight
     * side starts and ends with a dash (Blink `StrokeData::SelectBestDashGap`); corners solid.
     */
    const val DASH_WIDTHS = 3f
    const val GAP_WIDTHS = 2f
}

/**
 * What a view shows when it has no data yet: the `[ ∅ ]` mark, a [title] that says what is missing (a heading;
 * write it as a statement, "No regression runs yet"), [content] with one sentence on why or what to do
 * (`body-sm`, `ink-muted`, at most 52ch), and one [action], usually a Button. A dashed `line-strong` frame,
 * `radius-md`; fills the width it is given.
 */
@Composable
public fun EmptyState(
    title: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
    content: (@Composable () -> Unit)? = null,
) {
    val c = Bt.colors
    val dash = c.lineStrong
    Column(
        modifier
            .fillMaxWidth()
            .btProbe("bt-empty")
            .drawBehind { drawCssDashedBorder(dash, BtStroke.strokeHairline.toPx(), BtRadius.radiusMd.toPx()) }
            // `padding: var(--space-8) var(--space-6)` inside the 1px border
            .padding(horizontal = BtSpace.space6 + BtStroke.strokeHairline, vertical = BtSpace.space8 + BtStroke.strokeHairline),
        verticalArrangement = Arrangement.spacedBy(BtSpace.space2), // `display: grid; gap: var(--space-2)`
        horizontalAlignment = Alignment.Start, // `justify-items: start`
    ) {
        val markBase = Bt.type.code.merge(TextStyle(fontSize = EmptyStateSpec.MarkSize, fontWeight = EmptyStateSpec.MarkWeight))
        BtText(
            EmptyStateSpec.MARK,
            Modifier.btProbe("bt-empty-mark").clearAndSetSemantics { }.btCssOneLineWidth(EmptyStateSpec.MARK, markBase),
            style = markBase.copy(lineHeight = rememberCssNormalLineHeight(markBase)),
            color = c.inkFaint,
            maxLines = 1,
            softWrap = false,
        )
        // `.bt-empty-title`: the h3 style (mono 17/24, 600), as wide as its text.
        BtText(
            title,
            Modifier.btProbe("bt-empty-title").semantics { heading() }.btCssOneLineWidth(title, Bt.type.h3),
            style = Bt.type.h3,
            color = c.ink,
        )
        if (content != null) {
            val body = Bt.type.bodySm
            val maxWidth = (EmptyStateSpec.BODY_MAX_CH * EmptyStateSpec.PUBLIC_SANS_CH_EM * body.fontSize.value).dp
            Box(Modifier.widthIn(max = maxWidth).btProbe("bt-empty-body")) {
                CompositionLocalProvider(LocalBtTextStyle provides body, LocalBtContentColor provides c.inkMuted) { content() }
            }
        }
        if (action != null) {
            // `.bt-empty-action { margin-top: var(--space-2) }`
            Box(Modifier.padding(top = BtSpace.space2).btProbe("bt-empty-action")) { action() }
        }
    }
}

/** An empty state whose sentence is [text]. Otherwise as the slot overload. */
@Composable
public fun EmptyState(title: String, text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    EmptyState(title, modifier, action) { BtText(text) }
}

/** Draws a CSS `border: <width> dashed <color>` with corner [radius] around the whole box (see [EmptyStateSpec]). */
private fun DrawScope.drawCssDashedBorder(color: Color, width: Float, radius: Float) {
    val half = width / 2
    val dash = EmptyStateSpec.DASH_WIDTHS * width
    val gap = EmptyStateSpec.GAP_WIDTHS * width
    val w = size.width
    val h = size.height
    val stroke = Stroke(width)
    // Straight sides between the corners, on the border's centre line.
    val sides = listOf(
        Offset(radius, half) to Offset(w - radius, half),
        Offset(w - half, radius) to Offset(w - half, h - radius),
        Offset(w - radius, h - half) to Offset(radius, h - half),
        Offset(half, h - radius) to Offset(half, radius),
    )
    for ((a, b) in sides) {
        val length = abs(b.x - a.x) + abs(b.y - a.y)
        if (length <= 0f) continue
        val g = bestDashGap(length, dash, gap)
        drawLine(color, a, b, strokeWidth = width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, g)))
    }
    // Corners: quarter arcs of the border's centre line.
    val r = (radius - half).coerceAtLeast(0f)
    if (r > 0f) {
        val d = Size(r * 2, r * 2)
        drawArc(color, 180f, 90f, false, Rect(Offset(half, half), d).topLeft, d, style = stroke)
        drawArc(color, 270f, 90f, false, Offset(w - half - 2 * r, half), d, style = stroke)
        drawArc(color, 0f, 90f, false, Offset(w - half - 2 * r, h - half - 2 * r), d, style = stroke)
        drawArc(color, 90f, 90f, false, Offset(half, h - half - 2 * r), d, style = stroke)
    }
}

/** Blink's `SelectBestDashGap` for an open side: the gap nearest [gap] that puts a dash at both ends. */
private fun bestDashGap(length: Float, dash: Float, gap: Float): Float {
    val minDashes = floor((length + gap) / (dash + gap))
    val maxDashes = minDashes + 1
    if (minDashes < 2) return gap
    val minGap = (length - minDashes * dash) / (minDashes - 1)
    val maxGap = (length - maxDashes * dash) / (maxDashes - 1)
    return if (maxGap <= 0f || abs(minGap - gap) < abs(maxGap - gap)) minGap else maxGap
}
