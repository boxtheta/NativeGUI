package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.BtStates
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSize
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtContentColor
import org.boxtheta.ui.theme.LocalBtTextStyle
import org.boxtheta.ui.theme.animateBtColor
import org.boxtheta.ui.theme.btFocusRing
import java.awt.Cursor

/** Button variants (`index.d.ts` ButtonProps.variant). */
public enum class ButtonVariant { Primary, Secondary, Ghost, Danger }

/** Button sizes: `sm` 28 px, `md` 36 px, `lg` 44 px (`control-*` tokens). */
public enum class ButtonSize { Sm, Md, Lg }

/** Button values bundle.css sets without a token. */
internal object ButtonSpec {
    /** `.bt-btn-sm/-md/-lg { font-size: 12px / 13px / 14px }`. */
    fun fontSize(size: ButtonSize): TextUnit = when (size) {
        ButtonSize.Sm -> 12.sp
        ButtonSize.Md -> 13.sp
        ButtonSize.Lg -> 14.sp
    }

    /** `.bt-btn { font-weight: 500; letter-spacing: 0 }`. */
    val Weight = FontWeight(500)

    /** Busy state text; bundle.js sets `aria-busy="true"`, which Compose semantics has no property for. */
    val BUSY: String get() = Texts.controls.button.busy

    /** bundle.js: the loading Spinner is `size: 'sm', label: 'Working'`. */
    val SPINNER_LABEL: String get() = Texts.controls.button.working
}

/** The control height of [size] (`.bt-btn-*` height = the `control-*` tokens; border-box, border included). */
internal fun ButtonSize.height(): Dp = when (this) {
    ButtonSize.Sm -> BtSize.controlSm
    ButtonSize.Md -> BtSize.controlMd
    ButtonSize.Lg -> BtSize.controlLg
}

/** The horizontal padding of [size] inside the 1px border (`.bt-btn-*` `padding: 0 var(--space-*)`). */
internal fun ButtonSize.padding(): Dp = when (this) {
    ButtonSize.Sm -> BtSpace.space3
    ButtonSize.Md -> BtSpace.space4
    ButtonSize.Lg -> BtSpace.space6
}

/**
 * A button with a text [label]: a verb in sentence case, set in JetBrains Mono. [onClick] runs on click,
 * Enter or Space; without [onClick], [href] is opened through `LocalUriHandler` (the `<a>` form). [loading]
 * shows a Spinner, reports busy and disables the button at full opacity; a disabled button is at 40 % and
 * skipped by Tab.
 */
@Composable
public fun Button(
    label: String,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    variant: ButtonVariant = ButtonVariant.Secondary,
    size: ButtonSize = ButtonSize.Md,
    enabled: Boolean = true,
    loading: Boolean = false,
    href: String? = null,
    interactionSource: MutableInteractionSource? = null,
) {
    Button(onClick, modifier, variant, size, enabled, loading, href, interactionSource) {
        // The browser's fractional text width (174.41 px for md "Release revision C"), not Compose's whole-pixel round-up.
        BtText(label, Modifier.btCssTextWidth(label, LocalBtTextStyle.current!!), maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
    }
}

/**
 * A button with custom [content] (text, glyphs) in a row with `space-2` gaps; the content gets the button's
 * text style and colour through `LocalBtTextStyle` and `LocalBtContentColor`. Otherwise as the label overload.
 */
@Composable
public fun Button(
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    variant: ButtonVariant = ButtonVariant.Secondary,
    size: ButtonSize = ButtonSize.Md,
    enabled: Boolean = true,
    loading: Boolean = false,
    href: String? = null,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    ButtonFrame(
        onClick, modifier, variant, size, enabled, loading, href, interactionSource,
        horizontalPadding = size.padding() + BtStroke.strokeHairline,
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space2),
        textStyle = Bt.type.code.merge(
            TextStyle(fontSize = ButtonSpec.fontSize(size), fontWeight = ButtonSpec.Weight, letterSpacing = 0.em),
        ),
        content = content,
    )
}

/**
 * The shared body of [Button] and [IconButton] (`.bt-btn` and its variants): colours, hover, focus ring,
 * disabled and loading states, click/Enter/Space, `href`. [horizontalPadding] is the inset from the outer
 * edge (border included), [horizontalArrangement] places the content row, and [textStyle] is provided to the
 * content through `LocalBtTextStyle`. The width comes from the content unless [modifier] sets one.
 */
@Composable
internal fun ButtonFrame(
    onClick: (() -> Unit)?,
    modifier: Modifier,
    variant: ButtonVariant,
    size: ButtonSize,
    enabled: Boolean,
    loading: Boolean,
    href: String?,
    interactionSource: MutableInteractionSource?,
    horizontalPadding: Dp,
    horizontalArrangement: Arrangement.Horizontal,
    textStyle: TextStyle,
    content: @Composable RowScope.() -> Unit,
) {
    val c = Bt.colors
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val active = enabled && !loading
    val hovered by source.collectIsHoveredAsState()
    val focused by source.collectIsFocusedAsState()
    // bundle.css has no :active rule, and :hover applies to disabled buttons too.
    val hot = hovered

    val bg: Color
    val border: Color
    val fg: Color
    when (variant) {
        ButtonVariant.Primary -> { bg = if (hot) c.signalStrong else c.signal; border = bg; fg = c.onSignal }
        ButtonVariant.Secondary -> { bg = if (hot) c.surfaceRaised else Color.Transparent; border = if (hot) c.ink else c.lineStrong; fg = c.ink }
        ButtonVariant.Ghost -> { bg = if (hot) c.surfaceRaised else Color.Transparent; border = if (hot) c.ink else Color.Transparent; fg = c.ink }
        ButtonVariant.Danger -> { bg = c.fault; border = if (hot) c.ink else c.fault; fg = c.onFault }
    }
    val bgAnimated by animateBtColor(bg, label = "btnBg")
    val borderAnimated by animateBtColor(border, label = "btnBorder")
    val shape = RoundedCornerShape(BtRadius.radiusSm)
    val uriHandler = LocalUriHandler.current
    val action: () -> Unit = {
        when {
            onClick != null -> onClick()
            href != null -> uriHandler.openUri(href)
        }
    }
    val pointer = when {
        loading -> PointerIcon(Cursor(Cursor.WAIT_CURSOR))
        active -> PointerIcon.Hand
        else -> PointerIcon.Default
    }

    Row(
        modifier
            .btProbe("bt-btn")
            .height(size.height())
            .btFocusRing(focused && active, BtRadius.radiusSm)
            .alpha(if (!enabled && !loading) BtStates.DISABLED_ALPHA else 1f)
            .background(bgAnimated, shape)
            .border(BtStroke.strokeHairline, borderAnimated, shape)
            .pointerHoverIcon(pointer)
            .then(if (active) Modifier else Modifier.hoverable(source))
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = active,
                role = if (href != null && onClick == null) null else Role.Button,
                onClick = action,
            )
            .semantics { if (loading) stateDescription = ButtonSpec.BUSY }
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = horizontalArrangement,
    ) {
        CompositionLocalProvider(LocalBtContentColor provides fg, LocalBtTextStyle provides textStyle) {
            if (loading) SpinnerCells(Modifier, SpinnerSize.Sm, ButtonSpec.SPINNER_LABEL, fg, busySemantics = false)
            content()
        }
    }
}
