package com.github.echoping07.kemaolife.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import com.github.echoping07.kemaolife.data.THEME_COLOR_CUSTOM
import com.github.echoping07.kemaolife.data.THEME_MODE_DARK
import com.github.echoping07.kemaolife.data.THEME_MODE_LIGHT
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
 * AOSP ThemePicker/ThemesStub 的 8 个基础色取自
 * `packages/apps/ThemePicker/themes/res/values/colors.xml` 的 `color_secondary_*`，
 * 名称取自同目录 `strings.xml`。颜色值本身只是生成配色方案的 seed，
 * 实际 primary / container / on-* 仍按 M3 色角色派生；预览不直接展示 seed。
 */
internal enum class AppThemeColor(
    val label: String,
    val color: Color,
    val secondarySeed: Color,
    val tertiarySeed: Color,
) {
    MONOCHROMATIC("单色", Color(0xFFFFFF00), Color(0xFF9A9A9A), Color(0xFFB0B0B0)),
    RED("红色", Color(0xFFFFB2B5), Color(0xFFD98F93), Color(0xFFB7779C)),
    ORANGE("橙色", Color(0xFFFFB868), Color(0xFFD99A56), Color(0xFFB78C77)),
    YELLOW("黄色", Color(0xFFE9C44A), Color(0xFFC7A73F), Color(0xFFA9AE66)),
    GREEN("绿色", Color(0xFFBAF293), Color(0xFF8FCE71), Color(0xFF70AE86)),
    BLUE("蓝色", Color(0xFF96CBFF), Color(0xFF71A9DB), Color(0xFF7C8FC4)),
    PURPLE("紫色", Color(0xFFCBBFFF), Color(0xFFA99CDC), Color(0xFF8F83C2)),
    MAGENTA("品红色", Color(0xFFF5ACFB), Color(0xFFD18CD7), Color(0xFFB777A8)),
}

/** 预览与实际主题共用生成逻辑，确保容器色和深色色阶一致。 */
internal fun AppThemeColor.previewColorScheme(
    dark: Boolean,
    amoled: Boolean = false,
): ColorScheme = presetColorScheme(this, dark, amoled)

/** 自定义主题色的色板生成入口，供预览与全局主题共用。 */
internal fun customColorScheme(
    seedArgb: Int,
    dark: Boolean,
    amoled: Boolean = false,
): ColorScheme {
    val palette = CustomThemePalette.generate(seedArgb, dark)
    val base =
        baseColorScheme(
            dark = dark,
            surfaces =
                LightSurfaces(
                    page = Color(palette.surfacePage),
                    container = Color(palette.surfaceContainer),
                    high = Color(palette.surfaceHigh),
                    highest = Color(palette.surfaceHighest),
                ),
        )
    val colored =
        base.copy(
            primary = Color(palette.primary),
            onPrimary = Color(palette.onPrimary),
            primaryContainer = Color(palette.primaryContainer),
            onPrimaryContainer = Color(palette.onPrimaryContainer),
            secondary = Color(palette.secondary),
            onSecondary = Color(palette.onSecondary),
            secondaryContainer = Color(palette.secondaryContainer),
            onSecondaryContainer = Color(palette.onSecondaryContainer),
            tertiary = Color(palette.tertiary),
            onTertiary = Color(palette.onTertiary),
            tertiaryContainer = Color(palette.tertiaryContainer),
            onTertiaryContainer = Color(palette.onTertiaryContainer),
        )
    return if (dark && amoled) colored.withAmoledSurfaces() else colored
}

/**
 * 浅色表面色阶：页面 / 底栏 / 浮层取当前预设 secondarySeed 的色相，按 CIE L* tone 派生。
 *
 * 不再用固定 HSL 明度：同一 tone 下不同色相的视觉明度一致，页面与底栏 / 药丸之间的
 * 阶梯才稳定；中性表面饱和度压到 [NeutralSurfaceSaturation]，否则大面积浅灰显脏。
 * 顺序硬约束：`page(96) > container(92) > high(90) > secondaryContainer(88)`。
 */
private data class LightSurfaces(
    val page: Color,
    val container: Color,
    val high: Color,
    val highest: Color,
)

