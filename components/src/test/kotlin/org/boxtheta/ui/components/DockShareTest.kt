package org.boxtheta.ui.components

import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.SplitPaneOrientation.Horizontal
import org.boxtheta.ui.components.SplitPaneOrientation.Vertical
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A panel that is shown or docked again gets back the place its group had and the group's share of its split. */
class DockShareTest {
    private val pos = DpOffset(300.dp, 200.dp)
    private val size = DpSize(320.dp, 240.dp)

    /** explorer 0.2 | (editor 0.7 / (log, terminal) 0.3) 0.5 | properties 0.3 */
    private fun ide() = dockLayout {
        split(Horizontal) {
            stack("explorer", weight = 0.2f)
            split(Vertical, weight = 0.5f) {
                stack("editor", weight = 0.7f)
                stack("log", "terminal", weight = 0.3f)
            }
            stack("properties", weight = 0.3f)
        }
    }

    private fun row(vararg weights: Pair<String, Float>) = dockLayout { split(Horizontal) { for ((p, w) in weights) stack(p, weight = w) } }

    /** The tree with its weights in per cent: `H[explorer 20|V[editor 70|log,terminal 30] 50|properties 30]`. */
    private fun shares(n: DockNode?): String {
        fun s(n: DockNode): String = when (n) {
            is DockStack -> n.panels.joinToString(",")
            is DockSplit -> (if (n.orientation == Horizontal) "H" else "V") +
                n.children.indices.joinToString("|", "[", "]") { s(n.children[it]) + " " + Math.round(n.weights[it] * 100) }
        }
        return n?.let(::s) ?: "-"
    }

    private fun DockLayoutModel.shares() = shares(root)

    /** True if the trees have the same groups by id with the same panels, in the same splits, by id too with [splitIds], the weights to 1/500. */
    private fun same(a: DockNode?, b: DockNode?, splitIds: Boolean): Boolean = when {
        a is DockStack && b is DockStack -> a.id == b.id && a.panels.toSet() == b.panels.toSet()
        a is DockSplit && b is DockSplit -> (!splitIds || a.id == b.id) && a.orientation == b.orientation && a.children.size == b.children.size &&
            a.weights.zip(b.weights).all { (x, y) -> abs(x - y) < 0.002f } && a.children.zip(b.children).all { (x, y) -> same(x, y, splitIds) }
        else -> a == null && b == null
    }

    /** Fails unless [actual] is [expected]. */
    private fun assertSameTree(expected: DockNode?, actual: DockNode?, what: String) =
        assertTrue(same(expected, actual, splitIds = true), "$what:\nexpected ${shares(expected)}\n     was ${shares(actual)}\n$expected\n$actual")

    private fun <T> permutations(of: List<T>): List<List<T>> =
        if (of.isEmpty()) listOf(emptyList()) else of.flatMap { x -> permutations(of - x).map { listOf(x) + it } }

    private fun <T> subsets(of: List<T>): List<List<T>> = of.fold(listOf(emptyList())) { all, x -> all + all.map { it + x } }

    // ---- one panel ----

    @Test fun inASplitOfTwoAPanelGetsItsShareBack() {
        val m = row("a" to 0.2f, "b" to 0.8f)
        assertEquals("H[a 20|b 80]", m.close("a").show("a").shares())
        assertEquals("H[a 20|b 80]", m.close("b").show("b").shares())
        assertEquals("H[a 20|b 80]", m.float("a", pos, size).dock("a").shares())
        assertEquals("H[a 20|b 80]", m.float("b", pos, size).dock("b").shares())
    }

    @Test fun inASplitOfThreeAPanelGetsItsShareBackAndTheOthersKeepTheirs() {
        val m = ide()
        for (p in listOf("explorer", "editor", "properties")) {
            assertSameTree(m.root, m.close(p).show(p).root, "$p closed and shown")
            assertSameTree(m.root, m.float(p, pos, size).dock(p).root, "$p floated and docked")
        }
        val four = row("a" to 0.1f, "b" to 0.2f, "c" to 0.3f, "d" to 0.4f)
        for (p in four.panels) assertSameTree(four.root, four.close(p).show(p).root, p)
    }

