package org.boxtheta.ui.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import org.boxtheta.ui.components.BtWindow
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonVariant
import org.boxtheta.ui.components.Dialog
import org.boxtheta.ui.components.MenuBarItem
import org.boxtheta.ui.components.MenuBarMenu
import org.boxtheta.ui.components.MenuShortcut
import org.boxtheta.ui.components.ScrollArea
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtAcknowledgements
import org.boxtheta.ui.theme.BtPlatform
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.BtTokensInfo
import org.boxtheta.ui.theme.isBtSystemDark

/** Opens the gallery: the system's light or dark appearance by default, reduced motion from the macOS setting; both switchable in the window. */
fun main() {
    // Before AWT starts: the macOS title bar follows the system's light or dark appearance.
    System.setProperty("apple.awt.application.appearance", "system")
    // Before any window: lets menus, tooltips and dialogs draw above the Terminal page's screen.
    org.boxtheta.ui.terminal.TerminalInterop.enableOverlayBlending()
    BtTokensInfo.warnings.forEach { System.err.println("[tokens] $it") }
    val systemReducedMotion = BtPlatform.reducedMotion()
    application {
        var theme by remember { mutableStateOf(GalleryTheme.System) }
        var reducedMotion by remember { mutableStateOf(systemReducedMotion) }
        var page by remember { mutableStateOf(GalleryPages.all.first().name) }
        var about by remember { mutableStateOf(false) }
        val systemDark = isBtSystemDark()
        val dark = when (theme) {
            GalleryTheme.System -> systemDark
            GalleryTheme.Light -> false
            GalleryTheme.Dark -> true
        }
        val menus = galleryMenus(
            theme = theme,
            onTheme = { theme = it },
            reducedMotion = reducedMotion,
            onReducedMotion = { reducedMotion = it },
            onPage = { page = it },
            page = page,
            onAbout = { about = true },
            onQuit = ::exitApplication,
        )
        BtWindow(
            onCloseRequest = ::exitApplication,
            state = rememberWindowState(size = DpSize(1360.dp, 900.dp)),
            title = "BoxTheta component gallery",
            menuBar = menus,
            dark = dark,
            reducedMotion = reducedMotion,
        ) {
            LaunchedEffect(Unit) {
                val frame = if (window.isUndecorated) "custom" else "native"
                println("gallery: window open, ${GalleryPages.all.size} page(s), reduced motion $reducedMotion, theme $theme (system is ${if (systemDark) "dark" else "light"}), $frame frame")
            }
            GalleryApp(page, { page = it }, theme, { theme = it }, reducedMotion, { reducedMotion = it })
            Dialog(
                title = "BoxTheta component gallery",
                open = about,
                onClose = { about = false },
                actions = { Button("Close", { about = false }, variant = ButtonVariant.Primary) },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(Bt.space.space3)) {
                    BtText(
                        "The BoxTheta desktop components in Compose Multiplatform: ${GalleryPages.all.size} pages, " +
                            "each with the design system's reference instances and every remaining state.",
                    )
                    // What an application built on the library shows in its own About dialog: the acknowledgements
                    // and licence texts in a 280 dp block with a scrollbar (a Tab stop of its own: the text has
                    // nothing focusable).
                    ScrollArea(Modifier.heightIn(max = 280.dp), gutter = true, label = "Acknowledgements") {
                        BtText(
                            BtAcknowledgements.text(includeLicenseTexts = true),
                            style = Bt.type.caption,
                            color = Bt.colors.inkMuted,
                        )
                    }
                }
            }
        }
    }
}

/**
 * The gallery's menu bar: File (Quit), View (Theme as radio items in a submenu, Reduced motion as a toggle),
 * Go (previous and next page, first and last, a submenu of the pages beyond the design system) and Help (About).
 */
private fun galleryMenus(
    theme: GalleryTheme,
    onTheme: (GalleryTheme) -> Unit,
    reducedMotion: Boolean,
    onReducedMotion: (Boolean) -> Unit,
    page: String,
    onPage: (String) -> Unit,
    onAbout: () -> Unit,
    onQuit: () -> Unit,
): List<MenuBarMenu> {
    val pages = GalleryPages.all
    val at = pages.indexOfFirst { it.name == page }.coerceAtLeast(0)
    fun go(i: Int) = onPage(pages[i.coerceIn(0, pages.lastIndex)].name)
    return listOf(
        MenuBarMenu("File", 'F', listOf(MenuBarItem.Action("Quit", onQuit, MenuShortcut(Key.Q), mnemonic = 'Q'))),
        MenuBarMenu("View", 'V', listOf(
            MenuBarItem.Submenu("Theme", GalleryTheme.entries.map { t ->
                MenuBarItem.Radio(t.name, theme == t, { onTheme(t) }, mnemonic = t.name.first())
            }, mnemonic = 'T'),
            MenuBarItem.Separator,
            MenuBarItem.Toggle("Reduced motion", reducedMotion, onReducedMotion, mnemonic = 'R'),
        )),
        MenuBarMenu("Go", 'G', listOf(
            MenuBarItem.Action("Previous page", { go(at - 1) }, MenuShortcut(Key.LeftBracket), mnemonic = 'P', enabled = at > 0),
            MenuBarItem.Action("Next page", { go(at + 1) }, MenuShortcut(Key.RightBracket), mnemonic = 'N', enabled = at < pages.lastIndex),
            MenuBarItem.Separator,
            MenuBarItem.Action("First page", { go(0) }, mnemonic = 'F'),
            MenuBarItem.Action("Last page", { go(pages.lastIndex) }, mnemonic = 'L'),
            MenuBarItem.Submenu("Beyond the design system", GalleryPages.withoutBrowserReference.toList().map { name ->
                MenuBarItem.Action(name, { onPage(name) })
            }, mnemonic = 'B'),
        )),
        MenuBarMenu("Help", 'H', listOf(MenuBarItem.Action("About BoxTheta gallery…", onAbout, mnemonic = 'A'))),
    )
}
