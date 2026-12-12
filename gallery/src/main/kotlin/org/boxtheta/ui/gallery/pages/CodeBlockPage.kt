package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.CodeBlock
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.BtSceneInput
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.BtSpace

private const val COPIED_TAG = "codeblock-copied"

val CodeBlockPage = GalleryPage(
    name = "CodeBlock",
    reference = { CodeBlockReference() },
    states = { CodeBlockStates() },
    // Clicks Copy on one block (with an in-memory clipboard) so the states render shows "Copied".
    statesInputs = listOf(BtSceneInput.Click(COPIED_TAG)),
)

private const val TOP_SV = "dma_core #(.DATA_WIDTH(64)) u_dma (\n  .clk_s(clk_s), .clk_m(clk_m), .rst_n(rst_n),\n  .irq_o(irq)\n);"

/** design-system/components/CodeBlock/preview.html, instance for instance (`.bt-stack`). */
@Composable
fun CodeBlockReference() {
    BtStackLayout {
        CodeBlock(TOP_SV, filename = "top.sv", language = "SystemVerilog", lineNumbers = true)
    }
}

/** A clipboard that keeps the copy in memory: headless renders have no system clipboard. */
private class GalleryClipboard : Clipboard {
    var entry: ClipEntry? = null
    override suspend fun getClipEntry(): ClipEntry? = entry
    override suspend fun setClipEntry(clipEntry: ClipEntry?) { entry = clipEntry }
}

/** Header variants, no line numbers, a command, a line too long for the block, and the Copy button's states. */
@Composable
fun CodeBlockStates() {
    BtStackLayout {
        StatesSection("No header (neither filename nor language) · filename only · language only") {
            CodeBlock("bt-cli sim --top dma_core --seed 42")
            CodeBlock("set_property PACKAGE_PIN E3 [get_ports clk]\nset_property IOSTANDARD LVCMOS33 [get_ports clk]", filename = "pins.xdc")
            CodeBlock("$ make sim TOP=dma_core", language = "shell")
        }
        StatesSection("Line numbers off · on (3ch column, not selectable) · ten lines and more") {
            CodeBlock(TOP_SV, filename = "top.sv", language = "SystemVerilog")
            CodeBlock((1..12).joinToString("\n") { "assign q[$it] = d[$it] & en;" }, filename = "mask.sv", language = "SystemVerilog", lineNumbers = true)
        }
        StatesSection("A line wider than the block scrolls sideways (Tab stop; Left / Right scroll 40 px)") {
            CodeBlock(
                "assign wide = {" + (0 until 40).joinToString(", ") { "bus[$it]" } + "};",
                Modifier.width(520.dp),
                filename = "wide.sv",
                language = "SystemVerilog",
                lineNumbers = true,
            )
        }
        StatesSection("Copy: rest · hover · keyboard focus · Copied (1.6 s after a click)") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
                CodeBlock("make sim", Modifier.width(220.dp), filename = "rest")
                CodeBlock("make sim", Modifier.width(220.dp), filename = "hover", copyInteractionSource = rememberForcedInteraction(ForcedState.Hover))
                CodeBlock("make sim", Modifier.width(220.dp), filename = "focus", copyInteractionSource = rememberForcedInteraction(ForcedState.Focus))
                CompositionLocalProvider(LocalClipboard provides remember { GalleryClipboard() }) {
                    Box {
                        CodeBlock("make sim", Modifier.width(220.dp), filename = "copied")
                        // A click target over the Copy button (its centre: 1 + space-2 + half the 46.8 px button
                        // from the right edge, half the 36 px head from the top); it has no pointer input of its own.
                        Box(Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 28.dp).size(8.dp).testTag(COPIED_TAG))
                    }
                }
            }
        }
    }
}
