package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Alert
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.components.Kbd
import org.boxtheta.ui.components.Tone
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val AlertPage = GalleryPage(
    name = "Alert",
    reference = { AlertReference() },
    states = { AlertStates() },
)

/** design-system/components/Alert/preview.html, instance for instance. */
@Composable
fun AlertReference() {
    BtStackLayout {
        Alert("Revision C is in review", "Two approvals remain before release.", tone = Tone.Info)
        Alert(
            "Timing margin below 0.2 ns",
            "WNS is +0.112 ns on clk_core. Re-run implementation with the updated constraints before release.",
            tone = Tone.Caution,
        )
        Alert("Regression failed: dma_err_inject", "41 of 200 seeds fail at the error-response check. Start with seed 17.", tone = Tone.Fault)
    }
}

/** Every tone, title only, a wrapping body in a narrow column, and composed body content. */
@Composable
fun AlertStates() {
    BtStackLayout {
        StatesSection("Every tone (info is the default), title and body") {
            Tone.entries.forEach { t -> Alert("Tone ${t.name.lowercase()}: glyph ${t.status.glyph}", "Body text in ink, body-sm.", tone = t) }
        }
        StatesSection("Title only") {
            Alert("Bitstream written to build/dma_core.bit", tone = Tone.Nominal)
        }
        StatesSection("Narrow: title and body wrap, the glyph stays at the top") {
            Column(Modifier.width(360.dp)) {
                Alert(
                    "Regression failed on 41 of 200 seeds at the error-response check",
                    "Start with seed 17; the failing transaction is the third burst after reset.",
                    tone = Tone.Fault,
                )
            }
        }
        StatesSection("Composed body: text with a key and an action") {
            Alert("Constraints changed since the last run", tone = Tone.Caution) {
                Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space1), verticalAlignment = Alignment.CenterVertically) {
                        BtText("Press")
                        Kbd("F5")
                        BtText("or re-run implementation.")
                    }
                    Button("Re-run implementation", {}, size = ButtonSize.Sm)
                }
            }
        }
    }
}
