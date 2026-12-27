package org.boxtheta.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.btCssTextAdvance
import org.boxtheta.ui.components.primitives.btFocusRing
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtContentColor
import org.boxtheta.ui.theme.LocalBtTextStyle
import org.boxtheta.ui.theme.animateBtFloat
import kotlin.math.roundToInt

/**
 * One section of an [Accordion] (`index.d.ts` AccordionProps.items): [id], the [title] slot (mono, 15 px, 600) and
 * the [content] slot, which gets the body text style (15/24, `ink-muted`) through `LocalBtTextStyle` and
 * `LocalBtContentColor`. [defaultOpen] opens it at first (uncontrolled accordions). [interactionSource] reports the
 * header's hover and focus.
 */
@Immutable
public class AccordionItem(
    public val id: String,
    public val title: @Composable () -> Unit,
    public val defaultOpen: Boolean = false,
    public val interactionSource: MutableInteractionSource? = null,
    public val content: @Composable () -> Unit,
) {
    /** An item with a plain-text [title] and [content]. */
    public constructor(
        id: String,
        title: String,
        content: String,
        defaultOpen: Boolean = false,
        interactionSource: MutableInteractionSource? = null,
    ) : this(id, { BtText(title) }, defaultOpen, interactionSource, { BtText(content) })
}

/** Accordion values bundle.css sets without a token (`.bt-acc-*`). */
internal object AccordionSpec {
    val TitleFontSize: TextUnit = 15.sp // .bt-acc-summary { font-size: 15px; font-weight: 600 }
    val TitleWeight = FontWeight(600)
    val IconSize: Dp = 12.dp // .bt-acc-icon { width: 12px; height: 12px }
    val BarTop: Dp = 5.dp // ::before, ::after { top: 5px; height: 2px }
    val BarHeight: Dp = 2.dp
    val BodyFontSize: TextUnit = 15.sp // .bt-acc-body { font-size: 15px; line-height: 24px }
    val BodyLineHeight: TextUnit = 24.sp
    const val BODY_MAX_CH = 68 // .bt-acc-body { max-width: 68ch }
}

/**
 * Stacked sections that expand in place (FAQs, long specifications): mono titles between hairline rules, a + that
 * turns into − when a section is open. Each header is a button and a Tab stop; click, Enter or Space toggles it,
 * and it reports expanded or collapsed. Sections open independently, as native `details` do. Uncontrolled from
 * each item's `defaultOpen`; controlled with [expandedIds] (the open items' ids) and [onExpandedChange].
 *
 * The body opens and closes over `duration-base` with the easing curve and the + turns with it (both snap under
 * reduced motion). A closed body is laid out but not placed (as the browser keeps a closed `details` body's box),
 * so its controls are not reachable by Tab and not in the semantics tree.
 */
@Composable
public fun Accordion(
    items: List<AccordionItem>,
    modifier: Modifier = Modifier,
    expandedIds: Set<String>? = null,
    onExpandedChange: (Set<String>) -> Unit = {},
) {
    var inner by remember { mutableStateOf(items.filter { it.defaultOpen }.map { it.id }.toSet()) }
    val open = expandedIds ?: inner
    val line = Bt.colors.line
    Column(
        modifier
            .btProbe("bt-accordion")
            .drawBehind { drawRect(line, size = Size(size.width, BtStroke.strokeHairline.toPx())) } // border-top
            .padding(top = BtStroke.strokeHairline),
    ) {
        items.forEach { item ->
            val isOpen = item.id in open
            AccordionSection(item, isOpen) {
                val next = if (isOpen) open - item.id else open + item.id
                if (expandedIds == null) inner = next
                onExpandedChange(next)
            }
        }
    }
}

/** One `.bt-acc-item`: the summary row and the body, with a hairline below. */
@Composable
private fun AccordionSection(item: AccordionItem, isOpen: Boolean, onToggle: () -> Unit) {
    val c = Bt.colors
    val source = item.interactionSource ?: remember { MutableInteractionSource() }
    val progress by animateBtFloat(if (isOpen) 1f else 0f, label = "accordion")
    val titleStyle = Bt.type.code.merge(TextStyle(fontSize = AccordionSpec.TitleFontSize, fontWeight = AccordionSpec.TitleWeight))
    val titleLineHeight = rememberChromeNormalLineHeight(titleStyle) // line-height: normal (20 px)
    val line = c.line
    Column(
        Modifier
            .fillMaxWidth()
            .btProbe("bt-acc-item")
            .drawBehind {
                val h = BtStroke.strokeHairline.toPx()
                drawRect(line, Offset(0f, size.height - h), Size(size.width, h)) // border-bottom
            }
            .padding(bottom = BtStroke.strokeHairline),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .btProbe("bt-acc-summary")
                .btFocusRing(source, BtRadius.radius0)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(source, indication = null, role = Role.Button, onClick = onToggle)
                .semantics { if (isOpen) collapse { onToggle(); true } else expand { onToggle(); true } }
                .padding(vertical = BtSpace.space3),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(BtSpace.space4),
        ) {
            Column(Modifier.weight(1f)) {
                CompositionLocalProvider(
                    LocalBtTextStyle provides titleStyle.copy(lineHeight = titleLineHeight.sp),
                    LocalBtContentColor provides c.ink,
                ) { item.title() }
            }
            PlusMinus(progress)
        }
        AccordionBody(isOpen, progress, item.content)
    }
}

