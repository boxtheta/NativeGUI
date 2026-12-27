package org.boxtheta.ui.components.primitives

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ParentDataModifierNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSize
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.animateBtColor
import org.boxtheta.ui.theme.btFocusRing
import org.boxtheta.ui.theme.btUppercase
import kotlin.math.max
import kotlin.math.min

/** Field geometry that has no token (bundle.css `.bt-field*`). */
internal object FieldSpec {
    val Gap = 6.dp // .bt-field { gap: 6px }
    val MaxWidth = 320.dp // .bt-field { max-width: 320px }
    val DescFontSize = 13.sp // .bt-field-desc { font-size: 13px }
    val DescLineHeight = 18.sp // .bt-field-desc { line-height: 18px }
    val UnitFontSize = 13.sp // .bt-field-unit { font-size: 13px }
    val UnitLineHeight = 34.dp // .bt-field-unit { line-height: 34px } (the box's 36px minus its two borders)
    const val ERROR_PREFIX = "■ " // bundle.js FieldShell: '■ ' + error

    /**
     * The ■ of the error prefix. Public Sans has no U+25A0, so the reference browser took it from a fallback
     * font: a 9.5px square from 1.2px above the baseline, starting 0.9px into an 11.3px advance, in 13px text.
     * A ■ from a font would also bring that font's ascent and descent and grow the 18px line, so it is drawn
     * as an inline square of those dimensions (the text still reads "■ ").
     */
    val ErrorMarkSize = 9.5.dp
    val ErrorMarkAdvance = 11.3.sp
    val ErrorMarkRaise = 1.2.dp
    val ErrorMarkInset = 0.9.dp
}

/**
 * The `max-width` of a [FieldFrame] (`.bt-field { max-width: 320px }`), the default `maxWidth` of every field
 * (TextField, SearchField, NumberField, Select, Combobox, Textarea). `Dp.Unspecified` (or `Dp.Infinity`) means no
 * cap: the field is as wide as its parent and its own modifier allow. A Toolbar provides `Dp.Unspecified`
 * (`.bt-toolbar .bt-field { max-width: none }`); provide it yourself to lift the cap for a whole subtree, such as a
 * dialog's form, or pass `maxWidth` to one field.
 */
public val LocalFieldMaxWidth: ProvidableCompositionLocal<Dp> = staticCompositionLocalOf { FieldSpec.MaxWidth }

/**
 * The top of a field's box ([FieldBox]) in the field ([FieldFrame]): below the label and its gap. A Toolbar reads
 * it to line a labelled field's box up with buttons (its control band) and to centre short controls on it.
 *
 * Read it only from a child that has it ([hasFieldBox]): querying an alignment line that no element of a child
 * provides, right after the child was remeasured or asked to lay out again, makes Compose (1.13) lay out the child's
 * children inside the query and mark the child laid out, without re-running the placement of the child's own
 * modifiers; the parent's placement then only moves the child, so its padding offsets and graphics layer (alpha)
 * keep their previous values (a Toolbar button's label at the old density's padding, a re-enabled button still
 * dimmed). A query that finds the line re-places the modifiers on its way back and is safe.
 */
internal val FieldBoxTop: HorizontalAlignmentLine = HorizontalAlignmentLine(::min)

/** The bottom of a field's box ([FieldBox]) in the field: above its hint and error. Provided with [FieldBoxTop]. */
internal val FieldBoxBottom: HorizontalAlignmentLine = HorizontalAlignmentLine(::max)

/** Provides [FieldBoxTop] at this element's top and [FieldBoxBottom] at its bottom (layout and drawing unchanged). */
private fun Modifier.fieldBoxTop(): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(constraints)
    layout(p.width, p.height, mapOf(FieldBoxTop to 0, FieldBoxBottom to p.height)) { p.place(0, 0) }
}

/** How many [FieldBox]es a [FieldFrame] holds (set by composition, read by a parent's measurement). */
internal class FieldBoxPresence {
    var boxes: Int = 0
}

/** The [FieldBoxPresence] of the enclosing [FieldFrame], which a [FieldBox] reports itself to. */
private val LocalFieldBoxPresence = staticCompositionLocalOf<FieldBoxPresence?> { null }

/**
 * Parent data that carries a field's [FieldBoxPresence] to the field's parent. A parent with its own parent-data
 * class (Toolbar) implements it, so the field's mark and the parent's modifiers (`weight`, `align`) share one object.
 */
internal interface FieldBoxCarrier {
    var fieldBox: FieldBoxPresence?
}

private class FieldBoxParentData(override var fieldBox: FieldBoxPresence?) : FieldBoxCarrier

