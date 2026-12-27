package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ParentDataModifierNode
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import org.boxtheta.ui.components.primitives.FieldBoxCarrier
import org.boxtheta.ui.components.primitives.FieldBoxPresence
import org.boxtheta.ui.components.primitives.fieldBoxTop
import org.boxtheta.ui.components.primitives.hasFieldBox
import org.boxtheta.ui.components.primitives.LocalFieldMaxWidth
import org.boxtheta.ui.components.primitives.OverlayAlign
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import kotlin.math.max

/** The content of a [Toolbar]: its controls plus [Separator] and [Spacer] (`Toolbar.Separator`, `Toolbar.Spacer`). */
@Stable
public interface ToolbarScope {
    /** A hairline between groups of controls (`role="separator"`, vertical), as tall as the row less `space-1` above and below. */
    @Composable
    public fun Separator()

    /** Takes the free width of its row, pushing what follows to the far end (`flex: 1`). */
    @Composable
    public fun Spacer()

    /**
     * Makes this control take the free width of its row (library extension; `flex: weight 0 auto`): it is
     * measured at its own width first (that is the width the row wraps by), then grows by its share of the
     * row's free width, shared with the row's other weighted controls by [weight] and with each [Spacer] as
     * weight 1. Put it first in the control's modifier, e.g. `TextField("Filter", Modifier.weight(1f))` for a
     * field that fills what the buttons leave. Fields are not capped at the form width inside a Toolbar
     * ([org.boxtheta.ui.components.primitives.LocalFieldMaxWidth] is lifted), and a weighted control is given
     * its width exactly, so a field's own `maxWidth` does not stop it either.
     */
    public fun Modifier.weight(weight: Float = 1f): Modifier {
        require(weight > 0f) { "weight must be positive, was $weight" }
        return this.then(ToolbarItemElement(weight = weight, align = null))
    }

    /**
     * Places this control in its row with [alignment] instead of the Toolbar's `verticalAlignment` (library
     * extension). `Top`, `CenterVertically` and `Bottom` align it in the whole row; [ControlCenter] centres it on
     * the line through the middle of the row's buttons and field boxes.
     */
    public fun Modifier.align(alignment: Alignment.Vertical): Modifier = this.then(ToolbarItemElement(weight = null, align = alignment))

    /**
     * For [align]: the centre line of the row's controls, which is the middle of the row in a centred toolbar,
     * and of its control band in a `Top` or `Bottom` one. The control band is as tall as the row's tallest
     * control box, counting a field's box and not its label (a labelled field is taller than a button, its box
     * is not). In a `Bottom` toolbar this is what a control shorter than the band (a Switch, a Checkbox, an `sm`
     * button beside `md` ones) gets by default.
     */
    public val ControlCenter: Alignment.Vertical get() = ToolbarControlCenter

    /**
     * Lets this control move into the More menu of a Toolbar with `overflow = ToolbarOverflow.Menu` when the row has
     * no room for it (library extension), and says what it is there: a row [label] that calls [onSelect], dimmed
     * and skipped when [enabled] is false. A control without it never moves (a composable cannot become a menu row
     * by itself); in a Toolbar without overflow it changes nothing. Like `weight` and `align`, it must reach the
     * control's outermost layout: IconButton applies its modifier inside its tooltip host, so put the modifier on a
     * `Box` around an IconButton instead.
     */
    public fun Modifier.overflowMenuItem(label: String, enabled: Boolean = true, onSelect: () -> Unit): Modifier =
        this.then(ToolbarOverflowElement(ToolbarMenuForm(label, enabled, onSelect)))
}

/** How a [Toolbar] treats controls that do not fit its width (library extension). */
public enum class ToolbarOverflow {
    /** The row wraps onto more rows (the design system's behaviour). */
    None,

    /**
     * The controls that do not fit move, from the end, into a More menu at the end of the row; only controls with
     * a menu form ([ToolbarScope.overflowMenuItem]) move, the others stay (and the row still wraps if they alone do
     * not fit). A separator goes with the controls after it when they have all moved.
     */
    Menu,
}

