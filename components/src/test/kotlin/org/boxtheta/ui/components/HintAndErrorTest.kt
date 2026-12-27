package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.ProbeBox
import org.boxtheta.ui.testkit.BtPixels
import org.boxtheta.ui.testkit.renderAtDensities
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

/** A field's hint beside its error, in every field: the hint stays as and where it is, and the error comes under it. */
@OptIn(ExperimentalTestApi::class)
class HintAndErrorTest {
    private val width = Modifier.width(200.dp)

    private val fields: Map<String, @Composable (hint: String?, error: String?) -> Unit> = mapOf(
        "TextField" to { h, e -> TextField("Value", width, hint = h, error = e) },
        "SearchField" to { h, e -> SearchField("Value", width, hint = h, error = e) },
        "NumberField" to { h, e -> NumberField("Value", width, hint = h, error = e) },
        "Textarea" to { h, e -> Textarea("Value", width, hint = h, error = e) },
        "Select" to { h, e -> Select("Value", listOf("a", "b"), width, hint = h, error = e) },
        "Combobox" to { h, e -> Combobox("Value", listOf("a", "b"), width, hint = h, error = e) },
        "Slider" to { h, e -> Slider("Value", width, hint = h, error = e) },
    )

    /** Two lines at 200 dp. */
    private val hint = "Between 100 and 600, as the board's clock allows it."
    private val error = "Out of range."

    private fun render(scale: Int, content: @Composable () -> Unit): BtPixels =
        renderAtDensities(240 * scale, 260 * scale, listOf(scale.toFloat()), probes = true) { content() }

    private fun BtPixels.texts(): List<ProbeBox> = boxes.filter { it.cls == "bt-field-desc" }

    /** The pixels of [box] of a render at [scale]. */
    private fun BtPixels.cut(box: ProbeBox, scale: Int): List<Int> {
        val xs = (box.x * scale).toInt() until ((box.x + box.w) * scale).toInt()
        val ys = (box.y * scale).toInt() until ((box.y + box.h) * scale).toInt()
        return ys.flatMap { y -> xs.map { x -> argb[y * width + x] } }
    }

    @Test fun theErrorComesUnderAHintThatStaysAsItIs() {
        for ((name, field) in fields) for (scale in listOf(1, 2)) {
            val at = "$name @${scale}x"
            val hinted = render(scale) { field(hint, null) }
            val both = render(scale) { field(hint, error) }
            assertEquals(1, hinted.texts().size, "$at: a hint alone")
            val (first, second) = both.texts().also { assertEquals(2, it.size, "$at: hint and error") }
            assertEquals(hinted.texts().single(), first, "$at: the hint has not moved")
            assertContentEquals(hinted.cut(first, scale), both.cut(first, scale), "$at: the hint looks as before")
            assertEquals(first.y + first.h + 6, second.y, 0.01f, "$at: the error comes 6 px under it, as the hint under the box")
            // The error looks as it does alone.
            val alone = render(scale) { field(null, error) }.let { it.cut(it.texts().single(), scale) }
            assertContentEquals(alone, both.cut(second, scale), "$at: the error")
        }
    }

    @Test fun bothAreReadOutAndTheErrorStaysAPropertyOfTheField() {
        for ((name, field) in fields) runComposeUiTest {
            setBtContent { Box { field(hint, error) } }
            onNode(hasText(hint)).assertExists("$name: the hint")
            onNode(hasText("■ $error")).assertExists("$name: the error")
            onNode(SemanticsMatcher.expectValue(SemanticsProperties.Error, error)).assertExists("$name: the error of the control")
        }
    }

    @Test fun theOnScreenKeyboardShowsOneOfThemSoThatItsKeysStayPut() {
        fun keys(value: Double) = renderAtDensities(400, 700, listOf(1f), probes = true) {
            Box { NumericKeypadPanel(value, {}, {}, options = NumericEntryOptions(min = 100.0, max = 600.0)) }
        }
        val valid = keys(450.0)
        val invalid = keys(650.0)
        assertEquals(1, valid.texts().size)
        assertEquals(1, invalid.texts().size)
        assertEquals(valid.boxes.single { it.cls == "bt-osk-panel" }, invalid.boxes.single { it.cls == "bt-osk-panel" })
    }
}
