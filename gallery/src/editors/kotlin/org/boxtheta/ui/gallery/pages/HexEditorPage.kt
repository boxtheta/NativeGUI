package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.components.ButtonVariant
import org.boxtheta.ui.components.Dialog
import org.boxtheta.ui.editors.Endianness
import org.boxtheta.ui.editors.HexBytes
import org.boxtheta.ui.editors.HexEdit
import org.boxtheta.ui.editors.HexEditor
import org.boxtheta.ui.editors.HexEditorState
import org.boxtheta.ui.editors.HexEditorToolbar
import org.boxtheta.ui.editors.HexInspectorFields
import org.boxtheta.ui.editors.HexNumberType
import org.boxtheta.ui.editors.HexEditorView
import org.boxtheta.ui.editors.HexMode
import org.boxtheta.ui.editors.HexRegion
import org.boxtheta.ui.editors.HexRegionTone
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

/**
 * HexEditor has only a picture card in the design system (no web preview), so it is in [org.boxtheta.ui.gallery.GalleryPages.withoutBrowserReference]:
 * the reference section reproduces the approved mockup's state (96 bytes, a 4-byte selection at 0x24, two bytes
 * changed since the save point, overwrite mode).
 */
val HexEditorPage = GalleryPage(
    name = "HexEditor",
    reference = { HexEditorReference() },
    states = { HexEditorStates() },
)

/** The example bytes: a small record with a magic, a name and counters. */
object HexEditorExample {
    val bytes96: ByteArray = ByteArray(96) { i ->
        when (i) {
            in 0..3 -> "BXTA"[i].code
            in 16..31 -> "core0.vdd_0v85\u0000\u0000"[i - 16].code
            else -> (i * 37 + 11) and 0xFF
        }.toByte()
    }

    /** 96 bytes, two of them written since the save point, [select] selected. */
    fun state(view: HexEditorView = HexEditorView(), select: IntRange? = 0x24..0x27): HexEditorState =
        HexEditorState(HexBytes.of(bytes96), view = view).apply {
            apply(HexEdit.Overwrite(0x0A, HexBytes.of(0xFF)))
            history.seal()
            apply(HexEdit.Overwrite(0x31, HexBytes.of(0x42)))
            history.seal()
            if (select != null) view.select(select)
        }

    /** An encrypted envelope: a 4-byte header, a 12-byte nonce, the ciphertext, a 16-byte tag. */
    fun envelope(size: Int): ByteArray = ByteArray(size) { i -> if (i < 4) byteArrayOf(0x45, 0x4E, 0x56, 0x01)[i] else ((i * 151 + 7) and 0xFF).toByte() }

    fun envelopeRegions(size: Int) = listOf(
        HexRegion(0..3, "Header", HexRegionTone.Neutral, "magic ENV and version 1"),
        HexRegion(4..15, "Nonce", HexRegionTone.Nominal, "12 bytes"),
        HexRegion(16 until size - 16, "Ciphertext", HexRegionTone.Caution),
        HexRegion(size - 16 until size, "Tag", HexRegionTone.Fault, "16-byte authentication tag"),
    )
}

@Composable
fun HexEditorReference() {
    val state = remember { HexEditorExample.state() }
    BtStackLayout {
        HexEditor(state, Modifier.fillMaxWidth())
    }
}

/**
 * Insert mode, a half-typed byte, the find bar (no toolbar) reporting "Not found", a go-to error, the big-endian
 * inspector, labelled regions, read-only, bare, the dialog sizes the first consumer uses (6 and 300 bytes at
 * 560 dp), and a live editor with its save point.
 */
