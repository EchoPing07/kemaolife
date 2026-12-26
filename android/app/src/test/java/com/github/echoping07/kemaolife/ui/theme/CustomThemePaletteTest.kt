package com.github.echoping07.kemaolife.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.github.echoping07.kemaolife.data.THEME_COLOR_CUSTOM
import com.github.echoping07.kemaolife.data.THEME_MODE_DARK
import com.github.echoping07.kemaolife.data.THEME_MODE_LIGHT
import com.github.echoping07.kemaolife.data.THEME_MODE_SYSTEM
import com.github.echoping07.kemaolife.data.ThemePaletteStyle
import com.github.echoping07.kemaolife.data.ThemeSettings
import com.github.echoping07.kemaolife.data.UiStyle
import com.materialkolor.hct.Hct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.lightColorScheme as miuixLightColorScheme
import kotlin.math.abs

class CustomThemePaletteTest {
    @Test
    fun hsvAndHslConversionsRoundTripRepresentativeColors() {
        val samples =
            listOf(
                0xFFFF0000.toInt(),
                0xFF00FF00.toInt(),
                0xFF0000FF.toInt(),
                0xFF26A69A.toInt(),
                0xFFE11D48.toInt(),
                0xFFD97706.toInt(),
                0xFF808080.toInt(),
                0xFF000000.toInt(),
                0xFFFFFFFF.toInt(),
            )
        samples.forEach { argb ->
            val hsl = CustomThemePalette.rgbToHsl(argb)
            assertColorClose(argb, CustomThemePalette.hslToRgb(hsl.hue, hsl.saturation, hsl.lightness))

            val hsv = CustomThemePalette.rgbToHsv(argb)
            assertColorClose(argb, CustomThemePalette.hsvToRgb(hsv.hue, hsv.saturation, hsv.value))
        }
    }

    @Test
    fun generatedPalettesMeetReadableContrastAcrossExtremeSeedsAndStyles() {
        val seeds =
            listOf(
                0xFFFFFF00.toInt(), // 纯黄（高明度难色）
                0xFF00FFFF.toInt(), // 纯青
                0xFF0000FF.toInt(), // 纯蓝（低明度）
                0xFFFF0000.toInt(), // 纯红
                0xFF26A69A.toInt(), // 默认青绿
                0xFF0A192F.toInt(), // 极深藏青
                0xFFFFE4EC.toInt(), // 极浅樱粉
                0xFF000000.toInt(), // 纯黑
                0xFFFFFFFF.toInt(), // 纯白
                0xFF808080.toInt(), // 中灰
            )
        for (style in ThemePaletteStyle.entries) {
            for (seed in seeds) {
                for (dark in listOf(false, true)) {
                    val scheme = CustomThemePalette.buildColorScheme(
                        seedArgb = seed,
                        paletteStyle = style,
                        dark = dark,
                    )
                    val tag = "seed=${seed.toHex()} style=$style dark=$dark"
                    assertTrue(
                        "primary/onPrimary contrast ($tag)",
                        CustomThemePalette.contrastRatio(scheme.primary.toArgb(), scheme.onPrimary.toArgb()) >= 4.5,
                    )
                    assertTrue(
                        "primaryContainer/onPrimaryContainer contrast ($tag)",
                        CustomThemePalette.contrastRatio(
                            scheme.primaryContainer.toArgb(),
                            scheme.onPrimaryContainer.toArgb(),
                        ) >= 4.5,
                    )
                    assertTrue(
                        "secondary/onSecondary contrast ($tag)",
                        CustomThemePalette.contrastRatio(
                            scheme.secondary.toArgb(),
                            scheme.onSecondary.toArgb(),
                        ) >= 4.5,
                    )
                    assertTrue(
                        "secondaryContainer/onSecondaryContainer contrast ($tag)",
                        CustomThemePalette.contrastRatio(
                            scheme.secondaryContainer.toArgb(),
                            scheme.onSecondaryContainer.toArgb(),
                        ) >= 4.5,
                    )
                    assertTrue(
                        "tertiary/onTertiary contrast ($tag)",
                        CustomThemePalette.contrastRatio(scheme.tertiary.toArgb(), scheme.onTertiary.toArgb()) >= 4.5,
                    )
                    assertTrue(
                        "tertiaryContainer/onTertiaryContainer contrast ($tag)",
                        CustomThemePalette.contrastRatio(
                            scheme.tertiaryContainer.toArgb(),
                            scheme.onTertiaryContainer.toArgb(),
                        ) >= 4.5,
                    )
                    assertTrue(
                        "surface/onSurface contrast ($tag)",
                        CustomThemePalette.contrastRatio(scheme.surface.toArgb(), scheme.onSurface.toArgb()) >= 7.0,
                    )
                }
            }
        }
    }