    @Test fun theOthersKeepWhatTheyWereGivenWhileThePanelWasHidden() {
        val c = row("a" to 0.2f, "b" to 0.4f, "c" to 0.4f).close("a")
        val resized = c.setWeights(c.root!!.id, listOf(0.75f, 0.25f))
        assertEquals("H[a 20|b 60|c 20]", resized.show("a").shares())
    }

    @Test fun aPanelWhoseGroupStillStandsChangesNoSizes() {
        val c = ide().close("terminal")
        val column = (c.root as DockSplit).children[1]
        val resized = c.setWeights(column.id, listOf(0.4f, 0.6f))
        assertEquals("H[explorer 20|V[editor 40|log,terminal 60] 50|properties 30]", resized.show("terminal").shares())
    }

    @Test fun aShareIsKeptWithinBounds() {
        for ((a, b) in listOf(1f to 1e-6f, 1e-6f to 1f)) {
            val m = row("a" to a, "b" to b)
            val back = m.close("a").show("a").root as DockSplit
            assertTrue(back.weights.all { it >= DockModelSpec.LEAST_SHARE - 1e-4f }, "${back.weights}")
        }
        // Alone among closed ones, it does not take everything either.
        val m = row("a" to 0.9f, "b" to 0.099f, "c" to 0.001f).close("b").close("a")
        val back = m.show("a").root as DockSplit
        assertTrue(back.weights.all { it >= DockModelSpec.LEAST_SHARE - 1e-4f }, "${back.weights}")
    }

    // ---- the neighbour changed, or is gone ----

    @Test fun aNeighbourThatWasSplitMeanwhileIsBesideThePanelAsAWhole() {
        val c = row("a" to 0.2f, "b" to 0.4f, "c" to 0.4f).close("a")
        val split = c.move("x", DockTarget.Split(c.stackOf("b")!!.id, DockSide.Bottom))
        assertEquals("H[a 20|V[b 50|x 50] 40|c 40]", split.show("a").shares(), "in the split it was in, beside all that its neighbour is now")
    }

    @Test fun aGroupThatCameIntoTheSplitMeanwhileTakesNothingFromThePanel() {
        val c = row("a" to 0.2f, "b" to 0.8f).close("a")
        val split = c.move("x", DockTarget.Split(c.stackOf("b")!!.id, DockSide.End))
        assertEquals("H[a 20|b 40|x 40]", split.show("a").shares())
    }

    @Test fun aNeighbourThatWasSplitTheOtherWayIsBesideThePanelAsAWhole() {
        val c = row("a" to 0.2f, "b" to 0.8f).close("a")
        val split = c.move("x", DockTarget.Split(c.stackOf("b")!!.id, DockSide.Bottom))
        assertEquals("H[a 20|V[b 50|x 50] 80]", split.show("a").shares())
        // But not beside what it was under or above.
        val m = dockLayout { split(Vertical) { split(Horizontal) { stack("a", weight = 0.2f); stack("b", weight = 0.8f) }; stack("log") } }
        assertEquals("V[H[a 20|b 80] 50|log 50]", m.close("a").show("a").shares())
    }

    @Test fun othersThatComeAndGoWhileAPanelIsHiddenDoNotChangeItsShare() {
        for (m in listOf(row("a" to 0.2f, "b" to 0.8f), row("a" to 0.2f, "b" to 0.4f, "c" to 0.4f))) for (side in DockSide.entries) {
            var l = m.close("a")
            for (i in 1..30) {
                val open = l.move("doc$i", DockTarget.Split(l.stackOf("b")!!.id, side))
                l = open.close("doc$i")
                assertEquals(0.2f, (l.show("a").root as DockSplit).weights[0], 0.001f, "$side ${l.show("a").shares()}")
                // And each of them has what it had (as long as that is not less than anything gets back).
                if (i <= 4) assertSameTree(open.root, l.show("doc$i").root, "$side, doc$i")
            }
        }
    }

