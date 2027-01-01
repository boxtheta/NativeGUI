package org.boxtheta.ui.editors

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.asAwtTransferable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** The words of the hex editor's announcements and messages. */
internal object HexWords {
    fun bytes(n: Int) = Texts.hex.bytes(n)
    fun at(o: Int) = "0x${HexText.offset(o.toLong())}"
    val MORE: String get() = Texts.hex.toolbar.more
    val STATUS_LABEL: String get() = Texts.hex.status.label
    val TOGGLE_MODE: String get() = Texts.hex.status.toggleModeAction
    val INSERT: String get() = Texts.hex.mode.insertOn
    val OVERWRITE: String get() = Texts.hex.mode.overwriteOn
    val FIXED: String get() = Texts.hex.mode.fixedSize
    val NOT_HEX: String get() = Texts.hex.refused.notHex
    val EMPTY_CLIPBOARD: String get() = Texts.hex.refused.emptyClipboard
    val NOT_FOUND: String get() = Texts.hex.search.notFound
    val WRAPPED: String get() = Texts.hex.search.wrappedToStart
    val WRAPPED_BACK: String get() = Texts.hex.search.wrappedToEnd
    val NO_QUERY: String get() = Texts.hex.search.noQuery
    val NOT_OFFSET: String get() = Texts.hex.search.notOffset
    val REFUSED: String get() = Texts.hex.refused.edit
    val PAST_END: String get() = Texts.hex.refused.pastEnd
    fun tooBig(max: Int) = Texts.hex.refused.tooBig(bytes = bytes(max))
    fun pastEnd(o: Long, size: Int) = if (size == 0) Texts.hex.search.pastEndEmpty(offset = java.lang.Long.toHexString(o).uppercase())
    else Texts.hex.search.pastEnd(offset = java.lang.Long.toHexString(o).uppercase(), last = Integer.toHexString(size - 1).uppercase())
}

/**
 * The hex editor's behaviour: navigation, typing, clipboard, find and go to, announcements. The composables read
 * it and the key and pointer handlers call into it; everything the application sees goes out as a [HexEdit]
 * through [onEdit] or as a change of the [view].
 */
internal class HexController(val view: HexEditorView) {
    var bytes: HexBytes by mutableStateOf(HexBytes.Empty)
    var onEdit: (HexEdit) -> Unit = {}
    var readOnly = false
    var enabled = true
    var resizable = true
    var maxSize = Int.MAX_VALUE
    var onUndo: (() -> Boolean)? = null
    var onRedo: (() -> Boolean)? = null
    var seal: () -> Unit = {}
    var clipboard: Clipboard? = null
    var scope: CoroutineScope? = null
    var focusManager: FocusManager? = null
    var system = KeySystem.current
    val bodyRequester = FocusRequester()
    var regions: List<HexRegion> = emptyList()

    /** Geometry from the last layout: the effective bytes per row, row height and viewport height (px). */
    var bpr by mutableIntStateOf(16)
    var rowPx by mutableFloatStateOf(20f)
    var padPx by mutableFloatStateOf(4f)
    var viewportPx by mutableFloatStateOf(0f)

    val editable: Boolean get() = enabled && !readOnly
    val canGrow: Boolean get() = editable && resizable && bytes.size < maxSize

    /** The last offset the cursor may take: the append position when the bytes can grow. */
    val maxCursor: Int get() = if (canGrow) bytes.size else max(0, bytes.size - 1)

    /** Mode in use: insert only when the bytes may change size. */
    val mode: HexMode get() = if (resizable) view.mode else HexMode.Overwrite

    val rows: Int get() = max(1, ceil((maxCursor + 1).toDouble() / bpr).toInt())
    val contentPx: Float get() = rows * rowPx + 2 * padPx
    val maxScroll: Float get() = max(0f, contentPx - viewportPx)
    /** Whether the rows overflow the viewport: the scrollbar then lies over the body's right edge. */
    val scrolls: Boolean get() = contentPx > viewportPx + 0.5f
    val pageRows: Int get() = max(1, floor((viewportPx - 2 * padPx) / rowPx).toInt() - 1)

    // ------------------------------------------------------------------ announcements

    fun announce(text: String) {
        view.announcement = text
    }

    private fun refuse(text: String) {
        view.message = text
        announce(text)
    }

    // ------------------------------------------------------------------ navigation

