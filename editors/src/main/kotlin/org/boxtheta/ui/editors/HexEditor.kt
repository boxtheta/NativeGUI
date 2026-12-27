package org.boxtheta.ui.editors

import androidx.compose.foundation.focusable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.semantics.Role
import org.boxtheta.ui.components.ButtonVariant
import org.boxtheta.ui.components.Menu
import org.boxtheta.ui.components.MenuItem
import org.boxtheta.ui.components.primitives.OverlayAlign
import org.boxtheta.ui.theme.BtPlatform
import org.boxtheta.ui.theme.BtSpace
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed as pointerShift
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.components.IconButton
import org.boxtheta.ui.components.SearchField
import org.boxtheta.ui.components.SegmentedControl
import org.boxtheta.ui.components.Select
import org.boxtheta.ui.components.SelectOption
import org.boxtheta.ui.components.Scrollbar
import org.boxtheta.ui.components.StatusBar
import org.boxtheta.ui.components.StatusBarAlign
import org.boxtheta.ui.components.StatusBarItem
import org.boxtheta.ui.components.Toolbar
import org.boxtheta.ui.components.Tooltip
import org.boxtheta.ui.components.TooltipSide
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.components.primitives.BtStates
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.theme.LocalBtTextStyle
import androidx.compose.ui.text.style.TextOverflow
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtColors
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.btFocusRingVisible
import org.boxtheta.ui.theme.drawInsetRing
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A hex editor (controlled): the application owns [bytes] and receives every change as a [HexEdit] through
 * [onEdit]; it applies it (`bytes = bytes.apply(edit)`), changes it, or ignores it to refuse it (the editor then
 * puts the cursor back and announces "Edit refused"). Three columns in the mono face on `surface-sunken`: offsets,
 * the bytes as hex pairs, the same bytes as text. [view] holds the cursor, selection, column, mode, row width and
 * byte order.
 *
 * [saved] is the save point: bytes written since then are drawn in `caution` (null: no marks). [history]: with a
 * [HexHistory] the application records into, the undo keys and buttons work. [toolbar] is [HexEditorToolbar.Full]
 * (default), [HexEditorToolbar.Compact] (one row in a 520 dp dialog) or [HexEditorToolbar.None]; [statusBar] can
 * be turned off for a bare editing surface. [resizable] false keeps the size fixed (overwrite only); [maxSize]
 * refuses typing and pasting past it. [bytesPerRow]: null lets the view (and the toolbar) choose, Auto by default;
 * a number fixes it. [regions] are labelled, tinted stretches (they may not overlap). The body grows with its
 * rows up to [maxVisibleRows] and then scrolls, unless the modifier sets its height. [inspector] chooses the
 * numbers the status bar shows; the bar takes at most two lines and leaves values out by
 * [HexEditorSpec.STATUS_DROP_ORDER] when they do not fit. Keys: see `editors/README.md`.
 */
@Composable
public fun HexEditor(
    bytes: HexBytes,
    onEdit: (HexEdit) -> Unit,
    modifier: Modifier = Modifier,
    saved: HexBytes? = null,
    history: HexHistory? = null,
    label: String = HexEditorDefaults.LABEL,
    toolbar: HexEditorToolbar = HexEditorToolbar.Full,
    statusBar: Boolean = true,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    resizable: Boolean = true,
    maxSize: Int = Int.MAX_VALUE,
    bytesPerRow: Int? = null,
    defaultEndianness: Endianness = Endianness.Little,
    regions: List<HexRegion> = emptyList(),
    maxVisibleRows: Int = HexEditorDefaults.MAX_VISIBLE_ROWS,
    view: HexEditorView = rememberHexEditorView(endianness = defaultEndianness),
    inspector: HexInspectorFields = HexInspectorFields.All,
) {
    val changes = remember(saved) { saved?.let { HexChanges(it) } }
    val changed = remember(changes, bytes) { changes?.count(bytes) ?: 0 }
    HexEditorImpl(
        bytes, onEdit, modifier, view, changes, changed, label, toolbar, statusBar, enabled, readOnly, resizable, maxSize,
        bytesPerRow, regions, maxVisibleRows, inspector,
        onUndo = history?.let { h -> { h.undo()?.let { onEdit(it); true } ?: false } },
        onRedo = history?.let { h -> { h.redo()?.let { onEdit(it); true } ?: false } },
        seal = { history?.seal() },
        canUndo = history?.canUndo ?: false,
        canRedo = history?.canRedo ?: false,
    )
}

/** The controlled editor with [toolbar] on ([HexEditorToolbar.Full]) or off ([HexEditorToolbar.None]), as in alpha.2. */
@Composable
public fun HexEditor(
    bytes: HexBytes,
    onEdit: (HexEdit) -> Unit,
    modifier: Modifier = Modifier,
    saved: HexBytes? = null,
    history: HexHistory? = null,
    label: String = HexEditorDefaults.LABEL,
    toolbar: Boolean,
    statusBar: Boolean = true,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    resizable: Boolean = true,
    maxSize: Int = Int.MAX_VALUE,
    bytesPerRow: Int? = null,
    defaultEndianness: Endianness = Endianness.Little,
    regions: List<HexRegion> = emptyList(),
    maxVisibleRows: Int = HexEditorDefaults.MAX_VISIBLE_ROWS,
    view: HexEditorView = rememberHexEditorView(endianness = defaultEndianness),
    inspector: HexInspectorFields = HexInspectorFields.All,
) {
    HexEditor(
        bytes, onEdit, modifier, saved, history, label, if (toolbar) HexEditorToolbar.Full else HexEditorToolbar.None, statusBar,
        enabled, readOnly, resizable, maxSize, bytesPerRow, defaultEndianness, regions, maxVisibleRows, view, inspector,
    )
}

