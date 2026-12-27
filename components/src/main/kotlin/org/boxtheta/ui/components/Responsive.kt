package org.boxtheta.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Dp
import org.boxtheta.ui.theme.BtBreakpoint

/**
 * How wide the space a layout has is, in three classes (library extension). The design system is desktop-first:
 * its components are specified at desktop widths and none of them changes form with the width (only the Sidebar,
 * SiteHeader and SplitPane READMEs mention `bp-md`). Its breakpoint tokens (`bp-sm` 640, `bp-md` 720, `bp-lg` 1200,
 * `bp-xl` 1440) are page-layout breakpoints for the web; these classes are this library's own use of two of them for
 * desktop windows that are made narrow, with the limits in [BtWidthClassSpec]:
 *
 * - [Compact]: below `bp-md` (720 dp). A docked sidebar leaves too little for the content: it becomes a drawer
 *   ([ResponsiveShell]); the Sidebar itself and SiteHeader switch at the same width.
 * - [Medium]: from `bp-md` up to `bp-lg` (720 to 1199 dp). Everything docked.
 * - [Expanded]: from `bp-lg` (1200 dp). The width the components are specified at.
 *
 * Read it with [BtResponsive] (the width of a container) or [LocalBtWidthClass] (the window's, from [BtWindow]).
 */
public enum class BtWidthClass {
    Compact, Medium, Expanded;

    public companion object {
        /** The class of a space [width] wide ([BtWidthClassSpec]). */
        public fun of(width: Dp): BtWidthClass = when {
            width < BtWidthClassSpec.MediumMin -> Compact
            width < BtWidthClassSpec.ExpandedMin -> Medium
            else -> Expanded
        }
    }
}

/** The limits of the [BtWidthClass]es (library extension): the lower bound of each class, from the breakpoint tokens. */
public object BtWidthClassSpec {
    /** [BtWidthClass.Medium] starts at `bp-md` (720 dp), where the Sidebar stops being a full-width block. */
    public val MediumMin: Dp = BtBreakpoint.bpMd

    /** [BtWidthClass.Expanded] starts at `bp-lg` (1200 dp), where page content reaches `container-max`. */
    public val ExpandedMin: Dp = BtBreakpoint.bpLg
}

/**
 * The width class of the current window (library extension): [BtWindow] provides it for its content from the
 * window's width and updates it when the window is resized across a limit; [BtResponsive] provides the class of
 * its own width to what it holds. [BtWidthClass.Expanded] where nothing provides it (a test scene, a plain
 * Compose `Window`), so components keep their desktop form.
 */
public val LocalBtWidthClass: ProvidableCompositionLocal<BtWidthClass> = compositionLocalOf { BtWidthClass.Expanded }

/**
 * Lays out [content] with the [BtWidthClass] of the width this element is given (library extension): the class
 * is passed to [content] and provided as [LocalBtWidthClass] inside it. Sized like a `Box`: [content] gets the
 * incoming constraints (minimums relaxed) and this element is as large as what it holds. An unbounded width is
 * [BtWidthClass.Expanded].
 *
 * The class is known in the same frame as the width (a subcomposition at measure time, like `BoxWithConstraints`),
 * but [content] is recomposed only when the class changes, not on every resize, and its state is kept across a
 * change of class. Like `BoxWithConstraints`, it cannot report intrinsic sizes: do not put it where a parent asks
 * for them (`IntrinsicSize`).
 */
@Composable
public fun BtResponsive(modifier: Modifier = Modifier, content: @Composable (BtWidthClass) -> Unit) {
    val latest = rememberUpdatedState(content)
    // One slot lambda per class, so that subcompose sees the same lambda (and skips recomposing) while the class holds.
    val slots = remember { HashMap<BtWidthClass, @Composable () -> Unit>() }
    SubcomposeLayout(modifier) { constraints ->
        val widthClass = if (constraints.hasBoundedWidth) BtWidthClass.of(constraints.maxWidth.toDp()) else BtWidthClass.Expanded
        val slot = slots.getOrPut(widthClass) {
            { CompositionLocalProvider(LocalBtWidthClass provides widthClass) { latest.value(widthClass) } }
        }
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = subcompose(Unit, slot).map { it.measure(loose) }
        val w = (placeables.maxOfOrNull { it.width } ?: 0).coerceIn(constraints.minWidth, constraints.maxWidth)
        val h = (placeables.maxOfOrNull { it.height } ?: 0).coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(w, h) { placeables.forEach { it.placeRelative(0, 0) } }
    }
}
