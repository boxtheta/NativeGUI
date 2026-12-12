package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Spinner
import org.boxtheta.ui.components.SpinnerSize
import org.boxtheta.ui.gallery.BtRowLayout
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.BtTheme
import org.boxtheta.ui.theme.LocalBtContentColor

val SpinnerPage = GalleryPage(
    name = "Spinner",
    reference = { SpinnerReference() },
    states = { SpinnerStates() },
)

/** design-system/components/Spinner/preview.html, instance for instance. */
@Composable
fun SpinnerReference() {
    BtRowLayout {
        Spinner(size = SpinnerSize.Sm)
        Spinner()
        // <span style="color: var(--signal)">: the spinner takes the colour it sits in.
        Box { CompositionLocalProvider(LocalBtContentColor provides Bt.colors.signal) { Spinner(size = SpinnerSize.Lg) } }
        BtText("Loading ports…", style = Bt.type.bodySm)
    }
}

private val labelColumn = 180.dp

@Composable
private fun SpinnerRow(title: String, content: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
        BtText(title, Modifier.width(labelColumn), style = Bt.type.code, color = Bt.colors.inkMuted)
        content()
    }
}

/** Sizes, inherited colours, a custom label, inline in text, and the slower reduced-motion cycle (window only). */
@Composable
fun SpinnerStates() {
    BtStackLayout {
        StatesSection("Sizes: sm 3×8, md 4×10, lg 6×16 px cells") {
            SpinnerRow("sm · md · lg") {
                SpinnerSize.entries.forEach { Spinner(size = it) }
            }
        }
        StatesSection("Colour: inherited from the content colour (currentColor)") {
            SpinnerRow("ink-muted · signal · fault") {
                listOf(Bt.colors.inkMuted, Bt.colors.signal, Bt.colors.fault).forEach { c ->
                    CompositionLocalProvider(LocalBtContentColor provides c) { Spinner() }
                }
            }
        }
        StatesSection("Label (read by assistive technology, not shown) and inline use") {
            SpinnerRow("label = \"Fetching logs\"") {
                Spinner(label = "Fetching logs")
                BtText("Fetching logs from the board…", style = Bt.type.bodySm, color = Bt.colors.inkMuted)
            }
        }
        StatesSection("Reduced motion: the same steps over 2.7 s instead of 0.9 s (headless renders hold t = 0)") {
            BtTheme(dark = Bt.isDark, reducedMotion = true) {
                SpinnerRow("reduced motion") { SpinnerSize.entries.forEach { Spinner(size = it) } }
            }
        }
    }
}
