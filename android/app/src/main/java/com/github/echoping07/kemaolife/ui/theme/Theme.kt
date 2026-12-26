package com.github.echoping07.kemaolife.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import com.github.echoping07.kemaolife.data.DEFAULT_PALETTE_STYLE
import com.github.echoping07.kemaolife.data.THEME_COLOR_CUSTOM
import com.github.echoping07.kemaolife.data.THEME_MODE_DARK
import com.github.echoping07.kemaolife.data.THEME_MODE_LIGHT
import com.github.echoping07.kemaolife.data.ThemePaletteStyle
import com.github.echoping07.kemaolife.data.ThemeSettings
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.data.isDarkTheme
import com.github.echoping07.kemaolife.data.normalizeCustomThemeColor
import com.github.echoping07.kemaolife.data.normalizeThemeColor
import com.github.echoping07.kemaolife.data.normalizeThemeMode
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import java.util.concurrent.ConcurrentHashMap

/**
 * 8 组预设主题种子色（键名与历史偏好一一对应，零迁移成本）。
 *
 * - MD3E 侧由 Google Material Color Utilities（HCT + 2025 规范）按当前 [ThemePaletteStyle]
 *   动态派生完整 48 色角色；`MONOCHROMATIC` 始终走官方 `SchemeMonochrome` 纯黑白灰；
 * - Miuix 侧由 [resolveMiuixThemeSpec] 消费（`MONOCHROMATIC` 走静态默认，其余 7 色传作 Monet `keyColor`）。
 */
internal enum class AppThemeColor(
    val label: String,
    val color: Color,
) {
    MONOCHROMATIC("单色", Color(0xFF808080)),
    RED("红色", Color(0xFFD94A4E)),
    ORANGE("橙色", Color(0xFFE67E22)),
    YELLOW("黄色", Color(0xFFD4A72C)),
    GREEN("绿色", Color(0xFF3E8E41)),
    BLUE("蓝色", Color(0xFF2B6CB0)),
    PURPLE("紫色", Color(0xFF6750A4)),
    MAGENTA("品红色", Color(0xFFC23B85)),
}

/** 预览与实际主题共用 HCT 生成逻辑，确保各调色风格与深浅色阶完全一致。 */
internal fun AppThemeColor.previewColorScheme(
    dark: Boolean,
    paletteStyle: ThemePaletteStyle = DEFAULT_PALETTE_STYLE,
    amoled: Boolean = false,
): ColorScheme = presetColorScheme(this, dark, paletteStyle, amoled)

/** 自定义主题色的色板生成入口，供预览与全局主题共用。 */
internal fun customColorScheme(
    seedArgb: Int,
    dark: Boolean,
    paletteStyle: ThemePaletteStyle = DEFAULT_PALETTE_STYLE,
    amoled: Boolean = false,
): ColorScheme = CustomThemePalette.buildColorScheme(
    seedArgb = seedArgb,
    paletteStyle = paletteStyle,
    dark = dark,
    amoled = amoled,
)

/**
 * Miuix 浅色纯无彩表面色阶常量（仅用于 Miuix 侧，不动 MD3E）：
 * 画布 `97`（`#F6F6F6`），卡片 / 弹层纯白 `100`（`#FFFFFF`），次级容器 `92 / 90`。
 */
private val LightNeutralSurfaceBright =
    Color(CustomThemePalette.colorAtTone(0f, NeutralSurfaceSaturation, LightSurfaceBrightTone))
private val LightNeutralSurfacePage =
    Color(CustomThemePalette.colorAtTone(0f, NeutralSurfaceSaturation, LightSurfacePageTone))
private val LightNeutralSurfaceHigh =
    Color(CustomThemePalette.colorAtTone(0f, NeutralSurfaceSaturation, LightSurfaceHighTone))
private val LightNeutralSurfaceHighest =
    Color(CustomThemePalette.colorAtTone(0f, NeutralSurfaceSaturation, LightSurfaceHighestTone))

/**
 * 缓存 `(AppThemeColor, ThemePaletteStyle, dark, amoled)` 预设配色，
 * 让外观页 8 个预览圆环与全局 `KemaolifeTheme` 共用同一份 `ColorScheme`，避免重复 HCT 求解。
 */
private val presetSchemeCache = ConcurrentHashMap<Int, ColorScheme>()

private fun presetCacheKey(
    theme: AppThemeColor,
    paletteStyle: ThemePaletteStyle,
    dark: Boolean,
    amoled: Boolean,
): Int {
    val styleBits = if (theme == AppThemeColor.MONOCHROMATIC) 0 else paletteStyle.ordinal
    return (theme.ordinal shl 5) or (styleBits shl 2) or (if (dark) 2 else 0) or (if (dark && amoled) 1 else 0)
}

