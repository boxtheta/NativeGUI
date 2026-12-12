package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.Loader
import org.boxtheta.ui.components.LoaderSize
import org.boxtheta.ui.components.LoaderVariant
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.BtTheme
import org.boxtheta.ui.theme.LocalBtContentColor

val LoaderPage = GalleryPage(
    name = "Loader",
    reference = { LoaderReference() },
    states = { LoaderStates() },
)

/** The preview's cells: `minHeight: 240px`. */
private val cellMinHeight = 240.dp

/**
 * design-system/components/Loader/preview.html, instance for instance: a grid of `repeat(auto-fit, minmax(200px,
 * 1fr))` with 16 px gaps, which at 968 px holds the three cells in equal columns.
 */
@Composable
fun LoaderReference() {
    BtStackLayout {
        Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
            Box(Modifier.weight(1f)) {
                Loader(overlay = true, inline = true, size = LoaderSize.Xl, showLabel = true, label = "Connecting to board")
            }
            Box(Modifier.weight(1f).heightIn(min = cellMinHeight), contentAlignment = Alignment.Center) {
                Loader(size = LoaderSize.Xl, variant = LoaderVariant.Tile)
            }
            // `color: var(--signal)` on the cell: `.bt-loader` sets `ink` itself, so the marks stay `ink`.
            CompositionLocalProvider(LocalBtContentColor provides Bt.colors.signal) {
                Row(
                    Modifier.weight(1f).heightIn(min = cellMinHeight),
                    horizontalArrangement = Arrangement.spacedBy(BtSpace.space6, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Loader(size = LoaderSize.Md)
                    Loader(size = LoaderSize.Lg)
                }
            }
        }
    }
}

private val panelWidth = 300.dp

/** Every size in both variants, the shown label, the inline overlay in a panel, reduced motion and the full-window overlay (window only). */
@Composable
fun LoaderStates() {
    BtStackLayout {
        StatesSection("Size × variant: md 48, lg 64 (default), xl 96 px; plain and tile") {
            LoaderVariant.entries.forEach { v ->
                Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.CenterVertically) {
                    BtText(v.name.lowercase(), Modifier.width(80.dp), style = Bt.type.code, color = Bt.colors.inkMuted)
                    LoaderSize.entries.forEach { Loader(size = it, variant = v) }
                }
            }
        }
        StatesSection("showLabel: the label under the mark (default \"Loading\", and a custom one)") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space8), verticalAlignment = Alignment.CenterVertically) {
                Loader(showLabel = true)
                Loader(size = LoaderSize.Md, showLabel = true, label = "Opening report")
                Loader(variant = LoaderVariant.Tile, showLabel = true, label = "Connecting to board")
            }
        }
        StatesSection("overlay + inline: covers its container on surface, at least 240 px tall") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
                Box(Modifier.width(panelWidth).border(BtStroke.strokeHairline, Bt.colors.line, androidx.compose.foundation.shape.RoundedCornerShape(BtRadius.radiusMd))) {
                    Loader(overlay = true, inline = true, showLabel = true, label = "Loading timing report")
                }
                Box(Modifier.width(panelWidth).border(BtStroke.strokeHairline, Bt.colors.line, androidx.compose.foundation.shape.RoundedCornerShape(BtRadius.radiusMd))) {
                    Loader(overlay = true, inline = true, size = LoaderSize.Md, variant = LoaderVariant.Tile)
                }
            }
        }
        StatesSection("Reduced motion: the outer parts fade (1.6 s) instead of turning (headless renders hold t = 0)") {
            BtTheme(dark = Bt.isDark, reducedMotion = true) {
                Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.CenterVertically) {
                    Loader()
                    Loader(variant = LoaderVariant.Tile)
                }
            }
        }
        StatesSection("Full-window overlay (window only): covers everything at z-modal for 3 s") {
            var open by remember { mutableStateOf(false) }
            Button("Show for 3 s", { open = true })
            if (open) {
                Loader(overlay = true, size = LoaderSize.Xl, showLabel = true, label = "Starting session")
                LaunchedEffect(Unit) {
                    delay(3000)
                    open = false
                }
            }
        }
    }
}
