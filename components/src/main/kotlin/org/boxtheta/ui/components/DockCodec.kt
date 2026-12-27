package org.boxtheta.ui.components

import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * [DockLayoutModel.encode] and [DockLayoutModel.decode]: a line-based text.
 *
 * ```
 * bt-dock 1
 * main H<id>[0.25:S<id>(*explorer),0.75:V<id>[0.7:S<id>(*editor),0.3:S<id>(*log,terminal)]]
 * float <id> <x> <y> <width> <height> <node>
 * hidden <panel> <place>
 * docked <panel> <place>
 * outline <floating> <node> <stacks>
 * ```
 *
 * A node is `S<id>(<panels>)` (the active panel marked with `*`) or `H`/`V<id>[<weight>:<node>,…]`; `main -` is an
 * empty main tree. A place is `<stack> <index> <siblings> <anchor node> <anchor panel> <side> <floating> <x> <y> <width>
 * <height>`, `-`
 * for an absent value and `,` between siblings. An outline is the main tree (`-`) or a floating window's with the stacks
 * that places name and that have gone from it, which is where their shares are; there is one only for a tree that has
 * lost such a stack, and a stack in it can be empty. The stacks that have gone follow it, in the order in which they
 * went and `,` between them; the outlines are in the order in which they last changed. Ids are written with every
 * character outside `A-Z a-z 0-9 _ . ~` as `%XX` (UTF-8 bytes), so they never contain a separator, and `-` never stands
 * for an id.
 *
 * Version 0.2.0 knows no outlines. It passes over lines whose first word it does not know, but refuses the whole text for
 * a `hidden` or `docked` line with more in it than it wrote itself: what is to be added to a place needs a line of its own.
 * An outline that cannot be read, damaged or in a form of a later version, is left out: only the shares are lost with it.
 */
internal object DockCodec {
    private const val NONE = "-"

    fun encode(m: DockLayoutModel): String = buildString {
        append(DockModelSpec.HEADER).append('\n')
        append("main ").append(m.root?.let(::node) ?: NONE).append('\n')
        for (f in m.floating) {
            append("float ").append(esc(f.id)).append(' ')
                .append(num(f.position.x.value)).append(' ').append(num(f.position.y.value)).append(' ')
                .append(num(f.size.width.value)).append(' ').append(num(f.size.height.value)).append(' ')
                .append(node(f.root)).append('\n')
        }
        for ((p, place) in m.hidden) append("hidden ").append(esc(p)).append(' ').append(place(place)).append('\n')
        for ((p, place) in m.docked) append("docked ").append(esc(p)).append(' ').append(place(place)).append('\n')
        for ((window, o) in m.outlines) {
            append("outline ").append(window?.let(::esc) ?: NONE).append(' ').append(node(o.tree)).append(' ').append(o.gone.joinToString(",", transform = ::esc)).append('\n')
        }
    }

