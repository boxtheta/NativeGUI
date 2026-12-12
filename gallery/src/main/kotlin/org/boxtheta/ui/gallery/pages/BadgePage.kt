package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.Badge
import org.boxtheta.ui.components.BadgeTone
import org.boxtheta.ui.gallery.BtRowLayout
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val BadgePage = GalleryPage(
    name = "Badge",
    reference = { BadgeReference() },
    states = { BadgeStates() },
)

/** `<span>` text at the preview row's `font-size: 14px` with the browser's `line-height: normal`. */
@Composable
private fun Counted(word: String, badge: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BtText(word, style = Bt.type.body.merge(TextStyle(fontSize = 14.sp)).copy(lineHeight = TextUnit.Unspecified), maxLines = 1, softWrap = false)
        badge()
    }
}

/** design-system/components/Badge/preview.html, instance for instance. */
@Composable
fun BadgeReference() {
    BtStackLayout {
        BtRowLayout {
            Counted("Pending batch ") { Badge("2", tone = BadgeTone.Signal, label = "changes") }
            Counted("Regressions ") { Badge("14") }
            Counted("Segments ") { Badge("12 / 64") }
        }
    }
}

/** Both tones, capped counts, words and custom content. */
@Composable
fun BadgeStates() {
    BtStackLayout {
        StatesSection("Tones: neutral, signal") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
                Badge("3")
                Badge("3", tone = BadgeTone.Signal)
                Badge("99+")
                Badge("99+", tone = BadgeTone.Signal, label = "unread alarms")
                Badge("new", tone = BadgeTone.Signal)
                Badge("1 024")
            }
        }
        StatesSection("Custom content") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
                Badge(label = "pending") { Row { BtText("2"); BtText("↑") } }
            }
        }
    }
}
