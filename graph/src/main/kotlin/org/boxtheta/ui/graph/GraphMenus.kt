package org.boxtheta.ui.graph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.PopupPositionProvider
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.components.ContextMenu
import org.boxtheta.ui.components.IconButton
import org.boxtheta.ui.components.MenuItem
import org.boxtheta.ui.components.SearchField
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.components.primitives.ListBoxRow
import org.boxtheta.ui.components.primitives.PositionedOverlay
import org.boxtheta.ui.components.primitives.btOverlayEnter
import org.boxtheta.ui.components.primitives.btOverlaySurface
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtLabel
import org.boxtheta.ui.theme.BtPlatform
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.btContentColor
import kotlin.math.roundToInt

/** Words of the editor's menus and controls. */
public object GraphMenuText {
    public val ADD_NODE: String get() = Texts.menus.addNode
    public val ADD_NODE_MENU: String get() = Texts.menus.addNodeMenu
    public val SEARCH_PLACEHOLDER: String get() = Texts.menus.searchPlaceholder
    public val NO_MATCH: String get() = Texts.menus.noMatch
    public val OTHER_CATEGORY: String get() = Texts.menus.otherCategory
    public val COPY: String get() = Texts.menus.copy
    public val CUT: String get() = Texts.menus.cut
    public val DUPLICATE: String get() = Texts.menus.duplicate
    public val DISCONNECT: String get() = Texts.menus.disconnect
    public val FRAME_SELECTION: String get() = Texts.menus.frameSelection
    public val DELETE: String get() = Texts.menus.delete
    public val RENAME: String get() = Texts.menus.rename
    public val SELECT_CONTENTS: String get() = Texts.menus.selectContents
    public val DELETE_FRAME: String get() = Texts.menus.deleteFrame
    public val ZOOM_IN: String get() = Texts.menus.zoomIn
    public val ZOOM_OUT: String get() = Texts.menus.zoomOut
    public val FIT: String get() = Texts.menus.fit
    public val MINIMAP: String get() = Texts.menus.minimap
}

/** Places a floating layer's top-left corner [offset] px from its anchor's (the editor's) top-left, inside the window. */
private class AtPointPositionProvider(private val offset: IntOffset, private val marginPx: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = anchorBounds.left + offset.x
        val y = anchorBounds.top + offset.y
        return IntOffset(
            maxOf(marginPx, minOf(x, windowSize.width - popupContentSize.width - marginPx)),
            maxOf(marginPx, minOf(y, windowSize.height - popupContentSize.height - marginPx)),
        )
    }
}

private sealed interface AddMenuRow {
    data class Header(val title: String) : AddMenuRow
    data class Type(val type: NodeType, val index: Int) : AddMenuRow
}

/**
 * The add-node menu: a search field over the schema's node types (all of them, or those that take [menu]'s
 * wire), grouped by category in the schema's order. Typing filters by title, category or id; ↑/↓ move the
 * highlighted type, Enter or a click adds it where the menu was opened, Esc or a click outside closes. Focus
 * stays in the search field; the highlighted type is the list's state. Built on the [Menu] list's parts:
 * [PositionedOverlay], the overlay surface and [ListBoxRow].
 */
