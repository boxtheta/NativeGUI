package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Kbd
import org.boxtheta.ui.components.Status
import org.boxtheta.ui.components.StatusBar
import org.boxtheta.ui.components.StatusBarAlign
import org.boxtheta.ui.components.StatusBarItem
import org.boxtheta.ui.components.StatusPill
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke

val StatusBarPage = GalleryPage(
    name = "StatusBar",
    reference = { StatusBarReference() },
    states = { StatusBarStates() },
)

private val facts = listOf(
    StatusBarItem("Entries", "9"),
    StatusBarItem("Segments", "12 / 64"),
    StatusBarItem("Epoch", "3"),
    StatusBarItem("Format", "0.1"),
    StatusBarItem("Depth", "4 / 16", align = StatusBarAlign.End),
)

/** design-system/components/StatusBar/preview.html: `<div style="padding-top: space-8">` above the bar. */
@Composable
fun StatusBarReference() {
    Column(Modifier.fillMaxWidth().padding(top = BtSpace.space8)) {
        StatusBar(facts) { StatusPill(Status.Nominal, text = "Read-write") }
    }
}

/** Values without labels, a StatusPill and a Kbd as values, start items only, and wrapping on a narrow width. */
@Composable
fun StatusBarStates() {
    BtStackLayout {
        StatesSection("Start items only") {
            StatusBar(listOf(StatusBarItem("Rows", "1 284"), StatusBarItem("Selected", "3")))
        }
        StatusesRow()
        StatesSection("Wraps on a narrow width (360 px): items never break inside") {
            Column(Modifier.width(360.dp).border(BtStroke.strokeHairline, Bt.colors.line)) {
                StatusBar(facts) { StatusPill(Status.Nominal, text = "Read-write") }
            }
        }
    }
}

@Composable
private fun StatusesRow() {
    StatesSection("A value without a label, a StatusPill and a Kbd as values, extra content only") {
        StatusBar(
            listOf(
                StatusBarItem(null, "UTF-8"),
                StatusBarItem("Link", { StatusPill(Status.Fault, text = "Down") }),
                StatusBarItem("Find", { Kbd(listOf("Ctrl", "F")) }, align = StatusBarAlign.End),
            ),
        )
        StatusBar { StatusPill(Status.Standby, text = "Idle") }
    }
}
