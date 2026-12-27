package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupPositionProvider
import kotlinx.coroutines.delay
import org.boxtheta.ui.components.primitives.OverlayLevel
import org.boxtheta.ui.components.primitives.PassThroughOverlay
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.forWords
import org.boxtheta.ui.components.primitives.rememberBtTextWidth
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.btFocusVisibility

/** The side of its anchor a [Tooltip] opens on (`index.d.ts` `side`). */
public enum class TooltipSide { Top, Bottom }

/** Tooltip values bundle.css sets without a token (`.bt-tip`). */
internal object TooltipSpec {
    /** `.bt-tip { font-size: 12px; line-height: 16px }`. */
    val FontSize = 12.sp
    val LineHeight = 16.sp

    /** `.bt-tip { max-width: 240px }`: the content box (padding is added outside it). */
    val MaxWidth = 240.dp

    /** `.bt-tip-top { bottom: calc(100% + 6px) }`, `.bt-tip-bottom { top: calc(100% + 6px) }`. */
    val Gap = 6.dp

    /**
     * What a window too narrow for the bubble leaves free at each side of it. Not in bundle.css, whose tooltip runs
     * out of the page; the least step of the spacing scale, so that a line that fits keeps being one line.
     */
    val WindowMargin = BtSpace.space1
}

/**
 * Places a tooltip centred on its anchor ([TooltipSpec.Gap] away on [side]). The browser version is absolutely
 * positioned and can leave the window; here it flips to the other side when [side] has no room and is kept
 * inside the window: with room on neither side it lies over the anchor, and a bubble the window has narrowed
 * stands in its middle, [marginPx] from either edge.
 */
internal class TooltipPositionProvider(private val side: TooltipSide, private val gapPx: Int, private val marginPx: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val w = popupContentSize.width
        val h = popupContentSize.height
        val free = windowSize.width - w
        val x = if (free <= 2 * marginPx) free / 2 else (anchorBounds.left + (anchorBounds.width - w) / 2).coerceIn(0, free)
        val above = anchorBounds.top - gapPx - h
        val below = anchorBounds.bottom + gapPx
        val y = when (side) {
            TooltipSide.Top -> if (above >= 0 || below + h > windowSize.height) above else below
            TooltipSide.Bottom -> if (below + h <= windowSize.height || above < 0) below else above
        }
        return IntOffset(x.coerceAtLeast(0), y.coerceIn(0, (windowSize.height - h).coerceAtLeast(0)))
    }
}

/**
 * A short label for a control or an abbreviation (`.bt-tip`): [content] in mono 12/16 `surface` text on an
 * `ink` ground, centred 6px above ([TooltipSide.Top], the default) or below its [anchor]. [anchor] is exactly one
 * focusable element. It shows while the pointer is over the anchor and while the anchor has keyboard focus,
 * and hides when the pointer leaves, focus leaves, or on Esc (which still reaches the surrounding layer, as on
 * the web). [open] forces it shown (true) or hidden (false), for previews; null (default) follows hover and
 * focus. The tooltip is never focusable and takes no pointer input: also where it lies over its anchor (a window
 * with room neither above nor below) the anchor stays hovered and gets the clicks. Supplementary only: never put
 * essential information in it. Compose has no `aria-describedby`: assistive technology reads the tooltip text only
 * while it is shown, as a separate node.
 *
 * A line break in [content] starts a new line, so a tooltip can have two or three short lines; the bubble is as wide
 * as the widest. A line longer than 240px wraps, or, in a window too narrow for that, `space-1` short of the window's
 * edges; a word longer than a line is broken. The web version differs in all three: it makes a line break a space
 * (`white-space: normal`), a long word runs out of its bubble, and the bubble out of a narrow page.
 */
@Composable
public fun Tooltip(
    content: String,
    modifier: Modifier = Modifier,
    side: TooltipSide = TooltipSide.Top,
    open: Boolean? = null,
    anchor: @Composable () -> Unit,
) {
    TooltipHost(content, modifier, side, open, delayMillis = 0L, showOnFocus = true, probe = true, anchor = anchor)
}

