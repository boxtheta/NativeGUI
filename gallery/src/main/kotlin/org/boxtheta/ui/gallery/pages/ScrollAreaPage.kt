package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.ScrollArea
import org.boxtheta.ui.components.ScrollAxes
import org.boxtheta.ui.components.Scrollbar
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.BtSceneInput
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtAcknowledgements
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText

private const val DRAG_TAG = "scroll-area-drag"

/** ScrollArea and Scrollbar (library extensions; the design system has no page for them: its web side scrolls natively). */
val ScrollAreaPage = GalleryPage(
    name = "ScrollArea",
    reference = { ScrollAreaReference() },
    states = { ScrollAreaStates() },
    // Holds the thumb of the "dragged" example 40 dp down from the top (inside its 1 dp frame the area is 238 dp wide; the thumb is 16 dp tall).
    statesInputs = listOf(BtSceneInput.Drag(DRAG_TAG, from = Offset(234f, 8f), to = Offset(234f, 48f))),
)

/** Lines of a build log, for content taller than its area. */
private val logLines = List(40) { i ->
    val t = "%02d:%02d".format(12 + i / 60, i % 60)
    "$t  dma_core  " + listOf("elaborating", "synthesis pass", "timing met", "placing", "routing", "bitstream written")[i % 6] + " (step ${i + 1})"
}

/** A `line` frame around an example, outside the area (the area and its bars sit inside it). */
@Composable
private fun Modifier.framedArea(): Modifier = this.border(BtStroke.strokeHairline, Bt.colors.line).padding(BtStroke.strokeHairline)

/** Scrolls [state] to [to] once, in dp (a state holds device pixels, so the position is the same at 1x and 2x). */
@Composable
private fun ScrolledTo(state: ScrollState, to: Dp) {
    val px = with(LocalDensity.current) { to.roundToPx() }
    LaunchedEffect(state, px) { state.scrollTo(px) }
}

@Composable
private fun LogLines(modifier: Modifier = Modifier, lines: List<String> = logLines) {
    Column(modifier.padding(BtSpace.space3)) {
        lines.forEach { BtText(it, style = Bt.type.code, maxLines = 1, softWrap = false) }
    }
}

/** A grid of register cells, wider and taller than its area. */
@Composable
private fun RegisterGrid() {
    Column(Modifier.padding(BtSpace.space3), verticalArrangement = Arrangement.spacedBy(BtSpace.space1)) {
        repeat(16) { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
                repeat(12) { col ->
                    BtText("0x%04X".format((r * 12 + col) * 4), Modifier.width(64.dp), style = Bt.type.code, color = if (col == 0) Bt.colors.inkMuted else Bt.colors.ink)
                }
            }
        }
    }
}

/**
 * Vertical, horizontal and both axes, each partly scrolled, and the credits case: the library's acknowledgements
 * with the licence texts in a 280 dp block, as an About dialog shows them, with keyboard focus.
 */
@Composable
fun ScrollAreaReference() {
    BtStackLayout {
        StatesSection("Vertical: 40 log lines in 160 dp, scrolled 120 dp") {
            val v = rememberScrollState()
            ScrolledTo(v, 120.dp)
            ScrollArea(Modifier.width(440.dp).height(160.dp).framedArea(), verticalState = v, label = "Build log") { LogLines() }
        }
        StatesSection("Horizontal: one long line in 440 dp, scrolled 200 dp") {
            val h = rememberScrollState()
            ScrolledTo(h, 200.dp)
            ScrollArea(Modifier.width(440.dp).framedArea(), axes = ScrollAxes.Horizontal, horizontalState = h, label = "Command") {
                BtText(
                    "vivado -mode batch -source build.tcl -tclargs --part xc7a200t --top dma_core --jobs 8 --out /var/lib/board/hw.bin",
                    Modifier.padding(start = BtSpace.space3, end = BtSpace.space3, top = BtSpace.space3, bottom = BtSpace.space4),
                    style = Bt.type.code, maxLines = 1, softWrap = false,
                )
            }
        }
        StatesSection("Both axes: a register grid in 440 × 160 dp; the bars stop short of the corner") {
            val v = rememberScrollState()
            val h = rememberScrollState()
            ScrolledTo(v, 60.dp)
            ScrolledTo(h, 100.dp)
            ScrollArea(Modifier.width(440.dp).height(160.dp).framedArea(), axes = ScrollAxes.Both, verticalState = v, horizontalState = h, label = "Registers") {
                RegisterGrid()
            }
        }
        StatesSection("Credits: BtAcknowledgements.text(includeLicenseTexts = true) in a 280 dp block with a gutter, focused (Tab reaches it: the text has nothing focusable)") {
            val text = remember { BtAcknowledgements.text(includeLicenseTexts = true) }
            // Focused as after Tab: an inset ring; the arrow, page and Home/End keys then scroll it. (Here, not
            // in the states section, whose pointer input turns keyboard focus rings off.)
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                // The area is focusable once it has been measured and can scroll.
                withFrameNanos { }
                withFrameNanos { }
                focus.requestFocus()
            }
            Box(Modifier.focusRequester(focus)) {
                ScrollArea(Modifier.width(472.dp).heightIn(max = 280.dp).framedArea(), gutter = true, label = "Acknowledgements") {
                    BtText(text, Modifier.padding(BtSpace.space3), style = Bt.type.caption, color = Bt.colors.inkMuted)
                }
            }
        }
    }
}

