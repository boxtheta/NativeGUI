package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.components.primitives.Glyph
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.components.primitives.btFocusRing
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.mirroredInRtl
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.BtZ
import org.boxtheta.ui.theme.LocalBtContentColor
import org.boxtheta.ui.theme.LocalBtTextStyle
import org.boxtheta.ui.theme.animateBtColor
import org.boxtheta.ui.theme.btOverlayShadow

/** Toast values bundle.css and the README set without a token (`.bt-toast*`, `.bt-toasts`). */
internal object ToastSpec {
    /** `.bt-toast { border-left: 3px solid var(--bt-tone) }`. */
    val ToneEdge = 3.dp

    /** `.bt-toast-glyph { font-size: 12px; line-height: 22px }`. */
    val GlyphFontSize = 12.sp
    val GlyphLineHeight = 22.sp

    /** `.bt-toast-title { font-size: 14px; line-height: 22px; font-weight: 600 }` (mono). */
    val TitleFontSize = 14.sp
    val TitleLineHeight = 22.sp
    val TitleWeight = FontWeight(600)

    /** `.bt-toast-body { font-size: 14px; line-height: 20px }` (sans, `ink-muted`). */
    val BodyLineHeight = 20.sp

    /** `.bt-toast-x { width: 28px; height: 28px; font-size: 18px }`. */
    val CloseSize = 28.dp
    val CloseGlyphSize = 18.sp

    /** `.bt-toast { grid-template-columns: auto 1fr auto auto }`: glyph, text, action, ×. */
    const val GRID_COLUMNS = 4

    /** `.bt-toasts { width: min(380px, calc(100vw - 32px)) }`. */
    val RegionMaxWidth = 380.dp
    val ViewportMargin = 16.dp

    /** README: "Auto-dismiss info and nominal after ~5 s". */
    const val AUTO_DISMISS_MILLIS = 5_000L

    /** The auto-dismiss countdown advances in steps of this length (a pause keeps what is left, to this step). */
    const val TICK_MILLIS = 100L

    /** bundle.js: the × button's `aria-label`. */
    val DISMISS_LABEL: String get() = Texts.controls.toast.dismissButton
}

/** Where a [Toast] has its action. */
public enum class ToastActionPlacement {
    /** Beside the text, before the × (as the design system has it): for a line or two. */
    Beside,

    /** Under the text, at its start, so that a long text has the width the toast has without an action. */
    Below,
}

/**
 * A brief, non-blocking message about something that just happened (`.bt-toast`), for a [ToastRegion]: the
 * [tone]'s glyph and a 3px edge in its colour (`signal` for info), a mono [title], an optional body [content]
 * (14/20 `ink-muted`; [BtText] picks the style up), an optional [action] (one small Button) and, with
 * [onDismiss], a × button. On `surface-raised` with `shadow-overlay`.
 *
 * The action is [Beside][ToastActionPlacement.Beside] the text, whose lines it shortens; for a text of more than a
 * line or two put it [Below][ToastActionPlacement.Below] with [actionPlacement] (`space-2` under the text). There it
 * stays whole when the toast has no room for all of the text, which then gives way as [content] has it.
 *
 * With [onDismiss], `Info` and `Nominal` toasts dismiss themselves after about 5 s (the README); the countdown
 * pauses while the pointer is over the toast or focus is inside it. `Caution` and `Fault` stay until dismissed.
 * A live region: `Fault` is announced at once (`role="alert"`), the other tones politely (`role="status"`). The
 * glyph is decorative (`aria-hidden`). Never put the only copy of an error in a toast.
 */