/**
 * The one tooltip implementation ([Tooltip], [IconButton]'s label, a dock tab's cut title): shows [text] after
 * [delayMillis] of hover (and on focus within [anchor] when [showOnFocus]), as the web `show` state: pointer enter and
 * focus set it, pointer exit, blur and Esc clear it. With [keyboardFocusOnly] only focus the keyboard gave shows it
 * (as the focus ring does), and focus a press gives clears it. [probe] records the `.bt-tip-wrap` / `.bt-tip` boxes.
 */
@Composable
internal fun TooltipHost(
    text: String,
    modifier: Modifier,
    side: TooltipSide,
    forcedOpen: Boolean?,
    delayMillis: Long,
    showOnFocus: Boolean,
    probe: Boolean,
    keyboardFocusOnly: Boolean = false,
    anchor: @Composable () -> Unit,
) {
    var wanted by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(wanted) {
        if (wanted) {
            if (delayMillis > 0) delay(delayMillis)
            shown = true
        } else {
            shown = false
        }
    }
    val visible = forcedOpen ?: shown
    val focusVisibility = btFocusVisibility
    val gapPx = with(LocalDensity.current) { TooltipSpec.Gap.roundToPx() }
    val marginPx = with(LocalDensity.current) { TooltipSpec.WindowMargin.roundToPx() }
    val provider = remember(side, gapPx, marginPx) { TooltipPositionProvider(side, gapPx, marginPx) }
    Box(
        modifier
            .then(if (probe) Modifier.btProbe("bt-tip-wrap") else Modifier)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        when (e.type) {
                            PointerEventType.Enter -> wanted = true
                            PointerEventType.Exit -> wanted = false
                        }
                    }
                }
            }
            .onFocusChanged { if (showOnFocus) wanted = it.hasFocus && (!keyboardFocusOnly || focusVisibility.keyboardModality) }
            .onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) wanted = false
                false // not consumed: Esc goes on to the surrounding layer, as the web keydown bubbles
            },
    ) {
        anchor()
        // Pass-through: a tooltip that took the pointer where it lies over its anchor would end the hover that opened it.
        PassThroughOverlay(open = visible, positionProvider = provider, level = OverlayLevel.Tooltip) { TooltipBubble(text, probe) }
    }
}

/** `.bt-tip`: `ink` ground, `radius-sm`, `space-1` × `space-2` padding, the text at most 240px wide and inside the window. */
@Composable
private fun TooltipBubble(text: String, probe: Boolean) {
    val c = Bt.colors
    val words = Bt.type.code.merge(TextStyle(fontSize = TooltipSpec.FontSize, lineHeight = TooltipSpec.LineHeight))
    val style = words.forWords(text) // the whole of a path that is cut, a shortcut
    val widest = rememberBtTextWidth(text, style)
    Box(
        Modifier
            .then(if (probe) Modifier.btProbe("bt-tip") else Modifier)
            .background(c.ink, RoundedCornerShape(BtRadius.radiusSm))
            .padding(horizontal = BtSpace.space2, vertical = BtSpace.space1),
    ) {
        BtText(text, Modifier.tooltipTextWidth(widest), style = style, color = c.surface, overflow = TextOverflow.Visible)
    }
}

/**
 * `width: max-content` capped: the text is as wide as its [widest] line, up to 240px and what the window (the
 * incoming constraints) leaves inside its margins; past that it wraps at exactly that width.
 */
private fun Modifier.tooltipTextWidth(widest: Dp): Modifier = layout { measurable, constraints ->
    val natural = widest.roundToPx()
    val room = if (constraints.hasBoundedWidth) constraints.maxWidth - 2 * TooltipSpec.WindowMargin.roundToPx() else Constraints.Infinity
    val limit = minOf(TooltipSpec.MaxWidth.roundToPx(), room).coerceAtLeast(1)
    // The snapped width can be a fraction of a pixel less than the line needs: no limit then, or it would wrap.
    val p = measurable.measure(if (natural <= limit) Constraints() else Constraints.fixedWidth(limit))
    // A bubble taller than the window ends with it: the first lines are the ones that show.
    layout(minOf(natural, limit), constraints.constrainHeight(p.height)) { p.placeRelative(0, 0) }
}
