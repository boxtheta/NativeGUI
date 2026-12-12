package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.components.Checkbox
import org.boxtheta.ui.components.DescriptionItem
import org.boxtheta.ui.components.DescriptionList
import org.boxtheta.ui.components.DescriptionListLayout
import org.boxtheta.ui.components.Popover
import org.boxtheta.ui.components.PopoverSide
import org.boxtheta.ui.components.primitives.OverlayAlign
import org.boxtheta.ui.gallery.BtRowLayout
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtFrozenAnimations

val PopoverPage = GalleryPage(
    name = "Popover",
    reference = { PopoverReference() },
    states = { PopoverStates() },
)

/** `<div id="root" style="min-height:240px">` in the preview. */
private val PreviewMinHeight = 240.dp

private val segmentItems = listOf(
    DescriptionItem("Sequence", "41", mono = true),
    DescriptionItem("Live records", "118 of 204", mono = true),
)

/** design-system/components/Popover/preview.html (`defaultOpen: true`), instance for instance. */
@Composable
fun PopoverReference() {
    Box(Modifier.heightIn(min = PreviewMinHeight)) {
        BtRowLayout {
            Popover("Segment detail", trigger = { Button("Segment 12", { toggle() }) }, defaultOpen = true) {
                DescriptionList(segmentItems, layout = DescriptionListLayout.Stacked)
            }
        }
    }
}

/** Open in headless renders (which hold it open); closed and live in the window. */
@Composable
private fun DemoPopover(label: String, side: PopoverSide, align: OverlayAlign) {
    val headless = LocalBtFrozenAnimations.current
    var open by remember { mutableStateOf(headless) }
    Popover(
        "Placement",
        trigger = { Button(label, { toggle() }, size = ButtonSize.Sm) },
        open = open || headless,
        onOpenChange = { open = it },
        side = side,
        align = align,
    ) {
        BtText("Opens on the $label side; it does not flip.")
    }
}

/** Side × align, a long text at the 360 px limit, a filter set with focus moved in, and a live one. */
@Composable
fun PopoverStates() {
    BtStackLayout {
        StatesSection("Bottom side (default): align start · align end (shown open)") {
            Row(Modifier.height(110.dp), horizontalArrangement = Arrangement.spacedBy(BtSpace.space16)) {
                Box(Modifier.width(400.dp)) { DemoPopover("bottom start", PopoverSide.Bottom, OverlayAlign.Start) }
                Box(Modifier.width(400.dp), contentAlignment = Alignment.TopEnd) { DemoPopover("bottom end", PopoverSide.Bottom, OverlayAlign.End) }
            }
        }
        StatesSection("Top side: align start · align end (shown open above the trigger)") {
            Column {
                Box(Modifier.height(72.dp)) // room for the panels above
                Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space16)) {
                    Box(Modifier.width(400.dp)) { DemoPopover("top start", PopoverSide.Top, OverlayAlign.Start) }
                    Box(Modifier.width(400.dp), contentAlignment = Alignment.TopEnd) { DemoPopover("top end", PopoverSide.Top, OverlayAlign.End) }
                }
            }
        }
        StatesSection("Long text: wraps at the 360 px content limit (shown open)") {
            val headless = LocalBtFrozenAnimations.current
            var open by remember { mutableStateOf(headless) }
            Row(Modifier.height(150.dp)) {
                Popover("Legend", trigger = { Button("Legend", { toggle() }) }, open = open || headless, onOpenChange = { open = it }) {
                    BtText(
                        "The panel is as wide as its content, between 200 and 360 px of content width plus its 16 px padding, " +
                            "so a long text like this one wraps instead of stretching the panel across the window.",
                    )
                }
            }
        }
        StatesSection("A filter set (shown open): focus moves to its first control; Esc returns it to the trigger · a live one") {
            val headless = LocalBtFrozenAnimations.current
            var open by remember { mutableStateOf(headless) }
            var errors by remember { mutableStateOf(true) }
            var warnings by remember { mutableStateOf(false) }
            Row(Modifier.height(130.dp), horizontalArrangement = Arrangement.spacedBy(BtSpace.space16)) {
                Box(Modifier.width(400.dp)) {
                    Popover("Log filter", trigger = { Button("Filter", { toggle() }) }, open = open || headless, onOpenChange = { open = it }) {
                        Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
                            Checkbox("Errors", checked = errors, onChange = { errors = it })
                            Checkbox("Warnings", checked = warnings, onChange = { warnings = it })
                        }
                    }
                }
                Popover("Legend", trigger = { Button("Legend (live)", { toggle() }) }) {
                    BtText("Closed until clicked: Esc or a click outside closes it.")
                }
            }
        }
    }
}
