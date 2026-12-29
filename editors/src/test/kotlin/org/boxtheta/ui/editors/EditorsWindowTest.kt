package org.boxtheta.ui.editors

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberDialogState
import org.boxtheta.ui.components.BtDialogWindow
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.Dialog
import org.boxtheta.ui.testkit.TestBtWindow
import org.boxtheta.ui.testkit.WindowTestHarness
import org.boxtheta.ui.testkit.WindowTestHarness.Companion.primaryMask
import org.junit.Assume.assumeFalse
import java.awt.GraphicsEnvironment
import java.awt.Point
import java.awt.Toolkit
import java.awt.datatransfer.Clipboard
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * HexEditor and TableEditor in real windows (`./gradlew :editors:windowTest`; skipped headless): typed keys, the
 * primary-modifier shortcuts, the wheel, Tab order and the real system clipboard, then both inside a [Dialog] in
 * a [BtDialogWindow]. Input is posted to the AWT event queue (WindowTestHarness: no java.awt.Robot).
 */
class EditorsWindowTest {
    private var harness: WindowTestHarness? = null
    private val focusLog = CopyOnWriteArrayList<String>()

    @AfterTest fun close() {
        harness?.close()
    }

    private fun open(size: DpSize = DpSize(760.dp, 520.dp), content: @Composable () -> Unit): WindowTestHarness {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val h = WindowTestHarness().also { harness = it }
        h.start { TestBtWindow(h, size = size, title = "Editors test") { content() } }
        return h
    }

    @Composable
    private fun After() {
        Button("After", {}, Modifier.onFocusChanged { if (it.isFocused) focusLog += "after" })
    }

    // ---- HexEditor ----

    @Test fun hexEditorTakesTypedDigitsTextModeUndoWheelAndTab() {
        val state = HexEditorState(HexBytes.of(ByteArray(512) { it.toByte() }))
        val h = open {
            Column(Modifier.padding(12.dp)) {
                HexEditor(state, Modifier.width(720.dp), toolbar = HexEditorToolbar.None, maxVisibleRows = 8)
                After()
            }
        }
        val w = h.window
        val body = h.await(HexEditorDefaults.LABEL)
        // A click in the body's first row, hex side, focuses it; Cmd+Home goes to the first byte.
        h.click(w, h.toCanvas(w, Point(body.screen.x + body.screen.width / 4, body.screen.y + 12)))
        h.key(KeyEvent.VK_HOME, primaryMask)
        assertTrue(h.eventually { state.view.cursor == 0 && state.view.column == HexColumn.Hex }, "at byte 0, hex column: ${state.view.cursor} ${state.view.column} (focus ${h.focusOwner()})")
        assertEquals(HexMode.Overwrite, state.view.mode)

        h.type("4a")
        assertTrue(h.eventually { state.bytes.toByteArray()[0] == 0x4A.toByte() && state.view.cursor == 1 }, "typed 4A over byte 0: ${state.bytes.toByteArray()[0]}")
        // Cmd+I: insert mode; two digits insert a byte.
        h.key(KeyEvent.VK_I, primaryMask, 'i')
        assertTrue(h.eventually { state.view.mode == HexMode.Insert }, "Cmd+I toggled to Insert")
        h.type("ff")
        assertTrue(h.eventually { state.bytes.toByteArray().size == 513 && state.bytes.toByteArray()[1] == 0xFF.toByte() }, "inserted FF")
        h.key(KeyEvent.VK_Z, primaryMask, 'z')
        assertTrue(h.eventually { state.bytes.toByteArray().size == 512 && state.bytes.toByteArray()[1] == 1.toByte() }, "Cmd+Z undid the insert")
        h.key(KeyEvent.VK_I, primaryMask, 'i')
        assertTrue(h.eventually { state.view.mode == HexMode.Overwrite })

        // Wheel: rows scroll.
        assertEquals(0f, state.view.scrollPx)
        h.wheel(w, h.toCanvas(w, Point(body.screen.x + body.screen.width / 3, body.screen.y + body.screen.height / 2)), 3)
        assertTrue(h.eventually { state.view.scrollPx > 0f }, "the wheel scrolled: ${state.view.scrollPx}")
        h.wheel(w, h.toCanvas(w, Point(body.screen.x + body.screen.width / 3, body.screen.y + body.screen.height / 2)), -10)
        assertTrue(h.eventually { state.view.scrollPx == 0f }, "and back: ${state.view.scrollPx}")

        // Tab: hex → text column; typing there writes characters; Tab again leaves the editor.
        h.key(KeyEvent.VK_TAB)
        assertTrue(h.eventually { state.view.column == HexColumn.Text }, "Tab moved to the text column")
        val at = state.view.cursor
        h.type("Hi")
        assertTrue(h.eventually { state.bytes.toByteArray()[at] == 'H'.code.toByte() && state.bytes.toByteArray()[at + 1] == 'i'.code.toByte() }, "typed Hi in the text column at $at")
        focusLog.clear()
        h.key(KeyEvent.VK_TAB)
        assertTrue(h.eventually { focusLog.contains("after") }, "Tab from the text column leaves the editor: $focusLog")
        h.key(KeyEvent.VK_TAB, InputEvent.SHIFT_DOWN_MASK)
        assertTrue(h.eventually { state.view.column == HexColumn.Text }, "Shift+Tab comes back to the text column")
    }

