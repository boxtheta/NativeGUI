package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonVariant
import org.boxtheta.ui.components.CodeBlock
import org.boxtheta.ui.components.Dialog
import org.boxtheta.ui.components.TextField
import org.boxtheta.ui.editors.Table
import org.boxtheta.ui.editors.TableAlign
import org.boxtheta.ui.editors.TableColumn
import org.boxtheta.ui.editors.TableColumnType
import org.boxtheta.ui.editors.TableEditor
import org.boxtheta.ui.editors.TableEditorState
import org.boxtheta.ui.editors.TableEditorView
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.GalleryVariant
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

/**
 * TableEditor has only a picture card in the design system (no web preview), so it is in [org.boxtheta.ui.gallery.GalleryPages.withoutBrowserReference]:
 * the reference section reproduces the approved mockup's state (a 4-row channel table, B2:C3 selected with B3 being
 * edited, B4 holding "abc" in a number column). The open choice list and the context menu are variant captures.
 */
val TableEditorPage = GalleryPage(
    name = "TableEditor",
    reference = { TableEditorReference() },
    states = { TableEditorStates() },
    variants = listOf(
        GalleryVariant("TableEditor-choice-list", 320) { TableEditorChoiceList() },
        GalleryVariant("TableEditor-context-menu", 520) { TableEditorContextMenu() },
    ),
)

object TableEditorExample {
    val columns = listOf(
        TableColumn("name", "Channel", TableColumnType.Text, width = 176.dp, required = true),
        TableColumn("v", "Voltage", TableColumnType.Number("0", "60", 3), width = 152.dp),
        TableColumn("mode", "Mode", TableColumnType.Choice(listOf("auto", "manual", "off")), width = 144.dp),
        TableColumn("on", "Enabled", TableColumnType.Boolean, width = 120.dp),
    )

    val channels = Table(
        columns,
        listOf(
            listOf("core0.vdd", "0.850", "auto", "true"),
            listOf("core1.vdd", "0.850", "auto", "true"),
            listOf("io.vddq", "1.200", "manual", "false"),
            listOf("aux.v3v3", "abc", "off", "false"),
        ),
    )

    /** A column the application validates (hex u64) and exact numbers past 2^53. */
    val custom = Table(
        listOf(
            TableColumn("reg", "Register", TableColumnType.Text, width = 160.dp),
            TableColumn(
                "addr", "Address",
                TableColumnType.Custom("hex u64", { t -> if (t.matches(Regex("0x[0-9A-Fa-f]{1,16}"))) null else "not a hex u64 (0x…)" }, TableAlign.End, placeholder = "0x…"),
                width = 200.dp,
            ),
            TableColumn("count", "Count", TableColumnType.Number("0", "18446744073709551615", 0), width = 240.dp),
        ),
        listOf(
            listOf("CTRL", "0x0000000040021000", "9007199254740993"),
            listOf("STATUS", "0x40021004", "18446744073709551615"),
            listOf("SPARE", "", "18446744073709551616"),
            listOf("BAD", "40021008", ""),
        ),
    )

    fun reference(): TableEditorState = TableEditorState(channels).apply {
        view.select(2, 1, 1, 2)
        view.edit("1.25")
    }
}

@Composable
fun TableEditorReference() {
    val state = remember { TableEditorExample.reference() }
    BtStackLayout {
        TableEditor(state, Modifier.fillMaxWidth(), onImportRequest = {}, onExportRequest = {})
    }
}

@Composable
fun TableEditorChoiceList() {
    val state = remember { TableEditorState(TableEditorExample.channels).apply { view.select(1, 2); view.openChoices() } }
    BtStackLayout {
        TableEditor(state, Modifier.fillMaxWidth(), toolbar = false)
    }
}

@Composable
fun TableEditorContextMenu() {
    val state = remember { TableEditorState(TableEditorExample.channels).apply { view.select(1, 0); view.openMenu(DpOffset(220.dp, 92.dp)) } }
    BtStackLayout {
        TableEditor(state, Modifier.fillMaxWidth(), toolbar = false)
    }
}

/**
 * A column selected, a range, every column type with a custom one, read-only, locked structure with 0-based rows,
 * zebra rows, empty (no rows, no columns), the first consumer's dialog, and a live editor with CSV export.
 */