    fun clampCursor() {
        val m = maxCursor
        if (view.cursor > m) view.cursor = m
        if (view.cursor < 0) view.cursor = 0
        val a = view.anchor
        if (a != null && (a > m || bytes.size == 0)) view.anchor = if (bytes.size == 0) null else min(a, max(0, bytes.size - 1))
    }

    fun move(to: Int, extend: Boolean) {
        val t = to.coerceIn(0, maxCursor)
        if (extend) {
            if (view.anchor == null) view.anchor = view.cursor
        } else {
            view.anchor = null
        }
        view.cursor = t
        view.pendingNibble = -1
        view.full = false
        view.message = null
        seal()
        reveal()
    }

    fun scrollBy(px: Float) {
        view.scrollPx = (view.scrollPx + px).coerceIn(0f, maxScroll)
    }

    fun reveal(offset: Int = view.cursor) {
        if (viewportPx <= 0f) return
        val top = padPx + (offset / bpr) * rowPx
        val s = view.scrollPx
        if (top < s + padPx) view.scrollPx = max(0f, top - padPx)
        else if (top + rowPx > s + viewportPx - padPx) view.scrollPx = min(maxScroll, top + rowPx + padPx - viewportPx)
    }

    // ------------------------------------------------------------------ keys

    private fun isPrimary(e: KeyEvent) = if (system == KeySystem.Mac) e.isMetaPressed else e.isCtrlPressed

    fun onKey(e: KeyEvent): Boolean {
        if (e.type != KeyEventType.KeyDown || !enabled) return false
        val shift = e.isShiftPressed
        // What AltGr or Option types is typed, and no shortcut.
        val typing = typesWithAlt(e, system)
        val primary = isPrimary(e) && !typing
        val c = view.cursor
        if (e.key == Key.Tab) {
            if (e.isCtrlPressed || e.isMetaPressed) return leave(!shift)
            if (!shift) {
                if (view.column == HexColumn.Hex) { switchColumn(HexColumn.Text); return true }
                return leave(true)
            }
            if (view.column == HexColumn.Text) { switchColumn(HexColumn.Hex); return true }
            return leave(false)
        }
        if (e.key == Key.MoveHome && (e.isCtrlPressed || e.isMetaPressed)) { move(0, shift); return true }
        if (e.key == Key.MoveEnd && (e.isCtrlPressed || e.isMetaPressed)) { move(maxCursor, shift); return true }
        // Not with Alt: on Windows that is also AltGr with a key that types nothing, such as X on a German keyboard.
        if (primary && !e.isAltPressed) {
            when (e.key) {
                Key.Z -> if (shift) redo() else undo()
                Key.Y -> redo()
                Key.A -> selectAll()
                Key.C -> copy()
                Key.X -> cut()
                Key.V -> paste()
                Key.F -> view.openFind()
                Key.G -> view.openGoTo()
                // The mode's second key, for keyboards without Insert (Mac): I for insert.
                Key.I -> if (shift) return false else toggleMode()
                else -> return false
            }
            return true
        }
        if (typing) return typed(e)
        if (e.isCtrlPressed && !e.isAltPressed && e.key == Key.Y) { redo(); return true }
        if (e.isCtrlPressed || e.isMetaPressed || e.isAltPressed) return false
        when (e.key) {
            Key.DirectionLeft -> move(c - 1, shift)
            Key.DirectionRight -> move(c + 1, shift)
            Key.DirectionUp -> if (c - bpr >= 0) move(c - bpr, shift) else move(c, shift)
            Key.DirectionDown -> if (c / bpr < maxCursor / bpr) move(min(c + bpr, maxCursor), shift) else move(c, shift)
            Key.MoveHome -> move(c - c % bpr, shift)
            Key.MoveEnd -> move(min(c - c % bpr + bpr - 1, maxCursor), shift)
            Key.PageUp -> {
                val step = pageRows * bpr
                scrollBy(-pageRows * rowPx)
                move(if (c - step >= 0) c - step else c % bpr, shift)
            }
            Key.PageDown -> {
                val step = pageRows * bpr
                scrollBy(pageRows * rowPx)
                move(if (c + step <= maxCursor) c + step else maxCursor, shift)
            }
            Key.Insert -> toggleMode()
            Key.Escape -> return escape()
            Key.Backspace -> backspace()
            Key.Delete -> deleteForward()
            Key.F3 -> find(!shift)
            Key.Enter, Key.NumPadEnter -> return false
            else -> return typed(e)
        }
        return true
    }

    private fun leave(forward: Boolean): Boolean {
        view.pendingNibble = -1
        focusManager?.moveFocus(if (forward) FocusDirection.Next else FocusDirection.Previous)
        return true
    }

