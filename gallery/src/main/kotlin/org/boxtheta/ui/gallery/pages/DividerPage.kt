package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.Divider
import org.boxtheta.ui.components.DividerOrientation
import org.boxtheta.ui.components.Status
import org.boxtheta.ui.components.StatusPill
import org.boxtheta.ui.components.primitives.btCssLineBox
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.components.primitives.rememberBtCssStrut
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtTextStyle

val DividerPage = GalleryPage(
    name = "Divider",
    reference = { DividerReference() },
    states = { DividerStates() },
)

/** The preview's `font-size: 14px` text in the page font, with the browser's `line-height: normal`. */
@Composable
private fun previewText(): TextStyle = Bt.type.body.merge(TextStyle(fontSize = 14.sp)).copy(lineHeight = TextUnit.Unspecified)

/** One run of preview text: its fractional width and its `normal` line box. */
@Composable
private fun Run(text: String) {
    val style = LocalBtTextStyle.current!!
    val line = rememberBtCssStrut(style).lineHeight
    BtText(text, Modifier.btCssLineBox(line.sp).btCssTextWidth(text, style), maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Visible)
}

/** design-system/components/Divider/preview.html, instance for instance. */
@Composable
fun DividerReference() {
    BtStackLayout {
        CompositionLocalProvider(LocalBtTextStyle provides previewText()) {
            Column {
                Run("Identity")
                Divider()
                Run("Geometry")
                Divider(label = "Advanced")
                // display: flex; align-items: center: the vertical dividers stretch to the row.
                Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                    Run("Read-write")
                    Divider(Modifier.fillMaxHeight(), orientation = DividerOrientation.Vertical)
                    Run("Epoch 3")
                    Divider(Modifier.fillMaxHeight(), orientation = DividerOrientation.Vertical)
                    Run("Format 0.1")
                }
            }
        }
    }
}

/** Horizontal, labelled (text and custom content), vertical in rows of different heights. */
@Composable
fun DividerStates() {
    BtStackLayout {
        StatesSection("Horizontal: space-4 above and below") {
            Column(Modifier.width(480.dp)) {
                BtText("Clocking", style = Bt.type.bodySm)
                Divider()
                BtText("Reset", style = Bt.type.bodySm)
            }
        }
        StatesSection("Labelled (horizontal only): the group name at the start, uppercase") {
            Column(Modifier.width(480.dp)) {
                Divider(label = "Advanced")
                Divider(label = "Interfaces and timing constraints")
                Divider(name = "Health") {
                    Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space2), verticalAlignment = Alignment.CenterVertically) {
                        BtText("HEALTH")
                        StatusPill(Status.Nominal)
                    }
                }
            }
        }
        StatesSection("Vertical: space-2 either side, 1em tall, or stretched to an IntrinsicSize.Min row with fillMaxHeight()") {
            CompositionLocalProvider(LocalBtTextStyle provides Bt.type.bodySm) {
                Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                    BtText("Read-write")
                    Divider(Modifier.fillMaxHeight(), orientation = DividerOrientation.Vertical)
                    BtText("Epoch 3")
                    Divider(Modifier.fillMaxHeight(), orientation = DividerOrientation.Vertical)
                    StatusPill(Status.Caution, text = "Pending")
                }
                Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                    BtText("Short")
                    Divider(Modifier.fillMaxHeight(), orientation = DividerOrientation.Vertical)
                    BtText("A taller neighbour", style = Bt.type.h2)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BtText("Not stretched: 1em")
                    Divider(orientation = DividerOrientation.Vertical)
                    BtText("min height")
                }
                BtText("Vertical with a label: the label is ignored, as in bundle.js")
                Row(Modifier.height(IntrinsicSize.Min).width(200.dp)) {
                    BtText("Left")
                    Divider(Modifier.fillMaxHeight(), orientation = DividerOrientation.Vertical, label = "Ignored")
                    BtText("Right")
                }
            }
        }
    }
}
