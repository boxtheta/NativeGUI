package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.BtStates
import org.boxtheta.ui.components.primitives.RovingOrientation
import org.boxtheta.ui.components.primitives.btCssLineBox
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.components.primitives.btFocusRing
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.rememberBtCssStrut
import org.boxtheta.ui.components.primitives.rememberRovingFocusState
import org.boxtheta.ui.components.primitives.rovingFocusGroup
import org.boxtheta.ui.components.primitives.rovingFocusItem
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.btFocusRing

/**
 * One tab (`index.d.ts` TabItem): [id], a short mono [label], an optional tabular [count] badge and the panel
 * [content] (no panel is shown for a tab without content, as in bundle.js). [enabled] false dims the tab, takes
 * it out of the arrow keys and clicks (not in the web version, which has no disabled tabs).
 * [interactionSource] reports the tab's hover and focus (pass one to observe or force them).
 */
@Immutable
public class TabItem(
    public val id: String,
    public val label: String,
    public val count: Int? = null,
    public val enabled: Boolean = true,
    public val interactionSource: MutableInteractionSource? = null,
    public val content: (@Composable () -> Unit)? = null,
)

/** Tabs values bundle.css sets without a token (`.bt-tab`, `.bt-tab-count`). */
internal object TabsSpec {
    val TabHeight: Dp = 40.dp // .bt-tab { height: 40px }
    val FontSize: TextUnit = 13.sp // .bt-tab { font-size: 13px }
    val SelectedWeight = FontWeight(600) // .bt-tab[aria-selected=true] { font-weight: 600 }
    val CountFontSize: TextUnit = 11.sp // .bt-tab-count { font-size: 11px }
    val CountPadding: Dp = 5.dp // .bt-tab-count { padding: 0 5px }
}

/** Semantics: the id of the tab a panel belongs to (`aria-labelledby` / `aria-controls`; Compose has no relation property). */
public val TabPanelOf: SemanticsPropertyKey<String> = SemanticsPropertyKey("TabPanelOf")

/** The tab this node is the panel of (see [TabPanelOf]). */
public var SemanticsPropertyReceiver.tabPanelOf: String by TabPanelOf

/**
 * Switches between views of the same object (ARIA tabs pattern). [items] are the tabs; the chosen one is `ink`,
 * weight 600, underlined in `signal`, and its panel is shown below the tab list. Controlled with [value] and
 * [onChange]; uncontrolled from [defaultValue] (else the first tab) when [value] is null. [label] is the tab
 * list's accessible name.
 *
 * The tab list is one Tab stop (the chosen tab); ←/→ move and choose at once (automatic activation), the way they point
 * in a right-to-left layout too, wrapping, Home/End choose the first/last tab; disabled tabs are skipped. The panel is
 * the next Tab stop (`tabIndex 0`).
 *
 * When the tabs are wider than the list, it scrolls sideways (`overflow-x: auto`), and the list scrolls the chosen
 * tab into view whenever it would be out of it: when it is chosen, from outside too, and when the list narrows.
 */
