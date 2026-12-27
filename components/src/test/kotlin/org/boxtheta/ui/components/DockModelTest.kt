package org.boxtheta.ui.components

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.SplitPaneOrientation.Horizontal
import org.boxtheta.ui.components.SplitPaneOrientation.Vertical
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DockModelTest {
    /** explorer | (editor / (log, terminal)) | properties */
    private fun ide() = dockLayout {
        split(Horizontal) {
            stack("explorer", weight = 1f)
            split(Vertical, weight = 3f) {
                stack("editor", weight = 2f)
                stack("log", "terminal", weight = 1f)
            }
            stack("properties", weight = 1f)
        }
    }

    private val pos = DpOffset(300.dp, 200.dp)
    private val size = DpSize(320.dp, 240.dp)

    private fun DockLayoutModel.stackIdOf(panel: String) = stackOf(panel)!!.id

    /** The tree as a short string: `H[explorer|V[editor|log,*terminal]]`, the active panel starred when not the first. */
    private fun shape(n: DockNode?): String = when (n) {
        null -> "-"
        is DockStack -> n.panels.joinToString(",") { if (it == n.active && it != n.panels.first()) "*$it" else it }
        is DockSplit -> (if (n.orientation == Horizontal) "H" else "V") + n.children.joinToString("|", "[", "]") { shape(it) }
    }

    private fun DockLayoutModel.shape() = shape(root)

    private fun assertWeights(expected: List<Float>, n: DockNode?) {
        val s = assertIs<DockSplit>(n)
        assertEquals(expected.size, s.weights.size)
        expected.zip(s.weights).forEach { (e, a) -> assertEquals(e, a, 0.0001f, "weights ${s.weights}") }
    }

    // ---- building and normalising ----

    @Test fun theBuilderAssignsIdsAndScalesWeights() {
        val m = ide()
        assertEquals("H[explorer|V[editor|log,terminal]|properties]", m.shape())
        assertWeights(listOf(0.2f, 0.6f, 0.2f), m.root)
        val ids = m.stacks.map { it.id } + (m.root as DockSplit).id
        assertEquals(ids.size, ids.toSet().size, "unique ids: $ids")
        assertTrue(ids.all { it.startsWith("n") })
        assertEquals(listOf("explorer", "editor", "log", "terminal", "properties"), m.panels)
        assertEquals("log", m.stackOf("terminal")!!.active)
    }

    @Test fun normalisationRemovesEmptyStacksAndCollapsesSingleChildSplits() {
        val m = DockLayoutModel(DockSplit(Horizontal, listOf(DockStack(emptyList()), DockSplit(Vertical, listOf(DockStack(listOf("a")))))))
        val s = assertIs<DockStack>(m.root)
        assertEquals(listOf("a"), s.panels)
        assertNull(DockLayoutModel(DockStack(emptyList())).root)
    }

    @Test fun aSplitInsideASplitOfTheSameOrientationIsMerged() {
        val inner = DockSplit(Horizontal, listOf(DockStack(listOf("b")), DockStack(listOf("c"))), listOf(1f, 3f))
        val m = DockLayoutModel(DockSplit(Horizontal, listOf(DockStack(listOf("a")), inner), listOf(1f, 1f)))
        assertEquals("H[a|b|c]", m.shape())
        assertWeights(listOf(0.5f, 0.125f, 0.375f), m.root)
    }

    @Test fun duplicatePanelsBadWeightsAndActiveAreFixed() {
        val m = DockLayoutModel(
            DockSplit(Horizontal, listOf(DockStack(listOf("a", "b"), active = "zzz"), DockStack(listOf("b", "", "c"), active = "c")), listOf(-1f, Float.NaN)),
        )
        assertEquals("H[a,b|c]", m.shape())
        assertEquals("a", m.stackOf("a")!!.active)
        assertWeights(listOf(0.5f, 0.5f), m.root)
        val wrongCount = DockLayoutModel(DockSplit(Vertical, listOf(DockStack(listOf("a")), DockStack(listOf("b"))), listOf(1f)))
        assertWeights(listOf(0.5f, 0.5f), wrongCount.root)
    }

    @Test fun duplicateIdsAreReplacedAndBlankOnesFilled() {
        val m = DockLayoutModel(DockSplit(Horizontal, listOf(DockStack(listOf("a"), id = "x"), DockStack(listOf("b"), id = "x"), DockStack(listOf("c"))), id = "n4"))
        val ids = m.stacks.map { it.id }
        assertEquals("x", ids[0])
        assertEquals(3, ids.toSet().size)
        assertTrue(ids.drop(1).all { it.startsWith("n") && it != "n4" }, "fresh ids after the largest used: $ids")
    }

    @Test fun emptyFloatingWindowsAreDropped() {
        val m = DockLayoutModel(DockStack(listOf("a")), listOf(DockFloating(DockStack(emptyList()), pos, size), DockFloating(DockStack(listOf("a")), pos, size)))
        assertTrue(m.floating.isEmpty(), "a panel appears once; the window left empty goes")
    }

    // ---- moving ----

    @Test fun moveIntoAnotherStackAtATabIndex() {
        val m = ide()
        val r = m.move("explorer", DockTarget.Tab(m.stackIdOf("log"), 1))
        assertEquals("H[V[editor|log,*explorer,terminal]|properties]", r.shape())
        assertWeights(listOf(0.75f, 0.25f), r.root)
        assertEquals("explorer", r.stackOf("log")!!.active)
    }

    @Test fun moveWithinItsOwnStackReorders() {
        val m = ide()
        val log = m.stackIdOf("log")
        assertEquals(listOf("terminal", "log"), m.move("terminal", DockTarget.Tab(log, 0)).stackOf("log")!!.panels)
        assertEquals(listOf("terminal", "log"), m.move("log", DockTarget.Tab(log)).stackOf("log")!!.panels)
    }

    @Test fun droppingOntoTheOwnPlaceChangesNothing() {
        val m = ide().activate("terminal")
        val log = m.stackIdOf("log")
        assertSame(m, m.move("terminal", DockTarget.Tab(log, 1)))
        assertSame(m, m.move("terminal", DockTarget.Tab(log, 2)))
        assertSame(m, m.move("editor", DockTarget.Split(m.stackIdOf("editor"), DockSide.End)))
        assertSame(m, m.move("explorer", DockTarget.Edge(DockSide.Start)))
        assertSame(m, m.move("properties", DockTarget.Edge(DockSide.End)))
        assertSame(m, m.move("nope", DockTarget.Tab("missing")))
        assertSame(m, m.move("editor", DockTarget.Tab("missing")))
    }

    @Test fun splitOnEachSide() {
        val m = ide()
        val editor = m.stackIdOf("editor")
        assertEquals("H[explorer|V[editor|log|terminal]|properties]", m.move("terminal", DockTarget.Split(m.stackIdOf("log"), DockSide.Bottom)).shape())
        assertEquals("H[explorer|V[H[log|editor]|terminal]|properties]", m.move("log", DockTarget.Split(editor, DockSide.Start)).shape())
        assertEquals("H[explorer|V[H[editor|log]|terminal]|properties]", m.move("log", DockTarget.Split(editor, DockSide.End)).shape())
        val top = m.move("explorer", DockTarget.Split(editor, DockSide.Top))
        assertEquals("H[V[explorer|editor|log,terminal]|properties]", top.shape())
        // The new stack takes half of the one it split.
        assertWeights(listOf(0.75f, 0.25f), top.root)
        assertWeights(listOf(1f / 3, 1f / 3, 1f / 3), (top.root as DockSplit).children[0])
    }

    @Test fun splittingTheOwnStackMovesThePanelOutOfIt() {
        val m = ide()
        assertEquals("H[explorer|V[editor|H[log|terminal]]|properties]", m.move("terminal", DockTarget.Split(m.stackIdOf("log"), DockSide.End)).shape())
    }

    @Test fun edgeDocksAlongTheWholeRoot() {
        val m = ide()
        val bottom = m.move("explorer", DockTarget.Edge(DockSide.Bottom))
        assertEquals("V[H[V[editor|log,terminal]|properties]|explorer]", bottom.shape())
        assertWeights(listOf(0.75f, 0.25f), bottom.root)
        val start = m.move("terminal", DockTarget.Edge(DockSide.Start))
        assertEquals("H[terminal|explorer|V[editor|log]|properties]", start.shape())
        assertWeights(listOf(0.25f, 0.15f, 0.45f, 0.15f), start.root)
    }

    @Test fun edgeOfAnEmptyMainTreeMakesThePanelItsRoot() {
        val m = DockLayoutModel(null, listOf(DockFloating(DockStack(listOf("a")), pos, size)))
        val r = m.move("a", DockTarget.Edge(DockSide.Top))
        assertEquals("a", r.shape())
        assertTrue(r.floating.isEmpty())
    }

    @Test fun floatOpensAWindowAndDockReturnsThePanel() {
        val m = ide()
        val f = m.float("log", pos, size)
        assertEquals("H[explorer|V[editor|terminal]|properties]", f.shape())
        assertEquals(1, f.floating.size)
        assertEquals(listOf("log"), stacksOf(f.floating[0].root).single().panels)
        assertEquals(pos, f.floating[0].position)
        assertEquals(size, f.floating[0].size)
        assertTrue(f.isFloating("log"))
        assertTrue("log" in f)
        val back = f.dock("log")
        assertEquals("H[explorer|V[editor|log,terminal]|properties]", back.shape())
        assertTrue(back.floating.isEmpty())
        assertFalse(back.isFloating("log"))
        assertSame(back, back.dock("log"), "dock of a docked panel changes nothing")
    }

    @Test fun movingTheOnlyPanelOfAWindowToAnotherFloatMovesTheWindow() {
        val f = ide().float("log", pos, size)
        val id = f.floating[0].id
        val moved = f.move("log", DockTarget.Floating(DpOffset(10.dp, 20.dp), DpSize(200.dp, 100.dp)))
        assertEquals(id, moved.floating.single().id)
        assertEquals(DpOffset(10.dp, 20.dp), moved.floating.single().position)
        // Review 2: the window keeps its size (the drag's size is a docked group's, not this window's).
        assertEquals(size, moved.floating.single().size)
    }

    @Test fun movingTheWholeGroupOfASingleGroupWindowMovesTheWindow() {
        // Review 7: as a single tab does; before, nothing happened.
        val g = ide().float("log", pos, size).let { it.move("terminal", DockTarget.Tab(it.stackOf("log")!!.id)) }
        val id = g.floating.single().id
        val moved = g.moveStack(g.stackOf("log")!!.id, DockTarget.Floating(DpOffset(10.dp, 20.dp), DpSize(200.dp, 100.dp)))
        assertEquals(id, moved.floating.single().id)
        assertEquals(DpOffset(10.dp, 20.dp), moved.floating.single().position)
        assertEquals(size, moved.floating.single().size)
        assertEquals(listOf("log", "terminal"), moved.stackOf("log")!!.panels)
    }

    @Test fun floatingWindowsHoldTreesOfTheirOwn() {
        val f = ide().float("log", pos, size)
        val fid = f.floating[0].id
        val two = f.move("terminal", DockTarget.Split(f.stackIdOf("log"), DockSide.Bottom))
        assertEquals("V[log|terminal]", shape(two.floating.single().root))
        val edge = two.move("explorer", DockTarget.Edge(DockSide.Start, fid))
        assertEquals("H[explorer|V[log|terminal]]", shape(edge.floating.single().root))
        // Docking a panel back from a tree that keeps others leaves the window.
        val docked = edge.dock("terminal")
        assertEquals("H[explorer|V[log]]".replace("V[log]", "log"), shape(docked.floating.single().root))
    }

    @Test fun dockWithoutItsStackGoesBesideAPanelThatWasItsNeighbour() {
        val m = dockLayout { split(Horizontal) { stack("a"); stack("b") } }
        val f = m.float("b", pos, size).close("a").show("a")
        assertEquals("a", f.shape())
        assertEquals("H[a|b]", f.dock("b").shape())
    }

    @Test fun dockWithNoPlaceLeftGoesToTheFirstStack() {
        val m = dockLayout { split(Horizontal) { stack("a"); stack("b") } }
        val f = m.float("b", pos, size).close("a").show("c")
        assertEquals("c,*b", f.dock("b").shape())
    }

    @Test fun activateAndSetWeights() {
        val m = ide()
        assertEquals("terminal", m.activate("terminal").stackOf("log")!!.active)
        assertSame(m, m.activate("log"))
        val root = m.root as DockSplit
        val w = m.setWeights(root.id, listOf(1f, 1f, 2f))
        assertWeights(listOf(0.25f, 0.25f, 0.5f), w.root)
        assertEquals(m, m.setWeights(root.id, listOf(1f)), "a wrong count changes nothing")
    }

    @Test fun moveToTheNextAndPreviousStack() {
        val m = ide()
        assertEquals("H[V[editor,explorer|log,terminal]|properties]", m.layoutAfter { moveToNextStack("explorer", true) })
        assertEquals("H[V[editor|log,terminal]|properties,explorer]", m.layoutAfter { moveToNextStack("explorer", false) })
        val one = dockLayout { stack("a", "b") }
        assertSame(one, one.moveToNextStack("a", true))
    }

    private fun DockLayoutModel.layoutAfter(f: DockLayoutModel.() -> DockLayoutModel) = f().let { r ->
        // Starred active panels are part of the shape; strip them for these comparisons.
        r.shape().replace("*", "")
    }

    @Test fun moveAWholeStack() {
        val m = ide().activate("terminal")
        val r = m.moveStack(m.stackIdOf("log"), DockTarget.Edge(DockSide.Start))
        assertEquals("H[log,*terminal|explorer|editor|properties]", r.shape())
        val into = m.moveStack(m.stackIdOf("log"), DockTarget.Tab(m.stackIdOf("editor")))
        assertEquals("H[explorer|editor,log,*terminal|properties]", into.shape())
        assertSame(m, m.moveStack(m.stackIdOf("log"), DockTarget.Split(m.stackIdOf("log"), DockSide.Top)))
        val floated = m.moveStack(m.stackIdOf("log"), DockTarget.Floating(pos, size))
        assertEquals(listOf("log", "terminal"), stacksOf(floated.floating.single().root).single().panels)
    }

    // ---- closing and showing ----

    @Test fun closeHidesAndShowPutsThePanelBackInItsStack() {
        val m = ide()
        val c = m.close("terminal")
        assertFalse("terminal" in c)
        assertEquals("H[explorer|V[editor|log]|properties]", c.shape())
        val s = c.show("terminal")
        assertEquals("H[explorer|V[editor|log,*terminal]|properties]", s.shape())
        assertSame(c, c.close("terminal"))
    }

    @Test fun showUsesASiblingWhenItsStackIsGone() {
        val m = ide()
        val c = m.close("log").close("terminal").show("log")
        // The stack went with its last panel; log came back alone next to editor (anchor), then terminal joins log.
        assertEquals("H[explorer|V[editor|log]|properties]", c.shape())
        assertEquals("H[explorer|V[editor|terminal,log]|properties]", c.show("terminal").shape())
    }

    @Test fun showPutsALonePanelBackBesideItsNeighbour() {
        val m = ide()
        val c = m.close("explorer").show("explorer")
        assertEquals("H[explorer|V[editor|log,terminal]|properties]", c.shape())
        val p = m.close("properties").show("properties")
        assertEquals("H[explorer|V[editor|log,terminal]|properties]", p.shape())
    }

    @Test fun showWithNoPlaceLeftTabsIntoTheFirstStackOrBecomesTheRoot() {
        assertEquals("H[explorer,*new|V[editor|log,terminal]|properties]", ide().show("new").shape())
        assertEquals("new", DockLayoutModel().show("new").shape())
        val gone = dockLayout { split(Horizontal) { stack("a"); stack("b") } }.close("a").close("b").show("a")
        assertEquals("a", gone.shape())
    }

    @Test fun aPanelClosedInAFloatingWindowComesBackInAWindowThere() {
        val f = ide().float("log", pos, size)
        val c = f.close("log")
        assertTrue(c.floating.isEmpty())
        val s = c.show("log")
        assertEquals(pos, s.floating.single().position)
        assertTrue(s.isFloating("log"))
    }

    @Test fun closingAFloatingWindowHidesClosablePanelsAndDocksTheOthers() {
        val f = ide().float("log", pos, size)
        val two = f.move("terminal", DockTarget.Tab(f.stackIdOf("log")))
        val closed = two.closeFloating(two.floating.single().id) { it != "terminal" }
        assertTrue(closed.floating.isEmpty())
        assertFalse("log" in closed)
        assertTrue("terminal" in closed && !closed.isFloating("terminal"))
    }

    // ---- persistence ----

    @Test fun encodeAndDecodeRoundTrip() {
        val m = ide().activate("terminal").float("explorer", DpOffset(12.5.dp, (-40).dp), size).close("properties")
        val text = m.encode()
        assertTrue(text.startsWith("bt-dock 1\n"), text)
        val d = assertNotNull(DockLayoutModel.decode(text))
        assertEquals(m, d)
        assertEquals(text, d.encode())
        // The remembered places survive too.
        assertEquals(m.show("properties"), d.show("properties"))
        assertEquals(m.dock("explorer"), d.dock("explorer"))
    }

    @Test fun idsWithAnyCharactersSurvive() {
        val m = dockLayout { split(Vertical) { stack("a b", "x,(y)*"); stack("ü/é:-", "-") } }
        val d = assertNotNull(DockLayoutModel.decode(m.encode()))
        assertEquals(m, d)
        assertEquals(listOf("a b", "x,(y)*", "ü/é:-", "-"), d.panels)
    }

    @Test fun anEmptyLayoutRoundTrips() {
        val m = DockLayoutModel()
        assertEquals(m, DockLayoutModel.decode(m.encode()))
    }

    @Test fun decodeDropsPanelsTheApplicationNoLongerHas() {
        val m = ide().close("properties")
        val d = assertNotNull(DockLayoutModel.decode(m.encode(), knownPanels = setOf("editor", "log", "terminal")))
        assertEquals("V[editor|log,terminal]", d.shape())
        assertEquals("V[editor,*properties|log,terminal]", d.show("properties").shape(), "properties is forgotten: show puts it in as a new panel")
    }

    @Test fun malformedTextDecodesToNull() {
        val good = ide().encode()
        for (bad in listOf(
            "",
            "hello",
            "bt-dock 2\nmain -",
            "bt-dock 1",
            "bt-dock 1\nmain S(a",
            "bt-dock 1\nmain H[0.5:S(a)]x",
            "bt-dock 1\nmain H[x:S(a)]",
            "bt-dock 1\nmain S()",
            "bt-dock 1\nmain S(a%G0)",
            "bt-dock 1\nmain S(a b)",
            "bt-dock 1\nmain -\nmain -",
            "bt-dock 1\nmain -\nfloat f 1 2 3 S(a)",
            "bt-dock 1\nmain -\nhidden a n1 0",
            good.replace("main ", "main Q"),
        )) {
            assertNull(DockLayoutModel.decode(bad), "decoded: $bad")
        }
    }

    @Test fun nonFiniteFloatingBoundsAreReplacedAndEncodeNeverThrows() {
        // Review 8.
        val m = DockLayoutModel(
            DockStack(listOf("a")),
            listOf(
                DockFloating(DockStack(listOf("b")), DpOffset.Unspecified, DpSize(Dp.Infinity, Dp.Unspecified)),
                DockFloating(DockStack(listOf("c")), DpOffset(Float.NaN.dp, 10.dp), DpSize((-5).dp, Float.NaN.dp)),
            ),
        )
        for (f in m.floating) {
            assertTrue(f.position.x.value.isFinite() && f.position.y.value.isFinite(), "position ${f.position}")
            assertTrue(f.size.width.value.isFinite() && f.size.width.value > 0f && f.size.height.value.isFinite() && f.size.height.value > 0f, "size ${f.size}")
        }
        val text = m.encode()
        assertEquals(m, DockLayoutModel.decode(text))
        val moved = m.move("a", DockTarget.Floating(DpOffset.Unspecified, DpSize.Unspecified))
        moved.encode()
        assertTrue(moved.floating.all { it.position.x.value.isFinite() && it.size.width.value > 0f })
    }

    @Test fun movingOrShowingAPanelTheModelDoesNotHaveAddsIt() {
        val m = ide()
        assertEquals("H[explorer,*new|V[editor|log,terminal]|properties]", m.move("new", DockTarget.Tab(m.stackIdOf("explorer"))).shape())
        assertTrue("new" in m.show("new"))
        assertTrue(m.float("new", pos, size).isFloating("new"))
        // Operations on a panel that is not shown, and moves to a node that is not there, change nothing.
        assertSame(m, m.activate("new"))
        assertSame(m, m.close("new"))
        assertSame(m, m.dock("new"))
        assertSame(m, m.setWeights("nope", listOf(1f)))
    }

    @Test fun offScreenWindowsAreBroughtBackOntoTheHomeScreen() {
        // Review 11: screens as work areas (dp); the home screen is the main window's.
        val left = DockRect(0f, 0f, 1440f, 875f)
        val right = DockRect(1440f, 0f, 3360f, 1050f)
        val screens = listOf(left, right)
        // On a screen, even partly: kept.
        assertEquals(DpOffset(100.dp, 100.dp), dockOnScreen(DpOffset(100.dp, 100.dp), size, screens, left))
        assertEquals(DpOffset(3200.dp, 100.dp), dockOnScreen(DpOffset(3200.dp, 100.dp), size, screens, left), "on the right screen")
        // Off every screen (a screen that is gone): onto the home screen, inside it.
        val back = dockOnScreen(DpOffset(6000.dp, -900.dp), size, screens, left)
        assertTrue(back.x.value >= 0f && back.x.value + size.width.value <= 1440f && back.y.value >= 0f && back.y.value + size.height.value <= 875f, "$back")
        // Only a sliver showing (less than a title bar's worth): back too.
        val sliver = dockOnScreen(DpOffset(1435.dp, 100.dp).let { DpOffset((-size.width.value + 4f).dp, it.y) }, size, screens, left)
        assertTrue(sliver.x.value >= 0f, "$sliver")
        // Larger than the home screen: its top-left corner.
        assertEquals(DpOffset(0.dp, 0.dp), dockOnScreen(DpOffset(9000.dp, 9000.dp), DpSize(4000.dp, 4000.dp), screens, left))
    }

    @Test fun splitSizesKeepTheMinimumWhenThereIsRoom() {
        assertEquals(listOf(100, 300), dockDistribute(listOf(0.25f, 0.75f), 400, 64).toList())
        assertEquals(listOf(64, 336), dockDistribute(listOf(0.01f, 0.99f), 400, 64).toList())
        assertEquals(listOf(64, 64, 272), dockDistribute(listOf(0.01f, 0.01f, 0.98f), 400, 64).toList())
        // No room for the minimum: plain weights, all of the room used.
        assertEquals(listOf(1, 99), dockDistribute(listOf(0.01f, 0.99f), 100, 64).toList())
    }

    @Test fun unknownLinesAreIgnored() {
        val text = ide().encode() + "theme dark\n"
        assertEquals(ide(), DockLayoutModel.decode(text))
    }

    // ---- a stored text that is damaged, or was not written by the application ----

    private fun stored(vararg lines: String) = (listOf(DockModelSpec.HEADER, "main S1(a)") + lines).joinToString("\n")
    private fun floats(n: Int) = Array(n) { "float w$it 0 0 300 200 Sf$it(p$it)" }

    @Test fun aTextWithMoreWindowsThanAnyApplicationHasIsRefused() {
        assertEquals(DockModelSpec.MOST_WINDOWS, DockLayoutModel.decode(stored(*floats(DockModelSpec.MOST_WINDOWS)))!!.floating.size)
        assertNull(DockLayoutModel.decode(stored(*floats(DockModelSpec.MOST_WINDOWS + 1))))
        val start = System.nanoTime()
        assertNull(DockLayoutModel.decode(stored(*floats(40_000)), setOf("a")))
        assertTrue((System.nanoTime() - start) / 1_000_000 < 5_000, "refused at once") // it took half a minute
    }

    @Test fun aTreeThatIsTooDeepIsRefused() {
        /** A stack inside [splits] splits, each in one of the other orientation. */
        fun nested(splits: Int): String {
            val open = (1..splits).joinToString("") { "${if (it % 2 == 0) "H" else "V"}s$it[0.5:" }
            return open + "Sx(x)" + (splits downTo 1).joinToString("") { ",0.5:Sy$it(y$it)]" }
        }
        fun decoded(splits: Int) = DockLayoutModel.decode("${DockModelSpec.HEADER}\nmain ${nested(splits)}\n")
        assertEquals(DockModelSpec.MOST_LEVELS, decoded(DockModelSpec.MOST_LEVELS - 1)!!.panels.size)
        for (splits in listOf(DockModelSpec.MOST_LEVELS, 1_000, 100_000)) assertNull(decoded(splits), "$splits splits")
        // In an outline it costs the shares only.
        val m = DockLayoutModel.decode(stored("outline - ${nested(1_000)} sx"))!!
        assertTrue(m.panels == listOf("a") && m.outlines.isEmpty())
    }

    @Test fun aWindowIsNoLargerThanAnyRowOfScreens() {
        val f = DockLayoutModel.decode(stored("float w 1e30 -1e30 3e38 400 S2(b)"))!!.floating.single()
        assertEquals(DpSize(DockModelSpec.LongestSide, 400.dp), f.size)
        val home = DockRect(0f, 0f, 1440f, 875f)
        assertEquals(DpOffset(0.dp, 0.dp), dockOnScreen(f.position, f.size, listOf(home), home), "and it opens on the screen")
    }
}
