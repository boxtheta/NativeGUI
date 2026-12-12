package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.LocalBtTextStyle
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class KbdTest {
    @Test fun combinationReadsTheKeysButNotThePlus() = runComposeUiTest {
        setBtContent { Kbd(listOf("Shift", "Esc"), Modifier.testTag("k")) }
        onNodeWithTag("k").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.Text, listOf(AnnotatedString("Shift"), AnnotatedString("Esc"))),
        )
    }

    @Test fun keyCapFollowsBundleCss() = runComposeUiTest {
        setBtContent { Kbd("F2", Modifier.testTag("k")) }
        // 11px/16px mono: 16 + 1 + 2 (heavier bottom border) tall; 2 × 6.6 + 2 × 5 padding + 2 × 1 border wide.
        onNodeWithTag("k").assertHeightIsEqualTo(19.dp).assertWidthIsEqualTo(25.dp)
    }

    @Test fun plusTakesTheSurroundingLineHeight() = runComposeUiTest {
        setBtContent {
            Column {
                Kbd(listOf("Ctrl", "Enter"), Modifier.testTag("default"))
                CompositionLocalProvider(LocalBtTextStyle provides TextStyle(fontSize = 14.sp, lineHeight = 28.sp)) {
                    Kbd(listOf("Ctrl", "Enter"), Modifier.testTag("p28"))
                }
            }
        }
        onNodeWithTag("default").assertHeightIsEqualTo(26.dp) // body line height
        // round(26.4) + 12 + 3 + round(6.6) + 3 + 33 + 12 = 96 (browser 96.02)
        onNodeWithTag("p28").assertHeightIsEqualTo(28.dp).assertWidthIsEqualTo(96.dp)
    }
}
