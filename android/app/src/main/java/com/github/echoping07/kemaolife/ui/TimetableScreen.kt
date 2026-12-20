package com.github.echoping07.kemaolife.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.DaySchedule
import com.github.echoping07.kemaolife.data.Entry
import com.github.echoping07.kemaolife.data.TimetableExport
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.ui.kit.KitM3EGroupMetrics
import com.github.echoping07.kemaolife.ui.kit.LocalTabReselectEvent
import com.github.echoping07.kemaolife.ui.kit.OverlayScope
import com.github.echoping07.kemaolife.ui.kit.OverlaySessionGuard
import com.github.echoping07.kemaolife.ui.kit.StyleBottomSheet
import com.github.echoping07.kemaolife.ui.kit.StyleButton
import com.github.echoping07.kemaolife.ui.kit.StyleButtonVariant
import com.github.echoping07.kemaolife.ui.kit.StyleGroupItem
import com.github.echoping07.kemaolife.ui.kit.StyleLoadingIndicator
import com.github.echoping07.kemaolife.ui.kit.m3eGroupShape
import com.github.echoping07.kemaolife.ui.theme.LocalAppSemanticColors
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import com.github.echoping07.kemaolife.ui.theme.coursePalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.DropdownImpl as MiuixDropdownImpl
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixHorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.ListPopupColumn as MiuixListPopupColumn
import top.yukonga.miuix.kmp.basic.PopupPositionProvider as MiuixPopupPositionProvider
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowListPopup
import java.io.OutputStreamWriter

private val RowHeight = 52.dp
private val HeaderHeight = 46.dp
private val WeekStripHeight = 64.dp
private val GutterWidth = 26.dp
private val GridEndPadding = 8.dp
private val WEEKDAY_CN = listOf("一", "二", "三", "四", "五", "六", "日")
private const val TIMETABLE_TAB_INDEX = 0
private const val TIMETABLE_CSV_MIME_TYPE = "text/csv"

private data class CourseTarget(val day: DaySchedule, val entry: Entry)

/** 课表页单活互斥弹层状态，确保同时最多只打开一个页内底部面板。 */
private sealed interface ActiveTimetableOverlay {
    data object WeekPicker : ActiveTimetableOverlay
    data class CourseDetail(val target: CourseTarget) : ActiveTimetableOverlay
    data class Export(val export: TimetableExport) : ActiveTimetableOverlay
}

private sealed interface TimetableRefreshVisualState {
    data object Idle : TimetableRefreshVisualState
    data object Loading : TimetableRefreshVisualState
    data class Result(val feedback: ActionFeedback) : TimetableRefreshVisualState
}

/**
 * 课表以整周为唯一主视图。头部只占两行，课程详情进入底部弹层，
 * 避免在网格下再重复一份当天列表，把首屏空间留给课程本身。
 *
 * 网格区是**横向翻页容器**，不是「松手才切」的抽手手势：[HorizontalPager]
 * 拖动过程中相邻周已经在同一屏幕上跟手位移，用户能看到下一周的课程随手指滑进来
 * （docs/android.md tab1）。邻居页内容由 ViewModel 预取进内存，否则拖到一半只有留白。
 */
