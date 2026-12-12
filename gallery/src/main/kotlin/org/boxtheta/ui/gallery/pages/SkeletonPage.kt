package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Skeleton
import org.boxtheta.ui.components.SkeletonWidth
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.BtTheme

val SkeletonPage = GalleryPage(
    name = "Skeleton",
    reference = { SkeletonReference() },
    states = { SkeletonStates() },
)

/** design-system/components/Skeleton/preview.html, instance for instance: a 12 px-gap grid at most 360 px wide. */
@Composable
fun SkeletonReference() {
    BtStackLayout {
        Column(Modifier.widthIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
            Skeleton(width = SkeletonWidth.Percent(40f), height = 20.dp)
            Skeleton(lines = 3)
        }
    }
}

private val column = 360.dp

@Composable
private fun Sample(title: String, content: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
        BtText(title, Modifier.width(220.dp), style = Bt.type.code, color = Bt.colors.inkMuted)
        Column(Modifier.width(column)) { content() }
    }
}

/** Line counts, fixed and percentage widths, heights, a composed placeholder, and reduced motion. */
@Composable
fun SkeletonStates() {
    BtStackLayout {
        StatesSection("Lines: 1 (default), 2, 5; with several, the last is 60 %") {
            Sample("lines = 1") { Skeleton() }
            Sample("lines = 2") { Skeleton(lines = 2) }
            Sample("lines = 5") { Skeleton(lines = 5) }
        }
        StatesSection("Width (fixed or % of the container) and height") {
            Sample("width = 120 px") { Skeleton(width = SkeletonWidth.Fixed(120.dp)) }
            Sample("width = 75 %") { Skeleton(width = SkeletonWidth.Percent(75f)) }
            Sample("width = 48 px, height = 48 px") { Skeleton(width = SkeletonWidth.Fixed(48.dp), height = 48.dp) }
            Sample("lines = 3, width = 50 %, height = 8 px") { Skeleton(lines = 3, width = SkeletonWidth.Percent(50f), height = 8.dp) }
        }
        StatesSection("In the shape of the content: a title, then a paragraph") {
            Sample("composed") {
                Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
                    Skeleton(width = SkeletonWidth.Percent(55f), height = 24.dp)
                    Skeleton(lines = 4)
                }
            }
        }
        StatesSection("Reduced motion: no pulse") {
            BtTheme(dark = Bt.isDark, reducedMotion = true) { Sample("reduced motion") { Skeleton(lines = 3) } }
        }
    }
}
