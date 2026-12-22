package com.github.echoping07.kemaolife.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold as M3Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.CampusState
import com.github.echoping07.kemaolife.data.CampusStatus
import com.github.echoping07.kemaolife.data.DaySchedule
import com.github.echoping07.kemaolife.data.DayUsage
import com.github.echoping07.kemaolife.data.Entry
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.ui.kit.BlurredBar
import com.github.echoping07.kemaolife.ui.kit.KitM3EGroupMetrics
import com.github.echoping07.kemaolife.ui.kit.KitMaxContentWidth
import com.github.echoping07.kemaolife.ui.kit.LocalTabReselectEvent
import com.github.echoping07.kemaolife.ui.kit.OverlayScope
import com.github.echoping07.kemaolife.ui.kit.OverlaySessionGuard
import com.github.echoping07.kemaolife.ui.kit.StyleBottomSheet
import com.github.echoping07.kemaolife.ui.kit.StyleButton
import com.github.echoping07.kemaolife.ui.kit.StyleButtonVariant
import com.github.echoping07.kemaolife.ui.kit.StyleGroupCard
import com.github.echoping07.kemaolife.ui.kit.StyleGroupItem
import com.github.echoping07.kemaolife.ui.kit.StyleLoadingIndicator
import com.github.echoping07.kemaolife.ui.kit.StyleSectionHeader
import com.github.echoping07.kemaolife.ui.kit.recordKitBackdrop
import com.github.echoping07.kemaolife.ui.kit.rememberDynamicContentPadding
import com.github.echoping07.kemaolife.ui.kit.rememberKitBackdrop
import com.github.echoping07.kemaolife.ui.kit.styleVerticalScrollBar
import com.github.echoping07.kemaolife.ui.theme.LocalAppSemanticColors
import com.github.echoping07.kemaolife.ui.theme.LocalMiuixBlurActive
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import com.github.echoping07.kemaolife.ui.theme.coursePalette
import com.github.echoping07.kemaolife.widget.TimetableWidgetStyle
import com.github.echoping07.kemaolife.widget.WidgetPinPostCheck
import com.github.echoping07.kemaolife.widget.WidgetPinRequestResult
import com.github.echoping07.kemaolife.widget.WidgetUpdater
import com.github.echoping07.kemaolife.widget.evaluateWidgetPinPostCheck
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixHorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.TopAppBar as MiuixTopAppBar
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import java.util.Locale

private const val MORE_TAB_INDEX = 1

/** MD3 Expressive 速览 Bento 拼块间的统一窄缝（外角 28dp / 内角 8dp / 块间 4dp）。 */
private val MoreM3EBentoGap: Dp = 4.dp

private data class MoreCourseTarget(val day: DaySchedule, val entry: Entry)

/** 速览页单活互斥弹层状态，确保同时只展示一个底部弹层。 */
private sealed interface ActiveMoreOverlay {
    data class CourseDetail(val target: MoreCourseTarget) : ActiveMoreOverlay
    data object CampusAccessDetails : ActiveMoreOverlay
    data object PinWidget : ActiveMoreOverlay
    data object ManualPinGuide : ActiveMoreOverlay
}

private sealed interface MoreRefreshVisualState {
    data object Idle : MoreRefreshVisualState
    data object Loading : MoreRefreshVisualState
    data class Result(val feedback: ActionFeedback) : MoreRefreshVisualState
}

/**
 * tab2 · 速览：今日课表 + 宿舍电费 + 校园网状态（核心门面双写，docs/android.md）。
 *
 * 三块均为「缓存优先 + 按间隔自动查询 + 手动刷新」；Android 不做后台、不做定时提醒。
 * 按 `LocalUiStyle` 独立呈现 Miuix（TopAppBar + miuix-blur + SmallTitle/Card + 等宽 TextButton）
 * 与 MD3 Expressive（LargeFlexibleTopAppBar + 28dp/8dp 非对称 Bento 拼块 + 异形底托 + 近 14 日交互胶囊柱图 + 接入详情底部弹层）。
 */
@Composable
internal fun MoreScreen(
    state: AppState,
    viewModel: AppViewModel,
    onGoSettings: () -> Unit,
    bottomContentPadding: Dp = PageBottomPadding,
    onShowMessage: (String) -> Unit = {},
) {
    // 只把稳定依赖放进 effect：ViewModel 自己读最新 state，不捕获整个 AppState。
    // 进入本页的自动查询按最小间隔节流；手动刷新按钮不受约束。
    LaunchedEffect(Unit) { viewModel.onEnterMore() }

    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val pinScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val latestOnShowMessage by rememberUpdatedState(onShowMessage)

    var activeOverlay by remember { mutableStateOf<ActiveMoreOverlay?>(null) }
    var cachedCourseDetail by remember { mutableStateOf<MoreCourseTarget?>(null) }

    // 复点底栏 Tab 2：平滑滚回列表顶部。
    val reselectEvent = LocalTabReselectEvent.current
    LaunchedEffect(reselectEvent.sequence) {
        if (reselectEvent.sequence > 0L && reselectEvent.tabIndex == MORE_TAB_INDEX) {
            listState.animateScrollToItem(0)
        }
    }

    val onConfirmPinWidget: (TimetableWidgetStyle) -> Unit = { selectedStyle ->
        activeOverlay = null
        pinScope.launch {
            // 等底部弹层（尤其 MD3E ModalBottomSheet 的独立 Dialog Window）完全销毁并把焦点还给主 Activity，
            // 避免 ColorOS 等弹出系统确认框的桌面因窗口焦点切换撞车而吞掉请求。
            withFrameNanos { }
            var waitedFocusMs = 0
            while (!view.hasWindowFocus() && waitedFocusMs < 160) {
                delay(20)
                waitedFocusMs += 20
            }

            val session = WidgetUpdater.requestPinTimetableWidget(context, selectedStyle)
            if (session.result != WidgetPinRequestResult.REQUESTED) {
                activeOverlay = ActiveMoreOverlay.ManualPinGuide
                return@launch
            }

            // 采样检测当前是否仍停留在前台且未新增小组件。
            // 首次等待 250ms 以避开 ColorOS 等桌面白名单拦截时 AddItemActivity 瞬闪 finish()
            // 带来的十几毫秒焦点闪动；只看采样时刻的当前状态，而非历史瞬态标志。
            var outcome = WidgetPinPostCheck.SILENTLY_IGNORED
            repeat(3) {
                delay(250)
                val callbackReceived = WidgetUpdater.hasPinCallbackSince(session.callbackEpochBefore)
                val afterIds = WidgetUpdater.getCurrentTimetableWidgetIds(context, selectedStyle)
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
                    // 若系统静默直接添加（如部分米系桌面）但未发成功回调，经宿主消息通道补一次明确成功提示。
                    if (outcome == WidgetPinPostCheck.CONFIRMED_ADDED && !callbackReceived) {
                        val label = context.getString(widgetStyleLabelRes(selectedStyle))
                        latestOnShowMessage(context.getString(R.string.widget_pin_success, label))
                    }
                    return@launch
                }
            }
            if (outcome == WidgetPinPostCheck.SILENTLY_IGNORED) {
                activeOverlay = ActiveMoreOverlay.ManualPinGuide
            }
        }
    }

    val onCourseClick: (DaySchedule, Entry) -> Unit = { day, entry ->
        val target = MoreCourseTarget(day, entry)
        cachedCourseDetail = target
        activeOverlay = ActiveMoreOverlay.CourseDetail(target)
    }

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            MoreScreenMiuix(
                state = state,
                viewModel = viewModel,
                listState = listState,
                bottomContentPadding = bottomContentPadding,
                onGoSettings = onGoSettings,
                onCourseClick = onCourseClick,
                activeOverlay = activeOverlay,
                cachedCourseDetail = cachedCourseDetail,
                onOpenPinWidget = { activeOverlay = ActiveMoreOverlay.PinWidget },
                onConfirmPinWidget = onConfirmPinWidget,
                onGoHomeForManualPin = {
                    activeOverlay = null
                    WidgetUpdater.openHomeScreen(context)
                },
                onDismissOverlay = { activeOverlay = null },
                onClearCourseDetail = { cachedCourseDetail = null },
            )
        }
        UiStyle.M3E -> {
            MoreScreenM3E(
                state = state,
                viewModel = viewModel,
                listState = listState,
                bottomContentPadding = bottomContentPadding,
                onGoSettings = onGoSettings,
                onCourseClick = onCourseClick,
                activeOverlay = activeOverlay,
                cachedCourseDetail = cachedCourseDetail,
                onOpenPinWidget = { activeOverlay = ActiveMoreOverlay.PinWidget },
                onOpenCampusDetails = { activeOverlay = ActiveMoreOverlay.CampusAccessDetails },
                onConfirmPinWidget = onConfirmPinWidget,
                onGoHomeForManualPin = {
                    activeOverlay = null
                    WidgetUpdater.openHomeScreen(context)
                },
                onDismissOverlay = { activeOverlay = null },
                onClearCourseDetail = { cachedCourseDetail = null },
                onShowMessage = latestOnShowMessage,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Miuix 速览核心门面
// ---------------------------------------------------------------------------

@Composable
private fun MoreScreenMiuix(
    state: AppState,
    viewModel: AppViewModel,
    listState: LazyListState,
    bottomContentPadding: Dp,
    onGoSettings: () -> Unit,
    onCourseClick: (DaySchedule, Entry) -> Unit,
    activeOverlay: ActiveMoreOverlay?,
    cachedCourseDetail: MoreCourseTarget?,
    onOpenPinWidget: () -> Unit,
    onConfirmPinWidget: (TimetableWidgetStyle) -> Unit,
    onGoHomeForManualPin: () -> Unit,
    onDismissOverlay: () -> Unit,
    onClearCourseDetail: () -> Unit,
) {
    val blurActive = LocalMiuixBlurActive.current
    val surfaceColor = MiuixTheme.colorScheme.surface
    val pageBackdrop = rememberKitBackdrop(enabled = blurActive, backgroundColor = surfaceColor)
    val useBlur = blurActive && pageBackdrop != null
    val scrollBehavior = MiuixScrollBehavior()
    val missingEducation = state.credentials.studentId.isBlank()
    val missingElectricity = !state.credentials.hasCompleteElectricityConfig
    val missingCredentials = missingEducation || missingElectricity

    MiuixScaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = surfaceColor,
        topBar = {
            BlurredBar(
                backdrop = pageBackdrop,
                blurActive = useBlur,
                containerColor = surfaceColor,
                blurAlpha = 0.8f,
            ) {
                MiuixTopAppBar(
                    title = stringResource(R.string.tab_more),
                    color = if (useBlur) Color.Transparent else surfaceColor,
                    scrollBehavior = scrollBehavior,
                )
            }
        },
    ) { innerPadding ->
        val listContentPadding = rememberDynamicContentPadding(
            innerPadding = innerPadding,
            extraBottom = bottomContentPadding,
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .recordKitBackdrop(pageBackdrop)
                .background(surfaceColor),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = KitMaxContentWidth)
                    .styleVerticalScrollBar(scrollState = listState, trackPadding = listContentPadding)
                    .scrollEndHaptic()
                    .overScrollVertical(
                        onOffsetChanged = { scrollBehavior.state.overscrollOffset = it },
                    )
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .consumeWindowInsets(innerPadding),
                contentPadding = listContentPadding,
                overscrollEffect = null,
            ) {
                if (missingCredentials) {
                    item(key = "miuix_setup_missing", contentType = "setup") {
                        MiuixSetupSection(
                            missingEducation = missingEducation,
                            missingElectricity = missingElectricity,
                            isQydkcz = state.credentials.isQydkcz,
                            onGoSettings = onGoSettings,
                        )
                    }
                }

                item(key = "miuix_today_section", contentType = "today") {
                    MiuixTodaySection(
                        state = state,
                        refreshResult = viewModel.timetableFeedback.result,
                        onOpenPinWidget = onOpenPinWidget,
                        onRefresh = { viewModel.refreshWeek() },
                        onCourseClick = onCourseClick,
                    )
                }

                item(key = "miuix_electricity_section", contentType = "electricity") {
                    MiuixElectricitySection(
                        state = state,
                        refreshResult = viewModel.electricityFeedback.result,
                        onRefresh = { viewModel.refreshElectricity() },
                    )
                }

                item(key = "miuix_campus_section", contentType = "campus") {
                    MiuixCampusSection(
                        state = state,
                        refreshResult = viewModel.campusFeedback.result,
                        onRefresh = { viewModel.refreshCampusStatus() },
                        onAction = { action -> viewModel.campusAction(action) },
                    )
                }
            }
        }

        // 弹层放在 MiuixScaffold 内容层且位于 recordKitBackdrop 子树之外，全部常驻组合树并带 OverlaySessionGuard。
        val activeCourse = (activeOverlay as? ActiveMoreOverlay.CourseDetail)?.target ?: cachedCourseDetail
        MiuixMoreCourseDetailSheet(
            show = activeOverlay is ActiveMoreOverlay.CourseDetail,
            target = activeCourse,
            onDismiss = onDismissOverlay,
            onDismissFinished = onClearCourseDetail,
        )
        MiuixWidgetPinSheet(
            show = activeOverlay is ActiveMoreOverlay.PinWidget,
            onDismiss = onDismissOverlay,
            onConfirm = onConfirmPinWidget,
        )
        MiuixWidgetManualGuideSheet(
            show = activeOverlay is ActiveMoreOverlay.ManualPinGuide,
            onDismiss = onDismissOverlay,
            onGoHome = onGoHomeForManualPin,
        )
    }
}

