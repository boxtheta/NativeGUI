package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.components.primitives.Glyph
import org.boxtheta.ui.components.primitives.LocalFieldMaxWidth
import org.boxtheta.ui.components.primitives.ModalOverlay
import org.boxtheta.ui.components.primitives.btFocusRing
import org.boxtheta.ui.components.primitives.btOverlayEnter
import org.boxtheta.ui.components.primitives.btOverlaySurface
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtContentColor
import org.boxtheta.ui.theme.LocalBtTextStyle
import org.boxtheta.ui.theme.animateBtColor

/** Dialog geometry without a token (bundle.css `.bt-dialog*`). */
private object DialogSpec {
    /** `.bt-dialog { width: min(520px, calc(100vw - 32px)) }`: 520px, or the available width less 2 × 16px. */
    val MaxWidth = 520.dp
    val ViewportMargin = 16.dp

    /** `.bt-dialog-x { width: 32px; height: 32px; font-size: 20px; line-height: 1 }`. */
    val CloseSize = 32.dp
    val CloseGlyphSize = 20.sp

    /** `.bt-dialog-body { font-size: 15px; line-height: 24px }`. */
    val BodyFontSize = 15.sp
    val BodyLineHeight = 24.sp

    /** bundle.js: the × button's `aria-label`. */
    val CLOSE_LABEL: String get() = Texts.window.dialogClose
}

/**
 * A dialog that asks for a decision or a short input: a [title] that is the question or the action
 * ("Withdraw revision C?"), the body [content] (15/24 `ink-muted`; [BtText] picks the style up), and
 * [actions] (Buttons, primary last, the verb repeated: never "OK") right-aligned under a rule. With
 * [onClose] it has a × button. `radius-lg`, `shadow-overlay`, a 2px `ink` rule on top.
 *
 * Modal by default, like `<dialog>.showModal()`: while [open] it covers the window with `overlay-scrim`,
 * traps focus (Tab and Shift+Tab cycle inside), focuses its first control (the × when there is one, as
 * `showModal()` focuses the first focusable element), closes on Esc and × through [onClose], and returns focus to
 * [returnFocus] (the control that opened it) when [open] turns false; a click on the scrim does nothing, as with
 * the native dialog. With [inline] it is drawn in the flow instead, ignoring [open] (previews and docs only).
 *
 * [initialFocus] (library extension, the `autofocus` attribute of the native dialog's content) chooses the control
 * focused on open instead: for a form, its first field. Attach it to a control in [content] or [actions]
 * (`TextField("Name", Modifier.focusRequester(first))`, `Dialog(…, initialFocus = first)`); if it cannot take focus
 * the dialog falls back to its first control. The focus trap and the return of focus are unchanged.
 *
 * [fieldMaxWidth] (library extension) is the width cap of the fields in the body ([LocalFieldMaxWidth]; by
 * default whatever is around the dialog, 320 dp in a plain window). `Dp.Unspecified` lifts it, so a form's
 * TextField spans the body like an editor beside it: `Dialog("Edit value", fieldMaxWidth = Dp.Unspecified) { … }`
 * (then give a field `Modifier.fillMaxWidth()` to stretch it, as fields shrink to their content otherwise).
 */
@Composable
public fun Dialog(
    title: String,
    modifier: Modifier = Modifier,
    open: Boolean = false,
    onClose: (() -> Unit)? = null,
    inline: Boolean = false,
    returnFocus: FocusRequester? = null,
    actions: (@Composable () -> Unit)? = null,
    fieldMaxWidth: Dp = LocalFieldMaxWidth.current,
    initialFocus: FocusRequester? = null,
    content: @Composable () -> Unit,
) {
    val body: @Composable () -> Unit = { CompositionLocalProvider(LocalFieldMaxWidth provides fieldMaxWidth, content = content) }
    if (inline) {
        DialogCard(title, onClose, actions, body, modifier)
        return
    }
    ModalOverlay(
        open = open,
        onDismissRequest = { onClose?.invoke() },
        initialFocus = initialFocus,
        returnFocus = returnFocus,
        dismissOnScrimClick = false,
    ) {
        DialogCard(title, onClose, actions, body, modifier.btOverlayEnter())
    }
}

