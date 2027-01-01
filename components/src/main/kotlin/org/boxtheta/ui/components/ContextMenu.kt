package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.PopupPositionProvider
import org.boxtheta.ui.components.primitives.OverlayDismissReason
import org.boxtheta.ui.components.primitives.PositionedOverlay
import org.boxtheta.ui.components.primitives.rememberRovingFocusState
import org.boxtheta.ui.theme.BtSpace
import java.awt.event.KeyEvent as AwtKeyEvent

/** ContextMenu values without a token (bundle.js `ContextMenu`). */
private object ContextMenuSpec {
    /** The accessible name when none is given. */
    val DEFAULT_LABEL: String get() = Texts.controls.contextMenu.label

    /** Frames the menu tries to focus its first item in (a popup's focus owner may attach a frame late). */
    const val FOCUS_ATTEMPTS = 4
}

/**
 * Places the menu's top-left corner at [position] (window px), or in a right-to-left layout its top-right one, moved
 * back inside the window with [marginPx] to spare: bundle.js `Math.max(4, Math.min(x, innerWidth - width - 4))`, and
 * the same for y.
 */
private class ContextMenuPositionProvider(private val position: IntOffset, private val marginPx: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset =
        IntOffset(
            maxOf(
                marginPx,
                minOf(
                    if (layoutDirection == LayoutDirection.Rtl) position.x - popupContentSize.width else position.x,
                    windowSize.width - popupContentSize.width - marginPx,
                ),
            ),
            maxOf(marginPx, minOf(position.y, windowSize.height - popupContentSize.height - marginPx)),
        )
}

/**
 * Whether this is the key that asks for a context menu: the Menu key, or Shift+F10. It is so for going down and for going
 * up, and whatever other modifiers are held. For a menu of the application's own; the components of the library ask the
 * same.
 *
 * Compose's `Key.Menu` alone does not do: on the desktop the Menu key comes as `Key(KeyEvent.VK_CONTEXT_MENU)`, the code
 * that Java has for it, which `Key.Menu` does not have. Both are taken here.
 */
public val KeyEvent.isContextMenuKey: Boolean
    get() = key.nativeKeyCode == AwtKeyEvent.VK_CONTEXT_MENU || key == Key.Menu || (key == Key.F10 && isShiftPressed)

/**
 * The [Menu] list opened at a point, placed by the app: at [position] (window coordinates; CSS px are dp)
 * while it is non-null, closed while it is null. The point is the menu's top-left corner; in a right-to-left layout
 * its top-right one, and the menu opens to the left of the pointer. This is how a row of a [TreeView] or [DataTable]
 * opens it from its own handler (convert their pixel positions with `LocalDensity`). [onClose] asks the owner to set
 * [position] to null: after Esc, Tab, a click outside, a window resize or a chosen item.
 *
 * [items] are the same as [Menu]'s; when one is chosen the menu closes, then its own `onSelect` runs and [onSelect] with
 * its id. So [onClose] comes before them: what the menu was opened for has to outlast it, if they go by that. The menu
 * stays 4 px inside the window, takes focus on its first enabled item, and the focus the window had
 * is back where it was when it closes. ↑/↓ move and wrap over disabled items, Home/End go to the first/last,
 * Enter or Space choose. [label] names it for assistive technology. Use it as a shortcut only: every item
 * must also be reachable from a visible control.
 */
@Composable
public fun ContextMenu(
    items: List<MenuItem>,
    position: DpOffset?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit = {},
    label: String = ContextMenuSpec.DEFAULT_LABEL,
) {
    ContextMenuList(items, position, onClose, onSelect, label, modifier)
}

/**
 * A region ([content]) that opens the [Menu] list [items] on a secondary-button click, at the pointer, and on
 * the context-menu key or Shift+F10 pressed while focus is inside it, under the region's lower corner at the
 * start (the web version uses the focused element's corner; Compose does not expose which element that is).
 * Otherwise as the [ContextMenu] placed by the app: it closes on Esc, Tab, a click outside, a window resize
 * or a chosen item, and [onClose] is told. [defaultPosition] opens it at that window point to start with.
 */
