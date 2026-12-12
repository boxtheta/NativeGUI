package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtContentColor
import org.boxtheta.ui.theme.LocalBtTextStyle
import org.boxtheta.ui.theme.btUppercase

/** Divider orientations (`index.d.ts` DividerProps.orientation). */
public enum class DividerOrientation { Horizontal, Vertical }

/** Divider values bundle.css sets with tokens only; named here for the rule each comes from. */
internal object DividerSpec {
    /** `.bt-divider { margin: var(--space-4) 0 }`: space above and below a horizontal divider. */
    val MarginY = BtSpace.space4
    /** `.bt-divider-v { margin: 0 var(--space-2) }`. */
    val MarginX = BtSpace.space2
    /** `.bt-divider-labelled { gap: var(--space-3) }` between the label and the line. */
    val LabelGap = BtSpace.space3
}

/**
 * `role="separator"` with its `aria-orientation`. Compose has no separator role and its desktop bridge's AWT
 * role key is internal, so this library-level property marks the node for tests and any future bridge; screen
 * readers see a labelled divider as its label text and a plain one not at all.
 */
public val SeparatorOrientation: SemanticsPropertyKey<DividerOrientation> = SemanticsPropertyKey("SeparatorOrientation")

/** Marks this node as a separator of [orientation] (see [SeparatorOrientation]). */
public fun SemanticsPropertyReceiver.separator(orientation: DividerOrientation = DividerOrientation.Horizontal) {
    this[SeparatorOrientation] = orientation
}

/**
 * A `line` hairline separating groups of content (`.bt-divider`). Horizontal, it spans its container with
 * `space-4` above and below; with a [label] (a group name, horizontal only) the name sits at the start of the line
 * in the `label` style. Vertical, it has `space-2` on either side and is 1em of the surrounding text tall; to
 * stretch it to its row as CSS does, pass `Modifier.fillMaxHeight()` and give the row
 * `Modifier.height(IntrinsicSize.Min)`. A separator for assistive technology, never focusable.
 */
@Composable
public fun Divider(
    modifier: Modifier = Modifier,
    orientation: DividerOrientation = DividerOrientation.Horizontal,
    label: String? = null,
) {
    val line = Bt.colors.line
    when {
        orientation == DividerOrientation.Vertical -> {
            // `min-height: 1em` of the surrounding text.
            val em = with(LocalDensity.current) { (LocalBtTextStyle.current ?: Bt.type.body).fontSize.toDp() }
            Spacer(
                modifier
                    .padding(horizontal = DividerSpec.MarginX)
                    .btProbe("bt-divider")
                    .width(BtStroke.strokeHairline)
                    .defaultMinSize(minHeight = em)
                    .background(line)
                    .semantics { separator(DividerOrientation.Vertical) },
            )
        }
        label != null -> {
            val shown = btUppercase("label", label)
            LabelledDivider(modifier, label, Modifier.btCssTextWidth(shown, Bt.type.label)) {
                BtText(shown, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
            }
        }
        else -> Spacer(
            modifier
                .padding(vertical = DividerSpec.MarginY)
                .btProbe("bt-divider")
                .fillMaxWidth()
                .height(BtStroke.strokeHairline)
                .background(line)
                .semantics { separator() },
        )
    }
}

/**
 * A horizontal divider with a custom [label] (text in it gets the `label` style and `ink-muted`; set it in
 * uppercase, as `label` text is). [name] is what assistive technology reads for the separator.
 */
@Composable
public fun Divider(modifier: Modifier = Modifier, name: String? = null, label: @Composable () -> Unit) {
    LabelledDivider(modifier, name, Modifier, label)
}

/** `.bt-divider-labelled`: the label (in [labelModifier], e.g. its text width) and the line filling the rest. */
@Composable
private fun LabelledDivider(modifier: Modifier, name: String?, labelModifier: Modifier, label: @Composable () -> Unit) {
    val style = Bt.type.label
    val line = Bt.colors.line
    Row(
        modifier
            .padding(vertical = DividerSpec.MarginY)
            .btProbe("bt-divider")
            .fillMaxWidth()
            .clearAndSetSemantics {
                separator()
                if (name != null) text = AnnotatedString(name)
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DividerSpec.LabelGap),
    ) {
        Box(Modifier.btProbe("bt-divider-label").then(labelModifier)) {
            CompositionLocalProvider(LocalBtTextStyle provides style, LocalBtContentColor provides Bt.colors.inkMuted) { label() }
        }
        // `::after { flex: 1; border-top: 1px solid var(--line) }`.
        Spacer(Modifier.weight(1f).height(BtStroke.strokeHairline).background(line))
    }
}
