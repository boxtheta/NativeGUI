package org.boxtheta.ui.gallery

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.components.ButtonVariant
import org.boxtheta.ui.components.ResponsiveShell
import org.boxtheta.ui.components.Scrollbar
import org.boxtheta.ui.components.primitives.RovingOrientation
import org.boxtheta.ui.components.primitives.btFocusRing
import org.boxtheta.ui.components.primitives.btSelectionMark
import org.boxtheta.ui.components.primitives.rememberRovingFocusState
import org.boxtheta.ui.components.primitives.rovingFocusGroup
import org.boxtheta.ui.components.primitives.rovingFocusItem
import org.boxtheta.ui.testkit.BtSceneRoot
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtLabel
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.animateBtColor

/** Sidebar values of `.bt-sidebar` / `.bt-sidebar-link` (bundle.css) that have no token. */
private object GallerySidebarSpec {
    val Width = 256.dp // .bt-sidebar { width: 256px }
    val LinkMinHeight = 32.dp // .bt-sidebar-link { min-height: 32px }
    val FontSize = 13.sp // .bt-sidebar { font-size: 13px; line-height: 20px }
    val LineHeight = 20.sp
    val CurrentWeight = FontWeight(600) // .bt-sidebar-link[aria-current=page] { font-weight: 600 }
}

/** The gallery's theme choice; [System] follows the operating system's appearance while the app runs. */
enum class GalleryTheme { System, Light, Dark }

/**
 * The gallery window content: page list and switches on the left, the selected page on the right. In a Compact
 * window (below `bp-md`) the page list is in a drawer opened by the Menu button ([ResponsiveShell]). Pages keep
 * their 1000 px reference width: the page host scrolls both ways, with scrollbars.
 */
@Composable
fun GalleryApp(
    page: String,
    onPage: (String) -> Unit,
    theme: GalleryTheme,
    onTheme: (GalleryTheme) -> Unit,
    reducedMotion: Boolean,
    onReducedMotion: (Boolean) -> Unit,
) {
    val dark = when (theme) {
        GalleryTheme.System -> org.boxtheta.ui.theme.isBtSystemDark()
        GalleryTheme.Light -> false
        GalleryTheme.Dark -> true
    }
    BtSceneRoot(dark, reducedMotion, Modifier.fillMaxSize()) {
        ResponsiveShell(
            sidebar = {
                Sidebar(page, { onPage(it); closeDrawer() }, theme, onTheme, reducedMotion, onReducedMotion, inDrawer = isDrawer)
            },
            modifier = Modifier.fillMaxSize(),
            drawerTitle = "BoxTheta component gallery",
        ) {
            PageHost(GalleryPages.byName(page) ?: GalleryPages.all.first(), compact = isDrawer)
        }
    }
}

/** The selected page: title, reference and states, scrolling both ways with scrollbars; less padding when [compact]. */
@Composable
private fun PageHost(def: GalleryPage, compact: Boolean) {
    val vertical = rememberScrollState()
    val horizontal = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(vertical)
                .horizontalScroll(horizontal)
                .padding(if (compact) BtSpace.space4 else BtSpace.space8),
            verticalArrangement = Arrangement.spacedBy(BtSpace.space6),
        ) {
            BtText(def.name, style = Bt.type.h1)
            val referenceTitle = if (GalleryPages.hasBrowserReference(def)) {
                "Reference: components/${def.name}/preview.html at $REFERENCE_WIDTH_DP px"
            } else {
                "Reference at $REFERENCE_WIDTH_DP px (no design-system preview to compare with)"
            }
            PageSection(referenceTitle) { def.reference() }
            PageSection("States") { def.states() }
        }
        Scrollbar(vertical, Orientation.Vertical, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        Scrollbar(horizontal, Orientation.Horizontal, Modifier.align(Alignment.BottomStart).fillMaxWidth())
    }
}

@Composable
private fun PageSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
        BtLabel(title)
        Box(Modifier.width(REFERENCE_WIDTH_DP.dp).border(BtStroke.strokeHairline, Bt.colors.line)) { content() }
    }
}

