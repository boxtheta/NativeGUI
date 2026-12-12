package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Bracket
import org.boxtheta.ui.components.Readout
import org.boxtheta.ui.components.Status
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val BracketPage = GalleryPage(
    name = "Bracket",
    reference = { BracketReference() },
    states = { BracketStates() },
)

/**
 * The preview's `maxWidth: 36ch` as Chrome resolves it for Public Sans 16px: 352.41 px (reference/captures.json,
 * `bt-bracket-body#1`), i.e. 9.789 px per "0". Skia's advance for "0" in the bundled font at weight 400 is
 * 9.694 px (36ch = 349 px); the cause of the difference is not established, so the browser's value is used.
 */
private val ThirtySixCh = 352.41.dp

/** design-system/components/Bracket/preview.html, instance for instance: a wrapping flex row, `gap: 32px`, items stretched. */
@Composable
fun BracketReference() {
    BtStackLayout {
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(BtSpace.space8)) {
            Bracket(Modifier.fillMaxHeight(), label = "Fmax, post-route") {
                BtText("450 MHz", style = Bt.type.display)
            }
            Bracket(Modifier.fillMaxHeight(), label = "REQ-DMA-004", selected = true) {
                BtText(
                    "The core shall assert irq_o within 4 clock cycles of a descriptor completing.",
                    Modifier.width(ThirtySixCh),
                    style = Bt.type.body,
                )
            }
        }
    }
}

/** Without a label, label only on a selected frame, and a framed readout as on a console. */
@Composable
fun BracketStates() {
    BtStackLayout {
        StatesSection("No label · selected without label") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space8), verticalAlignment = Alignment.Top) {
                Bracket { BtText("1 820 LUT", style = Bt.type.h1) }
                Bracket(selected = true) { BtText("CH 3", style = Bt.type.h1) }
            }
        }
        StatesSection("Selected channel on a console") {
            Bracket(label = "Selected channel", selected = true) {
                Readout("CH 3 · VDD core", "0.951", Modifier.width(240.dp), unit = "V", state = Status.Nominal, live = true, detail = "limit 0.90–1.00 V")
            }
        }
    }
}
