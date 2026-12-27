package org.boxtheta.ui.components

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import kotlin.math.abs

// Docking, part 1 of 4: the layout model. Immutable and pure: every operation returns a new, normalised model.

/** A side of a dock stack or of a dock root. [Start] and [End] follow the layout direction (in a right-to-left layout [Start] is on the right). */
public enum class DockSide { Start, Top, End, Bottom }

/**
 * A node of a dock tree: a [DockSplit] or a [DockStack]. [id] is the node's stable identity; a blank id is
 * replaced by a fresh one (`n1`, `n2`, …) when the node enters a [DockLayoutModel].
 */
@Immutable
public sealed class DockNode {
    /** The node's identity, kept across operations. */
    public abstract val id: String
}

/**
 * [children] side by side ([orientation] `Horizontal`) or one above the other (`Vertical`), sized by [weights]
 * (one per child; the model scales them to add up to 1).
 */
@Immutable
public class DockSplit(
    public val orientation: SplitPaneOrientation,
    public val children: List<DockNode>,
    public val weights: List<Float> = List(children.size) { 1f },
    override val id: String = "",
) : DockNode() {
    internal fun copy(
        orientation: SplitPaneOrientation = this.orientation,
        children: List<DockNode> = this.children,
        weights: List<Float> = this.weights,
        id: String = this.id,
    ): DockSplit = DockSplit(orientation, children, weights, id)

    override fun equals(other: Any?): Boolean =
        other is DockSplit && orientation == other.orientation && children == other.children && weights == other.weights && id == other.id

    override fun hashCode(): Int = ((orientation.hashCode() * 31 + children.hashCode()) * 31 + weights.hashCode()) * 31 + id.hashCode()

    override fun toString(): String = "DockSplit(orientation=$orientation, children=$children, weights=$weights, id=$id)"
}

/** A tabbed group of panels: [panels] are panel ids in tab order, [active] the one shown (the first when null or not in [panels]). */
@Immutable
public class DockStack(
    public val panels: List<String>,
    public val active: String? = panels.firstOrNull(),
    override val id: String = "",
) : DockNode() {
    internal fun copy(panels: List<String> = this.panels, active: String? = this.active, id: String = this.id): DockStack = DockStack(panels, active, id)

    override fun equals(other: Any?): Boolean = other is DockStack && panels == other.panels && active == other.active && id == other.id

    override fun hashCode(): Int = (panels.hashCode() * 31 + active.hashCode()) * 31 + id.hashCode()

    override fun toString(): String = "DockStack(panels=$panels, active=$active, id=$id)"
}

/**
 * A floating window holding a dock tree of its own ([root]). [position] and [size] are the bounds of the window's
 * dock area on the screen, in AWT logical pixels (which are dp): the window's frame (its title bar and border) is
 * around them. [id] is its stable identity (a blank one is replaced as a node's is). Bounds that are not finite,
 * or a size that is not positive, are replaced when the window enters a [DockLayoutModel].
 */
@Immutable
public class DockFloating(
    public val root: DockNode,
    public val position: DpOffset,
    public val size: DpSize,
    public val id: String = "",
) {
    internal fun copy(root: DockNode = this.root, position: DpOffset = this.position, size: DpSize = this.size, id: String = this.id): DockFloating =
        DockFloating(root, position, size, id)

    override fun equals(other: Any?): Boolean =
        other is DockFloating && root == other.root && position == other.position && size == other.size && id == other.id

    override fun hashCode(): Int = ((root.hashCode() * 31 + position.hashCode()) * 31 + size.hashCode()) * 31 + id.hashCode()

    override fun toString(): String = "DockFloating(root=$root, position=$position, size=$size, id=$id)"
}

/** Where [DockLayoutModel.move] puts a panel. */
@Immutable
public sealed interface DockTarget {
    /** Into the stack [stackId] as a tab at [index] (clamped; past the end appends). */
    public class Tab(public val stackId: String, public val index: Int = Int.MAX_VALUE) : DockTarget {
        override fun equals(other: Any?): Boolean = other is Tab && stackId == other.stackId && index == other.index
        override fun hashCode(): Int = stackId.hashCode() * 31 + index
        override fun toString(): String = "Tab(stackId=$stackId, index=$index)"
    }

    /** Next to the stack [stackId], on its [side]: the stack is split in two. */
    public class Split(public val stackId: String, public val side: DockSide) : DockTarget {
        override fun equals(other: Any?): Boolean = other is Split && stackId == other.stackId && side == other.side
        override fun hashCode(): Int = stackId.hashCode() * 31 + side.hashCode()
        override fun toString(): String = "Split(stackId=$stackId, side=$side)"
    }

    /** Along the whole [side] of the main dock root, or of the floating window [floatingId]'s root. */
    public class Edge(public val side: DockSide, public val floatingId: String? = null) : DockTarget {
        override fun equals(other: Any?): Boolean = other is Edge && side == other.side && floatingId == other.floatingId
        override fun hashCode(): Int = side.hashCode() * 31 + floatingId.hashCode()
        override fun toString(): String = "Edge(side=$side, floatingId=$floatingId)"
    }

    /**
     * Into a new floating window whose dock area is at [position] on the screen (dp) and of [size]. For the only
     * panel, or the only group, of a floating window it moves that window to [position] and keeps its size.
     */
    public class Floating(public val position: DpOffset, public val size: DpSize) : DockTarget {
        override fun equals(other: Any?): Boolean = other is Floating && position == other.position && size == other.size
        override fun hashCode(): Int = position.hashCode() * 31 + size.hashCode()
        override fun toString(): String = "Floating(position=$position, size=$size)"
    }
}

/**
 * Where a panel was, to put it back there ([DockLayoutModel.show], [DockLayoutModel.dock]). What its stack had of the room
 * is in the outline of the tree ([DockLayoutModel.outlines]), once that stack is gone.
 */
