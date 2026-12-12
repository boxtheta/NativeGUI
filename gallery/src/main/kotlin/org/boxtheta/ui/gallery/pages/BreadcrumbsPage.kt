package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.BreadcrumbItem
import org.boxtheta.ui.components.Breadcrumbs
import org.boxtheta.ui.gallery.BtRowLayout
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val BreadcrumbsPage = GalleryPage(
    name = "Breadcrumbs",
    reference = { BreadcrumbsReference() },
    states = { BreadcrumbsStates() },
)

/** design-system/components/Breadcrumbs/preview.html, instance for instance. */
@Composable
fun BreadcrumbsReference() {
    BtRowLayout {
        Breadcrumbs(
            listOf(
                BreadcrumbItem("IP cores", href = "#"),
                BreadcrumbItem("Data movement", href = "#"),
                BreadcrumbItem("Stream DMA engine"),
            ),
        )
    }
}

private val labelWidth = 160.dp

/** A crumb hovered and keyboard-focused, deep and shallow trails, a crumb without href, and wrapping. */
@Composable
fun BreadcrumbsStates() {
    BtStackLayout {
        StatesSection("First crumb at rest, hovered, keyboard focus (forced)") {
            listOf("rest" to ForcedState.Rest, "hover" to ForcedState.Hover, "focus" to ForcedState.Focus).forEach { (name, state) ->
                Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.CenterVertically) {
                    BtText(name, Modifier.width(labelWidth), style = Bt.type.code, color = Bt.colors.inkMuted)
                    Breadcrumbs(
                        listOf(
                            BreadcrumbItem("IP cores", href = "#", interactionSource = rememberForcedInteraction(state)),
                            BreadcrumbItem("Data movement", href = "#"),
                            BreadcrumbItem("Stream DMA engine"),
                        ),
                    )
                }
            }
        }
        StatesSection("Two levels · five levels · a middle crumb without href (not a link)") {
            Breadcrumbs(listOf(BreadcrumbItem("Docs", href = "#"), BreadcrumbItem("Getting started")))
            Breadcrumbs(
                listOf(
                    BreadcrumbItem("Projects", href = "#"),
                    BreadcrumbItem("dma_core", href = "#"),
                    BreadcrumbItem("Regressions", href = "#"),
                    BreadcrumbItem("Nightly", href = "#"),
                    BreadcrumbItem("Run 1182"),
                ),
            )
            Breadcrumbs(listOf(BreadcrumbItem("IP cores", href = "#"), BreadcrumbItem("Archived"), BreadcrumbItem("Legacy DMA")))
        }
        StatesSection("Wrapping in a narrow column (240 px)") {
            Breadcrumbs(
                listOf(
                    BreadcrumbItem("IP cores", href = "#"),
                    BreadcrumbItem("Data movement", href = "#"),
                    BreadcrumbItem("Scatter-gather", href = "#"),
                    BreadcrumbItem("Stream DMA engine"),
                ),
                Modifier.width(240.dp),
            )
        }
    }
}
