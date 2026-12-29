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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.testkit.setBtContent

/** A table editor on a state, between two buttons, with an in-memory clipboard. */
class TableHost(initial: Table = TableFixtures.channels, filter: (Table, TableEdit) -> TableEdit? = { _, e -> e }) {
    val state = TableEditorState(initial, filter)
    val view get() = state.view
    val table get() = state.table
    val clipboard = MemoryClipboard()
    var escapesSeen = 0
    fun cell(r: Int, c: Int) = state.table.cell(r, c)
}

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.showTable(
    h: TableHost,
    toolbar: Boolean = false,
    statusBar: Boolean = false,
    readOnly: Boolean = false,
    columnsEditable: Boolean = true,
    rowsEditable: Boolean = true,
    maxRows: Int = Int.MAX_VALUE,
    firstRowNumber: Int = 1,
    maxVisibleRows: Int = TableEditorDefaults.MAX_VISIBLE_ROWS,
    width: Int = 720,
    rtl: Boolean = false,
) {
    setBtContent {
        CompositionLocalProvider(LocalClipboard provides h.clipboard, LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            Column(Modifier.onKeyEvent { e -> if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) { h.escapesSeen++; true } else false }) {
                Button("Before", {}, Modifier.testTag("before"))
                TableEditor(
                    h.state, Modifier.width(width.dp), toolbar = toolbar, statusBar = statusBar, readOnly = readOnly,
                    columnsEditable = columnsEditable, rowsEditable = rowsEditable, maxRows = maxRows, firstRowNumber = firstRowNumber,
                    maxVisibleRows = maxVisibleRows,
                )
                Button("After", {}, Modifier.testTag("after"))
            }
        }
    }
    waitForIdle()
}

fun ComposeUiTest.grid(): SemanticsNodeInteraction = onNode(hasContentDescription("Table editor"))

/** The node of cell [name] ("B3"). */
fun ComposeUiTest.cellNode(name: String): SemanticsNodeInteraction = onNode(hasContentDescription("$name, ", substring = true))

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.focusGrid() {
    grid().requestFocus()
    waitForIdle()
}
