package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.Caret
import org.boxtheta.ui.components.primitives.CaretDirection
import org.boxtheta.ui.components.primitives.Disclosure
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.btSelectionMark
import org.boxtheta.ui.components.primitives.startOffset
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtBreakpoint
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtContentColor
import org.boxtheta.ui.theme.LocalBtTextStyle
import org.boxtheta.ui.theme.animateBtColor
import org.boxtheta.ui.theme.btFocusRing
import org.boxtheta.ui.theme.btFocusRingVisible
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * One link of a [Sidebar] (`index.d.ts` SidebarItem): [label], the page it leads to ([href], opened through
 * `LocalUriHandler`, or [onClick], which wins), a tabular [count] badge, and [current] for the page on screen (the
 * app decides; the sidebar only draws it). [interactionSource] receives the link's hover and focus.
 */
@Immutable
public data class SidebarItem(
    val href: String,
    val label: String,
    val count: Int? = null,
    val current: Boolean = false,
    val onClick: (() -> Unit)? = null,
    val interactionSource: MutableInteractionSource? = null,
)

/**
 * One group of a [Sidebar] (`index.d.ts` SidebarSection): its [items] under an optional [title] (the `label`
 * style). A [collapsible] group with a title is a disclosure that starts open unless [defaultOpen] is false; [id]
 * (else the title, else the position) keeps its open state across recompositions. [titleInteractionSource]
 * receives the collapsible title's hover and focus.
 */
@Immutable
public data class SidebarSection(
    val items: List<SidebarItem>,
    val id: String? = null,
    val title: String? = null,
    val collapsible: Boolean = false,
    val defaultOpen: Boolean = true,
    val titleInteractionSource: MutableInteractionSource? = null,
)

/** Sidebar values bundle.css sets without a token, and its words for assistive technology. */
internal object SidebarSpec {
    /** `.bt-sidebar { width: 256px }` (border-box: the 1 px right hairline is inside). */
    val Width = 256.dp
    /** `.bt-sidebar-link { min-height: 32px }`. */
    val LinkMinHeight = 32.dp
    /** `.bt-sidebar-link[aria-current=page] { font-weight: 600 }`. */
    val CurrentWeight = FontWeight(600)
    /** `.bt-sidebar-title { font-size: 11px; line-height: 16px; font-weight: 500; letter-spacing: .08em }`. */
    val TitleFontSize = 11.sp
    val TitleLineHeight = 16.sp
    const val TITLE_TRACKING_EM = 0.08f
    /** `.bt-sidebar-count { font-size: 11px; font-weight: 400; padding: 0 5px }` in the inherited 20 px line. */
    val CountFontSize = 11.sp
    val CountWeight = FontWeight(400)
    val CountPaddingX = 5.dp

    /** bundle.js: `nav aria-label={label || 'Sections'}`. */
    val DEFAULT_LABEL: String get() = Texts.navigation.sidebar.label
    /** What `aria-current="page"` is announced as. */
    val CURRENT: String get() = Texts.navigation.currentPage
}

/**
 * Section navigation down the left edge of a tool window or document (`.bt-sidebar`): 256 px wide on `surface` with
 * a `line` hairline on the right, an optional [header] (a project name, a revision) and [footer] (a StatusPill),
 * and [sections] of links between them. Slots get the sidebar's mono 13/20 text.
 *
 * The app marks the current item ([SidebarItem.current]); it gets `signal-soft`, a 2 px `signal` edge and weight
 * 600, and is announced as the current page. Every link is one Tab stop; Enter or a click follows it (Space does
 * not, as for a web link). A collapsible section's title is a Tab stop too, toggled by click, Enter or Space. It
 * starts open unless `defaultOpen` is false, and a closed group opens once it holds the current item; the sidebar
 * opens a group at most once and never closes one: only the reader does. Focus rings are drawn inset.
 *
 * The sidebar is as tall as its content, or as the parent's minimum height (the body takes the extra space, so
 * the footer sits at the bottom). With [sticky] it fills the parent's height and scrolls its content. In a window
 * narrower than `bp-md` (720 px) it becomes a full-width block with the hairline below it; the page layout does the
 * stacking. [label] is the navigation landmark's accessible name.
 */