/** Toolbar layout constants and the item data its scope's modifiers set. */
internal object ToolbarSpec {
    /** The weight a [ToolbarScope.Spacer] has when weighted controls share its row (`flex: 1`). */
    const val SPACER_WEIGHT = 1f

    /** The label of the [ToolbarOverflow.Menu] button, as the hex editor's compact toolbar names its menu. */
    val MORE_LABEL: String get() = Texts.navigation.toolbar.moreButton
}

/** A control's form in the More menu ([ToolbarScope.overflowMenuItem]). */
private class ToolbarMenuForm(val label: String, val enabled: Boolean, val onSelect: () -> Unit)

/** A control in the More menu, as composition reads it: its place among the controls, and its row (null: a separator). */
private data class ToolbarMovedItem(val index: Int, val label: String?, val enabled: Boolean)

/** The latest menu forms by control index, read when a More row is chosen (the layout writes it, not composition). */
private class ToolbarOverflowActions {
    var forms: List<ToolbarMenuForm?> = emptyList()
}

/** [ToolbarScope.ControlCenter]: recognised by the Toolbar; elsewhere it centres like `CenterVertically`. */
private object ToolbarControlCenter : Alignment.Vertical {
    override fun align(size: Int, space: Int): Int = (space - size) / 2
}

/**
 * What [ToolbarScope.weight], [ToolbarScope.align] and [ToolbarScope.overflowMenuItem] set on a control (parent data),
 * and a field's [FieldBoxPresence] (which a field sets on itself), kept when either comes first.
 */
private class ToolbarItemData(
    var weight: Float = 0f,
    var align: Alignment.Vertical? = null,
    var menu: ToolbarMenuForm? = null,
    override var fieldBox: FieldBoxPresence? = null,
) : FieldBoxCarrier

/** [parentData] as [ToolbarItemData]: itself, or a new one keeping a field's mark. */
private fun toolbarItemData(parentData: Any?): ToolbarItemData =
    parentData as? ToolbarItemData ?: ToolbarItemData(fieldBox = (parentData as? FieldBoxCarrier)?.fieldBox)

private class ToolbarItemElement(val weight: Float?, val align: Alignment.Vertical?) : ModifierNodeElement<ToolbarItemNode>() {
    override fun create(): ToolbarItemNode = ToolbarItemNode(weight, align)
    override fun update(node: ToolbarItemNode) {
        node.weight = weight
        node.align = align
    }
    override fun equals(other: Any?): Boolean = other is ToolbarItemElement && other.weight == weight && other.align == align
    override fun hashCode(): Int = 31 * weight.hashCode() + align.hashCode()
}

private class ToolbarItemNode(var weight: Float?, var align: Alignment.Vertical?) : Modifier.Node(), ParentDataModifierNode {
    override fun Density.modifyParentData(parentData: Any?): Any =
        toolbarItemData(parentData).also { d ->
            weight?.let { d.weight = it }
            align?.let { d.align = it }
        }
}

private class ToolbarOverflowElement(val menu: ToolbarMenuForm) : ModifierNodeElement<ToolbarOverflowNode>() {
    override fun create(): ToolbarOverflowNode = ToolbarOverflowNode(menu)
    override fun update(node: ToolbarOverflowNode) {
        node.menu = menu
    }
    override fun equals(other: Any?): Boolean = other is ToolbarOverflowElement && other.menu.label == menu.label &&
        other.menu.enabled == menu.enabled && other.menu.onSelect === menu.onSelect
    override fun hashCode(): Int = 31 * menu.label.hashCode() + menu.enabled.hashCode()
}

private class ToolbarOverflowNode(var menu: ToolbarMenuForm) : Modifier.Node(), ParentDataModifierNode {
    override fun Density.modifyParentData(parentData: Any?): Any =
        toolbarItemData(parentData).also { it.menu = menu }
}

private object ToolbarSeparatorId
private object ToolbarSpacerId
private object ToolbarMoreId