    // ---- TableEditor ----

    /**
     * The real system clipboard, kept for the user: only when it holds plain text (or nothing) can it be put back
     * exactly; anything else (rich text, images, files) and the test uses the editor's clipboard abstraction
     * ([LocalClipboard], an in-memory [MemoryClipboard]) instead and says so.
     */
    private class SavedClipboard(private val clip: Clipboard) {
        val text: String?
        val restorable: Boolean

        init {
            val flavors = runCatching { clip.availableDataFlavors.toList() }.getOrDefault(emptyList())
            val plain = flavors.all { f -> f.isFlavorTextType && (f.mimeType.startsWith("text/plain") || f.representationClass == String::class.java) || f == DataFlavor.stringFlavor }
            restorable = plain
            text = if (plain && flavors.isNotEmpty()) runCatching { clip.getData(DataFlavor.stringFlavor) as String }.getOrNull() else null
        }

        fun restore() {
            if (!restorable) return
            clip.setContents(text?.let { StringSelection(it) } ?: Empty, null)
        }

        private object Empty : Transferable {
            override fun getTransferDataFlavors(): Array<DataFlavor> = emptyArray()
            override fun isDataFlavorSupported(flavor: DataFlavor?) = false
            override fun getTransferData(flavor: DataFlavor?): Any = throw java.awt.datatransfer.UnsupportedFlavorException(flavor)
        }
    }

    private fun cell(h: WindowTestHarness, name: String) = h.await(what = "cell $name") { it.startsWith("$name, ") }

    @Test fun tableEditorTypesCommitsCancelsCopiesPastesAndOpensChoices() {
        val clip = if (GraphicsEnvironment.isHeadless()) null else Toolkit.getDefaultToolkit().systemClipboard
        val saved = clip?.let { SavedClipboard(it) }
        val memory = if (saved?.restorable == false) MemoryClipboard() else null
        val state = TableEditorState(TableFixtures.channels)
        try {
            val h = open {
                val content: @Composable () -> Unit = {
                    Column(Modifier.padding(12.dp)) {
                        TableEditor(state, Modifier.width(700.dp), toolbar = false, statusBar = true)
                        After()
                    }
                }
                if (memory != null) CompositionLocalProvider(LocalClipboard provides memory) { content() } else content()
            }
            h.trace("clipboard: " + if (memory == null) "the real system clipboard (plain text or empty: saved and restored)" else "an in-memory clipboard (the system clipboard holds more than plain text)")
            h.click(cell(h, "A1"))
            assertTrue(h.eventually { state.view.row == 0 && state.view.column == 0 }, "A1 active")
            // Typing starts an edit with the typed text; Enter commits and moves down.
            h.type("new.vdd")
            assertTrue(h.eventually { state.view.editing }, "typing edits")
            h.key(KeyEvent.VK_ENTER, char = '\n')
            assertTrue(h.eventually { state.table.cell(0, 0) == "new.vdd" && state.view.row == 1 && !state.view.editing }, "Enter committed A1 and moved to A2: '${state.table.cell(0, 0)}' row ${state.view.row}")
            // Esc drops an edit.
            h.type("zzz")
            assertTrue(h.eventually { state.view.editing })
            h.key(KeyEvent.VK_ESCAPE)
            assertTrue(h.eventually { !state.view.editing && state.table.cell(1, 0) == "core1.vdd" }, "Esc cancelled: '${state.table.cell(1, 0)}'")

            // Cmd+C on A1, Cmd+V on A3, through the clipboard.
            h.click(cell(h, "A1"))
            h.key(KeyEvent.VK_C, primaryMask, 'c')
            if (memory == null) {
                assertTrue(h.eventually { runCatching { clip!!.getData(DataFlavor.stringFlavor) }.getOrNull()?.toString()?.trim() == "new.vdd" }, "the system clipboard holds A1")
            } else {
                assertTrue(h.eventually { memory.text?.trim() == "new.vdd" })
            }
            h.click(cell(h, "A3"))
            h.key(KeyEvent.VK_V, primaryMask, 'v')
            assertTrue(h.eventually { state.table.cell(2, 0) == "new.vdd" }, "pasted into A3: '${state.table.cell(2, 0)}'")
            h.key(KeyEvent.VK_Z, primaryMask, 'z')
            assertTrue(h.eventually { state.table.cell(2, 0) == "io.vddq" }, "Cmd+Z undid the paste")

            // The choice cell: Enter opens its list, ↓ and Enter pick.
            h.click(cell(h, "C1"))
            h.key(KeyEvent.VK_ENTER, char = '\n')
            assertTrue(h.eventually { state.view.choiceOpen }, "Enter opened the choice list")
            h.await("manual")
            h.key(KeyEvent.VK_DOWN)
            h.key(KeyEvent.VK_ENTER, char = '\n')
            assertTrue(h.eventually { !state.view.choiceOpen && state.table.cell(0, 2) == "manual" }, "picked manual: '${state.table.cell(0, 2)}'")
            // A click on a choice cell's list item.
            h.key(KeyEvent.VK_ENTER, char = '\n')
            h.click(h.await("off"))
            assertTrue(h.eventually { state.table.cell(0, 2) == "off" }, "clicked off: '${state.table.cell(0, 2)}'")
        } finally {
            saved?.restore()
        }
    }

