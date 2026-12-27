package org.boxtheta.ui.components

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.window.setContent
import org.boxtheta.ui.testkit.setBtContent
import java.awt.Component
import javax.swing.JMenu
import javax.swing.JMenuBar
import javax.swing.JMenuItem
import javax.swing.plaf.basic.BasicHTML
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The menus as the system menu bar gets them: Swing's own classes, built from [MenuBarMenu]s in no window (headless).
 * No label here has an image, so that a test that fails fetches nothing.
 */
@OptIn(ExperimentalTestApi::class)
class NativeMenuBarTest {
    private var menus by mutableStateOf(emptyList<MenuBarMenu>())

    private fun ComposeUiTest.show(vararg shown: MenuBarMenu): JMenuBar {
        menus = shown.toList()
        val bar = JMenuBar()
        setBtContent {
            val parent = rememberCompositionContext()
            DisposableEffect(Unit) {
                val composition = bar.setContent(parent) { NativeMenus(menus) }
                onDispose { composition.dispose() }
            }
        }
        waitForIdle()
        return bar
    }

    /** Every entry of [this] that has a text, menus included, outermost first. */
    private fun JMenuBar.entries(): List<JMenuItem> {
        fun under(c: Component): List<JMenuItem> = when (c) {
            is JMenu -> listOf(c) + c.menuComponents.flatMap(::under)
            is JMenuItem -> listOf(c)
            else -> emptyList()
        }
        return components.flatMap(::under)
    }

    /** One menu holding an entry of each kind, all labelled [label], as is the menu itself. */
    private fun ofEachKind(label: String) = MenuBarMenu(
        label,
        items = listOf(
            MenuBarItem.Action(label, {}),
            MenuBarItem.Toggle(label, false, {}),
            MenuBarItem.Radio(label, false, {}),
            MenuBarItem.Separator,
            MenuBarItem.Submenu(label, listOf(MenuBarItem.Action(label, {}))),
        ),
    )

    private fun assertPlain(label: String, bar: JMenuBar) {
        val entries = bar.entries()
        assertEquals(6, entries.size, "a menu, an action, a toggle, a radio item, a submenu and its action")
        for (e in entries) {
            assertNull(e.getClientProperty(BasicHTML.propertyKey), "${e.javaClass.simpleName} lays out $label as HTML")
            assertEquals(label, e.text.removePrefix("\u200B"), "nothing that shows is added")
        }
    }

    @Test fun noEntryReadsItsLabelAsHtml() = runComposeUiTest {
        val bar = show(ofEachKind("<html><b>run</b>"))
        assertPlain("<html><b>run</b>", bar)
    }

    @Test fun norWithTheTagInAnyCase() = runComposeUiTest {
        val bar = show(ofEachKind("<HTML>run"))
        assertPlain("<HTML>run", bar)
        menus = listOf(ofEachKind("<hTmL>"))
        waitForIdle()
        assertPlain("<hTmL>", bar)
    }

    @Test fun norWhenTheLabelBecomesOneLater() = runComposeUiTest {
        val bar = show(ofEachKind("run"))
        menus = listOf(ofEachKind("<html>run"))
        waitForIdle()
        assertPlain("<html>run", bar)
    }

    @Test fun anyOtherLabelIsAsGiven() = runComposeUiTest {
        val bar = show(ofEachKind("Open…"))
        for (label in listOf("Open…", "<html", "<htm>", " <html>", "Run <html>", "<b>run</b>")) {
            menus = listOf(ofEachKind(label))
            waitForIdle()
            assertEquals(List(6) { label }, bar.entries().map { it.text })
        }
    }
}
