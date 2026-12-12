package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtContentColor
import org.boxtheta.ui.theme.LocalBtTextStyle

/**
 * Message tones (`index.d.ts` Tone), each shown with the [status]'s glyph and colours (bundle.js `GLYPH`):
 * `Info` is `signal`, the others their state colour.
 */
public enum class Tone(public val status: Status) {
    Info(Status.Info),
    Nominal(Status.Nominal),
    Caution(Status.Caution),
    Fault(Status.Fault),
}

/** Alert values bundle.css sets without a token. */
internal object AlertSpec {
    /** `.bt-alert-glyph { font-size: 12px; line-height: 22px }`. */
    val GlyphFontSize = 12.sp
    /** `.bt-alert-title { font-size: 14px; line-height: 22px; font-weight: 600 }`; `.bt-alert-body` 14 px / 22 px. */
    val TitleFontSize = 14.sp
    val LineHeight = 22.sp
    val TitleWeight = FontWeight(600)
}

/**
 * An inline message about system or task state (`.bt-alert`): the [tone]'s glyph, a mono [title] (what happened,
 * as a statement) and an optional body [content] (what to do next; text in it gets `body-sm` in `ink`), in a box
 * bordered and tinted in the tone's colours. A live region: `Fault` is announced at once (`role="alert"`), the
 * other tones politely (`role="status"`). The glyph is drawn for the eye and read as the tone's word.
 */
@Composable
public fun Alert(
    title: String,
    modifier: Modifier = Modifier,
    tone: Tone = Tone.Info,
    content: (@Composable () -> Unit)? = null,
) {
    val colors = tone.status.colors()
    val shape = RoundedCornerShape(BtRadius.radiusMd)
    val glyph = tone.status.glyph
    val glyphStyle = Bt.type.code.merge(TextStyle(fontSize = AlertSpec.GlyphFontSize, lineHeight = AlertSpec.LineHeight))
    val titleStyle = Bt.type.code.merge(
        TextStyle(fontSize = AlertSpec.TitleFontSize, lineHeight = AlertSpec.LineHeight, fontWeight = AlertSpec.TitleWeight),
    )
    Row(
        modifier
            .btProbe("bt-alert")
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(colors.soft, shape)
            .border(BtStroke.strokeHairline, colors.ink, shape) // border: 1px solid currentColor
            .semantics(mergeDescendants = true) {
                // role="alert" (assertive) for a fault, role="status" (polite) otherwise.
                liveRegion = if (tone == Tone.Fault) LiveRegionMode.Assertive else LiveRegionMode.Polite
            }
            .padding(horizontal = BtSpace.space4 + BtStroke.strokeHairline, vertical = BtSpace.space3 + BtStroke.strokeHairline),
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space3),
    ) {
        // Grid row stretch: the glyph's box is as tall as the text column, its 22 px line at the top.
        BtText(
            glyph,
            Modifier
                .btProbe("bt-alert-glyph")
                .fillMaxHeight()
                .btCssTextWidth(glyph, glyphStyle)
                .clearAndSetSemantics { contentDescription = tone.status.word },
            style = glyphStyle,
            color = colors.ink,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
        )
        Column(Modifier.weight(1f)) {
            BtText(title, Modifier.btProbe("bt-alert-title").fillMaxWidth(), style = titleStyle, color = colors.ink)
            if (content != null) {
                Box(Modifier.btProbe("bt-alert-body").fillMaxWidth()) {
                    CompositionLocalProvider(LocalBtTextStyle provides Bt.type.bodySm, LocalBtContentColor provides Bt.colors.ink) { content() }
                }
            }
        }
    }
}

/** An alert with a plain-text [body]; otherwise as the content overload. */
@Composable
public fun Alert(title: String, body: String, modifier: Modifier = Modifier, tone: Tone = Tone.Info) {
    Alert(title, modifier, tone) { BtText(body) }
}