    /** Shift alone, a letter with Option (AltGr on Windows, which AWT reports as Ctrl with Alt) and presses in the open cell. */
    @Test fun tableEditorTakesAltLettersAndPressesInTheOpenCell() {
        val state = TableEditorState(TableFixtures.channels)
        val h = open { Column(Modifier.padding(12.dp)) { TableEditor(state, Modifier.width(700.dp), toolbar = false, statusBar = true) } }
        fun place(name: String, fromLeft: Int): Point = cell(h, name).screen.let { h.toCanvas(h.window, Point(it.x + fromLeft, it.y + it.height / 2)) }
        val a2 = place("A2", 9)
        val behind = place("A2", 150)
        h.click(cell(h, "A1"))
        h.modifierDown(KeyEvent.VK_SHIFT, InputEvent.SHIFT_DOWN_MASK)
        h.key(KeyEvent.VK_DOWN, InputEvent.SHIFT_DOWN_MASK)
        h.modifierUp(KeyEvent.VK_SHIFT)
        assertTrue(h.eventually { state.view.selection == TableRange(0, 0, 1, 0) }, "Shift+Down selects two cells: ${state.view.selection}")
        assertFalse(state.view.editing, "Shift opens no cell")

        h.click(cell(h, "A2"))
        val alt = InputEvent.ALT_DOWN_MASK or if (KeySystem.current == KeySystem.Windows) InputEvent.CTRL_DOWN_MASK else 0
        if (KeySystem.current != KeySystem.Other) {
            h.key(KeyEvent.VK_X, alt, 'ź')
            assertTrue(h.eventually { state.view.draft?.text == "ź" }, "the letter begins the cell: '${state.view.draft?.text}'")
            h.key(KeyEvent.VK_L, alt, 'ł')
            assertTrue(h.eventually { state.view.draft?.text == "źł" }, "and the next is typed into it: '${state.view.draft?.text}'")
        } else {
            h.type("zl")
        }
        h.click(h.window, a2)
        assertTrue(h.eventually { state.view.draft?.selection?.start == 0 }, "a press at its left places the cursor there: ${state.view.draft}")
        h.type("a")
        h.click(h.window, behind)
        h.type("b")
        assertTrue(h.eventually { state.view.draft?.text?.let { it.length == 4 && it.first() == 'a' && it.last() == 'b' } == true }, "typed at both ends: '${state.view.draft?.text}'")
        assertFalse(state.canUndo, "nothing is committed yet")
        h.drag(h.window, behind, a2)
        assertTrue(h.eventually { state.view.draft?.selection?.length == 4 }, "a drag selects the text: ${state.view.draft?.selection}")
        assertEquals(TableRange(1, 0, 1, 0), state.view.selection)
        h.click(cell(h, "A3"))
        assertTrue(h.eventually { !state.view.editing && state.table.cell(1, 0).length == 4 && state.view.row == 2 }, "a press on another cell commits: '${state.table.cell(1, 0)}'")
    }

