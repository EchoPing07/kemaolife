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

/** 浅色表面色阶：单色预设无可用色相，沿用既有冷中性。 */
private fun AppThemeColor.lightSurface(lightness: Float): Color {
    if (this == AppThemeColor.MONOCHROMATIC) {
        // 用同一 HSL 公式的中性分支，明度与彩色预设一致。
        val hsl = floatArrayOf(210f, 0.06f, lightness)
        return Color(ColorUtils.HSLToColor(hsl))
    }
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(secondarySeed.toArgb(), hsl)
    // M3 的中性表面是「近乎中性、只留一点色相」的灰：大面积底色不应用明显色偏，
    // 但仍需保留一线主题色相，否则 8 个预设会退成同一种冷灰。
    // 主题辨识度主要交给 primary / secondaryContainer / tertiary。
    hsl[1] = 0.06f
    hsl[2] = lightness
    return Color(ColorUtils.HSLToColor(hsl))
}

/**
 * 浅色表面色阶：页面底色取当前预设 secondarySeed 的色相，固定低饱和与固定明度。
 *
 * 为什么固定明度而不是按 seed 直接混色：AOSP 8 个基础色的明度差很大（黄 vs 蓝），
 * 按比例混合会让绿色主题页面明显更亮、白卡对比变弱。统一 HSL 明度后 8 个预设的
 * 页面接近 M3 浅色表面（tone ≈ 95），既不发白也不偏脏；白卡仍是唯一亮面。
 * `container` 是导航区域（底栏）的独立灰阶，与页面底色区分，恢复 M3 的
 * 「body = surface，navigation = surfaceContainer」区域映射。
 */
private data class LightSurfaces(
    val page: Color,
    val container: Color,
    val high: Color,
    val highest: Color,
)

private fun AppThemeColor.lightSurfaces(): LightSurfaces =
    LightSurfaces(
        page = lightSurface(0.94f),
        container = lightSurface(0.895f),
        high = lightSurface(0.865f),
        highest = lightSurface(0.825f),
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

    // AOSP 基础色是浅亮 seed；浅色主题先把它压到 M3 primary 的深色区间，
    // 再由 primaryContainer 派生为浅容器色，避免浅粉色 / 黄色直接作主色时对比不足。
    val lightPrimary = ColorUtils.blendARGB(argb, android.graphics.Color.BLACK, 0.45f)
    val lightContainer = ColorUtils.blendARGB(argb, android.graphics.Color.WHITE, 0.18f)
    val primary =
        if (dark) {
            ColorUtils.blendARGB(argb, android.graphics.Color.WHITE, 0.15f)
        } else {
            lightPrimary
        }
    val container =
        if (dark) {
            ColorUtils.blendARGB(argb, android.graphics.Color.BLACK, 0.58f)
        } else {
            lightContainer
        }
    val secondary =
        if (dark) {
            ColorUtils.blendARGB(secArgb, android.graphics.Color.WHITE, 0.38f)
        } else {
            ColorUtils.blendARGB(secArgb, android.graphics.Color.BLACK, 0.06f)
        }
    val secContainer =
        if (dark) {
            ColorUtils.blendARGB(secArgb, android.graphics.Color.BLACK, 0.45f)
        } else {
            ColorUtils.blendARGB(secArgb, android.graphics.Color.WHITE, 0.84f)
        }
    val tertiary =
        if (dark) {
            ColorUtils.blendARGB(tertArgb, android.graphics.Color.WHITE, 0.38f)
        } else {
            ColorUtils.blendARGB(tertArgb, android.graphics.Color.BLACK, 0.06f)
        }
    val tertContainer =
        if (dark) {
            ColorUtils.blendARGB(tertArgb, android.graphics.Color.BLACK, 0.45f)
        } else {
            ColorUtils.blendARGB(tertArgb, android.graphics.Color.WHITE, 0.85f)
        }

    // 浅色：页面底色（surface）与顶栏共用，底栏（surfaceContainer）低一档灰阶，
    // 卡片 / 分组项用最亮表面纯白，白卡成为唯一亮面；深色与 AMOLED 不参与。
    val base = baseColorScheme(dark = dark, surfaces = if (dark) null else theme.lightSurfaces())
    return base.copy(
        primary = Color(primary),
        onPrimary = if (dark) Color(0xFF101418) else Color.White,
        primaryContainer = Color(container),
        onPrimaryContainer = if (dark) Color(0xFFEAF2F8) else Color(primary).darken(0.38f),
        secondary = Color(secondary),
        onSecondary = if (dark) Color(0xFF101418) else Color.White,
        secondaryContainer = Color(secContainer),
        onSecondaryContainer = if (dark) Color(0xFFEAF2F8) else Color(secondary).darken(0.38f),
        tertiary = Color(tertiary),
        tertiaryContainer = Color(tertContainer),
        onTertiaryContainer = if (dark) Color(0xFFFFE9BD) else Color(tertiary).darken(0.38f),
    )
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
 * 动态取色（Android 12+）的浅色分支对齐预设主题的明度与分区。
 *
 * 系统浅色 surface 是 tone 98（接近纯白）、surfaceContainer 是 tone 94、
 * surfaceContainerHigh 是 tone 92、surfaceContainerHighest 是 tone 90；直接用会有
 * 「页面比卡片更亮」且整体发白的问题。这里把页面压到 surfaceContainer（tone 94），
 * 卡片用 surfaceContainerLowest（纯白），导航区域用 surfaceContainerHigh（tone 92），
 * 高层级容器用 surfaceContainerHighest（tone 90），与预设侧一致。
 * 深色分支不动，避免纯黑上出现灰片。
 */
private fun ColorScheme.withLightPageSurfaces(): ColorScheme =
    copy(
        background = surfaceContainer,
        surface = surfaceContainer,
        surfaceContainerLow = surfaceContainerLowest,
        surfaceContainer = surfaceContainerHigh,
        surfaceContainerHigh = surfaceContainerHighest,
        surfaceContainerHighest = surfaceDim,
    )

private fun Color.darken(amount: Float) = Color(ColorUtils.blendARGB(toArgb(), android.graphics.Color.BLACK, amount))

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
