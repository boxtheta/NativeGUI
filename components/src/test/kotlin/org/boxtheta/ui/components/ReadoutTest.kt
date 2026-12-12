package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class ReadoutTest {
    @Test fun tileHeightMatchesTheBrowser() = runComposeUiTest {
        setBtContent {
            Column {
                Readout("Fmax, post-route", "452.3", Modifier.testTag("full").width(312.dp), unit = "MHz", state = Status.Nominal, live = true, detail = "target 450.0")
                Readout("Seed", "42", Modifier.testTag("bare").width(312.dp))
            }
        }
        // 1 + 16 + head 24 (pill) + 8 + value line 37 + 8 + detail 16 + 16 + 1 = 127. The value line is 37, not 32:
        // the 14px unit's own 32px line box sits lower than the 28px value's, as in CSS.
        onNodeWithTag("full").assertHeightIsEqualTo(127.dp)
        // 1 + 16 + label 16 + 8 + 32 + 16 + 1.
        onNodeWithTag("bare").assertHeightIsEqualTo(90.dp)
    }

    @Test fun readsAsOneTileWithStateAndUnit() = runComposeUiTest {
        setBtContent { Readout("LUT utilization", "71.5", Modifier.testTag("r"), unit = "%", state = Status.Caution, detail = "budget 75.0 %") }
        onNodeWithTag("r").assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.Text,
                listOf("LUT utilization", "Caution", "71.5", "%", "budget 75.0 %").map { AnnotatedString(it) },
            ),
        )
    }
}
