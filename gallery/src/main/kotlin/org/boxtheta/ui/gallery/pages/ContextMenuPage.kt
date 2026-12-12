package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.ContextMenu
import org.boxtheta.ui.components.MenuItem
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.GalleryVariant
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtFrozenAnimations
import org.boxtheta.ui.theme.btFocusRing
import org.boxtheta.ui.theme.btFocusVisibility

val ContextMenuPage = GalleryPage(
    name = "ContextMenu",
    reference = { ContextMenuReference() },
    states = { ContextMenuStates() },
    variants = listOf(GalleryVariant("ContextMenu-open", heightDp = 320) { ContextMenuOpenReference() }),
)

private val nodeItems = listOf(
    MenuItem.Action("new-node", "New node"),
    MenuItem.Action("new-value", "New value"),
    MenuItem.Action("rename", "Rename", shortcut = "F2"),
    MenuItem.Separator,
    MenuItem.Action("delete", "Delete", danger = true, shortcut = "Del"),
)

/** The preview's region: 180 px high (plus its 1px dashed `line-strong` border), text centred in `ink-muted` 14px. */
private val RegionHeight = 180.dp

/** Chrome's dashes for a 1px dashed border, as measured in the reference: 3px on, 2px off. */
private val DashOn = 3.dp
private val DashOff = 2.dp

/** The preview's `<div tabIndex=0>`: a focusable region with a dashed border. */
@Composable
private fun Region(text: String, modifier: Modifier = Modifier) {
    val color = Bt.colors.lineStrong
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Box(
        modifier
            .fillMaxWidth()
            .height(RegionHeight + BtStroke.strokeHairline * 2)
            .btFocusRing(focused, BtRadius.radius0)
            .drawBehind { dashedBorder(color, BtStroke.strokeHairline.toPx(), DashOn.toPx(), DashOff.toPx()) }
            .focusable(interactionSource = source),
        contentAlignment = Alignment.Center,
    ) {
        BtText(text, Modifier.padding(horizontal = BtSpace.space2), style = Bt.type.bodySm, color = Bt.colors.inkMuted, textAlign = TextAlign.Center)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.dashedBorder(color: Color, w: Float, on: Float, off: Float) {
    fun run(length: Float, draw: (Float, Float) -> Unit) {
        var p = 0f
        while (p < length) {
            draw(p, minOf(on, length - p))
            p += on + off
        }
    }
    run(size.width) { p, l -> drawRect(color, Offset(p, 0f), androidx.compose.ui.geometry.Size(l, w)) }
    run(size.width) { p, l -> drawRect(color, Offset(p, size.height - w), androidx.compose.ui.geometry.Size(l, w)) }
    run(size.height) { p, l -> drawRect(color, Offset(0f, p), androidx.compose.ui.geometry.Size(w, l)) }
    run(size.height) { p, l -> drawRect(color, Offset(size.width - w, p), androidx.compose.ui.geometry.Size(w, l)) }
}

@Composable
private fun Demo(defaultPosition: DpOffset? = null) {
    var last by remember { mutableStateOf("—") }
    ContextMenu(nodeItems, onSelect = { last = it }, defaultPosition = defaultPosition) {
        Region("Right-click here, or focus and press the context-menu key. Last choice: $last")
    }
}

/** design-system/components/ContextMenu/preview.html, instance for instance (closed, as written). */
@Composable
fun ContextMenuReference() {
    BtStackLayout { Demo() }
}

/**
 * reference/components.json `ContextMenu-open`: a right-click at (120, 40) inside the region, so the list opens
 * at (136, 56) with its first item focused but not marked (pointer focus is not `:focus-visible`). A headless
 * variant takes no input: the menu opens at that point with `defaultPosition`, and the pointer modality the
 * right-click would set is set here.
 */
@Composable
fun ContextMenuOpenReference() {
    val visibility = btFocusVisibility
    LaunchedEffect(visibility) { visibility.keyboardModality = false }
    BtStackLayout { Demo(defaultPosition = DpOffset(136.dp, 56.dp)) }
}

/** Opens [items] at [offset] from this box's top-left corner in headless renders; in the window it stays closed. */
@Composable
private fun PlacedDemo(items: List<MenuItem>, offset: DpOffset, height: Dp, label: String) {
    val headless = LocalBtFrozenAnimations.current
    val density = LocalDensity.current
    var origin by remember { mutableStateOf<DpOffset?>(null) }
    Box(
        Modifier
            .width(320.dp)
            .height(height)
            .onGloballyPositioned { c ->
                val p = c.positionInWindow()
                origin = with(density) { DpOffset(p.x.toDp(), p.y.toDp()) }
            },
    ) {
        BtText(label, style = Bt.type.bodySm, color = Bt.colors.inkMuted)
        val at = origin
        ContextMenu(
            items,
            position = if (headless && at != null) DpOffset(at.x + offset.x, at.y + offset.y) else null,
            onClose = {},
        )
    }
}

/** Opened from the keyboard (first item focused and marked), a menu with a disabled item, and the live region. */
@Composable
fun ContextMenuStates() {
    BtStackLayout {
        StatesSection("Placed by the app (TreeView/DataTable rows): first enabled item focused from the keyboard, disabled item at 40 %") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6)) {
                PlacedDemo(
                    listOf(
                        MenuItem.Action("open", "Open", shortcut = "↵"),
                        MenuItem.Action("copy", "Copy path", shortcut = "⌘C"),
                        MenuItem.Action("move", "Move to…", enabled = false),
                        MenuItem.Separator,
                        MenuItem.Action("remove", "Remove", danger = true, shortcut = "Del"),
                    ),
                    DpOffset(24.dp, 28.dp),
                    height = 200.dp,
                    label = "Row actions at (24, 28)",
                )
            }
        }
        StatesSection("Live: right-click the region, or focus it and press the context-menu key or Shift+F10") {
            Demo()
        }
        StatesSection("Submenus (library extension): MenuItem.Submenu rows carry MenuBar's chevron; → or Enter opens, ← or Esc closes one level, the pointer opens on entering the row") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6)) {
                PlacedDemo(
                    listOf(
                        MenuItem.Action("modify", "Modify…", shortcut = "↵"),
                        MenuItem.Submenu(
                            "new", "New",
                            listOf(
                                MenuItem.Action("key", "Key"),
                                MenuItem.Separator,
                                MenuItem.Action("sz", "String value"),
                                MenuItem.Action("dword", "DWORD (32-bit) value"),
                                MenuItem.Submenu("more", "More types", listOf(MenuItem.Action("multi", "Multi-string value"), MenuItem.Action("bin", "Binary value"))),
                            ),
                        ),
                        MenuItem.Submenu("perm", "Permissions", listOf(MenuItem.Action("x", "Edit…")), enabled = false),
                        MenuItem.Separator,
                        MenuItem.Action("delete", "Delete", danger = true, shortcut = "Del"),
                    ),
                    DpOffset(24.dp, 28.dp),
                    height = 220.dp,
                    label = "Registry key actions",
                )
            }
        }
    }
}
