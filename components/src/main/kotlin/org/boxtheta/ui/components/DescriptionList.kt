package org.boxtheta.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.forValue
import org.boxtheta.ui.components.primitives.startEdgeInWindow
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.btFocusRing
import org.boxtheta.ui.theme.btUppercase
import java.awt.datatransfer.StringSelection
import kotlin.math.max
import kotlin.math.roundToInt

/** DescriptionList layouts (`index.d.ts` DescriptionListProps.layout). */
public enum class DescriptionListLayout {
    /** Term beside value (the default). */
    Rows,

    /** Term above value, for narrow panels. */
    Stacked,
}

/**
 * One fact: [term] and its [description]; [mono] sets the description in the code face with tabular figures
 * (identifiers, numbers, paths) and in the direction of its first letter, from left to right when it has none, so that
 * `-12.1` and `/work/a.csv` read as they are written in a right-to-left layout too. [id] is the stable identity of the
 * row (defaults to its position).
 *
 * [copyText] is what copying the row puts on the clipboard, in a list whose rows can be copied
 * (`DescriptionList(copyable = true)`): null, the default, for the [description] as it is shown, or another text where
 * that is not what a reader wants to paste (`1048576` for "1 MiB", a whole path for a shortened one). An empty text
 * says that the row has nothing to copy (a value that is still being read, "none"), as an empty [description] does.
 */
@Immutable
public data class DescriptionItem(
    val term: String,
    val description: String,
    val mono: Boolean = false,
    val id: String? = null,
    val copyText: String? = null,
)

/** DescriptionList values bundle.css sets without a token. */
internal object DescriptionListSpec {
    /** `.bt-dl { font-size: 14px; line-height: 20px }` and `.bt-dl dt { line-height: 20px }`. */
    val LineHeight = 20.sp

    /** `.bt-dl-row { grid-template-columns: minmax(120px, 30%) 1fr }`. */
    val TermMinWidth = 120.dp
    const val TERM_FRACTION = 0.3f

    /** The action of a row that can be copied: its context menu's item, and what assistive technology is offered. */
    val COPY: String get() = Texts.controls.descriptionList.copy

    /** The shortcut of [COPY]: ⌘C on macOS, Ctrl+C elsewhere. */
    val CopyShortcut = MenuShortcut(Key.C)
}

/**
 * Facts about one thing, as name and value pairs (a native `dl`): terms in the label style, values in the reading
 * face (or the code face with `mono`). An `ink` rule on top, `line` rules under every row, square. [layout] Rows
 * puts the term in a column of max(120px, 30%) beside the value; Stacked puts it above. Each row reads as
 * "term: description". Fills the width it is given. For several objects use DataTable; for one figure, Readout.
 *
 * The list is static, as the design system's is: it takes no focus and no input. With [copyable] (library extension)
 * its rows can be reached by keyboard and copied. It draws the same until a row has the focus, and then:
 * - The list is one Tab stop, on the row that had the focus last (at first the first row). ↑/↓ go to the row above or
 *   below, Home/End to the first or last, and the row is scrolled into view; the ends do not wrap. That is so in both
 *   layouts, since each has its rows under one another and a term and its value are one row; ←/→ are left to the
 *   parent. Lists beside one another are a Tab stop each. A row with a [DescriptionItem.id] keeps the focus when
 *   others come or go above it; when the row itself goes, nothing has the focus, as with any element that goes.
 * - A click gives a row the focus. The focused row has the focus ring, after a click too, since it is the row that the
 *   keys copy.
 * - Ctrl+C (⌘C on macOS) copies the focused row's value: [DescriptionItem.copyText], or else the description.
 * - The secondary button on a row, or the context-menu key or Shift+F10 on the focused one, opens a [ContextMenu] with
 *   Copy, at the pointer or under the row.
 * - Assistive technology reads the row as before, its place in the list, and offers the action "Copy".
 * - A row with nothing to copy (an empty text) is reached and read as the others are. It has no menu and no action, and
 *   Ctrl+C, the menu keys and the secondary button are left to the parent on it.
 *
 * [onCopied] is called with the item once its text is on the clipboard, and not when the clipboard refuses it: the list
 * shows nothing of it itself, so say it where the application says such things (a [StatusBar], a toast).
 */
