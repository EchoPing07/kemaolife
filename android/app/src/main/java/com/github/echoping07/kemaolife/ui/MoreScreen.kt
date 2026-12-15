package com.github.echoping07.kemaolife.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.CampusState
import com.github.echoping07.kemaolife.data.DaySchedule
import com.github.echoping07.kemaolife.data.DayUsage
import com.github.echoping07.kemaolife.data.ElectricityReport
import androidx.compose.foundation.shape.RoundedCornerShape
import com.github.echoping07.kemaolife.widget.WidgetPinPostCheck
import com.github.echoping07.kemaolife.widget.WidgetPinRequestResult
import com.github.echoping07.kemaolife.widget.WidgetUpdater
import com.github.echoping07.kemaolife.widget.evaluateWidgetPinPostCheck
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * tab2 · 速览：今日概览 + 电费 + 校园网（docs/android.md）。
 *
 * 三块都是「只读 + 手动刷新」：Android 不做后台、不做定时提醒，
 * 所以每次进入本页才拉数据，离开即停。身份码卡片已归入「服务」页。
 *
 * 排版按「一眼能读」组织：余额是整个页面的视觉重心（headline 大数字），
 * 其余信息降级为 label；同类信息不再各包一张描边卡片，而是统一 filled card +
 * 同类信息用留白与分离容器组织，不靠描边和横线堆层次。
 */
@Composable
internal fun MoreScreen(
    state: AppState,
    viewModel: AppViewModel,
    onGoSettings: () -> Unit,
    bottomContentPadding: Dp = PageBottomPadding,
) {
    // 只把稳定依赖放进 effect：ViewModel 自己读最新 state，不捕获整个 AppState。
    // 进入本页的自动查询按最小间隔节流；手动刷新按钮不受约束。
    LaunchedEffect(Unit) { viewModel.onEnterMore() }

    CollapsingScreen(
        title = stringResource(R.string.tab_more),
        bottomContentPadding = bottomContentPadding,
    ) {
        if (state.credentials.studentId.isBlank() || state.credentials.electricityAccount.isBlank()) {
            SetupCard(
                missingEducation = state.credentials.studentId.isBlank(),
                missingElectricity = state.credentials.electricityAccount.isBlank(),
                onGoSettings = onGoSettings,
            )
            Spacer(Modifier.height(12.dp))
        }

        TodayOverview(state, viewModel)

        Spacer(Modifier.height(16.dp))
        ElectricityCard(state, viewModel)

        Spacer(Modifier.height(16.dp))
        CampusCard(state, viewModel)
    }
}

