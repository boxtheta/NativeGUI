package org.boxtheta.ui.testkit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import org.boxtheta.ui.components.primitives.LocalProbeRecorder
import org.boxtheta.ui.components.primitives.ProbeBox
import org.boxtheta.ui.components.primitives.ProbeRecorder
import org.boxtheta.ui.theme.LocalBtFrozenAnimations
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.ImageInfo
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.CoroutineContext
import kotlin.math.ceil
import kotlin.math.max

/** One headless render: the PNG, its size in dp (= CSS px), the scale, and the probe boxes in dp. */
public class BtRender(
    public val png: ByteArray,
    public val widthDp: Int,
    public val heightDp: Int,
    public val scale: Int,
    public val boxes: List<ProbeBox>,
)

/**
 * One headless render as pixels, for tests that compare pictures: at 1x, so a pixel is a dp. [pixels] holds
 * [width] × [height] colours (0xAARRGGBB) row by row, [boxes] the probe boxes.
 */
public class BtPicture(
    public val width: Int,
    public val height: Int,
    public val pixels: IntArray,
    public val boxes: List<ProbeBox>,
)

/**
 * Renders composables offscreen with [ImageComposeScene] (a Skia raster surface: no window, no compositor).
 * Infinite animations are frozen at t = 0 ([LocalBtFrozenAnimations]); transitions are run to their end by
 * driving the scene's clock, so forced hover/focus states show their final colours.
 */
public object BtRenderer {
    private const val FRAME_NANOS = 16_000_000L
    private const val FRAMES = 40 // 640 ms of frame time: every transition (≤ duration-base, 160 ms) has ended
    private const val INPUT_FRAME = 4 // inputs go in once layout has settled, leaving 36 frames (576 ms) for what they start
    private const val FLOATING_MARGIN_DP = 16 // reference/capture.mjs MEASURE: an element sticking out of the body adds 16 px

    /**
     * Renders [content] at [widthDp] wide in the [dark] or light theme at [scale] (1 or 2) device pixels per dp,
     * with the [reducedMotion] preference. The height is [heightDp] if given (the reference's fixed-height
     * captures), else measured as the reference harness does: the content's height or, when a floating layer
     * (a probed popup such as an open menu) reaches below it, that layer's bottom + 16 px; at most [maxHeightDp].
     * [inputs] are sent once the scene has settled, before the transitions run to their end.
     */
    public fun render(
        widthDp: Int,
        dark: Boolean,
        scale: Int,
        reducedMotion: Boolean = false,
        maxHeightDp: Int = 5000,
        heightDp: Int? = null,
        inputs: List<BtSceneInput> = emptyList(),
        content: @Composable () -> Unit,
    ): BtRender {
        require(scale >= 1) { "scale must be at least 1" }
        val height = heightDp ?: run {
            var measuredPx = 0
            val probes = ProbeRecorder()
            var floating = emptyList<ProbeBox>()
            runScene(widthDp, maxHeightDp, scale, probes, inputs, beforeClose = { floating = probes.boxes() }) {
                Root(dark, reducedMotion, widthDp, Modifier.onSizeChanged { measuredPx = it.height }, content)
            }
            val contentDp = measuredPx / scale.toDouble()
            val bottom = floating.maxOfOrNull { (it.y + it.h).toDouble() } ?: 0.0
            val h = if (bottom > contentDp) bottom + FLOATING_MARGIN_DP else contentDp
            ceil(h).toInt()
        }.coerceIn(1, maxHeightDp)
        val recorder = ProbeRecorder()
        var boxes: List<ProbeBox> = emptyList()
        val png = runScene(widthDp, height, scale, recorder, inputs, beforeClose = { boxes = recorder.boxes() }) {
            Root(dark, reducedMotion, widthDp, Modifier, content)
        }
        return BtRender(png, widthDp, height, scale, boxes)
    }