@Composable
public fun DescriptionList(
    items: List<DescriptionItem>,
    modifier: Modifier = Modifier,
    layout: DescriptionListLayout = DescriptionListLayout.Rows,
    copyable: Boolean = false,
    onCopied: ((DescriptionItem) -> Unit)? = null,
) {
    val termStyle = Bt.type.label.merge(TextStyle(lineHeight = DescriptionListSpec.LineHeight))
    val textStyle = Bt.type.bodySm.merge(TextStyle(lineHeight = DescriptionListSpec.LineHeight))
    // `.bt-dl-mono { font-family: var(--font-mono); font-size: 13px; font-variant-numeric: tabular-nums }`
    val monoStyle = Bt.type.code.merge(TextStyle(lineHeight = DescriptionListSpec.LineHeight, fontFeatureSettings = "tnum")).forValue()
    val top = Bt.colors.ink
    val rule = Bt.colors.line
    val keys = items.rowKeys() // each time: a list that is Compose state is the same one with other items
    val copying = if (copyable) rememberDescriptionCopying(keys, onCopied) else null
    val group = if (copying == null) Modifier else {
        Modifier
            .semantics { collectionInfo = CollectionInfo(rowCount = items.size, columnCount = 1) }
            .onKeyEvent(copying::onKey)
    }
    Column(modifier.fillMaxWidth().btProbe("bt-dl").then(group)) {
        items.forEachIndexed { i, item ->
            key(keys[i]) {
                DescriptionRow(
                    item,
                    if (copying == null) Modifier else Modifier.copyableRow(copying, item, keys[i]),
                    position = if (copying == null) null else i,
                    onCopy = if (copying != null && item.canCopy) ({ copying.copy(item) }) else null,
                    first = i == 0,
                    stacked = layout == DescriptionListLayout.Stacked,
                    termStyle = termStyle,
                    valueStyle = if (item.mono) monoStyle else textStyle,
                    topColor = top,
                    ruleColor = rule,
                )
            }
        }
    }
    copying?.menu?.let { menu ->
        val copy = MenuItem.Action(
            "copy", DescriptionListSpec.COPY, DescriptionListSpec.CopyShortcut.label(),
            onSelect = { copying.copy(menu.item) },
        )
        // Its name is the term. The row under it keeps the window's focus, and with it the ring.
        ContextMenu(listOf(copy), menu.at, onClose = { copying.menu = null }, label = menu.item.term)
    }
}

/** What copying the row puts on the clipboard; empty for nothing. */
private val DescriptionItem.copied: String get() = copyText ?: description
private val DescriptionItem.canCopy: Boolean get() = copied.isNotEmpty()

/**
 * What identifies each row: its item's id, or without one its place. Ids are to be different; of several items with the same
 * one, those after the first have their number with it, so that each is a row of its own for the keys and the focus.
 */
private fun List<DescriptionItem>.rowKeys(): List<Any> {
    val seen = HashMap<String, Int>()
    return mapIndexed { i, item ->
        val id = item.id ?: return@mapIndexed i
        val nth = seen.merge(id, 1, Int::plus)!!
        if (nth == 1) id else id to nth
    }
}

/** The menu that is open on the row of [item], [at] a place in the window. */
private class DescriptionMenu(val item: DescriptionItem, val at: DpOffset)

/**
 * What the rows of a copyable [DescriptionList] share: which of them has the list's Tab stop, the open menu, and
 * [copy]. The Tab stop is a row's key and not its place (as `RovingFocusState` has it), so that a row keeps the focus
 * when others come or go above it: with places it would for a moment be another row's, and the focus would be lost.
 */