@Composable
public fun Toast(
    title: String,
    modifier: Modifier = Modifier,
    tone: Tone = Tone.Info,
    onDismiss: (() -> Unit)? = null,
    action: (@Composable () -> Unit)? = null,
    actionPlacement: ToastActionPlacement = ToastActionPlacement.Beside,
    content: (@Composable () -> Unit)? = null,
) {
    val c = Bt.colors
    val toneColor = tone.status.colors().ink
    val shape = RoundedCornerShape(BtRadius.radiusMd)
    val hoverSource = remember { MutableInteractionSource() }
    val hovered by hoverSource.collectIsHoveredAsState()
    var focusWithin by remember { mutableStateOf(false) }
    AutoDismiss(
        enabled = onDismiss != null && (tone == Tone.Info || tone == Tone.Nominal),
        paused = hovered || focusWithin,
        onDismiss = onDismiss,
    )

    val glyphStyle = Bt.type.code.merge(TextStyle(fontSize = ToastSpec.GlyphFontSize, lineHeight = ToastSpec.GlyphLineHeight))
    val titleStyle = Bt.type.code.merge(
        TextStyle(fontSize = ToastSpec.TitleFontSize, lineHeight = ToastSpec.TitleLineHeight, fontWeight = ToastSpec.TitleWeight),
    )
    val beside = action?.takeIf { actionPlacement == ToastActionPlacement.Beside }
    val below = action?.takeIf { actionPlacement == ToastActionPlacement.Below }
    // The grid keeps all four columns and their three gaps even when the action or × is absent.
    val missing = ToastSpec.GRID_COLUMNS - (2 + (if (beside != null) 1 else 0) + (if (onDismiss != null) 1 else 0))
    Row(
        modifier
            .btProbe("bt-toast")
            .fillMaxWidth()
            .btOverlayShadow(BtRadius.radiusMd)
            .background(c.surfaceRaised, shape)
            .drawBehind { mirroredInRtl { drawToneEdge(toneColor, BtRadius.radiusMd.toPx(), ToastSpec.ToneEdge.toPx()) } }
            .hoverable(hoverSource)
            .onFocusChanged { focusWithin = it.hasFocus }
            .semantics(mergeDescendants = true) {
                liveRegion = if (tone == Tone.Fault) LiveRegionMode.Assertive else LiveRegionMode.Polite
            }
            .padding(
                start = ToastSpec.ToneEdge + BtSpace.space4,
                top = BtSpace.space3,
                end = BtSpace.space3 + BtSpace.space3 * missing,
                bottom = BtSpace.space3,
            ),
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space3),
        verticalAlignment = Alignment.Top, // align-items: start
    ) {
        BtText(
            tone.status.glyph,
            Modifier
                .btProbe("bt-toast-glyph")
                .btCssTextWidth(tone.status.glyph, glyphStyle)
                .clearAndSetSemantics { }, // aria-hidden
            style = glyphStyle,
            color = toneColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
        )
        if (below == null) {
            ToastText(title, titleStyle, Modifier.weight(1f), content)
        } else {
            ActionBelow(Modifier.weight(1f), below) { ToastText(title, titleStyle, Modifier.fillMaxWidth(), content) }
        }
        beside?.invoke()
        if (onDismiss != null) {
            OverlayCloseButton(onDismiss, ToastSpec.DISMISS_LABEL, ToastSpec.CloseSize, ToastSpec.CloseGlyphSize, "bt-toast-x")
        }
    }
}

/** The text of a toast: [title] and, under it, [content] in the body's style. */
@Composable
private fun ToastText(title: String, titleStyle: TextStyle, modifier: Modifier, content: (@Composable () -> Unit)?) {
    val c = Bt.colors
    Column(modifier.btProbe("bt-toast-text")) {
        BtText(title, Modifier.btProbe("bt-toast-title").fillMaxWidth(), style = titleStyle, color = c.ink)
        if (content != null) {
            Box(Modifier.btProbe("bt-toast-body").fillMaxWidth()) {
                CompositionLocalProvider(
                    LocalBtTextStyle provides Bt.type.bodySm.merge(TextStyle(lineHeight = ToastSpec.BodyLineHeight)),
                    LocalBtContentColor provides c.inkMuted,
                ) { content() }
            }
        }
    }
}

/**
 * [text] with [action] under it. The action is measured first, so that it is the text that gives way in a toast of
 * limited height. (A Column with a weight for the text would do so too, but gives it no height at all where there is
 * no limit.)
 */
@Composable
private fun ActionBelow(modifier: Modifier, action: @Composable () -> Unit, text: @Composable () -> Unit) {
    Layout(
        content = {
            text()
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space2)) { action() }
        },
        modifier = modifier,
    ) { (words, button), constraints ->
        val gap = BtSpace.space2.roundToPx()
        val b = button.measure(constraints.copy(minWidth = 0, minHeight = 0))
        val t = words.measure(constraints.copy(minHeight = 0).offset(vertical = -(b.height + gap)))
        layout(maxOf(t.width, b.width), constraints.constrainHeight(t.height + gap + b.height)) {
            t.placeRelative(0, 0)
            b.placeRelative(0, t.height + gap)
        }
    }
}

/** A toast with a plain-text [body]; otherwise as the content overload. */
@Composable
public fun Toast(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    tone: Tone = Tone.Info,
    onDismiss: (() -> Unit)? = null,
    actionPlacement: ToastActionPlacement = ToastActionPlacement.Beside,
    action: (@Composable () -> Unit)? = null,
) {
    Toast(title, modifier, tone, onDismiss, action, actionPlacement) { BtText(body) }
}

