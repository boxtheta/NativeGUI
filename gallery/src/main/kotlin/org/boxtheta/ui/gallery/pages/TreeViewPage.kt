package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.components.Readout
import org.boxtheta.ui.components.TreeNode
import org.boxtheta.ui.components.TreeView
import org.boxtheta.ui.components.rememberTreeViewLoader
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText

val TreeViewPage = GalleryPage(
    name = "TreeView",
    reference = { TreeViewReference() },
    states = { TreeViewStates() },
)

private val registry = listOf(
    TreeNode(
        "hw", "hw",
        children = listOf(
            TreeNode(
                "hw/net", "net",
                children = listOf(
                    TreeNode(
                        "hw/net/ifaces", "ifaces", count = 2,
                        children = listOf(TreeNode("hw/net/ifaces/eth0", "eth0"), TreeNode("hw/net/ifaces/eth1", "eth1")),
                    ),
                    TreeNode("hw/net/routes", "routes"),
                ),
            ),
            TreeNode("hw/clock", "clock", hasChildren = true),
        ),
    ),
    TreeNode("app", "app", hasChildren = true),
    TreeNode("boot", "boot", disabled = true),
)

/** preview.html `rename`: the same nodes with one label replaced. */
private fun rename(list: List<TreeNode>, id: String, label: String): List<TreeNode> =
    list.map { n -> if (n.id == id) n.copy(label = label) else n.copy(children = n.children?.let { rename(it, id, label) }) }

/** Removes node [id] from [list]; returns the remaining nodes and the removed one. */
private fun detach(list: List<TreeNode>, id: String): Pair<List<TreeNode>, TreeNode?> {
    var found: TreeNode? = null
    val rest = list.mapNotNull { n ->
        if (n.id == id) { found = n; null } else {
            val (kids, f) = n.children?.let { detach(it, id) } ?: (null to null)
            if (f != null) found = f
            n.copy(children = kids ?: n.children)
        }
    }
    return rest to found
}

/** Moves node [id] to the end of [parentId]'s children (the app applies `onMove`; the tree never edits its nodes). */
private fun move(list: List<TreeNode>, id: String, parentId: String): List<TreeNode> {
    val (rest, node) = detach(list, id)
    node ?: return list
    fun insert(l: List<TreeNode>): List<TreeNode> = l.map { n ->
        if (n.id == parentId) n.copy(children = (n.children ?: emptyList()) + node, hasChildren = true)
        else n.copy(children = n.children?.let { insert(it) })
    }
    return insert(rest)
}

/** preview.html `load`: two children after 900 ms. */
private suspend fun load(id: String): List<TreeNode> {
    delay(900)
    return listOf(TreeNode("$id/source", "source"), TreeNode("$id/drift", "drift"))
}

/** design-system/components/TreeView/preview.html, instance for instance. */
@Composable
fun TreeViewReference() {
    var nodes by remember { mutableStateOf(registry) }
    var selected by remember { mutableStateOf("hw/net/ifaces/eth0") }
    Row(
        Modifier.fillMaxWidth().padding(BtSpace.space4),
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space6),
        verticalAlignment = Alignment.Top,
    ) {
        // <div style="width: 280px; height: 360px; border: 1px solid var(--line)"> (content-box: 282 × 362 outside)
        Column(Modifier.border(BtStroke.strokeHairline, Bt.colors.line).padding(BtStroke.strokeHairline).size(280.dp, 360.dp)) {
            TreeView(
                nodes, label = "Registry", mono = true, modifier = Modifier.fillMaxWidth(),
                selectedId = selected, onSelect = { selected = it },
                defaultExpandedIds = setOf("hw", "hw/net", "hw/net/ifaces"),
                loadChildren = ::load,
                onRename = { id, label -> nodes = rename(nodes, id, label) },
            )
        }
        Column(Modifier.width(IntrinsicSize.Max), verticalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
            Readout("Selected", selected.ifEmpty { "—" }, Modifier.fillMaxWidth())
            BtText(
                "Arrow keys move, → and ← open and close, F2 renames. clock and app load their children when opened.",
                Modifier.widthIn(max = 280.dp),
                // <p style="font-size: 14px; line-height: 22px; color: var(--ink-muted)">: the body-sm style.
                style = Bt.type.bodySm,
                color = Bt.colors.inkMuted,
            )
        }
    }
}

