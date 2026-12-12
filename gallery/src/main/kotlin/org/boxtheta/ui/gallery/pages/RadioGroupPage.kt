package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.boxtheta.ui.components.RadioGroup
import org.boxtheta.ui.components.SelectOption
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val RadioGroupPage = GalleryPage(
    name = "RadioGroup",
    reference = { RadioGroupReference() },
    states = { RadioGroupStates() },
)

private val licence = listOf(
    SelectOption("project", "Single project", hint = "One design, unlimited instances."),
    SelectOption("site", "Site"),
    SelectOption("source", "Source code", enabled = false),
)

/** design-system/components/RadioGroup/preview.html, instance for instance (the fieldset is a block: full width). */
@Composable
fun RadioGroupReference() {
    BtStackLayout {
        RadioGroup(licence, Modifier.fillMaxWidth(), label = "Licence", defaultValue = "project")
    }
}

/** Forced interaction sources for the options of [licence]: [forced] on every option. */
@Composable
private fun forcedAll(forced: ForcedState): Map<String, MutableInteractionSource> =
    licence.associate { it.value to rememberForcedInteraction(forced) }

/** Rest, hover, focus and pressed on every option; inline; no label; no selection; disabled group; controlled. */
@Composable
fun RadioGroupStates() {
    BtStackLayout {
        StatesSection("Rest · hover (forced) · focus (forced) · pressed (forced; no :active rule)") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                RadioGroup(licence, label = "Rest", defaultValue = "project")
                RadioGroup(licence, label = "Hover", defaultValue = "project", interactionSources = forcedAll(ForcedState.Hover))
                RadioGroup(licence, label = "Focus", defaultValue = "project", interactionSources = forcedAll(ForcedState.Focus))
                RadioGroup(licence, label = "Pressed", defaultValue = "project", interactionSources = forcedAll(ForcedState.Pressed))
            }
        }
        StatesSection("Inline: a wrapping row, space-6 between options") {
            RadioGroup(listOf("1 KiB", "4 KiB", "64 KiB", "1 MiB"), label = "Segment size", defaultValue = "4 KiB", inline = true)
        }
        StatesSection("No legend · nothing selected · disabled group (dimmed here; the web version is not)") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space8), verticalAlignment = Alignment.Top) {
                RadioGroup(listOf("LSB first", "MSB first"), defaultValue = "MSB first")
                RadioGroup(licence, label = "No selection")
                RadioGroup(licence, label = "Disabled", defaultValue = "site", enabled = false)
            }
        }
        StatesSection("Controlled by the owner") {
            var v by remember { mutableStateOf("site") }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.CenterVertically) {
                RadioGroup(licence, label = "Licence", value = v, onChange = { v = it }, inline = true)
                BtText("value = \"$v\"", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
        }
    }
}
