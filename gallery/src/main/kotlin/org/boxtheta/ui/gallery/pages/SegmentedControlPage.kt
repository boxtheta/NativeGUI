package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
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
import org.boxtheta.ui.components.SegmentedControl
import org.boxtheta.ui.components.SegmentedControlSize
import org.boxtheta.ui.components.SelectOption
import org.boxtheta.ui.gallery.BtRowLayout
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val SegmentedControlPage = GalleryPage(
    name = "SegmentedControl",
    reference = { SegmentedControlReference() },
    states = { SegmentedControlStates() },
)

private val themeOptions = listOf(SelectOption("light", "Light"), SelectOption("dark", "Dark"), SelectOption("auto", "Auto", enabled = false))

/** design-system/components/SegmentedControl/preview.html, instance for instance (a `.bt-row` inside the `.bt-stack` root). */
@Composable
fun SegmentedControlReference() {
    BtStackLayout {
        BtRowLayout {
            SegmentedControl("Radix", listOf("Dec", "Hex", "Bin"), defaultValue = "Hex")
            SegmentedControl("Theme", themeOptions, size = SegmentedControlSize.Sm)
        }
    }
}

/** Sizes, two and four options, a disabled option, the whole control disabled, keyboard focus, and a controlled control. */
@Composable
fun SegmentedControlStates() {
    BtStackLayout {
        StatesSection("Sizes md 36 · sm 28 px; two and four options") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.CenterVertically) {
                SegmentedControl("View", listOf("List", "Tree"), defaultValue = "Tree")
                SegmentedControl("Radix", listOf("Dec", "Hex", "Oct", "Bin"), defaultValue = "Bin")
                SegmentedControl("View", listOf("List", "Tree"), size = SegmentedControlSize.Sm)
                SegmentedControl("Radix", listOf("Dec", "Hex", "Oct", "Bin"), defaultValue = "Oct", size = SegmentedControlSize.Sm)
            }
        }
        StatesSection("Disabled option (skipped by the arrows) · whole control disabled · disabled option chosen") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.CenterVertically) {
                SegmentedControl("Theme", themeOptions, defaultValue = "dark")
                SegmentedControl("Radix", listOf("Dec", "Hex", "Bin"), defaultValue = "Hex", enabled = false)
                SegmentedControl("Theme", themeOptions, defaultValue = "auto")
            }
        }
        StatesSection("Keyboard focus on the chosen segment (its ring drawn over the neighbours)") {
            val focus = remember { FocusRequester() }
            SegmentedControl("Radix", listOf("Dec", "Hex", "Bin"), Modifier.focusRequester(focus), defaultValue = "Hex")
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        }
        StatesSection("Controlled: the owner holds the value") {
            var value by remember { mutableStateOf("hex") }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.CenterVertically) {
                SegmentedControl(
                    "Radix",
                    listOf(SelectOption("dec", "Dec"), SelectOption("hex", "Hex"), SelectOption("bin", "Bin")),
                    value = value,
                    onChange = { value = it },
                )
                BtText("value = \"$value\"", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
        }
    }
}
