package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.components.primitives.BtStates
import org.boxtheta.ui.components.primitives.Glyph
import org.boxtheta.ui.components.primitives.LocalProbeRecorder
import org.boxtheta.ui.components.primitives.TypeAhead
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.btSelectionMark
import org.boxtheta.ui.components.primitives.forValue
import org.boxtheta.ui.components.primitives.rememberTypeAhead
import org.boxtheta.ui.components.primitives.revealItem
import org.boxtheta.ui.components.primitives.startEdgeInWindow
import org.boxtheta.ui.components.primitives.startOffset
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSize
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtContentColor
import org.boxtheta.ui.theme.LocalBtTextStyle
import org.boxtheta.ui.theme.animateBtColor
import org.boxtheta.ui.theme.btFocusRing
import org.boxtheta.ui.theme.drawInsetRing
import kotlin.coroutines.cancellation.CancellationException

/**
 * One node of a [TreeView] (`index.d.ts` TreeNode). [children] null with [hasChildren] makes it a lazy node whose
 * children come from `loadChildren`; [count] shows a tabular badge; a [disabled] node is skipped by the keyboard.
 */
@Immutable
public data class TreeNode(
    val id: String,
    val label: String,
    val children: List<TreeNode>? = null,
    val hasChildren: Boolean = false,
    val count: Int? = null,
    val disabled: Boolean = false,
)

/**
 * Reloads the children a [TreeView] got from `loadChildren` (library extension): pass it as `TreeView(loader = …)`
 * and call [invalidate] when a node's children changed in the application (a key added or deleted elsewhere), or
 * [invalidateAll] after a wholesale change. A node that is open reloads in place: its old children stay shown,
 * with their expansion and selection, while its glyph shows the Spinner; then the new children replace them, and
 * ids that are in both keep their state. A node that is closed (or not visible) just forgets its children and
 * loads them when it next opens. A failed reload keeps the old children. Nodes whose children come from
 * [TreeNode.children] are the application's: change [TreeView]'s `nodes` instead.
 */
@Stable
public class TreeViewLoader {
    internal var target: ((id: String?) -> Unit)? = null

    /** Reloads [id]'s loaded children (nothing happens for a node that has not loaded any). */
    public fun invalidate(id: String) {
        target?.invoke(id)
    }

    /** Reloads the children of every node that has loaded some. */
    public fun invalidateAll() {
        target?.invoke(null)
    }
}

/** A [TreeViewLoader] to pass to one [TreeView]. */
@Composable
public fun rememberTreeViewLoader(): TreeViewLoader = remember { TreeViewLoader() }

/** TreeView values bundle.css sets without a token, and its words for assistive technology. */
internal object TreeViewSpec {
    /** `.bt-treeview-row { height: 28px }`: the `control-sm` height (README). */
    val RowHeight: Dp = BtSize.controlSm
    /** `.bt-treeview { font-size: 14px; line-height: 20px }`, `.bt-treeview-mono { font-size: 13px }`. */
    val LineHeight = 20.sp
    /** `.bt-treeview-item[aria-selected=true] > .bt-treeview-row { font-weight: 600 }`. */
    val SelectedWeight = FontWeight(600)
    /** `.bt-treeview-glyph { width: 12px; height: 20px; font-size: 12px; font-weight: 400 }`. */
    val GlyphWidth = 12.dp
    val GlyphHeight = 20.dp
    val GlyphFontSize = 12.sp
    /** `.bt-treeview-count { font-size: 11px; font-weight: 400 }` in the inherited 20 px line box (no min-width, unlike `.bt-badge`). */
    val CountFontSize = 11.sp
    val CountWeight = FontWeight(400)
    val CountHeight = 20.dp
    /** `.bt-treeview-input { height: 22px; font-weight: 400 }`. */
    val InputHeight = 22.dp
    val InputWeight = FontWeight(400)

    val EXPANDED: String get() = Texts.controls.tree.expanded
    val COLLAPSED: String get() = Texts.controls.tree.collapsed
    val LOADING: String get() = Texts.controls.tree.loading
    fun position(level: Int, pos: Int, size: Int): String = Texts.controls.tree.position(level = level, position = pos, size = size)
    fun renameLabel(label: String): String = Texts.controls.tree.rename(name = label)
}

