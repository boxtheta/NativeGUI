package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.DataTable
import org.boxtheta.ui.components.DataTableCellText
import org.boxtheta.ui.components.Badge
import org.boxtheta.ui.components.rememberDataTableScroller
import org.boxtheta.ui.components.ContextMenu
import org.boxtheta.ui.components.DataTableColumn
import org.boxtheta.ui.components.DataTableRowInk
import org.boxtheta.ui.components.DataTableRowStyle
import org.boxtheta.ui.components.DataTableRowTone
import org.boxtheta.ui.components.DataTableSelectionMode
import org.boxtheta.ui.components.MenuItem
import org.boxtheta.ui.components.DataTableSort
import org.boxtheta.ui.components.SortDirection
import org.boxtheta.ui.components.Status
import org.boxtheta.ui.components.StatusPill
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.BtSpace

val DataTablePage = GalleryPage(
    name = "DataTable",
    reference = { DataTableReference() },
    states = { DataTableStates() },
)

private class Regression(val id: String, val t: String, val state: Status, val seeds: String, val fails: String, val cov: String)

private val regressionColumns = listOf(
    DataTableColumn<Regression>("t", "Test", { it.t }, mono = true),
    DataTableColumn("state", "State", { it.state }, text = { it.state.word }, render = { v, _ -> StatusPill(v as Status) }),
    DataTableColumn("seeds", "Seeds", { it.seeds }, numeric = true),
    DataTableColumn("fails", "Fails", { it.fails }, numeric = true),
    DataTableColumn("cov", "Coverage %", { it.cov }, numeric = true),
)

private val regressionRows = listOf(
    Regression("t1", "dma_basic", Status.Nominal, "200", "0", "98.7"),
    Regression("t2", "dma_backpressure", Status.Caution, "200", "2", "91.2"),
    Regression("t3", "dma_err_inject", Status.Fault, "200", "41", "84.0"),
)

private class Param(val id: String, val name: String, val type: String, val value: String, val bytes: Int)

private val paramColumns = listOf(
    DataTableColumn<Param>("name", "Name", { it.name }, mono = true, sortable = true),
    DataTableColumn("type", "Type", { it.type }, mono = true, sortable = true),
    DataTableColumn("value", "Value", { it.value }, mono = true),
    DataTableColumn("size", "Size", { it.bytes }, numeric = true, sortable = true, sortValue = { it.bytes }, text = { "${it.bytes} B" },
        render = { _, r -> BtText("${r.bytes} B") }),
)

private val paramRows = listOf(
    Param("mtu", "mtu", "u32", "1500", 4),
    Param("dhcp", "dhcp", "bool", "true", 1),
    Param("mac", "mac", "bytes", "02 00 5e 10 a4 01", 6),
    Param("label", "label", "string", "uplink", 6),
)

/** preview.html `Picker`: selectable and sortable, sorted by name; Enter or double-click opens a row. */
@Composable
private fun Picker() {
    var selected by remember { mutableStateOf<Any>("mtu") }
    var opened by remember { mutableStateOf("—") }
    DataTable(
        paramColumns, paramRows, rowId = { it.id },
        caption = "Selectable and sortable. Opened: $opened",
        selectedId = selected,
        onSelect = { selected = it },
        onActivate = { opened = it.toString() },
        defaultSort = DataTableSort("name", SortDirection.Asc),
    )
}

/** design-system/components/DataTable/preview.html, instance for instance. */
@Composable
fun DataTableReference() {
    BtStackLayout {
        DataTable(
            regressionColumns, regressionRows, rowId = { it.id },
            caption = "Nightly regression · dma_core · 2026-09-23T02:00Z",
            selectedId = "t2",
        )
        Picker()
    }
}

private class Signal(val index: Int) {
    val id = "sig$index"
    val name = "core${index % 2}.${channels[index % channels.size]}[${index / channels.size}]"
    val value = ((index * 7919) % 100000) / 100.0
    val unit = units[index % channels.size]
    companion object {
        val channels = listOf("vdd_0v85", "temp_die", "clk_skew", "lat_p99")
        val units = listOf("V", "°C", "ps", "ns")
    }
}

