package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonVariant
import org.boxtheta.ui.components.EmptyState
import org.boxtheta.ui.components.Link
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.BtSpace

val EmptyStatePage = GalleryPage(
    name = "EmptyState",
    reference = { EmptyStateReference() },
    states = { EmptyStateStates() },
)

/** design-system/components/EmptyState/preview.html, instance for instance. */
@Composable
fun EmptyStateReference() {
    BtStackLayout {
        EmptyState(
            "No regression runs yet",
            "Runs appear here once the nightly job has finished, or when you start one.",
            action = { Button("Start a run", {}, variant = ButtonVariant.Primary) },
        )
    }
}

/** Without action, title only, a secondary action, a link as the action, and side by side in narrow panels. */
@Composable
fun EmptyStateStates() {
    BtStackLayout {
        StatesSection("Without an action · title only") {
            EmptyState("No faults logged", "The fault log is empty since the last power cycle.")
            EmptyState("No bookmarks")
        }
        StatesSection("Narrow panels: a secondary action, a link as the action") {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
                EmptyState(
                    "No devices connected",
                    "Connect a board over JTAG or add one by its serial number.",
                    Modifier.weight(1f).fillMaxHeight(),
                    action = { Button("Add device", {}) },
                )
                EmptyState(
                    "No results for “axi5”",
                    "Check the spelling or search all IP cores.",
                    Modifier.weight(1f).fillMaxHeight(),
                    action = { Link("Search all IP cores", href = "#") },
                )
            }
        }
    }
}
