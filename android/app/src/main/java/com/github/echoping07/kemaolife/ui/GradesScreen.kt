package com.github.echoping07.kemaolife.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.GradeItem
import com.github.echoping07.kemaolife.data.GradeReport
import com.github.echoping07.kemaolife.data.GradeSummary
import com.github.echoping07.kemaolife.ui.theme.appShape
import kotlin.math.roundToInt

private val GradesContentMaxWidth = 600.dp
private val GradesExpandedTitleSize = 34.sp
private val GradesExpandedTitleLineHeight = 42.sp
private val GradesCollapsedTitleHeight = 52.dp
private val GradesExpandedTitleGap = 12.dp
private val GradesExpandedTitleHeight = 52.dp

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
 * - 右上角提供手动「刷新」（永不受间隔约束）；切学期与「仅看不及格」走纯本地筛选（0 请求）。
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
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            LoadingBlock(
                                modifier = Modifier
                                    .widthIn(max = GradesContentMaxWidth)
                                    .fillMaxWidth(),
                            )
                        }
                    }
                }

                report == null -> {
                    item(key = "empty_cache", contentType = "empty_cache") {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            GradesEmptyGuideCard(
                                missingCredentials = missingCredentials,
                                errorText = state.gradesError,
                                onRefresh = viewModel::refreshGrades,
                                onOpenEducationSettings = onOpenEducationSettings,
                                modifier = Modifier
                                    .widthIn(max = GradesContentMaxWidth)
                                    .fillMaxWidth(),
                            )
                        }
                    }
                }

                else -> {
                    item(key = "hero", contentType = "hero") {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            GradesHeroSummaryCard(
                                summary = report.summary,
                                syncedAt = syncedAt,
                                stale = state.gradesStale,
                                modifier = Modifier
                                    .widthIn(max = GradesContentMaxWidth)
                                    .fillMaxWidth(),
                            )
                        }
                    }

                    item(key = "filters", contentType = "filters") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 14.dp, bottom = 10.dp),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            GradesFilterSection(
                                report = report,
                                selectedTerm = state.gradesTerm,
                                onlyFailed = state.gradesOnlyFailed,
                                onSelectTerm = viewModel::selectGradesTerm,
                                onToggleOnlyFailed = {
                                    viewModel.setGradesOnlyFailed(!state.gradesOnlyFailed)
                                },
                                modifier = Modifier
                                    .widthIn(max = GradesContentMaxWidth)
                                    .fillMaxWidth(),
                            )
                        }
                    }

                    if (report.items.isEmpty()) {
                        item(key = "empty_filtered", contentType = "empty_filtered") {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                EmptyHint(
                                    text = stringResource(R.string.grades_empty_filtered),
                                    icon = TabIcons.Award,
                                    shape = appShape(PageCorners.Card),
                                    modifier = Modifier
                                        .widthIn(max = GradesContentMaxWidth)
                                        .fillMaxWidth(),
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = report.items,
                            key = { index, item ->
                                "${item.term}|${item.courseCode}|${item.courseName}|${item.examNature}|$index"
                            },
                            contentType = { _, _ -> "grade_item" },
                        ) { index, item ->
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .widthIn(max = GradesContentMaxWidth)
                                        .fillMaxWidth(),
                                ) {
                                    if (index > 0) GroupGap()
                                    GradeItemRow(
                                        item = item,
                                        position = groupPositionFor(index, report.items.size),
                                        onClick = { selectedItem = item },
                                    )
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

@Composable
private fun GradesEmptyGuideCard(
    missingCredentials: Boolean,
    errorText: String?,
    onRefresh: () -> Unit,
    onOpenEducationSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = appShape(PageCorners.Card),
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
                    .size(56.dp)
                    .clip(appShape(18.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = TabIcons.Award,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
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
            Spacer(Modifier.height(20.dp))
            if (missingCredentials) {
                FilledTonalButton(
                    onClick = onOpenEducationSettings,
                    shape = CircleShape,
                    modifier = Modifier.height(44.dp),
                ) {
                    Text(stringResource(R.string.grades_go_settings))
                }
            } else {
                Button(
                    onClick = onRefresh,
                    shape = CircleShape,
                    modifier = Modifier.height(44.dp),
                ) {
                    Text(stringResource(R.string.action_refresh))
                }
            }
        }
    }
}

/** MD3 Expressive 官方全学期汇总卡片。 */
@Composable
private fun GradesHeroSummaryCard(
    summary: GradeSummary,
    syncedAt: String,
    stale: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = appShape(PageCorners.Card),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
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
                        color = if (stale) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f)
                        },
                    ) {
                        Text(
                            text = if (stale) {
                                stringResource(R.string.data_stale_short, shortStamp(syncedAt))
                            } else {
                                stringResource(R.string.data_synced_at, shortStamp(syncedAt))
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (stale) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = formatGpa(summary.gpa),
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.grades_gpa_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HeroSubMetricCell(
                    label = stringResource(R.string.grades_avg_score_label),
                    value = formatGpa(summary.avgScore),
                    modifier = Modifier.weight(1f),
                )
                HeroSubMetricCell(
                    label = stringResource(R.string.grades_total_credits_label),
                    value = formatNumber(summary.totalCredits),
                    modifier = Modifier.weight(1f),
                )
                HeroSubMetricCell(
                    label = stringResource(R.string.grades_course_count_label),
                    value = summary.courseCount.toString(),
                    modifier = Modifier.weight(1f),
                )
            }

            if (summary.statsAt.isNotBlank() || summary.gpaNote.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                if (summary.statsAt.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.grades_stats_at, summary.statsAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                    )
                }
                if (summary.gpaNote.isNotBlank()) {
                    Text(
                        text = summary.gpaNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroSubMetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(appShape(PageCorners.Nested))
            .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.78f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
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

@Composable
private fun GradesFilterSection(
    report: GradeReport,
    selectedTerm: String,
    onlyFailed: Boolean,
    onSelectTerm: (String) -> Unit,
    onToggleOnlyFailed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 2.dp),
        ) {
            item(key = "only_failed") {
                FilterChip(
                    selected = onlyFailed,
                    onClick = onToggleOnlyFailed,
                    label = { Text(stringResource(R.string.grades_filter_failed)) },
                    shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                    leadingIcon = if (onlyFailed) {
                        {
                            Icon(
                                imageVector = TabIcons.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else {
                        null
                    },
                )
            }
            item(key = "term_all") {
                FilterChip(
                    selected = selectedTerm.isEmpty(),
                    onClick = { onSelectTerm("") },
                    label = { Text(stringResource(R.string.grades_filter_all)) },
                    shape = CircleShape,
                )
            }
            items(items = report.terms, key = { "term_$it" }) { term ->
                FilterChip(
                    selected = selectedTerm == term,
                    onClick = { onSelectTerm(term) },
                    label = { Text(term) },
                    shape = CircleShape,
                )
            }
        }

        if (selectedTerm.isNotBlank() || onlyFailed) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(
                    R.string.grades_subtotal,
                    report.termCourseCount,
                    formatNumber(report.termCredits),
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.courseName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (item.evalRequired) {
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

                val tags = listOf(item.term, item.courseAttr, item.examNature)
                    .filter { it.isNotBlank() }
                if (tags.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        tags.forEach { tag ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.width(12.dp))
            GradeScoreBadge(item = item)
        }
    }
}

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

        !item.passed -> {
            Surface(
                shape = appShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
            ) {
                Text(
                    text = item.scoreText.ifBlank {
                        item.score?.let(::formatNumber) ?: stringResource(R.string.update_value_unknown)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        else -> {
            val scoreDisplay = item.scoreText.ifBlank {
                item.score?.let(::formatNumber) ?: stringResource(R.string.update_value_unknown)
            }
            Text(
                text = scoreDisplay,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.End,
            )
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
    val scoreDisplay = when {
        item.evalRequired -> stringResource(R.string.grades_eval_required)
        item.scoreText.isNotBlank() -> item.scoreText
        item.score != null -> formatNumber(item.score)
        else -> dash
    }
    val gpaDisplay = if (item.evalRequired) dash else formatGpa(item.gpa)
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

    val fields = listOf(
        GradeDetailField(stringResource(R.string.grades_detail_score), scoreDisplay),
        GradeDetailField(stringResource(R.string.grades_detail_gpa), gpaDisplay),
        GradeDetailField(stringResource(R.string.grades_detail_credit), formatNumber(item.credit)),
        GradeDetailField(stringResource(R.string.grades_detail_course_code), item.courseCode.ifBlank { dash }),
        GradeDetailField(stringResource(R.string.grades_detail_term), item.term.ifBlank { dash }),
        GradeDetailField(stringResource(R.string.grades_detail_department), item.department.ifBlank { dash }),
        GradeDetailField(
            stringResource(R.string.grades_detail_hours),
            if (item.hours > 0.0) formatNumber(item.hours) else dash,
        ),
        GradeDetailField(stringResource(R.string.grades_detail_exam_method), item.examMethod.ifBlank { dash }),
        GradeDetailField(stringResource(R.string.grades_detail_exam_nature), item.examNature.ifBlank { dash }),
        GradeDetailField(stringResource(R.string.grades_detail_course_attr), item.courseAttr.ifBlank { dash }),
        GradeDetailField(stringResource(R.string.grades_detail_course_nature), item.courseNature.ifBlank { dash }),
        GradeDetailField(stringResource(R.string.grades_detail_flag), item.flag.ifBlank { dash }),
        GradeDetailField(stringResource(R.string.grades_detail_retake_term), item.retakeTerm.ifBlank { dash }),
    )

    ExpressiveModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = screenHeight * 0.68f)
                .verticalScroll(rememberScrollState()),
        ) {
            Surface(
                shape = appShape(PageCorners.Nested),
                color = bannerContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = item.term.ifBlank { stringResource(R.string.academic_grades_title) },
                            style = MaterialTheme.typography.labelLarge,
                            color = bannerOnContainer.copy(alpha = 0.8f),
                        )
                        Text(
                            text = when {
                                item.evalRequired -> stringResource(R.string.grades_eval_required)
                                item.passed -> stringResource(R.string.grades_passed)
                                else -> stringResource(R.string.grades_failed)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = bannerOnContainer,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = item.courseName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = bannerOnContainer,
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

            Spacer(Modifier.height(12.dp))

            fields.forEachIndexed { index, field ->
                if (index > 0) GroupGap()
                ExpressiveSheetGroupSurface(
                    position = groupPositionFor(index, fields.size),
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
                            text = field.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 12.dp),
                        )
                        Text(
                            text = field.value,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        FilledTonalButton(
            onClick = onDismiss,
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .height(ExpressiveSheetButtonHeight),
        ) {
            Text(
                text = stringResource(R.string.action_ok),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(20.dp))
    }
}