    @Test fun aNeighbourThatWasMovedAwayDoesNotCount() {
        val m = row("a" to 0.2f, "b" to 0.6f, "c" to 0.2f).close("a")
        // Into c's group: the rest is c alone, which has all the room b had.
        assertEquals("H[a 20|c,b 80]", m.move("b", DockTarget.Tab(m.stackOf("c")!!.id)).show("a").shares())
        // Into a new group at the other end: a stays the first.
        assertEquals("H[a 20|c 20|b 60]", m.move("b", DockTarget.Split(m.stackOf("c")!!.id, DockSide.End)).let { it.setWeights(it.root!!.id, listOf(1f, 3f)) }.show("a").shares())
    }

    @Test fun whatIsLeftOfTheNeighbourTellsThePlace() {
        // The column beside explorer becomes its lower group alone, whose panels were not its first.
        val m = ide().close("explorer")
        val alone = m.move("editor", DockTarget.Tab(m.stackOf("properties")!!.id))
        assertEquals("H[explorer 20|log,terminal 50|properties,editor 30]", alone.show("explorer").shares())
    }

    @Test fun aPanelShownBeforeItsClosedNeighbourTakesTheNeighboursPlaceInTheMeantime() {
        // Two groups one above the other at the left: closed both, the upper one first, and shown in the same order.
        val m = dockLayout {
            split(Horizontal) {
                split(Vertical, weight = 0.25f) { stack("files", weight = 0.4f); stack("outline", weight = 0.6f) }
                stack("editor", weight = 0.75f)
            }
        }
        val first = m.close("files").close("outline").show("files")
        assertEquals("H[files 25|editor 75]", first.shares())
        assertSameTree(m.root, first.show("outline").root, "both")
    }

    @Test fun aGroupUnderTwoOthersComesBackUnderBoth() {
        // While the log is closed the two editors are children of the outer split, which is of their orientation.
        val m = dockLayout {
            split(Horizontal) {
                stack("explorer", weight = 0.2f)
                split(Vertical, weight = 0.8f) {
                    split(Horizontal, weight = 0.7f) { stack("left"); stack("right") }
                    stack("log", weight = 0.3f)
                }
            }
        }
        val c = m.close("log")
        assertEquals("H[explorer 20|left 40|right 40]", c.shares())
        assertSameTree(m.root, c.show("log").root, "the log")
    }

    // ---- several panels ----

    @Test fun panelsClosedInAnyOrderAndShownInAnyOrderAreWhereTheyWere() {
        val nested = dockLayout {
            split(Horizontal) {
                split(Vertical, weight = 0.25f) { stack("files", weight = 0.4f); stack("outline", weight = 0.6f) }
                split(Vertical, weight = 0.55f) {
                    split(Horizontal, weight = 0.7f) { stack("left", weight = 0.35f); stack("right", weight = 0.65f) }
                    stack("log", weight = 0.3f)
                }
                stack("properties", weight = 0.2f)
            }
        }
        for (m in listOf(ide(), nested)) {
            for (some in subsets(m.panels).filter { it.size in 1..3 }) for (closing in permutations(some)) {
                val closed = closing.fold(m) { l, p -> l.close(p) }
                val floated = closing.fold(m) { l, p -> l.float(p, pos, size) }
                val mixed = closing.foldIndexed(m) { i, l, p -> if (i % 2 == 0) l.float(p, pos, size) else l.close(p) }
                for (showing in permutations(some)) {
                    assertSameTree(m.root, showing.fold(closed) { l, p -> l.show(p) }.root, "closed $closing, shown $showing")
                    assertSameTree(m.root, showing.fold(floated) { l, p -> l.dock(p) }.root, "floated $closing, docked $showing")
                    // A closed panel is shown with one that shared its group, in a window too: it is docked from there.
                    val back = showing.fold(mixed) { l, p -> if (p in l) l.dock(p) else l.show(p) }
                    assertSameTree(m.root, some.fold(back) { l, p -> l.dock(p) }.root, "floated and closed $closing, back $showing")
                }
            }
        }
    }

