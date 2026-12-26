package com.github.echoping07.kemaolife.ui

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.data.THEME_COLOR_CUSTOM
import com.github.echoping07.kemaolife.data.ThemePaletteStyle
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.data.formatThemeColorHex
import com.github.echoping07.kemaolife.data.isDarkTheme
import com.github.echoping07.kemaolife.data.normalizeThemeColor
import com.github.echoping07.kemaolife.ui.kit.StyleGroupCard
import com.github.echoping07.kemaolife.ui.kit.StyleGroupItem
import com.github.echoping07.kemaolife.ui.kit.StyleListRow
import com.github.echoping07.kemaolife.ui.kit.StyleSectionHeader
import com.github.echoping07.kemaolife.ui.kit.StyleSegmentedControl
import com.github.echoping07.kemaolife.ui.kit.StyleSwitchRow
import com.github.echoping07.kemaolife.ui.kit.isMiuixBlurSupported
import com.github.echoping07.kemaolife.ui.theme.AppThemeColor
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import com.github.echoping07.kemaolife.ui.theme.customColorScheme
import com.github.echoping07.kemaolife.ui.theme.previewColorScheme
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.min

private val UiStyleSegmentLabels = listOf(
    AppearanceText.UiStyleM3E,
    AppearanceText.UiStyleMiuix,
)

private val PaletteStyleOptions = listOf(
    ThemePaletteStyle.TONAL_SPOT,
    ThemePaletteStyle.EXPRESSIVE,
    ThemePaletteStyle.VIBRANT,
    ThemePaletteStyle.NEUTRAL,
)

private val PaletteStyleSegmentLabels = listOf(
    AppearanceText.PaletteStyleTonalSpot,
    AppearanceText.PaletteStyleExpressive,
    AppearanceText.PaletteStyleVibrant,
    AppearanceText.PaletteStyleNeutral,
)

/**
 * 外观设置页内容（滚动与折叠顶栏由外层 `StyleCollapsingScaffold` 统一承载）：
 * - 分组 1「风格与导航」：界面风格（底栏风格随界面风格联动）、悬浮底栏、底栏文字标签、条件显示的顶底栏模糊；
 * - 分组 2「显示与色彩」：莫奈取色（API < 31 置灰）、AMOLED 深色模式；
 * - 分组 3「主题色」：8 个 AOSP 预设圆环 + 自定义主题色入口；
 * - 颜色模式（系统/浅色/深色）保留在设置总览页，此处不重复放置。
 */
