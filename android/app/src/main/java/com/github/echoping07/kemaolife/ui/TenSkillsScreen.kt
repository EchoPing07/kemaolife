package com.github.echoping07.kemaolife.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.material3.LinearProgressIndicator as M3LinearProgressIndicator
import androidx.compose.material3.MaterialShapes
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
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.TenSkillsItem
import com.github.echoping07.kemaolife.data.TenSkillsModule
import com.github.echoping07.kemaolife.data.TenSkillsReport
import com.github.echoping07.kemaolife.data.TenSkillsSummary
import com.github.echoping07.kemaolife.data.TenSkillsWarning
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
import com.github.echoping07.kemaolife.ui.theme.courseBarColorArgb
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardDefaults as MiuixCardDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixHorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator as MiuixLinearProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults as MiuixProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TopAppBar as MiuixTopAppBar
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

private val TenSkillsGaugeSize = 124.dp
private val TenSkillsGaugeStroke = 11.dp
private const val TENSKILLS_GAUGE_START_ANGLE = 150f
private const val TENSKILLS_GAUGE_SWEEP_ANGLE = 240f

private data class TenSkillsDetailField(
    val label: String,
    val value: String,
    val multiLine: Boolean = false,
)

/**
 * 「教务 → 十项全能」二级页：
 * - 进入页面先立即渲染本地展示镜像 / `tenskills.report`（`CacheOnly`，0 请求），
 *   再复用「设置 → 教务 → 高级」最小查询间隔，以独立单调时钟节流自动同步一次 `tenskills.sync`；
 * - 切五育模块 / 类别筛选纯走本地 `tenskills.report`（0 请求）；
 * - 严守隐私白名单，不展示或持久化 `stuCard` / 学号 / 姓名等隐私字段。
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

    var showDetailSheet by remember { mutableStateOf(false) }
    var detailItem by remember { mutableStateOf<TenSkillsItem?>(null) }
    var gaugeEntered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { gaugeEntered = true }

    val report = state.tenSkills
    val missingCredentials =
        state.credentials.studentId.isBlank() || state.credentials.eduPassword.isBlank()
    val syncedAt = state.tenSkillsSyncedAt.ifBlank { report?.syncedAt.orEmpty() }
    val syncSubtitle = when {
        syncedAt.isBlank() -> null
        state.tenSkillsStale -> stringResource(R.string.data_stale_short, shortStamp(syncedAt))
        else -> stringResource(R.string.data_synced_at, shortStamp(syncedAt))
    }

    val openDetail: (TenSkillsItem) -> Unit = { item ->
        detailItem = item
        showDetailSheet = true
    }

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> TenSkillsMiuixScreen(
            state = state,
            viewModel = viewModel,
            report = report,
            missingCredentials = missingCredentials,
            syncSubtitle = syncSubtitle,
            gaugeEntered = gaugeEntered,
            showDetailSheet = showDetailSheet,
            detailItem = detailItem,
            onBack = onBack,
            onOpenEducationSettings = onOpenEducationSettings,
            onOpenDetail = openDetail,
            onDismissDetail = { showDetailSheet = false },
            onDetailCleared = { detailItem = null },
        )

        UiStyle.M3E -> TenSkillsM3EScreen(
            state = state,
            viewModel = viewModel,
            report = report,
            missingCredentials = missingCredentials,
            syncSubtitle = syncSubtitle,
            gaugeEntered = gaugeEntered,
            showDetailSheet = showDetailSheet,
            detailItem = detailItem,
            onBack = onBack,
            onOpenEducationSettings = onOpenEducationSettings,
            onOpenDetail = openDetail,
            onDismissDetail = {
                showDetailSheet = false
                detailItem = null
            },
        )
    }
}

// ---------------------------------------------------------------------------
// Miuix 侧实现
// ---------------------------------------------------------------------------

@Composable
private fun TenSkillsMiuixScreen(
    state: AppState,
    viewModel: AppViewModel,
    report: TenSkillsReport?,
    missingCredentials: Boolean,
    syncSubtitle: String?,
    gaugeEntered: Boolean,
    showDetailSheet: Boolean,
    detailItem: TenSkillsItem?,
    onBack: () -> Unit,
    onOpenEducationSettings: () -> Unit,
    onOpenDetail: (TenSkillsItem) -> Unit,
    onDismissDetail: () -> Unit,
    onDetailCleared: () -> Unit,
) {
    val listState = rememberLazyListState()
    val blurActive = LocalMiuixBlurActive.current
    val surfaceColor = MiuixTheme.colorScheme.surface
    val pageBackdrop = rememberKitBackdrop(enabled = blurActive, backgroundColor = surfaceColor)
    val useBlur = blurActive && pageBackdrop != null
    val scrollBehavior = MiuixScrollBehavior()
    val title = stringResource(R.string.academic_tenskills_title)

    val detailShow = showDetailSheet && detailItem != null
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
                    subtitleColor = if (state.tenSkillsStale) {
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
                        TenSkillsMiuixRefreshButton(
                            loading = state.tenSkillsSyncing,
                            result = viewModel.tenSkillsFeedback.result,
                            onClick = viewModel::refreshTenSkills,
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
                    report == null && (state.tenSkillsSyncing || state.tenSkillsLoading) -> {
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
                            TenSkillsMiuixEmptyGuideCard(
                                missingCredentials = missingCredentials,
                                errorText = state.tenSkillsError,
                                onRefresh = viewModel::refreshTenSkills,
                                onOpenEducationSettings = onOpenEducationSettings,
                            )
                        }
                    }

                    else -> {
                        item(key = "hero", contentType = "hero") {
                            TenSkillsMiuixHeroCard(
                                summary = report.summary,
                                gaugeEntered = gaugeEntered,
                            )
                        }

                        item(key = "warning", contentType = "warning") {
                            TenSkillsMiuixWarningCard(
                                warning = report.warning,
                                summary = report.summary,
                            )
                        }

                        if (report.summary.modules.isNotEmpty()) {
                            item(key = "modules_board", contentType = "modules_board") {
                                TenSkillsMiuixModulesBoard(
                                    modules = report.summary.modules,
                                    entered = gaugeEntered,
                                )
                            }
                        }

                        item(key = "filters", contentType = "filters") {
                            TenSkillsMiuixFilterSection(
                                itemCount = report.items.size,
                                selectedKind = state.tenSkillsKindFilter,
                                selectedModule = state.tenSkillsModuleFilter,
                                onSelectKind = viewModel::setTenSkillsKindFilter,
                                onSelectModule = viewModel::selectTenSkillsModule,
                            )
                        }

                        if (report.items.isEmpty()) {
                            item(key = "empty_filtered", contentType = "empty_filtered") {
                                TenSkillsMiuixEmptyFilteredCard()
                            }
                        } else {
                            itemsIndexed(
                                items = report.items,
                                key = { index, item ->
                                    "${item.kind}|${item.module}|${item.name}|${item.awardedAt}|$index"
                                },
                                contentType = { _, _ -> "tenskills_item" },
                            ) { _, item ->
                                TenSkillsMiuixItemCard(
                                    item = item,
                                    onClick = { onOpenDetail(item) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // 常驻组合树的详情 OverlayBottomSheet（无底部按钮）。
        TenSkillsMiuixDetailSheet(
            show = detailShow,
            item = detailItem,
            onDismissRequest = onDismissDetail,
            onDismissFinished = {
                if (detailGuard.shouldRunDismissCleanup(detailToken, latestDetailShow)) {
                    onDetailCleared()
                }
            },
        )
    }
}

@Composable
private fun TenSkillsMiuixRefreshButton(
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
private fun TenSkillsMiuixEmptyGuideCard(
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
                    imageVector = TabIcons.Trophy,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            MiuixText(
                text = stringResource(R.string.academic_tenskills_title),
                style = MiuixTheme.textStyles.title4,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(8.dp))
            MiuixText(
                text = when {
                    missingCredentials -> stringResource(R.string.tenskills_missing_credentials)
                    !errorText.isNullOrBlank() -> errorText
                    else -> stringResource(R.string.tenskills_empty_cache)
                },
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            StyleButton(
                text = if (missingCredentials) {
                    stringResource(R.string.grades_go_settings)
                } else {
                    stringResource(R.string.action_refresh)
                },
                onClick = if (missingCredentials) onOpenEducationSettings else onRefresh,
                variant = if (missingCredentials) StyleButtonVariant.SECONDARY else StyleButtonVariant.PRIMARY,
            )
        }
    }
}

@Composable
private fun TenSkillsMiuixHeroCard(
    summary: TenSkillsSummary,
    gaugeEntered: Boolean,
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

    MiuixCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
        insideMargin = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TenSkillsStaticGauge(
                    totalScore = summary.totalScore,
                    metCount = summary.metCount,
                    moduleCount = totalModules,
                    entered = gaugeEntered,
                    trackColor = MiuixTheme.colorScheme.secondaryContainer,
                    progressColor = MiuixTheme.colorScheme.primary,
                    centerContent = {
                        MiuixText(
                            text = formatTenSkillsScore(summary.totalScore),
                            style = MiuixTheme.textStyles.title1,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.onBackground,
                            maxLines = 1,
                        )
                        MiuixText(
                            text = stringResource(R.string.tenskills_met_label, summary.metCount, totalModules),
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                        )
                    },
                )
                Spacer(Modifier.height(4.dp))
                MiuixText(
                    text = stringResource(
                        R.string.tenskills_base_score_inline,
                        formatTenSkillsScore(summary.baseScore),
                    ),
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                )
            }

            Spacer(Modifier.width(14.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .squircleBackground(
                        color = MiuixTheme.colorScheme.secondaryContainer,
                        cornerRadius = 14.dp,
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                rightRows.forEach { (label, value) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        MiuixText(
                            text = label,
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(8.dp))
                        MiuixText(
                            text = value,
                            style = MiuixTheme.textStyles.body2,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TenSkillsMiuixWarningCard(
    warning: TenSkillsWarning,
    summary: TenSkillsSummary,
) {
    val semantic = LocalAppSemanticColors.current
    val totalModules = if (summary.moduleCount > 0) summary.moduleCount else 5
    val hasIssues = tenSkillsHasWarning(warning) || summary.metCount < totalModules

    if (!hasIssues) {
        MiuixCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 12.dp),
            colors = MiuixCardDefaults.defaultColors(
                color = semantic.successContainer,
                contentColor = semantic.onSuccessContainer,
            ),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiuixIcon(
                    imageVector = TabIcons.CircleCheck,
                    contentDescription = null,
                    tint = semantic.onSuccessContainer,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    MiuixText(
                        text = stringResource(R.string.tenskills_warning_all_met_title),
                        style = MiuixTheme.textStyles.headline2,
                        fontWeight = FontWeight.SemiBold,
                        color = semantic.onSuccessContainer,
                    )
                    Spacer(Modifier.height(2.dp))
                    val subtitle = buildString {
                        append(stringResource(R.string.tenskills_warning_all_met_body))
                        if (warning.asOfDate.isNotBlank()) {
                            append(" · ")
                            append(stringResource(R.string.tenskills_warning_as_of, warning.asOfDate))
                        }
                    }
                    MiuixText(
                        text = subtitle,
                        style = MiuixTheme.textStyles.footnote1,
                        color = semantic.onSuccessContainer.copy(alpha = 0.85f),
                    )
                }
            }
        }
        return
    }

    val defaultExpanded = warning.missingScores.isEmpty() && warning.missingRequired.isEmpty()
    var summaryExpanded by rememberSaveable(warning.summaryText, defaultExpanded) {
        mutableStateOf(defaultExpanded)
    }

    MiuixCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
        colors = MiuixCardDefaults.defaultColors(
            color = semantic.errorContainer,
            contentColor = semantic.onErrorContainer,
        ),
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MiuixIcon(
                        imageVector = TabIcons.AlertTriangle,
                        contentDescription = null,
                        tint = semantic.onErrorContainer,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    MiuixText(
                        text = stringResource(R.string.tenskills_warning_title),
                        style = MiuixTheme.textStyles.headline2,
                        fontWeight = FontWeight.Bold,
                        color = semantic.onErrorContainer,
                    )
                }
                if (warning.asOfDate.isNotBlank()) {
                    MiuixText(
                        text = stringResource(R.string.tenskills_warning_as_of, warning.asOfDate),
                        style = MiuixTheme.textStyles.footnote2,
                        color = semantic.onErrorContainer.copy(alpha = 0.85f),
                    )
                }
            }

            val metaLine = buildWarningMetaLine(warning)
            if (metaLine.isNotBlank()) {
                MiuixText(
                    text = metaLine,
                    style = MiuixTheme.textStyles.footnote1,
                    color = semantic.onErrorContainer.copy(alpha = 0.85f),
                )
            }

            if (warning.missingScores.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MiuixText(
                        text = stringResource(R.string.tenskills_warning_missing_scores),
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = FontWeight.SemiBold,
                        color = semantic.onErrorContainer,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        warning.missingScores.forEach { text ->
                            TenSkillsMiuixWarningTag(text = text, textColor = semantic.onErrorContainer)
                        }
                    }
                }
            }

            if (warning.missingRequired.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MiuixText(
                        text = stringResource(R.string.tenskills_warning_missing_required),
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = FontWeight.SemiBold,
                        color = semantic.onErrorContainer,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        warning.missingRequired.forEach { text ->
                            TenSkillsMiuixWarningTag(text = text, textColor = semantic.onErrorContainer)
                        }
                    }
                }
            }

            if (warning.summaryText.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { summaryExpanded = !summaryExpanded }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MiuixText(
                            text = if (summaryExpanded) {
                                stringResource(R.string.action_collapse)
                            } else {
                                stringResource(R.string.action_expand)
                            },
                            style = MiuixTheme.textStyles.footnote1,
                            fontWeight = FontWeight.SemiBold,
                            color = semantic.onErrorContainer,
                        )
                        Spacer(Modifier.width(4.dp))
                        MiuixIcon(
                            imageVector = TabIcons.ChevronDown,
                            contentDescription = null,
                            tint = semantic.onErrorContainer,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    AnimatedVisibility(visible = summaryExpanded) {
                        MiuixText(
                            text = warning.summaryText,
                            style = MiuixTheme.textStyles.footnote1,
                            color = semantic.onErrorContainer.copy(alpha = 0.9f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TenSkillsMiuixWarningTag(
    text: String,
    textColor: Color,
) {
    Box(
        modifier = Modifier
            .squircleBackground(
                color = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
                cornerRadius = 8.dp,
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        MiuixText(
            text = text,
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = FontWeight.Medium,
            color = textColor,
        )
    }
}

@Composable
private fun TenSkillsMiuixModulesBoard(
    modules: List<TenSkillsModule>,
    entered: Boolean,
) {
    val semantic = LocalAppSemanticColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        SmallTitle(text = stringResource(R.string.tenskills_modules_title))
        MiuixCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 12.dp),
        ) {
            modules.forEachIndexed { index, module ->
                if (index > 0) {
                    MiuixHorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                }
                val targetProgress = tenSkillsModuleProgress(module.total, module.scoreLine)
                val animatedProgress by animateFloatAsState(
                    targetValue = if (entered) targetProgress else 0f,
                    animationSpec = if (animationsEnabled()) {
                        tween(durationMillis = 650, easing = FastOutSlowInEasing)
                    } else {
                        snap()
                    },
                    label = "miuixModuleProgress_${module.key}",
                )
                val accent = tenSkillsModuleAccentColor(module.name)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(accent),
                        )
                        Spacer(Modifier.width(8.dp))
                        MiuixText(
                            text = module.name,
                            style = MiuixTheme.textStyles.headline2,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f),
                        )
                        MiuixText(
                            text = "${formatTenSkillsScore(module.total)} / ${formatTenSkillsScore(module.scoreLine)}",
                            style = MiuixTheme.textStyles.body2,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .squircleBackground(
                                    color = if (module.met) semantic.successContainer else semantic.errorContainer,
                                    cornerRadius = 8.dp,
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            MiuixText(
                                text = if (module.met) {
                                    stringResource(R.string.tenskills_module_met)
                                } else {
                                    stringResource(R.string.tenskills_module_deficit, formatTenSkillsScore(module.deficit))
                                },
                                style = MiuixTheme.textStyles.footnote2,
                                fontWeight = FontWeight.SemiBold,
                                color = if (module.met) semantic.onSuccessContainer else semantic.onErrorContainer,
                            )
                        }
                    }

                    MiuixLinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier.fillMaxWidth(),
                        height = 6.dp,
                        colors = MiuixProgressIndicatorDefaults.progressIndicatorColors(
                            foregroundColor = if (module.met) MiuixTheme.colorScheme.primary else accent,
                            backgroundColor = MiuixTheme.colorScheme.secondaryContainer,
                        ),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MiuixText(
                            text = stringResource(
                                R.string.tenskills_module_bonus_deduction,
                                formatTenSkillsScore(module.bonus),
                                formatTenSkillsScore(module.deduction),
                            ),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        if (module.statusText.isNotBlank()) {
                            MiuixText(
                                text = module.statusText,
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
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
private fun TenSkillsMiuixFilterSection(
    itemCount: Int,
    selectedKind: TenSkillsKindFilter,
    selectedModule: String,
    onSelectKind: (TenSkillsKindFilter) -> Unit,
    onSelectModule: (String) -> Unit,
) {
    val kindTabs = listOf(
        stringResource(R.string.tenskills_kind_all),
        stringResource(R.string.tenskills_kind_regular),
        stringResource(R.string.tenskills_kind_required),
    )
    val selectedIndex = when (selectedKind) {
        TenSkillsKindFilter.ALL -> 0
        TenSkillsKindFilter.REGULAR -> 1
        TenSkillsKindFilter.REQUIRED -> 2
    }
    val moduleChips = listOf("" to stringResource(R.string.tenskills_kind_all)) +
        TEN_SKILLS_MODULE_FILTERS.map { it to it }

    Column(modifier = Modifier.fillMaxWidth()) {
        SmallTitle(
            text = "${stringResource(R.string.tenskills_details_title)} · ${stringResource(R.string.export_lessons_value, itemCount)}",
        )
        TabRowWithContour(
            tabs = kindTabs,
            selectedTabIndex = selectedIndex,
            onTabSelected = { index ->
                val target = when (index) {
                    1 -> TenSkillsKindFilter.REGULAR
                    2 -> TenSkillsKindFilter.REQUIRED
                    else -> TenSkillsKindFilter.ALL
                }
                onSelectKind(target)
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 10.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            moduleChips.forEach { (value, label) ->
                val selected = selectedModule == value
                Box(
                    modifier = Modifier
                        .squircleBackground(
                            color = if (selected) {
                                MiuixTheme.colorScheme.tertiaryContainer
                            } else {
                                MiuixTheme.colorScheme.surfaceContainer
                            },
                            cornerRadius = 12.dp,
                        )
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            onClick = { onSelectModule(value) },
                        )
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    MiuixText(
                        text = label,
                        style = MiuixTheme.textStyles.body2,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) {
                            MiuixTheme.colorScheme.primary
                        } else {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun TenSkillsMiuixEmptyFilteredCard() {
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
                imageVector = TabIcons.Trophy,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                modifier = Modifier.size(32.dp),
            )
            MiuixText(
                text = stringResource(R.string.tenskills_empty_filtered),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun TenSkillsMiuixItemCard(
    item: TenSkillsItem,
    onClick: () -> Unit,
) {
    val semantic = LocalAppSemanticColors.current
    val accent = tenSkillsModuleAccentColor(item.module)
    val badgeText = formatTenSkillsItemBadge(item.score, item.direction, item.kind)
    val isDeduction = isTenSkillsDeduction(item.score, item.direction)
    val isRequired = item.kind == "required"
    val primaryTitle = item.name.ifBlank { item.activity }
    val tagParts = buildList {
        if (item.module.isNotBlank()) add(item.module)
        if (isRequired) {
            add(stringResource(R.string.tenskills_item_kind_required))
        } else if (item.subCategory.isNotBlank()) {
            add(item.subCategory)
        }
    }
    val metaLine = listOf(item.awardedAt, item.level, item.award)
        .filter { it.isNotBlank() }
        .joinToString(" · ")

    MiuixCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 8.dp),
        onClick = onClick,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 13.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                MiuixText(
                    text = primaryTitle,
                    style = MiuixTheme.textStyles.headline2,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (tagParts.isNotEmpty()) {
                    Spacer(Modifier.height(3.dp))
                    MiuixText(
                        text = tagParts.joinToString(" · "),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (metaLine.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    MiuixText(
                        text = metaLine,
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            val badgeBg = when {
                isDeduction -> semantic.errorContainer
                isRequired -> semantic.infoContainer
                else -> MiuixTheme.colorScheme.secondaryContainer
            }
            val badgeFg = when {
                isDeduction -> semantic.onErrorContainer
                isRequired -> semantic.onInfoContainer
                else -> MiuixTheme.colorScheme.onBackground
            }
            Box(
                modifier = Modifier
                    .squircleBackground(color = badgeBg, cornerRadius = 10.dp)
                    .padding(horizontal = 11.dp, vertical = 6.dp),
            ) {
                MiuixText(
                    text = badgeText,
                    style = MiuixTheme.textStyles.body2,
                    fontWeight = FontWeight.Bold,
                    color = badgeFg,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun TenSkillsMiuixDetailSheet(
    show: Boolean,
    item: TenSkillsItem?,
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
            val badgeText = formatTenSkillsItemBadge(item.score, item.direction, item.kind)
            val isDeduction = isTenSkillsDeduction(item.score, item.direction)
            val isRequired = item.kind == "required"
            val kindLabel = if (isRequired) {
                stringResource(R.string.tenskills_item_kind_required)
            } else {
                stringResource(R.string.tenskills_item_kind_regular)
            }
            val basicFields = buildTenSkillsBasicFields(item, kindLabel, badgeText, dash)
            val extraFields = buildTenSkillsExtraFields(item)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = screenHeight * 0.72f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 16.dp),
            ) {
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
                        MiuixText(
                            text = item.module.ifBlank { kindLabel },
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Box(
                            modifier = Modifier
                                .squircleBackground(
                                    color = when {
                                        isDeduction -> semantic.errorContainer
                                        isRequired -> semantic.infoContainer
                                        else -> MiuixTheme.colorScheme.tertiaryContainer
                                    },
                                    cornerRadius = 8.dp,
                                )
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                        ) {
                            MiuixText(
                                text = kindLabel,
                                style = MiuixTheme.textStyles.footnote2,
                                fontWeight = FontWeight.SemiBold,
                                color = when {
                                    isDeduction -> semantic.onErrorContainer
                                    isRequired -> semantic.onInfoContainer
                                    else -> MiuixTheme.colorScheme.primary
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        MiuixText(
                            text = item.name.ifBlank { item.activity },
                            style = MiuixTheme.textStyles.title3,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(12.dp))
                        MiuixText(
                            text = badgeText,
                            style = MiuixTheme.textStyles.title2,
                            fontWeight = FontWeight.Bold,
                            color = if (isDeduction) semantic.error else MiuixTheme.colorScheme.primary,
                            maxLines = 1,
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                TenSkillsMiuixDetailGroup(
                    title = stringResource(R.string.tenskills_sheet_section_basic),
                    fields = basicFields,
                )
                if (extraFields.isNotEmpty() || item.note.isNotBlank()) {
                    val mergedExtras = extraFields + if (item.note.isNotBlank()) {
                        listOf(
                            TenSkillsDetailField(
                                label = stringResource(R.string.tenskills_detail_note),
                                value = item.note,
                                multiLine = true,
                            ),
                        )
                    } else {
                        emptyList()
                    }
                    TenSkillsMiuixDetailGroup(
                        title = stringResource(R.string.tenskills_sheet_section_extra),
                        fields = mergedExtras,
                    )
                }
            }
        }
    }
}

@Composable
private fun TenSkillsMiuixDetailGroup(
    title: String,
    fields: List<TenSkillsDetailField>,
) {
    if (fields.isEmpty()) return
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
                    maxLines = if (field.multiLine) 6 else 2,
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

private val TenSkillsM3EGaugeSize = 132.dp
private val TenSkillsM3EGaugeStroke = 12.dp
private val TenSkillsRankBentoGap = 4.dp
private val TenSkillsRankBentoOuterCorner = 24.dp
private val TenSkillsRankBentoInnerCorner = 8.dp
private const val TENSKILLS_PAGE_OVERVIEW = 0
private const val TENSKILLS_PAGE_DETAILS = 1

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TenSkillsM3EScreen(
    state: AppState,
    viewModel: AppViewModel,
    report: TenSkillsReport?,
    missingCredentials: Boolean,
    syncSubtitle: String?,
    gaugeEntered: Boolean,
    showDetailSheet: Boolean,
    detailItem: TenSkillsItem?,
    onBack: () -> Unit,
    onOpenEducationSettings: () -> Unit,
    onOpenDetail: (TenSkillsItem) -> Unit,
    onDismissDetail: () -> Unit,
) {
    val overviewListState = rememberLazyListState()
    val detailListState = rememberLazyListState()
    val emptyListState = rememberLazyListState()
    val pagerState = rememberPagerState(initialPage = TENSKILLS_PAGE_OVERVIEW) { 2 }
    val scope = rememberCoroutineScope()
    val motionScheme = MaterialTheme.motionScheme
    val animOn = animationsEnabled()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val title = stringResource(R.string.academic_tenskills_title)

    val switchToPage: (Int) -> Unit = { targetPage ->
        scope.launch {
            if (animOn) {
                pagerState.animateScrollToPage(
                    page = targetPage,
                    animationSpec = motionScheme.defaultSpatialSpec(),
                )
            } else {
                pagerState.scrollToPage(targetPage)
            }
        }
    }

    val barScrolled by remember(scrollBehavior) {
        derivedStateOf { scrollBehavior.state.overlappedFraction > 0.01f }
    }
    val switcherBg by animateColorAsState(
        targetValue = if (barScrolled) {
            MaterialTheme.colorScheme.surfaceContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        animationSpec = if (animOn) motionScheme.fastEffectsSpec() else snap(),
        label = "tenSkillsM3ESwitcherBg",
    )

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
                            color = if (state.tenSkillsStale) {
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
                    TenSkillsM3ERefreshButton(
                        loading = state.tenSkillsSyncing,
                        result = viewModel.tenSkillsFeedback.result,
                        onClick = viewModel::refreshTenSkills,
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
        if (report == null) {
            val emptyContentPadding = rememberDynamicContentPadding(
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
                    state = emptyListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = KitMaxContentWidth)
                        .styleVerticalScrollBar(scrollState = emptyListState, trackPadding = emptyContentPadding)
                        .consumeWindowInsets(innerPadding),
                    contentPadding = emptyContentPadding,
                ) {
                    if (state.tenSkillsSyncing || state.tenSkillsLoading) {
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
                    } else {
                        item(key = "empty_cache", contentType = "empty_cache") {
                            TenSkillsM3EEmptyGuideCard(
                                missingCredentials = missingCredentials,
                                errorText = state.tenSkillsError,
                                onRefresh = viewModel::refreshTenSkills,
                                onOpenEducationSettings = onOpenEducationSettings,
                            )
                        }
                    }
                }
            }
        } else {
            val topOnlyPadding = remember(innerPadding) {
                object : PaddingValues {
                    override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp = 0.dp
                    override fun calculateTopPadding(): Dp = innerPadding.calculateTopPadding()
                    override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp = 0.dp
                    override fun calculateBottomPadding(): Dp = 0.dp
                }
            }
            val horizontalOnlyPadding = remember(innerPadding) {
                object : PaddingValues {
                    override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp =
                        innerPadding.calculateLeftPadding(layoutDirection)
                    override fun calculateTopPadding(): Dp = 0.dp
                    override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp =
                        innerPadding.calculateRightPadding(layoutDirection)
                    override fun calculateBottomPadding(): Dp = 0.dp
                }
            }
            val pageInnerPadding = remember(innerPadding) {
                object : PaddingValues {
                    override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp =
                        innerPadding.calculateLeftPadding(layoutDirection)
                    override fun calculateTopPadding(): Dp = 0.dp
                    override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp =
                        innerPadding.calculateRightPadding(layoutDirection)
                    override fun calculateBottomPadding(): Dp = innerPadding.calculateBottomPadding()
                }
            }
            val pageContentPadding = rememberDynamicContentPadding(
                innerPadding = pageInnerPadding,
                extraStart = 16.dp,
                extraTop = 6.dp,
                extraEnd = 16.dp,
                extraBottom = 24.dp,
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(topOnlyPadding),
            ) {
                // 顶部吸顶「总览 / 详细」切换器，背景随 TopAppBar 折叠态平滑过渡。
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(switcherBg)
                        .padding(horizontalOnlyPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    TenSkillsM3EPageSwitcher(
                        selectedPage = pagerState.currentPage,
                        onSelectPage = switchToPage,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = KitMaxContentWidth)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }

                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .consumeWindowInsets(innerPadding),
                ) { page ->
                    when (page) {
                        TENSKILLS_PAGE_OVERVIEW -> {
                            val rankEntries = remember(report.summary.rank) {
                                tenSkillsRankEntries(report.summary.rank)
                            }
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                LazyColumn(
                                    state = overviewListState,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .widthIn(max = KitMaxContentWidth)
                                        .styleVerticalScrollBar(
                                            scrollState = overviewListState,
                                            trackPadding = pageContentPadding,
                                        ),
                                    contentPadding = pageContentPadding,
                                ) {
                                    item(key = "hero", contentType = "hero") {
                                        TenSkillsM3EHeroCard(
                                            summary = report.summary,
                                            gaugeEntered = gaugeEntered,
                                        )
                                    }

                                    if (rankEntries.isNotEmpty()) {
                                        item(key = "rank_bento", contentType = "rank_bento") {
                                            TenSkillsM3ERankBento(
                                                entries = rankEntries,
                                                modifier = Modifier.padding(top = 12.dp),
                                            )
                                        }
                                    }

                                    item(key = "warning", contentType = "warning") {
                                        TenSkillsM3EWarningCard(
                                            warning = report.warning,
                                            summary = report.summary,
                                            modifier = Modifier.padding(top = 12.dp),
                                        )
                                    }

                                    if (report.summary.modules.isNotEmpty()) {
                                        item(key = "modules_header", contentType = "section_header") {
                                            Text(
                                                text = stringResource(R.string.tenskills_modules_title),
                                                style = MaterialTheme.typography.labelLargeEmphasized,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp),
                                            )
                                        }

                                        itemsIndexed(
                                            items = report.summary.modules,
                                            key = { index, module -> "mod_${module.key}_$index" },
                                            contentType = { _, _ -> "module_item" },
                                        ) { index, module ->
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                if (index > 0) {
                                                    Spacer(Modifier.height(KitM3EGroupMetrics.SegmentedGap))
                                                }
                                                TenSkillsM3EModuleRow(
                                                    module = module,
                                                    position = groupPositionFor(index, report.summary.modules.size),
                                                    entered = gaugeEntered,
                                                    onClick = {
                                                        viewModel.selectTenSkillsModule(module.name)
                                                        scope.launch {
                                                            detailListState.scrollToItem(0)
                                                            if (animOn) {
                                                                pagerState.animateScrollToPage(
                                                                    page = TENSKILLS_PAGE_DETAILS,
                                                                    animationSpec = motionScheme.defaultSpatialSpec(),
                                                                )
                                                            } else {
                                                                pagerState.scrollToPage(TENSKILLS_PAGE_DETAILS)
                                                            }
                                                        }
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                LazyColumn(
                                    state = detailListState,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .widthIn(max = KitMaxContentWidth)
                                        .styleVerticalScrollBar(
                                            scrollState = detailListState,
                                            trackPadding = pageContentPadding,
                                        ),
                                    contentPadding = pageContentPadding,
                                ) {
                                    item(key = "filters", contentType = "filters") {
                                        TenSkillsM3EFilterSection(
                                            itemCount = report.items.size,
                                            selectedKind = state.tenSkillsKindFilter,
                                            selectedModule = state.tenSkillsModuleFilter,
                                            onSelectKind = viewModel::setTenSkillsKindFilter,
                                            onSelectModule = viewModel::selectTenSkillsModule,
                                            modifier = Modifier.padding(bottom = 10.dp),
                                        )
                                    }

                                    if (report.items.isEmpty()) {
                                        item(key = "empty_filtered", contentType = "empty_filtered") {
                                            TenSkillsM3EEmptyFilteredCard()
                                        }
                                    } else {
                                        itemsIndexed(
                                            items = report.items,
                                            key = { index, item ->
                                                "${item.kind}|${item.module}|${item.name}|${item.awardedAt}|$index"
                                            },
                                            contentType = { _, _ -> "tenskills_item" },
                                        ) { index, item ->
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                if (index > 0) {
                                                    Spacer(Modifier.height(KitM3EGroupMetrics.SegmentedGap))
                                                }
                                                TenSkillsM3EItemRow(
                                                    item = item,
                                                    position = groupPositionFor(index, report.items.size),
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
    }

    if (showDetailSheet && detailItem != null) {
        TenSkillsM3EDetailSheet(
            item = detailItem,
            onDismissRequest = onDismissDetail,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun TenSkillsM3EPageSwitcher(
    selectedPage: Int,
    onSelectPage: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pages = listOf("总览", "详细")
    val colorSpec = if (animationsEnabled()) {
        MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    } else {
        snap()
    }

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        pages.forEachIndexed { index, label ->
            val checked = selectedPage == index
            val shapes = when (index) {
                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                else -> ButtonGroupDefaults.connectedTrailingButtonShapes()
            }
            val containerColor by animateColorAsState(
                targetValue = if (checked) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                animationSpec = colorSpec,
                label = "tenSkillsPageTabBg_$index",
            )
            val contentColor by animateColorAsState(
                targetValue = if (checked) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = colorSpec,
                label = "tenSkillsPageTabFg_$index",
            )
            ToggleButton(
                checked = checked,
                onCheckedChange = { isChecked -> if (isChecked) onSelectPage(index) },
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
                )
            }
        }
    }
}

@Composable
private fun TenSkillsM3ERefreshButton(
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
private fun TenSkillsM3EEmptyGuideCard(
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
                    imageVector = TabIcons.Trophy,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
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

/**
 * MD3E `32.dp` `primaryContainer` Hero 仪表卡：
 * 左侧 `132.dp` 240° 粗描边圆头静态弧形仪表表达 `metCount / moduleCount`（不套波浪）+ `displaySmallEmphasized` 总分；
 * 右侧舒展展示第二课堂总分、基础分、达标模块摘要，并在存在班级排名时以同心 `16.dp` 胶囊点缀。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TenSkillsM3EHeroCard(
    summary: TenSkillsSummary,
    gaugeEntered: Boolean,
) {
    val totalModules = if (summary.moduleCount > 0) summary.moduleCount else 5
    val remainingCount = (totalModules - summary.metCount).coerceAtLeast(0)
    val summaryLine = if (remainingCount == 0) {
        "五育模块已全部达标"
    } else {
        "尚有 $remainingCount 项待补齐"
    }
    val classRank = summary.rank.classRank

    Surface(
        shape = MaterialTheme.shapes.extraLargeIncreased,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TenSkillsM3EStaticGauge(
                totalScore = summary.totalScore,
                metCount = summary.metCount,
                moduleCount = totalModules,
                entered = gaugeEntered,
                trackColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                progressColor = MaterialTheme.colorScheme.primary,
                centerContent = {
                    Text(
                        text = formatTenSkillsScore(summary.totalScore),
                        style = MaterialTheme.typography.displaySmallEmphasized,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                    )
                    Text(
                        text = "已达标 ${summary.metCount}/$totalModules",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                        maxLines = 1,
                    )
                },
            )

            Spacer(Modifier.width(16.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "第二课堂总分",
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(
                        R.string.tenskills_base_score_inline,
                        formatTenSkillsScore(summary.baseScore),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = summaryLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (classRank.isNotBlank()) {
                    // 光学同心 `16.dp`（32dp - 16dp）班级排名胶囊。
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "班级",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            Text(
                                text = classRank,
                                style = MaterialTheme.typography.labelLargeEmphasized,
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

/**
 * MD3E `132.dp` 240° 粗描边圆头静态弧形达标仪表（动效走 `motionScheme.slowEffectsSpec`）。
 */