/**
 * Where toasts stack (`.bt-toasts`): a column of [content] (Toasts, oldest first) with `space-2` between them,
 * `min(380px, available − 32px)` wide.
 *
 * By default it is the window's toast layer: place it last in the window's root `Box`; it fills that box, sits
 * `space-4` from its bottom corner at the end (the right; the left in a right-to-left layout), and is drawn above its
 * siblings at `z-toast`. It stays in the window's focus order (Tab reaches each action and ×), as the web region does
 * in the page; the space around the toasts takes no pointer input. Modal layers (Dialog, Drawer) are drawn above it, as
 * the browser's top layer is. With [inline] it is drawn in the flow instead (previews and docs only).
 */
@Composable
public fun ToastRegion(
    modifier: Modifier = Modifier,
    inline: Boolean = false,
    content: @Composable () -> Unit,
) {
    if (inline) {
        ToastColumn(modifier, margin = 0.dp, content)
        return
    }
    Box(Modifier.fillMaxSize().zIndex(BtZ.zToast)) {
        // position: fixed; right: space-4; bottom: space-4.
        ToastColumn(
            modifier.align(Alignment.BottomEnd).padding(end = BtSpace.space4, bottom = BtSpace.space4),
            margin = ToastSpec.ViewportMargin, // the other 16px of `100vw − 32px` is the end padding
            content,
        )
    }
}

@Composable
private fun ToastColumn(modifier: Modifier, margin: Dp, content: @Composable () -> Unit) {
    Column(
        modifier.regionWidth(margin).btProbe("bt-toasts"),
        verticalArrangement = Arrangement.spacedBy(BtSpace.space2),
    ) { content() }
}

/** `width: min(380px, available − [margin])`. */
private fun Modifier.regionWidth(margin: Dp): Modifier = this.layout { measurable, constraints ->
    val max = ToastSpec.RegionMaxWidth.roundToPx()
    val w = if (constraints.hasBoundedWidth) minOf(max, (constraints.maxWidth - margin.roundToPx()).coerceAtLeast(0)) else max
    val placeable = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/** Counts [ToastSpec.AUTO_DISMISS_MILLIS] down while [enabled] and not [paused], then calls [onDismiss]. */
@Composable
private fun AutoDismiss(enabled: Boolean, paused: Boolean, onDismiss: (() -> Unit)?) {
    val remaining = remember { mutableLongStateOf(ToastSpec.AUTO_DISMISS_MILLIS) }
    val dismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(enabled, paused) {
        if (!enabled || paused) return@LaunchedEffect
        while (remaining.longValue > 0) {
            val step = minOf(ToastSpec.TICK_MILLIS, remaining.longValue)
            delay(step)
            remaining.longValue -= step
        }
        dismiss?.invoke()
    }
}

/**
 * `border-left: 3px` on a `radius-md` box (in a left-to-right layout): the band between the outer rounded box and the
 * padding box, whose left corners CSS shrinks to (radius − 3px, radius), so the edge tapers round the corners.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawToneEdge(color: Color, r: Float, edge: Float) {
    val w = size.width
    val h = size.height
    val path = Path().apply {
        fillType = PathFillType.EvenOdd
        addRoundRect(RoundRect(0f, 0f, w, h, CornerRadius(r)))
        addRoundRect(
            RoundRect(
                edge, 0f, w, h,
                topLeftCornerRadius = CornerRadius((r - edge).coerceAtLeast(0f), r),
                topRightCornerRadius = CornerRadius(r),
                bottomRightCornerRadius = CornerRadius(r),
                bottomLeftCornerRadius = CornerRadius((r - edge).coerceAtLeast(0f), r),
            ),
        )
    }
    drawPath(path, color)
}

/**
 * The × of an overlay (`.bt-toast-x`, `.bt-dialog-x` in a Drawer): a [size] square, `ink-muted` × at [glyphSize],
 * `surface-sunken` ground and `ink` on hover, the focus ring, [label] as its name, [probeClass] for the probe.
 */
@Composable
internal fun OverlayCloseButton(onClick: () -> Unit, label: String, size: Dp, glyphSize: TextUnit, probeClass: String) {
    val c = Bt.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val ground by animateBtColor(if (hovered) c.surfaceSunken else Color.Transparent)
    val fg by animateBtColor(if (hovered) c.ink else c.inkMuted)
    Box(
        Modifier
            .btProbe(probeClass)
            .size(size)
            .btFocusRing(source, BtRadius.radiusSm)
            .background(ground, RoundedCornerShape(BtRadius.radiusSm))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(source, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Glyph(BtGlyphs.TIMES, fontSize = glyphSize, color = fg)
    }
}
