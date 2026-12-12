package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class BadgeTest {
    @Test fun labelIsReadAfterTheCount() = runComposeUiTest {
        setBtContent { Badge("2", Modifier.testTag("b"), tone = BadgeTone.Signal, label = "changes") }
        onNodeWithTag("b").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.Text, listOf(AnnotatedString("2"), AnnotatedString("changes"))),
        )
    }

    @Test fun squareAtLeast18AndPaddedAroundLongerText() = runComposeUiTest {
        setBtContent {
            Column {
                Badge("2", Modifier.testTag("one"))
                Badge("14", Modifier.testTag("two"))
                Badge("12 / 64", Modifier.testTag("seven"))
            }
        }
        onNodeWithTag("one").assertHeightIsEqualTo(18.dp).assertWidthIsEqualTo(18.dp)
        onNodeWithTag("two").assertHeightIsEqualTo(18.dp).assertWidthIsEqualTo(23.dp) // 2 × 5 + 13.2 (browser 23.2)
        onNodeWithTag("seven").assertWidthIsEqualTo(56.dp) // 2 × 5 + 46.2 (browser 56.2)
    }

    @Test fun tonesUseTheirGrounds() = runComposeUiTest {
        setBtContent(dark = true) {
            Column {
                Badge("88", Modifier.testTag("n"))
                Badge("88", Modifier.testTag("s"), tone = BadgeTone.Signal)
            }
        }
        val dark = BtColorTokens.dark
        assertEquals(dark.surfaceSunken, onNodeWithTag("n").captureToImage().toPixelMap()[1, 9])
        assertEquals(dark.signalSoft, onNodeWithTag("s").captureToImage().toPixelMap()[1, 9])
    }
}