@Immutable
internal data class DockPlace(
    val stackId: String,
    val index: Int,
    /** Other panels of its stack, shown or closed: at most [DockModelSpec.MOST_SIBLINGS], the ones that say most first. */
    val siblings: List<String>,
    /** The node beside its stack in their split, a panel in that node, and the side of that node its stack was on. */
    val anchor: String? = null,
    val anchorPanel: String? = null,
    val anchorSide: DockSide? = null,
    /** When it was in a floating window: that window and its bounds. */
    val floatingId: String? = null,
    val floatPosition: DpOffset? = null,
    val floatSize: DpSize? = null,
)

/** Model values without a token. */
internal object DockModelSpec {
    /** The share of the root a panel docked along an edge takes. */
    const val EDGE_SHARE = 0.25f

    /**
     * The least share of its split a panel that is put back gets, and the least it leaves the others: a hundredth. A
     * [DockLayout] gives a child 64 dp or more, which is a greater share in any window up to 6400 dp, so no size the user
     * has set is changed by it.
     */
    const val LEAST_SHARE = 0.01f

    /**
     * How many stacks that have gone from a tree are remembered with their shares, the latest, and of how many windows that have
     * closed the trees: more than a window shows, and few enough that an application that closes a new panel or window every
     * time does not slow down. The panels of older stacks come back with half of the room of what was beside them, those of
     * older windows each in a window of its own.
     */
    const val MOST_GONE = 64

    /**
     * How many of the panels that were with a closed one it remembers. They are looked at when its stack has gone, before
     * the place that had. All of them would be a list in each of as many closed panels: with files as the tabs of one
     * group a stored layout grew to 4 MB after 1000 files.
     */
    const val MOST_SIBLINGS = 8

    /**
     * How many closed panels that the application does not have any more a [DockState] remembers the places of, the
     * latest: files closed not long ago. A panel that the application still has is remembered in any case and not
     * counted, so a tool panel that is closed for months finds back.
     */
    const val MOST_CLOSED = 256

    /**
     * What a stored text can have at most: floating windows, and nodes inside one another. A text with more is damaged or
     * not an application's own, and is refused: each of the windows would open, and a tree as deep would not be laid out.
     */
    const val MOST_WINDOWS = 100
    const val MOST_LEVELS = 100

    /** The longest side of a floating window, more than any row of screens has. */
    val LongestSide = 16_384.dp

    /** The prefix of generated node ids. */
    const val ID_PREFIX = "n"

    /** First line of [DockLayoutModel.encode]. */
    const val HEADER = "bt-dock 1"

    /** The size given to a floating window whose size is not finite and positive. */
    val FloatSize = DpSize(360.dp, 240.dp)

    /** How much of a floating window's dock area, across and down, must be on a screen for it to stay where it is (dp). */
    const val ON_SCREEN = 48f
}

/**
 * The whole arrangement of a [DockLayout]: the main dock tree [root] (null when no panel is docked) and the
 * [floating] windows, each with a tree of its own. It also remembers where each closed panel was ([show] puts it
 * back) and where each floating panel was docked ([dock] puts it back), and the share its group had of the room there.
 *
 * Every model is normalised: blank and duplicate node ids get fresh ones, a panel id appears at most once, empty
 * stacks and empty floating windows are removed, a split with one child is replaced by that child, a split inside
 * a split of the same orientation is merged into it, weights are positive and add up to 1, and every stack's
 * active panel is one of its panels, and floating windows have finite bounds with a positive size.
 *
 * [move], [show] and [float] add a panel the model does not have yet; the other operations on a panel that is not
 * shown ([activate], [close], [dock]), and every operation that names a stack, split or window the model does not
 * have, return the model itself. The model knows nothing of [DockPanel]'s `closable`, `floatable` and `movable`:
 * [DockState] applies those.
 */
