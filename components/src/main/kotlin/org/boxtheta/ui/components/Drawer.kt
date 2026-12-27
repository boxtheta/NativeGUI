package org.boxtheta.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.ModalOverlay
import org.boxtheta.ui.components.primitives.btOverlaySurface
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtContentColor
import org.boxtheta.ui.theme.LocalBtTextStyle
import org.boxtheta.ui.theme.btMoveTween

/** The window edge a [Drawer] is docked to (`index.d.ts` `side`). Physical, as `margin-left: auto` is. */
public enum class DrawerSide { Right, Left }

/** Drawer geometry without a token (bundle.css `.bt-drawer*`, and the `.bt-dialog-*` parts it reuses). */
internal object DrawerSpec {
    /** `.bt-drawer { width: min(420px, calc(100vw - 32px)) }`. */
    val MaxWidth = 420.dp
    val ViewportMargin = 16.dp

    /** `.bt-drawer-inline { min-height: 240px }`. */
    val InlineMinHeight = 240.dp

    /** `@keyframes bt-drawer-in { from { transform: translateX(24px); opacity: 0 } }` (−24px on the left). */
    val SlideDistance = 24.dp

    /** `.bt-dialog-x { width: 32px; height: 32px; font-size: 20px }`. */
    val CloseSize = 32.dp
    val CloseGlyphSize = 20.sp

    /** `.bt-dialog-body { font-size: 15px; line-height: 24px }`. */
    val BodyFontSize = 15.sp
    val BodyLineHeight = 24.sp

    /** bundle.js: the × button's `aria-label`. */
    val CLOSE_LABEL: String get() = Texts.window.drawerClose
}

/**
 * A [Dialog] docked to one edge of the window (`.bt-drawer`), for detail or editing beside the view it came from:
 * a [title], the body [content] (15/24 `ink-muted`; [BtText] picks the style up), [actions] (Buttons, primary
 * last) in a footer under a rule, and with [onClose] a × button. `min(420px, window − 32px)` wide, the full
 * height of the window, square, `shadow-overlay`, a 2px `ink` rule on top. The body scrolls; the title and the
 * actions stay in place.
 *
 * Modal, like `<dialog>.showModal()`: while [open] it covers the window with `overlay-scrim`, docks to [side]
 * (right by default), enters with a 160 ms slide and fade (cut under reduced motion), traps focus (Tab and
 * Shift+Tab cycle inside), focuses its first control (the × when there is one), closes on Esc and × through
 * [onClose], and returns focus to [returnFocus] (the control that opened it) when [open] turns false. A click on the
 * scrim does nothing, as with the native dialog. With [inline] it is drawn in the flow instead, at least 240px
 * tall, ignoring [open] (previews and docs only). One drawer at a time, and never a drawer over a dialog.
 * [initialFocus] (library extension) chooses the control focused on open instead, as in [Dialog]: an editor's first
 * field, attached with `Modifier.focusRequester`.
 */
@Composable
public fun Drawer(
    title: String,
    modifier: Modifier = Modifier,
    open: Boolean = false,
    onClose: (() -> Unit)? = null,
    side: DrawerSide = DrawerSide.Right,
    inline: Boolean = false,
    returnFocus: FocusRequester? = null,
    actions: (@Composable () -> Unit)? = null,
    initialFocus: FocusRequester? = null,
    content: @Composable () -> Unit,
) {
    if (inline) {
        DrawerPanel(title, onClose, actions, content, fillHeight = false, modifier = modifier)
        return
    }
    ModalOverlay(
        open = open,
        onDismissRequest = { onClose?.invoke() },
        modifier = Modifier.fillMaxHeight(),
        initialFocus = initialFocus,
        returnFocus = returnFocus,
        dismissOnScrimClick = false,
        contentAlignment = if (side == DrawerSide.Right) AbsoluteAlignment.CenterRight else AbsoluteAlignment.CenterLeft,
    ) {
        DrawerPanel(title, onClose, actions, content, fillHeight = true, modifier = Modifier.drawerEnter(side).then(modifier).fillMaxHeight())
    }
}

/** The entrance: from 24px further towards its edge and transparent, to its place over 160 ms (`bt-drawer-in`). */
@Composable
private fun Modifier.drawerEnter(side: DrawerSide): Modifier {
    val reduced = Bt.reducedMotion
    val progress = remember { Animatable(if (reduced) 1f else 0f) }
    val spec = btMoveTween<Float>()
    LaunchedEffect(Unit) { progress.animateTo(1f, spec) }
    val sign = if (side == DrawerSide.Right) 1f else -1f
    return this.graphicsLayer {
        val p = progress.value
        translationX = sign * (1f - p) * DrawerSpec.SlideDistance.toPx()
        alpha = p
    }
}

