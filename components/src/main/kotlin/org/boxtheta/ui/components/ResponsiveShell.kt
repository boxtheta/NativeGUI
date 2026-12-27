package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace

/** ResponsiveShell values without a token, and its words. */
public object ResponsiveShellSpec {
    /** The width classes at which the sidebar is a drawer: [BtWidthClass.Compact] only. */
    public val DrawerClasses: Set<BtWidthClass> = setOf(BtWidthClass.Compact)

    /** The button that opens the drawer: SiteHeader's narrow form opens its links with a "Menu" button too. */
    public val MENU_LABEL: String get() = Texts.navigation.shell.menuButton

    /** The drawer's title unless the application gives one. */
    public val DEFAULT_DRAWER_TITLE: String get() = Texts.navigation.shell.drawerTitle

    /** Padding around the Menu button in the compact bar: the Toolbar's (`space-2` × `space-4`), so a toolbar beside it lines up. */
    internal val BarPaddingX = BtSpace.space4
    internal val BarPaddingY = BtSpace.space2

    /** The Drawer body's side padding (`space-6`, `.bt-dialog-body`), which a sidebar in it reaches across to the drawer's edges. */
    internal val DrawerBodyPaddingX = BtSpace.space6
}

/** What the slots of a [ResponsiveShell] can read and do. */
@Stable
public interface ResponsiveShellScope {
    /** The width class of the shell's own width. */
    public val widthClass: BtWidthClass

    /** True while the sidebar is shown in the drawer (else it is docked at the start). */
    public val isDrawer: Boolean

    /**
     * Closes the drawer, returning focus to the Menu button; nothing when the sidebar is docked. A custom sidebar
     * calls it when a navigation item is chosen.
     */
    public fun closeDrawer()
}

private class ResponsiveShellScopeImpl : ResponsiveShellScope {
    override var widthClass: BtWidthClass by mutableStateOf(BtWidthClass.Expanded)
    override val isDrawer: Boolean get() = widthClass in ResponsiveShellSpec.DrawerClasses
    var open: Boolean by mutableStateOf(false)
    override fun closeDrawer() {
        open = false
    }
}

/**
 * An application shell that keeps a sidebar usable at any width (library extension; the design system's Sidebar
 * only becomes a full-width block below `bp-md` and leaves the stacking to the page). From the shell's own width
 * ([BtResponsive]): at [BtWidthClass.Medium] and [BtWidthClass.Expanded] the [sidebar] is docked at the start, full
 * height, with the [topBar] (a Toolbar, say) and the [content] beside it. At [BtWidthClass.Compact] the sidebar
 * leaves the layout and the content gets the whole width: a bar on top holds a Menu button (and the [topBar]
 * after it), and the button opens the sidebar in a [Drawer] docked left, titled [drawerTitle].
 *
 * The drawer is the Drawer: modal, focus trapped inside it, Esc and × close it, and focus returns to the Menu
 * button. Choosing a navigation item should close it: the [sections] overload does that itself; a custom
 * [sidebar] calls [ResponsiveShellScope.closeDrawer]. In the drawer the sidebar sits in a scrolling body, so it
 * must not fill or scroll a height of its own ([ResponsiveShellScope.isDrawer] says where it is). Widening the
 * shell past Compact closes the drawer; focus that was in it goes to the docked sidebar's first item, and focus in
 * the docked sidebar goes to the Menu button when the shell narrows to Compact. The content and top bar keep their state across a change of class. The
 * shell fills the size it is given: give it a bounded height (a window, a Box of fixed height).
 */
