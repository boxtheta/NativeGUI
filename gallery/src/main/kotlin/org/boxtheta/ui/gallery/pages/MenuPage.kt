package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.components.ButtonVariant
import org.boxtheta.ui.components.Menu
import org.boxtheta.ui.components.MenuItem
import org.boxtheta.ui.components.primitives.OverlayAlign
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.BtSceneInput
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtFrozenAnimations

/** The test tag of the Menu trigger the headless states render clicks (opening it focuses the first item). */
private const val CLICK_TAG = "menu-click"

val MenuPage = GalleryPage(
    name = "Menu",
    reference = { MenuReference() },
    states = { MenuStates() },
    statesInputs = listOf(BtSceneInput.Click(CLICK_TAG)),
)

private val exportItems = listOf(
    MenuItem.Action("pdf", "Datasheet (PDF)", shortcut = "⌘E"),
    MenuItem.Action("csv", "Utilization (CSV)"),
    MenuItem.Action("vcd", "Waveform (VCD)", enabled = false),
    MenuItem.Separator,
    MenuItem.Action("del", "Delete run", danger = true),
)

/** design-system/components/Menu/preview.html (`open: true`), instance for instance; it can be closed in the window. */
@Composable
fun MenuReference() {
    var open by remember { mutableStateOf(true) }
    BtStackLayout {
        // A grid item of .bt-stack: the inline-block .bt-menu stretches to the row (968 px).
        Menu("Export", exportItems, Modifier.fillMaxWidth(), open = open, onOpenChange = { open = it })
    }
}

/** Open in headless renders (which hold it open whatever input they send); closed and live in the window. */
@Composable
private fun DemoMenu(
    label: String,
    modifier: Modifier = Modifier,
    align: OverlayAlign = OverlayAlign.Start,
    variant: ButtonVariant = ButtonVariant.Secondary,
    size: ButtonSize = ButtonSize.Md,
) {
    val headless = LocalBtFrozenAnimations.current
    var open by remember { mutableStateOf(headless) }
    Menu(label, exportItems, modifier, open = open || headless, onOpenChange = { open = it }, align = align, variant = variant, size = size)
}

/** Trigger variants and sizes, open lists (start, end, primary), the first item focused after a click, and a live menu. */
@Composable
fun MenuStates() {
    BtStackLayout {
        StatesSection("Trigger: variant × size (the chevron is ink-muted and points down)") {
            ButtonVariant.entries.forEach { v ->
                Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
                    ButtonSize.entries.forEach { s -> Menu("Export", exportItems, variant = v, size = s) }
                }
            }
        }
        StatesSection("Open: align start · align end (to a 320 px box) · primary sm · opened by a click (first item focused)") {
            Row(Modifier.height(212.dp), horizontalArrangement = Arrangement.spacedBy(BtSpace.space6)) {
                DemoMenu("Export")
                Box(Modifier.width(320.dp)) { DemoMenu("Actions", Modifier.fillMaxWidth(), align = OverlayAlign.End) }
                DemoMenu("Run", variant = ButtonVariant.Primary, size = ButtonSize.Sm)
                Menu("Export", exportItems, Modifier.testTag(CLICK_TAG))
            }
        }
        StatesSection("Live: the last selected action") {
            var last by remember { mutableStateOf("none") }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.CenterVertically) {
                Menu("Export", exportItems, onSelect = { last = it })
                BtText("selected = $last", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
        }
    }
}