/**
 * Connector lines of `.bt-treeview-lines` (bundle.css): each child draws a 2 px `line-strong` trunk down the
 * whole item (14 px on the last child) and a branch at 13 px, 8 px long to a glyph or 24 px to a label.
 * x positions are from the row's left edge.
 */
internal object TreeLineSpec {
    /** `left: calc(var(--space-2) + 5px + (var(--bt-tree-level) - 1) * var(--space-4))`, `--bt-tree-level` = parent level. */
    val Offset = 5.dp
    fun trunkX(parentLevel: Int): Dp = BtSpace.space2 + Offset + BtSpace.space4 * (parentLevel - 1)
    /** `border-left-width: 2px` / `border-top-width: 2px`. */
    val Width: Dp = BtStroke.strokeBracket
    /** `:last-child::before { height: 14px }`. */
    val LastTrunkHeight = 14.dp
    /** `::after { top: 13px; width: 8px }`, `:not([aria-expanded])::after { width: 24px }`. */
    val BranchTop = 13.dp
    val BranchToGlyph = 8.dp
    val BranchToLabel = 24.dp
}

/** One visible row: the node, its level (1 = top), parent id, position in its group, and which levels' trunks pass by. */
@Immutable
internal class TreeRow(
    val node: TreeNode,
    val level: Int,
    val parent: String?,
    val pos: Int,
    val size: Int,
    /** `continues[j]` (j in 2..level) is true when the item at level j on the path to this row is not the last child. */
    val continues: BooleanArray,
)

/** The visible rows of a tree and an id → row index map. */
@Immutable
internal class TreeFlat(val rows: List<TreeRow>) {
    private val index: Map<String, Int> = HashMap<String, Int>(rows.size * 2).apply { rows.forEachIndexed { i, r -> put(r.node.id, i) } }
    fun at(id: String?): Int = if (id == null) -1 else index[id] ?: -1

    /** Whether [id] is [ancestor] or below it, among the visible rows (bundle.js `under`). */
    fun under(id: String, ancestor: String): Boolean {
        var i = at(id)
        while (i >= 0) {
            val r = rows[i]
            if (r.node.id == ancestor) return true
            i = at(r.parent)
        }
        return false
    }
}

/** The children a node shows: its own, or the ones loaded for it. */
private fun kids(n: TreeNode, loaded: Map<String, List<TreeNode>>): List<TreeNode>? = n.children ?: loaded[n.id]

/** bundle.js `canOpen`: a node with children, or a lazy node not loaded yet. */
private fun canOpen(n: TreeNode, loaded: Map<String, List<TreeNode>>): Boolean = kids(n, loaded)?.isNotEmpty() ?: n.hasChildren

private fun isOpen(n: TreeNode, expanded: Set<String>, loaded: Map<String, List<TreeNode>>): Boolean = canOpen(n, loaded) && n.id in expanded

/** Flattens [nodes] into the visible rows, opening the [expanded] ones. */
internal fun flattenTree(nodes: List<TreeNode>, expanded: Set<String>, loaded: Map<String, List<TreeNode>> = emptyMap()): TreeFlat {
    val out = ArrayList<TreeRow>()
    fun walk(list: List<TreeNode>, level: Int, parent: String?, path: BooleanArray) {
        list.forEachIndexed { i, n ->
            val cont = path.copyOf(level + 1).also { it[level] = i < list.lastIndex }
            out += TreeRow(n, level, parent, i + 1, list.size, cont)
            if (isOpen(n, expanded, loaded)) kids(n, loaded)?.let { walk(it, level + 1, n.id, cont) }
        }
    }
    walk(nodes, 1, null, BooleanArray(1))
    return TreeFlat(out)
}

/**
 * Draws the trunks of the items above [row] on its path that have later siblings; they run through the whole
 * row. They belong to earlier `li`s, so the row's own ground (selection, hover) paints over them.
 */
private fun DrawScope.drawAncestorTrunks(row: TreeRow, color: Color) {
    val w = TreeLineSpec.Width.toPx()
    for (j in 2 until row.level) {
        if (row.continues[j]) drawRect(color, startOffset(TreeLineSpec.trunkX(j - 1).toPx(), w), Size(w, size.height))
    }
}