@Composable
private fun SetupCard(
    missingEducation: Boolean,
    missingElectricity: Boolean,
    onGoSettings: () -> Unit,
) {
    SectionCard(title = stringResource(R.string.setup_missing_title)) {
        Text(
            // 教务与电费已拆开：只缺一个时不要笼统说「都要填」。
            text = when {
                missingEducation && missingElectricity -> stringResource(R.string.setup_missing_body)
                missingEducation -> stringResource(R.string.setup_missing_education)
                else -> stringResource(R.string.setup_missing_electricity)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        FilledTonalButton(onClick = onGoSettings) {
            Text(stringResource(R.string.setup_missing_action))
        }
    }
}

@Composable
private fun TodayOverview(state: AppState, viewModel: AppViewModel) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val pinScope = rememberCoroutineScope()
    val day: DaySchedule? = state.todayDay
    val title = stringResource(R.string.section_today)
    var showPinWidgetSheet by remember { mutableStateOf(false) }
    var showManualPinGuide by remember { mutableStateOf(false) }

    SectionCard(
        title = title,
        action = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { showPinWidgetSheet = true },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = TabIcons.LayoutGridAdd,
                        contentDescription = stringResource(R.string.widget_add_to_home),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // 与电费 / 校园网保持一致：手动同步课表，不受最小查询间隔约束（docs/android.md）。
                RefreshAction(
                    loading = state.weekLoading || state.timetableSyncing,
                    result = viewModel.timetableFeedback.result,
                    onClick = { viewModel.refreshWeek() },
                    modifier = Modifier.size(40.dp),
                )
            }
        },
    ) {
        when {
            day == null -> PlaceholderRow(
                text = state.timetableError ?: stringResource(R.string.loading),
            )

            !day.inSemester -> PlaceholderRow(stringResource(R.string.timetable_not_in_semester))

            day.entries.isEmpty() -> CenteredPlaceholderRow(stringResource(R.string.timetable_no_class))

            else -> day.entries.forEach { entry ->
                EntryRow(
                    entry,
                    optimizeLocation = state.optimizeLocationDisplay,
                    prefixLocationAt = state.prefixLocationAt,
                    hideOverflow = state.hideTimetableOverflow,
                )
            }
        }
    }

    if (showPinWidgetSheet) {
        TimetableWidgetPinSheet(
            onDismiss = { showPinWidgetSheet = false },
            onConfirm = {
                showPinWidgetSheet = false
                pinScope.launch {
                    // 等 ModalBottomSheet 的独立 Dialog Window 完全销毁并把焦点还给主 Activity，
                    // 避免 ColorOS 等弹出系统确认框的桌面因窗口焦点切换撞车而吞掉请求。
                    withFrameNanos { }
                    var waitedFocusMs = 0
                    while (!view.hasWindowFocus() && waitedFocusMs < 160) {
                        delay(20)
                        waitedFocusMs += 20
                    }

                    val session = WidgetUpdater.requestPinTodayTimetableWidget(context)
                    if (session.result != WidgetPinRequestResult.REQUESTED) {
                        showManualPinGuide = true
                        return@launch
                    }

                    // 采样检测当前是否仍停留在前台且未新增小组件。
                    // 首次等待 250ms 以避开 ColorOS 等桌面白名单拦截时 AddItemActivity 瞬闪 finish()
                    // 带来的十几毫秒焦点闪动；只看采样时刻的当前状态，而非历史瞬态标志。
                    var outcome = WidgetPinPostCheck.SILENTLY_IGNORED
                    repeat(3) {
                        delay(250)
                        val callbackReceived = WidgetUpdater.hasPinCallbackSince(session.callbackEpochBefore)
                        val afterIds = WidgetUpdater.getCurrentTimetableWidgetIds(context)
                        val isResumedNow = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                        val hasFocusNow = view.hasWindowFocus()
                        outcome = evaluateWidgetPinPostCheck(
                            callbackReceived = callbackReceived,
                            beforeWidgetIds = session.beforeWidgetIds,
                            afterWidgetIds = afterIds,
                            isActivityResumed = isResumedNow,
                            hasWindowFocus = hasFocusNow,
                        )
                        if (outcome != WidgetPinPostCheck.SILENTLY_IGNORED) {
                            // 若系统静默直接添加（如部分米系桌面）但未发成功回调，补一次明确成功提示。
                            if (outcome == WidgetPinPostCheck.CONFIRMED_ADDED && !callbackReceived) {
                                Toast.makeText(
                                    context,
                                    R.string.widget_pin_success,
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                            return@launch
                        }
                    }
                    if (outcome == WidgetPinPostCheck.SILENTLY_IGNORED) {
                        showManualPinGuide = true
                    }
                }
            },
        )
    }

    if (showManualPinGuide) {
        TimetableWidgetManualGuideSheet(
            onDismiss = { showManualPinGuide = false },
            onGoHome = {
                showManualPinGuide = false
                WidgetUpdater.openHomeScreen(context)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimetableWidgetPinSheet(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetScope = rememberCoroutineScope()
    var confirming by remember { mutableStateOf(false) }

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        ExpressiveSheetHeader(
            title = stringResource(R.string.widget_add_to_home),
            subtitle = stringResource(R.string.widget_pin_sheet_subtitle),
        )
        Spacer(Modifier.height(16.dp))

        ExpressiveSheetGroupSurface(
            position = GroupPosition.ONLY,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = TabIcons.Timetable,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(23.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.widget_timetable_label),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.widget_timetable_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !confirming,
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .height(ExpressiveSheetButtonHeight),
            ) {
                Text(
                    text = stringResource(android.R.string.cancel),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Button(
                onClick = {
                    if (confirming) return@Button
                    confirming = true
                    sheetScope.launch {
                        try {
                            sheetState.hide()
                        } finally {
                            onConfirm()
                        }
                    }
                },
                enabled = !confirming,
                shape = CircleShape,
                modifier = Modifier
                    .weight(1.4f)
                    .height(ExpressiveSheetButtonHeight),
            ) {
                Text(
                    text = stringResource(R.string.widget_pin_confirm),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimetableWidgetManualGuideSheet(
    onDismiss: () -> Unit,
    onGoHome: () -> Unit,
) {
    val steps = listOf(
        stringResource(R.string.widget_pin_manual_step_1),
        stringResource(R.string.widget_pin_manual_step_2),
        stringResource(R.string.widget_pin_manual_step_3),
    )

    ExpressiveModalBottomSheet(onDismissRequest = onDismiss) {
        ExpressiveSheetHeader(
            title = stringResource(R.string.widget_pin_manual_title),
            subtitle = stringResource(R.string.widget_pin_manual_subtitle),
        )
        Spacer(Modifier.height(16.dp))

        steps.forEachIndexed { index, text ->
            if (index > 0) GroupGap()
            ExpressiveSheetGroupSurface(
                position = groupPositionFor(index, steps.size),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .height(ExpressiveSheetButtonHeight),
            ) {
                Text(
                    text = stringResource(R.string.action_ok),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                )
            }
            Button(
                onClick = onGoHome,
                shape = CircleShape,
                modifier = Modifier
                    .weight(1.4f)
                    .height(ExpressiveSheetButtonHeight),
            ) {
                Text(
                    text = stringResource(R.string.widget_pin_go_home),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun PlaceholderRow(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 6.dp),
    )
}

@Composable
private fun CenteredPlaceholderRow(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
    )
}

@Composable
private fun ElectricityCard(state: AppState, viewModel: AppViewModel) {
    val report = state.electricity
    val unit = report?.status?.unit?.ifBlank { "度" } ?: "度"

    SectionCard(
        title = stringResource(R.string.section_electricity),
        action = {
            RefreshAction(
                loading = state.electricityLoading,
                result = viewModel.electricityFeedback.result,
                onClick = { viewModel.refreshElectricity() },
                modifier = Modifier.size(40.dp),
            )
        },
    ) {
        when {
            state.electricityLoading && report == null -> LoadingBlock()

            report == null -> PlaceholderRow(stringResource(R.string.electricity_not_queried))

            else -> ElectricityBody(report, unit)
        }
    }
}

@Composable
private fun ElectricityBody(report: ElectricityReport, unit: String) {
    val status = report.status

    // 余额是这一页唯一的大数字：先给数字，再给单位，单位刻意小一号。
    Row(verticalAlignment = Alignment.Bottom) {
        AnimatedContent(
            targetState = formatNumber(status.balance),
            transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(140)) },
            label = "balanceChange",
        ) { balance ->
            Text(
                text = balance,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = unit,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 6.dp),
        )
    }

    // 「数据截至」必须出现：电表约有 1 天延迟，不能当实时值（docs/privacy.md §5）。
    if (status.collectedAt.isNotBlank()) {
        Spacer(Modifier.height(2.dp))
        MetaText(
            text = stringResource(R.string.data_collected_at, shortStamp(status.collectedAt)),
            emphasize = true,
        )
    }

    Spacer(Modifier.height(14.dp))
    MetricGrid(
        left = stringResource(R.string.metric_estimated_days) to
            (status.estimatedDays?.let { stringResource(R.string.days_value, it) }
                ?: stringResource(R.string.value_unknown)),
        right = stringResource(R.string.metric_month_usage) to
            stringResource(R.string.usage_value, formatNumber(report.usage.monthUse), unit),
    )

    if (status.dailyAvg != null) {
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.daily_avg, formatNumber(status.dailyAvg), unit),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (report.usage.dataUntil.isNotBlank()) {
        Spacer(Modifier.height(2.dp))
        MetaText(stringResource(R.string.usage_until, report.usage.dataUntil))
    }

    if (report.usage.days.isNotEmpty()) {
        Spacer(Modifier.height(14.dp))
        UsageSparkline(report.usage.days)
    }
}

/** 两列指标：label 在上、value 在下，避免长句换行把布局顶乱。 */
@Composable
private fun MetricGrid(left: Pair<String, String>, right: Pair<String, String>) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MetricCell(left.first, left.second, Modifier.weight(1f))
        MetricCell(right.first, right.second, Modifier.weight(1f))
    }
}

@Composable
private fun MetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(PageCorners.Nested))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 近几日的用量柱：只是把 Go 侧已排序好的 `days[]` 画出来，不做任何统计（AGENTS A3）。
 *
 * 用等宽柱 + 最高值归一，柱高一眼能看出「今天用得特别多」。
 * 单张 Canvas + 共享进度动画绘制全部柱体，避免 31 个独立动画与 Box 节点开销。
 */
@Composable
private fun UsageSparkline(days: List<DayUsage>) {
    val ratios = remember(days) {
        val max = days.maxOfOrNull { it.use }?.takeIf { it > 0.0 } ?: return@remember null
        FloatArray(days.size) { i -> (days[i].use / max).toFloat().coerceIn(0.06f, 1f) }
    } ?: return

    val motionEnabled = animationsEnabled()
    var target by remember { mutableStateOf(if (motionEnabled) 0f else 1f) }
    LaunchedEffect(Unit) { target = 1f }
    val progress = animateFloatAsState(
        targetValue = target,
        animationSpec = if (motionEnabled) tween(420) else tween(0),
        label = "usageBars",
    )
    val barColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
    ) {
        val count = ratios.size
        if (count == 0) return@Canvas
        val gap = 3.dp.toPx()
        val totalGap = gap * (count - 1)
        val barWidth = ((size.width - totalGap) / count).coerceAtLeast(1f)
        val radius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
        val p = progress.value
        for (i in 0 until count) {
            val barHeight = size.height * ratios[i] * p
            if (barHeight <= 0f) continue
            val left = i * (barWidth + gap)
            drawRoundRect(
                color = barColor,
                topLeft = Offset(left, size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = radius,
            )
        }
    }
}

@Composable
private fun CampusCard(state: AppState, viewModel: AppViewModel) {
    val campus = state.campus
    var showDetails by remember { mutableStateOf(false) }

    SectionCard(
        title = stringResource(R.string.section_campusnet),
        action = {
            RefreshAction(
                loading = state.campusLoading,
                result = viewModel.campusFeedback.result,
                contentDescription = stringResource(R.string.action_probe),
                onClick = { viewModel.refreshCampusStatus() },
                modifier = Modifier.size(40.dp),
            )
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val tint = when (campus?.state) {
                CampusState.ONLINE -> MaterialTheme.colorScheme.primary
                CampusState.UNAUTH -> MaterialTheme.colorScheme.tertiary
                else -> MaterialTheme.colorScheme.outline
            }
            StatusDot(color = tint)
            Spacer(Modifier.width(8.dp))
            Crossfade(targetState = campus?.state, animationSpec = tween(240), label = "campusState") { state ->
                Text(
                    text = state?.let { campusStateLabel(it) }
                        ?: stringResource(R.string.loading),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = tint,
                )
            }
        }

        if (campus?.checkedAt?.isNotBlank() == true) {
            Spacer(Modifier.height(2.dp))
            MetaText(stringResource(R.string.campus_probed_at, shortStamp(campus.checkedAt)))
        }

        // offline 是正常状态而非认证失败：蜂窝数据下必然 offline，要给出说明而不是报错。
        if (campus?.state == CampusState.OFFLINE) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(
                    if (state.campusSkipped) R.string.campusnet_wifi_only_hint
                    else R.string.campusnet_offline_hint,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // errorMsg 是上游 Location 的历史提示，不参与判态；已在线时夹带
        // 「正在进行外网拨号」会造成误读，卡片按三态收敛。手动判态 / 动作
        // 失败原因另走 snackbar，自动判态失败归 offline，不在此处渲染。
        val hasDetails = campus != null && (
            campus.brasName.isNotBlank() ||
                campus.brasAddress.isNotBlank() ||
                campus.vlan.isNotBlank() ||
                campus.deviceIp.isNotBlank() ||
                campus.mac.isNotBlank()
            )
        if (hasDetails) {
            Spacer(Modifier.height(12.dp))
            // 水波纹要圆角又不能削字、不能缩进：12dp 小圆角配 10dp 垂直内边距，
            // 圆弧在文字顶部高度处内收不足 0.2dp（两种曲率模式都安全），
            // 水平保持 0，与上方状态行左对齐；整卡反馈不适用（卡内还有别的内容）。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(PageCorners.GroupInner))
                    .clickable { showDetails = !showDetails }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.campus_access_details),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                val rotation = animateFloatAsState(if (showDetails) 180f else 0f, label = "detailsChevron")
                Icon(
                    imageVector = TabIcons.ChevronDown,
                    contentDescription = if (showDetails) stringResource(R.string.action_collapse) else stringResource(R.string.action_expand),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.graphicsLayer { rotationZ = rotation.value },
                )
            }
            AnimatedVisibility(visible = showDetails) {
                // 仅在展开时解析标题资源并组装明细列表，收起态不产生临时分配。
                val details = listOf(
                    stringResource(R.string.campus_bras_name) to campus.brasName,
                    stringResource(R.string.campus_bras_address) to campus.brasAddress,
                    stringResource(R.string.campus_vlan) to campus.vlan,
                    stringResource(R.string.campus_device_ip) to campus.deviceIp,
                    stringResource(R.string.campus_mac) to campus.mac,
                ).filter { it.second.isNotBlank() }
                Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    details.forEach { (label, value) ->
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(96.dp),
                            )
                            Text(
                                text = value,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        // 当前推荐动作用实心按钮；其余降级为 tonal。操作只在对应按钮上显示进度。
        val enabled = state.campusActionsEnabled && state.campusActing == null
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CampusButton(
                label = stringResource(R.string.action_login),
                icon = TabIcons.Login,
                emphasized = campus?.state == CampusState.UNAUTH,
                enabled = enabled && campus?.state == CampusState.UNAUTH,
                loading = state.campusActing == CampusAction.LOGIN,
                onClick = { viewModel.campusAction(CampusAction.LOGIN) },
                modifier = Modifier.weight(1f),
            )
            CampusButton(
                label = stringResource(R.string.action_relogin),
                icon = TabIcons.Refresh,
                emphasized = false,
                enabled = enabled,
                loading = state.campusActing == CampusAction.RELOGIN,
                onClick = { viewModel.campusAction(CampusAction.RELOGIN) },
                modifier = Modifier.weight(1f),
            )
            CampusButton(
                label = stringResource(R.string.action_logout),
                icon = TabIcons.Logout,
                emphasized = campus?.state == CampusState.ONLINE,
                enabled = enabled && campus?.state == CampusState.ONLINE,
                loading = state.campusActing == CampusAction.LOGOUT,
                onClick = { viewModel.campusAction(CampusAction.LOGOUT) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CampusButton(
    label: String,
    icon: ImageVector,
    emphasized: Boolean,
    enabled: Boolean,
    loading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(PageCorners.Field),
        colors = if (emphasized) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
        elevation = if (emphasized) ButtonDefaults.buttonElevation() else ButtonDefaults.filledTonalButtonElevation(),
        modifier = modifier.height(44.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
    ) {
        ActionIcon(
            icon = icon,
            loading = loading,
            result = null,
            tint = if (emphasized) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
            contentDescription = label,
            modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(label, maxLines = 1)
    }
}

/** 身份码卡片：两个深链跳转按钮 + 添加到桌面快捷方式，不拉数据、无刷新动作（docs/android.md tab3）。 */
@Composable
internal fun PickupCodeCard() {
    val context = LocalContext.current
    var showPinSheet by remember { mutableStateOf(false) }

    SectionCard(
        title = stringResource(R.string.section_pickup),
        action = {
            IconButton(
                onClick = { showPinSheet = true },
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = TabIcons.LayoutGridAdd,
                    contentDescription = stringResource(R.string.pickup_add_to_home),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    ) {
        Text(
            text = stringResource(R.string.pickup_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PickupButton(stringResource(R.string.pickup_taobao), PickupDestination.TAOBAO, TabIcons.BrandTaobao, Modifier.weight(1f))
            PickupButton(stringResource(R.string.pickup_pinduoduo), PickupDestination.PINDUODUO, TabIcons.Link, Modifier.weight(1f))
        }
    }

    if (showPinSheet) {
        PickupShortcutSheet(
            onDismiss = { showPinSheet = false },
            onSelect = { destination ->
                showPinSheet = false
                pinPickupShortcut(context, destination)
            },
        )
    }
}

/** MD3 Expressive 底部弹层：与 UpdateCheckSheet / ExpressiveGroups 同源圆角与窄缝分组层次。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickupShortcutSheet(
    onDismiss: () -> Unit,
    onSelect: (PickupDestination) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(PageCorners.Card),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            Text(
                text = stringResource(R.string.pickup_add_to_home),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.pickup_pin_sheet_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))

            PickupShortcutSheetItem(
                title = stringResource(R.string.shortcut_pickup_taobao_label),
                subtitle = stringResource(R.string.pickup_pin_taobao_desc),
                icon = TabIcons.BrandTaobao,
                gradientStart = Color(0xFFFF8524),
                gradientEnd = Color(0xFFFF4F00),
                position = GroupPosition.FIRST,
                onClick = { onSelect(PickupDestination.TAOBAO) },
            )
            GroupGap()
            PickupShortcutSheetItem(
                title = stringResource(R.string.shortcut_pickup_pinduoduo_label),
                subtitle = stringResource(R.string.pickup_pin_pinduoduo_desc),
                icon = TabIcons.Qrcode,
                gradientStart = Color(0xFFF74E42),
                gradientEnd = Color(0xFFD9261E),
                position = GroupPosition.LAST,
                onClick = { onSelect(PickupDestination.PINDUODUO) },
            )

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PickupShortcutSheetItem(
    title: String,
    subtitle: String,
    icon: ImageVector,
    gradientStart: Color,
    gradientEnd: Color,
    position: GroupPosition,
    onClick: () -> Unit,
) {
    val outer = PageCorners.Nested
    val inner = PageCorners.GroupInner
    val shape = when (position) {
        GroupPosition.ONLY -> RoundedCornerShape(outer)
        GroupPosition.FIRST -> RoundedCornerShape(topStart = outer, topEnd = outer, bottomEnd = inner, bottomStart = inner)
        GroupPosition.MIDDLE -> RoundedCornerShape(inner)
        GroupPosition.LAST -> RoundedCornerShape(topStart = inner, topEnd = inner, bottomEnd = outer, bottomStart = outer)
    }
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(Brush.linearGradient(listOf(gradientStart, gradientEnd))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(23.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = TabIcons.Plus,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun PickupButton(
    label: String,
    destination: PickupDestination,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    FilledTonalButton(
        onClick = { openPickupCode(context, destination, label) },
        shape = RoundedCornerShape(PageCorners.Field),
        modifier = modifier.height(44.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(label, maxLines = 1)
    }
}

/** 数值格式化：最多两位小数，去掉多余的 0，保证 35.99 / 36 都能正常显示。 */
internal fun formatNumber(value: Double): String {
    return if (value == value.toLong().toDouble()) {
        value.toLong().toString()
    } else {
        String.format(Locale.US, "%.2f", value)
    }
}
