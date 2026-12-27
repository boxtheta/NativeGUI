package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Accordion
import org.boxtheta.ui.components.AccordionItem
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.components.ButtonVariant
import org.boxtheta.ui.components.Card
import org.boxtheta.ui.components.CodeBlock
import org.boxtheta.ui.components.DataTable
import org.boxtheta.ui.components.DataTableColumn
import org.boxtheta.ui.components.DataTableRowStyle
import org.boxtheta.ui.components.DataTableRowTone
import org.boxtheta.ui.components.DataTableSort
import org.boxtheta.ui.components.DescriptionItem
import org.boxtheta.ui.components.DescriptionList
import org.boxtheta.ui.components.Gauge
import org.boxtheta.ui.components.GaugeSize
import org.boxtheta.ui.components.Kbd
import org.boxtheta.ui.components.Link
import org.boxtheta.ui.components.MiddleEllipsisText
import org.boxtheta.ui.components.NumberField
import org.boxtheta.ui.components.NumericKeypad
import org.boxtheta.ui.components.ProgressBar
import org.boxtheta.ui.components.Readout
import org.boxtheta.ui.components.RingGauge
import org.boxtheta.ui.components.RingGaugeSize
import org.boxtheta.ui.components.SearchField
import org.boxtheta.ui.components.SegmentedControl
import org.boxtheta.ui.components.Select
import org.boxtheta.ui.components.Sidebar
import org.boxtheta.ui.components.SidebarItem
import org.boxtheta.ui.components.SidebarSection
import org.boxtheta.ui.components.Slider
import org.boxtheta.ui.components.Status
import org.boxtheta.ui.components.StatusBar
import org.boxtheta.ui.components.StatusBarItem
import org.boxtheta.ui.components.StatusPill
import org.boxtheta.ui.components.Stepper
import org.boxtheta.ui.components.StepperOrientation
import org.boxtheta.ui.components.StepperStep
import org.boxtheta.ui.components.TextField
import org.boxtheta.ui.components.Textarea
import org.boxtheta.ui.components.Toast
import org.boxtheta.ui.components.Tone
import org.boxtheta.ui.components.Toolbar
import org.boxtheta.ui.components.ToolbarOverflow
import org.boxtheta.ui.components.ToolbarScope
import org.boxtheta.ui.components.TreeNode
import org.boxtheta.ui.components.TreeView
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.RightToLeft
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText

/** The components in a right-to-left layout, in Hebrew (a library extension; the design system has no such page). */
val RightToLeftPage = GalleryPage(
    name = "RightToLeft",
    reference = { RightToLeftReference() },
    states = { RightToLeftStates() },
)

private class Reading(val name: String, val value: String, val unit: String, val time: String, val state: Status, val word: String)

private val readings = listOf(
    Reading("טמפרטורה", "-12.1", "°C", "2026-12-26 14:02", Status.Nominal, "תקין"),
    Reading("לחץ", "101.32", "kPa", "2026-12-26 14:03", Status.Caution, "חריג"),
    Reading("מתח", "-0.5", "V", "2026-12-26 14:05", Status.Fault, "תקלה"),
)

private val readingColumns = listOf(
    DataTableColumn<Reading>("name", "שם", { it.name }, sortable = true),
    DataTableColumn("value", "ערך", { it.value }, numeric = true, sortable = true),
    DataTableColumn("unit", "יחידה", { it.unit }, mono = true),
    DataTableColumn("time", "זמן", { it.time }, mono = true),
    DataTableColumn("state", "מצב", { it.word }, render = { _, r -> StatusPill(r.state, text = r.word) }),
)

private const val FILE = "/work/lab/2026/run_07/raw/channel_3/2026-12-26_morning.csv"

/** A section whose content is laid out right to left. */
@Composable
private fun Mirrored(title: String, content: @Composable () -> Unit) {
    StatesSection(title) {
        RightToLeft { Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(BtSpace.space4)) { content() } }
    }
}

/** What must read as it is written, whatever the direction of the layout: numbers, units, times, paths. */
@Composable
fun RightToLeftReference() {
    BtStackLayout {
        Mirrored("Values in a right-to-left layout: a number, a unit, a time and a path run from left to right, and numbers line up at the right") {
            DataTable(
                readingColumns, readings, rowId = { it.name }, selectedId = "לחץ", defaultSort = DataTableSort("name"), caption = "מדידות",
                rowStyle = { DataTableRowStyle(tone = if (it.state == Status.Fault) DataTableRowTone.Fault else DataTableRowTone.None) },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6)) {
                Column(Modifier.width(456.dp), verticalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
                    DescriptionList(
                        listOf(
                            DescriptionItem("היסט", "-12.1 °C", mono = true),
                            DescriptionItem("זמן", "2026-12-26 14:02", mono = true),
                            DescriptionItem("קובץ", "/work/lab/a.csv", mono = true),
                            DescriptionItem("הערה", "המדידה חוזרת בכל בוקר."),
                        ),
                    )
                    MiddleEllipsisText(FILE, Modifier.width(320.dp), Bt.type.code)
                }
                Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
                    TextField("תיקייה", value = "/work/lab/run_07/", hint = "12 / 200")
                    TextField("היסט", value = "-12.1", unit = "°C", error = "הערך נמוך מדי")
                    NumberField("כמות", value = -3.0, unit = "Hz")
                }
            }
        }
    }
}

