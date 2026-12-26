package com.github.echoping07.kemaolife.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold as M3Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonSize
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.GradeItem
import com.github.echoping07.kemaolife.data.GradeReport
import com.github.echoping07.kemaolife.data.GradeSummary
import com.github.echoping07.kemaolife.data.GradeTermSummary
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.ui.kit.BlurredBar
import com.github.echoping07.kemaolife.ui.kit.KitM3EGroupMetrics
import com.github.echoping07.kemaolife.ui.kit.KitMaxContentWidth
import com.github.echoping07.kemaolife.ui.kit.OverlaySessionGuard
import com.github.echoping07.kemaolife.ui.kit.StyleButton
import com.github.echoping07.kemaolife.ui.kit.StyleButtonVariant
import com.github.echoping07.kemaolife.ui.kit.StyleGroupItem
import com.github.echoping07.kemaolife.ui.kit.StyleLoadingIndicator
import com.github.echoping07.kemaolife.ui.kit.m3eGroupShape
import com.github.echoping07.kemaolife.ui.kit.recordKitBackdrop
import com.github.echoping07.kemaolife.ui.kit.rememberDynamicContentPadding
import com.github.echoping07.kemaolife.ui.kit.rememberKitBackdrop
import com.github.echoping07.kemaolife.ui.kit.styleVerticalScrollBar
import com.github.echoping07.kemaolife.ui.theme.LocalAppSemanticColors
import com.github.echoping07.kemaolife.ui.theme.LocalMiuixBlurActive
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixHorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TopAppBar as MiuixTopAppBar
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/** GPA 弧形仪表：开口朝下的 240° 静态弧形扫描，起始角 150°。 */
private val GradesGaugeSize = 124.dp
private val GradesGaugeStroke = 11.dp
private const val GRADES_GAUGE_START_ANGLE = 150f
private const val GRADES_GAUGE_SWEEP_ANGLE = 240f

/** 单活弹层标识：同一时刻最多展示一个页内弹层。 */
private enum class GradesOverlay {
    TERM_PICKER,
    GRADE_DETAIL,
}

private data class GradeDetailField(
    val label: String,
    val value: String,
    val multiLine: Boolean = false,
)

/**
 * 「教务 → 课程成绩」二级页（docs/android.md）：
 *
 * - 进入页面先立即渲染本地缓存（Kotlin 展示镜像 / `grades.list` `CacheOnly`，0 请求），
 *   再复用「设置 → 教务 → 高级」最小查询间隔、使用独立单调时钟节流自动同步一次。
 * - 右上角提供手动「刷新」（永不受间隔约束）；切学期与及格状态筛选纯走本地（0 请求）。
 * - 未评教课程（`evalRequired` / `kz != 0`）严格屏蔽具体分数与绩点，不展示任何教务内部 ID。
 */
@Composable
internal fun GradesScreen(
    state: AppState,
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onOpenEducationSettings: () -> Unit,
) {
    LaunchedEffect(Unit) { viewModel.onEnterGrades() }
    DisposableEffect(Unit) {
        onDispose { viewModel.onExitGrades() }
    }

    var activeOverlay by remember { mutableStateOf<GradesOverlay?>(null) }
    var detailItem by remember { mutableStateOf<GradeItem?>(null) }
    var gaugeEntered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { gaugeEntered = true }

    val report = state.grades
    val missingCredentials =
        state.credentials.studentId.isBlank() || state.credentials.eduPassword.isBlank()
    val syncedAt = state.gradesSyncedAt.ifBlank { report?.syncedAt.orEmpty() }
    val groups = remember(report) {
        groupGradesByTerm(report?.items.orEmpty(), report?.termSummaries.orEmpty())
    }
    val termSummaryMap = remember(report) {
        report?.termSummaries.orEmpty().associateBy { it.term }
    }
    val syncSubtitle = when {
        syncedAt.isBlank() -> null
        state.gradesStale -> stringResource(R.string.data_stale_short, shortStamp(syncedAt))
        else -> stringResource(R.string.data_synced_at, shortStamp(syncedAt))
    }

    val openDetail: (GradeItem) -> Unit = { item ->
        detailItem = item
        activeOverlay = GradesOverlay.GRADE_DETAIL
    }

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> GradesMiuixScreen(
            state = state,
            viewModel = viewModel,
            report = report,
            groups = groups,
            termSummaryMap = termSummaryMap,
            missingCredentials = missingCredentials,
            syncSubtitle = syncSubtitle,
            gaugeEntered = gaugeEntered,
            activeOverlay = activeOverlay,
            detailItem = detailItem,
            onBack = onBack,
            onOpenEducationSettings = onOpenEducationSettings,
            onOpenTermPicker = { activeOverlay = GradesOverlay.TERM_PICKER },
            onOpenDetail = openDetail,
            onDismissOverlay = { activeOverlay = null },
            onDetailCleared = { detailItem = null },
        )

        UiStyle.M3E -> GradesM3EScreen(
            state = state,
            viewModel = viewModel,
            report = report,
            groups = groups,
            termSummaryMap = termSummaryMap,
            missingCredentials = missingCredentials,
            syncSubtitle = syncSubtitle,
            gaugeEntered = gaugeEntered,
            activeOverlay = activeOverlay,
            detailItem = detailItem,
            onBack = onBack,
            onOpenEducationSettings = onOpenEducationSettings,
            onOpenTermPicker = { activeOverlay = GradesOverlay.TERM_PICKER },
            onOpenDetail = openDetail,
            onDismissOverlay = { activeOverlay = null },
            onDetailCleared = { detailItem = null },
        )
    }
}

// ---------------------------------------------------------------------------
// Miuix 侧实现
// ---------------------------------------------------------------------------

