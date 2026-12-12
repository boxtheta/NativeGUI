package org.boxtheta.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals

/** `TreeView(loader = …)` (library extension): invalidating lazily loaded children. */
@OptIn(ExperimentalTestApi::class)
class TreeViewLoaderTest {
    private val nodes = listOf(TreeNode("keys", "keys", hasChildren = true), TreeNode("other", "other", hasChildren = true))

    /** Children per node id, as the application has them now; a lazy child of keys is lazy itself. */
    private val data = mutableMapOf(
        "keys" to listOf("keys/a", "keys/b", "keys/c"),
        "keys/b" to listOf("keys/b/x"),
        "other" to listOf("other/1"),
    )
    private val calls = mutableListOf<String>()

    private fun ComposeUiTest.tree(loader: TreeViewLoader, expanded: Set<String>, selected: String? = null) {
        setBtContent {
            TreeView(
                nodes, label = "Keys", modifier = Modifier.testTag("tree").size(280.dp, 360.dp),
                defaultExpandedIds = expanded, defaultSelectedId = selected,
                loadChildren = { id ->
                    calls += id
                    delay(1_000)
                    data.getValue(id).map { TreeNode(it, it.substringAfterLast('/'), hasChildren = it in data) }
                },
                loader = loader,
            )
        }
    }

    private fun ComposeUiTest.row(label: String) = onNode(hasText(label) and hasAnyAncestor(hasTestTag("tree")) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected))
    private fun ComposeUiTest.spinners() = onAllNodes(hasContentDescription("Loading") and hasAnyAncestor(hasTestTag("tree")))
    private fun ComposeUiTest.frames(ms: Long) = mainClock.advanceTimeBy(ms)

    @Test fun anOpenNodeReloadsInPlaceKeepingWhatStillExists() = runComposeUiTest {
        mainClock.autoAdvance = false // the spinner animates forever
        val loader = TreeViewLoader()
        tree(loader, setOf("keys", "keys/b", "other"), selected = "keys/b/x")
        frames(1_100); frames(1_100) // keys and other, then keys/b
        row("x").assertExists()
        onNode(isSelected() and hasText("x")).assertExists()
        assertEquals(listOf("keys", "other", "keys/b"), calls)

        data["keys"] = listOf("keys/b", "keys/c", "keys/d") // a deleted, d added
        loader.invalidate("keys")
        frames(50)
        // Only keys shows the Spinner; its old children (and b's) stay meanwhile: nothing flickers.
        spinners().assertCountEquals(1)
        row("keys").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "${TreeViewSpec.LOADING}, Level 1, 1 of 2"))
        for (l in listOf("a", "b", "c", "x", "1")) row(l).assertExists()
        frames(1_100)
        spinners().assertCountEquals(0)
        row("a").assertDoesNotExist()
        row("d").assertExists()
        // b is still open with its own children (not reloaded), and x is still selected.
        row("x").assertExists()
        onNode(isSelected() and hasText("x")).assertExists()
        assertEquals(listOf("keys", "other", "keys/b", "keys"), calls)
    }

    @Test fun aClosedNodeForgetsItsChildrenAndLoadsThemWhenItOpens() = runComposeUiTest {
        val loader = TreeViewLoader()
        var expanded = setOf("keys")
        setBtContent {
            TreeView(
                nodes, label = "Keys", modifier = Modifier.testTag("tree").size(280.dp, 360.dp),
                expandedIds = expanded, onExpandedChange = { expanded = it },
                loadChildren = { id -> calls += id; delay(10); data.getValue(id).map { TreeNode(it, it.substringAfterLast('/')) } },
                loader = loader,
            )
        }
        waitForIdle()
        row("a").assertExists()
        assertEquals(listOf("keys"), calls)
        loader.invalidate("other") // never loaded: nothing to do
        waitForIdle()
        assertEquals(listOf("keys"), calls)
        data["keys"] = listOf("keys/z")
        loader.invalidateAll()
        waitForIdle()
        assertEquals(listOf("keys", "keys"), calls)
        row("z").assertExists()
        row("a").assertDoesNotExist()
    }

    @Test fun invalidatingWhileLoadingLoadsAgain() = runComposeUiTest {
        mainClock.autoAdvance = false
        val loader = TreeViewLoader()
        tree(loader, setOf("keys"))
        frames(500)
        data["keys"] = listOf("keys/new")
        loader.invalidate("keys")
        frames(600); frames(1_100)
        row("new").assertExists()
        assertEquals(listOf("keys", "keys"), calls)
    }
}
