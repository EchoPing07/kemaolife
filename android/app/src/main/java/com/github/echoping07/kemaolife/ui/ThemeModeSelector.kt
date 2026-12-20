package com.github.echoping07.kemaolife.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.data.THEME_MODE_DARK
import com.github.echoping07.kemaolife.data.THEME_MODE_LIGHT
import com.github.echoping07.kemaolife.data.THEME_MODE_SYSTEM
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.data.normalizeThemeMode
import com.github.echoping07.kemaolife.ui.kit.StyleGroupItem
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val DefaultSegmentHeight = 56.dp
private const val DefaultSelectedWeight = 1.3f
private const val RestWeight = 1f

/** 通用连体分段选项：支持可选前缀图标（MD3E 选中时横向展开）。 */
internal data class SegmentedOption<T>(
    val value: T,
    val label: String,
    val icon: ImageVector? = null,
)

private val themeModeOptions = listOf(
    SegmentedOption(THEME_MODE_SYSTEM, AppearanceText.ModeSystem, TabIcons.Device),
    SegmentedOption(THEME_MODE_LIGHT, AppearanceText.ModeLight, TabIcons.Sun),
    SegmentedOption(THEME_MODE_DARK, AppearanceText.ModeDark, TabIcons.Moon),
)

/**
 * 双风格连体分段选择器（保留原有函数名与参数签名供既有页面无缝调用）：
 * - Miuix：原生 `TabRowWithContour(selectedTabIndex, onTabSelected)`；
 * - MD3E：官方 Connected `ButtonGroup`（`FlowRow` + `ToggleButton` + `connected*ButtonShapes()` +
 *   `Role.RadioButton`），选中项宽度按 `selectedWeight` 走 `fastSpatialSpec` 弹性变化，颜色过渡严格走
 *   `MaterialTheme.motionScheme.defaultEffectsSpec()` 无过冲。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun <T> ConnectedSegmentedGroup(
    options: List<SegmentedOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = DefaultSegmentHeight,
    selectedWeight: Float = DefaultSelectedWeight,
    itemHorizontalPadding: Dp = 4.dp,
) {
    if (options.isEmpty()) return
    val selectedIndex = options.indexOfFirst { it.value == selected }.coerceAtLeast(0)

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            val tabs = remember(options) { options.map { it.label } }
            TabRowWithContour(
                tabs = tabs,
                selectedTabIndex = selectedIndex,
                onTabSelected = { index ->
                    options.getOrNull(index)?.let { onSelect(it.value) }
                },
                modifier = modifier.fillMaxWidth(),
            )
        }

        UiStyle.M3E -> {
            val motionEnabled = animationsEnabled()
            val buttonSize = when {
                height <= 36.dp -> ToggleButtonSize.ExtraSmall
                height >= 52.dp -> ToggleButtonSize.Medium
                else -> ToggleButtonSize.Small
            }
            val horizontalPadding = maxOf(itemHorizontalPadding, 8.dp)
            val colorSpec = if (motionEnabled) {
                MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
            } else {
                snap()
            }
            val spatialFloatSpec = if (motionEnabled) {
                MaterialTheme.motionScheme.fastSpatialSpec<Float>()
            } else {
                snap()
            }
            val spatialSizeSpec = if (motionEnabled) {
                MaterialTheme.motionScheme.fastSpatialSpec<IntSize>()
            } else {
                snap()
            }
            val effectsFloatSpec = if (motionEnabled) {
                MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
            } else {
                snap()
            }

            FlowRow(
                modifier = modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                options.forEachIndexed { index, option ->
                    val checked = index == selectedIndex
                    val shapes = when {
                        options.size == 1 -> ToggleButtonDefaults.shapesFor(buttonSize)
                        index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        index == options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    }
                    val segmentWeight by animateFloatAsState(
                        targetValue = if (checked) selectedWeight else RestWeight,
                        animationSpec = spatialFloatSpec,
                        label = "connectedSegmentWeight",
                    )
                    val containerColor by animateColorAsState(
                        targetValue = if (checked) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        animationSpec = colorSpec,
                        label = "connectedSegmentContainer",
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (checked) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = colorSpec,
                        label = "connectedSegmentContent",
                    )
                    ToggleButton(
                        checked = checked,
                        onCheckedChange = { isChecked ->
                            if (isChecked) onSelect(option.value)
                        },
                        buttonSize = buttonSize,
                        shapes = shapes,
                        colors = ToggleButtonDefaults.colors(
                            containerColor = containerColor,
                            contentColor = contentColor,
                            checkedContainerColor = containerColor,
                            checkedContentColor = contentColor,
                        ),
                        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 0.dp),
                        modifier = Modifier
                            .weight(segmentWeight.coerceAtLeast(0.1f))
                            .semantics { role = Role.RadioButton },
                    ) {
                        if (option.icon != null) {
                            AnimatedVisibility(
                                visible = checked,
                                enter = expandHorizontally(spatialSizeSpec) + fadeIn(effectsFloatSpec),
                                exit = shrinkHorizontally(spatialSizeSpec) + fadeOut(effectsFloatSpec),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = option.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(ToggleButtonDefaults.IconSpacing))
                                }
                            }
                        }
                        Text(
                            text = option.label,
                            style = if (checked) {
                                MaterialTheme.typography.labelLargeEmphasized
                            } else {
                                MaterialTheme.typography.labelLarge
                            },
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 颜色模式（系统 / 浅色 / 深色）的连体三选一。
 *
 * 位于设置总览「个性化」组首项：
 * - Miuix 侧由外层 `StyleGroupCard` 提供 `Card` 容器，内部渲染标题行 + `TabRowWithContour`；
 * - MD3E 侧通过 `StyleGroupItem(FIRST)` 与同组后续窄缝条目齐平，内部使用官方 Connected `ToggleButton` 组。
 */
@Composable
internal fun ThemeModeSelector(themeMode: String, onSelect: (String) -> Unit) {
    val normalized = normalizeThemeMode(themeMode)
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MiuixIcon(
                        imageVector = TabIcons.Contrast,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.onBackgroundVariant,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    MiuixText(
                        text = AppearanceText.ColorMode,
                        style = MiuixTheme.textStyles.headline1,
                        color = MiuixTheme.colorScheme.onBackground,
                    )
                }
                Spacer(Modifier.height(12.dp))
                ConnectedSegmentedGroup(
                    options = themeModeOptions,
                    selected = normalized,
                    onSelect = onSelect,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        UiStyle.M3E -> {
            StyleGroupItem(position = GroupPosition.FIRST, modifier = Modifier.fillMaxWidth()) {
                Column {
                    Row(
                        modifier = Modifier.padding(start = 20.dp, end = 16.dp, top = 17.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = TabIcons.Contrast,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(Modifier.width(16.dp))
                        Text(
                            text = AppearanceText.ColorMode,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    ConnectedSegmentedGroup(
                        options = themeModeOptions,
                        selected = normalized,
                        onSelect = onSelect,
                        modifier = Modifier.padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
                    )
                }
            }
        }
    }
}
