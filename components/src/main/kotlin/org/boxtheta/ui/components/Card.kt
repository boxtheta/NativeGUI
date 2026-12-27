package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.components.primitives.btFocusRing
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.hasRightToLeftLetter
import org.boxtheta.ui.components.primitives.rememberBtCssStrut
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtContentColor
import org.boxtheta.ui.theme.LocalBtTextStyle
import org.boxtheta.ui.theme.animateBtColor
import kotlin.math.roundToInt

/** Card values bundle.css and bundle.js set without a token. */
internal object CardSpec {
    /** `.bt-card-eyebrow { font-size: 11px; letter-spacing: .08em; text-transform: uppercase }` (mono, weight 400). */
    val EyebrowSize = 11.sp
    const val EYEBROW_TRACKING_EM = 0.08f

    /**
     * bundle.js: the title of a linked card ends in `' →'` (`.bt-card-arrow`, aria-hidden); it points to the end of the
     * layout.
     */
    fun arrow(layout: LayoutDirection): String = " " + if (layout == LayoutDirection.Rtl) "←" else BtGlyphs.ARROW_RIGHT
}

/**
 * A self-contained summary that usually links somewhere (an IP core, an article, a service): `surface-raised`,
 * a `line` border, `radius-md`, no shadow. [eyebrow] is a category or ID in the label style, [title] the name,
 * [content] one or two sentences (`body-sm`, `ink-muted`), [footer] Tags, a StatusPill or figures in a wrapping
 * row under a `line` rule.
 *
 * With [href] or [onClick] the whole card is one link: one Tab stop activated by Enter or a click ([onClick]
 * wins; [href] alone goes to `LocalUriHandler`), the title ends in →, and on hover the border turns `ink`
 * (80ms) and the arrow `signal`. Interactive content in the footer of a linked card is taken out of the Tab order
 * (a link holds no other control; README: one link per linked card); a card without a link keeps its footer's
 * Tab stops. A card fills the width it is given (a block box); give cards in a row one height per row.
 */
@Composable
public fun Card(
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    title: String? = null,
    href: String? = null,
    onClick: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource? = null,
    footer: (@Composable () -> Unit)? = null,
    content: (@Composable () -> Unit)? = null,
) {
    val c = Bt.colors
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val isLink = href != null || onClick != null
    val hovered by source.collectIsHoveredAsState()
    val hot = isLink && hovered
    // `.bt-card-link { transition: border-color 80ms linear }`; the arrow's colour has no transition.
    val border by animateBtColor(if (hot) c.ink else c.line, label = "cardBorder")
    val shape = RoundedCornerShape(BtRadius.radiusMd)
    val linkModifier = if (isLink) {
        Modifier.btFocusRing(source, radius = BtRadius.radiusMd).btLinkBehavior(href, onClick, source)
    } else {
        Modifier
    }
    Column(
        modifier
            .fillMaxWidth()
            .btProbe("bt-card")
            .then(linkModifier)
            .background(c.surfaceRaised, shape)
            .border(BtStroke.strokeHairline, border, shape)
            .padding(BtStroke.strokeHairline + BtSpace.space4),
        verticalArrangement = Arrangement.spacedBy(BtSpace.space2), // `display: grid; gap: var(--space-2)`
    ) {
        CompositionLocalProvider(LocalBtContentColor provides c.ink) {
            if (eyebrow != null) CardEyebrow(eyebrow)
            if (title != null) CardTitle(title, arrowColor = if (!isLink) null else if (hot) c.signal else c.inkFaint)
            if (content != null) {
                Box(Modifier.fillMaxWidth().btProbe("bt-card-body")) {
                    CompositionLocalProvider(LocalBtTextStyle provides Bt.type.bodySm, LocalBtContentColor provides c.inkMuted) {
                        content()
                    }
                }
            }
            if (footer != null) CardFooter(inert = isLink, footer)
        }
    }
}

/** A card whose body is the sentence [text]. Otherwise as the slot overload. */
@Composable
public fun Card(
    text: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    title: String? = null,
    href: String? = null,
    onClick: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    Card(modifier, eyebrow, title, href, onClick, interactionSource, footer) { BtText(text) }
}

