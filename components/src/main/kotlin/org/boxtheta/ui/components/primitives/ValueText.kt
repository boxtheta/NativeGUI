package org.boxtheta.ui.components.primitives

import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.ContextMenuRepresentation
import androidx.compose.foundation.ContextMenuState
import androidx.compose.foundation.LocalContextMenuRepresentation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

// The direction of values. A text of a component is set in the direction of the layout, which is right for words. In a
// right-to-left layout it turns a value round, though: `-12.1` becomes `12.1-`, `°C` becomes `C°`, `2026-12-26 14:02`
// becomes `14:02 2026-12-26`, and `/work/a.csv` becomes `work/a.csv/`, for the signs in them have no direction of
// their own and take the layout's. So what the library sets as a number, as code or as what a reader types takes the
// direction of its own first letter there, and without a letter it runs from left to right, as numbers do in any
// language. It still stands where the layout begins: at the right.
//
// In a left-to-right layout nothing of this applies: every text runs from left to right, a Hebrew value too.

/**
 * The direction in which [text] is read as a value in [layout]. In a right-to-left one: that of its first letter, left to
 * right when it has none (a number, a date), and also when it begins with a number that has a sign or is a path that
 * begins with a slash. With a Hebrew unit or name the sign would be behind the number, and the slash at the other end.
 */
internal fun valueDirection(text: String, layout: LayoutDirection): LayoutDirection {
    if (layout == LayoutDirection.Ltr || signedOrPath.containsMatchIn(text)) return LayoutDirection.Ltr
    var i = 0
    while (i < text.length) {
        val c = text.codePointAt(i)
        when (Character.getDirectionality(c)) {
            Character.DIRECTIONALITY_LEFT_TO_RIGHT -> return LayoutDirection.Ltr
            Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> return LayoutDirection.Rtl
        }
        i += Character.charCount(c)
    }
    return LayoutDirection.Ltr
}

/** The beginning of a number with a sign, or of a path from a root, a home or a folder. `BtText` has the same. */
private val signedOrPath = Regex("""^\s*(?:[-+\u2212\u00B1]\s?[.,]?\d|[~.]{0,2}[/\\])""")

/**
 * This style for a value that `BtText` draws: in the direction of the text ([valueDirection]), and at the start of
 * [layout], not of the text, where the text has more room than it needs. An alignment that the style has is kept, `End`
 * as the end of [layout]. In a left-to-right layout it is the style as it is.
 */
internal fun TextStyle.forValue(layout: LayoutDirection): TextStyle = inRtl(layout, TextDirection.ContentOrLtr)

/** [forValue] for the value [text], for what is not drawn by `BtText`: a field, an annotated text. */
internal fun TextStyle.forValue(text: String, layout: LayoutDirection): TextStyle =
    inRtl(layout, if (valueDirection(text, layout) == LayoutDirection.Ltr) TextDirection.Ltr else TextDirection.Rtl)

/**
 * This style for the words [text], for what is not drawn by `BtText`, which does the same: in a right-to-left layout they
 * read from the right, unless none of their letters does (a name in English, `-6 dB`).
 */
internal fun TextStyle.forWords(text: String, layout: LayoutDirection): TextStyle =
    if (hasRightToLeftLetter(text) || text.none(Char::isLetterOrDigit)) this else inRtl(layout, TextDirection.Ltr)

private fun TextStyle.inRtl(layout: LayoutDirection, direction: TextDirection): TextStyle {
    if (layout == LayoutDirection.Ltr) return this
    val align = when (textAlign) {
        TextAlign.Start, TextAlign.Unspecified -> TextAlign.Right
        TextAlign.End -> TextAlign.Left
        else -> textAlign
    }
    return copy(textDirection = direction, textAlign = align)
}

/**
 * Whether [text] has a letter that runs from right to left. A short text of the application without one (a hint, a
 * tooltip) is a value in a right-to-left layout, `0–5 V` or a path, or it is English: either reads from left to right.
 */
internal fun hasRightToLeftLetter(text: String): Boolean = text.codePoints().anyMatch {
    val d = Character.getDirectionality(it)
    d == Character.DIRECTIONALITY_RIGHT_TO_LEFT || d == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC
}

/** [forValue] in the current layout. */
@Composable
@ReadOnlyComposable
internal fun TextStyle.forValue(): TextStyle = forValue(LocalLayoutDirection.current)

/** [forValue] of [text] in the current layout. */
@Composable
@ReadOnlyComposable
internal fun TextStyle.forValue(text: String): TextStyle = forValue(text, LocalLayoutDirection.current)

/** [forWords] in the current layout. */
@Composable
@ReadOnlyComposable
internal fun TextStyle.forWords(text: String): TextStyle = forWords(text, LocalLayoutDirection.current)

/**
 * [content] laid out in [direction]. For a text field of a value, in the direction of its text: one that is longer than
 * the field then shows its beginning, not its end. What the field puts around its text belongs to the layout outside,
 * and goes back into that. So does the menu of a right click in the text (Cut, Copy, Paste): it opens to the side to
 * which the other menus open.
 */
@Composable
internal fun InDirection(direction: LayoutDirection, content: @Composable () -> Unit) {
    val layout = LocalLayoutDirection.current
    val menus = LocalContextMenuRepresentation.current
    val here = remember(menus, layout) { MenusInDirection(menus, layout) }
    CompositionLocalProvider(LocalLayoutDirection provides direction, LocalContextMenuRepresentation provides here, content = content)
}

private class MenusInDirection(private val menus: ContextMenuRepresentation, private val layout: LayoutDirection) : ContextMenuRepresentation {
    @Composable
    override fun Representation(state: ContextMenuState, items: () -> List<ContextMenuItem>) {
        CompositionLocalProvider(LocalLayoutDirection provides layout) { menus.Representation(state, items) }
    }
}

/**
 * How a Row sets a [value] and its [unit], two texts [gap] apart: in the order in which the two are read when they are
 * written in one line, so that 72 and °C are `72 °C` in a right-to-left layout too, and a Hebrew unit follows its
 * number to the left. Both together stand at [alignment], an absolute one.
 */
@Composable
@ReadOnlyComposable
internal fun valueAndUnit(value: String, unit: String?, gap: Dp, alignment: Alignment.Horizontal): Arrangement.Horizontal {
    val leftToRight = LocalLayoutDirection.current == LayoutDirection.Ltr || valueDirection(unit.orEmpty(), LayoutDirection.Rtl) == LayoutDirection.Ltr && valueDirection(value, LayoutDirection.Rtl) == LayoutDirection.Ltr
    return if (leftToRight) Arrangement.Absolute.spacedBy(gap, alignment) else Arrangement.spacedBy(gap, alignment)
}

/** The start of the current layout, for what takes an absolute alignment. */
@Composable
@ReadOnlyComposable
internal fun absoluteStart(): Alignment.Horizontal =
    if (LocalLayoutDirection.current == LayoutDirection.Rtl) AbsoluteAlignment.Right else AbsoluteAlignment.Left