/** Draws [row]'s own trunk and branch (its `li`'s ::before/::after, painted over its row), for a row whose glyph slot [opens]. */
private fun DrawScope.drawOwnLines(row: TreeRow, opens: Boolean, color: Color) {
    if (row.level < 2) return
    val w = TreeLineSpec.Width.toPx()
    val x = TreeLineSpec.trunkX(row.level - 1).toPx()
    val last = !row.continues[row.level]
    drawRect(color, startOffset(x, w), Size(w, if (last) TreeLineSpec.LastTrunkHeight.toPx() else size.height))
    val branch = (if (opens) TreeLineSpec.BranchToGlyph else TreeLineSpec.BranchToLabel).toPx()
    drawRect(color, startOffset(x, branch, TreeLineSpec.BranchTop.toPx()), Size(branch, w))
}

/**
 * A hierarchy of any depth with one selected item (`.bt-treeview`), [label] being its accessible name. Rows are
 * `control-sm` high, indented `space-4` per level, with `▸`/`▾` disclosure glyphs, [lines] connecting parents to
 * children, labels in the code face with [mono], and a count badge for [TreeNode.count].
 *
 * The tree is one Tab stop and selection follows focus: ↑/↓/Home/End move by visible row skipping disabled nodes;
 * → opens a node, then steps to its first child; ← closes, then steps to the parent (the other way round in a
 * right-to-left layout, where the children stand to the left); Enter and double-click call
 * [onActivate] (double-click also opens or closes); typing jumps to the next matching label. Selection
 * ([selectedId], null = uncontrolled from [defaultSelectedId]) and expansion ([expandedIds], null = uncontrolled
 * from [defaultExpandedIds]) report through [onSelect] and [onExpandedChange]. A node with `hasChildren` and no
 * children calls [loadChildren] when it first opens and shows a Spinner until it returns; a failed load is retried
 * the next time the node opens. With [onRename], F2 edits the label (Enter commits, Esc or leaving cancels). With
 * [onMove], rows can be dragged onto another node (not onto themselves or below themselves): `onMove(id, parentId)`.
 * [onContextMenu] gets the node id and the window position (px) on right click, the context-menu key or Shift+F10:
 * the pointer, or the row's lower corner at its start.
 * [renderLabel] replaces a label's text. The tree never edits [nodes]: the app applies renames and moves.
 * [loader] (library extension) reloads loaded children on request: see [TreeViewLoader].
 */
