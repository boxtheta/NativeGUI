package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.components.primitives.btCssLineBox
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.components.primitives.btFocusRing
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.forValue
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtContentColor
import org.boxtheta.ui.theme.LocalBtTextStyle

/** Tag values bundle.css sets without a token. */
internal object TagSpec {
    /** `.bt-tag { height: 22px }`, content-box: the 1px border is added on top, 24px outer. */
    val Height = 22.dp
    /** `.bt-tag { font-size: 12px }`; the line height is irrelevant in the fixed-height flex box. */
    val FontSize = 12.sp
    val LineHeight = 16.sp
    /** `.bt-tag-x { padding: 0 2px; line-height: 1 }`. */
    val RemovePaddingX = 2.dp
    /** `.bt-tag-x { opacity: .7 }`, `.bt-tag-x:hover { opacity: 1 }`. */
    const val REMOVE_REST_ALPHA = 0.7f
    /** bundle.js: `aria-label: 'Remove ' + children` when children is a string, else 'Remove tag'. */
    fun removeLabel(text: String): String = Texts.controls.tag.remove(name = text)
    val REMOVE_FALLBACK: String get() = Texts.controls.tag.removeTag
}

/**
 * A square chip for metadata and filters (interface, language, device family) with the text [text]. [selected]
 * inverts it to an `ink` fill for an active filter. [onRemove] adds a × button, named "Remove <text>", that Tab
 * reaches and Enter, Space or a click activates.
 */
@Composable
public fun Tag(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onRemove: (() -> Unit)? = null,
    removeInteractionSource: MutableInteractionSource? = null,
) {
    Tag(modifier, selected, onRemove, TagSpec.removeLabel(text), removeInteractionSource) {
        BtText(text, Modifier.btCssTextWidth(text, LocalBtTextStyle.current!!), maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
    }
}

/**
 * A tag with custom [content] (text gets the tag's style and colour). [removeLabel] is the accessible name of
 * the × button shown when [onRemove] is set. Otherwise as the text overload.
 */
@Composable
public fun Tag(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onRemove: (() -> Unit)? = null,
    removeLabel: String = TagSpec.REMOVE_FALLBACK,
    removeInteractionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val c = Bt.colors
    val shape = RoundedCornerShape(BtRadius.radiusSm)
    val fg = if (selected) c.surface else c.ink
    val style = Bt.type.code.merge(TextStyle(fontSize = TagSpec.FontSize, lineHeight = TagSpec.LineHeight)).forValue()
    Row(
        modifier
            .btProbe("bt-tag")
            .height(TagSpec.Height + BtStroke.strokeHairline * 2)
            .background(if (selected) c.ink else Color.Transparent, shape)
            .border(BtStroke.strokeHairline, if (selected) c.ink else c.lineStrong, shape)
            .padding(horizontal = BtSpace.space2 + BtStroke.strokeHairline),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space1),
    ) {
        CompositionLocalProvider(LocalBtTextStyle provides style, LocalBtContentColor provides fg) {
            content()
            if (onRemove != null) TagRemove(onRemove, removeLabel, removeInteractionSource)
        }
    }
}

/** `.bt-tag-x`: the × button, in the tag's colour at 70 % (100 % on hover), with the outer focus ring. */
@Composable
private fun TagRemove(onRemove: () -> Unit, label: String, interactionSource: MutableInteractionSource?) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val style = LocalBtTextStyle.current!!
    BtText(
        BtGlyphs.TIMES,
        Modifier
            .btProbe("bt-tag-x")
            .btCssLineBox(TagSpec.FontSize) // line-height: 1
            .alpha(if (hovered) 1f else TagSpec.REMOVE_REST_ALPHA) // CSS opacity covers the focus ring too
            .btFocusRing(source, radius = BtRadius.radius0)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onRemove)
            .clearAndSetSemantics { contentDescription = label }
            .padding(horizontal = TagSpec.RemovePaddingX)
            .btCssTextWidth(BtGlyphs.TIMES, style),
        style = style,
        overflow = TextOverflow.Visible,
        maxLines = 1,
        softWrap = false,
    )
}
