package org.boxtheta.ui.charts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.layout.LayoutCoordinates

/** A chart whose parts (bars, cells) are pointed at, clicked and dragged over. */
internal abstract class Choosing {
    val focus: FocusRequester = FocusRequester()

    /** Whether a drag is choosing; set to false by whoever takes it back, and the rest of the press is then left alone. */
    var choosing: Boolean by mutableStateOf(false)
    abstract val dragsChoose: Boolean

    abstract fun point(at: Offset?)
    abstract fun canPress(at: Offset): Boolean
    abstract fun press(at: Offset, extend: Boolean)
    abstract fun dragTo(at: Offset)

    /** A drag has ended. */
    abstract fun dragged()
    abstract fun click(at: Offset, extend: Boolean, twice: Boolean)
    abstract fun cancel()

    /** Opens the application's menu for what is at [at]; false when it has none. */
    abstract fun menu(at: Offset): Boolean

    /** Where the chart is in its window, for the place of a menu. */
    var coordinates: LayoutCoordinates? = null
    protected fun inWindow(at: Offset): Offset = coordinates?.takeIf { it.isAttached }?.localToWindow(at) ?: at

    /** The chart goes, or is not for use any more: a drag ends where it is, and nothing is pointed at. */
    fun leave() {
        if (choosing) {
            choosing = false
            dragged()
        }
        point(null)
    }
}

/**
 * What the application was told and has not shown yet. Its answer may come late, or not at all: a choice that is not
 * among these is its own.
 */
internal class Told<T : Any> {
    private val open = ArrayDeque<T?>()

    fun add(choice: T?) {
        open.addLast(choice)
        if (open.size > MOST) open.removeFirst()
    }

    /** Whether [shown] is the answer to one of them. */
    fun answeredBy(shown: T?): Boolean {
        val i = open.indexOf(shown)
        if (i < 0) open.clear() else repeat(i + 1) { open.removeFirst() }
        return i >= 0
    }

    private companion object {
        const val MOST = 32
    }
}

/** The pointer's side of [Choosing]: the same clicks, double-clicks and slop as in a [ChartStack]. */
internal suspend fun PointerInputScope.choosing(ctl: Choosing) = awaitPointerEventScope {
    val slop = ChartSpec.DragSlop.toPx()
    var lastClick = Long.MIN_VALUE / 2
    var lastAt = Offset.Zero
    while (true) {
        val e = awaitPointerEvent()
        val first = e.changes.first()
        when (e.type) {
            PointerEventType.Exit -> ctl.point(null)
            PointerEventType.Press -> {
                val touch = first.type == PointerType.Touch || first.type == PointerType.Stylus
                if (e.buttons.isSecondaryPressed) {
                    if (!first.isConsumed && ctl.canPress(first.position) && ctl.menu(first.position)) {
                        first.consume()
                        runCatching { ctl.focus.requestFocus() }
                    }
                    continue
                }
                if (first.isConsumed || e.buttons.isTertiaryPressed || (!e.buttons.isPrimaryPressed && !touch) || !ctl.canPress(first.position)) continue
                runCatching { ctl.focus.requestFocus() }
                first.consume()
                val start = first.position
                val extend = e.keyboardModifiers.isShiftPressed
                ctl.press(start, extend)
                var moved = false
                while (true) {
                    val next = awaitPointerEvent()
                    val change = next.changes.firstOrNull { it.id == first.id } ?: next.changes.first()
                    val at = change.position
                    change.consume()
                    if (!moved && (at - start).getDistance() > slop) {
                        moved = true
                        ctl.choosing = ctl.dragsChoose
                        if (ctl.choosing) ctl.point(null)
                    }
                    // Another button may be pressed and let go meanwhile.
                    if (!change.pressed || (!touch && !next.buttons.isPrimaryPressed)) {
                        // Let go somewhere else, it was no click either where a drag means nothing.
                        if (!moved) {
                            val twice = change.uptimeMillis - lastClick <= viewConfiguration.doubleTapTimeoutMillis && (at - lastAt).getDistance() <= 2 * slop
                            lastClick = if (twice) Long.MIN_VALUE / 2 else change.uptimeMillis
                            lastAt = at
                            ctl.click(at, extend, twice)
                        } else if (ctl.choosing) {
                            ctl.choosing = false
                            ctl.dragged()
                        }
                        ctl.point(at.takeIf { !touch })
                        break
                    }
                    if (moved && ctl.choosing) ctl.dragTo(at)
                }
            }
            PointerEventType.Move, PointerEventType.Enter, PointerEventType.Release -> ctl.point(first.position)
            else -> {}
        }
    }
}