    @Test fun anyLayoutIsAsItWasOnceItsPanelsAreBack() {
        for (seed in 0 until 300) {
            val r = Random(seed)
            var n = 0
            fun tree(depth: Int, o: SplitPaneOrientation): DockNode {
                if (depth == 0 || r.nextInt(4) == 0) return DockStack(List(1 + r.nextInt(4) / 3) { "p${n++}" })
                val children = List(2 + r.nextInt(2)) { tree(depth - 1, if (o == Horizontal) Vertical else Horizontal) }
                return DockSplit(o, children, children.map { 0.2f + r.nextFloat() })
            }
            val m = DockLayoutModel(tree(3, Horizontal))
            val some = m.panels.shuffled(r).take(1 + r.nextInt(m.panels.size))
            val gone = some.fold(m) { l, p -> if (r.nextBoolean()) l.close(p) else l.float(p, pos, size) }
            assertEquals(gone, DockLayoutModel.decode(gone.encode()), "seed $seed")
            val order = some.shuffled(r)
            // A closed panel that shared its group with a floating one is shown with that, and docked after.
            val back = (order + order).fold(gone) { l, p -> if (p in l) l.dock(p) else l.show(p) }
            assertSameTree(m.root, back.root, "seed $seed, $some gone, back $order")
        }
    }

    @Test fun theWholeLayoutClosedAndShownIsAsItWas() {
        val m = ide()
        for (closing in permutations(m.panels)) {
            val closed = closing.fold(m) { l, p -> l.close(p) }
            assertNull(closed.root)
            for (showing in listOf(closing, closing.reversed(), m.panels, m.panels.reversed())) {
                assertSameTree(m.root, showing.fold(closed) { l, p -> l.show(p) }.root, "closed $closing, shown $showing")
            }
        }
    }

    @Test fun hidingAndShowingOverAndOverMovesNothing() {
        val m = ide()
        var l = m
        repeat(50) { l = l.close("explorer").close("properties").show("explorer").show("properties") }
        assertSameTree(m.root, l.root, "after 50 rounds")
    }

    @Test fun sizesSetBetweenTwoClosingsAreKept() {
        val m = row("a" to 0.2f, "b" to 0.3f, "c" to 0.5f).close("a")
        val c = m.setWeights(m.root!!.id, listOf(0.75f, 0.25f)).close("b") // of the 0.8 that a left: b 0.6, c 0.2
        assertEquals("H[a 20|b 60|c 20]", c.show("b").show("a").shares())
        assertEquals("H[a 20|b 60|c 20]", c.show("a").show("b").shares())
    }

    @Test fun panelsOfOneGroupClosedOneAfterTheOtherGetTheSizeItHadLast() {
        val c = ide().close("log")
        val resized = c.setWeights((c.root as DockSplit).children[1].id, listOf(0.45f, 0.55f)).close("terminal")
        for (order in permutations(listOf("log", "terminal"))) {
            val first = resized.show(order[0])
            assertEquals("H[explorer 20|V[editor 45|${order[0]} 55] 50|properties 30]", first.shares(), "$order")
            assertEquals(setOf("log", "terminal"), first.show(order[1]).stackOf("log")!!.panels.toSet())
        }
    }

    @Test fun aNeighbourThatWasMovedAmongOthersDoesNotChangeTheirShares() {
        // What is left of a split is moved into another one of its orientation, while its other groups are closed.
        val m = dockLayout {
            split(Horizontal) {
                split(Vertical, weight = 0.3f) { stack("files"); split(Horizontal) { stack("outline"); stack("search") } }
                split(Vertical, weight = 0.7f) { split(Horizontal, weight = 0.7f) { stack("ed1"); stack("ed2") }; stack("log", weight = 0.3f) }
            }
        }
        val moved = m.close("log").close("ed2").let { it.move("ed1", DockTarget.Tab(it.stackOf("search")!!.id)) }
        assertEquals("V[files 50|H[outline 50|search,ed1 50] 50]", moved.shares())
        assertSameTree(moved.root, moved.close("outline").show("outline").root, "outline")
        assertSameTree(moved.root, moved.float("outline", pos, size).dock("outline").root, "outline")
        // The closed one comes back beside what is left of its split, and has its share of the room of that.
        assertEquals("V[files 50|H[outline 50|search,ed1 25|ed2 25] 50]", moved.show("ed2").shares())
        assertEquals("V[files 50|H[outline 50|search,ed1 25|ed2 25] 50]", moved.close("outline").show("ed2").show("outline").shares())
    }

