package org.boxtheta.ui.components.primitives

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity

/** One recorded element box, in dp (= CSS px) relative to the scene root; [index] counts per class. */
public data class ProbeBox(val cls: String, val index: Int, val x: Float, val y: Float, val w: Float, val h: Float)

/** Collects the bounds of every [btProbe]-tagged element of a scene, in composition order. */
public class ProbeRecorder {
    internal class Slot(val cls: String, val seq: Long) {
        @Volatile var bounds: FloatArray? = null
    }

    private val slots = mutableListOf<Slot>()
    private var seq = 0L

    internal fun register(cls: String): Slot = synchronized(slots) { Slot(cls, seq++).also { slots += it } }
    internal fun unregister(slot: Slot) { synchronized(slots) { slots.remove(slot) } }

    /** The boxes laid out so far, in composition order, with per-class indices. */
    public fun boxes(): List<ProbeBox> {
        val counters = HashMap<String, Int>()
        val ordered = synchronized(slots) { slots.sortedBy { it.seq } }
        return ordered.mapNotNull { s ->
            val b = s.bounds ?: return@mapNotNull null
            val i = counters.getOrDefault(s.cls, 0)
            counters[s.cls] = i + 1
            ProbeBox(s.cls, i, b[0], b[1], b[2], b[3])
        }
    }
}

/** The recorder [btProbe] writes to; null (the default) makes [btProbe] a no-op. */
public val LocalProbeRecorder: ProvidableCompositionLocal<ProbeRecorder?> = staticCompositionLocalOf { null }

/**
 * Geometry probe: records this element's bounds (dp, relative to the scene root) under the reference CSS class
 * [cssClass] when a [LocalProbeRecorder] is provided; otherwise does nothing.
 */
@Composable
public fun Modifier.btProbe(cssClass: String): Modifier {
    val recorder = LocalProbeRecorder.current ?: return this
    val density = LocalDensity.current.density
    val slot = remember(recorder, cssClass) { recorder.register(cssClass) }
    DisposableEffect(recorder, slot) { onDispose { recorder.unregister(slot) } }
    return this.onGloballyPositioned { c ->
        val p = c.positionInWindow()
        slot.bounds = floatArrayOf(p.x / density, p.y / density, c.size.width / density, c.size.height / density)
    }
}
