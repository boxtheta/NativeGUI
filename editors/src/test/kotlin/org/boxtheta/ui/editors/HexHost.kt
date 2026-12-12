package org.boxtheta.ui.editors

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.testkit.setBtContent

/** A hex editor on a state, between two buttons, with an in-memory clipboard. */
class HexHost(initial: ByteArray) {
    val state = HexEditorState(HexBytes.of(initial))
    val view get() = state.view
    val clipboard = MemoryClipboard()
    var escapesSeen = 0
    val bytes: ByteArray get() = state.bytes.toByteArray()
}

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.showHex(
    h: HexHost,
    toolbar: Boolean = true,
    statusBar: Boolean = true,
    readOnly: Boolean = false,
    resizable: Boolean = true,
    maxSize: Int = Int.MAX_VALUE,
    regions: List<HexRegion> = emptyList(),
    width: Int = 1000,
) {
    setBtContent {
        CompositionLocalProvider(LocalClipboard provides h.clipboard) {
            Column(Modifier.onKeyEvent { e -> if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) { h.escapesSeen++; true } else false }) {
                Button("Before", {}, Modifier.testTag("before"))
                HexEditor(
                    h.state, Modifier.width(width.dp), toolbar = toolbar, statusBar = statusBar, readOnly = readOnly,
                    resizable = resizable, maxSize = maxSize, regions = regions,
                )
                Button("After", {}, Modifier.testTag("after"))
            }
        }
    }
}

fun ComposeUiTest.hexBody(): SemanticsNodeInteraction = onNode(hasContentDescription("Hex editor"))

/** Focuses the body (and waits). */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.focusHex() {
    hexBody().requestFocus()
    waitForIdle()
}

/** Presses [key] with [mods] held on whatever has focus. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.key(key: Key, m1: Key? = null, m2: Key? = null) {
    val mods = listOfNotNull(m1, m2)
    onAllNodes(isRoot()).onFirst().performKeyInput {
        fun go(i: Int) {
            if (i == mods.size) pressKey(key) else withKeyDown(mods[i]) { go(i + 1) }
        }
        go(0)
    }
    waitForIdle()
}

/** Types [text] as key presses (letters, digits, space and a few marks). */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.typeKeys(text: String) {
    for (ch in text) {
        val k = keyOf(ch)
        if (ch.isUpperCase()) key(k, Key.ShiftLeft) else key(k)
    }
}

fun keyOf(ch: Char): Key = when (ch.lowercaseChar()) {
    in 'a'..'z' -> ktKey(ch.lowercaseChar())
    in '0'..'9' -> ktDigit(ch)
    ' ' -> Key.Spacebar
    else -> error("no key for $ch")
}

private fun ktKey(c: Char): Key = listOf(
    Key.A, Key.B, Key.C, Key.D, Key.E, Key.F, Key.G, Key.H, Key.I, Key.J, Key.K, Key.L, Key.M,
    Key.N, Key.O, Key.P, Key.Q, Key.R, Key.S, Key.T, Key.U, Key.V, Key.W, Key.X, Key.Y, Key.Z,
)[c - 'a']

private fun ktDigit(c: Char): Key = listOf(Key.Zero, Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)[c - '0']

/** Types [text] into the focused text field (the cell editor, a search field). */
fun ComposeUiTest.typeInto(text: String) {
    onNode(androidx.compose.ui.test.isFocused() and androidx.compose.ui.test.hasSetTextAction()).performTextInput(text)
    waitForIdle()
}
