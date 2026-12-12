package org.boxtheta.ui.testkit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import org.boxtheta.ui.components.primitives.LocalProbeRecorder
import org.boxtheta.ui.components.primitives.ProbeBox
import org.boxtheta.ui.components.primitives.ProbeRecorder
import org.boxtheta.ui.theme.LocalBtFrozenAnimations
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File

/**
 * The pixels (ARGB) of one headless render, [width] × [height] device pixels, and the [btProbe][org.boxtheta.ui.components.primitives.btProbe]
 * boxes recorded in it (in dp of the content's density, relative to the scene; empty unless asked for).
 */
public class BtPixels(public val width: Int, public val height: Int, public val argb: IntArray, public val boxes: List<ProbeBox> = emptyList()) {
    /** The colour at ([x], [y]). */
    public operator fun get(x: Int, y: Int): Int = argb[y * width + x]

    /** How many pixels differ from [other] (same size). */
    public fun diff(other: BtPixels): Int {
        require(width == other.width && height == other.height) { "sizes differ" }
        return argb.indices.count { argb[it] != other.argb[it] }
    }

    /** The bounding box (x0, y0, x1, y1, inclusive) of the pixels that differ from [other], or null. */
    public fun diffBounds(other: BtPixels): IntArray? {
        var x0 = Int.MAX_VALUE; var y0 = Int.MAX_VALUE; var x1 = -1; var y1 = -1
        for (y in 0 until height) for (x in 0 until width) {
            if (this[x, y] != other[x, y]) {
                if (x < x0) x0 = x
                if (y < y0) y0 = y
                if (x > x1) x1 = x
                if (y > y1) y1 = y
            }
        }
        return if (x1 < 0) null else intArrayOf(x0, y0, x1, y1)
    }
}

/**
 * Renders [content] headlessly (an [ImageComposeScene] of [widthPx] × [heightPx] device pixels, light theme, frozen
 * infinite animations) for density changes made in place: the content gets `LocalDensity` [densities]`[0]`, and after
 * each frame batch the next density, as when a window moves between displays of different scales. Returns the last
 * frame. With one density it is a fresh composition at that density, the reference a switched render must equal.
 * [steps] run after the density changes, each followed by a frame batch (state changes made in one snapshot, as one
 * recomposition sees them). With [probes] the result carries the probe boxes. [savePng] writes the frame there (a
 * scratch path under `build/`), for a failing test to show.
 */
public fun renderAtDensities(
    widthPx: Int,
    heightPx: Int,
    densities: List<Float>,
    dark: Boolean = false,
    savePng: File? = null,
    probes: Boolean = false,
    steps: List<() -> Unit> = emptyList(),
    content: @Composable () -> Unit,
): BtPixels {
    require(densities.isNotEmpty()) { "at least one density" }
    val density = mutableStateOf(densities[0])
    val recorder = if (probes) ProbeRecorder() else null
    val scene = ImageComposeScene(widthPx, heightPx, Density(1f)) {
        CompositionLocalProvider(LocalBtFrozenAnimations provides true, LocalProbeRecorder provides recorder) {
            BtSceneRoot(dark) {
                CompositionLocalProvider(LocalDensity provides Density(density.value)) { content() }
            }
        }
    }
    try {
        var t = 0L
        fun frames(n: Int) = repeat(n) { scene.render(t).close(); t += FRAME_NANOS }
        frames(SETTLE_FRAMES)
        densities.drop(1).forEach { d ->
            density.value = d
            frames(SETTLE_FRAMES)
        }
        steps.forEach { step ->
            step()
            frames(SETTLE_FRAMES)
        }
        val image = scene.render(t)
        val boxes = recorder?.boxes().orEmpty()
        try {
            savePng?.let { f ->
                f.parentFile?.mkdirs()
                image.encodeToData(EncodedImageFormat.PNG)?.let { data -> try { f.writeBytes(data.bytes) } finally { data.close() } }
            }
            return image.pixels(boxes)
        } finally {
            image.close()
        }
    } finally {
        scene.close()
    }
}

private fun Image.pixels(boxes: List<ProbeBox>): BtPixels {
    val bmp = Bitmap.makeFromImage(this)
    try {
        val out = IntArray(bmp.width * bmp.height)
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) out[y * bmp.width + x] = bmp.getColor(x, y)
        return BtPixels(bmp.width, bmp.height, out, boxes)
    } finally {
        bmp.close()
    }
}

private const val FRAME_NANOS = 16_000_000L
private const val SETTLE_FRAMES = 40 // every transition (≤ 160 ms) has ended
