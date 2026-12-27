package org.boxtheta.ui.components

import androidx.compose.runtime.Immutable

// Docking: putting a group that has gone back into its place. Pure, as the layout model that uses it.

/**
 * A dock tree with the groups in it that have gone from the real one since, all under their ids and with their weights: what
 * the real one would be with them. [gone] are the ids of those that are to come back, in the order in which they went.
 * Without them the [tree] is the real one as it was when the last of them went. Unlike a model's tree it can have a split
 * inside one of its own orientation, or with a single child, and a group with no panels.
 */
@Immutable
internal data class DockOutline(val tree: DockNode, val gone: List<String>)

/**
 * [tree] with the group [stack] where the [outline] has it, with the share of the room it has there; null when nothing is
 * left in the tree of what is around that place. As an outline, what this returns can have a split inside one of its own
 * orientation; a model's normalisation merges them.
 *
 * The group goes into the split it was in, beside what is there of its neighbours. What there is of a neighbour can be
 * less than it was (a split that has lost all but one of its children is that child, and one that came to be inside a
 * split of its own orientation is several children of that), or more (a split made of it since, which the outline does not
 * have). A split that has gone with its last but one child is made anew, under its id. When all that was in the split is
 * gone, the group has the place of the split for the time being. So groups can go and come back in any order and end
 * where they were.
 *
 * Its share is the one the outline gives it; as long as some of its neighbours are gone too, the same in proportion to the
 * others. What is in the tree keeps its proportions. With [asOutline] the tree is itself to be an outline: what came into
 * the split since is then beside that share and not part of what it is a share of, or a group that stays away while others
 * come and go would be given more each time.
 */
internal fun dockPutBack(tree: DockNode, outline: DockOutline, stack: DockStack, asOutline: Boolean = false): DockNode? {
    val gone = outline.gone.toSet()
    var place = stack.id
    for (split in splitsAbove(outline.tree, stack.id).orEmpty()) {
        putInto(tree, outline.tree, split, split.children.indexOfFirst { it.id == place }, stack, gone, asOutline)?.let { return it }
        place = split.id
    }
    return null
}

/**
 * [tree] with its weights so that the room of its stack [stack], which is about to be taken out, goes to what is left of the
 * innermost split the [outline] has it in. It is there by itself, unless what was around that split has gone and the split
 * is merged into one further out: then all the children of that one would share the room, and [dockPutBack] could not
 * tell what had been whose.
 */
internal fun dockYield(tree: DockNode, outline: DockOutline, stack: String): DockNode {
    val host = splitsAbove(tree, stack)?.firstOrNull() ?: return tree
    var place = stack
    for (split in splitsAbove(outline.tree, stack).orEmpty()) {
        if (split.id == host.id) return tree
        val heirs = host.holding(split.children.filter { it.id != place }.flatMap { leftOf(it, tree) })
        if (heirs.isNotEmpty()) {
            val theirs = heirs.sumOf { host.weights[it].toDouble() }.toFloat()
            val own = host.children.indexOfFirst { it.id == stack }
            val weights = host.weights.mapIndexed { i, w -> if (i in heirs) w * (theirs + host.weights[own]) / theirs else w }
            return replace(tree, host.id) { host.copy(weights = weights) }
        }
        place = split.id
    }
    return tree
}

/** [dockPutBack] at one level: in the [split] of the [outline], in the place of its child [own]; [gone] are the outline's. */
private fun putInto(tree: DockNode, outline: DockNode, split: DockSplit, own: Int, stack: DockStack, gone: Set<String>, asOutline: Boolean): DockNode? {
    val left = split.children.mapIndexed { i, c -> if (i == own) emptyList() else leftOf(c, tree) }
    val least = if (asOutline) LEAST_IN_OUTLINE else DockModelSpec.LEAST_SHARE
    val share = shareOf(split, own, left, gone).coerceIn(least, 1 - least)
    val following = own + 1..left.lastIndex
    val preceding = own - 1 downTo 0

    val now = nodeOf(tree, split.id) as? DockSplit
    if (now != null) {
        fun places(i: Int) = now.holding(left[i])
        val index = following.flatMap(::places).minOrNull() ?: preceding.flatMap(::places).maxOrNull()?.plus(1) ?: own.coerceAtMost(now.children.size)
        val known = now.holding(left.flatten())
        if (!asOutline || known.isEmpty()) return replace(tree, now.id) { now.with(stack, index, share) }
        val beside = share / (1 - share) * known.sumOf { now.weights[it].toDouble() }.toFloat()
        return replace(tree, now.id) { now.with(stack, index, beside / (1 + beside)) }
    }

    val next = following.firstOrNull { left[it].isNotEmpty() }
    val neighbour = next ?: preceding.firstOrNull { left[it].isNotEmpty() } ?: return null
    val before = next != null
    fun beside(n: DockNode): DockNode = DockSplit(split.orientation, listOf(n), listOf(1f), split.id).with(stack, if (before) 0 else 1, share)

    // The split that has the neighbour, or all that it has become, among its children.
    val nodes = left[neighbour]
    var node = if (before) nodes.first() else nodes.last()
    var above = splitsAbove(tree, node.id).orEmpty()
    if (nodes.size > 1) above.indexOfFirst { it.holding(nodes).size > 1 }.let { if (it > 0) { node = above[it - 1]; above = above.drop(it) } }
    // One the outline does not have was made of the neighbour since.
    while (above.isNotEmpty() && nodeOf(outline, above.first().id) == null) { node = above.first(); above = above.drop(1) }
    val host = above.firstOrNull() ?: return replace(tree, node.id, ::beside)

    /**
     * [tree] with the children [of] of the host, and what is between them, as one, which [by] makes of the split they are
     * together. It has the room of those that are there: groups that are gone, which an outline has as well, have none.
     */
    fun together(of: List<Int>, id: String, by: (DockSplit) -> DockNode): DockNode {
        val from = of.first()
        val to = of.last() + 1
        val there = (from until to).filter { i -> stacksOf(host.children[i]).any { it.id !in gone } }.ifEmpty { (from until to).toList() }
        val part = scaled(host.orientation, host.children.subList(from, to), host.weights.subList(from, to), id)
        val room = there.sumOf { host.weights[it].toDouble() }.toFloat()
        return replace(tree, host.id) {
            scaled(host.orientation, host.children.take(from) + by(part) + host.children.drop(to), host.weights.take(from) + room + host.weights.drop(to), host.id)
        }
    }
    val at = host.holding(nodes)
    return when {
        host.orientation == split.orientation -> {
            // What is left of the split is among the children of another one of its orientation: one further out, because what
            // was between the two is gone, or one that it was moved into. It is a split of its own again, so that the
            // group takes its share from what is left of it only.
            val all = host.holding(left.flatten())
            together(all, split.id) { it.with(stack, (if (before) at.first() else at.last() + 1) - all.first(), share) }
        }
        // The neighbour was a split and is now several children of the host: they are that split again.
        at.size > 1 -> together(at, wholeOf(split.children[neighbour], tree).id, ::beside)
        else -> replace(tree, node.id, ::beside)
    }
}