@Composable
public fun TreeView(
    nodes: List<TreeNode>,
    label: String,
    modifier: Modifier = Modifier,
    mono: Boolean = false,
    lines: Boolean = true,
    selectedId: String? = null,
    defaultSelectedId: String? = null,
    onSelect: ((String) -> Unit)? = null,
    expandedIds: Set<String>? = null,
    defaultExpandedIds: Set<String> = emptySet(),
    onExpandedChange: ((Set<String>) -> Unit)? = null,
    loadChildren: (suspend (String) -> List<TreeNode>)? = null,
    onActivate: ((String) -> Unit)? = null,
    onRename: ((id: String, label: String) -> Unit)? = null,
    onMove: ((id: String, parentId: String) -> Unit)? = null,
    onContextMenu: ((id: String, position: Offset) -> Unit)? = null,
    renderLabel: (@Composable (TreeNode) -> Unit)? = null,
    state: LazyListState = rememberLazyListState(),
    loader: TreeViewLoader? = null,
) {
    val layout = LocalLayoutDirection.current
    val c = Bt.colors
    val scope = rememberCoroutineScope()
    var innerSelected by remember { mutableStateOf(defaultSelectedId) }
    val selected = selectedId ?: innerSelected
    var innerExpanded by remember { mutableStateOf(defaultExpandedIds) }
    val expanded = expandedIds ?: innerExpanded
    val loaded = remember { mutableStateMapOf<String, List<TreeNode>>() }
    val busy = remember { mutableStateMapOf<String, Boolean>() }
    val pending = remember { HashSet<String>() }
    val failed = remember { HashSet<String>() }
    var focusId by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var dragId by remember { mutableStateOf<String?>(null) }
    var dropId by remember { mutableStateOf<String?>(null) }
    var treeCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val typeAhead = rememberTypeAhead()
    val treeSource = remember { MutableInteractionSource() }
    val treeFocused by treeSource.collectIsFocusedAsState()
    val treeRequester = remember { FocusRequester() }

    val nodesState = rememberUpdatedState(nodes)
    val expandedState = rememberUpdatedState(expanded)
    val flat by remember { derivedStateOf { flattenTree(nodesState.value, expandedState.value, loaded) } }

    // Lazy children: an open node that has none yet asks for them once; closing it clears a failed load.
    val load by rememberUpdatedState(loadChildren)
    val again = remember { HashSet<String>() }
    /** Drops the loaded children of [id] and, below them, of every node that had loaded some. */
    fun forget(id: String) {
        val gone = loaded.remove(id) ?: return
        for (k in gone) forget(k.id)
    }
    /** Loads [id]'s children; [old] (a reload) stays shown meanwhile and is kept if the load fails. */
    fun startLoad(id: String, old: List<TreeNode>?, launcher: CoroutineScope) {
        val fn = load ?: return
        pending += id
        busy[id] = true
        launcher.launch {
            try {
                val fresh = fn(id)
                if (old != null) {
                    val keep = fresh.mapTo(HashSet()) { it.id }
                    for (k in old) if (k.id !in keep) forget(k.id)
                }
                loaded[id] = fresh
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (old == null) failed += id
            } finally {
                pending -= id
                busy.remove(id)
            }
            // Invalidated while loading: what came back may be stale, so load once more.
            if (again.remove(id)) loaded[id]?.let { startLoad(id, it, launcher) }
        }
    }
    if (loadChildren != null) {
        LaunchedEffect(Unit) {
            snapshotFlow {
                flat.rows.mapNotNull { r ->
                    r.node.id.takeIf { isOpen(r.node, expandedState.value, loaded) && kids(r.node, loaded) == null }
                }
            }.collect { ids ->
                for (id in ids) {
                    if (id in pending || id in failed) continue
                    startLoad(id, null, this)
                }
            }
        }
    }
    if (loader != null) {
        DisposableEffect(loader) {
            fun refresh(id: String) {
                failed -= id
                if (id in pending) {
                    again += id
                    return
                }
                val old = loaded[id] ?: return
                val row = flat.rows.getOrNull(flat.at(id))
                if (row == null || !isOpen(row.node, expandedState.value, loaded)) forget(id) else startLoad(id, old, scope)
            }
            loader.target = { id ->
                if (id != null) refresh(id)
                else {
                    failed.clear()
                    // First loads under way may bring stale children: they load again when done.
                    again += pending
                    // Outermost first, so a node a reload removes is not reloaded for nothing.
                    for (k in loaded.keys.sortedBy { k -> flat.at(k).let { if (it < 0) Int.MAX_VALUE else flat.rows[it].level } }) {
                        if (k in loaded && k !in pending) refresh(k)
                    }
                }
            }
            onDispose { if (loader.target != null) loader.target = null }
        }
    }

    val firstEnabled = flat.rows.firstOrNull { !it.node.disabled }?.node?.id
    val tabId = when {
        flat.at(focusId) >= 0 -> focusId
        flat.at(selected) >= 0 -> selected
        else -> firstEnabled
    }

    fun setExpanded(ids: Set<String>) {
        if (expandedIds == null) innerExpanded = ids
        onExpandedChange?.invoke(ids)
    }
    fun open(n: TreeNode) { if (canOpen(n, loaded) && !isOpen(n, expanded, loaded)) setExpanded(expanded + n.id) }
    fun close(n: TreeNode) {
        failed -= n.id
        setExpanded(expanded - n.id)
    }
    fun toggle(n: TreeNode) = if (isOpen(n, expanded, loaded)) close(n) else open(n)
    fun pick(id: String) {
        focusId = id
        if (id != selected) {
            if (selectedId == null) innerSelected = id
            onSelect?.invoke(id)
        }
        runCatching { treeRequester.requestFocus() }
        val i = flat.at(id)
        if (i >= 0) scope.launch { state.revealItem(i) }
    }
    fun go(from: Int, dir: Int) {
        var i = from
        while (i in flat.rows.indices && flat.rows[i].node.disabled) i += dir
        if (i in flat.rows.indices) pick(flat.rows[i].node.id)
    }
    fun rowCornerInWindow(id: String): Offset? {
        val coords = treeCoords ?: return null
        val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id } ?: return null
        return coords.startEdgeInWindow((item.offset + item.size).toFloat(), layout)
    }
    fun endRename(commit: Boolean, value: String, refocus: Boolean) {
        val id = renaming ?: return
        renaming = null
        if (refocus) runCatching { treeRequester.requestFocus() }
        val from = flat.rows.getOrNull(flat.at(id))?.node?.label
        val v = value.trim()
        if (commit && v.isNotEmpty() && v != from) onRename?.invoke(id, v)
    }

    fun onKey(e: KeyEvent): Boolean {
        if (e.type != KeyEventType.KeyDown || renaming != null) return false
        val i = flat.at(tabId)
        if (i < 0) return false
        val r = flat.rows[i]
        val n = r.node
        // The children stand further from the start: → goes to them, ← in a right-to-left layout.
        val inwards = if (layout == LayoutDirection.Rtl) Key.DirectionLeft else Key.DirectionRight
        val outwards = if (layout == LayoutDirection.Rtl) Key.DirectionRight else Key.DirectionLeft
        when {
            e.key == Key.DirectionDown -> go(i + 1, 1)
            e.key == Key.DirectionUp -> go(i - 1, -1)
            e.key == Key.MoveHome -> go(0, 1)
            e.key == Key.MoveEnd -> go(flat.rows.lastIndex, -1)
            e.key == inwards -> if (canOpen(n, loaded) && !isOpen(n, expanded, loaded)) open(n) else if (isOpen(n, expanded, loaded)) go(i + 1, 1)
            e.key == outwards -> if (isOpen(n, expanded, loaded)) close(n) else if (r.parent != null) pick(r.parent)
            e.key == Key.Enter || e.key == Key.NumPadEnter -> onActivate?.invoke(n.id)
            e.key == Key.F2 && onRename != null && !n.disabled -> renaming = n.id
            (e.key == Key.Menu || (e.key == Key.F10 && e.isShiftPressed)) && onContextMenu != null ->
                rowCornerInWindow(n.id)?.let { onContextMenu(n.id, it) }
            TypeAhead.typeAheadChar(e) != null -> {
                val j = typeAhead.onKey(e, flat.rows.map { it.node.label }, i) { !flat.rows[it].node.disabled }
                if (j >= 0) pick(flat.rows[j].node.id)
            }
            else -> return false
        }
        return true
    }

    // Drag to move: the row under the pointer (tree coordinates) is the drop target if it may take the dragged node.
    fun dragOver(posInTree: Offset) {
        val d = dragId ?: return
        val coords = treeCoords
        val item = if (coords == null || posInTree.x < 0f || posInTree.x >= coords.size.width) null
        else state.layoutInfo.visibleItemsInfo.firstOrNull { posInTree.y >= it.offset && posInTree.y < it.offset + it.size }
        val target = (item?.key as? String)?.takeIf { id ->
            val row = flat.rows.getOrNull(flat.at(id))
            row != null && !row.node.disabled && !flat.under(id, d)
        }
        if (dropId != target) dropId = target
    }
    fun drop() {
        val d = dragId
        val t = dropId
        dragId = null
        dropId = null
        if (d != null && t != null && !flat.under(t, d)) onMove?.invoke(d, t)
    }
    fun cancelDrag() {
        dragId = null
        dropId = null
    }

    val type = Bt.type
    val textStyle = remember(mono, type, layout) {
        val base = if (mono) type.code.forValue(layout) else type.bodySm
        base.merge(TextStyle(lineHeight = TreeViewSpec.LineHeight))
    }

    Box(
        modifier
            .btProbe("bt-treeview")
            .background(c.surface)
            .onGloballyPositioned { treeCoords = it }
            .focusRequester(treeRequester)
            .onKeyEvent(::onKey)
            .focusable(interactionSource = treeSource)
            .semantics {
                contentDescription = label
                collectionInfo = CollectionInfo(rowCount = flat.rows.size, columnCount = 1)
            },
    ) {
        // In a parent with no height limit (a scrolling page) the tree is as tall as its rows, like the web
        // version; a lazy list cannot be measured with an unbounded height.
        val rowCount = flat.rows.size
        val unboundedHeight = Modifier.layout { measurable, constraints ->
            val c = if (constraints.hasBoundedHeight) constraints else {
                val h = (TreeViewSpec.RowHeight.roundToPx() * rowCount).coerceAtLeast(constraints.minHeight)
                constraints.copy(maxHeight = h)
            }
            val p = measurable.measure(c)
            layout(p.width, p.height) { p.place(0, 0) }
        }
        LazyColumn(unboundedHeight, state = state) {
            items(flat.rows, key = { it.node.id }) { r ->
                val n = r.node
                val id = n.id
                val opens = canOpen(n, loaded)
                val isOpenNow = isOpen(n, expanded, loaded)
                TreeViewRow(
                    row = r,
                    index = flat.at(id),
                    style = textStyle,
                    lines = lines,
                    opens = opens,
                    open = isOpenNow,
                    busy = busy[id] == true,
                    selected = id == selected,
                    focusRing = treeFocused && id == tabId,
                    dropTarget = id == dropId,
                    renaming = renaming == id,
                    draggable = onMove != null && !n.disabled && renaming != id,
                    renderLabel = renderLabel,
                    treeCoords = { treeCoords },
                    onToggle = { if (!n.disabled) toggle(n) },
                    onClick = { if (!n.disabled) pick(id) },
                    onDoubleClick = {
                        if (!n.disabled && renaming != id) {
                            toggle(n)
                            onActivate?.invoke(id)
                        }
                    },
                    onContextMenu = if (onContextMenu != null) { pos ->
                        if (!n.disabled) {
                            pick(id)
                            onContextMenu(id, pos)
                        }
                    } else null,
                    onDragStart = { dragId = id },
                    onDragMove = ::dragOver,
                    onDragEnd = { completed -> if (completed) drop() else cancelDrag() },
                    onRenameEnd = ::endRename,
                )
            }
        }
    }
}