    /**
     * Renders [content] at 1x in the light theme and in [direction], as pixels: a faster way than [render] for a test
     * that goes over many contents. The picture is [heightDp] tall or, without one, as tall as the content or the
     * lowest probed layer, at most [maxHeightDp]. The clock runs in few long steps, which end every transition;
     * coroutines are on [context], so that a test can keep a `delay` from passing. [inputs] are sent as in [render]; in
     * a right-to-left render a [BtSceneInput.Drag] is mirrored in its node, so that it takes hold of the same thing.
     */
    @OptIn(ExperimentalComposeUiApi::class)
    public fun picture(
        widthDp: Int,
        direction: LayoutDirection,
        heightDp: Int? = null,
        maxHeightDp: Int = 5000,
        inputs: List<BtSceneInput> = emptyList(),
        context: CoroutineContext = Dispatchers.Unconfined,
        content: @Composable () -> Unit,
    ): BtPicture {
        val sceneHeight = heightDp ?: maxHeightDp
        val recorder = ProbeRecorder()
        var contentHeight = 0
        val scene = ImageComposeScene(widthDp, sceneHeight, Density(1f), context) {
            CompositionLocalProvider(
                LocalBtFrozenAnimations provides true, LocalProbeRecorder provides recorder, LocalLayoutDirection provides direction,
            ) {
                Root(false, false, widthDp, Modifier.onSizeChanged { contentHeight = it.height }, content)
            }
        }
        try {
            var t = 0L
            repeat(PICTURE_SETTLE_FRAMES) {
                scene.render(t).close()
                t += FRAME_NANOS
            }
            inputs.forEach { send(scene, it, 1f, direction) }
            repeat(PICTURE_FRAMES) {
                scene.render(t).close()
                t += PICTURE_FRAME_NANOS
            }
            val image = scene.render(t)
            try {
                val boxes = recorder.boxes()
                val lowest = boxes.maxOfOrNull { (it.y + it.h).toDouble() } ?: 0.0
                val height = heightDp ?: ceil(max(contentHeight.toDouble(), lowest)).toInt().coerceIn(1, sceneHeight)
                val pixels = Bitmap().use { bitmap ->
                    bitmap.allocPixels(ImageInfo(widthDp, height, ColorType.BGRA_8888, ColorAlphaType.PREMUL))
                    check(image.readPixels(bitmap)) { "the picture could not be read" }
                    val bytes = checkNotNull(bitmap.readPixels()) { "the picture could not be read" }
                    IntArray(widthDp * height).also { ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(it) }
                }
                return BtPicture(widthDp, height, pixels, boxes)
            } finally {
                image.close()
            }
        } finally {
            scene.close()
        }
    }

    /** [picture]'s frames before the inputs, then after them, 100 ms apart. */
    private const val PICTURE_SETTLE_FRAMES = 4
    private const val PICTURE_FRAMES = 7
    private const val PICTURE_FRAME_NANOS = 100_000_000L

    @Composable
    private fun Root(dark: Boolean, reducedMotion: Boolean, widthDp: Int, measure: Modifier, content: @Composable () -> Unit) {
        BtSceneRoot(dark, reducedMotion, Modifier.fillMaxSize()) {
            Box(Modifier.width(widthDp.dp).wrapContentHeight().then(measure)) { content() }
        }
    }

