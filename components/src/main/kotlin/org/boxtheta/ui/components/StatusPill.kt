package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.components.primitives.Glyph
import org.boxtheta.ui.components.primitives.btCssBaseline
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.components.primitives.rememberBtCssStrut
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText

/** A system or document state (`index.d.ts` Status): each has a glyph and a default word (bundle.js `GLYPH`, `WORD`). */
public enum class Status(public val glyph: String, private val said: () -> String) {
    Nominal(BtGlyphs.NOMINAL, { Texts.gauge.status.nominal }),
    Caution(BtGlyphs.CAUTION, { Texts.gauge.status.caution }),
    Fault(BtGlyphs.FAULT, { Texts.gauge.status.fault }),
    Standby(BtGlyphs.STANDBY, { Texts.gauge.status.standby }),
    Info(BtGlyphs.NOMINAL, { Texts.gauge.status.info });

    /** The default word of this state, in the language of the program. */
    public val word: String get() = said()
}

/**
 * The colours of one [Status], the single status-to-colour table of the library: [ink] is the text and border
 * colour of a pill (`.bt-pill-*` color), [soft] its ground (`.bt-pill-*` background), [mark] the colour of
 * marks such as a gauge band or zone (`.bt-gauge-*` / `.bt-gauge-zone-*`, where standby is `ink-faint`).
 */
@Immutable
public class StatusColors(public val ink: Color, public val soft: Color, public val mark: Color)

/** The colours of this status in the current theme (see [StatusColors]). */
@Composable
@ReadOnlyComposable
public fun Status.colors(): StatusColors {
    val c = Bt.colors
    return when (this) {
        Status.Nominal -> StatusColors(c.nominal, c.nominalSoft, c.nominal)
        Status.Caution -> StatusColors(c.caution, c.cautionSoft, c.caution)
        Status.Fault -> StatusColors(c.fault, c.faultSoft, c.fault)
        Status.Standby -> StatusColors(c.inkMuted, Color.Transparent, c.inkFaint)
        Status.Info -> StatusColors(c.signal, c.signalSoft, c.signal)
    }
}

/** StatusPill values bundle.css sets without a token. */
internal object PillSpec {
    /** `.bt-pill { height: 22px }`, content-box: the 1px border is added on top, 24px outer. */
    val Height = 22.dp
    /** `.bt-pill { padding: 0 10px 0 8px }`. */
    val PaddingStart = 8.dp
    val PaddingEnd = 10.dp
    /** `.bt-pill { gap: 6px }`. */
    val Gap = 6.dp
    /** `.bt-pill { font-size: 11px; font-weight: 600; letter-spacing: .08em }`. */
    val FontSize = 11.sp
    val Weight = FontWeight(600)
    const val TRACKING_EM = 0.08f
    /** `.bt-pill-glyph { font-size: 9px; line-height: 1 }`. */
    val GlyphSize = 9.sp
}

/**
 * A pill showing a system or document [state]: its glyph and a word, in the stadium shape reserved for this
 * component. [text] overrides the default word ("Online", "Degraded"); it is set in uppercase. Glyph and word
 * are always shown, so colour never carries the state alone.
 */
@Composable
public fun StatusPill(state: Status = Status.Nominal, modifier: Modifier = Modifier, text: String? = null) {
    val colors = state.colors()
    val word = text ?: state.word
    val shape = RoundedCornerShape(BtRadius.radiusPill)
    // letter-spacing is an em of the pill's 11px, inherited as an absolute length by the 9px glyph too.
    val tracking = (PillSpec.FontSize.value * PillSpec.TRACKING_EM).dp
    val style = Bt.type.label.merge(
        TextStyle(fontSize = PillSpec.FontSize, fontWeight = PillSpec.Weight, letterSpacing = PillSpec.TRACKING_EM.em),
    )
    // The pill's CSS baseline (`vertical-align: baseline` in a line of text, e.g. a table cell): an inline-flex
    // box takes its first item's, the glyph's line (9 px, `line-height: 1`) centred in the 22 px content box.
    val glyphStrut = rememberBtCssStrut(Bt.type.code.merge(TextStyle(fontSize = PillSpec.GlyphSize, lineHeight = PillSpec.GlyphSize)))
    val baseline = BtStroke.strokeHairline + (PillSpec.Height - glyphStrut.lineHeight.dp) / 2 + glyphStrut.above.dp
    Row(
        modifier
            .btProbe("bt-pill")
            .btCssBaseline(baseline)
            .height(PillSpec.Height + BtStroke.strokeHairline * 2)
            .background(colors.soft, shape)
            .border(BtStroke.strokeHairline, colors.ink, shape)
            // The accessible text is the word as written (CSS text-transform leaves it unchanged); the glyph is aria-hidden.
            .clearAndSetSemantics { this.text = AnnotatedString(word) }
            .padding(start = PillSpec.PaddingStart + BtStroke.strokeHairline, end = PillSpec.PaddingEnd + BtStroke.strokeHairline),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PillSpec.Gap),
    ) {
        // The glyph's box carries the inherited tracking after it: 5.4 + 0.88 px.
        val glyphStyle = Bt.type.code.merge(TextStyle(fontSize = PillSpec.GlyphSize, letterSpacing = tracking.value.sp))
        Glyph(state.glyph, Modifier.btProbe("bt-pill-glyph").btCssTextWidth(state.glyph, glyphStyle), fontSize = PillSpec.GlyphSize, color = colors.ink)
        val upper = word.uppercase()
        BtText(upper, Modifier.btCssTextWidth(upper, style), style = style, color = colors.ink, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
    }
}