@Composable
private fun TreeViewRow(
    row: TreeRow,
    index: Int,
    style: TextStyle,
    lines: Boolean,
    opens: Boolean,
    open: Boolean,
    busy: Boolean,
    selected: Boolean,
    focusRing: Boolean,
    dropTarget: Boolean,
    renaming: Boolean,
    draggable: Boolean,
    renderLabel: (@Composable (TreeNode) -> Unit)?,
    treeCoords: () -> LayoutCoordinates?,
    onToggle: () -> Unit,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit,
    onContextMenu: ((Offset) -> Unit)?,
    onDragStart: () -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: (completed: Boolean) -> Unit,
    onRenameEnd: (commit: Boolean, value: String, refocus: Boolean) -> Unit,
) {
    val c = Bt.colors
    val n = row.node
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val ground by animateBtColor(
        when {
            dropTarget && !selected -> c.signalSoft
            hovered -> c.surfaceRaised
            else -> Color.Transparent
        },
        label = "treeRowBg",
    )
    val lineColor = c.lineStrong
    val dropRing = c.signal
    val rowCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val rowStyle = if (selected) style.merge(TextStyle(fontWeight = TreeViewSpec.SelectedWeight)) else style

    Row(
        Modifier
            .fillMaxWidth()
            .height(TreeViewSpec.RowHeight)
            .btProbe("bt-treeview-row")
            .onGloballyPositioned { rowCoords[0] = it }
            // The lines belong to the items (::before/::after), so the row's opacity does not dim them: the item's
            // own lines paint over its row, the trunks of the items above it under its ground.
            .then(
                if (lines) Modifier.drawWithContent {
                    drawAncestorTrunks(row, lineColor)
                    drawContent()
                    drawOwnLines(row, opens, lineColor)
                } else Modifier,
            )
            .alpha(if (n.disabled) BtStates.DISABLED_ALPHA else 1f)
            .background(ground)
            .btSelectionMark(selected)
            .then(if (dropTarget && !selected) Modifier.drawInsetRing(dropRing, BtRadius.radius0, BtStroke.strokeHairline) else Modifier)
            .btFocusRing(focusRing, BtRadius.radius0, inset = true)
            .hoverable(hover)
            .treeRowPointer(
                rowCoords, treeCoords, draggable, onClick, onDoubleClick, onContextMenu, onDragStart, onDragMove, onDragEnd,
            )
            .semantics(mergeDescendants = true) {
                this.selected = selected
                collectionItemInfo = CollectionItemInfo(rowIndex = index, rowSpan = 1, columnIndex = 0, columnSpan = 1)
                val where = TreeViewSpec.position(row.level, row.pos, row.size)
                stateDescription = when {
                    busy -> "${TreeViewSpec.LOADING}, $where"
                    opens && open -> "${TreeViewSpec.EXPANDED}, $where"
                    opens -> "${TreeViewSpec.COLLAPSED}, $where"
                    else -> where
                }
                if (opens && !n.disabled) {
                    if (open) collapse { onToggle(); true } else expand { onToggle(); true }
                }
                if (n.disabled) disabled() else onClick { onClick(); true }
            }
            .padding(start = BtSpace.space2 + BtSpace.space4 * (row.level - 1), end = BtSpace.space2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space2),
    ) {
        CompositionLocalProvider(LocalBtTextStyle provides rowStyle, LocalBtContentColor provides c.ink) {
            Box(
                Modifier
                    .btProbe("bt-treeview-glyph")
                    .size(TreeViewSpec.GlyphWidth, TreeViewSpec.GlyphHeight)
                    .then(if (opens && !busy) Modifier.glyphToggle(onToggle) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    busy -> Spinner(Modifier.wrapContentSize(unbounded = true), size = SpinnerSize.Sm, color = c.inkMuted)
                    opens -> Glyph(
                        if (open) BtGlyphs.DISCLOSURE_OPEN else BtGlyphs.DISCLOSURE_CLOSED,
                        fontSize = TreeViewSpec.GlyphFontSize,
                        color = c.inkMuted,
                    )
                }
            }
            if (renaming) {
                RenameField(n.label, rowStyle, onRenameEnd, Modifier.weight(1f))
            } else {
                Box(Modifier.weight(1f).btProbe("bt-treeview-label").clipToBounds()) {
                    if (renderLabel != null) renderLabel(n)
                    else BtText(n.label, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
            if (n.count != null) TreeCount(n.count.toString())
        }
    }
}

/** `.bt-treeview-count`: the [Badge], sized as the tree's count (20 px line box, no 18 px minimum width, weight 400). */
@Composable
private fun TreeCount(text: String) {
    val style = Bt.type.data.merge(
        TextStyle(fontSize = TreeViewSpec.CountFontSize, lineHeight = TreeViewSpec.CountFontSize, fontWeight = TreeViewSpec.CountWeight),
    )
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val width = remember(text, style, density) {
        with(density) { measurer.measure(text, style).size.width.toDp() } + BadgeSpec.PaddingX * 2
    }
    val box = Modifier.btProbe("bt-treeview-count").width(width).height(TreeViewSpec.CountHeight)
    // The DOM has a `.bt-treeview-count` span, not a `.bt-badge`: the Badge's own probe stays out of the geometry.
    CompositionLocalProvider(LocalProbeRecorder provides null) {
        Badge(box) { BtText(text, style = style, maxLines = 1, softWrap = false) }
    }
}

/** The disclosure glyph toggles its node on a primary click without selecting the row (bundle.js `stopPropagation`). */
@Composable
private fun Modifier.glyphToggle(onToggle: () -> Unit): Modifier {
    val toggle by rememberUpdatedState(onToggle)
    return pointerInput(Unit) { awaitEachGesture {
        val down = awaitFirstDown()
        if (currentEvent.buttons.isSecondaryPressed || currentEvent.buttons.isTertiaryPressed) return@awaitEachGesture
        down.consume()
        val up = waitForUpOrCancellation() ?: return@awaitEachGesture
        up.consume()
        toggle()
    } }
}

/**
 * Pointer input of a row, as the browser events of bundle.js: a primary click (release over the row) selects,
 * a second click within the double-tap timeout is a double-click, a secondary press is the context menu, and with
 * [draggable] a press that moves past the touch slop drags the node (positions are reported in tree coordinates).
 */
@Composable
private fun Modifier.treeRowPointer(
    rowCoords: Array<LayoutCoordinates?>,
    treeCoords: () -> LayoutCoordinates?,
    draggable: Boolean,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit,
    onContextMenu: ((Offset) -> Unit)?,
    onDragStart: () -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: (completed: Boolean) -> Unit,
): Modifier {
    val canDrag by rememberUpdatedState(draggable)
    val click by rememberUpdatedState(onClick)
    val double by rememberUpdatedState(onDoubleClick)
    val menu by rememberUpdatedState(onContextMenu)
    val start by rememberUpdatedState(onDragStart)
    val move by rememberUpdatedState(onDragMove)
    val end by rememberUpdatedState(onDragEnd)
    return pointerInput(Unit) {
        var lastUp = Long.MIN_VALUE
        fun toTree(p: Offset): Offset {
            val row = rowCoords[0]
            val tree = treeCoords()
            return if (row != null && tree != null && row.isAttached && tree.isAttached) tree.localPositionOf(row, p) else p
        }
        awaitEachGesture {
            // Raw press events: a secondary-button press is not a "down" change for awaitFirstDown on desktop.
            var press = awaitPointerEvent()
            while (press.type != PointerEventType.Press) press = awaitPointerEvent()
            val buttons = press.buttons
            val down = press.changes.firstOrNull() ?: return@awaitEachGesture
            if (down.isConsumed) return@awaitEachGesture // the disclosure glyph took it
            if (buttons.isSecondaryPressed) {
                val m = menu ?: return@awaitEachGesture
                down.consume()
                val row = rowCoords[0]
                m(if (row != null && row.isAttached) row.localToWindow(down.position) else down.position)
                return@awaitEachGesture
            }
            if (buttons.isTertiaryPressed) return@awaitEachGesture
            val second = lastUp != Long.MIN_VALUE && down.uptimeMillis - lastUp <= viewConfiguration.doubleTapTimeoutMillis
            var dragging = false
            var released = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                    released = true
                    if (dragging) {
                        change.consume()
                    } else {
                        val inside = change.position.x in 0f..size.width.toFloat() && change.position.y in 0f..size.height.toFloat()
                        if (inside && !change.isConsumed) {
                            change.consume()
                            click()
                            if (second) {
                                lastUp = Long.MIN_VALUE
                                double()
                            } else {
                                lastUp = change.uptimeMillis
                            }
                        }
                    }
                    break
                }
                if (!dragging && canDrag && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                    dragging = true
                    start()
                }
                if (dragging) {
                    change.consume()
                    move(toTree(change.position))
                }
            }
            if (dragging) end(released)
        }
    }
}

/** `.bt-treeview-input`: the label in place for F2 rename; Enter commits, Esc cancels, losing focus cancels. */
@Composable
private fun RenameField(
    initial: String,
    style: TextStyle,
    onEnd: (commit: Boolean, value: String, refocus: Boolean) -> Unit,
    modifier: Modifier,
) {
    val c = Bt.colors
    val requester = remember { FocusRequester() }
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    var hadFocus by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    fun end(commit: Boolean, refocus: Boolean) {
        if (done) return
        done = true
        onEnd(commit, value.text, refocus)
    }
    LaunchedEffect(Unit) { runCatching { requester.requestFocus() } }
    val shape = RoundedCornerShape(BtRadius.radiusSm)
    BasicTextField(
        value = value,
        onValueChange = { value = it },
        singleLine = true,
        textStyle = style.merge(TextStyle(fontWeight = TreeViewSpec.InputWeight, color = c.ink)).forValue(value.text),
        cursorBrush = SolidColor(c.ink),
        modifier = modifier
            .height(TreeViewSpec.InputHeight)
            .background(c.surfaceSunken, shape)
            .border(BtStroke.strokeHairline, c.signal, shape)
            .focusRequester(requester)
            .onFocusChanged { if (it.isFocused) hadFocus = true else if (hadFocus) end(commit = false, refocus = false) }
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) false
                else when (e.key) {
                    Key.Enter, Key.NumPadEnter -> { end(commit = true, refocus = true); true }
                    Key.Escape -> { end(commit = false, refocus = true); true }
                    else -> false
                }
            }
            .semantics { contentDescription = TreeViewSpec.renameLabel(initial) },
        decorationBox = { inner ->
            Box(Modifier.padding(horizontal = BtSpace.space1 + BtStroke.strokeHairline), contentAlignment = Alignment.CenterStart) { inner() }
        },
    )
}
