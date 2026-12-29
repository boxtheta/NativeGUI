package org.boxtheta.ui.editors

import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.utf16CodePoint
import org.boxtheta.ui.theme.BtPlatform
import java.awt.event.KeyEvent.CHAR_UNDEFINED
import java.awt.event.KeyEvent.VK_DEAD_GRAVE
import java.awt.event.KeyEvent.VK_DEAD_SEMIVOICED_SOUND

/** The systems whose keyboards use Ctrl, Cmd and Alt in different ways. The editors' tests set one; else it is [current]. */
internal enum class KeySystem {
    Mac,
    Windows,
    Other;

    companion object {
        val current: KeySystem = when {
            BtPlatform.isMac -> Mac
            System.getProperty("os.name").startsWith("Windows") -> Windows
            else -> Other
        }
    }
}

/**
 * The character that [e] types, or null for a key that types none. AWT gives a key without one (Shift alone, F1) the
 * character U+FFFF, which Compose passes on.
 */
internal fun typedCharacter(e: KeyEvent): Int? =
    e.utf16CodePoint.takeUnless { it == CHAR_UNDEFINED.code || Character.isISOControl(it) }

/**
 * True when [e] types a sign with AltGr on Windows, which reports it as Ctrl with Alt, or with Option on macOS: that is
 * typing, as in a text field, and no shortcut. Elsewhere AltGr is neither Ctrl nor Alt, and Alt with a letter types nothing.
 * A space (AltGr or Option with Space types one that does not break) and an accent that waits for its letter do not count.
 */
internal fun typesWithAlt(e: KeyEvent, system: KeySystem): Boolean {
    if (!e.isAltPressed || e.isMetaPressed || e.isCtrlPressed != (system == KeySystem.Windows) || system == KeySystem.Other) return false
    val char = typedCharacter(e) ?: return false
    return !Character.isSpaceChar(char) && e.key.nativeKeyCode !in VK_DEAD_GRAVE..VK_DEAD_SEMIVOICED_SOUND
}
