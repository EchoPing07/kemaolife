package com.github.echoping07.kemaolife.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.github.echoping07.kemaolife.data.DEFAULT_PALETTE_STYLE
import com.github.echoping07.kemaolife.data.ThemePaletteStyle
import com.github.echoping07.kemaolife.data.normalizeCustomThemeColor
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.hct.Hct
import com.materialkolor.palettes.TonalPalette
import com.materialkolor.scheme.SchemeExpressive
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeNeutral
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.scheme.SchemeVibrant
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

internal data class HslColor(
    val hue: Float,
    val saturation: Float,
    val lightness: Float,
)

internal data class HsvColor(
    val hue: Float,
    val saturation: Float,
    val value: Float,
)

/**
 * 种子色经官方 HCT 算法派生出的核心色板（纯 ARGB Int，不依赖 Android framework 以便 JVM 单测覆盖）。
 */
internal data class CustomPaletteColors(
    val primary: Int,
    val onPrimary: Int,
    val primaryContainer: Int,
    val onPrimaryContainer: Int,
    val secondary: Int,
    val onSecondary: Int,
    val secondaryContainer: Int,
    val onSecondaryContainer: Int,
    val tertiary: Int,
    val onTertiary: Int,
    val tertiaryContainer: Int,
    val onTertiaryContainer: Int,
    val surfacePage: Int,
    val surfaceContainer: Int,
    val surfaceHigh: Int,
    val surfaceHighest: Int,
)

/**
 * Miuix 浅色纯无彩表面色阶（保留给 Miuix 侧使用，MD3E 走 HCT 中性表面）。
 */
internal const val LightSurfaceBrightTone = 100f
internal const val LightSurfacePageTone = 97f
internal const val LightSurfaceContainerTone = 94f
internal const val LightSurfaceHighTone = 92f
internal const val LightSurfaceHighestTone = 90f

/** 纯无彩灰白表面：饱和度置 0，仅用于 Miuix 浅色清透覆写。 */
internal const val NeutralSurfaceSaturation = 0f

/**
 * MD3E 浅色页面画布 tone（取自官方 HCT `neutralPalette`）：
 * 纯白悬浮卡片（`surfaceContainerLow = 100`）落在浅淡主题色画布（`96`）之上，
 * 下方顺接底栏 / 顶栏滚动态（`94`）与内嵌次级容器（`92 / 90`），既清透耐看又保留主题氛围。
 */
internal const val LightM3ECanvasTone = 96

/**
 * 大面积页面表面的中性色色度上限：保留各风格官方 `neutralPalette.hue` 与所有强调色 100% 的
 * SPEC_2025 表现力输出，仅避免 Expressive/Vibrant 在 SPEC_2025 下将全屏底色推高到 16~18 色度导致久看眼累。
 */
private const val MaxM3ESurfaceNeutralChroma = 8.0

internal object CustomThemePalette {
    fun rgbToHsl(argb: Int): HslColor {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min
        val l = (max + min) * 0.5f
        if (delta == 0f) return HslColor(0f, 0f, l)

        val denom = 1f - abs(2f * l - 1f)
        val s = if (denom == 0f) 0f else (delta / denom).coerceIn(0f, 1f)
        val hue = computeHue(r, g, b, max, delta)
        return HslColor(hue, s, l)
    }

    fun hslToRgb(
        hue: Float,
        saturation: Float,
        lightness: Float,
    ): Int {
        val h = normalizeHue(hue)
        val s = saturation.coerceIn(0f, 1f)
        val l = lightness.coerceIn(0f, 1f)
        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = l - c * 0.5f
        return packSextantRgb(h, c, x, m)
    }

    fun rgbToHsv(argb: Int): HsvColor {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min
        val s = if (max == 0f) 0f else (delta / max).coerceIn(0f, 1f)
        val hue = if (delta == 0f) 0f else computeHue(r, g, b, max, delta)
        return HsvColor(hue, s, max)
    }

