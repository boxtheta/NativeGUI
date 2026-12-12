package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ProgressBar
import org.boxtheta.ui.components.ProgressTone
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.BtTheme

val ProgressBarPage = GalleryPage(
    name = "ProgressBar",
    reference = { ProgressBarReference() },
    states = { ProgressBarStates() },
)

/**
 * design-system/components/ProgressBar/preview.html, instance for instance: a 16 px-gap grid at most 420 px wide.
 * The reference is captured with `prefers-reduced-motion: reduce` (reference/captures.json `emulated`), which
 * changes this component's first frame (the indeterminate bar fills the track at 40 %), so it is shown that way.
 */
@Composable
fun ProgressBarReference() {
    BtTheme(dark = Bt.isDark, reducedMotion = true) {
        BtStackLayout {
            Column(Modifier.widthIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
                ProgressBar(142f, label = "Simulation", max = 212f, valueText = "142 / 212 tests")
                ProgressBar(71.5f, label = "LUT budget", tone = ProgressTone.Caution)
                ProgressBar(label = "Implementing")
            }
        }
    }
}

@Composable
private fun Sample(title: String, content: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.CenterVertically) {
        BtText(title, Modifier.width(260.dp), style = Bt.type.code, color = Bt.colors.inkMuted)
        Column(Modifier.width(420.dp)) { content() }
    }
}

/** Values and limits, tones, value text, the head's absence, indeterminate forms, and the value transition (window only). */
@Composable
fun ProgressBarStates() {
    BtStackLayout {
        StatesSection("Value: 0, 33.3, 100, above max (clamped), custom max") {
            Sample("value = 0") { ProgressBar(0f, label = "Queued") }
            Sample("value = 33.33") { ProgressBar(33.33f, label = "Synthesis") }
            Sample("value = 100") { ProgressBar(100f, label = "Bitstream") }
            Sample("value = 250, max = 200") { ProgressBar(250f, max = 200f, label = "Overrun") }
            Sample("value = 3, max = 8") { ProgressBar(3f, max = 8f, label = "Seeds", valueText = "3 / 8 seeds") }
        }
        StatesSection("Tone: none (signal), nominal, caution, fault") {
            Sample("tone = none") { ProgressBar(64f, label = "Coverage") }
            ProgressTone.entries.forEach { t ->
                Sample("tone = ${t.name.lowercase()}") { ProgressBar(64f, label = "Coverage", tone = t) }
            }
        }
        StatesSection("Without label: the head keeps the value; indeterminate without label has no head") {
            Sample("value, no label") { ProgressBar(42f) }
            Sample("indeterminate, no label") { ProgressBar() }
        }
        StatesSection("Indeterminate: a 30 % block slides across in 1.2 s (headless renders hold t = 0, off the track)") {
            Sample("indeterminate") { ProgressBar(label = "Implementing") }
            Sample("indeterminate, fault") { ProgressBar(label = "Retrying", tone = ProgressTone.Fault) }
        }
        StatesSection("Reduced motion: indeterminate fills the track at 40 %") {
            BtTheme(dark = Bt.isDark, reducedMotion = true) {
                Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
                    Sample("indeterminate") { ProgressBar(label = "Implementing") }
                    Sample("indeterminate, caution") { ProgressBar(label = "Waiting for licence", tone = ProgressTone.Caution) }
                }
            }
        }
        StatesSection("Value change: the fill moves over 160 ms, linearly (window only)") {
            var v by remember { mutableFloatStateOf(20f) }
            Sample("value = ${v.toInt()}") { ProgressBar(v, label = "Place and route") }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
                Button("−20", { v = (v - 20f).coerceAtLeast(0f) })
                Button("+20", { v = (v + 20f).coerceAtMost(100f) })
            }
        }
    }
}