    /** One step of a session: a panel closed, shown, floated, docked or moved, a new one, or sizes set. */
    private fun step(m: DockLayoutModel, r: Random, new: () -> String): DockLayoutModel {
        val known = m.panels + m.hidden.keys
        val p = known.randomOrNull(r) ?: return m.show(new())
        val beside = m.stacks.randomOrNull(r)?.let { DockTarget.Split(it.id, DockSide.entries.random(r)) } ?: DockTarget.Edge(DockSide.Start)
        return when (r.nextInt(12)) {
            0, 1, 2 -> m.close(p)
            3, 4 -> m.show(p)
            5 -> m.dock(p)
            6 -> m.float(p, pos, size)
            7 -> m.move(p, beside)
            8 -> m.stacks.randomOrNull(r)?.let { m.move(p, DockTarget.Tab(it.id)) } ?: m
            9 -> m.move(new(), beside)
            10 -> m.move(p, DockTarget.Edge(DockSide.entries.random(r), m.floating.randomOrNull(r)?.id?.takeIf { r.nextInt(3) == 0 }))
            else -> (listOfNotNull(m.root) + m.floating.map { it.root }).filterIsInstance<DockSplit>().randomOrNull(r)
                ?.let { s -> m.setWeights(s.id, s.children.map { 0.1f + r.nextFloat() }) } ?: m
        }
    }

    @Test fun closingAndShowingChangesNothingWhateverWentBefore() {
        for (seed in 0 until 500) {
            val r = Random(seed)
            var n = 0
            var m = dockLayout {
                split(Horizontal) {
                    split(Vertical, weight = 0.3f) { stack("a"); split(Horizontal) { stack("b"); stack("c") } }
                    split(Vertical, weight = 0.7f) { split(Horizontal) { stack("d"); stack("e") }; stack("f") }
                }
            }
            repeat(24) { i ->
                m = step(m, r) { "x${n++}" }
                for (p in m.panels) {
                    // Less than anything gets back, or more: see aShareIsKeptWithinBounds.
                    val stack = m.stackOf(p)!!
                    val inWindow = m.floating.firstOrNull { f -> stacksOf(f.root).any { it.id == stack.id } }
                    fun weightIn(t: DockNode): Float? = (t as? DockSplit)?.let { s -> s.children.indexOfFirst { it.id == stack.id }.let(s.weights::getOrNull) ?: s.children.firstNotNullOfOrNull(::weightIn) }
                    val share = weightIn(inWindow?.root ?: m.root!!) ?: 0.5f
                    if (share !in DockModelSpec.LEAST_SHARE..1 - DockModelSpec.LEAST_SHARE) continue
                    val back = listOfNotNull(m.close(p).show(p), if (inWindow == null) m.float(p, pos, size).dock(p) else null)
                    for (b in back) {
                        val windows = b.floating.associateBy { it.id }
                        val asBefore = same(m.root, b.root, splitIds = false) && m.floating.size == windows.size &&
                            m.floating.all { f -> windows[f.id]?.let { same(f.root, it.root, splitIds = false) && it.position == f.position && it.size == f.size } == true }
                        assertTrue(asBefore, "seed $seed, step $i, $p:\n${m.encode()}\n${b.encode()}")
                    }
                }
            }
        }
    }

    @Test fun theLatestGroupsAreRememberedWithTheirSharesTheOldestAreNot() {
        var m = row("a" to 0.2f, "b" to 0.8f).close("a")
        for (i in 1..DockModelSpec.MOST_GONE + 5) m = m.move("doc$i", DockTarget.Split(m.stackOf("b")!!.id, DockSide.Bottom)).close("doc$i")
        assertEquals("V[b 50|doc${DockModelSpec.MOST_GONE + 5} 50]", m.show("doc${DockModelSpec.MOST_GONE + 5}").shares())
        assertEquals("H[a 50|b 50]", m.show("a").shares()) // beside its neighbour still, with half of its room
        assertEquals(m, DockLayoutModel.decode(m.encode()))
    }

