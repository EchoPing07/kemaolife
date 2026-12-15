package com.github.echoping07.kemaolife.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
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
import com.github.echoping07.kemaolife.data.TenSkillsItem
import com.github.echoping07.kemaolife.data.TenSkillsModule
import com.github.echoping07.kemaolife.data.TenSkillsSummary
import com.github.echoping07.kemaolife.data.TenSkillsWarning
import androidx.compose.foundation.shape.RoundedCornerShape
import com.github.echoping07.kemaolife.ui.theme.courseBarColorArgb
import kotlin.math.roundToInt

private val TenSkillsContentMaxWidth = 600.dp
private val TenSkillsExpandedTitleSize = 34.sp
private val TenSkillsExpandedTitleLineHeight = 42.sp
private val TenSkillsCollapsedTitleHeight = 52.dp
private val TenSkillsExpandedTitleGap = 12.dp
private val TenSkillsExpandedTitleHeight = 52.dp

private val TenSkillsGaugeSize = 128.dp
private val TenSkillsGaugeStroke = 12.dp
private const val TENSKILLS_GAUGE_START_ANGLE = 150f
private const val TENSKILLS_GAUGE_SWEEP_ANGLE = 240f
private val TenSkillsScoreBadgeCorner = 16.dp
private val TenSkillsFilterControlHeight = 36.dp

private fun tenSkillsCollapseScrollPx(listState: LazyListState, collapseDistancePx: Int): Int =
    if (listState.firstVisibleItemIndex == 0) {
        listState.firstVisibleItemScrollOffset
    } else {
        collapseDistancePx
    }

/**
 * 「教务 → 十项全能」二级页：
 * - 进入页面先立即渲染本地展示镜像 / `tenskills.report`（`CacheOnly`，0 请求），
 *   再复用「设置 → 教务 → 高级」最小查询间隔，以独立单调时钟节流自动同步一次 `tenskills.sync`；
 * - 手动刷新永不受限；切五育模块 / 类别筛选纯走本地 `tenskills.report`（0 请求）；
 * - 与「课程成绩」保持同一 MD3 Expressive 视觉语言与预测性返回体验。
 */
