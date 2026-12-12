package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonVariant
import org.boxtheta.ui.components.Stepper
import org.boxtheta.ui.components.StepperOrientation
import org.boxtheta.ui.components.StepperStep
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.BtSpace

val StepperPage = GalleryPage(
    name = "Stepper",
    reference = { StepperReference() },
    states = { StepperStates() },
)

private val formatSteps = listOf(
    StepperStep("file", "File", "Choose where the store lives"),
    StepperStep("geometry", "Geometry", "Segment size and count"),
    StepperStep("mode", "Mode"),
    StepperStep("format", "Format"),
)
private val commitSteps = listOf(StepperStep("a", "Stage changes"), StepperStep("b", "Review batch"), StepperStep("c", "Commit"))

/** design-system/components/Stepper/preview.html, instance for instance (`.bt-stack`). */
@Composable
fun StepperReference() {
    BtStackLayout {
        Stepper(formatSteps, "geometry")
        Stepper(commitSteps, 1, orientation = StepperOrientation.Vertical)
    }
}

/** First and last step current, none started, all done, vertical with descriptions, a narrow stepper, and Back / Next. */
@Composable
fun StepperStates() {
    BtStackLayout {
        StatesSection("Current: first step · last step") {
            Stepper(formatSteps, 0)
            Stepper(formatSteps, "format")
        }
        StatesSection("Not started (unknown id) · all done (index past the end)") {
            Stepper(formatSteps, "none")
            Stepper(formatSteps, formatSteps.size)
        }
        StatesSection("Vertical with descriptions, three to six steps") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space8)) {
                Stepper(formatSteps, 2, Modifier.width(300.dp), orientation = StepperOrientation.Vertical, label = "Format store")
                Stepper(
                    listOf(
                        StepperStep("1", "Tag release", "v2.4.0-rc1"),
                        StepperStep("2", "Build artefacts"),
                        StepperStep("3", "Sign bitstreams", "HSM key BT-REL-07"),
                        StepperStep("4", "Run regression"),
                        StepperStep("5", "Publish notes"),
                        StepperStep("6", "Announce"),
                    ),
                    3,
                    Modifier.width(300.dp),
                    orientation = StepperOrientation.Vertical,
                    label = "Release checklist",
                )
            }
        }
        StatesSection("Narrow: labels and descriptions wrap inside equal steps") {
            Stepper(formatSteps, 1, Modifier.width(420.dp))
        }
        StatesSection("Moved by the view's own Back and Next buttons") {
            var at by remember { mutableIntStateOf(1) }
            Stepper(formatSteps, at)
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
                Button("Back", { at = (at - 1).coerceAtLeast(0) }, enabled = at > 0)
                Button("Next", { at = (at + 1).coerceAtMost(formatSteps.size) }, variant = ButtonVariant.Primary, enabled = at < formatSteps.size)
            }
        }
    }
}
