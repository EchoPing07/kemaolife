package com.github.echoping07.kemaolife.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.DaySchedule
import com.github.echoping07.kemaolife.data.Entry
import com.github.echoping07.kemaolife.ui.theme.coursePalette
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.launch

private val RowHeight = 52.dp
private val HeaderHeight = 46.dp
private val WeekStripHeight = 64.dp
private val GutterWidth = 26.dp
private val GridEndPadding = 8.dp
private val WEEKDAY_CN = listOf("一", "二", "三", "四", "五", "六", "日")

private data class CourseTarget(val day: DaySchedule, val entry: Entry)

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
    var showWeekPicker by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<CourseTarget?>(null) }
    val week = state.week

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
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
            onOpenWeekPicker = { showWeekPicker = true },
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
                        onCourseClick = { day, entry -> detail = CourseTarget(day, entry) },
                    )
                }
            } else if (state.weekLoading) {
                LoadingBlock()
            } else {
                MissingCacheHint(
                    // 真错误走 snackbar / 设置页；空态只给中性引导 + 可操作入口，
                    // 不把内部初始化状态摊到课表位。
                    text = state.timetableError ?: stringResource(R.string.timetable_cache_missing),
                    onSync = { viewModel.syncTimetable() },
                )
            }
        }
    }

    if (showWeekPicker) {
        WeekPickerSheet(
            weeks = pages,
            selectedWeek = week?.week,
            currentWeek = state.currentWeek,
            onSelect = { target ->
                showWeekPicker = false
                goToWeek(target)
            },
            onBackToCurrent = {
                showWeekPicker = false
                // 当前周由 Go 的 week=0 判定，UI 不自己换算周次。
                viewModel.loadCachedWeek(0)
            },
            onDismiss = { showWeekPicker = false },
        )
    }

    detail?.let { target ->
        CourseDetailSheet(
            entry = target.entry,
            day = target.day,
            onDismiss = { detail = null },
        )
    }

    // 导出底部面板：确认文件名与数据时间后再落到用户选的位置（SAF，不需要存储权限）。
    state.exportSheet?.let { sheet ->
        TimetableExportSheet(state = sheet, onDismiss = { viewModel.closeExport() })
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
            EmptyHint(
                text = stringResource(R.string.timetable_not_in_semester),
                modifier = Modifier.padding(20.dp),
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
        state == PageState.CURRENT && loading -> LoadingBlock()
        state == PageState.CURRENT -> MissingCacheHint(
            // 真错误走 snackbar / 设置页；空态只给中性引导 + 可操作入口，
            // 不把内部初始化状态摊到课表位。
            text = error ?: stringResource(R.string.timetable_cache_missing),
            onSync = onSync,
        )
        // 邻居页还没预取到：留白即可，落页时 LaunchedEffect 会补读并补上内容。
        else -> Box(Modifier.fillMaxSize())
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
    Column(modifier = Modifier.padding(start = 16.dp, end = 6.dp)) {
        // 固定两行的头部高度：左侧日期与周次分别贴顶 / 贴底，右侧按钮与时间
        // 同样贴顶 / 贴底，两侧底边齐平；放大的日期只填补中间留白，不撑高头部。
        Row(modifier = Modifier.height(HeaderHeight)) {
            // 标准圆弧比连续曲率在角部退让更多：贴边的日期 / 周次会被圆角 clip 啃掉
            // 左上角的年份与左下角的「第」。水平内边距让文字离开裁切区；clip 与
            // clickable 仍作用于外层整块，点击热区与 ripple 圆角不变，贴顶 / 贴底也不变。
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(role = Role.Button, onClick = onOpenWeekPicker)
                    .padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (todayDate.isBlank()) stringResource(R.string.tab_timetable) else prettyDate(todayDate),
                    style = MaterialTheme.typography.headlineSmall.copy(lineHeight = 26.sp),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                if (week != null) {
                    Text(
                        text = buildString {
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
                        },
                        style = MaterialTheme.typography.labelLarge.copy(lineHeight = 18.sp),
                        // 周次与周几都用正文色：主题色在这行偏弱，容易只看见数字。
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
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
                Row {
                    HeaderActionButton(
                        enabled = !exporting,
                        loading = exporting,
                        icon = TabIcons.Export,
                        contentDescription = stringResource(R.string.action_export),
                        onClick = onExport,
                    )
                    RefreshAction(
                        loading = loading,
                        result = refreshResult,
                        contentDescription = stringResource(R.string.action_refresh),
                        onClick = onRefresh,
                        modifier = Modifier.size(width = 40.dp, height = 30.dp).offset(y = HeaderIconLift),
                    )
                }
                when {
                    stale -> MetaText(
                        text = stringResource(R.string.data_stale_short, shortStamp(syncedAt)),
                        emphasize = true,
                    )
                    syncedAt.isNotBlank() -> MetaText(
                        stringResource(R.string.data_synced_at, shortStamp(syncedAt)),
                    )
                }
            }
        }
    }
}

/** 头部图标按钮：导出 / 刷新同构，只差图标、状态与回调。 */
@Composable
private fun HeaderActionButton(
    enabled: Boolean,
    loading: Boolean,
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(width = 40.dp, height = 30.dp)) {
        // 30dp 高的点击框内图标垂直居中；微抬 2dp 与日期行中心对齐。
        if (loading) {
            ExpressiveLoadingIndicator(size = 20.dp, modifier = Modifier.offset(y = HeaderIconLift))
        } else {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier
                    .size(21.dp)
                    .offset(y = HeaderIconLift),
            )
        }
    }
}

