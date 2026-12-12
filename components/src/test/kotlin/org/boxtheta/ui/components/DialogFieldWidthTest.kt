package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtText
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

/** `Dialog(fieldMaxWidth = …)` (library extension): the cap of the fields in a dialog's body. */
@OptIn(ExperimentalTestApi::class)
class DialogFieldWidthTest {
    @Test fun fieldsKeepTheFormCapByDefaultAndSpanTheBodyWithoutIt() = runComposeUiTest {
        setBtContent {
            Column {
                Dialog("Default", inline = true) {
                    TextField("Name", Modifier.fillMaxWidth().testTag("capped"))
                }
                Dialog("Uncapped", inline = true, fieldMaxWidth = Dp.Unspecified) {
                    Column {
                        TextField("Name", Modifier.fillMaxWidth().testTag("wide"))
                        BtText("x", Modifier.fillMaxWidth().testTag("body"))
                    }
                }
            }
        }
        waitForIdle()
        assertEquals(320f, onNodeWithTag("capped").fetchSemanticsNode().boundsInRoot.width, 0.5f)
        // The 520 px dialog's body less space-6 on each side.
        val body = onNodeWithTag("body").fetchSemanticsNode().boundsInRoot.width
        assertEquals(472f, body, 0.5f)
        assertEquals(body, onNodeWithTag("wide").fetchSemanticsNode().boundsInRoot.width, 0.5f)
    }

    @Test fun theDefaultDrawsAsBefore() {
        for (dark in listOf(false, true)) for (scale in listOf(1, 2)) {
            val plain = BtRenderer.render(600, dark, scale) { Dialog("T", inline = true) { TextField("Name", Modifier.fillMaxWidth()) } }
            val same = BtRenderer.render(600, dark, scale) {
                Dialog("T", inline = true, fieldMaxWidth = org.boxtheta.ui.components.primitives.LocalFieldMaxWidth.current) { TextField("Name", Modifier.fillMaxWidth()) }
            }
            assertContentEquals(plain.png, same.png)
        }
    }
}