    /** The mouse on what lies over the cells: a header's border, the field that renames a column, the scrollbar beside an open cell. */
    @Test fun tableEditorResizesRenamesAndScrollsWithTheMouse() {
        val state = TableEditorState(Table(TableFixtures.channelColumns, List(200) { listOf("r$it", "1", "auto", "true") }))
        val h = open { Column(Modifier.padding(12.dp)) { TableEditor(state, Modifier.width(700.dp), label = "Rows", toolbar = false, statusBar = true, maxVisibleRows = 10) } }
        val a1 = cell(h, "A1").screen
        val scale = a1.height / TableEditorSpec.RowHeight.value
        fun px(dp: Float) = (dp * scale).toInt()
        fun at(x: Int, y: Int): Point = h.toCanvas(h.window, Point(x, y))
        val header = a1.y - px(TableEditorSpec.HeaderHeight.value / 2)

        h.drag(h.window, at(a1.x + a1.width, header), at(a1.x + a1.width + px(60f), header), steps = 12)
        assertTrue(h.eventually { (state.view.widths["name"]?.value ?: 0f) in 217f..223f }, "160 and 60 more: ${state.view.widths["name"]}")

        h.doubleClick(h.window, at(a1.x + px(60f), header))
        assertTrue(h.eventually { state.view.renaming == 0 }, "a double click renames")
        Thread.sleep(700) // the next press is no double click
        h.click(h.window, at(a1.x + px(9f), header))
        assertTrue(h.eventually { state.view.renaming == 0 && state.view.renameDraft.selection.let { it.start == 0 && it.collapsed } }, "the cursor at its start: ${state.view.renameDraft}")
        h.type("x")
        h.key(KeyEvent.VK_ENTER, 0, '\n')
        assertTrue(h.eventually { state.table.columns[0].name == "xChannel" }, state.table.columns[0].name)

        h.doubleClick(h.window, at(a1.x + px(60f), a1.y + a1.height / 2))
        assertTrue(h.eventually { state.view.draft?.text == "r0" })
        h.type("z")
        val bar = h.await("Rows").screen.let { it.x + it.width } - px(4f)
        h.drag(h.window, at(bar, a1.y + px(6f)), at(bar - px(80f), a1.y + px(120f)), steps = 12)
        assertTrue(h.eventually { state.view.scrollY > px(500f) }, "scrolled to ${state.view.scrollY}")
        assertEquals("r0z", state.view.draft?.text, "the cell is still open")
        assertEquals(TableRange(0, 0, 0, 0), state.view.selection)
        h.key(KeyEvent.VK_ENTER, 0, '\n')
        assertTrue(h.eventually { state.table.cell(0, 0) == "r0z" }, state.table.cell(0, 0))
    }

    // ---- In a dialog ----

    @Test fun inADialogWindowEscWithNothingToCancelClosesTheDialog() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val hex = HexEditorState(HexBytes.of(ByteArray(64) { it.toByte() }))
        val table = TableEditorState(TableFixtures.channels)
        var dialogOpen by mutableStateOf(true)
        var shown by mutableStateOf(false)
        val closes = CopyOnWriteArrayList<String>()
        val h = WindowTestHarness().also { harness = it }
        h.start {
            TestBtWindow(h, size = DpSize(520.dp, 320.dp), title = "Owner") {
                Button("Owner", {})
                BtDialogWindow(
                    onCloseRequest = { closes += "window" },
                    state = rememberDialogState(position = WindowPosition(140.dp, 120.dp), size = DpSize(760.dp, 640.dp)),
                    title = "Editors dialog",
                    dark = false,
                    modal = false,
                    visible = shown,
                ) {
                    LaunchedEffect(Unit) {
                        window.isAutoRequestFocus = false // the dialog never asks the OS for key focus either
                        shown = true
                    }
                    Dialog("Edit data", open = dialogOpen, onClose = { dialogOpen = false; closes += "dialog" }) {
                        Column {
                            HexEditor(hex, Modifier.width(560.dp), toolbar = HexEditorToolbar.None, statusBar = false, maxVisibleRows = 3)
                            TableEditor(table, Modifier.width(560.dp), toolbar = false, statusBar = false, maxVisibleRows = 4)
                        }
                    }
                }
            }
        }
        val d = h.awaitDialog()
        h.activate(d)
        // Hex: a half-typed byte, then Esc drops it and the dialog stays.
        val body = h.await(HexEditorDefaults.LABEL)
        h.click(d, h.toCanvas(d, Point(body.screen.x + body.screen.width / 4, body.screen.y + 10)))
        h.type("4")
        assertTrue(h.eventually { hex.view.pendingNibble >= 0 }, "a half-typed byte")
        h.key(KeyEvent.VK_ESCAPE)
        assertTrue(h.eventually { hex.view.pendingNibble < 0 }, "Esc dropped it")
        assertTrue(dialogOpen, "the dialog stays: Esc had something to cancel")
        // Table: an edit, Esc cancels it; the dialog stays.
        h.click(cell(h, "B2"))
        h.type("9")
        assertTrue(h.eventually { table.view.editing })
        h.key(KeyEvent.VK_ESCAPE)
        assertTrue(h.eventually { !table.view.editing }, "Esc cancelled the cell edit")
        assertTrue(dialogOpen, "the dialog stays")
        // Nothing left to cancel: Esc closes the Dialog.
        h.key(KeyEvent.VK_ESCAPE)
        assertTrue(h.eventually { !dialogOpen }, "Esc with nothing to cancel closed the dialog: $closes")
        assertEquals(listOf("dialog"), closes.toList())
    }
}
