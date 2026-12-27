package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.forValue
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtContentColor
import org.boxtheta.ui.theme.LocalBtTextStyle

/** Where a [StatusBarItem] sits (`index.d.ts` align): with the others at the start, or at the far end. */
public enum class StatusBarAlign { Start, End }

/**
 * One fact of a [StatusBar] (`index.d.ts` StatusBarProps.items): an optional [label] (`ink-faint`) and the [value]
 * (`ink`), both set in the bar's mono 12 px tabular style; [align] `End` places it at the far end; [id] keys it.
 * Use the text constructors for words and figures, the slot ones for a StatusPill or a Kbd as the value.
 */
@Immutable
public class StatusBarItem private constructor(
    public val label: (@Composable () -> Unit)?,
    public val value: @Composable () -> Unit,
    public val id: String?,
    public val align: StatusBarAlign,
    @Suppress("UNUSED_PARAMETER") primary: Unit,
) {
    /** A text [label] (or none) and a text [value], e.g. `StatusBarItem("Segments", "12 / 64")`. */
    public constructor(label: String?, value: String, id: String? = null, align: StatusBarAlign = StatusBarAlign.Start) :
        this(label?.let(::statusBarTextSlot), statusBarTextSlot(value), id, align, Unit)

    /** A text [label] (or none) and a [value] slot, e.g. a StatusPill. */
    public constructor(label: String?, value: @Composable () -> Unit, id: String? = null, align: StatusBarAlign = StatusBarAlign.Start) :
        this(label?.let(::statusBarTextSlot), value, id, align, Unit)

    /** A [label] slot and a [value] slot. */
    public constructor(label: @Composable () -> Unit, value: @Composable () -> Unit, id: String? = null, align: StatusBarAlign = StatusBarAlign.Start) :
        this(label, value, id, align, Unit)
}

/** StatusBar values bundle.css sets without a token, and its words for assistive technology. */
internal object StatusBarSpec {
    /** `.bt-statusbar { min-height: 28px }` (border-box: padding and the top hairline inside). */
    val MinHeight = 28.dp
    /** `.bt-statusbar { font-size: 12px; line-height: 20px }`, mono with tabular figures. */
    val FontSize = 12.sp

    /** bundle.js: `aria-label={label || 'Status'}`. */
    val DEFAULT_LABEL: String get() = Texts.controls.statusBar.label
}

private fun statusBarTextSlot(text: String): @Composable () -> Unit = { StatusBarText(text) }

/** Text in the current status bar style and colour, as wide as the browser sets it. */
@Composable
private fun StatusBarText(text: String) {
    val style = LocalBtTextStyle.current ?: Bt.type.data
    BtText(text, Modifier.btCssTextWidth(text, style), style = style, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
}

/**
 * The strip along the bottom of a tool window that states facts about what is open (`.bt-statusbar`): one row at
 * least 28 px high on `surface` with a `line` hairline above, mono 12 px with tabular figures. [items] run from the
 * start, those aligned `End` at the far end, then [content] (extra content such as a StatusPill), `space-6` apart.
 * Items never break inside; on a narrow width the row wraps (`space-1` between lines). It spans its parent's width.
 *
 * It reports and never acts: no buttons, no links. Assistive technology sees a group named [label] with one node
 * per item (its label and value read together); it is not a live region, as in the web version.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
public fun StatusBar(
    items: List<StatusBarItem> = emptyList(),
    modifier: Modifier = Modifier,
    label: String = StatusBarSpec.DEFAULT_LABEL,
    content: (@Composable FlowRowScope.() -> Unit)? = null,
) {
    val c = Bt.colors
    val line = c.line
    val hairline = BtStroke.strokeHairline
    val style = Bt.type.data.merge(TextStyle(fontSize = StatusBarSpec.FontSize))
    CompositionLocalProvider(LocalBtTextStyle provides style, LocalBtContentColor provides c.inkMuted) {
        FlowRow(
            modifier
                .btProbe("bt-statusbar")
                .fillMaxWidth()
                .heightIn(min = StatusBarSpec.MinHeight)
                .background(c.surface)
                .drawBehind { drawRect(line, Offset.Zero, Size(size.width, hairline.toPx())) }
                .semantics {
                    contentDescription = label
                    isTraversalGroup = true
                }
                .padding(start = BtSpace.space4, top = BtSpace.space1 + hairline, end = BtSpace.space4, bottom = BtSpace.space1),
            horizontalArrangement = Arrangement.spacedBy(BtSpace.space6),
            verticalArrangement = Arrangement.spacedBy(BtSpace.space1),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { i, it -> if (it.align != StatusBarAlign.End) key(it.id ?: i) { StatusBarCell(it) } }
            // `.bt-statusbar-gap { flex: 1 }`: pushes the end items and the extra content to the far end.
            Spacer(Modifier.weight(1f).btProbe("bt-statusbar-gap"))
            items.forEachIndexed { i, it -> if (it.align == StatusBarAlign.End) key(it.id ?: i) { StatusBarCell(it) } }
            content?.invoke(this)
        }
    }
}

/** `.bt-statusbar-item`: label and value `space-2` apart, never broken, read as one node. */
@Composable
private fun StatusBarCell(item: StatusBarItem) {
    val c = Bt.colors
    Row(
        Modifier.btProbe("bt-statusbar-item").semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.label != null) {
            Row(Modifier.btProbe("bt-statusbar-label"), verticalAlignment = Alignment.CenterVertically) {
                CompositionLocalProvider(LocalBtContentColor provides c.inkFaint) { item.label.invoke() }
            }
        }
        Row(Modifier.btProbe("bt-statusbar-value"), verticalAlignment = Alignment.CenterVertically) {
            val style = LocalBtTextStyle.current ?: Bt.type.data
            CompositionLocalProvider(LocalBtTextStyle provides style.forValue(), LocalBtContentColor provides c.ink) { item.value() }
        }
    }
}
