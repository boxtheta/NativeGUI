package org.boxtheta.ui.gallery

import androidx.compose.runtime.Composable
import org.boxtheta.ui.testkit.BtSceneInput
import org.boxtheta.ui.testkit.MirrorComparison
import org.boxtheta.ui.testkit.MirrorFault
import org.boxtheta.ui.testkit.MirrorFaultKind
import org.boxtheta.ui.testkit.mirrorComparison
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertTrue

/** What of a box is kept as it is left to right. */
private enum class Kept {
    /** What the box holds and draws; the box itself must be in its mirrored place. */
    Inside,

    /** Where the box stands in the box around it; what is in it must be mirrored. */
    Place,
}

/**
 * Something that is right not to be mirrored, and [why]: [what] of the boxes of class [box] on every page, or on [page]
 * alone; without a [box] the whole [page].
 */
private class NotMirrored(val why: String, val box: String?, val what: Kept, val page: String?) {
    fun covers(f: MirrorFault, page: String): Boolean = (this.page == null || this.page == page) && when {
        box == null -> true
        what == Kept.Place -> f.box == box && f.kind == MirrorFaultKind.Place
        else -> box in f.around || (f.box == box && f.kind == MirrorFaultKind.Drawing)
    }

    override fun toString(): String = listOfNotNull(box?.let { "$it ($what)" }, page?.let { "page $it" }).joinToString(" on ") + ": $why"
}

private fun inside(vararg boxes: String, pages: List<String?> = listOf(null), why: String) = pages.flatMap { p -> boxes.map { NotMirrored(why, it, Kept.Inside, p) } }
private fun placeOf(vararg boxes: String, pages: List<String?> = listOf(null), why: String) = pages.flatMap { p -> boxes.map { NotMirrored(why, it, Kept.Place, p) } }
private fun pages(vararg pages: String, why: String) = pages.map { NotMirrored(why, null, Kept.Inside, it) }

/**
 * What is right not to be mirrored in a right-to-left layout. Everything else on the gallery's pages is compared. An
 * entry that covers nothing any more makes the test fail, so that the list stays as short as it can be.
 */
private val notMirrored: List<NotMirrored> = listOf(
    // Values: numbers, units, code and keys run from left to right in any language.
    inside("bt-num", why = "a numeric column is aligned to the right, its header too, so that the decimals line up"),
    inside("bt-readout-value", "bt-slider-value", why = "72 °C: the unit follows its number to the right"),
    inside("bt-kbd-seq", why = "Ctrl+S is read from left to right"),
    placeOf("bt-code-line", why = "code runs from left to right, its line numbers at the left"),
    inside("bt-chart", why = "the axes of a chart run from left to right, as a curve in a book does; its title, names and buttons are mirrored"),
    inside("bt-term-screen", why = "the screen of a terminal is a grid that begins at the left"),
    inside("bt-osk-numeric", "bt-osk-text", why = "7 8 9 and Q W E stand in this order on every keyboard"),
    // Marks that are the same everywhere.
    inside("bt-check-box", why = "a tick is the same mark in any language"),
    inside("bt-gauge-dial", why = "a dial runs clockwise from its lower left"),
    inside("bt-ring-dial", why = "a ring fills clockwise from the top, and 76% is written from left to right"),
    inside("bt-loader", why = "the loader is the BoxTheta mark, and a mark is not turned round"),
    // Places that are given, not laid out.
    placeOf("bt-drawer", why = "DrawerSide is a side of the window, left or right, in any layout"),
    placeOf("bt-menu-list", pages = listOf("ContextMenu"), why = "the page opens these menus at fixed points of the window"),
    placeOf("bt-dock-ghost", why = "what is dragged stands to the lower right of the pointer, clear of its arrow"),
    // Text that the pictures still have a trace of.
    inside("bt-mnemonic", why = "the underlined letter of a menu's name is in the name, which is English here"),
    inside(
        "bt-field-desc", MirrorComparison.PAGE, pages = listOf("TextField"),
        why = "the ■ of an error stands 3 px further out before an English sentence that wraps: Skia sets the space at the line's end beside it",
    ),
    // Modules of their own, not mended yet. A page that is leaves the list, or has only the boxes listed that are right.
    pages("HexEditor", why = "bytes and their addresses run from left to right; what is around them is not compared yet"),
    pages("TableEditor", why = "its grid is not mirrored yet, and the field in which a cell is edited is: it stands beside its cell"),
    pages("GraphEditor", "JsonGraphEditor", why = "a node stands where the user put it; but within a node the ports' names are mirrored and their dots are not yet"),
).flatten()