    private fun runScene(
        widthDp: Int,
        heightDp: Int,
        scale: Int,
        recorder: ProbeRecorder?,
        inputs: List<BtSceneInput>,
        beforeClose: () -> Unit = {},
        content: @Composable () -> Unit,
    ): ByteArray {
        val scene = ImageComposeScene(widthDp * scale, heightDp * scale, Density(scale.toFloat())) {
            CompositionLocalProvider(LocalBtFrozenAnimations provides true, LocalProbeRecorder provides recorder) { content() }
        }
        try {
            var t = 0L
            repeat(FRAMES) { frame ->
                if (frame == INPUT_FRAME) inputs.forEach { send(scene, it, scale.toFloat(), LayoutDirection.Ltr) }
                // Every frame is a native image the size of the scene (80 MB at 2000×10000). Waiting for the
                // garbage collector to free them exhausts memory on Windows, which does not overcommit.
                scene.render(t).close()
                t += FRAME_NANOS
            }
            val image = scene.render(t)
            beforeClose() // disposing the composition unregisters the probes
            try {
                val data = image.encodeToData(EncodedImageFormat.PNG) ?: error("PNG encoding failed")
                try { return data.bytes } finally { data.close() }
            } finally {
                image.close()
            }
        } finally {
            scene.close()
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun send(scene: ImageComposeScene, input: BtSceneInput, density: Float, direction: LayoutDirection) {
        when (input) {
            is BtSceneInput.Click -> {
                val tagged = scene.semanticsOwners.firstNotNullOfOrNull { it.unmergedRootSemanticsNode.findTagged(input.testTag) }
                    ?: error("render input: no node tagged ${input.testTag}")
                val node = if (input.name == null) tagged else tagged.findNamed(input.name) ?: error("render input: no node named ${input.name} in ${input.testTag}")
                val p = node.boundsInWindow.center
                scene.sendPointerEvent(PointerEventType.Move, p)
                scene.sendPointerEvent(PointerEventType.Press, p, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, p, buttons = PointerButtons(), button = PointerButton.Primary)
            }
            is BtSceneInput.Drag -> {
                val node = scene.semanticsOwners.firstNotNullOfOrNull { it.unmergedRootSemanticsNode.findTagged(input.testTag) }
                    ?: error("render input: no node tagged ${input.testTag}")
                val bounds = node.boundsInWindow
                fun at(p: Offset): Offset {
                    val x = p.x * density
                    return Offset(if (direction == LayoutDirection.Rtl) bounds.right - x else bounds.left + x, bounds.top + p.y * density)
                }
                val from = at(input.from)
                val to = at(input.to)
                val held = PointerButtons(isPrimaryPressed = true)
                scene.sendPointerEvent(PointerEventType.Move, from)
                scene.sendPointerEvent(PointerEventType.Press, from, buttons = held, button = PointerButton.Primary)
                for (i in 1..DRAG_STEPS) scene.sendPointerEvent(PointerEventType.Move, from + (to - from) * (i / DRAG_STEPS.toFloat()), buttons = held)
                if (input.release) scene.sendPointerEvent(PointerEventType.Release, to, buttons = PointerButtons(), button = PointerButton.Primary)
            }
        }
    }

    /** Pointer moves a [BtSceneInput.Drag] is split into. */
    private const val DRAG_STEPS = 8

    private fun SemanticsNode.findTagged(tag: String): SemanticsNode? {
        if (config.getOrNull(SemanticsProperties.TestTag) == tag) return this
        return children.firstNotNullOfOrNull { it.findTagged(tag) }
    }

    private fun SemanticsNode.findNamed(name: String): SemanticsNode? {
        if (config.getOrNull(SemanticsProperties.ContentDescription)?.contains(name) == true) return this
        return children.firstNotNullOfOrNull { it.findNamed(name) }
    }
}

/** Input a headless render sends to its scene (see [BtRenderer.render]). */
public sealed interface BtSceneInput {
    /**
     * A primary-button mouse click at the centre of the node tagged [testTag] (`Modifier.testTag`), or with
     * [name], of the node inside it whose content description is [name] (e.g. an on-screen keyboard key).
     */
    public data class Click(val testTag: String, val name: String? = null) : BtSceneInput

    /**
     * A primary-button drag inside the node tagged [testTag], from [from] to [to] (dp from the node's top-left
     * corner). With [release] false the button stays down, so the capture shows the drag in progress.
     */
    public data class Drag(val testTag: String, val from: Offset, val to: Offset, val release: Boolean = false) : BtSceneInput
}
