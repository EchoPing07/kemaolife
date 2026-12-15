package com.github.echoping07.kemaolife.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.GradeItem
import com.github.echoping07.kemaolife.data.GradeReport
import com.github.echoping07.kemaolife.data.GradeSummary
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlin.math.roundToInt

private val GradesContentMaxWidth = 600.dp
private val GradesExpandedTitleSize = 34.sp
private val GradesExpandedTitleLineHeight = 42.sp
private val GradesCollapsedTitleHeight = 52.dp
private val GradesExpandedTitleGap = 12.dp
private val GradesExpandedTitleHeight = 52.dp

/** 学期分组之间的呼吸空隙：分组头本身带顶部留白，这里只负责首组之外的整体节奏。 */
private val GradesGroupSpacing = 18.dp

/** 成绩行右侧徽标圆角：及格 / 不及格 / 未评教三种状态共用同一枚方章。 */
private val GradesScoreBadgeCorner = 16.dp

/**
 * 筛选条控件的统一高度：左侧三段与右侧学期胶囊必须等高，
 * 否则同一行里会出现两种高度，显得像没对齐。
 */
private val GradesFilterControlHeight = 34.dp

/** 仪表下方「统计于」字号 / 行高：比 labelSmall 再小一档，定位为脚注而非第二行数据。 */
private val GradesStatsAtSize = 10.sp
private val GradesStatsAtLineHeight = 13.sp

/** GPA 弧形仪表：开口朝下的 240° 扫描，起始角 150°（Compose 角度，0° 指向 3 点钟方向）。 */
private val GradesGaugeSize = 128.dp
private val GradesGaugeStroke = 12.dp
private const val GRADES_GAUGE_START_ANGLE = 150f
private const val GRADES_GAUGE_SWEEP_ANGLE = 240f

private fun gradesCollapseScrollPx(listState: LazyListState, collapseDistancePx: Int): Int =
    if (listState.firstVisibleItemIndex == 0) {
        listState.firstVisibleItemScrollOffset
    } else {
        collapseDistancePx
    }