@Composable
internal fun GraphAddNodeMenu(ctl: GraphController, menu: AddMenu) {
    val c = Bt.colors
    val density = LocalDensity.current
    val types = remember(menu) { ctl.menuTypes(menu.from) }
    var query by remember { mutableStateOf("") }
    var active by remember { mutableIntStateOf(0) }
    val shown = remember(types, query) {
        val q = query.trim()
        types.filter { q.isEmpty() || it.title.contains(q, true) || it.id.contains(q, true) || (it.category?.contains(q, true) == true) }
    }
    val other = GraphMenuText.OTHER_CATEGORY
    val menuLabel = GraphMenuText.ADD_NODE_MENU
    val rows = remember(shown, other) {
        val order = LinkedHashMap<String, MutableList<NodeType>>()
        for (t in shown) order.getOrPut(t.category ?: other) { ArrayList() } += t
        var i = 0
        buildList {
            for ((cat, list) in order) {
                add(AddMenuRow.Header(cat))
                list.forEach { add(AddMenuRow.Type(it, i++)) }
            }
        }
    }
    val items = rows.filterIsInstance<AddMenuRow.Type>()
    val current = active.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val search = remember { FocusRequester() }
    val scroll = rememberScrollState()
    val spans = remember { HashMap<Int, IntArray>() }
    val px = with(density) { IntOffset((menu.view.x * this.density).roundToInt(), (menu.view.y * this.density).roundToInt()) }
    val margin = with(density) { BtSpace.space1.roundToPx() }
    val provider = remember(px, margin) { AtPointPositionProvider(px, margin) }

    fun close() {
        ctl.addMenu = null
        runCatching { ctl.canvasRequester.requestFocus() }
    }

    fun pick(i: Int) {
        val t = items.getOrNull(i)?.type ?: return
        ctl.addFromMenu(t, menu)
    }

    PositionedOverlay(
        open = true,
        positionProvider = provider,
        onDismissRequest = { close() },
        focusable = true,
        returnFocus = ctl.canvasRequester,
    ) {
        LaunchedEffect(Unit) {
            // The popup's focus owner may attach a frame late: retry, as ContextMenu does.
            repeat(MENU_FOCUS_ATTEMPTS) {
                runCatching { search.requestFocus() }
                withFrameNanos { }
            }
        }
        LaunchedEffect(current, items.size) {
            val span = spans[current] ?: return@LaunchedEffect
            val pad = with(density) { BtSpace.space1.roundToPx() }
            val target = when {
                span[0] - pad < scroll.value -> span[0] - pad
                span[1] + pad > scroll.value + scroll.viewportSize -> span[1] + pad - scroll.viewportSize
                else -> scroll.value
            }
            scroll.scrollTo(target.coerceIn(0, scroll.maxValue))
        }
        Column(
            Modifier
                .width(GraphEditorSpec.AddMenuWidth)
                .btOverlayEnter()
                .btOverlaySurface()
                .semantics {
                    contentDescription = menuLabel
                    items.getOrNull(current)?.let { stateDescription = it.type.title }
                }
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (e.key) {
                        Key.DirectionDown -> { if (items.isNotEmpty()) active = (current + 1) % items.size; true }
                        Key.DirectionUp -> { if (items.isNotEmpty()) active = (current - 1 + items.size) % items.size; true }
                        Key.PageDown -> { active = (current + PAGE_ROWS).coerceAtMost(items.lastIndex.coerceAtLeast(0)); true }
                        Key.PageUp -> { active = (current - PAGE_ROWS).coerceAtLeast(0); true }
                        Key.Enter, Key.NumPadEnter -> { pick(current); true }
                        Key.Escape -> { close(); true }
                        Key.Tab -> { close(); true }
                        else -> false
                    }
                }
                .padding(vertical = BtSpace.space2),
        ) {
            Box(Modifier.padding(horizontal = BtSpace.space2).focusRequester(search)) {
                SearchField(
                    GraphMenuText.ADD_NODE,
                    Modifier.fillMaxWidth(),
                    value = query,
                    onChange = {
                        query = it
                        active = 0
                    },
                    hideLabel = true,
                    placeholder = GraphMenuText.SEARCH_PLACEHOLDER,
                )
            }
            Column(
                Modifier
                    .padding(top = BtSpace.space2)
                    .heightIn(max = GraphEditorSpec.AddMenuListMaxHeight)
                    .verticalScroll(scroll),
            ) {
                if (items.isEmpty()) {
                    BtText(
                        GraphMenuText.NO_MATCH,
                        Modifier.fillMaxWidth().padding(horizontal = BtSpace.space3, vertical = BtSpace.space2),
                        style = Bt.type.bodySm,
                        color = c.inkFaint,
                    )
                }
                for (row in rows) {
                    when (row) {
                        is AddMenuRow.Header -> BtLabel(
                            row.title,
                            Modifier.fillMaxWidth().padding(start = BtSpace.space3, end = BtSpace.space3, top = BtSpace.space2, bottom = BtSpace.space1),
                            color = c.inkFaint,
                        )
                        is AddMenuRow.Type -> ListBoxRow(
                            row.type.title,
                            Modifier.onPlaced { lc ->
                                val top = lc.positionInParent().y.roundToInt()
                                spans[row.index] = intArrayOf(top, top + lc.size.height)
                            },
                            active = row.index == current,
                            onClick = { pick(row.index) },
                            onHover = { active = row.index },
                        )
                    }
                }
            }
        }
    }
}

/** Rows PageUp and PageDown move in the add-node menu: about one list height. */
private const val PAGE_ROWS = 7

/** Frames the add-node menu tries to focus its search field in. */
private const val MENU_FOCUS_ATTEMPTS = 4

/** "⌘C" on macOS, "Ctrl+C" elsewhere. */
private fun shortcut(key: String): String = if (BtPlatform.isMac) "⌘$key" else "Ctrl+$key"

