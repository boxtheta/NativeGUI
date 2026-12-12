package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.Sidebar
import org.boxtheta.ui.components.SidebarItem
import org.boxtheta.ui.components.SidebarSection
import org.boxtheta.ui.components.Status
import org.boxtheta.ui.components.StatusPill
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtTextStyle

val SidebarPage = GalleryPage(
    name = "Sidebar",
    reference = { SidebarReference() },
    states = { SidebarStates() },
)

/** preview.html header: `display: grid; gap: 2px`, the name at 15 px weight 600 in `ink`, the line under it 12 px `ink-faint`. */
@Composable
private fun ProjectHeader(name: String, detail: String) {
    val base = LocalBtTextStyle.current!!
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        BtText(name, style = base.merge(TextStyle(fontSize = 15.sp, fontWeight = FontWeight(600))), color = Bt.colors.ink)
        BtText(detail, style = base.merge(TextStyle(fontSize = 12.sp)), color = Bt.colors.inkFaint)
    }
}

private fun coreSections(current: String = "Ports", onPick: ((String) -> Unit)? = null): List<SidebarSection> {
    fun item(label: String, count: Int? = null) =
        SidebarItem("#", label, count = count, current = label == current, onClick = onPick?.let { pick -> { pick(label) } })
    return listOf(
        SidebarSection(listOf(item("Overview"), item("Ports", 14), item("Registers", 9), item("Timing")), id = "core", title = "Core"),
        SidebarSection(listOf(item("Regressions", 3), item("Coverage")), id = "verification", title = "Verification", collapsible = true),
        SidebarSection(listOf(item("Revision C"), item("Revision B")), id = "releases", title = "Releases", collapsible = true, defaultOpen = false),
    )
}

/** design-system/components/Sidebar/preview.html: `<div style="display: flex; min-height: 440px; background: var(--surface-sunken)">`. */
@Composable
fun SidebarReference() {
    Row(Modifier.fillMaxWidth().heightIn(min = 440.dp).background(Bt.colors.surfaceSunken)) {
        Sidebar(
            coreSections(),
            label = "dma_core",
            header = { ProjectHeader("dma_core", "Stream DMA engine · rev C") },
            footer = { StatusPill(Status.Caution, text = "In review") },
        )
    }
}

/** A window [widthDp] wide, as a narrow window reports it to the sidebar (its `bp-md` rule reads the window width). */
private class NarrowWindow(private val widthPx: Int) : WindowInfo {
    override val isWindowFocused: Boolean get() = true
    override val containerSize: IntSize get() = IntSize(widthPx, widthPx)
}

/** Hover, focus and current marks (forced), a section without a title, header-less and footer-less use, sticky scrolling, the narrow layout, and an interactive sidebar. */
@Composable
fun SidebarStates() {
    BtStackLayout {
        StatesSection("Link: rest · hover · focus · current · current with focus; title: hover · focus (all forced)") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.Top) {
                Sidebar(
                    listOf(
                        SidebarSection(
                            listOf(
                                SidebarItem("#", "Rest"),
                                SidebarItem("#", "Hover", count = 2, interactionSource = rememberForcedInteraction(ForcedState.Hover)),
                                SidebarItem("#", "Focus", interactionSource = rememberForcedInteraction(ForcedState.Focus)),
                                SidebarItem("#", "Current", count = 14, current = true),
                                SidebarItem("#", "Current, focus", current = true, interactionSource = rememberForcedInteraction(ForcedState.Focus)),
                            ),
                            title = "Links",
                        ),
                        SidebarSection(listOf(SidebarItem("#", "Inside")), id = "h", title = "Title hover", collapsible = true, titleInteractionSource = rememberForcedInteraction(ForcedState.Hover)),
                        SidebarSection(listOf(SidebarItem("#", "Inside")), id = "f", title = "Title focus", collapsible = true, defaultOpen = false, titleInteractionSource = rememberForcedInteraction(ForcedState.Focus)),
                    ),
                    Modifier.border(BtStroke.strokeHairline, Bt.colors.line),
                )
                Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
                    BtText("No title, no header or footer; a closed group holding the current item starts open.", Modifier.width(320.dp), style = Bt.type.bodySm, color = Bt.colors.inkMuted)
                    Sidebar(
                        listOf(
                            SidebarSection(listOf(SidebarItem("#", "Summary"), SidebarItem("#", "Interfaces", count = 128))),
                            SidebarSection(
                                listOf(SidebarItem("#", "Revision C"), SidebarItem("#", "Revision B", current = true)),
                                title = "Releases", collapsible = true, defaultOpen = false,
                            ),
                        ),
                        Modifier.border(BtStroke.strokeHairline, Bt.colors.line),
                    )
                }
            }
        }
        StatesSection("Sticky in a 260 px frame: fills the height and scrolls; the body takes the extra height so the footer sits at the bottom") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.Top) {
                Row(Modifier.height(260.dp).border(BtStroke.strokeHairline, Bt.colors.line).padding(BtStroke.strokeHairline)) {
                    Sidebar(
                        coreSections(),
                        sticky = true,
                        header = { ProjectHeader("dma_core", "rev C") },
                        footer = { StatusPill(Status.Nominal, text = "Released") },
                    )
                }
                Row(Modifier.height(260.dp).border(BtStroke.strokeHairline, Bt.colors.line).padding(BtStroke.strokeHairline)) {
                    Sidebar(
                        listOf(SidebarSection(listOf(SidebarItem("#", "Overview", current = true), SidebarItem("#", "Ports")), title = "Core")),
                        sticky = true,
                        footer = { BtText("rev C · 2026-12-09", color = Bt.colors.inkFaint) },
                    )
                }
            }
        }
        StatesSection("Narrow window (under bp-md): a full-width block with the hairline below") {
            val px = with(LocalDensity.current) { 600.dp.roundToPx() }
            CompositionLocalProvider(LocalWindowInfo provides NarrowWindow(px)) {
                Column(Modifier.width(600.dp).border(BtStroke.strokeHairline, Bt.colors.line)) {
                    Sidebar(
                        listOf(SidebarSection(listOf(SidebarItem("#", "Overview"), SidebarItem("#", "Ports", count = 14, current = true)), title = "Core")),
                        header = { ProjectHeader("dma_core", "Stream DMA engine · rev C") },
                    )
                    BtText("Content below the sidebar.", Modifier.padding(BtSpace.space4), style = Bt.type.bodySm, color = Bt.colors.inkMuted)
                }
            }
        }
        StatesSection("Interactive: the app moves the current item; Releases opens once it holds it, and stays as the reader leaves it") {
            var current by remember { mutableStateOf("Ports") }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.Top) {
                Sidebar(
                    coreSections(current) { current = it },
                    Modifier.border(BtStroke.strokeHairline, Bt.colors.line),
                    footer = {
                        Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
                            BtText("Jump:", color = Bt.colors.inkFaint)
                            org.boxtheta.ui.components.Link("Revision B", href = null, onClick = { current = "Revision B" })
                        }
                    },
                )
                BtText("current = $current", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
        }
    }
}
