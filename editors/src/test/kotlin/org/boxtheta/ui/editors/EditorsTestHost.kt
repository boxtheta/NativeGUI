package org.boxtheta.ui.editors

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.NativeClipboard
import androidx.compose.ui.platform.asAwtTransferable
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import org.boxtheta.ui.theme.BtPlatform
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.io.File

/** Where render and performance tests write what they made (build/test-renders). */
fun scratch(name: String): File = File(System.getProperty("boxtheta.scratch") ?: "build/test-renders", name).also { it.parentFile.mkdirs() }

/** The test host has no system clipboard: an in-memory one. */
@OptIn(ExperimentalComposeUiApi::class)
class MemoryClipboard : Clipboard {
    var entry: ClipEntry? = null
    override suspend fun getClipEntry(): ClipEntry? = entry
    override suspend fun setClipEntry(clipEntry: ClipEntry?) { entry = clipEntry }

    /** A text field's own menu asks this one what there is to paste. */
    override val nativeClipboard: NativeClipboard get() = java.awt.datatransfer.Clipboard("test").also { it.setContents(entry?.asAwtTransferable ?: StringSelection(""), null) }

    var text: String?
        get() = entry?.asAwtTransferable?.getTransferData(DataFlavor.stringFlavor) as String?
        set(value) { entry = value?.let { ClipEntry(StringSelection(it)) } }
}

/** The platform's primary shortcut modifier: Cmd on macOS, Ctrl elsewhere. */
val primaryKey: Key get() = if (BtPlatform.isMac) Key.MetaLeft else Key.CtrlLeft

/** Presses [key] on [node] with the [modifiers] held. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.press(node: SemanticsNodeInteraction, key: Key, m1: Key? = null, m2: Key? = null) {
    val modifiers = listOfNotNull(m1, m2)
    node.performKeyInput {
        fun go(i: Int) {
            if (i == modifiers.size) pressKey(key) else withKeyDown(modifiers[i]) { go(i + 1) }
        }
        go(0)
    }
    waitForIdle()
}

/** The node's state description (summary and the last announcement). */
fun SemanticsNodeInteraction.stateText(): String = fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription) ?: ""

/**
 * Presses [key] as AWT reports it, with [char] for its character: U+FFFF (`CHAR_UNDEFINED`) for a key that types
 * none, which the test's own key input never sends. Returns whether anything consumed the press.
 */
@OptIn(InternalComposeUiApi::class, ExperimentalTestApi::class)
fun ComposeUiTest.awtKey(key: Key, char: Int = 0xFFFF, shift: Boolean = false): Boolean {
    val e = KeyEvent(key, KeyEventType.KeyDown, codePoint = char, isShiftPressed = shift)
    return runOnUiThread { (this as SkikoComposeUiTest).scene.sendKeyEvent(e) }.also { waitForIdle() }
}