    /** [m] after [n] new groups were made under editor and closed, one after the other. */
    private fun others(m: DockLayoutModel, n: Int, name: String = "doc"): DockLayoutModel =
        (1..n).fold(m) { l, i -> l.move("$name$i", DockTarget.Split(l.stackOf("editor")!!.id, DockSide.Bottom)).close("$name$i") }

    @Test fun aGroupThatFloatedLastIsAmongTheLatest() {
        val m = others(row("explorer" to 0.2f, "editor" to 0.5f, "properties" to 0.3f), DockModelSpec.MOST_GONE)
        val f = others(m.float("properties", pos, size), 1, "later")
        assertEquals("H[explorer 20|editor 50|properties 30]", f.dock("properties").shares())
        // And one that floated before all of them is not.
        val old = others(row("explorer" to 0.2f, "editor" to 0.5f, "properties" to 0.3f).float("properties", pos, size), DockModelSpec.MOST_GONE)
        assertEquals("H[explorer 29|editor 36|properties 36]", old.dock("properties").shares())
        assertEquals(old, DockLayoutModel.decode(old.encode()))
    }

    @Test fun aGroupCountsFromWhenItsLastPanelWent() {
        val m = dockLayout { split(Horizontal) { stack("explorer", "outline", weight = 0.2f); stack("editor", weight = 0.8f) } }.close("outline")
        val closed = others(others(m, DockModelSpec.MOST_GONE).close("explorer"), 1, "later")
        assertEquals("H[explorer 20|editor 80]", closed.show("explorer").shares())
        // The order survives the text.
        val read = assertNotNull(DockLayoutModel.decode(closed.encode()))
        assertEquals("H[explorer 20|editor 80]", others(read, DockModelSpec.MOST_GONE - 2, "more").show("explorer").shares())
        assertEquals("H[explorer 50|editor 50]", others(read, DockModelSpec.MOST_GONE, "more").show("explorer").shares())
    }

    // ---- floating windows ----

    /** ide() with a window that holds outline 0.3 | (search 0.6 / marks 0.4) 0.7. */
    private fun withWindow() = dockLayout {
        stack("editor")
        floating(pos, size) {
            split(Horizontal) {
                stack("outline", weight = 0.3f)
                split(Vertical, weight = 0.7f) { stack("search", weight = 0.6f); stack("marks", weight = 0.4f) }
            }
        }
    }

    @Test fun insideAFloatingWindowAPanelGetsItsShareBack() {
        val m = withWindow()
        for (some in subsets(listOf("outline", "search", "marks")).filter { it.size in 1..2 }) for (closing in permutations(some)) for (showing in permutations(some)) {
            val back = showing.fold(closing.fold(m) { l, p -> l.close(p) }) { l, p -> l.show(p) }
            assertSameTree(m.floating.single().root, back.floating.single().root, "closed $closing, shown $showing")
        }
    }

    @Test fun aClosedWindowComesBackAsOneWindowWithItsSplits() {
        val m = withWindow()
        val closed = m.closeFloating(m.floating.single().id) { true }
        assertTrue(closed.floating.isEmpty())
        for (showing in permutations(listOf("outline", "search", "marks"))) {
            val back = showing.fold(closed) { l, p -> l.show(p) }
            val w = back.floating.single()
            assertSameTree(m.floating.single().root, w.root, "shown $showing")
            assertEquals(pos to size, w.position to w.size)
            assertEquals("editor", back.shares())
        }
    }

    @Test fun aWindowThatWasMovedAndClosedComesBackWhereItWasLast() {
        val there = DpOffset(20.dp, 30.dp)
        val m = withWindow().close("outline").let { it.setFloatingBounds(it.floating.single().id, there, size) }
        val back = m.closeFloating(m.floating.single().id) { true }.show("marks").show("outline").floating.single()
        assertEquals(there, back.position)
        assertEquals("H[outline 30|marks 70]", shares(back.root))
    }

