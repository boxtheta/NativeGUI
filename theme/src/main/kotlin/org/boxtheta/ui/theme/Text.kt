package org.boxtheta.ui.theme

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow

/** CSS `currentColor`: the colour a component gives its content (Unspecified = `ink`). */
public val LocalBtContentColor: ProvidableCompositionLocal<Color> = compositionLocalOf { Color.Unspecified }

/** The text style a component gives its content (null = `body`). */
public val LocalBtTextStyle: ProvidableCompositionLocal<TextStyle?> = compositionLocalOf { null }

/** The current content colour: [LocalBtContentColor], or `ink` when none is set. */
@Composable
@ReadOnlyComposable
public fun btContentColor(): Color = LocalBtContentColor.current.takeOrElse { Bt.colors.ink }

/** Text in a BoxTheta style; defaults to the surrounding [LocalBtTextStyle] and [LocalBtContentColor]. */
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
    BasicText(
        text = text,
        modifier = modifier,
        style = style.merge(TextStyle(color = c, textAlign = textAlign)),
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