/**
 * Content that fits (no bar, no gutter), overlay against gutter, the thumb at rest, hovered and dragged, the
 * minimum thumb, the bar beside a LazyColumn, and a right-to-left area.
 */
@Composable
fun ScrollAreaStates() {
    BtStackLayout {
        StatesSection("Content that fits: no bar and no gutter (gutter = true); the area is the content's size") {
            ScrollArea(Modifier.framedArea().heightIn(max = 160.dp), gutter = true) { LogLines(lines = logLines.take(3)) }
        }
        StatesSection("Overlay (default) against gutter: the overlay bar covers the content's end edge; the gutter is a strip of its own") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6)) {
                listOf(false, true).forEach { gutter ->
                    Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
                        BtText(if (gutter) "gutter = true" else "gutter = false", style = Bt.type.code, color = Bt.colors.inkMuted)
                        ScrollArea(Modifier.width(240.dp).height(120.dp).framedArea(), gutter = gutter) {
                            BtText(
                                "Text that runs to the area's edge wraps there. With the overlay bar the thumb sits on top of the last " +
                                    "characters of a line; with a gutter the text wraps before the bar. ".repeat(3),
                            )
                        }
                    }
                }
            }
        }
        StatesSection("Thumb: at rest (line-strong), hovered (ink-muted), dragged 40 dp (ink-muted, content follows)") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6)) {
                listOf(ForcedState.Rest, ForcedState.Hover).forEach { forced ->
                    val state = rememberScrollState()
                    Box(Modifier.size(240.dp, 120.dp).framedArea()) {
                        LogLines(Modifier.verticalScroll(state))
                        Scrollbar(state, Orientation.Vertical, Modifier.align(Alignment.CenterEnd).fillMaxHeight(), interactionSource = rememberForcedInteraction(forced))
                    }
                }
                ScrollArea(Modifier.size(240.dp, 120.dp).framedArea().testTag(DRAG_TAG), label = "Dragged") { LogLines(lines = logLines + logLines + logLines) }
            }
        }
        StatesSection("Minimum thumb: 16 dp over 2,000 lines; scrolled to the middle") {
            val v = rememberScrollState()
            val lines = remember { List(2000) { "line ${it + 1}" } }
            ScrolledTo(v, (2000 * 20 / 2).dp)
            ScrollArea(Modifier.width(240.dp).height(120.dp).framedArea(), verticalState = v) { LogLines(lines = lines) }
        }
        StatesSection("Scrollbar on its own, beside a LazyColumn of 500 rows") {
            Row(Modifier.size(240.dp, 120.dp).framedArea()) {
                val list = androidx.compose.foundation.lazy.rememberLazyListState()
                LazyColumn(Modifier.width(232.dp).fillMaxHeight(), state = list, contentPadding = androidx.compose.foundation.layout.PaddingValues(BtSpace.space3)) {
                    items(500) { BtText("Row ${it + 1}", style = Bt.type.code) }
                }
                Scrollbar(list, Orientation.Vertical, Modifier.fillMaxHeight())
            }
        }
        StatesSection("Right to left: the vertical bar is on the left, the horizontal thumb starts on the right") {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                ScrollArea(Modifier.width(440.dp).height(120.dp).framedArea(), axes = ScrollAxes.Both) { RegisterGrid() }
            }
        }
    }
}