@Immutable
public class DockLayoutModel private constructor(
    public val root: DockNode?,
    public val floating: List<DockFloating>,
    internal val hidden: Map<String, DockPlace>,
    internal val docked: Map<String, DockPlace>,
    /**
     * For the main tree (null) and each floating window (its id, also while it is closed) that has lost a group whose
     * panels are to come back there: the tree with those groups still in it (see [dockPutBack]). The one that lost a group
     * last is at the end.
     */
    internal val outlines: Map<String?, DockOutline>,
    @Suppress("UNUSED_PARAMETER") normalised: Unit,
) {
    /** A model of [root] and [floating], normalised. */
    public constructor(root: DockNode? = null, floating: List<DockFloating> = emptyList()) :
        this(Normaliser(root, floating, emptyMap(), emptyMap(), emptyMap()))

    private constructor(n: Normaliser) : this(n.root, n.floating, n.hidden, n.docked, n.outlines, Unit)

    /** The visible panels: those of the main tree depth first, then those of each floating window. */
    public val panels: List<String> by lazy { stacks.flatMap { it.panels } }

    /** Every stack: the main tree's depth first, then each floating window's. */
    internal val stacks: List<DockStack> by lazy { buildList { root?.let { collectStacks(it, this) }; floating.forEach { collectStacks(it.root, this) } } }

    /** True if [panel] is shown (docked or floating). */
    public operator fun contains(panel: String): Boolean = panel in panels

    /** True if [panel] is in a floating window. */
    public fun isFloating(panel: String): Boolean = floatingOf(panel) != null

    /** The stack [panel] is in, or null when it is not shown. */
    public fun stackOf(panel: String): DockStack? = stacks.firstOrNull { panel in it.panels }

    /** The stack with id [id], or null. */
    internal fun stack(id: String): DockStack? = stacks.firstOrNull { it.id == id }

    /** The floating window [panel] is in, or null. */
    internal fun floatingOf(panel: String): DockFloating? = floating.firstOrNull { f -> stacksOf(f.root).any { panel in it.panels } }

    /** The floating window that holds the stack [stackId], or null (main tree, or no such stack). */
    internal fun floatingOfStack(stackId: String): DockFloating? = floating.firstOrNull { f -> stacksOf(f.root).any { it.id == stackId } }

    /**
     * Moves [panel] to [target] and makes it the active panel there. A hidden panel, or one the model does not have,
     * is shown there. A move onto the panel's own place (its own stack as a whole, or beside itself in a stack of
     * one) changes nothing; for the only panel of a floating window, a [DockTarget.Floating] moves that window and
     * keeps its size.
     */
    public fun move(panel: String, target: DockTarget): DockLayoutModel = insert(listOf(panel), panel, target)

    /** Moves every panel of the stack [stackId] to [target], keeping their order and the active one. */
    internal fun moveStack(stackId: String, target: DockTarget): DockLayoutModel {
        val s = stack(stackId) ?: return this
        return insert(s.panels, s.active ?: s.panels.first(), target, wholeStack = stackId)
    }

    /** Makes [panel] the active panel of its stack. */
    public fun activate(panel: String): DockLayoutModel {
        val s = stackOf(panel) ?: return this
        if (s.active == panel) return this
        return mapNodes { n -> if (n is DockStack && n.id == s.id) n.copy(active = panel) else n }
    }

    /** Hides [panel], remembering for [show] its place and, if it was alone in its stack, the share of the room that had. */
    public fun close(panel: String): DockLayoutModel {
        if (panel !in this) return this
        val place = placeOf(panel)
        val gone = setOf(panel)
        val outlines = outlined(gone)
        return rebuild(root?.let { without(gone, null, it, outlines) }, floating.map { it.copy(root = without(gone, it.id, it.root, outlines)) }, hiddenNow() + (panel to place), outlines)
    }

    /**
     * Shows [panel] where it was when it was closed: in its stack if that is still there, else in a stack holding one
     * of the panels that were with it, else in a stack of its own in the place its stack had.
     *
     * That place is in the split its stack was in, beside what its neighbours are now, with the share of that split it had;
     * the others keep their proportions to each other. While neighbours of it are closed too, it has the same share in
     * proportion to those that are there, so panels closed and shown again in any order end with the sizes they had. (A
     * share is given back as at least a hundredth, and at most ninety-nine.) A floating window that has closed opens
     * again where it was last. When nothing is left of what was around it, the panel is a tab of the first stack of the main
     * tree, or the main tree when there is none. A panel already shown is made active.
     */
    public fun show(panel: String): DockLayoutModel = if (panel in this) activate(panel) else back(panel, hidden[panel], mainOnly = false)

    /** Moves [panel] into a new floating window at [position] (screen, dp) of [size], remembering where it was docked for [dock]. */
    public fun float(panel: String, position: DpOffset, size: DpSize): DockLayoutModel = move(panel, DockTarget.Floating(position, size))

    /**
     * Docks the floating [panel] where it was before it floated, with the share its stack had there, as [show] puts a closed
     * panel back but in the main tree only.
     */
    public fun dock(panel: String): DockLayoutModel = if (isFloating(panel)) back(panel, docked[panel], mainOnly = true) else this

    /** Sets the weights of the split [splitId] (one per child; scaled to add up to 1). */
    public fun setWeights(splitId: String, weights: List<Float>): DockLayoutModel {
        val split = stacksAndSplits().firstOrNull { it is DockSplit && it.id == splitId } as DockSplit? ?: return this
        if (weights.size != split.children.size) return this
        return mapNodes { n -> if (n is DockSplit && n.id == splitId) n.copy(weights = weights) else n }
    }

    private fun stacksAndSplits(): List<DockNode> = buildList {
        fun walk(n: DockNode) { add(n); if (n is DockSplit) n.children.forEach(::walk) }
        root?.let(::walk)
        floating.forEach { walk(it.root) }
    }

    /** Moves [panel] as the last tab of [nextStack]. */
    internal fun moveToNextStack(panel: String, forward: Boolean, allowed: (DockStack) -> Boolean = { true }): DockLayoutModel {
        val next = nextStack(panel, forward, allowed) ?: return this
        return move(panel, DockTarget.Tab(next.id))
    }

    /** The next ([forward]) or previous stack after [panel]'s, in [stacks] order, wrapping, skipping those not [allowed]; null if none. */
    internal fun nextStack(panel: String, forward: Boolean, allowed: (DockStack) -> Boolean = { true }): DockStack? {
        val s = stackOf(panel) ?: return null
        val all = stacks
        val i = all.indexOfFirst { it.id == s.id }
        for (k in 1 until all.size) {
            val c = all[(i + (if (forward) k else -k) + all.size * k) % all.size]
            if (allowed(c)) return c
        }
        return null
    }

    /** Closes the floating window [floatingId]: its panels that are [closable] are hidden (to come back in a window there), the others are docked. */
    internal fun closeFloating(floatingId: String, closable: (String) -> Boolean): DockLayoutModel {
        val f = floating.firstOrNull { it.id == floatingId } ?: return this
        var m = this
        for (p in stacksOf(f.root).flatMap { it.panels }) m = if (closable(p)) m.close(p) else m.dock(p)
        return m
    }

    /** Sets the bounds of the floating window [floatingId]. */
    internal fun setFloatingBounds(floatingId: String, position: DpOffset, size: DpSize): DockLayoutModel {
        val f = floating.firstOrNull { it.id == floatingId } ?: return this
        if (f.position == position && f.size == size) return this
        return rebuild(root, floating.map { if (it.id == floatingId) it.copy(position = position, size = size) else it })
    }

    /** Keeps only the panels in [known]: the others are dropped from the trees and from the remembered places. */
    internal fun retain(known: Set<String>): DockLayoutModel {
        // First those that were closed: their stacks had no room any more, unlike those of the panels that go now.
        (hidden.keys - known).let { if (it.isNotEmpty()) return forgetting(it).retain(known) }
        val outlines = outlined(panels.toSet() - known)
        fun keep(n: DockNode): DockNode = when (n) {
            is DockStack -> n.panels.filter { it in known }.let { left -> n.copy(panels = left, active = n.active?.takeIf { it in left } ?: left.firstOrNull()) }
            is DockSplit -> n.copy(children = n.children.map(::keep))
        }
        fun keepPlace(p: DockPlace) = p.copy(siblings = p.siblings.filter { it in known }, anchorPanel = p.anchorPanel?.takeIf { it in known })
        return DockLayoutModel(
            Normaliser(
                root?.let(::keep), floating.map { it.copy(root = keep(it.root)) },
                hiddenNow().filterKeys { it in known }.mapValues { keepPlace(it.value) },
                docked.filterKeys { it in known }.mapValues { keepPlace(it.value) },
                outlines.mapValues { (_, o) -> o.copy(tree = keep(o.tree)) }, // with the stacks this leaves empty: they had room
            ),
        )
    }

    /**
     * Without the places of the panels that were closed longest ago, when there are more than [DockModelSpec.MOST_CLOSED]:
     * those that are [known] stay all the same. The model itself when nothing goes.
     */
    internal fun forgettingTheOldest(known: Set<String>): DockLayoutModel {
        val old = hidden.keys.filter { it !in known }.dropLast(DockModelSpec.MOST_CLOSED).toSet()
        return if (old.isEmpty()) this else forgetting(old)
    }

    /** Without the places of [closed] panels. */
    private fun forgetting(closed: Set<String>): DockLayoutModel =
        DockLayoutModel(Normaliser(root, floating, hidden - closed, docked - closed, withoutForgotten(hidden - closed, docked - closed, outlines)))

    /**
     * [outlines] without the stacks that are to come back and that no place in [hidden] and [docked] names any more. Left in
     * the tree such a stack would count as a neighbour that has its room, and what comes back beside it get too little.
     */
    private fun withoutForgotten(hidden: Map<String, DockPlace>, docked: Map<String, DockPlace>, outlines: Map<String?, DockOutline>): Map<String?, DockOutline> {
        val named = (hidden.values + docked.values).mapTo(HashSet()) { it.floatingId to it.stackId }
        return outlines.mapValues { (window, o) ->
            val lost = o.gone.filterTo(HashSet()) { (window to it) !in named }
            fun left(n: DockNode): DockNode? = when (n) {
                is DockStack -> n.takeIf { it.id !in lost }
                is DockSplit -> {
                    val kept = n.children.zip(n.weights).mapNotNull { (c, w) -> left(c)?.let { it to w } }
                    if (kept.isEmpty()) null else n.copy(children = kept.map { it.first }, weights = kept.map { it.second })
                }
            }
            if (lost.isEmpty()) o else DockOutline(left(o.tree) ?: return@mapValues o, o.gone - lost)
        }
    }

    // ---- moving ----

    /**
     * Moves [panels] to [target]; with [anyNode] a [DockTarget.Split] may name a split too (putting a panel back beside a node
     * where its share is not known).
     */
    private fun insert(panels: List<String>, active: String, target: DockTarget, wholeStack: String? = null, anyNode: Boolean = false): DockLayoutModel {
        val moving = panels.toSet()
        val sourceStack = wholeStack?.let { stack(it) } ?: panels.singleOrNull()?.let { stackOf(it) }
        // The target must exist now.
        when (target) {
            is DockTarget.Tab -> if (stack(target.stackId) == null) return this
            is DockTarget.Split -> if (if (anyNode) !hasNode(target.stackId) else stack(target.stackId) == null) return this
            is DockTarget.Edge -> if (target.floatingId != null && floating.none { it.id == target.floatingId }) return this
            is DockTarget.Floating -> Unit
        }
        if (target is DockTarget.Floating && sourceStack != null && moving.containsAll(sourceStack.panels)) {
            // The only group of a window, whole (a lone tab, or the group): the window moves and keeps its size.
            val f = floatingOfStack(sourceStack.id)
            if (f != null && f.root is DockStack) return setFloatingBounds(f.id, target.position, f.size)
        }
        if (sourceStack != null && isOwnPlace(sourceStack, moving, target)) {
            // Reordering inside the own stack is the one move onto the own stack that changes something.
            if (target is DockTarget.Tab && wholeStack == null && target.stackId == sourceStack.id) return reorder(sourceStack, panels.single(), target.index)
            return this
        }
        // Remember where docked panels were, for dock(); forget it once a panel is docked again.
        val toMain = when (target) {
            is DockTarget.Tab -> floatingOfStack(target.stackId) == null
            is DockTarget.Split -> floating.none { f -> hasNode(f.root, target.stackId) }
            is DockTarget.Edge -> target.floatingId == null
            is DockTarget.Floating -> false
        }
        var docked = docked
        for (p in panels) {
            docked = when {
                toMain -> docked - p
                p in this && !isFloating(p) -> docked + (p to placeOf(p))
                // Closed while it was docked, and shown in a window now.
                hidden[p]?.let { it.floatingId == null } == true -> docked + (p to hidden.getValue(p))
                else -> docked
            }
        }
        val hidden = hiddenNow() - moving
        val outlines = outlined(moving)
        val stripped = root?.let { without(moving, null, it, outlines) }
        val strippedFloating = floating.map { it.copy(root = without(moving, it.id, it.root, outlines)) }
        val newStack = DockStack(panels, active)
        fun wrap(n: DockNode, side: DockSide): DockNode {
            val before = side == DockSide.Start || side == DockSide.Top
            return DockSplit(orientationOf(side), if (before) listOf(newStack, n) else listOf(n, newStack), listOf(0.5f, 0.5f))
        }
        fun put(n: DockNode): DockNode = when (n) {
            is DockStack -> when {
                target is DockTarget.Tab && n.id == target.stackId -> {
                    val list = n.panels.toMutableList()
                    list.addAll(target.index.coerceIn(0, list.size), panels)
                    n.copy(panels = list, active = active)
                }
                target is DockTarget.Split && n.id == target.stackId -> wrap(n, target.side)
                else -> n
            }
            is DockSplit ->
                if (anyNode && target is DockTarget.Split && n.id == target.stackId) wrap(n, target.side)
                else n.copy(children = n.children.map(::put))
        }
        fun edge(r: DockNode?, side: DockSide): DockNode {
            if (r == null || stacksOf(r).all { it.panels.isEmpty() }) return newStack
            val e = DockModelSpec.EDGE_SHARE
            val before = side == DockSide.Start || side == DockSide.Top
            return DockSplit(orientationOf(side), if (before) listOf(newStack, r) else listOf(r, newStack), if (before) listOf(e, 1 - e) else listOf(1 - e, e))
        }
        var newRoot = stripped?.let(::put)
        var newFloating = strippedFloating.map { it.copy(root = put(it.root)) }
        when (target) {
            is DockTarget.Edge -> if (target.floatingId == null) newRoot = edge(newRoot, target.side)
            else newFloating = newFloating.map { if (it.id == target.floatingId) it.copy(root = edge(it.root, target.side)) else it }
            is DockTarget.Floating -> newFloating = newFloating + DockFloating(newStack, target.position, target.size)
            else -> Unit
        }
        return DockLayoutModel(Normaliser(newRoot, newFloating, hidden, docked, outlines))
    }

    /** True if moving [moving] (from [source]) to [target] would leave everything where it is. */
    private fun isOwnPlace(source: DockStack, moving: Set<String>, target: DockTarget): Boolean {
        val whole = moving.containsAll(source.panels)
        return when (target) {
            is DockTarget.Tab -> target.stackId == source.id
            is DockTarget.Split -> target.stackId == source.id && whole
            is DockTarget.Edge -> {
                if (!whole) return false
                val r = (if (target.floatingId == null) root else floating.firstOrNull { it.id == target.floatingId }?.root) ?: return false
                if (r is DockStack) return r.id == source.id
                val s = r as? DockSplit ?: return false
                if (s.orientation != orientationOf(target.side)) return false
                val at = if (target.side == DockSide.Start || target.side == DockSide.Top) s.children.first() else s.children.last()
                at.id == source.id
            }
            is DockTarget.Floating -> false
        }
    }

    private fun reorder(s: DockStack, panel: String, index: Int): DockLayoutModel {
        val from = s.panels.indexOf(panel)
        val list = s.panels.toMutableList()
        list.removeAt(from)
        val to = (if (index > from) index - 1 else index).coerceIn(0, list.size)
        list.add(to, panel)
        if (list == s.panels && s.active == panel) return this
        return mapNodes { n -> if (n is DockStack && n.id == s.id) n.copy(panels = list, active = panel) else n }
    }

    // ---- places ----

    private fun placeOf(panel: String): DockPlace {
        val s = stackOf(panel)!!
        val f = floatingOf(panel)
        // The tabs beside it, the nearest first. Panels closed from this stack count as its panels, so they come back
        // together: those that were closed last first.
        val at = s.panels.indexOf(panel)
        val shown = s.panels.withIndex().filter { it.index != at }.sortedBy { abs(it.index - at) }.map { it.value }
        val closed = hidden.filter { it.key != panel && it.value.stackId == s.id }.keys.reversed()
        val siblings = (shown + closed).take(DockModelSpec.MOST_SIBLINGS)
        var anchor: String? = null
        var anchorPanel: String? = null
        var anchorSide: DockSide? = null
        val parent = (f?.root ?: root)?.let { parentOf(it, s.id) }
        if (parent != null) {
            val i = parent.children.indexOfFirst { it.id == s.id }
            val horizontal = parent.orientation == SplitPaneOrientation.Horizontal
            val next = parent.children.getOrNull(i + 1)
            val neighbour = next ?: parent.children.getOrNull(i - 1)
            if (neighbour != null) {
                anchor = neighbour.id
                anchorPanel = stacksOf(neighbour).firstOrNull()?.panels?.firstOrNull()
                anchorSide = when {
                    next != null -> if (horizontal) DockSide.Start else DockSide.Top
                    else -> if (horizontal) DockSide.End else DockSide.Bottom
                }
            }
        }
        return DockPlace(s.id, at, siblings, anchor, anchorPanel, anchorSide, f?.id, f?.position, f?.size)
    }

    /**
     * [panel], which is closed or floating, back at its place [p]: in its stack, else in a stack of a sibling
     * ([stackOfSiblings]), else in the place its stack had ([restored]), else in a window where its window was; with
     * [mainOnly] in the main tree only. A place
     * without an outline (one that 0.2.0 wrote) names the node beside it, of which the panel gets half. Where nothing is
     * left of its place, or none is known, it goes where a new panel does.
     */
    private fun back(panel: String, p: DockPlace?, mainOnly: Boolean): DockLayoutModel {
        val self = listOf(panel)
        if (p != null) {
            fun allowed(nodeId: String) = !mainOnly || floating.none { hasNode(it.root, nodeId) }
            val group = stack(p.stackId)?.takeIf { allowed(it.id) } ?: stackOfSiblings(p) { allowed(it.id) }
            if (group != null) return insert(self, panel, DockTarget.Tab(group.id, p.index))
            val side = p.anchorSide
            if (side != null && outlines[p.floatingId]?.let { p.stackId in it.gone } != true) {
                if (p.anchor != null && hasNode(p.anchor) && allowed(p.anchor)) return insert(self, panel, DockTarget.Split(p.anchor, side), anyNode = true)
                p.anchorPanel?.let { stackOf(it) }?.takeIf { allowed(it.id) }?.let { return insert(self, panel, DockTarget.Split(it.id, side)) }
            }
            restored(panel, p)?.let { return it }
            if (p.floatPosition != null && p.floatSize != null) return insert(self, panel, DockTarget.Floating(p.floatPosition, p.floatSize))
        }
        return insert(self, panel, defaultTarget())
    }

    /**
     * The stack in which one of the siblings that [p] names is, the nearest first. When there may have been more of them than
     * it names and all of those are closed, the stack one of them would go back to: the rest of the group is there.
     */
    private fun stackOfSiblings(p: DockPlace, allowed: (DockStack) -> Boolean): DockStack? =
        p.siblings.firstNotNullOfOrNull { stackOf(it)?.takeIf(allowed) }
            ?: p.siblings.takeIf { it.size >= DockModelSpec.MOST_SIBLINGS }?.firstNotNullOfOrNull { sib -> hidden[sib]?.let { stack(it.stackId) }?.takeIf(allowed) }

    /**
     * [panel] in a stack of its own under the id its stack had, where the outline of the tree it was in has it; all of that
     * tree when there is nothing in it now (a window that has closed opens again, under its id). Null when the tree has
     * nothing left that tells the place.
     */
    private fun restored(panel: String, p: DockPlace): DockLayoutModel? {
        val gone = setOf(panel)
        val stack = DockStack(listOf(panel), panel, p.stackId)
        val window = floating.firstOrNull { it.id == p.floatingId }
        val tree = if (p.floatingId == null) root else window?.root
        val after = when {
            tree == null -> stack
            else -> dockPutBack(tree, outlines[p.floatingId]?.takeIf { p.stackId in it.gone } ?: return null, stack) ?: return null
        }
        // The window a docked panel leaves is outlined as for any other that leaves it.
        val outlines = outlined(gone)
        val others = floating.map { it.copy(root = without(gone, it.id, it.root, outlines)) }
        val hidden = hiddenNow()
        if (p.floatingId == null) return DockLayoutModel(Normaliser(after, others, hidden - panel, docked - panel, outlines))
        val windows = when {
            window != null -> others.map { if (it.id == window.id) it.copy(root = after) else it }
            p.floatPosition != null && p.floatSize != null -> others + DockFloating(after, p.floatPosition, p.floatSize, p.floatingId)
            else -> return null
        }
        return DockLayoutModel(Normaliser(root, windows, hidden - panel, docked, outlines))
    }

    /** [hidden] with the bounds the floating windows have now: whichever panel of a window opens it again, it is where it was last. */
    private fun hiddenNow(): Map<String, DockPlace> {
        val windows = floating.associateBy { it.id }
        return hidden.mapValues { (_, p) -> windows[p.floatingId]?.let { p.copy(floatPosition = it.position, floatSize = it.size) } ?: p }
    }

    /**
     * The outlines for a model that [leaving] have left: each tree that loses a stack with them is outlined as it is now,
     * with the stacks that went before in the places they would come back to.
     */
    private fun outlined(leaving: Set<String>): Map<String?, DockOutline> {
        val result = LinkedHashMap(outlines)
        fun outline(window: String?, tree: DockNode) {
            val going = stacksOf(tree).filter { leaving.containsAll(it.panels) }.map { it.id }
            if (going.isEmpty()) return
            val absent = (hidden.entries + docked.entries).filter { it.value.floatingId == window }.groupBy({ it.value.stackId }, { it.key }).mapValues { it.value.distinct() }
            fun whole(n: DockNode): DockNode = when (n) {
                is DockStack -> n.copy(panels = n.panels + (absent[n.id].orEmpty() - n.panels.toSet()))
                is DockSplit -> n.copy(children = n.children.map(::whole))
            }
            val old = outlines[window]
            val gone = (old?.gone.orEmpty() + going).takeLast(DockModelSpec.MOST_GONE)
            var o = whole(tree)
            if (old != null) for (s in stacksOf(old.tree)) if (s.id in old.gone && s.id in gone) {
                val panels = absent.getValue(s.id)
                o = dockPutBack(o, old, DockStack(panels, panels.first(), s.id), asOutline = true) ?: o
            }
            // A stack that is all of its tree has no share to remember.
            if (o !is DockSplit) return
            result.remove(window) // the latest is at the end
            result[window] = DockOutline(o, gone)
        }
        root?.let { outline(null, it) }
        floating.forEach { outline(it.id, it.root) }
        return result
    }

    /** A tab of the main tree's first stack, or the main tree itself when it is empty. */
    private fun defaultTarget(): DockTarget {
        val first = root?.let { stacksOf(it).firstOrNull() }
        return if (first != null) DockTarget.Tab(first.id) else DockTarget.Edge(DockSide.Start)
    }

    private fun hasNode(id: String): Boolean = root?.let { hasNode(it, id) } == true || floating.any { hasNode(it.root, id) }

    // ---- tree helpers ----

    /** The [tree] of [window] with [leaving] taken out, the room of a stack that goes with them left to those it is with in the outline. */
    private fun without(leaving: Set<String>, window: String?, tree: DockNode, outlines: Map<String?, DockOutline>): DockNode {
        val outline = outlines[window]
        val stacks = stacksOf(tree).filter { leaving.containsAll(it.panels) }
        return removeFrom(if (outline == null) tree else stacks.fold(tree) { t, s -> dockYield(t, outline, s.id) }, leaving)
    }

    private fun mapNodes(f: (DockNode) -> DockNode): DockLayoutModel {
        fun walk(n: DockNode): DockNode = f(
            when (n) {
                is DockSplit -> n.copy(children = n.children.map(::walk))
                is DockStack -> n
            },
        )
        return rebuild(root?.let(::walk), floating.map { it.copy(root = walk(it.root)) })
    }

    private fun rebuild(
        root: DockNode?,
        floating: List<DockFloating> = this.floating,
        hidden: Map<String, DockPlace> = this.hidden,
        outlines: Map<String?, DockOutline> = this.outlines,
    ): DockLayoutModel = DockLayoutModel(Normaliser(root, floating, hidden, docked, outlines))

    // ---- persistence ----

    /**
     * The whole layout as compact text (the trees with their ids and weights, the floating windows' bounds and the
     * remembered places and shares of closed and floating panels), for an application to store and give back to [decode].
     * Version 0.2.0 reads it too, without the shares.
     */
    public fun encode(): String = DockCodec.encode(this)

    override fun equals(other: Any?): Boolean =
        other is DockLayoutModel && root == other.root && floating == other.floating && hidden == other.hidden && docked == other.docked && outlines == other.outlines

    override fun hashCode(): Int = (((root.hashCode() * 31 + floating.hashCode()) * 31 + hidden.hashCode()) * 31 + docked.hashCode()) * 31 + outlines.hashCode()

    override fun toString(): String = "DockLayoutModel(root=$root, floating=$floating)"

    /** Reading a stored layout. */
    public companion object {
        /**
         * The model [encode] wrote, or null when [text] is not such a text (wrong header, malformed tree or
         * numbers). With [knownPanels], panel ids not in it (panels the application no longer has) are dropped,
         * and the layout is normalised again around the gap: give it for a text that was stored, which can be damaged or
         * somebody else's, for each floating window in it opens. One with more than 100 windows, or with groups more than
         * 100 deep in one another, is refused. Lines this version does not know are ignored, and so is a
         * damaged one that has only shares: panels that are not shown then come back with half of the room of what is beside them.
         */
        public fun decode(text: String, knownPanels: Set<String>? = null): DockLayoutModel? {
            val m = DockCodec.decode(text) ?: return null
            return if (knownPanels == null) m else runCatching { m.retain(knownPanels) }.getOrNull()
        }

        internal fun of(
            root: DockNode?,
            floating: List<DockFloating>,
            hidden: Map<String, DockPlace>,
            docked: Map<String, DockPlace>,
            outlines: Map<String?, DockOutline>,
        ): DockLayoutModel = DockLayoutModel(Normaliser(root, floating, hidden, docked, outlines))
    }

    /** Normalises a model's parts (see [DockLayoutModel]). */
    private class Normaliser(
        root: DockNode?,
        floating: List<DockFloating>,
        hidden: Map<String, DockPlace>,
        docked: Map<String, DockPlace>,
        outlines: Map<String?, DockOutline>,
    ) {
        private val seenPanels = HashSet<String>()
        private val usedIds = HashSet<String>()
        private var next: Int
        val root: DockNode?
        val floating: List<DockFloating>
        val hidden: Map<String, DockPlace>
        val docked: Map<String, DockPlace>
        val outlines: Map<String?, DockOutline>

        init {
            var max = 0
            fun scanId(id: String) {
                val k = id.removePrefix(DockModelSpec.ID_PREFIX).takeIf { id.startsWith(DockModelSpec.ID_PREFIX) }?.toIntOrNull()
                if (k != null && k > max) max = k
            }
            fun scan(n: DockNode) {
                scanId(n.id)
                if (n is DockSplit) n.children.forEach(::scan)
            }
            root?.let(::scan)
            floating.forEach { scanId(it.id); scan(it.root) }
            // Ids remembered places name are not given to new nodes, so a place never points at a stranger.
            (hidden.values + docked.values).forEach { pl -> scanId(pl.stackId); pl.anchor?.let(::scanId); pl.floatingId?.let(::scanId) }
            outlines.values.forEach { scan(it.tree) }
            next = max + 1
            this.root = root?.let { node(it) }
            val floatingPanels = HashSet<String>()
            this.floating = floating.mapNotNull { f ->
                val r = node(f.root) ?: return@mapNotNull null
                stacksOf(r).forEach { floatingPanels += it.panels }
                DockFloating(r, finitePosition(f.position), positiveSize(f.size), id(f.id))
            }
            // A text of an earlier version can have places with very many siblings.
            fun bounded(p: DockPlace) = if (p.siblings.size <= DockModelSpec.MOST_SIBLINGS) p else p.copy(siblings = p.siblings.take(DockModelSpec.MOST_SIBLINGS))
            this.hidden = hidden.filterKeys { it.isNotBlank() && it !in seenPanels }.mapValues { bounded(it.value) }
            this.docked = docked.filterKeys { it !in seenPanels || it in floatingPanels }.mapValues { bounded(it.value) }
            // An outline is kept as long as it has the place of a stack that is to come back, and those of closed windows up to a number.
            val places = HashMap<String?, HashSet<String>>()
            for (p in this.hidden.values + this.docked.values) places.getOrPut(p.floatingId) { HashSet() } += p.stackId
            val windows = this.floating.associate { it.id to it.root }
            val kept = LinkedHashMap<String?, DockOutline>()
            for ((window, o) in outlines) {
                val wanted = places[window] ?: continue
                val tree = if (window == null) this.root else windows[window]
                val gone = o.gone.filter { it in wanted && hasNode(o.tree, it) && (tree == null || !hasNode(tree, it)) }
                if (gone.isNotEmpty()) kept[window] = if (gone.size == o.gone.size) o else o.copy(gone = gone)
            }
            val closed = kept.keys.filter { it != null && it !in windows }
            kept -= closed.dropLast(DockModelSpec.MOST_GONE).toSet()
            this.outlines = kept
        }

        private fun id(wanted: String): String {
            if (wanted.isNotBlank() && usedIds.add(wanted)) return wanted
            while (true) {
                val fresh = DockModelSpec.ID_PREFIX + next++
                if (usedIds.add(fresh)) return fresh
            }
        }

        private fun node(n: DockNode): DockNode? = when (n) {
            is DockStack -> {
                val panels = n.panels.filter { it.isNotBlank() && seenPanels.add(it) }
                if (panels.isEmpty()) null else DockStack(panels, n.active?.takeIf { it in panels } ?: panels.first(), id(n.id))
            }
            is DockSplit -> split(n)
        }

        private fun split(n: DockSplit): DockNode? {
            val raw = if (n.weights.size == n.children.size) n.weights else List(n.children.size) { 1f }
            val positive = raw.filter { it.isFinite() && it > 0f }
            val fallback = if (positive.isEmpty()) 1f else positive.average().toFloat()
            val kids = ArrayList<DockNode>()
            val weights = ArrayList<Float>()
            n.children.forEachIndexed { i, child ->
                val c = node(child) ?: return@forEachIndexed
                val w = raw[i].takeIf { it.isFinite() && it > 0f } ?: fallback
                if (c is DockSplit && c.orientation == n.orientation) {
                    // Merged into this split: its children share its weight.
                    c.children.forEachIndexed { j, g -> kids += g; weights += w * c.weights[j] }
                    usedIds.remove(c.id)
                } else {
                    kids += c
                    weights += w
                }
            }
            return when (kids.size) {
                0 -> null
                1 -> kids.single()
                else -> {
                    val sum = weights.sum()
                    // Weights that already add up to 1 are kept as they are, so a decoded layout equals the encoded one.
                    DockSplit(n.orientation, kids, if (abs(sum - 1f) <= WEIGHT_SLACK) weights else weights.map { it / sum }, id(n.id))
                }
            }
        }
    }
}

