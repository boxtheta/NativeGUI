package org.boxtheta.ui.testkit

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.key
import java.awt.Canvas
import java.awt.event.KeyEvent as AwtKeyEvent

/**
 * The key event a component gets in a window when the key with the code [code] (a `VK_` one) is pressed: an AWT event,
 * turned into Compose's by Compose itself. Some of Compose's constants have codes that no such event ever has
 * (`Key.Menu`), and a test that presses those shows nothing about the real key.
 */
public fun pressFromAwt(code: Int, modifiers: Int = 0): KeyEvent {
    val awt = AwtKeyEvent(Canvas(), AwtKeyEvent.KEY_PRESSED, 0L, modifiers, code, AwtKeyEvent.CHAR_UNDEFINED)
    // Compose's own way from the one to the other; it is internal there.
    val convert = Class.forName("androidx.compose.ui.input.key.KeyEvent_desktopKt").getMethod("toComposeEvent", AwtKeyEvent::class.java)
    return KeyEvent(convert.invoke(null, awt))
}

/** The Menu key as a window sends it: for tests that press it. It is not Compose's `Key.Menu`. */
public val MenuKey: Key = pressFromAwt(AwtKeyEvent.VK_CONTEXT_MENU).key