/** `width: min(520px, available − 32px)`. */
private fun Modifier.dialogWidth(): Modifier = this.layout { measurable, constraints ->
    val max = DialogSpec.MaxWidth.roundToPx()
    val available = if (constraints.hasBoundedWidth) constraints.maxWidth - 2 * DialogSpec.ViewportMargin.roundToPx() else max
    val w = minOf(max, available).coerceAtLeast(constraints.minWidth.coerceAtMost(max))
    val placeable = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DialogCard(
    title: String,
    onClose: (() -> Unit)?,
    actions: (@Composable () -> Unit)?,
    content: @Composable () -> Unit,
    modifier: Modifier,
) {
    val c = Bt.colors
    val ink = c.ink
    val line = c.line
    Column(
        modifier
            .dialogWidth()
            .btProbe("bt-dialog")
            .btOverlaySurface(BtRadius.radiusLg)
            .semantics {
                paneTitle = title
                dialog()
            },
    ) {
        // .bt-dialog-head: border-top 2px ink with the card's top radii; CSS shrinks the inner corner to
        // (radius, radius − 2px), so the rule tapers to nothing down the curves.
        Row(
            Modifier
                .fillMaxWidth()
                .btProbe("bt-dialog-head")
                .drawBehind {
                    val r = BtRadius.radiusLg.toPx()
                    val b = BtStroke.strokeBracket.toPx()
                    val path = Path().apply {
                        fillType = PathFillType.EvenOdd
                        addRoundRect(RoundRect(0f, 0f, size.width, r + b, topLeftCornerRadius = CornerRadius(r), topRightCornerRadius = CornerRadius(r)))
                        addRoundRect(
                            RoundRect(
                                0f, b, size.width, r + b,
                                topLeftCornerRadius = CornerRadius(r, r - b),
                                topRightCornerRadius = CornerRadius(r, r - b),
                            ),
                        )
                    }
                    drawPath(path, ink)
                }
                .padding(start = BtSpace.space6, end = BtSpace.space4, top = BtStroke.strokeBracket + BtSpace.space4),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween, // justify-content: space-between; gap: space-4 (the title's end padding)
        ) {
            BtText(
                title,
                Modifier.weight(1f, fill = false).padding(end = BtSpace.space4).btProbe("bt-dialog-title").semantics { heading() },
                style = Bt.type.h3,
            )
            if (onClose != null) CloseButton(onClose)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .btProbe("bt-dialog-body")
                .padding(start = BtSpace.space6, end = BtSpace.space6, top = BtSpace.space3, bottom = BtSpace.space4),
        ) {
            CompositionLocalProvider(
                LocalBtTextStyle provides Bt.type.body.merge(TextStyle(fontSize = DialogSpec.BodyFontSize, lineHeight = DialogSpec.BodyLineHeight)),
                LocalBtContentColor provides c.inkMuted,
            ) { content() }
        }
        if (actions != null) {
            FlowRow(
                Modifier
                    .fillMaxWidth()
                    .btProbe("bt-dialog-actions")
                    .drawBehind { drawRect(line, size = Size(size.width, BtStroke.strokeHairline.toPx())) }
                    .padding(start = BtSpace.space6, end = BtSpace.space6, top = BtStroke.strokeHairline + BtSpace.space3, bottom = BtSpace.space4),
                horizontalArrangement = Arrangement.spacedBy(BtSpace.space2, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(BtSpace.space2),
            ) { actions() }
        }
    }
}

/** `.bt-dialog-x`: 32px, `ink-muted` ×, `surface-sunken` ground and `ink` on hover, focus ring. */
@Composable
private fun CloseButton(onClose: () -> Unit) {
    val c = Bt.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val ground by animateBtColor(if (hovered) c.surfaceSunken else Color.Transparent)
    val fg by animateBtColor(if (hovered) c.ink else c.inkMuted)
    Box(
        Modifier
            .btProbe("bt-dialog-x")
            .size(DialogSpec.CloseSize)
            .btFocusRing(source, BtRadius.radiusSm)
            .background(ground, RoundedCornerShape(BtRadius.radiusSm))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(source, indication = null, role = Role.Button, onClick = onClose)
            .semantics { contentDescription = DialogSpec.CLOSE_LABEL },
        contentAlignment = Alignment.Center,
    ) {
        Glyph(BtGlyphs.TIMES, fontSize = DialogSpec.CloseGlyphSize, color = fg)
    }
}