@Composable
private fun ToolbarScope.actions() {
    Button("פתח", {}, variant = ButtonVariant.Primary, size = ButtonSize.Sm)
    Separator()
    Button("העתק", {}, Modifier.overflowMenuItem("העתק") {}, size = ButtonSize.Sm)
    Button("מחק", {}, Modifier.overflowMenuItem("מחק") {}, size = ButtonSize.Sm)
    Button("ייצוא", {}, Modifier.overflowMenuItem("ייצוא") {}, size = ButtonSize.Sm)
    Spacer()
    SearchField("סינון", Modifier.width(180.dp), hideLabel = true, placeholder = "סינון")
}

/** Order, lines and marks, and what is the same in either direction. */
@Composable
fun RightToLeftStates() {
    BtStackLayout {
        Mirrored("Order: a toolbar, the same with too little room, segments, an open section") {
            Toolbar("פעולות") { actions() }
            Toolbar("פעולות", Modifier.width(420.dp), overflow = ToolbarOverflow.Menu) { actions() }
            SegmentedControl("בסיס", listOf("עשרוני", "הקסדצימלי", "בינארי"), value = "עשרוני")
            Accordion(listOf(AccordionItem("a", "הערה", "המדידה חוזרת בכל בוקר.", defaultOpen = true), AccordionItem("b", "קובץ", "")), Modifier.width(456.dp))
        }
        Mirrored("Lines and marks: the lines of a tree and the arrow of a closed branch, the edge of a selected row, of a toast and of a sidebar, a vertical stepper, an arrow, a resize grip") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6)) {
                Column(Modifier.border(BtStroke.strokeHairline, Bt.colors.line).padding(BtStroke.strokeHairline).width(256.dp).height(196.dp)) {
                    TreeView(
                        listOf(
                            TreeNode("m", "חומרים", listOf(TreeNode("s", "פלדה"), TreeNode("c", "נחושת", listOf(TreeNode("w", "חוט"))), TreeNode("d", "דוחות", hasChildren = true)), count = 3),
                            TreeNode("l", "נוזלים", hasChildren = true),
                        ),
                        "חומרים", Modifier.fillMaxWidth(), defaultExpandedIds = setOf("m", "c"), defaultSelectedId = "c",
                    )
                }
                Sidebar(
                    listOf(
                        SidebarSection(listOf(SidebarItem("#a", "מדידות", count = 4, current = true), SidebarItem("#b", "דוחות")), title = "מעבדה", collapsible = true),
                        SidebarSection(listOf(SidebarItem("#c", "קבצים")), title = "ארכיון", collapsible = true, defaultOpen = false),
                    ),
                )
                Column(Modifier.width(380.dp), verticalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
                    Toast("המדידה נעצרה", "ערוץ 3 אינו מגיב.", tone = Tone.Fault, onDismiss = {})
                    Stepper(listOf(StepperStep("a", "הכנה"), StepperStep("b", "מדידה"), StepperStep("c", "דוח")), "b", orientation = StepperOrientation.Vertical)
                    Card("סיכום המדידות של השבוע.", title = "דוח שבועי", href = "https://example.org/")
                    Link("https://example.org/", external = true) { BtText("המדריך") }
                    Textarea("הערות", value = "המדידה חוזרת בכל בוקר.", maxLength = 200)
                }
            }
        }
        Mirrored("A value and its unit, a share, a scale; a dial runs clockwise and a ring fills clockwise in either direction") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6)) {
                Readout("היסט", "-12.1", Modifier.width(200.dp), unit = "°C", detail = "-40…85 °C")
                Readout("זמן פעולה", "36", Modifier.width(200.dp), unit = "שעות")
                Gauge("היסט", value = -12.1, min = -40.0, max = 85.0, unit = "°C", size = GaugeSize.Sm)
                RingGauge(76.0, label = "דיסק", size = RingGaugeSize.Lg)
            }
            Slider("היסט", value = -12.0, min = -50.0, max = 50.0, unit = "°C")
            ProgressBar(71.5f, Modifier.width(320.dp), label = "התקדמות", valueText = "71.5 %")
            Select("הגברה", listOf("-6 dB", "0 dB"), value = "-6 dB")
            StatusBar(listOf(StatusBarItem("היסט", "-12.1 °C"), StatusBarItem("קובץ", "/work/lab/a.csv")))
        }
        Mirrored("Not mirrored: code, key combinations, the keys of a keyboard") {
            CodeBlock("./measure --offset -12.1\n  (3 channels)", filename = "/work/lab/run.sh", lineNumbers = true)
            Kbd(listOf("Ctrl", "Shift", "S"))
            NumericKeypad(onKey = {}, Modifier.width(280.dp))
        }
    }
}