    fun decode(text: String): DockLayoutModel? = runCatching {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.firstOrNull() != DockModelSpec.HEADER) return null
        var root: DockNode? = null
        var sawMain = false
        val floating = ArrayList<DockFloating>()
        val hidden = LinkedHashMap<String, DockPlace>()
        val docked = LinkedHashMap<String, DockPlace>()
        val outlines = LinkedHashMap<String?, DockOutline>()
        for (line in lines.drop(1)) {
            val t = line.split(' ')
            when (t[0]) {
                "main" -> {
                    if (sawMain || t.size != 2) return null
                    sawMain = true
                    root = if (t[1] == NONE) null else Parser(t[1]).whole()
                }
                "float" -> {
                    if (t.size != 7 || floating.size == DockModelSpec.MOST_WINDOWS) return null
                    floating += DockFloating(Parser(t[6]).whole(), DpOffset(number(t[2]).dp, number(t[3]).dp), DpSize(number(t[4]).dp, number(t[5]).dp), unesc(t[1]))
                }
                "hidden", "docked" -> {
                    if (t.size != 13) return null
                    val target = if (t[0] == "hidden") hidden else docked
                    target[unesc(t[1])] = place(t.subList(2, 13))
                }
                "outline" -> if (t.size == 4) {
                    runCatching {
                        val outline = DockOutline(Parser(t[2], emptyStacks = true).whole(), t[3].split(',').map(::unesc))
                        require(isSound(outline.tree)) { "not an outline that encode wrote" }
                        outlines[if (t[1] == NONE) null else unesc(t[1])] = outline
                    }
                }
                else -> Unit // a later version's line
            }
        }
        if (!sawMain) return null
        DockLayoutModel.of(root, floating, hidden, docked, outlines)
    }.getOrNull()

    private fun node(n: DockNode): String = when (n) {
        is DockStack -> "S" + esc(n.id) + "(" + n.panels.joinToString(",") { (if (it == n.active) "*" else "") + esc(it) } + ")"
        is DockSplit -> (if (n.orientation == SplitPaneOrientation.Horizontal) "H" else "V") + esc(n.id) + "[" +
            n.children.indices.joinToString(",") { num(n.weights[it]) + ":" + node(n.children[it]) } + "]"
    }

    /** True if every node of [outline] has an id of its own, and the weights of every split are positive and add up to 1. */
    private fun isSound(outline: DockNode): Boolean {
        val ids = HashSet<String>()
        fun sound(n: DockNode): Boolean = n.id.isNotEmpty() && ids.add(n.id) && (n !is DockSplit || n.weights.all { it > 0f } && abs(n.weights.sum() - 1f) < 0.01f && n.children.all(::sound))
        return sound(outline)
    }

    private fun place(p: DockPlace): String = listOf(
        esc(p.stackId),
        p.index.toString(),
        if (p.siblings.isEmpty()) NONE else p.siblings.joinToString(",") { esc(it) },
        p.anchor?.let(::esc) ?: NONE,
        p.anchorPanel?.let(::esc) ?: NONE,
        p.anchorSide?.name ?: NONE,
        p.floatingId?.let(::esc) ?: NONE,
        p.floatPosition?.x?.value?.let(::num) ?: NONE,
        p.floatPosition?.y?.value?.let(::num) ?: NONE,
        p.floatSize?.width?.value?.let(::num) ?: NONE,
        p.floatSize?.height?.value?.let(::num) ?: NONE,
    ).joinToString(" ")

    private fun place(t: List<String>): DockPlace {
        fun opt(s: String) = if (s == NONE) null else s
        val x = opt(t[7])?.let(::number)
        val y = opt(t[8])?.let(::number)
        val w = opt(t[9])?.let(::number)
        val h = opt(t[10])?.let(::number)
        return DockPlace(
            stackId = unesc(t[0]),
            index = t[1].toInt(),
            siblings = opt(t[2])?.split(',')?.map(::unesc) ?: emptyList(),
            anchor = opt(t[3])?.let(::unesc),
            anchorPanel = opt(t[4])?.let(::unesc),
            anchorSide = opt(t[5])?.let { DockSide.valueOf(it) },
            floatingId = opt(t[6])?.let(::unesc),
            floatPosition = if (x != null && y != null) DpOffset(x.dp, y.dp) else null,
            floatSize = if (w != null && h != null) DpSize(w.dp, h.dp) else null,
        )
    }

    /** The shortest text that reads back as exactly [v] (`2` for 2.0). */
    private fun num(v: Float): String = if (v.isFinite()) v.toString().removeSuffix(".0") else "0" // the model has none

    /** A finite number. */
    fun number(s: String): Float = s.toFloat().also { require(it.isFinite()) { "not a finite number: $s" } }

    private fun safe(c: Char) = c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '_' || c == '.' || c == '~'

    fun esc(s: String): String = buildString {
        for (ch in s) {
            if (safe(ch)) append(ch) else for (b in ch.toString().toByteArray(Charsets.UTF_8)) append('%').append("%02X".format(b.toInt() and 0xFF))
        }
    }

    fun unesc(s: String): String {
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '%') {
                require(i + 3 <= s.length) { "short escape" }
                out.write(s.substring(i + 1, i + 3).toInt(16))
                i += 3
            } else {
                require(safe(ch)) { "unescaped $ch" }
                out.write(ch.code)
                i++
            }
        }
        return out.toString(Charsets.UTF_8)
    }

    /** A recursive-descent reader of one encoded node; with [emptyStacks] a stack may have no panels. */
    private class Parser(private val s: String, private val emptyStacks: Boolean = false) {
        private var i = 0
        private var level = 0

        fun whole(): DockNode {
            val n = node()
            require(i == s.length) { "trailing text" }
            return n
        }

        private fun id(): String {
            val start = i
            while (i < s.length && (s[i].isLetterOrDigit() || s[i] in "_.~%")) i++
            return unesc(s.substring(start, i))
        }

        private fun expect(c: Char) {
            require(i < s.length && s[i] == c) { "expected $c at $i" }
            i++
        }

        private fun node(): DockNode {
            require(i < s.length)
            require(++level <= DockModelSpec.MOST_LEVELS) { "nested too deeply" }
            return read().also { level-- }
        }

        private fun read(): DockNode {
            return when (s[i++]) {
                'S' -> {
                    val id = id()
                    expect('(')
                    val panels = ArrayList<String>()
                    var active: String? = null
                    if (emptyStacks && i < s.length && s[i] == ')') {
                        i++
                        return DockStack(panels, active, id)
                    }
                    while (true) {
                        val star = i < s.length && s[i] == '*'
                        if (star) i++
                        val p = id()
                        require(p.isNotEmpty())
                        panels += p
                        if (star) active = p
                        if (i < s.length && s[i] == ',') { i++; continue }
                        expect(')')
                        break
                    }
                    DockStack(panels, active, id)
                }
                'H', 'V' -> {
                    val orientation = if (s[i - 1] == 'H') SplitPaneOrientation.Horizontal else SplitPaneOrientation.Vertical
                    val id = id()
                    expect('[')
                    val children = ArrayList<DockNode>()
                    val weights = ArrayList<Float>()
                    while (true) {
                        val start = i
                        while (i < s.length && s[i] != ':') i++
                        weights += number(s.substring(start, i))
                        expect(':')
                        children += node()
                        if (i < s.length && s[i] == ',') { i++; continue }
                        expect(']')
                        break
                    }
                    DockSplit(orientation, children, weights, id)
                }
                else -> throw IllegalArgumentException("node expected")
            }
        }
    }
}
