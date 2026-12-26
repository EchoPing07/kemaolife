package com.github.echoping07.kemaolife.data

import java.util.Locale

const val THEME_MODE_SYSTEM = "SYSTEM"
const val THEME_MODE_LIGHT = "LIGHT"
const val THEME_MODE_DARK = "DARK"
const val DEFAULT_THEME_COLOR = "BLUE"
const val THEME_COLOR_CUSTOM = "CUSTOM"

/** 自定义主题色的默认种子色（青绿），与 8 个 AOSP 预设区分明显；始终为不透明 ARGB。 */
const val DEFAULT_CUSTOM_THEME_COLOR: Int = 0xFF26A69A.toInt()

/** 莫奈取色的唯一默认来源；偏好里已显式存过 false 时仍以本机值为准。 */
const val DEFAULT_DYNAMIC_COLOR = true

/** 界面设计风格：Material 3 Expressive（默认）或 Miuix。 */
enum class UiStyle {
    MIUIX,
    M3E,
}

/** MD3 Expressive 调色风格（映射到官方 Material Color Utilities HCT 变体）。 */
enum class ThemePaletteStyle {
    EXPRESSIVE,
    TONAL_SPOT,
    VIBRANT,
    NEUTRAL,
}

/**
 * 派生底栏形态（由全局 `uiStyle` × `floatingBottomBar` 自然组合产生，底栏风格随界面风格变化）。
 *
 * HomeShell、底栏渲染、SnackbarHost 避让高度与单测统一消费此派生枚举，
 * 避免各处重复拼装四分支判断。
 */
enum class BottomBarStyle {
    MIUIX_FLOATING,
    MIUIX_DOCKED,
    M3E_FLOATING,
    M3E_DOCKED,
}

/** 全局界面风格的唯一默认来源：新装默认 MD3 Expressive。 */
val DEFAULT_UI_STYLE: UiStyle = UiStyle.M3E

/** MD3 Expressive 调色风格的唯一默认来源：默认标准（Tonal Spot）风格。 */
val DEFAULT_PALETTE_STYLE: ThemePaletteStyle = ThemePaletteStyle.TONAL_SPOT

/** 悬浮底栏的唯一默认来源：默认开启，可在「设置 → 外观」切回贴底导航栏。 */
const val DEFAULT_FLOATING_BOTTOM_BAR = true

/** Miuix 顶底栏模糊开关的唯一默认来源：默认开启，运行时按系统 RuntimeShader 能力门控。 */
const val DEFAULT_MIUIX_BLUR_ENABLED = true

/** 底栏文字标签的唯一默认来源：默认显示图标 + 文字，可在「设置 → 外观」切到纯图标。 */
const val DEFAULT_SHOW_BOTTOM_BAR_LABELS = true

/** 预测性返回手势的唯一默认来源：默认开启，可在设置「个性化」组关闭。 */
const val DEFAULT_PREDICTIVE_BACK = true

/** 本机外观偏好；字段与 AppState 的展示字段保持一一对应。 */
data class ThemeSettings(
    val themeColor: String = DEFAULT_THEME_COLOR,
    val themeMode: String = THEME_MODE_SYSTEM,
    val dynamicColor: Boolean = DEFAULT_DYNAMIC_COLOR,
    val amoled: Boolean = false,
    val uiStyle: UiStyle = DEFAULT_UI_STYLE,
    val paletteStyle: ThemePaletteStyle = DEFAULT_PALETTE_STYLE,
    val floatingBottomBar: Boolean = DEFAULT_FLOATING_BOTTOM_BAR,
    val miuixBlurEnabled: Boolean = DEFAULT_MIUIX_BLUR_ENABLED,
    val showBottomBarLabels: Boolean = DEFAULT_SHOW_BOTTOM_BAR_LABELS,
    val predictiveBackEnabled: Boolean = DEFAULT_PREDICTIVE_BACK,
    val customThemeColor: Int = DEFAULT_CUSTOM_THEME_COLOR,
) {
    /** 派生底栏形态（底栏风格始终跟随全局 `uiStyle`），供 HomeShell、底栏渲染与 SnackbarHost 避让统一消费。 */
    val bottomBarStyle: BottomBarStyle
        get() = resolveBottomBarStyle(uiStyle, floatingBottomBar)

    /** 仅当界面风格为 Miuix 时，Miuix 模糊管线才具备启用意义。 */
    val usesMiuixChrome: Boolean
        get() = uiStyle == UiStyle.MIUIX
}

