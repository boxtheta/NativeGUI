package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.BtResponsive
import org.boxtheta.ui.components.BtWidthClass
import org.boxtheta.ui.components.BtWidthClassSpec
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonVariant
import org.boxtheta.ui.components.IconButton
import org.boxtheta.ui.components.MenuBar
import org.boxtheta.ui.components.MenuBarItem
import org.boxtheta.ui.components.MenuBarMenu
import org.boxtheta.ui.components.MenuShortcut
import org.boxtheta.ui.components.ResponsiveShell
import org.boxtheta.ui.components.SearchField
import org.boxtheta.ui.components.SegmentedControl
import org.boxtheta.ui.components.SidebarItem
import org.boxtheta.ui.components.SidebarSection
import org.boxtheta.ui.components.TabItem
import org.boxtheta.ui.components.Tabs
import org.boxtheta.ui.components.Toolbar
import org.boxtheta.ui.components.ToolbarOverflow
import org.boxtheta.ui.components.ToolbarScope
import org.boxtheta.ui.components.WindowControls
import org.boxtheta.ui.components.WindowTitleBar
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.components.rememberMenuBarState
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtFrozenAnimations

/** The library's responsive pieces (library extensions; the design system has no page for them). */
val ResponsivePage = GalleryPage(
    name = "Responsive",
    reference = { ResponsiveReference() },
    states = { ResponsiveStates() },
)

private val shellSections = listOf(
    SidebarSection(listOf(SidebarItem("#overview", "Overview"), SidebarItem("#ports", "Ports", count = 14, current = true), SidebarItem("#timing", "Timing")), title = "Core"),
    SidebarSection(listOf(SidebarItem("#regressions", "Regressions", count = 3), SidebarItem("#coverage", "Coverage")), title = "Verification"),
)

/** The registry toolbar of the Toolbar page, with menu forms for the buttons and the close button. */
@Composable
private fun ToolbarScope.overflowActions(onAction: (String) -> Unit = {}) {
    SearchField("Find", hideLabel = true, placeholder = "Find a key")
    Separator()
    Button("New node", { onAction("New node") }, Modifier.overflowMenuItem("New node") { onAction("New node") })
    Button("New value", { onAction("New value") }, Modifier.overflowMenuItem("New value") { onAction("New value") })
    Button("Rename", { onAction("Rename") }, Modifier.overflowMenuItem("Rename") { onAction("Rename") }, variant = ButtonVariant.Ghost)
    Spacer()
    SegmentedControl("Radix", listOf("Dec", "Hex"))
    // IconButton puts its modifier inside its tooltip host: the menu form goes on a Box around it.
    Box(Modifier.overflowMenuItem("Close store") { onAction("Close store") }) {
        IconButton("Close store", { onAction("Close store") }, variant = ButtonVariant.Secondary) { BtText(BtGlyphs.TIMES) }
    }
}

/** A labelled frame [width] wide and [height] tall around [content]. */
@Composable
private fun Framed(label: String, width: Int?, height: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
        BtText(label, style = Bt.type.code, color = Bt.colors.inkMuted)
        Box(
            (if (width == null) Modifier.fillMaxWidth() else Modifier.width(width.dp))
                .height(height.dp)
                .border(BtStroke.strokeHairline, Bt.colors.lineStrong)
                .padding(BtStroke.strokeHairline),
        ) { content() }
    }
}

/**
 * The width classes and their limits, ResponsiveShell at three widths (a drawer behind Menu at 400, docked at 760
 * and at the page's width), and a Toolbar with `overflow = Menu` at four widths.
 */