/** The state form: the editor on a [HexEditorState] that owns the bytes, the history and the save point. */
@Composable
public fun HexEditor(
    state: HexEditorState,
    modifier: Modifier = Modifier,
    label: String = HexEditorDefaults.LABEL,
    toolbar: HexEditorToolbar = HexEditorToolbar.Full,
    statusBar: Boolean = true,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    resizable: Boolean = true,
    maxSize: Int = Int.MAX_VALUE,
    bytesPerRow: Int? = null,
    regions: List<HexRegion> = emptyList(),
    maxVisibleRows: Int = HexEditorDefaults.MAX_VISIBLE_ROWS,
    inspector: HexInspectorFields = HexInspectorFields.All,
) {
    HexEditorImpl(
        state.bytes, { state.apply(it) }, modifier, state.view, state.changes, state.changedCount, label, toolbar, statusBar,
        enabled, readOnly, resizable, maxSize, bytesPerRow, regions, maxVisibleRows, inspector,
        onUndo = { state.undo() },
        onRedo = { state.redo() },
        seal = { state.history.seal() },
        canUndo = state.canUndo,
        canRedo = state.canRedo,
    )
}

/** The state form with [toolbar] on ([HexEditorToolbar.Full]) or off ([HexEditorToolbar.None]), as in alpha.2. */
@Composable
public fun HexEditor(
    state: HexEditorState,
    modifier: Modifier = Modifier,
    label: String = HexEditorDefaults.LABEL,
    toolbar: Boolean,
    statusBar: Boolean = true,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    resizable: Boolean = true,
    maxSize: Int = Int.MAX_VALUE,
    bytesPerRow: Int? = null,
    regions: List<HexRegion> = emptyList(),
    maxVisibleRows: Int = HexEditorDefaults.MAX_VISIBLE_ROWS,
    inspector: HexInspectorFields = HexInspectorFields.All,
) {
    HexEditor(
        state, modifier, label, if (toolbar) HexEditorToolbar.Full else HexEditorToolbar.None, statusBar, enabled, readOnly,
        resizable, maxSize, bytesPerRow, regions, maxVisibleRows, inspector,
    )
}

private enum class HexPart { Toolbar, Bar, Body, Status }

/** Character-grid geometry of the body, in px. */
internal class HexGeometry(val cw: Float, val rowPx: Float, val padH: Float, val padV: Float, val gap: Float, val hair: Float, val bpr: Int) {
    val offsetX = padH
    val sep1 = (offsetX + HexEditorSpec.OFFSET_DIGITS * cw + gap).roundToInt().toFloat()
    val hexX = (sep1 + hair + gap).roundToInt().toFloat()
    val hexW = (3 * bpr - 1 + (bpr - 1) / HexEditorSpec.GROUP) * cw
    val sep2 = (hexX + hexW + gap).roundToInt().toFloat()
    val textX = (sep2 + hair + gap).roundToInt().toFloat()
    val width = textX + bpr * cw + padH

    fun cellX(i: Int) = hexX + (3 * i + i / HexEditorSpec.GROUP) * cw
    fun charX(i: Int) = textX + i * cw

    /** Left and right of byte [i]'s ground in the hex column; it reaches the next byte's ground when [joinNext]. */
    fun hexSpan(i: Int, joinNext: Boolean): Pair<Float, Float> {
        val l = cellX(i) - cw / 2
        val r = if (joinNext && i + 1 < bpr) cellX(i + 1) - cw / 2 else cellX(i) + 2.5f * cw
        return l to r
    }

    /** The byte column [i] and the column under x. */
    fun hit(x: Float): Pair<Int, HexColumn> {
        if (x < sep2) {
            for (i in 0 until bpr) if (x < cellX(i) + 2.5f * cw) return i to HexColumn.Hex
            return bpr - 1 to HexColumn.Hex
        }
        return floor((x - textX) / cw).toInt().coerceIn(0, bpr - 1) to HexColumn.Text
    }

    companion object {
        /** 16 bytes per row when [width] (px) holds them, else 8, else 4. */
        fun auto(width: Float, make: (Int) -> HexGeometry, scrollbar: Float): Int =
            listOf(16, 8).firstOrNull { make(it).width + scrollbar <= width } ?: 4
    }
}