@Composable
private fun MiuixSetupSection(
    missingEducation: Boolean,
    missingElectricity: Boolean,
    isQydkcz: Boolean,
    onGoSettings: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SmallTitle(text = stringResource(R.string.setup_missing_title))
        MiuixCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 12.dp),
            insideMargin = PaddingValues(16.dp),
        ) {
            MiuixText(
                text = when {
                    missingEducation && missingElectricity -> stringResource(R.string.setup_missing_body)
                    missingEducation -> stringResource(R.string.setup_missing_education)
                    isQydkcz -> stringResource(R.string.setup_missing_electricity_qydkcz)
                    else -> stringResource(R.string.setup_missing_electricity)
                },
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(12.dp))
            MiuixTextButton(
                text = stringResource(R.string.setup_missing_action),
                onClick = onGoSettings,
                colors = MiuixButtonDefaults.textButtonColorsPrimary(),
                insideMargin = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun MiuixTodaySection(
    state: AppState,
    refreshResult: ActionFeedback?,
    onOpenPinWidget: () -> Unit,
    onRefresh: () -> Unit,
    onCourseClick: (DaySchedule, Entry) -> Unit,
) {
    val day = state.todayDay
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                SmallTitle(text = stringResource(R.string.section_today))
            }
            MiuixIconButton(
                onClick = onOpenPinWidget,
                modifier = Modifier.size(38.dp),
            ) {
                MiuixIcon(
                    imageVector = TabIcons.LayoutGridAdd,
                    contentDescription = stringResource(R.string.widget_add_to_home),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    modifier = Modifier.size(20.dp),
                )
            }
            MoreRefreshIconButton(
                loading = state.weekLoading || state.timetableSyncing,
                result = refreshResult,
                contentDescription = stringResource(R.string.action_refresh),
                onClick = onRefresh,
            )
        }

        MiuixCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 12.dp),
        ) {
            when {
                day == null -> {
                    MiuixText(
                        text = state.timetableError ?: stringResource(R.string.loading),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
                    )
                }

                !day.inSemester -> {
                    MiuixText(
                        text = stringResource(R.string.timetable_not_in_semester),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 22.dp),
                    )
                }

                day.entries.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .squircleBackground(
                                    color = MiuixTheme.colorScheme.tertiaryContainer,
                                    cornerRadius = 14.dp,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            MiuixIcon(
                                imageVector = TabIcons.Timetable,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        MiuixText(
                            text = stringResource(R.string.timetable_no_class),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                else -> {
                    day.entries.forEachIndexed { index, entry ->
                        if (index > 0) {
                            MiuixHorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                        MiuixTodayLessonRow(
                            entry = entry,
                            optimizeLocation = state.optimizeLocationDisplay,
                            prefixLocationAt = state.prefixLocationAt,
                            hideOverflow = state.hideTimetableOverflow,
                            onClick = { onCourseClick(day, entry) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiuixTodayLessonRow(
    entry: Entry,
    optimizeLocation: Boolean,
    prefixLocationAt: Boolean,
    hideOverflow: Boolean,
    onClick: () -> Unit,
) {
    val palette = coursePalette(entry.name)
    val shownLocation = entry.displayLocation(optimizeLocation, prefixLocationAt)
    val overflow = if (hideOverflow) TextOverflow.Ellipsis else TextOverflow.Clip
    val secondary = listOf(shownLocation, entry.teacher).filter { it.isNotBlank() }.joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(palette.container),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            MiuixText(
                text = entry.name,
                style = MiuixTheme.textStyles.headline2,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onBackground,
                maxLines = if (hideOverflow) 1 else Int.MAX_VALUE,
                overflow = overflow,
            )
            if (secondary.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                MiuixText(
                    text = secondary,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = if (hideOverflow) 1 else Int.MAX_VALUE,
                    overflow = overflow,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            MiuixText(
                text = entry.time.substringBefore('~').ifBlank { entry.periods },
                style = MiuixTheme.textStyles.subtitle,
                color = MiuixTheme.colorScheme.onBackground,
            )
            if (entry.periods.isNotBlank()) {
                MiuixText(
                    text = stringResource(R.string.detail_periods, entry.periods),
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun MiuixElectricitySection(
    state: AppState,
    refreshResult: ActionFeedback?,
    onRefresh: () -> Unit,
) {
    val report = state.electricity
    val unit = report?.status?.unit?.ifBlank { "度" } ?: "度"
    val semantic = LocalAppSemanticColors.current

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                SmallTitle(text = stringResource(R.string.section_electricity))
            }
            MoreRefreshIconButton(
                loading = state.electricityLoading,
                result = refreshResult,
                contentDescription = stringResource(R.string.action_refresh),
                onClick = onRefresh,
            )
        }

        MiuixCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 12.dp),
            insideMargin = PaddingValues(16.dp),
        ) {
            when {
                state.electricityLoading && report == null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        StyleLoadingIndicator(size = 32.dp)
                    }
                }

                report == null -> {
                    MiuixText(
                        text = stringResource(R.string.electricity_not_queried),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                }

                else -> {
                    val status = report.status
                    val usage = report.usage
                    val balanceOnly = isElectricityBalanceOnly(report)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        AnimatedContent(
                            targetState = formatNumber(status.balance),
                            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(140)) },
                            label = "miuixBalanceChange",
                        ) { balance ->
                            MiuixText(
                                text = balance,
                                style = MiuixTheme.textStyles.title1,
                                fontWeight = FontWeight.Bold,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        MiuixText(
                            text = unit,
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(bottom = 5.dp),
                        )
                        if (balanceOnly && status.meterStatus.isNotBlank()) {
                            Spacer(Modifier.weight(1f))
                            Box(
                                modifier = Modifier
                                    .padding(bottom = 4.dp)
                                    .squircleBackground(
                                        color = MiuixTheme.colorScheme.secondaryContainer,
                                        cornerRadius = 8.dp,
                                    )
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                MiuixText(
                                    text = status.meterStatus,
                                    style = MiuixTheme.textStyles.footnote2,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }

                    // 1–6 / 11 栋写「数据截至」（电表约 1 天延迟）；7–10 栋写「查询于」（实时查询，无延迟）。
                    if (status.collectedAt.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        val pillBg = if (balanceOnly) {
                            MiuixTheme.colorScheme.secondaryContainer
                        } else {
                            semantic.warningContainer
                        }
                        val pillFg = if (balanceOnly) {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        } else {
                            semantic.onWarningContainer
                        }
                        Row(
                            modifier = Modifier
                                .squircleBackground(color = pillBg, cornerRadius = 8.dp)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MiuixIcon(
                                imageVector = TabIcons.Clock,
                                contentDescription = null,
                                tint = pillFg,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            MiuixText(
                                text = stringResource(
                                    if (balanceOnly) R.string.data_queried_at else R.string.data_collected_at,
                                    shortStamp(status.collectedAt),
                                ),
                                style = MiuixTheme.textStyles.footnote2,
                                fontWeight = FontWeight.SemiBold,
                                color = pillFg,
                            )
                        }
                    }

                    if (!balanceOnly && usage != null) {
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MiuixMetricTile(
                                label = stringResource(R.string.metric_estimated_days),
                                value = status.estimatedDays?.let { stringResource(R.string.days_value, it) }
                                    ?: stringResource(R.string.value_unknown),
                                modifier = Modifier.weight(1f),
                            )
                            MiuixMetricTile(
                                label = stringResource(R.string.metric_month_usage),
                                value = stringResource(R.string.usage_value, formatNumber(usage.monthUse), unit),
                                modifier = Modifier.weight(1f),
                            )
                        }

                        if (status.todayUse != null) {
                            Spacer(Modifier.height(10.dp))
                            MiuixText(
                                text = stringResource(
                                    R.string.electricity_today_value,
                                    formatNumber(status.todayUse),
                                    unit,
                                ),
                                style = MiuixTheme.textStyles.footnote1,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onBackground,
                            )
                        }

                        if (status.dailyAvg != null) {
                            Spacer(Modifier.height(if (status.todayUse != null) 2.dp else 10.dp))
                            MiuixText(
                                text = stringResource(R.string.daily_avg, formatNumber(status.dailyAvg), unit),
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }

                        if (usage.dataUntil.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            MiuixText(
                                text = stringResource(R.string.usage_until, usage.dataUntil),
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }

                        val sparkDays = remember(usage.days, status.todayUse, status.collectedAt) {
                            appendTodayUsage(usage.days, status.todayUse, status.collectedAt)
                        }
                        val sparkTodayIndex = if (sparkDays.size > usage.days.size) sparkDays.lastIndex else -1
                        if (sparkDays.isNotEmpty()) {
                            Spacer(Modifier.height(14.dp))
                            UsageSparkline(
                                days = sparkDays,
                                barColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.42f),
                                todayIndex = sparkTodayIndex,
                                todayDotColor = MiuixTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiuixMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .squircleBackground(
                color = MiuixTheme.colorScheme.secondaryContainer,
                cornerRadius = 12.dp,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        MiuixText(
            text = value,
            style = MiuixTheme.textStyles.headline2,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        MiuixText(
            text = label,
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MiuixCampusSection(
    state: AppState,
    refreshResult: ActionFeedback?,
    onRefresh: () -> Unit,
    onAction: (CampusAction) -> Unit,
) {
    val campus = state.campus
    val semantic = LocalAppSemanticColors.current
    var showDetails by remember { mutableStateOf(false) }

    val (statusIcon, badgeBg, badgeFg) = when (campus?.state) {
        CampusState.ONLINE -> Triple(TabIcons.Campus, semantic.successContainer, semantic.onSuccessContainer)
        CampusState.UNAUTH -> Triple(TabIcons.PlugConnected, semantic.warningContainer, semantic.onWarningContainer)
        else -> Triple(TabIcons.Campus, semantic.neutralContainer, semantic.onNeutralContainer)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                SmallTitle(text = stringResource(R.string.section_campusnet))
            }
            MoreRefreshIconButton(
                loading = state.campusLoading,
                result = refreshResult,
                contentDescription = stringResource(R.string.action_probe),
                onClick = onRefresh,
            )
        }

        MiuixCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 12.dp),
            insideMargin = PaddingValues(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .squircleBackground(color = badgeBg, cornerRadius = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    MiuixIcon(
                        imageVector = statusIcon,
                        contentDescription = null,
                        tint = badgeFg,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Crossfade(
                            targetState = campus?.state,
                            animationSpec = tween(220),
                            label = "miuixCampusState",
                        ) { target ->
                            Box(
                                modifier = Modifier
                                    .squircleBackground(color = badgeBg, cornerRadius = 8.dp)
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                MiuixText(
                                    text = target?.let { campusStateLabel(it) }
                                        ?: stringResource(R.string.loading),
                                    style = MiuixTheme.textStyles.footnote1,
                                    fontWeight = FontWeight.SemiBold,
                                    color = badgeFg,
                                )
                            }
                        }
                    }
                    if (campus?.checkedAt?.isNotBlank() == true) {
                        Spacer(Modifier.height(4.dp))
                        MiuixText(
                            text = stringResource(R.string.campus_probed_at, shortStamp(campus.checkedAt)),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }

            // offline 是正常状态而非认证失败：蜂窝数据下必然 offline，要给出说明而不是报错。
            if (campus?.state == CampusState.OFFLINE) {
                Spacer(Modifier.height(10.dp))
                MiuixText(
                    text = stringResource(
                        if (state.campusSkipped) R.string.campusnet_wifi_only_hint
                        else R.string.campusnet_offline_hint,
                    ),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }

            val hasDetails = campus != null && (
                campus.brasName.isNotBlank() ||
                    campus.brasAddress.isNotBlank() ||
                    campus.vlan.isNotBlank() ||
                    campus.deviceIp.isNotBlank() ||
                    campus.mac.isNotBlank()
                )
            if (hasDetails) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .squircleClip(10.dp)
                        .clickable { showDetails = !showDetails }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MiuixText(
                        text = stringResource(R.string.campus_access_details),
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.weight(1f),
                    )
                    val rotation by animateFloatAsState(
                        targetValue = if (showDetails) 180f else 0f,
                        label = "miuixDetailsChevron",
                    )
                    MiuixIcon(
                        imageVector = TabIcons.ChevronDown,
                        contentDescription = if (showDetails) {
                            stringResource(R.string.action_collapse)
                        } else {
                            stringResource(R.string.action_expand)
                        },
                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer { rotationZ = rotation },
                    )
                }
                AnimatedVisibility(visible = showDetails) {
                    val details = listOf(
                        stringResource(R.string.campus_bras_name) to campus.brasName,
                        stringResource(R.string.campus_bras_address) to campus.brasAddress,
                        stringResource(R.string.campus_vlan) to campus.vlan,
                        stringResource(R.string.campus_device_ip) to campus.deviceIp,
                        stringResource(R.string.campus_mac) to campus.mac,
                    ).filter { it.second.isNotBlank() }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                    ) {
                        details.forEach { (label, value) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                            ) {
                                MiuixText(
                                    text = label,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.width(96.dp),
                                )
                                MiuixText(
                                    text = value,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onBackground,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            // 等宽 Miuix TextButton 行：仅推荐动作使用 textButtonColorsPrimary，其余用默认次要样式。
            val enabled = state.campusActionsEnabled && state.campusActing == null
            val loginLabel = stringResource(R.string.action_login)
            val reloginLabel = stringResource(R.string.action_relogin)
            val logoutLabel = stringResource(R.string.action_logout)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MiuixTextButton(
                    text = if (state.campusActing == CampusAction.LOGIN) "$loginLabel…" else loginLabel,
                    onClick = { onAction(CampusAction.LOGIN) },
                    enabled = enabled && campus?.state == CampusState.UNAUTH,
                    colors = if (campus?.state == CampusState.UNAUTH) {
                        MiuixButtonDefaults.textButtonColorsPrimary()
                    } else {
                        MiuixButtonDefaults.textButtonColors()
                    },
                    insideMargin = PaddingValues(horizontal = 8.dp, vertical = 11.dp),
                    textStyle = MiuixTheme.textStyles.subtitle,
                    modifier = Modifier.weight(1f),
                )
                MiuixTextButton(
                    text = if (state.campusActing == CampusAction.RELOGIN) "$reloginLabel…" else reloginLabel,
                    onClick = { onAction(CampusAction.RELOGIN) },
                    enabled = enabled,
                    colors = MiuixButtonDefaults.textButtonColors(),
                    insideMargin = PaddingValues(horizontal = 8.dp, vertical = 11.dp),
                    textStyle = MiuixTheme.textStyles.subtitle,
                    modifier = Modifier.weight(1f),
                )
                MiuixTextButton(
                    text = if (state.campusActing == CampusAction.LOGOUT) "$logoutLabel…" else logoutLabel,
                    onClick = { onAction(CampusAction.LOGOUT) },
                    enabled = enabled && campus?.state == CampusState.ONLINE,
                    colors = if (campus?.state == CampusState.ONLINE) {
                        MiuixButtonDefaults.textButtonColorsPrimary()
                    } else {
                        MiuixButtonDefaults.textButtonColors()
                    },
                    insideMargin = PaddingValues(horizontal = 8.dp, vertical = 11.dp),
                    textStyle = MiuixTheme.textStyles.subtitle,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// MD3 Expressive 速览核心门面
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MoreScreenM3E(
    state: AppState,
    viewModel: AppViewModel,
    listState: LazyListState,
    bottomContentPadding: Dp,
    onGoSettings: () -> Unit,
    onCourseClick: (DaySchedule, Entry) -> Unit,
    activeOverlay: ActiveMoreOverlay?,
    cachedCourseDetail: MoreCourseTarget?,
    onOpenPinWidget: () -> Unit,
    onOpenCampusDetails: () -> Unit,
    onConfirmPinWidget: (TimetableWidgetStyle) -> Unit,
    onGoHomeForManualPin: () -> Unit,
    onDismissOverlay: () -> Unit,
    onClearCourseDetail: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val missingEducation = state.credentials.studentId.isBlank()
    val missingElectricity = !state.credentials.hasCompleteElectricityConfig
    val missingCredentials = missingEducation || missingElectricity

    // 若接入详情弹层打开期间校园网切回离线或详情变空，主动收起弹层避免空壳残留。
    LaunchedEffect(activeOverlay, state.campus) {
        if (activeOverlay is ActiveMoreOverlay.CampusAccessDetails && !hasCampusAccessDetails(state.campus)) {
            onDismissOverlay()
        }
    }

    M3Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.tab_more),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        val listContentPadding = rememberDynamicContentPadding(
            innerPadding = innerPadding,
            extraBottom = bottomContentPadding,
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = KitMaxContentWidth)
                    .styleVerticalScrollBar(scrollState = listState, trackPadding = listContentPadding)
                    .consumeWindowInsets(innerPadding),
                contentPadding = listContentPadding,
            ) {
                if (missingCredentials) {
                    item(key = "m3e_setup_missing", contentType = "setup") {
                        M3ESetupSection(
                            missingEducation = missingEducation,
                            missingElectricity = missingElectricity,
                            isQydkcz = state.credentials.isQydkcz,
                            onGoSettings = onGoSettings,
                        )
                    }
                }

                item(key = "m3e_today_section", contentType = "today") {
                    M3ETodaySection(
                        state = state,
                        refreshResult = viewModel.timetableFeedback.result,
                        onOpenPinWidget = onOpenPinWidget,
                        onRefresh = { viewModel.refreshWeek() },
                        onCourseClick = onCourseClick,
                    )
                }

                item(key = "m3e_electricity_section", contentType = "electricity") {
                    M3EElectricitySection(
                        state = state,
                        refreshResult = viewModel.electricityFeedback.result,
                        onRefresh = { viewModel.refreshElectricity() },
                    )
                }

                item(key = "m3e_campus_section", contentType = "campus") {
                    M3ECampusSection(
                        state = state,
                        refreshResult = viewModel.campusFeedback.result,
                        onRefresh = { viewModel.refreshCampusStatus() },
                        onAction = { action -> viewModel.campusAction(action) },
                        onOpenAccessDetails = onOpenCampusDetails,
                    )
                }
            }
        }
    }

    val activeCourse = (activeOverlay as? ActiveMoreOverlay.CourseDetail)?.target ?: cachedCourseDetail
    if (activeOverlay is ActiveMoreOverlay.CourseDetail && activeCourse != null) {
        M3EMoreCourseDetailSheet(
            target = activeCourse,
            onDismiss = {
                onDismissOverlay()
                onClearCourseDetail()
            },
        )
    }
    val campusForSheet = state.campus
    if (activeOverlay is ActiveMoreOverlay.CampusAccessDetails &&
        campusForSheet != null &&
        hasCampusAccessDetails(campusForSheet)
    ) {
        M3ECampusAccessDetailsSheet(
            campus = campusForSheet,
            onDismiss = onDismissOverlay,
            onShowMessage = onShowMessage,
        )
    }
    if (activeOverlay is ActiveMoreOverlay.PinWidget) {
        M3EWidgetPinSheet(
            onDismiss = onDismissOverlay,
            onConfirm = onConfirmPinWidget,
        )
    }
    if (activeOverlay is ActiveMoreOverlay.ManualPinGuide) {
        M3EWidgetManualGuideSheet(
            onDismiss = onDismissOverlay,
            onGoHome = onGoHomeForManualPin,
        )
    }
}

@Composable
private fun M3ESetupSection(
    missingEducation: Boolean,
    missingElectricity: Boolean,
    isQydkcz: Boolean,
    onGoSettings: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        StyleSectionHeader(title = stringResource(R.string.setup_missing_title))
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = when {
                        missingEducation && missingElectricity -> stringResource(R.string.setup_missing_body)
                        missingEducation -> stringResource(R.string.setup_missing_education)
                        isQydkcz -> stringResource(R.string.setup_missing_electricity_qydkcz)
                        else -> stringResource(R.string.setup_missing_electricity)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Spacer(Modifier.height(12.dp))
                StyleButton(
                    text = stringResource(R.string.setup_missing_action),
                    onClick = onGoSettings,
                    variant = StyleButtonVariant.PRIMARY,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun M3ETodaySection(
    state: AppState,
    refreshResult: ActionFeedback?,
    onOpenPinWidget: () -> Unit,
    onRefresh: () -> Unit,
    onCourseClick: (DaySchedule, Entry) -> Unit,
) {
    val day = state.todayDay
    Column(modifier = Modifier.fillMaxWidth()) {
        StyleSectionHeader(
            title = stringResource(R.string.section_today),
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenPinWidget,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = TabIcons.LayoutGridAdd,
                            contentDescription = stringResource(R.string.widget_add_to_home),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    MoreRefreshIconButton(
                        loading = state.weekLoading || state.timetableSyncing,
                        result = refreshResult,
                        contentDescription = stringResource(R.string.action_refresh),
                        onClick = onRefresh,
                    )
                }
            },
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp),
        ) {
            when {
                day == null -> {
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = state.timetableError ?: stringResource(R.string.loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                        )
                    }
                }

                !day.inSemester -> {
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.timetable_not_in_semester),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 22.dp),
                        )
                    }
                }

                day.entries.isEmpty() -> {
                    val emptyShape = MaterialShapes.Sunny.toShape()
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(emptyShape)
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = TabIcons.Timetable,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.timetable_no_class),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }

                else -> {
                    // 今日课表使用 28dp 外角 / 8dp 内角 / 2dp 官方窄缝分组卡片，每节课可独立点击查看详情。
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(KitM3EGroupMetrics.SegmentedGap),
                    ) {
                        day.entries.forEachIndexed { index, entry ->
                            val palette = coursePalette(entry.name)
                            val shownLocation = entry.displayLocation(
                                state.optimizeLocationDisplay,
                                state.prefixLocationAt,
                            )
                            val overflow = if (state.hideTimetableOverflow) {
                                TextOverflow.Ellipsis
                            } else {
                                TextOverflow.Clip
                            }
                            val secondary = listOf(shownLocation, entry.teacher)
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")

                            StyleGroupItem(
                                position = groupPositionFor(index, day.entries.size),
                                outerCorner = KitM3EGroupMetrics.OuterCorner,
                                onClick = { onCourseClick(day, entry) },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .height(34.dp)
                                            .clip(CircleShape)
                                            .background(palette.container),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.name,
                                            style = MaterialTheme.typography.titleSmallEmphasized,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = if (state.hideTimetableOverflow) 1 else Int.MAX_VALUE,
                                            overflow = overflow,
                                        )
                                        if (secondary.isNotBlank()) {
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = secondary,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = if (state.hideTimetableOverflow) 1 else Int.MAX_VALUE,
                                                overflow = overflow,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = entry.time.substringBefore('~').ifBlank { entry.periods },
                                            style = MaterialTheme.typography.labelLargeEmphasized,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        if (entry.periods.isNotBlank()) {
                                            Text(
                                                text = stringResource(R.string.detail_periods, entry.periods),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun M3EElectricitySection(
    state: AppState,
    refreshResult: ActionFeedback?,
    onRefresh: () -> Unit,
) {
    val report = state.electricity
    val unit = report?.status?.unit?.ifBlank { "度" } ?: "度"
    val animated = animationsEnabled()
    val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val spatialSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()

    Column(modifier = Modifier.fillMaxWidth()) {
        StyleSectionHeader(
            title = stringResource(R.string.section_electricity),
            trailing = {
                MoreRefreshIconButton(
                    loading = state.electricityLoading,
                    result = refreshResult,
                    contentDescription = stringResource(R.string.action_refresh),
                    onClick = onRefresh,
                )
            },
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp),
        ) {
            when {
                state.electricityLoading && report == null -> {
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            StyleLoadingIndicator(size = 36.dp)
                        }
                    }
                }

                report == null -> {
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.electricity_not_queried),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                        )
                    }
                }

                else -> {
                    val status = report.status
                    val usage = report.usage
                    val balanceOnly = isElectricityBalanceOnly(report)
                    val outerCorner = KitM3EGroupMetrics.OuterCorner
                    val innerCorner = KitM3EGroupMetrics.InnerCorner
                    val boltShape = MaterialShapes.Cookie9Sided.toShape()

                    // 刷新成功或余额变化时触发一次轻快弹簧回弹，强化 M3E 表现性反馈。
                    var badgePulse by remember { mutableStateOf(false) }
                    LaunchedEffect(status.balance, refreshResult) {
                        if (animated && refreshResult == ActionFeedback.SUCCESS) {
                            badgePulse = true
                            delay(140)
                            badgePulse = false
                        }
                    }
                    val badgeScale by animateFloatAsState(
                        targetValue = if (badgePulse) 1.12f else 1f,
                        animationSpec = spatialSpec,
                        label = "m3eBoltBadgeScale",
                    )

                    if (balanceOnly || usage == null) {
                        // 7–10 栋（qydkcz）降级单卡：仅展示剩余电量、可选电表状态与「查询于 <时间>」，隐藏用量与趋势图。
                        Surface(
                            shape = RoundedCornerShape(outerCorner),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 16.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(R.string.metric_remaining_electricity),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (status.meterStatus.isNotBlank()) {
                                        Spacer(Modifier.width(8.dp))
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        ) {
                                            Text(
                                                text = status.meterStatus,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .graphicsLayer {
                                                scaleX = badgeScale
                                                scaleY = badgeScale
                                            }
                                            .clip(boltShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = TabIcons.Bolt,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }

                                Spacer(Modifier.height(4.dp))

                                Row(
                                    verticalAlignment = Alignment.Bottom,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    AnimatedContent(
                                        targetState = formatNumber(status.balance),
                                        transitionSpec = {
                                            if (animated) {
                                                fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec)
                                            } else {
                                                EnterTransition.None togetherWith ExitTransition.None
                                            }
                                        },
                                        label = "m3eQydkczBalanceChange",
                                    ) { balance ->
                                        Text(
                                            text = balance,
                                            style = MaterialTheme.typography.headlineLargeEmphasized.copy(
                                                fontSize = 32.sp,
                                                lineHeight = 38.sp,
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = unit,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        modifier = Modifier.padding(bottom = 4.dp),
                                    )
                                }

                                if (status.collectedAt.isNotBlank()) {
                                    Spacer(Modifier.height(10.dp))
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = TabIcons.Clock,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(11.dp),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = stringResource(
                                                    R.string.data_queried_at,
                                                    shortStamp(status.collectedAt),
                                                ),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 11.sp,
                                                    lineHeight = 14.sp,
                                                    fontFeatureSettings = "tnum",
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        val chartWindow = remember(usage.days, status.todayUse, status.collectedAt) {
                            buildElectricityChartWindow(
                                days = usage.days,
                                maxDays = ELECTRICITY_CHART_WINDOW_DAYS,
                                todayUse = status.todayUse,
                                collectedAt = status.collectedAt,
                            )
                        }
                        val hasBars = chartWindow.days.isNotEmpty()

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(MoreM3EBentoGap),
                        ) {
                            // 上半区：紧凑非对称 1 + 2 Bento 拼块（左主角剩余电量，右叠放可用天数与本月已用）。
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(MoreM3EBentoGap),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(
                                        topStart = outerCorner,
                                        topEnd = innerCorner,
                                        bottomEnd = innerCorner,
                                        bottomStart = if (hasBars) innerCorner else outerCorner,
                                    ),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .weight(1.5f)
                                        .fillMaxHeight(),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.metric_remaining_electricity),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(42.dp)
                                                    .graphicsLayer {
                                                        scaleX = badgeScale
                                                        scaleY = badgeScale
                                                    }
                                                    .clip(boltShape)
                                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = TabIcons.Bolt,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            }
                                        }

                                        Spacer(Modifier.height(2.dp))

                                        Row(
                                            verticalAlignment = Alignment.Bottom,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            AnimatedContent(
                                                targetState = formatNumber(status.balance),
                                                transitionSpec = {
                                                    if (animated) {
                                                        fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec)
                                                    } else {
                                                        EnterTransition.None togetherWith ExitTransition.None
                                                    }
                                                },
                                                label = "m3eBalanceChange",
                                            ) { balance ->
                                                Text(
                                                    text = balance,
                                                    style = MaterialTheme.typography.headlineLargeEmphasized.copy(
                                                        fontSize = 30.sp,
                                                        lineHeight = 35.sp,
                                                        fontFeatureSettings = "tnum",
                                                    ),
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = unit,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                modifier = Modifier.padding(bottom = 4.dp),
                                            )
                                        }

                                        // 「数据截至」必须保留：电表约有 1 天延迟，不能当实时值（docs/privacy.md §5）。
                                        if (status.collectedAt.isNotBlank()) {
                                            Spacer(Modifier.height(8.dp))
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Icon(
                                                        imageVector = TabIcons.Clock,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(11.dp),
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(
                                                        text = stringResource(
                                                            R.string.data_collected_at,
                                                            shortStamp(status.collectedAt),
                                                        ),
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontSize = 11.sp,
                                                            lineHeight = 14.sp,
                                                            fontFeatureSettings = "tnum",
                                                        ),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                    verticalArrangement = Arrangement.spacedBy(MoreM3EBentoGap),
                                ) {
                                    M3EBentoMetricTile(
                                        label = stringResource(R.string.metric_estimated_days),
                                        value = status.estimatedDays?.toString()
                                            ?: stringResource(R.string.value_unknown),
                                        unit = if (status.estimatedDays != null) stringResource(R.string.unit_day) else "",
                                        mutedValue = status.estimatedDays == null,
                                        shape = RoundedCornerShape(
                                            topStart = innerCorner,
                                            topEnd = outerCorner,
                                            bottomEnd = innerCorner,
                                            bottomStart = innerCorner,
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f),
                                    )
                                    M3EBentoMetricTile(
                                        label = stringResource(R.string.metric_month_usage),
                                        value = formatNumber(usage.monthUse),
                                        unit = unit,
                                        mutedValue = false,
                                        shape = RoundedCornerShape(
                                            topStart = innerCorner,
                                            topEnd = innerCorner,
                                            bottomEnd = if (hasBars) innerCorner else outerCorner,
                                            bottomStart = innerCorner,
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f),
                                    )
                                }
                            }

                            // 下半区：最近 14 天每日用电胶囊柱状图（默认选中最新一天，底部药丸展示日期与用量）。
                            if (hasBars) {
                                M3EElectricityTrendTile(
                                    chartWindow = chartWindow,
                                    dailyAvg = status.dailyAvg,
                                    dataUntil = usage.dataUntil,
                                    unit = unit,
                                    shape = RoundedCornerShape(
                                        topStart = innerCorner,
                                        topEnd = innerCorner,
                                        bottomEnd = outerCorner,
                                        bottomStart = outerCorner,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun M3EBentoMetricTile(
    label: String,
    value: String,
    unit: String,
    mutedValue: Boolean,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = value,
                    style = if (mutedValue) {
                        MaterialTheme.typography.titleSmallEmphasized
                    } else {
                        MaterialTheme.typography.titleMediumEmphasized.copy(
                            fontSize = 19.sp,
                            lineHeight = 23.sp,
                            fontFeatureSettings = "tnum",
                        )
                    },
                    color = if (mutedValue) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                if (unit.isNotBlank()) {
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun M3EElectricityTrendTile(
    chartWindow: ElectricityChartWindow,
    dailyAvg: Double?,
    dataUntil: String,
    unit: String,
    shape: RoundedCornerShape,
) {
    val animated = animationsEnabled()
    val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val haptic = LocalHapticFeedback.current
    var selectedIndex by remember(chartWindow.days) {
        mutableStateOf(chartWindow.defaultSelectedIndex)
    }

    val safeIndex = selectedIndex.coerceIn(0, (chartWindow.days.size - 1).coerceAtLeast(0))
    val selectedDay = chartWindow.days.getOrNull(safeIndex)

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = dailyAvg?.let {
                        stringResource(R.string.daily_avg, formatNumber(it), unit)
                    } ?: stringResource(R.string.electricity_recent_usage),
                    style = MaterialTheme.typography.titleSmallEmphasized.copy(
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (dataUntil.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.usage_until, shortMonthDay(dataUntil)),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            M3EElectricityBarChart(
                chartWindow = chartWindow,
                selectedIndex = safeIndex,
                onSelectIndex = { nextIndex ->
                    if (nextIndex != safeIndex) {
                        selectedIndex = nextIndex
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                },
            )

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = shortMonthDay(chartWindow.days.first().date),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selectedDay != null) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            AnimatedContent(
                                targetState = selectedDay,
                                transitionSpec = {
                                    if (animated) {
                                        fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec)
                                    } else {
                                        EnterTransition.None togetherWith ExitTransition.None
                                    }
                                },
                                label = "m3eSelectedBarDay",
                            ) { current ->
                                Text(
                                    text = stringResource(
                                        R.string.electricity_chart_selected,
                                        if (chartWindow.todayIndex == safeIndex) {
                                            stringResource(R.string.electricity_today_label)
                                        } else {
                                            shortMonthDay(current.date)
                                        },
                                        formatNumber(current.use),
                                        unit,
                                    ),
                                    style = MaterialTheme.typography.labelMediumEmphasized.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
                if (chartWindow.days.size > 1) {
                    Text(
                        text = shortMonthDay(chartWindow.days.last().date),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * MD3 Expressive 胶囊柱状图（最近 14 天）：
 * 全圆胶囊柱体 + 默认选中最新一天 + 顶部圆点指示 + 点击/横向划选查看单日用量。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun M3EElectricityBarChart(
    chartWindow: ElectricityChartWindow,
    selectedIndex: Int,
    onSelectIndex: (index: Int) -> Unit,
) {
    val days = chartWindow.days
    if (days.isEmpty()) return

    val animated = animationsEnabled()
    val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val density = LocalDensity.current
    val gapPx = with(density) { 6.dp.toPx() }
    val maxBarWidthPx = with(density) { 20.dp.toPx() }
    val dotSlotPx = with(density) { 8.dp.toPx() }
    val dotRadiusPx = with(density) { 2.dp.toPx() }

    val primaryColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val todayDotColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
    val chartDescription = stringResource(R.string.electricity_chart_a11y, days.size)

    var target by remember(days) { mutableStateOf(if (animated) 0f else 1f) }
    LaunchedEffect(days, animated) { target = 1f }
    val progress by animateFloatAsState(
        targetValue = target,
        animationSpec = if (animated) spatialSpec else tween(0),
        label = "m3eElectricityBars",
    )

    val latestOnSelect by rememberUpdatedState(onSelectIndex)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .semantics { contentDescription = chartDescription }
            .pointerInput(days, gapPx, maxBarWidthPx) {
                detectTapGestures { offset ->
                    val geometry = computeElectricityBarGeometry(
                        totalWidth = size.width.toFloat(),
                        count = days.size,
                        gap = gapPx,
                        maxBarWidth = maxBarWidthPx,
                    )
                    val hit = hitTestElectricityBarIndex(offset.x, days.size, geometry)
                    if (hit >= 0) latestOnSelect(hit)
                }
            }
            .pointerInput(days, gapPx, maxBarWidthPx) {
                detectHorizontalDragGestures { change, _ ->
                    val geometry = computeElectricityBarGeometry(
                        totalWidth = size.width.toFloat(),
                        count = days.size,
                        gap = gapPx,
                        maxBarWidth = maxBarWidthPx,
                    )
                    val hit = hitTestElectricityBarIndex(change.position.x, days.size, geometry)
                    if (hit >= 0) latestOnSelect(hit)
                }
            },
    ) {
        val geometry = computeElectricityBarGeometry(
            totalWidth = size.width,
            count = days.size,
            gap = gapPx,
            maxBarWidth = maxBarWidthPx,
        )
        if (geometry.barWidth <= 0f) return@Canvas

        val barAreaHeight = (size.height - dotSlotPx).coerceAtLeast(geometry.barWidth)
        val radius = CornerRadius(geometry.barWidth / 2f, geometry.barWidth / 2f)
        val animScale = progress.coerceAtLeast(0f)

        days.forEachIndexed { index, item ->
            val ratio = electricityBarRatio(item.use, chartWindow.maxUse)
            val rawHeight = if (ratio > 0f) {
                barAreaHeight * ratio * animScale
            } else {
                geometry.barWidth * animScale
            }
            val barHeight = rawHeight.coerceIn(
                minimumValue = (geometry.barWidth * animScale).coerceAtMost(barAreaHeight),
                maximumValue = barAreaHeight,
            )
            if (barHeight <= 0f) return@forEachIndexed

            val left = geometry.startOffset + index * (geometry.barWidth + geometry.gap)
            val top = size.height - barHeight
            val isSelected = index == selectedIndex
            drawRoundRect(
                color = if (isSelected) primaryColor else inactiveColor,
                topLeft = Offset(left, top),
                size = Size(geometry.barWidth, barHeight),
                cornerRadius = radius,
            )

            // 选中柱顶部绘制指示圆点；今日柱未选中时也保留圆点标记，柱体样式与历史保持一致。
            val isToday = index == chartWindow.todayIndex
            if (isSelected || isToday) {
                val dotCenterY = (top - dotRadiusPx * 2.2f).coerceAtLeast(dotRadiusPx)
                drawCircle(
                    color = if (isSelected) primaryColor else todayDotColor,
                    radius = dotRadiusPx,
                    center = Offset(left + geometry.barWidth / 2f, dotCenterY),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun M3ECampusSection(
    state: AppState,
    refreshResult: ActionFeedback?,
    onRefresh: () -> Unit,
    onAction: (CampusAction) -> Unit,
    onOpenAccessDetails: () -> Unit,
) {
    val campus = state.campus
    val semantic = LocalAppSemanticColors.current
    val animated = animationsEnabled()
    val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val colorEffectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    val cornerSpec = MaterialTheme.motionScheme.fastSpatialSpec<Dp>()
    val outerCorner = KitM3EGroupMetrics.OuterCorner
    val innerCorner = KitM3EGroupMetrics.InnerCorner

    // 三态异形底托：在线 MaterialShapes.Sunny / 未认证 MaterialShapes.Diamond / 离线 CircleShape。
    val statusShape = when (campus?.state) {
        CampusState.ONLINE -> MaterialShapes.Sunny.toShape()
        CampusState.UNAUTH -> MaterialShapes.Diamond.toShape()
        else -> CircleShape
    }
    val (statusIcon, badgeBg, badgeFg) = when (campus?.state) {
        CampusState.ONLINE -> Triple(TabIcons.Campus, semantic.successContainer, semantic.onSuccessContainer)
        CampusState.UNAUTH -> Triple(TabIcons.PlugConnected, semantic.warningContainer, semantic.onWarningContainer)
        else -> Triple(TabIcons.Campus, semantic.neutralContainer, semantic.onNeutralContainer)
    }
    val statusTextColor = when (campus?.state) {
        CampusState.ONLINE -> semantic.success
        CampusState.UNAUTH -> semantic.warning
        else -> semantic.neutral
    }

    val showActions = shouldShowCampusActionRow(campus?.state, state.campusSkipped)
    val statusBottomCorner by animateDpAsState(
        targetValue = if (showActions) innerCorner else outerCorner,
        animationSpec = if (animated) cornerSpec else tween(0),
        label = "m3eCampusStatusBottomCorner",
    )

    val actionsEnabled = state.campusActionsEnabled && state.campusActing == null
    val primaryAction = resolveCampusPrimaryAction(campus?.state)
    val primaryEnabled = actionsEnabled &&
        (campus?.state == CampusState.ONLINE || campus?.state == CampusState.UNAUTH)
    val primaryLoading = state.campusActing == primaryAction
    val reloginLoading = state.campusActing == CampusAction.RELOGIN
    val hasDetails = hasCampusAccessDetails(campus)

    val primaryTargetBg = when {
        !(primaryEnabled || primaryLoading) -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)
        primaryAction == CampusAction.LOGOUT -> semantic.errorContainer
        else -> MaterialTheme.colorScheme.primary
    }
    val primaryTargetFg = when {
        !(primaryEnabled || primaryLoading) -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        primaryAction == CampusAction.LOGOUT -> semantic.onErrorContainer
        else -> MaterialTheme.colorScheme.onPrimary
    }
    val reloginTargetBg = if (actionsEnabled || reloginLoading) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)
    }
    val reloginTargetFg = if (actionsEnabled || reloginLoading) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }

    val primaryBg by animateColorAsState(
        targetValue = primaryTargetBg,
        animationSpec = if (animated) colorEffectsSpec else tween(0),
        label = "m3eCampusPrimaryBg",
    )
    val primaryFg by animateColorAsState(
        targetValue = primaryTargetFg,
        animationSpec = if (animated) colorEffectsSpec else tween(0),
        label = "m3eCampusPrimaryFg",
    )
    val reloginBg by animateColorAsState(
        targetValue = reloginTargetBg,
        animationSpec = if (animated) colorEffectsSpec else tween(0),
        label = "m3eCampusReloginBg",
    )
    val reloginFg by animateColorAsState(
        targetValue = reloginTargetFg,
        animationSpec = if (animated) colorEffectsSpec else tween(0),
        label = "m3eCampusReloginFg",
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        StyleSectionHeader(
            title = stringResource(R.string.section_campusnet),
            trailing = {
                MoreRefreshIconButton(
                    loading = state.campusLoading,
                    result = refreshResult,
                    contentDescription = stringResource(R.string.action_probe),
                    onClick = onRefresh,
                )
            },
        )

        // 上下窄缝 Bento：上块全宽状态 + 右侧接入详情弹层入口；下块仅在线/未认证时展示紧凑双按钮（离线隐藏）。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(MoreM3EBentoGap),
        ) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = outerCorner,
                    topEnd = outerCorner,
                    bottomEnd = statusBottomCorner,
                    bottomStart = statusBottomCorner,
                ),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(statusShape)
                                .background(badgeBg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = statusIcon,
                                contentDescription = null,
                                tint = badgeFg,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Crossfade(
                                targetState = campus?.state,
                                animationSpec = if (animated) effectsSpec else tween(0),
                                label = "m3eCampusState",
                            ) { target ->
                                Text(
                                    text = target?.let { campusStateLabel(it) }
                                        ?: stringResource(R.string.loading),
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    color = statusTextColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (campus?.checkedAt?.isNotBlank() == true) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.campus_probed_at, shortStamp(campus.checkedAt)),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (hasDetails && campus?.state != CampusState.OFFLINE) {
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                onClick = onOpenAccessDetails,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.heightIn(min = 34.dp),
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.campus_access_details_short),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    if (campus?.state == CampusState.OFFLINE) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = stringResource(
                                if (state.campusSkipped) R.string.campusnet_wifi_only_hint
                                else R.string.campusnet_offline_hint,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (showActions) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MoreM3EBentoGap),
                ) {
                    M3ECampusBentoActionTile(
                        label = stringResource(
                            if (primaryAction == CampusAction.LOGOUT) R.string.action_logout else R.string.action_login,
                        ),
                        icon = if (primaryAction == CampusAction.LOGOUT) TabIcons.Logout else TabIcons.Login,
                        containerColor = primaryBg,
                        contentColor = primaryFg,
                        enabled = primaryEnabled,
                        loading = primaryLoading,
                        isLeadingSlot = true,
                        onClick = { onAction(primaryAction) },
                        modifier = Modifier
                            .weight(1.3f)
                            .height(46.dp),
                    )
                    M3ECampusBentoActionTile(
                        label = stringResource(R.string.action_relogin),
                        icon = TabIcons.Refresh,
                        containerColor = reloginBg,
                        contentColor = reloginFg,
                        enabled = actionsEnabled,
                        loading = reloginLoading,
                        isLeadingSlot = false,
                        onClick = { onAction(CampusAction.RELOGIN) },
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp),
                    )
                }
            }
        }
    }
}

/**
 * 校园网底部紧凑 Bento 动作条：带 M3E 按压圆角形变（Press Shape Morph）与语义容器色。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun M3ECampusBentoActionTile(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    enabled: Boolean,
    loading: Boolean,
    isLeadingSlot: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val animated = animationsEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val cornerSpec = MaterialTheme.motionScheme.fastSpatialSpec<Dp>()
    val outerCorner by animateDpAsState(
        targetValue = if (pressed && enabled) 14.dp else KitM3EGroupMetrics.OuterCorner,
        animationSpec = if (animated) cornerSpec else tween(0),
        label = "m3eCampusActionOuterCorner",
    )
    val innerCorner by animateDpAsState(
        targetValue = if (pressed && enabled) 12.dp else KitM3EGroupMetrics.InnerCorner,
        animationSpec = if (animated) cornerSpec else tween(0),
        label = "m3eCampusActionInnerCorner",
    )
    val tileShape = if (isLeadingSlot) {
        RoundedCornerShape(
            topStart = innerCorner,
            topEnd = innerCorner,
            bottomEnd = innerCorner,
            bottomStart = outerCorner,
        )
    } else {
        RoundedCornerShape(
            topStart = innerCorner,
            topEnd = innerCorner,
            bottomEnd = outerCorner,
            bottomStart = innerCorner,
        )
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = tileShape,
        color = containerColor,
        contentColor = contentColor,
        interactionSource = interactionSource,
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (loading) {
                    StyleLoadingIndicator(
                        inlineButton = true,
                        size = 16.dp,
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(17.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * 校园网接入详情底部弹层（MD3 Expressive）：
 * 仅展示本机非空的五项接入字段，点击条目复制到剪贴板；不渲染上游 `errorMsg`（docs/privacy.md §4）。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun M3ECampusAccessDetailsSheet(
    campus: CampusStatus,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val semantic = LocalAppSemanticColors.current
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )

    val statusShape = when (campus.state) {
        CampusState.ONLINE -> MaterialShapes.Sunny.toShape()
        CampusState.UNAUTH -> MaterialShapes.Diamond.toShape()
        CampusState.OFFLINE -> CircleShape
    }
    val (statusIcon, badgeBg, badgeFg) = when (campus.state) {
        CampusState.ONLINE -> Triple(TabIcons.Campus, semantic.successContainer, semantic.onSuccessContainer)
        CampusState.UNAUTH -> Triple(TabIcons.PlugConnected, semantic.warningContainer, semantic.onWarningContainer)
        CampusState.OFFLINE -> Triple(TabIcons.Campus, semantic.neutralContainer, semantic.onNeutralContainer)
    }

    val details = listOf(
        stringResource(R.string.campus_bras_name) to campus.brasName,
        stringResource(R.string.campus_bras_address) to campus.brasAddress,
        stringResource(R.string.campus_vlan) to campus.vlan,
        stringResource(R.string.campus_device_ip) to campus.deviceIp,
        stringResource(R.string.campus_mac) to campus.mac,
    ).filter { it.second.isNotBlank() }

    val statusSummary = buildString {
        append(campusStateLabel(campus.state))
        if (campus.checkedAt.isNotBlank()) {
            append(" · ")
            append(stringResource(R.string.campus_probed_at, shortStamp(campus.checkedAt)))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(statusShape)
                        .background(badgeBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = null,
                        tint = badgeFg,
                        modifier = Modifier.size(21.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.campus_access_details),
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = statusSummary,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.campus_access_details_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = screenHeight * 0.56f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(KitM3EGroupMetrics.SegmentedGap),
            ) {
                details.forEachIndexed { index, (label, value) ->
                    StyleGroupItem(
                        position = groupPositionFor(index, details.size),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        outerCorner = KitM3EGroupMetrics.DenseOuterCorner,
                        onClick = {
                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                            clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onShowMessage(context.getString(R.string.campus_detail_copied, label))
                        },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = value,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Icon(
                                imageVector = TabIcons.Copy,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 共享图表与刷新图标按钮
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MoreRefreshIconButton(
    loading: Boolean,
    result: ActionFeedback?,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val uiStyle = LocalUiStyle.current
    val semantic = LocalAppSemanticColors.current
    val animated = animationsEnabled()
    val visualState = when {
        loading -> MoreRefreshVisualState.Loading
        result != null -> MoreRefreshVisualState.Result(result)
        else -> MoreRefreshVisualState.Idle
    }
    val spatialSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    val slotContent: @Composable () -> Unit = {
        AnimatedContent(
            targetState = visualState,
            transitionSpec = {
                if (animated) {
                    (fadeIn(effectsSpec) + scaleIn(initialScale = 0.72f, animationSpec = spatialSpec)) togetherWith
                        (fadeOut(effectsSpec) + scaleOut(targetScale = 0.82f, animationSpec = spatialSpec))
                } else {
                    EnterTransition.None togetherWith ExitTransition.None
                }
            },
            label = "moreRefreshFeedback",
        ) { current ->
            when (current) {
                MoreRefreshVisualState.Loading -> {
                    StyleLoadingIndicator(inlineButton = false, size = 20.dp)
                }
                MoreRefreshVisualState.Idle -> {
                    if (uiStyle == UiStyle.MIUIX) {
                        MiuixIcon(
                            imageVector = TabIcons.Refresh,
                            contentDescription = contentDescription,
                            tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Icon(
                            imageVector = TabIcons.Refresh,
                            contentDescription = contentDescription,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                is MoreRefreshVisualState.Result -> {
                    val (resIcon, resTint, resDesc) = when (current.feedback) {
                        ActionFeedback.SUCCESS -> Triple(
                            TabIcons.Check,
                            semantic.success,
                            stringResource(R.string.action_succeeded),
                        )
                        ActionFeedback.FAILURE -> Triple(
                            TabIcons.Clear,
                            semantic.error,
                            stringResource(R.string.action_failed),
                        )
                        ActionFeedback.UNAVAILABLE -> Triple(
                            TabIcons.ExclamationMark,
                            semantic.warning,
                            stringResource(R.string.action_unavailable),
                        )
                    }
                    if (uiStyle == UiStyle.MIUIX) {
                        MiuixIcon(
                            imageVector = resIcon,
                            contentDescription = resDesc,
                            tint = resTint,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Icon(
                            imageVector = resIcon,
                            contentDescription = resDesc,
                            tint = resTint,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }

    if (uiStyle == UiStyle.MIUIX) {
        MiuixIconButton(
            onClick = onClick,
            enabled = !loading,
            modifier = Modifier.size(38.dp),
            content = slotContent,
        )
    } else {
        IconButton(
            onClick = onClick,
            enabled = !loading,
            modifier = Modifier.size(40.dp),
            content = slotContent,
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
private fun UsageSparkline(
    days: List<DayUsage>,
    barColor: Color,
    todayIndex: Int = -1,
    todayDotColor: Color = barColor,
) {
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

    val dotSlot = if (todayIndex in ratios.indices) 7.dp else 0.dp
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp + dotSlot),
    ) {
        val count = ratios.size
        if (count == 0) return@Canvas
        val gap = 3.dp.toPx()
        val totalGap = gap * (count - 1)
        val barWidth = ((size.width - totalGap) / count).coerceAtLeast(1f)
        val radius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
        val dotSlotPx = dotSlot.toPx()
        val dotRadiusPx = 2.dp.toPx()
        val barAreaHeight = (size.height - dotSlotPx).coerceAtLeast(1f)
        val p = progress.value
        for (i in 0 until count) {
            val barHeight = barAreaHeight * ratios[i] * p
            if (barHeight <= 0f) continue
            val left = i * (barWidth + gap)
            val top = size.height - barHeight
            drawRoundRect(
                color = barColor,
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = radius,
            )
            // 仅在「今日」柱顶部加圆点标记，柱体与历史一致。
            if (i == todayIndex) {
                val dotCenterY = (top - dotRadiusPx * 2.2f).coerceAtLeast(dotRadiusPx)
                drawCircle(
                    color = todayDotColor,
                    radius = dotRadiusPx,
                    center = Offset(left + barWidth / 2f, dotCenterY),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 速览页弹层：课程详情、添加桌面小组件确认、手动添加引导（Miuix 常驻组合树 / MD3E ModalBottomSheet）
// ---------------------------------------------------------------------------

private data class MoreCourseDetailField(
    val label: String,
    val value: String,
    val supporting: String = "",
)

@Composable
private fun buildMoreCourseDetailFields(entry: Entry): List<MoreCourseDetailField> {
    val periodsText = if (entry.periods.isNotBlank()) {
        stringResource(R.string.detail_periods, entry.periods)
    } else {
        ""
    }
    return buildList {
        add(
            MoreCourseDetailField(
                label = stringResource(R.string.detail_time),
                value = entry.time,
                supporting = periodsText,
            ),
        )
        if (entry.location.isNotBlank()) {
            // 详情面板始终显示原始完整地点，不受课室显示优化设置影响（docs/android.md §3）。
            add(
                MoreCourseDetailField(
                    label = stringResource(R.string.detail_location),
                    value = entry.location,
                ),
            )
        }
        if (entry.teacher.isNotBlank()) {
            add(
                MoreCourseDetailField(
                    label = stringResource(R.string.detail_teacher),
                    value = entry.teacher,
                ),
            )
        }
        if (entry.weeksText.isNotBlank()) {
            add(
                MoreCourseDetailField(
                    label = stringResource(R.string.detail_weeks),
                    value = entry.weeksText,
                ),
            )
        }
    }
}

@Composable
private fun MiuixMoreCourseDetailSheet(
    show: Boolean,
    target: MoreCourseTarget?,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val guard = remember { OverlaySessionGuard() }
    val activeToken = guard.onShowChanged(show)
    val latestShow by rememberUpdatedState(show)
    val latestOnDismissFinished by rememberUpdatedState(onDismissFinished)

    OverlayBottomSheet(
        show = show && target != null,
        title = null,
        onDismissRequest = onDismiss,
        onDismissFinished = {
            if (guard.shouldRunDismissCleanup(activeToken, latestShow)) {
                latestOnDismissFinished()
            }
        },
    ) {
        val item = target ?: return@OverlayBottomSheet
        val entry = item.entry
        val palette = coursePalette(entry.name)
        val detailFields = buildMoreCourseDetailFields(entry)
        val dateLabel = "${prettyDate(item.day.date)} · 周${item.day.weekdayCn}"

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = screenHeight * 0.64f)
                    .verticalScroll(rememberScrollState()),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .squircleBackground(color = palette.container, cornerRadius = 16.dp)
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                ) {
                    if (dateLabel.isNotBlank()) {
                        MiuixText(
                            text = dateLabel,
                            style = MiuixTheme.textStyles.footnote1,
                            color = palette.onContainer.copy(alpha = 0.78f),
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    MiuixText(
                        text = entry.name,
                        style = MiuixTheme.textStyles.title3,
                        fontWeight = FontWeight.Bold,
                        color = palette.onContainer,
                    )
                }

                Spacer(Modifier.height(12.dp))

                MiuixCard(modifier = Modifier.fillMaxWidth()) {
                    detailFields.forEachIndexed { index, field ->
                        if (index > 0) {
                            MiuixHorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            MiuixText(
                                text = field.label,
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            Spacer(Modifier.height(3.dp))
                            MiuixText(
                                text = field.value,
                                style = MiuixTheme.textStyles.body1,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onBackground,
                            )
                            if (field.supporting.isNotBlank()) {
                                MiuixText(
                                    text = field.supporting,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            CourseDetailFooterActions(
                entry = entry,
                dateLabel = dateLabel,
                onDismiss = onDismiss,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun M3EMoreCourseDetailSheet(
    target: MoreCourseTarget,
    onDismiss: () -> Unit,
) {
    val entry = target.entry
    val palette = coursePalette(entry.name)
    val detailFields = buildMoreCourseDetailFields(entry)
    val dateLabel = "${prettyDate(target.day.date)} · 周${target.day.weekdayCn}"
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = screenHeight * 0.66f)
                    .verticalScroll(rememberScrollState()),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = palette.container,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                        if (dateLabel.isNotBlank()) {
                            Text(
                                text = dateLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.onContainer.copy(alpha = 0.78f),
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.headlineSmallEmphasized,
                            color = palette.onContainer,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(KitM3EGroupMetrics.SegmentedGap),
                ) {
                    detailFields.forEachIndexed { index, field ->
                        StyleGroupItem(
                            position = groupPositionFor(index, detailFields.size),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            outerCorner = 20.dp,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 14.dp),
                            ) {
                                Text(
                                    text = field.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = field.value,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                if (field.supporting.isNotBlank()) {
                                    Text(
                                        text = field.supporting,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            CourseDetailFooterActions(
                entry = entry,
                dateLabel = dateLabel,
                onDismiss = onDismiss,
            )
        }
    }
}

private fun widgetStyleLabelRes(style: TimetableWidgetStyle): Int = when (style) {
    TimetableWidgetStyle.TODAY -> R.string.widget_timetable_label
    TimetableWidgetStyle.NEXT_CLASS -> R.string.widget_next_class_label
    TimetableWidgetStyle.UPCOMING -> R.string.widget_upcoming_label
}

private fun widgetStyleDescRes(style: TimetableWidgetStyle): Int = when (style) {
    TimetableWidgetStyle.TODAY -> R.string.widget_timetable_desc
    TimetableWidgetStyle.NEXT_CLASS -> R.string.widget_next_class_desc
    TimetableWidgetStyle.UPCOMING -> R.string.widget_upcoming_desc
}

private fun widgetStyleBadgeRes(style: TimetableWidgetStyle): Int = when (style) {
    TimetableWidgetStyle.TODAY -> R.string.widget_timetable_size_badge
    TimetableWidgetStyle.NEXT_CLASS -> R.string.widget_next_class_size_badge
    TimetableWidgetStyle.UPCOMING -> R.string.widget_upcoming_size_badge
}

@Composable
private fun MiuixWidgetPinSheet(
    show: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (TimetableWidgetStyle) -> Unit,
) {
    val guard = remember { OverlaySessionGuard() }
    val activeToken = guard.onShowChanged(show)
    val latestShow by rememberUpdatedState(show)
    var selectedStyle by remember { mutableStateOf(TimetableWidgetStyle.TODAY) }

    OverlayBottomSheet(
        show = show,
        title = stringResource(R.string.widget_add_to_home),
        onDismissRequest = onDismiss,
        onDismissFinished = {
            if (guard.shouldRunDismissCleanup(activeToken, latestShow)) {
                selectedStyle = TimetableWidgetStyle.TODAY
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
        ) {
            MiuixText(
                text = stringResource(R.string.widget_pin_sheet_subtitle),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(12.dp))
            MiuixCard(modifier = Modifier.fillMaxWidth()) {
                TimetableWidgetStyle.entries.forEachIndexed { index, style ->
                    if (index > 0) {
                        MiuixHorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    }
                    val selected = selectedStyle == style
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.RadioButton) { selectedStyle = style }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .squircleBackground(
                                    color = if (selected) {
                                        MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    } else {
                                        MiuixTheme.colorScheme.tertiaryContainer
                                    },
                                    cornerRadius = 12.dp,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            MiuixIcon(
                                imageVector = TabIcons.Timetable,
                                contentDescription = null,
                                tint = if (selected) {
                                    MiuixTheme.colorScheme.primary
                                } else {
                                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                                },
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                MiuixText(
                                    text = stringResource(widgetStyleLabelRes(style)),
                                    style = MiuixTheme.textStyles.headline2,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onBackground,
                                )
                                MiuixText(
                                    text = stringResource(widgetStyleBadgeRes(style)),
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = if (selected) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    },
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            MiuixText(
                                text = stringResource(widgetStyleDescRes(style)),
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        if (selected) {
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(MiuixTheme.colorScheme.primary),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                MiuixTextButton(
                    text = stringResource(android.R.string.cancel),
                    onClick = onDismiss,
                    colors = MiuixButtonDefaults.textButtonColors(),
                    modifier = Modifier.weight(1f),
                )
                MiuixTextButton(
                    text = stringResource(R.string.widget_pin_confirm),
                    onClick = { onConfirm(selectedStyle) },
                    colors = MiuixButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun M3EWidgetPinSheet(
    onDismiss: () -> Unit,
    onConfirm: (TimetableWidgetStyle) -> Unit,
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val sheetScope = rememberCoroutineScope()
    var confirming by remember { mutableStateOf(false) }
    var selectedStyle by remember { mutableStateOf(TimetableWidgetStyle.TODAY) }
    val buttonHeight = ButtonDefaults.MediumContainerHeight
    val buttonShapes = ButtonDefaults.shapesFor(buttonHeight)
    val buttonPadding = ButtonDefaults.contentPaddingFor(buttonHeight)
    val buttonTextStyle = ButtonDefaults.textStyleFor(buttonHeight)

    ModalBottomSheet(
        onDismissRequest = { if (!confirming) onDismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            Text(
                text = stringResource(R.string.widget_add_to_home),
                style = MaterialTheme.typography.titleLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.widget_pin_sheet_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(KitM3EGroupMetrics.SegmentedGap),
            ) {
                TimetableWidgetStyle.entries.forEachIndexed { index, style ->
                    val selected = selectedStyle == style
                    StyleGroupItem(
                        position = groupPositionFor(index, TimetableWidgetStyle.entries.size),
                        containerColor = if (selected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        outerCorner = 20.dp,
                        onClick = { if (!confirming) selectedStyle = style },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(
                                        if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHighest
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = TabIcons.Timetable,
                                    contentDescription = null,
                                    tint = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = stringResource(widgetStyleLabelRes(style)),
                                        style = MaterialTheme.typography.titleMediumEmphasized,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                    Text(
                                        text = stringResource(widgetStyleBadgeRes(style)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = stringResource(widgetStyleDescRes(style)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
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
                TextButton(
                    onClick = onDismiss,
                    enabled = !confirming,
                    shapes = buttonShapes,
                    contentPadding = buttonPadding,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = buttonHeight),
                ) {
                    Text(
                        text = stringResource(android.R.string.cancel),
                        style = buttonTextStyle,
                        maxLines = 1,
                    )
                }
                Button(
                    onClick = {
                        if (confirming) return@Button
                        confirming = true
                        val targetStyle = selectedStyle
                        sheetScope.launch {
                            try {
                                sheetState.hide()
                            } finally {
                                onConfirm(targetStyle)
                            }
                        }
                    },
                    enabled = !confirming,
                    shapes = buttonShapes,
                    contentPadding = buttonPadding,
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = buttonHeight),
                ) {
                    Text(
                        text = stringResource(R.string.widget_pin_confirm),
                        style = buttonTextStyle,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun MiuixWidgetManualGuideSheet(
    show: Boolean,
    onDismiss: () -> Unit,
    onGoHome: () -> Unit,
) {
    val guard = remember { OverlaySessionGuard() }
    val activeToken = guard.onShowChanged(show)
    val latestShow by rememberUpdatedState(show)
    val steps = listOf(
        stringResource(R.string.widget_pin_manual_step_1),
        stringResource(R.string.widget_pin_manual_step_2),
        stringResource(R.string.widget_pin_manual_step_3),
    )

    OverlayBottomSheet(
        show = show,
        title = stringResource(R.string.widget_pin_manual_title),
        onDismissRequest = onDismiss,
        onDismissFinished = {
            guard.shouldRunDismissCleanup(activeToken, latestShow)
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
        ) {
            MiuixText(
                text = stringResource(R.string.widget_pin_manual_subtitle),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(12.dp))
            MiuixCard(modifier = Modifier.fillMaxWidth()) {
                steps.forEachIndexed { index, text ->
                    if (index > 0) {
                        MiuixHorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(MiuixTheme.colorScheme.tertiaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            MiuixText(
                                text = "${index + 1}",
                                style = MiuixTheme.textStyles.footnote1,
                                fontWeight = FontWeight.Bold,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        MiuixText(
                            text = text,
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                MiuixTextButton(
                    text = stringResource(R.string.action_ok),
                    onClick = onDismiss,
                    colors = MiuixButtonDefaults.textButtonColors(),
                    modifier = Modifier.weight(1f),
                )
                MiuixTextButton(
                    text = stringResource(R.string.widget_pin_go_home),
                    onClick = onGoHome,
                    colors = MiuixButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun M3EWidgetManualGuideSheet(
    onDismiss: () -> Unit,
    onGoHome: () -> Unit,
) {
    val steps = listOf(
        stringResource(R.string.widget_pin_manual_step_1),
        stringResource(R.string.widget_pin_manual_step_2),
        stringResource(R.string.widget_pin_manual_step_3),
    )
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val buttonHeight = ButtonDefaults.MediumContainerHeight
    val buttonShapes = ButtonDefaults.shapesFor(buttonHeight)
    val buttonPadding = ButtonDefaults.contentPaddingFor(buttonHeight)
    val buttonTextStyle = ButtonDefaults.textStyleFor(buttonHeight)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            Text(
                text = stringResource(R.string.widget_pin_manual_title),
                style = MaterialTheme.typography.titleLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.widget_pin_manual_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(KitM3EGroupMetrics.SegmentedGap),
            ) {
                steps.forEachIndexed { index, text ->
                    StyleGroupItem(
                        position = groupPositionFor(index, steps.size),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        outerCorner = 20.dp,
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
                                    style = MaterialTheme.typography.labelLargeEmphasized,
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
            }

            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shapes = buttonShapes,
                    contentPadding = buttonPadding,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = buttonHeight),
                ) {
                    Text(
                        text = stringResource(R.string.action_ok),
                        style = buttonTextStyle,
                        maxLines = 1,
                    )
                }
                Button(
                    onClick = onGoHome,
                    shapes = buttonShapes,
                    contentPadding = buttonPadding,
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = buttonHeight),
                ) {
                    Text(
                        text = stringResource(R.string.widget_pin_go_home),
                        style = buttonTextStyle,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** 身份码卡片（保留内部符号兼容）：两个深链跳转按钮 + 添加到桌面快捷方式。 */
@Composable
internal fun PickupCodeCard() {
    val context = LocalContext.current
    val uiStyle = LocalUiStyle.current
    var showPinSheet by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        StyleSectionHeader(
            title = stringResource(R.string.section_pickup),
            trailing = {
                if (uiStyle == UiStyle.MIUIX) {
                    MiuixIconButton(
                        onClick = { showPinSheet = true },
                        modifier = Modifier.size(38.dp),
                    ) {
                        MiuixIcon(
                            imageVector = TabIcons.LayoutGridAdd,
                            contentDescription = stringResource(R.string.pickup_add_to_home),
                            tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                } else {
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
                }
            },
        )
        StyleGroupCard {
            StyleGroupItem(position = GroupPosition.ONLY) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.pickup_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (uiStyle == UiStyle.MIUIX) {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val taobaoLabel = stringResource(R.string.pickup_taobao)
                        val pddLabel = stringResource(R.string.pickup_pinduoduo)
                        StyleButton(
                            text = taobaoLabel,
                            onClick = { openPickupCode(context, PickupDestination.TAOBAO, taobaoLabel) },
                            variant = StyleButtonVariant.TONAL,
                            icon = TabIcons.BrandTaobao,
                            modifier = Modifier.weight(1f),
                        )
                        StyleButton(
                            text = pddLabel,
                            onClick = { openPickupCode(context, PickupDestination.PINDUODUO, pddLabel) },
                            variant = StyleButtonVariant.TONAL,
                            icon = TabIcons.Link,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }

    StyleBottomSheet(
        show = showPinSheet,
        onDismissRequest = { showPinSheet = false },
        scope = OverlayScope.PAGE,
        title = stringResource(R.string.pickup_add_to_home),
    ) {
        Text(
            text = stringResource(R.string.pickup_pin_sheet_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = if (uiStyle == UiStyle.MIUIX) {
                MiuixTheme.colorScheme.onSurfaceVariantSummary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        Spacer(Modifier.height(14.dp))
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(KitM3EGroupMetrics.SegmentedGap),
        ) {
            PickupShortcutSheetItem(
                title = stringResource(R.string.shortcut_pickup_taobao_label),
                subtitle = stringResource(R.string.pickup_pin_taobao_desc),
                icon = TabIcons.BrandTaobao,
                gradientStart = Color(0xFFFF8524),
                gradientEnd = Color(0xFFFF4F00),
                position = GroupPosition.FIRST,
                onClick = {
                    showPinSheet = false
                    pinPickupShortcut(context, PickupDestination.TAOBAO)
                },
            )
            PickupShortcutSheetItem(
                title = stringResource(R.string.shortcut_pickup_pinduoduo_label),
                subtitle = stringResource(R.string.pickup_pin_pinduoduo_desc),
                icon = TabIcons.Qrcode,
                gradientStart = Color(0xFFF74E42),
                gradientEnd = Color(0xFFD9261E),
                position = GroupPosition.LAST,
                onClick = {
                    showPinSheet = false
                    pinPickupShortcut(context, PickupDestination.PINDUODUO)
                },
            )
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
    val uiStyle = LocalUiStyle.current
    StyleGroupItem(
        position = position,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        outerCorner = 20.dp,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (uiStyle == UiStyle.MIUIX) {
                        Modifier
                            .squircleClip(14.dp)
                            .clickable(onClick = onClick)
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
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
                    color = if (uiStyle == UiStyle.MIUIX) {
                        MiuixTheme.colorScheme.onBackground
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (uiStyle == UiStyle.MIUIX) {
                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        if (uiStyle == UiStyle.MIUIX) {
                            MiuixTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = TabIcons.Plus,
                    contentDescription = null,
                    tint = if (uiStyle == UiStyle.MIUIX) {
                        MiuixTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    },
                    modifier = Modifier.size(18.dp),
                )
            }
        }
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
