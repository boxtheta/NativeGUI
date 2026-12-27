package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.BtStates
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.btFocusRing

/** Pagination values bundle.css sets without a token (`.bt-pager*`), and bundle.js's texts. */
internal object PaginationSpec {
    val Height: Dp = 32.dp // .bt-pager-btn, .bt-pager-num { height: 32px; min-width: 32px }
    val MinWidth: Dp = 32.dp
    val GapWidth: Dp = 24.dp // .bt-pager-gap { width: 24px }
    val FontSize: TextUnit = 13.sp // .bt-pager { font-size: 13px }
    val CurrentWeight = FontWeight(600) // [aria-current=page] { font-weight: 600 }
    val NAV_LABEL: String get() = Texts.navigation.pagination.label
    val PREVIOUS: String get() = Texts.navigation.pagination.previousButton
    val NEXT: String get() = Texts.navigation.pagination.nextButton
    const val GAP = "…"
    val CURRENT: String get() = Texts.navigation.currentPage
    fun pageLabel(n: Int) = Texts.navigation.pagination.page(number = n)
}

/** One entry of [paginationItems]: a page number or a gap (…). */
public sealed interface PaginationEntry {
    /** Page [number] (1-based). */
    public data class Page(val number: Int) : PaginationEntry

    /** A gap (…) before the current page's neighbours, or after them when [afterCurrent]. */
    public data class Gap(val afterCurrent: Boolean) : PaginationEntry
}

/**
 * The entries [Pagination] shows for [page] of [count] (bundle.js `pageList`): the first page, a gap if pages are
 * skipped, current − 1 … current + 1 (within 2 … count − 1), a gap if pages are skipped, and the last page.
 */
public fun paginationItems(page: Int, count: Int): List<PaginationEntry> {
    val out = mutableListOf<PaginationEntry>()
    val lo = maxOf(2, page - 1)
    val hi = minOf(count - 1, page + 1)
    out += PaginationEntry.Page(1)
    if (lo > 2) out += PaginationEntry.Gap(afterCurrent = false)
    for (i in lo..hi) out += PaginationEntry.Page(i)
    if (hi < count - 1) out += PaginationEntry.Gap(afterCurrent = true)
    if (count > 1) out += PaginationEntry.Page(count)
    return out
}

/**
 * Moves through a long, ordered list. [count] is the number of pages; shows ← Previous, the first and last pages,
 * the current page ±1 with … gaps between, and Next →. The current page is an `ink` block and reports "Current
 * page". Controlled with [page] and [onChange]; uncontrolled from [defaultPage] when [page] is null. Every button
 * is a Tab stop; click, Enter or Space activates it; Previous and Next are disabled (40 %, skipped by Tab) at the
 * ends.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
public fun Pagination(
    count: Int,
    modifier: Modifier = Modifier,
    page: Int? = null,
    onChange: (Int) -> Unit = {},
    defaultPage: Int = 1,
) {
    var inner by remember { mutableIntStateOf(defaultPage) }
    val current = page ?: inner
    val pages = if (count > 0) count else 1 // bundle.js: p.count || 1
    fun go(n: Int) {
        if (page == null) inner = n
        onChange(n)
    }
    val style = Bt.type.code.merge(TextStyle(fontSize = PaginationSpec.FontSize, fontFeatureSettings = "tnum"))
        .copy(lineHeight = TextUnit.Unspecified)
    FlowRow(
        modifier
            .btProbe("bt-pager")
            .semantics {
                contentDescription = PaginationSpec.NAV_LABEL
                isTraversalGroup = true
            },
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space2),
        verticalArrangement = Arrangement.spacedBy(BtSpace.space2),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        PagerButton(PaginationSpec.PREVIOUS, style, outlined = true, enabled = current > 1) { go(current - 1) }
        Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space1)) {
            paginationItems(current, pages).forEach { e ->
                when (e) {
                    is PaginationEntry.Page -> PagerButton(
                        e.number.toString(), style, outlined = false, enabled = true,
                        current = e.number == current, label = PaginationSpec.pageLabel(e.number),
                    ) { go(e.number) }
                    is PaginationEntry.Gap -> Box(
                        Modifier
                            .btProbe("bt-pager-gap")
                            .width(PaginationSpec.GapWidth)
                            .height(PaginationSpec.Height) // line-height: 32px
                            .clearAndSetSemantics { }, // aria-hidden
                        contentAlignment = Alignment.Center,
                    ) { BtText(PaginationSpec.GAP, style = style, color = Bt.colors.inkFaint, maxLines = 1, softWrap = false) }
                }
            }
        }
        PagerButton(PaginationSpec.NEXT, style, outlined = true, enabled = current < pages) { go(current + 1) }
    }
}

/**
 * `.bt-pager-btn` ([outlined]: `line-strong` border, `space-3` padding) or `.bt-pager-num` (transparent border,
 * `space-2` padding, at least 32 px wide; `ink` block when [current]). Hover: `surface-raised` and an `ink` border.
 */
@Composable
private fun PagerButton(
    text: String,
    style: TextStyle,
    outlined: Boolean,
    enabled: Boolean,
    current: Boolean = false,
    label: String? = null,
    onClick: () -> Unit,
) {
    val c = Bt.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val focused by source.collectIsFocusedAsState()
    // No transition in bundle.css; [aria-current] comes after :hover, so the current page stays ink on hover.
    val bg = when {
        current -> c.ink
        hovered -> c.surfaceRaised
        else -> Color.Transparent
    }
    val border = when {
        current || hovered -> c.ink
        outlined -> c.lineStrong
        else -> Color.Transparent
    }
    val fg = if (current) c.surface else c.ink
    val textStyle = if (current) style.merge(TextStyle(fontWeight = PaginationSpec.CurrentWeight)) else style
    val shape = RoundedCornerShape(BtRadius.radiusSm)
    Box(
        Modifier
            .btProbe(if (outlined) "bt-pager-btn" else "bt-pager-num")
            .height(PaginationSpec.Height)
            .widthIn(min = PaginationSpec.MinWidth)
            .btFocusRing(focused && enabled, BtRadius.radiusSm)
            .alpha(if (enabled) 1f else BtStates.DISABLED_ALPHA)
            .background(bg, shape)
            .border(BtStroke.strokeHairline, border, shape)
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .then(if (enabled) Modifier else Modifier.hoverable(source)) // :hover also matches a disabled button
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                if (label != null) contentDescription = label
                if (current) stateDescription = PaginationSpec.CURRENT
            }
            .padding(horizontal = (if (outlined) BtSpace.space3 else BtSpace.space2) + BtStroke.strokeHairline),
        contentAlignment = Alignment.Center,
    ) {
        BtText(
            text,
            Modifier.btCssTextWidth(text, textStyle).then(if (label != null) Modifier.clearAndSetSemantics { } else Modifier),
            style = textStyle,
            color = fg,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
        )
    }
}