    @Test fun aWindowOpensWithItsLatestBoundsWhicheverPanelIsShownFirst() {
        val there = DpOffset(700.dp, 500.dp)
        val larger = DpSize(640.dp, 480.dp)
        val m = dockLayout { stack("editor"); floating(pos, size) { split(Horizontal) { stack("w1", weight = 0.4f); stack("w2", weight = 0.6f) } } }
        val moved = m.close("w1").let { it.setFloatingBounds(it.floating.single().id, there, larger) }
        // However the last panel leaves it.
        val gone = mapOf("closed" to moved.close("w2"), "docked" to moved.dock("w2"), "moved" to moved.move("w2", DockTarget.Edge(DockSide.End)))
        for ((how, l) in gone) {
            assertTrue(l.floating.isEmpty())
            val w = l.show("w1").floating.single()
            assertEquals(there to larger, w.position to w.size, "w2 $how, w1 shown first")
        }
        val both = gone.getValue("closed")
        for (order in permutations(listOf("w1", "w2"))) {
            val w = order.fold(both) { l, p -> l.show(p) }.floating.single()
            assertEquals(there to larger, w.position to w.size, "$order")
            assertEquals("H[w1 40|w2 60]", shares(w.root), "$order")
        }
    }

    @Test fun aGroupThatADockedPanelLeavesInAWindowIsRememberedWithItsShare() {
        val m = dockLayout {
            split(Horizontal) { stack("a", weight = 0.3f); stack("editor", weight = 0.7f) }
            floating(pos, size) { split(Horizontal) { stack("w1", weight = 0.2f); stack("w2", weight = 0.8f) } }
        }
        val alone = m.move("a", DockTarget.Tab(m.stackOf("w1")!!.id)).close("w1")
        val back = alone.dock("a").close("a").show("w1")
        assertEquals("H[w1 20|w2 80]", shares(back.floating.single().root))
        assertEquals("H[a 30|editor 70]", back.show("a").shares())
    }

    @Test fun theLatestClosedWindowsAreRememberedWithTheirSharesTheOldestAreNot() {
        var m = dockLayout { stack("editor") }
        for (i in 1..DockModelSpec.MOST_GONE + 2) {
            m = m.float("a$i", pos, size)
            m = m.move("b$i", DockTarget.Split(m.stackOf("a$i")!!.id, DockSide.End))
            m = m.setWeights(m.floating.single().root.id, listOf(0.2f, 0.8f)).close("a$i").close("b$i")
        }
        assertEquals(DockModelSpec.MOST_GONE, m.outlines.size)
        fun shown(i: Int) = m.show("b$i").show("a$i").floating
        for (i in listOf(3, DockModelSpec.MOST_GONE + 2)) assertEquals("H[a$i 20|b$i 80]", shares(shown(i).single().root))
        assertEquals(setOf("a1", "b1"), shown(1).flatMap { f -> stacksOf(f.root).flatMap { it.panels } }.toSet()) // shown all the same
        assertEquals(m, DockLayoutModel.decode(m.encode()))
    }

    // ---- persistence ----

    @Test fun sharesSurviveEncodingAndDecoding() {
        val m = withWindow().let { w -> ide().panels.drop(1).fold(w) { l, p -> if (p in l) l else l.move(p, DockTarget.Edge(DockSide.End)) } }
        val gone = m.close("log").float("properties", pos, size).close("outline").close("terminal").close("search")
        val text = gone.encode()
        val read = assertNotNull(DockLayoutModel.decode(text))
        assertEquals(gone, read)
        assertEquals(text, read.encode())
        for (l in listOf(gone, read)) {
            val back = l.show("terminal").show("search").show("log").show("outline").dock("properties")
            assertSameTree(m.root, back.root, "the main tree")
            assertSameTree(m.floating.single().root, back.floating.single().root, "the window")
        }
    }

