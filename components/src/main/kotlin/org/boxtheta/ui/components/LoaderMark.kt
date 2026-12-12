package org.boxtheta.ui.components

/**
 * The shape of the [Loader]'s mark: its three paths in the svg's `-50 -50 100 100` view box, in drawing order.
 * Loader.kt draws and animates whatever this file gives: the parts with `turns` turn half a revolution about the
 * view box origin (under reduced motion they fade instead), the other stands still. Everything else about the
 * Loader (sizes, tile, timing, label) is in Loader.kt and does not depend on the shape.
 *
 * This mark is three dots in a row, 18 units across and 30 apart: the outer two circle the fixed centre dot. The
 * pair looks the same after half a turn, so the loop is seamless.
 */
internal object LoaderMarkShape {
    val parts: List<LoaderPath> = listOf(
        LoaderPath("bt-loader-r", dot(30f), evenOdd = false, turns = true),
        LoaderPath("bt-loader-c", dot(0f), evenOdd = false, turns = false),
        LoaderPath("bt-loader-l", dot(-30f), evenOdd = false, turns = true),
    )

    /** A dot of radius 9 centred on ([cx], 0), as two half-circle arcs. */
    private fun dot(cx: Float): String = "M${cx + 9f} 0A9 9 0 1 1 ${cx - 9f} 0A9 9 0 1 1 ${cx + 9f} 0Z"
}