@Composable
fun ResponsiveReference() {
    BtStackLayout {
        StatesSection("Width classes (library extension, from the bp-md and bp-lg tokens)") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
                listOf(
                    BtWidthClass.Compact to "below ${BtWidthClassSpec.MediumMin.value.toInt()} dp",
                    BtWidthClass.Medium to "${BtWidthClassSpec.MediumMin.value.toInt()} to ${BtWidthClassSpec.ExpandedMin.value.toInt() - 1} dp",
                    BtWidthClass.Expanded to "from ${BtWidthClassSpec.ExpandedMin.value.toInt()} dp",
                ).forEach { (cls, range) ->
                    Column(Modifier.border(BtStroke.strokeHairline, Bt.colors.line).padding(BtSpace.space3)) {
                        BtText(cls.name, style = Bt.type.h3)
                        BtText(range, style = Bt.type.code, color = Bt.colors.inkMuted)
                    }
                }
            }
            BtResponsive(Modifier.fillMaxWidth()) { cls -> BtText("BtResponsive here, at this section's width: $cls", style = Bt.type.code) }
        }
        StatesSection("ResponsiveShell: a drawer behind Menu when Compact, docked from Medium") {
            listOf(400 to "400 dp: Compact", 760 to "760 dp: Medium", null to "page width: Medium").forEach { (w, label) ->
                Framed(label, w, 220) {
                    ResponsiveShell(shellSections, label = "Sections", topBar = {
                        Toolbar("Port actions", overflow = ToolbarOverflow.Menu) { overflowActions() }
                    }) {
                        Box(Modifier.padding(BtSpace.space4)) { BtText("Ports of dma_core (${widthClass.name})") }
                    }
                }
            }
        }
        StatesSection("Toolbar overflow = Menu: buttons with a menu form move into More from the end; the field and Radix stay") {
            listOf(null, 640, 480, 360).forEach { w ->
                Toolbar("Registry actions", if (w == null) Modifier.fillMaxWidth() else Modifier.width(w.dp), overflow = ToolbarOverflow.Menu) { overflowActions() }
            }
        }
    }
}

/** Window operations that do nothing, for a title bar drawn in the page. */
private object StillControls : WindowControls {
    override val isMaximized = false
    override val canMinimize = true
    override val canMaximize = true
    override fun minimize() = Unit
    override fun toggleMaximize() = Unit
    override fun close() = Unit
    override fun moveStart(pointer: Offset) = Unit
    override fun moveTo(pointer: Offset) = Unit
    override fun moveEnd() = Unit
}

private fun nineMenus(): List<MenuBarMenu> = listOf("File", "Edit", "Selection", "View", "Go", "Run", "Terminal", "Window", "Help").map { l ->
    MenuBarMenu(l, l.first(), listOf(MenuBarItem.Action("$l…", {}, if (l == "File") MenuShortcut(Key.O) else null, mnemonic = 'A')))
}

/**
 * A collapsible menu bar in a custom title bar (folded into Menu when narrow, held open headless), Tabs revealing a
 * chosen tab that starts out of view, and a live Toolbar with overflow whose More rows run the buttons' actions.
 */
@Composable
fun ResponsiveStates() {
    val headless = LocalBtFrozenAnimations.current
    BtStackLayout {
        StatesSection("Title bar with nine menus (collapsible MenuBar, as BtWindow draws it): inline at 1000, one Menu title at 480 with the buttons and a drag area kept (open: File's submenu)") {
            listOf<Int?>(null, 480).forEach { w ->
                val state = rememberMenuBarState()
                if (headless && w != null) {
                    LaunchedEffect(Unit) {
                        // Once the bar has laid out and collapsed (a change of form closes an open menu).
                        withFrameNanos { }
                        withFrameNanos { }
                        state.open(0, fromKeyboard = true)
                        state.highlight(0, 0)
                    }
                }
                Box((if (w == null) Modifier.fillMaxWidth() else Modifier.width(w.dp)).height(if (w == null) 40.dp else 360.dp)) {
                    Column(Modifier.fillMaxWidth().border(BtStroke.strokeHairline, Bt.colors.lineStrong).padding(BtStroke.strokeHairline)) {
                        WindowTitleBar("dma_core · registry", StillControls, menuBar = { MenuBar(nineMenus(), state, collapsible = true) })
                    }
                }
            }
        }
        StatesSection("Tabs in 300 dp with the last tab chosen: the list scrolls it into view") {
            Box(Modifier.width(300.dp)) {
                Tabs(
                    listOf(TabItem("overview", "Overview"), TabItem("ports", "Ports", count = 14), TabItem("registers", "Registers", count = 9), TabItem("timing", "Timing") { BtText("Timing constraints.") }),
                    defaultValue = "timing",
                    label = "Views",
                )
            }
        }
        StatesSection("Live: a Toolbar with overflow; the More rows run the same actions (last one below)") {
            var last by remember { mutableStateOf("none") }
            Toolbar("Registry actions, live", Modifier.width(480.dp), overflow = ToolbarOverflow.Menu) { overflowActions { last = it } }
            BtText("last action = $last", style = Bt.type.code, color = Bt.colors.inkMuted)
        }
    }
}