@Composable
fun TableEditorStates() {
    val ex = TableEditorExample
    BtStackLayout {
        StatesSection("A column selected (click its header)") {
            val state = remember { TableEditorState(ex.channels).apply { view.select(0, 1, 3, 1) } }
            TableEditor(state, Modifier.fillMaxWidth(), toolbar = false)
        }
        StatesSection("A range selected (drag, or Shift+arrows)") {
            val state = remember { TableEditorState(ex.channels).apply { view.select(0, 0, 1, 2) } }
            TableEditor(state, Modifier.fillMaxWidth(), toolbar = false)
        }
        StatesSection("Column types: text, number, choice, checkbox; a custom (application-validated) hex u64, exact u64 counts") {
            val state = remember { TableEditorState(ex.custom).apply { view.select(0, 2) } }
            TableEditor(state, Modifier.fillMaxWidth(), toolbar = false)
        }
        StatesSection("Read-only") {
            val state = remember { TableEditorState(ex.channels) }
            TableEditor(state, Modifier.fillMaxWidth(), readOnly = true)
        }
        StatesSection("Locked structure (no add, delete, move, rename or retype), rows numbered from 0") {
            val state = remember { TableEditorState(ex.channels).apply { view.select(3, 1) } }
            TableEditor(state, Modifier.fillMaxWidth(), columnsEditable = false, rowsEditable = false, firstRowNumber = 0)
        }
        StatesSection("Zebra rows") {
            val state = remember { TableEditorState(ex.channels) }
            TableEditor(state, Modifier.fillMaxWidth(), toolbar = false, statusBar = false, zebra = true)
        }
        StatesSection("Empty: no rows (the new-row line), and no columns") {
            val noRows = remember { TableEditorState(Table(ex.columns)) }
            val noColumns = remember { TableEditorState(Table.Empty) }
            Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
                TableEditor(noRows, Modifier.fillMaxWidth(), toolbar = false)
                TableEditor(noColumns, Modifier.fillMaxWidth(), toolbar = false, statusBar = false)
            }
        }
        StatesSection("In a 560 dp dialog: one column, five rows, numbered from 0") {
            val state = remember {
                TableEditorState(
                    Table(listOf(TableColumn("v", "Value")), listOf("C:\\Windows", "C:\\Windows\\System32", "%SystemRoot%\\Fonts", "D:\\Tools", "").map { listOf(it) }),
                )
            }
            Dialog(
                "Edit multi-string value", Modifier.width(560.dp), inline = true,
                actions = {
                    Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
                        Button("Cancel", {}, variant = ButtonVariant.Secondary)
                        Button("OK", {}, variant = ButtonVariant.Primary)
                    }
                },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
                    BtText("Value name: Path (REG_MULTI_SZ)", style = Bt.type.bodySm, color = Bt.colors.inkMuted)
                    TableEditor(state, Modifier.fillMaxWidth(), toolbar = false, statusBar = false, firstRowNumber = 0, columnsEditable = false)
                }
            }
        }
        StatesSection("A mixed form in a 560 dp dialog: Dialog(fieldMaxWidth = Dp.Unspecified) lets the TextField span the body like the TableEditor; rows from 0, and the state's firstProblem.describe() names the cell as the gutter does") {
            val state = remember {
                TableEditorState(
                    Table(
                        listOf(TableColumn("name", "Channel", required = true), TableColumn("v", "Voltage", TableColumnType.Number("0", "60", 3))),
                        listOf(listOf("core0.vdd", "0.850"), listOf("io.vddq", "1.2x"), listOf("aux.v3v3", "3.300")),
                    ),
                    view = TableEditorView(firstRowNumber = 0),
                )
            }
            var name by remember { mutableStateOf("Rails") }
            Dialog(
                "Edit rail table", Modifier.width(560.dp), inline = true, fieldMaxWidth = Dp.Unspecified,
                actions = {
                    Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
                        Button("Cancel", {}, variant = ButtonVariant.Secondary)
                        Button("Save rails", {}, variant = ButtonVariant.Primary, enabled = state.isValid)
                    }
                },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
                    TextField("Value name", Modifier.fillMaxWidth(), value = name, onChange = { name = it })
                    TableEditor(state, Modifier.fillMaxWidth(), toolbar = false, statusBar = false, columnsEditable = false)
                    state.firstProblem?.let { BtText(it.describe(), style = Bt.type.bodySm, color = Bt.colors.fault) }
                }
            }
        }
        StatesSection("Live: edit, paste (TSV), Export shows the CSV") {
            val state = remember { TableEditorState(ex.channels) }
            var csv by remember { mutableStateOf<String?>(null) }
            Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
                TableEditor(state, Modifier.fillMaxWidth(), onExportRequest = { csv = state.table.toCsv() }, maxVisibleRows = 8)
                csv?.let { CodeBlock(it, filename = "channels.csv") }
            }
        }
    }
}