    fun switchColumn(column: HexColumn) {
        view.pendingNibble = -1
        view.column = column
        seal()
        announce(if (column == HexColumn.Hex) Texts.hex.announce.hexColumn else Texts.hex.announce.textColumn)
    }

    private fun escape(): Boolean {
        return when {
            view.pendingNibble >= 0 -> { view.pendingNibble = -1; announce(Texts.hex.announce.halfByteAbandoned); true }
            view.anchor != null -> { view.anchor = null; true }
            else -> false
        }
    }

    fun toggleMode() {
        if (!editable) return
        if (!resizable) { refuse(HexWords.FIXED); return }
        view.mode = if (view.mode == HexMode.Overwrite) HexMode.Insert else HexMode.Overwrite
        view.pendingNibble = -1
        seal()
        announce(if (view.mode == HexMode.Insert) HexWords.INSERT else HexWords.OVERWRITE)
    }

    private fun typed(e: KeyEvent): Boolean {
        val cp = typedCharacter(e) ?: return false
        if (!editable) return true
        if (view.full && mode == HexMode.Overwrite && !canGrow) { refuse(HexWords.PAST_END); return true }
        if (view.column == HexColumn.Hex) {
            val d = Character.digit(cp, 16)
            if (d < 0) return false
            val high = view.pendingNibble
            if (high < 0) {
                // A half-typed byte: shown in the cell until the second digit (or Esc).
                if (bytes.size == 0 && !canGrow) return true
                if (view.anchor != null) {
                    val sel = view.selection!!
                    view.anchor = null
                    view.cursor = sel.first
                }
                if (mode == HexMode.Overwrite && view.cursor >= bytes.size && !canGrow) return true
                view.pendingNibble = d
                announce("${HexText.byte(d shl 4)[0]}_")
            } else {
                view.pendingNibble = -1
                write(byteArrayOf(((high shl 4) or d).toByte()), typing = true)
            }
            return true
        }
        val s = String(Character.toChars(cp))
        write(s.toByteArray(Charsets.UTF_8), typing = true)
        return true
    }

    /**
     * Writes [data] at the selection or the cursor in the current mode: Insert replaces the selection (or inserts at
     * the cursor); Overwrite writes from the selection's start (or the cursor) and appends what runs past the end
     * when the bytes may grow. Refused (with an announcement) past [maxSize] or past the end of a fixed size.
     */
    fun write(data: ByteArray, typing: Boolean): Boolean {
        if (!editable || data.isEmpty()) return false
        val size = bytes.size
        val sel = view.anchor?.let { view.selection!!.let { r -> r.first..min(r.last, size - 1) } }?.takeIf { !it.isEmpty() }
        val at = sel?.first ?: view.cursor
        val piece = HexBytes.of(data)
        val edit: HexEdit
        if (mode == HexMode.Insert) {
            val newSize = size - (sel?.let { it.last - it.first + 1 } ?: 0) + data.size
            if (newSize > maxSize) { refuse(HexWords.tooBig(maxSize)); return false }
            edit = if (sel != null) HexEdit.Batch(listOf(HexEdit.Delete(sel.first, sel.last - sel.first + 1), HexEdit.Insert(sel.first, piece)))
            else HexEdit.Insert(at, piece)
        } else {
            val over = min(data.size, max(0, size - at))
            val rest = data.size - over
            if (rest > 0 && !(resizable)) { refuse(HexWords.PAST_END); return false }
            if (size + rest > maxSize) { refuse(HexWords.tooBig(maxSize)); return false }
            edit = when {
                rest == 0 -> HexEdit.Overwrite(at, piece)
                over == 0 -> HexEdit.Insert(size, piece)
                else -> HexEdit.Batch(listOf(HexEdit.Overwrite(at, piece.slice(0, over)), HexEdit.Insert(size, piece.slice(over, data.size))))
            }
        }
        if (!typing) seal()
        send(edit)
        view.anchor = null
        view.message = null
        view.cursor = at + data.size
        clampAfterEdit(size + edit.sizeDelta)
        view.full = view.cursor < at + data.size
        reveal()
        if (!typing) {
            seal()
            announce(Texts.hex.announce.pasted(bytes = HexWords.bytes(data.size), offset = HexWords.at(at)))
        }
        return true
    }

    /** Clamps the cursor to the size the bytes will have once the edit is applied. */
    private fun clampAfterEdit(newSize: Int) {
        val m = if (editable && resizable && newSize < maxSize) newSize else max(0, newSize - 1)
        if (view.cursor > m) view.cursor = m
    }

