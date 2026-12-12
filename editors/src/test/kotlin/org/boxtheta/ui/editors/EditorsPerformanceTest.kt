package org.boxtheta.ui.editors

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import org.boxtheta.ui.testkit.BtSceneRoot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A rough frame-time measurement, as GraphPerformanceTest: a 4 MB hex editor and a 10,000 × 20 table editor in a
 * 1280×800 view at 2x, rendered offscreen (Skia raster, CPU) while keys are typed and the wheel scrolls. Prints the
 * median and 95th percentile per phase and writes them to `build/test-renders/editors-performance.txt`. The
 * assertion is a loose guard: under 50 ms at the median.
 */
// Key events are made with the compose-ui factory the desktop window uses (internal API, tests only).
@OptIn(ExperimentalComposeUiApi::class, androidx.compose.ui.InternalComposeUiApi::class)
class EditorsPerformanceTest {
    private val scale = 2
    private val w = 1280
    private val h = 800

    private fun keyPress(key: Key, char: Char = '\u0000'): KeyEvent = KeyEvent(key, KeyEventType.KeyDown, codePoint = char.code)

    private fun keyRelease(key: Key, char: Char = '\u0000'): KeyEvent = KeyEvent(key, KeyEventType.KeyUp, codePoint = char.code)

    private fun digitKey(d: Char): Key = if (d.isDigit()) keyOf(d) else keyOf(d.lowercaseChar())

    private class Frames(val scene: ImageComposeScene) {
        var t = 0L
        fun frame(): Long {
            val start = System.nanoTime()
            t += 16_000_000L
            val image = scene.render(t)
            val elapsed = System.nanoTime() - start
            image.close()
            return elapsed
        }
    }

    private fun click(scene: ImageComposeScene, at: Offset) {
        scene.sendPointerEvent(PointerEventType.Move, at)
        scene.sendPointerEvent(PointerEventType.Press, at, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
    }

    private fun scroll(scene: ImageComposeScene, at: Offset, dy: Float) {
        scene.sendPointerEvent(PointerEventType.Scroll, at, scrollDelta = Offset(0f, dy))
    }

    private fun hex(): Map<String, List<Long>> {
        val size = 4 * 1024 * 1024
        val state = HexEditorState(HexBytes.of(ByteArray(size) { (it * 31).toByte() }))
        val scene = ImageComposeScene(w * scale, h * scale, Density(scale.toFloat())) {
            BtSceneRoot(dark = false) { HexEditor(state, Modifier.fillMaxSize()) }
        }
        try {
            val f = Frames(scene)
            repeat(30) { f.frame() }
            val body = Offset(300f * scale, 300f * scale)
            click(scene, body)
            f.frame()
            // Go to the middle of the bytes.
            state.view.moveTo(size / 2)
            repeat(5) { f.frame() }
            val results = linkedMapOf<String, List<Long>>()
            val digits = "0123456789ABCDEF"
            results["type (overwrite)"] = (0 until 240).map { i ->
                val d = digits[i % 16]
                scene.sendKeyEvent(keyPress(digitKey(d), d.lowercaseChar()))
                scene.sendKeyEvent(keyRelease(digitKey(d), d.lowercaseChar()))
                f.frame()
            }
            assertEquals(120, state.changedCount)
            scene.sendKeyEvent(keyPress(Key.Insert))
            f.frame()
            results["type (insert)"] = (0 until 240).map { i ->
                val d = digits[i % 16]
                scene.sendKeyEvent(keyPress(digitKey(d), d.lowercaseChar()))
                scene.sendKeyEvent(keyRelease(digitKey(d), d.lowercaseChar()))
                f.frame()
            }
            assertEquals(size + 120, state.bytes.size)
            results["wheel scroll"] = (0 until 240).map { i ->
                scroll(scene, body, if ((i / 60) % 2 == 0) 6f else -6f)
                f.frame()
            }
            results["page down (keys)"] = (0 until 120).map {
                scene.sendKeyEvent(keyPress(Key.PageDown))
                scene.sendKeyEvent(keyRelease(Key.PageDown))
                f.frame()
            }
            return results
        } finally {
            scene.close()
        }
    }

    private fun table(): Map<String, List<Long>> {
        val cols = List(20) { c ->
            when (c % 4) {
                1 -> TableColumn("c$c", "Num $c", TableColumnType.Number("0", "1000000", 3))
                2 -> TableColumn("c$c", "Mode $c", TableColumnType.Choice(listOf("auto", "manual", "off")))
                3 -> TableColumn("c$c", "On $c", TableColumnType.Boolean)
                else -> TableColumn("c$c", "Name $c")
            }
        }
        val rows = List(10_000) { r -> List(20) { c -> when (c % 4) { 1 -> "${r * 7 % 1000}.5"; 2 -> "auto"; 3 -> if (r % 2 == 0) "true" else "false"; else -> "row $r col $c" } } }
        val state = TableEditorState(Table(cols, rows))
        val scene = ImageComposeScene(w * scale, h * scale, Density(scale.toFloat())) {
            BtSceneRoot(dark = false) { TableEditor(state, Modifier.fillMaxSize()) }
        }
        try {
            val f = Frames(scene)
            repeat(30) { f.frame() }
            val at = Offset(400f * scale, 300f * scale)
            click(scene, at)
            repeat(5) { f.frame() }
            val results = linkedMapOf<String, List<Long>>()
            // Type a character (starts editing), then Enter (commits, moves down): one cell per two frames.
            results["type + Enter per cell"] = (0 until 240).map { i ->
                if (i % 2 == 0) {
                    scene.sendKeyEvent(keyPress(Key.X, 'x'))
                    scene.sendKeyEvent(keyRelease(Key.X, 'x'))
                } else {
                    scene.sendKeyEvent(keyPress(Key.Enter))
                    scene.sendKeyEvent(keyRelease(Key.Enter))
                }
                f.frame()
            }
            assertTrue(state.history.undoCount >= 100, "typed cells: ${state.history.undoCount}")
            results["arrow keys"] = (0 until 240).map { i ->
                val code = if ((i / 20) % 2 == 0) Key.DirectionRight else Key.DirectionDown
                scene.sendKeyEvent(keyPress(code))
                scene.sendKeyEvent(keyRelease(code))
                f.frame()
            }
            results["wheel scroll"] = (0 until 240).map { i ->
                scroll(scene, at, if ((i / 60) % 2 == 0) 6f else -6f)
                f.frame()
            }
            return results
        } finally {
            scene.close()
        }
    }

    @Test fun typingAndScrollingStaySmooth() {
        val report = StringBuilder("Editors, 1280x800 at 2x, CPU raster (ImageComposeScene); frame times in ms\n")
        val medians = ArrayList<Pair<String, Double>>()
        for ((title, results) in listOf("HexEditor, 4 MB (4,194,304 bytes)" to hex(), "TableEditor, 10,000 rows x 20 columns" to table())) {
            report.append("\n$title\n")
            for ((name, ns) in results) {
                val sorted = ns.sorted()
                val median = sorted[sorted.size / 2] / 1e6
                val p95 = sorted[(sorted.size * 95) / 100] / 1e6
                val line = String.format(java.util.Locale.ROOT, "  %-24s median %6.2f   p95 %6.2f", name, median, p95)
                report.append(line).append('\n')
                medians += "$title: $line" to median
            }
        }
        println(report)
        scratch("editors-performance.txt").writeText(report.toString())
        for ((line, median) in medians) assertTrue(median < 50.0, line)
    }
}
