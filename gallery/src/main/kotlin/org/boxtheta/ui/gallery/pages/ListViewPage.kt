package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.components.ButtonVariant
import org.boxtheta.ui.components.EmptyState
import org.boxtheta.ui.components.ListView
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.components.primitives.Glyph
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.RightToLeft
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.btUppercase

/** ListView (a library extension; the design system has no such component: its rows look like TreeView's). */
val ListViewPage = GalleryPage(
    name = "ListView",
    reference = { ListViewReference() },
    states = { ListViewStates() },
)

/** A `line` frame around a list of 440 dp, no higher than 200 dp. */
@Composable
private fun Modifier.framedList(): Modifier =
    this.width(440.dp).heightIn(max = 200.dp).border(BtStroke.strokeHairline, Bt.colors.line).padding(BtStroke.strokeHairline)

/** Trace samples, each made from its number when it is shown. */
@Composable
private fun Sample(index: Int) = Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
    BtText("0x%08X".format(index * 16L), style = Bt.type.data, color = Bt.colors.inkMuted)
    BtText("%08x %08x".format(index * 0x9E3779B1L and 0xFFFFFFFFL, index * 0x85EBCA6BL and 0xFFFFFFFFL), style = Bt.type.data)
}

/** The registers of a board under the names of their blocks: a heading has no number. */
private class Register(val name: String, val value: Long?)

private val registers = listOf("dma_core" to 6, "clock" to 3, "uart0" to 5).flatMap { (block, count) ->
    listOf(Register(block, null)) + List(count) { Register("$block.r$it", 0x1000L * count + it * 4) }
}

@Composable
private fun RegisterRow(register: Register) {
    if (register.value == null) {
        BtText(btUppercase("label", register.name), Modifier.semantics { heading(); contentDescription = register.name }, Bt.type.label, Bt.colors.inkMuted)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        BtText(register.name, Modifier.weight(1f), Bt.type.code, maxLines = 1, overflow = TextOverflow.Ellipsis)
        BtText("0x%04X".format(register.value), style = Bt.type.data, color = Bt.colors.inkMuted)
    }
}

/** A tree laid out by the application: its folders, each with files, of which the open ones have rows. */
private class Files {
    val open = mutableStateMapOf("rtl" to true)
    val rows: List<String> get() = folders.flatMap { (folder, files) -> listOf(folder) + if (open[folder] == true) files.map { "$folder/$it" } else emptyList() }
    var selected by mutableStateOf("rtl/dma_core.v")

    fun toggle(row: String) {
        if (row in folders) open[row] = open[row] != true
    }

    /** ← closes a folder or goes to it from a file, → opens it. */
    fun onKey(row: String, key: Key): Boolean {
        when (key) {
            Key.DirectionRight -> if (row in folders) open[row] = true
            Key.DirectionLeft -> if (row in folders) open[row] = false else selected = row.substringBefore('/')
            else -> return false
        }
        return true
    }

    companion object {
        val folders = mapOf("rtl" to listOf("dma_core.v", "clock.v", "uart.v"), "sim" to List(12) { "case_$it.sv" }, "docs" to listOf("map.md"))
    }
}