@Composable
internal fun TenSkillsScreen(
    state: AppState,
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onOpenEducationSettings: () -> Unit,
) {
    LaunchedEffect(Unit) { viewModel.onEnterTenSkills() }
    DisposableEffect(Unit) {
        onDispose { viewModel.onExitTenSkills() }
    }

    var selectedItem by remember { mutableStateOf<TenSkillsItem?>(null) }

    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val collapseDistancePx = with(density) { (TenSkillsExpandedTitleGap + TenSkillsExpandedTitleHeight).toPx().roundToInt() }
    val expandedTitleHeightPx = with(density) { TenSkillsExpandedTitleHeight.toPx() }
    val motionEnabled = animationsEnabled()
    val title = stringResource(R.string.academic_tenskills_title)
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.union(WindowInsets.ime).asPaddingValues().calculateBottomPadding()

    val report = state.tenSkills
    val missingCredentials =
        state.credentials.studentId.isBlank() || state.credentials.eduPassword.isBlank()
    val syncedAt = state.tenSkillsSyncedAt.ifBlank { report?.syncedAt.orEmpty() }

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
                top = statusBarTop + TenSkillsCollapsedTitleHeight,
                bottom = bottomInset + PageBottomPadding,
            ),
        ) {
            item(key = "header", contentType = "header") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(TenSkillsExpandedTitleGap))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = TenSkillsExpandedTitleSize,
                            lineHeight = TenSkillsExpandedTitleLineHeight,
                        ),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(TenSkillsExpandedTitleHeight)
                            .graphicsLayer {
                                val scrollPx = tenSkillsCollapseScrollPx(listState, collapseDistancePx)
                                val progress = collapsingTitleProgress(scrollPx, collapseDistancePx)
                                translationY = if (motionEnabled) -expandedTitleHeightPx * progress else 0f
                                alpha = 1f - progress
                            },
                    )
                    Spacer(Modifier.height(16.dp))
                }
            }

            when {
                report == null && (state.tenSkillsSyncing || state.tenSkillsLoading) -> {
                    item(key = "loading", contentType = "loading") {
                        TenSkillsCenteredBlock { blockModifier ->
                            LoadingBlock(modifier = blockModifier)
                        }
                    }
                }

                report == null -> {
                    item(key = "empty_cache", contentType = "empty_cache") {
                        TenSkillsCenteredBlock { blockModifier ->
                            TenSkillsEmptyGuideCard(
                                missingCredentials = missingCredentials,
                                errorText = state.tenSkillsError,
                                onRefresh = viewModel::refreshTenSkills,
                                onOpenEducationSettings = onOpenEducationSettings,
                                modifier = blockModifier,
                            )
                        }
                    }
                }

                else -> {
                    item(key = "hero", contentType = "hero") {
                        TenSkillsCenteredBlock { blockModifier ->
                            TenSkillsHeroCard(
                                summary = report.summary,
                                syncedAt = syncedAt,
                                stale = state.tenSkillsStale,
                                gaugeEntered = gaugeEntered,
                                modifier = blockModifier,
                            )
                        }
                    }

                    item(key = "warning", contentType = "warning") {
                        TenSkillsCenteredBlock(modifier = Modifier.padding(top = 12.dp)) { blockModifier ->
                            TenSkillsWarningCard(
                                warning = report.warning,
                                summary = report.summary,
                                modifier = blockModifier,
                            )
                        }
                    }

                    if (report.summary.modules.isNotEmpty()) {
                        item(key = "modules_header", contentType = "section_header") {
                            TenSkillsCenteredBlock(modifier = Modifier.padding(top = 20.dp, bottom = 8.dp)) { blockModifier ->
                                Text(
                                    text = stringResource(R.string.tenskills_modules_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = blockModifier,
                                )
                            }
                        }

                        itemsIndexed(
                            items = report.summary.modules,
                            key = { index, module -> "mod_${module.key}_$index" },
                            contentType = { _, _ -> "module_item" },
                        ) { index, module ->
                            TenSkillsCenteredBlock { blockModifier ->
                                Column(modifier = blockModifier) {
                                    if (index > 0) GroupGap()
                                    TenSkillsModuleRow(
                                        module = module,
                                        position = groupPositionFor(index, report.summary.modules.size),
                                        entered = gaugeEntered,
                                    )
                                }
                            }
                        }
                    }

                    item(key = "filters", contentType = "filters") {
                        TenSkillsCenteredBlock(modifier = Modifier.padding(top = 20.dp, bottom = 10.dp)) { blockModifier ->
                            TenSkillsFilterSection(
                                itemCount = report.items.size,
                                selectedKind = state.tenSkillsKindFilter,
                                selectedModule = state.tenSkillsModuleFilter,
                                onSelectKind = viewModel::setTenSkillsKindFilter,
                                onSelectModule = viewModel::selectTenSkillsModule,
                                modifier = blockModifier,
                            )
                        }
                    }

                    if (report.items.isEmpty()) {
                        item(key = "empty_filtered", contentType = "empty_filtered") {
                            TenSkillsCenteredBlock { blockModifier ->
                                EmptyHint(
                                    text = stringResource(R.string.tenskills_empty_filtered),
                                    icon = TabIcons.Trophy,
                                    shape = RoundedCornerShape(PageCorners.Card),
                                    modifier = blockModifier,
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = report.items,
                            key = { index, item ->
                                "${item.kind}|${item.module}|${item.name}|${item.awardedAt}|$index"
                            },
                            contentType = { _, _ -> "tenskills_item" },
                        ) { index, item ->
                            TenSkillsCenteredBlock { blockModifier ->
                                Column(modifier = blockModifier) {
                                    if (index > 0) GroupGap()
                                    TenSkillsItemRow(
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

        // 固定折叠顶栏：返回按钮 + 淡入小标题 + 右上角手动刷新。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .statusBarsPadding()
                .height(TenSkillsCollapsedTitleHeight)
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
                        val scrollPx = tenSkillsCollapseScrollPx(listState, collapseDistancePx)
                        val progress = collapsingTitleProgress(scrollPx, collapseDistancePx)
                        alpha = if (motionEnabled) progress else if (scrollPx > 0) 1f else 0f
                    },
            )
            RefreshAction(
                loading = state.tenSkillsSyncing,
                result = viewModel.tenSkillsFeedback.result,
                contentDescription = stringResource(R.string.action_refresh),
                onClick = viewModel::refreshTenSkills,
                modifier = Modifier.size(40.dp),
            )
        }
    }

    selectedItem?.let { item ->
        TenSkillsDetailSheet(
            item = item,
            onDismiss = { selectedItem = null },
        )
    }
}

@Composable
private fun TenSkillsCenteredBlock(
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
    ) {
        content(Modifier.widthIn(max = TenSkillsContentMaxWidth).fillMaxWidth())
    }
}

@Composable
private fun TenSkillsEmptyGuideCard(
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
                    imageVector = TabIcons.Trophy,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(32.dp),
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.academic_tenskills_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = when {
                    missingCredentials -> stringResource(R.string.tenskills_missing_credentials)
                    !errorText.isNullOrBlank() -> errorText
                    else -> stringResource(R.string.tenskills_empty_cache)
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
 * 主色容器大卡：左侧五育达标弧形仪表（中央总分 + 达标比，下方基础分），
 * 右侧五级排名紧凑药丸组，右上角「同步于」胶囊（离线时转错误语义色）。
 */
@Composable
private fun TenSkillsHeroCard(
    summary: TenSkillsSummary,
    syncedAt: String,
    stale: Boolean,
    gaugeEntered: Boolean,
    modifier: Modifier = Modifier,
) {
    val totalModules = if (summary.moduleCount > 0) summary.moduleCount else 5
    val rankEntries = remember(summary.rank) { tenSkillsRankEntries(summary.rank) }
    val rightRows = if (rankEntries.isNotEmpty()) {
        rankEntries
    } else {
        listOf(
            stringResource(R.string.tenskills_total_score_label) to formatTenSkillsScore(summary.totalScore),
            stringResource(R.string.tenskills_base_score_inline, "").trim() to formatTenSkillsScore(summary.baseScore),
            stringResource(R.string.tenskills_met_label, summary.metCount, totalModules) to "${summary.metCount}/$totalModules",
        )
    }

    Surface(
        shape = RoundedCornerShape(PageCorners.Card),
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
                    text = stringResource(R.string.tenskills_hero_title),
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
                            MaterialTheme.colorScheme.surfaceContainerHigh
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

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TenSkillsProgressGauge(
                        totalScore = summary.totalScore,
                        metCount = summary.metCount,
                        moduleCount = totalModules,
                        entered = gaugeEntered,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(
                            R.string.tenskills_base_score_inline,
                            formatTenSkillsScore(summary.baseScore),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                        maxLines = 1,
                    )
                }

                Spacer(Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    rightRows.forEachIndexed { index, (label, value) ->
                        if (index > 0) GroupGap()
                        val outer = PageCorners.Nested
                        val inner = PageCorners.GroupInner
                        val shape = when (groupPositionFor(index, rightRows.size)) {
                            GroupPosition.ONLY -> RoundedCornerShape(outer)
                            GroupPosition.FIRST -> RoundedCornerShape(topStart = outer, topEnd = outer, bottomEnd = inner, bottomStart = inner)
                            GroupPosition.MIDDLE -> RoundedCornerShape(inner)
                            GroupPosition.LAST -> RoundedCornerShape(topStart = inner, topEnd = inner, bottomEnd = outer, bottomStart = outer)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.78f))
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = value,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TenSkillsProgressGauge(
    totalScore: Double,
    metCount: Int,
    moduleCount: Int,
    entered: Boolean,
    modifier: Modifier = Modifier,
) {
    val fraction = tenSkillsMetFraction(metCount, moduleCount)
    val animated = animateFloatAsState(
        targetValue = if (entered) fraction else 0f,
        animationSpec = if (animationsEnabled()) {
            tween(durationMillis = 900, easing = FastOutSlowInEasing)
        } else {
            snap()
        },
        label = "tenSkillsMetArc",
    )
    val strokePx = with(LocalDensity.current) { TenSkillsGaugeStroke.toPx() }
    val trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f)
    val progressColor = MaterialTheme.colorScheme.onPrimaryContainer
    val scoreText = formatTenSkillsScore(totalScore)
    val description = stringResource(R.string.tenskills_met_a11y, scoreText, metCount, moduleCount)

    Box(
        modifier = modifier
            .size(TenSkillsGaugeSize)
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val diameter = size.minDimension - strokePx
            val topLeft = Offset(strokePx / 2f, strokePx / 2f)
            val arcSize = Size(diameter, diameter)
            val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)
            drawArc(
                color = trackColor,
                startAngle = TENSKILLS_GAUGE_START_ANGLE,
                sweepAngle = TENSKILLS_GAUGE_SWEEP_ANGLE,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke,
            )
            val progress = animated.value
            if (progress > 0.02f) {
                drawArc(
                    color = progressColor,
                    startAngle = TENSKILLS_GAUGE_START_ANGLE,
                    sweepAngle = TENSKILLS_GAUGE_SWEEP_ANGLE * progress,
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
                text = scoreText,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
            )
            Text(
                text = stringResource(R.string.tenskills_met_label, metCount, moduleCount),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TenSkillsWarningCard(
    warning: TenSkillsWarning,
    summary: TenSkillsSummary,
    modifier: Modifier = Modifier,
) {
    val totalModules = if (summary.moduleCount > 0) summary.moduleCount else 5
    val hasIssues = tenSkillsHasWarning(warning) || summary.metCount < totalModules

    if (!hasIssues) {
        Surface(
            shape = RoundedCornerShape(PageCorners.Card),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = modifier,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = TabIcons.CircleCheck,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.tenskills_warning_all_met_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Spacer(Modifier.height(2.dp))
                    val subtitle = buildString {
                        append(stringResource(R.string.tenskills_warning_all_met_body))
                        if (warning.asOfDate.isNotBlank()) {
                            append(" · ")
                            append(stringResource(R.string.tenskills_warning_as_of, warning.asOfDate))
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f),
                    )
                }
            }
        }
        return
    }

    Surface(
        shape = RoundedCornerShape(PageCorners.Card),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.88f),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = TabIcons.AlertTriangle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.tenskills_warning_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
                if (warning.asOfDate.isNotBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.12f),
                    ) {
                        Text(
                            text = stringResource(R.string.tenskills_warning_as_of, warning.asOfDate),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            if (warning.classCompletedCount > 0 || warning.classCompletedPercent.isNotBlank() || warning.stage.isNotBlank()) {
                val metaParts = buildList {
                    if (warning.stage.isNotBlank()) add(warning.stage)
                    if (warning.classCompletedCount > 0 || warning.classCompletedPercent.isNotBlank()) {
                        add(
                            stringResource(
                                R.string.tenskills_warning_class_progress,
                                warning.classCompletedCount,
                                warning.classCompletedPercent.ifBlank { "—" },
                            ),
                        )
                    }
                }
                Text(
                    text = metaParts.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                )
            }

            if (warning.missingScores.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.tenskills_warning_missing_scores),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        warning.missingScores.forEach { text ->
                            TenSkillsWarningChip(text = text)
                        }
                    }
                }
            }

            if (warning.missingRequired.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.tenskills_warning_missing_required),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        warning.missingRequired.forEach { text ->
                            TenSkillsWarningChip(text = text)
                        }
                    }
                }
            }

            if (warning.missingScores.isEmpty() && warning.missingRequired.isEmpty() && warning.summaryText.isNotBlank()) {
                Text(
                    text = warning.summaryText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

@Composable
private fun TenSkillsWarningChip(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.85f),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun TenSkillsModuleRow(
    module: TenSkillsModule,
    position: GroupPosition,
    entered: Boolean,
) {
    val targetProgress = tenSkillsModuleProgress(module.total, module.scoreLine)
    val animatedProgress by animateFloatAsState(
        targetValue = if (entered) targetProgress else 0f,
        animationSpec = if (animationsEnabled()) {
            tween(durationMillis = 700, easing = FastOutSlowInEasing)
        } else {
            snap()
        },
        label = "moduleProgress_${module.key}",
    )
    val moduleAccent = tenSkillsModuleAccentColor(module.name)

    GroupSurface(
        position = position,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(moduleAccent),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = module.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${formatTenSkillsScore(module.total)} / ${formatTenSkillsScore(module.scoreLine)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = if (module.met) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    },
                ) {
                    Text(
                        text = if (module.met) {
                            stringResource(R.string.tenskills_module_met)
                        } else {
                            stringResource(R.string.tenskills_module_deficit, formatTenSkillsScore(module.deficit))
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (module.met) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        },
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                }
            }

            // 平滑圆角线性进度条
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                if (animatedProgress > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(animatedProgress)
                            .clip(CircleShape)
                            .background(
                                if (module.met) MaterialTheme.colorScheme.primary else moduleAccent,
                            ),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        R.string.tenskills_module_bonus_deduction,
                        formatTenSkillsScore(module.bonus),
                        formatTenSkillsScore(module.deduction),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (module.statusText.isNotBlank()) {
                    Text(
                        text = module.statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun TenSkillsFilterSection(
    itemCount: Int,
    selectedKind: TenSkillsKindFilter,
    selectedModule: String,
    onSelectKind: (TenSkillsKindFilter) -> Unit,
    onSelectModule: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val kindOptions = listOf(
        SegmentedOption(TenSkillsKindFilter.ALL, stringResource(R.string.tenskills_kind_all)),
        SegmentedOption(TenSkillsKindFilter.REGULAR, stringResource(R.string.tenskills_kind_regular)),
        SegmentedOption(TenSkillsKindFilter.REQUIRED, stringResource(R.string.tenskills_kind_required)),
    )

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.tenskills_details_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Text(
                    text = stringResource(R.string.export_lessons_value, itemCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
        }

        ConnectedSegmentedGroup(
            options = kindOptions,
            selected = selectedKind,
            onSelect = onSelectKind,
            height = TenSkillsFilterControlHeight,
            selectedWeight = 1.12f,
            modifier = Modifier.fillMaxWidth(),
        )

        val moduleChips = listOf("" to stringResource(R.string.tenskills_kind_all)) +
            TEN_SKILLS_MODULE_FILTERS.map { it to it }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            moduleChips.forEach { (value, label) ->
                val selected = selectedModule == value
                val container by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    label = "moduleChipBg_$value",
                )
                val content by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    label = "moduleChipFg_$value",
                )
                Surface(
                    shape = CircleShape,
                    color = container,
                    onClick = { onSelectModule(value) },
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = content,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TenSkillsItemRow(
    item: TenSkillsItem,
    position: GroupPosition,
    onClick: () -> Unit,
) {
    val accent = tenSkillsModuleAccentColor(item.module)
    val badgeText = formatTenSkillsItemBadge(item.score, item.direction, item.kind)
    val isDeduction = isTenSkillsDeduction(item.score, item.direction)
    val isRequired = item.kind == "required"
    val primaryTitle = item.name.ifBlank { item.activity }
    val metaLine = listOf(item.awardedAt, item.level, item.award)
        .filter { it.isNotBlank() }
        .joinToString(" · ")

    GroupSurface(
        position = position,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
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
                    .height(36.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = primaryTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (item.module.isNotBlank()) {
                        TenSkillsMiniTag(text = item.module)
                    }
                    if (isRequired) {
                        TenSkillsMiniTag(text = stringResource(R.string.tenskills_item_kind_required))
                    } else if (item.subCategory.isNotBlank()) {
                        TenSkillsMiniTag(text = item.subCategory)
                    }
                }
                if (metaLine.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Surface(
                shape = RoundedCornerShape(TenSkillsScoreBadgeCorner),
                color = when {
                    isDeduction -> MaterialTheme.colorScheme.errorContainer
                    isRequired -> MaterialTheme.colorScheme.tertiaryContainer
                    else -> MaterialTheme.colorScheme.secondaryContainer
                },
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        isDeduction -> MaterialTheme.colorScheme.onErrorContainer
                        isRequired -> MaterialTheme.colorScheme.onTertiaryContainer
                        else -> MaterialTheme.colorScheme.onSecondaryContainer
                    },
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun TenSkillsMiniTag(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

private data class TenSkillsDetailField(
    val label: String,
    val value: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TenSkillsDetailSheet(
    item: TenSkillsItem,
    onDismiss: () -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val dash = stringResource(R.string.update_value_unknown)
    val badgeText = formatTenSkillsItemBadge(item.score, item.direction, item.kind)
    val isDeduction = isTenSkillsDeduction(item.score, item.direction)
    val isRequired = item.kind == "required"

    val bannerContainer = when {
        isDeduction -> MaterialTheme.colorScheme.errorContainer
        isRequired -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val bannerOnContainer = when {
        isDeduction -> MaterialTheme.colorScheme.onErrorContainer
        isRequired -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    val kindLabel = if (isRequired) {
        stringResource(R.string.tenskills_item_kind_required)
    } else {
        stringResource(R.string.tenskills_item_kind_regular)
    }

    val basicFields = listOf(
        TenSkillsDetailField(stringResource(R.string.tenskills_detail_module), item.module.ifBlank { dash }),
        TenSkillsDetailField(stringResource(R.string.tenskills_detail_subcategory), item.subCategory.ifBlank { dash }),
        TenSkillsDetailField(stringResource(R.string.tenskills_detail_kind), kindLabel),
        TenSkillsDetailField(stringResource(R.string.tenskills_detail_direction), item.direction.ifBlank { dash }),
        TenSkillsDetailField(stringResource(R.string.tenskills_detail_score), badgeText),
        TenSkillsDetailField(stringResource(R.string.tenskills_detail_awarded_at), item.awardedAt.ifBlank { dash }),
    )
    val extraFields = listOf(
        TenSkillsDetailField(stringResource(R.string.tenskills_detail_activity), item.activity),
        TenSkillsDetailField(stringResource(R.string.tenskills_detail_level), item.level),
        TenSkillsDetailField(stringResource(R.string.tenskills_detail_award), item.award),
        TenSkillsDetailField(stringResource(R.string.tenskills_detail_source), item.source),
    ).filter { it.value.isNotBlank() }

    ExpressiveModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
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
                        Text(
                            text = item.module.ifBlank { kindLabel },
                            style = MaterialTheme.typography.labelLarge,
                            color = bannerOnContainer.copy(alpha = 0.82f),
                        )
                        Surface(
                            shape = CircleShape,
                            color = bannerOnContainer.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = kindLabel,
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
                            text = item.name.ifBlank { item.activity },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = bannerOnContainer,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = bannerOnContainer,
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            TenSkillsDetailSection(
                title = stringResource(R.string.tenskills_sheet_section_basic),
                fields = basicFields,
            )

            if (extraFields.isNotEmpty() || item.note.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                TenSkillsDetailSection(
                    title = stringResource(R.string.tenskills_sheet_section_extra),
                    fields = extraFields,
                )
                if (item.note.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(PageCorners.Field))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.tenskills_detail_note),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = item.note,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun TenSkillsDetailSection(
    title: String,
    fields: List<TenSkillsDetailField>,
) {
    if (fields.isEmpty()) return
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
                    Column(
                        modifier = Modifier
                            .weight(1f)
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
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (rowFields.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun tenSkillsModuleAccentColor(moduleName: String): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return Color(courseBarColorArgb(moduleName.ifBlank { "十项全能" }, dark))
}
