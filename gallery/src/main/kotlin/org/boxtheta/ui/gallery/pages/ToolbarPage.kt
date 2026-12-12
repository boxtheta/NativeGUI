package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.components.ButtonVariant
import org.boxtheta.ui.components.IconButton
import org.boxtheta.ui.components.SearchField
import org.boxtheta.ui.components.SegmentedControl
import org.boxtheta.ui.components.SegmentedControlSize
import org.boxtheta.ui.components.Switch
import org.boxtheta.ui.components.TextField
import org.boxtheta.ui.components.Toolbar
import org.boxtheta.ui.components.ToolbarScope
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val ToolbarPage = GalleryPage(
    name = "Toolbar",
    reference = { ToolbarReference() },
    states = { ToolbarStates() },
)

/** The preview's controls; [newNodeState] forces an interaction on "New node". */
@Composable
private fun ToolbarScope.registryActions(newNodeState: ForcedState? = null) {
    SearchField("Find", hideLabel = true, placeholder = "Find a key")
    Separator()
    Button("New node", {}, interactionSource = newNodeState?.let { rememberForcedInteraction(it) })
    Button("New value", {})
    Button("Rename", {}, variant = ButtonVariant.Ghost)
    Spacer()
    SegmentedControl("Radix", listOf("Dec", "Hex"))
    IconButton("Close store", {}, variant = ButtonVariant.Secondary) { BtText(BtGlyphs.TIMES) }
}

/** design-system/components/Toolbar/preview.html, instance for instance (root `padding: space-4 0`). */
@Composable
fun ToolbarReference() {
    Column(Modifier.fillMaxWidth().padding(vertical = BtSpace.space4)) {
        Toolbar("Registry actions") { registryActions() }
    }
}

/** Keyboard focus on a control, dense with `sm` controls, a disabled control, a primary last, and wrapping. */
@Composable
fun ToolbarStates() {
    BtStackLayout {
        StatesSection("Keyboard focus on \"New node\" (forced): ←/→/Home/End move between the controls") {
            Toolbar("Registry actions") { registryActions(ForcedState.Focus) }
        }
        StatesSection("Dense: space-1 gaps, space-1 × space-2 padding, sm controls throughout") {
            Toolbar("View options", dense = true) {
                Button("Expand all", {}, size = ButtonSize.Sm)
                Button("Collapse all", {}, size = ButtonSize.Sm)
                Separator()
                SegmentedControl("Sort", listOf("Name", "Size", "Date"), size = SegmentedControlSize.Sm)
                Spacer()
                IconButton("Refresh", {}, size = ButtonSize.Sm) { BtText(BtGlyphs.ARROW_DOWN) }
            }
        }
        StatesSection("A disabled control (skipped by the arrows) and one primary button, last") {
            Toolbar("Revision actions") {
                Button("Compare", {})
                Button("Revert", {}, enabled = false)
                Separator()
                Button("Export", {}, variant = ButtonVariant.Ghost)
                Spacer()
                Button("Release revision C", {}, variant = ButtonVariant.Primary)
            }
        }
        StatesSection("Wrapping in a narrow column (420 px); a field wider than the form cap") {
            Toolbar("Registry actions", Modifier.width(420.dp)) { registryActions() }
            Toolbar("Filter") {
                SearchField("Filter", Modifier.width(480.dp), hideLabel = true, placeholder = "Filter 1 820 registers")
                Spacer()
                Button("Clear", {}, variant = ButtonVariant.Ghost)
            }
        }
        StatesSection("verticalAlignment (library extension): centred by default · Alignment.Bottom puts a labelled field's box and the buttons on one level") {
            Toolbar("New value, centred") {
                TextField("Value name", Modifier.width(240.dp), placeholder = "Timeout")
                Button("Add", {}, variant = ButtonVariant.Primary)
                Button("Cancel", {}, variant = ButtonVariant.Ghost)
            }
            Toolbar("New value, bottom-aligned", verticalAlignment = Alignment.Bottom) {
                TextField("Value name", Modifier.width(240.dp), placeholder = "Timeout")
                Button("Add", {}, variant = ButtonVariant.Primary)
                Button("Cancel", {}, variant = ButtonVariant.Ghost)
            }
        }
        StatesSection("Bottom-aligned with short controls (library extension): a Switch and an sm button are centred on the buttons' middle line; Modifier.align(Alignment.Bottom) keeps one low") {
            Toolbar("New value, short controls", verticalAlignment = Alignment.Bottom) {
                TextField("Value name", Modifier.width(240.dp), placeholder = "Timeout")
                Button("Add", {}, variant = ButtonVariant.Primary)
                Switch("Hex", defaultChecked = true)
                Button("Options", {}, size = ButtonSize.Sm, variant = ButtonVariant.Ghost)
                Spacer()
                Switch("Low", Modifier.align(Alignment.Bottom))
            }
        }
        StatesSection("Modifier.weight (library extension): the filter field takes the width the buttons leave, at 1000 and at 640 px") {
            Toolbar("Values") {
                Button("New value", {})
                Separator()
                SearchField("Filter", Modifier.weight(1f), hideLabel = true, placeholder = "Filter values")
                Button("Delete", {}, variant = ButtonVariant.Ghost)
            }
            Toolbar("Values, narrow", Modifier.width(640.dp)) {
                Button("New value", {})
                Separator()
                SearchField("Filter", Modifier.weight(1f), hideLabel = true, placeholder = "Filter values")
                Button("Delete", {}, variant = ButtonVariant.Ghost)
            }
        }
    }
}
