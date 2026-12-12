package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.renderAtDensities
import org.boxtheta.ui.theme.BtText
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * A window moving between a 2x and a 1x display changes `LocalDensity` in place: every component must then draw
 * exactly what it draws when composed fresh at the new density. A value in px kept from the old density (a
 * remembered size, a placement or layer not redone) shows as a difference.
 */
class DensitySwitchTest {
    private class Row3(val name: String, val type: String, val size: Int)

    private val cases: Map<String, @Composable () -> Unit> = mapOf(
        "Button" to {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button("Apply", {})
                Button("Release", {}, variant = ButtonVariant.Primary)
                Button("Delete", {}, variant = ButtonVariant.Danger, enabled = false)
                Button("Small", {}, size = ButtonSize.Sm, variant = ButtonVariant.Ghost)
            }
        },
        "IconButton" to {
            Row { IconButton("Close", {}, variant = ButtonVariant.Secondary) { BtText("×") }; IconButton("More", {}) { BtText("⋯") } }
        },
        "TextField" to { TextField("Address", value = "0x1f", unit = "hex", hint = "Where the block starts") },
        "Select" to { Select("Radix", listOf("Decimal", "Hexadecimal"), value = "Hexadecimal") },
        "Tabs" to { Tabs(listOf(TabItem("a", "Overview"), TabItem("b", "Ports", count = 4), TabItem("c", "Logs"))) },
        "SegmentedControl" to { SegmentedControl("Radix", listOf("Dec", "Hex", "Bin"), value = "Hex") },
        "DataTable" to {
            DataTable(
                listOf(
                    DataTableColumn<Row3>("name", "Name", { it.name }, sortable = true),
                    DataTableColumn("type", "Type", { it.type }, mono = true),
                    DataTableColumn("size", "Size", { it.size }, numeric = true),
                ),
                listOf(Row3("boot", "REG_SZ", 12), Row3("rev", "REG_DWORD", 4)),
                { it.name },
                Modifier.width(360.dp),
                selectedId = "rev",
                caption = "2 values",
            )
        },
        "Toolbar" to {
            Column {
                Toolbar("Actions", Modifier.width(560.dp)) {
                    SearchField("Find", Modifier.weight(1f), hideLabel = true, placeholder = "Find a key")
                    Separator()
                    Button("New", {})
                    Button("Rename", {}, variant = ButtonVariant.Ghost, enabled = false)
                    Spacer()
                    SegmentedControl("Radix", listOf("Dec", "Hex"), value = "Hex")
                    IconButton("Close", {}, variant = ButtonVariant.Secondary) { BtText("×") }
                }
                Toolbar("Edit", Modifier.width(560.dp), verticalAlignment = Alignment.Bottom) {
                    TextField("Address", Modifier.weight(1f), value = "0x10")
                    Switch("Live", checked = true)
                    Button("Go", {}, variant = ButtonVariant.Primary)
                }
            }
        },
        "ResponsiveShell compact" to {
            Box(Modifier.width(560.dp).height(240.dp)) {
                ResponsiveShell(
                    listOf(SidebarSection(listOf(SidebarItem("#overview", "Overview", onClick = {}), SidebarItem("#ports", "Ports", current = true, onClick = {})))),
                    topBar = { Toolbar("Page") { Button("Refresh", {}); Button("Export", {}, enabled = false) } },
                ) { BtText("Content") }
            }
        },
        "StatusBar" to {
            StatusBar(
                listOf(StatusBarItem("Entries", "9"), StatusBarItem("Segments", "12 / 64"), StatusBarItem("Depth", "4 / 16", align = StatusBarAlign.End)),
                Modifier.width(480.dp),
            )
        },
    )

    private fun check(from: Float, to: Float) {
        val failures = mutableListOf<String>()
        cases.forEach { (name, content) ->
            val w = 600 * 2
            val h = 260 * 2
            val dir = File("build/density-switch")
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