@Composable
public fun ResponsiveShell(
    sidebar: @Composable ResponsiveShellScope.() -> Unit,
    modifier: Modifier = Modifier,
    drawerTitle: String = ResponsiveShellSpec.DEFAULT_DRAWER_TITLE,
    topBar: (@Composable ResponsiveShellScope.() -> Unit)? = null,
    content: @Composable ResponsiveShellScope.() -> Unit,
) {
    val scope = remember { ResponsiveShellScopeImpl() }
    val currentContent by rememberUpdatedState(content)
    val currentTopBar by rememberUpdatedState(topBar)
    // Moved, not recreated, between the docked and the compact layout.
    val movableContent = remember { movableContentOf { currentContent(scope) } }
    val movableTopBar = remember { movableContentOf { currentTopBar?.invoke(scope) } }
    val menuButton = remember { FocusRequester() }
    val dockedSidebar = remember { FocusRequester() }
    val focus = remember { ShellFocus() }
    BtResponsive(modifier.btProbe("bt-shell")) { widthClass ->
        scope.widthClass = widthClass
        val drawer = scope.isDrawer
        // Focus in the sidebar when it changes place (a resize across Compact) goes with it: to the docked
        // sidebar, or to the Menu button that opens the drawer; else it would be lost with the removed sidebar.
        if (focus.lastDrawer != null && focus.lastDrawer != drawer) focus.carry = focus.inSidebar
        focus.lastDrawer = drawer
        LaunchedEffect(drawer) {
            if (!focus.carry) return@LaunchedEffect
            focus.carry = false
            withFrameNanos { } // the new layout is attached
            runCatching { (if (drawer) menuButton else dockedSidebar).requestFocus() }
        }
        val trackFocus = Modifier.onFocusChanged { focus.inSidebar = it.hasFocus }
        if (!drawer) {
            scope.open = false
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxHeight().focusRequester(dockedSidebar).then(trackFocus)) { scope.sidebar() }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    if (topBar != null) movableTopBar()
                    Box(Modifier.weight(1f).fillMaxWidth()) { movableContent() }
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                CompactBar(
                    menu = {
                        Button(
                            ResponsiveShellSpec.MENU_LABEL,
                            { scope.open = true },
                            Modifier
                                .focusRequester(menuButton)
                                .semantics { if (scope.open) collapse { scope.open = false; true } else expand { scope.open = true; true } },
                            variant = ButtonVariant.Ghost,
                            size = ButtonSize.Sm,
                        )
                    },
                    bar = if (topBar != null) ({ movableTopBar() }) else null,
                )
                Box(Modifier.weight(1f).fillMaxWidth()) { movableContent() }
            }
            Drawer(
                drawerTitle,
                open = scope.open,
                onClose = { scope.open = false },
                side = if (LocalLayoutDirection.current == LayoutDirection.Rtl) DrawerSide.Right else DrawerSide.Left, // where it is docked
                returnFocus = menuButton,
            ) {
                Box(Modifier.drawerBodyBleed().then(trackFocus)) { scope.sidebar() }
            }
        }
    }
}

/**
 * [ResponsiveShell] with the library's [Sidebar] made from [sections] (with [label], [header], [footer]): sticky
 * when docked, and in the drawer every item also closes the drawer when chosen.
 */
@Composable
public fun ResponsiveShell(
    sections: List<SidebarSection>,
    modifier: Modifier = Modifier,
    label: String = SidebarSpec.DEFAULT_LABEL,
    drawerTitle: String = label,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    topBar: (@Composable ResponsiveShellScope.() -> Unit)? = null,
    content: @Composable ResponsiveShellScope.() -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    ResponsiveShell(
        sidebar = {
            val shown = if (!isDrawer) sections else sections.map { s ->
                s.copy(items = s.items.map { item ->
                    val follow = item.onClick ?: { uriHandler.openUri(item.href) }
                    item.copy(onClick = { follow(); closeDrawer() })
                })
            }
            Sidebar(shown, label = label, sticky = !isDrawer, header = header, footer = footer)
        },
        modifier = modifier,
        drawerTitle = drawerTitle,
        topBar = topBar,
        content = content,
    )
}

/** Where focus was relative to the sidebar, for a change between docked and drawer (not state: read in composition). */
private class ShellFocus {
    var inSidebar = false
    var lastDrawer: Boolean? = null
    var carry = false
}

/**
 * The compact bar: the [menu] button on the Toolbar's ground and rule, then the [bar] (or the same ground to the
 * end), both as tall as the taller of the two.
 */
@Composable
private fun CompactBar(menu: @Composable () -> Unit, bar: (@Composable () -> Unit)?) {
    val c = Bt.colors
    val ground: Modifier = Modifier.background(c.surfaceRaised).bottomRule(c.line)
    Layout(
        contents = listOf(
            {
                Box(
                    ground.padding(horizontal = ResponsiveShellSpec.BarPaddingX, vertical = ResponsiveShellSpec.BarPaddingY),
                    contentAlignment = Alignment.CenterStart,
                ) { menu() }
            },
            { if (bar != null) bar() else Box(ground) },
        ),
        modifier = Modifier.fillMaxWidth(),
    ) { (menuM, barM), constraints ->
        val menu = menuM.first()
        val menuW = menu.maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(constraints.maxWidth)
        val natural = menu.minIntrinsicHeight(menuW)
        val rest = (constraints.maxWidth - menuW).coerceAtLeast(0)
        val barPs = barM.map { it.measure(if (bar != null) Constraints(minWidth = rest, maxWidth = rest, minHeight = natural) else Constraints.fixed(rest, natural)) }
        val h = maxOf(natural, barPs.maxOfOrNull { it.height } ?: 0)
        val menuP = menu.measure(Constraints.fixed(menuW, h))
        layout(constraints.maxWidth, h) {
            menuP.placeRelative(0, 0)
            barPs.forEach { it.placeRelative(menuW, 0) }
        }
    }
}

/** Lets a sidebar in the Drawer's body reach across the body's side padding to the drawer's edges. */
private fun Modifier.drawerBodyBleed(): Modifier = this.layout { measurable, constraints ->
    if (!constraints.hasBoundedWidth) return@layout measurable.measure(constraints).let { p -> layout(p.width, p.height) { p.place(0, 0) } }
    val bleed = ResponsiveShellSpec.DrawerBodyPaddingX.roundToPx()
    val wide = constraints.maxWidth + 2 * bleed
    val p = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))
    layout(constraints.maxWidth, p.height) { p.place(-bleed, 0) }
}