private object ToolbarScopeImpl : ToolbarScope {
    @Composable
    override fun Separator() {
        val line = Bt.colors.line
        Box(
            Modifier
                .layoutId(ToolbarSeparatorId)
                .btProbe("bt-toolbar-sep")
                .clearAndSetSemantics { } // Compose has no separator role
                .drawBehind { drawRect(line) },
        )
    }

    @Composable
    override fun Spacer() {
        Box(Modifier.layoutId(ToolbarSpacerId).btProbe("bt-toolbar-spacer").clearAndSetSemantics { })
    }
}

/**
 * A named row of controls that act on the view below it: `surface-raised` ground, a `line` hairline below,
 * controls centred on wrapping rows with `space-2` gaps inside `space-2` × `space-4` padding ([dense]: `space-1`
 * gaps, `space-1` × `space-2` padding, for a second row of `sm` controls). [label] is its accessible name.
 * Fields inside are not capped at the form width. [verticalAlignment] places each control in its row (default:
 * centred); `Alignment.Bottom` puts a labelled field's box and a button on one level, both at the row's bottom
 * (when the field has no hint or error under its box), and centres a control shorter than that level (a
 * Switch, a Checkbox, a small button) on its middle line ([ToolbarScope.ControlCenter]). A field is lined up by its
 * box when it is the Toolbar's direct child (as for `weight`); wrapped in a Box it is lined up by its whole height.
 * For fields and buttons lined up outside a toolbar, with hints and errors under the fields, see [FieldRow].
 *
 * Library extensions in [ToolbarScope]: `Modifier.weight(…)` lets a control (a filter field) take the free width
 * of its row; `Modifier.align(…)` places one control differently from [verticalAlignment]. With [overflow]
 * [ToolbarOverflow.Menu] the row stays one row as long as it can: controls given a menu form with
 * `Modifier.overflowMenuItem(…)` move, from the end, into a More menu (a ghost [Menu] at the row's end, `sm` when
 * [dense]) when they do not fit, and come back when there is room. Moved controls are not placed, so neither
 * drawn nor reached by the keyboard; the More button is a control like the others for the arrow keys.
 *
 * Every control keeps its own Tab stop (as in bundle.js). ←/→ move focus to the previous/next control (the next is to
 * the left in a right-to-left layout), wrapping, and Home/End to the first/last one; text fields and radio groups
 * (SegmentedControl) keep their own arrow keys.
 */
