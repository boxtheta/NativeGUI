package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.ListBoxRow
import org.boxtheta.ui.components.primitives.ProbeBox
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.forValue
import org.boxtheta.ui.components.primitives.forWords
import org.boxtheta.ui.components.primitives.valueDirection
import org.boxtheta.ui.testkit.BtPixels
import org.boxtheta.ui.testkit.renderAtDensities
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtText
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Values in a right-to-left layout: a number, a date, a unit, a path and what is typed read as they are written, and
 * stand where the layout begins. `-12.1` in the direction of such a layout would be `12.1-`.
 */
@OptIn(ExperimentalTestApi::class)
class RightToLeftValuesTest {
    private val hebrew = "\u05E9\u05DC\u05D5\u05DD"
    private val values = listOf("-12.1", "°C", "2026-12-26 14:02", "/work/lab/a.csv", "+3 %", "99+", "12 / 200", "--help", "(x)", "a $hebrew.bin")

    /** With the first letter alone these would lose their sign or their slash to the other end. */
    private val signedOrPath = listOf("-12.1 $hebrew", "+3 $hebrew", "\u22124 $hebrew", "\u00B1.5 $hebrew", "-40\u202685 $hebrew", "/$hebrew/a.csv", "~/$hebrew", "../$hebrew/b")

    @Test fun aValueHasTheDirectionOfItsFirstLetter() {
        for (v in values + signedOrPath + "") assertEquals(LayoutDirection.Ltr, valueDirection(v, LayoutDirection.Rtl), "\"$v\"")
        for (v in listOf(hebrew, "12 $hebrew", "($hebrew) a", "- $hebrew", "\u0645\u0644\u0641")) assertEquals(LayoutDirection.Rtl, valueDirection(v, LayoutDirection.Rtl), "\"$v\"")
    }

    /** A left-to-right application is not concerned by any of this, whatever language its values are in. */
    @Test fun inALeftToRightLayoutNothingIsSetOtherwise() {
        for (v in values + signedOrPath + hebrew + "12 $hebrew") {
            assertEquals(LayoutDirection.Ltr, valueDirection(v, LayoutDirection.Ltr), "\"$v\"")
            for (style in listOf(TextStyle(), TextStyle(textAlign = TextAlign.End))) {
                assertSame(style, style.forValue(LayoutDirection.Ltr))
                assertSame(style, style.forValue(v, LayoutDirection.Ltr))
                assertSame(style, style.forWords(v, LayoutDirection.Ltr))
            }
        }
        // What is drawn. The layout that a text gives its semantics is made without the layout's direction, and tells nothing.
        for (v in signedOrPath + hebrew) {
            val asWritten = drawn(LayoutDirection.Ltr) { BtText(v, Modifier.btProbe("text"), Bt.type.data.copy(textDirection = TextDirection.Ltr)) }
            assertTrue(difference(asWritten, drawn(LayoutDirection.Ltr) { BtText(v, Modifier.btProbe("text"), Bt.type.data.forValue()) }) < 0.05f, "\"$v\" as a value")
            assertTrue(difference(asWritten, drawn(LayoutDirection.Ltr) { BtText(v, Modifier.btProbe("text"), Bt.type.data) }) < 0.05f, "\"$v\" as words")
        }
    }

    private fun drawn(layout: LayoutDirection, content: @Composable () -> Unit): List<Float> = render(layout, content).let { r -> r.ink(r.boxes.single(), 0) }