private fun presetColorScheme(
    theme: AppThemeColor,
    dark: Boolean,
    paletteStyle: ThemePaletteStyle,
    amoled: Boolean,
): ColorScheme =
    presetSchemeCache.computeIfAbsent(presetCacheKey(theme, paletteStyle, dark, amoled)) {
        CustomThemePalette.buildColorScheme(
            seedArgb = theme.color.toArgb(),
            paletteStyle = paletteStyle,
            dark = dark,
            amoled = amoled,
            forceMonochrome = theme == AppThemeColor.MONOCHROMATIC,
        )
    }

/**
 * Miuix 浅色纯无彩清透覆写：页面画布 `surface` 设为 tone 97（`#F6F6F6`），
 * 卡片 / 弹层 / 悬浮底栏使用纯白 tone 100（`#FFFFFF`），次级容器落到 tone 92 / 90。
 */
internal fun Colors.withMiuixLightNeutralSurfaces(): Colors =
    copy(
        background = LightNeutralSurfaceBright,
        surface = LightNeutralSurfacePage,
        surfaceVariant = LightNeutralSurfaceHigh,
        surfaceContainer = LightNeutralSurfaceBright,
        surfaceContainerHigh = LightNeutralSurfaceHigh,
        surfaceContainerHighest = LightNeutralSurfaceHighest,
    )

/**
 * Miuix AMOLED 深色表面覆写：仅在 `dark && amoled` 时应用，
 * 将页面画布压至纯黑并保留清晰的容器阶梯与原有强调色/文字前景对比度。
 */
internal fun Colors.withMiuixAmoledSurfaces(): Colors =
    copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceVariant = Color(0xFF080808),
        surfaceContainer = Color(0xFF101010),
        surfaceContainerHigh = Color(0xFF181818),
        surfaceContainerHighest = Color(0xFF202020),
    )

/**
 * 解析 Miuix 侧的 `(ColorSchemeMode, keyColor)` 映射（纯函数，供 JVM 单测覆盖）。
 *
 * - 莫奈动态取色开启且 API >= 31：`MonetSystem / MonetLight / MonetDark` 且 `keyColor = null`（走系统壁纸动态色）；
 * - 自定义色：`Monet*` + 归一化后的 `customThemeColor`；
 * - `MONOCHROMATIC` 预设：采用 Miuix 默认静态 `System / Light / Dark`（`keyColor = null`）；
 * - 其余 7 个彩色预设：`Monet*` + 预设主 seed。
 */
internal data class MiuixThemeSpec(
    val mode: ColorSchemeMode,
    val keyColor: Color?,
)

internal fun resolveMiuixThemeSpec(
    settings: ThemeSettings,
    dynamicAvailable: Boolean,
): MiuixThemeSpec {
    val normalizedMode = normalizeThemeMode(settings.themeMode)
    val normalizedColor = normalizeThemeColor(settings.themeColor)

    fun staticMode(): ColorSchemeMode =
        when (normalizedMode) {
            THEME_MODE_LIGHT -> ColorSchemeMode.Light
            THEME_MODE_DARK -> ColorSchemeMode.Dark
            else -> ColorSchemeMode.System
        }

    fun monetMode(): ColorSchemeMode =
        when (normalizedMode) {
            THEME_MODE_LIGHT -> ColorSchemeMode.MonetLight
            THEME_MODE_DARK -> ColorSchemeMode.MonetDark
            else -> ColorSchemeMode.MonetSystem
        }

    if (settings.dynamicColor && dynamicAvailable) {
        return MiuixThemeSpec(mode = monetMode(), keyColor = null)
    }
    if (normalizedColor == THEME_COLOR_CUSTOM) {
        return MiuixThemeSpec(
            mode = monetMode(),
            keyColor = Color(normalizeCustomThemeColor(settings.customThemeColor)),
        )
    }
    val preset =
        AppThemeColor.entries.firstOrNull { it.name == normalizedColor }
            ?: AppThemeColor.BLUE
    if (preset == AppThemeColor.MONOCHROMATIC) {
        return MiuixThemeSpec(mode = staticMode(), keyColor = null)
    }
    return MiuixThemeSpec(mode = monetMode(), keyColor = preset.color)
}

/**
 * M3E 排版：保留 `MaterialExpressiveTheme` 默认的 15 基线 + 15 `*Emphasized` 槽位，
 * 仅对中文标题字距做轻微收敛，不破坏任何 `*Emphasized` 槽位。
 */