/**
 * Every gallery page laid out right to left must be the mirror image of the page laid out left to right, but for what
 * [notMirrored] lists. A page added to [GalleryPages] is compared without anything to do for it.
 */
class RightToLeftTest {
    private class Found(val page: String, val section: String, val fault: MirrorFault)

    @Test fun everyPageIsMirroredInARightToLeftLayout() {
        pictures.deleteRecursively()
        val found = GalleryPages.all.flatMap(::faultsOf)
        val left = found.filter { f -> notMirrored.none { it.covers(f.fault, f.page) } }
        val stale = notMirrored.filter { n -> found.none { n.covers(it.fault, it.page) } }
        assertTrue(left.isEmpty() && stale.isEmpty(), listOfNotNull(message(left).takeIf { left.isNotEmpty() }, staleMessage(stale).takeIf { stale.isNotEmpty() }).joinToString("\n\n"))
    }

    private fun faultsOf(page: GalleryPage): List<Found> {
        fun section(name: String, width: Int, height: Int?, inputs: List<BtSceneInput>, content: @Composable () -> Unit): List<Found> {
            val c = mirrorComparison(width, height, inputs, content)
            if (c.faults.any { f -> notMirrored.none { it.covers(f, page.name) } }) save(name, c)
            return c.faults.map { Found(page.name, name, it) }
        }
        return section(page.name, REFERENCE_WIDTH_DP, null, emptyList(), page.reference) +
            section("${page.name}-states", REFERENCE_WIDTH_DP, null, page.statesInputs, page.states) +
            page.variants.flatMap { section(it.name, it.widthDp, it.heightDp, emptyList(), it.content) }
    }

    /** The faults by component, each once with one place as the example. */
    private fun message(found: List<Found>): String = buildString {
        val groups = found.groupBy { Triple(it.fault.box, it.fault.parent, it.fault.kind) }.values.sortedByDescending { it.size }
        appendLine("${groups.size} things are not mirrored in a right-to-left layout.")
        appendLine()
        appendLine("In Hebrew, Arabic and Persian a window is the mirror image of the English one: what comes first stands at the right. This test")
        appendLine("lays out every gallery page both ways and compares the boxes marked with btProbe, and what is drawn in them. By box:")
        for (g in groups) {
            // The component's own page is the best example of it.
            val example = g.firstOrNull { f -> listOfNotNull(f.fault.box, f.fault.parent).any { it.removePrefix("bt-").startsWith(f.page.lowercase()) } } ?: g.first()
            val f = example.fault
            appendLine()
            appendLine("  ${f.box}${f.parent?.let { " in $it" } ?: ""}: ${g.size} on ${g.map { it.page }.distinct().let { p -> if (p.size == 1) "page ${p[0]}" else "pages ${p.joinToString(", ")}" }}")
            appendLine("    ${example.section}: ${f.box} #${f.index} ${f.words}")
        }
        appendLine()
        appendLine("How to mend it, in the component that has the box:")
        appendLine("  - a Layout: placeRelative(x, y) instead of place(x, y); x is then counted from the right in a right-to-left layout;")
        appendLine("  - a drawing: ask `layoutDirection` in the DrawScope, and draw what is at the start at size.width - its width when it is Rtl;")
        appendLine("  - padding, alignment, offset: start and end, not left and right;")
        appendLine("  - if it is right as it is (a number, code, a dial), add it to `notMirrored` in RightToLeftTest.kt with the reason.")
        append("The pictures (without their text) are in ${pictures.absolutePath}: <page>-ltr.png and <page>-rtl.png.")
    }

    private fun staleMessage(stale: List<NotMirrored>): String =
        "Take these out of `notMirrored` in RightToLeftTest.kt: nothing on the pages needs them any more.\n" + stale.joinToString("\n") { "  $it" }

    private val pictures = File("build/reports/right-to-left")

    private fun save(name: String, c: MirrorComparison) {
        pictures.mkdirs()
        for ((direction, p) in listOf("ltr" to c.ltr, "rtl" to c.rtl)) {
            val image = BufferedImage(p.width, p.height, BufferedImage.TYPE_INT_ARGB).apply { setRGB(0, 0, p.width, p.height, p.pixels, 0, p.width) }
            ImageIO.write(image, "png", File(pictures, "$name-$direction.png"))
        }
    }
}
