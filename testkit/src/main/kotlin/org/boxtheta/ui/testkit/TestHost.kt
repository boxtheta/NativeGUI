package org.boxtheta.ui.testkit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import org.boxtheta.ui.components.primitives.LocalOverlayStack
import org.boxtheta.ui.components.primitives.OverlayStack
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtTheme
import org.boxtheta.ui.theme.btFocusVisibilityTracker

/**
 * The root every BoxTheta scene needs: [BtTheme], a fresh overlay stack, the focus-visibility tracker and the
 * `surface` ground (the browser page's body background). Used by tests, the headless renderer and the gallery.
 */
@Composable
public fun BtSceneRoot(dark: Boolean, reducedMotion: Boolean = false, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    BtTheme(dark = dark, reducedMotion = reducedMotion) {
        CompositionLocalProvider(LocalOverlayStack provides androidx.compose.runtime.remember { OverlayStack() }) {
            Box(modifier.background(Bt.colors.surface).btFocusVisibilityTracker()) { content() }
        }
    }
}

/** Sets [content] as the test's content inside [BtSceneRoot], filling the test window. */
@OptIn(ExperimentalTestApi::class)
public fun ComposeUiTest.setBtContent(dark: Boolean = false, reducedMotion: Boolean = false, content: @Composable () -> Unit) {
    setContent { BtSceneRoot(dark, reducedMotion, Modifier.fillMaxSize(), content) }
}
