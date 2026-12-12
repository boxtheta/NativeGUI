package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtText
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ToastTest {
    private fun ComposeUiTest.dismiss() = onNode(hasContentDescription("Dismiss") and isFocusable())

    /** One toast of [tone] in an inline region that removes it on dismiss; returns the dismiss count holder. */
    private fun ComposeUiTest.single(tone: Tone, log: MutableList<String>, action: Boolean = false) {
        setBtContent {
            var shown by remember { mutableStateOf(true) }
            Box(Modifier.padding(16.dp)) {
                ToastRegion(inline = true) {
                    if (shown) {
                        Toast(
                            "Regression passed",
                            Modifier.testTag("toast"),
                            tone = tone,
                            onDismiss = { log += "dismiss"; shown = false },
                            action = if (action) ({ Button("Retry", { log += "retry" }, Modifier.testTag("retry"), size = ButtonSize.Sm) }) else null,
                        ) { BtText("212 of 212 tests.") }
                    }
                }
            }
        }
    }

    @Test fun theDismissButtonCallsOnDismissByClickEnterOrSpace() = runComposeUiTest {
        val log = mutableListOf<String>()
        setBtContent {
            ToastRegion(inline = true) { Toast("Upload failed", tone = Tone.Fault, onDismiss = { log += "dismiss" }) }
        }
        dismiss().performClick()
        waitForIdle()
        dismiss().requestFocus()
        dismiss().performKeyInput { pressKey(Key.Enter) }
        dismiss().performKeyInput { pressKey(Key.Spacebar) }
        waitForIdle()
        assertEquals(listOf("dismiss", "dismiss", "dismiss"), log)
    }

    @Test fun withoutOnDismissThereIsNoCloseButton() = runComposeUiTest {
        setBtContent { ToastRegion(inline = true) { Toast("Saved", tone = Tone.Nominal) } }
        onNode(hasContentDescription("Dismiss")).assertDoesNotExist()
    }

    @Test fun tabReachesTheActionThenTheCloseButton() = runComposeUiTest {
        val log = mutableListOf<String>()
        single(Tone.Fault, log, action = true)
        onNodeWithTag("retry").requestFocus()
        onNodeWithTag("retry").performKeyInput { pressKey(Key.Enter) }
        onNodeWithTag("retry").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        dismiss().assertIsFocused()
        assertEquals(listOf("retry"), log)
    }

    @Test fun infoAndNominalDismissThemselvesAfterFiveSeconds() {
        for (tone in listOf(Tone.Info, Tone.Nominal)) runComposeUiTest {
            val log = mutableListOf<String>()
            single(tone, log)
            mainClock.advanceTimeBy(4_800)
            assertEquals(emptyList(), log, "$tone before 5 s")
            mainClock.advanceTimeBy(400)
            waitForIdle()
            assertEquals(listOf("dismiss"), log, "$tone after 5 s")
            onNodeWithTag("toast").assertDoesNotExist()
        }
    }

    @Test fun cautionAndFaultStayUntilDismissed() {
        for (tone in listOf(Tone.Caution, Tone.Fault)) runComposeUiTest {
            val log = mutableListOf<String>()
            single(tone, log)
            mainClock.advanceTimeBy(20_000)
            waitForIdle()
            assertEquals(emptyList(), log, "$tone")
            onNodeWithTag("toast").assertExists()
        }
    }

    @Test fun hoverPausesTheCountdown() = runComposeUiTest {
        val log = mutableListOf<String>()
        single(Tone.Info, log)
        mainClock.advanceTimeBy(3_000)
        onNodeWithTag("toast").performMouseInput { moveTo(center) }
        mainClock.advanceTimeBy(10_000)
        waitForIdle()
        assertEquals(emptyList(), log, "paused while hovered")
        onNodeWithTag("toast").performMouseInput { moveTo(androidx.compose.ui.geometry.Offset(-10f, -10f)) }
        mainClock.advanceTimeBy(1_500)
        assertEquals(emptyList(), log, "resumes with what was left (about 2 s)")
        mainClock.advanceTimeBy(800)
        waitForIdle()
        assertEquals(listOf("dismiss"), log)
    }

    @Test fun focusInsidePausesTheCountdown() = runComposeUiTest {
        val log = mutableListOf<String>()
        single(Tone.Nominal, log)
        dismiss().requestFocus()
        mainClock.advanceTimeBy(10_000)
        waitForIdle()
        assertEquals(emptyList(), log)
        onNodeWithTag("toast").assertExists()
    }

    @Test fun faultIsAssertiveAndTheOtherTonesPolite() = runComposeUiTest {
        setBtContent {
            ToastRegion(inline = true) {
                Tone.entries.forEach { Toast("t", Modifier.testTag(it.name), tone = it) }
            }
        }
        Tone.entries.forEach { t ->
            val mode = if (t == Tone.Fault) LiveRegionMode.Assertive else LiveRegionMode.Polite
            onNodeWithTag(t.name).assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, mode))
        }
    }

    @Test fun theGlyphIsNotRead() = runComposeUiTest {
        setBtContent { ToastRegion(inline = true) { Toast("Saved", tone = Tone.Fault) } }
        onAllNodes(hasText("■"), useUnmergedTree = true).assertCountEquals(0)
    }

    @Test fun theRegionSitsSixteenPxFromTheBottomRightAndLetsClicksThrough() = runComposeUiTest {
        var behind = 0
        setBtContent {
            Box(Modifier.fillMaxSize()) {
                Button("Behind", { behind++ }, Modifier.testTag("behind"))
                ToastRegion { Toast("Saved", Modifier.testTag("toast"), tone = Tone.Caution) }
            }
        }
        val root = onNode(isRoot()).getBoundsInRoot()
        val t = onNodeWithTag("toast").getBoundsInRoot()
        assertEquals((root.right - 16.dp).value, t.right.value, 0.5f)
        assertEquals((root.bottom - 16.dp).value, t.bottom.value, 0.5f)
        assertEquals(380f, (t.right - t.left).value, 0.5f)
        onNodeWithTag("behind").performClick()
        waitForIdle()
        assertEquals(1, behind)
    }

    @Test fun geometryFollowsTheReference() {
        val r = BtRenderer.render(1000, dark = false, scale = 1) {
            Box(Modifier.padding(16.dp)) {
                ToastRegion(inline = true) {
                    Toast("Regression passed", tone = Tone.Nominal, onDismiss = {}) { BtText("212 of 212 tests, 98.7 % coverage.") }
                    Toast("Upload failed", tone = Tone.Fault, onDismiss = {}, action = { Button("Retry", {}, size = ButtonSize.Sm) }) {
                        BtText("The file is larger than 20 MB.")
                    }
                }
            }
        }
        fun box(cls: String, i: Int = 0) = r.boxes.filter { it.cls == cls }[i]
        // reference/captures.json Toast: region 380 × 140; toasts 66 tall 8 apart; glyph at 35; × at 344 (no action) / 356
        assertEquals(380f, box("bt-toasts").w)
        assertEquals(140f, box("bt-toasts").h)
        assertEquals(66f, box("bt-toast").h)
        assertEquals(90f, box("bt-toast", 1).y)
        assertEquals(35f, box("bt-toast-glyph").x)
        assertEquals(22f, box("bt-toast-glyph").h)
        assertEquals(344f, box("bt-toast-x").x)
        assertEquals(356f, box("bt-toast-x", 1).x)
        assertEquals(28f, box("bt-toast-x").w)
        assertEquals(42f, box("bt-toast-text").h)
        assertEquals(20f, box("bt-toast-body").h)
    }
}