/** 头部图标在 30dp 高点击框内的上抬量，让图标与日期那一行视觉对齐。 */
private val HeaderIconLift = (-2).dp

/** 周次与手势翻页共用同一个页码序列，底部面板不再引入另一套日期选择状态。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeekPickerSheet(
    weeks: List<Int>,
    selectedWeek: Int?,
    currentWeek: Int?,
    onSelect: (Int) -> Unit,
    onBackToCurrent: () -> Unit,
    onDismiss: () -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val initialRowIndex = (weeks.indexOf(selectedWeek).coerceAtLeast(0) / 4) * 4
    val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = initialRowIndex)
    val subtitle = currentWeek?.let { stringResource(R.string.week_actual_current, it) }
        ?: stringResource(R.string.week_not_current)
    val isViewingCurrent = selectedWeek != null && currentWeek != null && selectedWeek == currentWeek

    ExpressiveModalBottomSheet(onDismissRequest = onDismiss) {
        ExpressiveSheetHeader(
            title = stringResource(R.string.timetable_pick_week),
            subtitle = subtitle,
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
                WeekPickerTile(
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
            OutlinedButton(
                onClick = onDismiss,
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
            if (isViewingCurrent) {
                FilledTonalButton(
                    onClick = onBackToCurrent,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1.4f)
                        .height(ExpressiveSheetButtonHeight),
                ) {
                    Text(
                        text = stringResource(R.string.week_current),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            } else {
                Button(
                    onClick = onBackToCurrent,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1.4f)
                        .height(ExpressiveSheetButtonHeight),
                ) {
                    Text(
                        text = stringResource(R.string.week_current),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun WeekPickerTile(
    week: Int,
    selected: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    val shape = when {
        selected -> CircleShape
        isCurrent -> RoundedCornerShape(20.dp)
        else -> RoundedCornerShape(16.dp)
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
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected || isCurrent) FontWeight.Bold else FontWeight.Medium,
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
    val firstDate = days.firstOrNull()?.date
    val monthText = remember(firstDate) {
        firstDate?.substringAfter('-', "")?.substringBefore('-')?.toIntOrNull()?.toString().orEmpty()
    }
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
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
                    modifier = Modifier.fillMaxWidth().height(RowHeight),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = row.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CourseDetailSheet(
    entry: Entry,
    day: DaySchedule?,
    onDismiss: () -> Unit,
) {
    val palette = coursePalette(entry.name)
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val periodsText = if (entry.periods.isNotBlank()) {
        stringResource(R.string.detail_periods, entry.periods)
    } else {
        ""
    }
    val detailFields = buildList {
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

    ExpressiveModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = screenHeight * 0.66f)
                .verticalScroll(rememberScrollState()),
        ) {
            // 课程色块主视觉横幅：承接网格课程色，强化点击后的视觉连续性。
            Surface(
                shape = RoundedCornerShape(PageCorners.Nested),
                color = palette.container,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                    val dateLabel = day?.let { "${prettyDate(it.date)} · 周${it.weekdayCn}" }.orEmpty()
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
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.onContainer,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            detailFields.forEachIndexed { index, field ->
                if (index > 0) GroupGap()
                ExpressiveSheetGroupSurface(
                    position = groupPositionFor(index, detailFields.size),
                    modifier = Modifier.fillMaxWidth(),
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

/** 本地还没有课表缓存时的空态：给出同步出口。 */
@Composable
private fun MissingCacheHint(text: String, onSync: () -> Unit) {
    Column(
        modifier = Modifier.padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmptyHint(text = text)
        Spacer(Modifier.height(12.dp))
        androidx.compose.material3.Button(onClick = onSync, shape = CircleShape) {
            Text(stringResource(R.string.action_sync))
        }
    }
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