@Composable
internal fun TimetableScreen(
    state: AppState,
    viewModel: AppViewModel,
    bottomContentPadding: Dp = 16.dp,
) {
    val uiStyle = LocalUiStyle.current
    var activeOverlay by remember { mutableStateOf<ActiveTimetableOverlay?>(null) }
    var cachedDetail by remember { mutableStateOf<CourseTarget?>(null) }
    var cachedExport by remember { mutableStateOf<TimetableExport?>(null) }
    val week = state.week

    // 导出状态由 ViewModel 驱动：同步进单活弹层状态机，并保留退场动画期间的展示数据。
    LaunchedEffect(state.exportSheet) {
        val export = state.exportSheet
        if (export != null) {
            cachedExport = export
            activeOverlay = ActiveTimetableOverlay.Export(export)
        } else if (activeOverlay is ActiveTimetableOverlay.Export) {
            activeOverlay = null
        }
    }

    // 翻页序列：页码只由周次序列换算，UI 不自己算周（AGENTS A3）。
    // 还没有课表时不给 pager 任何页，直接展示空态。
    val pages = remember(state.lastWeek, week?.week) {
        WeekPager.pages(state.lastWeek, week?.week ?: 0)
    }
    val pagerState = rememberPagerState(
        initialPage = WeekPager.indexOf(pages, week?.week ?: 0),
    ) { pages.size }
    val scope = rememberCoroutineScope()
    // 竖向滚动位置跨周共享：12 行网格每页高度相同，翻页时保持同一滚动位置，
    // 用户「先滚到第 5 大节，再左右看各周的 5-6 节」不会每次都被拉回顶部。
    val gridScroll = rememberScrollState()

    // 周次弹窗与手势共用 pager，二者不会维护两套浏览状态。
    fun goToPage(target: Int) {
        if (target in pages.indices) {
            scope.launch { pagerState.animateScrollToPage(target) }
        }
    }

    fun goToWeek(target: Int) {
        val index = WeekPager.indexOf(pages, target)
        if (index == 0 && target !in pages) return
        goToPage(index)
    }

    // 复点底栏 Tab 1：网格不在顶部时平滑回顶，已在顶部且不在当前周时回到当前周。
    val reselectEvent = LocalTabReselectEvent.current
    LaunchedEffect(reselectEvent.sequence) {
        if (reselectEvent.sequence == 0L || reselectEvent.tabIndex != TIMETABLE_TAB_INDEX) return@LaunchedEffect
        if (gridScroll.value > 0) {
            gridScroll.animateScrollTo(0)
        } else {
            val currentWeek = state.currentWeek
            val viewingWeek = week?.week
            if (currentWeek != null && viewingWeek != null && viewingWeek != currentWeek) {
                val targetIndex = WeekPager.indexOf(pages, currentWeek)
                if (targetIndex in pages.indices && currentWeek in pages) {
                    pagerState.animateScrollToPage(targetIndex)
                } else {
                    viewModel.loadCachedWeek(0)
                }
            }
        }
    }

    // 页码落定 → 读该页对应周（0 请求），并补一格邻页。
    //
    // 用 settledPage 而不是 currentPage：后者在拖动过程中就提前跳变，
    // 滑到一半重新读缓存会把邻居页刷成占位，跟手就断了。
    // 只在「落定周 != 当前显示的周」时才读，避免与下面的对齐逻辑互相触发成环。
    LaunchedEffect(pagerState.settledPage, pages) {
        val targetWeek = pages.getOrNull(pagerState.settledPage) ?: return@LaunchedEffect
        if (targetWeek != week?.week) viewModel.loadCachedWeek(targetWeek)
        viewModel.prefetchNeighborWeeks()
    }

    // 周次由弹窗 / 回到当周 / 同步回读 / 首帧校正改变时对齐 pager。
    // 用 scrollToPage 而非 animate：这只是「跟随数据」，不该和用户的拖动抢动画。
    LaunchedEffect(week?.week, pages) {
        val current = week?.week ?: return@LaunchedEffect
        val target = WeekPager.indexOf(pages, current)
        if (target in pages.indices && pagerState.settledPage != target && !pagerState.isScrollInProgress) {
            pagerState.scrollToPage(target)
        }
    }

    val pageSurfaceColor = if (uiStyle == UiStyle.MIUIX) {
        MiuixTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.surface
    }

    val bodyAndOverlays: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(pageSurfaceColor)
                .statusBarsPadding(),
        ) {
            val todayInWeek = remember(week?.days, state.todayDate) {
                week?.days?.firstOrNull { it.date == state.todayDate }
            }
            TimetableHeader(
                todayDate = state.todayDate,
                week = week?.week,
                currentWeek = state.currentWeek,
                isCurrentWeek = todayInWeek != null,
                // 周几只在「浏览的就是今天所在周」时有意义，取该周里今天那条的 weekdayCn；
                // 取不到（缓存还没覆盖今天）就留空，不自己按日期推算星期（AGENTS A3）。
                todayWeekday = todayInWeek?.weekdayCn.orEmpty(),
                loading = state.weekLoading || state.timetableSyncing,
                refreshResult = viewModel.timetableFeedback.result,
                stale = state.weekStale,
                syncedAt = state.weekSyncedAt,
                onOpenWeekPicker = { activeOverlay = ActiveTimetableOverlay.WeekPicker },
                onRefresh = { viewModel.refreshWeek() },
                exporting = state.exportLoading,
                onExport = { viewModel.exportTimetable() },
            )

            // 星期日期行在翻页容器**内部**：它与下面的网格属于同一周，
            // 拖动时日期必须跟着课表一起走，否则日期停在旧周而课表滑到新周，两者错位。
            // 网格区 = 横向翻页容器：拖动时两侧课表同屏跟手位移，松手吸附（docs/android.md tab1）。
            // 没有课表时不给 pager 任何页，直接走空态 / 加载态，避免「0 页 0 号页」边界问题。
            Box(modifier = Modifier.weight(1f)) {
                if (week != null && pages.isNotEmpty()) {
                    HorizontalPager(
                        state = pagerState,
                        // 多组合两侧各一页：拖动开始的瞬间邻居页已经布局好，
                        // 否则要等它进入可见区域才开始测量，跟手会踉一下。
                        beyondViewportPageCount = 1,
                        modifier = Modifier.fillMaxSize(),
                    ) { page ->
                        val pageWeek = pages.getOrNull(page)
                        // 命中内存缓存就直接画（预取结果），否则回退到当前 state 的周
                        // —— 回退只在「刚落到还没预取到的页」短暂出现，随后 LaunchedEffect 补读。
                        val days = pageWeek?.let { w ->
                            state.weekNeighbors[w]?.days ?: week.takeIf { it.week == w }?.days
                        }
                        // 只有「当前页」才显示加载圈与「还没有课表」文案：
                        // 邻居页只是还没预取到，给它转圈或空态提示都会误导（拖动时一闪而过）。
                        PageContent(
                            days = days,
                            state = when {
                                days != null -> PageState.CONTENT
                                pageWeek == week.week -> PageState.CURRENT
                                else -> PageState.PENDING
                            },
                            loading = state.weekLoading,
                            error = state.timetableError,
                            todayDate = state.todayDate,
                            optimizeLocation = state.optimizeLocationDisplay,
                            prefixLocationAt = state.prefixLocationAt,
                            hideOverflow = state.hideTimetableOverflow,
                            scrollState = gridScroll,
                            bottomContentPadding = bottomContentPadding,
                            onSync = { viewModel.syncTimetable() },
                            onCourseClick = { day, entry ->
                                val target = CourseTarget(day, entry)
                                cachedDetail = target
                                activeOverlay = ActiveTimetableOverlay.CourseDetail(target)
                            },
                        )
                    }
                } else if (state.weekLoading) {
                    TimetableLoadingPlaceholder()
                } else {
                    TimetableGuideCard(
                        // 真错误走 snackbar / 设置页；空态只给中性引导 + 可操作入口，
                        // 不把内部初始化状态摊到课表位。
                        text = state.timetableError ?: stringResource(R.string.timetable_cache_missing),
                        actionLabel = stringResource(R.string.action_sync),
                        onAction = { viewModel.syncTimetable() },
                    )
                }
            }
        }

        // 所有页内弹层常驻组合树（Miuix 严禁 if(show) 销毁），通过 activeOverlay 单活控制。
        WeekPickerSheet(
            show = activeOverlay is ActiveTimetableOverlay.WeekPicker,
            weeks = pages,
            selectedWeek = week?.week,
            currentWeek = state.currentWeek,
            onSelect = { target ->
                activeOverlay = null
                goToWeek(target)
            },
            onBackToCurrent = {
                activeOverlay = null
                // 当前周由 Go 的 week=0 判定，UI 不自己换算周次。
                viewModel.loadCachedWeek(0)
            },
            onDismiss = {
                if (activeOverlay is ActiveTimetableOverlay.WeekPicker) {
                    activeOverlay = null
                }
            },
        )

        val activeDetail = (activeOverlay as? ActiveTimetableOverlay.CourseDetail)?.target ?: cachedDetail
        CourseDetailSheet(
            show = activeOverlay is ActiveTimetableOverlay.CourseDetail,
            target = activeDetail,
            onDismiss = {
                if (activeOverlay is ActiveTimetableOverlay.CourseDetail) {
                    activeOverlay = null
                }
            },
            onDismissFinished = { cachedDetail = null },
        )

        val activeExport = (activeOverlay as? ActiveTimetableOverlay.Export)?.export ?: cachedExport
        TimetableExportConfirmSheet(
            show = activeOverlay is ActiveTimetableOverlay.Export && activeExport != null,
            export = activeExport,
            onDismiss = {
                if (activeOverlay is ActiveTimetableOverlay.Export) {
                    activeOverlay = null
                }
                viewModel.closeExport()
            },
            onDismissFinished = { cachedExport = null },
        )
    }

    // Miuix 的 OverlayBottomSheet 依赖祖先 Miuix Scaffold 提供的 PopupHost；
    // HomeShell 外层使用 Material Scaffold，因此在 Miuix 风格下为课表页挂载轻量 Miuix Scaffold 宿主。
    if (uiStyle == UiStyle.MIUIX) {
        MiuixScaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = pageSurfaceColor,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { _ ->
            bodyAndOverlays()
        }
    } else {
        bodyAndOverlays()
    }
}

/**
 * 一页在翻页容器里的呈现状态。
 *
 * 为什么不复用 `weekLoading` 一个布尔：pager 会同时组合相邻页，邻居页「还没取到数据」
 * 和当前页「正在加载」是两件事，混用会让邻居页闪出加载圈或「本机还没有课表」。
 */
private enum class PageState { CONTENT, CURRENT, PENDING }

/**
 * 一页的内容：整周网格 / 不在学期 / 缓存缺失 / 加载中。
 */