/** `width: min(420px, available − [margin])`. */
private fun Modifier.drawerWidth(margin: Dp): Modifier = this.layout { measurable, constraints ->
    val max = DrawerSpec.MaxWidth.roundToPx()
    val w = if (constraints.hasBoundedWidth) minOf(max, (constraints.maxWidth - margin.roundToPx()).coerceAtLeast(0)) else max
    val placeable = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DrawerPanel(
    title: String,
    onClose: (() -> Unit)?,
    actions: (@Composable () -> Unit)?,
    content: @Composable () -> Unit,
    fillHeight: Boolean,
    modifier: Modifier,
) {
    val c = Bt.colors
    val ink = c.ink
    val line = c.line
    val head: @Composable () -> Unit = {
        // .bt-dialog-head with `border-radius: 0` (.bt-drawer .bt-dialog-head): a square 2px ink rule on top.
        Row(
            Modifier
                .btProbe("bt-dialog-head")
                .drawBehind { drawRect(ink, size = Size(size.width, BtStroke.strokeBracket.toPx())) }
                .padding(start = BtSpace.space6, end = BtSpace.space4, top = BtStroke.strokeBracket + BtSpace.space4),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BtText(
                title,
                Modifier.weight(1f, fill = false).padding(end = BtSpace.space4).btProbe("bt-dialog-title").semantics { heading() },
                style = Bt.type.h3,
            )
            if (onClose != null) {
                OverlayCloseButton(onClose, DrawerSpec.CLOSE_LABEL, DrawerSpec.CloseSize, DrawerSpec.CloseGlyphSize, "bt-dialog-x")
            }
        }
    }
    val body: @Composable () -> Unit = {
        // .bt-drawer-body { flex: 1; overflow-y: auto }
        Box(
            Modifier
                .btProbe("bt-dialog-body")
                .then(if (fillHeight) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(start = BtSpace.space6, end = BtSpace.space6, top = BtSpace.space3, bottom = BtSpace.space4),
        ) {
            CompositionLocalProvider(
                LocalBtTextStyle provides Bt.type.body.merge(TextStyle(fontSize = DrawerSpec.BodyFontSize, lineHeight = DrawerSpec.BodyLineHeight)),
                LocalBtContentColor provides c.inkMuted,
            ) { content() }
        }
    }
    val footer: @Composable () -> Unit = {
        if (actions != null) {
            FlowRow(
                Modifier
                    .btProbe("bt-dialog-actions")
                    .drawBehind { drawRect(line, size = Size(size.width, BtStroke.strokeHairline.toPx())) }
                    .padding(start = BtSpace.space6, end = BtSpace.space6, top = BtStroke.strokeHairline + BtSpace.space3, bottom = BtSpace.space4),
                horizontalArrangement = Arrangement.spacedBy(BtSpace.space2, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(BtSpace.space2),
            ) { actions() }
        }
    }
    Layout(
        contents = listOf(head, body, footer),
        modifier = modifier
            .drawerWidth(if (fillHeight) DrawerSpec.ViewportMargin * 2 else 0.dp)
            .btProbe("bt-drawer")
            .btOverlaySurface(BtRadius.radius0)
            .semantics {
                paneTitle = title
                dialog()
            },
    ) { (headM, bodyM, footM), constraints ->
        val w = constraints.maxWidth
        val fixedW = Constraints(minWidth = w, maxWidth = w)
        val h = headM.first().measure(fixedW)
        val f = footM.firstOrNull()?.measure(fixedW)
        val fixed = h.height + (f?.height ?: 0)
        val b = if (fillHeight && constraints.hasBoundedHeight) {
            // flex: 1 in a full-height column: the body takes what the head and actions leave, and scrolls.
            val bh = (constraints.maxHeight - fixed).coerceAtLeast(0)
            bodyM.first().measure(Constraints(minWidth = w, maxWidth = w, minHeight = bh, maxHeight = bh))
        } else {
            // .bt-drawer-inline { height: auto; min-height: 240px }: the body grows to fill the minimum.
            val minBody = (DrawerSpec.InlineMinHeight.roundToPx() - fixed).coerceAtLeast(0)
            bodyM.first().measure(Constraints(minWidth = w, maxWidth = w, minHeight = minBody))
        }
        val total = h.height + b.height + (f?.height ?: 0)
        layout(w, total.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            h.place(0, 0)
            b.place(0, h.height)
            f?.place(0, h.height + b.height)
        }
    }
}
