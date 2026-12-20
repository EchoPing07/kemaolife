package com.github.echoping07.kemaolife.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

/** 悬浮底栏与贴底导航共用的条目描述：供主界面四 tab 复用。 */
internal data class FloatingNavItemData(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val selected: Boolean,
    val onClick: () -> Unit,
)

/**
 * MD3E 悬浮底栏尺寸与底部避让高度常量。
 *
 * 内容区滚动到底栏后方并由各页尾部留白加上此避让高度，确保最后一项可以完整滚出底栏上方。
 */
internal object FloatingNavBarMetrics {
    val BottomMargin: Dp = 12.dp
    val ContainerPadding: Dp = 6.dp
    val ItemGap: Dp = 4.dp
    val ItemHeightWithLabel: Dp = 52.dp
    val ItemHeightIconOnly: Dp = 46.dp
    val ItemWidthWithLabel: Dp = 88.dp
    val ItemWidthIconOnly: Dp = 68.dp
    val BarHeightWithLabel: Dp = ItemHeightWithLabel + ContainerPadding * 2
    val BarHeightIconOnly: Dp = ItemHeightIconOnly + ContainerPadding * 2
    private val ScrollBreathingGap: Dp = 16.dp

    /** 悬浮底栏自身占用高度（不含系统手势区 inset），用于 Snackbar 抬高与页面留白。 */
    fun reservedHeight(showLabels: Boolean): Dp =
        (if (showLabels) BarHeightWithLabel else BarHeightIconOnly) + BottomMargin

    /** 列表 / 课表网格需要的尾部滚动留白（不含系统手势区 inset）。 */
    fun scrollClearance(showLabels: Boolean): Dp =
        reservedHeight(showLabels) + ScrollBreathingGap
}

/** 底栏滑动胶囊的水平像素范围。 */
internal data class PillBounds(
    val leftPx: Float,
    val rightPx: Float,
) {
    val widthPx: Float
        get() = (rightPx - leftPx).coerceAtLeast(0f)
}

/**
 * 悬浮底栏滑动胶囊几何计算（纯函数，便于单测验证边界与快速折返）。
 *
 * 左右两边分别以槽位索引（`0 .. count - 1`）做独立弹簧插值：
 * 前导边更快起步、后随边略慢跟进，滑动途中胶囊自然拉长并在落位后弹性收敛；
 * 计算前取 `min` / `max` 保证快速反复切换时胶囊不会反转或塌缩。
 */
internal object FloatingNavIndicatorMath {
    fun bounds(
        leftSlot: Float,
        rightSlot: Float,
        itemCount: Int,
        totalWidthPx: Float,
        gapPx: Float,
        overshootLimitPx: Float = 0f,
        isRtl: Boolean = false,
    ): PillBounds {
        if (itemCount <= 0 || totalWidthPx <= 0f) return PillBounds(0f, 0f)
        val safeGap = gapPx.coerceAtLeast(0f)
        val safeOvershoot = overshootLimitPx.coerceAtLeast(0f)
        val slotWidth = ((totalWidthPx - safeGap * (itemCount - 1)) / itemCount).coerceAtLeast(0f)
        val step = slotWidth + safeGap

        val startSlot = min(leftSlot, rightSlot)
        val endSlot = max(leftSlot, rightSlot)
        val minBound = -safeOvershoot
        val maxBound = totalWidthPx + safeOvershoot

        val rawLeft = (startSlot * step).coerceIn(minBound, maxBound)
        val rawRight = (endSlot * step + slotWidth).coerceIn(rawLeft, maxBound)

        return if (isRtl) {
            PillBounds(
                leftPx = totalWidthPx - rawRight,
                rightPx = totalWidthPx - rawLeft,
            )
        } else {
            PillBounds(leftPx = rawLeft, rightPx = rawRight)
        }
    }
}

