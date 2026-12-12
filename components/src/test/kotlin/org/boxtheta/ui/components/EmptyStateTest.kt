package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import org.boxtheta.ui.components.primitives.LocalProbeRecorder
import org.boxtheta.ui.components.primitives.ProbeRecorder
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class EmptyStateTest {
    @Test fun theTitleIsAHeadingAndTheMarkIsHidden() = runComposeUiTest {
        setBtContent { EmptyState("No regression runs yet", "Runs appear here once the nightly job has finished.") }
        onNodeWithText("No regression runs yet").assert(isHeading())
        onNodeWithText("Runs appear here once the nightly job has finished.").assert(!isHeading())
        assertEquals(0, onAllNodesWithText("[ ∅ ]").fetchSemanticsNodes().size)
    }

    @Test fun onlyTheActionIsATabStopAndEnterActivatesIt() = runComposeUiTest {
        var starts = 0
        setBtContent {
            Column {
                Button("Before", {}, Modifier.testTag("before"))
                EmptyState("No regression runs yet", "Start one.", Modifier.testTag("empty"), action = { Button("Start a run", { starts++ }, Modifier.testTag("action")) })
            }
        }
        onNodeWithTag("empty").assert(!isFocusable())
        onNodeWithTag("before").requestFocus()
        onRoot().performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("action").assertIsFocused()
        onNodeWithTag("action").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals(1, starts)
    }

    @Test fun geometryFollowsBundleCss() = runComposeUiTest {
        val probes = ProbeRecorder()
        setBtContent {
            CompositionLocalProvider(LocalProbeRecorder provides probes) {
                EmptyState(
                    "No regression runs yet",
                    "Runs appear here once the nightly job has finished, or when you start one.",
                    action = { Button("Start a run", {}, variant = ButtonVariant.Primary) },
                )
            }
        }
        waitForIdle()
        val b = probes.boxes().associateBy { it.cls }
        val root = b.getValue("bt-empty")
        // 1px dashed border + `padding: space-8 space-6`; mark 29px (mono 22px, line-height normal); gaps 8; action margin 8.
        assertEquals(33f, b.getValue("bt-empty-mark").y - root.y)
        assertEquals(25f, b.getValue("bt-empty-mark").x - root.x)
        assertEquals(29f, b.getValue("bt-empty-mark").h)
        assertEquals(24f, b.getValue("bt-empty-title").h)
        assertEquals(b.getValue("bt-empty-title").y + 24f + 8f, b.getValue("bt-empty-body").y)
        assertTrue(b.getValue("bt-empty-body").w <= 445.5f, "body at most 52ch (445.41 px)")
        assertEquals(b.getValue("bt-empty-body").y + b.getValue("bt-empty-body").h + 16f, b.getValue("bt-empty-action").y)
        assertEquals(b.getValue("bt-empty-action").y + 36f + 33f, root.y + root.h)
    }
}
