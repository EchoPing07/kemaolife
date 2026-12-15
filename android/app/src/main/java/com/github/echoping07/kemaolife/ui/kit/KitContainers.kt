package com.github.echoping07.kemaolife.ui.kit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.ui.GroupPosition
import com.github.echoping07.kemaolife.ui.TabIcons
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.preference.ArrowPreference

/** MD3 Expressive 分组列表官方间距与阶梯圆角常量。 */
internal object KitM3EGroupMetrics {
    val OuterCorner: Dp = 28.dp // MaterialTheme.shapes.extraLarge
    val DenseOuterCorner: Dp = 20.dp // MaterialTheme.shapes.largeIncreased
    val InnerCorner: Dp = 8.dp // MaterialTheme.shapes.small
    val SegmentedGap: Dp = 2.dp // M3E List.SegmentedGap
}

internal fun m3eGroupShape(
    position: GroupPosition,
    outerCorner: Dp = KitM3EGroupMetrics.OuterCorner,
    innerCorner: Dp = KitM3EGroupMetrics.InnerCorner,
): RoundedCornerShape = when (position) {
    GroupPosition.ONLY -> RoundedCornerShape(outerCorner)
    GroupPosition.FIRST -> RoundedCornerShape(
        topStart = outerCorner,
        topEnd = outerCorner,
        bottomEnd = innerCorner,
        bottomStart = innerCorner,
    )
    GroupPosition.MIDDLE -> RoundedCornerShape(innerCorner)
    GroupPosition.LAST -> RoundedCornerShape(
        topStart = innerCorner,
        topEnd = innerCorner,
        bottomEnd = outerCorner,
        bottomStart = outerCorner,
    )
}

/**
 * 双风格分组标题：
 * - Miuix：使用原生 `SmallTitle`（内置 `PaddingValues(28.dp, 8.dp)`，不额外加间距）；
 * - MD3E：组外 `labelLarge` 加粗标题，水平对齐 `16.dp` 内容边距。
 */
@Composable
internal fun StyleSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            if (trailing == null) {
                SmallTitle(text = title, modifier = modifier)
            } else {
                Row(
                    modifier = modifier
                        .fillMaxWidth()
                        .padding(end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        SmallTitle(text = title)
                    }
                    trailing()
                }
            }
        }
        UiStyle.M3E -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                trailing?.invoke()
            }
        }
    }
}

/**
 * 双风格分组容器：
 * - Miuix：严守 `SmallTitle` + `Card(padding(horizontal = 12.dp, bottom = 12.dp))` 间距铁律，
 *   `Card` 仅使用 Miuix 默认超椭圆（无 `shape` / `elevation` / `border` 参数）；
 * - MD3E：窄缝分组列（`2.dp` 官方 `List.SegmentedGap`，水平外距 `16.dp`、底部外距 `12.dp`）。
 */
@Composable
internal fun StyleGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            MiuixCard(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
                content = content,
            )
        }
        UiStyle.M3E -> {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(KitM3EGroupMetrics.SegmentedGap),
                content = content,
            )
        }
    }
}

/**
 * 双风格分组单项容器：
 * - Miuix：位于 `StyleGroupCard` 内部时直接承载内容（不叠双层 Card）；
 * - MD3E：按 [position] 自动应用 `28.dp` 外角 / `8.dp` 内角的 `Surface`。
 */
@Composable
internal fun StyleGroupItem(
    position: GroupPosition = GroupPosition.ONLY,
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    outerCorner: Dp = KitM3EGroupMetrics.OuterCorner,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            Column(modifier = modifier.fillMaxWidth(), content = content)
        }
        UiStyle.M3E -> {
            val shape = m3eGroupShape(position = position, outerCorner = outerCorner)
            val resolvedColor = containerColor ?: MaterialTheme.colorScheme.surfaceContainerLow
            if (onClick == null) {
                Surface(
                    modifier = modifier.fillMaxWidth(),
                    shape = shape,
                    color = resolvedColor,
                ) {
                    Column(content = content)
                }
            } else {
                Surface(
                    modifier = modifier.fillMaxWidth(),
                    shape = shape,
                    color = resolvedColor,
                    onClick = onClick,
                ) {
                    Column(content = content)
                }
            }
        }
    }
}

/**
 * 双风格标准列表行：
 * - Miuix：带点击箭头时使用正式 `ArrowPreference`（零 `Super*`），无箭头时使用 `BasicComponent`，
 *   槽位严格使用 `startAction` / `endActions`；
 * - MD3E：基于 [StyleGroupItem] 的窄缝行条目。
 */
@Composable
internal fun StyleListRow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    startAction: (@Composable () -> Unit)? = null,
    endActions: (@Composable RowScope.() -> Unit)? = null,
    showArrow: Boolean = true,
    enabled: Boolean = true,
    position: GroupPosition = GroupPosition.ONLY,
    onClick: (() -> Unit)? = null,
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            if (showArrow && onClick != null) {
                ArrowPreference(
                    title = title,
                    modifier = modifier,
                    summary = summary,
                    startAction = startAction,
                    endActions = endActions ?: {},
                    onClick = onClick,
                    enabled = enabled,
                )
            } else {
                BasicComponent(
                    title = title,
                    modifier = modifier,
                    summary = summary,
                    startAction = startAction,
                    endActions = endActions,
                    onClick = onClick,
                    enabled = enabled,
                )
            }
        }
        UiStyle.M3E -> {
            StyleGroupItem(
                position = position,
                modifier = modifier,
                onClick = if (enabled) onClick else null,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (startAction != null) {
                        startAction()
                        Spacer(Modifier.width(16.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (enabled) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!summary.isNullOrBlank()) {
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (enabled) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                                },
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }
                    }
                    if (endActions != null) {
                        Spacer(Modifier.width(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            content = endActions,
                        )
                    }
                    if (showArrow && onClick != null) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = TabIcons.ChevronRight,
                            contentDescription = null,
                            tint = if (enabled) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                            },
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}