private val supportedThemeColors = setOf(
    // AOSP ThemePicker/ThemesStub 的 8 个基础色 + 用户自定义色；旧值通过 legacyThemeColorAliases 迁移。
    "MONOCHROMATIC",
    "RED",
    "ORANGE",
    "YELLOW",
    "GREEN",
    "BLUE",
    "PURPLE",
    "MAGENTA",
    THEME_COLOR_CUSTOM,
)

private val legacyThemeColorAliases = mapOf(
    "TEAL" to "GREEN",
    "ROSE" to "MAGENTA",
    "INDIGO" to "PURPLE",
    "MONOCHROME" to "MONOCHROMATIC",
)

/** 损坏或未来版本的值回退默认值，避免偏好数据阻塞界面启动。 */
fun normalizeThemeColor(value: String?): String {
    val normalized = value?.trim()?.uppercase() ?: return DEFAULT_THEME_COLOR
    if (normalized in supportedThemeColors) return normalized
    return legacyThemeColorAliases[normalized] ?: DEFAULT_THEME_COLOR
}

fun normalizeThemeMode(value: String?): String = when (value?.trim()?.uppercase()) {
    THEME_MODE_LIGHT -> THEME_MODE_LIGHT
    THEME_MODE_DARK -> THEME_MODE_DARK
    else -> THEME_MODE_SYSTEM
}

/** 损坏或未知的界面风格回落默认值（M3E），保证旧数据与未来版本安全降级。 */
fun normalizeUiStyle(value: String?): UiStyle = when (value?.trim()?.uppercase()) {
    UiStyle.M3E.name -> UiStyle.M3E
    UiStyle.MIUIX.name -> UiStyle.MIUIX
    else -> DEFAULT_UI_STYLE
}

/** 损坏或未知的调色风格回落默认值（TONAL_SPOT），保证旧数据与未来版本安全降级。 */
fun normalizePaletteStyle(value: String?): ThemePaletteStyle = when (value?.trim()?.uppercase()) {
    ThemePaletteStyle.EXPRESSIVE.name -> ThemePaletteStyle.EXPRESSIVE
    ThemePaletteStyle.TONAL_SPOT.name -> ThemePaletteStyle.TONAL_SPOT
    ThemePaletteStyle.VIBRANT.name -> ThemePaletteStyle.VIBRANT
    ThemePaletteStyle.NEUTRAL.name -> ThemePaletteStyle.NEUTRAL
    else -> DEFAULT_PALETTE_STYLE
}

/** 将界面风格与「悬浮底栏开关」映射为统一的底栏枚举。 */
fun resolveBottomBarStyle(uiStyle: UiStyle, floatingBottomBar: Boolean): BottomBarStyle =
    when (uiStyle) {
        UiStyle.MIUIX -> if (floatingBottomBar) BottomBarStyle.MIUIX_FLOATING else BottomBarStyle.MIUIX_DOCKED
        UiStyle.M3E -> if (floatingBottomBar) BottomBarStyle.M3E_FLOATING else BottomBarStyle.M3E_DOCKED
    }

/** 颜色模式的唯一判态入口；SYSTEM 始终尊重当前系统深色配置。 */
fun isDarkTheme(themeMode: String, systemDark: Boolean): Boolean = when (normalizeThemeMode(themeMode)) {
    THEME_MODE_LIGHT -> false
    THEME_MODE_DARK -> true
    else -> systemDark
}

/** 自定义主题色强制为不透明 ARGB，避免透明通道污染色板派生。 */
fun normalizeCustomThemeColor(argb: Int): Int = (argb and 0x00FFFFFF) or (0xFF shl 24)

/** 将自定义主题色格式化为大写 `#RRGGBB` 文本，固定使用 `Locale.US`。 */
fun formatThemeColorHex(argb: Int): String =
    String.format(Locale.US, "#%06X", argb and 0x00FFFFFF)

/**
 * 解析用户输入或粘贴的十六进制颜色（支持 `#RRGGBB`、`RRGGBB`、`#RGB`、`RGB`）。
 * 非法长度、非十六进制字符或空白返回 null，不抛异常。
 */
fun parseThemeColorHex(input: String?): Int? {
    val raw = input?.trim()?.removePrefix("#") ?: return null
    val hex = when (raw.length) {
        3 -> buildString(6) {
            raw.forEach { ch ->
                if (!ch.isAsciiHexDigit()) return null
                append(ch).append(ch)
            }
        }
        6 -> {
            if (!raw.all { it.isAsciiHexDigit() }) return null
            raw
        }
        else -> return null
    }
    return normalizeCustomThemeColor(hex.toInt(16))
}

private fun Char.isAsciiHexDigit(): Boolean =
    this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
