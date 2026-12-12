package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class GaugeTest {
    private fun state(s: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, s)
    private fun figure(s: String) = SemanticsMatcher.expectValue(GaugeFigureKey, s)

    private fun ComposeUiTest.lostGauge(reduced: Boolean = false, ack: Boolean = false) {
        mainClock.autoAdvance = false
        setBtContent(dark = true, reducedMotion = reduced) {
            Gauge("Coolant pump", critical = true, acknowledged = ack, max = 6000.0, maxText = "6 000", unit = "rpm")
        }
        mainClock.advanceTimeByFrame()
    }

    @Test fun meterSemanticsCarryNameRangeAndValueText() = runComposeUiTest {
        setBtContent {
            Gauge(
                "VDD 3V3 rail", value = 3.312, valueText = "3.312", unit = "V", min = 3.0, max = 3.6,
                zones = listOf(GaugeZone(3.0, 3.135, Status.Fault)), state = Status.Nominal,
            )
        }
        onNodeWithContentDescription("VDD 3V3 rail")
            .assert(state("3.312 V, Nominal"))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo(3.312f, 3.0f..3.6f)))
    }

    @Test fun theZoneHoldingTheValueSetsTheStateAndAddsThePill() = runComposeUiTest {
        setBtContent {
            Gauge("Junction temp", value = 91.5, unit = "°C", min = -40.0, max = 125.0,
                zones = listOf(GaugeZone(85.0, 100.0, Status.Caution), GaugeZone(100.0, 125.0, Status.Fault)))
        }
        onNodeWithContentDescription("Junction temp").assert(state("91.5 °C, Caution"))
        onNodeWithText("Caution").assertExists() // the StatusPill
    }

    @Test fun withoutAValueTheFigureIsADashAndNoRangeInfo() = runComposeUiTest {
        setBtContent { Gauge("Fan 2 speed", max = 6000.0, unit = "rpm", state = Status.Standby) }
        val dial = onNodeWithContentDescription("Fan 2 speed")
        dial.assert(state("No reading")).assert(figure("—"))
        dial.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ProgressBarRangeInfo))
        onNodeWithText("Standby").assertExists()
    }

    @Test fun alarmBlinksOneSecondBangThenPointSixDash() = runComposeUiTest {
        lostGauge()
        val dial = onNodeWithContentDescription("Coolant pump")
        dial.assert(state("No signal, critical sensor"))
        onNodeWithText("No signal").assertExists()
        mainClock.advanceTimeBy(500); dial.assert(figure("!"))
        mainClock.advanceTimeBy(600); dial.assert(figure("—")) // t ≈ 1.1 s
        mainClock.advanceTimeBy(400); dial.assert(figure("—")) // t ≈ 1.5 s
        mainClock.advanceTimeBy(200); dial.assert(figure("!")) // t ≈ 1.7 s: next cycle
        mainClock.advanceTimeBy(1000); dial.assert(figure("—")) // t ≈ 2.7 s
    }

    @Test fun reducedMotionHoldsTheBang() = runComposeUiTest {
        lostGauge(reduced = true)
        val dial = onNodeWithContentDescription("Coolant pump")
        repeat(10) { mainClock.advanceTimeBy(250); dial.assert(figure("!")) }
    }

    @Test fun acknowledgedHoldsTheBangAndKeepsTheFault() = runComposeUiTest {
        lostGauge(ack = true)
        val dial = onNodeWithContentDescription("Coolant pump")
        dial.assert(state("No signal, critical sensor, acknowledged"))
        repeat(10) { mainClock.advanceTimeBy(250); dial.assert(figure("!")) }
        onNodeWithText("No signal").assertExists()
    }

    @Test fun clearingAcknowledgedBlinksAgainAndAReadingStopsTheAlarm() = runComposeUiTest {
        mainClock.autoAdvance = false
        var ack by mutableStateOf(true)
        var value by mutableStateOf<Double?>(null)
        setBtContent { Gauge("Pump", critical = true, acknowledged = ack, value = value, unit = "rpm") }
        mainClock.advanceTimeByFrame()
        val dial = onNodeWithContentDescription("Pump")
        mainClock.advanceTimeBy(1200); dial.assert(figure("!"))
        ack = false
        mainClock.advanceTimeBy(1200); dial.assert(figure("—"))
        value = 4210.0
        mainClock.advanceTimeBy(1200); dial.assert(figure("4210")).assert(state("4210 rpm"))
        onNodeWithText("No signal").assertDoesNotExist()
    }

    @Test fun stateOverridesTheNoSignalPillButNotTheBang() = runComposeUiTest {
        mainClock.autoAdvance = false
        setBtContent(reducedMotion = true) { Gauge("Fan", critical = true, state = Status.Standby) }
        mainClock.advanceTimeByFrame()
        onNodeWithText("Standby").assertExists()
        onNodeWithText("No signal").assertDoesNotExist()
        onNodeWithContentDescription("Fan").assert(figure("!"))
    }

    @Test fun dialSizesFromBundleJs() = runComposeUiTest {
        setBtContent {
            Column {
                Gauge("a", Modifier.testTag("md"), value = 1.0)
                Gauge("b", Modifier.testTag("half"), value = 1.0, sweep = GaugeSweep.Half)
                Gauge("c", Modifier.testTag("sm"), value = 1.0, size = GaugeSize.Sm)
            }
        }
        onNodeWithContentDescription("a").assertWidthIsEqualTo(144.dp).assertHeightIsEqualTo(144.dp)
        onNodeWithContentDescription("b").assertWidthIsEqualTo(176.dp).assertHeightIsEqualTo(108.dp) // 88 + 20 foot
        onNodeWithContentDescription("c").assertWidthIsEqualTo(96.dp)
        // dial 144 + 8 + label 16 (no unit, no pill, no detail)
        onNodeWithTag("md").assertHeightIsEqualTo(168.dp)
    }

    @Test fun alarmCycleAndNumberFormatting() {
        assertTrue(GaugeSpec.alarmOn(0))
        assertTrue(GaugeSpec.alarmOn(999))
        assertFalse(GaugeSpec.alarmOn(1000))
        assertFalse(GaugeSpec.alarmOn(1599))
        assertTrue(GaugeSpec.alarmOn(1600))
        assertEquals("3", jsNumber(3.0))
        assertEquals("-40", jsNumber(-40.0))
        assertEquals("0.31", jsNumber(0.31))
        assertFailsWith<IllegalArgumentException> { GaugeZone(0.0, 1.0, Status.Info) }
    }
}
