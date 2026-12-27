package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.components.ButtonVariant
import org.boxtheta.ui.components.DockLayout
import org.boxtheta.ui.components.DockLayoutModel
import org.boxtheta.ui.components.DockPanel
import org.boxtheta.ui.components.DockState
import org.boxtheta.ui.components.SplitPaneOrientation.Horizontal
import org.boxtheta.ui.components.SplitPaneOrientation.Vertical
import org.boxtheta.ui.components.TreeNode
import org.boxtheta.ui.components.TreeView
import org.boxtheta.ui.components.dockLayout
import org.boxtheta.ui.components.rememberDockState
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.RightToLeft
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.BtSceneInput
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText

private const val DRAG_TAG = "dock-drag"

/**
 * DockLayout (library extension; the design system has no page for it). The headless sections show docked layouts
 * and a drag in progress; floating windows are real windows, so they open only when the gallery runs as an
 * application (the Float buttons, or a tab dragged out of the layout).
 */
val DockPage = GalleryPage(
    name = "Dock",
    reference = { DockReference() },
    states = { DockStates() },
    // Holds the Explorer tab over the middle of the editor group: the ghost chip and the "add as a tab" preview.
    // The drag example is 640 × 300 dp; the Explorer tab is the first, at the strip's start.
    statesInputs = listOf(BtSceneInput.Drag(DRAG_TAG, from = Offset(36f, 14f), to = Offset(320f, 110f))),
)

/** The example IDE: explorer | (editor / (log, terminal)) | properties. */
private fun ideModel(): DockLayoutModel = dockLayout {
    split(Horizontal) {
        stack("explorer", weight = 1f)
        split(Vertical, weight = 3f) {
            stack("editor", "notes", weight = 2f)
            stack("log", "terminal", weight = 1f)
        }
        stack("properties", weight = 1f)
    }
}

private val tree = listOf(
    TreeNode(
        "src", "src",
        children = listOf(
            TreeNode("dma", "dma_core.sv"),
            TreeNode("axi", "axi_bridge.sv"),
            TreeNode("tb", "tb", children = listOf(TreeNode("tb_dma", "tb_dma.sv"))),
        ),
    ),
    TreeNode("build", "build.tcl"),
    TreeNode("constraints", "board.xdc"),
)

private val code = listOf(
    "module dma_core #(parameter W = 64) (",
    "  input  logic         clk,",
    "  input  logic         rst_n,",
    "  axi_stream.slave     s_axis,",
    "  axi_stream.master    m_axis",
    ");",
    "  always_ff @(posedge clk) begin",
    "    if (!rst_n) state <= IDLE;",
    "  end",
)

private val log = listOf("12:00  elaborating dma_core", "12:01  synthesis pass 1", "12:03  timing met (WNS 0.212 ns)", "12:04  bitstream written")

@Composable
private fun Lines(lines: List<String>, muted: Boolean = false) {
    Column(Modifier.padding(BtSpace.space3), verticalArrangement = Arrangement.spacedBy(BtSpace.space1)) {
        lines.forEach { BtText(it, style = Bt.type.code, color = if (muted) Bt.colors.inkMuted else Bt.colors.ink, maxLines = 1, softWrap = false) }
    }
}

/** The example panels; [notClosable] panels have no Close. */
private fun idePanels(notClosable: Set<String> = setOf("editor")): List<DockPanel> = listOf(
    DockPanel("explorer", "Explorer", closable = "explorer" !in notClosable) {
        TreeView(tree, label = "Project files", modifier = Modifier.padding(BtSpace.space2), mono = true, defaultExpandedIds = setOf("src"), defaultSelectedId = "dma")
    },
    DockPanel("editor", "dma_core.sv", closable = "editor" !in notClosable, floatable = false) { Lines(code) },
    DockPanel("notes", "Notes", closable = "notes" !in notClosable) { Lines(listOf("Check the AXI burst length.", "Timing at 250 MHz?")) },
    DockPanel("log", "Log", closable = "log" !in notClosable) { Lines(log, muted = true) },
    DockPanel("terminal", "Terminal", closable = "terminal" !in notClosable) { Lines(listOf("$ make bitstream", "ok")) },
    DockPanel("properties", "Properties", closable = "properties" !in notClosable) {
        Lines(listOf("Part     xc7a200t", "Clock    250 MHz", "Width    64"))
    },
)