@Stable
private class DescriptionCopying(val copy: (DescriptionItem) -> Unit) {
    /** The keys of the rows, in order. */
    var keys: List<Any> by mutableStateOf(emptyList())
    val requesters = HashMap<Any, FocusRequester>()
    var menu: DescriptionMenu? by mutableStateOf(null)

    /** The row that had the focus last, which may be gone. */
    var last: Any? by mutableStateOf(null)

    /** The one row that Tab goes to: the [last] one, or without it the first. */
    val tabStop: Any? get() = last?.takeIf { it in keys } ?: keys.firstOrNull()

    fun focus(key: Any) {
        last = key
        runCatching { requesters[key]?.requestFocus() }
    }

    /** ↑/↓, Home and End, which stop at the ends. */
    fun onKey(e: KeyEvent): Boolean {
        if (e.type != KeyEventType.KeyDown || e.isCtrlPressed || e.isMetaPressed || e.isAltPressed) return false
        val at = keys.indexOf(tabStop)
        val to = when (e.key) {
            Key.DirectionDown -> at + 1
            Key.DirectionUp -> at - 1
            Key.MoveHome -> 0
            Key.MoveEnd -> keys.lastIndex
            else -> return false
        }
        keys.getOrNull(to)?.let(::focus)
        return true
    }
}

@OptIn(ExperimentalComposeUiApi::class) // ClipEntry(Transferable) on desktop
@Composable
private fun rememberDescriptionCopying(
    keys: List<Any>,
    onCopied: ((DescriptionItem) -> Unit)?,
): DescriptionCopying {
    val clipboard by rememberUpdatedState(LocalClipboard.current)
    val told by rememberUpdatedState(onCopied)
    val scope = rememberCoroutineScope()
    val copying = remember(scope) {
        DescriptionCopying { item ->
            scope.launch {
                val ok = runCatching { clipboard.setClipEntry(ClipEntry(StringSelection(item.copied))) }.isSuccess
                if (ok) told?.invoke(item)
            }
        }
    }
    if (keys != copying.keys) copying.keys = keys
    return copying
}

/** Makes the row [key] of [item] one that can have the focus and be copied. */
@Composable
private fun Modifier.copyableRow(copying: DescriptionCopying, item: DescriptionItem, key: Any): Modifier {
    val requester = remember { FocusRequester() }
    DisposableEffect(copying, key, requester) {
        copying.requesters[key] = requester
        onDispose { if (copying.requesters[key] === requester) copying.requesters.remove(key) }
    }
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val density = LocalDensity.current
    val layout = LocalLayoutDirection.current
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    fun openMenu(at: Offset) {
        copying.menu = DescriptionMenu(item, with(density) { DpOffset(at.x.toDp(), at.y.toDp()) })
    }
    fun onKey(e: KeyEvent): Boolean {
        if (e.type != KeyEventType.KeyDown || !item.canCopy) return false
        if (DescriptionListSpec.CopyShortcut.matches(e)) {
            copying.copy(item)
            return true
        }
        if (e.isCtrlPressed || e.isMetaPressed || e.isAltPressed) return false
        if (e.key != Key.Menu && (e.key != Key.F10 || !e.isShiftPressed)) return false
        val row = place[0]?.takeIf { it.isAttached } ?: return false
        openMenu(row.startEdgeInWindow(row.size.height.toFloat(), layout))
        return true
    }
    return this
        .btFocusRing(focused, BtRadius.radius0, keyboardOnly = false)
        .onGloballyPositioned { place[0] = it }
        .then(
            if (item.canCopy) Modifier.secondaryPress { at ->
                copying.focus(key)
                openMenu(at)
            } else Modifier,
        )
        .pointerInput(copying, key) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                val buttons = currentEvent.buttons
                if (!buttons.isSecondaryPressed && !buttons.isTertiaryPressed) copying.focus(key)
            }
        }
        .onKeyEvent(::onKey)
        .focusRequester(requester)
        .focusProperties { canFocus = copying.tabStop == key }
        .onFocusChanged { if (it.isFocused) copying.last = key }
        .focusable(interactionSource = source)
}