/** The stacks of a tree, depth first. */
internal fun stacksOf(n: DockNode): List<DockStack> = buildList { collectStacks(n, this) }

private fun collectStacks(n: DockNode, out: MutableList<DockStack>) {
    when (n) {
        is DockStack -> out += n
        is DockSplit -> n.children.forEach { collectStacks(it, out) }
    }
}

/** The split whose child has id [childId], in the tree [n]; null if it is the root or absent. */
private const val WEIGHT_SLACK = 1e-4f

/** [p] if it is finite, else the screen's origin (a window opened there is brought onto a screen). */
internal fun finitePosition(p: DpOffset): DpOffset =
    if (p.isSpecified && p.x.value.isFinite() && p.y.value.isFinite()) p else DpOffset(0.dp, 0.dp)

/** [s] if it is finite and positive, at most [DockModelSpec.LongestSide], else [DockModelSpec.FloatSize] (per dimension). */
internal fun positiveSize(s: DpSize): DpSize {
    if (!s.isSpecified) return DockModelSpec.FloatSize
    fun ok(v: Float) = v.isFinite() && v > 0f
    return DpSize(
        if (ok(s.width.value)) s.width.coerceAtMost(DockModelSpec.LongestSide) else DockModelSpec.FloatSize.width,
        if (ok(s.height.value)) s.height.coerceAtMost(DockModelSpec.LongestSide) else DockModelSpec.FloatSize.height,
    )
}