@Composable
private fun TenSkillsM3EStaticGauge(
    totalScore: Double,
    metCount: Int,
    moduleCount: Int,
    entered: Boolean,
    trackColor: Color,
    progressColor: Color,
    modifier: Modifier = Modifier,
    centerContent: @Composable () -> Unit,
) {
    val fraction = tenSkillsMetFraction(metCount, moduleCount)
    val animated = animateFloatAsState(
        targetValue = if (entered) fraction else 0f,
        animationSpec = if (animationsEnabled()) {
            MaterialTheme.motionScheme.slowEffectsSpec()
        } else {
            snap()
        },
        label = "tenSkillsM3EStaticMetArc",
    )
    val strokePx = with(LocalDensity.current) { TenSkillsM3EGaugeStroke.toPx() }
    val scoreText = formatTenSkillsScore(totalScore)
    val description = stringResource(R.string.tenskills_met_a11y, scoreText, metCount, moduleCount)

    Box(
        modifier = modifier
            .size(TenSkillsM3EGaugeSize)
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
            val progress = animated.value.coerceIn(0f, 1f)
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
            centerContent()
        }
    }
}

/**
 * 五级排名 Bento 拼块带（`4.dp` 窄缝、外角 `24.dp` / 内角 `8.dp`），按非空条数自动排为 1 或 2 行。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TenSkillsM3ERankBento(
    entries: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
) {
    if (entries.isEmpty()) return
    val rows: List<List<Pair<String, String>>> = when (entries.size) {
        1, 2, 3 -> listOf(entries)
        4 -> listOf(entries.take(2), entries.drop(2))
        else -> listOf(entries.take(3), entries.drop(3))
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(TenSkillsRankBentoGap),
    ) {
        rows.forEachIndexed { rowIndex, rowEntries ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TenSkillsRankBentoGap),
            ) {
                rowEntries.forEachIndexed { colIndex, (label, value) ->
                    Surface(
                        shape = tenSkillsBentoShape(
                            row = rowIndex,
                            rowCount = rows.size,
                            col = colIndex,
                            colCount = rowEntries.size,
                            outerCorner = TenSkillsRankBentoOuterCorner,
                            innerCorner = TenSkillsRankBentoInnerCorner,
                        ),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            Text(
                                text = value,
                                style = MaterialTheme.typography.titleLargeEmphasized,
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

private fun tenSkillsBentoShape(
    row: Int,
    rowCount: Int,
    col: Int,
    colCount: Int,
    outerCorner: Dp = TenSkillsRankBentoOuterCorner,
    innerCorner: Dp = TenSkillsRankBentoInnerCorner,
): RoundedCornerShape = RoundedCornerShape(
    topStart = if (row == 0 && col == 0) outerCorner else innerCorner,
    topEnd = if (row == 0 && col == colCount - 1) outerCorner else innerCorner,
    bottomEnd = if (row == rowCount - 1 && col == colCount - 1) outerCorner else innerCorner,
    bottomStart = if (row == rowCount - 1 && col == 0) outerCorner else innerCorner,
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TenSkillsM3EWarningCard(
    warning: TenSkillsWarning,
    summary: TenSkillsSummary,
    modifier: Modifier = Modifier,
) {
    val totalModules = if (summary.moduleCount > 0) summary.moduleCount else 5
    val hasIssues = tenSkillsHasWarning(warning) || summary.metCount < totalModules

    if (!hasIssues) {
        // 全部达标：secondaryContainer + MaterialShapes.Flower 表现性徽章。
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(MaterialShapes.Flower.toShape())
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = TabIcons.CircleCheck,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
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
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                    )
                }
            }
        }
        return
    }

    val defaultExpanded = warning.missingScores.isEmpty() && warning.missingRequired.isEmpty()
    var summaryExpanded by rememberSaveable(warning.summaryText, defaultExpanded) {
        mutableStateOf(defaultExpanded)
    }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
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

            val metaLine = buildWarningMetaLine(warning)
            if (metaLine.isNotBlank()) {
                Text(
                    text = metaLine,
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
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        warning.missingScores.forEach { text ->
                            TenSkillsM3EWarningChip(text = text)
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
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        warning.missingRequired.forEach { text ->
                            TenSkillsM3EWarningChip(text = text)
                        }
                    }
                }
            }

            if (warning.summaryText.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { summaryExpanded = !summaryExpanded }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (summaryExpanded) {
                                stringResource(R.string.action_collapse)
                            } else {
                                stringResource(R.string.action_expand)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = TabIcons.ChevronDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    val animOn = animationsEnabled()
                    val motionScheme = MaterialTheme.motionScheme
                    AnimatedVisibility(
                        visible = summaryExpanded,
                        enter = if (animOn) {
                            expandVertically(motionScheme.defaultSpatialSpec()) +
                                fadeIn(motionScheme.defaultEffectsSpec())
                        } else {
                            EnterTransition.None
                        },
                        exit = if (animOn) {
                            shrinkVertically(motionScheme.defaultSpatialSpec()) +
                                fadeOut(motionScheme.defaultEffectsSpec())
                        } else {
                            ExitTransition.None
                        },
                    ) {
                        Text(
                            text = warning.summaryText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TenSkillsM3EWarningChip(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f),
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
private fun TenSkillsM3EModuleRow(
    module: TenSkillsModule,
    position: GroupPosition,
    entered: Boolean,
    onClick: () -> Unit,
) {
    val targetProgress = tenSkillsModuleProgress(module.total, module.scoreLine)
    val animatedProgress by animateFloatAsState(
        targetValue = if (entered) targetProgress else 0f,
        animationSpec = if (animationsEnabled()) {
            MaterialTheme.motionScheme.defaultEffectsSpec()
        } else {
            snap()
        },
        label = "m3eModuleProgress_${module.key}",
    )
    val accent = tenSkillsModuleAccentColor(module.name)

    StyleGroupItem(
        position = position,
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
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
                        .background(accent),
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
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = TabIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp),
                )
            }

            // 静态加粗圆头 LinearProgressIndicator（含官方 4dp stop indicator，不套波浪动效）。
            M3LinearProgressIndicator(
                progress = { animatedProgress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp),
                color = if (module.met) MaterialTheme.colorScheme.primary else accent,
                trackColor = MaterialTheme.colorScheme.secondaryContainer,
                strokeCap = StrokeCap.Round,
            )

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

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun TenSkillsM3EFilterSection(
    itemCount: Int,
    selectedKind: TenSkillsKindFilter,
    selectedModule: String,
    onSelectKind: (TenSkillsKindFilter) -> Unit,
    onSelectModule: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val kindOptions = listOf(
        TenSkillsKindFilter.ALL to stringResource(R.string.tenskills_kind_all),
        TenSkillsKindFilter.REGULAR to stringResource(R.string.tenskills_kind_regular),
        TenSkillsKindFilter.REQUIRED to stringResource(R.string.tenskills_kind_required),
    )
    val moduleChips = listOf("" to stringResource(R.string.tenskills_kind_all)) +
        TEN_SKILLS_MODULE_FILTERS.map { it to it }

    val colorSpec = if (animationsEnabled()) {
        MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    } else {
        snap()
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                kindOptions.forEachIndexed { index, (kind, label) ->
                    val checked = kind == selectedKind
                    val shapes = when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        kindOptions.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    }
                    val containerColor by animateColorAsState(
                        targetValue = if (checked) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        animationSpec = colorSpec,
                        label = "tenSkillsKindBg_$index",
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (checked) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = colorSpec,
                        label = "tenSkillsKindFg_$index",
                    )
                    ToggleButton(
                        checked = checked,
                        onCheckedChange = { isChecked -> if (isChecked) onSelectKind(kind) },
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
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Text(
                    text = stringResource(R.string.export_lessons_value, itemCount),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            moduleChips.forEach { (value, label) ->
                val selected = selectedModule == value
                FilterChip(
                    selected = selected,
                    onClick = { onSelectModule(value) },
                    label = {
                        Text(
                            text = label,
                            style = if (selected) {
                                MaterialTheme.typography.labelLargeEmphasized
                            } else {
                                MaterialTheme.typography.labelLarge
                            },
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun TenSkillsM3EEmptyFilteredCard() {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = TabIcons.Trophy,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = stringResource(R.string.tenskills_empty_filtered),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TenSkillsM3EItemRow(
    item: TenSkillsItem,
    position: GroupPosition,
    onClick: () -> Unit,
) {
    val accent = tenSkillsModuleAccentColor(item.module)
    val badgeText = formatTenSkillsItemBadge(item.score, item.direction, item.kind)
    val isDeduction = isTenSkillsDeduction(item.score, item.direction)
    val isRequired = item.kind == "required"
    val primaryTitle = item.name.ifBlank { item.activity }
    val secondaryParts = buildList {
        if (item.module.isNotBlank()) add(item.module)
        if (isRequired) {
            add(stringResource(R.string.tenskills_item_kind_required))
        } else if (item.subCategory.isNotBlank()) {
            add(item.subCategory)
        }
        if (item.awardedAt.isNotBlank()) add(item.awardedAt)
        if (item.level.isNotBlank()) add(item.level)
        if (item.award.isNotBlank()) add(item.award)
    }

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
                if (secondaryParts.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = secondaryParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Surface(
                shape = when {
                    isDeduction -> MaterialTheme.shapes.medium
                    else -> CircleShape
                },
                color = when {
                    isDeduction -> MaterialTheme.colorScheme.errorContainer
                    isRequired -> MaterialTheme.colorScheme.tertiaryContainer
                    else -> MaterialTheme.colorScheme.secondaryContainer
                },
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.titleSmallEmphasized,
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TenSkillsM3EDetailSheet(
    item: TenSkillsItem,
    onDismissRequest: () -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val dash = stringResource(R.string.update_value_unknown)
    val badgeText = formatTenSkillsItemBadge(item.score, item.direction, item.kind)
    val isDeduction = isTenSkillsDeduction(item.score, item.direction)
    val isRequired = item.kind == "required"
    val kindLabel = if (isRequired) {
        stringResource(R.string.tenskills_item_kind_required)
    } else {
        stringResource(R.string.tenskills_item_kind_regular)
    }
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
    val basicFields = buildTenSkillsBasicFields(item, kindLabel, badgeText, dash)
    val extraFields = buildTenSkillsExtraFields(item) + if (item.note.isNotBlank()) {
        listOf(
            TenSkillsDetailField(
                label = stringResource(R.string.tenskills_detail_note),
                value = item.note,
                multiLine = true,
            ),
        )
    } else {
        emptyList()
    }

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
                            style = MaterialTheme.typography.headlineMediumEmphasized,
                            color = bannerOnContainer,
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            TenSkillsM3EDetailGroup(
                title = stringResource(R.string.tenskills_sheet_section_basic),
                fields = basicFields,
            )
            if (extraFields.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                TenSkillsM3EDetailGroup(
                    title = stringResource(R.string.tenskills_sheet_section_extra),
                    fields = extraFields,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TenSkillsM3EDetailGroup(
    title: String,
    fields: List<TenSkillsDetailField>,
) {
    if (fields.isEmpty()) return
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
                        maxLines = if (field.multiLine) 6 else 2,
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
 * 240° 粗描边圆头静态弧形达标仪表（双风格共享绘制，绝不套持续波浪动效）。
 */
