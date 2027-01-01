package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.charts.ChartBins
import org.boxtheta.ui.charts.ChartCell
import org.boxtheta.ui.charts.ChartStatus
import org.boxtheta.ui.charts.HeatMap
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.BtSceneInput
import org.boxtheta.ui.theme.BtSpace

private const val POINTED_TAG = "heat-map-pointed"

/** On a cell with room for the box beside it. */
private val Pointed = Offset(100f, 190f)

/** HeatMap: a table with two axes, each cell in a shade of its value (spec: charts/README.md). */
val HeatMapPage = GalleryPage(
    name = "HeatMap",
    reference = { BtStackLayout { HeatMapReference() } },
    states = { HeatMapStates() },
    statesInputs = listOf(BtSceneInput.Drag(POINTED_TAG, Pointed, Pointed)),
)

/** An engine's ignition map, with a cell chosen. */
@Composable
internal fun HeatMapReference() {
    var cell by remember { mutableStateOf<ChartCell?>(ChartCell(6, 3)) }
    HeatMap(
        "Ignition advance", speeds, loads, ChartExample.map, Modifier.fillMaxWidth().height(340.dp), unit = "°",
        selected = cell, onSelect = { cell = it },
    )
}

private val speeds = ChartBins.named(ChartExample.speeds, "Engine speed", "rpm")
private val loads = ChartBins.named(ChartExample.loads, "Load", "%")

@Composable
private fun HeatMapStates() {
    BtStackLayout {
        StatesSection("Too small for the values, with the box at the pointer; pairs of bytes in a file") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6)) {
                var cell by remember { mutableStateOf<ChartCell?>(null) }
                HeatMap("Ignition advance", speeds, loads, ChartExample.map, Modifier.width(320.dp).height(340.dp).testTag(POINTED_TAG), unit = "°", selected = cell, onSelect = { cell = it })
                HeatMap("Byte pairs", ChartBins.bytes("Second"), ChartBins.bytes("First"), remember { bytePairs() }, Modifier.weight(1f).height(340.dp))
            }
        }
        StatesSection("Shades over a range of its own, with cells that have no value yet") {
            HeatMap(
                "Correction", ChartBins.whole(1, "Cylinder"), ChartBins.named(listOf("Bank 1", "Bank 2")),
                remember { DoubleArray(12) { i -> if (i > 9) Double.NaN else (i * 7 % 11) - 5.0 } },
                Modifier.fillMaxWidth().height(180.dp), unit = "%", range = -10.0..10.0, status = ChartStatus.Working(10 / 12.0),
            )
        }
        StatesSection("Nothing to show, and off") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6)) {
                HeatMap("Correction", speeds, loads, remember { DoubleArray(ChartExample.map.size) { Double.NaN } }, Modifier.weight(1f).height(220.dp), unit = "%")
                HeatMap("Ignition advance", speeds, loads, ChartExample.map, Modifier.weight(1f).height(220.dp), unit = "°", enabled = false)
            }
        }
    }
}

/** Text beside code: letters follow letters, and zeros follow zeros. */
private fun bytePairs(): DoubleArray = DoubleArray(65536) { i ->
    val a = i / 256
    val b = i % 256
    when {
        a in 0x61..0x7A && b in 0x61..0x7A -> 7 + (a * b % 7) / 3.0
        a in 0x20..0x7E && b in 0x20..0x7E -> 4 + (a * b % 7) / 3.0
        a == 0 || b == 0 -> 6 - (a + b) / 80.0
        else -> (a * 31 + b * 17) % 13 / 6.0
    }
}