/** A rectangle in dp (a screen's work area). */
internal class DockRect(val left: Float, val top: Float, val right: Float, val bottom: Float)

/**
 * [position] if a window's dock area there, of [size], shows at least [DockModelSpec.ON_SCREEN] of itself on one of
 * [screens] (work areas, dp); otherwise moved into [home] (its top-left corner when it is larger than [home]).
 */
internal fun dockOnScreen(position: DpOffset, size: DpSize, screens: List<DockRect>, home: DockRect): DpOffset {
    val x = position.x.value
    val y = position.y.value
    val w = size.width.value
    val h = size.height.value
    val min = DockModelSpec.ON_SCREEN
    val shows = screens.any { r ->
        val ow = kotlin.math.min(x + w, r.right) - kotlin.math.max(x, r.left)
        val oh = kotlin.math.min(y + h, r.bottom) - kotlin.math.max(y, r.top)
        ow >= kotlin.math.min(min, w) && oh >= kotlin.math.min(min, h)
    }
    if (shows) return position
    val nx = if (w >= home.right - home.left) home.left else x.coerceIn(home.left, home.right - w)
    val ny = if (h >= home.bottom - home.top) home.top else y.coerceIn(home.top, home.bottom - h)
    return DpOffset(nx.dp, ny.dp)
}

