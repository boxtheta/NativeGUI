package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.MatrixSpinner
import org.boxtheta.ui.components.MatrixSpinnerPattern
import org.boxtheta.ui.components.MatrixSpinnerSize
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.ReducedMotion
import org.boxtheta.ui.gallery.RightToLeft
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText

val MatrixSpinnerPage = GalleryPage(
    name = "MatrixSpinner",
    reference = { MatrixSpinnerReference() },
    states = { MatrixSpinnerStates() },
)

/** The preview's cells: `minHeight: 150px` on `surface-raised`, and a hairline around that. */
private val cellMinHeight = 152.dp

@Composable
private fun Panel(modifier: Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(BtRadius.radiusMd)
    Box(
        modifier.heightIn(min = cellMinHeight).background(Bt.colors.surfaceRaised, shape).border(BtStroke.strokeHairline, Bt.colors.line, shape),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * design-system/components/MatrixSpinner/preview.html, instance for instance: two cells of a grid of
 * `repeat(auto-fit, minmax(200px, 1fr))`, then a row with every size in both patterns.
 */
@Composable
fun MatrixSpinnerReference() {
    BtStackLayout {
        Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
            Panel(Modifier.weight(1f)) { MatrixSpinner(size = MatrixSpinnerSize.Lg, showLabel = true, label = "Reading store") }
            Panel(Modifier.weight(1f)) { MatrixSpinner(size = MatrixSpinnerSize.Lg, pattern = MatrixSpinnerPattern.Sweep, showLabel = true, label = "Building index") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.CenterVertically) {
            MatrixSpinnerPattern.entries.forEach { p -> MatrixSpinnerSize.entries.forEach { MatrixSpinner(size = it, pattern = p) } }
            BtText("sm \u00b7 md \u00b7 lg, shuttle then sweep", style = Bt.type.bodySm, color = Bt.colors.inkMuted)
        }
    }
}

private val labelColumn = 180.dp

@Composable
private fun MatrixRow(title: String, content: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.CenterVertically) {
        BtText(title, Modifier.width(labelColumn), style = Bt.type.code, color = Bt.colors.inkMuted)
        content()
    }
}

/** Every size in both patterns, the shown label, another colour, reduced motion and a right-to-left layout. */
@Composable
fun MatrixSpinnerStates() {
    BtStackLayout {
        StatesSection("Size \u00d7 pattern: sm 31 \u00d7 21, md 62 \u00d7 42 (default), lg 93 \u00d7 63 px") {
            MatrixSpinnerPattern.entries.forEach { p ->
                MatrixRow(p.name.lowercase()) { MatrixSpinnerSize.entries.forEach { MatrixSpinner(size = it, pattern = p) } }
            }
        }
        StatesSection("showLabel: the label under the matrix (default \"Loading\", and a custom one)") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space8), verticalAlignment = Alignment.CenterVertically) {
                MatrixSpinner(showLabel = true)
                MatrixSpinner(size = MatrixSpinnerSize.Sm, showLabel = true, label = "Reading 4 of 12 files")
            }
        }
        StatesSection("color: the brackets and the hollow cells (default ink); the filled cells stay signal") {
            MatrixRow("ink-muted \u00b7 fault") {
                MatrixSpinner(color = Bt.colors.inkMuted)
                MatrixSpinner(color = Bt.colors.fault)
            }
        }
        StatesSection("Reduced motion: the weave holds still and fades (1.6 s; headless renders hold t = 0)") {
            ReducedMotion { MatrixRow("reduced motion") { MatrixSpinnerPattern.entries.forEach { MatrixSpinner(pattern = it) } } }
        }
        StatesSection("Right to left: mirrored, the first cell at the top right") {
            RightToLeft { MatrixRow("right to left") { MatrixSpinnerPattern.entries.forEach { MatrixSpinner(pattern = it) } } }
        }
    }
}
