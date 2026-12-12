package org.boxtheta.ui.theme

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ThemeComposeTest {
    @Test fun twoLineBodyBlockIsTwiceItsLineHeight() = runComposeUiTest {
        setContent {
            BtTheme(dark = false) {
                Column {
                    BtText("One line", Modifier.testTag("one"), style = Bt.type.body)
                    BtText("First line\nSecond line", Modifier.testTag("two"), style = Bt.type.body)
                    BtText("The core shall assert irq_o within 4 clock cycles of a descriptor completing.", Modifier.width(260.dp).testTag("wrapped"), style = Bt.type.body)
                    BtText("1\n2\n3", Modifier.testTag("display"), style = Bt.type.display)
                }
            }
        }
        onNodeWithTag("one").assertHeightIsEqualTo(26.dp)
        onNodeWithTag("two").assertHeightIsEqualTo(52.dp)
        onNodeWithTag("wrapped").assertHeightIsEqualTo(78.dp)
        onNodeWithTag("display").assertHeightIsEqualTo(144.dp)
    }

    @Test fun themeSwitchesAtRuntime() = runComposeUiTest {
        var dark by mutableStateOf(false)
        var seen = ""
        setContent { BtTheme(dark = dark) { seen = Bt.colors.themeId } }
        waitForIdle(); assertEquals("light", seen)
        dark = true
        waitForIdle(); assertEquals("dark", seen)
    }

    @Test fun reducedMotionSnapsTransitions() = runComposeUiTest {
        var normal: Any? = null
        var reduced: Any? = null
        setContent {
            BtTheme(dark = false) { normal = btTween<Float>() }
            BtTheme(dark = false, reducedMotion = true) { reduced = btMoveTween<Float>() }
        }
        waitForIdle()
        assertIs<TweenSpec<Float>>(normal).also { assertEquals(BtMotion.durationFast, it.durationMillis) }
        assertIs<SnapSpec<Float>>(reduced)
    }

    @Composable
    private fun RingProbe(onValue: (Boolean) -> Unit) { onValue(btFocusRingVisible(focused = true)) }

    @Test fun focusRingHiddenBehindModalAndAfterPointerPress() = runComposeUiTest {
        var outside = false
        var inside = false
        lateinit var registry: BtModalRegistry
        lateinit var visibility: BtFocusVisibility
        setContent {
            BtTheme(dark = true) {
                registry = btModalRegistry
                visibility = btFocusVisibility
                Box(Modifier.size(200.dp).btFocusVisibilityTracker().testTag("root")) {
                    RingProbe { outside = it }
                    CompositionLocalProvider(LocalBtModalDepth provides 1) { RingProbe { inside = it } }
                    Box(Modifier.size(10.dp).testTag("focusable").focusable())
                }
            }
        }
        waitForIdle()
        assertTrue(outside, "keyboard modality at start: ring visible")
        val close = registry.open()
        waitForIdle()
        assertFalse(outside, "ring behind an open modal is hidden")
        assertTrue(inside, "ring inside the modal is visible")
        close()
        waitForIdle()
        assertTrue(outside)
        onNodeWithTag("root").performMouseInput { click() }
        waitForIdle()
        assertFalse(visibility.keyboardModality)
        assertFalse(outside, "ring hidden after a pointer press")
        onNodeWithTag("focusable").requestFocus()
        onNodeWithTag("focusable").performKeyInput { pressKey(Key.A) }
        waitForIdle()
        assertTrue(visibility.keyboardModality)
        assertTrue(outside, "ring visible again after a key press")
    }

    @Test fun nestedThemesShareFocusState() = runComposeUiTest {
        var outer: BtFocusVisibility? = null
        var inner: BtFocusVisibility? = null
        setContent {
            BtTheme(dark = true) {
                outer = btFocusVisibility
                BtTheme(dark = false) { inner = btFocusVisibility; Box(Modifier.fillMaxSize()) }
            }
        }
        waitForIdle()
        assertTrue(outer === inner)
    }
}