@Composable
public fun Sidebar(
    sections: List<SidebarSection>,
    modifier: Modifier = Modifier,
    label: String = SidebarSpec.DEFAULT_LABEL,
    sticky: Boolean = false,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    val c = Bt.colors
    val line = c.line
    val density = LocalDensity.current
    val narrow = with(density) { LocalWindowInfo.current.containerSize.width.toDp() } < BtBreakpoint.bpMd
    val hairline = BtStroke.strokeHairline
    // Groups the sidebar has opened (bundle.js `opened`, a ref: plain memory, not state) and the open state of each.
    val opened = remember { HashSet<String>() }
    val open = remember { mutableStateMapOf<String, Boolean>() }
    val base = Bt.type.code // `.bt-sidebar { font-family: var(--font-mono); font-size: 13px; line-height: 20px }`

    val frame = modifier
        .btProbe("bt-sidebar")
        .then(if (narrow) Modifier.fillMaxWidth() else Modifier.width(SidebarSpec.Width))
        .then(if (sticky && !narrow) Modifier.fillMaxHeight() else Modifier)
        .background(c.surface)
        .drawBehind {
            val w = hairline.toPx()
            if (narrow) drawRect(line, Offset(0f, size.height - w), Size(size.width, w))
            else drawRect(line, startOffset(size.width - w, w), Size(w, size.height)) // border-right: towards the page
        }
        .semantics {
            contentDescription = label
            isTraversalGroup = true
        }
        .then(if (sticky && !narrow) Modifier.verticalScroll(rememberScrollState()) else Modifier)
        .padding(end = if (narrow) 0.dp else hairline, bottom = if (narrow) hairline else 0.dp)

    CompositionLocalProvider(LocalBtTextStyle provides base, LocalBtContentColor provides c.ink) {
        Layout(
            content = {
                if (header != null) {
                    Box(
                        Modifier
                            .layoutId(SidebarSlot.Head)
                            .btProbe("bt-sidebar-head")
                            .drawBehind { drawRect(line, Offset(0f, size.height - hairline.toPx()), Size(size.width, hairline.toPx())) }
                            .padding(start = BtSpace.space4, top = BtSpace.space4, end = BtSpace.space4, bottom = BtSpace.space4 + hairline),
                    ) { header() }
                }
                Column(
                    Modifier
                        .layoutId(SidebarSlot.Body)
                        .btProbe("bt-sidebar-body")
                        .padding(vertical = BtSpace.space4),
                    verticalArrangement = Arrangement.spacedBy(BtSpace.space4),
                ) {
                    sections.forEachIndexed { i, s ->
                        val key = s.id ?: s.title ?: i.toString()
                        if (s.collapsible && s.title != null) {
                            if ((s.defaultOpen || s.items.any { it.current }) && opened.add(key)) open[key] = true
                            SidebarGroup(s, open[key] ?: false, onOpenChange = { open[key] = it })
                        } else {
                            SidebarGroup(s, true, onOpenChange = null)
                        }
                    }
                }
                if (footer != null) {
                    Box(
                        Modifier
                            .layoutId(SidebarSlot.Foot)
                            .btProbe("bt-sidebar-foot")
                            .drawBehind { drawRect(line, Offset.Zero, Size(size.width, hairline.toPx())) }
                            .padding(start = BtSpace.space4, top = BtSpace.space3 + hairline, end = BtSpace.space4, bottom = BtSpace.space3),
                    ) { footer() }
                }
            },
            modifier = frame,
        ) { measurables, constraints ->
            // A flex column: head and foot at their content height, the body (`flex: 1`) taking any extra height.
            val loose = Constraints(minWidth = constraints.maxWidth.takeIf { constraints.hasBoundedWidth } ?: 0, maxWidth = constraints.maxWidth)
            val head = measurables.firstOrNull { it.layoutId == SidebarSlot.Head }?.measure(loose)
            val foot = measurables.firstOrNull { it.layoutId == SidebarSlot.Foot }?.measure(loose)
            val fixed = (head?.height ?: 0) + (foot?.height ?: 0)
            val bodyMin = max(0, constraints.minHeight - fixed)
            val body = measurables.first { it.layoutId == SidebarSlot.Body }.measure(loose.copy(minHeight = bodyMin))
            val width = listOfNotNull(head?.width, body.width, foot?.width).max().coerceIn(constraints.minWidth, constraints.maxWidth)
            val height = (fixed + body.height).coerceIn(constraints.minHeight, constraints.maxHeight)
            layout(width, height) {
                head?.place(0, 0)
                body.place(0, head?.height ?: 0)
                foot?.place(0, height - foot.height)
            }
        }
    }
}

