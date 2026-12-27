package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.window.DialogState
import androidx.compose.ui.window.WindowPosition
import org.boxtheta.ui.theme.LocalBt
import java.awt.GraphicsEnvironment
import java.awt.Toolkit
import kotlin.math.roundToInt

// Docking, part 4 of 4: a floating window, a real window owned by the window the DockLayout is in.

/** A window's frame around its dock area, in AWT logical pixels: what the window adds on each side. */
internal data class DockFrame(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    /** The window's bounds for a dock area at [position] of [size]. */
    fun window(position: DpOffset, size: DpSize): Pair<WindowPosition, DpSize> =
        WindowPosition(position.x - left.dp, position.y - top.dp) to DpSize(size.width + (left + right).dp, size.height + (top + bottom).dp)

    /** The dock area's bounds in a window at [position] of [size]. */
    fun area(position: WindowPosition, size: DpSize): Pair<DpOffset, DpSize> =
        DpOffset(position.x + left.dp, position.y + top.dp) to DpSize(size.width - (left + right).dp, size.height - (top + bottom).dp)
}

/**
 * The two-way bounds sync of one floating window: [frame] once measured; [placed] once the window was put where the
 * model says, frame included (it reports nothing before); [reported] is the dock area the window last reported (the
 * model then holds it, so that change is not written back to the window); [pending] is a dock area applied to the
 * window and not yet reported back, since [pendingAt] (nanoseconds); [applied] the dock area last applied.
 */
private class DockWindowSync {
    var frame: DockFrame? by mutableStateOf(null)
    var placed: Boolean by mutableStateOf(false)
    var reported: Pair<DpOffset, DpSize>? = null
    var pending: Pair<DpOffset, DpSize>? = null
    var pendingAt: Long = 0L
    var applied: Pair<DpOffset, DpSize>? = null
}

/** True if [a] and [b] are the same bounds to a pixel (the window's are whole pixels). */
private fun near(a: Pair<DpOffset, DpSize>, b: Pair<DpOffset, DpSize>): Boolean =
    kotlin.math.abs(a.first.x.value - b.first.x.value) <= 1f && kotlin.math.abs(a.first.y.value - b.first.y.value) <= 1f &&
        kotlin.math.abs(a.second.width.value - b.second.width.value) <= 1f && kotlin.math.abs(a.second.height.value - b.second.height.value) <= 1f

private fun DockState.boundsOf(floatingId: String): Pair<DpOffset, DpSize>? =
    layout.floating.firstOrNull { it.id == floatingId }?.let { it.position to it.size }

/** The screens' work areas (dp: AWT logical pixels), and the one [owner] is on (the first when it is on none). */
internal fun dockScreens(owner: java.awt.Window?): Pair<List<DockRect>, DockRect>? = runCatching {
    val screens = GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { dev ->
        val gc = dev.defaultConfiguration
        val b = gc.bounds
        val i = Toolkit.getDefaultToolkit().getScreenInsets(gc)
        DockRect((b.x + i.left).toFloat(), (b.y + i.top).toFloat(), (b.x + b.width - i.right).toFloat(), (b.y + b.height - i.bottom).toFloat())
    }
    val c = owner?.bounds?.let { Offset(it.centerX.toFloat(), it.centerY.toFloat()) }
    val home = screens.firstOrNull { c != null && c.x >= it.left && c.x < it.right && c.y >= it.top && c.y < it.bottom } ?: screens.first()
    screens to home
}.getOrNull()

/**
 * The floating window [floatingId] of [state]'s layout: a [BtToolWindow] owned by [owner], in the caller's theme,
 * titled with its first group's active panel and with [icons], holding the window's dock tree as a host of its own
 * (its own composition: see `DockPanelBody` for what that means for the panels' state).
 *
 * The model's bounds are the window's dock area; the window is that plus its frame, measured once the window
 * shows. A window that opens off every screen is first moved onto [owner]'s. The window follows changes of the
 * model it did not report itself, and the user's moves and resizes are written into the model. Closing it applies
 * [DockState.closeFloating].
 */