    @Test
    fun monochromaticPresetStaysTrulyAchromaticAcrossAllStylesAndModes() {
        for (style in ThemePaletteStyle.entries) {
            for (dark in listOf(false, true)) {
                val scheme = AppThemeColor.MONOCHROMATIC.previewColorScheme(
                    dark = dark,
                    paletteStyle = style,
                )
                val roles = listOf(
                    scheme.primary,
                    scheme.primaryContainer,
                    scheme.secondary,
                    scheme.secondaryContainer,
                    scheme.tertiary,
                    scheme.tertiaryContainer,
                    scheme.surface,
                    scheme.surfaceContainer,
                    scheme.surfaceContainerHigh,
                    scheme.primaryFixed,
                    scheme.inversePrimary,
                )
                roles.forEach { color ->
                    val argb = color.toArgb()
                    val sat = CustomThemePalette.rgbToHsl(argb).saturation
                    assertTrue(
                        "monochromatic role should be pure gray (style=$style dark=$dark got=${argb.toHex()} sat=$sat)",
                        sat < 0.02f,
                    )
                }
            }
        }
    }

    @Test
    fun allEightPresetsPopulateAllRolesWithoutLeakingDefaultPurple() {
        val defaultLightPrimary = 0xFF6750A4.toInt()
        val defaultDarkPrimary = 0xFFD0BCFF.toInt()
        val nonPurplePresets = AppThemeColor.entries.filter { it != AppThemeColor.PURPLE }
        for (preset in nonPurplePresets) {
            for (style in ThemePaletteStyle.entries) {
                for (dark in listOf(false, true)) {
                    val scheme = preset.previewColorScheme(dark = dark, paletteStyle = style)
                    assertNotEquals(
                        "surfaceTint leaked default light purple ($preset/$style/dark=$dark)",
                        defaultLightPrimary,
                        scheme.surfaceTint.toArgb(),
                    )
                    assertNotEquals(
                        "surfaceTint leaked default dark purple ($preset/$style/dark=$dark)",
                        defaultDarkPrimary,
                        scheme.surfaceTint.toArgb(),
                    )
                    assertNotEquals(
                        "inversePrimary leaked default purple ($preset/$style/dark=$dark)",
                        defaultLightPrimary,
                        scheme.inversePrimary.toArgb(),
                    )
                    assertNotEquals(
                        "inversePrimary leaked default dark purple ($preset/$style/dark=$dark)",
                        defaultDarkPrimary,
                        scheme.inversePrimary.toArgb(),
                    )
                    assertNotEquals(
                        "primaryFixedDim leaked default purple ($preset/$style/dark=$dark)",
                        defaultDarkPrimary,
                        scheme.primaryFixedDim.toArgb(),
                    )
                }
            }
        }
    }

    @Test
    fun lightModeKeepsFloatingWhiteCardsOnFaintTintedSurfaceLadder() {
        for (style in ThemePaletteStyle.entries) {
            for (preset in AppThemeColor.entries) {
                val scheme = preset.previewColorScheme(dark = false, paletteStyle = style)
                assertEquals("card container must stay pure white ($preset/$style)", Color.White, scheme.surfaceContainerLow)
                assertEquals(Color.White, scheme.surfaceContainerLowest)

                val pageTone = tone(scheme.surface.toArgb())
                val containerTone = tone(scheme.surfaceContainer.toArgb())
                val highTone = tone(scheme.surfaceContainerHigh.toArgb())
                val highestTone = tone(scheme.surfaceContainerHighest.toArgb())
                assertEquals("page canvas tone ($preset/$style)", 96f, pageTone, 1.0f)
                assertTrue(
                    "surface ($pageTone) > surfaceContainer ($containerTone) ($preset/$style)",
                    pageTone > containerTone,
                )
                assertTrue(
                    "surfaceContainer ($containerTone) > high ($highTone) ($preset/$style)",
                    containerTone > highTone,
                )
                assertTrue(
                    "high ($highTone) > highest ($highestTone) ($preset/$style)",
                    highTone > highestTone,
                )

                val pageArgb = scheme.surface.toArgb()
                if (preset == AppThemeColor.MONOCHROMATIC) {
                    val sat = CustomThemePalette.rgbToHsl(pageArgb).saturation
                    assertTrue("monochromatic surface should be pure gray (got sat=$sat ${pageArgb.toHex()})", sat < 0.02f)
                } else {
                    // 官方 HCT 浅淡主题色底：色度严格控制在柔和区间，既有呼吸感又绝不发浓发累。
                    val pageChroma = Hct.fromInt(pageArgb).chroma
                    assertTrue(
                        "surface chroma should stay subtle for $preset/$style (got $pageChroma ${pageArgb.toHex()})",
                        pageChroma in 0.5..11.0,
                    )
                }
            }
        }
    }

