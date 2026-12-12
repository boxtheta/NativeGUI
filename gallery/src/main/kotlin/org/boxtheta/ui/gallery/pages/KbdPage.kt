package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.Kbd
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtTextStyle

val KbdPage = GalleryPage(
    name = "Kbd",
    reference = { KbdReference() },
    states = { KbdStates() },
)

/** A run of text and keys on one baseline, in the preview's paragraph style (`font-size: 14px; line-height: 28px`). */
@Composable
private fun Sentence(vararg parts: Any) {
    val style = Bt.type.body.merge(TextStyle(fontSize = 14.sp, lineHeight = 28.sp))
    CompositionLocalProvider(LocalBtTextStyle provides style) {
        Row {
            parts.forEach { p ->
                when (p) {
                    is String -> BtText(p, Modifier.alignByBaseline().btCssTextWidth(p, style), maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
                    is List<*> -> Kbd(p.map { it as String }, Modifier.alignByBaseline())
                    is KeyOf -> Kbd(p.key, Modifier.alignByBaseline())
                }
            }
        }
    }
}

private class KeyOf(val key: String)

/** design-system/components/Kbd/preview.html, instance for instance. */
@Composable
fun KbdReference() {
    BtStackLayout {
        Sentence(
            "Press ", KeyOf("F2"), " to rename, ", listOf("Shift", "Esc"), " to leave the terminal, and ",
            listOf("Ctrl", "Enter"), " to commit the batch.",
        )
    }
}

/** Single keys, arrows, Command combinations and three-key chords. */
@Composable
fun KbdStates() {
    BtStackLayout {
        StatesSection("Single keys") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
                listOf("Enter", "Esc", "Shift", "Tab", "F2", "↑", "↓", "←", "→", "⌘").forEach { Kbd(it) }
            }
        }
        StatesSection("Combinations (the + is drawn, not read)") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.CenterVertically) {
                Kbd(listOf("⌘", "K"))
                Kbd(listOf("Ctrl", "Shift", "P"))
                Kbd(listOf("Alt", "F4"))
                Kbd(listOf("⌘", "⇧", "4"))
            }
        }
        StatesSection("In running text (body)") {
            Sentence("Open the palette with ", listOf("⌘", "K"), ", then press ", KeyOf("Enter"), ".")
        }
    }
}