/** A million rows, focused; headings between groups; and a tree whose rows the application lays out. */
@Composable
fun ListViewReference() {
    BtStackLayout {
        StatesSection("1,000,000 rows, each made when it is shown; row 499,998 is selected and has the keyboard focus") {
            var selected by remember { mutableStateOf<Int?>(499_998) }
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                withFrameNanos { }
                focus.requestFocus()
            }
            ListView(
                { 1_000_000 }, { it }, "Samples", selected, { i, _ -> selected = i }, Modifier.framedList(),
                state = rememberLazyListState(499_995), rowsFocus = focus,
            ) { i, _ -> Sample(i) }
        }
        StatesSection("Headings: rows that cannot be selected, which the keys step over") {
            var selected by remember { mutableStateOf<Int?>(2) }
            ListView(
                { registers.size }, { registers[it].name }, "Registers", selected, { i, _ -> selected = i }, Modifier.framedList(),
                isSelectable = { registers[it].value != null },
            ) { i, _ -> RegisterRow(registers[i]) }
        }
        StatesSection("A tree whose rows the application lays out, with ← and → by onRowKey") {
            val files = remember { Files() }
            ListView(
                { files.rows.size }, { files.rows[it] }, "Files", files.rows.indexOf(files.selected), { i, _ -> files.selected = files.rows[i] },
                Modifier.framedList(), onActivate = { i -> files.toggle(files.rows[i]) }, onRowKey = { i, e -> files.onKey(files.rows[i], e.key) },
            ) { i, _ ->
                val row = files.rows[i]
                Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space2), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(if (row in Files.folders) 12.dp else 28.dp)) {
                        if (row in Files.folders) Glyph(if (files.open[row] == true) BtGlyphs.DISCLOSURE_OPEN else BtGlyphs.DISCLOSURE_CLOSED, color = Bt.colors.inkMuted)
                    }
                    BtText(row.substringAfter('/'), style = Bt.type.code)
                }
            }
        }
    }
}

/** Rows as high as their content, a control in a row, rows that draw their own states, no rows, and right to left. */
@Composable
fun ListViewStates() {
    BtStackLayout {
        StatesSection("Rows as high as their content (rowHeight = null)") {
            val notes = listOf(
                "Timing met.",
                "The clock of uart0 is not constrained: its paths were left out of the analysis, and nothing is known about whether they meet it.",
                "Bitstream written.",
            )
            var selected by remember { mutableStateOf<Int?>(1) }
            ListView(
                { notes.size }, { it }, "Notes", selected, { i, _ -> selected = i }, Modifier.framedList(), rowHeight = null,
                rowPadding = PaddingValues(horizontal = BtSpace.space3, vertical = BtSpace.space2),
            ) { i, _ -> BtText(notes[i]) }
        }
        StatesSection("Rows of 24 dp, with a control in the selected one and in the one under the pointer") {
            var selected by remember { mutableStateOf<Int?>(1) }
            ListView(
                { 40 }, { it }, "Changes", selected, { i, _ -> selected = i }, Modifier.framedList(), rowHeight = BtSpace.space6,
                contentPadding = PaddingValues(vertical = BtSpace.space1),
            ) { i, state ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BtText("0x%06X, 4 bytes overwritten".format(i * 64), Modifier.weight(1f), Bt.type.code)
                    if (state.selected || state.hovered) Button("Put back", {}, variant = ButtonVariant.Ghost, size = ButtonSize.Sm)
                }
            }
        }
        StatesSection("drawsRowStates = false: the rows draw their states themselves") {
            var selected by remember { mutableStateOf<Int?>(1) }
            ListView(
                { 4 }, { it }, "Channels", selected, { i, _ -> selected = i }, Modifier.framedList(), rowPadding = PaddingValues(), drawsRowStates = false,
            ) { i, state ->
                val c = Bt.colors
                Box(
                    Modifier.fillMaxSize().background(if (state.selected) c.ink else if (state.hovered) c.line else c.surface).padding(horizontal = BtSpace.space3),
                    Alignment.CenterStart,
                ) { BtText("Channel $i", color = if (state.selected) c.surface else c.ink) }
            }
        }
        StatesSection("No rows") {
            ListView({ 0 }, { it }, "Samples", null, { _, _ -> }, Modifier.framedList().height(160.dp), empty = {
                Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                    EmptyState("No samples", "Start a capture to fill this list.")
                }
            }) { _, _ -> }
        }
        StatesSection("Right to left: the rows start on the right, and the scrollbar is on the left") {
            var selected by remember { mutableStateOf<Int?>(1) }
            RightToLeft {
                ListView({ 40 }, { it }, "Rows", selected, { i, _ -> selected = i }, Modifier.framedList()) { i, _ -> BtText("Row $i") }
            }
        }
    }
}
