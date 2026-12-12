package org.boxtheta.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke

/** IconButton values bundle.css sets without a token (`.bt-iconbtn`, `.bt-tip`). */
internal object IconButtonSpec {
    /** `.bt-iconbtn { font-size: 16px }`, `.bt-iconbtn.bt-btn-sm { 14px }`, `.bt-iconbtn.bt-btn-lg { 18px }`; `line-height: 1`. */
    fun glyphSize(size: ButtonSize): TextUnit = when (size) {
        ButtonSize.Sm -> 14.sp
        ButtonSize.Md -> 16.sp
        ButtonSize.Lg -> 18.sp
    }

    /**
     * The native `title` tooltip is drawn as the [Tooltip] component draws `.bt-tip`, below the button, after the
     * pointer has rested on it this long (as a native tooltip waits); keyboard focus does not show it.
     */
    const val TIP_DELAY_MILLIS = 600
}

/**
 * A square button that shows one glyph from the mono set ([content], e.g. `BtText("×")`) for actions that
 * repeat along a row or sit in a Toolbar. [label] is required: it is the accessible name and the tooltip
 * shown on hover (the web `title`). Square at the control heights (28, 36, 44 px); `ghost` by default.
 * Otherwise a [Button]: [onClick] on click, Enter or Space, [href] when there is no [onClick], [loading],
 * [enabled] false at 40 % and skipped by Tab. The glyph is decorative: assistive technology reads [label].
 */
@Composable
public fun IconButton(
    label: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    variant: ButtonVariant = ButtonVariant.Ghost,
    size: ButtonSize = ButtonSize.Md,
    enabled: Boolean = true,
    loading: Boolean = false,
    href: String? = null,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable () -> Unit,
) {
    val glyph = IconButtonSpec.glyphSize(size)
    TooltipHost(
        label,
        Modifier,
        TooltipSide.Bottom,
        forcedOpen = null,
        delayMillis = IconButtonSpec.TIP_DELAY_MILLIS.toLong(),
        showOnFocus = false,
        probe = false,
    ) {
        ButtonFrame(
            onClick,
            modifier
                .width(size.height()) // square: .bt-iconbtn.bt-btn-* { width: 28 / 36 / 44px }
                .semantics { contentDescription = label },
            variant, size, enabled, loading, href, interactionSource,
            horizontalPadding = BtStroke.strokeHairline, // padding: 0, inside the 1px border
            horizontalArrangement = Arrangement.spacedBy(BtSpace.space2, Alignment.CenterHorizontally), // justify-content: center
            textStyle = Bt.type.code.merge(
                TextStyle(fontSize = glyph, lineHeight = glyph, fontWeight = ButtonSpec.Weight, letterSpacing = 0.em),
            ),
        ) {
            // <span aria-hidden="true">: the glyph is not read; the button's name is the label.
            Box(Modifier.clearAndSetSemantics { }) { content() }
        }
    }
}