private fun hasNode(n: DockNode, id: String): Boolean = n.id == id || (n is DockSplit && n.children.any { hasNode(it, id) })

private fun parentOf(n: DockNode, childId: String): DockSplit? = when (n) {
    is DockSplit -> if (n.children.any { it.id == childId }) n else n.children.firstNotNullOfOrNull { parentOf(it, childId) }
    is DockStack -> null
}

/** [n] with [panels] taken out of its stacks (stacks may be left empty; the model's normalisation removes them). */
private fun removeFrom(n: DockNode, panels: Set<String>): DockNode = when (n) {
    is DockStack -> if (n.panels.any { it in panels }) n.copy(panels = n.panels.filter { it !in panels }) else n
    is DockSplit -> n.copy(children = n.children.map { removeFrom(it, panels) })
}

/** The split orientation that puts a new node on [side]. */
internal fun orientationOf(side: DockSide): SplitPaneOrientation =
    if (side == DockSide.Start || side == DockSide.End) SplitPaneOrientation.Horizontal else SplitPaneOrientation.Vertical

// ---- the builder ----

/** Marks the dock layout builders, so an inner block cannot call an outer one's functions. */
@DslMarker
public annotation class DockDsl

/**
 * Builds a [DockLayoutModel]:
 *
 * ```
 * dockLayout {
 *     split(SplitPaneOrientation.Horizontal) {
 *         stack("explorer", weight = 0.2f)
 *         split(SplitPaneOrientation.Vertical, weight = 0.8f) {
 *             stack("editor")
 *             stack("log", "terminal", weight = 0.3f)
 *         }
 *     }
 *     floating(DpOffset(200.dp, 200.dp), DpSize(320.dp, 240.dp)) { stack("properties") }
 * }
 * ```
 */