private enum class SidebarSlot { Head, Body, Foot }

/**
 * `.bt-sidebar-group`: the title (a disclosure summary when [onOpenChange] is set) and the list. A closed group
 * keeps its list laid out but neither drawn, focusable nor read (as a closed `details` keeps its content under
 * `content-visibility: hidden`), so the list's place does not jump when it opens.
 */
@Composable
private fun SidebarGroup(section: SidebarSection, open: Boolean, onOpenChange: ((Boolean) -> Unit)?) {
    Column(Modifier.btProbe("bt-sidebar-group").fillMaxWidth()) {
        val title = section.title
        if (onOpenChange != null && title != null) {
            val source = section.titleInteractionSource ?: remember { MutableInteractionSource() }
            val hovered by source.collectIsHoveredAsState()
            Disclosure(
                expanded = open,
                onExpandedChange = onOpenChange,
                summaryModifier = Modifier.btProbe("bt-sidebar-title").fillMaxWidth(),
                focusRingInset = true,
                focusRingRadius = BtRadius.radius0,
                interactionSource = source,
                summary = { _, progress ->
                    // `summary.bt-sidebar-title:hover { color: var(--ink) }`, no transition.
                    SidebarTitle(title, if (hovered) Bt.colors.ink else Bt.colors.inkFaint, Modifier.weight(1f)) {
                        // `.bt-sidebar-group:not([open]) > .bt-sidebar-title .bt-caret { transform: rotate(-45deg) }`, 160 ms eased.
                        val angle = CaretDirection.Right.cssAngle + (CaretDirection.Down.cssAngle - CaretDirection.Right.cssAngle) * progress
                        ProbedCaret(angle)
                    }
                },
            ) {}
        } else if (title != null) {
            SidebarTitle(title, Bt.colors.inkFaint, Modifier.btProbe("bt-sidebar-title").fillMaxWidth(), caret = null)
        }
        if (open) {
            SidebarList(section.items, interactive = true)
        } else {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clipToBounds() // outside the zero-height layout: clips drawing and pointer input to nothing
                    .layout { m, c ->
                        val p = m.measure(c.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                        layout(p.width, 0) { p.place(0, 0) }
                    }
                    .clearAndSetSemantics { },
            ) { SidebarList(section.items, interactive = false) }
        }
    }
}

/**
 * `.bt-sidebar-title`: a 24 px row (`space-1` above and below, `space-4` either side) holding the upper-cased
 * [title] in [color] and, for a collapsible group, the [caret] at the far end.
 */
