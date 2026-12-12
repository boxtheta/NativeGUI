package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.components.ButtonVariant
import org.boxtheta.ui.components.IconButton
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.gallery.BtRowLayout
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtLabel
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val IconButtonPage = GalleryPage(
    name = "IconButton",
    reference = { IconButtonReference() },
    states = { IconButtonStates() },
)

/** design-system/components/IconButton/preview.html, instance for instance (a `.bt-row` inside the `.bt-stack` root). */
@Composable
fun IconButtonReference() {
    BtStackLayout {
        BtRowLayout {
            IconButton("Add value", {}) { BtText(BtGlyphs.PLUS) }
            IconButton("Remove value", {}) { BtText(BtGlyphs.MINUS) }
            IconButton("Close panel", {}, variant = ButtonVariant.Secondary) { BtText(BtGlyphs.TIMES) }
            IconButton("Open in new window", {}, size = ButtonSize.Sm) { BtText(BtGlyphs.ARROW_UP_RIGHT) }
            IconButton("Download", {}, size = ButtonSize.Lg, variant = ButtonVariant.Primary) { BtText(BtGlyphs.ARROW_DOWN) }
            IconButton("Next", {}, enabled = false) { BtText(BtGlyphs.ARROW_RIGHT) }
        }
    }
}

private val columnWidth = 72.dp
private val states = listOf(
    "rest" to ForcedState.Rest,
    "hover" to ForcedState.Hover,
    "pressed" to ForcedState.Pressed,
    "focus" to ForcedState.Focus,
)

/** Every variant in every state, every variant at every size, the glyph set, and the link form. */
@Composable
fun IconButtonStates() {
    BtStackLayout {
        StatesSection("Variant × state (forced hover, pressed, keyboard focus; disabled; loading)") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
                (listOf("") + states.map { it.first } + listOf("disabled", "loading")).forEach { BtLabel(it, Modifier.width(columnWidth)) }
            }
            ButtonVariant.entries.forEach { v ->
                Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
                    BtText(v.name.lowercase(), Modifier.width(columnWidth), style = Bt.type.code, color = Bt.colors.inkMuted)
                    states.forEach { (_, s) ->
                        Box(Modifier.width(columnWidth)) {
                            IconButton("Close panel", {}, variant = v, interactionSource = rememberForcedInteraction(s)) { BtText(BtGlyphs.TIMES) }
                        }
                    }
                    Box(Modifier.width(columnWidth)) { IconButton("Close panel", {}, variant = v, enabled = false) { BtText(BtGlyphs.TIMES) } }
                    Box(Modifier.width(columnWidth)) { IconButton("Close panel", {}, variant = v, loading = true) { BtText(BtGlyphs.TIMES) } }
                }
            }
        }
        StatesSection("Variant × size: sm 28 · md 36 · lg 44 px, square") {
            ButtonVariant.entries.forEach { v ->
                Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
                    BtText(v.name.lowercase(), Modifier.width(columnWidth), style = Bt.type.code, color = Bt.colors.inkMuted)
                    ButtonSize.entries.forEach { s -> IconButton("Add value", {}, variant = v, size = s) { BtText(BtGlyphs.PLUS) } }
                }
            }
        }
        StatesSection("The glyph set (secondary, md) and the link form (href)") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
                listOf(
                    "Close" to BtGlyphs.TIMES, "Add" to BtGlyphs.PLUS, "Remove" to BtGlyphs.MINUS, "Next" to BtGlyphs.ARROW_RIGHT,
                    "Open in new window" to BtGlyphs.ARROW_UP_RIGHT, "Move down" to BtGlyphs.ARROW_DOWN, "Move up" to BtGlyphs.ARROW_UP,
                ).forEach { (label, glyph) -> IconButton(label, {}, variant = ButtonVariant.Secondary) { BtText(glyph) } }
                IconButton("Open datasheet", onClick = null, href = "https://boxtheta.com") { BtText(BtGlyphs.ARROW_UP_RIGHT) }
            }
        }
    }
}
