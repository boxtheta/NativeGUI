package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.btFocusRingVisible
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class DialogTest {
    private class Log {
        val events = mutableListOf<String>()
        var ringBehind = true
    }

    private fun ComposeUiTest.modal(log: Log) {
        setBtContent {
            var open by remember { mutableStateOf(false) }
            val trigger = remember { FocusRequester() }
            Box(Modifier.fillMaxSize()) {
                Column {
                    Button("Withdraw revision C", { open = true }, Modifier.testTag("trigger").focusRequester(trigger))
                    log.ringBehind = btFocusRingVisible(focused = true)
                }
                Dialog(
                    "Withdraw revision C?",
                    open = open,
                    onClose = { log.events += "close"; open = false },
                    returnFocus = trigger,
                    actions = {
                        Button("Cancel", { log.events += "cancel"; open = false }, Modifier.testTag("cancel"))
                        Button("Withdraw", { log.events += "withdraw"; open = false }, Modifier.testTag("withdraw"))
                    },
                ) { BtText("BT-DS-0001 revision C will be marked Withdrawn.") }
            }
        }
    }

    private fun ComposeUiTest.close() = onNode(hasContentDescription("Close") and isFocusable())

    private fun ComposeUiTest.openFromKeyboard() {
        onNode(hasTestTag("trigger")).requestFocus()
        onNode(hasTestTag("trigger")).performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
    }

    @Test fun modalFocusesItsFirstControlOnOpen() = runComposeUiTest {
        modal(Log())
        onNode(hasTestTag("trigger")).performClick()
        waitForIdle()
        onNode(isDialog()).assertExists()
        close().assertIsFocused()
    }

    @Test fun tabAndShiftTabAreTrappedInside() = runComposeUiTest {
        modal(Log())
        openFromKeyboard()
        close().performKeyInput { pressKey(Key.Tab) }
        onNode(hasTestTag("cancel")).assertIsFocused()
        close().performKeyInput { pressKey(Key.Tab) }
        onNode(hasTestTag("withdraw")).assertIsFocused()
        close().performKeyInput { pressKey(Key.Tab) }
        close().assertIsFocused() // wrapped: focus never left the dialog
        close().performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
        onNode(hasTestTag("withdraw")).assertIsFocused()
    }

    @Test fun escCallsOnCloseAndFocusReturnsToTheTrigger() = runComposeUiTest {
        val log = Log()
        modal(log)
        openFromKeyboard()
        close().performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertEquals(listOf("close"), log.events)
        onNode(isDialog()).assertDoesNotExist()
        onNode(hasTestTag("trigger")).assertIsFocused()
    }

    @Test fun closeButtonCallsOnClose() = runComposeUiTest {
        val log = Log()
        modal(log)
        onNode(hasTestTag("trigger")).performClick()
        waitForIdle()
        close().performClick()
        waitForIdle()
        assertEquals(listOf("close"), log.events)
        onNode(isDialog()).assertDoesNotExist()
        onNode(hasTestTag("trigger")).assertIsFocused()
    }

    @Test fun anActionThatClosesReturnsFocusToo() = runComposeUiTest {
        val log = Log()
        modal(log)
        openFromKeyboard()
        onNode(hasTestTag("withdraw")).performClick()
        waitForIdle()
        assertEquals(listOf("withdraw"), log.events)
        onNode(hasTestTag("trigger")).assertIsFocused()
    }

    @Test fun aClickOnTheScrimDoesNothing() = runComposeUiTest {
        val log = Log()
        modal(log)
        onNode(hasTestTag("trigger")).performClick()
        waitForIdle()
        onAllNodes(isRoot()).onFirst().performMouseInput { click(Offset(2f, 700f)) }
        waitForIdle()
        onNode(isDialog()).assertExists()
        assertTrue(log.events.isEmpty())
    }

    @Test fun theTriggersFocusRingIsHiddenWhileTheModalIsOpen() = runComposeUiTest {
        val log = Log()
        modal(log)
        assertTrue(log.ringBehind)
        openFromKeyboard() // keyboard: rings are :focus-visible
        assertFalse(log.ringBehind, "the trigger's ring behind the open modal")
        close().performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertTrue(log.ringBehind, "back once the modal is closed")
    }

    @Test fun exposesTheTitleAsPaneTitle() = runComposeUiTest {
        modal(Log())
        onNode(hasTestTag("trigger")).performClick()
        waitForIdle()
        onNode(isDialog()).assert(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Withdraw revision C?"))
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertExists()
    }

    @Test fun inlineRendersInTheFlowWithoutCloseWhenThereIsNoOnClose() = runComposeUiTest {
        setBtContent {
            Dialog("Revision B is current", Modifier.testTag("dlg"), inline = true) { BtText("Nothing to decide.") }
        }
        onNode(hasTestTag("dlg")).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.IsDialog))
        onNode(hasContentDescription("Close")).assertDoesNotExist()
    }

    @Test fun inlineGeometryFollowsTheReference() {
        val r = BtRenderer.render(1000, dark = true, scale = 2) {
            Dialog("Withdraw revision C?", inline = true, onClose = {}, actions = {
                Button("Cancel", {})
                Button("Withdraw", {}, variant = ButtonVariant.Danger)
            }) { BtText("BT-DS-0001 revision C will be marked Withdrawn. Revision B becomes the current release.") }
        }
        fun box(cls: String) = r.boxes.single { it.cls == cls }
        // reference/captures.json Dialog: 520 × 191 = head 50 + body 76 + actions 65; × 32 × 32; title 24 tall
        assertEquals(520f, box("bt-dialog").w)
        assertEquals(191f, box("bt-dialog").h)
        assertEquals(50f, box("bt-dialog-head").h)
        assertEquals(76f, box("bt-dialog-body").h)
        assertEquals(65f, box("bt-dialog-actions").h)
        assertEquals(32f, box("bt-dialog-x").w)
        assertEquals(24f, box("bt-dialog-title").h)
        assertEquals(472f, box("bt-dialog-x").x) // 520 − 16 − 32
    }
}
