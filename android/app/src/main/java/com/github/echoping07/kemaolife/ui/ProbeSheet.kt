package com.github.echoping07.kemaolife.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.CampusState
import androidx.compose.foundation.shape.RoundedCornerShape

private enum class ProbePhase { RUNNING, IDLE, PASSED, FAILED }

/**
 * 「测试」底部面板：打开即跑一次，展示耗时、结果与实际返回值。
 *
 * 为什么要有它：课表 / 电费 / 校园网三条链路的失败原因差别很大（凭据错、网络不通、
 * 上游改字段、没绑房间……），只在界面弹一句「操作失败」没法自查。
 * 面板把 `*.probe` 的结构化回报摊开，用户截个图就能判断问题在哪。
 *
 * 展示内容全部来自 Go 侧已脱敏的字段（P2）：不出现 Cookie、`roomverify`、宿舍号。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProbeSheet(state: ProbeState, onClose: () -> Unit, onRetry: () -> Unit) {
    // 面板只负责展示：测试由触发按钮那一侧发起（runProbe），
    // 在这里再 LaunchedEffect 触发一次会变成两轮真实请求。
    val target = state.target
    val result = state.result
    val motionEnabled = animationsEnabled()
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp

    val phase = when {
        state.running -> ProbePhase.RUNNING
        result == null -> ProbePhase.IDLE
        result.ok -> ProbePhase.PASSED
        else -> ProbePhase.FAILED
    }

    ExpressiveModalBottomSheet(onDismissRequest = onClose) {
        ExpressiveSheetHeader(
            title = stringResource(R.string.probe_title, probeName(target)),
            subtitle = stringResource(R.string.probe_subtitle),
        )
        Spacer(Modifier.height(16.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = screenHeight * 0.56f)
                .verticalScroll(rememberScrollState())
                .let { base ->
                    if (motionEnabled) {
                        base.animateContentSize(spring(dampingRatio = 0.78f, stiffness = 520f))
                    } else {
                        base
                    }
                },
        ) {
            AnimatedContent(
                targetState = phase,
                transitionSpec = {
                    if (motionEnabled) {
                        fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                    } else {
                        EnterTransition.None togetherWith ExitTransition.None
                    }
                },
                label = "probeStatusBanner",
            ) { currentPhase ->
                ProbeStatusBanner(
                    phase = currentPhase,
                    elapsedMs = result?.elapsedMs ?: 0L,
                    errorCode = result?.code ?: 0,
                    errorMessage = result?.message.orEmpty(),
                )
            }

            val detailEntries = if (result != null && !state.running) {
                result.detail.entries.toList()
            } else {
                emptyList()
            }
            AnimatedVisibility(
                visible = detailEntries.isNotEmpty(),
                enter = if (motionEnabled) {
                    fadeIn(tween(200)) + expandVertically(spring(dampingRatio = 0.78f, stiffness = 520f))
                } else {
                    EnterTransition.None
                },
                exit = if (motionEnabled) {
                    fadeOut(tween(120)) + shrinkVertically(tween(150))
                } else {
                    ExitTransition.None
                },
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(12.dp))
                    // `ProbeResult.from` 已按白名单固定顺序写入 LinkedHashMap。
                    detailEntries.forEachIndexed { index, (key, value) ->
                        if (index > 0) GroupGap()
                        ExpressiveSheetGroupSurface(
                            position = groupPositionFor(index, detailEntries.size),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 13.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = probeFieldLabel(key),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(16.dp))
                                Text(
                                    text = probeFieldValue(key, value),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.End,
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FilledTonalButton(
                onClick = onRetry,
                enabled = !state.running,
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .height(ExpressiveSheetButtonHeight),
            ) {
                Text(
                    text = stringResource(R.string.action_test_again),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            Button(
                onClick = onClose,
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .height(ExpressiveSheetButtonHeight),
            ) {
                Text(
                    text = stringResource(R.string.action_ok),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun ProbeStatusBanner(
    phase: ProbePhase,
    elapsedMs: Long,
    errorCode: Int,
    errorMessage: String,
) {
    val containerColor = when (phase) {
        ProbePhase.PASSED -> MaterialTheme.colorScheme.primaryContainer
        ProbePhase.FAILED -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Surface(
        shape = RoundedCornerShape(PageCorners.Nested),
        color = containerColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        when (phase) {
            ProbePhase.RUNNING -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ExpressiveLoadingIndicator(size = 22.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.probe_running),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            ProbePhase.IDLE -> {
                Text(
                    text = stringResource(R.string.probe_idle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                )
            }

            ProbePhase.PASSED -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = TabIcons.CircleCheck,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.probe_passed, elapsedMs),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }

            ProbePhase.FAILED -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = TabIcons.AlertCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.probe_failed, elapsedMs),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.probe_error_code, errorCode),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f),
                        )
                    }
                    if (errorMessage.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun probeName(target: ProbeTarget): String = stringResource(
    when (target) {
        ProbeTarget.TIMETABLE -> R.string.section_edu
        ProbeTarget.ELECTRICITY -> R.string.section_power
        ProbeTarget.LIBRARY -> R.string.section_library
        ProbeTarget.CAMPUS -> R.string.section_portal
    },
)

/** 值的中文化 / 简短化：wire 值与完整时间戳都不该原样摊给用户看。 */
@Composable
private fun probeFieldValue(key: String, value: String): String {
    if (value.isBlank()) return "—"
    return when (key) {
        "state" -> campusStateLabel(CampusState.from(value))
        // RFC3339 → MM/dd HH:mm，与页面上的「同步于 / 数据截至」同一格式。
        "syncedAt", "collectedAt", "checkedAt" -> shortStamp(value)
        // 纯日期 → yyyy/M/d，与课表日期同一格式。
        "week1Monday", "dataUntil" -> if (value.length == 10) prettyDate(value) else value
        else -> value
    }
}

/** probe 回报字段 → 中文标签；未知字段原样显示，方便上游加字段时不用改客户端。 */
@Composable
private fun probeFieldLabel(key: String): String = when (key) {
    "syncedAt" -> stringResource(R.string.probe_field_synced_at)
    "week1Monday" -> stringResource(R.string.probe_field_week1)
    "lastWeek" -> stringResource(R.string.probe_field_last_week)
    "lessonCount" -> stringResource(R.string.probe_field_lesson_count)
    "balance" -> stringResource(R.string.probe_field_balance)
    "unit" -> stringResource(R.string.probe_field_unit)
    "collectedAt" -> stringResource(R.string.data_collected_at_plain)
    "estimatedDays" -> stringResource(R.string.metric_estimated_days)
    "monthUse" -> stringResource(R.string.metric_month_usage)
    "dataUntil" -> stringResource(R.string.probe_field_data_until)
    "dayCount" -> stringResource(R.string.probe_field_day_count)
    "state" -> stringResource(R.string.probe_field_state)
    "checkedAt" -> stringResource(R.string.probe_field_checked_at)
    else -> key
}