    @Test fun aSignedValueWithAHebrewUnitKeepsItsSignAndAPathItsSlash() = runComposeUiTest {
        var value by mutableStateOf("")
        setBtContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column {
                    TextField("Offset", value = value)
                    BtText(value, Modifier.testTag("text"), style = Bt.type.data.forValue())
                }
            }
        }
        for (v in signedOrPath) {
            value = v
            waitForIdle()
            val text = mutableListOf<TextLayoutResult>()
            onNodeWithTag("text").fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(text)
            for ((where, l) in listOf("field" to fieldLayout(), "text" to text.single())) {
                assertEquals(ResolvedTextDirection.Ltr, l.getParagraphDirection(0), "\"$v\" in the $where")
                assertEquals(v.indices.minOf { l.getBoundingBox(it).left }, l.getBoundingBox(0).left, "\"$v\" begins with its first character in the $where")
            }
        }
    }

    /** The left edges of the characters of [text] set in [style] in a box 300 px wide, and of the text's right end. */
    private fun edges(text: String, layout: LayoutDirection, style: (TextStyle) -> TextStyle): List<Float> {
        lateinit var r: TextLayoutResult
        runComposeUiTest {
            setBtContent {
                CompositionLocalProvider(LocalLayoutDirection provides layout) {
                    r = rememberTextMeasurer().measure(text, style(Bt.type.code), constraints = Constraints.fixedWidth(300), density = Density(1f))
                }
            }
            waitForIdle()
        }
        return text.indices.map { r.getBoundingBox(it).left } + text.indices.maxOf { r.getBoundingBox(it).right }
    }

    @Test fun theCharactersOfAValueStandAsWrittenAtTheStartOfTheLayout() {
        for (v in values + signedOrPath) assertEquals(edges(v, LayoutDirection.Ltr) { it }, edges(v, LayoutDirection.Ltr) { it.forValue(LayoutDirection.Ltr) }, "\"$v\" left to right is as it was")
        for (v in values.filter { hebrew !in it }) {
            val rtl = edges(v, LayoutDirection.Rtl) { it.forValue(LayoutDirection.Rtl) }
            assertEquals(rtl.sorted(), rtl, "\"$v\" runs from left to right")
            assertEquals(300f, rtl.last(), 0.6f, "\"$v\" stands at the right")
        }
        // Without it the sign stands behind the number, which is what this is for.
        assertTrue(edges("-12.1", LayoutDirection.Rtl) { it }.let { it[0] > it[1] })
        val word = edges(hebrew, LayoutDirection.Rtl) { it.forValue(LayoutDirection.Rtl) }
        assertEquals(word.dropLast(1).sortedDescending(), word.dropLast(1), "Hebrew runs from right to left")
    }

    // ---- the components: the ink of each value is that of the left-to-right layout ----

    private fun render(layout: LayoutDirection, content: @Composable () -> Unit): BtPixels = renderAtDensities(1200, 900, listOf(2f), probes = true) {
        CompositionLocalProvider(LocalLayoutDirection provides layout) { Box(Modifier.width(600.dp).padding(8.dp)) { content() } }
    }

    /** How much ink each pixel column of [box] holds, without the empty columns at its sides. */
    private fun BtPixels.ink(box: ProbeBox, inset: Int): List<Float> {
        val xs = (box.x * 2).roundToInt() + inset until ((box.x + box.w) * 2).roundToInt() - inset
        val ys = (box.y * 2).roundToInt() + inset until ((box.y + box.h) * 2).roundToInt() - inset
        val ground = ys.flatMap { y -> xs.map { this[it, y] } }.groupingBy { it }.eachCount().maxBy { it.value }.key
        fun far(a: Int, b: Int) = (0..16 step 8).maxOf { abs((a shr it and 0xFF) - (b shr it and 0xFF)) }
        val columns = xs.map { x -> ys.sumOf { y -> far(this[x, y], ground).takeIf { it > 40 } ?: 0 }.toFloat() }
        return columns.dropWhile { it == 0f }.dropLastWhile { it == 0f }
    }

    /**
     * How different two texts' ink is: 0 the same, about 1 another text. Three columns at a time, for glyphs may start
     * within a pixel.
     */
    private fun difference(a: List<Float>, b: List<Float>): Float {
        fun soft(l: List<Float>) = l.indices.map { i -> (l.getOrElse(i - 1) { 0f } + l[i] + l.getOrElse(i + 1) { 0f }) / 3 }
        if (a.isEmpty() || abs(a.size - b.size) > 2) return 1f
        return (-2..2).minOf { shift -> a.indices.sumOf { i -> abs(soft(a)[i] - (soft(b).getOrElse(i + shift) { 0f })).toDouble() }.toFloat() } / a.sum()
    }

    /** Asserts it of the box [cls] #[index], [inset] px within it, or of [share] of the box from the layout's start. */
    private fun assertReadsAsWritten(name: String, cls: String, index: Int = 0, inset: Int = 0, share: Float = 1f, content: @Composable () -> Unit) {
        val (ltr, rtl) = LayoutDirection.entries.map { layout ->
            val r = render(layout, content)
            val b = r.boxes.firstOrNull { it.cls == cls && it.index == index } ?: error("$name: no box $cls #$index in ${r.boxes.map { it.cls }}")
            r.ink(ProbeBox(cls, index, if (layout == LayoutDirection.Rtl) b.x + b.w * (1 - share) else b.x, b.y, b.w * share, b.h), inset)
        }
        val d = difference(ltr, rtl)
        assertTrue(d < 0.25f, "$name is drawn otherwise in a right-to-left layout ($cls: $d)")
    }

    private class Row(val name: String, val value: String, val unit: String, val at: String)

    private val rows = listOf(Row("a", "-12.1", "°C", "2026-12-26 14:02"), Row("b", "-0.5", "%", "2026-12-26 14:03"))
    private val columns = listOf(
        DataTableColumn<Row>("n", "Name", { it.name }),
        DataTableColumn("v", "Value", { it.value }, numeric = true),
        DataTableColumn("u", "Unit", { it.unit }, mono = true),
        DataTableColumn("t", "Time", { it.at }, mono = true),
        DataTableColumn("r", "Rendered", { it.value }, numeric = true, render = { v, _ -> DataTableCellText("$v") }),
    )

    @Test fun theValuesOfADataTable() {
        for (widths in listOf(emptyMap(), mapOf("v" to 100.dp, "t" to 180.dp))) {
            val table: @Composable () -> Unit = { DataTable(columns, rows, { it.name }, columnWidths = widths) }
            assertReadsAsWritten("a number", "bt-num", 2, 4, content = table) // after the two headers
            assertReadsAsWritten("a rendered number", "bt-num", 3, 4, content = table)
            assertReadsAsWritten("a unit", "bt-mono", 0, 4, content = table)
            assertReadsAsWritten("a time", "bt-mono", 1, 4, content = table)
        }
    }

    /** How far the ink ends before the right edge of each numeric cell, header included. */
    private fun endsBeforeTheRight(layout: LayoutDirection): List<Int> {
        val r = render(layout) { DataTable(columns.filter { it.numeric || it.key == "n" }.map { DataTableColumn(it.key, it.label, it.value, it.numeric) }, rows, { it.name }) }
        return r.boxes.filter { it.cls == "bt-num" }.map { b ->
            val right = ((b.x + b.w) * 2).roundToInt()
            val ys = (b.y * 2).roundToInt() + 6 until ((b.y + b.h) * 2).roundToInt() - 6
            val ground = r[right - 1, ys.first]
            (1..200).first { x -> ys.any { y -> abs((r[right - x, y] and 0xFF) - (ground and 0xFF)) > 60 } }
        }
    }

    @Test fun theDecimalsOfANumericColumnLineUpAtTheRightInBothDirections() {
        val rtl = endsBeforeTheRight(LayoutDirection.Rtl)
        assertEquals(6, rtl.size)
        endsBeforeTheRight(LayoutDirection.Ltr).zip(rtl).forEachIndexed { i, (l, r) -> assertTrue(abs(l - r) <= 1, "cell $i ends $l px before the right, right to left $r px") }
    }

    @Test fun theValueOfADescriptionItem() {
        val items = listOf(DescriptionItem("Temperature", "-12.1 °C", mono = true), DescriptionItem("Time", "2026-12-26 14:02", mono = true), DescriptionItem("File", "/work/lab/a.csv", mono = true))
        for (i in items.indices) for (l in DescriptionListLayout.entries) assertReadsAsWritten(items[i].term, "bt-dl-mono", i) { DescriptionList(items, layout = l) }
    }

    @Test fun theValuesAndUnitsOfTheFields() {
        assertReadsAsWritten("TextField", "bt-field-input", inset = 4) { TextField("Offset", value = "-12.1") }
        assertReadsAsWritten("TextField's placeholder", "bt-field-input", inset = 4) { TextField("Offset", placeholder = "-12.1") }
        assertReadsAsWritten("TextField's unit", "bt-field-unit", inset = 4) { TextField("Offset", value = "-12.1", unit = "°C") }
        assertReadsAsWritten("TextField with a selection", "bt-field-input", inset = 4) { TextField("File", TextFieldValue("/work/a.csv", TextRange(3)), {}) }
        assertReadsAsWritten("a TextField's long path", "bt-field-input", inset = 4) { TextField("File", value = "/work/lab/measurements/2026/december/a.csv") }
        assertReadsAsWritten("SearchField", "bt-field-input", inset = 4) { SearchField("Find", value = "/work/*.csv") }
        assertReadsAsWritten("NumberField", "bt-field-input", inset = 4) { NumberField("Offset", value = -12.1) }
        assertReadsAsWritten("NumberField's placeholder", "bt-field-input", inset = 4) { NumberField("Offset", placeholder = "-12.1") }
        assertReadsAsWritten("Select", "bt-field-input", inset = 4, share = 0.7f) { Select("Gain", listOf("-6 dB", "0 dB"), value = "-6 dB") }
        assertReadsAsWritten("Combobox", "bt-field-input", inset = 4) { Combobox("Gain", listOf("-6 dB", "0 dB"), value = "-6 dB") }
        assertReadsAsWritten("Combobox's option", "bt-combo-option", 1, 8) { Combobox("Gain", listOf("0 dB", "-6 dB"), open = true) }
        assertReadsAsWritten("Combobox's hint", "bt-combo-hint") { Combobox("Gain", listOf(ComboboxOption("a", "a", hint = "+3 %")), open = true) }
        assertReadsAsWritten("Textarea in the code face", "bt-field-input", inset = 4) { Textarea("Offsets", value = "-12.1\n+10.5", mono = true, enabled = false) }
        assertReadsAsWritten("Textarea's count", "bt-count", inset = 4) { Textarea("Note", value = "abc", maxLength = 200) }
        assertReadsAsWritten("a hint without words", "bt-field-desc") { TextField("Note", hint = "12 / 200") }
        assertReadsAsWritten("a hint that is a range", "bt-field-desc") { TextField("Offset", hint = "-40…85 °C") }
    }

    @Test fun theValuesOfGaugesAndReadouts() {
        assertReadsAsWritten("Slider", "bt-slider-value") { Slider("Offset", value = -12.0, min = -50.0, unit = "°C") }
        assertReadsAsWritten("Readout", "bt-readout-value") { Readout("Offset", "-12.1", unit = "°C") }
        assertReadsAsWritten("Readout's detail", "bt-readout-detail") { Readout("Offset", "-12.1", detail = "-40…85 °C") }
        assertReadsAsWritten("Gauge's value", "bt-gauge-value") { Gauge("Offset", value = -12.1, min = -40.0, max = 85.0, unit = "°C") }
        assertReadsAsWritten("Gauge's unit", "bt-gauge-unit") { Gauge("Offset", value = -12.1, min = -40.0, max = 85.0, unit = "°C") }
        assertReadsAsWritten("Gauge's range", "bt-gauge-svg") { Gauge("Offset", min = -40.0, max = 85.0) }
        assertReadsAsWritten("RingGauge's figure", "bt-ring-pct", inset = 30) { RingGauge(76.0, size = RingGaugeSize.Lg) }
        assertReadsAsWritten("RingGauge's value", "bt-ring-value") { RingGauge(76.0, label = "Used") }
        assertReadsAsWritten("ProgressBar", "bt-progress-value") { ProgressBar(value = 71.5f, label = "Used", valueText = "71.5 %") }
    }

    @Test fun theShortValues() {
        assertReadsAsWritten("StatusBar", "bt-statusbar-value") { StatusBar(listOf(StatusBarItem("Offset", "-12.1 °C"))) }
        assertReadsAsWritten("Badge", "bt-badge", inset = 4) { Badge("99+") }
        assertReadsAsWritten("Tag", "bt-tag", inset = 4) { Tag("-DDEBUG") }
        assertReadsAsWritten("Kbd", "bt-kbd-seq") { Kbd(listOf("Ctrl", "Shift", "S")) }
        assertReadsAsWritten("a shortcut", "bt-kbd-seq", inset = 4) { Kbd("⌘S") }
        assertReadsAsWritten("a tooltip that is a path", "bt-tip", inset = 4) { Box(Modifier.padding(60.dp)) { Tooltip("/work/a.csv", open = true) { BtText("a") } } }
        assertReadsAsWritten("a row's trailing text", "row", inset = 8) { ListBoxRow("", Modifier.btProbe("row"), trailingText = "⌘S") }
        assertReadsAsWritten("MiddleEllipsisText", "path") { MiddleEllipsisText("/work/lab/a.csv", Modifier.btProbe("path"), Bt.type.code) }
        assertReadsAsWritten("a MiddleEllipsisText that is cut", "path") { MiddleEllipsisText("/work/lab/measurements/a.csv", Modifier.width(120.dp).btProbe("path"), Bt.type.code) }
        assertReadsAsWritten("TreeView in the code face", "bt-treeview-label") { TreeView(listOf(TreeNode("a", "/dev")), "Devices", mono = true) }
        assertReadsAsWritten("CodeBlock", "bt-code-pre", inset = 4) { CodeBlock("--help\n  (x)", lineNumbers = true) }
        assertReadsAsWritten("CodeBlock's file", "bt-code-file") { CodeBlock("x", filename = "/work/a.vhd") }
    }

    @Test fun theInputOfAnOnScreenKeyboard() {
        assertReadsAsWritten("the number pad's input", "bt-osk-input", inset = 4) { NumericKeypadPanel(-12.1, {}, {}) }
        assertReadsAsWritten("the text keyboard's input", "bt-osk-input", inset = 4) { TextKeyboardPanel("/work/a.csv", {}, {}) }
    }

    @Test fun theKeysOfAnOnScreenKeyboard() {
        assertReadsAsWritten("the number pad", "bt-osk-numeric", inset = 10) { NumericKeypad(onKey = {}, Modifier.width(360.dp)) }
        val r = LayoutDirection.entries.map { l -> render(l) { TextKeyboard(onKey = {}) }.boxes.filter { it.cls == "bt-osk-key" } }
        assertEquals(r[0].map { it.x }, r[1].map { it.x }, "Q W E run from left to right everywhere")
        val brackets = KeyboardLayout("brackets", listOf(KeyboardLayer("brackets", listOf(listOf(KeyboardKey("("))))))
        assertReadsAsWritten("the key (", "bt-osk-key", inset = 8) { Box(Modifier.width(80.dp)) { TextKeyboard(onKey = {}, layout = brackets) } }
    }

    /** What an application calls something, in the plain face: without a Hebrew letter it reads from the left. */
    @Test fun aNameWithoutAHebrewLetter() {
        val db = listOf("-6 dB")
        assertReadsAsWritten("BtText", "text") { BtText("- a.b", Modifier.btProbe("text")) }
        assertReadsAsWritten("Tabs", "bt-tab", inset = 4) { Tabs(listOf(TabItem("a", ".gitignore") {})) }
        assertReadsAsWritten("SegmentedControl", "bt-segment", inset = 4) { SegmentedControl("Gain", db) }
        assertReadsAsWritten("Checkbox", "bt-check-text") { Checkbox("-6 dB") }
        assertReadsAsWritten("Breadcrumbs", "bt-crumbs") { Breadcrumbs(listOf(BreadcrumbItem(".gitignore"))) }
        assertReadsAsWritten("Button", "bt-btn", inset = 6) { Button("-6 dB", onClick = {}) }
        assertReadsAsWritten("TreeView", "bt-treeview-label") { TreeView(listOf(TreeNode("a", ".gitignore")), "Files") }
        assertReadsAsWritten("Textarea", "bt-field-input", inset = 8, share = 0.5f) { Textarea("Note", value = "-12.1 (a).") }
        assertReadsAsWritten("a dock's tab", "bt-dock-tab", inset = 4) {
            DockLayout(rememberDockState(dockLayout { stack("a") }), listOf(DockPanel("a", ".gitignore") {}), Modifier.height(120.dp))
        }
    }

    /** Words with a Hebrew letter keep the layout's direction: here the sign is the reader's first character, at the right. */
    @Test fun wordsKeepTheDirectionOfTheLayout() {
        for (text in listOf("- $hebrew.", "NativeGUI $hebrew (a)")) {
            fun drawnIn(direction: TextDirection) = drawn(LayoutDirection.Rtl) { BtText(text, Modifier.btProbe("text"), Bt.type.body.copy(textDirection = direction)) }
            val words = drawn(LayoutDirection.Rtl) { BtText(text, Modifier.btProbe("text")) }
            assertTrue(difference(drawnIn(TextDirection.Rtl), words) < 0.05f, "\"$text\" reads from the right")
            assertTrue(difference(drawnIn(TextDirection.Ltr), words) > 0.25f, "\"$text\"")
            val marked = drawn(LayoutDirection.Rtl) { BtText("\u2066$text\u2069", Modifier.btProbe("text")) }
            assertTrue(difference(drawnIn(TextDirection.Ltr), marked) < 0.25f, "between U+2066 and U+2069 \"$text\" is as written, and the marks are not drawn")
        }
    }

    // ---- the caret ----

    private fun ComposeUiTest.fieldLayout(): TextLayoutResult {
        val out = mutableListOf<TextLayoutResult>()
        onNode(hasSetTextAction()).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(out)
        return out.single()
    }

    @Test fun theCaretOfAnEmptyFieldStandsAtTheRightAndMovesWithWhatIsTyped() = runComposeUiTest {
        var text by mutableStateOf("")
        setBtContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { TextField("Offset", value = text, onChange = { text = it }) }
        }
        fun caret(at: Int) = fieldLayout().let { it.size.width - it.getCursorRect(at).left }
        onNode(hasSetTextAction()).performClick()
        waitForIdle()
        assertTrue(caret(0) < 3f, "the caret of the empty field is ${caret(0)} px from the right")
        onNode(hasSetTextAction()).performTextInput("-12.1")
        waitForIdle()
        assertEquals("-12.1", text)
        // Behind the last digit, at the right, with the sign at the other end.
        assertTrue(caret(5) < 3f && caret(0) > 35f, "${caret(5)} and ${caret(0)} px from the right")
        text = ""
        waitForIdle()
        onNode(hasSetTextAction()).performTextInput(hebrew)
        waitForIdle()
        assertTrue(caret(0) < 3f && caret(4) > 25f, "Hebrew is typed from the right: ${caret(0)} and ${caret(4)} px from the right")
    }

    /** The menu of a right click opens to the side to which all menus of the layout open, not by what stands in the field. */
    @Test fun theMenuOfAFieldFollowsTheLayout() {
        fun side(layout: LayoutDirection, value: String): Float {
            var x = 0f
            runComposeUiTest {
                setBtContent {
                    CompositionLocalProvider(LocalLayoutDirection provides layout) {
                        Box(Modifier.padding(horizontal = 300.dp, vertical = 100.dp)) { TextField("Offset", value = value) }
                    }
                }
                val field = onNode(hasSetTextAction())
                field.performMouseInput { rightClick(center) }
                waitForIdle()
                val menu = onAllNodes(hasText("Paste") or hasText("Select all", ignoreCase = true)).onFirst().fetchSemanticsNode().boundsInRoot
                x = menu.center.x - field.fetchSemanticsNode().boundsInRoot.center.x
            }
            return x
        }
        for (v in listOf("-12.1", hebrew)) {
            assertTrue(side(LayoutDirection.Ltr, v) > 0f, "\"$v\" left to right")
            assertTrue(side(LayoutDirection.Rtl, v) < 0f, "\"$v\" right to left")
        }
    }

    /** The caret keys of the on-screen keyboard go to where they point. */
    @Test fun theCaretKeysOfAnOnScreenKeyboard() {
        fun after(layout: LayoutDirection, text: String): String {
            var result = ""
            runComposeUiTest {
                setBtContent { CompositionLocalProvider(LocalLayoutDirection provides layout) { TextKeyboardPanel(text, { result = it }, {}) } }
                onNode(hasSetTextAction()).performTextInputSelection(TextRange(2))
                onNodeWithContentDescription("Caret left").performClick()
                onNodeWithContentDescription("a").performClick()
                onNodeWithContentDescription("Enter").performClick()
            }
            return result
        }
        assertEquals("1a234", after(LayoutDirection.Ltr, "1234"))
        assertEquals(hebrew.take(1) + "a" + hebrew.drop(1), after(LayoutDirection.Ltr, hebrew), "as it was before 0.5.0")
        assertEquals("1a234", after(LayoutDirection.Rtl, "1234"))
        assertEquals(hebrew.take(3) + "a" + hebrew.drop(3), after(LayoutDirection.Rtl, hebrew))
    }
}