@Composable
private fun HexEditorImpl(
    bytes: HexBytes,
    onEdit: (HexEdit) -> Unit,
    modifier: Modifier,
    view: HexEditorView,
    changes: HexChanges?,
    changedCount: Int,
    label: String,
    toolbar: HexEditorToolbar,
    statusBar: Boolean,
    enabled: Boolean,
    readOnly: Boolean,
    resizable: Boolean,
    maxSize: Int,
    fixedBytesPerRow: Int?,
    regions: List<HexRegion>,
    maxVisibleRows: Int,
    inspector: HexInspectorFields,
    onUndo: (() -> Boolean)?,
    onRedo: (() -> Boolean)?,
    seal: () -> Unit,
    canUndo: Boolean,
    canRedo: Boolean,
) {
    val sorted = remember(regions) { HexRegion.validate(regions); regions.sortedBy { it.range.first } }
    val ctl = remember(view) { HexController(view) }
    ctl.bytes = bytes
    ctl.onEdit = onEdit
    ctl.readOnly = readOnly
    ctl.enabled = enabled
    ctl.resizable = resizable
    ctl.maxSize = maxSize
    ctl.onUndo = onUndo
    ctl.onRedo = onRedo
    ctl.seal = seal
    ctl.clipboard = LocalClipboard.current
    ctl.scope = rememberCoroutineScope()
    ctl.focusManager = LocalFocusManager.current
    ctl.regions = sorted
    SideEffect { ctl.clampCursor() }

    val density = LocalDensity.current
    val type = Bt.type.code
    val style = remember(type) { type.copy(fontFeatureSettings = HexEditorSpec.NO_LIGATURES) }
    val measurer = rememberTextMeasurer(HexEditorSpec.LAYOUT_CACHE)
    val cw = remember(style, density) { measurer.measure("0".repeat(64), style).size.width / 64f }
    val rowPx = with(density) { style.lineHeight.toPx() }
    val padH = with(density) { HexEditorSpec.BodyPaddingH.toPx() }
    val padV = with(density) { HexEditorSpec.BodyPaddingV.toPx() }
    val gap = with(density) { HexEditorSpec.ColumnGap.toPx() }
    val hair = with(density) { BtStroke.strokeHairline.toPx() }
    val scrollbar = with(density) { HexEditorSpec.ScrollbarThickness.toPx() }
    fun geometry(bpr: Int) = HexGeometry(cw, rowPx, padH, padV, gap, hair, bpr)

    BoxWithConstraints(modifier.alpha(if (enabled) 1f else BtStates.DISABLED_ALPHA)) {
        val widthPx = if (constraints.hasBoundedWidth) constraints.maxWidth.toFloat() else geometry(16).width + scrollbar
        val chosen = fixedBytesPerRow ?: view.bytesPerRow
        val bpr = if (chosen > 0) chosen else HexGeometry.auto(widthPx, ::geometry, scrollbar)
        val geo = remember(cw, rowPx, padH, padV, gap, hair, bpr) { geometry(bpr) }
        SideEffect {
            ctl.bpr = bpr
            ctl.rowPx = rowPx
            ctl.padPx = padV
        }
        val rows = max(1, ceil((ctl.maxCursor + 1).toDouble() / bpr).toInt())
        val preferredBody = (min(rows, maxVisibleRows) * rowPx + 2 * padV).roundToInt()
        val minBody = (rowPx + 2 * padV).roundToInt()
        // Go to and Find have no field in a compact toolbar or without one: their keys open the search bar.
        val showBar = toolbar != HexEditorToolbar.Full && view.searchBar != null
        Layout(
            content = {
                when (toolbar) {
                    HexEditorToolbar.Full -> Box(Modifier.layoutId(HexPart.Toolbar)) { HexToolbarRow(ctl, label, canUndo, canRedo, fixedBytesPerRow == null) }
                    HexEditorToolbar.Compact -> Box(Modifier.layoutId(HexPart.Toolbar)) { HexCompactToolbar(ctl, label, canUndo, canRedo) }
                    HexEditorToolbar.None -> {}
                }
                if (showBar) Box(Modifier.layoutId(HexPart.Bar)) { HexSearchBar(ctl, label) }
                Box(Modifier.layoutId(HexPart.Body)) { HexBody(ctl, geo, changes, label, measurer, style) }
                if (statusBar) Box(Modifier.layoutId(HexPart.Status)) { HexStatus(ctl, changedCount, showMode = toolbar == HexEditorToolbar.None, inspector) }
            },
        ) { measurables, c ->
            val w = if (c.hasBoundedWidth) c.maxWidth else ceil(widthPx).toInt()
            val chrome = measurables.filter { it.layoutId != HexPart.Body }.associate { it.layoutId to it.measure(Constraints(minWidth = w, maxWidth = w)) }
            val chromeH = chrome.values.sumOf { it.height }
            var bodyH = preferredBody
            if (c.hasBoundedHeight) bodyH = min(bodyH, c.maxHeight - chromeH)
            bodyH = max(bodyH, c.minHeight - chromeH)
            bodyH = max(bodyH, minBody)
            val body = measurables.first { it.layoutId == HexPart.Body }.measure(Constraints.fixed(w, bodyH))
            val total = chromeH + bodyH
            layout(w, if (c.hasBoundedHeight) min(total, c.maxHeight) else total) {
                var y = 0
                for (part in HexPart.entries) {
                    val p = if (part == HexPart.Body) body else chrome[part] ?: continue
                    p.place(0, y)
                    y += p.height
                }
            }
        }
    }
}