@Composable
public fun ContextMenu(
    items: List<MenuItem>,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit = {},
    label: String = ContextMenuSpec.DEFAULT_LABEL,
    defaultPosition: DpOffset? = null,
    onClose: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    var position by remember { mutableStateOf(defaultPosition) }
    val density = LocalDensity.current
    val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val currentOnClose by rememberUpdatedState(onClose)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    fun openAt(windowPx: Offset) {
        position = with(density) { DpOffset(windowPx.x.toDp(), windowPx.y.toDp()) }
    }

    Box(
        modifier
            .onGloballyPositioned { coordinates[0] = it }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        if (e.type != PointerEventType.Press || !e.buttons.isSecondaryPressed) continue
                        val change = e.changes.firstOrNull() ?: continue
                        if (change.isConsumed) continue
                        change.consume()
                        val c = coordinates[0]
                        openAt(if (c != null && c.isAttached) c.localToWindow(change.position) else change.position)
                    }
                }
            }
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown || !e.isContextMenuKey) return@onKeyEvent false
                val c = coordinates[0]
                val bounds = if (c != null && c.isAttached) c.boundsInWindow() else null
                openAt(if (bounds != null) Offset(if (rtl) bounds.right else bounds.left, bounds.bottom) else Offset.Zero)
                true
            },
    ) {
        content()
        ContextMenuList(items, position, onClose = { position = null; currentOnClose() }, onSelect, label, Modifier)
    }
}

/** The open list at [position] (null: closed), shared by both forms of [ContextMenu]. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ContextMenuList(
    items: List<MenuItem>,
    position: DpOffset?,
    onClose: () -> Unit,
    onSelect: (String) -> Unit,
    label: String,
    modifier: Modifier,
) {
    val roving = rememberRovingFocusState()
    val focusedIndex = remember { mutableIntStateOf(-1) }
    val pointer = remember { MenuPointer() }
    val close by rememberUpdatedState(onClose)
    val density = LocalDensity.current

    // Close on a resize of the window, as bundle.js does on `resize`.
    val windowSize = LocalWindowInfo.current.containerSize
    val sizeAtOpen = remember { arrayOfNulls<IntSize>(1) }
    LaunchedEffect(position, windowSize) {
        if (position == null) {
            sizeAtOpen[0] = null
        } else if (sizeAtOpen[0] == null) {
            sizeAtOpen[0] = windowSize
        } else if (sizeAtOpen[0] != windowSize) {
            close()
        }
    }

    fun activate(action: MenuItem.Action) {
        if (!action.enabled) return
        // Closed first, as MenuBar does it: what is chosen may not return for long (a FileDialog), and may open this menu again.
        close()
        action.onSelect?.invoke()
        onSelect(action.id)
    }

    val at = position ?: DpOffset.Zero
    val px = with(density) { IntOffset(at.x.roundToPx(), at.y.roundToPx()) }
    val marginPx = with(density) { BtSpace.space1.roundToPx() }
    val provider = remember(px, marginPx) { ContextMenuPositionProvider(px, marginPx) }
    PositionedOverlay(
        open = position != null,
        positionProvider = provider,
        // A press in an open submenu is outside this list's layer: it must not close the menu.
        onDismissRequest = { reason -> if (reason != OverlayDismissReason.OutsideClick || !pointer.inAny) close() },
        focusable = true,
        onKeyEvent = { e ->
            // Reached only when no item has focus (the item group handles arrows itself).
            if (e.type != KeyEventType.KeyDown) false else when (e.key) {
                Key.DirectionDown, Key.MoveHome -> { roving.focus(roving.firstEnabled()); true }
                Key.DirectionUp, Key.MoveEnd -> { roving.focus(roving.lastEnabled()); true }
                else -> false
            }
        },
    ) {
        LaunchedEffect(position) {
            // Focus the first enabled item; retry while the popup's focus owner attaches.
            repeat(ContextMenuSpec.FOCUS_ATTEMPTS) {
                roving.focus(roving.firstEnabled())
                withFrameNanos { }
                if (focusedIndex.intValue >= 0) return@LaunchedEffect
            }
        }
        MenuList(
            items = items,
            roving = roving,
            focusedIndex = focusedIndex,
            onActivate = ::activate,
            onTab = { close() }, // bundle.js: Tab closes and focus goes back, it does not move on
            modifier = modifier.semantics { contentDescription = label },
            markFocusOnlyWhenVisible = true,
            pointer = pointer,
        )
    }
}
