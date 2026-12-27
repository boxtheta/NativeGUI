package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toPainter
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberDialogState
import androidx.compose.ui.window.rememberWindowState
import org.boxtheta.ui.testkit.WindowTestHarness
import org.junit.Assume.assumeFalse
import java.awt.GraphicsEnvironment
import java.awt.Window
import java.awt.image.BufferedImage
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The pictures real windows have for the system: a [BtWindow]'s, a [BtDialogWindow]'s and a floating dock window's
 * (run by `./gradlew :components:windowTest`; skipped headless).
 */
class WindowIconsWindowTest {
    private lateinit var h: WindowTestHarness
    private var icon by mutableStateOf<Painter?>(null)
    private var icons by mutableStateOf(emptyList<Painter>())

    private fun picture(side: Int): Painter = BufferedImage(side, side, BufferedImage.TYPE_INT_ARGB).toPainter()

    @BeforeTest fun setUp() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        h = WindowTestHarness()
    }

    @AfterTest fun tearDown() {
        if (::h.isInitialized) h.close()
    }

    private fun assertPictures(vararg sides: Int, of: () -> Window) {
        assertTrue(h.eventually { of().iconImages.map { it.getWidth(null) } == sides.toList() }, "${h.onEdt { of().iconImages.map { it.getWidth(null) } }}")
    }

    @Test fun aWindowHasItsIconsAndFollowsTheirChanges() {
        icons = listOf(picture(16), picture(48))
        var shown by mutableStateOf(false)
        h.start {
            BtWindow(
                {}, rememberWindowState(position = WindowPosition(80.dp, 80.dp), size = DpSize(520.dp, 340.dp)), "Icons",
                icon = icon, dark = false, visible = shown, icons = icons,
            ) {
                LaunchedEffect(Unit) {
                    h.attach(window)
                    shown = true
                }
                Box { }
            }
        }
        assertPictures(16, 48) { h.window }
        icon = picture(32) // the title bar's: the system keeps the others
        h.settle(300)
        assertPictures(16, 48) { h.window }
        icons = emptyList()
        assertPictures(192) { h.window }
        icon = null
        assertPictures { h.window }
    }

    @Test fun soHaveADialogWindowAndAFloatingPanel() {
        icons = listOf(picture(16), picture(48))
        val state = DockState(dockLayout { stack("explorer", "log") })
        val panels = listOf("explorer", "log").map { DockPanel(it, it) { Box { } } }
        var shown by mutableStateOf(false)
        var dialogShown by mutableStateOf(false)
        h.start {
            BtWindow(
                {}, rememberWindowState(position = WindowPosition(80.dp, 80.dp), size = DpSize(520.dp, 340.dp)), "Icons",
                dark = false, visible = shown,
            ) {
                LaunchedEffect(Unit) {
                    h.attach(window)
                    shown = true
                }
                DockLayout(state, panels, Modifier.fillMaxSize(), floatingIcons = icons)
                BtDialogWindow(
                    {}, rememberDialogState(position = WindowPosition(640.dp, 80.dp), size = DpSize(300.dp, 160.dp)), "Dialog",
                    dark = false, visible = dialogShown, modal = false, icons = icons,
                ) {
                    LaunchedEffect(Unit) {
                        window.isAutoRequestFocus = false
                        dialogShown = true
                    }
                    Box { }
                }
            }
        }
        val dialog = h.awaitDialog()
        assertPictures(16, 48) { dialog }
        h.onEdt { state.float("log") }
        assertTrue(h.eventually(5000) { h.composeWindows().size == 3 }, "the panel's window opened")
        val floating = h.composeWindows().single { it !== dialog && it !== h.window }
        assertPictures(16, 48) { floating }
        assertEquals(emptyList(), h.onEdt { h.window.iconImages }, "the main window was given none")
    }
}
