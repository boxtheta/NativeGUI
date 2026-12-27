package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.forValue
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtContentColor
import org.boxtheta.ui.theme.LocalBtTextStyle

/** Badge tones (`index.d.ts` BadgeProps.tone). */
public enum class BadgeTone { Neutral, Signal }

/** Badge values bundle.css sets without a token. */
internal object BadgeSpec {
    /** `.bt-badge { height: 18px; min-width: 18px; box-sizing: border-box }` (no border). */
    val Size = 18.dp
    /** `.bt-badge { padding: 0 5px }`. */
    val PaddingX = 5.dp
    /** `.bt-badge { font-size: 11px; font-weight: 500; line-height: 1; font-variant-numeric: tabular-nums }`. */
    val FontSize = 11.sp
    val Weight = FontWeight(500)
}

/**
 * A count or short marker ([text], e.g. "14", "99+") attached to something else, as a small square chip in mono
 * tabular figures. [tone] `Signal` is for the one count the reader should act on. [label] adds words for
 * assistive technology only ("pending changes"); give it whenever the badge is not next to the word it counts.
 */
@Composable
public fun Badge(text: String, modifier: Modifier = Modifier, tone: BadgeTone = BadgeTone.Neutral, label: String? = null) {
    Badge(modifier, tone, label) {
        BtText(text, Modifier.btCssTextWidth(text, LocalBtTextStyle.current!!), maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
    }
}

/** A badge with custom [content]; text in it gets the badge's style and colour. Otherwise as the text overload. */
@Composable
public fun Badge(modifier: Modifier = Modifier, tone: BadgeTone = BadgeTone.Neutral, label: String? = null, content: @Composable () -> Unit) {
    val c = Bt.colors
    val ground = if (tone == BadgeTone.Signal) c.signalSoft else c.surfaceSunken
    val ink = if (tone == BadgeTone.Signal) c.signal else c.inkMuted
    val style = Bt.type.data.merge(TextStyle(fontSize = BadgeSpec.FontSize, lineHeight = BadgeSpec.FontSize, fontWeight = BadgeSpec.Weight)).forValue()
    Box(
        modifier
            .btProbe("bt-badge")
            .height(BadgeSpec.Size)
            .defaultMinSize(minWidth = BadgeSpec.Size)
            .background(ground, RoundedCornerShape(BtRadius.radiusSm))
            .semantics(mergeDescendants = true) { }
            .padding(horizontal = BadgeSpec.PaddingX),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalBtTextStyle provides style, LocalBtContentColor provides ink) { content() }
        // `.bt-vh`: the label is read after the count but not shown.
        if (label != null) Spacer(Modifier.semantics { text = AnnotatedString(label) })
    }
}
