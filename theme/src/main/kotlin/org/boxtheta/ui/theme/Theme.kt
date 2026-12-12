package org.boxtheta.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.style.LineHeightStyle

/** The values one [BtTheme] provides: the theme's colours and shadows, the text styles and the motion preference. */
@Immutable
public class BtThemeValues(
    public val colors: BtColors,
    public val shadows: BtShadows,
    public val type: BtTypography,
    public val reducedMotion: Boolean,
) {
    /** True for the dark theme. */
    public val isDark: Boolean get() = colors.themeId == "dark"
}

/** The current theme; provided by [BtTheme]. */
public val LocalBt: androidx.compose.runtime.ProvidableCompositionLocal<BtThemeValues> =
    staticCompositionLocalOf { error("No BtTheme: wrap the content in BtTheme(dark = ...) { }") }

/** Token accessors for the current theme, e.g. `Bt.colors.signal`, `Bt.type.body`, `Bt.space.space4`. */
public object Bt {
    public val colors: BtColors @Composable @ReadOnlyComposable get() = LocalBt.current.colors
    public val shadows: BtShadows @Composable @ReadOnlyComposable get() = LocalBt.current.shadows
    public val type: BtTypography @Composable @ReadOnlyComposable get() = LocalBt.current.type
    public val reducedMotion: Boolean @Composable @ReadOnlyComposable get() = LocalBt.current.reducedMotion
    public val isDark: Boolean @Composable @ReadOnlyComposable get() = LocalBt.current.isDark
    public val space: BtSpace get() = BtSpace
    public val radius: BtRadius get() = BtRadius
    public val stroke: BtStroke get() = BtStroke
    public val size: BtSize get() = BtSize
    public val breakpoint: BtBreakpoint get() = BtBreakpoint
    public val z: BtZ get() = BtZ
    public val motion: BtMotion get() = BtMotion
}

/**
 * CSS line-height model: the extra leading is split evenly above and below the glyphs and nothing is trimmed,
 * so a block of n lines is exactly n × lineHeight tall (Compose's default trims the first and last line).
 */
public val BtCssLineHeight: LineHeightStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None,
)

/** The bundled fonts, loaded once per process from the generated resources. */
public object BtFonts {
    private val weights = (100..900 step 100).toList()

    private fun load(familyName: String): FontFamily {
        val files = BtFontFiles.files.filter { it.family == familyName }
        check(files.isNotEmpty()) { "no bundled font file for family $familyName" }
        val loader = BtFonts::class.java.classLoader
        val fonts = files.flatMap { f ->
            val bytes = loader.getResourceAsStream(f.resource)?.use { it.readBytes() }
                ?: error("font resource ${f.resource} is missing from the classpath")
            weights.filter { it in f.weightMin..f.weightMax }.map { w ->
                Font(
                    identity = "${f.resource}#$w",
                    data = bytes,
                    weight = FontWeight(w),
                    style = if (f.italic) FontStyle.Italic else FontStyle.Normal,
                    variationSettings = FontVariation.Settings(FontVariation.weight(w)),
                )
            }
        }
        return FontFamily(fonts)
    }

    private val families: Map<String, FontFamily> by lazy { BtFontFiles.familyNames.mapValues { (_, name) -> load(name) } }

    /** The family for a tokens.json family key (`mono`, `sans`). */
    public fun family(key: String): FontFamily = families[key] ?: error("unknown font family key $key")

    /** Every text style with its font family, CSS half-leading and the supplement's extras applied. */
    public val typography: BtTypography by lazy {
        btTypography(mono = family("mono"), sans = family("sans")).map { _, style -> style.copy(lineHeightStyle = BtCssLineHeight) }
    }
}

/**
 * Provides the BoxTheta theme to [content]: the light or dark colour tokens (the system's appearance unless
 * [dark] is given; switchable at runtime), the text
 * styles, and the reduced-motion preference. Nested themes keep the outer focus-visibility and modal state.
 */
@Composable
public fun BtTheme(dark: Boolean = isBtSystemDark(), reducedMotion: Boolean = false, content: @Composable () -> Unit) {
    val values = remember(dark, reducedMotion) {
        BtThemeValues(
            colors = if (dark) BtColorTokens.dark else BtColorTokens.light,
            shadows = if (dark) BtShadowTokens.dark else BtShadowTokens.light,
            type = BtFonts.typography,
            reducedMotion = reducedMotion,
        )
    }
    val focusVisibility = LocalBtFocusVisibilityOrNull.current ?: remember { BtFocusVisibility() }
    val modals = LocalBtModalRegistryOrNull.current ?: remember { BtModalRegistry() }
    CompositionLocalProvider(
        LocalBt provides values,
        LocalBtFocusVisibilityOrNull provides focusVisibility,
        LocalBtModalRegistryOrNull provides modals,
        content = content,
    )
}

/**
 * Whether the operating system is in its dark appearance, following changes while the app runs. This is the
 * default of [BtTheme]'s `dark`.
 */
@Composable
public fun isBtSystemDark(): Boolean = androidx.compose.foundation.isSystemInDarkTheme()