private val signals = List(10_000) { Signal(it) }
private val signalColumns = listOf(
    DataTableColumn<Signal>("name", "Signal", { it.name }, mono = true, sortable = true),
    DataTableColumn("unit", "Unit", { it.unit }),
    DataTableColumn("value", "Value", { it.value }, numeric = true, sortable = true, text = { String.format(java.util.Locale.ROOT, "%.2f", it.value) },
        render = { _, r -> BtText(String.format(java.util.Locale.ROOT, "%.2f", r.value)) }),
)

/** Remaining states: a static unsorted table, descending sort, an empty table and a 10 000-row virtualised table. */
@Composable
fun DataTableStates() {
    BtStackLayout {
        StatesSection("Static: no selection, no caption") {
            DataTable(regressionColumns, regressionRows, rowId = { it.id })
        }
        StatesSection("Sorted descending by a numeric column (sortValue), nothing selected yet") {
            var selected by remember { mutableStateOf<Any?>(null) }
            DataTable(
                paramColumns, paramRows, rowId = { it.id },
                selectedId = selected, onSelect = { selected = it },
                defaultSort = DataTableSort("size", SortDirection.Desc),
                caption = "Space or a click selects; ↓ with nothing selected selects the second row, as bundle.js does.",
            )
        }
        StatesSection("Zebra rows (library extension, not in the design system): rows alternate the supplement tokens table-zebra-a and table-zebra-b, sorted, one selected") {
            var selected by remember { mutableStateOf<Any?>("mac") }
            DataTable(
                paramColumns, paramRows, rowId = { it.id },
                selectedId = selected, onSelect = { selected = it },
                defaultSort = DataTableSort("name", SortDirection.Asc),
                zebra = true,
                caption = "zebra = true: the stripes follow the displayed order; hover and the selection paint over them.",
            )
        }
        StatesSection("captionInset (library extension): the caption starts level with the first column's text, not at the table's edge") {
            DataTable(
                paramColumns, paramRows, rowId = { it.id },
                captionInset = true,
                caption = "captionInset = true: inset by the cells' padding (space-3) on both sides.",
            )
        }
        StatesSection("dense (library extension): 24 dp rows for a tool panel, the header's too; a StatusPill makes its row 28.5 dp, a Badge fits. onSelectBy says what selected the row") {
            DenseValues()
            DataTable(regressionColumns, regressionRows, rowId = { it.id }, selectedId = "t2", dense = true)
        }
        StatesSection("Empty") {
            DataTable(paramColumns, emptyList(), rowId = { it.id }, caption = "No parameters.")
        }
        StatesSection("10 000 rows, virtualised: ↑/↓, PageUp/PageDown, Home/End; Enter or double-click opens") {
            var selected by remember { mutableStateOf<Any?>(null) }
            var opened by remember { mutableStateOf("—") }
            DataTable(
                signalColumns, signals, rowId = { it.id },
                modifier = Modifier.height(400.dp),
                selectedId = selected, onSelect = { selected = it }, onActivate = { opened = it.toString() },
                caption = "10 000 rows · selected ${selected ?: "—"} · opened $opened",
            )
            BtText("Columns are sized from the header and the first 100 rows.", color = Bt.colors.inkMuted)
        }
        StatesSection("Narrow container: the table scrolls horizontally") {
            DataTable(regressionColumns, regressionRows, rowId = { it.id }, modifier = Modifier.width(280.dp), selectedId = "t1")
        }
        StatesSection("Context menus and fillHeight (library extensions): right-click a row (selects it first) or the empty area below the rows; Menu key or Shift+F10 on the focused row") {
            RegistryValues()
        }
        StatesSection("A bounded height scrolls by itself (library extension): 50 rows with fillHeight in a 260 px box, not virtualised; the header and the caption stay, the selection is scrolled to") {
            ScrollingValues()
        }
        StatesSection("render with a Row of a Badge and DataTableCellText (library extension): the cell's style keeps the plain row height; text given its own style (bodySm, a taller line) would make every row taller") {
            DataTable(
                listOf(
                    DataTableColumn<RegValue>("name", "Name", { it.name }),
                    DataTableColumn("type", "Type", { it.type }, render = { _, r ->
                        Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space2), verticalAlignment = Alignment.CenterVertically) {
                            Badge(if (r.type == "REG_DWORD") "32" else "SZ")
                            DataTableCellText(r.type)
                        }
                    }),
                    DataTableColumn("data", "Data", { it.data }, mono = true),
                ),
                regValues, rowId = { it.id },
            )
        }
        StatesSection("rowStyle (library extension): ink muted / faint, strikethrough, tones signal / ok / warn / fault; with zebra, one row selected") {
            var selected by remember { mutableStateOf<Any?>("path") }
            DataTable(
                valueColumns, styledValues, rowId = { it.id },
                selectedId = selected, onSelect = { selected = it }, zebra = true,
                rowStyle = { it.style },
                caption = "The tone's marker sits just inside the selection edge; hover and selection cover the tint, not the marker.",
            )
        }
        StatesSection("Resizable columns (library extension): drag a header boundary, double-click it to fit, or Alt+←/→ (Shift: 64 dp) on a header; Name starts at 96 dp, cut with an ellipsis; Type and Data are automatic and take the rest") {
            ResizableValues()
        }
        StatesSection("Multi-selection (library extension): click, Ctrl/Cmd+click toggles, Shift+click and Shift+arrows extend, Ctrl/Cmd+A; adjacent selected rows read as one block; with zebra and rowStyle") {
            MultiSelectValues()
        }
    }
}