/**
 * `.bt-dl-row`: `padding: space-2 0`, a `line` rule below (and an `ink` rule above the first row); the term
 * column is max(120px, 30% of the row) with a `space-4` gap, or, stacked, the term above the value with no gap.
 * [position] is the row's place in a list whose rows can be reached, and [onCopy] copies it if it can be copied.
 */
@Composable
private fun DescriptionRow(
    item: DescriptionItem,
    modifier: Modifier,
    position: Int?,
    onCopy: (() -> Unit)?,
    first: Boolean,
    stacked: Boolean,
    termStyle: TextStyle,
    valueStyle: TextStyle,
    topColor: Color,
    ruleColor: Color,
) {
    Layout(
        content = {
            BtText(btUppercase("label", item.term), style = termStyle, color = Bt.colors.inkMuted)
            BtText(
                item.description,
                if (item.mono) Modifier.btProbe("bt-dl-mono") else Modifier,
                style = valueStyle,
                color = Bt.colors.ink,
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .btProbe("bt-dl-row")
            .then(modifier)
            // `dt` and `dd` read as one line, "term: description" (the term as written, not upper-cased).
            .clearAndSetSemantics {
                text = AnnotatedString("${item.term}: ${item.description}")
                if (position != null) {
                    collectionItemInfo = CollectionItemInfo(position, rowSpan = 1, columnIndex = 0, columnSpan = 1)
                }
                if (onCopy != null) {
                    customActions = listOf(CustomAccessibilityAction(DescriptionListSpec.COPY) { onCopy(); true })
                }
            }
            .drawBehind {
                val hair = BtStroke.strokeHairline.toPx()
                if (first) drawRect(topColor, Offset.Zero, Size(size.width, hair))
                drawRect(ruleColor, Offset(0f, size.height - hair), Size(size.width, hair))
            },
    ) { measurables, constraints ->
        // With no width limit (an intrinsic-width query, a popover sizing to its content) the row takes the
        // width at which neither column wraps.
        val w = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            val termN = measurables[0].maxIntrinsicWidth(Constraints.Infinity)
            val valueN = measurables[1].maxIntrinsicWidth(Constraints.Infinity)
            if (stacked) {
                max(termN, valueN)
            } else {
                val f = DescriptionListSpec.TERM_FRACTION
                val termW = max(DescriptionListSpec.TermMinWidth.toPx(), termN.toFloat())
                val gap = BtSpace.space4.toPx()
                kotlin.math.ceil(max(termW / f, max(termW + gap + valueN, (valueN + gap) / (1 - f)))).toInt()
            }
        }
        val hair = BtStroke.strokeHairline.roundToPx()
        val pad = BtSpace.space2.roundToPx()
        val topBorder = if (first) hair else 0
        val termP: Placeable
        val valueP: Placeable
        val valueX: Int
        val valueY: Int
        if (stacked) {
            termP = measurables[0].measure(Constraints(minWidth = w, maxWidth = w))
            valueP = measurables[1].measure(Constraints(minWidth = w, maxWidth = w))
            valueX = 0
            valueY = termP.height
        } else {
            val termW = max(DescriptionListSpec.TermMinWidth.toPx(), w * DescriptionListSpec.TERM_FRACTION).roundToInt().coerceAtMost(w)
            val gap = BtSpace.space4.roundToPx()
            val valueW = (w - termW - gap).coerceAtLeast(0)
            termP = measurables[0].measure(Constraints(minWidth = termW, maxWidth = termW))
            valueP = measurables[1].measure(Constraints(minWidth = valueW, maxWidth = valueW))
            valueX = termW + gap
            valueY = 0
        }
        val contentH = if (stacked) termP.height + valueP.height else max(termP.height, valueP.height)
        val h = topBorder + pad + contentH + pad + hair
        layout(w, h) {
            termP.placeRelative(0, topBorder + pad)
            valueP.placeRelative(valueX, topBorder + pad + valueY)
        }
    }
}
