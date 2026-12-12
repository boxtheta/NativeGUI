package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import org.boxtheta.ui.components.Status
import org.boxtheta.ui.components.StatusPill
import org.boxtheta.ui.gallery.BtRowLayout
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.BtSpace

val StatusPillPage = GalleryPage(
    name = "StatusPill",
    reference = { StatusPillReference() },
    states = { StatusPillStates() },
)

/** design-system/components/StatusPill/preview.html, instance for instance. */
@Composable
fun StatusPillReference() {
    BtRowLayout {
        StatusPill(Status.Nominal, text = "Online")
        StatusPill(Status.Caution, text = "Degraded")
        StatusPill(Status.Fault)
        StatusPill(Status.Standby)
        StatusPill(Status.Info, text = "Syncing")
    }
}

/** Every state with its default word, and custom words. */
@Composable
fun StatusPillStates() {
    BtStackLayout {
        StatesSection("Every state, default word") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
                Status.entries.forEach { StatusPill(it) }
            }
        }
        StatesSection("Custom words (one or two)") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
                StatusPill(Status.Nominal, text = "Released")
                StatusPill(Status.Caution, text = "Pending review")
                StatusPill(Status.Fault, text = "No signal")
                StatusPill(Status.Standby, text = "Offline")
                StatusPill(Status.Info, text = "Draft")
            }
        }
    }
}