/** Column widths owned by the application: the caption shows what the table reports. */
@Composable
private fun ResizableValues() {
    var widths by remember { mutableStateOf(mapOf("name" to 96.dp)) }
    var selected by remember { mutableStateOf<Any?>("path") }
    DataTable(
        listOf(
            DataTableColumn<RegValue>("name", "Name", { it.name }, sortable = true),
            DataTableColumn("type", "Type", { it.type }, mono = true, sortable = true),
            DataTableColumn("data", "Data", { it.data }, mono = true),
        ),
        styledValues, rowId = { it.id },
        selectedId = selected, onSelect = { selected = it },
        defaultSort = DataTableSort("name"),
        resizableColumns = true,
        columnWidths = widths,
        onColumnWidthsChange = { widths = it },
        caption = "columnWidths = " + widths.entries.joinToString(", ", "{", "}") { (k, v) -> "$k: ${v.value.toInt()} dp" },
    )
}

/** Dense rows with everything that is drawn on a row, and what the last selection was made by. */
@Composable
private fun DenseValues() {
    var selected by remember { mutableStateOf<Any?>("path") }
    var by by remember { mutableStateOf("—") }
    DataTable(
        listOf(
            DataTableColumn<RegValue>("name", "Name", { it.name }, sortable = true),
            DataTableColumn("type", "Type", { it.type }, render = { _, r ->
                Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space2), verticalAlignment = Alignment.CenterVertically) {
                    Badge(if (r.type == "REG_DWORD") "32" else "SZ")
                    DataTableCellText(r.type)
                }
            }),
            DataTableColumn("data", "Data", { it.data }, mono = true),
        ),
        styledValues, rowId = { it.id },
        selectedId = selected, onSelectBy = { id, cause -> selected = id; by = cause.name },
        rowStyle = { it.style },
        dense = true,
        caption = "Selected ${selected ?: "—"} by: $by. A click, the keys that move and a row's menu are told apart.",
    )
}

/** A multi-selection the application owns, its lead in selectedId. */
@Composable
private fun MultiSelectValues() {
    var ids by remember { mutableStateOf<Set<Any>>(setOf("inherited", "deleted", "path", "changed")) }
    var lead by remember { mutableStateOf<Any?>("path") }
    var opened by remember { mutableStateOf("—") }
    DataTable(
        valueColumns, styledValues, rowId = { it.id },
        selectionMode = DataTableSelectionMode.Multiple,
        selectedIds = ids, onSelectionChange = { ids = it },
        selectedId = lead, onSelect = { lead = it },
        onActivate = { opened = it.toString() },
        zebra = true,
        rowStyle = { it.style },
        caption = "${ids.size} selected · lead ${lead ?: "—"} · opened $opened",
    )
}

private class RegValue(val id: String, val name: String, val type: String, val data: String, val style: DataTableRowStyle? = null)

private val valueColumns = listOf(
    DataTableColumn<RegValue>("name", "Name", { it.name }),
    DataTableColumn("type", "Type", { it.type }, mono = true),
    DataTableColumn("data", "Data", { it.data }, mono = true),
)

private val regValues = listOf(
    RegValue("default", "(Default)", "REG_SZ", "(value not set)"),
    RegValue("path", "InstallPath", "REG_EXPAND_SZ", "%ProgramFiles%\\BoxTheta"),
    RegValue("timeout", "Timeout", "REG_DWORD", "0x0000001e (30)"),
)