@Composable
public fun Tabs(
    items: List<TabItem>,
    modifier: Modifier = Modifier,
    value: String? = null,
    onChange: (String) -> Unit = {},
    defaultValue: String? = null,
    label: String? = null,
) {
    val c = Bt.colors
    var inner by remember { mutableStateOf(defaultValue ?: items.firstOrNull()?.id) }
    val current = value ?: inner
    val selectedIndex = items.indexOfFirst { it.id == current }
    fun isEnabled(i: Int) = items.getOrNull(i)?.enabled == true
    fun select(i: Int) {
        val t = items.getOrNull(i) ?: return
        if (!t.enabled) return
        if (value == null) inner = t.id
        onChange(t.id)
    }
    val roving = rememberRovingFocusState(selectedIndex.coerceAtLeast(0))
    // The Tab stop is the chosen tab (bundle.js: tabIndex 0 on aria-selected), also after an outside change.
    LaunchedEffect(selectedIndex) { if (selectedIndex >= 0) roving.activeIndex = selectedIndex }

    val tabStyle = Bt.type.code.merge(TextStyle(fontSize = TabsSpec.FontSize)).copy(lineHeight = TextUnit.Unspecified)
    val line = c.line
    val active = items.getOrNull(selectedIndex)
    val scroll = rememberScrollState()
    // Each tab's left and right edge in the list's content, for scrolling the chosen one into view.
    val edges = remember { mutableStateMapOf<Int, Pair<Int, Int>>() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    LaunchedEffect(scroll, selectedIndex, rtl) {
        // Only the list's own scroll: bringIntoView would also scroll every scrolling ancestor to the tab.
        snapshotFlow { edges[selectedIndex] to scroll.viewportSize }.collect { (edge, viewport) ->
            if (edge == null || viewport <= 0) return@collect
            // The scroll counts from the start of the content, which is its right edge in a right-to-left layout.
            val content = viewport + scroll.maxValue
            val (start, end) = if (rtl) content - edge.second to content - edge.first else edge
            when {
                end - start > viewport || start < scroll.value -> scroll.scrollTo(start)
                end > scroll.value + viewport -> scroll.scrollTo(end - viewport)
            }
        }
    }

    Column(modifier.btProbe("bt-tabs")) {
        Row(
            Modifier
                .fillMaxWidth()
                .btProbe("bt-tablist")
                // border-bottom: 1px solid line, under the scrolling padding box
                .drawBehind {
                    val h = BtStroke.strokeHairline.toPx()
                    drawRect(line, Offset(0f, size.height - h), Size(size.width, h))
                }
                .padding(bottom = BtStroke.strokeHairline)
                // overflow-x: auto clips the padding box: the tabs' focus rings and the bottom half of the underline
                .clipToBounds()
                .horizontalScroll(scroll)
                .semantics { if (label != null) contentDescription = label }
                .selectableGroup()
                .rovingFocusGroup(
                    roving, items.size, RovingOrientation.Horizontal, wrap = true,
                    isEnabled = ::isEnabled, selectOnMove = true, onSelect = ::select,
                ),
            horizontalArrangement = Arrangement.spacedBy(BtSpace.space1),
        ) {
            items.forEachIndexed { i, t ->
                Tab(
                    t,
                    selected = i == selectedIndex,
                    textStyle = tabStyle,
                    modifier = Modifier
                        .onPlaced { edges[i] = it.positionInParent().x.toInt().let { x -> x to x + it.size.width } }
                        .rovingFocusItem(roving, i),
                ) { select(i) }
            }
        }
        if (active?.content != null) {
            val panelSource = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .fillMaxWidth()
                    .btProbe("bt-tabpanel")
                    .btFocusRing(panelSource, BtRadius.radius0)
                    .semantics { tabPanelOf = active.id }
                    .focusable(interactionSource = panelSource)
                    .padding(vertical = BtSpace.space4),
            ) { active.content.invoke() }
        }
    }
}

/** One `.bt-tab`: `role="tab"` button, `ink-muted` (`ink` on hover and when chosen), the count badge after the label. */
@Composable
private fun Tab(item: TabItem, selected: Boolean, textStyle: TextStyle, modifier: Modifier, onSelect: () -> Unit) {
    val c = Bt.colors
    val source = item.interactionSource ?: remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val focused by source.collectIsFocusedAsState()
    val fg = if (selected || hovered) c.ink else c.inkMuted // no transition on .bt-tab
    val style = if (selected) textStyle.merge(TextStyle(fontWeight = TabsSpec.SelectedWeight)) else textStyle
    val signal = c.signal
    Row(
        modifier
            .btProbe("bt-tab")
            .height(TabsSpec.TabHeight)
            .btFocusRing(focused && item.enabled, BtRadius.radius0)
            .alpha(if (item.enabled) 1f else BtStates.DISABLED_ALPHA)
            // ::after { bottom: -1px; height: stroke-bracket; background: signal }: the tab list's overflow clips its
            // lower pixel (the one over the tab list's border), so the browser shows the top stroke-bracket − 1 px.
            .drawWithContent {
                drawContent()
                if (selected) {
                    val h = (BtStroke.strokeBracket - BtStroke.strokeHairline).toPx()
                    drawRect(signal, Offset(0f, size.height - h), Size(size.width, h))
                }
            }
            .pointerHoverIcon(if (item.enabled) PointerIcon.Hand else PointerIcon.Default)
            .then(if (item.enabled) Modifier else Modifier.hoverable(source))
            .selectable(
                selected = selected,
                interactionSource = source,
                indication = null,
                enabled = item.enabled,
                role = Role.Tab,
                onClick = onSelect,
            )
            .padding(horizontal = BtSpace.space3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space2),
    ) {
        BtText(
            item.label,
            Modifier.btCssTextWidth(item.label, style),
            style = style,
            color = fg,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
        )
        if (item.count != null) TabCount(item.count.toString(), style)
    }
}

/** `.bt-tab-count`: 11px tabular figures on `surface-sunken`, `radius-sm`, in the tab's weight. */
@Composable
private fun TabCount(text: String, tabStyle: TextStyle) {
    val c = Bt.colors
    val style = tabStyle.merge(TextStyle(fontSize = TabsSpec.CountFontSize, fontFeatureSettings = "tnum"))
    val strut = rememberBtCssStrut(style) // line-height: normal, as the browser rounds it (14 px)
    BtText(
        text,
        Modifier
            .btProbe("bt-tab-count")
            .background(c.surfaceSunken, RoundedCornerShape(BtRadius.radiusSm))
            .padding(horizontal = TabsSpec.CountPadding)
            .btCssTextWidth(text, style)
            .btCssLineBox(strut.lineHeight.sp),
        style = style,
        color = c.inkMuted,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Visible,
    )
}
