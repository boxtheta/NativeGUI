package org.boxtheta.ui.components

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Where submenus go (found in a real window: a second level near the right edge opened back over the first list). */
class SubmenuPositionProviderTest {
    private val window = IntSize(640, 420)
    private val size = IntSize(200, 96)

    @Test fun aSubmenuGoesAfterItsRowAndFlipsWhenThereIsNoRoom() {
        val p = SubmenuPositionProvider(4)
        assertEquals(IntOffset(300, 96), p.calculatePosition(IntRect(100, 100, 300, 132), window, LayoutDirection.Ltr, size))
        assertFalse(p.flipped)
        assertEquals(IntOffset(236, 96), p.calculatePosition(IntRect(436, 100, 636, 132), window, LayoutDirection.Ltr, size))
        assertTrue(p.flipped)
    }

    @Test fun theNextLevelOfAFlippedSubmenuGoesOnTheSameWay() {
        val first = SubmenuPositionProvider(4)
        first.calculatePosition(IntRect(436, 100, 636, 132), window, LayoutDirection.Ltr, size) // flipped: at 236
        val second = SubmenuPositionProvider(4, parent = first)
        // Room after the row (436 + 200 <= 640), but it would cover the first list: it goes before, at 36.
        assertEquals(IntOffset(36, 128), second.calculatePosition(IntRect(236, 132, 436, 164), window, LayoutDirection.Ltr, size))
        assertTrue(second.flipped)
        // Without room before it, it goes after after all.
        val third = SubmenuPositionProvider(4, parent = second)
        assertEquals(236, third.calculatePosition(IntRect(36, 132, 236, 164), window, LayoutDirection.Ltr, size).x)
        assertFalse(third.flipped)
    }

    @Test fun anUnflippedParentChangesNothing() {
        val first = SubmenuPositionProvider(4)
        first.calculatePosition(IntRect(0, 100, 200, 132), window, LayoutDirection.Ltr, size)
        val second = SubmenuPositionProvider(4, parent = first)
        assertEquals(400, second.calculatePosition(IntRect(200, 132, 400, 164), window, LayoutDirection.Ltr, size).x)
    }
}
