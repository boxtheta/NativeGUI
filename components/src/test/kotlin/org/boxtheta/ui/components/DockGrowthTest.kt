package org.boxtheta.ui.components

import org.boxtheta.ui.components.SplitPaneOrientation.Horizontal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** What a dock layout remembers of closed panels has a bound: an application can open and close files all day, and store the layout. */
class DockGrowthTest {
    private fun ide() = dockLayout {
        split(Horizontal) {
            stack("explorer", "outline", weight = 0.2f)
            stack("start", weight = 0.5f)
            stack("properties", weight = 0.3f)
        }
    }

    private val tools = listOf("explorer", "outline", "start", "properties")

    /** [this] after the files [from]..[to] were opened as tabs beside "start" and closed, one after the other, as an application does it. */
    private fun DockState.files(from: Int, to: Int) {
        for (i in from..to) {
            val file = "src/module_$i/file_$i.kt"
            panels = (tools + file).associateWith { DockPanel(it, it) { } }
            move(file, DockTarget.Tab(layout.stackOf("start")!!.id))
            close(file)
            panels = tools.associateWith { DockPanel(it, it) { } }
        }
    }

    @Test fun aStoredLayoutDoesNotGrowWithEveryFileThatWasOpen() {
        val state = DockState(ide())
        state.files(1, 1000)
        val after1000 = state.layout.encode().length
        state.files(1001, 4000)
        val after4000 = state.layout.encode().length
        assertTrue(after1000 < 100_000, "$after1000 characters after 1000 files")
        assertTrue(after4000 < after1000 * 1.1, "$after1000 characters after 1000 files, $after4000 after 4000")
    }

    @Test fun aPanelTheApplicationStillHasFindsBackHoweverManyFilesWereClosedSince() {
        val state = DockState(ide())
        state.panels = tools.associateWith { DockPanel(it, it) { } }
        state.close("properties")
        state.close("outline")
        state.files(1, 1000)
        state.show("properties")
        state.show("outline")
        val root = state.layout.root as DockSplit
        assertEquals(listOf(listOf("explorer", "outline"), listOf("start"), listOf("properties")), root.children.map { (it as DockStack).panels })
        assertEquals(listOf(20, 50, 30), root.weights.map { Math.round(it * 100) })
    }

    @Test fun theFilesClosedLastFindBackAndTheOldestAreForgotten() {
        val state = DockState(ide())
        state.files(1, 1000)
        // The last one was still among the application's panels when it was closed, and is counted from the next change on.
        assertEquals(DockModelSpec.MOST_CLOSED + 1, state.layout.hidden.size)
        state.close("outline")
        assertEquals(DockModelSpec.MOST_CLOSED + 1, state.layout.hidden.size, "the files, and the outline, which the application still has")
        assertTrue("src/module_1000/file_1000.kt" in state.layout.hidden && "src/module_1/file_1.kt" !in state.layout.hidden)
        state.show("src/module_1000/file_1000.kt")
        assertEquals(listOf("start", "src/module_1000/file_1000.kt"), state.layout.stackOf("start")!!.panels)
    }

    @Test fun aLayoutThatIsShownNowhereYetForgetsNothing() {
        val state = DockState(ide())
        for (i in 1..300) {
            state.move("f$i", DockTarget.Tab(state.layout.stackOf("start")!!.id))
            state.close("f$i")
        }
        assertEquals(300, state.layout.hidden.size)
        assertSame(state.layout, state.layout.forgettingTheOldest(state.layout.hidden.keys), "all of them are known")
    }

    /** 0.2.0 to 0.4.1 stored every panel that was ever in the group with each closed one. */
    @Test fun aLayoutThatHasGrownShrinksWhenItIsRead() {
        val m = ide().close("properties")
        val many = (1..2000).joinToString(",") { "f$it" }
        val grown = m.encode().lines().joinToString("\n") { line ->
            if (line.startsWith("hidden properties ")) line.split(' ').toMutableList().also { it[4] = many }.joinToString(" ") else line
        }
        assertTrue(grown.length > 10_000)
        val read = assertNotNull(DockLayoutModel.decode(grown))
        assertTrue(read.encode().length < 1000, "${read.encode().length} characters")
        assertEquals(m.show("properties").root, read.show("properties").root)
    }