/**
 * 胶囊形悬浮底栏（MD3 Expressive 风格）：
 * - 去除生硬描边，使用 `surfaceContainer` 胶囊（tone 94，低于页面 97、高于药丸 88）+ `secondaryContainer` 流体滑动指示器；
 * - 位移 / 尺寸 / 缩放全部迁至 `MaterialTheme.motionScheme.fastSpatialSpec()` / `defaultSpatialSpec()`；
 * - 颜色 / 透明度淡入淡出严格使用 `MaterialTheme.motionScheme.defaultEffectsSpec()`（无过冲）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FloatingNavBar(
    items: List<FloatingNavItemData>,
    showLabels: Boolean,
    motionEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return

    val density = LocalDensity.current
    val motionScheme = MaterialTheme.motionScheme
    val leadSpatialSpec = motionScheme.fastSpatialSpec<Float>()
    val trailSpatialSpec = motionScheme.defaultSpatialSpec<Float>()
    val sizeSpatialSpec = motionScheme.fastSpatialSpec<Dp>()

    val selectedIndex = items.indexOfFirst { it.selected }.coerceAtLeast(0)
    val leftSlot = remember { Animatable(selectedIndex.toFloat()) }
    val rightSlot = remember { Animatable(selectedIndex.toFloat()) }

    LaunchedEffect(selectedIndex, motionEnabled, leadSpatialSpec, trailSpatialSpec) {
        val target = selectedIndex.toFloat()
        if (!motionEnabled) {
            leftSlot.snapTo(target)
            rightSlot.snapTo(target)
        } else {
            val currentCenter = (leftSlot.value + rightSlot.value) / 2f
            val movingRight = target >= currentCenter
            coroutineScope {
                launch {
                    leftSlot.animateTo(target, if (movingRight) trailSpatialSpec else leadSpatialSpec)
                }
                launch {
                    rightSlot.animateTo(target, if (movingRight) leadSpatialSpec else trailSpatialSpec)
                }
            }
        }
    }

    val itemHeight by animateDpAsState(
        targetValue = if (showLabels) FloatingNavBarMetrics.ItemHeightWithLabel else FloatingNavBarMetrics.ItemHeightIconOnly,
        animationSpec = if (motionEnabled) sizeSpatialSpec else tween(0),
        label = "floatingNavItemHeight",
    )
    val itemSlotWidth by animateDpAsState(
        targetValue = if (showLabels) FloatingNavBarMetrics.ItemWidthWithLabel else FloatingNavBarMetrics.ItemWidthIconOnly,
        animationSpec = if (motionEnabled) sizeSpatialSpec else tween(0),
        label = "floatingNavItemWidth",
    )
    val indicatorColor = MaterialTheme.colorScheme.secondaryContainer
    val itemGapPx = with(density) { FloatingNavBarMetrics.ItemGap.toPx() }
    val overshootLimitPx = with(density) { 2.5.dp.toPx() }

    Box(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = FloatingNavBarMetrics.BottomMargin),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 0.dp,
            shadowElevation = 6.dp,
        ) {
            val preferredWidth =
                itemSlotWidth * items.size + FloatingNavBarMetrics.ItemGap * (items.size - 1)
            Row(
                modifier = Modifier
                    .padding(FloatingNavBarMetrics.ContainerPadding)
                    .widthIn(max = preferredWidth)
                    .selectableGroup()
                    .drawBehind {
                        val bounds = FloatingNavIndicatorMath.bounds(
                            leftSlot = leftSlot.value,
                            rightSlot = rightSlot.value,
                            itemCount = items.size,
                            totalWidthPx = size.width,
                            gapPx = itemGapPx,
                            overshootLimitPx = overshootLimitPx,
                            isRtl = layoutDirection == LayoutDirection.Rtl,
                        )
                        if (bounds.widthPx > 0f && size.height > 0f) {
                            val radius = size.height / 2f
                            drawRoundRect(
                                color = indicatorColor,
                                topLeft = Offset(bounds.leftPx, 0f),
                                size = Size(bounds.widthPx, size.height),
                                cornerRadius = CornerRadius(radius, radius),
                            )
                        }
                    },
                horizontalArrangement = Arrangement.spacedBy(FloatingNavBarMetrics.ItemGap),
            ) {
                items.forEach { item ->
                    FloatingNavBarItem(
                        item = item,
                        showLabel = showLabels,
                        motionEnabled = motionEnabled,
                        modifier = Modifier
                            .weight(1f)
                            .height(itemHeight),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FloatingNavBarItem(
    item: FloatingNavItemData,
    showLabel: Boolean,
    motionEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val motionScheme = MaterialTheme.motionScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = if (motionEnabled) motionScheme.fastSpatialSpec<Float>() else tween(0),
        label = "floatingNavPressScale",
    )
    // 颜色动画严守 EffectsSpec（damping = 1.0，绝不过冲）。
    val contentTint by animateColorAsState(
        targetValue = if (item.selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = if (motionEnabled) motionScheme.defaultEffectsSpec<Color>() else tween(0),
        label = "floatingNavContentTint",
    )
    val iconAlphaSpec = motionScheme.fastEffectsSpec<Float>()
    val iconScaleSpec = motionScheme.fastSpatialSpec<Float>()
    val labelSizeSpec = motionScheme.fastSpatialSpec<IntSize>()

    Box(
        modifier = modifier
            .clip(CircleShape)
            .semantics {
                if (!showLabel) contentDescription = item.label
            }
            .selectable(
                selected = item.selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = item.onClick,
            )
            .padding(horizontal = if (showLabel) 12.dp else 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            AnimatedContent(
                targetState = item.selected,
                transitionSpec = {
                    if (motionEnabled) {
                        (
                            fadeIn(iconAlphaSpec) +
                                scaleIn(animationSpec = iconScaleSpec, initialScale = 0.78f)
                        ) togetherWith (
                            fadeOut(iconAlphaSpec) +
                                scaleOut(animationSpec = iconAlphaSpec, targetScale = 0.84f)
                        )
                    } else {
                        EnterTransition.None togetherWith ExitTransition.None
                    }
                },
                label = "floatingNavIcon",
            ) { isSelected ->
                Icon(
                    imageVector = if (isSelected) item.selectedIcon else item.icon,
                    contentDescription = null,
                    tint = contentTint,
                    modifier = Modifier.size(if (showLabel) 22.dp else 24.dp),
                )
            }
            AnimatedVisibility(
                visible = showLabel,
                enter = if (motionEnabled) {
                    expandVertically(labelSizeSpec) + fadeIn(iconAlphaSpec)
                } else {
                    EnterTransition.None
                },
                exit = if (motionEnabled) {
                    shrinkVertically(labelSizeSpec) + fadeOut(iconAlphaSpec)
                } else {
                    ExitTransition.None
                },
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.label,
                        style = if (item.selected) {
                            MaterialTheme.typography.labelSmallEmphasized
                        } else {
                            MaterialTheme.typography.labelSmall
                        },
                        color = contentTint,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