    @Test
    fun paletteStylesProduceDistinctSchemesForChromaticPreset() {
        val schemes = ThemePaletteStyle.entries.map { style ->
            AppThemeColor.BLUE.previewColorScheme(dark = false, paletteStyle = style)
        }
        assertEquals(
            "all four palette styles should generate distinct schemes",
            ThemePaletteStyle.entries.size,
            schemes.toSet().size,
        )
        // Neutral 风格背景色度应明显低于 Vibrant / Expressive。
        val neutralChroma = Hct.fromInt(
            AppThemeColor.BLUE.previewColorScheme(dark = false, paletteStyle = ThemePaletteStyle.NEUTRAL).surface.toArgb(),
        ).chroma
        val expressiveChroma = Hct.fromInt(
            AppThemeColor.BLUE.previewColorScheme(dark = false, paletteStyle = ThemePaletteStyle.EXPRESSIVE).surface.toArgb(),
        ).chroma
        assertTrue(
            "neutral surface chroma ($neutralChroma) should stay subtler than expressive ($expressiveChroma)",
            neutralChroma < expressiveChroma,
        )
    }

    @Test
    fun amoledDarkModeUsesPureBlackCanvasWithElevatedCards() {
        val scheme = AppThemeColor.BLUE.previewColorScheme(
            dark = true,
            paletteStyle = ThemePaletteStyle.EXPRESSIVE,
            amoled = true,
        )
        assertEquals(Color.Black, scheme.background)
        assertEquals(Color.Black, scheme.surface)
        assertEquals(Color.Black, scheme.surfaceContainerLowest)
        assertTrue(
            "amoled card should sit above pure black surface",
            tone(scheme.surfaceContainerLow.toArgb()) > tone(scheme.surface.toArgb()),
        )
        assertTrue(
            "amoled container ladder should be ascending",
            tone(scheme.surfaceContainer.toArgb()) > tone(scheme.surfaceContainerLow.toArgb()) &&
                tone(scheme.surfaceContainerHigh.toArgb()) > tone(scheme.surfaceContainer.toArgb()) &&
                tone(scheme.surfaceContainerHighest.toArgb()) > tone(scheme.surfaceContainerHigh.toArgb()),
        )
    }

    @Test
    fun chromaticSeedPreservesHueAndAchromaticSeedStaysNeutral() {
        val tealLight = CustomThemePalette.generate(
            0xFF26A69A.toInt(),
            dark = false,
            paletteStyle = ThemePaletteStyle.TONAL_SPOT,
        )
        val seedHue = Hct.fromInt(0xFF26A69A.toInt()).hue
        val primaryHue = Hct.fromInt(tealLight.primary).hue
        assertTrue("hue drift too large: $seedHue vs $primaryHue", hueDistance(seedHue.toFloat(), primaryHue.toFloat()) < 15f)

        val grayLight = CustomThemePalette.generate(0xFF777777.toInt(), dark = false)
        assertTrue(
            "gray seed should produce neutral primary (got ${grayLight.primary.toHex()})",
            CustomThemePalette.rgbToHsl(grayLight.primary).saturation < 0.02f,
        )
    }

    @Test
    fun miuixLightNeutralSurfacesStayPureAchromatic() {
        val neutral =
            miuixLightColorScheme(
                surface = Color(0xFFE8F0FF),
                surfaceContainer = Color(0xFFF5F8FF),
                surfaceContainerHigh = Color(0xFFDDE7F8),
                surfaceContainerHighest = Color(0xFFD1DDF2),
            ).withMiuixLightNeutralSurfaces()

        listOf(
            neutral.background,
            neutral.surface,
            neutral.surfaceVariant,
            neutral.surfaceContainer,
            neutral.surfaceContainerHigh,
            neutral.surfaceContainerHighest,
        ).forEach { color ->
            assertEquals(
                "miuix surface should be pure achromatic (${color.toArgb().toHex()})",
                0f,
                CustomThemePalette.rgbToHsl(color.toArgb()).saturation,
                0f,
            )
        }
        assertEquals(97f, tone(neutral.surface.toArgb()), 0.6f)
        assertEquals(100f, tone(neutral.surfaceContainer.toArgb()), 0.6f)
        assertEquals(92f, tone(neutral.surfaceContainerHigh.toArgb()), 0.6f)
        assertEquals(90f, tone(neutral.surfaceContainerHighest.toArgb()), 0.6f)
    }

    @Test
    fun transparentAlphaInSeedIsIgnored() {
        assertEquals(
            CustomThemePalette.generate(0xFF26A69A.toInt(), dark = false),
            CustomThemePalette.generate(0x0026A69A, dark = false),
        )
    }

