package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import org.boxtheta.ui.testkit.BtSceneRoot
import org.boxtheta.ui.testkit.setBtContent
import java.awt.EventQueue
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A [ScrollArea] hands the focus on in a coroutine, after the move that brought it. Tab goes through the area's controls
 * wherever that coroutine runs: in its turn on AWT's thread, as in a window, or at once, in the middle of the move, as in
 * Compose's older test host and in a scene without a window.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class ScrollAreaDispatchTest {
    private val stops = listOf("before", "b1", "b2", "b3", "b4", "b5", "b6", "after")

    /** What got the focus, in order. */
    private val heard = mutableListOf<String>()

    @Composable
    private fun Stop(name: String) = Button(name, {}, Modifier.onFocusChanged { if (it.isFocused) heard += name })

    /** "before", an area too low for its six controls, and "after". */
    @Composable
    private fun Controls() = Column {
        Stop("before")
        ScrollArea(Modifier.size(300.dp, 100.dp), label = "area") { Column { for (i in 1..6) Stop("b$i") } }
        Stop("after")
    }

    private fun ComposeUiTest.assertThereAndBack() {
        setBtContent { Controls() }
        fun press(back: Boolean) {
            onAllNodes(isRoot()).onFirst().performKeyInput { if (back) withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } else pressKey(Key.Tab) }
            waitForIdle()
        }
        repeat(stops.size) { press(back = false) }
        repeat(stops.size - 1) { press(back = true) }
        assertEquals(stops + stops.reversed().drop(1), heard)
    }

    @Test fun inTheTestHost() = runComposeUiTest { assertThereAndBack() }

    @Test fun inTheOlderTestHost() = runDesktopComposeUiTest(400, 400) { assertThereAndBack() }

    @Test fun inASceneWithTheQueueOfAWindow() {
        fun onEdt(f: () -> Unit) = EventQueue.invokeAndWait(f)
        lateinit var scene: ImageComposeScene
        onEdt { scene = ImageComposeScene(400, 400, Density(1f), coroutineContext = Dispatchers.Main) { BtSceneRoot(false) { Controls() } } }
        assertEquals(stops, heardIn(scene, ::onEdt))
    }

    @Test fun inASceneWithoutOne() {
        val scene = ImageComposeScene(400, 400, Density(1f)) { BtSceneRoot(false) { Controls() } }
        assertEquals(stops, heardIn(scene) { it() })
    }

    /** What gets the focus in [scene] as Tab is pressed once for each stop; [ui] runs something where the scene lives. */
    private fun heardIn(scene: ImageComposeScene, ui: (() -> Unit) -> Unit): List<String> {
        var now = 0L
        fun frames(n: Int) = repeat(n) { ui { now += 16_000_000; scene.render(now).close() } }
        try {
            frames(5)
            for (stop in stops) {
                for (type in listOf(KeyEventType.KeyDown, KeyEventType.KeyUp)) ui { scene.sendKeyEvent(KeyEvent(Key.Tab, type)) }
                frames(3)
            }
        } finally {
            ui { scene.close() }
        }
        return heard
    }
}