private fun AppThemeColor.lightSurface(tone: Float): Color =
    Color(CustomThemePalette.colorAtTone(surfaceHue(), NeutralSurfaceSaturation, tone))

/** 单色预设无可用色相，沿用冷中性色相，保证 8 个预设的灰阶同明度。 */
private fun AppThemeColor.surfaceHue(): Float =
    if (this == AppThemeColor.MONOCHROMATIC) {
        210f
    } else {
        CustomThemePalette.rgbToHsl(secondarySeed.toArgb()).hue
    }

private fun AppThemeColor.lightSurfaces(): LightSurfaces =
    LightSurfaces(
        page = lightSurface(LightSurfacePageTone),
        container = lightSurface(LightSurfaceContainerTone),
        high = lightSurface(LightSurfaceHighTone),
        highest = lightSurface(LightSurfaceHighestTone),
    )

/**
 * 缓存 16 组 `(AppThemeColor, dark)` 预设配色（另按需缓存 8 组深色 AMOLED），
 * 让外观页预览与全局 `KemaolifeTheme` 共用同一份 `ColorScheme`，避免反复计算 HSL/blend。
 */
private val presetSchemeCache = ConcurrentHashMap<Int, ColorScheme>()

private fun presetCacheKey(
    theme: AppThemeColor,
    dark: Boolean,
    amoled: Boolean,
): Int = (theme.ordinal shl 2) or (if (dark) 2 else 0) or (if (dark && amoled) 1 else 0)

private fun presetColorScheme(
    theme: AppThemeColor,
    dark: Boolean,
    amoled: Boolean,
): ColorScheme {
    val base =
        presetSchemeCache.computeIfAbsent(presetCacheKey(theme, dark, amoled = false)) {
            buildPresetColorScheme(theme, dark)
        }
    if (!dark || !amoled) return base
    return presetSchemeCache.computeIfAbsent(presetCacheKey(theme, dark = true, amoled = true)) {
        base.withAmoledSurfaces()
    }
}

private fun buildPresetColorScheme(
    theme: AppThemeColor,
    dark: Boolean,
): ColorScheme {
    val argb = theme.color.toArgb()
    val secArgb = theme.secondarySeed.toArgb()
    val tertArgb = theme.tertiarySeed.toArgb()

    // AOSP 基础色是浅亮 seed；先把 seed 归一为 M3 角色用的「色相 + 饱和」再按 tone 出值，
    // 不再用 HSL 明度 + 白 / 黑混合：混合会让高明度黄 / 绿落到 tone 60+，
    // 选中文字与药丸对比不足（M3 要求 secondary = tone 40）。
    val primaryHue = CustomThemePalette.rgbToHsl(argb).hue
    val secondaryHue = CustomThemePalette.rgbToHsl(secArgb).hue
    val tertiaryHue = CustomThemePalette.rgbToHsl(tertArgb).hue
    val primarySat = accentSat(argb, minSaturation = 0.18f, maxSaturation = 0.88f)
    val secondarySat = accentSat(secArgb, minSaturation = 0.10f, maxSaturation = 0.34f)
    val tertiarySat = accentSat(tertArgb, minSaturation = 0.18f, maxSaturation = 0.56f)
    val primaryContainerSat = (primarySat * 0.78f).coerceAtMost(0.66f)
    val tertiaryContainerSat = (tertiarySat * 0.78f).coerceAtMost(0.60f)

    val base =
        baseColorScheme(
            dark = dark,
            surfaces = if (dark) null else theme.lightSurfaces(),
        )
    return if (dark) {
        base.copy(
            primary = Color(CustomThemePalette.colorAtTone(primaryHue, (primarySat * 0.85f).coerceAtMost(0.78f), 80f)),
            onPrimary = Color(0xFF101418),
            primaryContainer = Color(CustomThemePalette.colorAtTone(primaryHue, primarySat, 30f)),
            onPrimaryContainer = Color(0xFFEAF2F8),
            secondary = Color(CustomThemePalette.colorAtTone(secondaryHue, secondarySat, 80f)),
            onSecondary = Color(0xFF101418),
            secondaryContainer = Color(CustomThemePalette.colorAtTone(secondaryHue, secondarySat, 30f)),
            onSecondaryContainer = Color(0xFFEAF2F8),
            tertiary = Color(CustomThemePalette.colorAtTone(tertiaryHue, (tertiarySat * 0.85f).coerceAtMost(0.70f), 80f)),
            tertiaryContainer = Color(CustomThemePalette.colorAtTone(tertiaryHue, tertiarySat, 30f)),
            onTertiaryContainer = Color(0xFFFFE9BD),
        )
    } else {
        base.copy(
            primary = Color(CustomThemePalette.colorAtTone(primaryHue, primarySat, LightAccentTone)),
            onPrimary = Color.White,
            primaryContainer = Color(CustomThemePalette.colorAtTone(primaryHue, primaryContainerSat, 90f)),
            onPrimaryContainer = Color(CustomThemePalette.colorAtTone(primaryHue, primarySat, LightOnAccentTone)),
            secondary = Color(CustomThemePalette.colorAtTone(secondaryHue, secondarySat, LightAccentTone)),
            onSecondary = Color.White,
            secondaryContainer =
                Color(CustomThemePalette.colorAtTone(secondaryHue, secondarySat, LightAccentContainerTone)),
            onSecondaryContainer =
                Color(CustomThemePalette.colorAtTone(secondaryHue, secondarySat, LightOnAccentTone)),
            tertiary = Color(CustomThemePalette.colorAtTone(tertiaryHue, tertiarySat, LightAccentTone)),
            tertiaryContainer =
                Color(CustomThemePalette.colorAtTone(tertiaryHue, tertiaryContainerSat, 90f)),
            onTertiaryContainer =
                Color(CustomThemePalette.colorAtTone(tertiaryHue, tertiarySat, LightOnAccentTone)),
        )
    }
}

