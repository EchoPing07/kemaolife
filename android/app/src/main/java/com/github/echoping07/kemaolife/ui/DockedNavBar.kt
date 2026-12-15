package com.github.echoping07.kemaolife.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarDefaults
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.data.BottomBarStyle

/**
 * 贴底导航栏尺寸常量（对齐 MD3E `ShortNavigationBar` 64dp 官方高度与纯图标紧凑态）。
 */
internal object DockedNavBarMetrics {
    val ContentHeightWithLabel: Dp = 64.dp
    val ContentHeightIconOnly: Dp = 56.dp

    /** 贴底导航栏自身内容高度（不含系统手势区 inset），用于总高度计算与 Snackbar 抬高。 */
    fun contentHeight(showLabels: Boolean): Dp =
        if (showLabels) ContentHeightWithLabel else ContentHeightIconOnly
}

/**
 * 统一 4 组合底栏的尺寸、页面尾部避让与全局 `SnackbarHost` 抬高计算（纯函数，便于单测全覆盖）。
 */
internal object BottomBarMetrics {
    /** Miuix `FloatingNavigationBar` 自身内容占用高度估计（不含系统底边安全区）。 */
    val MiuixFloatingHeightWithLabel: Dp = 64.dp
    val MiuixFloatingHeightIconOnly: Dp = 56.dp
    val MiuixFloatingBottomMargin: Dp = 12.dp

    /** Miuix `NavigationBar` 基准高度（对齐 `NavigationBarDefaults.ItemHeight = 56.dp`）。 */
    val MiuixDockedHeightWithLabel: Dp = 60.dp
    val MiuixDockedHeightIconOnly: Dp = 56.dp

    private val ScrollBreathingGap: Dp = 16.dp
    private val SnackbarGap: Dp = 8.dp
    private val SubPageSnackbarPadding: Dp = 16.dp

    /** 悬浮形态是否需要让内容区滚至底栏后方并增加尾部避让。 */
    fun isFloating(style: BottomBarStyle): Boolean = when (style) {
        BottomBarStyle.MIUIX_FLOATING, BottomBarStyle.M3E_FLOATING -> true
        BottomBarStyle.MIUIX_DOCKED, BottomBarStyle.M3E_DOCKED -> false
    }

    /** 底栏自身占用高度（不含系统手势区 inset）。 */
    fun reservedHeight(style: BottomBarStyle, showLabels: Boolean): Dp = when (style) {
        BottomBarStyle.MIUIX_FLOATING ->
            (if (showLabels) MiuixFloatingHeightWithLabel else MiuixFloatingHeightIconOnly) + MiuixFloatingBottomMargin
        BottomBarStyle.MIUIX_DOCKED ->
            if (showLabels) MiuixDockedHeightWithLabel else MiuixDockedHeightIconOnly
        BottomBarStyle.M3E_FLOATING ->
            FloatingNavBarMetrics.reservedHeight(showLabels)
        BottomBarStyle.M3E_DOCKED ->
            DockedNavBarMetrics.contentHeight(showLabels)
    }

    /** 悬浮模式下列表 / 课表网格需要的尾部滚动留白（不含系统手势区 inset）。 */
    fun floatingScrollClearance(style: BottomBarStyle, showLabels: Boolean): Dp =
        reservedHeight(style, showLabels) + ScrollBreathingGap

    /** 全局 `SnackbarHost` 的底部抬高距离（不含由 `windowInsetsPadding` 独立处理的导航栏 / IME inset）。 */
    fun snackbarBottomPadding(
        isOnHome: Boolean,
        style: BottomBarStyle,
        showLabels: Boolean,
    ): Dp = if (!isOnHome) {
        SubPageSnackbarPadding
    } else {
        reservedHeight(style, showLabels) + SnackbarGap
    }
}

/**
 * MD3 Expressive 官方贴底短导航栏（`ShortNavigationBar` + `ShortNavigationBarItem`）：
 * - 容器色 `surfaceContainer`，胶囊指示器 `secondaryContainer`，选中图标 `onSecondaryContainer`，
 *   选中文字 `secondary`；
 * - 兼容应用既有的 `showLabels` 独立开关（纯图标模式传 `label = null` 并提供完整 `contentDescription`）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DockedNavBar(
    items: List<FloatingNavItemData>,
    showLabels: Boolean,
    motionEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    ShortNavigationBar(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        windowInsets = ShortNavigationBarDefaults.windowInsets,
    ) {
        items.forEach { item ->
            ShortNavigationBarItem(
                selected = item.selected,
                onClick = item.onClick,
                icon = {
                    AnimatedContent(
                        targetState = item.selected,
                        transitionSpec = {
                            if (motionEnabled) {
                                fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec)
                            } else {
                                EnterTransition.None togetherWith ExitTransition.None
                            }
                        },
                        label = "shortNavIcon",
                    ) { isSelected ->
                        Icon(
                            imageVector = if (isSelected) item.selectedIcon else item.icon,
                            contentDescription = if (showLabels) null else item.label,
                        )
                    }
                },
                label = if (showLabels) {
                    {
                        Text(
                            text = item.label,
                            style = if (item.selected) {
                                MaterialTheme.typography.labelMediumEmphasized
                            } else {
                                MaterialTheme.typography.labelMedium
                            },
                        )
                    }
                } else {
                    null
                },
                colors = ShortNavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    selectedTextColorTopIconPosition = MaterialTheme.colorScheme.secondary,
                    selectedTextColorStartIconPosition = MaterialTheme.colorScheme.secondary,
                    selectedIndicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}
