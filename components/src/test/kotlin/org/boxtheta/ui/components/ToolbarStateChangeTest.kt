package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import org.boxtheta.ui.components.primitives.LocalProbeRecorder
import org.boxtheta.ui.components.primitives.ProbeRecorder
import org.boxtheta.ui.testkit.BtPixels
import org.boxtheta.ui.testkit.BtSceneRoot
import org.boxtheta.ui.testkit.renderAtDensities
import org.boxtheta.ui.theme.LocalBtFrozenAnimations
import java.io.File
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * A Toolbar's controls redraw after a change made in place. The Toolbar reads a field's box top (an alignment line);
 * reading it from a control without one left that control's own modifiers placed as before (Compose lays the
 * control's children out inside the query and marks it laid out): a button's label kept the padding of the old
 * density, and a button enabled in the same recomposition as a weighted field's new value kept its 40 % alpha.
 */
class ToolbarStateChangeTest {
    private val dir = File("build/toolbar-state")

    /** The leftmost and rightmost columns (px) with ink (a dark pixel) inside probe box [cls] #[index]. */
    private fun BtPixels.inkColumns(cls: String, index: Int, density: Float): Pair<Int, Int> {
        val b = boxes.first { it.cls == cls && it.index == index }
        val x0 = (b.x * density).roundToInt() + 2
        val x1 = ((b.x + b.w) * density).roundToInt() - 3
        val y0 = (b.y * density).roundToInt() + 2
        val y1 = ((b.y + b.h) * density).roundToInt() - 3
        var left = Int.MAX_VALUE
        var right = -1
        for (y in y0..y1) for (x in x0..x1) {
            val c = this[x, y]
            val lum = ((c shr 16) and 0xff) + ((c shr 8) and 0xff) + (c and 0xff)
            if (lum < 3 * 110) {
                if (x < left) left = x
                if (x > right) right = x
            }
        }
        return (left - (b.x * density).roundToInt()) to (((b.x + b.w) * density).roundToInt() - 1 - right)
    }

    @Composable
    private fun InAndOut() {
        Column {
            // The same label inside and outside, so their ink can be compared to the pixel.
            Toolbar("t") { Button("Apply", {}) }
            Button("Apply", {})
        }
    }

    @Test fun aButtonsLabelKeepsItsPaddingAfterADensityChange() {
        for ((from, to) in listOf(2f to 1f, 1f to 2f)) {
            val switched = renderAtDensities(1200, 400, listOf(from, to), probes = true, savePng = File(dir, "label-${from}to$to.png")) { InAndOut() }
            val fresh = renderAtDensities(1200, 400, listOf(to), probes = true) { InAndOut() }
            val inside = switched.inkColumns("bt-btn", 0, to)
            val outside = switched.inkColumns("bt-btn", 1, to)
            // The label's ink is as far in from both edges as in the same button outside the Toolbar: not shifted
            // by the old density's padding, not cut at the right edge.
            assertEquals(outside, inside, "${from}x → ${to}x: label ink inset (left, right) in the Toolbar button vs outside")
            assertEquals(fresh.inkColumns("bt-btn", 0, to), inside, "${from}x → ${to}x: label ink inset vs a fresh render")
            assertEquals(0, switched.diff(fresh), "${from}x → ${to}x: whole render vs a fresh render")
        }
    }

    @Composable
    private fun RenameDelete(on: MutableState<Boolean>, text: MutableState<String>) {
        Toolbar("t", verticalAlignment = Alignment.Bottom) {
            TextField("Address", Modifier.weight(1f), value = text.value, onChange = {})
            Button("Rename", {}, enabled = on.value)
            Button("Delete", {}, variant = ButtonVariant.Danger, enabled = on.value)
        }
    }

    /** The colour of probe box [cls] #[index] at ([dx], half height) in px from its left edge. */
    private fun BtPixels.at(cls: String, index: Int, dx: Int): Int {
        val b = boxes.first { it.cls == cls && it.index == index }
        return this[b.x.roundToInt() + dx, (b.y + b.h / 2).roundToInt()]
    }