    /** Sends [edit]; if the owner does not apply it (the bytes are unchanged two frames later), says so. */
    private fun send(edit: HexEdit) {
        val before = bytes
        val cursor = view.cursor
        onEdit(edit)
        val s = scope ?: return
        s.launch {
            withFrameNanos { }
            withFrameNanos { }
            if (bytes === before) {
                view.cursor = cursor.coerceIn(0, maxCursor)
                refuse(HexWords.REFUSED)
            }
        }
    }

    private fun backspace() {
        if (view.pendingNibble >= 0) { view.pendingNibble = -1; return }
        if (!editable) return
        val sel = view.selection
        if (mode == HexMode.Overwrite) {
            // Overwrite mode never changes the size: Backspace steps back over the byte before the cursor.
            move(view.cursor - 1, false)
            return
        }
        if (sel != null) { removeSelection(sel); return }
        val c = view.cursor
        if (c == 0) return
        send(HexEdit.Delete(c - 1, 1))
        view.cursor = c - 1
        reveal()
    }

    private fun deleteForward() {
        if (!editable) return
        view.pendingNibble = -1
        val sel = view.selection
        val c = view.cursor
        if (mode == HexMode.Overwrite) {
            // Overwrite mode never changes the size: Delete writes 00 over the selection or the cursor byte.
            val range = sel?.let { it.first..min(it.last, bytes.size - 1) } ?: (c..c)
            if (range.first >= bytes.size || range.isEmpty()) return
            seal()
            send(HexEdit.Overwrite(range.first, HexBytes.zeros(range.last - range.first + 1)))
            seal()
            announce(Texts.hex.announce.zeroed(bytes = HexWords.bytes(range.last - range.first + 1)))
            return
        }
        if (sel != null) { removeSelection(sel); return }
        if (c >= bytes.size) return
        send(HexEdit.Delete(c, 1))
    }

    private fun removeSelection(sel: IntRange) {
        val r = sel.first..min(sel.last, bytes.size - 1)
        if (r.isEmpty()) return
        seal()
        send(HexEdit.Delete(r.first, r.last - r.first + 1))
        seal()
        view.anchor = null
        view.cursor = r.first
        announce(Texts.hex.announce.removed(bytes = HexWords.bytes(r.last - r.first + 1)))
    }

    fun undo() {
        view.pendingNibble = -1
        if (onUndo?.invoke() == true) announce(Texts.hex.announce.undone)
    }

    fun redo() {
        view.pendingNibble = -1
        if (onRedo?.invoke() == true) announce(Texts.hex.announce.redone)
    }

    fun selectAll() {
        if (bytes.size == 0) return
        view.anchor = 0
        view.cursor = bytes.size - 1
        view.pendingNibble = -1
        seal()
        announce(Texts.hex.announce.selectedAll(bytes = HexWords.bytes(bytes.size)))
    }

    /** The selected range, or the cursor byte, within the bytes; null when there is no byte there. */
    fun copyRange(): IntRange? {
        val sel = view.selection?.let { it.first..min(it.last, bytes.size - 1) }
        val r = sel ?: (view.cursor..view.cursor)
        return r.takeIf { !it.isEmpty() && it.last < bytes.size }
    }