@Composable
public fun Toolbar(
    label: String,
    modifier: Modifier = Modifier,
    dense: Boolean = false,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    overflow: ToolbarOverflow = ToolbarOverflow.None,
    content: @Composable ToolbarScope.() -> Unit,
) {
    val c = Bt.colors
    val focusManager = LocalFocusManager.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val mover = remember { ToolbarFocusMover() }
    mover.focusManager = focusManager
    val padH = if (dense) BtSpace.space2 else BtSpace.space4
    val padV = if (dense) BtSpace.space1 else BtSpace.space2
    val gap = if (dense) BtSpace.space1 else BtSpace.space2
    val line = c.line
    val overflowing = overflow == ToolbarOverflow.Menu
    // What the layout moved into the More menu (state: the menu's rows follow it) and the menu forms' actions.
    val moved = remember { mutableStateOf(emptyList<ToolbarMovedItem>()) }
    val actions = remember { ToolbarOverflowActions() }
    Layout(
        content = {
            CompositionLocalProvider(LocalFieldMaxWidth provides Dp.Unspecified) { ToolbarScopeImpl.content() }
            if (overflowing) {
                Box(Modifier.layoutId(ToolbarMoreId)) {
                    Menu(
                        ToolbarSpec.MORE_LABEL,
                        moreMenuItems(moved.value, actions),
                        align = OverlayAlign.End,
                        variant = ButtonVariant.Ghost,
                        size = if (dense) ButtonSize.Sm else ButtonSize.Md,
                    )
                }
            }
        },
        modifier = modifier
            .btProbe("bt-toolbar")
            .background(c.surfaceRaised)
            .drawBehind {
                val h = BtStroke.strokeHairline.toPx()
                drawRect(line, Offset(0f, size.height - h), Size(size.width, h)) // border-bottom
            }
            .semantics {
                contentDescription = label
                isTraversalGroup = true
            }
            .onKeyEvent { e ->
                // Only keys a control left unused arrive here: text fields and radio groups take their own arrows.
                if (e.type != KeyEventType.KeyDown || e.isCtrlPressed || e.isMetaPressed || e.isAltPressed || e.isShiftPressed) {
                    return@onKeyEvent false
                }
                when (e.key) {
                    Key.DirectionRight -> { if (rtl) mover.previous() else mover.next(); true }
                    Key.DirectionLeft -> { if (rtl) mover.next() else mover.previous(); true }
                    Key.MoveHome -> { mover.first(); true }
                    Key.MoveEnd -> { mover.last(); true }
                    else -> false
                }
            }
            .focusProperties { onExit = { if (mover.moving) { mover.hitEdge = true; cancelFocusChange() } } }
            .focusGroup(),
    ) { measurables, constraints ->
        val padHPx = padH.roundToPx()
        val padVPx = padV.roundToPx()
        val gapPx = gap.roundToPx()
        val borderPx = BtStroke.strokeHairline.roundToPx()
        val sepMarginPx = BtSpace.space1.roundToPx() // .bt-toolbar-sep { margin: var(--space-1) var(--space-1) }
        val sepWidthPx = BtStroke.strokeHairline.roundToPx()
        val available = if (constraints.hasBoundedWidth) max(0, constraints.maxWidth - 2 * padHPx) else Constraints.Infinity

        // Measure the controls; separators and spacers are sized per row.
        val kinds = measurables.map { it.layoutId }
        val data = measurables.map { it.parentData as? ToolbarItemData }
        // Only a field's box top is read (FieldBoxTop): querying the line from a control without it leaves the
        // control's own modifiers placed as before (see FieldBoxTop).
        val fieldBoxes = BooleanArray(measurables.size) { hasFieldBox(measurables[it].parentData) }
        fun grows(i: Int) = (data[i]?.weight ?: 0f) > 0f
        // A weighted control is measured once, at its final width (in its row, below); until then its own width
        // is its max-content width.
        val natural = IntArray(measurables.size) { i ->
            if (grows(i)) measurables[i].maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(available) else 0
        }
        val items: MutableList<Placeable?> = measurables.mapIndexed { i, m ->
            if (kinds[i] == ToolbarSeparatorId || kinds[i] == ToolbarSpacerId || grows(i)) null
            else m.measure(Constraints(maxWidth = available))
        }.toMutableList()
        val weighted = data.indices.any(::grows)
        fun outerWidth(i: Int): Int = when (kinds[i]) {
            ToolbarSeparatorId -> sepWidthPx + 2 * sepMarginPx
            ToolbarSpacerId -> 0 // flex-basis 0
            else -> items[i]?.width ?: natural[i]
        }
        fun outerHeight(i: Int): Int = when (kinds[i]) {
            ToolbarSeparatorId -> 2 * sepMarginPx
            ToolbarSpacerId -> 0
            else -> items[i]!!.height
        }

        /** Where control [i]'s box starts below its top: a field's box under its label, else its top. */
        fun boxTop(i: Int, p: Placeable): Int = p.fieldBoxTop(fieldBoxes[i])
        /** Control [i]'s y in a row [rowH] tall with a control band [band] tall. */
        fun itemY(i: Int, p: Placeable, own: Alignment.Vertical?, rowH: Int, band: Int): Int {
            val top = boxTop(i, p)
            val box = p.height - top
            // The middle line of the row's controls: the row's middle when centred, else the band's.
            fun onControlCenter(): Int = when (verticalAlignment) {
                Alignment.Bottom -> rowH - band + (band - box) / 2 - top
                Alignment.Top -> (band - box) / 2 - top
                else -> (rowH - p.height) / 2
            }.coerceIn(0, max(0, rowH - p.height))
            return when {
                own === ToolbarControlCenter -> onControlCenter()
                own != null -> own.align(p.height, rowH)
                // Centred by integer halving, as before verticalAlignment existed (BiasAlignment rounds .5 up).
                verticalAlignment == Alignment.CenterVertically -> (rowH - p.height) / 2
                // Bottom: a control shorter than the band is centred on it, the others sit on the row's bottom.
                verticalAlignment == Alignment.Bottom && box < band -> onControlCenter()
                else -> verticalAlignment.align(p.height, rowH)
            }
        }

        // The controls in the row, in order: all of them, or with overflow those that stay and the More button.
        val order: List<Int> = if (!overflowing) {
            measurables.indices.toList()
        } else {
            val more = kinds.indexOf(ToolbarMoreId)
            val controls = measurables.indices.filter { it != more }
            actions.forms = measurables.indices.map { data[it]?.menu }
            val movedSet = sortedSetOf<Int>()
            fun width(set: List<Int>) = set.sumOf { outerWidth(it) } + gapPx * max(0, set.size - 1)
            if (available != Constraints.Infinity && width(controls) > available) {
                val visible = controls.toMutableList()
                for (i in controls.reversed()) {
                    if (width(visible + more) <= available) break
                    val after = controls.filter { it > i && kinds[it] != ToolbarSpacerId }
                    val movable = when (kinds[i]) {
                        ToolbarSeparatorId -> after.isNotEmpty() && after.all { it in movedSet }
                        ToolbarSpacerId -> false
                        else -> data[i]?.menu != null
                    }
                    if (movable) {
                        visible.remove(i)
                        movedSet += i
                    }
                }
            }
            val movedItems = movedSet.map { i -> ToolbarMovedItem(i, data[i]?.menu?.label, data[i]?.menu?.enabled ?: true) }
            if (moved.value != movedItems) moved.value = movedItems
            if (movedItems.any { it.label != null }) controls.filter { it !in movedSet } + more else controls
        }

        // flex-wrap: break before an item that does not fit on a non-empty row.
        val rows = mutableListOf<MutableList<Int>>()
        var rowWidth = 0
        order.forEach { i ->
            val w = outerWidth(i)
            val row = rows.lastOrNull()
            if (row == null || (row.isNotEmpty() && available != Constraints.Infinity && rowWidth + gapPx + w > available)) {
                rows += mutableListOf(i)
                rowWidth = w
            } else {
                row += i
                rowWidth += gapPx + w
            }
        }

        class Row(val indices: List<Int>, val height: Int, val placeables: Map<Int, Placeable>, val widths: Map<Int, Int>, val band: Int)
        val laidOut = rows.map { idx ->
            val used = idx.sumOf { outerWidth(it) } + gapPx * (idx.size - 1)
            val spacers = idx.filter { kinds[it] == ToolbarSpacerId }
            val free = if (available == Constraints.Infinity) 0 else max(0, available - used)
            val widths = HashMap<Int, Int>()
            val placeables = HashMap<Int, Placeable>()
            val growers = if (weighted) idx.filter(::grows) else emptyList()
            if (growers.isEmpty()) {
                spacers.forEachIndexed { k, i ->
                    // free space shared by the row's spacers, the remainder to the first ones
                    val share = free / spacers.size + if (k < free % spacers.size) 1 else 0
                    widths[i] = share
                    placeables[i] = measurables[i].measure(Constraints.fixed(share, 0))
                }
            } else {
                // Weighted controls and spacers share the free width by weight (cumulative rounding: no pixel lost);
                // a weighted control is measured again at its own width plus its share.
                val sharers = idx.filter { kinds[it] == ToolbarSpacerId || it in growers }
                fun weightOf(i: Int) = if (kinds[i] == ToolbarSpacerId) ToolbarSpec.SPACER_WEIGHT else data[i]!!.weight
                val total = sharers.sumOf { weightOf(it).toDouble() }
                var acc = 0.0
                var given = 0
                sharers.forEach { i ->
                    acc += free * weightOf(i) / total
                    val share = kotlin.math.round(acc).toInt() - given
                    given += share
                    if (kinds[i] == ToolbarSpacerId) {
                        widths[i] = share
                        placeables[i] = measurables[i].measure(Constraints.fixed(share, 0))
                    } else {
                        val w = natural[i] + share
                        items[i] = measurables[i].measure(Constraints(minWidth = w, maxWidth = w))
                    }
                }
            }
            val h = idx.maxOf { outerHeight(it) }
            idx.filter { kinds[it] == ToolbarSeparatorId }.forEach { i ->
                widths[i] = outerWidth(i)
                placeables[i] = measurables[i].measure(Constraints.fixed(sepWidthPx, max(0, h - 2 * sepMarginPx)))
            }
            idx.filter { kinds[it] != ToolbarSeparatorId && kinds[it] != ToolbarSpacerId }.forEach { i ->
                widths[i] = items[i]!!.width
                placeables[i] = items[i]!!
            }
            // The control band: as tall as the row's tallest control box (a field's box from its top line, not its label).
            val band = idx.filter { kinds[it] != ToolbarSeparatorId && kinds[it] != ToolbarSpacerId }
                .maxOfOrNull { i -> items[i]!!.let { p -> p.height - boxTop(i, p) } } ?: h
            Row(idx, h, placeables, widths, band)
        }
        val contentWidth = laidOut.maxOfOrNull { r -> r.indices.sumOf { r.widths[it]!! } + gapPx * (r.indices.size - 1) } ?: 0
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else contentWidth + 2 * padHPx
        val contentHeight = laidOut.sumOf { it.height } + gapPx * max(0, laidOut.size - 1)
        val height = (contentHeight + 2 * padVPx + borderPx).coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width.coerceAtLeast(constraints.minWidth), height) {
            var y = padVPx
            laidOut.forEach { r ->
                var x = padHPx
                r.indices.forEach { i ->
                    val p = r.placeables[i]!!
                    when (kinds[i]) {
                        ToolbarSeparatorId -> p.placeRelative(x + sepMarginPx, y + sepMarginPx)
                        ToolbarSpacerId -> p.placeRelative(x, y + r.height / 2)
                        else -> p.placeRelative(x, y + itemY(i, p, data[i]?.align, r.height, r.band))
                    }
                    x += r.widths[i]!! + gapPx
                }
                y += r.height + gapPx
            }
        }
    }
}

