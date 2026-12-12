package org.boxtheta.ui.components

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.ProbeBox
import org.boxtheta.ui.testkit.BtPixels
import org.boxtheta.ui.testkit.renderAtDensities
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** FieldRow (library extension): controls lined up on their fields' boxes, whatever labels, hints and errors. */
class FieldRowTest {
    private fun render(widthDp: Int = 700, scale: Int = 1, content: @Composable () -> Unit): BtPixels =
        renderAtDensities(widthDp * scale, 300 * scale, listOf(scale.toFloat()), probes = true) { content() }

    private fun BtPixels.all(cls: String): List<ProbeBox> = boxes.filter { it.cls == cls }
    private fun BtPixels.one(cls: String, i: Int = 0): ProbeBox = all(cls)[i]

    @Test fun aButtonIsLevelWithTheFieldsBoxWithOrWithoutLabelHintAndError() {
        val variants: List<Pair<String, @Composable () -> Unit>> = listOf(
            "label" to { TextField("File") },
            "label + hint" to { TextField("File", hint = "A .bin or .hex image") },
            "label + error" to { TextField("File", error = "No such file") },
            "no label + error" to { Select("File", listOf("a.bin", "b.bin"), hideLabel = true, error = "No such file") },
            "no label" to { SearchField("File", hideLabel = true) },
        )
        for (scale in listOf(1, 2)) for ((name, field) in variants) {
            val r = render(scale = scale) { FieldRow { field(); Button("Browse…", {}) } }
            val box = r.one("bt-field-box")
            val btn = r.one("bt-btn")
            assertEquals(box.y, btn.y, 0.01f, "$name @${scale}x: button top vs field box top")
            assertEquals(box.h, btn.h, 0.01f, "$name @${scale}x: a md button is as tall as the box")
            assertEquals(box.x + box.w + 8f, btn.x, 0.51f, "$name @${scale}x: space-2 between them")
        }
    }

    @Test fun boxesOfFieldsWithDifferentLabelsAndHintsShareOneLine() {
        val r = render {
            FieldRow {
                TextField("Name", hint = "Shown in the list")
                Select("Kind", listOf("Value", "Key"), hideLabel = true)
                TextField("Data", error = "Must be an even number of hex digits; spaces are ignored, 0x is optional", maxWidth = 180.dp)
                Button("Add", {}, variant = ButtonVariant.Primary)
                Switch("Live", checked = true)
            }
        }
        val boxes = r.all("bt-field-box")
        assertEquals(3, boxes.size)
        assertTrue(boxes.all { abs(it.y - boxes[0].y) < 0.01f }, "box tops: ${boxes.map { it.y }}")
        assertTrue(boxes[0].y > 0f, "below the labels")
        assertEquals(boxes[0].y, r.one("bt-btn").y, 0.01f)
        // The error wraps under its 180 dp field onto more lines than the hint: the row is as tall as it.
        val descs = r.all("bt-field-desc")
        assertTrue(descs[1].h > descs[0].h, "the error is taller than the hint: ${descs.map { it.h }}")
        // A control shorter than the box is centred on it.
        val sw = r.boxes.first { it.cls == "bt-switch" }
        assertEquals(boxes[0].y + boxes[0].h / 2, sw.y + sw.h / 2, 1f, "the Switch is centred on the band")
    }

    @Test fun weightTakesTheFreeWidth() {
        val r = render(widthDp = 700) {
            FieldRow(Modifier.width(600.dp)) {
                TextField("File", Modifier.weight(1f), maxWidth = Dp.Unspecified)
                Button("Browse…", {})
            }
        }
        val field = r.one("bt-field")
        val btn = r.one("bt-btn")
        assertEquals(600f, btn.x + btn.w, 0.51f, "the button ends at the row's end")
        assertEquals(btn.x - 8f, field.x + field.w, 0.51f)
    }

    @Test fun withoutFieldsTheControlsAreCentred() {
        val r = render { FieldRow { Button("Large", {}, size = ButtonSize.Lg); Button("Small", {}, size = ButtonSize.Sm) } }
        val (lg, sm) = r.all("bt-btn")
        assertEquals(lg.y + lg.h / 2, sm.y + sm.h / 2, 0.51f)
    }

    /** The Toolbar's fault (ToolbarStateChangeTest) does not occur here: a button enabled with a field's new value redraws. */
    @Test fun aButtonEnabledWithAFieldsNewValueDrawsEnabled() {
        @Composable
        fun Content(on: MutableState<Boolean>, text: MutableState<String>) {
            FieldRow(Modifier.width(600.dp)) {
                TextField("Address", Modifier.weight(1f), value = text.value, hint = "Hex", maxWidth = Dp.Unspecified)
                Button("Rename", {}, enabled = on.value)
                IconButton("Delete", {}, variant = ButtonVariant.Danger, enabled = on.value) { org.boxtheta.ui.theme.BtText("×") }
            }
        }
        for ((from, to) in listOf(2f to 1f, 1f to 2f)) {
            val on = mutableStateOf(false)
            val text = mutableStateOf("")
            val switched = renderAtDensities(1400, 300, listOf(from, to), steps = listOf({ on.value = true; text.value = "hw" })) { Content(on, text) }
            val fresh = renderAtDensities(1400, 300, listOf(to)) { Content(mutableStateOf(true), mutableStateOf("hw")) }
            assertEquals(0, switched.diff(fresh), "${from}x → ${to}x")
        }
    }
}