@Composable
internal fun DockFloatingWindow(
    state: DockState,
    floatingId: String,
    panels: State<Map<String, DockPanel>>,
    owner: java.awt.Window?,
    icons: List<Painter>,
) {
    val f = state.layout.floating.firstOrNull { it.id == floatingId } ?: return
    val theme = LocalBt.current // the caller's theme; the window is a new composition root
    val sync = remember(floatingId) { DockWindowSync() }
    val dialog = remember(floatingId) {
        // Until the frame is known the window is the dock area's size; it grows by its frame once measured.
        val start = dockScreens(owner)?.let { (screens, home) -> dockOnScreen(f.position, f.size, screens, home) } ?: f.position
        DialogState(WindowPosition(start.x, start.y), f.size)
    }
    LaunchedEffect(floatingId) {
        // A window off every screen (a screen that is gone, a restored layout): onto the owner's screen.
        val (screens, home) = dockScreens(owner) ?: return@LaunchedEffect
        val b = state.boundsOf(floatingId) ?: return@LaunchedEffect
        val fixed = dockOnScreen(b.first, b.second, screens, home)
        if (fixed != b.first) state.update(state.layout.setFloatingBounds(floatingId, fixed, b.second))
    }
    LaunchedEffect(dialog) {
        // The window to the model: what the user did (once the frame is known; until then the window is not right).
        snapshotFlow { Triple(dialog.position, dialog.size, sync.frame.takeIf { sync.placed }) }.collect { (p, s, frame) ->
            if (frame == null || p !is WindowPosition.Absolute || !s.isSpecified) return@collect
            val area = frame.area(p, s)
            val pending = sync.pending
            if (pending != null) {
                if (near(area, pending)) {
                    // The window took the model's bounds: nothing to report (the model keeps its exact values).
                    sync.pending = null
                    sync.reported = state.boundsOf(floatingId)
                    return@collect
                }
                if (System.nanoTime() - sync.pendingAt < DockSpec.SYNC_GRACE_MS * 1_000_000L) {
                    // Bounds from before the model's change (on macOS the system confirms an earlier move late): the
                    // model's change is newer, so put it back rather than report this.
                    val (wp, ws) = frame.window(pending.first, pending.second)
                    if (dialog.position != wp) dialog.position = wp
                    if (dialog.size != ws) dialog.size = ws
                    return@collect
                }
                sync.pending = null // the window keeps other bounds (a minimum size, the system's limits): it wins
            }
            val now = state.boundsOf(floatingId)
            if (now != null && now != sync.reported && now != sync.applied) {
                // The model changed since the window last knew it (both at once): the model's change is newer and is
                // applied to the window; this report does not overwrite it.
                return@collect
            }
            sync.reported = area
            if (state.boundsOf(floatingId) != area) state.update(state.layout.setFloatingBounds(floatingId, area.first, area.second))
        }
    }
    LaunchedEffect(dialog) {
        // The model to the window: only a change the window did not report (read now, not as it was when it changed).
        snapshotFlow { state.boundsOf(floatingId) to sync.frame }.collect { (_, frame) ->
            if (frame == null) return@collect
            val now = state.boundsOf(floatingId) ?: return@collect
            if (sync.placed && now == sync.reported) return@collect
            val (p, s) = frame.window(now.first, now.second)
            sync.applied = now
            if (dialog.position != p || dialog.size != s) {
                sync.pending = now
                sync.pendingAt = System.nanoTime()
            }
            if (dialog.position != p) dialog.position = p
            if (dialog.size != s) dialog.size = s
            sync.placed = true
        }
    }
    DisposableEffect(floatingId) {
        state.raise(floatingId) // a new window opens above the others
        onDispose { state.windowOrder.remove(floatingId) }
    }
    val title = stacksOf(f.root).firstOrNull()?.active?.let { panels.value[it]?.title } ?: ""
    BtToolWindow(
        onCloseRequest = { state.closeFloating(floatingId) },
        state = dialog,
        title = title,
        dark = theme.isDark,
        reducedMotion = theme.reducedMotion,
        minimumSize = DockSpec.FloatMin,
        icons = icons,
    ) {
        val slots = remember { DockSlots(state, panels) }
        val host = remember { DockHost(floatingId, slots) }
        host.window = window
        val density = LocalDensity.current.density
        host.density = density
        host.rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        DisposableEffect(host) {
            state.hosts += host
            onDispose {
                state.hosts -= host
                // What this window let go of in its last frame Compose does not dispose of any more: no panel may wait for it.
                state.owners.values.removeAll { it === slots }
            }
        }
        val focused = LocalWindowInfo.current.isWindowFocused
        LaunchedEffect(focused) { if (focused) state.raise(floatingId) }
        // Once the model has let go of this window it closes when the layout's own window composes, which may be after this
        // one has composed once more. Until then it keeps the tree it had, so that its panels' content is disposed of with
        // the window: it saves its state and leaves the panel to the window it goes to (see `DockPanelBody`). Movable
        // content that is taken out of a composition is disposed of only after the frame, too late for a window that closes.
        val tree = remember { arrayOfNulls<DockNode>(1) }
        val root = state.layout.floating.firstOrNull { it.id == floatingId }?.root ?: tree[0]
        tree[0] = root
        fun measure(k: LayoutCoordinates) {
            // The frame: the window's bounds less the dock area's, both on the screen in AWT logical pixels.
            // Once, while the window has the size it was given (not in the middle of a resize Compose has not laid out yet).
            if (sync.frame != null || !window.isShowing || k.size.width == 0) return
            val given = dialog.size
            if (!given.isSpecified || window.width != given.width.value.roundToInt() || window.height != given.height.value.roundToInt()) return
            val at = runCatching { k.localToScreen(Offset.Zero) / density }.getOrNull() ?: return
            val w = window.bounds
            val left = (at.x - w.x).roundToInt()
            val top = (at.y - w.y).roundToInt()
            val frame = DockFrame(left, top, w.width - left - (k.size.width / density).roundToInt(), w.height - top - (k.size.height / density).roundToInt())
            if (frame.left >= 0 && frame.top >= 0 && frame.right >= 0 && frame.bottom >= 0) sync.frame = frame
        }
        Box(Modifier.fillMaxSize().onGloballyPositioned { host.frame = it; measure(it) }.dockKeys(state)) {
            Box(Modifier.fillMaxSize().onGloballyPositioned { host.root = it }) {
                if (root != null) DockNodeView(state, slots, host, root)
            }
            DockDragLayer(state, slots, host)
        }
    }
}
