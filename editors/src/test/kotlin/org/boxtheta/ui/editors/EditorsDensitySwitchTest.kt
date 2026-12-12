package org.boxtheta.ui.editors

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.renderAtDensities
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The editors after a density change made in place (a window moving between a 2x and a 1x display) draw exactly
 * what they draw composed fresh at the new density (see the components' DensitySwitchTest).
 */
class EditorsDensitySwitchTest {
    private val cases: Map<String, @Composable () -> Unit> = mapOf(
        "HexEditor" to {
            val state = remember { HexEditorState(HexBytes.of(ByteArray(80) { (it * 7).toByte() })) }
            HexEditor(state, Modifier.width(900.dp))
        },
        "HexEditorCompact" to {
            val state = remember { HexEditorState(HexBytes.of(ByteArray(40) { it.toByte() })) }
            Column { HexEditor(state, Modifier.width(520.dp), toolbar = HexEditorToolbar.Compact) }
        },
        "TableEditor" to {
            val state = remember { TableEditorState(TableFixtures.channels).apply { view.select(0, 0, 1, 1) } }
            TableEditor(state, Modifier.width(800.dp))
        },
    )

    private fun check(from: Float, to: Float) {
        val failures = mutableListOf<String>()
        val dir = File(System.getProperty("boxtheta.scratch") ?: "build/test-renders", "density-switch")
        cases.forEach { (name, content) ->
            val w = 960 * 2
            val h = 560 * 2
            val switched = renderAtDensities(w, h, listOf(from, to), savePng = File(dir, "$name-${from}to$to.png")) { content() }
            val fresh = renderAtDensities(w, h, listOf(to), savePng = File(dir, "$name-$to.png")) { content() }
            val diff = switched.diff(fresh)
            if (diff != 0) failures += "$name: $diff px differ in ${switched.diffBounds(fresh)!!.joinToString()}"
        }
        assertTrue(failures.isEmpty(), "after ${from}x → ${to}x in place, differs from a fresh ${to}x render:\n" + failures.joinToString("\n"))
    }

    @Test fun twoToOneEqualsFreshOne() = check(2f, 1f)

    @Test fun oneToTwoEqualsFreshTwo() = check(1f, 2f)
}
