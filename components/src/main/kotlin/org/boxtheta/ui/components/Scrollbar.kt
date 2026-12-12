package org.boxtheta.ui.components

import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.v2.ScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtMotion
import org.boxtheta.ui.theme.BtRadius

/**
 * Scrollbar sizes. The design system has no scrollbar token and its web components use the browser's native
 * scrollbars (bundle.css styles none, except the Terminal's xterm.js bar); these are the values this library's
 * scrollbars have used since the first DataTable (DataTable, HexEditor, TableEditor, the gallery), now shared.
 * Listed in the status notes as a candidate for tokens upstream.
 */
public object ScrollbarSpec {
    /** Width of a vertical bar and height of a horizontal one: the thumb is this thick, and so is a gutter. */
    public val Thickness: Dp = 8.dp
    /** The thumb is never shorter than this, however long the content. */
    public val MinThumbLength: Dp = 16.dp
}

/**
 * The library's scrollbar for a [ScrollState] (a `verticalScroll` or `horizontalScroll` column or row) along
 * [orientation]: a thumb only, no track or arrows, [ScrollbarSpec.Thickness] thick with `radius-sm` corners,
 * `line-strong` at rest and `ink-muted` while hovered or dragged (a `duration-fast` colour change, cut under
 * reduced motion). The thumb's length is the visible part of the content (never shorter than
 * [ScrollbarSpec.MinThumbLength]); drag it, or press on the bar beside it to page towards the press (repeating
 * while held). The mouse wheel over the bar scrolls too. The bar takes its thickness in a layout whether or not
 * the content overflows, and draws nothing while it fits; [ScrollArea] leaves it out instead.
 *
 * Place it beside or over the scrolling element, as long as that is along [orientation]: for example
 * `Modifier.align(Alignment.CenterEnd).fillMaxHeight()` in a Box around a `verticalScroll` column. [reverseLayout]
 * is for content that scrolls from the end (`reverseScrolling`); right-to-left layouts are handled already.
 * [interactionSource] receives the bar's hover. The bar has no semantics of its own: assistive technology scrolls
 * through the scrolling element's scroll actions.
 */
@Composable
public fun Scrollbar(
    state: ScrollState,
    orientation: Orientation,
    modifier: Modifier = Modifier,
    reverseLayout: Boolean = false,
    interactionSource: MutableInteractionSource? = null,
) {
    BtScrollbar(rememberScrollbarAdapter(state), orientation, modifier.wheel(state, orientation, reverseLayout), reverseLayout, interactionSource)
}

/** [Scrollbar] for a `LazyColumn` or `LazyRow` with [state]; the thumb follows the items' estimated size. */
@Composable
public fun Scrollbar(
    state: LazyListState,
    orientation: Orientation,
    modifier: Modifier = Modifier,
    reverseLayout: Boolean = false,
    interactionSource: MutableInteractionSource? = null,
) {
    BtScrollbar(rememberScrollbarAdapter(state), orientation, modifier.wheel(state, orientation, reverseLayout), reverseLayout, interactionSource)
}

/**
 * [Scrollbar] for content that scrolls by its own means (a drawn editor body, for example), through Compose's
 * [ScrollbarAdapter]: scroll offset, content and viewport sizes in pixels, and how to scroll. The wheel over this
 * bar is left to the content.
 */
@Composable
public fun Scrollbar(
    adapter: ScrollbarAdapter,
    orientation: Orientation,
    modifier: Modifier = Modifier,
    reverseLayout: Boolean = false,
    interactionSource: MutableInteractionSource? = null,
) {
    BtScrollbar(adapter, orientation, modifier, reverseLayout, interactionSource)
}

/**
 * The wheel over the bar scrolls [state] as over the content (the same direction rule as `verticalScroll`).
 * `scrollable` brings scroll semantics of its own, which would duplicate the content's: cleared.
 */
@Composable
private fun Modifier.wheel(state: ScrollableState, orientation: Orientation, reverseLayout: Boolean): Modifier =
    this.clearAndSetSemantics { }
        .scrollable(state, orientation, reverseDirection = ScrollableDefaults.reverseDirection(LocalLayoutDirection.current, orientation, reverseLayout))

@Composable
private fun BtScrollbar(
    adapter: ScrollbarAdapter,
    orientation: Orientation,
    modifier: Modifier,
    reverseLayout: Boolean,
    interactionSource: MutableInteractionSource?,
) {
    val style = btScrollbarStyle()
    val source = interactionSource ?: remember { MutableInteractionSource() }
    when (orientation) {
        Orientation.Vertical -> VerticalScrollbar(adapter, modifier, reverseLayout, style, source)
        Orientation.Horizontal -> HorizontalScrollbar(adapter, modifier, reverseLayout, style, source)
    }
}

/**
 * The bar's look. bundle.css has no scrollbar rule (the browser's native bar); the one scrollbar the design system
 * colours, the Terminal's (bundle.js xterm.js theme), uses `line` at rest and `line-strong` hovered or dragged.
 * This bar is one step darker, `line-strong` at rest and `ink-muted` hovered or dragged, because tokens.json keeps
 * `line` decorative and never the only boundary of a control, while `line-strong` meets 3:1 on every surface.
 * Hover and drag look the same, as in that theme (`scrollbarSliderActiveBackground` equals the hover colour).
 */
@Composable
private fun btScrollbarStyle(): ScrollbarStyle {
    val c = Bt.colors
    return ScrollbarStyle(
        minimalHeight = ScrollbarSpec.MinThumbLength,
        thickness = ScrollbarSpec.Thickness,
        shape = RoundedCornerShape(BtRadius.radiusSm),
        hoverDurationMillis = if (Bt.reducedMotion) 0 else BtMotion.durationFast,
        unhoverColor = c.lineStrong,
        hoverColor = c.inkMuted,
    )
}
