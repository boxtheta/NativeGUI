package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupPositionProvider
import kotlinx.coroutines.delay
import org.boxtheta.ui.components.primitives.OverlayLevel
import org.boxtheta.ui.components.primitives.PositionedOverlay
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.rememberBtTextWidth
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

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
}

/**
 * Places a tooltip centred on its anchor ([TooltipSpec.Gap] away on [side]). The browser version is absolutely
 * positioned and can leave the window; here it flips to the other side when [side] has no room and is kept
 * inside the window horizontally.
 */
internal class TooltipPositionProvider(private val side: TooltipSide, private val gapPx: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val w = popupContentSize.width
        val h = popupContentSize.height
        val x = anchorBounds.left + (anchorBounds.width - w) / 2
        val above = anchorBounds.top - gapPx - h
        val below = anchorBounds.bottom + gapPx
        val y = when (side) {
            TooltipSide.Top -> if (above >= 0 || below + h > windowSize.height) above else below
            TooltipSide.Bottom -> if (below + h <= windowSize.height || above < 0) below else above
        }
        return IntOffset(x.coerceIn(0, (windowSize.width - w).coerceAtLeast(0)), y)
    }
}

/**
 * A short label for a control or an abbreviation (`.bt-tip`): [content] in mono 12/16 `surface` text on an
 * `ink` ground, centred 6px above ([TooltipSide.Top], the default) or below its [anchor]. [anchor] is exactly one
 * focusable element. It shows while the pointer is over the anchor and while the anchor has keyboard focus,
 * and hides when the pointer leaves, focus leaves, or on Esc (which still reaches the surrounding layer, as on
 * the web). [open] forces it shown (true) or hidden (false), for previews; null (default) follows hover and
 * focus. The tooltip is never focusable and takes no pointer input. Supplementary only: never put essential
 * information in it. Compose has no `aria-describedby`: assistive technology reads the tooltip text only while
 * it is shown, as a separate node.
 */
@Composable
public fun Tooltip(
    content: String,
    modifier: Modifier = Modifier,
    side: TooltipSide = TooltipSide.Top,
    open: Boolean? = null,
    anchor: @Composable () -> Unit,
) {
    TooltipHost(content, modifier, side, open, delayMillis = 0L, showOnFocus = true, probe = true, anchor)
}

/**
 * The one tooltip implementation ([Tooltip], and [IconButton]'s label): shows [text] after [delayMillis] of
 * hover (and on focus within [anchor] when [showOnFocus]), as the web `show` state: pointer enter and focus set
 * it, pointer exit, blur and Esc clear it. [probe] records the `.bt-tip-wrap` / `.bt-tip` boxes.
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
    val gapPx = with(LocalDensity.current) { TooltipSpec.Gap.roundToPx() }
    val provider = remember(side, gapPx) { TooltipPositionProvider(side, gapPx) }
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
            .onFocusChanged { if (showOnFocus) wanted = it.hasFocus }
            .onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) wanted = false
                false // not consumed: Esc goes on to the surrounding layer, as the web keydown bubbles
            },
    ) {
        anchor()
        PositionedOverlay(
            open = visible,
            positionProvider = provider,
            onDismissRequest = {},
            focusable = false,
            level = OverlayLevel.Tooltip,
            dismissOnOutsideClick = false,
        ) { TooltipBubble(text, probe) }
    }
}

/** `.bt-tip`: `ink` ground, `radius-sm`, `space-1` × `space-2` padding, the text at most 240px wide. */
@Composable
private fun TooltipBubble(text: String, probe: Boolean) {
    val c = Bt.colors
    val style = Bt.type.code.merge(TextStyle(fontSize = TooltipSpec.FontSize, lineHeight = TooltipSpec.LineHeight))
    val oneLine = rememberBtTextWidth(text, style)
    val fits = oneLine <= TooltipSpec.MaxWidth
    Box(
        Modifier
            .then(if (probe) Modifier.btProbe("bt-tip") else Modifier)
            .background(c.ink, RoundedCornerShape(BtRadius.radiusSm))
            .padding(horizontal = BtSpace.space2, vertical = BtSpace.space1),
    ) {
        // width: max-content, capped at 240px (then the text wraps at 240px).
        BtText(
            text,
            Modifier.width(if (fits) oneLine else TooltipSpec.MaxWidth),
            style = style,
            color = c.surface,
            softWrap = !fits,
            maxLines = if (fits) 1 else Int.MAX_VALUE,
            overflow = TextOverflow.Visible,
        )
    }
}