@Composable
private fun GradesMiuixScreen(
    state: AppState,
    viewModel: AppViewModel,
    report: GradeReport?,
    groups: List<GradeTermGroup>,
    termSummaryMap: Map<String, GradeTermSummary>,
    missingCredentials: Boolean,
    syncSubtitle: String?,
    gaugeEntered: Boolean,
    activeOverlay: GradesOverlay?,
    detailItem: GradeItem?,
    onBack: () -> Unit,
    onOpenEducationSettings: () -> Unit,
    onOpenTermPicker: () -> Unit,
    onOpenDetail: (GradeItem) -> Unit,
    onDismissOverlay: () -> Unit,
    onDetailCleared: () -> Unit,
) {
    val listState = rememberLazyListState()
    val blurActive = LocalMiuixBlurActive.current
    val surfaceColor = MiuixTheme.colorScheme.surface
    val pageBackdrop = rememberKitBackdrop(enabled = blurActive, backgroundColor = surfaceColor)
    val useBlur = blurActive && pageBackdrop != null
    val scrollBehavior = MiuixScrollBehavior()
    val title = stringResource(R.string.academic_grades_title)

    val detailShow = activeOverlay == GradesOverlay.GRADE_DETAIL && detailItem != null
    val detailGuard = remember { OverlaySessionGuard() }
    val detailToken = detailGuard.onShowChanged(detailShow)
    val latestDetailShow by rememberUpdatedState(detailShow)

    MiuixScaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            BlurredBar(
                backdrop = pageBackdrop,
                blurActive = useBlur,
                containerColor = surfaceColor,
                blurAlpha = 0.8f,
            ) {
                MiuixTopAppBar(
                    title = title,
                    subtitle = syncSubtitle.orEmpty(),
                    subtitleColor = if (state.gradesStale) {
                        MiuixTheme.colorScheme.error
                    } else {
                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                    },
                    color = if (useBlur) Color.Transparent else surfaceColor,
                    scrollBehavior = scrollBehavior,
                    navigationIcon = {
                        MiuixIconButton(
                            onClick = onBack,
                            modifier = Modifier.padding(start = 12.dp),
                        ) {
                            MiuixIcon(
                                imageVector = TabIcons.ArrowLeft,
                                contentDescription = stringResource(R.string.action_back),
                                tint = MiuixTheme.colorScheme.onBackground,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    },
                    actions = {
                        GradesMiuixRefreshButton(
                            loading = state.gradesSyncing,
                            result = viewModel.gradesFeedback.result,
                            onClick = viewModel::refreshGrades,
                        )
                    },
                )
            }
        },
    ) { innerPadding ->
        val listContentPadding = rememberDynamicContentPadding(
            innerPadding = innerPadding,
            extraTop = 8.dp,
            extraBottom = 24.dp,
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
                when {
                    report == null && (state.gradesSyncing || state.gradesLoading) -> {
                        item(key = "loading", contentType = "loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                StyleLoadingIndicator(inlineButton = false)
                            }
                        }
                    }

                    report == null -> {
                        item(key = "empty_cache", contentType = "empty_cache") {
                            GradesMiuixEmptyGuideCard(
                                missingCredentials = missingCredentials,
                                errorText = state.gradesError,
                                onRefresh = viewModel::refreshGrades,
                                onOpenEducationSettings = onOpenEducationSettings,
                            )
                        }
                    }

                    else -> {
                        item(key = "hero", contentType = "hero") {
                            GradesMiuixHeroCard(
                                summary = report.summary,
                                gaugeEntered = gaugeEntered,
                            )
                        }

                        item(key = "filters", contentType = "filters") {
                            GradesMiuixFilterSection(
                                selectedTerm = state.gradesTerm,
                                termSummary = termSummaryMap[state.gradesTerm],
                                passFilter = state.gradesPassFilter,
                                onSelectPassFilter = viewModel::setGradesPassFilter,
                                onOpenTermPicker = onOpenTermPicker,
                            )
                        }

                        if (groups.isEmpty()) {
                            item(key = "empty_filtered", contentType = "empty_filtered") {
                                GradesMiuixEmptyFilteredCard()
                            }
                        } else {
                            groups.forEachIndexed { groupIndex, group ->
                                item(
                                    key = "term_group_${group.term}_$groupIndex",
                                    contentType = "term_group",
                                ) {
                                    val termTitle = buildGradeTermHeaderLine(
                                        term = group.term,
                                        courseCount = group.courseCount,
                                        credits = group.credits,
                                    )
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        SmallTitle(text = termTitle)
                                        MiuixCard(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp)
                                                .padding(bottom = 12.dp),
                                        ) {
                                            group.items.forEachIndexed { index, item ->
                                                if (index > 0) {
                                                    MiuixHorizontalDivider(
                                                        modifier = Modifier.padding(horizontal = 16.dp),
                                                    )
                                                }
                                                GradesMiuixItemRow(
                                                    item = item,
                                                    onClick = { onOpenDetail(item) },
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

        // 常驻组合树的 Miuix OverlayBottomSheet（位于 MiuixScaffold 内、recordKitBackdrop 与 LazyColumn 之外）。
        GradesMiuixTermPickerSheet(
            show = activeOverlay == GradesOverlay.TERM_PICKER,
            terms = report?.terms.orEmpty(),
            termSummaryMap = termSummaryMap,
            totalCourseCount = report?.summary?.courseCount ?: 0,
            totalCredits = report?.summary?.totalCredits ?: 0.0,
            selectedTerm = state.gradesTerm,
            onSelectTerm = { term ->
                onDismissOverlay()
                viewModel.selectGradesTerm(term)
            },
            onDismissRequest = onDismissOverlay,
        )

        GradesMiuixDetailSheet(
            show = detailShow,
            item = detailItem,
            onDismissRequest = onDismissOverlay,
            onDismissFinished = {
                if (detailGuard.shouldRunDismissCleanup(detailToken, latestDetailShow)) {
                    onDetailCleared()
                }
            },
        )
    }
}

@Composable
private fun GradesMiuixRefreshButton(
    loading: Boolean,
    result: ActionFeedback?,
    onClick: () -> Unit,
) {
    val semantic = LocalAppSemanticColors.current
    MiuixIconButton(
        onClick = onClick,
        enabled = !loading,
        modifier = Modifier.padding(end = 12.dp),
    ) {
        when {
            loading -> StyleLoadingIndicator(
                inlineButton = true,
                color = MiuixTheme.colorScheme.primary,
                size = 20.dp,
            )

            result != null -> {
                val (icon, tint, desc) = when (result) {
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
                MiuixIcon(
                    imageVector = icon,
                    contentDescription = desc,
                    tint = tint,
                    modifier = Modifier.size(22.dp),
                )
            }

            else -> MiuixIcon(
                imageVector = TabIcons.Refresh,
                contentDescription = stringResource(R.string.action_refresh),
                tint = MiuixTheme.colorScheme.onBackground,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun GradesMiuixEmptyGuideCard(
    missingCredentials: Boolean,
    errorText: String?,
    onRefresh: () -> Unit,
    onOpenEducationSettings: () -> Unit,
) {
    MiuixCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
        insideMargin = PaddingValues(horizontal = 24.dp, vertical = 28.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .squircleBackground(
                        color = MiuixTheme.colorScheme.tertiaryContainer,
                        cornerRadius = 18.dp,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                MiuixIcon(
                    imageVector = TabIcons.Award,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            MiuixText(
                text = stringResource(R.string.academic_grades_title),
                style = MiuixTheme.textStyles.title4,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(8.dp))
            MiuixText(
                text = when {
                    missingCredentials -> stringResource(R.string.grades_missing_credentials)
                    !errorText.isNullOrBlank() -> errorText
                    else -> stringResource(R.string.grades_empty_cache)
                },
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            if (missingCredentials) {
                StyleButton(
                    text = stringResource(R.string.grades_go_settings),
                    onClick = onOpenEducationSettings,
                    variant = StyleButtonVariant.SECONDARY,
                )
            } else {
                StyleButton(
                    text = stringResource(R.string.action_refresh),
                    onClick = onRefresh,
                    variant = StyleButtonVariant.PRIMARY,
                )
            }
        }
    }
}

@Composable
private fun GradesMiuixEmptyFilteredCard() {
    MiuixCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
        insideMargin = PaddingValues(horizontal = 20.dp, vertical = 28.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MiuixIcon(
                imageVector = TabIcons.Award,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                modifier = Modifier.size(32.dp),
            )
            MiuixText(
                text = stringResource(R.string.grades_empty_filtered),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Miuix 超椭圆 Hero 白卡：
 * 左侧静态 240° GPA 仪表（保留 GradesLayout.kt 满刻度与无障碍合并描述）+ title1 GPA + statsAt + 可选 gpaNote；
 * 右侧 2×2 指标格（平均成绩 / 加权平均 / 所修学分 / 所修门数）。
 */
@Composable
private fun GradesMiuixHeroCard(
    summary: GradeSummary,
    gaugeEntered: Boolean,
) {
    MiuixCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
        insideMargin = PaddingValues(16.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    GradesStaticGpaGauge(
                        gpa = summary.gpa,
                        entered = gaugeEntered,
                        trackColor = MiuixTheme.colorScheme.secondaryContainer,
                        progressColor = MiuixTheme.colorScheme.primary,
                        centerContent = {
                            MiuixText(
                                text = formatGpa(summary.gpa),
                                style = MiuixTheme.textStyles.title1,
                                fontWeight = FontWeight.Bold,
                                color = MiuixTheme.colorScheme.onBackground,
                                maxLines = 1,
                            )
                            MiuixText(
                                text = stringResource(R.string.grades_gpa_short),
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                            )
                        },
                    )
                    if (summary.statsAt.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        MiuixText(
                            text = stringResource(R.string.grades_stats_at, summary.statsAt),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(GradesGaugeSize),
                        )
                    }
                }

                Spacer(Modifier.width(14.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GradesMiuixMetricTile(
                            label = stringResource(R.string.grades_avg_score_label),
                            value = formatGpa(summary.avgScore),
                            modifier = Modifier.weight(1f),
                        )
                        GradesMiuixMetricTile(
                            label = "加权平均",
                            value = formatGpa(summary.weightedAvg),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GradesMiuixMetricTile(
                            label = stringResource(R.string.grades_total_credits_label),
                            value = formatNumber(summary.totalCredits),
                            modifier = Modifier.weight(1f),
                        )
                        GradesMiuixMetricTile(
                            label = stringResource(R.string.grades_course_count_label),
                            value = summary.courseCount.toString(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            if (summary.gpaNote.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                MiuixText(
                    text = summary.gpaNote,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun GradesMiuixMetricTile(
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
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        MiuixText(
            text = label,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        MiuixText(
            text = value,
            style = MiuixTheme.textStyles.headline1,
            fontWeight = FontWeight.Bold,
            color = MiuixTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GradesMiuixFilterSection(
    selectedTerm: String,
    termSummary: GradeTermSummary?,
    passFilter: GradePassFilter,
    onSelectPassFilter: (GradePassFilter) -> Unit,
    onOpenTermPicker: () -> Unit,
) {
    val passTabs = listOf(
        stringResource(R.string.grades_filter_all),
        stringResource(R.string.grades_filter_passed),
        stringResource(R.string.grades_filter_failed),
    )
    val selectedIndex = when (passFilter) {
        GradePassFilter.ALL -> 0
        GradePassFilter.PASSED -> 1
        GradePassFilter.FAILED -> 2
    }
    val termDisplay = if (selectedTerm.isBlank()) {
        "全部学期"
    } else {
        formatGradeTerm(selectedTerm)
    }
    val termMeta = termSummary?.let {
        "${stringResource(R.string.grades_term_courses, it.courseCount)} · ${stringResource(R.string.grades_term_credits, formatNumber(it.credits))}"
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        TabRowWithContour(
            tabs = passTabs,
            selectedTabIndex = selectedIndex,
            onTabSelected = { index ->
                val target = when (index) {
                    1 -> GradePassFilter.PASSED
                    2 -> GradePassFilter.FAILED
                    else -> GradePassFilter.ALL
                }
                onSelectPassFilter(target)
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 10.dp),
        )

        MiuixCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 12.dp),
        ) {
            ArrowPreference(
                title = stringResource(R.string.grades_term_picker),
                summary = termMeta,
                endActions = {
                    MiuixText(
                        text = termDisplay,
                        style = MiuixTheme.textStyles.body2,
                        color = if (selectedTerm.isBlank()) {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        } else {
                            MiuixTheme.colorScheme.primary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = 4.dp),
                    )
                },
                onClick = onOpenTermPicker,
            )
        }
    }
}

@Composable
private fun GradesMiuixItemRow(
    item: GradeItem,
    onClick: () -> Unit,
) {
    val semantic = LocalAppSemanticColors.current
    val creditLine = if (item.evalRequired) {
        stringResource(R.string.grades_credit_only, formatNumber(item.credit))
    } else {
        stringResource(R.string.grades_credit_gpa, formatNumber(item.credit), formatGpa(item.gpa))
    }
    val extraTags = listOf(item.courseAttr, item.examNature).filter { it.isNotBlank() }
    val subtitleLine = (listOf(creditLine) + extraTags).joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            MiuixText(
                text = item.courseName,
                style = MiuixTheme.textStyles.headline2,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            MiuixText(
                text = subtitleLine,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.width(12.dp))

        when {
            item.evalRequired -> {
                Box(
                    modifier = Modifier
                        .squircleBackground(
                            color = semantic.warningContainer,
                            cornerRadius = 10.dp,
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    MiuixText(
                        text = stringResource(R.string.grades_eval_required),
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = FontWeight.SemiBold,
                        color = semantic.onWarningContainer,
                        maxLines = 1,
                    )
                }
            }

            else -> {
                val scoreDisplay = item.scoreText.ifBlank {
                    item.score?.let(::formatNumber) ?: stringResource(R.string.update_value_unknown)
                }
                val bg = if (item.passed) {
                    MiuixTheme.colorScheme.secondaryContainer
                } else {
                    semantic.errorContainer
                }
                val fg = if (item.passed) {
                    MiuixTheme.colorScheme.onBackground
                } else {
                    semantic.onErrorContainer
                }
                Box(
                    modifier = Modifier
                        .squircleBackground(color = bg, cornerRadius = 10.dp)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    MiuixText(
                        text = scoreDisplay,
                        style = MiuixTheme.textStyles.headline1,
                        fontWeight = FontWeight.Bold,
                        color = fg,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun GradesMiuixTermPickerSheet(
    show: Boolean,
    terms: List<String>,
    termSummaryMap: Map<String, GradeTermSummary>,
    totalCourseCount: Int,
    totalCredits: Double,
    selectedTerm: String,
    onSelectTerm: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    OverlayBottomSheet(
        show = show,
        title = stringResource(R.string.grades_term_picker),
        onDismissRequest = onDismissRequest,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = screenHeight * 0.56f),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "all_terms") {
                val selected = selectedTerm.isBlank()
                val allMeta = if (totalCourseCount > 0) {
                    "${stringResource(R.string.grades_term_courses, totalCourseCount)} · ${stringResource(R.string.grades_term_credits, formatNumber(totalCredits))}"
                } else {
                    null
                }
                GradesMiuixTermSheetOption(
                    title = "全部学期",
                    subtitle = allMeta,
                    selected = selected,
                    onClick = { onSelectTerm("") },
                )
            }
            itemsIndexed(
                items = terms,
                key = { _, term -> term },
            ) { _, term ->
                val selected = selectedTerm == term
                val summary = termSummaryMap[term]
                val meta = summary?.let {
                    "${stringResource(R.string.grades_term_courses, it.courseCount)} · ${stringResource(R.string.grades_term_credits, formatNumber(it.credits))}"
                }
                GradesMiuixTermSheetOption(
                    title = formatGradeTerm(term),
                    subtitle = meta,
                    selected = selected,
                    onClick = { onSelectTerm(term) },
                )
            }
        }
    }
}

@Composable
private fun GradesMiuixTermSheetOption(
    title: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (selected) {
        MiuixTheme.colorScheme.tertiaryContainer
    } else {
        MiuixTheme.colorScheme.secondaryContainer
    }
    val fg = if (selected) {
        MiuixTheme.colorScheme.onTertiaryContainer
    } else {
        MiuixTheme.colorScheme.onBackground
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .squircleBackground(color = bg, cornerRadius = 14.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            MiuixText(
                text = title,
                style = MiuixTheme.textStyles.headline2,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                MiuixText(
                    text = subtitle,
                    style = MiuixTheme.textStyles.footnote1,
                    color = if (selected) fg.copy(alpha = 0.8f) else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected) {
            Spacer(Modifier.width(10.dp))
            MiuixIcon(
                imageVector = TabIcons.Check,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun GradesMiuixDetailSheet(
    show: Boolean,
    item: GradeItem?,
    onDismissRequest: () -> Unit,
    onDismissFinished: () -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    OverlayBottomSheet(
        show = show,
        title = null,
        onDismissRequest = onDismissRequest,
        onDismissFinished = onDismissFinished,
    ) {
        if (item != null) {
            val semantic = LocalAppSemanticColors.current
            val dash = stringResource(R.string.update_value_unknown)
            val scoreDisplay = gradeScoreDisplay(item, dash)
            val gpaDisplay = if (item.evalRequired) dash else formatGpa(item.gpa)
            val termLabel = formatGradeTerm(item.term)
            val statusText = when {
                item.evalRequired -> stringResource(R.string.grades_eval_required)
                item.passed -> stringResource(R.string.grades_passed)
                else -> stringResource(R.string.grades_failed)
            }
            val statusBg = when {
                item.evalRequired -> semantic.warningContainer
                item.passed -> semantic.successContainer
                else -> semantic.errorContainer
            }
            val statusFg = when {
                item.evalRequired -> semantic.onWarningContainer
                item.passed -> semantic.onSuccessContainer
                else -> semantic.onErrorContainer
            }
            val scoreFields = buildGradeScoreFields(item, scoreDisplay, gpaDisplay, dash)
            val courseFields = buildGradeCourseFields(item, dash)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = screenHeight * 0.72f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 16.dp),
            ) {
                // 顶部摘要块
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .squircleBackground(
                            color = MiuixTheme.colorScheme.secondaryContainer,
                            cornerRadius = 16.dp,
                        )
                        .padding(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (termLabel.isNotBlank()) {
                            MiuixText(
                                text = termLabel,
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .squircleBackground(color = statusBg, cornerRadius = 8.dp)
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                        ) {
                            MiuixText(
                                text = statusText,
                                style = MiuixTheme.textStyles.footnote2,
                                fontWeight = FontWeight.SemiBold,
                                color = statusFg,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        MiuixText(
                            text = item.courseName,
                            style = MiuixTheme.textStyles.title3,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(12.dp))
                        MiuixText(
                            text = scoreDisplay,
                            style = MiuixTheme.textStyles.title2,
                            fontWeight = FontWeight.Bold,
                            color = if (item.evalRequired) {
                                semantic.warning
                            } else if (item.passed) {
                                MiuixTheme.colorScheme.primary
                            } else {
                                semantic.error
                            },
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    MiuixText(
                        text = if (item.evalRequired) {
                            stringResource(R.string.grades_credit_only, formatNumber(item.credit))
                        } else {
                            stringResource(R.string.grades_credit_gpa, formatNumber(item.credit), formatGpa(item.gpa))
                        },
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    if (item.evalRequired) {
                        Spacer(Modifier.height(4.dp))
                        MiuixText(
                            text = stringResource(R.string.grades_eval_required_hint),
                            style = MiuixTheme.textStyles.footnote1,
                            color = semantic.warning,
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                GradesMiuixDetailGroup(title = "成绩与学分", fields = scoreFields)
                GradesMiuixDetailGroup(title = "开课与考核信息", fields = courseFields)
            }
        }
    }
}

@Composable
private fun GradesMiuixDetailGroup(
    title: String,
    fields: List<GradeDetailField>,
) {
    SmallTitle(text = title)
    MiuixCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
    ) {
        fields.forEachIndexed { index, field ->
            if (index > 0) {
                MiuixHorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MiuixText(
                    text = field.label,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                )
                Spacer(Modifier.width(16.dp))
                MiuixText(
                    text = field.value,
                    style = MiuixTheme.textStyles.body2,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onBackground,
                    textAlign = TextAlign.End,
                    maxLines = if (field.multiLine) 4 else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// MD3 Expressive 侧实现
// ---------------------------------------------------------------------------

private val GradesM3EGaugeSize = 132.dp
private val GradesM3EGaugeStroke = 12.dp
private val GradesM3EBentoGap = 4.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GradesM3EScreen(
    state: AppState,
    viewModel: AppViewModel,
    report: GradeReport?,
    groups: List<GradeTermGroup>,
    termSummaryMap: Map<String, GradeTermSummary>,
    missingCredentials: Boolean,
    syncSubtitle: String?,
    gaugeEntered: Boolean,
    activeOverlay: GradesOverlay?,
    detailItem: GradeItem?,
    onBack: () -> Unit,
    onOpenEducationSettings: () -> Unit,
    onOpenTermPicker: () -> Unit,
    onOpenDetail: (GradeItem) -> Unit,
    onDismissOverlay: () -> Unit,
    onDetailCleared: () -> Unit,
) {
    val overviewListState = rememberLazyListState()
    val detailListState = rememberLazyListState()
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })
    val coroutineScope = rememberCoroutineScope()
    val motionEnabled = animationsEnabled()
    val pagerSpatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val title = stringResource(R.string.academic_grades_title)
    val layoutDirection = LocalLayoutDirection.current

    val animateToPage: (Int) -> Unit = { target ->
        if (pagerState.currentPage != target || pagerState.targetPage != target) {
            coroutineScope.launch {
                if (motionEnabled) {
                    pagerState.animateScrollToPage(target, animationSpec = pagerSpatialSpec)
                } else {
                    pagerState.scrollToPage(target)
                }
            }
        }
    }

    M3Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            MediumFlexibleTopAppBar(
                title = {
                    Text(
                        text = title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                subtitle = syncSubtitle?.let { sub ->
                    {
                        Text(
                            text = sub,
                            color = if (state.gradesStale) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = TabIcons.ArrowLeft,
                            contentDescription = stringResource(R.string.action_back),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                },
                actions = {
                    GradesM3ERefreshButton(
                        loading = state.gradesSyncing,
                        result = viewModel.gradesFeedback.result,
                        onClick = viewModel::refreshGrades,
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
        when {
            report == null && (state.gradesSyncing || state.gradesLoading) -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    StyleLoadingIndicator(inlineButton = false)
                }
            }

            report == null -> {
                val emptyPadding = rememberDynamicContentPadding(
                    innerPadding = innerPadding,
                    extraStart = 16.dp,
                    extraTop = 8.dp,
                    extraEnd = 16.dp,
                    extraBottom = 24.dp,
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    LazyColumn(
                        state = overviewListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = KitMaxContentWidth)
                            .styleVerticalScrollBar(scrollState = overviewListState, trackPadding = emptyPadding)
                            .consumeWindowInsets(innerPadding),
                        contentPadding = emptyPadding,
                    ) {
                        item(key = "empty_cache", contentType = "empty_cache") {
                            GradesM3EEmptyGuideCard(
                                missingCredentials = missingCredentials,
                                errorText = state.gradesError,
                                onRefresh = viewModel::refreshGrades,
                                onOpenEducationSettings = onOpenEducationSettings,
                            )
                        }
                    }
                }
            }

            else -> {
                val pageBottomPadding = innerPadding.calculateBottomPadding()
                val pageContentPadding = remember(pageBottomPadding) {
                    PaddingValues(
                        start = 16.dp,
                        top = 4.dp,
                        end = 16.dp,
                        bottom = 24.dp + pageBottomPadding,
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(
                            start = innerPadding.calculateStartPadding(layoutDirection),
                            top = innerPadding.calculateTopPadding(),
                            end = innerPadding.calculateEndPadding(layoutDirection),
                        )
                        .consumeWindowInsets(innerPadding),
                ) {
                    // 固定在顶栏正下方的「总览 / 详细」切换器，不随下方列表滚动。
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        GradesM3EPageSwitcher(
                            selectedPage = pagerState.targetPage,
                            onSelectPage = animateToPage,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = KitMaxContentWidth)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) { page ->
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            when (page) {
                                0 -> GradesM3EOverviewPage(
                                    report = report,
                                    gaugeEntered = gaugeEntered,
                                    listState = overviewListState,
                                    contentPadding = pageContentPadding,
                                    onTermClick = { term ->
                                        viewModel.selectGradesTerm(term)
                                        animateToPage(1)
                                    },
                                )

                                else -> GradesM3EDetailPage(
                                    selectedTerm = state.gradesTerm,
                                    passFilter = state.gradesPassFilter,
                                    groups = groups,
                                    listState = detailListState,
                                    contentPadding = pageContentPadding,
                                    onSelectPassFilter = viewModel::setGradesPassFilter,
                                    onOpenTermPicker = onOpenTermPicker,
                                    onOpenDetail = onOpenDetail,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (activeOverlay == GradesOverlay.TERM_PICKER) {
        GradesM3ETermPickerSheet(
            terms = report?.terms.orEmpty(),
            termSummaryMap = termSummaryMap,
            totalCourseCount = report?.summary?.courseCount ?: 0,
            totalCredits = report?.summary?.totalCredits ?: 0.0,
            selectedTerm = state.gradesTerm,
            onSelectTerm = { term ->
                onDismissOverlay()
                viewModel.selectGradesTerm(term)
            },
            onDismissRequest = onDismissOverlay,
        )
    }

    if (activeOverlay == GradesOverlay.GRADE_DETAIL && detailItem != null) {
        GradesM3EDetailSheet(
            item = detailItem,
            onDismissRequest = {
                onDismissOverlay()
                onDetailCleared()
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GradesM3EPageSwitcher(
    selectedPage: Int,
    onSelectPage: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pages = listOf("总览", "详细")
    val activePage = selectedPage.coerceIn(0, pages.lastIndex)
    val motionEnabled = animationsEnabled()
    val colorSpec = if (motionEnabled) {
        MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    } else {
        snap()
    }

    Row(
        modifier = modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        pages.forEachIndexed { index, label ->
            val checked = index == activePage
            val shapes = if (index == 0) {
                ButtonGroupDefaults.connectedLeadingButtonShapes()
            } else {
                ButtonGroupDefaults.connectedTrailingButtonShapes()
            }
            val containerColor by animateColorAsState(
                targetValue = if (checked) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                animationSpec = colorSpec,
                label = "gradesPageSwitcherContainer",
            )
            val contentColor by animateColorAsState(
                targetValue = if (checked) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = colorSpec,
                label = "gradesPageSwitcherContent",
            )
            ToggleButton(
                checked = checked,
                onCheckedChange = { isChecked ->
                    if (isChecked) onSelectPage(index)
                },
                buttonSize = ToggleButtonSize.Small,
                shapes = shapes,
                colors = ToggleButtonDefaults.colors(
                    containerColor = containerColor,
                    contentColor = contentColor,
                    checkedContainerColor = containerColor,
                    checkedContentColor = contentColor,
                ),
                modifier = Modifier
                    .weight(1f)
                    .semantics { role = Role.RadioButton },
            ) {
                Text(
                    text = label,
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GradesM3EOverviewPage(
    report: GradeReport,
    gaugeEntered: Boolean,
    listState: LazyListState,
    contentPadding: PaddingValues,
    onTermClick: (String) -> Unit,
) {
    val termSummaries = report.termSummaries

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = KitMaxContentWidth)
            .styleVerticalScrollBar(scrollState = listState, trackPadding = contentPadding),
        contentPadding = contentPadding,
    ) {
        item(key = "hero", contentType = "hero") {
            GradesM3EHeroCard(
                summary = report.summary,
                gaugeEntered = gaugeEntered,
            )
        }

        item(key = "bento_metrics", contentType = "bento_metrics") {
            GradesM3EBentoMetricsGrid(
                summary = report.summary,
                modifier = Modifier.padding(top = 12.dp),
            )
        }

        // 学期分布严格消费 Go 侧 report.termSummaries，不在 Kotlin 侧重算学分与门数（AGENTS A3）。
        if (termSummaries.isNotEmpty()) {
            item(key = "term_dist_header", contentType = "section_header") {
                Text(
                    text = "学期分布",
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp),
                )
            }

            itemsIndexed(
                items = termSummaries,
                key = { index, summary -> "term_dist_${summary.term}_$index" },
                contentType = { _, _ -> "term_dist_item" },
            ) { index, summary ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (index > 0) Spacer(Modifier.height(KitM3EGroupMetrics.SegmentedGap))
                    GradesM3ETermSummaryRow(
                        summary = summary,
                        position = groupPositionFor(index, termSummaries.size),
                        onClick = { onTermClick(summary.term) },
                    )
                }
            }
        }
    }
}

@Composable
private fun GradesM3EDetailPage(
    selectedTerm: String,
    passFilter: GradePassFilter,
    groups: List<GradeTermGroup>,
    listState: LazyListState,
    contentPadding: PaddingValues,
    onSelectPassFilter: (GradePassFilter) -> Unit,
    onOpenTermPicker: () -> Unit,
    onOpenDetail: (GradeItem) -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = KitMaxContentWidth)
            .styleVerticalScrollBar(scrollState = listState, trackPadding = contentPadding),
        contentPadding = contentPadding,
    ) {
        item(key = "filters", contentType = "filters") {
            GradesM3EFilterSection(
                selectedTerm = selectedTerm,
                passFilter = passFilter,
                onSelectPassFilter = onSelectPassFilter,
                onOpenTermPicker = onOpenTermPicker,
                modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
            )
        }

        if (groups.isEmpty()) {
            item(key = "empty_filtered", contentType = "empty_filtered") {
                GradesM3EEmptyFilteredCard(
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
        } else {
            groups.forEachIndexed { groupIndex, group ->
                item(key = "term_${group.term}_$groupIndex", contentType = "term_header") {
                    GradesM3ETermHeader(
                        term = group.term,
                        courseCount = group.courseCount,
                        credits = group.credits,
                        modifier = Modifier.padding(
                            top = if (groupIndex == 0) 10.dp else 18.dp,
                            bottom = 8.dp,
                        ),
                    )
                }

                itemsIndexed(
                    items = group.items,
                    key = { index, item ->
                        "$groupIndex|${item.term}|${item.courseCode}|${item.courseName}|${item.examNature}|$index"
                    },
                    contentType = { _, _ -> "grade_item" },
                ) { index, item ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (index > 0) Spacer(Modifier.height(KitM3EGroupMetrics.SegmentedGap))
                        GradesM3EItemRow(
                            item = item,
                            position = groupPositionFor(index, group.items.size),
                            onClick = { onOpenDetail(item) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GradesM3ERefreshButton(
    loading: Boolean,
    result: ActionFeedback?,
    onClick: () -> Unit,
) {
    val semantic = LocalAppSemanticColors.current
    IconButton(onClick = onClick, enabled = !loading) {
        when {
            loading -> StyleLoadingIndicator(
                inlineButton = false,
                color = MaterialTheme.colorScheme.primary,
                size = 20.dp,
            )

            result != null -> {
                val (icon, tint, desc) = when (result) {
                    ActionFeedback.SUCCESS -> Triple(
                        TabIcons.Check,
                        semantic.success,
                        stringResource(R.string.action_succeeded),
                    )

                    ActionFeedback.FAILURE -> Triple(
                        TabIcons.Clear,
                        MaterialTheme.colorScheme.error,
                        stringResource(R.string.action_failed),
                    )

                    ActionFeedback.UNAVAILABLE -> Triple(
                        TabIcons.ExclamationMark,
                        semantic.warning,
                        stringResource(R.string.action_unavailable),
                    )
                }
                Icon(
                    imageVector = icon,
                    contentDescription = desc,
                    tint = tint,
                    modifier = Modifier.size(22.dp),
                )
            }

            else -> Icon(
                imageVector = TabIcons.Refresh,
                contentDescription = stringResource(R.string.action_refresh),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun GradesM3EEmptyGuideCard(
    missingCredentials: Boolean,
    errorText: String?,
    onRefresh: () -> Unit,
    onOpenEducationSettings: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = TabIcons.Award,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.academic_grades_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = when {
                    missingCredentials -> stringResource(R.string.grades_missing_credentials)
                    !errorText.isNullOrBlank() -> errorText
                    else -> stringResource(R.string.grades_empty_cache)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(22.dp))
            StyleButton(
                text = if (missingCredentials) {
                    stringResource(R.string.grades_go_settings)
                } else {
                    stringResource(R.string.action_refresh)
                },
                onClick = if (missingCredentials) onOpenEducationSettings else onRefresh,
                variant = if (missingCredentials) StyleButtonVariant.TONAL else StyleButtonVariant.PRIMARY,
            )
        }
    }
}

@Composable
private fun GradesM3EEmptyFilteredCard(modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = TabIcons.Award,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = stringResource(R.string.grades_empty_filtered),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * MD3E Hero GPA 主卡（`32.dp` `extraLargeIncreased` `primaryContainer`）：
 * 左侧 132dp 静态 240° 圆头 GPA 弧形仪表（保留满刻度与无障碍合并语义）；
 * 右侧舒展展示标题、统计时间胶囊与可选说明，不再内塞 2×2 指标格。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GradesM3EHeroCard(
    summary: GradeSummary,
    gaugeEntered: Boolean,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLargeIncreased,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GradesStaticGpaGauge(
                gpa = summary.gpa,
                entered = gaugeEntered,
                trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f),
                progressColor = MaterialTheme.colorScheme.primary,
                gaugeSize = GradesM3EGaugeSize,
                strokeWidth = GradesM3EGaugeStroke,
                centerContent = {
                    Text(
                        text = formatGpa(summary.gpa),
                        style = MaterialTheme.typography.displaySmallEmphasized,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                    )
                    Text(
                        text = stringResource(R.string.grades_gpa_short),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                        maxLines = 1,
                    )
                },
            )

            Spacer(Modifier.width(20.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "平均绩点 · 5.0 制",
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                if (summary.statsAt.isNotBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.10f),
                    ) {
                        Text(
                            text = stringResource(R.string.grades_stats_at, summary.statsAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                if (summary.gpaNote.isNotBlank()) {
                    Text(
                        text = summary.gpaNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * 2×2 Bento 指标拼块（`4.dp` 窄缝，外角 `28.dp` / 内角 `8.dp`）：
 * 上排成绩指标使用 `secondaryContainer` 强调，下排修读量指标使用 `surfaceContainerLow` 承托主次。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GradesM3EBentoMetricsGrid(
    summary: GradeSummary,
    modifier: Modifier = Modifier,
) {
    val outer = KitM3EGroupMetrics.OuterCorner
    val inner = KitM3EGroupMetrics.InnerCorner
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(GradesM3EBentoGap),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(GradesM3EBentoGap),
        ) {
            GradesM3EBentoTile(
                label = "加权平均",
                value = formatGpa(summary.weightedAvg),
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(
                    topStart = outer,
                    topEnd = inner,
                    bottomEnd = inner,
                    bottomStart = inner,
                ),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            GradesM3EBentoTile(
                label = stringResource(R.string.grades_avg_score_label),
                value = formatGpa(summary.avgScore),
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(
                    topStart = inner,
                    topEnd = outer,
                    bottomEnd = inner,
                    bottomStart = inner,
                ),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(GradesM3EBentoGap),
        ) {
            GradesM3EBentoTile(
                label = stringResource(R.string.grades_total_credits_label),
                value = formatNumber(summary.totalCredits),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = RoundedCornerShape(
                    topStart = inner,
                    topEnd = inner,
                    bottomEnd = inner,
                    bottomStart = outer,
                ),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            GradesM3EBentoTile(
                label = stringResource(R.string.grades_course_count_label),
                value = summary.courseCount.toString(),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = RoundedCornerShape(
                    topStart = inner,
                    topEnd = inner,
                    bottomEnd = outer,
                    bottomStart = inner,
                ),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GradesM3EBentoTile(
    label: String,
    value: String,
    containerColor: Color,
    contentColor: Color,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = shape,
        color = containerColor,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmallEmphasized,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun GradesM3ETermSummaryRow(
    summary: GradeTermSummary,
    position: GroupPosition,
    onClick: () -> Unit,
) {
    val meta = "${stringResource(R.string.grades_term_courses, summary.courseCount)} · " +
        stringResource(R.string.grades_term_credits, formatNumber(summary.credits))
    StyleGroupItem(
        position = position,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = formatGradeTerm(summary.term),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            Icon(
                imageVector = TabIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun GradesM3EFilterSection(
    selectedTerm: String,
    passFilter: GradePassFilter,
    onSelectPassFilter: (GradePassFilter) -> Unit,
    onOpenTermPicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = listOf(
        GradePassFilter.ALL to stringResource(R.string.grades_filter_all),
        GradePassFilter.PASSED to stringResource(R.string.grades_filter_passed),
        GradePassFilter.FAILED to stringResource(R.string.grades_filter_failed),
    )
    val termChipLabel = selectedTerm.ifBlank { stringResource(R.string.grades_filter_all) }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FlowRow(
            modifier = Modifier
                .weight(1f)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            options.forEachIndexed { index, (filter, label) ->
                val checked = filter == passFilter
                val shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                }
                ToggleButton(
                    checked = checked,
                    onCheckedChange = { isChecked -> if (isChecked) onSelectPassFilter(filter) },
                    buttonSize = ToggleButtonSize.Small,
                    shapes = shapes,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { role = Role.RadioButton },
                ) {
                    Text(
                        text = label,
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

        Spacer(Modifier.width(10.dp))

        FilterChip(
            selected = selectedTerm.isNotBlank(),
            onClick = onOpenTermPicker,
            label = {
                Text(
                    text = termChipLabel,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            trailingIcon = {
                Icon(
                    imageVector = TabIcons.ChevronDown,
                    contentDescription = stringResource(R.string.grades_term_picker),
                    modifier = Modifier.size(16.dp),
                )
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GradesM3ETermHeader(
    term: String,
    courseCount: Int,
    credits: Double?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = formatGradeTerm(term),
            style = MaterialTheme.typography.labelLargeEmphasized,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp),
        )
        Spacer(Modifier.width(10.dp))
        GradesM3ETermPill(text = stringResource(R.string.grades_term_courses, courseCount))
        if (credits != null) {
            Spacer(Modifier.width(6.dp))
            GradesM3ETermPill(text = stringResource(R.string.grades_term_credits, formatNumber(credits)))
        }
    }
}

@Composable
private fun GradesM3ETermPill(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GradesM3EItemRow(
    item: GradeItem,
    position: GroupPosition,
    onClick: () -> Unit,
) {
    val creditText = if (item.evalRequired) {
        stringResource(R.string.grades_credit_only, formatNumber(item.credit))
    } else {
        stringResource(R.string.grades_credit_gpa, formatNumber(item.credit), formatGpa(item.gpa))
    }
    val secondaryMeta = (listOf(creditText) + listOf(item.courseAttr, item.examNature).filter { it.isNotBlank() })
        .joinToString(" · ")

    StyleGroupItem(
        position = position,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                // 属性与考试性质移至副行，避免挤压长课程名。
                Text(
                    text = item.courseName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = secondaryMeta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.width(12.dp))
            GradesM3EScoreBadge(item = item)
        }
    }
}

/**
 * MD3E 形状张力成绩徽标：
 * - 及格：`CircleShape` + `secondaryContainer`
 * - 不及格：`12.dp` 方章 + `errorContainer`
 * - 未评教：`CircleShape` 药丸 + `tertiaryContainer`（严格屏蔽分数与绩点）
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GradesM3EScoreBadge(item: GradeItem) {
    when {
        item.evalRequired -> {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.tertiaryContainer,
            ) {
                Text(
                    text = stringResource(R.string.grades_eval_required),
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        item.passed -> {
            val scoreDisplay = item.scoreText.ifBlank {
                item.score?.let(::formatNumber) ?: stringResource(R.string.update_value_unknown)
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    text = scoreDisplay,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }

        else -> {
            val scoreDisplay = item.scoreText.ifBlank {
                item.score?.let(::formatNumber) ?: stringResource(R.string.update_value_unknown)
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.errorContainer,
            ) {
                Text(
                    text = scoreDisplay,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GradesM3ETermPickerSheet(
    terms: List<String>,
    termSummaryMap: Map<String, GradeTermSummary>,
    totalCourseCount: Int,
    totalCredits: Double,
    selectedTerm: String,
    onSelectTerm: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomEnd = 0.dp, bottomStart = 0.dp),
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
                text = stringResource(R.string.grades_term_picker),
                style = MaterialTheme.typography.titleLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            val totalCount = terms.size + 1
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = screenHeight * 0.56f),
                verticalArrangement = Arrangement.spacedBy(KitM3EGroupMetrics.SegmentedGap),
            ) {
                item(key = "all_terms") {
                    val selected = selectedTerm.isBlank()
                    val allMeta = if (totalCourseCount > 0) {
                        "${stringResource(R.string.grades_term_courses, totalCourseCount)} · ${stringResource(R.string.grades_term_credits, formatNumber(totalCredits))}"
                    } else {
                        null
                    }
                    GradesM3ETermOptionRow(
                        title = "全部学期",
                        subtitle = allMeta,
                        selected = selected,
                        position = groupPositionFor(0, totalCount),
                        onClick = { onSelectTerm("") },
                    )
                }
                itemsIndexed(
                    items = terms,
                    key = { _, term -> term },
                ) { index, term ->
                    val selected = selectedTerm == term
                    val summary = termSummaryMap[term]
                    val meta = summary?.let {
                        "${stringResource(R.string.grades_term_courses, it.courseCount)} · ${stringResource(R.string.grades_term_credits, formatNumber(it.credits))}"
                    }
                    GradesM3ETermOptionRow(
                        title = formatGradeTerm(term),
                        subtitle = meta,
                        selected = selected,
                        position = groupPositionFor(index + 1, totalCount),
                        onClick = { onSelectTerm(term) },
                    )
                }
            }
        }
    }
}

@Composable
private fun GradesM3ETermOptionRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    position: GroupPosition,
    onClick: () -> Unit,
) {
    Surface(
        shape = m3eGroupShape(position = position, outerCorner = KitM3EGroupMetrics.DenseOuterCorner),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (selected) {
                Spacer(Modifier.width(10.dp))
                Icon(
                    imageVector = TabIcons.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GradesM3EDetailSheet(
    item: GradeItem,
    onDismissRequest: () -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val dash = stringResource(R.string.update_value_unknown)
    val scoreDisplay = gradeScoreDisplay(item, dash)
    val gpaDisplay = if (item.evalRequired) dash else formatGpa(item.gpa)
    val termLabel = formatGradeTerm(item.term)
    val bannerContainer = when {
        item.evalRequired -> MaterialTheme.colorScheme.tertiaryContainer
        !item.passed -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val bannerOnContainer = when {
        item.evalRequired -> MaterialTheme.colorScheme.onTertiaryContainer
        !item.passed -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    val bigScore = !item.evalRequired && (item.score != null || item.scoreText.toDoubleOrNull() != null)
    val scoreFields = buildGradeScoreFields(item, scoreDisplay, gpaDisplay, dash)
    val courseFields = buildGradeCourseFields(item, dash)

    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomEnd = 0.dp, bottomStart = 0.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .heightIn(max = screenHeight * 0.72f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = bannerContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (termLabel.isNotBlank()) {
                            Text(
                                text = termLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = bannerOnContainer.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        Spacer(Modifier.width(10.dp))
                        Surface(
                            shape = CircleShape,
                            color = bannerOnContainer.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = when {
                                    item.evalRequired -> stringResource(R.string.grades_eval_required)
                                    item.passed -> stringResource(R.string.grades_passed)
                                    else -> stringResource(R.string.grades_failed)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = bannerOnContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Text(
                            text = item.courseName,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = bannerOnContainer,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = scoreDisplay,
                            style = if (bigScore) {
                                MaterialTheme.typography.displaySmallEmphasized
                            } else {
                                MaterialTheme.typography.headlineSmall
                            },
                            color = bannerOnContainer,
                            maxLines = 1,
                            textAlign = TextAlign.End,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (item.evalRequired) {
                            stringResource(R.string.grades_credit_only, formatNumber(item.credit))
                        } else {
                            stringResource(R.string.grades_credit_gpa, formatNumber(item.credit), formatGpa(item.gpa))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = bannerOnContainer.copy(alpha = 0.85f),
                    )
                    if (item.evalRequired) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.grades_eval_required_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = bannerOnContainer.copy(alpha = 0.85f),
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            GradesM3EDetailGroup(title = "成绩与学分", fields = scoreFields)
            Spacer(Modifier.height(14.dp))
            GradesM3EDetailGroup(title = "开课与考核信息", fields = courseFields)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GradesM3EDetailGroup(
    title: String,
    fields: List<GradeDetailField>,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLargeEmphasized,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
    Column(verticalArrangement = Arrangement.spacedBy(KitM3EGroupMetrics.SegmentedGap)) {
        fields.forEachIndexed { index, field ->
            Surface(
                shape = m3eGroupShape(
                    position = groupPositionFor(index, fields.size),
                    outerCorner = KitM3EGroupMetrics.DenseOuterCorner,
                ),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = field.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(16.dp))
                    Text(
                        text = field.value,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.End,
                        maxLines = if (field.multiLine) 4 else 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 共享纯视觉原语与格式化辅助
// ---------------------------------------------------------------------------

/**
 * 240° 粗描边圆头静态弧形 GPA 仪表（双风格共享绘制逻辑）：
 * - 复用 `GradesLayout.kt` 的 `gradeGpaFraction(gpa)` 满刻度换算与无障碍合并描述；
 * - 仅在首次入场做一次平滑展开（关闭动画时直接到位），严禁套用持续波浪动效。
 */
@Composable
private fun GradesStaticGpaGauge(
    gpa: Double,
    entered: Boolean,
    trackColor: Color,
    progressColor: Color,
    modifier: Modifier = Modifier,
    gaugeSize: Dp = GradesGaugeSize,
    strokeWidth: Dp = GradesGaugeStroke,
    centerContent: @Composable () -> Unit,
) {
    val fraction = gradeGpaFraction(gpa)
    val animated = animateFloatAsState(
        targetValue = if (entered) fraction else 0f,
        animationSpec = if (animationsEnabled()) {
            tween(durationMillis = 800, easing = FastOutSlowInEasing)
        } else {
            snap()
        },
        label = "gradesStaticGpaArc",
    )
    val strokePx = with(LocalDensity.current) { strokeWidth.toPx() }
    val description = stringResource(R.string.grades_gpa_a11y, formatGpa(gpa))

    Box(
        modifier = modifier
            .size(gaugeSize)
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val diameter = size.minDimension - strokePx
            val topLeft = Offset(strokePx / 2f, strokePx / 2f)
            val arcSize = Size(diameter, diameter)
            val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)
            drawArc(
                color = trackColor,
                startAngle = GRADES_GAUGE_START_ANGLE,
                sweepAngle = GRADES_GAUGE_SWEEP_ANGLE,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke,
            )
            val progress = animated.value
            if (progress > 0.02f) {
                drawArc(
                    color = progressColor,
                    startAngle = GRADES_GAUGE_START_ANGLE,
                    sweepAngle = GRADES_GAUGE_SWEEP_ANGLE * progress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke,
                )
            }
        }

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            centerContent()
        }
    }
}

@Composable
private fun formatGradeTerm(term: String): String {
    val parts = remember(term) { parseGradeTerm(term) }
    return if (parts != null) {
        stringResource(R.string.grades_term_label, parts.startYear, parts.endYear, parts.index)
    } else {
        term
    }
}

@Composable
private fun buildGradeTermHeaderLine(
    term: String,
    courseCount: Int,
    credits: Double?,
): String {
    val base = formatGradeTerm(term)
    val countPart = stringResource(R.string.grades_term_courses, courseCount)
    return if (credits != null) {
        "$base · $countPart · ${stringResource(R.string.grades_term_credits, formatNumber(credits))}"
    } else {
        "$base · $countPart"
    }
}

@Composable
private fun gradeScoreDisplay(item: GradeItem, dash: String): String = when {
    item.evalRequired -> stringResource(R.string.grades_eval_required)
    item.scoreText.isNotBlank() -> item.scoreText
    item.score != null -> formatNumber(item.score)
    else -> dash
}

@Composable
private fun buildGradeScoreFields(
    item: GradeItem,
    scoreDisplay: String,
    gpaDisplay: String,
    dash: String,
): List<GradeDetailField> = listOf(
    GradeDetailField(stringResource(R.string.grades_detail_score), scoreDisplay),
    GradeDetailField(stringResource(R.string.grades_detail_gpa), gpaDisplay),
    GradeDetailField(stringResource(R.string.grades_detail_credit), formatNumber(item.credit)),
    GradeDetailField(
        stringResource(R.string.grades_detail_hours),
        if (item.hours > 0.0) formatNumber(item.hours) else dash,
    ),
    GradeDetailField(stringResource(R.string.grades_detail_flag), item.flag.ifBlank { dash }),
    GradeDetailField(stringResource(R.string.grades_detail_retake_term), item.retakeTerm.ifBlank { dash }),
)

@Composable
private fun buildGradeCourseFields(
    item: GradeItem,
    dash: String,
): List<GradeDetailField> = listOf(
    GradeDetailField(stringResource(R.string.grades_detail_course_code), item.courseCode.ifBlank { dash }),
    GradeDetailField(
        stringResource(R.string.grades_detail_department),
        item.department.ifBlank { dash },
        multiLine = true,
    ),
    GradeDetailField(stringResource(R.string.grades_detail_exam_method), item.examMethod.ifBlank { dash }),
    GradeDetailField(stringResource(R.string.grades_detail_exam_nature), item.examNature.ifBlank { dash }),
    GradeDetailField(stringResource(R.string.grades_detail_course_attr), item.courseAttr.ifBlank { dash }),
    GradeDetailField(stringResource(R.string.grades_detail_course_nature), item.courseNature.ifBlank { dash }),
)