@Composable
fun HexEditorStates() {
    BtStackLayout {
        StatesSection("Insert mode") {
            val state = remember { HexEditorExample.state(HexEditorView(mode = HexMode.Insert), select = null).apply { view.moveTo(0x31) } }
            HexEditor(state, Modifier.fillMaxWidth(), maxVisibleRows = 3)
        }
        StatesSection("A half-typed byte: the first digit shows until the second (Esc abandons it)") {
            val state = remember { HexEditorExample.state(select = null).apply { view.moveTo(0x12); view.pendingNibble = 0xC } }
            HexEditor(state, Modifier.fillMaxWidth(), statusBar = false, maxVisibleRows = 3)
        }
        StatesSection("Find bar without the toolbar (Ctrl/Cmd+F): not found") {
            val state = remember {
                HexEditorExample.state(select = null).apply {
                    view.openFind("CA FE BA BE", focus = false)
                    view.findMessage = "Not found"
                }
            }
            HexEditor(state, Modifier.fillMaxWidth(), toolbar = false, maxVisibleRows = 3)
        }
        StatesSection("Go to: an offset past the end") {
            val state = remember {
                HexEditorExample.state(select = null).apply {
                    view.gotoText = "0x1000"
                    view.gotoError = "0x1000 is past the end (last byte 0x5F)"
                }
            }
            HexEditor(state, Modifier.fillMaxWidth(), statusBar = false, maxVisibleRows = 2)
        }
        StatesSection("Big-endian inspector") {
            val state = remember { HexEditorExample.state(HexEditorView(endianness = Endianness.Big)) }
            HexEditor(state, Modifier.fillMaxWidth(), toolbar = false, maxVisibleRows = 3)
        }
        StatesSection("Labelled regions: an envelope (header, nonce, ciphertext, tag), cursor in the nonce") {
            val size = 96
            val state = remember { HexEditorState(HexBytes.of(HexEditorExample.envelope(size))).apply { view.select(0x06..0x09) } }
            HexEditor(state, Modifier.fillMaxWidth(), regions = HexEditorExample.envelopeRegions(size), resizable = false)
        }
        StatesSection("Read-only viewer: selection, copy, find, go to and the inspector still work") {
            val state = remember { HexEditorExample.state() }
            HexEditor(state, Modifier.fillMaxWidth(), readOnly = true, maxVisibleRows = 3)
        }
        StatesSection("Bare: no toolbar, no status bar") {
            val state = remember { HexEditorExample.state() }
            HexEditor(state, Modifier.fillMaxWidth(), toolbar = false, statusBar = false, maxVisibleRows = 4)
        }
        StatesSection("In a 560 dp dialog: 6 bytes (a fixed-size value; the rows fit at 8 per row)") {
            val state = remember { HexEditorState(HexBytes.of(0x01, 0x00, 0x00, 0x00, 0xFF, 0x7F)) }
            HexDialog("Edit binary value", state, resizable = false)
        }
        StatesSection("In a 560 dp dialog: 300 bytes with regions, up to 8 rows then it scrolls") {
            val state = remember { HexEditorState(HexBytes.of(HexEditorExample.envelope(300))) }
            HexDialog("Edit binary value", state, regions = HexEditorExample.envelopeRegions(300), maxVisibleRows = 8)
        }
        StatesSection("In a 560 dp dialog: compact toolbar (one row; Go to and Find in More), u32 and i32 only, status bar") {
            val state = remember { HexEditorState(HexBytes.of(0x1E, 0x00, 0x00, 0x00, 0xFF, 0x7F, 0x00, 0x80)).apply { view.select(0..3) } }
            HexDialog(
                "Edit binary value", state, toolbar = HexEditorToolbar.Compact, statusBar = true,
                inspector = HexInspectorFields.of(HexNumberType.U32, HexNumberType.I32),
            )
        }
        StatesSection("In a 560 dp dialog: compact toolbar and every inspector value, 300 bytes with regions; the status bar keeps to two lines") {
            val state = remember { HexEditorState(HexBytes.of(HexEditorExample.envelope(300))).apply { view.select(0x04..0x0B) } }
            HexDialog(
                "Edit binary value", state, regions = HexEditorExample.envelopeRegions(300), maxVisibleRows = 6,
                toolbar = HexEditorToolbar.Compact, statusBar = true,
            )
        }
        StatesSection("In a 560 dp dialog: no toolbar; the status bar's mode is a control (click, Insert or Cmd/Ctrl+I toggle it), no inspector") {
            val state = remember { HexEditorState(HexBytes.of(HexEditorExample.envelope(48)), view = HexEditorView(mode = HexMode.Insert)) }
            HexDialog("Edit binary value", state, maxVisibleRows = 3, toolbar = HexEditorToolbar.None, statusBar = true, inspector = HexInspectorFields.None)
        }
        StatesSection("Live: type, undo, mark saved (the amber marks clear)") {
            val state = remember { HexEditorExample.state(select = null) }
            Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
                Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
                    Button("Mark saved", { state.markSaved() }, size = ButtonSize.Sm, enabled = state.hasChanges)
                    Button("Revert", { state.load(state.initial) }, size = ButtonSize.Sm, variant = ButtonVariant.Ghost)
                }
                HexEditor(state, Modifier.fillMaxWidth(), maxSize = 65536, maxVisibleRows = 6)
                BtText(
                    if (state.hasChanges) "${state.changedCount} bytes changed, not saved" else "Saved",
                    style = Bt.type.caption, color = Bt.colors.inkMuted,
                )
            }
        }
    }
}

/** The first consumer's layout: a bare editor in a 560 dp dialog, with the value name above it. */
@Composable
private fun HexDialog(
    title: String,
    state: HexEditorState,
    resizable: Boolean = true,
    regions: List<HexRegion> = emptyList(),
    maxVisibleRows: Int = 16,
    toolbar: HexEditorToolbar = HexEditorToolbar.None,
    statusBar: Boolean = false,
    inspector: HexInspectorFields = HexInspectorFields.All,
) {
    Dialog(
        title, Modifier.width(560.dp), inline = true,
        actions = {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
                Button("Cancel", {}, variant = ButtonVariant.Secondary)
                Button("OK", {}, variant = ButtonVariant.Primary)
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
            BtText("Value name: Signature (REG_BINARY, ${state.bytes.size} bytes)", style = Bt.type.bodySm, color = Bt.colors.inkMuted)
            HexEditor(
                state, Modifier.fillMaxWidth(), toolbar = toolbar, statusBar = statusBar, resizable = resizable, maxSize = 65536,
                regions = regions, maxVisibleRows = maxVisibleRows, inspector = inspector,
            )
        }
    }
}
