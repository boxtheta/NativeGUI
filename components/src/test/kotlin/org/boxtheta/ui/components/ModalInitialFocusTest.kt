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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test

/** Dialog's and Drawer's `initialFocus` (library extension): the caller's control is focused on open; the rest is unchanged. */
@OptIn(ExperimentalTestApi::class)
class ModalInitialFocusTest {
    private enum class Kind { Dialog, Drawer }

    /** A form with two fields and Cancel/Save, opened by a trigger; [chooseField] passes the first field as initialFocus. */
    private fun ComposeUiTest.form(kind: Kind, chooseField: Boolean) {
        setBtContent {
            var open by remember { mutableStateOf(false) }
            val trigger = remember { FocusRequester() }
            val first = remember { FocusRequester() }
            Box(Modifier.fillMaxSize()) {
                Button("New value", { open = true }, Modifier.testTag("trigger").focusRequester(trigger))
                val body: @androidx.compose.runtime.Composable () -> Unit = {
                    Column {
                        TextField("Name", Modifier.testTag("name").focusRequester(first))
                        TextField("Data", Modifier.testTag("data"))
                    }
                }
                val actions: @androidx.compose.runtime.Composable () -> Unit = {
                    Button("Cancel", { open = false }, Modifier.testTag("cancel"))
                    Button("Save", { open = false }, Modifier.testTag("save"), variant = ButtonVariant.Primary)
                }
                val initial = if (chooseField) first else null
                when (kind) {
                    Kind.Dialog -> Dialog("New value", open = open, onClose = { open = false }, returnFocus = trigger, actions = actions, initialFocus = initial, content = body)
                    Kind.Drawer -> Drawer("New value", open = open, onClose = { open = false }, returnFocus = trigger, actions = actions, initialFocus = initial, content = body)
                }
            }
        }
    }

    private fun ComposeUiTest.field(tag: String) = onNode(hasSetTextAction() and hasAnyAncestorTag(tag))
    private fun hasAnyAncestorTag(tag: String) = androidx.compose.ui.test.hasAnyAncestor(hasTestTag(tag))
    private fun ComposeUiTest.close() = onNode(hasContentDescription("Close") and isFocusable())

    private fun ComposeUiTest.open() {
        onNode(hasTestTag("trigger")).performClick()
        waitForIdle()
    }

    @Test fun byDefaultTheCloseButtonIsFocusedAsBefore() = runComposeUiTest {
        for (kind in Kind.entries) {
            form(kind, chooseField = false)
            open()
            close().assertIsFocused()
        }
    }

    @Test fun initialFocusFocusesTheChosenField() = runComposeUiTest {
        for (kind in Kind.entries) {
            form(kind, chooseField = true)
            open()
            field("name").assertIsFocused()
        }
    }

    @Test fun theTrapAndTheReturnOfFocusAreUnchanged() = runComposeUiTest {
        for (kind in Kind.entries) {
            form(kind, chooseField = true)
            open()
            field("name").performKeyInput { pressKey(Key.Tab) }
            field("data").assertIsFocused()
            field("data").performKeyInput { pressKey(Key.Tab) }
            onNode(hasTestTag("cancel")).assertIsFocused()
            onNode(hasTestTag("cancel")).performKeyInput { pressKey(Key.Tab) }
            onNode(hasTestTag("save")).assertIsFocused()
            onNode(hasTestTag("save")).performKeyInput { pressKey(Key.Tab) }
            close().assertIsFocused() // wrapped: focus never left
            close().performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
            onNode(hasTestTag("save")).assertIsFocused()
            onNode(hasTestTag("save")).performKeyInput { pressKey(Key.Escape) }
            waitForIdle()
            onNode(hasTestTag("trigger")).assertIsFocused()
        }
    }
}