/**
 * 「教务 → 课程成绩」二级页（docs/android.md）：
 *
 * - 进入页面先立即渲染本地缓存（Kotlin 展示镜像 / `grades.list` `CacheOnly`，0 请求），
 *   再复用「设置 → 教务 → 高级」最小查询间隔、使用独立单调时钟节流自动同步一次。
 * - 右上角提供手动「刷新」（永不受间隔约束）；切学期与及格状态筛选走纯本地筛选（0 请求）。
 * - 与设置二级页共享同一 `NavDisplay` 返回栈，进入自动收起底栏并支持预测性返回手势。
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

    var selectedItem by remember { mutableStateOf<GradeItem?>(null) }

    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val collapseDistancePx = with(density) { (GradesExpandedTitleGap + GradesExpandedTitleHeight).toPx().roundToInt() }
    val expandedTitleHeightPx = with(density) { GradesExpandedTitleHeight.toPx() }
    val motionEnabled = animationsEnabled()
    val title = stringResource(R.string.academic_grades_title)
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.union(WindowInsets.ime).asPaddingValues().calculateBottomPadding()

    val report = state.grades
    val missingCredentials =
        state.credentials.studentId.isBlank() || state.credentials.eduPassword.isBlank()
    val syncedAt = state.gradesSyncedAt.ifBlank { report?.syncedAt.orEmpty() }
    val groups = remember(report) {
        groupGradesByTerm(report?.items.orEmpty(), report?.termSummaries.orEmpty())
    }
    // 弧形仪表的入场开关放在页面级：卡片被滑出视口后重新组合时不再重播扫描动画。
    var gaugeEntered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { gaugeEntered = true }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = PageHorizontalPadding,
                end = PageHorizontalPadding,
                top = statusBarTop + GradesCollapsedTitleHeight,
                bottom = bottomInset + PageBottomPadding,
            ),
        ) {
            item(key = "header", contentType = "header") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(GradesExpandedTitleGap))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = GradesExpandedTitleSize,
                            lineHeight = GradesExpandedTitleLineHeight,
                        ),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(GradesExpandedTitleHeight)
                            .graphicsLayer {
                                val scrollPx = gradesCollapseScrollPx(listState, collapseDistancePx)
                                val progress = collapsingTitleProgress(scrollPx, collapseDistancePx)
                                translationY = if (motionEnabled) -expandedTitleHeightPx * progress else 0f
                                alpha = 1f - progress
                            },
                    )
                    Spacer(Modifier.height(16.dp))
                }
            }

            when {
                report == null && (state.gradesSyncing || state.gradesLoading) -> {
                    item(key = "loading", contentType = "loading") {
                        GradesCenteredBlock { blockModifier ->
                            LoadingBlock(modifier = blockModifier)
                        }
                    }
                }

                report == null -> {
                    item(key = "empty_cache", contentType = "empty_cache") {
                        GradesCenteredBlock { blockModifier ->
                            GradesEmptyGuideCard(
                                missingCredentials = missingCredentials,
                                errorText = state.gradesError,
                                onRefresh = viewModel::refreshGrades,
                                onOpenEducationSettings = onOpenEducationSettings,
                                modifier = blockModifier,
                            )
                        }
                    }
                }

                else -> {
                    item(key = "hero", contentType = "hero") {
                        GradesCenteredBlock { blockModifier ->
                            GradesHeroSummaryCard(
                                summary = report.summary,
                                syncedAt = syncedAt,
                                stale = state.gradesStale,
                                gaugeEntered = gaugeEntered,
                                modifier = blockModifier,
                            )
                        }
                    }

                    item(key = "filters", contentType = "filters") {
                        GradesCenteredBlock(modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)) { blockModifier ->
                            GradesFilterSection(
                                report = report,
                                selectedTerm = state.gradesTerm,
                                passFilter = state.gradesPassFilter,
                                onSelectTerm = viewModel::selectGradesTerm,
                                onSelectPassFilter = viewModel::setGradesPassFilter,
                                modifier = blockModifier,
                            )
                        }
                    }

                    if (groups.isEmpty()) {
                        item(key = "empty_filtered", contentType = "empty_filtered") {
                            GradesCenteredBlock(modifier = Modifier.padding(top = 12.dp)) { blockModifier ->
                                EmptyHint(
                                    text = stringResource(R.string.grades_empty_filtered),
                                    icon = TabIcons.Award,
                                    shape = RoundedCornerShape(PageCorners.Card),
                                    modifier = blockModifier,
                                )
                            }
                        }
                    } else {
                        groups.forEachIndexed { groupIndex, group ->
                            item(key = "term_${group.term}_$groupIndex", contentType = "term_header") {
                                GradesCenteredBlock(
                                    modifier = Modifier.padding(
                                        top = if (groupIndex == 0) 6.dp else GradesGroupSpacing,
                                        bottom = 8.dp,
                                    ),
                                ) { blockModifier ->
                                    GradesTermHeader(
                                        term = group.term,
                                        courseCount = group.courseCount,
                                        credits = group.credits,
                                        modifier = blockModifier,
                                    )
                                }
                            }

                            itemsIndexed(
                                items = group.items,
                                // 键里带分组下标：同学期可能被上游拆成不相邻的两块，仅靠条目下标会在整列表内撞键。
                                key = { index, item ->
                                    "$groupIndex|${item.term}|${item.courseCode}|${item.courseName}|${item.examNature}|$index"
                                },
                                contentType = { _, _ -> "grade_item" },
                            ) { index, item ->
                                GradesCenteredBlock { blockModifier ->
                                    Column(modifier = blockModifier) {
                                        if (index > 0) GroupGap()
                                        GradeItemRow(
                                            item = item,
                                            position = groupPositionFor(index, group.items.size),
                                            onClick = { selectedItem = item },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 固定折叠顶栏：与 CollapsingScreen / LogsScreen 完全一致的返回按钮 + 小标题 + 右侧刷新钮。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .statusBarsPadding()
                .height(GradesCollapsedTitleHeight)
                .padding(horizontal = PageHorizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = TabIcons.ArrowLeft,
                        contentDescription = stringResource(R.string.action_back),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer {
                        val scrollPx = gradesCollapseScrollPx(listState, collapseDistancePx)
                        val progress = collapsingTitleProgress(scrollPx, collapseDistancePx)
                        alpha = if (motionEnabled) progress else if (scrollPx > 0) 1f else 0f
                    },
            )
            RefreshAction(
                loading = state.gradesSyncing,
                result = viewModel.gradesFeedback.result,
                contentDescription = stringResource(R.string.action_refresh),
                onClick = viewModel::refreshGrades,
                modifier = Modifier.size(40.dp),
            )
        }
    }

    selectedItem?.let { item ->
        GradeDetailSheet(
            item = item,
            onDismiss = { selectedItem = null },
        )
    }
}

/** 宽屏居中收窄的通用块容器：整行拉满会让课程名与成绩徽标横跨 1000dp，反而更难扫读。 */
@Composable
private fun GradesCenteredBlock(
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
    ) {
        content(Modifier.widthIn(max = GradesContentMaxWidth).fillMaxWidth())
    }
}