    @Test
    fun miuixMonochromaticUsesStaticModeWithoutColoredKey() {
        val lightSpec =
            resolveMiuixThemeSpec(
                ThemeSettings(themeColor = "MONOCHROMATIC", themeMode = THEME_MODE_LIGHT, dynamicColor = false),
                dynamicAvailable = true,
            )
        assertEquals(ColorSchemeMode.Light, lightSpec.mode)
        assertNull(lightSpec.keyColor)

        val darkSpec =
            resolveMiuixThemeSpec(
                ThemeSettings(themeColor = "MONOCHROMATIC", themeMode = THEME_MODE_DARK, dynamicColor = false),
                dynamicAvailable = true,
            )
        assertEquals(ColorSchemeMode.Dark, darkSpec.mode)
        assertNull(darkSpec.keyColor)

        val systemSpec =
            resolveMiuixThemeSpec(
                ThemeSettings(themeColor = "MONOCHROMATIC", themeMode = THEME_MODE_SYSTEM, dynamicColor = true),
                dynamicAvailable = false,
            )
        assertEquals(ColorSchemeMode.System, systemSpec.mode)
        assertNull(systemSpec.keyColor)
    }

    @Test
    fun miuixDynamicAndCustomColorSpecsResolveAccurately() {
        val dynamicSpec =
            resolveMiuixThemeSpec(
                ThemeSettings(themeColor = "BLUE", themeMode = THEME_MODE_SYSTEM, dynamicColor = true),
                dynamicAvailable = true,
            )
        assertEquals(ColorSchemeMode.MonetSystem, dynamicSpec.mode)
        assertNull(dynamicSpec.keyColor)

        val customSpec =
            resolveMiuixThemeSpec(
                ThemeSettings(
                    themeColor = THEME_COLOR_CUSTOM,
                    customThemeColor = 0x0026A69A,
                    themeMode = THEME_MODE_DARK,
                    dynamicColor = false,
                ),
                dynamicAvailable = true,
            )
        assertEquals(ColorSchemeMode.MonetDark, customSpec.mode)
        assertEquals(Color(0xFF26A69A), customSpec.keyColor)

        val blueSpec =
            resolveMiuixThemeSpec(
                ThemeSettings(themeColor = "BLUE", themeMode = THEME_MODE_LIGHT, dynamicColor = false),
                dynamicAvailable = true,
            )
        assertEquals(ColorSchemeMode.MonetLight, blueSpec.mode)
        assertEquals(AppThemeColor.BLUE.color, blueSpec.keyColor)
    }

    @Test
    fun semanticColorsMeetWcagContrastAcrossStylesAndModes() {
        for (style in UiStyle.entries) {
            for (dark in listOf(false, true)) {
                val colors = appSemanticColors(dark = dark, uiStyle = style)
                assertTrue(
                    "success container contrast ($style, dark=$dark)",
                    CustomThemePalette.contrastRatio(
                        colors.successContainer.toArgb(),
                        colors.onSuccessContainer.toArgb(),
                    ) >= 4.5,
                )
                assertTrue(
                    "warning container contrast ($style, dark=$dark)",
                    CustomThemePalette.contrastRatio(
                        colors.warningContainer.toArgb(),
                        colors.onWarningContainer.toArgb(),
                    ) >= 4.5,
                )
                assertTrue(
                    "info container contrast ($style, dark=$dark)",
                    CustomThemePalette.contrastRatio(
                        colors.infoContainer.toArgb(),
                        colors.onInfoContainer.toArgb(),
                    ) >= 4.5,
                )
                assertTrue(
                    "error container contrast ($style, dark=$dark)",
                    CustomThemePalette.contrastRatio(
                        colors.errorContainer.toArgb(),
                        colors.onErrorContainer.toArgb(),
                    ) >= 4.5,
                )
            }
        }
    }

    private fun assertColorClose(
        expected: Int,
        actual: Int,
    ) {
        assertEquals(0xFF, (actual ushr 24) and 0xFF)
        assertTrue(abs(((expected ushr 16) and 0xFF) - ((actual ushr 16) and 0xFF)) <= 1)
        assertTrue(abs(((expected ushr 8) and 0xFF) - ((actual ushr 8) and 0xFF)) <= 1)
        assertTrue(abs((expected and 0xFF) - (actual and 0xFF)) <= 1)
    }

    private fun hueDistance(
        a: Float,
        b: Float,
    ): Float {
        val diff = abs(a - b) % 360f
        return if (diff > 180f) 360f - diff else diff
    }

    /** CIE L* 亮度（M3 Tone，0..100）；按 8-bit 量化后的相对亮度反解。 */
    private fun tone(argb: Int): Float {
        val y = CustomThemePalette.relativeLuminance(argb)
        return if (y <= 0.008856) {
            (903.2962962962963 * y).toFloat()
        } else {
            (116.0 * Math.cbrt(y) - 16.0).toFloat()
        }
    }

    private fun Int.toHex(): String = "#%06X".format(this and 0x00FFFFFF)
}
