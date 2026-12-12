package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import org.boxtheta.ui.testkit.setBtContent
import javax.accessibility.AccessibleRole
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class BreadcrumbsTest {
    private val trail = listOf(
        BreadcrumbItem("IP cores", href = "https://boxtheta.com/ip"),
        BreadcrumbItem("Data movement", href = "https://boxtheta.com/ip/dm"),
        BreadcrumbItem("Stream DMA engine"),
    )

    @Test fun tabVisitsEveryLinkInOrderAndSkipsTheCurrentPage() = runComposeUiTest {
        setBtContent {
            Column {
                Button("Before", {}, Modifier.testTag("before"))
                Breadcrumbs(trail)
                Button("After", {}, Modifier.testTag("after"))
            }
        }
        onNodeWithTag("before").requestFocus()
        listOf(onNodeWithText("IP cores"), onNodeWithText("Data movement"), onNodeWithTag("after")).forEach { next ->
            onRoot().performKeyInput { pressKey(Key.Tab) }
            waitForIdle()
            next.assertIsFocused()
        }
    }

    @Test fun theCurrentPageIsMarkedAndIsNotALink() = runComposeUiTest {
        setBtContent { Breadcrumbs(trail) }
        onNodeWithText("Stream DMA engine")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Current page"))
            .assert(!isFocusable())
            .assert(!hasClickAction())
        onNodeWithText("Data movement")
            .assert(isHyperlink())
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
    }

    @Test fun enterAndClickOpenTheCrumbHrefButSpaceDoesNot() = runComposeUiTest {
        val handler = RecordingUriHandler()
        setBtContent { WithUriHandler(handler) { Breadcrumbs(trail) } }
        val crumb = onNodeWithText("Data movement")
        crumb.requestFocus()
        crumb.performKeyInput { pressKey(Key.Spacebar) }
        waitForIdle()
        assertEquals(emptyList(), handler.opened)
        crumb.performKeyInput { pressKey(Key.Enter) }
        onNodeWithText("IP cores").performClick()
        waitForIdle()
        assertEquals(listOf("https://boxtheta.com/ip/dm", "https://boxtheta.com/ip"), handler.opened)
    }

    @Test fun onClickWinsOverHref() = runComposeUiTest {
        val handler = RecordingUriHandler()
        var clicks = 0
        setBtContent {
            WithUriHandler(handler) {
                Breadcrumbs(listOf(BreadcrumbItem("Projects", href = "https://boxtheta.com/p", onClick = { clicks++ }), BreadcrumbItem("dma_core")))
            }
        }
        onNodeWithText("Projects").performClick()
        waitForIdle()
        assertEquals(1, clicks)
        assertEquals(emptyList(), handler.opened)
    }

    @Test fun aCrumbWithoutHrefIsNotFocusable() = runComposeUiTest {
        setBtContent { Breadcrumbs(listOf(BreadcrumbItem("IP cores", href = "#"), BreadcrumbItem("Archived"), BreadcrumbItem("Legacy DMA"))) }
        onNodeWithText("Archived").assert(!isFocusable()).assert(!hasClickAction())
    }

    @Test fun separatorsAreHiddenAndTheLandmarkIsNamed() = runComposeUiTest {
        setBtContent { Breadcrumbs(trail) }
        assertEquals(0, onAllNodesWithText("/").fetchSemanticsNodes().size)
        onNodeWithContentDescription("Breadcrumb").assert(SemanticsMatcher.expectValue(SemanticsProperties.IsTraversalGroup, true))
    }
}
