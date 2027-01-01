package org.boxtheta.ui.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.MenuBar
import org.boxtheta.ui.components.NumericEntryOptions
import org.boxtheta.ui.components.NumericKeypadPanel
import org.boxtheta.ui.components.Readout
import org.boxtheta.ui.components.Status
import org.boxtheta.ui.components.StatusBar
import org.boxtheta.ui.components.StatusBarAlign
import org.boxtheta.ui.components.StatusBarItem
import org.boxtheta.ui.components.StatusPill
import org.boxtheta.ui.components.TextEntryOptions
import org.boxtheta.ui.components.TextKeyboardPanel
import org.boxtheta.ui.components.TreeNode
import org.boxtheta.ui.components.TreeView
import org.boxtheta.ui.components.WindowTitleBar
import org.boxtheta.ui.components.menuBarKeys
import org.boxtheta.ui.components.rememberMenuBarState
import org.boxtheta.ui.editors.HexEditor
import org.boxtheta.ui.editors.HexRegion
import org.boxtheta.ui.editors.HexRegionTone
import org.boxtheta.ui.editors.Table
import org.boxtheta.ui.editors.TableAlign
import org.boxtheta.ui.editors.TableColumn
import org.boxtheta.ui.editors.TableColumnType
import org.boxtheta.ui.editors.TableEditor
import org.boxtheta.ui.editors.TableEditorState
import org.boxtheta.ui.gallery.pages.HexEditorExample
import org.boxtheta.ui.gallery.pages.PreviewControls
import org.boxtheta.ui.gallery.pages.previewMenus
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtColorTokens
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.system.exitProcess

/** Device pixels per dp of the split screenshots. */
private const val SPLIT_SCALE = 2

/** The `surface` margin around each component. */
private val Margin = 24.dp

/**
 * The on-screen keyboard panels have `space-4` (16 dp) of `surface` padding of their own, so they get only the
 * rest of [Margin] around them: the visible margin around their content is [Margin] too.
 */
private val PanelMargin = Margin - BtSpace.space4

/**
 * One split screenshot: [content] rendered [widthDp] wide in both themes (the height is the light render's, and
 * the dark one is rendered at that height) and joined along the diagonal ([SplitImage]) to `<name>.png`.
 */
internal class SplitScene(val name: String, val widthDp: Int, val content: @Composable () -> Unit)

/** GraphEditor and the charts come last, from src/graph/kotlin GraphPages.kt and src/charts/kotlin ChartsPages.kt. */
private val scenes = listOf(
    SplitScene("Window", 960) { WindowSplit() },
    SplitScene("OnScreenKeyboard", 960) { TextKeyboardSplit() },
    SplitScene("OnScreenKeyboard-numeric", 392) { NumericKeypadSplit() },
    SplitScene("HexEditor", 1016) { HexEditorSplit() },
    SplitScene("TableEditor", 960) { TableEditorSplit() },
) + graphSplitScenes + chartsSplitScenes

/**
 * Renders the desktop-only components headless in the light and the dark theme at 2x and writes each pair, joined
 * along a 45° diagonal (light upper left, dark lower right, the line in light `line-strong`), to
 * `<out>/<Name>.png`. Writes only those files; deletes nothing. `./gradlew splitScreenshots`.
 */
fun main(args: Array<String>) {
    val out = File(args.firstOrNull() ?: "screenshots/split")
    out.mkdirs()
    val line = BtColorTokens.light.lineStrong.toArgb()
    for (scene in scenes) {
        val light = BtRenderer.render(scene.widthDp, dark = false, scale = SPLIT_SCALE) { scene.content() }
        val dark = BtRenderer.render(scene.widthDp, dark = true, scale = SPLIT_SCALE, heightDp = light.heightDp) { scene.content() }
        val joined = SplitImage.compose(decode(light.png), decode(dark.png), line)
        val bytes = ByteArrayOutputStream().also { check(ImageIO.write(joined, "png", it)) { "no PNG writer" } }.toByteArray()
        File(out, "${scene.name}.png").writeBytes(bytes)
        println("splitScreenshots: ${scene.name}.png ${light.widthDp}x${light.heightDp} dp, ${joined.width}x${joined.height} px")
    }
    exitProcess(0) // Skia/AWT helper threads would otherwise keep the JVM alive
}

private fun decode(png: ByteArray) = ImageIO.read(ByteArrayInputStream(png)) ?: error("could not decode a render")

@Composable
internal fun Framed(margin: Dp = Margin, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(margin)) { content() }
}

/**
 * A window as `BtWindow` draws it on Windows and Linux: the title bar with the menu bar (View open) and the window
 * buttons, the 1 px `line-strong` border, and a console's content.
 */
