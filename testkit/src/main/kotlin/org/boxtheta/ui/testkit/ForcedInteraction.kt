package org.boxtheta.ui.testkit

import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/** The interaction states a gallery or test can force on a component. */
public data class ForcedState(val hover: Boolean = false, val press: Boolean = false, val focus: Boolean = false) {
    public companion object {
        public val Rest: ForcedState = ForcedState()
        public val Hover: ForcedState = ForcedState(hover = true)
        /** A mouse press: the pointer is over the element, so hover is on too. */
        public val Pressed: ForcedState = ForcedState(hover = true, press = true)
        public val Focus: ForcedState = ForcedState(focus = true)
    }
}

/**
 * An interaction source that reports [state] to every collector from the moment it starts collecting (no
 * timing involved), followed by the real interactions of the component.
 */
public class ForcedInteractionSource(public val state: ForcedState) : MutableInteractionSource {
    private val real = MutableInteractionSource()
    private val forced: List<Interaction> = buildList {
        if (state.hover) add(HoverInteraction.Enter())
        if (state.press) add(PressInteraction.Press(Offset.Zero))
        if (state.focus) add(FocusInteraction.Focus())
    }

    override val interactions: Flow<Interaction> = flow {
        forced.forEach { emit(it) }
        emitAll(real.interactions)
    }

    override suspend fun emit(interaction: Interaction): Unit = real.emit(interaction)
    override fun tryEmit(interaction: Interaction): Boolean = real.tryEmit(interaction)
}

/** Remembers a [ForcedInteractionSource] for [state] (pass it as the component's `interactionSource`). */
@Composable
public fun rememberForcedInteraction(state: ForcedState): MutableInteractionSource = remember(state) { ForcedInteractionSource(state) }
