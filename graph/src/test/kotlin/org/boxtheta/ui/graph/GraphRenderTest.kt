package org.boxtheta.ui.graph

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import kotlin.test.Test
import kotlin.test.assertTrue

class GraphRenderTest {
    @Test fun rendersTheSampleInBothThemes() {
        for (dark in listOf(false, true)) for (scale in listOf(1, 2)) {
            val r = BtRenderer.render(1000, dark = dark, scale = scale) {
                GraphEditor(
                    GraphFixtures.sample(), {}, Modifier.fillMaxWidth().height(480.dp), GraphFixtures.schema(),
                    selection = rememberGraphSelection(setOf("add"), setOf("w4")),
                )
            }
            assertTrue(r.png.size > 1000)
            GraphFixtures.scratch("sample-${if (dark) "dark" else "light"}@${scale}x.png").writeBytes(r.png)
        }
    }
}