    fun hsvToRgb(
        hue: Float,
        saturation: Float,
        value: Float,
    ): Int {
        val h = normalizeHue(hue)
        val s = saturation.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)
        val c = v * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = v - c
        return packSextantRgb(h, c, x, m)
    }

    /** WCAG 2.1 sRGB 相对亮度（0.0 = 纯黑，1.0 = 纯白）。 */
    fun relativeLuminance(argb: Int): Double {
        val r = srgbChannelToLinear(((argb ushr 16) and 0xFF) / 255.0)
        val g = srgbChannelToLinear(((argb ushr 8) and 0xFF) / 255.0)
        val b = srgbChannelToLinear((argb and 0xFF) / 255.0)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /** WCAG 2.1 对比度比值（1.0 ~ 21.0）。 */
    fun contrastRatio(
        firstArgb: Int,
        secondArgb: Int,
    ): Double {
        val l1 = relativeLuminance(firstArgb)
        val l2 = relativeLuminance(secondArgb)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    /** Material 3 Tone（CIE L* 0..100）对应的目标相对亮度 Y。 */
    fun toneToLuminance(tone: Float): Double {
        val t = tone.coerceIn(0f, 100f).toDouble()
        return if (t <= 8.0) {
            t / 903.2962962962963
        } else {
            val f = (t + 16.0) / 116.0
            f * f * f
        }
    }

    /**
     * 固定色相与饱和度，通过二分搜索 HSL 明度使输出命中目标 Tone 的相对亮度。
     * 保留给 Miuix 纯无彩浅色表面常量计算。
     */
    fun colorAtTone(
        hue: Float,
        saturation: Float,
        tone: Float,
    ): Int {
        if (tone <= 0f) return 0xFF000000.toInt()
        if (tone >= 100f) return 0xFFFFFFFF.toInt()
        val targetY = toneToLuminance(tone)
        var low = 0f
        var high = 1f
        repeat(16) {
            val mid = (low + high) * 0.5f
            val y = relativeLuminance(hslToRgb(hue, saturation, mid))
            if (y < targetY) low = mid else high = mid
        }
        return hslToRgb(hue, saturation, (low + high) * 0.5f)
    }

    /**
     * 基于官方 Material Color Utilities（HCT + M3E 2025 规范）构造完整 [DynamicScheme]。
     *
     * 近无彩种子（纯黑 / 纯白 / 灰）与显式单色预设统一走 `SchemeMonochrome`，
     * 避免低色度色相噪声在 Expressive / Vibrant 变体中被放大成意外彩色。
     */
    internal fun buildDynamicScheme(
        seedArgb: Int,
        paletteStyle: ThemePaletteStyle = DEFAULT_PALETTE_STYLE,
        dark: Boolean,
        forceMonochrome: Boolean = false,
    ): DynamicScheme {
        val normalized = normalizeCustomThemeColor(seedArgb)
        val hct = Hct.fromInt(normalized)
        val useMonochrome = forceMonochrome || hct.chroma < 4.0 || hct.tone < 3.0 || hct.tone > 97.0
        if (useMonochrome) {
            return SchemeMonochrome(
                sourceColorHct = hct,
                isDark = dark,
                contrastLevel = 0.0,
                specVersion = ColorSpec.SpecVersion.SPEC_2025,
            )
        }
        return when (paletteStyle) {
            ThemePaletteStyle.EXPRESSIVE -> SchemeExpressive(
                sourceColorHct = hct,
                isDark = dark,
                contrastLevel = 0.0,
                specVersion = ColorSpec.SpecVersion.SPEC_2025,
            )

            ThemePaletteStyle.TONAL_SPOT -> SchemeTonalSpot(
                sourceColorHct = hct,
                isDark = dark,
                contrastLevel = 0.0,
                specVersion = ColorSpec.SpecVersion.SPEC_2025,
            )

            ThemePaletteStyle.VIBRANT -> SchemeVibrant(
                sourceColorHct = hct,
                isDark = dark,
                contrastLevel = 0.0,
                specVersion = ColorSpec.SpecVersion.SPEC_2025,
            )

            ThemePaletteStyle.NEUTRAL -> SchemeNeutral(
                sourceColorHct = hct,
                isDark = dark,
                contrastLevel = 0.0,
                specVersion = ColorSpec.SpecVersion.SPEC_2025,
            )
        }
    }

    /**
     * 将官方 HCT [DynamicScheme] 映射为全部 48 个 MD3 Expressive [ColorScheme] 角色：
     * - 浅色：采用 Android 16 Expressive 悬浮白卡层级——画布取 `neutralPalette.tone(96)`（浅淡主题色），
     *   卡片 / 弹层（`surfaceContainerLow` / `surfaceContainerLowest`）为纯白 `#FFFFFF`，
     *   底栏 / 顶栏滚动态（`surfaceContainer`）与内嵌次级容器（`High` / `Highest`）严格遵循官方阶梯；
     * - 深色：完全使用官方带微弱色温的深色表面阶梯；AMOLED 开启时将主画布压至纯黑并保留清晰的暗色容器阶梯。
     */
    internal fun buildColorScheme(
        seedArgb: Int,
        paletteStyle: ThemePaletteStyle = DEFAULT_PALETTE_STYLE,
        dark: Boolean,
        amoled: Boolean = false,
        forceMonochrome: Boolean = false,
    ): ColorScheme {
        val scheme = buildDynamicScheme(
            seedArgb = seedArgb,
            paletteStyle = paletteStyle,
            dark = dark,
            forceMonochrome = forceMonochrome,
        )
        val surfaceNeutral = subtleSurfaceNeutralPalette(scheme)
        val lightCanvas = Color(surfaceNeutral.tone(LightM3ECanvasTone))
        val base =
            ColorScheme(
                primary = Color(scheme.primary),
                onPrimary = Color(scheme.onPrimary),
                primaryContainer = Color(scheme.primaryContainer),
                onPrimaryContainer = Color(scheme.onPrimaryContainer),
                inversePrimary = Color(scheme.inversePrimary),
                secondary = Color(scheme.secondary),
                onSecondary = Color(scheme.onSecondary),
                secondaryContainer = Color(scheme.secondaryContainer),
                onSecondaryContainer = Color(scheme.onSecondaryContainer),
                tertiary = Color(scheme.tertiary),
                onTertiary = Color(scheme.onTertiary),
                tertiaryContainer = Color(scheme.tertiaryContainer),
                onTertiaryContainer = Color(scheme.onTertiaryContainer),
                background = if (dark) Color(surfaceNeutral.tone(6)) else lightCanvas,
                onBackground = Color(scheme.onBackground),
                surface = if (dark) Color(surfaceNeutral.tone(6)) else lightCanvas,
                onSurface = Color(scheme.onSurface),
                surfaceVariant = Color(scheme.surfaceVariant),
                onSurfaceVariant = Color(scheme.onSurfaceVariant),
                surfaceTint = Color(scheme.surfaceTint),
                inverseSurface = Color(scheme.inverseSurface),
                inverseOnSurface = Color(scheme.inverseOnSurface),
                error = Color(scheme.error),
                onError = Color(scheme.onError),
                errorContainer = Color(scheme.errorContainer),
                onErrorContainer = Color(scheme.onErrorContainer),
                outline = Color(scheme.outline),
                outlineVariant = Color(scheme.outlineVariant),
                scrim = Color(scheme.scrim),
                surfaceBright = if (dark) Color(surfaceNeutral.tone(24)) else Color.White,
                surfaceDim = Color(surfaceNeutral.tone(if (dark) 6 else 87)),
                surfaceContainer = Color(surfaceNeutral.tone(if (dark) 12 else 94)),
                surfaceContainerHigh = Color(surfaceNeutral.tone(if (dark) 17 else 92)),
                surfaceContainerHighest = Color(surfaceNeutral.tone(if (dark) 22 else 90)),
                surfaceContainerLow = if (dark) Color(surfaceNeutral.tone(10)) else Color.White,
                surfaceContainerLowest = if (dark) Color(surfaceNeutral.tone(4)) else Color.White,
                primaryFixed = Color(scheme.primaryFixed),
                primaryFixedDim = Color(scheme.primaryFixedDim),
                onPrimaryFixed = Color(scheme.onPrimaryFixed),
                onPrimaryFixedVariant = Color(scheme.onPrimaryFixedVariant),
                secondaryFixed = Color(scheme.secondaryFixed),
                secondaryFixedDim = Color(scheme.secondaryFixedDim),
                onSecondaryFixed = Color(scheme.onSecondaryFixed),
                onSecondaryFixedVariant = Color(scheme.onSecondaryFixedVariant),
                tertiaryFixed = Color(scheme.tertiaryFixed),
                tertiaryFixedDim = Color(scheme.tertiaryFixedDim),
                onTertiaryFixed = Color(scheme.onTertiaryFixed),
                onTertiaryFixedVariant = Color(scheme.onTertiaryFixedVariant),
            )
        return if (dark && amoled) {
            base.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceDim = Color.Black,
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = Color(surfaceNeutral.tone(6)),
                surfaceContainer = Color(surfaceNeutral.tone(10)),
                surfaceContainerHigh = Color(surfaceNeutral.tone(15)),
                surfaceContainerHighest = Color(surfaceNeutral.tone(20)),
            )
        } else {
            base
        }
    }

    private fun subtleSurfaceNeutralPalette(scheme: DynamicScheme): TonalPalette {
        val neutral = scheme.neutralPalette
        return if (neutral.chroma > MaxM3ESurfaceNeutralChroma) {
            TonalPalette.fromHueAndChroma(neutral.hue, MaxM3ESurfaceNeutralChroma)
        } else {
            neutral
        }
    }

    /** 从任意用户种子色派生核心色板（供纯 JVM 单测校验对比度、色阶与风格差异）。 */
    fun generate(
        seedArgb: Int,
        dark: Boolean,
        paletteStyle: ThemePaletteStyle = DEFAULT_PALETTE_STYLE,
        forceMonochrome: Boolean = false,
    ): CustomPaletteColors {
        val scheme = buildDynamicScheme(
            seedArgb = seedArgb,
            paletteStyle = paletteStyle,
            dark = dark,
            forceMonochrome = forceMonochrome,
        )
        val surfaceNeutral = subtleSurfaceNeutralPalette(scheme)
        return CustomPaletteColors(
            primary = scheme.primary,
            onPrimary = scheme.onPrimary,
            primaryContainer = scheme.primaryContainer,
            onPrimaryContainer = scheme.onPrimaryContainer,
            secondary = scheme.secondary,
            onSecondary = scheme.onSecondary,
            secondaryContainer = scheme.secondaryContainer,
            onSecondaryContainer = scheme.onSecondaryContainer,
            tertiary = scheme.tertiary,
            onTertiary = scheme.onTertiary,
            tertiaryContainer = scheme.tertiaryContainer,
            onTertiaryContainer = scheme.onTertiaryContainer,
            surfacePage = surfaceNeutral.tone(if (dark) 6 else LightM3ECanvasTone),
            surfaceContainer = surfaceNeutral.tone(if (dark) 12 else 94),
            surfaceHigh = surfaceNeutral.tone(if (dark) 17 else 92),
            surfaceHighest = surfaceNeutral.tone(if (dark) 22 else 90),
        )
    }

    private fun computeHue(
        r: Float,
        g: Float,
        b: Float,
        max: Float,
        delta: Float,
    ): Float {
        val raw =
            when (max) {
                r -> ((g - b) / delta) % 6f
                g -> (b - r) / delta + 2f
                else -> (r - g) / delta + 4f
            } * 60f
        return normalizeHue(raw)
    }

    private fun normalizeHue(hue: Float): Float = ((hue % 360f) + 360f) % 360f

    private fun packSextantRgb(
        h: Float,
        c: Float,
        x: Float,
        m: Float,
    ): Int {
        val r1: Float
        val g1: Float
        val b1: Float
        when {
            h < 60f -> {
                r1 = c
                g1 = x
                b1 = 0f
            }

            h < 120f -> {
                r1 = x
                g1 = c
                b1 = 0f
            }

            h < 180f -> {
                r1 = 0f
                g1 = c
                b1 = x
            }

            h < 240f -> {
                r1 = 0f
                g1 = x
                b1 = c
            }

            h < 300f -> {
                r1 = x
                g1 = 0f
                b1 = c
            }

            else -> {
                r1 = c
                g1 = 0f
                b1 = x
            }
        }
        val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun srgbChannelToLinear(channel: Double): Double =
        if (channel <= 0.04045) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)
}
