package org.boxtheta.ui.charts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtSceneRoot
import org.boxtheta.ui.theme.Bt
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import kotlin.random.Random

/** Made-up data in the shape of the real thing: a program file of 16 MB, and the tables of an engine's control unit. */
internal object ChartFixtures {
    const val BLOCK = 4096
    const val BLOCKS = 4096
    const val FILE = (BLOCK * BLOCKS).toDouble()

    private class Part(val until: Int, val entropy: Float, val noise: Float, val kinds: List<Float>)

    /** Code, texts, an encrypted part, tables, and an empty end. */
    private val parts = listOf(
        Part(90, .35f, .2f, listOf(55f, 12f, 15f, 15f, 3f)),
        Part(1500, .78f, .05f, listOf(18f, 17f, 29f, 30f, 6f)),
        Part(1900, .6f, .06f, listOf(12f, 4f, 78f, 5f, 1f)),
        Part(2700, .993f, .003f, listOf(.4f, 12.5f, 37f, 49.7f, .4f)),
        Part(3600, .45f, .25f, listOf(48f, 20f, 10f, 14f, 8f)),
        Part(4096, .02f, .02f, listOf(97f, 1f, 1f, .5f, .5f)),
    )

    val entropy: FloatArray by lazy {
        val r = Random(7)
        FloatArray(BLOCKS) { i -> parts.first { i < it.until }.let { it.entropy + (r.nextFloat() - .5f) * 2 * it.noise }.coerceIn(0f, 1f) }
    }

    val kinds: List<ChartSeries> by lazy {
        val r = Random(11)
        val each = List(5) { FloatArray(BLOCKS) }
        for (i in 0 until BLOCKS) {
            val part = parts.first { i < it.until }
            val raw = part.kinds.map { it * (1 + (r.nextFloat() - .5f) * part.noise * 4) }
            raw.forEachIndexed { k, v -> each[k][i] = v * 100 / raw.sum() }
        }
        listOf("00", "Control", "Text", "80–FE", "FF").mapIndexed { k, n -> ChartSeries.even(n, each[k], step = BLOCK.toDouble()) }
    }

    val entropySeries: ChartSeries by lazy { ChartSeries.even("Entropy", entropy, step = BLOCK.toDouble()) }

    val findings = listOf(
        ChartFinding(90.0 * BLOCK, "Large entropy rise"),
        ChartFinding(1900.0 * BLOCK, "High entropy, 3.1 MB", to = 2700.0 * BLOCK),
        ChartFinding(3600.0 * BLOCK, "Large entropy drop"),
    )

    val rpm = doubleArrayOf(600.0, 800.0, 1000.0, 1500.0, 2000.0, 2500.0, 3000.0, 3500.0, 4000.0, 4500.0, 5000.0, 5500.0, 6000.0, 6500.0)
    val curves = listOf(
        ChartSeries.table("Full load", rpm, doubleArrayOf(8.0, 9.5, 11.0, 14.0, 17.5, 20.0, 22.0, 24.0, 25.5, 27.0, 28.0, 28.5, 28.0, 26.5)),
        ChartSeries.table("Part load", rpm, doubleArrayOf(12.0, 15.0, 19.0, 26.0, 31.0, 34.5, 36.5, 38.0, 39.0, 39.5, 39.5, 39.0, 38.0, 36.5)),
        ChartSeries.table("Overrun", rpm, doubleArrayOf(6.0, 8.0, 10.0, 16.0, 22.0, 27.0, 31.0, 34.0, 36.0, 37.5, 38.5, 39.0, 39.0, 38.5)),
    )
    val speed = ChartAxis.linear(title = "Engine speed", unit = "rpm")
    val advance = ChartAxis.linear(unit = "°")

    val byteCounts: LongArray by lazy {
        val r = Random(3)
        LongArray(256) { b ->
            val base = when (b) {
                0 -> 6_200_000.0
                255 -> 610_000.0
                in 'a'.code..'z'.code -> 90_000.0
                in 32..126 -> 30_000.0
                in 1..31 -> 21_000.0
                else -> 14_000.0
            }
            (base * (0.6 + 0.8 * r.nextDouble())).toLong()
        }
    }

    val loads = listOf("10", "20", "30", "40", "50", "60", "70", "80", "90", "100")
    val speeds = rpm.map { it.toInt().toString() }
    val map: DoubleArray by lazy { DoubleArray(loads.size * speeds.size) { i -> val load = i / speeds.size; val s = i % speeds.size; 10 + 30 * (1 - kotlin.math.exp(-s / 5.0)) - load * 1.6 } }

    fun scratch(name: String): File = File(System.getProperty("boxtheta.scratch"), name).also { it.parentFile.mkdirs() }
}

/** The ground a chart stands on in the pictures. */
@Composable
internal fun Ground(width: Dp, height: Dp, content: @Composable () -> Unit) {
    Box(Modifier.background(Bt.colors.surface).padding(16.dp).size(width, height)) { content() }
}

/** A chart in a test, with the tag `chart`, in a size of its own. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.setChart(dark: Boolean = false, width: Dp = 640.dp, height: Dp = 320.dp, content: @Composable (Modifier) -> Unit) {
    setContent { BtSceneRoot(dark, reducedMotion = true) { Ground(width, height) { content(Modifier.testTag("chart").size(width, height)) } } }
}

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.save(name: String) {
    val image = Image.makeFromBitmap(onRoot().captureToImage().asSkiaBitmap())
    ChartFixtures.scratch("$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
}

/** Draws [content] in both themes at 2x, with the pointer at [pointer], into build/test-renders. */
@OptIn(ExperimentalTestApi::class)
internal fun shot(name: String, width: Dp, height: Dp, pointer: Offset? = null, content: @Composable (Modifier) -> Unit) {
    for (dark in listOf(false, true)) runSkikoComposeUiTest(Size((width.value + 32) * 2, (height.value + 32) * 2), Density(2f)) {
        setChart(dark, width, height, content)
        if (pointer != null) onNodeWithTag("chart").performMouseInput { moveTo(pointer * 2f) }
        waitForIdle()
        save("$name-${if (dark) "dark" else "light"}")
    }
}
