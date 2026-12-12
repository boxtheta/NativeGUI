package org.boxtheta.ui.components.primitives

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.animateBtFloat

/**
 * A disclosure (`details`/`summary`): a summary row that toggles [content] with click, Enter or Space and
 * reports expanded/collapsed semantics. Controlled with [expanded], uncontrolled from [defaultExpanded].
 * [summary] receives the state and a 0..1 progress that follows it with `duration-base` and the easing curve
 * (snaps under reduced motion), for turning a [Caret] or an icon.
 */
@Composable
public fun Disclosure(
    modifier: Modifier = Modifier,
    expanded: Boolean? = null,
    defaultExpanded: Boolean = false,
    onExpandedChange: (Boolean) -> Unit = {},
    enabled: Boolean = true,
    summaryModifier: Modifier = Modifier,
    focusRingInset: Boolean = false,
    focusRingRadius: Dp = BtRadius.radiusSm,
    interactionSource: MutableInteractionSource? = null,
    summary: @Composable RowScope.(expanded: Boolean, progress: Float) -> Unit,
    content: @Composable () -> Unit,
) {
    var inner by remember { mutableStateOf(defaultExpanded) }
    val isExpanded = expanded ?: inner
    val toggle = {
        val next = !isExpanded
        if (expanded == null) inner = next
        onExpandedChange(next)
    }
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val progress by animateBtFloat(if (isExpanded) 1f else 0f, label = "disclosure")
    Column(modifier) {
        Row(
            summaryModifier
                .btFocusRing(source, focusRingRadius, inset = focusRingInset)
                .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
                .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = toggle)
                .semantics {
                    if (isExpanded) collapse { toggle(); true } else expand { toggle(); true }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) { summary(isExpanded, progress) }
        if (isExpanded) content()
    }
}
