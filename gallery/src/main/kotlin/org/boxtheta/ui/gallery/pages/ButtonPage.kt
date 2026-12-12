package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.components.ButtonVariant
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

val ButtonPage = GalleryPage(
    name = "Button",
    reference = { ButtonReference() },
    states = { ButtonStates() },
)

/** design-system/components/Button/preview.html, instance for instance. */
@Composable
fun ButtonReference() {
    BtRowLayout {
        Button("Request datasheet", {}, variant = ButtonVariant.Primary, size = ButtonSize.Lg)
        Button("Release revision C", {}, variant = ButtonVariant.Primary)
        Button("Export report", {})
        Button("Open log →", {}, variant = ButtonVariant.Ghost)
        Button("Withdraw", {}, variant = ButtonVariant.Danger)
        Button("Rerun", {}, size = ButtonSize.Sm)
        Button("Synthesizing", {}, loading = true)
        Button("Locked", {}, enabled = false)
    }
}

private val columnWidth = 150.dp
private val states = listOf(
    "rest" to ForcedState.Rest,
    "hover" to ForcedState.Hover,
    "pressed" to ForcedState.Pressed,
    "focus" to ForcedState.Focus,
)

/** Every variant in every state, and every variant at every size. */
@Composable
fun ButtonStates() {
    BtStackLayout {
        StatesSection("Variant × state (forced hover, pressed, keyboard focus; disabled; loading)") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
                (listOf("") + states.map { it.first } + listOf("disabled", "loading")).forEach { BtLabel(it, Modifier.width(columnWidth - 24.dp)) }
            }
            ButtonVariant.entries.forEach { v ->
                Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
                    BtText(v.name.lowercase(), Modifier.width(columnWidth - 24.dp), style = Bt.type.code, color = Bt.colors.inkMuted)
                    states.forEach { (_, s) ->
                        Box(Modifier.width(columnWidth - 24.dp)) { Button("Export", {}, variant = v, interactionSource = rememberForcedInteraction(s)) }
                    }
                    Box(Modifier.width(columnWidth - 24.dp)) { Button("Export", {}, variant = v, enabled = false) }
                    Box(Modifier.width(columnWidth - 24.dp)) { Button("Export", {}, variant = v, loading = true) }
                }
            }
        }
        StatesSection("Variant × size: sm 28 · md 36 · lg 44 px") {
            ButtonVariant.entries.forEach { v ->
                Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
                    BtText(v.name.lowercase(), Modifier.width(columnWidth - 24.dp), style = Bt.type.code, color = Bt.colors.inkMuted)
                    ButtonSize.entries.forEach { s -> Button("Size ${s.name.lowercase()}", {}, variant = v, size = s) }
                    ButtonSize.entries.forEach { s -> Button("Busy", {}, variant = v, size = s, loading = true) }
                }
            }
        }
        StatesSection("Link form (href) and custom content") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
                Button("Open datasheet ↗", href = "https://boxtheta.com")
                Button({}, variant = ButtonVariant.Primary) {
                    BtText("Export")
                    BtText("↓")
                }
            }
        }
    }
}

