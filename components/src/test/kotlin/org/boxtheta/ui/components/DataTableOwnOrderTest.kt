package org.boxtheta.ui.components

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Rows that the application sorts (`sortsRows = false`), the focus it gives them (`rowsFocus`), and cells whose value is state. */
@OptIn(ExperimentalTestApi::class)
class DataTableOwnOrderTest {
    /** The numbers from 0, each made when it is asked for; [asked] counts how often. */
    private class Numbers(override val size: Int) : AbstractList<Int>() {
        var asked = 0
        override fun get(index: Int): Int = index.also { asked++ }
        override fun equals(other: Any?) = this === other
        override fun hashCode() = System.identityHashCode(this)
    }

    private val columns = listOf(
        DataTableColumn<Int>("n", "Number", { it }, numeric = true, sortable = true),
        DataTableColumn("name", "Name", { "row $it" }, mono = true, sortable = true),
    )

    /** The descriptions of the rows on screen, from the top. */
    private fun ComposeUiTest.rows(): List<String> =
        onAllNodes(hasAnyAncestor(hasTestTag("t")) and SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionItemInfo)).fetchSemanticsNodes()
            .filter { it.layoutInfo.isPlaced }.sortedBy { it.positionInRoot.y }.map { it.config[SemanticsProperties.ContentDescription].single() }

    private fun ComposeUiTest.head(name: String) =
        onNode(hasAnyAncestor(hasTestTag("t")) and hasText(name, ignoreCase = true) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick))

    @Test fun theRowsStayInTheOrderGivenAndTheHeaderShowsAndReportsTheSort() = runComposeUiTest {
        var sort by mutableStateOf<DataTableSort?>(null)
        setBtContent {
            DataTable(
                columns, listOf(3, 1, 2), { it }, Modifier.width(400.dp).height(300.dp).testTag("t"),
                sort = sort, onSortChange = { sort = it }, sortsRows = false,
            )
        }
        fun order() = rows().map { it.substringAfterLast(' ') }
        assertEquals(listOf("3", "1", "2"), order())
        head("Name").performClick()
        waitForIdle()
        assertEquals(DataTableSort("name", SortDirection.Asc), sort)
        head("Name").assert(hasStateDescription(DataTableSpec.SORTED_ASC))
        head("Name").performClick()
        waitForIdle()
        assertEquals(DataTableSort("name", SortDirection.Desc), sort)
        assertEquals(listOf("3", "1", "2"), order(), "to sort them is the application's part")
    }

    @Test fun aMillionRowsAreMadeOnlyAsTheyAreShown() = runComposeUiTest {
        val numbers = Numbers(1_000_000)
        var sort by mutableStateOf(DataTableSort("n"))
        setBtContent {
            DataTable(
                columns, numbers, { it }, Modifier.width(400.dp).height(300.dp).testTag("t"),
                sort = sort, onSortChange = { sort = it }, sortsRows = false,
            )
        }
        waitForIdle()
        assertTrue(numbers.asked < 2_000, "${numbers.asked} rows were asked for")
        val before = numbers.asked
        head("Number").performClick()
        waitForIdle()
        assertTrue(numbers.asked - before < 2_000, "${numbers.asked - before} more were for the sign")
    }

    @Test fun theApplicationGivesTheRowsTheFocus() = runComposeUiTest {
        val focus = FocusRequester()
        for (virtualize in listOf(false, true)) {
            var selected by mutableStateOf<Any?>(null)
            setBtContent {
                DataTable(
                    columns, remember { List(30) { it } }, { it }, Modifier.width(400.dp).height(300.dp).testTag("t"),
                    selectedId = selected, onSelect = { selected = it }, virtualize = virtualize, rowsFocus = focus,
                )
            }
            runOnIdle { focus.requestFocus() }
            onNode(isRoot()).performKeyInput { pressKey(Key.DirectionDown) }
            waitForIdle()
            assertEquals(1, selected, "virtualize = $virtualize")
        }
    }

    @Test fun aRowIsReadAsItsCellsAreNow() = runComposeUiTest {
        var moved by mutableLongStateOf(0)
        val places = listOf(DataTableColumn<Int>("at", "Offset", { it + moved }, mono = true))
        setBtContent { DataTable(places, listOf(16), { it }, Modifier.width(400.dp).testTag("t")) }
        assertEquals(listOf("Offset: 16"), rows())
        moved = 4
        waitForIdle()
        assertEquals(listOf("Offset: 20"), rows())
        onNodeWithTag("t").assertExists()
    }
}
