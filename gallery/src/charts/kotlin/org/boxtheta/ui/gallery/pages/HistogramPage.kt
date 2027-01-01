package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.charts.ChartAxis
import org.boxtheta.ui.charts.ChartBins
import org.boxtheta.ui.charts.ChartStatus
import org.boxtheta.ui.charts.Histogram
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.BtSceneInput
import org.boxtheta.ui.theme.BtSpace

private const val POINTED_TAG = "histogram-pointed"

/** Histogram: how often each value occurs (spec: charts/README.md). */
val HistogramPage = GalleryPage(
    name = "Histogram",
    reference = { BtStackLayout { HistogramReference() } },
    states = { HistogramStates() },
    statesInputs = listOf(BtSceneInput.Click(POINTED_TAG)),
)

/** Every byte of a file: logarithmic, because one value occurs a hundred times as often as the others. */
@Composable
internal fun HistogramReference() {
    var selected by remember { mutableStateOf<IntRange?>(null) }
    Histogram(
        "Byte values", ChartExample.byteCounts, ChartBins.bytes(), Modifier.fillMaxWidth().height(260.dp),
        ChartAxis.logarithmic(), selected = selected, onSelect = { selected = it },
    )
}

@Composable
private fun HistogramStates() {
    BtStackLayout {
        StatesSection("A chosen bar with the box at the pointer; a distribution with several chosen") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6)) {
                var byte by remember { mutableStateOf<IntRange?>(null) }
                Histogram(
                    "Byte values", ChartExample.byteCounts, ChartBins.bytes(), Modifier.weight(1f).height(220.dp).testTag(POINTED_TAG),
                    ChartAxis.logarithmic(), selected = byte, onSelect = { byte = it },
                )
                var parts by remember { mutableStateOf<IntRange?>(47..49) }
                Histogram(
                    "Blocks by entropy", ChartExample.entropyCounts, ChartBins.even(0.0..1.0, "Entropy"), Modifier.weight(1f).height(220.dp),
                    selected = parts, onSelect = { parts = it },
                )
            }
        }
        StatesSection("Named bars; the same bytes on a linear axis, where the zeros leave nothing of the others") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6)) {
                Histogram("Faults", longArrayOf(14, 9, 31, 2, 0, 6), ChartBins.named(listOf("Timeout", "CRC", "Voltage", "Reset", "Range", "Other")), Modifier.weight(1f).height(200.dp))
                Histogram("Byte values", ChartExample.byteCounts, ChartBins.bytes(), Modifier.weight(1f).height(200.dp))
            }
        }
        StatesSection("Still counting, nothing counted, and off") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6)) {
                Histogram("Byte values", remember { LongArray(256) { ChartExample.byteCounts[it] / 3 } }, ChartBins.bytes(), Modifier.weight(1f).height(180.dp), ChartAxis.logarithmic(), status = ChartStatus.Working(0.34))
                Histogram("Byte values", remember { LongArray(256) }, ChartBins.bytes(), Modifier.weight(1f).height(180.dp), emptyText = "The file is empty")
                Histogram("Byte values", ChartExample.byteCounts, ChartBins.bytes(), Modifier.weight(1f).height(180.dp), ChartAxis.logarithmic(), enabled = false)
            }
        }
    }
}
