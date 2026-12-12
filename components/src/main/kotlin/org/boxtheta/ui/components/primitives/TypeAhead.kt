package org.boxtheta.ui.components.primitives

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Type-to-select for lists (Select, Combobox, Menu, TreeView, DataTable), as bundle.js TreeView does it: typed
 * characters collect into a query that resets after [timeoutMillis] without typing; a one-character query
 * searches from the item after the current one, a longer query from the current one, wrapping, skipping
 * disabled items. The timeout runs as a coroutine `delay` in [scope], so it follows the coroutine clock (the
 * Compose test clock in UI tests), never the wall clock.
 */
@Stable
public class TypeAhead(private val scope: CoroutineScope, public val timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS) {
    /** The characters typed since the last reset, lower-cased. */
    public var query: String = ""
        private set

    private var reset: Job? = null

    /** Adds [ch] to the query and restarts the reset timer; returns the query. */
    public fun type(ch: Char): String {
        reset?.cancel()
        query += ch.lowercaseChar()
        reset = scope.launch {
            delay(timeoutMillis)
            query = ""
        }
        return query
    }

    /** Clears the query (e.g. when the list closes). */
    public fun clear() {
        reset?.cancel()
        query = ""
    }

    /**
     * Types the character of [event] (a printable key without Ctrl, Meta or Alt, not Space) and returns the
     * index of the matching item of [labels] counted from [current], or -1 when the key is not for type-ahead
     * or nothing matches.
     */
    public fun onKey(event: KeyEvent, labels: List<String>, current: Int, isEnabled: (Int) -> Boolean = { true }): Int {
        val ch = typeAheadChar(event) ?: return -1
        type(ch)
        return find(labels, current, isEnabled)
    }

    /** The index of the first item of [labels] that starts with the query, searched from [current] as described above. */
    public fun find(labels: List<String>, current: Int, isEnabled: (Int) -> Boolean = { true }): Int {
        val n = labels.size
        if (n == 0 || query.isEmpty()) return -1
        val from = current.coerceAtLeast(-1)
        for (j in 1..n) {
            val i = Math.floorMod(from + if (query.length > 1) j - 1 else j, n)
            if (isEnabled(i) && labels[i].lowercase().startsWith(query)) return i
        }
        return -1
    }

    public companion object {
        /** bundle.js TreeView: the typed string resets after 500 ms (`now - t.t > 500`). */
        public const val DEFAULT_TIMEOUT_MILLIS: Long = 500

        /** The printable character of a key-down [event] for type-ahead, or null (Space, modifiers, non-printing keys). */
        public fun typeAheadChar(event: KeyEvent): Char? {
            if (event.type != KeyEventType.KeyDown || event.isCtrlPressed || event.isMetaPressed || event.isAltPressed) return null
            val cp = event.utf16CodePoint
            if (cp <= ' '.code || cp == 0x7F || cp > 0xFFFF) return null
            return cp.toChar()
        }
    }
}

/** Remembers a [TypeAhead] whose reset timer runs in the composition's coroutine scope. */
@Composable
public fun rememberTypeAhead(timeoutMillis: Long = TypeAhead.DEFAULT_TIMEOUT_MILLIS): TypeAhead {
    val scope = rememberCoroutineScope()
    return remember(scope, timeoutMillis) { TypeAhead(scope, timeoutMillis) }
}
