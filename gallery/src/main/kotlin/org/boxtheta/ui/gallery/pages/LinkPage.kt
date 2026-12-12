package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Link
import org.boxtheta.ui.components.primitives.BtCssInline
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.gallery.BtRowLayout
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtTextStyle

val LinkPage = GalleryPage(
    name = "Link",
    reference = { LinkReference() },
    states = { LinkStates() },
)

/** A run of plain text on a line of the paragraph, as wide as the browser sets it. */
@Composable
private fun Run(text: String) {
    val style = Bt.type.body
    BtText(text, Modifier.btCssTextWidth(text, style), style = style, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
}

/** design-system/components/Link/preview.html, instance for instance: one `p.body` line in a `.bt-row`. */
@Composable
fun LinkReference() {
    BtRowLayout {
        BtCssInline(Bt.type.body) {
            Run("Read the ")
            Link("register map", href = "#")
            Run(" or the ")
            Link("AMBA AXI4-Stream specification", href = "#", external = true)
            Run(". ")
            Link("Changelog", href = "#", quiet = true)
        }
    }
}

private val labelWidth = 160.dp
private val states = listOf("rest" to ForcedState.Rest, "hover" to ForcedState.Hover, "focus" to ForcedState.Focus)

/** Default, external and quiet links at rest, hovered and keyboard-focused; no href; onClick; wrapping; sizes. */
@Composable
fun LinkStates() {
    BtStackLayout {
        StatesSection("Default · external · quiet × rest, hover, keyboard focus (forced)") {
            states.forEach { (name, state) ->
                Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.CenterVertically) {
                    BtText(name, Modifier.width(labelWidth), style = Bt.type.code, color = Bt.colors.inkMuted)
                    Link("Register map", href = "#", interactionSource = rememberForcedInteraction(state))
                    Link("AXI4-Stream specification", href = "#", external = true, interactionSource = rememberForcedInteraction(state))
                    Link("Changelog", href = "#", quiet = true, interactionSource = rememberForcedInteraction(state))
                }
            }
        }
        StatesSection("Without href or onClick (an anchor without href: not focusable) · with onClick (counts clicks)") {
            var clicks by remember { mutableIntStateOf(0) }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.CenterVertically) {
                Link("Unlinked reference", href = null)
                Link("Open the log ($clicks)", href = "https://boxtheta.com/log", onClick = { clicks++ })
            }
        }
        StatesSection("In smaller text (body-sm, caption) and a wrapping label") {
            BtCssInline(Bt.type.bodySm) {
                CompositionLocalProvider(LocalBtTextStyle provides Bt.type.bodySm) {
                    BtText("See ", style = Bt.type.bodySm)
                    Link("timing constraints", href = "#")
                    BtText(" and ", style = Bt.type.bodySm)
                    Link("vendor errata", href = "#", external = true)
                }
            }
            BtCssInline(Bt.type.caption) {
                CompositionLocalProvider(LocalBtTextStyle provides Bt.type.caption) {
                    BtText("Source: ", style = Bt.type.caption)
                    Link("BT-DS-0001 rev C", href = "#", quiet = true)
                }
            }
            Link(
                "A long link label that wraps onto a second line is underlined on every line",
                href = "#",
                modifier = Modifier.width(300.dp),
            )
        }
    }
}