@Composable
private fun WindowSplit() {
    val c = Bt.colors
    val controls = remember { PreviewControls() }
    val menus = remember { previewMenus() }
    val state = rememberMenuBarState()
    LaunchedEffect(Unit) { state.open(1) } // after the bar has handed the state its menus
    Framed {
        Column(
            Modifier.fillMaxWidth().border(BtStroke.strokeHairline, c.lineStrong).padding(BtStroke.strokeHairline).menuBarKeys(state),
        ) {
            WindowTitleBar("Bring-up console", controls, active = true, menuBar = { MenuBar(menus, state, active = true) })
            Row(Modifier.fillMaxWidth().height(216.dp)) {
                // The runs, under the open menu.
                TreeView(
                    WindowSplitRuns, label = "Runs", modifier = Modifier.width(272.dp).padding(BtSpace.space3),
                    defaultExpandedIds = setOf("bringup"), defaultSelectedId = "bringup/3",
                )
                Box(Modifier.width(BtStroke.strokeHairline).fillMaxHeight().background(c.line))
                Column(
                    Modifier.weight(1f).padding(BtSpace.space4),
                    verticalArrangement = Arrangement.spacedBy(BtSpace.space4),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
                        BtText("Bring-up run 3", style = Bt.type.h2, color = c.ink)
                        StatusPill(Status.Caution)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
                        Readout("Core VDD", "0.851", Modifier.weight(1f), unit = "V", state = Status.Nominal, detail = "0.800 – 0.900 V")
                        Readout("Die temp", "71.4", Modifier.weight(1f), unit = "°C", state = Status.Caution, detail = "Warn above 70 °C")
                        Readout("Current", "12.83", Modifier.weight(1f), unit = "A", state = Status.Nominal, detail = "At 12:04:31", live = true)
                    }
                }
            }
            StatusBar(
                listOf(
                    StatusBarItem("Run", "3"),
                    StatusBarItem("Samples", "12 480"),
                    StatusBarItem(null, "Connected to bench-2", align = StatusBarAlign.End),
                ),
            )
        }
    }
}

private val WindowSplitRuns = listOf(
    TreeNode(
        "bringup", "Bring-up",
        listOf(TreeNode("bringup/1", "Run 1"), TreeNode("bringup/2", "Run 2"), TreeNode("bringup/3", "Run 3"), TreeNode("bringup/4", "Run 4")),
    ),
    TreeNode("regression", "Regression", hasChildren = true),
    TreeNode("soak", "Soak tests", hasChildren = true),
)

/** The text keyboard's editor panel: the focused input box with its text selected, the QWERTY keys, the actions. */
@Composable
private fun TextKeyboardSplit() {
    Framed(PanelMargin) {
        TextKeyboardPanel(
            "bring-up 3: core0 VDD sweep, 0.80 to 0.90 V", onConfirm = {}, onCancel = {}, Modifier.width(960.dp - PanelMargin * 2),
            title = "Run name", options = TextEntryOptions(maxLength = 64), autoFocus = true,
        )
    }
}

/** The numeric keypad's editor panel at its own width, with limits, a step and a unit. */
@Composable
private fun NumericKeypadSplit() {
    Framed(PanelMargin) {
        NumericKeypadPanel(
            3.3, onConfirm = {}, onCancel = {}, title = "Supply voltage", autoFocus = true,
            options = NumericEntryOptions(min = 0.0, max = 50.0, step = 0.1, unit = "V"),
        )
    }
}

/** The example record (two bytes changed), labelled regions, a selection inside one of them. */
@Composable
private fun HexEditorSplit() {
    val state = remember { HexEditorExample.state(select = 0x24..0x27) }
    val regions = remember {
        listOf(
            HexRegion(0x00..0x03, "Magic", HexRegionTone.Nominal, "BXTA"),
            HexRegion(0x10..0x1F, "Channel name", HexRegionTone.Neutral, "NUL-padded"),
            HexRegion(0x20..0x2B, "Counters", HexRegionTone.Caution, "three u32"),
        )
    }
    Framed { HexEditor(state, Modifier.fillMaxWidth(), regions = regions) }
}

private object SplitTable {
    private fun hexU32(t: String) = if (t.isEmpty() || t.matches(Regex("0x[0-9A-Fa-f]{1,8}"))) null else "not a hex u32 (0x…)"

    val table = Table(
        listOf(
            TableColumn("name", "Channel", TableColumnType.Text, width = 152.dp, required = true),
            TableColumn("v", "Voltage", TableColumnType.Number("0", "60", 3), width = 152.dp),
            TableColumn("i", "Current", TableColumnType.Number("0", "20", 2), width = 144.dp),
            TableColumn("mode", "Mode", TableColumnType.Choice(listOf("auto", "manual", "off")), width = 120.dp),
            TableColumn("addr", "Register", TableColumnType.Custom("hex u32", ::hexU32, TableAlign.End, placeholder = "0x…"), width = 152.dp),
            TableColumn("on", "Enabled", TableColumnType.Boolean, width = 112.dp),
        ),
        listOf(
            listOf("core0.vdd", "0.850", "12.40", "auto", "0x40021000", "true"),
            listOf("core1.vdd", "0.850", "11.95", "auto", "0x40021004", "true"),
            listOf("io.vddq", "1.200", "3.10", "manual", "0x40021008", "true"),
            listOf("aux.v3v3", "3.300", "0.42", "manual", "0x4002100C", "false"),
            listOf("pll.avdd", "1.800", "0.08", "auto", "0x40021010", "true"),
            listOf("serdes.vdd", "0.900", "2.65", "off", "0x40021014", "false"),
        ),
    )
}

/** Six channels, every column type (a custom one too), zebra rows, a 3 × 3 range selected. */
@Composable
private fun TableEditorSplit() {
    val state = remember { TableEditorState(SplitTable.table).apply { view.select(1, 1, 3, 3) } }
    Framed { TableEditor(state, Modifier.fillMaxWidth(), zebra = true, onImportRequest = {}, onExportRequest = {}) }
}
