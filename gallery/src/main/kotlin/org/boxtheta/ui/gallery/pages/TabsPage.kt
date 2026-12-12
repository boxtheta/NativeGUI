package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.TabItem
import org.boxtheta.ui.components.Tabs
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val TabsPage = GalleryPage(
    name = "Tabs",
    reference = { TabsReference() },
    states = { TabsStates() },
)

/** The four tabs of the preview; [regs] and [timing] can carry forced interaction sources or be disabled. */
@Composable
private fun coreViews(
    overviewState: ForcedState? = null,
    regsEnabled: Boolean = true,
): List<TabItem> = listOf(
    TabItem("overview", "Overview", interactionSource = overviewState?.let { rememberForcedInteraction(it) }) { BtText("Summary.") },
    TabItem("ports", "Ports", count = 14) {
        BtText("14 ports across 2 clock domains: clk_s, clk_m.", style = Bt.type.bodySm)
    },
    TabItem("regs", "Registers", count = 9, enabled = regsEnabled) { BtText("Register map.") },
    TabItem("timing", "Timing") { BtText("Timing.") },
)

/** design-system/components/Tabs/preview.html, instance for instance. */
@Composable
fun TabsReference() {
    BtStackLayout {
        Tabs(coreViews(), defaultValue = "ports", label = "Core views")
    }
}

private val labelWidth = 120.dp

/** Hover and keyboard focus on a tab, the panel focused, a disabled tab, tabs without content, overflow, and a controlled value. */
@Composable
fun TabsStates() {
    BtStackLayout {
        StatesSection("\"Overview\" at rest, hovered, keyboard focus (forced; the ring is clipped by the scrolling tab list, as in the browser)") {
            listOf("rest" to ForcedState.Rest, "hover" to ForcedState.Hover, "focus" to ForcedState.Focus).forEach { (name, state) ->
                Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.Top) {
                    BtText(name, Modifier.width(labelWidth), style = Bt.type.code, color = Bt.colors.inkMuted)
                    Tabs(coreViews(overviewState = state).map { TabItem(it.id, it.label, it.count, it.enabled, it.interactionSource) }, defaultValue = "ports", label = "Core views")
                }
            }
        }
        StatesSection("The chosen tab focused by the keyboard; its panel follows in Tab order") {
            val focus = remember { FocusRequester() }
            Tabs(coreViews(), Modifier.focusRequester(focus), defaultValue = "regs", label = "Core views")
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        }
        StatesSection("A disabled tab (40 %, skipped by the arrows)") {
            Tabs(coreViews(regsEnabled = false), defaultValue = "timing", label = "Core views")
        }
        StatesSection("Overflow: the tab list scrolls sideways in a narrow column (320 px)") {
            Tabs(coreViews().map { TabItem(it.id, it.label, it.count) }, Modifier.width(320.dp), defaultValue = "overview", label = "Core views")
        }
        StatesSection("Controlled: the owner holds the value") {
            var value by remember { mutableStateOf("timing") }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.Top) {
                Tabs(coreViews().map { TabItem(it.id, it.label, it.count) }, Modifier.width(480.dp), value = value, onChange = { value = it }, label = "Core views")
                BtText("value = \"$value\"", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
        }
    }
}
