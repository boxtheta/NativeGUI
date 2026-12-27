package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.absoluteStart
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.forValue
import org.boxtheta.ui.components.primitives.valueAndUnit
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtContentColor
import org.boxtheta.ui.theme.LocalBtTextStyle

/** Kbd values bundle.css sets without a token. */
internal object KbdSpec {
    /** `.bt-kbd { font-size: 11px; line-height: 16px }` and `.bt-kbd-plus { font-size: 11px }`. */
    val FontSize = 11.sp
    val LineHeight = 16.sp
    /** `.bt-kbd { padding: 0 5px }`. */
    val PaddingX = 5.dp
    /** `.bt-kbd { border-bottom-width: 2px }` (the other sides are 1px). */
    val BottomBorder = 2.dp
    /** `.bt-kbd-seq { gap: 3px }`. */
    val Gap = 3.dp
    const val PLUS = "+"
}

/**
 * One key as the reader would press it ("Enter", "Esc", "F2", "↑"), in the system's key style: mono 11 px,
 * `line` border with a heavier bottom edge, `ink-muted` on `surface`.
 */
@Composable
public fun Kbd(key: String, modifier: Modifier = Modifier) {
    Kbd(listOf(key), modifier)
}

/**
 * A combination of [keys] ("Shift", "Esc"), each drawn as a key and joined by `+` signs that are drawn but not
 * read out. The `+` takes the surrounding text's line height, as it inherits it in CSS.
 */
@Composable
public fun Kbd(keys: List<String>, modifier: Modifier = Modifier) {
    KbdSequence(keys.size, keys.joinToString(KbdSpec.PLUS), modifier) { i ->
        val style = LocalBtTextStyle.current!!
        BtText(keys[i], Modifier.btCssTextWidth(keys[i], style), maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
    }
}

/** One key with custom [content] (text gets the key's style and colour through `LocalBtTextStyle` / `LocalBtContentColor`). */
@Composable
public fun Kbd(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    KbdSequence(1, "", modifier) { content() }
}

/**
 * [count] keys in the order in which [text], the combination in letters, is read: `Ctrl+S` from left to right in any
 * layout.
 */
@Composable
private fun KbdSequence(count: Int, text: String, modifier: Modifier, key: @Composable (Int) -> Unit) {
    val ambient = LocalBtTextStyle.current ?: Bt.type.body
    val plusStyle = Bt.type.code.merge(TextStyle(fontSize = KbdSpec.FontSize, lineHeight = ambient.lineHeight))
    Row(
        modifier.btProbe("bt-kbd-seq").semantics(mergeDescendants = true) { },
        horizontalArrangement = valueAndUnit(text, null, KbdSpec.Gap, absoluteStart()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until count) {
            if (i > 0) {
                BtText(
                    KbdSpec.PLUS,
                    Modifier.btProbe("bt-kbd-plus").btCssTextWidth(KbdSpec.PLUS, plusStyle).clearAndSetSemantics { },
                    style = plusStyle,
                    color = Bt.colors.inkFaint,
                    maxLines = 1,
                )
            }
            KeyCap { key(i) }
        }
    }
}

/** `.bt-kbd`: the key cap. Borders 1px (bottom 2px) in `line`, `radius-sm` outside, ground `surface`. */
@Composable
private fun KeyCap(content: @Composable () -> Unit) {
    val line = Bt.colors.line
    val ground = Bt.colors.surface
    val hair = BtStroke.strokeHairline
    Box(
        Modifier
            .btProbe("bt-kbd")
            .drawBehind {
                val r = BtRadius.radiusSm.toPx()
                val b = hair.toPx()
                val bb = KbdSpec.BottomBorder.toPx()
                drawRoundRect(line, cornerRadius = CornerRadius(r))
                // CSS inner radius = outer radius − border width per side (0 at the 2px bottom edge).
                val inner = RoundRect(
                    left = b, top = b, right = size.width - b, bottom = size.height - bb,
                    topLeftCornerRadius = CornerRadius(r - b),
                    topRightCornerRadius = CornerRadius(r - b),
                    bottomRightCornerRadius = CornerRadius((r - b).coerceAtLeast(0f), (r - bb).coerceAtLeast(0f)),
                    bottomLeftCornerRadius = CornerRadius((r - b).coerceAtLeast(0f), (r - bb).coerceAtLeast(0f)),
                )
                drawPath(Path().apply { addRoundRect(inner) }, ground)
            }
            .padding(start = KbdSpec.PaddingX + hair, end = KbdSpec.PaddingX + hair, top = hair, bottom = KbdSpec.BottomBorder),
    ) {
        CompositionLocalProvider(
            LocalBtTextStyle provides Bt.type.code.merge(TextStyle(fontSize = KbdSpec.FontSize, lineHeight = KbdSpec.LineHeight)).forValue(),
            LocalBtContentColor provides Bt.colors.inkMuted,
        ) { content() }
    }
}
