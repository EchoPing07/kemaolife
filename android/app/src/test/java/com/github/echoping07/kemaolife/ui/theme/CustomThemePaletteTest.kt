package com.github.echoping07.kemaolife.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.github.echoping07.kemaolife.data.THEME_COLOR_CUSTOM
import com.github.echoping07.kemaolife.data.THEME_MODE_DARK
import com.github.echoping07.kemaolife.data.THEME_MODE_LIGHT
import com.github.echoping07.kemaolife.data.THEME_MODE_SYSTEM
import com.github.echoping07.kemaolife.data.ThemeSettings
import com.github.echoping07.kemaolife.data.UiStyle
import org.junit.Assert.assertEquals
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
    fun generatedPalettesMeetReadableContrastAcrossExtremeSeeds() {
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
        seeds.forEach { seed ->
            val light = CustomThemePalette.generate(seed, dark = false)
            assertTrue(
                "light primary/onPrimary contrast for ${seed.toHex()}",
                CustomThemePalette.contrastRatio(light.primary, light.onPrimary) >= 4.5,
            )
            assertTrue(
                "light primaryContainer/onPrimaryContainer contrast for ${seed.toHex()}",
                CustomThemePalette.contrastRatio(light.primaryContainer, light.onPrimaryContainer) >= 7.0,
            )
            assertTrue(
                "light secondary/onSecondary contrast for ${seed.toHex()}",
                CustomThemePalette.contrastRatio(light.secondary, light.onSecondary) >= 4.5,
            )
            assertTrue(
                "light tertiary/onTertiary contrast for ${seed.toHex()}",
                CustomThemePalette.contrastRatio(light.tertiary, light.onTertiary) >= 4.5,
            )

            val dark = CustomThemePalette.generate(seed, dark = true)
            assertTrue(
                "dark primary/onPrimary contrast for ${seed.toHex()}",
                CustomThemePalette.contrastRatio(dark.primary, dark.onPrimary) >= 4.5,
            )
            assertTrue(
                "dark primaryContainer/onPrimaryContainer contrast for ${seed.toHex()}",
                CustomThemePalette.contrastRatio(dark.primaryContainer, dark.onPrimaryContainer) >= 4.5,
            )
            assertTrue(
                "dark primary visible on dark surface for ${seed.toHex()}",
                CustomThemePalette.contrastRatio(dark.primary, 0xFF0F1113.toInt()) >= 7.0,
            )
        }
    }

    @Test
    fun chromaticSeedPreservesHueAndAchromaticSeedStaysNeutral() {
        val tealLight = CustomThemePalette.generate(0xFF26A69A.toInt(), dark = false)
        val seedHue = CustomThemePalette.rgbToHsl(0xFF26A69A.toInt()).hue
        val primaryHue = CustomThemePalette.rgbToHsl(tealLight.primary).hue
        assertTrue("hue drift too large: $seedHue vs $primaryHue", hueDistance(seedHue, primaryHue) < 8f)

        val grayLight = CustomThemePalette.generate(0xFF777777.toInt(), dark = false)
        val grayPrimaryHsl = CustomThemePalette.rgbToHsl(grayLight.primary)
        assertTrue("gray seed should produce neutral primary", grayPrimaryHsl.saturation < 0.05f)
    }

    @Test
    fun lightPageSurfaceKeepsWhiteCardDistinct() {
        val brightCard = CustomThemePalette.colorAtTone(0f, 0f, LightSurfaceBrightTone)
        listOf(0xFF26A69A.toInt(), 0xFFFFFF00.toInt(), 0xFF0000FF.toInt(), 0xFF000000.toInt()).forEach { seed ->
            val palette = CustomThemePalette.generate(seed, dark = false)
            val cardRatio = CustomThemePalette.contrastRatio(brightCard, palette.surfacePage)
            // 画布 = 97（#F6F6F6），纯白卡 = 100（#FFFFFF），底栏 = 94（#EEEEEE）。
            assertTrue("white card should stand out from page surface (got $cardRatio)", cardRatio in 1.06..1.12)
            assertTrue(
                "navigation container should sit cleanly below page surface",
                CustomThemePalette.contrastRatio(palette.surfacePage, palette.surfaceContainer) >= 1.05,
            )
        }
    }

    @Test
    fun lightSurfaceLadderKeepsPillBelowBars() {
        // 纯无彩清透阶梯：page(97) > surfaceContainer(94) > high(92) > highest(90) > pill(88) > selectedText(40)。
        listOf(0xFFD98F93.toInt(), 0xFF8FCE71.toInt(), 0xFF71A9DB.toInt()).forEach { seed ->
            val palette = CustomThemePalette.generate(seed, dark = false)
            val pageTone = tone(palette.surfacePage)
            val containerTone = tone(palette.surfaceContainer)
            val highTone = tone(palette.surfaceHigh)
            val pillTone = tone(palette.secondaryContainer)
            val selectedTextTone = tone(palette.secondary)
            assertTrue("page ($pageTone) must be brighter than container ($containerTone)", pageTone > containerTone)
            assertTrue(
                "container ($containerTone) must be brighter than high ($highTone)",
                containerTone > highTone,
            )
            assertTrue("high ($highTone) must be brighter than pill ($pillTone)", highTone > pillTone)
            assertTrue("selected text ($selectedTextTone) must stay below pill ($pillTone)", selectedTextTone < pillTone)
            assertTrue(
                "selected label must stay readable on the pill",
                CustomThemePalette.contrastRatio(palette.secondary, palette.secondaryContainer) >= 4.5,
            )
        }
    }

    @Test
    fun lightSurfacesStayPureAchromaticAcrossSeeds() {
        listOf(
            0xFFD98F93.toInt(),
            0xFFD99A56.toInt(),
            0xFF8FCE71.toInt(),
            0xFF71A9DB.toInt(),
        ).forEach { seed ->
            val palette = CustomThemePalette.generate(seed, dark = false)
            listOf(
                palette.surfacePage,
                palette.surfaceContainer,
                palette.surfaceHigh,
                palette.surfaceHighest,
            ).forEach { argb ->
                val hsl = CustomThemePalette.rgbToHsl(argb)
                assertEquals(
                    "surface should be pure achromatic for ${seed.toHex()} (got ${argb.toHex()})",
                    0f,
                    hsl.saturation,
                    0f,
                )
            }
            assertEquals(97f, tone(palette.surfacePage), 0.6f)
            assertEquals(94f, tone(palette.surfaceContainer), 0.6f)
            assertEquals(92f, tone(palette.surfaceHigh), 0.6f)
            assertEquals(90f, tone(palette.surfaceHighest), 0.6f)
        }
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
    fun miuixMonochromaticUsesStaticModeWithoutYellowSeed() {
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
