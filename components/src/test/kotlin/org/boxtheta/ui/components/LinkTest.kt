package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.BtCssInline
import org.boxtheta.ui.components.primitives.LocalProbeRecorder
import org.boxtheta.ui.components.primitives.ProbeRecorder
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtText
import javax.accessibility.AccessibleRole
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A UriHandler that records what it is asked to open; tests never open a real URL. */
internal class RecordingUriHandler : UriHandler {
    val opened = mutableListOf<String>()
    override fun openUri(uri: String) { opened += uri }
}

/** The AWT accessibility role a node sets through `awtRole` (its key is internal to Compose), or null. */
internal fun SemanticsNodeInteraction.awtRole(): AccessibleRole? =
    fetchSemanticsNode().config.firstOrNull { it.key.name == "AwtRole" }?.value as AccessibleRole?

/** Matches a node with the AWT `HYPERLINK` accessibility role. */
internal fun isHyperlink(): SemanticsMatcher =
    SemanticsMatcher("awtRole = HYPERLINK") { n -> n.config.firstOrNull { it.key.name == "AwtRole" }?.value == AccessibleRole.HYPERLINK }

@Composable
internal fun WithUriHandler(handler: UriHandler, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalUriHandler provides handler, content = content)
}

@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class LinkTest {
    @Test fun tabVisitsLinksInOrder() = runComposeUiTest {
        setBtContent {
            Column {
                Button("Before", {}, Modifier.testTag("before"))
                BtCssInline(Bt.type.body) {
                    BtText("Read the ")
                    Link("register map", href = "#", modifier = Modifier.testTag("a"))
                    BtText(" or the ")
                    Link("AXI4-Stream specification", href = "#", modifier = Modifier.testTag("b"), external = true)
                }
                Button("After", {}, Modifier.testTag("after"))
            }
        }
        onNodeWithTag("before").requestFocus()
        listOf("a", "b", "after").forEach { next ->
            onRoot().performKeyInput { pressKey(Key.Tab) }
            waitForIdle()
            onNodeWithTag(next).assertIsFocused()
        }
    }

    @Test fun enterOpensTheHrefThroughTheUriHandler() = runComposeUiTest {
        val handler = RecordingUriHandler()
        setBtContent { WithUriHandler(handler) { Link("register map", href = "https://boxtheta.com/regs", modifier = Modifier.testTag("l")) } }
        onNodeWithTag("l").requestFocus()
        onNodeWithTag("l").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals(listOf("https://boxtheta.com/regs"), handler.opened)
    }

    @Test fun clickOpensTheHrefThroughTheUriHandler() = runComposeUiTest {
        val handler = RecordingUriHandler()
        setBtContent { WithUriHandler(handler) { Link("Changelog", href = "https://boxtheta.com/changes", modifier = Modifier.testTag("l"), quiet = true) } }
        onNodeWithTag("l").assertHasClickAction().performClick()
        waitForIdle()
        assertEquals(listOf("https://boxtheta.com/changes"), handler.opened)
    }

    @Test fun spaceDoesNotActivateALink() = runComposeUiTest {
        val handler = RecordingUriHandler()
        var clicks = 0
        setBtContent {
            WithUriHandler(handler) {
                Column {
                    Link("register map", href = "https://boxtheta.com/regs", modifier = Modifier.testTag("href"))
                    Link("log", href = null, modifier = Modifier.testTag("click"), onClick = { clicks++ })
                }
            }
        }
        listOf("href", "click").forEach { tag ->
            onNodeWithTag(tag).requestFocus()
            onNodeWithTag(tag).performKeyInput { pressKey(Key.Spacebar) }
            waitForIdle()
        }
        assertEquals(emptyList(), handler.opened)
        assertEquals(0, clicks)
    }

    @Test fun onClickWinsOverHref() = runComposeUiTest {
        val handler = RecordingUriHandler()
        var clicks = 0
        setBtContent { WithUriHandler(handler) { Link("Open log", href = "https://boxtheta.com/log", modifier = Modifier.testTag("l"), onClick = { clicks++ }) } }
        onNodeWithTag("l").performClick()
        onNodeWithTag("l").requestFocus()
        onNodeWithTag("l").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals(2, clicks)
        assertEquals(emptyList(), handler.opened)
    }

    @Test fun withoutHrefOrOnClickItIsNotALinkAndNotFocusable() = runComposeUiTest {
        setBtContent { Link("Unlinked", href = null, modifier = Modifier.testTag("l")) }
        onNodeWithTag("l").assert(!isFocusable()).assert(!hasClickAction())
        assertEquals(null, onNodeWithTag("l").awtRole())
    }

    @Test fun semanticsAreOneHyperlinkNamedByItsTextWithoutTheGlyph() = runComposeUiTest {
        setBtContent { Link("AMBA AXI4-Stream specification", href = "#", modifier = Modifier.testTag("l"), external = true) }
        val node = onNodeWithTag("l")
        node.assert(isHyperlink())
        node.assertHasClickAction()
        val texts = node.fetchSemanticsNode().config[SemanticsProperties.Text].map { it.text }
        assertEquals(listOf("AMBA AXI4-Stream specification"), texts) // the aria-hidden ↗ is not read
    }

    @Test fun inlineBoxIsTheContentAreaOnTheTextBaseline() = runComposeUiTest {
        val probes = ProbeRecorder()
        setBtContent {
            CompositionLocalProvider(LocalProbeRecorder provides probes) {
                BtCssInline(Bt.type.body, Modifier.testTag("line")) {
                    BtText("Read the ")
                    Link("AMBA AXI4-Stream specification", href = "#", modifier = Modifier.testTag("l"), external = true)
                }
            }
        }
        waitForIdle()
        // Public Sans 16px: ascent 15 + descent 4 = 19, 3px below the top of the 26px line (reference: y 19 in a 16px-padded row).
        onNodeWithTag("line").assertHeightIsEqualTo(26.dp)
        onNodeWithTag("l").assertHeightIsEqualTo(19.dp)
        val link = probes.boxes().single { it.cls == "bt-link" }
        val ext = probes.boxes().single { it.cls == "bt-link-ext" }
        assertEquals(3f, link.y, "link top")
        // ↗: JetBrains Mono 13.6px, 8.17 × 18 at y + 1, 2px after the label (reference: 481.34 − 479.34).
        assertEquals(18f, ext.h, "glyph content area")
        assertEquals(4f, ext.y, "glyph top")
        assertTrue(ext.w in 7.5f..8.5f, "glyph width ${ext.w}")
        assertTrue(link.x + link.w - (ext.x + ext.w) in -0.5f..0.5f, "the glyph ends the link box")
    }
}
