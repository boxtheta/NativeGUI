package org.boxtheta.ui.testkit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtText
import kotlin.test.Test
import kotlin.test.assertEquals

/** [MirrorComparison] on small things that are wrong in a known way. */
class MirrorTest {
    private fun faults(content: @Composable () -> Unit): List<Triple<MirrorFaultKind, String, Int>> =
        mirrorComparison(100, 40, content = content).faults.map { Triple(it.kind, it.box, it.index) }

    @Test fun whatIsMirroredIsNotReported() {
        assertEquals(emptyList(), faults {
            val ink = Bt.colors.ink
            Row(Modifier.btProbe("row").size(100.dp, 40.dp)) {
                Box(Modifier.btProbe("cell").size(30.dp, 40.dp)) { BtText("Name") }
                Box(Modifier.btProbe("cell").size(20.dp, 40.dp).drawBehind {
                    drawRect(ink, Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - 2f else 0f, 0f), Size(2f, size.height))
                })
            }
        })
    }

    @Test fun aBoxInTheWrongPlaceIsReportedOnceAndNotWhatItHolds() {
        assertEquals(listOf(Triple(MirrorFaultKind.Place, "outer", 0)), faults {
            Box(Modifier.btProbe("row").size(100.dp, 40.dp)) {
                Row(Modifier.align(AbsoluteAlignment.TopLeft).btProbe("outer").size(50.dp, 40.dp)) { Box(Modifier.btProbe("inner").size(10.dp, 10.dp)) }
            }
        })
    }

    @Test fun aLineOnTheWrongSideIsReportedForTheBoxThatDrawsIt() {
        assertEquals(listOf(Triple(MirrorFaultKind.Drawing, "edge", 0)), faults {
            val ink = Bt.colors.ink
            Box(Modifier.btProbe("row").size(100.dp, 40.dp)) {
                Box(Modifier.align(Alignment.CenterStart).btProbe("edge").size(60.dp, 20.dp).drawBehind { drawRect(ink, size = Size(1f, size.height)) })
            }
        })
    }

    @Test fun aBoxThatIsThereInOneDirectionOnlyIsReported() {
        assertEquals(listOf(Triple(MirrorFaultKind.Missing, "arrow", 0)), faults {
            if (LocalLayoutDirection.current == LayoutDirection.Ltr) Box(Modifier.btProbe("arrow").size(20.dp))
        })
    }
}