/** The body: offsets, hex and text columns, drawn; plus the rows' semantics, the region tooltip and the scrollbar. */
@Composable
private fun HexBody(
    ctl: HexController,
    geo: HexGeometry,
    changes: HexChanges?,
    label: String,
    measurer: androidx.compose.ui.text.TextMeasurer,
    style: TextStyle,
) {
    val c = Bt.colors
    val view = ctl.view
    val bytes = ctl.bytes
    val source = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val ring = btFocusRingVisible(focused)
    val focusColor = c.focus
    var hover by remember { mutableStateOf<HexHover?>(null) }
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    // The summary assistive technology reads with the announcement (a polite live region).
    val sel = view.selection
    val region = HexRegion.at(ctl.regions, view.cursor)
    val cursorAt = HexWords.at(view.cursor)
    val inHex = view.column == HexColumn.Hex
    val cursorText = if (view.cursor < bytes.size) {
        val byte = HexText.byte(bytes[view.cursor].toInt() and 0xFF)
        if (inHex) Texts.hex.summary.offsetHex(offset = cursorAt, byte = byte) else Texts.hex.summary.offsetText(offset = cursorAt, byte = byte)
    } else if (inHex) {
        Texts.hex.summary.endHex(offset = cursorAt)
    } else {
        Texts.hex.summary.endText(offset = cursorAt)
    }
    val summary = buildString {
        append("${HexWords.bytes(bytes.size)}; $cursorText")
        if (sel != null) append("; " + Texts.hex.summary.selected(bytes = HexWords.bytes(sel.last - sel.first + 1), offset = HexWords.at(sel.first)))
        if (region != null) {
            val description = region.description
            append("; ")
            append(
                if (description == null) Texts.hex.summary.region(region = region.label)
                else Texts.hex.summary.regionDescribed(region = region.label, description = description),
            )
        }
        if (!ctl.readOnly) append("; " + if (ctl.mode == HexMode.Insert) Texts.hex.summary.insertMode else Texts.hex.summary.overwriteMode)
        if (ctl.regions.isNotEmpty()) {
            val list = ctl.regions.joinToString {
                Texts.hex.summary.regionRange(region = it.label, first = HexWords.at(it.range.first), last = HexWords.at(it.range.last))
            }
            append("; " + Texts.hex.summary.regions(list = list))
        }
    }
    val announcement = view.announcement
    // A cursor set before the first layout (by the app, or a state made with one) is scrolled into view once the
    // body has a height.
    val laidOut = ctl.viewportPx > 0f
    LaunchedEffect(laidOut) { if (laidOut) ctl.reveal() }

    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { ctl.viewportPx = it.height.toFloat(); view.scrollPx = view.scrollPx.coerceIn(0f, ctl.maxScroll) }
            .drawBehind { drawRect(c.surfaceSunken) }
            .semantics {
                contentDescription = label
                stateDescription = if (announcement.isEmpty()) summary else "$summary. $announcement"
                liveRegion = LiveRegionMode.Polite
                collectionInfo = CollectionInfo(rowCount = ctl.rows, columnCount = geo.bpr)
                if (!ctl.enabled) disabled()
            }
            .focusRequester(ctl.bodyRequester)
            .onFocusChanged {
                // Losing focus drops a half-typed byte; the first callback (never focused yet) does not.
                if (focused && !it.isFocused) view.pendingNibble = -1
                focused = it.isFocused
                if (it.isFocused) ctl.seal()
            }
            .onKeyEvent { ctl.onKey(it) }
            .focusable(ctl.enabled, source)
            .pointerHoverIcon(PointerIcon.Text)
            .pointerInput(ctl, geo, rtl) {
                var lastPress = 0L
                var lastOffset = -1
                // The button went down on the scrollbar and is still down: the bar has the pointer, wherever it goes.
                var barHeld = false
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        val ch = e.changes.firstOrNull() ?: continue
                        // Any event without the button ends it, and a selection drag too: a release outside the
                        // window may never come, and a drag left over from one would select under a held bar.
                        if (!e.buttons.isPrimaryPressed) { barHeld = false; ctl.dragging = false }
                        val bar = HexEditorSpec.ScrollbarThickness.toPx()
                        val overBar = ctl.scrolls && if (rtl) ch.position.x < bar else ch.position.x >= size.width - bar
                        fun offsetAt(p: Offset): Pair<Int, HexColumn> {
                            val row = floor((p.y + view.scrollPx - geo.padV) / geo.rowPx).toInt().coerceAtLeast(0)
                            val (i, col) = geo.hit(p.x)
                            return (row * geo.bpr + i).coerceIn(0, ctl.maxCursor) to col
                        }
                        when (e.type) {
                            PointerEventType.Scroll -> {
                                ctl.scrollBy(ch.scrollDelta.y * HexEditorSpec.ScrollPerUnit.toPx())
                                ch.consume()
                            }
                            PointerEventType.Press -> if (barHeld || (overBar && !ctl.dragging && e.buttons.isPrimaryPressed)) {
                                barHeld = true
                                lastPress = 0L // a click on a byte before and after is not a double-click
                            } else if (e.buttons.isPrimaryPressed && ctl.enabled) {
                                runCatching { ctl.bodyRequester.requestFocus() }
                                val (o, col) = offsetAt(ch.position)
                                val t = ch.uptimeMillis
                                if (t - lastPress <= viewConfiguration.doubleTapTimeoutMillis && o == lastOffset) {
                                    ctl.doubleClick(o, col)
                                    lastPress = 0L
                                } else {
                                    ctl.press(o, col, e.keyboardModifiers.pointerShift)
                                    lastPress = t
                                    lastOffset = o
                                }
                                ch.consume()
                            }
                            PointerEventType.Move, PointerEventType.Enter -> {
                                if (ctl.dragging && e.buttons.isPrimaryPressed) {
                                    val p = ch.position
                                    if (p.y < 0) ctl.scrollBy(-geo.rowPx) else if (p.y > size.height) ctl.scrollBy(geo.rowPx)
                                    ctl.dragTo(offsetAt(p).first)
                                } else if (barHeld || overBar) {
                                    hover = null
                                } else {
                                    val (o, col) = offsetAt(ch.position)
                                    val r = if (o < ctl.bytes.size) HexRegion.at(ctl.regions, o) else null
                                    hover = r?.let { reg ->
                                        val row = o / geo.bpr
                                        val i = o % geo.bpr
                                        val x = if (col == HexColumn.Hex) geo.cellX(i) else geo.charX(i)
                                        HexHover(reg, Offset(x, geo.padV + row * geo.rowPx - view.scrollPx), if (col == HexColumn.Hex) 2 * geo.cw else geo.cw)
                                    }
                                }
                            }
                            PointerEventType.Release -> ctl.dragging = false
                            PointerEventType.Exit -> {
                                // A popup opening over the body (a menu; the tooltip takes no pointer) also sends
                                // Exit: only a pointer that really left the body hides the tooltip.
                                val q = ch.position
                                if (q.x < 0 || q.y < 0 || q.x >= size.width || q.y >= size.height) hover = null
                            }
                        }
                    }
                }
            },
    ) {
        Spacer(
            Modifier.fillMaxSize().drawBehind {
                drawHexRows(ctl, geo, changes, measurer, style, c)
            }.then(if (ring) Modifier.drawInsetRing(focusColor, BtRadius.radius0) else Modifier),
        )
        HexRowSemantics(ctl, geo)
        hover?.let { (reg, at, widthPx) ->
            val w = with(density) { widthPx.toDp() }
            Tooltip(
                reg.label + (reg.description?.let { ": $it" } ?: ""),
                Modifier.offset { IntOffset(at.x.roundToInt(), at.y.roundToInt()) },
                side = TooltipSide.Top,
                open = true,
            ) { Spacer(Modifier.width(w).height(0.dp)) }
        }
        if (ctl.scrolls) {
            val adapter = remember(ctl) { HexScrollbarAdapter(ctl) }
            Scrollbar(adapter, Orientation.Vertical, Modifier.align(Alignment.CenterEnd).fillMaxHeight().pointerHoverIcon(PointerIcon.Default))
        }
    }
}

/** The region under the pointer, the top-left of the cell it is over (px) and that cell's width. */
private data class HexHover(val region: HexRegion, val at: Offset, val widthPx: Float)

private class HexScrollbarAdapter(private val ctl: HexController) : androidx.compose.foundation.v2.ScrollbarAdapter {
    override val scrollOffset: Double get() = ctl.view.scrollPx.toDouble()
    override val contentSize: Double get() = ctl.contentPx.toDouble()
    override val viewportSize: Double get() = ctl.viewportPx.toDouble()
    override suspend fun scrollTo(scrollOffset: Double) {
        ctl.view.scrollPx = scrollOffset.toFloat().coerceIn(0f, ctl.maxScroll)
    }
}

