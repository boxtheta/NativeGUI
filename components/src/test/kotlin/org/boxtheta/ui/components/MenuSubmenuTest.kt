package org.boxtheta.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.MenuKey
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** [MenuItem.Submenu] (library extension) in [ContextMenu] and [Menu]. */
@OptIn(ExperimentalTestApi::class)
class MenuSubmenuTest {
    private val selected = mutableListOf<String>()
    private var closes = 0

    private fun items() = listOf(
        MenuItem.Action("modify", "Modify…"),
        MenuItem.Submenu(
            "new", "New",
            listOf(
                MenuItem.Action("key", "Key", onSelect = { selected += "item:key" }),
                MenuItem.Separator,
                MenuItem.Action("sz", "String value"),
                MenuItem.Submenu("more", "More", listOf(MenuItem.Action("qword", "QWORD value"))),
            ),
        ),
        MenuItem.Submenu("off", "Disabled", listOf(MenuItem.Action("x", "X")), enabled = false),
        MenuItem.Separator,
        MenuItem.Action("delete", "Delete", danger = true),
    )

    private fun ComposeUiTest.region() {
        setBtContent {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                ContextMenu(items(), onSelect = { selected += it }, onClose = { closes++ }) {
                    Box(Modifier.fillMaxWidth().height(180.dp).testTag("region").focusable())
                }
            }
        }
    }

    private fun ComposeUiTest.item(label: String) = onNode(hasText(label) and hasClickAction())
    private fun SemanticsNodeInteraction.press(a: Key, b: Key? = null) = performKeyInput { listOfNotNull(a, b).forEach { pressKey(it) } }
    private fun ComposeUiTest.open() {
        onNode(hasTestTag("region")).requestFocus()
        onNode(hasTestTag("region")).press(MenuKey)
        waitForIdle()
    }

    @Test fun arrowsSkipTheDisabledSubmenuAndRightOpensOnItsFirstItem() = runComposeUiTest {
        region()
        open()
        item("Modify…").press(Key.DirectionDown)
        item("New").assertIsFocused()
        item("New").press(Key.DirectionDown)
        item("Delete").assertIsFocused() // over the disabled submenu and the separator
        item("Delete").press(Key.DirectionUp)
        item("New").press(Key.DirectionRight)
        waitForIdle()
        // The submenu opens on its first row; focus stays on New, which passes the keys on (as MenuBar does).
        item("Key").assertExists()
        item("New").assertIsFocused()
        item("New").press(Key.DirectionDown, Key.Enter) // over the separator to String value
        waitForIdle()
        assertEquals(listOf("sz"), selected)
    }

    @Test fun leftAndEscCloseOneLevelAndFocusGoesBackToTheRow() = runComposeUiTest {
        region()
        open()
        item("Modify…").press(Key.DirectionDown, Key.Enter)
        waitForIdle()
        item("Key").assertExists()
        item("New").press(Key.DirectionUp, Key.DirectionRight) // wraps to More, opens it
        waitForIdle()
        item("QWORD value").assertExists()
        item("New").press(Key.Escape)
        waitForIdle()
        item("QWORD value").assertDoesNotExist()
        item("Key").assertExists()
        item("New").press(Key.DirectionLeft)
        waitForIdle()
        item("Key").assertDoesNotExist()
        item("New").assertIsFocused()
        assertEquals(0, closes)
        item("New").press(Key.Escape)
        waitForIdle()
        item("New").assertDoesNotExist()
        assertEquals(1, closes)
    }

    @Test fun anActionInASubmenuRunsAsTheMenusOwnAndClosesEverything() = runComposeUiTest {
        region()
        open()
        item("Modify…").press(Key.DirectionDown, Key.DirectionRight)
        waitForIdle()
        item("New").press(Key.Enter)
        waitForIdle()
        assertEquals(listOf("item:key", "key"), selected)
        item("Key").assertDoesNotExist()
        item("Modify…").assertDoesNotExist()
        assertEquals(1, closes)
        onNode(hasTestTag("region")).assertIsFocused()
    }

    @Test fun thePointerOpensASubmenuOnEnteringItsRowAndAClickInsideChooses() = runComposeUiTest {
        region()
        open()
        val row = item("New").fetchSemanticsNode().boundsInRoot
        onAllNodes(isRoot()).onFirst().performMouseInput { moveTo(row.center) }
        waitForIdle()
        item("Key").assertExists()
        // Entering another row closes it.
        val other = item("Modify…").fetchSemanticsNode().boundsInRoot
        onAllNodes(isRoot()).onFirst().performMouseInput { moveTo(other.center) }
        waitForIdle()
        item("Key").assertDoesNotExist()
        onAllNodes(isRoot()).onFirst().performMouseInput { moveTo(row.center) }
        waitForIdle()
        // The list opens beside the row, its first row level with it.
        val key = item("Key").fetchSemanticsNode().boundsInRoot
        assertEquals(row.right, key.left, 1f)
        assertEquals(row.top, key.top, 1f)
        item("String value").performClick()
        waitForIdle()
        assertEquals(listOf("sz"), selected)
        assertEquals(1, closes)
    }

    @Test fun aClickOutsideEveryLevelClosesTheMenu() = runComposeUiTest {
        region()
        open()
        item("New").performClick()
        waitForIdle()
        item("Key").assertExists()
        onAllNodes(isRoot()).onFirst().performMouseInput { click(Offset(700f, 500f)) }
        waitForIdle()
        item("Key").assertDoesNotExist()
        item("New").assertDoesNotExist()
        assertTrue(closes >= 1)
    }

    @Test fun theMenuButtonOpensSubmenusToo() = runComposeUiTest {
        val picked = mutableListOf<String>()
        setBtContent { Menu("Edit", items(), Modifier.testTag("menu"), onSelect = { picked += it }) }
        onNode(hasText("Edit") and hasClickAction()).performClick()
        waitForIdle()
        item("Modify…").press(Key.DirectionDown, Key.DirectionRight)
        waitForIdle()
        item("Key").assertExists()
        item("New").press(Key.DirectionDown, Key.Enter)
        waitForIdle()
        assertEquals(listOf("sz"), picked)
        item("Modify…").assertDoesNotExist()
    }

    @Test fun aMenuWithoutSubmenusDrawsAsBefore() {
        // The look of plain lists is pinned by the reference captures; a submenu row adds a chevron only.
        val r = BtRenderer.render(400, dark = false, scale = 1, heightDp = 300) {
            Menu("Edit", items(), open = true)
        }
        assertEquals(4, r.boxes.count { it.cls == "bt-menu-item" }, "${r.boxes}")
    }
}
