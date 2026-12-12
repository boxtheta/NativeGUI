package org.boxtheta.ui.components.primitives

import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.btFocusRing

/** States shared by every component, from bundle.css. */
public object BtStates {
    /** `:disabled { opacity: .4 }` (Button, fields, menu items, options). */
    public const val DISABLED_ALPHA: Float = 0.4f
}

/**
 * The `focus-ring` for an element whose focus is reported by [interactionSource]: outer ring around the
 * border box (corner [radius]) or, with [inset], the 2px inset ring. Shown for keyboard focus only (unless
 * [keyboardOnly] is false) and hidden while a modal layer is open above the element.
 */
@Composable
public fun Modifier.btFocusRing(
    interactionSource: InteractionSource,
    radius: Dp = BtRadius.radiusSm,
    inset: Boolean = false,
    keyboardOnly: Boolean = true,
): Modifier {
    val focused by interactionSource.collectIsFocusedAsState()
    return btFocusRing(focused, radius, inset, keyboardOnly)
}