    @Test fun whatVersionTwoReadsIsAsItWrote() {
        // 0.2.0 refuses a place of any other length than its own, and passes over a line whose first word it does not know.
        val text = ide().close("explorer").float("properties", pos, size).encode()
        val known = setOf("bt-dock", "main", "float", "hidden", "docked")
        for (line in text.trim().lines()) {
            val t = line.split(' ')
            if (t[0] == "hidden" || t[0] == "docked") assertEquals(13, t.size, line)
            assertTrue(t[0] in known || t[0] == "outline", line)
        }
        // What it makes of the rest, and gives back: the places, and half of the room.
        val old = assertNotNull(DockLayoutModel.decode(text.lines().filter { it.substringBefore(' ') in known }.joinToString("\n")))
        assertEquals("H[explorer 50|V[editor 70|log,terminal 30] 50]", old.show("explorer").shares())
    }

    @Test fun aLayoutWrittenByVersionTwoIsReadAndItsPanelsGetHalfOfTheRoom() {
        val text = """
            bt-dock 1
            main Hn1[0.625:Vn3[0.7:Sn4(*editor),0.3:Sn5(*log,terminal)],0.375:Sn6(*properties)]
            hidden explorer n2 0 - n3 editor Start - - - - -
        """.trimIndent()
        val m = assertNotNull(DockLayoutModel.decode(text))
        assertEquals("H[explorer 31|V[editor 70|log,terminal 30] 31|properties 38]", m.show("explorer").shares())
        // From then on its share is remembered.
        val s = m.show("explorer").let { it.setWeights(it.root!!.id, listOf(0.1f, 0.5f, 0.4f)) }
        assertEquals("H[explorer 10|V[editor 70|log,terminal 30] 50|properties 40]", s.close("explorer").show("explorer").shares())
    }

    @Test fun panelsTheApplicationNoLongerHasDoNotDisturbTheShares() {
        val m = ide().close("explorer").close("log")
        val read = assertNotNull(DockLayoutModel.decode(m.encode(), knownPanels = setOf("explorer", "terminal", "log", "properties")))
        assertEquals("H[terminal 63|properties 38]", read.shares())
        assertEquals("H[explorer 20|terminal 50|properties 30]", read.show("explorer").shares())
        // One that is hidden and unknown leaves nothing behind.
        val without = assertNotNull(DockLayoutModel.decode(m.encode(), knownPanels = m.panels.toSet()))
        assertEquals(DockLayoutModel.decode(without.encode()), without)
        assertTrue("explorer" !in without.encode(), without.encode())
    }

    @Test fun aDamagedOutlineIsLeftOutAndTheLayoutKept() {
        val m = dockLayout {
            split(Horizontal) { stack("a", weight = 0.3f); stack("b", weight = 0.7f) }
            floating(pos, size) { split(Horizontal) { stack("w1", weight = 0.2f); stack("w2", weight = 0.8f) } }
        }.close("a").close("w1")
        val lines = m.encode().trim().lines()
        val i = lines.indexOfFirst { it.startsWith("outline - ") }
        val good = lines[i]
        assertNotNull(good)
        for (bad in listOf(
            "outline", "outline -", "outline - Q", good.dropLast(good.length / 2), good.replace("0.3:", "x:"), good.replace("0.3:", "0:"), good.replace("0.3:", "-1:"),
            good.replace("0.3:", "3e38:"), good.replace("Sn2(", "Sn1("),
            good.replace("0.3:", "NaN:"), good.replace("(*b)", "(*b"), "$good and what a later version has to say", "outline - " + "Hx[1:".repeat(100_000),
        )) {
            val what = bad.take(80)
            val read = assertNotNull(DockLayoutModel.decode(lines.toMutableList().also { it[i] = bad }.joinToString("\n")), what)
            assertEquals(m.root to m.floating, read.root to read.floating, what)
            assertEquals("H[a 50|b 50]", read.show("a").shares(), what) // half, as with none
            assertEquals("H[w1 20|w2 80]", shares(read.show("w1").floating.single().root), what) // the window's outline is another line
        }
    }

    @Test fun droppingPanelsLeavesAModelThatReadsBackAsItself() {
        val m = dockLayout { split(Horizontal) { stack("a", "a2"); stack("b"); stack("c") } }.close("b")
        for (known in subsets(listOf("a", "a2", "b", "c"))) {
            val read = assertNotNull(DockLayoutModel.decode(m.encode(), known.toSet()))
            assertEquals(read, DockLayoutModel.decode(read.encode()), "$known")
        }
    }
}
