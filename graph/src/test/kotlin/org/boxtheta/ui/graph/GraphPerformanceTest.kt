package org.boxtheta.ui.graph

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import org.boxtheta.ui.testkit.BtSceneRoot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A rough frame-time measurement: graphs of 200, 1,000 and 5,000 nodes (about 1.5 wires per node) in a 1280×800
 * view at 2x, rendered offscreen (Skia raster, CPU) while they pan, zoom and drag a node, at 100 % and zoomed out
 * to 25 % (the level of detail). Prints the median and 95th percentile per phase and writes them to
 * `build/test-renders/performance.txt`. The assertion is loose (it is a guard, not a benchmark): a CPU raster
 * frame on a laptop must stay under 50 ms at the median.
 */
@OptIn(ExperimentalComposeUiApi::class)
class GraphPerformanceTest {
    private val schema = GraphFixtures.schema()

    /**
     * [n] nodes on a grid 2:1 wide: every fifth column Constants (a field each), the rest Adds. Each Add takes
     * the node on its left into "a", and the node up-left into "b" until there are 1.5 wires per node.
     */
    private fun bigGraph(n: Int): Graph {
        val cols = kotlin.math.sqrt(n * 2.0).toInt()
        val rows = (n + cols - 1) / cols
        fun id(r: Int, c: Int) = "n${r}_$c"
        fun isConstant(c: Int) = c % 5 == 0
        val nodes = ArrayList<GraphNode>(n)
        for (i in 0 until n) {
            val r = i / cols
            val c = i % cols
            nodes += schema.newNode(if (isConstant(c)) "constant" else "add", id(r, c), GraphPoint(c * 280f, r * 200f))
        }
        val have = nodes.mapTo(HashSet()) { it.id }
        fun out(r: Int, c: Int) = PortRef(id(r, c), if (isConstant(c)) "value" else "result")
        val wires = ArrayList<GraphConnection>()
        val target = n * 3 / 2
        for (r in 0 until rows) for (c in 1 until cols) {
            if (!isConstant(c) && id(r, c) in have) wires += GraphConnection("a${r}_$c", out(r, c - 1), PortRef(id(r, c), "a"))
        }
        loop@ for (r in 1 until rows) for (c in 1 until cols) {
            if (wires.size >= target) break@loop
            if (!isConstant(c) && id(r, c) in have) wires += GraphConnection("b${r}_$c", out(r - 1, c - 1), PortRef(id(r, c), "b"))
        }
        return Graph(nodes, wires)
    }

    @Test fun panZoomAndDragStaySmooth() {
        val report = StringBuilder("GraphEditor, 1280x800 at 2x, CPU raster (ImageComposeScene); frame times in ms\n")
        val medians = ArrayList<Pair<String, Double>>()
        for (n in listOf(200, 1000, 5000)) {
            val graph = bigGraph(n)
            assertEquals(n, graph.nodes.size)
            report.append("\n${graph.nodes.size} nodes / ${graph.connections.size} wires\n")
            for ((name, ns) in measure(graph)) {
                val sorted = ns.sorted()
                val median = sorted[sorted.size / 2] / 1e6
                val p95 = sorted[(sorted.size * 95) / 100] / 1e6
                val line = String.format(java.util.Locale.ROOT, "  %-28s median %6.2f   p95 %6.2f", name, median, p95)
                report.append(line).append('\n')
                medians += "$n: $line" to median
            }
        }
        println(report)
        GraphFixtures.scratch("performance.txt").apply { parentFile.mkdirs() }.writeText(report.toString())
        for ((line, median) in medians) assertTrue(median < 50.0, line)
    }

    private fun measure(graph: Graph): Map<String, List<Long>> {
        val state = GraphEditorState(graph, schema)
        val scale = 2
        val w = 1280
        val h = 800
        val scene = ImageComposeScene(w * scale, h * scale, Density(scale.toFloat())) {
            BtSceneRoot(dark = false) { GraphEditor(state, Modifier.fillMaxSize(), snapToGrid = false) }
        }
        try {
            var t = 0L
            fun frame(): Long {
                val start = System.nanoTime()
                t += 16_000_000L
                val image = scene.render(t)
                val elapsed = System.nanoTime() - start
                image.close() // a native image per frame: not left to the garbage collector (outside the timing)
                return elapsed
            }
            repeat(30) { frame() } // warm-up: JIT, first composition, fonts

            val results = linkedMapOf<String, List<Long>>()
            results["pan (100 %)"] = (0 until 120).map {
                state.viewport.panBy(Offset(-12f, -5f))
                frame()
            }
            // Zooms out past the level-of-detail threshold and back, twice.
            results["zoom (100 % to 40 %)"] = (0 until 120).map { i ->
                state.viewport.zoomBy(if ((i / 30) % 2 == 0) 0.97f else 1.03f, Offset(640f, 400f))
                frame()
            }

            fun drag(name: String, zoom: Float) {
                state.viewport.zoomTo(zoom)
                state.viewport.pan = Offset(40f, 40f)
                repeat(5) { frame() }
                val node = state.graph.node("n1_1")!!
                val target = node.position.let { state.viewport.worldToView(Offset(it.x + 60f, it.y + 12f)) * scale.toFloat() }
                scene.sendPointerEvent(PointerEventType.Move, target)
                scene.sendPointerEvent(PointerEventType.Press, target, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
                results[name] = (1..120).map { i ->
                    scene.sendPointerEvent(PointerEventType.Move, target + Offset(i * 3f, i * 2f), buttons = PointerButtons(isPrimaryPressed = true))
                    frame()
                }
                scene.sendPointerEvent(PointerEventType.Release, target + Offset(360f, 240f), button = PointerButton.Primary)
                frame()
            }
            drag("drag (100 %)", 1f)
            drag("drag (25 %, drawn)", GraphEditorSpec.ZOOM_MIN)
            assertEquals(1, state.graph.nodes.count { it.position != graph.node(it.id)!!.position }, "the drags moved one node")
            assertEquals(2, state.history.undoCount)
            results["pan (25 %, drawn)"] = (0 until 120).map {
                state.viewport.panBy(Offset(-4f, -2f))
                frame()
            }
            return results
        } finally {
            scene.close()
        }
    }
}