@Composable
private fun PageContent(
    days: List<DaySchedule>?,
    state: PageState,
    loading: Boolean,
    error: String?,
    todayDate: String,
    optimizeLocation: Boolean,
    prefixLocationAt: Boolean,
    hideOverflow: Boolean,
    scrollState: ScrollState,
    bottomContentPadding: Dp,
    onSync: () -> Unit,
    onCourseClick: (DaySchedule, Entry) -> Unit,
) {
    when {
        days != null && days.none { it.inSemester } -> Column(Modifier.fillMaxSize()) {
            WeekStrip(days = days, todayDate = todayDate)
            TimetableGuideCard(
                text = stringResource(R.string.timetable_not_in_semester),
                actionLabel = null,
                onAction = null,
            )
        }
        days != null -> Column(Modifier.fillMaxSize()) {
            // 星期条属于「这一周」，必须与网格同在一页：翻页时日期和课表一起跟手移动。
            WeekStrip(days = days, todayDate = todayDate)
            WeekGrid(
                days = days,
                optimizeLocation = optimizeLocation,
                prefixLocationAt = prefixLocationAt,
                hideOverflow = hideOverflow,
                scrollState = scrollState,
                bottomContentPadding = bottomContentPadding,
                onCourseClick = onCourseClick,
            )
        }
        state == PageState.CURRENT && loading -> TimetableLoadingPlaceholder()
        state == PageState.CURRENT -> TimetableGuideCard(
            // 真错误走 snackbar / 设置页；空态只给中性引导 + 可操作入口，
            // 不把内部初始化状态摊到课表位。
            text = error ?: stringResource(R.string.timetable_cache_missing),
            actionLabel = stringResource(R.string.action_sync),
            onAction = onSync,
        )
        // 邻居页还没预取到：留白即可，落页时 LaunchedEffect 会补读并补上内容。
        else -> Box(Modifier.fillMaxSize())
    }
}

@Composable
private fun TimetableLoadingPlaceholder() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        StyleLoadingIndicator(size = 34.dp)
    }
}

/**
 * 不在学期或本机缺失课表缓存时的双风格引导卡：
 * - Miuix：超椭圆 `Card` + `squircleBackground` 图标底托；
 * - MD3E：`extraLarge` 卡片 + `MaterialShapes.Cookie9Sided` 异形图标底托。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TimetableGuideCard(
    text: String,
    actionLabel: String?,
    onAction: (() -> Unit)?,
) {
    val uiStyle = LocalUiStyle.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (uiStyle == UiStyle.MIUIX) 12.dp else 16.dp, vertical = 20.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        when (uiStyle) {
            UiStyle.MIUIX -> {
                MiuixCard(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(horizontal = 24.dp, vertical = 28.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .squircleBackground(
                                    color = MiuixTheme.colorScheme.tertiaryContainer,
                                    cornerRadius = 18.dp,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            MiuixIcon(
                                imageVector = TabIcons.Timetable,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        MiuixText(
                            text = text,
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            textAlign = TextAlign.Center,
                        )
                        if (actionLabel != null && onAction != null) {
                            Spacer(Modifier.height(16.dp))
                            StyleButton(
                                text = actionLabel,
                                onClick = onAction,
                                variant = StyleButtonVariant.PRIMARY,
                            )
                        }
                    }
                }
            }
            UiStyle.M3E -> {
                val badgeShape = MaterialShapes.Cookie9Sided.toShape()
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(badgeShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = TabIcons.Timetable,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        if (actionLabel != null && onAction != null) {
                            Spacer(Modifier.height(16.dp))
                            StyleButton(
                                text = actionLabel,
                                onClick = onAction,
                                variant = StyleButtonVariant.PRIMARY,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 头部第二行：浏览周 + 今天周几（本周）/ 当前为第 N 周（非本周）。
 *
 * 本周时右侧只有周几：这时「浏览周」与「当前周」是同一个数，再显示「当前为第 N 周」
 * 就是同一句话重复两遍；换成今天周几才提供了新信息（docs/android.md tab1）。
 *
 * 左右两列共享固定头部高度：日期贴顶、周次贴底，底边与右侧同步时间齐平；
 * 中间多出的留白由 SpaceBetween 分配，日期字号放大一档填补这块空位。
 */