/** The context menu of the selected nodes, a wire or a frame: the system [ContextMenu] at the pointer. */
@Composable
internal fun GraphContextMenu(ctl: GraphController, target: ContextTarget) {
    val editable = ctl.editable
    val items: List<MenuItem> = when (target) {
        is ContextTarget.Nodes -> listOf(
            MenuItem.Action("copy", GraphMenuText.COPY, shortcut("C")),
            MenuItem.Action("cut", GraphMenuText.CUT, shortcut("X"), enabled = editable),
            MenuItem.Action("duplicate", GraphMenuText.DUPLICATE, shortcut("D"), enabled = editable),
            MenuItem.Action("disconnect", GraphMenuText.DISCONNECT, enabled = editable),
            MenuItem.Action("frame", GraphMenuText.FRAME_SELECTION, shortcut("G"), enabled = editable),
            MenuItem.Separator,
            MenuItem.Action("delete", GraphMenuText.DELETE, "Del", danger = true, enabled = editable),
        )
        is ContextTarget.Wire -> listOf(
            MenuItem.Action("disconnect", GraphMenuText.DISCONNECT, "Del", danger = true, enabled = editable),
        )
        is ContextTarget.Frame -> listOf(
            MenuItem.Action("rename", GraphMenuText.RENAME, "F2", enabled = editable),
            MenuItem.Action("contents", GraphMenuText.SELECT_CONTENTS),
            MenuItem.Separator,
            MenuItem.Action("delete", GraphMenuText.DELETE_FRAME, "Del", danger = true, enabled = editable),
        )
    }
    ContextMenu(
        items = items,
        position = target.window,
        onClose = {
            if (ctl.contextMenu == target) ctl.contextMenu = null
            if (ctl.editingFrame == null) runCatching { ctl.canvasRequester.requestFocus() }
        },
        onSelect = { id ->
            when (target) {
                is ContextTarget.Nodes -> when (id) {
                    "copy" -> ctl.copy()
                    "cut" -> ctl.cut()
                    "duplicate" -> ctl.duplicate()
                    "disconnect" -> ctl.disconnectSelection()
                    "frame" -> ctl.frameSelection()
                    "delete" -> ctl.deleteSelection()
                }
                is ContextTarget.Wire -> {
                    ctl.selection.set(connections = setOf(target.id))
                    ctl.deleteSelection()
                }
                is ContextTarget.Frame -> when (id) {
                    "rename" -> ctl.startRename(target.id)
                    "contents" -> ctl.graph.frame(target.id)?.let { ctl.selection.set(nodes = ctl.geometry.nodesInFrame(it)) }
                    "delete" -> {
                        ctl.selection.set(frames = setOf(target.id))
                        ctl.deleteSelection()
                    }
                }
            }
        },
        label = when (target) {
            is ContextTarget.Nodes -> Texts.menus.nodeActions
            is ContextTarget.Wire -> Texts.menus.connectionActions
            is ContextTarget.Frame -> Texts.menus.frameActions
        },
    )
}

/**
 * The zoom controls in the bottom-right corner: zoom out, the zoom readout ("100 %" in the `label` face), zoom in
 * and fit, as ghost IconButtons (their tooltips name the key) on a `surface-raised` strip with a `line` hairline.
 * They are pointer controls: the same commands are keys of the canvas, so they stay out of the Tab order and the
 * canvas keeps its single stop. Presses on the strip never reach the canvas.
 */
@Composable
internal fun GraphZoomToolbar(ctl: GraphController, modifier: Modifier) {
    val c = Bt.colors
    val shape = RoundedCornerShape(BtRadius.radiusSm)
    Row(
        modifier
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Main)
                        if (e.type == PointerEventType.Press || e.type == PointerEventType.Scroll) e.changes.forEach { it.consume() }
                    }
                }
            }
            .background(c.surfaceRaised, shape)
            .border(BtStroke.strokeHairline, c.line, shape)
            .padding(BtStroke.strokeHairline)
            .focusProperties { onEnter = { cancelFocusChange() } }
            .focusGroup(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space1),
    ) {
        IconButton(GraphMenuText.ZOOM_OUT, { ctl.zoomOut() }, size = ButtonSize.Sm) { BtText(BtGlyphs.MINUS) }
        Box(Modifier.widthIn(min = GraphEditorSpec.ZoomReadoutWidth).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
            BtText(ctl.zoomPercent(), style = Bt.type.label, color = c.inkMuted, maxLines = 1)
        }
        IconButton(GraphMenuText.ZOOM_IN, { ctl.zoomIn() }, size = ButtonSize.Sm) { BtText(BtGlyphs.PLUS) }
        IconButton(GraphMenuText.FIT, { ctl.fit(all = false) }, size = ButtonSize.Sm) { FitGlyph() }
    }
}

/** Four corner marks: "fit to view", drawn in the content colour at `space-3`. */
@Composable
private fun FitGlyph() {
    val color = btContentColor()
    Canvas(Modifier.size(BtSpace.space3)) {
        val w = BtStroke.strokeHairline.toPx() * GraphEditorSpec.FIT_GLYPH_STROKE
        val arm = size.width * GraphEditorSpec.FIT_GLYPH_ARM
        val s = size.width
        val h = w / 2
        fun corner(x: Float, y: Float, dx: Float, dy: Float) {
            drawLine(color, Offset(x, y + h * dy), Offset(x + arm * dx, y + h * dy), w)
            drawLine(color, Offset(x + h * dx, y), Offset(x + h * dx, y + arm * dy), w)
        }
        corner(0f, 0f, 1f, 1f)
        corner(s, 0f, -1f, 1f)
        corner(0f, s, 1f, -1f)
        corner(s, s, -1f, -1f)
    }
}
