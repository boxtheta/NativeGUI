package org.boxtheta.ui.components

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.LocalProbeRecorder
import org.boxtheta.ui.components.primitives.ProbeRecorder
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.components.ButtonSize
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

/** Toolbar `verticalAlignment` (library extension). */
@OptIn(ExperimentalTestApi::class)
class ToolbarAlignmentTest {
    @Test fun theDefaultIsUnchanged() {
        for (dark in listOf(false, true)) for (scale in listOf(1, 2)) {
            val plain = BtRenderer.render(600, dark, scale) {
                Toolbar("T") { TextField("Name"); Button("Add", {}) }
            }
            val centred = BtRenderer.render(600, dark, scale) {
                Toolbar("T", verticalAlignment = Alignment.CenterVertically) { TextField("Name"); Button("Add", {}) }
            }
            assertContentEquals(plain.png, centred.png)
        }
    }

    @Test fun bottomPutsAButtonLevelWithALabelledFieldsBox() = runComposeUiTest {
        val probes = ProbeRecorder()
        setBtContent {
            CompositionLocalProvider(LocalProbeRecorder provides probes) {
                Toolbar("New value", Modifier.width(600.dp).testTag("bar"), verticalAlignment = Alignment.Bottom) {
                    TextField("Name", Modifier.width(240.dp))
                    Button("Add", {}, Modifier.testTag("add"))
                }
            }
        }
        waitForIdle()
        val box = probes.boxes().single { it.cls == "bt-field-box" }
        val add = onNodeWithTag("add").getBoundsInRoot()
        assertEquals(box.y + box.h, add.bottom.value, 0.01f)
        assertEquals(box.y, add.top.value, 0.01f) // both control-md tall: the same level
        // Bottom of the row: 8 px padding and the 1 px rule below.
        assertEquals(onNodeWithTag("bar").getBoundsInRoot().bottom.value - 9f, add.bottom.value, 0.01f)
    }

    @Test fun bottomCentresAShortControlOnTheButtonsMiddleLine() = runComposeUiTest {
        setBtContent {
            Toolbar("New value", Modifier.width(800.dp), verticalAlignment = Alignment.Bottom) {
                TextField("Name", Modifier.width(240.dp))
                Button("Add", {}, Modifier.testTag("add"))
                Switch("Hex", Modifier.testTag("switch"))
                Button("Small", {}, Modifier.testTag("sm"), size = ButtonSize.Sm)
            }
        }
        waitForIdle()
        val add = onNodeWithTag("add").getBoundsInRoot()
        val mid = (add.top.value + add.bottom.value) / 2
        for (tag in listOf("switch", "sm")) {
            val b = onNodeWithTag(tag).getBoundsInRoot()
            assertEquals(mid, (b.top.value + b.bottom.value) / 2, 0.51f, tag)
        }
    }

    @Test fun anItemsOwnAlignmentWinsAndControlCenterCentresOnTheControlBand() = runComposeUiTest {
        setBtContent {
            Toolbar("T", Modifier.width(800.dp).testTag("bar"), verticalAlignment = Alignment.Bottom) {
                TextField("Name", Modifier.width(240.dp).testTag("field"))
                Button("Add", {}, Modifier.testTag("add"))
                Switch("Low", Modifier.align(Alignment.Bottom).testTag("low"))
                Switch("Top", Modifier.align(Alignment.Top).testTag("top"))
                Button("Mid", {}, Modifier.align(ControlCenter).testTag("mid"), size = ButtonSize.Sm)
            }
        }
        waitForIdle()
        val add = onNodeWithTag("add").getBoundsInRoot()
        val field = onNodeWithTag("field").getBoundsInRoot()
        assertEquals(add.bottom.value, onNodeWithTag("low").getBoundsInRoot().bottom.value, 0.01f)
        assertEquals(field.top.value, onNodeWithTag("top").getBoundsInRoot().top.value, 0.01f)
        val mid = onNodeWithTag("mid").getBoundsInRoot()
        assertEquals((add.top.value + add.bottom.value) / 2, (mid.top.value + mid.bottom.value) / 2, 0.51f)
    }

    @Test fun aWeightedFieldTakesTheWidthTheOtherControlsLeave() = runComposeUiTest {
        setBtContent {
            Toolbar("Values", Modifier.width(900.dp).testTag("bar")) {
                Button("New", {}, Modifier.testTag("new"))
                SearchField("Filter", Modifier.weight(1f).testTag("filter"), hideLabel = true, maxWidth = 320.dp)
                Button("Delete", {}, Modifier.testTag("delete"))
            }
        }
        waitForIdle()
        val bar = onNodeWithTag("bar").getBoundsInRoot()
        val new = onNodeWithTag("new").getBoundsInRoot()
        val filter = onNodeWithTag("filter").getBoundsInRoot()
        val delete = onNodeWithTag("delete").getBoundsInRoot()
        // space-4 padding at both ends and space-2 gaps: the field fills the rest, past its own 320 dp cap.
        assertEquals(bar.right.value - 16f, delete.right.value, 0.5f)
        assertEquals(new.right.value + 8f, filter.left.value, 0.5f)
        assertEquals(delete.left.value - 8f, filter.right.value, 0.5f)
        assert((filter.right.value - filter.left.value) > 320f)
    }

    @Test fun weightedControlsAndSpacersShareTheFreeWidthByWeight() = runComposeUiTest {
        setBtContent {
            Toolbar("T", Modifier.width(632.dp)) {
                Button("X", {}, Modifier.weight(1f).testTag("a"))
                Spacer()
                Button("X", {}, Modifier.weight(2f).testTag("b"))
            }
        }
        waitForIdle()
        val a = onNodeWithTag("a").getBoundsInRoot()
        val b = onNodeWithTag("b").getBoundsInRoot()
        // 600 dp inside the padding: two equal buttons, two gaps, and the free width split 1 : 1 : 2 between the
        // first button, the spacer and the second button.
        val spacer = b.left.value - a.right.value - 16f
        assertEquals(600f, (a.right.value - a.left.value) + (b.right.value - b.left.value) + spacer + 16f, 0.5f)
        assertEquals(spacer, (b.right.value - b.left.value) - (a.right.value - a.left.value), 1f)
        assert(spacer > 100f)
    }

    @Test fun withoutWeightsOrAlignmentsTheToolbarDrawsAsBefore() {
        for (dark in listOf(false, true)) for (scale in listOf(1, 2)) {
            val bottom = BtRenderer.render(600, dark, scale) {
                Toolbar("T", verticalAlignment = Alignment.Bottom) { TextField("Name"); Button("Add", {}); Spacer(); Button("B", {}) }
            }
            val sameLevel = BtRenderer.render(600, dark, scale) {
                Toolbar("T", verticalAlignment = Alignment.Bottom) {
                    TextField("Name"); Button("Add", {}, Modifier.align(Alignment.Bottom)); Spacer(); Button("B", {}, Modifier.align(Alignment.Bottom))
                }
            }
            assertContentEquals(bottom.png, sameLevel.png)
        }
    }
}