/** A layout of a fixed size inside a `line` frame (a DockLayout fills what it is given). */
@Composable
private fun Framed(state: DockState, width: Int, height: Int, panels: List<DockPanel> = idePanels(), modifier: Modifier = Modifier) {
    DockLayout(state, panels, modifier.size(width.dp, height.dp).border(BtStroke.strokeHairline, Bt.colors.line).padding(BtStroke.strokeHairline))
}

/** The example IDE layout, and the controls that put panels back. */
@Composable
fun DockReference() {
    BtStackLayout {
        StatesSection("Docked panels: tabbed groups in splits; drag a tab to move it, its divider to resize, right-click or Shift+F10 for the panel menu") {
            val state = rememberDockState(ideModel())
            Framed(state, 960, 420)
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
                for (p in idePanels()) {
                    Button(
                        "Show ${p.title}", onClick = { state.show(p.id) }, size = ButtonSize.Sm, variant = ButtonVariant.Secondary,
                        enabled = !state.isVisible(p.id),
                    )
                }
                Button("Reset", onClick = { state.layout = ideModel() }, size = ButtonSize.Sm, variant = ButtonVariant.Secondary)
            }
            BtText(
                "Floating windows are real windows: the Float buttons and tabs dragged out of the layout open them when the gallery runs " +
                    "as an application (not in the headless captures, and not in a single-window kiosk).",
                style = Bt.type.bodySm, color = Bt.colors.inkMuted,
            )
        }
    }
}

/** A drag in progress, tabs that overflow their strip, a lone panel, an empty layout, a right-to-left layout, a very long title and a tab with a tooltip of its own. */
@Composable
fun DockStates() {
    BtStackLayout {
        StatesSection("Dragging the Explorer tab over the editor group: the chip follows the pointer, the preview shows where it lands (as a tab)") {
            Framed(rememberDockState(ideModel()), 640, 300, modifier = Modifier.testTag(DRAG_TAG))
        }
        StatesSection("Tabs that do not fit scroll sideways; the active tab is kept in view") {
            val many = listOf("explorer", "editor", "notes", "log", "terminal", "properties")
            Framed(rememberDockState(dockLayout { stack(*many.toTypedArray(), active = "properties") }), 360, 160)
        }
        StatesSection("A single panel is still a tab; a panel that is not closable has no Close, one that is not floatable no Float") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6)) {
                Framed(rememberDockState(dockLayout { stack("log") }), 300, 140)
                Framed(rememberDockState(dockLayout { stack("editor") }), 300, 140)
            }
        }
        StatesSection("Nothing docked: the empty content") {
            Framed(rememberDockState(DockLayoutModel()), 300, 120)
        }
        StatesSection("Right to left: the first group on the right, tabs from the right") {
            RightToLeft {
                Framed(rememberDockState(dockLayout { split(Horizontal) { stack("explorer"); stack("log", "terminal", weight = 2f) } }), 480, 160)
            }
        }
        StatesSection("A very long title: a tab is at most 240 px wide; the whole title is in its tooltip (rest on the tab, or reach it by keyboard)") {
            val name = "dma_core_axi_bridge_board_rev_c_timing_closure_2026_12_23_signed_release_candidate.bit"
            val file = DockPanel("file", name) { Lines(listOf("Bitstream, 9 730 652 bytes")) }
            Framed(rememberDockState(dockLayout { stack("file", "notes", "log") }), 480, 120, idePanels() + file)
        }
        StatesSection("A changed file: its tooltip is its path (rest on the tab), and assistive technology is told \"axi_bridge.sv, changed\" for the sign") {
            val file = DockPanel("file", "● axi_bridge.sv", tooltip = "/home/build/projects/dma_core/src/axi_bridge.sv", accessibleName = "axi_bridge.sv, changed") {
                Lines(listOf("module axi_bridge #(parameter W = 64) ("))
            }
            Framed(rememberDockState(dockLayout { stack("file", "notes", "log") }), 480, 120, idePanels() + file)
        }
    }
}