/**
 * The share of its split that the child [own] of [split] comes back to: its own, less the part of those that are to come
 * back too ([left] has nothing of them) and take theirs then. Neighbours that went elsewhere count: those that are there
 * have their room.
 */
private fun shareOf(split: DockSplit, own: Int, left: List<List<DockNode>>, gone: Set<String>): Float {
    val others = split.children.indices.filter { i -> i != own && (left[i].isNotEmpty() || stacksOf(split.children[i]).none { it.id in gone }) }
    val rest = others.sumOf { split.weights[it].toDouble() }.toFloat()
    return split.weights[own] / (if (rest > 0f) split.weights[own] + rest else split.weights.sum())
}

/** What [tree] has of the outline's node [n], in order: the node; or a group that has a panel of it; or what is left of its children. */
private fun leftOf(n: DockNode, tree: DockNode): List<DockNode> = nodeOf(tree, n.id)?.let(::listOf) ?: when (n) {
    is DockStack -> listOfNotNull(n.panels.firstNotNullOfOrNull { p -> stacksOf(tree).firstOrNull { p in it.panels } })
    is DockSplit -> n.children.flatMap { leftOf(it, tree) }.distinctBy { it.id }
}

/** The innermost node in the outline's [n] that has all that [tree] has of it. */
private fun wholeOf(n: DockNode, tree: DockNode): DockNode =
    (n as? DockSplit)?.children?.filter { leftOf(it, tree).isNotEmpty() }?.singleOrNull()?.let { wholeOf(it, tree) } ?: n

/** The indices of the children that are or hold one of [nodes], ascending. */
private fun DockSplit.holding(nodes: List<DockNode>): List<Int> = children.indices.filter { i -> nodes.any { nodeOf(children[i], it.id) != null } }

/** This split with [node] as its child [index], with [share] of it. */
private fun DockSplit.with(node: DockNode, index: Int, share: Float): DockSplit = scaled(
    orientation, children.take(index) + node + children.drop(index),
    weights.map { it * (1 - share) }.let { it.take(index) + share + it.drop(index) }, id,
)

/** The least share in an outline, whose shares are not shown: only as much as keeps the sums of many small ones exact. */
private const val LEAST_IN_OUTLINE = 1e-6f

/** A split with the [weights] scaled to add up to 1; none is so small that it would be lost. */
private fun scaled(orientation: SplitPaneOrientation, children: List<DockNode>, weights: List<Float>, id: String): DockSplit =
    weights.sum().let { sum -> DockSplit(orientation, children, weights.map { (it / sum).coerceAtLeast(1e-30f) }, id) }

private fun nodeOf(n: DockNode, id: String): DockNode? =
    if (n.id == id) n else (n as? DockSplit)?.children?.firstNotNullOfOrNull { nodeOf(it, id) }

/** The splits [id] is in, the innermost first; null when [n] does not have it. */
private fun splitsAbove(n: DockNode, id: String): List<DockSplit>? =
    if (n.id == id) emptyList() else (n as? DockSplit)?.children?.firstNotNullOfOrNull { splitsAbove(it, id) }?.plus(n)

private fun replace(n: DockNode, id: String, by: (DockNode) -> DockNode): DockNode = when {
    n.id == id -> by(n)
    n is DockSplit -> n.copy(children = n.children.map { replace(it, id, by) })
    else -> n
}
