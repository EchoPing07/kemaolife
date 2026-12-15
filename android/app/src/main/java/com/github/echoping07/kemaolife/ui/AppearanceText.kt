package com.github.echoping07.kemaolife.ui

import com.github.echoping07.kemaolife.data.BottomBarStyle

/** 外观页展示文案；仅呈现层，不参与主题偏好的持久化键或业务逻辑。 */
internal object AppearanceText {
    const val ColorMode = "颜色模式"
    const val ModeSystem = "系统"
    const val ModeLight = "浅色"
    const val ModeDark = "深色"

    const val StyleAndNavigation = "风格与导航"
    const val UiStyleTitle = "界面风格"
    const val UiStyleMiuix = "Miuix"
    const val UiStyleM3E = "MD3 Expressive"
    const val UiStyleMiuixSummary = "HyperOS 风格卡片、超椭圆与顶底栏材质模糊"
    const val UiStyleM3ESummary = "Material 3 Expressive 弹簧动效与表现性形状"

    const val BottomBarStyleTitle = "底栏风格"

    const val FloatingBottomBar = "悬浮底栏"
    const val FloatingBottomBarEnabledSummary = "使用胶囊形悬浮底栏，页面内容透出到底边"
    const val FloatingBottomBarDisabledSummary = "使用贴底导航栏，页面内容与底栏上下分区"

    const val BottomBarLabels = "底栏文字标签"
    const val BottomBarLabelsEnabledSummary = "底栏同时显示图标与文字"
    const val BottomBarLabelsDisabledSummary = "底栏仅显示图标，形态更紧凑"

    const val MiuixBlur = "顶底栏模糊"
    const val MiuixBlurEnabledSummary = "已开启 Miuix 顶底栏材质模糊"
    const val MiuixBlurDisabledSummary = "关闭后使用不透明纯色表面"
    const val MiuixBlurUnavailable = "需要 Android 13 或更高版本"

    const val DisplayAndColor = "显示与色彩"
    const val DynamicColor = "莫奈取色"
    const val DynamicColorEnabledSummary = "正在使用系统壁纸生成的配色"
    const val DynamicColorDisabledSummary = "开启后优先使用系统壁纸配色"
    const val DynamicColorUnavailable = "当前设备不可用，需要 Android 12 或更高版本"

    const val Amoled = "AMOLED深色模式"
    const val AmoledActiveSummary = "深色背景使用纯黑，保留清晰的色彩层次"
    const val AmoledInactiveSummary = "可随时开启，纯黑背景仅在深色界面生效"

    const val ThemeColors = "主题色"
    const val PresetThemesSummary = "AOSP 基础色，点选后立即应用"
    const val PresetThemesDynamicSummary = "莫奈取色已开启；所选主题色将在关闭取色后应用"

    const val CustomThemeColor = "自定义主题色"
    const val CustomThemeColorIdleSummary = "自由选色或输入 Hex 色值"
    const val CustomThemeSheetTitle = "自定义主题色"
    const val CustomThemeHexLabel = "十六进制色值"
    const val CustomThemeHexPlaceholder = "#26A69A"
    const val CustomThemeHexError = "请输入 3 位或 6 位十六进制色值，如 #26A69A"
    const val CustomThemeQuickPicks = "推荐色"
    const val CustomThemeDynamicNotice = "应用自定义主题色将自动关闭莫奈取色"
    const val CustomThemePreviewPrimary = "主色"
    const val CustomThemePreviewContainer = "容器"
    const val CustomThemePreviewSecondary = "次色"
    const val CustomThemePreviewTertiary = "点缀"
    const val CustomThemeCancel = "取消"
    const val CustomThemeApply = "应用"

    fun bottomBarStyleSummary(style: BottomBarStyle): String = when (style) {
        BottomBarStyle.MIUIX_FLOATING -> "独立于界面风格 · 当前：Miuix 悬浮胶囊"
        BottomBarStyle.MIUIX_DOCKED -> "独立于界面风格 · 当前：Miuix 贴底导航"
        BottomBarStyle.M3E_FLOATING -> "独立于界面风格 · 当前：MD3 Expressive 悬浮胶囊"
        BottomBarStyle.M3E_DOCKED -> "独立于界面风格 · 当前：MD3 Expressive 贴底导航"
    }

    fun customThemeSelectedSummary(hex: String): String = "已启用 · $hex"
    fun customThemePendingSummary(hex: String): String = "已选 $hex，关闭莫奈取色后生效"
}