@Composable
private fun SidebarTitle(title: String, color: Color, modifier: Modifier, caret: (@Composable () -> Unit)?) {
    val style = Bt.type.code.merge(
        TextStyle(
            fontSize = SidebarSpec.TitleFontSize,
            lineHeight = SidebarSpec.TitleLineHeight,
            fontWeight = Bt.type.label.fontWeight,
            letterSpacing = SidebarSpec.TITLE_TRACKING_EM.em,
        ),
    )
    Row(
        modifier.padding(horizontal = BtSpace.space4, vertical = BtSpace.space1),
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BtText(
            title.uppercase(), // text-transform: uppercase; the accessible text stays as written
            Modifier.weight(1f).clearAndSetSemantics { text = AnnotatedString(title) },
            style = style,
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
        caret?.invoke()
    }
}

/**
 * A [Caret] at [angle] with a `bt-caret` probe on its transformed bounds (what the browser reports for the rotated
 * 6 × 6 box with its right and bottom borders: about 9.9 px square, centred on the box).
 */
@Composable
private fun ProbedCaret(angle: Float) {
    val density = LocalDensity.current.density
    // As Caret: the 1.5 px border is floored to whole device pixels (1 px at 1x).
    val border = (floor(1.5f * density) / density).coerceAtLeast(1f / density)
    val side = 6f + border // border box, CSS px
    val bound = side * sqrt(2f)
    // The margin box (margin: -3px 2px 0 2px) is the Caret's layout box; the border box's centre in it.
    val centreX = 2f + side / 2f
    val centreY = -3f + side / 2f
    Box {
        Caret(angle = angle)
        Spacer(
            Modifier
                .layout { m, _ ->
                    val px = (bound * density).roundToInt()
                    val p = m.measure(Constraints.fixed(px, px))
                    layout(0, 0) {
                        val x = ((centreX - bound / 2f) * density).roundToInt()
                        // placeRelative needs a width to mirror in, and this layout has none
                        p.place(if (layoutDirection == LayoutDirection.Rtl) -x - px else x, ((centreY - bound / 2f) * density).roundToInt())
                    }
                }
                .btProbe("bt-caret"),
        )
    }
}

/** `.bt-sidebar-list`: `space-1` below the title, one link per item. Not [interactive] in a closed group. */
@Composable
private fun SidebarList(items: List<SidebarItem>, interactive: Boolean) {
    Column(Modifier.padding(top = BtSpace.space1).btProbe("bt-sidebar-list").fillMaxWidth()) {
        items.forEach { SidebarLink(it, interactive) }
    }
}

/**
 * `.bt-sidebar-link`: at least 32 px tall, `space-4` either side, the label in `ink-muted` (`ink` on hover, on
 * `surface-raised`, 80 ms) and the count at the far end. The current item has the selection mark; a keyboard focus
 * ring (inset, `focus`) replaces its signal edge, as the later CSS rule does.
 */
@Composable
private fun SidebarLink(item: SidebarItem, interactive: Boolean) {
    val c = Bt.colors
    val source = item.interactionSource ?: remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val focused by source.collectIsFocusedAsState()
    val ring = interactive && btFocusRingVisible(focused)
    val ground by animateBtColor(if (hovered && !item.current) c.surfaceRaised else Color.Transparent, label = "sidebarLinkBg")
    val ink by animateBtColor(if (item.current || hovered) c.ink else c.inkMuted, label = "sidebarLinkInk")
    val style = Bt.type.code.let { if (item.current) it.merge(TextStyle(fontWeight = SidebarSpec.CurrentWeight)) else it }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = SidebarSpec.LinkMinHeight)
            .btProbe("bt-sidebar-link")
            .background(ground)
            .then(
                when {
                    item.current && ring -> Modifier.background(c.signalSoft)
                    item.current -> Modifier.btSelectionMark(true)
                    else -> Modifier
                },
            )
            .btFocusRing(ring, BtRadius.radius0, inset = true)
            .then(
                if (interactive) {
                    Modifier
                        .btLinkBehavior(item.href, item.onClick, source)
                        .then(if (item.current) Modifier.semantics { stateDescription = SidebarSpec.CURRENT } else Modifier)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = BtSpace.space4),
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BtText(item.label, Modifier.weight(1f), style = style, color = ink)
        if (item.count != null) SidebarCount(item.count.toString())
    }
}

/** `.bt-sidebar-count`: mono 11 px tabular figures in `ink-muted` on `surface-sunken`, `radius-sm`, 20 px tall. */
@Composable
private fun SidebarCount(text: String) {
    val style = Bt.type.data.merge(TextStyle(fontSize = SidebarSpec.CountFontSize, lineHeight = Bt.type.code.lineHeight, fontWeight = SidebarSpec.CountWeight))
    Box(
        Modifier
            .btProbe("bt-sidebar-count")
            .height(with(LocalDensity.current) { style.lineHeight.toDp() })
            .background(Bt.colors.surfaceSunken, RoundedCornerShape(BtRadius.radiusSm))
            .padding(horizontal = SidebarSpec.CountPaddingX),
        contentAlignment = Alignment.Center,
    ) {
        BtText(text, Modifier.btCssTextWidth(text, style), style = style, color = Bt.colors.inkMuted, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
    }
}
