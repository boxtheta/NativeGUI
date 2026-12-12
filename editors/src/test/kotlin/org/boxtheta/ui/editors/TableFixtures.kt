package org.boxtheta.ui.editors

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp

object TableFixtures {
    val channelColumns = listOf(
        TableColumn("name", "Channel", TableColumnType.Text, width = 160.dp, required = true),
        TableColumn("v", "Voltage", TableColumnType.Number("0", "60", 3), width = 144.dp),
        TableColumn("mode", "Mode", TableColumnType.Choice(listOf("auto", "manual", "off")), width = 120.dp),
        TableColumn("on", "Enabled", TableColumnType.Boolean, width = 136.dp),
    )

    /** The mockup's 4-row channel table: B4 holds "abc" (not a number). */
    val channels = Table(
        channelColumns,
        listOf(
            listOf("core0.vdd", "0.850", "auto", "true"),
            listOf("core1.vdd", "0.850", "auto", "true"),
            listOf("io.vddq", "1.200", "manual", "false"),
            listOf("aux.v3v3", "abc", "off", "false"),
        ),
    )

    /** The mockup's state: A1:B2 selected, then B3 being edited (typing "1.25"). */
    fun referenceState(): TableEditorState = TableEditorState(channels).apply {
        view.select(2, 1)
        view.draft = TextFieldValue("1.25", TextRange(4))
    }

    fun rangeState(): TableEditorState = TableEditorState(channels).apply { view.select(0, 0, 1, 1) }
}