private val styledValues = listOf(
    RegValue("default", "(Default)", "REG_SZ", "(value not set)", DataTableRowStyle(ink = DataTableRowInk.Faint)),
    RegValue("inherited", "Locale", "REG_SZ", "en-GB", DataTableRowStyle(ink = DataTableRowInk.Muted, stateDescription = "Inherited")),
    RegValue("deleted", "LegacyPort", "REG_DWORD", "0x00000050 (80)", DataTableRowStyle(strikethrough = true, ink = DataTableRowInk.Muted, stateDescription = "Deleted")),
    RegValue("path", "InstallPath", "REG_EXPAND_SZ", "%ProgramFiles%\\BoxTheta", DataTableRowStyle(tone = DataTableRowTone.Signal)),
    RegValue("new", "Channel", "REG_SZ", "stable", DataTableRowStyle(tone = DataTableRowTone.Ok, stateDescription = "Added")),
    RegValue("changed", "Timeout", "REG_DWORD", "0x0000003c (60)", DataTableRowStyle(tone = DataTableRowTone.Warn, stateDescription = "Changed")),
    RegValue("invalid", "MaxClock", "REG_SZ", "fast", DataTableRowStyle(tone = DataTableRowTone.Fault, stateDescription = "Invalid: not a number")),
    RegValue("plain", "Board", "REG_SZ", "KU5P-EVAL"),
)

private val valueItems = listOf(
    MenuItem.Action("modify", "Modify…", shortcut = "↵"),
    MenuItem.Action("rename", "Rename", shortcut = "F2"),
    MenuItem.Separator,
    MenuItem.Action("delete", "Delete", danger = true, shortcut = "Del"),
)

private val emptyAreaItems = listOf(
    MenuItem.Action("new-string", "New string value"),
    MenuItem.Action("new-dword", "New DWORD value"),
    MenuItem.Action("new-binary", "New binary value"),
)

/**
 * The application's own menu at the table's position: DataTable reports window pixels, ContextMenu takes window
 * dp, so the app converts with LocalDensity. A row's menu acts on the row the press selected.
 */
@Composable
private fun RegistryValues() {
    var selected by remember { mutableStateOf<Any?>("timeout") }
    var menuAt by remember { mutableStateOf<DpOffset?>(null) }
    var menuRow by remember { mutableStateOf<Any?>(null) } // null: the empty area's menu
    var last by remember { mutableStateOf("—") }
    val density = LocalDensity.current
    fun dp(px: Offset) = with(density) { DpOffset(px.x.toDp(), px.y.toDp()) }
    DataTable(
        valueColumns, regValues, rowId = { it.id },
        modifier = Modifier.height(240.dp),
        selectedId = selected, onSelect = { selected = it },
        onRowContextMenu = { id, px -> menuRow = id; menuAt = dp(px) },
        onEmptyContextMenu = { px -> menuRow = null; menuAt = dp(px) },
        fillHeight = true,
        caption = "fillHeight = true in a 240 px box: the rows at the top, this caption right under them, the empty area below. Last action: $last",
    )
    ContextMenu(
        if (menuRow != null) valueItems else emptyAreaItems,
        position = menuAt,
        onClose = { menuAt = null },
        onSelect = { last = if (menuRow != null) "$it on $menuRow" else it },
        label = if (menuRow != null) "Value actions" else "New value",
    )
}

private val manyValues = List(50) { i -> RegValue("v$i", "Value$i", if (i % 3 == 0) "REG_DWORD" else "REG_SZ", if (i % 3 == 0) "0x%08x".format(i * 37) else "text $i") }

/** fillHeight in a fixed box: the body scrolls without the application switching layouts by row count. */
@Composable
private fun ScrollingValues() {
    var selected by remember { mutableStateOf<Any?>("v30") }
    val scroller = rememberDataTableScroller()
    LaunchedEffect(Unit) { scroller.scrollToRow("v30") }
    Box(Modifier.height(260.dp)) {
        DataTable(
            valueColumns, manyValues, rowId = { it.id },
            selectedId = selected, onSelect = { selected = it },
            fillHeight = true, virtualize = false, scroller = scroller,
            caption = "50 values · selected $selected · scroller.scrollToRow(id) shows a row by id",
        )
    }
}