/** One invisible node per visible row for assistive technology: "Row 0x00000020: 41 42 …; text AB…". */
@Composable
private fun HexRowSemantics(ctl: HexController, geo: HexGeometry) {
    val view = ctl.view
    val first by remember(geo) { derivedStateOf { floor((view.scrollPx - geo.padV).coerceAtLeast(0f) / geo.rowPx).toInt() } }
    val count = ceil(ctl.viewportPx / geo.rowPx).toInt() + 1
    val bytes = ctl.bytes
    val sel = view.selection
    val lastRow = (ctl.rows - 1)
    val range = first..min(first + count, lastRow)
    Layout(
        content = {
            for (r in range) {
                val start = r * geo.bpr
                val end = min(start + geo.bpr, bytes.size)
                val data = if (end > start) ByteArray(end - start).also { bytes.copyInto(it, 0, start, end) } else ByteArray(0)
                val hasSel = sel != null && sel.first < start + geo.bpr && sel.last >= start
                // Asked for here, while composing, so that a change of language reaches the node.
                val said = Texts.hex.row(offset = HexWords.at(start), bytes = HexText.format(data), text = HexText.chars(data))
                Box(
                    Modifier.clearAndSetSemantics {
                        contentDescription = said
                        collectionItemInfo = CollectionItemInfo(rowIndex = r, rowSpan = 1, columnIndex = 0, columnSpan = geo.bpr)
                        selected = hasSel
                    },
                )
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, cs ->
        val w = cs.maxWidth
        val h = geo.rowPx.roundToInt()
        val ps = measurables.map { it.measure(Constraints.fixed(w, h)) }
        layout(cs.maxWidth, cs.maxHeight) {
            ps.forEachIndexed { k, p -> p.place(0, (geo.padV + (range.first + k) * geo.rowPx - view.scrollPx).roundToInt()) }
        }
    }
}

private fun regionGround(tone: HexRegionTone, c: BtColors): Color = when (tone) {
    // `line`, not `surface-raised`: on the `surface-sunken` body the raised surface is almost the body's own colour
    // in the dark theme (and lighter than it in the light one); `line` is a step darker or lighter in both.
    HexRegionTone.Neutral -> c.line
    HexRegionTone.Nominal -> c.nominalSoft
    HexRegionTone.Caution -> c.cautionSoft
    HexRegionTone.Fault -> c.faultSoft
}

private fun regionLine(tone: HexRegionTone, c: BtColors): Color = when (tone) {
    HexRegionTone.Neutral -> c.lineStrong
    HexRegionTone.Nominal -> c.nominal
    HexRegionTone.Caution -> c.caution
    HexRegionTone.Fault -> c.fault
}

/** A rectangle outline drawn inside l..r × t..b as four filled bars [w] thick (crisp at any scale). */
private fun DrawScope.outline(l: Float, t: Float, r: Float, b: Float, w: Float, color: Color) {
    drawRect(color, Offset(l, t), Size(r - l, w))
    drawRect(color, Offset(l, b - w), Size(r - l, w))
    drawRect(color, Offset(l, t), Size(w, b - t))
    drawRect(color, Offset(r - w, t), Size(w, b - t))
}

/** One line of a row's text from ([x], [top]). It never wraps: a row too wide for the panel is cut off at its edge. */
private fun DrawScope.rowText(measurer: androidx.compose.ui.text.TextMeasurer, text: AnnotatedString, x: Float, top: Float, style: TextStyle) =
    drawText(measurer.measure(text, style, softWrap = false, maxLines = 1), topLeft = Offset(x, top))

private fun DrawScope.drawHexRows(
    ctl: HexController,
    geo: HexGeometry,
    changes: HexChanges?,
    measurer: androidx.compose.ui.text.TextMeasurer,
    style: TextStyle,
    c: BtColors,
) {
    val view = ctl.view
    val bytes = ctl.bytes
    val bpr = geo.bpr
    val scroll = view.scrollPx
    val rowPx = geo.rowPx
    val first = floor((scroll - geo.padV).coerceAtLeast(0f) / rowPx).toInt()
    val last = min(ctl.rows - 1, floor((scroll + size.height) / rowPx).toInt())
    val sel = view.selection?.let { it.first..min(it.last, max(0, bytes.size - 1)) }?.takeIf { bytes.size > 0 }
    val cursor = view.cursor
    val pending = view.pendingNibble
    val rowBuf = ByteArray(bpr)
    val hair = geo.hair
    val faint = style.copy(color = c.inkFaint)
    val inkStyle = style.copy(color = c.ink)
    val mutedStyle = style.copy(color = c.inkMuted)
    val changedSpan = SpanStyle(color = c.caution)
    val pendingSpan = SpanStyle(color = c.signal)
    val underline = ceil(HexEditorSpec.RegionUnderline.toPx())
    // Whole pixels: crisp at 1x and 2x.
    val regionTick = ceil(HexEditorSpec.RegionTick.toPx())
    val regionGap = ceil(HexEditorSpec.RegionGap.toPx())
    val cursorW = HexEditorSpec.CursorStroke.toPx()
    val cursorOther = HexEditorSpec.CursorStrokeOther.toPx()
    val regions = ctl.regions

    // The column hairlines, the full height.
    drawRect(c.line, Offset(geo.sep1, 0f), Size(hair, size.height))
    drawRect(c.line, Offset(geo.sep2, 0f), Size(hair, size.height))

    for (row in first..last) {
        val start = row * bpr
        val end = min(start + bpr, bytes.size)
        val n = max(0, end - start)
        val top = (geo.padV + row * rowPx - scroll).roundToInt().toFloat()
        val bottom = top + rowPx.roundToInt()
        if (n > 0) bytes.copyInto(rowBuf, 0, start, end)

        // Region grounds, then the selection. [endGap] keeps a region's last byte clear of the next region's first.
        fun ground(i: Int, joinNext: Boolean, color: Color, endGap: Float = 0f, t: Float = top, h: Float = bottom - top) {
            val (l, r) = geo.hexSpan(i, joinNext)
            drawRect(color, Offset(l.roundToInt().toFloat(), t), Size(r.roundToInt() - endGap - l.roundToInt(), h))
            val tl = geo.charX(i).roundToInt().toFloat()
            val tr = geo.charX(i + 1).roundToInt().toFloat()
            drawRect(color, Offset(tl, t), Size(tr - endGap - tl, h))
        }
        /** The gap after byte [o], the last of [reg], when the next region starts right after it on the same row. */
        fun regionEndGap(reg: HexRegion, o: Int, i: Int): Float =
            if (o == reg.range.last && i + 1 < bpr && HexRegion.at(regions, o + 1)?.range?.first == o + 1) regionGap else 0f
        if (regions.isNotEmpty()) for (i in 0 until n) {
            val o = start + i
            val reg = HexRegion.at(regions, o) ?: continue
            ground(i, o + 1 <= reg.range.last, regionGround(reg.tone, c), regionEndGap(reg, o, i))
        }
        if (sel != null) for (i in 0 until n) {
            val o = start + i
            if (o in sel) ground(i, o + 1 <= sel.last, c.signalSoft)
        }

        // Text: offset, hex pairs, characters; changed bytes in caution, a half-typed byte in signal.
        rowText(measurer, AnnotatedString(HexText.offset(start.toLong())), geo.offsetX, top, faint)
        val changed = if (changes != null && n > 0) changes.ranges(bytes, start, end) else emptyList()
        val hex = StringBuilder(bpr * 3 + 4)
        val hexSpans = ArrayList<AnnotatedString.Range<SpanStyle>>()
        for (i in 0 until bpr) {
            if (i > 0) hex.append(if (i % HexEditorSpec.GROUP == 0) "  " else " ")
            val o = start + i
            val at = hex.length
            when {
                o == cursor && pending >= 0 -> {
                    hex.append(HexText.byte(pending shl 4)[0]).append('_')
                    hexSpans += AnnotatedString.Range(pendingSpan, at, at + 2)
                }
                i < n -> {
                    hex.append(HexText.byte(rowBuf[i].toInt() and 0xFF))
                    if (changed.any { o in it }) hexSpans += AnnotatedString.Range(changedSpan, at, at + 2)
                }
                else -> hex.append("  ")
            }
        }
        rowText(measurer, AnnotatedString(hex.toString(), hexSpans), geo.hexX, top, inkStyle)
        if (n > 0) {
            val chars = String(CharArray(n) { HexText.char(rowBuf[it].toInt() and 0xFF) })
            val textSpans = changed.mapNotNull { r ->
                val s = max(r.first, start) - start
                val e = min(r.last + 1, end) - start
                if (e > s) AnnotatedString.Range(changedSpan, s, e) else null
            }
            rowText(measurer, AnnotatedString(chars, textSpans), geo.textX, top, mutedStyle)
        }

        // Region underlines and start ticks, over the selection, so a region still shows inside it. A tick (the
        // full row, in the tone's line colour) marks where each region starts, also at the start of a row, and the
        // ground and underline of a region stop a gap short of a region right after it: adjacent regions of one
        // tone read as separate in both columns.
        if (regions.isNotEmpty()) for (i in 0 until n) {
            val o = start + i
            val reg = HexRegion.at(regions, o) ?: continue
            val color = regionLine(reg.tone, c)
            ground(i, o + 1 <= reg.range.last, color, regionEndGap(reg, o, i), t = bottom - underline, h = underline)
            if (o == reg.range.first) {
                val hl = geo.hexSpan(i, false).first.roundToInt().toFloat()
                drawRect(color, Offset(hl, top), Size(regionTick, bottom - top))
                drawRect(color, Offset(geo.charX(i).roundToInt().toFloat(), top), Size(regionTick, bottom - top))
            }
        }

        // The cursor: a signal outline in both columns, heavier in the column the keys go to.
        if (cursor / bpr == row) {
            val i = cursor % bpr
            val hl = (geo.cellX(i) - geo.cw / 4).roundToInt().toFloat()
            val hr = (geo.cellX(i) + 2.25f * geo.cw).roundToInt().toFloat()
            val tl = geo.charX(i).roundToInt().toFloat()
            val tr = geo.charX(i + 1).roundToInt().toFloat()
            val hexActive = view.column == HexColumn.Hex
            outline(hl, top, hr, bottom, if (hexActive) cursorW else cursorOther, c.signal)
            outline(tl, top, tr, bottom, if (hexActive) cursorOther else cursorW, c.signal)
        }
    }
}

/** The toolbar: undo, redo, Go to, Find (previous, next), the mode, bytes per row and byte order. */
@Composable
private fun HexToolbarRow(ctl: HexController, label: String, canUndo: Boolean, canRedo: Boolean, chooseRowWidth: Boolean) {
    val view = ctl.view
    Toolbar(Texts.hex.toolbar.toolsLabel(label = label)) {
        if (!ctl.readOnly) {
            IconButton(Texts.hex.toolbar.undo, { ctl.undo() }, enabled = ctl.enabled && canUndo) { BtText("↩") }
            IconButton(Texts.hex.toolbar.redo, { ctl.redo() }, enabled = ctl.enabled && canRedo) { BtText("↪") }
            Separator()
        }
        HexSearchControls(ctl, toolbar = true)
        Spacer()
        HexModeControl(ctl)
        if (chooseRowWidth) {
            val options = listOf(SelectOption("0", Texts.hex.toolbar.rowWidthAuto)) +
                HexEditorDefaults.BYTES_PER_ROW_CHOICES.map { SelectOption(it.toString(), Texts.hex.toolbar.rowWidthOption(count = it)) }
            Select(
                Texts.hex.toolbar.rowWidthLabel, options,
                value = view.bytesPerRow.toString(), onChange = { view.bytesPerRow = it.toInt() }, enabled = ctl.enabled, hideLabel = true,
            )
        }
        HexOrderControl(ctl)
    }
}

/**
 * The compact toolbar ([HexEditorToolbar.Compact]): undo, redo, the mode and the byte order, and a More menu with
 * Go to, Find, Find next and Find previous (which open the search bar, as their keys do).
 */
@Composable
private fun HexCompactToolbar(ctl: HexController, label: String, canUndo: Boolean, canRedo: Boolean) {
    val view = ctl.view
    Toolbar(Texts.hex.toolbar.toolsLabel(label = label)) {
        if (!ctl.readOnly) {
            IconButton(Texts.hex.toolbar.undo, { ctl.undo() }, enabled = ctl.enabled && canUndo) { BtText("↩") }
            IconButton(Texts.hex.toolbar.redo, { ctl.redo() }, enabled = ctl.enabled && canRedo) { BtText("↪") }
            Separator()
        }
        HexModeControl(ctl)
        HexOrderControl(ctl)
        Spacer()
        val primary = if (BtPlatform.isMac) "⌘" else "Ctrl+"
        Menu(
            HexWords.MORE,
            listOf(
                MenuItem.Action("goto", Texts.hex.toolbar.goToItem, shortcut = "${primary}G", enabled = ctl.enabled, onSelect = { view.openGoTo() }),
                MenuItem.Action("find", Texts.hex.toolbar.findItem, shortcut = "${primary}F", enabled = ctl.enabled, onSelect = { view.openFind() }),
                MenuItem.Separator,
                MenuItem.Action(
                    "next",
                    Texts.hex.toolbar.findNext,
                    shortcut = "F3",
                    enabled = ctl.enabled && view.findQuery.isNotEmpty(),
                    onSelect = { ctl.find(true) },
                ),
                MenuItem.Action(
                    "previous",
                    Texts.hex.toolbar.findPrevious,
                    shortcut = "⇧F3",
                    enabled = ctl.enabled && view.findQuery.isNotEmpty(),
                    onSelect = { ctl.find(false) },
                ),
            ),
            align = OverlayAlign.End,
            variant = ButtonVariant.Ghost,
            size = ButtonSize.Sm,
        )
    }
}

/** Overwrite | Insert (not when the size is fixed or read-only). */
@Composable
private fun org.boxtheta.ui.components.ToolbarScope.HexModeControl(ctl: HexController) {
    if (!ctl.readOnly && ctl.resizable) {
        SegmentedControl(
            Texts.hex.mode.label, listOf(SelectOption("Overwrite", Texts.hex.mode.overwrite), SelectOption("Insert", Texts.hex.mode.insert)),
            value = if (ctl.mode == HexMode.Insert) "Insert" else "Overwrite",
            onChange = { if ((it == "Insert") != (ctl.mode == HexMode.Insert)) ctl.toggleMode() },
            size = org.boxtheta.ui.components.SegmentedControlSize.Sm,
            enabled = ctl.enabled,
        )
    }
}

/** LE | BE for the inspector. */
@Composable
private fun HexOrderControl(ctl: HexController) {
    val view = ctl.view
    SegmentedControl(
        Texts.hex.toolbar.byteOrderLabel, listOf(SelectOption("LE", "LE"), SelectOption("BE", "BE")),
        value = if (view.endianness == Endianness.Big) "BE" else "LE",
        onChange = {
            view.endianness = if (it == "BE") Endianness.Big else Endianness.Little
            ctl.announce(if (it == "BE") Texts.hex.announce.bigEndian else Texts.hex.announce.littleEndian)
        },
        size = org.boxtheta.ui.components.SegmentedControlSize.Sm,
        enabled = ctl.enabled,
    )
}

/**
 * The value a search field is composed with: [text] with the caret and selection of [held], cut to its length. The
 * cut is kept, as BasicTextField keeps it for a String: a longer text later does not bring the old selection back.
 * An edit is a text other than this value's: the view's own may be newer, set by the application since.
 */
@Composable
private fun cutToText(held: MutableState<TextFieldValue>, text: String): TextFieldValue {
    val field = held.value.copy(text = text)
    SideEffect { if (field.selection != held.value.selection || field.composition != held.value.composition) held.value = field }
    return field
}

/** Go to and Find, with Find's previous and next buttons and its message, for the toolbar and the search bar. */
@Composable
private fun org.boxtheta.ui.components.ToolbarScope.HexSearchControls(ctl: HexController, toolbar: Boolean, only: HexSearchField? = null) {
    val view = ctl.view
    val goto = remember { FocusRequester() }
    val find = remember { FocusRequester() }
    // The caret and selection of each field; the text is the view's, which the application may set at any time.
    val gotoHeld = remember { mutableStateOf(TextFieldValue(view.gotoText)) }
    val findHeld = remember { mutableStateOf(TextFieldValue(view.findQuery)) }
    val request = view.focusRequest
    LaunchedEffect(request) {
        // The old text is selected, so typing replaces it. A disabled field takes no focus, so nothing is selected.
        fun all(text: String) = TextFieldValue(text, TextRange(0, text.length))
        if (ctl.enabled) when (request) {
            HexSearchField.Find -> { findHeld.value = all(view.findQuery); runCatching { find.requestFocus() } }
            HexSearchField.GoTo -> { gotoHeld.value = all(view.gotoText); runCatching { goto.requestFocus() } }
            null -> {}
        }
        if (request != null) view.focusRequest = null
    }
    fun back() {
        if (!toolbar) view.searchBar = null
        runCatching { ctl.bodyRequester.requestFocus() }
    }
    fun Modifier.fieldKeys(onEnter: (shift: Boolean) -> Unit) = onPreviewKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when (e.key) {
            Key.Escape -> { back(); true }
            Key.Enter, Key.NumPadEnter -> { onEnter(e.isShiftPressed); true }
            else -> false
        }
    }
    if (only == null || only == HexSearchField.GoTo) {
        val field = cutToText(gotoHeld, view.gotoText)
        SearchField(
            Texts.hex.search.goToLabel,
            field,
            {
                gotoHeld.value = it
                if (it.text != field.text) { view.gotoText = it.text; view.gotoError = null }
            },
            Modifier.width(HexEditorSpec.SearchFieldWidth).focusRequester(goto).fieldKeys { if (ctl.goTo()) back() },
            hideLabel = true,
            placeholder = Texts.hex.search.goToPlaceholder,
            error = view.gotoError,
            enabled = ctl.enabled,
        )
    }
    if (only == null || only == HexSearchField.Find) {
        val field = cutToText(findHeld, view.findQuery)
        SearchField(
            Texts.hex.search.findLabel,
            field,
            {
                findHeld.value = it
                if (it.text != field.text) { view.findQuery = it.text; view.findMessage = null }
            },
            Modifier.width(HexEditorSpec.SearchFieldWidth).focusRequester(find).fieldKeys { shift -> ctl.find(!shift) },
            hideLabel = true,
            placeholder = Texts.hex.search.findPlaceholder,
            enabled = ctl.enabled,
        )
        IconButton(Texts.hex.search.previousMatch, { ctl.find(false) }, enabled = ctl.enabled && view.findQuery.isNotEmpty()) { BtText(BtGlyphs.ARROW_UP) }
        IconButton(Texts.hex.search.nextMatch, { ctl.find(true) }, enabled = ctl.enabled && view.findQuery.isNotEmpty()) { BtText(BtGlyphs.ARROW_DOWN) }
        view.findMessage?.let { m ->
            BtText(m, style = Bt.type.code, color = if (m == view.notFound) Bt.colors.fault else Bt.colors.inkMuted, maxLines = 1)
        }
    }
}

/** Without the toolbar: Ctrl/Cmd+F or G opens this bar with the one field; Esc closes it. */
@Composable
private fun HexSearchBar(ctl: HexController, label: String) {
    val which = ctl.view.searchBar ?: return
    val name = if (which == HexSearchField.Find) Texts.hex.toolbar.findBarLabel(label = label) else Texts.hex.toolbar.goToBarLabel(label = label)
    Toolbar(name, dense = true) {
        HexSearchControls(ctl, toolbar = false, only = which)
        Spacer()
        IconButton(
            Texts.hex.toolbar.closeButton,
            { ctl.view.searchBar = null; runCatching { ctl.bodyRequester.requestFocus() } },
            size = ButtonSize.Sm,
        ) { BtText(BtGlyphs.TIMES) }
    }
}

/**
 * The status bar: offset, selection, region, the inspector's chosen numbers, the byte order, the mode ([showMode]:
 * a control that toggles it), messages, changes and size. It takes at most [HexEditorSpec.STATUS_MAX_LINES]
 * lines: when the items do not fit, they are left out in [HexEditorSpec.STATUS_DROP_ORDER].
 */
@Composable
private fun HexStatus(ctl: HexController, changedCount: Int, showMode: Boolean, inspector: HexInspectorFields) {
    val view = ctl.view
    val bytes = ctl.bytes
    val sel = view.selection?.let { it.first..min(it.last, bytes.size - 1) }?.takeIf { !it.isEmpty() }
    val from = sel?.first ?: view.cursor
    val count = if (sel != null) min(8, sel.last - sel.first + 1) else min(8, max(0, bytes.size - view.cursor))
    val data = ByteArray(max(0, count)).also { if (count > 0) bytes.copyInto(it, 0, from, from + count) }
    val numbers = HexInspector.read(data, view.endianness).filter { inspector.shows(it.type) }
    val region = if (view.cursor < bytes.size) HexRegion.at(ctl.regions, view.cursor) else null
    val items = buildList {
        add(StatusBarItem(Texts.hex.status.offset, "0x${HexText.offset(view.cursor.toLong())}", id = "offset"))
        add(StatusBarItem(
            Texts.hex.status.selection,
            if (sel == null) Texts.hex.status.noSelection else HexWords.bytes(sel.last - sel.first + 1),
            id = "selection",
        ))
        if (region != null) add(StatusBarItem(Texts.hex.status.region, region.label, id = "region"))
        for (n in numbers) add(StatusBarItem(n.type, n.value, id = n.type))
        if (inspector.types.isNotEmpty()) add(StatusBarItem(
            null,
            if (view.endianness == Endianness.Big) Texts.hex.status.bigEndian else Texts.hex.status.littleEndian,
            id = "order",
        ))
        if (showMode && !ctl.readOnly) add(StatusBarItem(null, { HexModeToggle(ctl) }, id = "mode"))
        view.message?.let { m -> add(StatusBarItem(null, { BtText(m, color = Bt.colors.fault, maxLines = 1) }, id = "message")) }
        add(StatusBarItem(null, Texts.hex.status.bytesChanged(changedCount), id = "changed", align = StatusBarAlign.End))
        add(StatusBarItem(Texts.hex.status.size, HexWords.bytes(bytes.size), id = "size", align = StatusBarAlign.End))
    }
    // At most two lines: measure the bar in trial compositions (no semantics, never placed), leaving out the next
    // item in the drop order while it is taller; then compose the bar that fits.
    SubcomposeLayout { constraints ->
        val free = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val line = HexEditorSpec.StatusLineHeight.toPx()
        val chrome = (BtSpace.space1 * 2 + BtStroke.strokeHairline).toPx()
        val lines = HexEditorSpec.STATUS_MAX_LINES
        val maxHeight = ceil(chrome + lines * line + (lines - 1) * BtSpace.space1.toPx()).toInt()
        fun trial(slot: Int, shown: List<StatusBarItem>) =
            subcompose(slot) { Box(Modifier.clearAndSetSemantics { }) { StatusBar(shown, label = HexWords.STATUS_LABEL) } }.single().measure(free)
        var shown = items
        var height = trial(0, shown).height
        var step = 0
        for (id in HexEditorSpec.STATUS_DROP_ORDER) {
            if (height <= maxHeight) break
            if (shown.none { it.id == id }) continue
            shown = shown.filter { it.id != id }
            height = trial(++step, shown).height
        }
        val placeable = subcompose("shown") { StatusBar(shown, label = HexWords.STATUS_LABEL) }.single().measure(constraints)
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
}

/**
 * The mode in the status bar as a control (no toolbar): "overwrite" or "insert" in the bar's text, which a click
 * toggles (refused when the size is fixed). It looks like the bar's other values until hovered; it is not a Tab
 * stop (the keys are Insert and Cmd/Ctrl+I), and assistive technology sees a button that toggles the mode.
 */
@Composable
private fun HexModeToggle(ctl: HexController) {
    val c = Bt.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val insert = ctl.mode == HexMode.Insert
    val active = ctl.editable && ctl.resizable
    val text = if (insert) Texts.hex.status.insertToggle else Texts.hex.status.overwriteToggle
    val style = LocalBtTextStyle.current ?: Bt.type.data
    // Drawn as the bar's text values are (StatusBar's text slot), so it reads as one of them until hovered.
    BtText(
        text,
        Modifier
            .btCssTextWidth(text, style)
            .then(if (active && hovered) Modifier.background(c.surfaceRaised, RoundedCornerShape(BtRadius.radiusSm)) else Modifier)
            .focusProperties { canFocus = false }
            .then(
                if (active) Modifier.hoverable(source).pointerHoverIcon(PointerIcon.Hand)
                    .clickable(source, indication = null, role = Role.Button, onClickLabel = HexWords.TOGGLE_MODE) { ctl.toggleMode() }
                else Modifier,
            ),
        style = style,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Visible,
    )
}