@Composable
private fun GradesEmptyGuideCard(
    missingCredentials: Boolean,
    errorText: String?,
    onRefresh: () -> Unit,
    onOpenEducationSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(PageCorners.Card),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(PageCorners.Nested))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = TabIcons.Award,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(32.dp),
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.academic_grades_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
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
            if (missingCredentials) {
                FilledTonalButton(
                    onClick = onOpenEducationSettings,
                    shape = CircleShape,
                    modifier = Modifier.height(48.dp),
                ) {
                    Text(stringResource(R.string.grades_go_settings))
                }
            } else {
                Button(
                    onClick = onRefresh,
                    shape = CircleShape,
                    modifier = Modifier.height(48.dp),
                ) {
                    Text(stringResource(R.string.action_refresh))
                }
            }
        }
    }
}

/**
 * MD3 Expressive 汇总卡：左侧 GPA 弧形仪表，右侧三枚指标的连体卡片。
 *
 * 仪表只表达 GPA 相对满刻度的比例，数值始终是教务官方值；卡脚只留统计时间。
 */
@Composable
private fun GradesHeroSummaryCard(
    summary: GradeSummary,
    syncedAt: String,
    stale: Boolean,
    gaugeEntered: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(PageCorners.Card),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = modifier,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.grades_hero_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                )
                if (syncedAt.isNotBlank()) {
                    Surface(
                        shape = CircleShape,
                        // 主色容器上叠白底会发亮到抢标题；用比容器暗一档的灰面，只在 stale 时转错误语义色。
                        color =
                            if (stale) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                    ) {
                        Text(
                            text =
                                if (stale) {
                                    stringResource(R.string.data_stale_short, shortStamp(syncedAt))
                                } else {
                                    stringResource(R.string.data_synced_at, shortStamp(syncedAt))
                                },
                            style = MaterialTheme.typography.labelSmall,
                            color =
                                if (stale) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 统计时间归到仪表正下方：它是 GPA 的口径脚注，不是整张卡的。
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    GradesGpaGauge(gpa = summary.gpa, entered = gaugeEntered)
                    if (summary.statsAt.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.grades_stats_at, summary.statsAt),
                            style =
                                MaterialTheme.typography.labelSmall.copy(
                                    fontSize = GradesStatsAtSize,
                                    lineHeight = GradesStatsAtLineHeight,
                                ),
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(GradesGaugeSize),
                        )
                    }
                }
                Spacer(Modifier.width(18.dp))
                HeroStatGroup(
                    stats =
                        listOf(
                            stringResource(R.string.grades_avg_score_label) to formatGpa(summary.avgScore),
                            stringResource(R.string.grades_total_credits_label) to formatNumber(summary.totalCredits),
                            stringResource(R.string.grades_course_count_label) to summary.courseCount.toString(),
                        ),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * 三枚指标的连体卡片：外角取 [PageCorners.Nested]，内角收窄，3dp 缝隙显露主色容器底。
 *
 * 与列表的窄缝分组同一套语言，只是底色换成卡内的亮面。
 */
@Composable
private fun HeroStatGroup(
    stats: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        stats.forEachIndexed { index, (label, value) ->
            if (index > 0) GroupGap()
            val outer = PageCorners.Nested
            val inner = PageCorners.GroupInner
            val shape =
                when (groupPositionFor(index, stats.size)) {
                    GroupPosition.ONLY -> RoundedCornerShape(outer)
                    GroupPosition.FIRST -> RoundedCornerShape(topStart = outer, topEnd = outer, bottomEnd = inner, bottomStart = inner)
                    GroupPosition.MIDDLE -> RoundedCornerShape(inner)
                    GroupPosition.LAST -> RoundedCornerShape(topStart = inner, topEnd = inner, bottomEnd = outer, bottomStart = outer)
                }
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.78f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * GPA 弧形仪表：粗描边圆头进度弧 + 轨道，中央是官方数值。
 *
 * 入场时弧从 0 扫到当前比例；进度在绘制阶段读取动画状态（不触发组合），
 * 系统关闭动画时直接取目标值。
 */
@Composable
private fun GradesGpaGauge(
    gpa: Double,
    entered: Boolean,
    modifier: Modifier = Modifier,
) {
    val fraction = gradeGpaFraction(gpa)
    val animated =
        animateFloatAsState(
            targetValue = if (entered) fraction else 0f,
            animationSpec =
                if (animationsEnabled()) {
                    tween(durationMillis = 900, easing = FastOutSlowInEasing)
                } else {
                    snap()
                },
            label = "gradesGpaArc",
        )
    val strokePx = with(LocalDensity.current) { GradesGaugeStroke.toPx() }
    val trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f)
    val progressColor = MaterialTheme.colorScheme.onPrimaryContainer
    val description = stringResource(R.string.grades_gpa_a11y, formatGpa(gpa))

    Box(
        modifier =
            modifier
                .size(GradesGaugeSize)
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
            // 圆头描边在 0 比例时仍会留下一个圆点，低于 2% 直接不画。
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
            Text(
                text = formatGpa(gpa),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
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
        }
    }
}

@Composable
private fun GradesFilterSection(
    report: GradeReport,
    selectedTerm: String,
    passFilter: GradePassFilter,
    onSelectTerm: (String) -> Unit,
    onSelectPassFilter: (GradePassFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 文案需在组合期取，不能放文件级 val。
    val passOptions =
        listOf(
            SegmentedOption(GradePassFilter.ALL, stringResource(R.string.grades_filter_all)),
            SegmentedOption(GradePassFilter.PASSED, stringResource(R.string.grades_filter_passed)),
            SegmentedOption(GradePassFilter.FAILED, stringResource(R.string.grades_filter_failed)),
        )
    // 小计不再在这里另起一行：门数与学分已挂在每个学期分组头上。
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ConnectedSegmentedGroup(
            options = passOptions,
            selected = passFilter,
            onSelect = onSelectPassFilter,
            // 三个分段各占等宽，选中段略宽；剩余宽度给右侧学期胶囊。
            modifier = Modifier.weight(1f),
            height = GradesFilterControlHeight,
            selectedWeight = 1.1f,
            itemHorizontalPadding = 6.dp,
        )
        Spacer(Modifier.width(10.dp))
        GradesTermPicker(
            terms = report.terms,
            selectedTerm = selectedTerm,
            onSelectTerm = onSelectTerm,
        )
    }
}

/**
 * 学期选择：胶囊按钮展示当前学期（全部 / 指定学期），点击展开小列表选择。
 *
 * 学期可能很多，横向平铺会挤掉左侧的及格筛选；收起成一枚胶囊后筛选条恒定一行。
 * 胶囊上用原始学期标识（`2024-2025-1`）而不是「2024-2025 学年第 1 学期」：
 * 360dp 宽度下三个分段已占去大半，友好文案会在胶囊里被截断；展开后的列表项用完整文案。
 */
@Composable
private fun GradesTermPicker(
    terms: List<String>,
    selectedTerm: String,
    onSelectTerm: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val allLabel = stringResource(R.string.grades_filter_all)
    val currentLabel = selectedTerm.ifBlank { allLabel }

    Box {
        Surface(
            shape = CircleShape,
            color =
                if (selectedTerm.isBlank()) {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
            onClick = { expanded = true },
        ) {
            Row(
                modifier =
                    Modifier
                        .height(GradesFilterControlHeight)
                        .padding(start = 12.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = currentLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color =
                        if (selectedTerm.isBlank()) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = TabIcons.ChevronDown,
                    contentDescription = stringResource(R.string.grades_term_picker),
                    tint =
                        if (selectedTerm.isBlank()) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(PageCorners.Nested),
        ) {
            DropdownMenuItem(
                text = { Text(allLabel) },
                onClick = {
                    expanded = false
                    onSelectTerm("")
                },
                trailingIcon =
                    if (selectedTerm.isBlank()) {
                        { Icon(TabIcons.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    } else {
                        null
                    },
            )
            terms.forEach { term ->
                DropdownMenuItem(
                    text = { Text(text = formatGradeTerm(term), maxLines = 1) },
                    onClick = {
                        expanded = false
                        onSelectTerm(term)
                    },
                    trailingIcon =
                        if (selectedTerm == term) {
                            { Icon(TabIcons.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        } else {
                            null
                        },
                )
            }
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

/**
 * 学期分组头：学期名 + 门数 / 学分两枚药丸。
 *
 * 门数与学分均来自 Go 侧 `termSummaries`（`ui/GradesLayout.kt` 不累加）；
 * 老缓存缺小计时只显示门数，不在 Kotlin 侧补算学分。
 */
@Composable
private fun GradesTermHeader(
    term: String,
    courseCount: Int,
    credits: Double?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = formatGradeTerm(term),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        GradesTermPill(text = stringResource(R.string.grades_term_courses, courseCount))
        if (credits != null) {
            Spacer(Modifier.width(6.dp))
            GradesTermPill(text = stringResource(R.string.grades_term_credits, formatNumber(credits)))
        }
    }
}

@Composable
private fun GradesTermPill(
    text: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun GradeItemRow(
    item: GradeItem,
    position: GroupPosition,
    onClick: () -> Unit,
) {
    GroupSurface(
        position = position,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                // 学期已由分组头承担；课程属性与考试性质作为课程名的定语紧跟在旁边，
                // 下方一行只留学分 / 绩点。名称与标签共用一行时空间紧张，长名称先收缩再截断。
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = item.courseName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    val tags = listOf(item.courseAttr, item.examNature).filter { it.isNotBlank() }
                    if (tags.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        tags.forEachIndexed { index, tag ->
                            if (index > 0) Spacer(Modifier.width(6.dp))
                            GradeItemTag(text = tag)
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text =
                        if (item.evalRequired) {
                            stringResource(R.string.grades_credit_only, formatNumber(item.credit))
                        } else {
                            stringResource(
                                R.string.grades_credit_gpa,
                                formatNumber(item.credit),
                                formatGpa(item.gpa),
                            )
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.width(12.dp))
            GradeScoreBadge(item = item)
        }
    }
}

@Composable
private fun GradeItemTag(
    text: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
        )
    }
}

/**
 * 成绩徽标：三种状态都是容器色底，与列表行底面拉开层次。
 *
 * 及格用次级容器色（及格是常态，不抢主色）；不及格用错误容器色；未评教用三级容器色胶囊。
 */
@Composable
private fun GradeScoreBadge(item: GradeItem) {
    when {
        item.evalRequired -> {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.tertiaryContainer,
            ) {
                Text(
                    text = stringResource(R.string.grades_eval_required),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        else -> {
            val scoreDisplay =
                item.scoreText.ifBlank {
                    item.score?.let(::formatNumber) ?: stringResource(R.string.update_value_unknown)
                }
            Surface(
                shape = RoundedCornerShape(GradesScoreBadgeCorner),
                color =
                    if (item.passed) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    },
            ) {
                Text(
                    text = scoreDisplay,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color =
                        if (item.passed) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        },
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

private data class GradeDetailField(
    val label: String,
    val value: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GradeDetailSheet(
    item: GradeItem,
    onDismiss: () -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val dash = stringResource(R.string.update_value_unknown)
    val scoreDisplay =
        when {
            item.evalRequired -> stringResource(R.string.grades_eval_required)
            item.scoreText.isNotBlank() -> item.scoreText
            item.score != null -> formatNumber(item.score)
            else -> dash
        }
    val gpaDisplay = if (item.evalRequired) dash else formatGpa(item.gpa)
    val bannerContainer =
        when {
            item.evalRequired -> MaterialTheme.colorScheme.tertiaryContainer
            !item.passed -> MaterialTheme.colorScheme.errorContainer
            else -> MaterialTheme.colorScheme.primaryContainer
        }
    val bannerOnContainer =
        when {
            item.evalRequired -> MaterialTheme.colorScheme.onTertiaryContainer
            !item.passed -> MaterialTheme.colorScheme.onErrorContainer
            else -> MaterialTheme.colorScheme.onPrimaryContainer
        }
    val termLabel = formatGradeTerm(item.term)
    // 等级制 / 未认定 / 请评教这类文字成绩不放大到 display 级，避免三四个汉字撑满整行。
    val bigScore = !item.evalRequired && (item.score != null || item.scoreText.toDoubleOrNull() != null)

    val scoreFields =
        listOf(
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
    val courseFields =
        listOf(
            GradeDetailField(stringResource(R.string.grades_detail_course_code), item.courseCode.ifBlank { dash }),
            GradeDetailField(stringResource(R.string.grades_detail_department), item.department.ifBlank { dash }),
            GradeDetailField(stringResource(R.string.grades_detail_exam_method), item.examMethod.ifBlank { dash }),
            GradeDetailField(stringResource(R.string.grades_detail_exam_nature), item.examNature.ifBlank { dash }),
            GradeDetailField(stringResource(R.string.grades_detail_course_attr), item.courseAttr.ifBlank { dash }),
            GradeDetailField(stringResource(R.string.grades_detail_course_nature), item.courseNature.ifBlank { dash }),
        )

    ExpressiveModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = screenHeight * 0.68f)
                    .verticalScroll(rememberScrollState()),
        ) {
            Surface(
                shape = RoundedCornerShape(PageCorners.Nested),
                color = bannerContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 学期为空时不在横幅里假造标题，只留右侧状态胶囊。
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
                        Spacer(Modifier.width(12.dp))
                        Surface(
                            shape = CircleShape,
                            color = bannerOnContainer.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text =
                                    when {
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
                            style =
                                if (bigScore) {
                                    MaterialTheme.typography.displaySmall
                                } else {
                                    MaterialTheme.typography.headlineSmall
                                },
                            fontWeight = FontWeight.Bold,
                            color = bannerOnContainer,
                            maxLines = 1,
                            textAlign = TextAlign.End,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text =
                            if (item.evalRequired) {
                                stringResource(R.string.grades_credit_only, formatNumber(item.credit))
                            } else {
                                stringResource(
                                    R.string.grades_credit_gpa,
                                    formatNumber(item.credit),
                                    formatGpa(item.gpa),
                                )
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

            Spacer(Modifier.height(18.dp))
            GradeDetailSection(
                title = stringResource(R.string.grades_sheet_section_score),
                fields = scoreFields,
            )
            Spacer(Modifier.height(14.dp))
            GradeDetailSection(
                title = stringResource(R.string.grades_sheet_section_course),
                fields = courseFields,
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

/**
 * 详情面板内的一组字段：2 列 × 3 行的指标网格。
 *
 * 6 个字段压成 2×3 后与顶部横幅同屏可见，不需要滚动；值默认单行，
 * 长值（如开课单位）省略号截断，完整内容仍可在列表行与横幅里看到。
 */
@Composable
private fun GradeDetailSection(
    title: String,
    fields: List<GradeDetailField>,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        fields.chunked(2).forEach { rowFields ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowFields.forEach { field ->
                    GradeDetailCell(
                        field = field,
                        modifier = Modifier.weight(1f),
                    )
                }
                // 奇数个字段时补一个等宽占位，保持末行左对齐。
                if (rowFields.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun GradeDetailCell(
    field: GradeDetailField,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .clip(RoundedCornerShape(PageCorners.Field))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = field.label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = field.value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
