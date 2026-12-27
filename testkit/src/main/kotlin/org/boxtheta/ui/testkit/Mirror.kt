package org.boxtheta.ui.testkit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.boxtheta.ui.components.primitives.ProbeBox
import org.boxtheta.ui.theme.BtThemeValues
import org.boxtheta.ui.theme.LocalBt
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** What of a box is not the mirror image of the left-to-right layout. */
public enum class MirrorFaultKind {
    /** The box stands elsewhere, or has another size. */
    Place,
    /** What the box draws itself (a line, an edge, a mark; not its text) is on the wrong side of it. */
    Drawing,
    /** The box is there in one direction only, so the two pictures do not show the same thing. */
    Missing,
}

/**
 * One box that is not mirrored: its class and index, the class of the box around it (null: the page) and the classes
 * of all the boxes around it, and in words what was found.
 */
public class MirrorFault(
    public val kind: MirrorFaultKind,
    public val box: String,
    public val index: Int,
    public val parent: String?,
    public val around: Set<String>,
    public val words: String,
)

/**
 * Compares a picture laid out right to left with the same content laid out left to right.
 *
 * Places: a box must stand as far from the right edge of the box around it (the smallest probe box that holds it) as
 * it stands from the left edge left to right. So a box is reported where the fault is, and not once more for
 * everything inside it or after it.
 *
 * Drawing: every pixel belongs to the box that is composed last of those that hold it (the innermost one, or a layer
 * above), and the pixels of a box must be its own pixels left to right, mirrored in the box. The pictures must be
 * rendered without text, which is never its own mirror image.
 */
public class MirrorComparison(public val ltr: BtPicture, public val rtl: BtPicture) {
    private val rtlBoxes = rtl.boxes.associateBy { it.cls to it.index }
    private val parents: List<Int> = ltr.boxes.indices.map(::parentOf)

    /** What is not mirrored. */
    public val faults: List<MirrorFault> by lazy(LazyThreadSafetyMode.NONE, ::find)

    private fun find(): List<MirrorFault> {
        val places = ltr.boxes.indices.mapNotNull(::placeFault)
        val keys = ltr.boxes.mapTo(HashSet()) { it.cls to it.index }
        val extra = rtl.boxes.filter { (it.cls to it.index) !in keys }.map {
            MirrorFault(MirrorFaultKind.Missing, it.cls, it.index, null, emptySet(), "is there right to left only, at x ${it.x.words()}, y ${it.y.words()}")
        }
        return places.map { it.second } + extra + drawingFaults(places.mapTo(HashSet()) { parents[it.first] })
    }

    /** The smallest box that holds box [i], or −1 for the page. */
    private fun parentOf(i: Int): Int {
        val b = ltr.boxes[i]
        var best = -1
        ltr.boxes.forEachIndexed { k, p ->
            val holds = p.x <= b.x + SLACK && p.y <= b.y + SLACK && p.x + p.w >= b.x + b.w - SLACK && p.y + p.h >= b.y + b.h - SLACK
            // Of two boxes of one size the outer one was composed first.
            val outer = p.w * p.h > b.w * b.h || (p.w * p.h == b.w * b.h && k < i)
            if (k != i && holds && outer && (best < 0 || p.w * p.h <= ltr.boxes[best].let { it.w * it.h })) best = k
        }
        return best
    }

    private fun around(i: Int): Set<String> = generateSequence(parents[i].takeIf { it >= 0 }) { k -> parents[k].takeIf { it >= 0 } }
        .mapTo(LinkedHashSet()) { ltr.boxes[it].cls }

    private fun fault(kind: MirrorFaultKind, i: Int, words: String) =
        MirrorFault(kind, ltr.boxes[i].cls, ltr.boxes[i].index, parents[i].takeIf { it >= 0 }?.let { ltr.boxes[it].cls }, around(i), words)

    private fun placeFault(i: Int): Pair<Int, MirrorFault>? {
        val l = ltr.boxes[i]
        val r = rtlBoxes[l.cls to l.index]
            ?: return i to fault(MirrorFaultKind.Missing, i, "is there left to right only, at x ${l.x.words()}, y ${l.y.words()}")
        val parent = parents[i].takeIf { it >= 0 }?.let { ltr.boxes[it] }
        val parentRtl = parent?.let { rtlBoxes[it.cls to it.index] }
        val expected = if (parent == null || parentRtl == null) ltr.width - l.x - l.w else parentRtl.x + parentRtl.w - (l.x - parent.x) - l.w
        val near = abs(r.x - expected) <= TOLERANCE && abs(r.y - l.y) <= TOLERANCE && abs(r.w - l.w) <= TOLERANCE && abs(r.h - l.h) <= TOLERANCE
        if (near) return null
        val size = if (abs(r.w - l.w) <= TOLERANCE && abs(r.h - l.h) <= TOLERANCE) "" else ", ${r.w.words()} x ${r.h.words()} instead of ${l.w.words()} x ${l.h.words()}"
        val row = if (abs(r.y - l.y) <= TOLERANCE) "" else ", at y ${r.y.words()} instead of ${l.y.words()}"
        return i to fault(
            MirrorFaultKind.Place, i,
            "stands at x ${r.x.words()} and should stand at x ${expected.words()}$row$size (${l.w.words()} x ${l.h.words()} at y ${l.y.words()}; left to right at x ${l.x.words()})",
        )
    }