@Composable
private fun TenSkillsStaticGauge(
    totalScore: Double,
    metCount: Int,
    moduleCount: Int,
    entered: Boolean,
    trackColor: Color,
    progressColor: Color,
    modifier: Modifier = Modifier,
    centerContent: @Composable () -> Unit,
) {
    val fraction = tenSkillsMetFraction(metCount, moduleCount)
    val animated = animateFloatAsState(
        targetValue = if (entered) fraction else 0f,
        animationSpec = if (animationsEnabled()) {
            tween(durationMillis = 800, easing = FastOutSlowInEasing)
        } else {
            snap()
        },
        label = "tenSkillsStaticMetArc",
    )
    val strokePx = with(LocalDensity.current) { TenSkillsGaugeStroke.toPx() }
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
            centerContent()
        }
    }
}

@Composable
private fun buildWarningMetaLine(warning: TenSkillsWarning): String {
    if (warning.classCompletedCount <= 0 && warning.classCompletedPercent.isBlank() && warning.stage.isBlank()) {
        return ""
    }
    return buildList {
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
    }.joinToString(" · ")
}

@Composable
private fun buildTenSkillsBasicFields(
    item: TenSkillsItem,
    kindLabel: String,
    badgeText: String,
    dash: String,
): List<TenSkillsDetailField> = listOf(
    TenSkillsDetailField(stringResource(R.string.tenskills_detail_module), item.module.ifBlank { dash }),
    TenSkillsDetailField(stringResource(R.string.tenskills_detail_subcategory), item.subCategory.ifBlank { dash }),
    TenSkillsDetailField(stringResource(R.string.tenskills_detail_kind), kindLabel),
    TenSkillsDetailField(stringResource(R.string.tenskills_detail_direction), item.direction.ifBlank { dash }),
    TenSkillsDetailField(stringResource(R.string.tenskills_detail_score), badgeText),
    TenSkillsDetailField(stringResource(R.string.tenskills_detail_awarded_at), item.awardedAt.ifBlank { dash }),
)

@Composable
private fun buildTenSkillsExtraFields(item: TenSkillsItem): List<TenSkillsDetailField> = listOf(
    TenSkillsDetailField(stringResource(R.string.tenskills_detail_activity), item.activity, multiLine = true),
    TenSkillsDetailField(stringResource(R.string.tenskills_detail_level), item.level),
    TenSkillsDetailField(stringResource(R.string.tenskills_detail_award), item.award),
    TenSkillsDetailField(stringResource(R.string.tenskills_detail_source), item.source),
).filter { it.value.isNotBlank() }

@Composable
private fun tenSkillsModuleAccentColor(moduleName: String): Color {
    val dark = when (LocalUiStyle.current) {
        UiStyle.MIUIX -> MiuixTheme.colorScheme.surface.luminance() < 0.5f
        UiStyle.M3E -> MaterialTheme.colorScheme.background.luminance() < 0.5f
    }
    return Color(courseBarColorArgb(moduleName.ifBlank { "十项全能" }, dark))
}