/**
 * 从 seed 取饱和度并夹到目标角色区间；无彩 seed（近黑 / 近白 / 灰）饱和度为 0，
 * 避免灰色 seed 被强制拉成彩色。
 */
private fun accentSat(
    argb: Int,
    minSaturation: Float,
    maxSaturation: Float,
): Float {
    val saturation = CustomThemePalette.rgbToHsl(argb).saturation
    if (saturation < 0.04f) return 0f
    return saturation.coerceIn(minSaturation, maxSaturation)
}

private fun baseColorScheme(
    dark: Boolean,
    surfaces: LightSurfaces?,
): ColorScheme =
    if (dark) {
        darkColorScheme(
            background = Color(0xFF0F1113),
            surface = Color(0xFF0F1113),
            surfaceContainerLowest = Color(0xFF090A0C),
            surfaceContainerLow = Color(0xFF181B1E),
            surfaceContainer = Color(0xFF202327),
            surfaceContainerHigh = Color(0xFF282C30),
            surfaceContainerHighest = Color(0xFF32363B),
            onSurface = Color(0xFFE2E4E6),
            onSurfaceVariant = Color(0xFFC2C7CB),
            outline = Color(0xFF8C9296),
            outlineVariant = Color(0xFF42484C),
        )
    } else {
        val light = requireNotNull(surfaces)
        lightColorScheme(
            background = light.page,
            surface = light.page,
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFFFFFFF),
            surfaceContainer = light.container,
            surfaceContainerHigh = light.high,
            surfaceContainerHighest = light.highest,
            onSurface = Color(0xFF191C1E),
            onSurfaceVariant = Color(0xFF44474B),
            outline = Color(0xFF74777B),
            outlineVariant = Color(0xFFC4C7CC),
        )
    }

/** 只覆盖深色背景与表面层级；动态主色、内容色和其它角色保持原样。 */
private fun ColorScheme.withAmoledSurfaces(): ColorScheme =
    copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF080808),
        surfaceContainer = Color(0xFF101010),
        surfaceContainerHigh = Color(0xFF181818),
        surfaceContainerHighest = Color(0xFF202020),
    )

