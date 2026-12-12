package org.boxtheta.ui.editors

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import kotlin.test.Test
import kotlin.test.assertTrue

class TableRenderTest {
    @Test fun rendersTheReferenceStateInBothThemes() {
        for (dark in listOf(false, true)) for (scale in listOf(1, 2)) {
            val tag = "${if (dark) "dark" else "light"}@${scale}x"
            val r = BtRenderer.render(720, dark = dark, scale = scale) {
                TableEditor(TableFixtures.rangeState(), Modifier.fillMaxWidth(), onImportRequest = {}, onExportRequest = {})
            }
            assertTrue(r.png.size > 1000)
            scratch("table-range-$tag.png").writeBytes(r.png)
            scratch("table-editing-$tag.png").writeBytes(
                BtRenderer.render(720, dark = dark, scale = scale) { TableEditor(TableFixtures.referenceState(), Modifier.fillMaxWidth()) }.png,
            )
            scratch("table-bare-$tag.png").writeBytes(
                BtRenderer.render(560, dark = dark, scale = scale) {
                    TableEditor(
                        TableEditorState(Table(listOf(TableColumn("v", "Value")), List(5) { listOf("value $it") })),
                        Modifier.width(520.dp), toolbar = false, statusBar = false, firstRowNumber = 0, zebra = true,
                    )
                }.png,
            )
        }
    }
}
