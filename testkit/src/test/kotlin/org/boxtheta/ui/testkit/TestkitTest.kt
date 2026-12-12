package org.boxtheta.ui.testkit

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class TestkitTest {
    @Test fun forcedInteractionReportsItsStateWithoutInput() = runComposeUiTest {
        val seen = mutableListOf<Triple<Boolean, Boolean, Boolean>>()
        setBtContent {
            val source = rememberForcedInteraction(ForcedState.Pressed)
            val h by source.collectIsHoveredAsState()
            val p by source.collectIsPressedAsState()
            val f by source.collectIsFocusedAsState()
            seen += Triple(h, p, f)
        }
        waitForIdle()
        assertEquals(Triple(true, true, false), seen.last())
    }

    @Test fun rendererSizesThePngToTheContentAndScale() {
        val r = BtRenderer.render(120, dark = true, scale = 2) {
            Box(Modifier.btProbe("x").size(50.dp, 33.dp).background(Color.Red))
        }
        assertEquals(33, r.heightDp)
        val bmp = Bitmap.makeFromImage(Image.makeFromEncoded(r.png))
        assertEquals(240, bmp.width)
        assertEquals(66, bmp.height)
        assertEquals(0xFFFF0000.toInt(), bmp.getColor(99, 65))
        assertEquals(0xFF000000.toInt(), bmp.getColor(100, 10), "dark surface is #000")
        assertEquals(listOf(org.boxtheta.ui.components.primitives.ProbeBox("x", 0, 0f, 0f, 50f, 33f)), r.boxes)
    }

    @Test fun rendererUsesTheRequestedTheme() {
        var light = Color.Unspecified
        BtRenderer.render(10, dark = false, scale = 1) { light = Bt.colors.surface; Box(Modifier.size(10.dp)) }
        assertEquals(Color(0xFFEEF0F2), light)
    }
}