    @Test fun buttonsEnabledWithAFieldsNewValueDrawEnabled() {
        val on = mutableStateOf(false)
        val text = mutableStateOf("")
        val switched = renderAtDensities(600, 120, listOf(1f), probes = true, savePng = File(dir, "enable.png"), steps = listOf({ on.value = true; text.value = "hw" })) {
            RenameDelete(on, text)
        }
        val enabled = renderAtDensities(600, 120, listOf(1f), probes = true) { RenameDelete(mutableStateOf(true), mutableStateOf("hw")) }
        val disabled = renderAtDensities(600, 120, listOf(1f), probes = true) { RenameDelete(mutableStateOf(false), mutableStateOf("hw")) }
        // Delete's ground (inside the 1 px border) and Rename's border, enabled and not dimmed.
        assertEquals(enabled.at("bt-btn", 1, 4), switched.at("bt-btn", 1, 4), "Delete's ground")
        assertNotEquals(disabled.at("bt-btn", 1, 4), switched.at("bt-btn", 1, 4), "Delete's ground differs from the disabled one")
        assertEquals(enabled.at("bt-btn", 0, 0), switched.at("bt-btn", 0, 0), "Rename's border")
        assertEquals(0, switched.diff(enabled), "whole render vs a fresh enabled render")
    }

    @Test fun otherControlsAndFieldsFollowTheSameChange() {
        // A field (whose box top the Toolbar reads), a Slider (a field frame without a box) and an IconButton, all
        // enabled together with the weighted field's new value.
        @Composable
        fun Content(on: MutableState<Boolean>, text: MutableState<String>) {
            Toolbar("t", verticalAlignment = Alignment.Bottom) {
                TextField("Address", Modifier.weight(1f), value = text.value, onChange = {})
                TextField("Length", value = "16", enabled = on.value)
                Slider("Zoom", value = 40.0, enabled = on.value)
                IconButton("Close", {}, variant = ButtonVariant.Secondary, enabled = on.value) { org.boxtheta.ui.theme.BtText("×") }
            }
        }
        val on = mutableStateOf(false)
        val text = mutableStateOf("")
        val switched = renderAtDensities(900, 120, listOf(1f), savePng = File(dir, "others.png"), steps = listOf({ on.value = true; text.value = "hw" })) {
            Content(on, text)
        }
        val fresh = renderAtDensities(900, 120, listOf(1f)) { Content(mutableStateOf(true), mutableStateOf("hw")) }
        assertEquals(0, switched.diff(fresh), "differing px in ${switched.diffBounds(fresh)?.joinToString()}")
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun aButtonEnabledWithAFieldsNewValueTakesClicks() {
        val on = mutableStateOf(false)
        val text = mutableStateOf("")
        var clicks = 0
        val probes = ProbeRecorder()
        val scene = ImageComposeScene(600, 120, Density(1f)) {
            CompositionLocalProvider(LocalBtFrozenAnimations provides true, LocalProbeRecorder provides probes) {
                BtSceneRoot(dark = false) {
                    Toolbar("t", verticalAlignment = Alignment.Bottom) {
                        TextField("Address", Modifier.weight(1f), value = text.value, onChange = {})
                        Button("Rename", { clicks++ }, enabled = on.value)
                    }
                }
            }
        }
        try {
            var t = 0L
            fun frames(n: Int) = repeat(n) { scene.render(t).close(); t += 16_000_000L }
            frames(5)
            on.value = true
            text.value = "hw"
            frames(10)
            val b = probes.boxes().first { it.cls == "bt-btn" }
            val p = Offset(b.x + b.w / 2, b.y + b.h / 2)
            scene.sendPointerEvent(PointerEventType.Move, p)
            scene.sendPointerEvent(PointerEventType.Press, p, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, p, buttons = PointerButtons(), button = PointerButton.Primary)
            frames(2)
            assertEquals(1, clicks)
            assertTrue(b.w > 0)
        } finally {
            scene.close()
        }
    }
}