private val deep = listOf(
    TreeNode(
        "rtl", "rtl", count = 3,
        children = listOf(
            TreeNode("rtl/dma", "dma_core", children = listOf(TreeNode("rtl/dma/rd", "rd_engine"), TreeNode("rtl/dma/wr", "wr_engine"))),
            TreeNode("rtl/axi", "axi_bridge", disabled = true),
            TreeNode("rtl/irq", "irq_ctrl", hasChildren = true),
        ),
    ),
    TreeNode("tb", "tb", children = listOf(TreeNode("tb/seq", "sequences"), TreeNode("tb/sb", "scoreboard"))),
    TreeNode("docs", "docs"),
)

/** Remaining states: sans labels, no lines, drag-to-move, context menu, renderLabel, lazy children, disabled nodes. */
@Composable
fun TreeViewStates() {
    BtStackLayout {
        StatesSection("Sans labels with lines, a disabled node, irq_ctrl loading its children; drag a row onto another to move it; right-click or Shift+F10 for the context menu") {
            var nodes by remember { mutableStateOf(deep) }
            var log by remember { mutableStateOf("—") }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6)) {
                Column(Modifier.border(BtStroke.strokeHairline, Bt.colors.line).padding(BtStroke.strokeHairline).size(280.dp, 300.dp)) {
                    TreeView(
                        nodes, label = "Design hierarchy", modifier = Modifier.fillMaxWidth(),
                        defaultSelectedId = "rtl/dma/rd",
                        defaultExpandedIds = setOf("rtl", "rtl/dma", "rtl/irq", "tb"),
                        loadChildren = { id -> delay(900); if (id == "rtl/irq") listOf(TreeNode("$id/vec", "vectors")) else emptyList() },
                        onActivate = { log = "activated $it" },
                        onRename = { id, label -> nodes = rename(nodes, id, label); log = "renamed $id → $label" },
                        onMove = { id, parent -> nodes = move(nodes, id, parent); log = "moved $id into $parent" },
                        onContextMenu = { id, p -> log = "context menu on $id at ${p.x.toInt()}, ${p.y.toInt()} px" },
                    )
                }
                BtText(log, Modifier.widthIn(max = 280.dp), style = Bt.type.code, color = Bt.colors.inkMuted)
            }
        }
        StatesSection("Reloading loaded children (library extension): Add key changes the application's data and calls loader.invalidate(\"Software\"); only that node shows the Spinner, its rows stay until the new ones come") {
            val loader = rememberTreeViewLoader()
            val keys = remember { mutableStateListOf("BoxTheta", "Classes", "Policies") }
            var reloads by remember { mutableStateOf(0) }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.Top) {
                Column(Modifier.border(BtStroke.strokeHairline, Bt.colors.line).padding(BtStroke.strokeHairline).size(280.dp, 200.dp)) {
                    TreeView(
                        listOf(TreeNode("Software", "Software", hasChildren = true), TreeNode("System", "System", hasChildren = true)),
                        label = "Registry", mono = true, modifier = Modifier.fillMaxWidth(),
                        defaultExpandedIds = setOf("Software"), defaultSelectedId = "Software/BoxTheta",
                        loadChildren = { id ->
                            if (reloads > 0) delay(700)
                            if (id == "Software") keys.map { TreeNode("$id/$it", it) } else listOf(TreeNode("$id/Setup", "Setup"))
                        },
                        loader = loader,
                    )
                }
                Button("Add key", { keys.add(1, "New Key #${keys.size - 2}"); reloads++; loader.invalidate("Software") }, size = ButtonSize.Sm)
            }
        }
        StatesSection("No connector lines, custom labels (renderLabel), counts") {
            Column(Modifier.border(BtStroke.strokeHairline, Bt.colors.line).padding(BtStroke.strokeHairline).width(280.dp)) {
                TreeView(
                    deep, label = "Outline", mono = true, lines = false, modifier = Modifier.fillMaxWidth(),
                    defaultExpandedIds = setOf("rtl", "tb"),
                    renderLabel = { n ->
                        BtText(if (n.children != null) "${n.label}/" else n.label, maxLines = 1)
                    },
                )
            }
        }
    }
}