@Composable
internal fun AppearanceScreen(state: AppState, viewModel: AppViewModel) {
    val uiStyle = LocalUiStyle.current
    val dark = isDarkTheme(state.themeMode, isSystemInDarkTheme())
    val dynamicAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val dynamicActive = state.dynamicColor && dynamicAvailable
    val blurSupported = remember { isMiuixBlurSupported() }
    val showBlurToggle = state.uiStyle == UiStyle.MIUIX
    val activeTheme = normalizeThemeColor(state.themeColor)
    val customSelected = activeTheme == THEME_COLOR_CUSTOM
    var showCustomColorSheet by rememberSaveable { mutableStateOf(false) }

    // 弹层始终保持在组合树中（严禁用 if (show) 销毁），确保 Miuix OverlayBottomSheet 退场动效与草稿守卫完整执行。
    CustomColorSheet(
        show = showCustomColorSheet,
        initialColor = state.customThemeColor,
        paletteStyle = state.paletteStyle,
        dark = dark,
        amoled = state.amoled,
        dynamicColorActive = dynamicActive,
        onDismiss = { showCustomColorSheet = false },
        onApply = { argb ->
            viewModel.setCustomThemeColor(argb, disableDynamicColor = dynamicActive)
            showCustomColorSheet = false
        },
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        // ---- 分组 1：风格与导航 ----
        StyleSectionHeader(title = AppearanceText.StyleAndNavigation)
        StyleGroupCard {
            // 1. 界面风格（底栏风格自动跟随全局界面风格，不可单独设置）
            AppearanceSegmentedItem(
                title = AppearanceText.UiStyleTitle,
                summary = if (state.uiStyle == UiStyle.M3E) {
                    AppearanceText.UiStyleM3ESummary
                } else {
                    AppearanceText.UiStyleMiuixSummary
                },
                options = UiStyleSegmentLabels,
                selectedIndex = if (state.uiStyle == UiStyle.M3E) 0 else 1,
                onSelectedIndexChange = { index ->
                    viewModel.setUiStyle(if (index == 0) UiStyle.M3E else UiStyle.MIUIX)
                },
                position = GroupPosition.FIRST,
            )

            // 2. 悬浮底栏（悬浮胶囊 vs 贴底导航，配合当前界面风格切换底栏形态）
            StyleSwitchRow(
                title = AppearanceText.FloatingBottomBar,
                summary = if (state.floatingBottomBar) {
                    AppearanceText.FloatingBottomBarEnabledSummary
                } else {
                    AppearanceText.FloatingBottomBarDisabledSummary
                },
                checked = state.floatingBottomBar,
                enabled = true,
                position = GroupPosition.MIDDLE,
                onCheckedChange = viewModel::setFloatingBottomBar,
            )

            // 3. 底栏文字标签
            StyleSwitchRow(
                title = AppearanceText.BottomBarLabels,
                summary = if (state.showBottomBarLabels) {
                    AppearanceText.BottomBarLabelsEnabledSummary
                } else {
                    AppearanceText.BottomBarLabelsDisabledSummary
                },
                checked = state.showBottomBarLabels,
                enabled = true,
                position = if (showBlurToggle) GroupPosition.MIDDLE else GroupPosition.LAST,
                onCheckedChange = viewModel::setShowBottomBarLabels,
            )

            // 4. 顶底栏模糊（仅当界面风格为 Miuix 时显示；API < 33 保持可见置灰并提示系统版本）
            if (showBlurToggle) {
                StyleSwitchRow(
                    title = AppearanceText.MiuixBlur,
                    summary = when {
                        !blurSupported -> AppearanceText.MiuixBlurUnavailable
                        state.miuixBlurEnabled -> AppearanceText.MiuixBlurEnabledSummary
                        else -> AppearanceText.MiuixBlurDisabledSummary
                    },
                    checked = state.miuixBlurEnabled && blurSupported,
                    enabled = blurSupported,
                    position = GroupPosition.LAST,
                    onCheckedChange = viewModel::setMiuixBlurEnabled,
                )
            }
        }

        // ---- 分组 2：显示与色彩 ----
        StyleSectionHeader(title = AppearanceText.DisplayAndColor)
        StyleGroupCard {
            StyleSwitchRow(
                title = AppearanceText.DynamicColor,
                summary = when {
                    !dynamicAvailable -> AppearanceText.DynamicColorUnavailable
                    state.dynamicColor -> AppearanceText.DynamicColorEnabledSummary
                    else -> AppearanceText.DynamicColorDisabledSummary
                },
                // 默认开启只作用于支持动态取色的设备；旧版本保持可见置灰并呈关闭态，避免误导。
                checked = state.dynamicColor && dynamicAvailable,
                enabled = dynamicAvailable,
                position = GroupPosition.FIRST,
                onCheckedChange = viewModel::setDynamicColor,
            )
            StyleSwitchRow(
                title = AppearanceText.Amoled,
                summary = if (dark && state.amoled) {
                    AppearanceText.AmoledActiveSummary
                } else {
                    AppearanceText.AmoledInactiveSummary
                },
                checked = state.amoled,
                enabled = true,
                position = GroupPosition.LAST,
                onCheckedChange = viewModel::setAmoled,
            )
        }

        // ---- 分组 3：主题色 ----
        StyleSectionHeader(title = AppearanceText.ThemeColors)
        StyleGroupCard {
            val showPaletteStyle = state.uiStyle == UiStyle.M3E
            if (showPaletteStyle) {
                val selectedPaletteIndex = PaletteStyleOptions.indexOf(state.paletteStyle).coerceAtLeast(0)
                AppearanceSegmentedItem(
                    title = AppearanceText.PaletteStyleTitle,
                    summary = null,
                    options = PaletteStyleSegmentLabels,
                    selectedIndex = selectedPaletteIndex,
                    onSelectedIndexChange = { index ->
                        PaletteStyleOptions.getOrNull(index)?.let(viewModel::setPaletteStyle)
                    },
                    position = GroupPosition.FIRST,
                )
            }

            StyleGroupItem(
                position = if (showPaletteStyle) GroupPosition.MIDDLE else GroupPosition.FIRST,
                modifier = Modifier.fillMaxWidth(),
            ) {
                val horizontalPadding = if (uiStyle == UiStyle.MIUIX) 16.dp else 20.dp
                Column(modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 18.dp)) {
                    val summaryText = if (dynamicActive) {
                        AppearanceText.PresetThemesDynamicSummary
                    } else {
                        AppearanceText.PresetThemesSummary
                    }
                    when (uiStyle) {
                        UiStyle.MIUIX -> MiuixText(
                            text = summaryText,
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(bottom = 16.dp),
                        )

                        UiStyle.M3E -> Text(
                            text = summaryText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 16.dp),
                        )
                    }
                    AppThemeColor.entries.chunked(4).forEachIndexed { index, rowThemes ->
                        if (index > 0) Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            rowThemes.forEach { theme ->
                                ThemeDonutWheel(
                                    theme = theme,
                                    paletteStyle = state.paletteStyle,
                                    selected = activeTheme == theme.name,
                                    dark = dark,
                                    modifier = Modifier.weight(1f),
                                    onClick = { viewModel.setThemeColor(theme.name) },
                                )
                            }
                            repeat(4 - rowThemes.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }

            val customHex = formatThemeColorHex(state.customThemeColor)
            val customPreviewScheme = remember(state.customThemeColor, state.paletteStyle, dark) {
                customColorScheme(
                    seedArgb = state.customThemeColor,
                    dark = dark,
                    paletteStyle = state.paletteStyle,
                )
            }
            val customSummary = when {
                customSelected && dynamicActive -> AppearanceText.customThemePendingSummary(customHex)
                customSelected -> AppearanceText.customThemeSelectedSummary(customHex)
                else -> AppearanceText.CustomThemeColorIdleSummary
            }
            StyleListRow(
                title = AppearanceText.CustomThemeColor,
                summary = customSummary,
                startAction = {
                    ThemePaletteDonut(
                        scheme = customPreviewScheme,
                        selected = customSelected,
                        dark = dark,
                        size = 44.dp,
                        checkSize = 16.dp,
                    )
                },
                showArrow = true,
                position = GroupPosition.LAST,
                onClick = { showCustomColorSheet = true },
            )
        }
    }
}

@Composable
private fun AppearanceSegmentedItem(
    title: String,
    summary: String?,
    options: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    position: GroupPosition,
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                MiuixText(
                    text = title,
                    style = MiuixTheme.textStyles.headline1,
                    color = MiuixTheme.colorScheme.onBackground,
                )
                if (!summary.isNullOrEmpty()) {
                    MiuixText(
                        text = summary,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                StyleSegmentedControl(
                    options = options,
                    selectedIndex = selectedIndex,
                    onSelectedIndexChange = onSelectedIndexChange,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        UiStyle.M3E -> {
            StyleGroupItem(position = position, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (!summary.isNullOrEmpty()) {
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    StyleSegmentedControl(
                        options = options,
                        selectedIndex = selectedIndex,
                        onSelectedIndexChange = onSelectedIndexChange,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/** 四个色阶环绕主色；选中勾位于主色中心。 */
@Composable
internal fun ThemePaletteDonut(
    scheme: ColorScheme,
    selected: Boolean,
    dark: Boolean,
    size: Dp = 64.dp,
    checkSize: Dp = 18.dp,
) {
    val uiStyle = LocalUiStyle.current
    Box(modifier = Modifier.size(size + 4.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val outerRadius = min(this.size.width, this.size.height) / 2f
            val innerRadius = outerRadius * 0.44f
            val strokeWidth = outerRadius - innerRadius
            val stroke = Stroke(width = strokeWidth)
            val arcSize = Size(outerRadius * 2 - strokeWidth, outerRadius * 2 - strokeWidth)
            val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
            drawArc(
                color = scheme.primary,
                startAngle = -90f,
                sweepAngle = 90f,
                useCenter = false,
                style = stroke,
                size = arcSize,
                topLeft = topLeft,
            )
            drawArc(
                color = scheme.primaryContainer,
                startAngle = 0f,
                sweepAngle = 90f,
                useCenter = false,
                style = stroke,
                size = arcSize,
                topLeft = topLeft,
            )
            drawArc(
                color = scheme.secondaryContainer,
                startAngle = 90f,
                sweepAngle = 90f,
                useCenter = false,
                style = stroke,
                size = arcSize,
                topLeft = topLeft,
            )
            drawArc(
                color = scheme.tertiaryContainer,
                startAngle = 180f,
                sweepAngle = 90f,
                useCenter = false,
                style = stroke,
                size = arcSize,
                topLeft = topLeft,
            )
            drawCircle(color = scheme.primary, radius = innerRadius * 0.88f)
        }
        if (selected) {
            val tint = scheme.onPrimary
            when (uiStyle) {
                UiStyle.MIUIX -> MiuixIcon(
                    imageVector = TabIcons.Check,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(checkSize),
                )

                UiStyle.M3E -> Icon(
                    imageVector = TabIcons.Check,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(checkSize),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ThemeDonutWheel(
    theme: AppThemeColor,
    paletteStyle: ThemePaletteStyle,
    selected: Boolean,
    dark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiStyle = LocalUiStyle.current
    val preview = remember(theme, paletteStyle, dark) {
        theme.previewColorScheme(dark = dark, paletteStyle = paletteStyle)
    }
    val motionEnabled = animationsEnabled()

    when (uiStyle) {
        UiStyle.MIUIX -> {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = modifier
                    .squircleClip(cornerRadius = 12.dp)
                    .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
                    .padding(vertical = 8.dp),
            ) {
                ThemePaletteDonut(
                    scheme = preview,
                    selected = selected,
                    dark = dark,
                    size = 60.dp,
                )
                MiuixText(
                    text = theme.label,
                    style = MiuixTheme.textStyles.footnote1,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) {
                        MiuixTheme.colorScheme.primary
                    } else {
                        MiuixTheme.colorScheme.onBackground
                    },
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        UiStyle.M3E -> {
            // MD3E 表现性选中态：MaterialShapes.Cookie9Sided 徽章底托经 fastSpatialSpec 缩放弹出，
            // 透明度严格走 defaultEffectsSpec（无过冲）。
            val scaleSpec = if (motionEnabled) {
                MaterialTheme.motionScheme.fastSpatialSpec<Float>()
            } else {
                snap()
            }
            val alphaSpec = if (motionEnabled) {
                MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
            } else {
                snap()
            }
            val haloScale by animateFloatAsState(
                targetValue = if (selected) 1f else 0.72f,
                animationSpec = scaleSpec,
                label = "themeHaloScale",
            )
            val haloAlpha by animateFloatAsState(
                targetValue = if (selected) 1f else 0f,
                animationSpec = alphaSpec,
                label = "themeHaloAlpha",
            )
            val selectedShape = MaterialShapes.Cookie9Sided.toShape()

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = modifier
                    .clip(MaterialTheme.shapes.medium)
                    .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
                    .padding(vertical = 8.dp),
            ) {
                Box(
                    modifier = Modifier.size(68.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (haloAlpha > 0.01f) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .graphicsLayer {
                                    scaleX = haloScale
                                    scaleY = haloScale
                                    alpha = haloAlpha
                                }
                                .clip(selectedShape)
                                .background(preview.primary.copy(alpha = 0.22f)),
                        )
                    }
                    ThemePaletteDonut(
                        scheme = preview,
                        selected = selected,
                        dark = dark,
                        size = 56.dp,
                    )
                }
                Text(
                    text = theme.label,
                    style = if (selected) {
                        MaterialTheme.typography.labelMediumEmphasized
                    } else {
                        MaterialTheme.typography.labelMedium
                    },
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}