private class FieldBoxMarkElement(val presence: FieldBoxPresence) : ModifierNodeElement<FieldBoxMarkNode>() {
    override fun create() = FieldBoxMarkNode(presence)
    override fun update(node: FieldBoxMarkNode) { node.presence = presence }
    override fun equals(other: Any?) = other is FieldBoxMarkElement && other.presence === presence
    override fun hashCode() = presence.hashCode()
}

private class FieldBoxMarkNode(var presence: FieldBoxPresence) : Modifier.Node(), ParentDataModifierNode {
    override fun Density.modifyParentData(parentData: Any?): Any =
        (parentData as? FieldBoxCarrier)?.also { it.fieldBox = presence } ?: FieldBoxParentData(presence)
}

/** Whether this child is a field ([FieldFrame], as its parent's direct child) holding a [FieldBox]: [FieldBoxTop] can be read from it. */
internal fun hasFieldBox(parentData: Any?): Boolean = ((parentData as? FieldBoxCarrier)?.fieldBox?.boxes ?: 0) > 0

/**
 * Where a control's box starts below its top: a field's box under its label ([FieldBoxTop]), else its top (0).
 * [hasBox] is [hasFieldBox] of the control's measurable: the line is read only from a field that has it (see [FieldBoxTop]).
 */
internal fun Placeable.fieldBoxTop(hasBox: Boolean): Int =
    if (!hasBox) 0 else this[FieldBoxTop].takeIf { it != AlignmentLine.Unspecified }?.coerceIn(0, height) ?: 0

/**
 * A control's box in its placeable, in px from its top: a field's [FieldBox] (between its label and its hint and
 * error), or the whole control for anything else. What a Toolbar's control band and a FieldRow line controls up by.
 */
internal class ControlBox(val top: Int, val bottom: Int) {
    val height: Int get() = bottom - top
}

/** [ControlBox] of this control; [hasBox] as for [fieldBoxTop]. */
internal fun Placeable.controlBox(hasBox: Boolean): ControlBox {
    val top = fieldBoxTop(hasBox)
    val bottom = if (!hasBox) height else this[FieldBoxBottom].takeIf { it != AlignmentLine.Unspecified }?.coerceIn(top, height) ?: height
    return ControlBox(top, bottom)
}

/** The description text style of a field (`.bt-field-desc`: body font, 13/18). */
@Composable
public fun fieldDescriptionStyle(): TextStyle = Bt.type.bodySm.merge(TextStyle(fontSize = FieldSpec.DescFontSize, lineHeight = FieldSpec.DescLineHeight))

private const val ERROR_MARK_ID = "bt-error-mark"

/** What a field says of its [error]: `■ ` + text (the ■ inline, see [FieldSpec.ErrorMarkSize]). */
private fun errorDescription(error: String): AnnotatedString {
    val mark = FieldSpec.ERROR_PREFIX.trimEnd()
    return buildAnnotatedString {
        appendInlineContent(ERROR_MARK_ID, mark)
        append(FieldSpec.ERROR_PREFIX.substring(mark.length))
        append(error)
    }
}

/** The inline ■ of an error description, in [color]. */
@Composable
private fun errorMark(color: Color): Map<String, InlineTextContent> {
    val density = LocalDensity.current
    val height = with(density) { (FieldSpec.ErrorMarkSize + FieldSpec.ErrorMarkRaise).toSp() }
    return mapOf(
        ERROR_MARK_ID to InlineTextContent(Placeholder(FieldSpec.ErrorMarkAdvance, height, PlaceholderVerticalAlign.AboveBaseline)) {
            Box(Modifier.padding(start = FieldSpec.ErrorMarkInset).size(FieldSpec.ErrorMarkSize).background(color))
        },
    )
}

/**
 * The frame every form field shares (`.bt-field`): an UPPERCASE label with an optional required mark, the
 * field box from [content], and the [hint] and the [error] (`■ ` + text in `fault`) under it; 40 % opacity when
 * disabled. With both, the hint stays where it is and the error comes under it, so that what is allowed can still be
 * read when a value is not (in bundle.js the error takes the hint's place). Like the CSS grid in a flex row it is
 * as wide as its widest part (the box's intrinsic width, a label or an unwrapped description) and at most 320 px;
 * pass a width or `fillMaxWidth()` in [modifier] to stretch it (still capped at 320 px). [maxWidth] is that cap ([LocalFieldMaxWidth] by default; `Dp.Unspecified`
 * or `Dp.Infinity`: none). With [hideLabel] the label is not drawn; the control must then carry it as its content
 * description (it should anyway, since the frame adds no semantics).
 */