    fun copyText(): String? {
        val r = copyRange() ?: return null
        val data = ByteArray(r.last - r.first + 1).also { bytes.copyInto(it, 0, r.first, r.last + 1) }
        return if (view.column == HexColumn.Hex) HexText.format(data) else HexText.chars(data)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    fun copy(): Boolean {
        val text = copyText() ?: return false
        val cb = clipboard
        scope?.launch { runCatching { cb?.setClipEntry(ClipEntry(StringSelection(text))) } }
        val n = copyRange()!!.let { it.last - it.first + 1 }
        val copied = HexWords.bytes(n)
        announce(if (view.column == HexColumn.Hex) Texts.hex.announce.copiedAsHex(bytes = copied) else Texts.hex.announce.copiedAsText(bytes = copied))
        return true
    }

    fun cut() {
        if (!copy() || !editable) return
        if (mode == HexMode.Insert) view.selection?.let { removeSelection(it) } ?: run {
            val c = view.cursor
            if (c < bytes.size) send(HexEdit.Delete(c, 1))
        } else announce(Texts.hex.announce.cutNeedsInsert)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    fun paste() {
        if (!editable) return
        val cb = clipboard ?: return
        val s = scope ?: return
        s.launch {
            val text = runCatching { cb.getClipEntry()?.asAwtTransferable?.getTransferData(DataFlavor.stringFlavor) as String? }.getOrNull()
            pasteText(text)
        }
    }

    fun pasteText(text: String?) {
        if (text.isNullOrEmpty()) { refuse(HexWords.EMPTY_CLIPBOARD); return }
        val data = if (view.column == HexColumn.Hex) HexText.parseBytes(text) ?: run { refuse(HexWords.NOT_HEX); return }
        else text.toByteArray(Charsets.UTF_8)
        view.pendingNibble = -1
        write(data, typing = false)
    }

    // ------------------------------------------------------------------ find and go to

    /** Finds the query forward (or backward) from the selection or cursor, wrapping. Returns whether it found it. */
    fun find(forward: Boolean): Boolean {
        val pattern = HexText.parseQuery(view.findQuery)
        if (pattern == null) {
            view.findMessage = HexWords.NO_QUERY
            announce(HexWords.NO_QUERY)
            return false
        }
        val flat = bytes.toByteArray()
        val here = view.selection?.first ?: view.cursor
        var wrapped = false
        var i = if (forward) bytes.indexOf(pattern, here + 1, flat) else bytes.lastIndexOf(pattern, here - 1, flat)
        if (i < 0) {
            i = if (forward) bytes.indexOf(pattern, 0, flat) else bytes.lastIndexOf(pattern, flat.size - 1, flat)
            wrapped = i >= 0
        }
        if (i < 0) {
            view.notFound = HexWords.NOT_FOUND
            view.findMessage = view.notFound
            announce(Texts.hex.search.notFoundQuery(query = view.findQuery))
            return false
        }
        view.anchor = i
        view.cursor = i + pattern.size - 1
        view.pendingNibble = -1
        seal()
        reveal(i)
        view.findMessage = if (wrapped) (if (forward) HexWords.WRAPPED else HexWords.WRAPPED_BACK) else null
        val found = HexWords.bytes(pattern.size)
        val at = HexWords.at(i)
        announce(
            when {
                !wrapped -> Texts.hex.search.found(bytes = found, offset = at)
                forward -> Texts.hex.search.foundWrappedToStart(bytes = found, offset = at)
                else -> Texts.hex.search.foundWrappedToEnd(bytes = found, offset = at)
            },
        )
        return true
    }

    /** Goes to the offset in the Go to field; on an error, says so in the field. Returns whether it moved. */
    fun goTo(): Boolean {
        val o = HexText.parseOffset(view.gotoText)
        if (o == null) {
            view.gotoError = HexWords.NOT_OFFSET
            announce(HexWords.NOT_OFFSET)
            return false
        }
        val last = if (bytes.size == 0) -1L else bytes.size - 1L
        if (o > last && !(o == bytes.size.toLong() && canGrow)) {
            view.gotoError = HexWords.pastEnd(o, bytes.size)
            announce(view.gotoError!!)
            return false
        }
        view.gotoError = null
        move(o.toInt(), false)
        announce(Texts.hex.search.atOffset(offset = HexWords.at(o.toInt())))
        return true
    }

    // ------------------------------------------------------------------ pointer

    var dragging = false

    fun press(offset: Int, column: HexColumn, extend: Boolean) {
        view.column = column
        move(offset, extend)
        dragging = true
    }

    fun dragTo(offset: Int) {
        if (!dragging) return
        val t = offset.coerceIn(0, maxCursor)
        if (t != view.cursor) {
            if (view.anchor == null) view.anchor = view.cursor
            view.cursor = t
            reveal()
        }
    }

    /** Double-click: in the text column, the run of letters, digits and `_` around the byte; in the hex column, the byte. */
    fun doubleClick(offset: Int, column: HexColumn) {
        if (offset >= bytes.size) return
        if (column == HexColumn.Hex) { view.select(offset..offset); return }
        fun word(i: Int): Boolean {
            val b = bytes[i].toInt() and 0xFF
            return (b in '0'.code..'9'.code) || (b in 'A'.code..'Z'.code) || (b in 'a'.code..'z'.code) || b == '_'.code
        }
        if (!word(offset)) { view.select(offset..offset); return }
        var s = offset
        var e = offset
        while (s > 0 && word(s - 1)) s--
        while (e < bytes.size - 1 && word(e + 1)) e++
        view.select(s..e)
        announce(Texts.hex.announce.selected(bytes = HexWords.bytes(e - s + 1)))
    }
}
