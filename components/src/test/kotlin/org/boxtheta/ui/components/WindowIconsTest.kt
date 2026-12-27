package org.boxtheta.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.boxtheta.ui.testkit.setBtContent
import java.awt.Image
import java.awt.image.BufferedImage
import java.awt.image.MultiResolutionImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame

/** A window's icons: the pictures the system gets, and which one the drawn title bar shows (headless). */
@OptIn(ExperimentalTestApi::class)
class WindowIconsTest {
    /** A picture [side] px square, all in [color]. */
    private class Picture(val side: Int, val color: Color) : Painter() {
        override val intrinsicSize = Size(side.toFloat(), side.toFloat())
        override fun DrawScope.onDraw() = drawRect(color)
        override fun toString() = "$side px"
    }

    private val small = Picture(16, Color.Red)
    private val middle = Picture(20, Color.Green)
    private val large = Picture(256, Color.Blue)

    private fun pictures(icon: Painter?, icons: List<Painter>): List<Image> = windowPictures(icon, icons, Density(2f), LayoutDirection.Ltr)

    @Test fun theSystemGetsEachPictureAtItsOwnSize() {
        val images = pictures(null, listOf(large, small, middle))
        assertEquals(listOf(256, 16, 20), images.map { it.getWidth(null) })
        assertEquals(listOf(256, 16, 20), images.map { it.getHeight(null) })
        val colours = listOf(0xFF0000FF, 0xFFFF0000, 0xFF00FF00).map { it.toInt() }
        assertEquals(colours, images.map { assertIs<BufferedImage>(it).getRGB(8, 8) })
    }

    /** AWT asks an image that has variants for the size it wants before it looks for the best one: all would be equal then. */
    @Test fun noneOfThemDrawsItselfAtAnotherSize() {
        assertEquals(0, pictures(null, listOf(small, large)).count { it is MultiResolutionImage })
    }

    @Test fun aSingleIconIsHandedOverAsComposeDoesIt() {
        val image = pictures(small, emptyList()).single()
        assertEquals(192, image.getWidth(null))
        val variant = assertIs<BufferedImage>(assertIs<MultiResolutionImage>(image).getResolutionVariant(32.0, 32.0))
        assertEquals(32, variant.width)
    }

    @Test fun ofBothTheSystemGetsTheSeveralSizes() {
        assertEquals(listOf(16, 256), pictures(middle, listOf(small, large)).map { it.getWidth(null) })
    }

    @Test fun aPainterWithoutASizeMakesOnePicture() {
        assertEquals(listOf(192), pictures(null, listOf(ColorPainter(Color.Red))).map { it.getWidth(null) })
    }

    @Test fun theTitleBarShowsTheSmallestThatIsLargeEnoughElseTheLargest() {
        val icons = listOf(large, small, middle)
        assertSame(small, iconFor(icons, 16))
        assertSame(middle, iconFor(icons, 17))
        assertSame(middle, iconFor(icons, 20))
        assertSame(large, iconFor(icons, 24))
        assertSame(middle, iconFor(listOf(small, middle), 32))
        assertNull(iconFor(emptyList(), 16))
    }

    private var icon by mutableStateOf<Painter?>(null)
    private var icons by mutableStateOf(emptyList<Painter>())

    /** The widths of the pictures the window was given, each time it was. */
    private val given = mutableListOf<List<Int>>()

    private fun ComposeUiTest.window() {
        setBtContent { WindowIcons(icon, icons) { images -> given += images.map { it.getWidth(null) } } }
        waitForIdle()
    }

    @Test fun aChangedIconReachesTheWindow() = runComposeUiTest {
        icon = small
        window()
        assertEquals(listOf(192), given.last())
        icons = listOf(small, middle)
        waitForIdle()
        assertEquals(listOf(16, 20), given.last())
        icon = large // the title bar's; the system has the others
        waitForIdle()
        assertEquals(listOf(16, 20), given.last())
        icons = emptyList()
        waitForIdle()
        assertEquals(listOf(192), given.last())
        icon = null
        waitForIdle()
        assertEquals(emptyList(), given.last())
    }

    /** So that an application can still set `iconImages` itself. */
    @Test fun aWindowWithoutIconsIsLeftAlone() = runComposeUiTest {
        window()
        assertEquals(emptyList(), given)
    }
}