    /** Many tabs of one group closed one by one: each remembers its neighbours only, and they come back into one group. */
    @Test fun manyTabsClosedOneByOneComeBackTogether() {
        val tabs = List(40) { "t$it" }
        var m = dockLayout { split(Horizontal) { stack(*tabs.toTypedArray(), weight = 0.4f); stack("other", weight = 0.6f) } }
        for (t in tabs) m = m.close(t)
        assertTrue(m.hidden.values.all { it.siblings.size <= DockModelSpec.MOST_SIBLINGS })
        for (t in tabs.shuffled(kotlin.random.Random(1))) m = m.show(t)
        val root = m.root as DockSplit
        assertEquals(listOf(40, 60), root.weights.map { Math.round(it * 100) })
        assertEquals(tabs.toSet(), (root.children[0] as DockStack).panels.toSet())
    }

    /** The panels with their shares in percent, from the start of the main tree. */
    private fun DockLayoutModel.shares(): List<Pair<String, Int>> =
        (root as DockSplit).let { r -> r.children.zip(r.weights).map { (c, w) -> (c as DockStack).panels.first() to Math.round(w * 100) } }

    @Test fun aNeighbourThatIsForgottenHasNoRoom() {
        val layout = dockLayout {
            split(Horizontal) {
                stack("start", weight = 0.4f)
                stack("sidefile", weight = 0.3f)
                stack("properties", weight = 0.3f)
            }
        }
        val state = DockState(layout)
        val known = listOf("start", "properties")
        state.panels = (known + "sidefile").associateWith { DockPanel(it, it) { } }
        state.close("sidefile")
        state.close("properties")
        val stored = state.layout.encode()
        for (i in 1..300) {
            state.panels = (known + "f$i").associateWith { DockPanel(it, it) { } }
            state.move("f$i", DockTarget.Tab(state.layout.stackOf("start")!!.id))
            state.close("f$i")
        }
        state.panels = known.associateWith { DockPanel(it, it) { } }
        assertTrue("sidefile" !in state.layout.hidden)
        state.show("properties")
        assertEquals(listOf("start" to 57, "properties" to 43), state.layout.shares())
        // The same when the application starts again without that file.
        assertEquals(listOf("start" to 57, "properties" to 43), DockLayoutModel.decode(stored, known.toSet())!!.show("properties").shares())
    }

    @Test fun theApplicationsOwnClosedPanelsAreNotCountedAmongTheFiles() {
        val own = (1..300).map { "tool$it" }
        val state = DockState(dockLayout { stack("start") })
        state.panels = (own + "start" + "file").associateWith { DockPanel(it, it) { } }
        for (p in own + "file") {
            state.move(p, DockTarget.Tab(state.layout.stackOf("start")!!.id))
            state.close(p)
        }
        state.panels = (own + "start").associateWith { DockPanel(it, it) { } }
        state.close("start")
        assertTrue("file" in state.layout.hidden && state.layout.hidden.keys.containsAll(own))
    }

    @Test fun aPanelFindsItsGroupWhenTheGroupMovedAndItsNearestTabsWereClosed() {
        val tabs = (1..20).map { "t$it" }
        var m = dockLayout {
            split(Horizontal) {
                stack(*(tabs + "p").toTypedArray(), weight = 0.5f)
                stack("other", weight = 0.5f)
            }
        }
        m = m.close("p")
        val near = m.hidden.getValue("p").siblings
        assertEquals(DockModelSpec.MOST_SIBLINGS, near.size)
        // The whole group goes to the other end, one tab after the other, and so into a stack of another id.
        m = m.move(tabs.first(), DockTarget.Edge(DockSide.End))
        for (t in tabs.drop(1)) m = m.move(t, DockTarget.Tab(m.stackOf(tabs.first())!!.id))
        for (t in near) m = m.close(t)
        m = m.show("p")
        assertEquals(m.stackOf((tabs - near.toSet()).first())!!.id, m.stackOf("p")!!.id)
    }
}
