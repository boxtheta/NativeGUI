package org.boxtheta.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TokensTest {
    private val light = BtColorTokens.light
    private val dark = BtColorTokens.dark

    @Test fun aliasesResolvePerTheme() {
        assertEquals(light.signal, light.link)
        assertEquals(dark.signal, dark.focus)
        assertEquals(Color(0xFF1C46D6), light.focus)
        assertEquals(Color(0xFF7D9BFF), dark.focus)
        // ansi-black is aliased differently per theme: {ink} in light, {ink-faint} in dark.
        assertEquals(light.ink, light.ansiBlack)
        assertEquals(dark.inkFaint, dark.ansiBlack)
        assertEquals(dark.fault, dark.ansiRed)
    }

    @Test fun eightDigitHexKeepsAlpha() {
        assertEquals(Color(0x8C000000), light.overlayScrim)
        assertEquals(Color(0xB3000000), dark.overlayScrim)
    }

    @Test fun fixedBrandColoursAreEqualInBothThemes() {
        assertEquals(light.brandBlack, dark.brandBlack)
        assertEquals(Color(0xFFEEF0F2), dark.brandWhite)
    }

    @Test fun zebraColoursComeFromTokensJson() {
        assertEquals(Color(0xFFEEF0F2), light.tableZebraA)
        assertEquals(Color(0xFFE2E5E9), light.tableZebraB)
        assertEquals(Color(0xFF000000), dark.tableZebraA)
        assertEquals(Color(0xFF181A1F), dark.tableZebraB)
        // a equals surface in both themes; b equals surface-sunken in light only.
        assertEquals(light.surface, light.tableZebraA)
        assertEquals(dark.surface, dark.tableZebraA)
        assertEquals(light.surfaceSunken, light.tableZebraB)
        assertTrue(dark.tableZebraB != dark.surfaceRaised && dark.tableZebraB != dark.surfaceSunken)
        // In tokens.json order: right after surface-sunken (since design system 1796940988-a28e).
        for (c in listOf(light, dark)) {
            val names = c.entries.map { it.first }
            val i = names.indexOf("surface-sunken")
            assertEquals(listOf("surface-sunken", "table-zebra-a", "table-zebra-b"), names.subList(i, i + 3))
            assertEquals(c.tableZebraB, c.entries.toMap()["table-zebra-b"])
            assertEquals(c.surfaceSunken, c.entries.toMap()["surface-sunken"])
        }
        // Of colours, the supplement has only the series of the charts, each with its warning.
        assertEquals((1..4).map { "series-$it" }, BtTokensInfo.warnings.filter { "is not in tokens.json" in it }.map { it.substringAfter("'").substringBefore("'") })
    }

    @Test fun everyTextStyleIsGenerated() {
        assertEquals(
            listOf("display-xl", "display", "h1", "h2", "h3", "lead", "body", "body-sm", "caption", "label", "data", "data-lg", "code", "doc-id"),
            BtTypography.names,
        )
        val t = BtFonts.typography
        BtTypography.names.forEach { assertEquals(BtCssLineHeight, t[it].lineHeightStyle, it) }
        assertEquals(setOf("label"), BtTypography.uppercase)
        assertEquals("tnum", t.data.fontFeatureSettings)
        assertEquals("tnum", t.dataLg.fontFeatureSettings)
        assertEquals(null, t.body.fontFeatureSettings)
        assertEquals(0.08f, t.label.letterSpacing.value, 1e-6f)
        assertEquals(26f, t.body.lineHeight.value)
        assertEquals("CLOCK DOMAIN", btUppercase("label", "Clock domain"))
        assertEquals("Clock domain", btUppercase("body", "Clock domain"))
    }

    @Test fun dimensionsZAndMotion() {
        assertEquals(4.dp, BtSpace.space1)
        assertEquals(36.dp, BtSize.controlMd)
        assertEquals(2.dp, BtStroke.strokeBracket)
        assertEquals(9999.dp, BtRadius.radiusPill)
        assertEquals(1440.dp, BtBreakpoint.bpXl)
        assertTrue(BtZ.zSticky < BtZ.zDropdown && BtZ.zDropdown < BtZ.zModal && BtZ.zModal < BtZ.zToast && BtZ.zToast < BtZ.zTooltip)
        assertEquals(80, BtMotion.durationFast)
        assertEquals(160, BtMotion.durationBase)
        assertEquals(CubicBezierEasing(0.2f, 0f, 0f, 1f), BtMotion.easing)
    }

    @Test fun shadowsAreParsedFromCss() {
        val ring = BtShadowTokens.dark.focusRing
        assertEquals(listOf(2.dp, 4.dp), ring.map { it.spread })
        assertEquals(listOf(Color(0xFF000000), Color(0xFF7D9BFF)), ring.map { it.color })
        val overlay = BtShadowTokens.light.shadowOverlay
        assertEquals(BtShadowLayer(0.dp, 8.dp, 24.dp, (-4).dp, Color(0x2E000000)), overlay[0])
        assertEquals(BtShadowLayer(0.dp, 0.dp, 0.dp, 1.dp, Color(0xFFCDD1D7)), overlay[1])
    }

    @Test fun cssSpreadRadiusFollowsTheSpec() {
        assertEquals(4f, cssSpreadRadius(2f, 2f))
        assertEquals(5.5f, cssSpreadRadius(2f, 4f))
        assertEquals(0f, cssSpreadRadius(0f, 4f))
        assertEquals(5f, cssSpreadRadius(4f, 1f))
        assertEquals(0f, cssSpreadRadius(4f, -4f))
    }

    @Test fun fontsAreBundled() {
        assertEquals(mapOf("mono" to "JetBrains Mono", "sans" to "Public Sans"), BtFontFiles.familyNames)
        BtFontFiles.files.forEach { f -> assertTrue(javaClass.classLoader.getResource(f.resource) != null, f.resource) }
        assertTrue(BtTokensInfo.warnings.any { "easing" in it })
    }
}