/** `.bt-card-eyebrow`: mono 11px, tracked and upper-cased, `ink-faint`, `line-height: normal`; read as written. */
@Composable
private fun CardEyebrow(eyebrow: String) {
    val base = Bt.type.code.merge(TextStyle(fontSize = CardSpec.EyebrowSize, letterSpacing = CardSpec.EYEBROW_TRACKING_EM.em))
    val style = base.copy(lineHeight = rememberCssNormalLineHeight(base))
    BtText(
        eyebrow.uppercase(),
        Modifier.fillMaxWidth().btProbe("bt-card-eyebrow").clearAndSetSemantics { text = AnnotatedString(eyebrow) },
        style = style,
        color = Bt.colors.inkFaint,
    )
}

/**
 * `h3.bt-card-title` (the `h3` style), a heading; on a linked card it ends in the aria-hidden `' →'` in
 * [arrowColor], which wraps with the title as inline text does. The arrow's inline box (the font's content
 * area) is probed as `bt-card-arrow`.
 */
@Composable
private fun CardTitle(title: String, arrowColor: Color?) {
    val style = Bt.type.h3
    val direction = LocalLayoutDirection.current
    // An English title in a right-to-left layout is one piece that reads from the left; the arrow follows it to the left.
    val words = if (direction == LayoutDirection.Rtl && !hasRightToLeftLetter(title)) "\u2066$title\u2069" else title
    val text = if (arrowColor == null) {
        AnnotatedString(words)
    } else {
        buildAnnotatedString {
            append(words)
            withStyle(SpanStyle(color = arrowColor)) { append(CardSpec.arrow(direction)) }
        }
    }
    val area = rememberBtCssStrut(style.copy(lineHeight = TextUnit.Unspecified))
    val layoutHolder = remember { arrayOfNulls<TextLayoutResult>(1) }
    Layout(
        content = {
            BasicText(
                text,
                Modifier.clearAndSetSemantics {
                    this.text = AnnotatedString(title)
                    heading()
                },
                style = style.merge(TextStyle(color = LocalBtContentColor.current)),
                onTextLayout = { layoutHolder[0] = it },
            )
            if (arrowColor != null) Box(Modifier.btProbe("bt-card-arrow"))
        },
        modifier = Modifier.btProbe("bt-card-title"),
    ) { measurables, constraints ->
        // A block box: as wide as the card's content box.
        val w = if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.minWidth
        val t = measurables[0].measure(Constraints(minWidth = w, maxWidth = if (constraints.hasBoundedWidth) w else Constraints.Infinity))
        val l = layoutHolder[0]
        val arrow = if (arrowColor != null && l != null) {
            val start = words.length
            val end = text.length
            val line = l.getLineForOffset(end - 1)
            // Its characters on its line, on whichever side of the title's last letter they are.
            val boxes = (start until end).filter { l.getLineForOffset(it) == line }.map(l::getBoundingBox)
            val x0 = boxes.minOf { it.left }
            val x1 = boxes.maxOf { it.right }
            val top = l.getLineBaseline(line) - area.above * density
            val p = measurables[1].measure(Constraints.fixed((x1 - x0).roundToInt().coerceAtLeast(0), (area.lineHeight * density).roundToInt()))
            Triple(p, x0.roundToInt(), top.roundToInt())
        } else {
            null
        }
        layout(t.width, t.height) {
            t.place(0, 0)
            arrow?.let { (p, x, y) -> p.place(x, y) }
        }
    }
}

/**
 * `.bt-card-footer`: `margin-top: space-2` (on top of the card's gap), a `line` rule, `padding-top: space-3`,
 * then a wrapping row with `space-2` gaps, items centred. [inert] takes its content out of the Tab order.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardFooter(inert: Boolean, footer: @Composable () -> Unit) {
    val rule = Bt.colors.line
    FlowRow(
        Modifier
            .padding(top = BtSpace.space2)
            .fillMaxWidth()
            .btProbe("bt-card-footer")
            .drawBehind { drawRect(rule, Offset.Zero, Size(size.width, BtStroke.strokeHairline.toPx())) }
            .padding(top = BtStroke.strokeHairline + BtSpace.space3)
            .then(if (inert) Modifier.focusProperties { canFocus = false } else Modifier),
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space2),
        verticalArrangement = Arrangement.spacedBy(BtSpace.space2),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) { footer() }
}