/**
 * CSS `line-height: normal` of [style] in px, as Chrome computes it: the font's ascent and descent at the style's
 * size, each rounded to a whole px. JetBrains Mono's descent at 15 px is exactly 4.5 px; Chrome's single-precision
 * product (4.5000002) rounds up to 5, while the metrics read back from Skia land a hair under 4.5 (rounding to 4,
 * as `btCssStrut` does, gives a 43 px summary instead of the reference's 44). A bias of 1/1000 px reproduces Chrome.
 */
@Composable
private fun rememberChromeNormalLineHeight(style: TextStyle): Int {
    val measurer = rememberTextMeasurer()
    return remember(style, measurer) {
        val metricsSize = 1000f
        val probe = measurer.measure("", style.copy(fontSize = metricsSize.sp, lineHeight = TextUnit.Unspecified), density = Density(1f))
        val ascentEm = probe.firstBaseline / metricsSize
        val descentEm = (probe.multiParagraph.getLineBottom(0) - probe.firstBaseline) / metricsSize
        val size = style.fontSize.value
        (ascentEm * size + HALF_PX_BIAS).roundToInt() + (descentEm * size + HALF_PX_BIAS).roundToInt()
    }
}

private const val HALF_PX_BIAS = 0.001f

/** `.bt-acc-icon`: two 2 px `ink-muted` bars; the second stands at 90° when closed and lies flat (−) when open. */
@Composable
private fun PlusMinus(progress: Float) {
    val color = Bt.colors.inkMuted
    Spacer(
        Modifier
            .btProbe("bt-acc-icon")
            .size(AccordionSpec.IconSize)
            .clearAndSetSemantics { } // aria-hidden
            .drawBehind {
                val top = AccordionSpec.BarTop.toPx()
                val bar = Size(size.width, AccordionSpec.BarHeight.toPx())
                drawRect(color, Offset(0f, top), bar)
                rotate(90f * (1f - progress), pivot = Offset(size.width / 2, top + bar.height / 2)) { drawRect(color, Offset(0f, top), bar) }
            },
    )
}

/**
 * `.bt-acc-body`: at most 68ch (of the body font) wide, `space-4` below, 15/24 `ink-muted`. Its box always has
 * the body's full height (the probe sees it, as the browser reports a closed `details` body); the section shows
 * [progress] of it, clipped. The content is placed only while some of it shows.
 */
@Composable
private fun AccordionBody(isOpen: Boolean, progress: Float, content: @Composable () -> Unit) {
    val c = Bt.colors
    val bodyStyle = Bt.type.body.merge(TextStyle(fontSize = AccordionSpec.BodyFontSize, lineHeight = AccordionSpec.BodyLineHeight))
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val maxWidthPx = remember(bodyStyle, density, measurer) {
        btCssTextAdvance(measurer, "0", bodyStyle, density) * AccordionSpec.BODY_MAX_CH
    }
    val shown = isOpen || progress > 0f
    val bottom = BtSpace.space4
    Layout(
        content = {
            Column {
                CompositionLocalProvider(LocalBtTextStyle provides bodyStyle, LocalBtContentColor provides c.inkMuted) { content() }
            }
        },
        modifier = Modifier
            .clipToBounds()
            // the section's share of the body: progress × its full height
            .layout { measurable, constraints ->
                val p = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                val h = (p.height * progress).roundToInt()
                layout(p.width, h) { p.place(0, 0) }
            }
            .btProbe("bt-acc-body")
            .then(if (shown) Modifier else Modifier.clearAndSetSemantics { }),
    ) { measurables, constraints ->
        val w = if (constraints.hasBoundedWidth) minOf(constraints.maxWidth, maxWidthPx.roundToInt()) else maxWidthPx.roundToInt()
        val placeables = measurables.map { it.measure(Constraints(maxWidth = w)) }
        val h = (placeables.maxOfOrNull { it.height } ?: 0) + bottom.roundToPx()
        layout(w, h) { if (shown) placeables.forEach { it.placeRelative(0, 0) } }
    }
}
