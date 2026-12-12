package org.boxtheta.ui.editors

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import kotlin.test.Test
import kotlin.test.assertTrue

class HexRenderTest {
    @Test fun rendersTheReferenceStateInBothThemes() {
        for (dark in listOf(false, true)) for (scale in listOf(1, 2)) {
            val r = BtRenderer.render(1000, dark = dark, scale = scale) {
                HexEditor(HexFixtures.referenceState(), Modifier.fillMaxWidth(), regions = HexFixtures.envelopeRegions)
            }
            assertTrue(r.png.size > 1000)
            scratch("hex-reference-${if (dark) "dark" else "light"}@${scale}x.png").writeBytes(r.png)
            val bare = BtRenderer.render(560, dark = dark, scale = scale) {
                HexEditor(HexFixtures.referenceState(), Modifier.width(520.dp), toolbar = false, statusBar = false)
            }
            scratch("hex-bare-${if (dark) "dark" else "light"}@${scale}x.png").writeBytes(bare.png)
        }
    }
}