/**
 * 动态取色（Android 12+）的浅色分支对齐预设主题的 t偶阶与分区。
 *
 * 系统浅色 surface 是 tone 98（接近纯白），直接用会让页面比卡片更亮且整体发白；
 * 但也不能像之前那样把 `surfaceContainerHigh` 挤到 `surfaceContainerHighest`：系统
 * `secondaryContainer`（药丸）本来就是 tone 90，一旦底栏被挤到 90，悬浮底栏与药丸
 * 就变成同一个色阶（对比 1.0），药丸直接糊掉。
 *
 * 现在只动三件事，其余保持系统的 tone 阶梯：
 * - 页面 = `surface` 与 `surfaceContainer` 混合（tone ≈ 96），仍比底栏亮；
 * - 卡片 `surfaceContainerLow` = 纯白（唯一亮面）；
 * - `surfaceContainer` / `surfaceContainerHigh` / `surfaceContainerHighest` 不重映射，
 *   保持系统 94 / 92 / 90，药丸 90 自然比底栏暗一档。
 */
private fun ColorScheme.withLightPageSurfaces(): ColorScheme =
    copy(
        background = surface.liftToward(surfaceContainer, 0.55f),
        surface = surface.liftToward(surfaceContainer, 0.55f),
        surfaceContainerLow = surfaceContainerLowest,
    )

/**
 * 把 `this` 向 `target` 插值；用于动态浅色把系统 `surface`（tone 98）压回 preset 的
 * page tone（≈ 96），避免页面过白。
 */
private fun Color.liftToward(
    target: Color,
    ratio: Float,
): Color = Color(ColorUtils.blendARGB(toArgb(), target.toArgb(), ratio))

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
 * - `MONOCHROMATIC` 预设：采用 Miuix 默认静态 `System / Light / Dark`（`keyColor = null`），
 *   绝不将 AOSP 单色占位 seed（`0xFFFFFF00` 黄色）直接传入 `keyColor`；
 * - 其余 7 个 AOSP 彩色预设：`Monet*` + 预设主 seed（经适度压深以保证 Miuix 强调色饱和度）。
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
            ?: AppThemeColor.MONOCHROMATIC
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
    return when {
        settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val dynamic = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            when {
                dark && settings.amoled -> dynamic.withAmoledSurfaces()
                !dark -> dynamic.withLightPageSurfaces()
                else -> dynamic
            }
        }

        normalizedTheme == THEME_COLOR_CUSTOM -> {
            customColorScheme(settings.customThemeColor, dark, settings.amoled)
        }

        else -> {
            val preset =
                AppThemeColor.entries.firstOrNull { it.name == normalizedTheme }
                    ?: AppThemeColor.MONOCHROMATIC
            presetColorScheme(preset, dark, settings.amoled)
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
        remember(spec) {
            ThemeController(
                colorSchemeMode = spec.mode,
                keyColor = spec.keyColor,
            )
        }
    val derived = controller.currentColors()
    return remember(derived, dark, settings.amoled) {
        if (dark && settings.amoled) derived.withMiuixAmoledSurfaces() else derived
    }
}

/**
 * 轻量 Miuix 主题包裹：供 `HomeShell` 的独立 Miuix 底栏在「M3E 页面 + Miuix 底栏」混搭时使用，
 * 从同一份 `ThemeSettings` 派生色彩并保持状态同步。
 */
@Composable
internal fun MiuixChromeTheme(
    settings: ThemeSettings,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val dark = isDarkTheme(settings.themeMode, darkTheme)
    val miuixColors = rememberMiuixColors(settings = settings, dark = dark)
    MiuixTheme(colors = miuixColors, content = content)
}

/**
 * 轻量 MD3 Expressive 主题包裹：供 `HomeShell` 的独立 M3E 底栏在「Miuix 页面 + M3E 底栏」混搭时使用，
 * 恢复 M3E 的 `MotionScheme.expressive()`、色彩与交互指示器。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun M3EChromeTheme(
    settings: ThemeSettings,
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
        ) {
            resolveM3EColorScheme(context = context, settings = settings, dark = dark)
        }
    MaterialExpressiveTheme(
        colorScheme = m3eColors,
        motionScheme = MotionScheme.expressive(),
        shapes = AppM3EShapes,
        typography = AppM3ETypography,
        content = content,
    )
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
