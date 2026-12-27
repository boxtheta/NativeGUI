package org.boxtheta.ui.theme

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection

/** CSS `currentColor`: the colour a component gives its content (Unspecified = `ink`). */
public val LocalBtContentColor: ProvidableCompositionLocal<Color> = compositionLocalOf { Color.Unspecified }

/** The text style a component gives its content (null = `body`). */
public val LocalBtTextStyle: ProvidableCompositionLocal<TextStyle?> = compositionLocalOf { null }

/** The current content colour: [LocalBtContentColor], or `ink` when none is set. */
@Composable
@ReadOnlyComposable
public fun btContentColor(): Color = LocalBtContentColor.current.takeOrElse { Bt.colors.ink }

/**
 * Text in a BoxTheta style; defaults to the surrounding [LocalBtTextStyle] and [LocalBtContentColor].
 *
 * It is set in the direction of the layout, unless [style] has a `textDirection`. In a right-to-left layout a text
 * with a Hebrew or Arabic letter reads from the right, whatever it begins with, and one without reads from the left, as
 * it is written: `-6 dB`, `.gitignore`, a name in English. Either stands where the layout begins.
 *
 * What runs the other way within a sentence is the application's to mark: a number with its sign or unit, a path, a
 * piece of code goes between U+2066 and U+2069. Without these marks `-40 °C` is shown as `C° 40-` there. For a text
 * that is a value and nothing else, and can have a Hebrew unit or name in it, give [style]
 * `TextDirection.ContentOrLtr`: it goes by the first letter, and a number with a sign and a path that begins with a
 * slash read from the left with any. What the components set as numbers and as code has it already.
 */
@Composable
public fun BtText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalBtTextStyle.current ?: Bt.type.body,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    softWrap: Boolean = true,
    overflow: TextOverflow = TextOverflow.Clip,
    textAlign: TextAlign = TextAlign.Unspecified,
) {
    val c = color.takeOrElse { style.color.takeOrElse { btContentColor() } }
    val set = style.merge(TextStyle(color = c, textAlign = textAlign))
    BasicText(
        text = text,
        modifier = modifier,
        style = if (LocalLayoutDirection.current == LayoutDirection.Rtl) set.inRightToLeftLayout(text) else set,
        maxLines = maxLines,
        softWrap = softWrap,
        overflow = overflow,
    )
}

/** The `label` style: always UPPERCASE, with the token's 0.08em tracking; `ink-muted` by default. */
@Composable
public fun BtLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Bt.colors.inkMuted,
    maxLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Ellipsis,
) {
    BtText(btUppercase("label", text), modifier, Bt.type.label, color, maxLines = maxLines, overflow = overflow)
}

/** [text] as the tokens.json style [styleName] sets it: upper-cased for the styles listed in the supplement. */
public fun btUppercase(styleName: String, text: String): String =
    if (styleName in BtTypography.uppercase) text.uppercase() else text

/** This style for [text] in a right-to-left layout, as [BtText] tells it. The components have the same rules in ValueText.kt. */
private fun TextStyle.inRightToLeftLayout(text: String): TextStyle {
    val leftToRight = when (textDirection) {
        TextDirection.Unspecified -> text.any(Char::isLetterOrDigit) && text.codePoints().noneMatch(::isRightToLeft)
        TextDirection.ContentOrLtr -> SIGNED_OR_PATH.containsMatchIn(text)
        else -> false
    }
    if (!leftToRight) return this
    // Start and End are those of the text: here they stay those of the layout.
    val align = when (textAlign) {
        TextAlign.Start, TextAlign.Unspecified -> TextAlign.Right
        TextAlign.End -> TextAlign.Left
        else -> textAlign
    }
    return copy(textDirection = TextDirection.Ltr, textAlign = align)
}

private fun isRightToLeft(codePoint: Int): Boolean = Character.getDirectionality(codePoint).let {
    it == Character.DIRECTIONALITY_RIGHT_TO_LEFT || it == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC
}

/** The beginning of a number with a sign, or of a path from a root, a home or a folder. */
private val SIGNED_OR_PATH = Regex("""^\s*(?:[-+\u2212\u00B1]\s?[.,]?\d|[~.]{0,2}[/\\])""")
