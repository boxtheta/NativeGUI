package org.boxtheta.ui.graph

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.NativeClipboard
import androidx.compose.ui.platform.asAwtTransferable
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtPlatform

/** The editor's view size in the tests (dp = px: the test window has density 1). */
const val VIEW_W = 900
const val VIEW_H = 560

/** A [GraphEditorState] over the sample graph that records every edit and can refuse them all ([veto]). */
class Harness(
    graph: Graph = GraphFixtures.sample(),
    schema: GraphSchema = GraphFixtures.schema(),
    var veto: Boolean = false,
) {
    val edits = mutableListOf<GraphEdit>()
    val drops = mutableListOf<Pair<PortKey, GraphPoint>>()
    val state = GraphEditorState(graph, schema, filter = { _, e -> edits += e; if (veto) null else e })
    val clipboard = MemoryClipboard()
    val graph: Graph get() = state.graph
    val selection: GraphSelection get() = state.selection
    val viewport: GraphViewport get() = state.viewport
}

/**
 * The editor in a fixed-size box. Snapping is off unless asked for, so pointer and keyboard moves land where the
 * stage-1 tests expect; the snapping tests turn it on. [hook]: whether wires dropped on the canvas go to the
 * harness (true) or open the built-in add-node menu (false).
 */
@Composable
fun HostEditor(
    h: Harness,
    readOnly: Boolean = false,
    enabled: Boolean = true,
    snapToGrid: Boolean = false,
    minimap: Boolean = false,
    hook: Boolean = true,
    nodeContent: (@Composable GraphNodeScope.() -> Unit)? = null,
) {
    CompositionLocalProvider(LocalClipboard provides h.clipboard) {
        Box(Modifier.size(VIEW_W.dp, VIEW_H.dp)) {
            GraphEditor(
                h.state, Modifier.fillMaxSize(), readOnly = readOnly, enabled = enabled,
                onWireDroppedOnCanvas = if (hook) { from, at -> h.drops += from to at } else null,
                snapToGrid = snapToGrid, minimap = minimap, nodeContent = nodeContent,
            )
        }
    }
}

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.showEditor(
    h: Harness,
    readOnly: Boolean = false,
    dark: Boolean = false,
    snapToGrid: Boolean = false,
    minimap: Boolean = false,
    hook: Boolean = true,
    content: (@Composable () -> Unit)? = null,
) {
    setBtContent(dark = dark) { content?.invoke() ?: HostEditor(h, readOnly, snapToGrid = snapToGrid, minimap = minimap, hook = hook) }
    waitForIdle()
}

/** The test host has no system clipboard: an in-memory one. */
@OptIn(ExperimentalComposeUiApi::class)
class MemoryClipboard : Clipboard {
    var entry: ClipEntry? = null
    override suspend fun getClipEntry(): ClipEntry? = entry
    override suspend fun setClipEntry(clipEntry: ClipEntry?) { entry = clipEntry }
    override val nativeClipboard: NativeClipboard get() = error("no native clipboard in tests")

    var text: String?
        get() = entry?.asAwtTransferable?.getTransferData(DataFlavor.stringFlavor) as String?
        set(value) { entry = value?.let { ClipEntry(StringSelection(it)) } }
}

fun ComposeUiTest.canvas(): SemanticsNodeInteraction = onNode(hasContentDescription(GraphEditorDefaults.LABEL) and isFocusable())

/** The platform's primary shortcut modifier: Cmd on macOS, Ctrl elsewhere. */
val primaryKey: Key get() = if (BtPlatform.isMac) Key.MetaLeft else Key.CtrlLeft

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.press(key: Key, modifier1: Key? = null, modifier2: Key? = null) {
    val modifiers = listOfNotNull(modifier1, modifier2)
    canvas().performKeyInput {
        fun go(i: Int) {
            if (i == modifiers.size) pressKey(key) else withKeyDown(modifiers[i]) { go(i + 1) }
        }
        go(0)
    }
    waitForIdle()
}

fun ComposeUiTest.pressAll(k1: Key, k2: Key? = null, k3: Key? = null, k4: Key? = null) = listOfNotNull(k1, k2, k3, k4).forEach { press(it) }

/** The canvas's state description: the summary, then the last announcement. */
fun ComposeUiTest.announced(): String = canvas().fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription) ?: ""