/** The More menu's rows: the moved controls' menu forms, separators where a group moved, none leading or doubled. */
private fun moreMenuItems(moved: List<ToolbarMovedItem>, actions: ToolbarOverflowActions): List<MenuItem> {
    val rows = mutableListOf<MenuItem>()
    moved.forEach { m ->
        if (m.label == null) {
            if (rows.isNotEmpty() && rows.last() != MenuItem.Separator) rows += MenuItem.Separator
        } else {
            rows += MenuItem.Action("toolbar-overflow-${m.index}", m.label, enabled = m.enabled, onSelect = { actions.forms.getOrNull(m.index)?.onSelect?.invoke() })
        }
    }
    if (rows.lastOrNull() == MenuItem.Separator) rows.removeAt(rows.lastIndex)
    return rows
}

/**
 * Moves focus between a toolbar's controls in Tab order without leaving the toolbar: a move that would leave it
 * is cancelled by the toolbar's `onExit` (which sets [hitEdge]), so the ends are found without focusing anything
 * outside.
 */
private class ToolbarFocusMover {
    var focusManager: FocusManager? = null
    var moving = false
    var hitEdge = false

    /** One step in [direction]; false at the toolbar's end. */
    private fun step(direction: FocusDirection): Boolean {
        val fm = focusManager ?: return false
        moving = true
        hitEdge = false
        val moved = try { fm.moveFocus(direction) } finally { moving = false }
        return moved && !hitEdge
    }

    private fun toEnd(direction: FocusDirection) {
        repeat(MAX_STEPS) { if (!step(direction)) return }
    }

    fun next() { if (!step(FocusDirection.Next)) toEnd(FocusDirection.Previous) }
    fun previous() { if (!step(FocusDirection.Previous)) toEnd(FocusDirection.Next) }
    fun first() = toEnd(FocusDirection.Previous)
    fun last() = toEnd(FocusDirection.Next)

    private companion object {
        const val MAX_STEPS = 256
    }
}