/** A titled block inside a page's states section. */
@Composable
fun StatesSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
        BtText(title, style = Bt.type.h3)
        content()
    }
}

/**
 * The page list and the Theme and Motion switches: 256 px, full height, the list scrolling between the name and
 * the switches; [inDrawer], as tall as its content and as wide as the drawer (the drawer scrolls and has the title).
 */
@Composable
private fun Sidebar(
    page: String,
    onPage: (String) -> Unit,
    theme: GalleryTheme,
    onTheme: (GalleryTheme) -> Unit,
    reducedMotion: Boolean,
    onReducedMotion: (Boolean) -> Unit,
    inDrawer: Boolean = false,
) {
    val c = Bt.colors
    val pages = GalleryPages.all
    val roving = rememberRovingFocusState(pages.indexOfFirst { it.name == page }.coerceAtLeast(0))
    Column(
        if (inDrawer) {
            Modifier.fillMaxWidth()
        } else {
            Modifier
                .width(GallerySidebarSpec.Width)
                .fillMaxHeight()
                .drawWithContent {
                    drawContent()
                    val x = size.width - BtStroke.strokeHairline.toPx() / 2
                    drawLine(c.line, Offset(x, 0f), Offset(x, size.height), BtStroke.strokeHairline.toPx())
                }
        },
    ) {
        if (!inDrawer) {
            Column(Modifier.padding(BtSpace.space4)) {
                BtText("BoxTheta", style = Bt.type.h3)
                BtLabel("Component gallery", color = c.inkFaint)
            }
        }
        Column(
            (if (inDrawer) Modifier else Modifier.weight(1f).verticalScroll(rememberScrollState()))
                .fillMaxWidth()
                .padding(vertical = BtSpace.space4)
                .rovingFocusGroup(roving, pages.size, RovingOrientation.Vertical),
        ) {
            BtLabel("Components", Modifier.padding(horizontal = BtSpace.space4, vertical = BtSpace.space1), color = c.inkFaint)
            pages.forEachIndexed { i, p ->
                NavLink(p.name, current = p.name == page, Modifier.rovingFocusItem(roving, i)) {
                    roving.activeIndex = i
                    onPage(p.name)
                }
            }
        }
        Column(Modifier.padding(BtSpace.space4), verticalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
            ChoiceRow("Theme", GalleryTheme.entries.map { it.name to (it == theme) }) { onTheme(GalleryTheme.valueOf(it)) }
            ChoiceRow("Motion", listOf("Full" to !reducedMotion, "Reduced" to reducedMotion)) { onReducedMotion(it == "Reduced") }
        }
    }
}

@Composable
private fun ChoiceRow(label: String, choices: List<Pair<String, Boolean>>, onChoose: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space1)) {
        BtLabel(label)
        Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
            choices.forEach { (name, on) ->
                Button(name, { onChoose(name) }, variant = if (on) ButtonVariant.Primary else ButtonVariant.Secondary, size = ButtonSize.Sm)
            }
        }
    }
}

@Composable
private fun NavLink(title: String, current: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Bt.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val fg by animateBtColor(if (current || hovered) c.ink else c.inkMuted)
    val bg by animateBtColor(if (hovered && !current) c.surfaceRaised else Color.Transparent)
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = GallerySidebarSpec.LinkMinHeight)
            .btSelectionMark(current)
            .drawWithContent { drawRect(bg); drawContent() }
            .btFocusRing(source, inset = true)
            .clickable(source, indication = null, role = Role.Tab, onClick = onClick)
            .semantics { selected = current }
            .padding(horizontal = BtSpace.space4),
        contentAlignment = Alignment.CenterStart,
    ) {
        BtText(
            title,
            style = Bt.type.code.merge(
                TextStyle(
                    fontSize = GallerySidebarSpec.FontSize,
                    lineHeight = GallerySidebarSpec.LineHeight,
                    fontWeight = if (current) GallerySidebarSpec.CurrentWeight else null,
                ),
            ),
            color = fg,
            maxLines = 1,
        )
    }
}

