package org.boxtheta.ui.components.primitives

import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtContentColor
import org.boxtheta.ui.theme.LocalBtTextStyle

/** Row geometry without a token (bundle.css `.bt-menu-item`, `.bt-combo-option`). */
internal object ListBoxSpec {
    val RowMinHeight = 32.dp // .bt-menu-item { height: 32px } / .bt-combo-option { min-height: 32px }
    val SelectedWeight = FontWeight(600) // .bt-combo-option[aria-selected=true] { font-weight: 600 }
}

/**
 * One row of a floating list (Select and Combobox options, Menu and ContextMenu items): 32 px, `space-3`
 * side padding, body-sm text; [active] (the keyboard or hover position) draws the selection mark,
 * [selected] sets the text in 600, [danger] in `fault`, and a disabled row is at 40 % and not clickable.
 * [onHover] fires when the pointer enters, so lists can move their active row with the mouse.
 */
@Composable
public fun ListBoxRow(
    modifier: Modifier = Modifier,
    active: Boolean = false,
    selected: Boolean = false,
    enabled: Boolean = true,
    danger: Boolean = false,
    onClick: (() -> Unit)? = null,
    onHover: (() -> Unit)? = null,
    role: Role? = null,
    interactionSource: MutableInteractionSource? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val c = Bt.colors
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val hover by rememberUpdatedState(onHover)
    LaunchedEffect(hovered) { if (hovered) hover?.invoke() }
    val style = Bt.type.bodySm.merge(TextStyle(fontWeight = if (selected) ListBoxSpec.SelectedWeight else Bt.type.bodySm.fontWeight))
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = ListBoxSpec.RowMinHeight)
            .btSelectionMark(active && enabled)
            .alpha(if (enabled) 1f else BtStates.DISABLED_ALPHA)
            .hoverable(source)
            .then(
                if (onClick != null) {
                    Modifier
                        .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
                        .clickable(source, indication = null, enabled = enabled, role = role, onClick = onClick)
                } else Modifier,
            )
            .semantics {
                this.selected = selected
                if (!enabled) disabled()
            }
            .padding(horizontal = BtSpace.space3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space4),
    ) {
        CompositionLocalProvider(LocalBtTextStyle provides style, LocalBtContentColor provides if (danger) c.fault else c.ink) {
            content()
            trailing?.invoke(this)
        }
    }
}

/** A [ListBoxRow] with a text label taking the free width and an optional trailing text in `ink-faint` mono. */
@Composable
public fun ListBoxRow(
    text: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    selected: Boolean = false,
    enabled: Boolean = true,
    danger: Boolean = false,
    trailingText: String? = null,
    onClick: (() -> Unit)? = null,
    onHover: (() -> Unit)? = null,
    role: Role? = null,
) {
    ListBoxRow(
        modifier, active, selected, enabled, danger, onClick, onHover, role,
        trailing = trailingText?.let { t -> { BtText(t, style = Bt.type.code.forValue(), color = Bt.colors.inkFaint, maxLines = 1) } },
    ) {
        BtText(text, Modifier.weight(1f), maxLines = 1)
    }
}

/**
 * Scrolls the least distance that shows item [index] completely (`scrollIntoView({ block: 'nearest' })`):
 * nothing if it is already fully visible, aligned to the top edge if it is above, to the bottom edge if below.
 */
public suspend fun LazyListState.revealItem(index: Int) {
    fun visibleRange(): Pair<Int, Int> {
        val info = layoutInfo
        return (info.viewportStartOffset + info.beforeContentPadding) to (info.viewportEndOffset - info.afterContentPadding)
    }
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
    if (item != null) {
        val (start, end) = visibleRange()
        when {
            item.offset < start -> scrollBy((item.offset - start).toFloat())
            item.offset + item.size > end -> scrollBy((item.offset + item.size - end).toFloat())
        }
        return
    }
    val first = layoutInfo.visibleItemsInfo.firstOrNull()?.index ?: 0
    scrollToItem(index)
    if (index > first) {
        val placed = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return
        val (_, end) = visibleRange()
        val overflow = placed.offset + placed.size - end
        if (overflow < 0) scrollBy(overflow.toFloat())
    }
}