    /**
     * Boxes whose own pixels are not mirrored; those that hold a box in a wrong place ([skip]) are left out, for they
     * show its shadow or focus ring there.
     */
    private fun drawingFaults(skip: Set<Int>): List<MirrorFault> {
        val owners = owners(ltr.width, ltr.height, ltr.boxes)
        val ownersRtl = owners(rtl.width, rtl.height, ltr.boxes.map { rtlBoxes[it.cls to it.index] })
        val page = ProbeBox("", 0, 0f, 0f, ltr.width.toFloat(), ltr.height.toFloat())
        val areas = HashMap<Int, IntArray>() // left, top, right, bottom and the number of pixels that differ, by box
        val height = min(ltr.height, rtl.height)
        for (y in 0 until height) for (x in 0 until ltr.width) {
            val at = y * ltr.width + x
            val owner = owners[at]
            if (owner in skip) continue
            val l = if (owner < 0) page else ltr.boxes[owner]
            val r = if (owner < 0) page else rtlBoxes[l.cls to l.index] ?: continue
            val mx = (r.x + r.w).roundToInt() - 1 - (x - l.x.roundToInt())
            val my = y + (r.y - l.y).roundToInt()
            if (mx < 1 || mx >= rtl.width - 1 || my < 0 || my >= rtl.height || x < 1 || x >= ltr.width - 1) continue
            val mirrored = my * rtl.width + mx
            if (ownersRtl[mirrored] != owner || ltr.pixels[at] == rtl.pixels[mirrored]) continue
            if (within(ltr.pixels[at], rtl.pixels, mirrored) && within(rtl.pixels[mirrored], ltr.pixels, at)) continue
            val a = areas.getOrPut(owner) { intArrayOf(x, y, x, y, 0) }
            a[0] = min(a[0], x); a[1] = min(a[1], y); a[2] = max(a[2], x); a[3] = max(a[3], y); a[4]++
        }
        return areas.filterValues { it[4] >= LEAST_PIXELS }.map { (owner, a) ->
            val l = if (owner < 0) page else ltr.boxes[owner]
            val words = "draws something that is not mirrored: left to right it is ${a[2] - a[0] + 1} x ${a[3] - a[1] + 1} at x ${a[0]}, y ${a[1]}, " +
                "that is ${a[0] - l.x.roundToInt()} from the left of the box (${l.w.words()} x ${l.h.words()} at x ${l.x.words()}, y ${l.y.words()}), " +
                "and right to left it is not as far from the right"
            if (owner < 0) MirrorFault(MirrorFaultKind.Drawing, PAGE, 0, null, emptySet(), words) else fault(MirrorFaultKind.Drawing, owner, words)
        }
    }

    /** For every pixel the last composed box that holds it, −1 where there is none. */
    private fun owners(width: Int, height: Int, boxes: List<ProbeBox?>): IntArray {
        val out = IntArray(width * height) { -1 }
        boxes.forEachIndexed { i, b ->
            if (b == null) return@forEachIndexed
            val left = b.x.roundToInt().coerceIn(0, width)
            val right = (b.x + b.w).roundToInt().coerceIn(left, width)
            for (y in b.y.roundToInt().coerceIn(0, height) until (b.y + b.h).roundToInt().coerceIn(0, height)) out.fill(i, y * width + left, y * width + right)
        }
        return out
    }

    /** Whether [color] lies between the pixel [at] in [pixels] and its two neighbours: a box may start within a pixel. */
    private fun within(color: Int, pixels: IntArray, at: Int): Boolean {
        for (shift in 0..16 step 8) {
            val c = color shr shift and 0xFF
            val a = pixels[at - 1] shr shift and 0xFF
            val b = pixels[at] shr shift and 0xFF
            val d = pixels[at + 1] shr shift and 0xFF
            if (c < min(a, min(b, d)) - COLOR_SLACK || c > max(a, max(b, d)) + COLOR_SLACK) return false
        }
        return true
    }

    private fun Float.words(): String = if (abs(this - roundToInt()) < 0.05f) roundToInt().toString() else "%.1f".format(java.util.Locale.ROOT, this)

    public companion object {
        /** The [MirrorFault.box] of what is drawn outside every probe box. */
        public const val PAGE: String = "the page itself"
        /** How far a box may stand from its mirrored place, in dp: rounding, since the pictures are at 1x. */
        private const val TOLERANCE = 1f
        private const val SLACK = 0.5f
        private const val COLOR_SLACK = 6
        /** Fewer differing pixels in a box than this are rounding at a corner; the shortest line there is has more. */
        private const val LEAST_PIXELS = 8
    }
}

/**
 * [content] rendered left to right and right to left in a window [widthDp] wide (and [heightDp] high, or as high as it
 * is), without its text, for [MirrorComparison]. [inputs] as in [BtRenderer.picture].
 */
@OptIn(ExperimentalCoroutinesApi::class)
public fun mirrorComparison(
    widthDp: Int,
    heightDp: Int? = null,
    inputs: List<BtSceneInput> = emptyList(),
    content: @Composable () -> Unit,
): MirrorComparison {
    // The test dispatcher's clock stands still, so that what is loaded after a while is loading in both pictures.
    fun picture(direction: LayoutDirection) =
        BtRenderer.picture(widthDp, direction, heightDp, inputs = inputs, context = UnconfinedTestDispatcher()) { WithoutText(content) }
    return MirrorComparison(picture(LayoutDirection.Ltr), picture(LayoutDirection.Rtl))
}

/** The theme with text styles that take their room and draw nothing: a dash with one stroke, long past. */
@Composable
private fun WithoutText(content: @Composable () -> Unit) {
    val bt = LocalBt.current
    val nothing = Stroke(1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.001f, 1e6f), 1f))
    val type = bt.type.map { _, style -> style.copy(drawStyle = nothing) }
    CompositionLocalProvider(LocalBt provides BtThemeValues(bt.colors, bt.shadows, type, bt.reducedMotion), content = content)
}