public fun dockLayout(build: DockLayoutBuilder.() -> Unit): DockLayoutModel {
    val b = DockLayoutBuilder()
    b.build()
    return DockLayoutModel(b.root, b.floating)
}

/** Builds one dock tree: a [split] or a [stack] as its root. */
@DockDsl
public open class DockRootBuilder internal constructor() {
    internal var root: DockNode? = null
        set(value) {
            check(field == null) { "a dock tree has one root" }
            field = value
        }

    /** The root is a split of [orientation] with the children [build] adds. */
    public fun split(orientation: SplitPaneOrientation, build: DockSplitBuilder.() -> Unit) {
        root = DockSplitBuilder(orientation).apply(build).node()
    }

    /** The root is one stack of [panels], [active] shown (the first by default). */
    public fun stack(vararg panels: String, active: String? = null) {
        root = DockStack(panels.toList(), active ?: panels.firstOrNull())
    }
}

/** Builds a [DockLayoutModel]: the main tree, and [floating] windows. */
@DockDsl
public class DockLayoutBuilder internal constructor() : DockRootBuilder() {
    internal val floating = ArrayList<DockFloating>()

    /** A floating window at [position] (screen, dp) of [size], holding the tree [build] sets up. */
    public fun floating(position: DpOffset, size: DpSize, build: DockRootBuilder.() -> Unit) {
        val r = DockRootBuilder().apply(build).root ?: return
        floating += DockFloating(r, position, size)
    }
}

/** Adds the children of a split, each with a [weight] (relative: the model scales them to add up to 1). */
@DockDsl
public class DockSplitBuilder internal constructor(private val orientation: SplitPaneOrientation) {
    private val children = ArrayList<DockNode>()
    private val weights = ArrayList<Float>()

    /** A child split of [orientation]. */
    public fun split(orientation: SplitPaneOrientation, weight: Float = 1f, build: DockSplitBuilder.() -> Unit) {
        children += DockSplitBuilder(orientation).apply(build).node()
        weights += weight
    }

    /** A child stack of [panels], [active] shown (the first by default). */
    public fun stack(vararg panels: String, weight: Float = 1f, active: String? = null) {
        children += DockStack(panels.toList(), active ?: panels.firstOrNull())
        weights += weight
    }

    internal fun node(): DockSplit = DockSplit(orientation, children.toList(), weights.toList())
}
