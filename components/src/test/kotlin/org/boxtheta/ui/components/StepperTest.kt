package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class StepperTest {
    private val format = listOf(
        StepperStep("file", "File", "Choose where the store lives"),
        StepperStep("geometry", "Geometry", "Segment size and count"),
        StepperStep("mode", "Mode"),
        StepperStep("format", "Format"),
    )
    private val current = hasStateDescription(StepperSpec.CURRENT)

    @Test fun anOrderedListNamedProgressByDefault() = runComposeUiTest {
        setBtContent {
            Column {
                Stepper(format, "geometry")
                Stepper(format.take(3), 0, label = "Release checklist", orientation = StepperOrientation.Vertical)
            }
        }
        onNodeWithContentDescription("Progress").assert(SemanticsMatcher.expectValue(SemanticsProperties.CollectionInfo, CollectionInfo(1, 4)))
        onNodeWithContentDescription("Release checklist").assert(SemanticsMatcher.expectValue(SemanticsProperties.CollectionInfo, CollectionInfo(3, 1)))
    }

    @Test fun doneStepsAreReadAsDoneAndTheCurrentStepAsCurrent() = runComposeUiTest {
        setBtContent { Stepper(format, "geometry") }
        // Done is in the words, not colour alone; the visible label stays "File".
        onNodeWithText("File (done)").assertExists()
        onNode(current).assert(hasText("Geometry")).assert(hasText("Segment size and count"))
        onAllNodes(current).assertCountEquals(1)
        onNodeWithText("Mode").assertExists()
        onAllNodesWithText("(done)", substring = true).assertCountEquals(1)
    }

    @Test fun currentByIndexMatchesCurrentById() = runComposeUiTest {
        setBtContent { Stepper(format, 1) }
        onNode(current).assert(hasText("Geometry"))
        onNodeWithText("File (done)").assertExists()
    }

    @Test fun unknownIdStartsNothingAndAnIndexPastTheEndFinishesEverything() = runComposeUiTest {
        setBtContent {
            Column {
                Stepper(format.take(2), "nope", label = "A")
                Stepper(format.drop(2), 5, label = "B")
            }
        }
        onAllNodes(current).assertCountEquals(0)
        onNodeWithText("File").assertExists()
        onNodeWithText("Mode (done)").assertExists()
        onNodeWithText("Format (done)").assertExists()
    }

    @Test fun showsProgressOnlyAndNeverTakesFocusOrClicks() = runComposeUiTest {
        setBtContent { Stepper(format, "geometry") }
        onAllNodes(isFocusable()).assertCountEquals(0)
        onAllNodes(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.OnClick)).assertCountEquals(0)
    }

    @Test fun horizontalStepsShareTheWidthUnderTheirRule() = runComposeUiTest {
        setBtContent { Stepper(format, "geometry", Modifier.testTag("s").width(968.dp)) }
        // (968 − 3 × space-2) / 4 = 236; 2 px rule + space-2 + 20 label + 18 description = 48.
        onNodeWithTag("s").assertHeightIsEqualTo(48.dp)
        onNode(current).assertWidthIsEqualTo(236.dp).assertLeftPositionInRootIsEqualTo(244.dp)
    }

    @Test fun verticalStepsHangOffALeftRule() = runComposeUiTest {
        setBtContent { Stepper(format, 2, Modifier.testTag("s"), orientation = StepperOrientation.Vertical) }
        // A step is its text + space-4 below: 20 + 18 + 16 with a description, 20 + 16 without.
        onNodeWithTag("s").assertHeightIsEqualTo((54 + 54 + 36 + 36).dp)
        onNode(current).assertHeightIsEqualTo(36.dp).assertLeftPositionInRootIsEqualTo(0.dp)
    }

    @Test fun marksAndRulesTakeTheStateColours() = runComposeUiTest {
        setBtContent(dark = false) { Stepper(format, "geometry", Modifier.testTag("s").width(968.dp)) }
        val t = BtColorTokens.light
        val img = onNodeWithTag("s").captureToImage().toPixelMap()
        // Rules along the top (2 px): done ink, current signal, todo line-strong.
        assertEquals(t.ink, img[100, 0])
        assertEquals(t.signal, img[344, 1])
        assertEquals(t.lineStrong, img[600, 0])
        // Marks (20 px at y 10): done filled ink, current outlined signal, todo outlined line-strong.
        assertEquals(t.ink, img[3, 13])
        assertEquals(t.signal, img[244, 15])
        assertEquals(t.surface, img[247, 13])
        assertEquals(t.lineStrong, img[488, 15])
    }
}