@Composable
private fun TimetableHeader(
    todayDate: String,
    week: Int?,
    currentWeek: Int?,
    isCurrentWeek: Boolean,
    todayWeekday: String,
    loading: Boolean,
    refreshResult: ActionFeedback?,
    stale: Boolean,
    syncedAt: String,
    onOpenWeekPicker: () -> Unit,
    onRefresh: () -> Unit,
    exporting: Boolean,
    onExport: () -> Unit,
) {
    val uiStyle = LocalUiStyle.current
    val semantic = LocalAppSemanticColors.current
    val primaryTextColor = if (uiStyle == UiStyle.MIUIX) {
        MiuixTheme.colorScheme.onBackground
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val secondaryTextColor = if (uiStyle == UiStyle.MIUIX) {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(modifier = Modifier.padding(start = 16.dp, end = 6.dp)) {
        // 固定两行的头部高度：左侧日期与周次分别贴顶 / 贴底，右侧按钮与时间
        // 同样贴顶 / 贴底，两侧底边齐平；放大的日期只填补中间留白，不撑高头部。
        Row(modifier = Modifier.height(HeaderHeight)) {
            val pickerModifier = if (uiStyle == UiStyle.MIUIX) {
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .squircleClip(12.dp)
                    .clickable(role = Role.Button, onClick = onOpenWeekPicker)
                    .padding(horizontal = 8.dp)
            } else {
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(role = Role.Button, onClick = onOpenWeekPicker)
                    .padding(horizontal = 8.dp)
            }
            Column(
                modifier = pickerModifier,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                val dateText = if (todayDate.isBlank()) stringResource(R.string.tab_timetable) else prettyDate(todayDate)
                if (uiStyle == UiStyle.MIUIX) {
                    MiuixText(
                        text = dateText,
                        style = MiuixTheme.textStyles.title3.copy(fontSize = 22.sp, lineHeight = 26.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = primaryTextColor,
                        maxLines = 1,
                    )
                } else {
                    Text(
                        text = dateText,
                        style = MaterialTheme.typography.headlineSmall.copy(lineHeight = 26.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = primaryTextColor,
                        maxLines = 1,
                    )
                }
                if (week != null) {
                    val weekLine = buildString {
                        if (week > 0) append(stringResource(R.string.week_only, week))
                        if (isCurrentWeek) {
                            // 本周：周次右侧并排今天周几（第 5 周 周一），
                            // 不再重复「当前为第 N 周」——浏览周就是当前周。
                            if (todayWeekday.isNotBlank()) {
                                if (isNotEmpty()) append("  ")
                                append(stringResource(R.string.weekday_with_prefix, todayWeekday))
                            }
                        } else {
                            if (isNotEmpty()) append("  ")
                            append(
                                currentWeek?.let { stringResource(R.string.week_actual_current, it) }
                                    ?: stringResource(R.string.week_not_current),
                            )
                        }
                    }
                    if (uiStyle == UiStyle.MIUIX) {
                        MiuixText(
                            text = weekLine,
                            style = MiuixTheme.textStyles.footnote1.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            color = primaryTextColor,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    } else {
                        Text(
                            text = weekLine,
                            style = MaterialTheme.typography.labelLarge.copy(lineHeight = 18.sp),
                            // 周次与周几都用正文色：主题色在这行偏弱，容易只看见数字。
                            color = primaryTextColor,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }

            // 右侧一列：图标按钮贴顶（导出在刷新左边），数据时间贴底右对齐，
            // 底边与左侧周次齐平。按钮不参与左侧两行的高度居中，
            // 否则时间会被挤到日期那一行的右侧。
            Column(
                modifier = Modifier.fillMaxHeight(),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HeaderActionButton(
                        enabled = !exporting,
                        loading = exporting,
                        icon = TabIcons.Export,
                        contentDescription = stringResource(R.string.action_export),
                        onClick = onExport,
                    )
                    TimetableRefreshButton(
                        loading = loading,
                        result = refreshResult,
                        contentDescription = stringResource(R.string.action_refresh),
                        onClick = onRefresh,
                        modifier = Modifier
                            .size(width = 40.dp, height = 30.dp)
                            .offset(y = HeaderIconLift),
                    )
                }
                when {
                    stale -> {
                        Box(
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .clip(CircleShape)
                                .background(semantic.errorContainer)
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.data_stale_short, shortStamp(syncedAt)),
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = semantic.onErrorContainer,
                                maxLines = 1,
                            )
                        }
                    }
                    syncedAt.isNotBlank() -> {
                        Text(
                            text = stringResource(R.string.data_synced_at, shortStamp(syncedAt)),
                            style = MaterialTheme.typography.labelMedium,
                            fontSize = 11.sp,
                            color = secondaryTextColor,
                            modifier = Modifier.padding(end = 6.dp),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** 头部图标按钮：导出操作，双风格接入 ui/kit/ 加载指示器。 */
@Composable
private fun HeaderActionButton(
    enabled: Boolean,
    loading: Boolean,
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val uiStyle = LocalUiStyle.current
    val buttonModifier = Modifier.size(width = 40.dp, height = 30.dp)
    val slotContent: @Composable () -> Unit = {
        // 30dp 高的点击框内图标垂直居中；微抬 2dp 与日期行中心对齐。
        if (loading) {
            StyleLoadingIndicator(
                inlineButton = false,
                size = 20.dp,
                modifier = Modifier.offset(y = HeaderIconLift),
            )
        } else if (uiStyle == UiStyle.MIUIX) {
            MiuixIcon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MiuixTheme.colorScheme.onBackground,
                modifier = Modifier
                    .size(21.dp)
                    .offset(y = HeaderIconLift),
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(21.dp)
                    .offset(y = HeaderIconLift),
            )
        }
    }

    if (uiStyle == UiStyle.MIUIX) {
        MiuixIconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = buttonModifier,
            content = slotContent,
        )
    } else {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = buttonModifier,
            content = slotContent,
        )
    }
}

/** 课表头部刷新按钮：双风格原生 IconButton + ui/kit/ 加载态 + 集中式语义色结果反馈。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TimetableRefreshButton(
    loading: Boolean,
    result: ActionFeedback?,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiStyle = LocalUiStyle.current
    val semantic = LocalAppSemanticColors.current
    val animated = animationsEnabled()
    val visualState = when {
        loading -> TimetableRefreshVisualState.Loading
        result != null -> TimetableRefreshVisualState.Result(result)
        else -> TimetableRefreshVisualState.Idle
    }
    val spatialSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    val buttonContent: @Composable () -> Unit = {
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
            label = "timetableRefreshFeedback",
        ) { current ->
            when (current) {
                TimetableRefreshVisualState.Loading -> {
                    StyleLoadingIndicator(inlineButton = false, size = 20.dp)
                }
                TimetableRefreshVisualState.Idle -> {
                    if (uiStyle == UiStyle.MIUIX) {
                        MiuixIcon(
                            imageVector = TabIcons.Refresh,
                            contentDescription = contentDescription,
                            tint = MiuixTheme.colorScheme.onBackground,
                            modifier = Modifier.size(21.dp),
                        )
                    } else {
                        Icon(
                            imageVector = TabIcons.Refresh,
                            contentDescription = contentDescription,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }
                is TimetableRefreshVisualState.Result -> {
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
                            modifier = Modifier.size(21.dp),
                        )
                    } else {
                        Icon(
                            imageVector = resIcon,
                            contentDescription = resDesc,
                            tint = resTint,
                            modifier = Modifier.size(21.dp),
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
            modifier = modifier,
            content = buttonContent,
        )
    } else {
        IconButton(
            onClick = onClick,
            enabled = !loading,
            modifier = modifier,
            content = buttonContent,
        )
    }
}

/** 头部图标在 30dp 高点击框内的上抬量，让图标与日期那一行视觉对齐。 */
private val HeaderIconLift = (-2).dp

/**
 * 周次选择底部弹层（双风格原生适配）：
 * - Miuix：常驻组合树的 `OverlayBottomSheet`（带 `OverlaySessionGuard`）+ `Card` 分组，
 *   选中周用 `primaryContainer`、当前周用 `tertiaryContainer` 区分，底部左取消右确认等宽 `20.dp` 间距；
 * - MD3E：`ModalBottomSheet`（`28.dp` 顶角 + `DragHandle` + `ButtonDefaults.MediumContainerHeight` 形变按钮），
 *   当前周瓷砖用 `largeIncreased (20.dp)` 与选中态 `CircleShape` 形成形状张力。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WeekPickerSheet(
    show: Boolean,
    weeks: List<Int>,
    selectedWeek: Int?,
    currentWeek: Int?,
    onSelect: (Int) -> Unit,
    onBackToCurrent: () -> Unit,
    onDismiss: () -> Unit,
) {
    val uiStyle = LocalUiStyle.current
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val subtitle = currentWeek?.let { stringResource(R.string.week_actual_current, it) }
        ?: stringResource(R.string.week_not_current)
    val isViewingCurrent = selectedWeek != null && currentWeek != null && selectedWeek == currentWeek

    val guard = remember { OverlaySessionGuard() }
    val activeToken = guard.onShowChanged(show)
    val latestShow by rememberUpdatedState(show)

    when (uiStyle) {
        UiStyle.MIUIX -> {
            val initialRowIndex = (weeks.indexOf(selectedWeek).coerceAtLeast(0) / 4) * 4
            val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = initialRowIndex)
            LaunchedEffect(show, selectedWeek) {
                if (show && weeks.isNotEmpty()) {
                    val targetRow = (weeks.indexOf(selectedWeek).coerceAtLeast(0) / 4) * 4
                    gridState.scrollToItem(targetRow)
                }
            }
            OverlayBottomSheet(
                show = show,
                title = stringResource(R.string.timetable_pick_week),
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
                        text = subtitle,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    MiuixCard(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(12.dp),
                    ) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            state = gridState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = screenHeight * 0.42f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 2.dp),
                        ) {
                            items(weeks, key = { it }) { week ->
                                MiuixWeekPickerTile(
                                    week = week,
                                    selected = week == selectedWeek,
                                    isCurrent = week == currentWeek,
                                    onClick = { onSelect(week) },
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
                            text = stringResource(android.R.string.cancel),
                            onClick = onDismiss,
                            colors = MiuixButtonDefaults.textButtonColors(),
                            modifier = Modifier.weight(1f),
                        )
                        MiuixTextButton(
                            text = stringResource(R.string.week_current),
                            onClick = onBackToCurrent,
                            colors = if (isViewingCurrent) {
                                MiuixButtonDefaults.textButtonColors()
                            } else {
                                MiuixButtonDefaults.textButtonColorsPrimary()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        UiStyle.M3E -> {
            if (!show) return
            val initialRowIndex = (weeks.indexOf(selectedWeek).coerceAtLeast(0) / 4) * 4
            val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = initialRowIndex)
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
                        text = stringResource(R.string.timetable_pick_week),
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        state = gridState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = screenHeight * 0.44f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp),
                    ) {
                        items(weeks, key = { it }) { week ->
                            M3EWeekPickerTile(
                                week = week,
                                selected = week == selectedWeek,
                                isCurrent = week == currentWeek,
                                onClick = { onSelect(week) },
                            )
                        }
                    }

                    Spacer(Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TextButton(
                            onClick = onDismiss,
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
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (isViewingCurrent) {
                            FilledTonalButton(
                                onClick = onBackToCurrent,
                                shapes = buttonShapes,
                                contentPadding = buttonPadding,
                                modifier = Modifier
                                    .weight(1.4f)
                                    .heightIn(min = buttonHeight),
                            ) {
                                Text(
                                    text = stringResource(R.string.week_current),
                                    style = buttonTextStyle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            Button(
                                onClick = onBackToCurrent,
                                shapes = buttonShapes,
                                contentPadding = buttonPadding,
                                modifier = Modifier
                                    .weight(1.4f)
                                    .heightIn(min = buttonHeight),
                            ) {
                                Text(
                                    text = stringResource(R.string.week_current),
                                    style = buttonTextStyle,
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
}

@Composable
private fun MiuixWeekPickerTile(
    week: Int,
    selected: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    // Miuix 选周瓷砖：选中周采用 primaryContainer、当前周采用 tertiaryContainer 区分。
    val containerColor = when {
        selected -> MiuixTheme.colorScheme.primaryContainer
        isCurrent -> MiuixTheme.colorScheme.tertiaryContainer
        else -> MiuixTheme.colorScheme.secondaryContainer
    }
    val contentColor = when {
        selected -> MiuixTheme.colorScheme.onPrimaryContainer
        isCurrent -> MiuixTheme.colorScheme.onTertiaryContainer
        else -> MiuixTheme.colorScheme.onSurface
    }
    val currentBadgeColor = if (selected) {
        MiuixTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
    } else {
        MiuixTheme.colorScheme.primary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .squircleBackground(color = containerColor, cornerRadius = 14.dp)
            .squircleClip(14.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        MiuixText(
            text = stringResource(R.string.week_only, week),
            style = MiuixTheme.textStyles.body2,
            fontWeight = if (selected || isCurrent) FontWeight.Bold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (isCurrent) {
            MiuixText(
                text = stringResource(R.string.week_current_label),
                style = MiuixTheme.textStyles.footnote2,
                fontWeight = FontWeight.SemiBold,
                color = currentBadgeColor,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun M3EWeekPickerTile(
    week: Int,
    selected: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    // MD3E 形状张力：选中态 CircleShape，本周瓷砖 largeIncreased (20dp)，常规周 large (16dp)。
    val shape = when {
        selected -> CircleShape
        isCurrent -> MaterialTheme.shapes.largeIncreased
        else -> MaterialTheme.shapes.large
    }
    val containerColor = when {
        selected -> MaterialTheme.colorScheme.primary
        isCurrent -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = when {
        selected -> MaterialTheme.colorScheme.onPrimary
        isCurrent -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val border = if (isCurrent && !selected) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
    } else {
        null
    }

    Surface(
        onClick = onClick,
        shape = shape,
        color = containerColor,
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(R.string.week_only, week),
                style = if (selected || isCurrent) {
                    MaterialTheme.typography.titleSmallEmphasized
                } else {
                    MaterialTheme.typography.titleSmall
                },
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (isCurrent) {
                Text(
                    text = stringResource(R.string.week_current_label),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.86f)
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

/** 星期条与网格共用完全相同的左右约束，保证七列逐像素对齐。 */
@Composable
private fun WeekStrip(
    days: List<DaySchedule>,
    todayDate: String,
) {
    val uiStyle = LocalUiStyle.current
    val firstDate = days.firstOrNull()?.date
    val monthText = remember(firstDate) {
        firstDate?.substringAfter('-', "")?.substringBefore('-')?.toIntOrNull()?.toString().orEmpty()
    }
    val onSurface = if (uiStyle == UiStyle.MIUIX) {
        MiuixTheme.colorScheme.onBackground
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val onSurfaceVariant = if (uiStyle == UiStyle.MIUIX) {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val monthStyle = MaterialTheme.typography.titleSmall
    val weekdayStyle = MaterialTheme.typography.labelMedium
    val dayNumberStyle = MaterialTheme.typography.titleSmall
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(WeekStripHeight)
            .padding(end = GridEndPadding, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.width(GutterWidth),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 数字与「月」用完全相同的字号 / 字重 / 颜色：两者不同字号时，
            // 「月」会又小又淡地悬在数字下面，看起来像两个不相干的字。
            Text(
                text = monthText,
                style = monthStyle,
                fontWeight = FontWeight.SemiBold,
                color = onSurface,
            )
            Text(
                text = "月",
                style = monthStyle,
                fontWeight = FontWeight.SemiBold,
                color = onSurface,
            )
        }
        for (index in 0 until 7) {
            val day = days.getOrNull(index)
            val isToday = day != null && day.date == todayDate
            // 今天只靠字重强调，不改颜色、不加背景（docs/android.md tab1）。
            // 取 ExtraBold(800)。
            // 字号保持全列一致，否则今天那列变高、上下两个字会与邻列错位。
            val todayWeight = FontWeight.ExtraBold
            val contentColor = if (isToday) onSurface else onSurfaceVariant
            val dayNum = remember(day?.date) {
                day?.date?.substringAfterLast('-')?.toIntOrNull()?.toString().orEmpty()
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = day?.weekdayCn ?: WEEKDAY_CN[index],
                    style = weekdayStyle,
                    color = contentColor,
                    fontWeight = if (isToday) todayWeight else FontWeight.Normal,
                    maxLines = 1,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = dayNum,
                    style = dayNumberStyle,
                    fontWeight = if (isToday) todayWeight else FontWeight.Medium,
                    color = contentColor,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun WeekGrid(
    days: List<DaySchedule>,
    optimizeLocation: Boolean,
    prefixLocationAt: Boolean,
    hideOverflow: Boolean,
    scrollState: ScrollState,
    bottomContentPadding: Dp,
    onCourseClick: (DaySchedule, Entry) -> Unit,
) {
    val uiStyle = LocalUiStyle.current
    val gutterColor = if (uiStyle == UiStyle.MIUIX) {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val blockShape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(end = GridEndPadding, bottom = bottomContentPadding)
            .height(RowHeight * TIMETABLE_ROWS),
    ) {
        Column(modifier = Modifier.width(GutterWidth)) {
            for (row in 1..TIMETABLE_ROWS) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(RowHeight),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = row.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = gutterColor,
                    )
                }
            }
        }
        for (column in 0 until 7) {
            val day = days.getOrNull(column)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                // 网格不画行间横线：12 行背景横线在课程块之间反复穿插，视觉噪音大于引导，
                // 行列定位改由左侧节次数字与星期条承担（docs/android.md tab1）。
                val blocks = remember(day?.date, day?.entries) { layoutCourseBlocks(day?.entries.orEmpty()) }
                DayColumn(
                    day = day,
                    blocks = blocks,
                    rowHeight = RowHeight,
                    blockShape = blockShape,
                    optimizeLocation = optimizeLocation,
                    prefixLocationAt = prefixLocationAt,
                    hideOverflow = hideOverflow,
                    onCourseClick = onCourseClick,
                )
            }
        }
    }
}

/** 最后一 lane 吸收整数除法余数，课程块不会在列右边留下细缝。 */
@Composable
private fun DayColumn(
    day: DaySchedule?,
    blocks: List<CourseBlock>,
    rowHeight: Dp,
    blockShape: Shape,
    optimizeLocation: Boolean,
    prefixLocationAt: Boolean,
    hideOverflow: Boolean,
    onCourseClick: (DaySchedule, Entry) -> Unit,
) {
    Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            blocks.forEach { block ->
                val palette = coursePalette(block.entry.name)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 1.5.dp, vertical = 2.dp)
                        .clip(blockShape)
                        .background(palette.container)
                        .clickable(role = Role.Button) { day?.let { onCourseClick(it, block.entry) } }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                ) {
                    CourseCell(
                        entry = block.entry,
                        textColor = palette.onContainer,
                        spanRows = block.spanRows,
                        optimizeLocation = optimizeLocation,
                        prefixLocationAt = prefixLocationAt,
                        hideOverflow = hideOverflow,
                    )
                }
            }
        },
    ) { measurables, constraints ->
        val rowPx = rowHeight.roundToPx()
        fun laneStart(lane: Int, lanes: Int) = constraints.maxWidth * lane / lanes
        fun laneEnd(lane: Int, lanes: Int) = constraints.maxWidth * (lane + 1) / lanes
        val placeables = measurables.mapIndexed { index, measurable ->
            val block = blocks[index]
            measurable.measure(
                Constraints.fixed(
                    width = laneEnd(block.lane, block.lanes) - laneStart(block.lane, block.lanes),
                    height = rowPx * block.spanRows,
                ),
            )
        }
        layout(constraints.maxWidth, rowPx * TIMETABLE_ROWS) {
            placeables.forEachIndexed { index, placeable ->
                val block = blocks[index]
                placeable.place(
                    x = laneStart(block.lane, block.lanes),
                    y = rowPx * block.startRow,
                )
            }
        }
    }
}

@Composable
private fun CourseCell(
    entry: Entry,
    textColor: Color,
    spanRows: Int,
    optimizeLocation: Boolean,
    prefixLocationAt: Boolean,
    hideOverflow: Boolean,
) {
    // 单小节只保留课名与一行次要信息；两小节起展示完整的时间 / 地点 / 教师。
    // 关闭「过长隐藏」（默认）时允许文本完整换行，由外层固定块高自然裁切；
    // 开启「过长隐藏」时按课长限制行数并显示省略号。
    val compact = spanRows < 2
    val extended = spanRows >= 4
    val shownLocation = remember(entry.location, optimizeLocation, prefixLocationAt) {
        entry.displayLocation(optimizeLocation, prefixLocationAt)
    }
    val overflow = if (hideOverflow) TextOverflow.Ellipsis else TextOverflow.Clip
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        if (!compact) {
            Text(
                text = entry.time.substringBefore('~'),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.Medium,
                color = textColor.copy(alpha = 0.82f),
                maxLines = 1,
            )
        }
        Text(
            text = entry.name,
            style = MaterialTheme.typography.labelMedium,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = if (!hideOverflow) {
                Int.MAX_VALUE
            } else {
                when {
                    compact -> 1
                    extended -> 4
                    else -> 2
                }
            },
            overflow = overflow,
        )
        if (compact) {
            // 单小节空间只够一行：地点与教师合并，两者都空时不占位。
            val secondary = when {
                shownLocation.isNotBlank() && entry.teacher.isNotBlank() -> "$shownLocation · ${entry.teacher}"
                shownLocation.isNotBlank() -> shownLocation
                else -> entry.teacher
            }
            if (secondary.isNotBlank()) {
                CourseMetaText(
                    text = secondary,
                    textColor = textColor,
                    maxLines = if (hideOverflow) 1 else Int.MAX_VALUE,
                    overflow = overflow,
                )
            }
        } else {
            if (shownLocation.isNotBlank()) {
                CourseMetaText(
                    text = shownLocation,
                    textColor = textColor,
                    maxLines = if (!hideOverflow) Int.MAX_VALUE else if (extended) 2 else 1,
                    overflow = overflow,
                )
            }
            if (entry.teacher.isNotBlank()) {
                CourseMetaText(
                    text = entry.teacher,
                    textColor = textColor,
                    maxLines = if (!hideOverflow) Int.MAX_VALUE else if (extended) 2 else 1,
                    overflow = overflow,
                )
            }
        }
    }
}

@Composable
private fun CourseMetaText(
    text: String,
    textColor: Color,
    maxLines: Int,
    overflow: TextOverflow,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontSize = 9.sp,
        lineHeight = 11.sp,
        color = textColor.copy(alpha = 0.82f),
        maxLines = maxLines,
        overflow = overflow,
    )
}

private data class CourseDetailField(
    val label: String,
    val value: String,
    val supporting: String = "",
)

@Composable
private fun buildCourseDetailFields(entry: Entry): List<CourseDetailField> {
    val periodsText = if (entry.periods.isNotBlank()) {
        stringResource(R.string.detail_periods, entry.periods)
    } else {
        ""
    }
    return buildList {
        add(
            CourseDetailField(
                label = stringResource(R.string.detail_time),
                value = entry.time,
                supporting = periodsText,
            ),
        )
        if (entry.location.isNotBlank()) {
            // 详情面板始终显示原始完整地点，不受课室显示优化设置影响（docs/android.md §3）。
            add(
                CourseDetailField(
                    label = stringResource(R.string.detail_location),
                    value = entry.location,
                ),
            )
        }
        if (entry.teacher.isNotBlank()) {
            add(
                CourseDetailField(
                    label = stringResource(R.string.detail_teacher),
                    value = entry.teacher,
                ),
            )
        }
        if (entry.weeksText.isNotBlank()) {
            add(
                CourseDetailField(
                    label = stringResource(R.string.detail_weeks),
                    value = entry.weeksText,
                ),
            )
        }
    }
}

/**
 * 课程详情底部弹层（双风格原生适配）：
 * - Miuix：常驻组合树的 `OverlayBottomSheet(title = null)` + `OverlaySessionGuard` + 课程色横幅 + `Card` 分组；
 * - MD3E：`ModalBottomSheet`（`28.dp` 顶角 + `DragHandle`）+ `2.dp` 窄缝分组 + `MediumContainerHeight` 形变按钮。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CourseDetailSheet(
    show: Boolean,
    target: CourseTarget?,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit,
) {
    val uiStyle = LocalUiStyle.current
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val guard = remember { OverlaySessionGuard() }
    val activeToken = guard.onShowChanged(show)
    val latestShow by rememberUpdatedState(show)
    val latestOnDismissFinished by rememberUpdatedState(onDismissFinished)

    when (uiStyle) {
        UiStyle.MIUIX -> {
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
                val detailFields = buildCourseDetailFields(entry)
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
                                    MiuixHorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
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

        UiStyle.M3E -> {
            if (!show || target == null) return
            val entry = target.entry
            val palette = coursePalette(entry.name)
            val detailFields = buildCourseDetailFields(entry)
            val dateLabel = "${prettyDate(target.day.date)} · 周${target.day.weekdayCn}"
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
    }
}

private enum class CourseDetailCopyMode(
    val labelRes: Int,
    val copiedRes: Int,
) {
    TITLE(R.string.detail_copy_title, R.string.detail_copied_title),
    FULL(R.string.detail_copy_full, R.string.detail_copied_full),
}

@Composable
private fun formatCourseDetailCopyText(
    entry: Entry,
    dateLabel: String,
): String {
    val timeLabel = stringResource(R.string.detail_time)
    val locationLabel = stringResource(R.string.detail_location)
    val teacherLabel = stringResource(R.string.detail_teacher)
    val weeksLabel = stringResource(R.string.detail_weeks)
    val periodsText = if (entry.periods.isNotBlank()) {
        stringResource(R.string.detail_periods, entry.periods)
    } else {
        ""
    }
    return buildString {
        append(entry.name)
        if (dateLabel.isNotBlank()) {
            append('\n').append(dateLabel)
        }
        if (entry.time.isNotBlank()) {
            append('\n').append(timeLabel).append("：").append(entry.time)
            if (periodsText.isNotBlank()) {
                append("（").append(periodsText).append("）")
            }
        }
        if (entry.location.isNotBlank()) {
            append('\n').append(locationLabel).append("：").append(entry.location)
        }
        if (entry.teacher.isNotBlank()) {
            append('\n').append(teacherLabel).append("：").append(entry.teacher)
        }
        if (entry.weeksText.isNotBlank()) {
            append('\n').append(weeksLabel).append("：").append(entry.weeksText)
        }
    }
}

/**
 * 课程详情底部操作栏（课表页与速览页复用）：
 * 左侧「取消」（MD3E 无描边/无药丸背景），右侧拆分按钮默认复制课程标题，可展开下拉切换为复制课程详情。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CourseDetailFooterActions(
    entry: Entry,
    dateLabel: String,
    onDismiss: () -> Unit,
) {
    val uiStyle = LocalUiStyle.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var copyMode by remember { mutableStateOf(CourseDetailCopyMode.TITLE) }
    var menuExpanded by remember { mutableStateOf(false) }

    val fullDetailText = formatCourseDetailCopyText(entry = entry, dateLabel = dateLabel)
    val modeLabel = stringResource(copyMode.labelRes)
    val copiedMessage = stringResource(copyMode.copiedRes)
    val copyOptionsDesc = stringResource(R.string.detail_copy_options)
    val modes = CourseDetailCopyMode.entries

    val performCopy: () -> Unit = {
        val textToCopy = when (copyMode) {
            CourseDetailCopyMode.TITLE -> entry.name
            CourseDetailCopyMode.FULL -> fullDetailText
        }
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText(modeLabel, textToCopy))
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (menuExpanded) 180f else 0f,
        label = "courseDetailCopyChevron",
    )

    when (uiStyle) {
        UiStyle.MIUIX -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiuixTextButton(
                    text = stringResource(android.R.string.cancel),
                    onClick = onDismiss,
                    colors = MiuixButtonDefaults.textButtonColors(),
                    modifier = Modifier.weight(1f),
                )
                Box {
                    val primaryColor = MiuixTheme.colorScheme.primary
                    val onPrimaryColor = MiuixTheme.colorScheme.onPrimary
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        val leadingShape = RoundedCornerShape(
                            topStart = 16.dp,
                            bottomStart = 16.dp,
                            topEnd = 4.dp,
                            bottomEnd = 4.dp,
                        )
                        val trailingShape = RoundedCornerShape(
                            topStart = 4.dp,
                            bottomStart = 4.dp,
                            topEnd = 16.dp,
                            bottomEnd = 16.dp,
                        )
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(leadingShape)
                                .background(primaryColor)
                                .clickable(role = Role.Button, onClick = performCopy)
                                .padding(start = 16.dp, end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            MiuixIcon(
                                imageVector = TabIcons.Copy,
                                contentDescription = null,
                                tint = onPrimaryColor,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            MiuixText(
                                text = modeLabel,
                                style = MiuixTheme.textStyles.button,
                                color = onPrimaryColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(trailingShape)
                                .background(primaryColor)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = copyOptionsDesc,
                                    onClick = { menuExpanded = !menuExpanded },
                                )
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            MiuixIcon(
                                imageVector = TabIcons.ChevronDown,
                                contentDescription = copyOptionsDesc,
                                tint = onPrimaryColor,
                                modifier = Modifier
                                    .size(18.dp)
                                    .graphicsLayer { rotationZ = chevronRotation },
                            )
                        }
                    }

                    WindowListPopup(
                        show = menuExpanded,
                        alignment = MiuixPopupPositionProvider.Align.TopEnd,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        MiuixListPopupColumn {
                            modes.forEachIndexed { index, mode ->
                                MiuixDropdownImpl(
                                    text = stringResource(mode.labelRes),
                                    optionSize = modes.size,
                                    isSelected = copyMode == mode,
                                    index = index,
                                    onSelectedIndexChange = {
                                        copyMode = mode
                                        menuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        UiStyle.M3E -> {
            val buttonHeight = ButtonDefaults.MediumContainerHeight
            val buttonShapes = ButtonDefaults.shapesFor(buttonHeight)
            val buttonPadding = ButtonDefaults.contentPaddingFor(buttonHeight)
            val buttonTextStyle = ButtonDefaults.textStyleFor(buttonHeight)
            val leadingShapes = SplitButtonDefaults.leadingButtonShapesFor(buttonHeight)
            val trailingShapes = SplitButtonDefaults.trailingButtonShapesFor(buttonHeight)
            val leadingPadding = SplitButtonDefaults.leadingButtonContentPaddingFor(buttonHeight)
            val trailingPadding = SplitButtonDefaults.trailingButtonContentPaddingFor(buttonHeight)
            val iconSize = ButtonDefaults.iconSizeFor(buttonHeight)
            val iconSpacing = ButtonDefaults.iconSpacingFor(buttonHeight)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onDismiss,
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

                Box {
                    SplitButtonLayout(
                        leadingButton = {
                            SplitButtonDefaults.LeadingButton(
                                onClick = performCopy,
                                shapes = leadingShapes,
                                contentPadding = leadingPadding,
                                modifier = Modifier.heightIn(min = buttonHeight),
                            ) {
                                Icon(
                                    imageVector = TabIcons.Copy,
                                    contentDescription = null,
                                    modifier = Modifier.size(iconSize),
                                )
                                Spacer(Modifier.width(iconSpacing))
                                Text(
                                    text = modeLabel,
                                    style = buttonTextStyle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        trailingButton = {
                            SplitButtonDefaults.TrailingButton(
                                checked = menuExpanded,
                                onCheckedChange = { menuExpanded = it },
                                shapes = trailingShapes,
                                contentPadding = trailingPadding,
                                modifier = Modifier.heightIn(min = buttonHeight),
                            ) {
                                Icon(
                                    imageVector = TabIcons.ChevronDown,
                                    contentDescription = copyOptionsDesc,
                                    modifier = Modifier
                                        .size(iconSize)
                                        .graphicsLayer { rotationZ = chevronRotation },
                                )
                            }
                        },
                    )
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        modes.forEach { mode ->
                            DropdownMenuItem(
                                text = {
                                    Text(stringResource(mode.labelRes))
                                },
                                trailingIcon = if (mode == copyMode) {
                                    {
                                        Icon(
                                            imageVector = TabIcons.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                } else {
                                    null
                                },
                                onClick = {
                                    copyMode = mode
                                    menuExpanded = false
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 导出课表 CSV 确认弹层（经 `StyleBottomSheet` 双风格适配，Miuix 侧常驻组合树 + `OverlaySessionGuard`）。
 * 保持 SAF 系统文件选择器与流式 UTF-8 写盘，无需存储权限。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TimetableExportConfirmSheet(
    show: Boolean,
    export: TimetableExport?,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit,
) {
    val uiStyle = LocalUiStyle.current
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    val latestExport by rememberUpdatedState(export)
    val latestOnDismiss by rememberUpdatedState(onDismiss)

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(TIMETABLE_CSV_MIME_TYPE),
    ) { uri ->
        val currentExport = latestExport
        if (uri == null || currentExport == null) {
            saving = false
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val ok = withContext(NonCancellable + Dispatchers.IO) {
                writeTimetableCsv(appContext, uri, currentExport.csv)
            }
            saving = false
            Toast.makeText(
                appContext,
                appContext.getString(if (ok) R.string.export_saved else R.string.export_failed),
                Toast.LENGTH_SHORT,
            ).show()
            if (ok && isActive) latestOnDismiss()
        }
    }

    StyleBottomSheet(
        show = show && export != null,
        onDismissRequest = { if (!saving) onDismiss() },
        scope = OverlayScope.PAGE,
        title = stringResource(R.string.export_title),
        onDismissFinished = {
            saving = false
            onDismissFinished()
        },
    ) {
        val currentExport = export ?: return@StyleBottomSheet
        when (uiStyle) {
            UiStyle.MIUIX -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    MiuixCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            MiuixText(
                                text = stringResource(R.string.export_filename),
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            Spacer(Modifier.height(3.dp))
                            MiuixText(
                                text = currentExport.filename,
                                style = MiuixTheme.textStyles.body2,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onBackground,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        MiuixHorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                MiuixText(
                                    text = stringResource(R.string.export_lessons),
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                                Spacer(Modifier.height(2.dp))
                                MiuixText(
                                    text = stringResource(R.string.export_lessons_value, currentExport.lessonCount),
                                    style = MiuixTheme.textStyles.body1,
                                    fontWeight = FontWeight.Bold,
                                    color = MiuixTheme.colorScheme.primary,
                                )
                            }
                            if (currentExport.syncedAt.isNotBlank()) {
                                Column(modifier = Modifier.weight(1f)) {
                                    MiuixText(
                                        text = stringResource(R.string.export_synced_at),
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    MiuixText(
                                        text = shortStamp(currentExport.syncedAt),
                                        style = MiuixTheme.textStyles.body1,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    MiuixText(
                        text = stringResource(R.string.export_hint),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }

                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    MiuixTextButton(
                        text = stringResource(android.R.string.cancel),
                        onClick = onDismiss,
                        enabled = !saving,
                        colors = MiuixButtonDefaults.textButtonColors(),
                        modifier = Modifier.weight(1f),
                    )
                    MiuixButton(
                        onClick = {
                            saving = true
                            picker.launch(currentExport.filename)
                        },
                        enabled = !saving,
                        colors = MiuixButtonDefaults.buttonColorsPrimary(),
                        modifier = Modifier.weight(1f),
                    ) {
                        if (saving) {
                            StyleLoadingIndicator(
                                inlineButton = true,
                                color = MiuixTheme.colorScheme.onPrimary,
                                size = 18.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        MiuixText(
                            text = stringResource(if (saving) R.string.export_saving else R.string.action_save),
                            style = MiuixTheme.textStyles.button,
                            color = MiuixTheme.colorScheme.onPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            UiStyle.M3E -> {
                val buttonHeight = ButtonDefaults.MediumContainerHeight
                val buttonShapes = ButtonDefaults.shapesFor(buttonHeight)
                val buttonPadding = ButtonDefaults.contentPaddingFor(buttonHeight)
                val buttonTextStyle = ButtonDefaults.textStyleFor(buttonHeight)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    Surface(
                        shape = m3eGroupShape(GroupPosition.FIRST, outerCorner = 20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.export_filename),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = currentExport.filename,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Spacer(Modifier.height(KitM3EGroupMetrics.SegmentedGap))

                    if (currentExport.syncedAt.isNotBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(KitM3EGroupMetrics.SegmentedGap),
                        ) {
                            M3EExportMetricTile(
                                label = stringResource(R.string.export_lessons),
                                value = stringResource(R.string.export_lessons_value, currentExport.lessonCount),
                                valueColor = MaterialTheme.colorScheme.primary,
                                shape = RoundedCornerShape(
                                    topStart = KitM3EGroupMetrics.InnerCorner,
                                    topEnd = KitM3EGroupMetrics.InnerCorner,
                                    bottomEnd = KitM3EGroupMetrics.InnerCorner,
                                    bottomStart = 20.dp,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            M3EExportMetricTile(
                                label = stringResource(R.string.export_synced_at),
                                value = shortStamp(currentExport.syncedAt),
                                valueColor = MaterialTheme.colorScheme.onSurface,
                                shape = RoundedCornerShape(
                                    topStart = KitM3EGroupMetrics.InnerCorner,
                                    topEnd = KitM3EGroupMetrics.InnerCorner,
                                    bottomEnd = 20.dp,
                                    bottomStart = KitM3EGroupMetrics.InnerCorner,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        M3EExportMetricTile(
                            label = stringResource(R.string.export_lessons),
                            value = stringResource(R.string.export_lessons_value, currentExport.lessonCount),
                            valueColor = MaterialTheme.colorScheme.primary,
                            shape = m3eGroupShape(GroupPosition.LAST, outerCorner = 20.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.export_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }

                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TextButton(
                        enabled = !saving,
                        onClick = onDismiss,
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
                        enabled = !saving,
                        onClick = {
                            saving = true
                            picker.launch(currentExport.filename)
                        },
                        shapes = buttonShapes,
                        contentPadding = buttonPadding,
                        modifier = Modifier
                            .weight(1.4f)
                            .heightIn(min = buttonHeight),
                    ) {
                        if (saving) {
                            StyleLoadingIndicator(
                                inlineButton = true,
                                color = MaterialTheme.colorScheme.onPrimary,
                                size = 18.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = stringResource(if (saving) R.string.export_saving else R.string.action_save),
                            style = buttonTextStyle,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun M3EExportMetricTile(
    label: String,
    value: String,
    valueColor: Color,
    shape: Shape,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun writeTimetableCsv(context: Context, uri: Uri, csv: String): Boolean {
    for (mode in listOf("wt", "w")) {
        try {
            val out = context.contentResolver.openOutputStream(uri, mode) ?: continue
            OutputStreamWriter(out, Charsets.UTF_8).buffered().use { writer ->
                writer.write(csv)
                writer.flush()
            }
            return true
        } catch (_: IllegalArgumentException) {
            continue
        } catch (_: Exception) {
            return false
        }
    }
    return false
}

/** `2026-11-07` → `2026/11/7`：去掉前导零，与课表习惯一致。 */
internal fun prettyDate(iso: String): String {
    val parts = iso.split('-')
    if (parts.size != 3) return iso
    val month = parts[1].trimStart('0').ifBlank { "0" }
    val day = parts[2].trimStart('0').ifBlank { "0" }
    return "${parts[0]}/$month/$day"
}

internal fun shortStamp(rfc3339: String): String {
    if (rfc3339.length < 16) return rfc3339
    return rfc3339.substring(5, 10).replace('-', '/') + " " + rfc3339.substring(11, 16)
}
