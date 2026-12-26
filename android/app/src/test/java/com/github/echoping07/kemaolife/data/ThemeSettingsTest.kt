package com.github.echoping07.kemaolife.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeSettingsTest {

    @Test
    fun defaultAppearanceValues() {
        assertEquals(
            ThemeSettings(
                themeColor = "BLUE",
                themeMode = "SYSTEM",
                dynamicColor = true,
                amoled = false,
                uiStyle = UiStyle.M3E,
                paletteStyle = ThemePaletteStyle.TONAL_SPOT,
                floatingBottomBar = true,
                miuixBlurEnabled = true,
                showBottomBarLabels = true,
                predictiveBackEnabled = true,
                customThemeColor = DEFAULT_CUSTOM_THEME_COLOR,
            ),
            ThemeSettings(),
        )
    }

    @Test
    fun paletteStyleDefaultsAndNormalization() {
        assertEquals(ThemePaletteStyle.TONAL_SPOT, DEFAULT_PALETTE_STYLE)
        assertEquals(ThemePaletteStyle.TONAL_SPOT, ThemeSettings().paletteStyle)

        assertEquals(ThemePaletteStyle.EXPRESSIVE, normalizePaletteStyle("EXPRESSIVE"))
        assertEquals(ThemePaletteStyle.EXPRESSIVE, normalizePaletteStyle(" expressive "))
        assertEquals(ThemePaletteStyle.TONAL_SPOT, normalizePaletteStyle("TONAL_SPOT"))
        assertEquals(ThemePaletteStyle.VIBRANT, normalizePaletteStyle(" vibrant "))
        assertEquals(ThemePaletteStyle.NEUTRAL, normalizePaletteStyle("NEUTRAL"))
        listOf(null, "", "  ", "RAINBOW", "FRUIT_SALAD", "UNKNOWN").forEach {
            assertEquals(ThemePaletteStyle.TONAL_SPOT, normalizePaletteStyle(it))
        }
    }

    @Test
    fun uiStyleAndBottomBarStyleDefaultsAndNormalization() {
        assertEquals(UiStyle.M3E, DEFAULT_UI_STYLE)
        assertEquals(UiStyle.M3E, ThemeSettings().uiStyle)
        assertEquals(BottomBarStyle.M3E_FLOATING, ThemeSettings().bottomBarStyle)
        assertFalse(ThemeSettings().usesMiuixChrome)

        assertEquals(UiStyle.M3E, normalizeUiStyle("M3E"))
        assertEquals(UiStyle.M3E, normalizeUiStyle(" m3e "))
        assertEquals(UiStyle.MIUIX, normalizeUiStyle("MIUIX"))
        assertEquals(UiStyle.MIUIX, normalizeUiStyle(" miuix "))
        listOf(null, "", "  ", "LEGACY", "HYPEROS").forEach {
            assertEquals(UiStyle.M3E, normalizeUiStyle(it))
        }
    }

    @Test
    fun bottomBarStyleFollowsUiStyleAndFloatingToggle() {
        assertEquals(BottomBarStyle.MIUIX_FLOATING, resolveBottomBarStyle(UiStyle.MIUIX, floatingBottomBar = true))
        assertEquals(BottomBarStyle.MIUIX_DOCKED, resolveBottomBarStyle(UiStyle.MIUIX, floatingBottomBar = false))
        assertEquals(BottomBarStyle.M3E_FLOATING, resolveBottomBarStyle(UiStyle.M3E, floatingBottomBar = true))
        assertEquals(BottomBarStyle.M3E_DOCKED, resolveBottomBarStyle(UiStyle.M3E, floatingBottomBar = false))

        val miuixDocked = ThemeSettings(
            uiStyle = UiStyle.MIUIX,
            floatingBottomBar = false,
        )
        assertEquals(BottomBarStyle.MIUIX_DOCKED, miuixDocked.bottomBarStyle)
        assertTrue(miuixDocked.usesMiuixChrome)

        val m3eFloating = ThemeSettings(
            uiStyle = UiStyle.M3E,
            floatingBottomBar = true,
        )
        assertEquals(BottomBarStyle.M3E_FLOATING, m3eFloating.bottomBarStyle)
        assertFalse(m3eFloating.usesMiuixChrome)
    }

    @Test
    fun miuixBlurEnabledByDefaultAndCanBeDisabled() {
        assertTrue(DEFAULT_MIUIX_BLUR_ENABLED)
        assertTrue(ThemeSettings().miuixBlurEnabled)
        assertFalse(ThemeSettings(miuixBlurEnabled = false).miuixBlurEnabled)
    }

    @Test
    fun floatingBottomBarEnabledByDefaultAndCanBeDisabled() {
        assertTrue(DEFAULT_FLOATING_BOTTOM_BAR)
        assertTrue(ThemeSettings().floatingBottomBar)
        assertFalse(ThemeSettings(floatingBottomBar = false).floatingBottomBar)
    }

    @Test
    fun bottomBarLabelsEnabledByDefaultAndCanBeDisabled() {
        assertTrue(DEFAULT_SHOW_BOTTOM_BAR_LABELS)
        assertTrue(ThemeSettings().showBottomBarLabels)
        assertFalse(ThemeSettings(showBottomBarLabels = false).showBottomBarLabels)
    }

    @Test
    fun predictiveBackEnabledByDefaultAndCanBeDisabled() {
        assertTrue(DEFAULT_PREDICTIVE_BACK)
        assertTrue(ThemeSettings().predictiveBackEnabled)
        assertFalse(ThemeSettings(predictiveBackEnabled = false).predictiveBackEnabled)
    }

    @Test
    fun dynamicColorIsEnabledByDefault() {
        assertTrue(DEFAULT_DYNAMIC_COLOR)
        assertTrue(ThemeSettings().dynamicColor)
    }

    @Test
    fun dynamicColorCanBeTurnedOffExplicitly() {
        assertFalse(ThemeSettings(dynamicColor = false).dynamicColor)
    }

    @Test
    fun allEightPresetNamesSurviveValidation() {
        val presets = listOf(
            "MONOCHROMATIC", "RED", "ORANGE", "YELLOW",
            "GREEN", "BLUE", "PURPLE", "MAGENTA",
        )
        presets.forEach { assertEquals(it, normalizeThemeColor(it)) }
        assertEquals(8, presets.size)
    }

    @Test
    fun legacyPresetNamesMapToAospPresets() {
        assertEquals("GREEN", normalizeThemeColor("TEAL"))
        assertEquals("MAGENTA", normalizeThemeColor("ROSE"))
        assertEquals("PURPLE", normalizeThemeColor("INDIGO"))
        assertEquals("MONOCHROMATIC", normalizeThemeColor("MONOCHROME"))
    }

    @Test
    fun invalidThemeValuesFallBackWithoutThrowing() {
        listOf(null, "", "  ", "UNKNOWN").forEach {
            assertEquals(DEFAULT_THEME_COLOR, normalizeThemeColor(it))
        }
        assertEquals("MAGENTA", normalizeThemeColor(" rose "))
    }

    @Test
    fun invalidModeFallsBackToSystem() {
        listOf(null, "", "AUTO", "DARK_BLUE").forEach {
            assertEquals(THEME_MODE_SYSTEM, normalizeThemeMode(it))
        }
        assertEquals(THEME_MODE_LIGHT, normalizeThemeMode(" light "))
        assertEquals(THEME_MODE_DARK, normalizeThemeMode("dark"))
        assertEquals(THEME_MODE_SYSTEM, normalizeThemeMode("SYSTEM"))
    }

    @Test
    fun explicitModesIgnoreSystemAndSystemModeFollowsIt() {
        assertFalse(isDarkTheme(THEME_MODE_LIGHT, systemDark = true))
        assertFalse(isDarkTheme(THEME_MODE_LIGHT, systemDark = false))
        assertTrue(isDarkTheme(THEME_MODE_DARK, systemDark = false))
        assertTrue(isDarkTheme(THEME_MODE_DARK, systemDark = true))
        assertTrue(isDarkTheme(THEME_MODE_SYSTEM, systemDark = true))
        assertFalse(isDarkTheme(THEME_MODE_SYSTEM, systemDark = false))
    }

    @Test
    fun customThemeColorSurvivesNormalization() {
        assertEquals(THEME_COLOR_CUSTOM, normalizeThemeColor("CUSTOM"))
        assertEquals(THEME_COLOR_CUSTOM, normalizeThemeColor(" custom "))
    }

    @Test
    fun normalizeCustomThemeColorAlwaysForcesOpaqueAlpha() {
        assertEquals(0xFF26A69A.toInt(), normalizeCustomThemeColor(0x0026A69A))
        assertEquals(0xFF123456.toInt(), normalizeCustomThemeColor(0x40123456))
        assertEquals(0xFF000000.toInt(), normalizeCustomThemeColor(0x00000000))
    }

    @Test
    fun formatAndParseThemeColorHexRoundTrip() {
        assertEquals("#26A69A", formatThemeColorHex(0xFF26A69A.toInt()))
        assertEquals("#00050A", formatThemeColorHex(0x1200050A))
        assertEquals(0xFF26A69A.toInt(), parseThemeColorHex("#26A69A"))
        assertEquals(0xFF26A69A.toInt(), parseThemeColorHex("  26a69a "))
        assertEquals(0xFFAABBCC.toInt(), parseThemeColorHex("#abc"))
        assertEquals(0xFFFF0088.toInt(), parseThemeColorHex("f08"))
    }

    @Test
    fun parseThemeColorHexRejectsInvalidInputs() {
        listOf(null, "", "   ", "#", "#12", "#1234", "#12345", "#1234567", "#FF26A69A", "#GGGGGG", "xyz")
            .forEach { assertNull("expected null for <$it>", parseThemeColorHex(it)) }
    }
}