internal val AppM3ETypography =
    Typography().let { base ->
        base.copy(
            displaySmall = base.displaySmall.copy(letterSpacing = 0.sp),
            headlineLarge = base.headlineLarge.copy(letterSpacing = 0.sp),
            headlineMedium = base.headlineMedium.copy(fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = 0.sp),
            headlineSmall = base.headlineSmall.copy(fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = 0.sp),
            titleLarge = base.titleLarge.copy(fontSize = 19.sp, lineHeight = 25.sp, letterSpacing = 0.sp),
            titleMedium = base.titleMedium.copy(letterSpacing = 0.sp),
            titleSmall = base.titleSmall.copy(letterSpacing = 0.sp),
        )
    }

internal fun resolveM3EColorScheme(
    context: Context,
    settings: ThemeSettings,
    dark: Boolean,
): ColorScheme {
    val normalizedTheme = normalizeThemeColor(settings.themeColor)
    val style = settings.paletteStyle
    return when {
        settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            // 读取系统壁纸动态调色板中阶主色（Tone 50），经同一套官方 HCT 引擎按当前调色风格派生：
            // 既保留壁纸主色，又让「灵动 / 标准 / 鲜活 / 柔和」与悬浮白卡层次在莫奈模式下即时生效。
            val wallpaperSeed = context.getColor(android.R.color.system_accent1_500)
            CustomThemePalette.buildColorScheme(
                seedArgb = wallpaperSeed,
                paletteStyle = style,
                dark = dark,
                amoled = settings.amoled,
            )
        }

        normalizedTheme == THEME_COLOR_CUSTOM -> {
            customColorScheme(
                seedArgb = settings.customThemeColor,
                dark = dark,
                paletteStyle = style,
                amoled = settings.amoled,
            )
        }

        else -> {
            val preset =
                AppThemeColor.entries.firstOrNull { it.name == normalizedTheme }
                    ?: AppThemeColor.BLUE
            presetColorScheme(
                theme = preset,
                dark = dark,
                paletteStyle = style,
                amoled = settings.amoled,
            )
        }
    }
}

@Composable
internal fun rememberMiuixColors(
    settings: ThemeSettings,
    dark: Boolean,
): Colors {
    val dynamicAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val spec =
        remember(
            settings.themeMode,
            settings.dynamicColor,
            settings.themeColor,
            settings.customThemeColor,
            dynamicAvailable,
        ) {
            resolveMiuixThemeSpec(settings, dynamicAvailable)
        }
    val controller =
        remember(spec, dark) {
            ThemeController(
                colorSchemeMode = spec.mode,
                keyColor = spec.keyColor,
                isDark = dark,
            )
        }
    val derived = controller.currentColors()
    return remember(derived, dark, settings.amoled) {
        when {
            dark && settings.amoled -> derived.withMiuixAmoledSurfaces()
            !dark -> derived.withMiuixLightNeutralSurfaces()
            else -> derived
        }
    }
}

/**
 * 全应用唯一根主题入口：由单一 [ThemeSettings] 同时驱动 MD3 Expressive 与 Miuix 色彩、
 * 动效、形状、业务语义色与顶底栏模糊能力状态。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun KemaolifeTheme(
    settings: ThemeSettings = ThemeSettings(),
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val dark = isDarkTheme(settings.themeMode, darkTheme)
    val context = LocalContext.current
    val m3eColors =
        remember(
            context,
            settings.dynamicColor,
            dark,
            settings.amoled,
            settings.themeColor,
            settings.customThemeColor,
            settings.paletteStyle,
        ) {
            resolveM3EColorScheme(context = context, settings = settings, dark = dark)
        }
    val semanticColors =
        remember(dark, settings.uiStyle) {
            appSemanticColors(dark = dark, uiStyle = settings.uiStyle)
        }
    val blurActive =
        remember(settings.miuixBlurEnabled, settings.usesMiuixChrome) {
            settings.miuixBlurEnabled && settings.usesMiuixChrome && isRuntimeShaderSupported()
        }

    CompositionLocalProvider(
        LocalUiStyle provides settings.uiStyle,
        LocalIsDarkTheme provides dark,
        LocalAppSemanticColors provides semanticColors,
        LocalMiuixBlurActive provides blurActive,
    ) {
        MaterialExpressiveTheme(
            colorScheme = m3eColors,
            motionScheme = MotionScheme.expressive(),
            shapes = AppM3EShapes,
            typography = AppM3ETypography,
        ) {
            if (settings.uiStyle == UiStyle.MIUIX) {
                val miuixColors = rememberMiuixColors(settings = settings, dark = dark)
                MiuixTheme(colors = miuixColors, content = content)
            } else {
                content()
            }
        }
    }
}
