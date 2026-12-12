package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.LocalFieldMaxWidth
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtTheme
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** The fields' library extensions: `maxWidth`, `onSubmit`, Textarea `mono`. */
@OptIn(ExperimentalTestApi::class)
class FieldExtensionsTest {
    private fun ComposeUiTest.input(tag: String) =
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText) and hasAnyAncestor(hasTestTag(tag)))

    /** Every capped field, stretched with `fillMaxWidth()`, with [maxWidth] (null: the default). */
    private val fields: List<Pair<String, @Composable (Modifier, Dp?) -> Unit>> = listOf(
        "TextField" to { m, w -> if (w == null) TextField("Name", m) else TextField("Name", m, maxWidth = w) },
        "SearchField" to { m, w -> if (w == null) SearchField("Find", m) else SearchField("Find", m, maxWidth = w) },
        "NumberField" to { m, w -> if (w == null) NumberField("Count", m) else NumberField("Count", m, maxWidth = w) },
        "Select" to { m, w -> if (w == null) Select("Type", listOf("a", "b"), m) else Select("Type", listOf("a", "b"), m, maxWidth = w) },
        "Combobox" to { m, w -> if (w == null) Combobox("Type", listOf("a", "b"), m) else Combobox("Type", listOf("a", "b"), m, maxWidth = w) },
        "Textarea" to { m, w -> if (w == null) Textarea("Data", m) else Textarea("Data", m, maxWidth = w) },
    )

    @Test fun maxWidthLiftsOrMovesTheCapOfEveryField() = runComposeUiTest {
        setBtContent {
            Column(Modifier.width(600.dp)) {
                fields.forEach { (name, field) ->
                    field(Modifier.fillMaxWidth().testTag("$name-default"), null)
                    field(Modifier.fillMaxWidth().testTag("$name-unspecified"), Dp.Unspecified)
                    field(Modifier.fillMaxWidth().testTag("$name-infinity"), Dp.Infinity)
                    field(Modifier.fillMaxWidth().testTag("$name-400"), 400.dp)
                    CompositionLocalProvider(LocalFieldMaxWidth provides Dp.Unspecified) {
                        field(Modifier.fillMaxWidth().testTag("$name-local"), null)
                    }
                }
            }
        }
        fields.forEach { (name, _) ->
            onNodeWithTag("$name-default").assertWidthIsEqualTo(320.dp)
            onNodeWithTag("$name-unspecified").assertWidthIsEqualTo(600.dp)
            onNodeWithTag("$name-infinity").assertWidthIsEqualTo(600.dp)
            onNodeWithTag("$name-400").assertWidthIsEqualTo(400.dp)
            onNodeWithTag("$name-local").assertWidthIsEqualTo(600.dp)
        }
    }

    @Test fun inAToolbarTheDefaultIsStillUncapped() = runComposeUiTest {
        setBtContent {
            Toolbar("Find", Modifier.width(800.dp)) { TextField("Filter", Modifier.width(480.dp).testTag("f")) }
        }
        onNodeWithTag("f").assertWidthIsEqualTo(480.dp)
    }

    @Test fun theDefaultsAreUnchanged() {
        for (dark in listOf(false, true)) {
            fun same(a: @Composable () -> Unit, b: @Composable () -> Unit) =
                assertContentEquals(BtRenderer.render(400, dark, 1, content = a).png, BtRenderer.render(400, dark, 1, content = b).png)
            same({ TextField("Name", defaultValue = "x") }, { TextField("Name", defaultValue = "x", onSubmit = null, maxWidth = 320.dp) })
            same({ SearchField("Find", defaultValue = "x") }, { SearchField("Find", defaultValue = "x", onSubmit = null, maxWidth = 320.dp) })
            same({ Textarea("Data", defaultValue = "x") }, { Textarea("Data", defaultValue = "x", onSubmit = null, mono = false, maxWidth = 320.dp) })
        }
    }

    /** A field in a parent that counts the Enter key downs it is left with. */
    private class Keys { var parentEnters = 0; var submits = 0; var searches = mutableListOf<String>() }

    private fun Modifier.countEnters(k: Keys) = onKeyEvent { e ->
        if (e.type == KeyEventType.KeyDown && e.key == Key.Enter) k.parentEnters++
        false
    }

    @Test fun textFieldEnterSubmitsAndKeepsTheKey() = runComposeUiTest {
        val with = Keys()
        val without = Keys()
        setBtContent {
            Column {
                Box(Modifier.countEnters(with)) { TextField("A", Modifier.testTag("a"), defaultValue = "v", onSubmit = { with.submits++ }) }
                Box(Modifier.countEnters(without)) { TextField("B", Modifier.testTag("b"), defaultValue = "v") }
                TextField("C", Modifier.testTag("c"), enabled = false, onSubmit = { with.submits += 100 })
            }
        }
        input("a").requestFocus()
        input("a").performKeyInput { pressKey(Key.Enter) }
        input("a").performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.Enter) } } // not a submit
        waitForIdle()
        assertEquals(1, with.submits)
        input("a").assertTextEquals("v")
        assertEquals(1, with.parentEnters) // only the Ctrl+Enter went on
        input("b").requestFocus()
        input("b").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        input("b").assertTextEquals("v")
        assertEquals(1, without.parentEnters, "without onSubmit, Enter reaches the parent as before")
    }

    @Test fun searchFieldEnterCallsOnSearchOrElseOnSubmitNeverBoth() = runComposeUiTest {
        val both = Keys()
        val submitOnly = Keys()
        setBtContent {
            Column {
                SearchField("A", Modifier.testTag("a"), defaultValue = "q", onSearch = { both.searches += it }, onSubmit = { both.submits++ })
                SearchField("B", Modifier.testTag("b"), defaultValue = "q", onSubmit = { submitOnly.submits++ })
            }
        }
        input("a").requestFocus()
        input("a").performKeyInput { pressKey(Key.Enter) }
        input("b").requestFocus()
        input("b").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals(listOf("q"), both.searches)
        assertEquals(0, both.submits)
        assertEquals(1, submitOnly.submits)
    }

    @Test fun textareaSubmitsOnCtrlOrCmdEnterAndEnterIsALineBreak() = runComposeUiTest {
        val k = Keys()
        setBtContent {
            Column {
                Textarea("A", Modifier.testTag("a"), onSubmit = { k.submits++ })
                Textarea("B", Modifier.testTag("b"), defaultValue = "x", enabled = false, onSubmit = { k.submits += 100 })
            }
        }
        input("a").requestFocus()
        input("a").performTextInput("one")
        input("a").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals(0, k.submits)
        input("a").performTextInput("two")
        input("a").performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.Enter) } }
        input("a").performKeyInput { withKeyDown(Key.MetaLeft) { pressKey(Key.Enter) } }
        waitForIdle()
        assertEquals(2, k.submits)
        input("a").assertTextEquals("one\ntwo")
    }

    private fun ComposeUiTest.fontOf(tag: String): Any? {
        val results = mutableListOf<TextLayoutResult>()
        input(tag).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.first().layoutInput.style.fontFamily
    }

    @Test fun textareaMonoSetsTheTextInTheDataFace() = runComposeUiTest {
        var data: Any? = null
        var body: Any? = null
        setBtContent {
            data = org.boxtheta.ui.theme.Bt.type.data.fontFamily
            body = org.boxtheta.ui.theme.Bt.type.bodySm.fontFamily
            Column {
                Textarea("Mono", Modifier.testTag("m"), defaultValue = "0x1e", mono = true)
                Textarea("Sans", Modifier.testTag("s"), defaultValue = "0x1e")
            }
        }
        assertNotEquals(data, body)
        assertEquals(data, fontOf("m"))
        assertEquals(body, fontOf("s"))
    }
}