@Composable
public fun FieldFrame(
    label: String?,
    modifier: Modifier = Modifier,
    hint: String? = null,
    error: String? = null,
    required: Boolean = false,
    enabled: Boolean = true,
    hideLabel: Boolean = false,
    maxWidth: Dp = LocalFieldMaxWidth.current,
    content: @Composable () -> Unit,
) {
    val c = Bt.colors
    val presence = remember { FieldBoxPresence() }
    Column(
        Modifier
            // first, so a caller's width cannot exceed it (CSS max-width wins); Infinity is no cap, as Unspecified
            .widthIn(max = if (maxWidth == Dp.Infinity) Dp.Unspecified else maxWidth)
            .then(modifier)
            .width(IntrinsicSize.Max) // shrink-to-fit when the caller sets no width
            .btProbe("bt-field")
            .alpha(if (enabled) 1f else BtStates.DISABLED_ALPHA)
            .then(FieldBoxMarkElement(presence)),
        verticalArrangement = Arrangement.spacedBy(FieldSpec.Gap),
    ) {
        if (label != null && !hideLabel) {
            Row(Modifier.fillMaxWidth().btProbe("bt-field-label")) {
                BtText(btUppercase("label", label), style = Bt.type.label, color = c.inkMuted, maxLines = 1)
                if (required) BtText(" *", Modifier.clearAndSetSemantics { }, style = Bt.type.label, color = c.fault, maxLines = 1)
            }
        }
        CompositionLocalProvider(LocalFieldBoxPresence provides presence) { content() }
        if (hint != null) FieldDescription(AnnotatedString(hint), c.inkMuted)
        if (error != null) FieldDescription(errorDescription(error), c.fault, errorMark(c.fault))
    }
}

/** One of the texts under a field's box (`.bt-field-desc`). */
@Composable
private fun FieldDescription(text: AnnotatedString, color: Color, inlineContent: Map<String, InlineTextContent> = emptyMap()) {
    val style = fieldDescriptionStyle().merge(TextStyle(color = color))
    BasicText(
        text,
        Modifier.fillMaxWidth().btProbe("bt-field-desc"),
        // An error is words after its mark. A hint can be a value: "12 / 200", "-40…85 °C".
        style = if (inlineContent.isNotEmpty()) style else style.forWords(text.text),
        inlineContent = inlineContent,
    )
}

/**
 * The input well of a field (`.bt-field-box`): `surface-sunken`, 1px `line-strong` border (`ink` when [focused],
 * `fault` with [error]), `radius-sm`, `control-md` tall, and the focus ring whenever focus is inside
 * (`:focus-within`, so for pointer focus too). [unit] adds the `.bt-field-unit` segment after [content];
 * [trailing] (e.g. NumberField's step buttons) comes after the unit.
 */
@Composable
public fun FieldBox(
    focused: Boolean,
    error: Boolean,
    modifier: Modifier = Modifier,
    unit: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val c = Bt.colors
    LocalFieldBoxPresence.current?.let { presence ->
        DisposableEffect(presence) {
            presence.boxes++
            onDispose { presence.boxes-- }
        }
    }
    val shape = RoundedCornerShape(BtRadius.radiusSm)
    val border by animateBtColor(
        when {
            error -> c.fault
            focused -> c.ink
            else -> c.lineStrong
        },
    )
    Row(
        modifier
            .fieldBoxTop()
            .btProbe("bt-field-box")
            .heightIn(min = BtSize.controlMd)
            .btFocusRing(focused, BtRadius.radiusSm, keyboardOnly = false)
            .background(c.surfaceSunken, shape)
            .border(BtStroke.strokeHairline, border, shape)
            .padding(BtStroke.strokeHairline),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // A field box inside this one's content (none today) is not this frame's box.
        CompositionLocalProvider(LocalFieldBoxPresence provides null) { content() }
        if (unit != null) {
            val line = c.line
            Box(
                Modifier
                    .btProbe("bt-field-unit")
                    // line-height: 34px; not fillMaxHeight, which would take all of a bounded parent's height
                    .heightIn(min = FieldSpec.UnitLineHeight)
                    // border-left: 1px solid line (at the start), as a whole-pixel rect inside the box (a centred line
                    // would straddle a pixel edge and blur into two faint columns at 1x)
                    .drawBehind {
                        val w = BtStroke.strokeHairline.toPx()
                        drawRect(line, startOffset(0f, w), Size(w, size.height))
                    }
                    .padding(start = BtStroke.strokeHairline)
                    .padding(horizontal = BtSpace.space3),
                contentAlignment = Alignment.Center,
            ) {
                BtText(unit, style = Bt.type.code.merge(TextStyle(fontSize = FieldSpec.UnitFontSize)).forValue(), color = c.inkFaint, maxLines = 1)
            }
        }
        trailing?.invoke(this)
    }
}
