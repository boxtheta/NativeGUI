package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.SplitPane
import org.boxtheta.ui.components.SplitPaneOrientation
import org.boxtheta.ui.components.TreeNode
import org.boxtheta.ui.components.TreeView
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText

val SplitPanePage = GalleryPage(
    name = "SplitPane",
    reference = { SplitPaneReference() },
    states = { SplitPaneStates() },
)

private val registryNodes = listOf(
    TreeNode("hw", "hw", children = listOf(TreeNode("net", "net"), TreeNode("clock", "clock"))),
    TreeNode("app", "app"),
)

/** preview.html `pad`: `padding: space-3 space-4; font-size: 14px; color: ink-muted` in the body's sans at `line-height: normal`. */
@Composable
private fun PaneText(text: String) {
    BtText(
        text,
        Modifier.padding(horizontal = BtSpace.space4, vertical = BtSpace.space3),
        style = Bt.type.body.merge(TextStyle(fontSize = 14.sp)).copy(lineHeight = TextUnit.Unspecified),
        color = Bt.colors.inkMuted,
    )
}

/** design-system/components/SplitPane/preview.html: `<div style="height: 260px; margin: space-4; border: 1px solid line">` around the split. */
@Composable
fun SplitPaneReference() {
    // The root's bottom margin collapses through the body, so the page ends at the border.
    Box(Modifier.fillMaxWidth().padding(start = BtSpace.space4, top = BtSpace.space4, end = BtSpace.space4)) {
        Box(Modifier.fillMaxWidth().border(BtStroke.strokeHairline, Bt.colors.line).padding(BtStroke.strokeHairline).height(260.dp)) {
            SplitPane(
                Modifier.fillMaxSize(),
                defaultSize = 220.dp, min = 140.dp, max = 420.dp,
                first = {
                    TreeView(registryNodes, label = "Registry", modifier = Modifier.fillMaxWidth(), mono = true, defaultExpandedIds = setOf("hw"), defaultSelectedId = "net")
                },
                second = { PaneText("Drag the divider, or focus it and press ← and →.") },
            )
        }
    }
}

@Composable
private fun Frame(height: Dp, content: @Composable () -> Unit) {
    Box(Modifier.width(460.dp).border(BtStroke.strokeHairline, Bt.colors.line).padding(BtStroke.strokeHairline).height(height)) { content() }
}

/** Handle hover and focus (forced), vertical orientation, a controlled size with its limits, and a scrolling pane. */
@Composable
fun SplitPaneStates() {
    BtStackLayout {
        StatesSection("Handle: rest · hover · focus (forced)") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
                listOf("Rest" to ForcedState.Rest, "Hover" to ForcedState.Hover, "Focus" to ForcedState.Focus).forEach { (name, state) ->
                    Box(Modifier.width(300.dp).border(BtStroke.strokeHairline, Bt.colors.line).padding(BtStroke.strokeHairline).height(120.dp)) {
                        SplitPane(
                            Modifier.fillMaxSize(), defaultSize = 140.dp, interactionSource = rememberForcedInteraction(state),
                            first = { PaneText(name) }, second = { PaneText("Second") },
                        )
                    }
                }
            }
        }
        StatesSection("Vertical: top and bottom; the bottom pane scrolls its own content") {
            Frame(240.dp) {
                SplitPane(
                    Modifier.fillMaxSize(), orientation = SplitPaneOrientation.Vertical, defaultSize = 120.dp, min = 60.dp, max = 180.dp,
                    first = { TreeView(registryNodes, label = "Registry", modifier = Modifier.fillMaxWidth(), mono = true, defaultExpandedIds = setOf("hw")) },
                    second = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            repeat(8) { PaneText("Log line ${it + 1}: descriptor ring advanced.") }
                        }
                    },
                )
            }
        }
        StatesSection("Controlled: the owner keeps the size (←/→ and Home/End on the focused handle, double-click resets to 280)") {
            var size by remember { mutableStateOf(200.dp) }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.CenterVertically) {
                Frame(160.dp) {
                    SplitPane(
                        Modifier.fillMaxSize(), size = size, onSizeChange = { size = it }, min = 160.dp, max = 300.dp,
                        first = { PaneText("First pane") }, second = { PaneText("Second pane") },
                    )
                }
                BtText("size = ${size.value.toInt()} px (160 … 300)", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
        }
    }
}
