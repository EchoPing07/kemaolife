package com.github.echoping07.kemaolife.widget

import com.github.echoping07.kemaolife.data.DaySchedule
import com.github.echoping07.kemaolife.data.Entry
import com.github.echoping07.kemaolife.ui.theme.courseBarColorArgb
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** 当天课表小组件单条课程的展示模型（纯展示投影，不做周次/学期业务计算）。 */
internal data class WidgetCourseItem(
    val name: String,
    val subtitle: String,
    val timeText: String,
    val barColorArgb: Int,
)

internal enum class TodayWidgetEmptyReason {
    NO_DATA,
    NOT_IN_SEMESTER,
    NO_CLASS_TODAY,
    ALL_ENDED_TODAY,
}

internal sealed class TodayWidgetState {
    data class HasCourses(
        val items: List<WidgetCourseItem>,
    ) : TodayWidgetState()

    data class Empty(
        val reason: TodayWidgetEmptyReason,
    ) : TodayWidgetState()
}

/** 「今日课程」小组件尺寸档位：按宿主的可用宽高选择头部文案与条目紧凑度。 */
internal enum class TodayWidgetSizeMode {
    /** 窄 2 列（如 2×2）：精简头部并限制 2 节以上时课名占 1 行，避免第二节被截断。 */
    COMPACT_NARROW,

    /** 3 列两行（2×3）：补偿部分定制桌面 2×3 缩放，保证两节课宽松饱满、不挤进第三节。 */
    TWO_ROW_3COL,

    /** 4 列两行（2×4）：标准紧凑两行，保持双节完整展示。 */
    TWO_ROW_4COL,

    /** 3 行及以上（3×3 / 4×4 等）：恢复标准字号并允许课名两行换行。 */
    TALL,
}

/** 「下节课」（1×2）小组件展示状态：地点与时间分行展示，避免窄卡被截断成 `@...`。 */
internal sealed class NextClassWidgetState {
    data class HasNext(
        val name: String,
        val locationText: String,
        val timeText: String,
        val barColorArgb: Int,
    ) : NextClassWidgetState()

    data class Empty(
        val reason: TodayWidgetEmptyReason,
    ) : NextClassWidgetState()
}

/** 「近日课程」小组件单张子卡条目。 */
internal data class UpcomingCardItem(
    val name: String,
    val locationText: String,
    val timeText: String,
    val barColorArgb: Int,
)

internal enum class UpcomingRightEmptyReason {
    NO_DATA,
    NOT_IN_SEMESTER,
    NO_UPCOMING_CLASSES,
}

/** 「近日课程」中今天之后的某个有课日（日期标题 + 当天全部课程）。 */
internal data class UpcomingDaySection(
    val header: String,
    val items: List<UpcomingCardItem>,
)

/**
 * 「近日课程」小组件展示状态：今天剩余课程与之后若干有课日按顺序给出，
 * 具体排到哪一栏、排几张由 [TodayTimetableWidgetLogic.layoutUpcomingFlow] 按实际可用高度决定。
 */
internal data class UpcomingWidgetState(
    val todayDayNumber: String,
    val todayWeekday: String,
    val weekText: String,
    val todayItems: List<UpcomingCardItem>,
    val todayEmptyReason: TodayWidgetEmptyReason?,
    val sections: List<UpcomingDaySection>,
    val rightEmptyReason: UpcomingRightEmptyReason?,
)

/** 「近日课程」流式排版中的一行。 */
internal sealed class UpcomingFlowRow {
    /** 今天之后某日的日期标题（如 `明天` / `后天 · 周日`）。 */
    data class DayHeader(
        val text: String,
    ) : UpcomingFlowRow()

    data class Course(
        val item: UpcomingCardItem,
    ) : UpcomingFlowRow()

    /**
     * 排不下时的汇总行：[count] 为未展示的节数；[partial] 表示同组已展示过至少一节
     * （文案区分「其他 N 节课」与「N 节课」）。
     */
    data class More(
        val count: Int,
        val partial: Boolean,
    ) : UpcomingFlowRow()
}

/** 「近日课程」左右两栏的最终排版结果。 */
internal data class UpcomingFlowLayout(
    val left: List<UpcomingFlowRow>,
    val right: List<UpcomingFlowRow>,
)

/** 「近日课程」宽度档位：2~3 列紧凑 vs 4 列及以上标准。 */
internal enum class UpcomingWidgetSizeMode {
    COMPACT_3COL,
    REGULAR_4COL,
}

/**
 * 桌面课表小组件的纯函数逻辑（无 Android 依赖，便于 JVM 单测直接覆盖）：
 * - 按当前时刻过滤已结束课程（`now >= endTime` 自动隐藏）；
 * - 生成单条课程的副标题（地点 + 教师）、格式化时间段与左侧彩色竖条；
 * - 为「今日课程」「下节课」「近日课程」三种小组件形态产出自适应展示状态；
 * - 计算下一次小组件刷新闹钟时刻（下一个最近下课时刻 + 1 秒，当天无剩余课程则取次日 00:01）。
 */
internal object TodayTimetableWidgetLogic {
    /**
     * 解析 `entry.time`（如 `"15:30~16:50"` 或 `"15:30 - 16:50"`）的结束分钟数（0..1440）。
     * 格式缺失或不可解析时返回 null（调用方保守保留该课程，不误藏）。
     */
    fun parseEndMinuteOfDay(timeRange: String): Int? {
        val raw = timeRange.trim()
        if (raw.isEmpty()) return null
        val sepIndex = raw.indexOf('~').takeIf { it >= 0 } ?: raw.indexOf('-')
        if (sepIndex < 0) return null
        val endPart = raw.substring(sepIndex + 1).trim()
        val colonIndex = endPart.indexOf(':')
        if (colonIndex <= 0 || colonIndex == endPart.lastIndex) return null
        val hour = endPart.substring(0, colonIndex).trim().toIntOrNull() ?: return null
        val minute = endPart.substring(colonIndex + 1).trim().toIntOrNull() ?: return null
        if (hour == 24 && minute == 0) return 24 * 60
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }

    /** 过滤出尚未结束的课程；无法解析下课时间的课程保守保留。 */
    fun filterUpcomingEntries(
        entries: List<Entry>,
        nowMinuteOfDay: Int,
    ): List<Entry> =
        entries.filter { entry ->
            val endMinute = parseEndMinuteOfDay(entry.time)
            endMinute == null || endMinute > nowMinuteOfDay
        }

    /** 统一格式化时间段：`"15:30~16:50"` → `"15:30 - 16:50"`；缺时间段时回退节次。 */
    fun formatDisplayTime(
        timeRange: String,
        periods: String,
    ): String {
        val raw = timeRange.trim()
        if (raw.isNotEmpty()) {
            val sepIndex = raw.indexOf('~')
            if (sepIndex > 0 && sepIndex < raw.lastIndex) {
                val start = raw.substring(0, sepIndex).trim()
                val end = raw.substring(sepIndex + 1).trim()
                if (start.isNotEmpty() && end.isNotEmpty()) {
                    return "$start - $end"
                }
            }
            return raw
        }
        val cleanPeriods = periods.trim()
        return if (cleanPeriods.isNotEmpty()) "第${cleanPeriods}节" else ""
    }

    /** 拼接第二行副标题：`地点 教师`（遵循 App 内「课室显示优化」「课室前显示@」偏好）。 */
    fun formatCourseSubtitle(
        entry: Entry,
        optimizeLocation: Boolean,
        prefixLocationAt: Boolean,
    ): String {
        val location = entry.displayLocation(optimize = optimizeLocation, prefixAt = prefixLocationAt).trim()
        val teacher = entry.teacher.trim()
        return when {
            location.isNotEmpty() && teacher.isNotEmpty() -> "$location $teacher"
            location.isNotEmpty() -> location
            else -> teacher
        }
    }

    /** 组装当天小组件展示状态：自动隐藏已结束课程，并复用 App 课表的课程名配色。 */
    fun buildState(
        day: DaySchedule?,
        nowMinuteOfDay: Int,
        optimizeLocation: Boolean,
        prefixLocationAt: Boolean,
        isDark: Boolean,
    ): TodayWidgetState {
        if (day == null) return TodayWidgetState.Empty(TodayWidgetEmptyReason.NO_DATA)
        if (!day.inSemester) return TodayWidgetState.Empty(TodayWidgetEmptyReason.NOT_IN_SEMESTER)
        if (day.entries.isEmpty()) return TodayWidgetState.Empty(TodayWidgetEmptyReason.NO_CLASS_TODAY)

        val upcoming = filterUpcomingEntries(day.entries, nowMinuteOfDay)
        if (upcoming.isEmpty()) {
            return TodayWidgetState.Empty(TodayWidgetEmptyReason.ALL_ENDED_TODAY)
        }
        val items =
            upcoming.map { entry ->
                WidgetCourseItem(
                    name = entry.name.trim(),
                    subtitle = formatCourseSubtitle(entry, optimizeLocation, prefixLocationAt),
                    timeText = formatDisplayTime(entry.time, entry.periods),
                    barColorArgb = courseBarColorArgb(entry.name, isDark),
                )
            }
        return TodayWidgetState.HasCourses(items)
    }

    /** 组装「下节课」（1×2）展示状态：取当天首条尚未结束的课程，地点与时间分两行输出。 */
    fun buildNextClassState(
        day: DaySchedule?,
        nowMinuteOfDay: Int,
        optimizeLocation: Boolean,
        prefixLocationAt: Boolean,
        isDark: Boolean,
    ): NextClassWidgetState {
        if (day == null) return NextClassWidgetState.Empty(TodayWidgetEmptyReason.NO_DATA)
        if (!day.inSemester) return NextClassWidgetState.Empty(TodayWidgetEmptyReason.NOT_IN_SEMESTER)
        if (day.entries.isEmpty()) return NextClassWidgetState.Empty(TodayWidgetEmptyReason.NO_CLASS_TODAY)

        val next =
            filterUpcomingEntries(day.entries, nowMinuteOfDay).firstOrNull()
                ?: return NextClassWidgetState.Empty(TodayWidgetEmptyReason.ALL_ENDED_TODAY)

        return NextClassWidgetState.HasNext(
            name = next.name.trim(),
            locationText = next.displayLocation(optimize = optimizeLocation, prefixAt = prefixLocationAt).trim(),
            timeText = formatDisplayTime(next.time, next.periods),
            barColorArgb = courseBarColorArgb(next.name, isDark),
        )
    }

    /** 组装「近日课程」展示状态：今天全部剩余课程 + 之后有课日（附带第几周）。 */
    fun buildUpcomingState(
        today: DaySchedule?,
        upcomingDays: List<DaySchedule>,
        nowMillis: Long,
        optimizeLocation: Boolean,
        prefixLocationAt: Boolean,
        isDark: Boolean,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): UpcomingWidgetState {
        val nowMinute = nowMinuteOfDay(nowMillis, timeZone)
        val todayState = buildState(today, nowMinute, optimizeLocation, prefixLocationAt, isDark)
        val todayItems: List<UpcomingCardItem>
        val todayEmptyReason: TodayWidgetEmptyReason?

        when (todayState) {
            is TodayWidgetState.HasCourses -> {
                val upcomingToday = filterUpcomingEntries(today!!.entries, nowMinute)
                todayItems =
                    upcomingToday.map { entry ->
                        toUpcomingCardItem(entry, optimizeLocation, prefixLocationAt, isDark)
                    }
                todayEmptyReason = null
            }

            is TodayWidgetState.Empty -> {
                todayItems = emptyList()
                todayEmptyReason = todayState.reason
            }
        }

        val weekNum = today?.takeIf { it.inSemester && it.week > 0 }?.week
        val weekText = if (weekNum != null) "第${weekNum}周" else ""

        val todayYmd = formatYmd(nowMillis, timeZone)
        val sections =
            upcomingDays
                .filter { it.inSemester && it.entries.isNotEmpty() }
                .map { day ->
                    UpcomingDaySection(
                        header = formatUpcomingDayHeader(todayYmd, day, timeZone),
                        items =
                            day.entries.map { entry ->
                                toUpcomingCardItem(entry, optimizeLocation, prefixLocationAt, isDark)
                            },
                    )
                }
        val rightEmptyReason: UpcomingRightEmptyReason? =
            if (sections.isNotEmpty()) {
                null
            } else {
                when {
                    today == null && upcomingDays.isEmpty() -> {
                        UpcomingRightEmptyReason.NO_DATA
                    }

                    today != null && !today.inSemester && upcomingDays.none { it.inSemester } -> {
                        UpcomingRightEmptyReason.NOT_IN_SEMESTER
                    }

                    else -> {
                        UpcomingRightEmptyReason.NO_UPCOMING_CLASSES
                    }
                }
            }

        return UpcomingWidgetState(
            todayDayNumber = formatHeaderDayOfMonth(nowMillis, timeZone),
            todayWeekday = formatHeaderWeekday(nowMillis, timeZone),
            weekText = weekText,
            todayItems = todayItems,
            todayEmptyReason = todayEmptyReason,
            sections = sections,
            rightEmptyReason = rightEmptyReason,
        )
    }

    /**
     * 「近日课程」大号日期旁的标签：`第15周 周五`；[stacked] 时周次与星期分两行，
     * 供窄宽度下一行放不下时使用（不截断）。非学期内只显示星期。
     */
    fun formatUpcomingHeaderLabel(
        weekText: String,
        weekday: String,
        stacked: Boolean,
    ): String {
        val parts = listOf(weekText.trim(), weekday.trim()).filter { it.isNotEmpty() }
        return parts.joinToString(if (stacked) "\n" else " ")
    }

    /**
     * 「近日课程」流式排版（纯函数）：
     * - 左栏（日期标题下方）只放今天的课；放不下的今天课程续排到右栏顶部（不加标题）；
     * - 今天排完后，右栏依次排之后各有课日：`日期标题 + 课程卡`，标题至少要能带上一行内容才放；
     * - 任何一组排不下时，用「其他 N 节课 / N 节课」汇总行收尾（必要时回退最后一张卡腾位置），
     *   保证剩余课程不会被静默吞掉，随后停止排版。
     *
     * [rowHeight] 返回单行内容高度（不含行间距），[rowGap] 为同栏相邻两行的间距，单位与容量一致。
     */
    fun layoutUpcomingFlow(
        todayItems: List<UpcomingCardItem>,
        sections: List<UpcomingDaySection>,
        leftCapacity: Float,
        rightCapacity: Float,
        rowGap: Float,
        rowHeight: (UpcomingFlowRow) -> Float,
    ): UpcomingFlowLayout {
        val left = FlowColumn(leftCapacity, rowGap)
        val right = FlowColumn(rightCapacity, rowGap)
        val columns = listOf(left, right)

        var colIndex = 0
        for ((index, item) in todayItems.withIndex()) {
            val row = UpcomingFlowRow.Course(item)
            val height = rowHeight(row)
            while (colIndex < columns.size && !columns[colIndex].fits(height)) colIndex++
            if (colIndex >= columns.size) {
                right.closeWithMore(todayItems.size - index, shownInGroup = index, rowHeight)
                return UpcomingFlowLayout(left.rows, right.rows)
            }
            columns[colIndex].add(row, height)
        }

        for (section in sections) {
            if (section.items.isEmpty()) continue
            val header = UpcomingFlowRow.DayHeader(section.header)
            val headerHeight = rowHeight(header)
            val firstCard = UpcomingFlowRow.Course(section.items.first())
            if (!right.fitsAll(headerHeight, rowHeight(firstCard))) {
                val more = UpcomingFlowRow.More(section.items.size, partial = false)
                if (right.fitsAll(headerHeight, rowHeight(more))) {
                    right.add(header, headerHeight)
                    right.add(more, rowHeight(more))
                }
                return UpcomingFlowLayout(left.rows, right.rows)
            }
            right.add(header, headerHeight)
            for ((index, item) in section.items.withIndex()) {
                val row = UpcomingFlowRow.Course(item)
                val height = rowHeight(row)
                if (!right.fits(height)) {
                    right.closeWithMore(section.items.size - index, shownInGroup = index, rowHeight)
                    return UpcomingFlowLayout(left.rows, right.rows)
                }
                right.add(row, height)
            }
        }
        return UpcomingFlowLayout(left.rows, right.rows)
    }

    /** 单栏累计高度记账；容量比较留 0.5 的容差，避免浮点误差把刚好放得下的行挤掉。 */
    private class FlowColumn(
        private val capacity: Float,
        private val gap: Float,
    ) {
        val rows = mutableListOf<UpcomingFlowRow>()
        private val heights = mutableListOf<Float>()
        private var used = 0f

        private fun cost(height: Float) = if (rows.isEmpty()) height else height + gap

        fun fits(height: Float) = used + cost(height) <= capacity + 0.5f

        fun fitsAll(
            first: Float,
            second: Float,
        ) = used + cost(first) + gap + second <= capacity + 0.5f

        fun add(
            row: UpcomingFlowRow,
            height: Float,
        ) {
            used += cost(height)
            rows += row
            heights += height
        }

        private fun removeLast(): UpcomingFlowRow {
            val height = heights.removeAt(heights.lastIndex)
            val row = rows.removeAt(rows.lastIndex)
            used -= if (rows.isEmpty()) height else height + gap
            return row
        }

        /** 以汇总行收尾：放不下时回退末尾课程卡（计入汇总），直到汇总行能放下或已无卡可退。 */
        fun closeWithMore(
            remaining: Int,
            shownInGroup: Int,
            rowHeight: (UpcomingFlowRow) -> Float,
        ) {
            var count = remaining
            var shown = shownInGroup
            var more = UpcomingFlowRow.More(count, partial = shown > 0)
            while (!fits(rowHeight(more)) && shown > 0 && rows.lastOrNull() is UpcomingFlowRow.Course) {
                removeLast()
                count++
                shown--
                more = UpcomingFlowRow.More(count, partial = shown > 0)
            }
            if (fits(rowHeight(more))) add(more, rowHeight(more))
        }
    }

    /** 根据宿主上报的最小宽高估算「今日课程」尺寸档位（0 = 未知，按 2×3 预设处理）。 */
    fun resolveTodayWidgetSizeMode(
        minWidthDp: Int,
        minHeightDp: Int,
    ): TodayWidgetSizeMode {
        if (minWidthDp in 1..209) return TodayWidgetSizeMode.COMPACT_NARROW
        if (minHeightDp >= 200) return TodayWidgetSizeMode.TALL
        if (minWidthDp in 210..315) return TodayWidgetSizeMode.TWO_ROW_3COL
        return TodayWidgetSizeMode.TWO_ROW_4COL
    }

    /** 根据宿主上报的最小宽度估算「近日课程」尺寸档位（0 = 未知，按默认 4 列处理）。 */
    fun resolveUpcomingWidgetSizeMode(minWidthDp: Int): UpcomingWidgetSizeMode =
        if (minWidthDp in 1..315) UpcomingWidgetSizeMode.COMPACT_3COL else UpcomingWidgetSizeMode.REGULAR_4COL

    /**
     * 计算下一次刷新的绝对时间戳（毫秒）：
     * - 优先取当天所有未结束课程里最早的下课时刻 + 1 秒（确保触发时 `now >= endTime`）；
     * - 当天无剩余课程、非学期内或暂无数据时，取次日 `00:01:00` 跨天刷新。
     */
    fun nextRefreshTriggerMillis(
        day: DaySchedule?,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Long {
        val nowCal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        var earliestEndMillis: Long? = null

        if (day != null && day.inSemester) {
            for (entry in day.entries) {
                val endMinute = parseEndMinuteOfDay(entry.time) ?: continue
                val triggerMillis = calendarForMinuteOfDay(nowCal, endMinute, second = 1).timeInMillis
                if (triggerMillis > nowMillis) {
                    if (earliestEndMillis == null || triggerMillis < earliestEndMillis) {
                        earliestEndMillis = triggerMillis
                    }
                }
            }
        }
        if (earliestEndMillis != null) return earliestEndMillis

        val nextDay =
            (nowCal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 1)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        return nextDay.timeInMillis
    }

    fun nowMinuteOfDay(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Int {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    /** 顶栏左侧标题：处于学期内且周次有效时附带当前周次（如 `课程表 · 第14周`），否则仅显示基础标题。 */
    fun formatHeaderTitle(
        baseTitle: String,
        day: DaySchedule?,
    ): String {
        val week = day?.takeIf { it.inSemester && it.week > 0 }?.week ?: return baseTitle
        return "$baseTitle · 第${week}周"
    }

    /** 窄 2×2 尺寸下的顶栏左侧标题：只保留 `第N周` 或短标题，防止与右侧日期挤压截断。 */
    fun formatHeaderTitleForSize(
        baseTitle: String,
        compactBaseTitle: String,
        day: DaySchedule?,
        sizeMode: TodayWidgetSizeMode,
    ): String {
        if (sizeMode != TodayWidgetSizeMode.COMPACT_NARROW) {
            return formatHeaderTitle(baseTitle, day)
        }
        val week = day?.takeIf { it.inSemester && it.week > 0 }?.week
        return if (week != null) "第${week}周" else compactBaseTitle
    }

    /** 顶栏日期格式：`M.d`（如 `12.2`）。 */
    fun formatHeaderDate(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        return "${cal.get(Calendar.MONTH) + 1}.${cal.get(Calendar.DAY_OF_MONTH)}"
    }

    /** 大号日数字格式：`d`（如 `18`）。 */
    fun formatHeaderDayOfMonth(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        return cal.get(Calendar.DAY_OF_MONTH).toString()
    }

    /** 顶栏星期格式：`周一` .. `周日`。 */
    fun formatHeaderWeekday(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val cn =
            when (cal.get(Calendar.DAY_OF_WEEK)) {
                Calendar.MONDAY -> "一"
                Calendar.TUESDAY -> "二"
                Calendar.WEDNESDAY -> "三"
                Calendar.THURSDAY -> "四"
                Calendar.FRIDAY -> "五"
                Calendar.SATURDAY -> "六"
                Calendar.SUNDAY -> "日"
                else -> ""
            }
        return if (cn.isNotEmpty()) "周$cn" else ""
    }

    fun formatYmd(
        millis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String {
        val fmt =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                this.timeZone = timeZone
            }
        return fmt.format(Date(millis))
    }

    fun formatDateFromYmd(ymd: String): String {
        val parts = ymd.trim().split('-')
        if (parts.size != 3) return ymd.trim()
        val month = parts[1].toIntOrNull() ?: return ymd.trim()
        val day = parts[2].toIntOrNull() ?: return ymd.trim()
        return "$month.$day"
    }

    private fun toUpcomingCardItem(
        entry: Entry,
        optimizeLocation: Boolean,
        prefixLocationAt: Boolean,
        isDark: Boolean,
    ): UpcomingCardItem =
        UpcomingCardItem(
            name = entry.name.trim(),
            locationText = entry.displayLocation(optimize = optimizeLocation, prefixAt = prefixLocationAt).trim(),
            timeText = formatDisplayTime(entry.time, entry.periods),
            barColorArgb = courseBarColorArgb(entry.name, isDark),
        )

    private fun formatUpcomingDayHeader(
        todayYmd: String,
        target: DaySchedule,
        timeZone: TimeZone,
    ): String {
        val diff = daysBetweenYmd(todayYmd, target.date, timeZone)
        val weekday =
            target.weekdayCn
                .trim()
                .takeIf { it.isNotEmpty() }
                ?.let { "周$it" }
                .orEmpty()
        return when (diff) {
            1 -> {
                "明天"
            }

            2 -> {
                if (weekday.isNotEmpty()) "后天 · $weekday" else "后天"
            }

            else -> {
                val md = formatDateFromYmd(target.date)
                if (weekday.isNotEmpty()) "$md $weekday" else md
            }
        }
    }

    private fun daysBetweenYmd(
        startYmd: String,
        endYmd: String,
        timeZone: TimeZone,
    ): Int? {
        val startCal = parseYmdCalendar(startYmd, timeZone) ?: return null
        val endCal = parseYmdCalendar(endYmd, timeZone) ?: return null
        val diffMillis = endCal.timeInMillis - startCal.timeInMillis
        return kotlin.math.round(diffMillis / 86_400_000.0).toInt()
    }

    private fun parseYmdCalendar(
        ymd: String,
        timeZone: TimeZone,
    ): Calendar? {
        val parts = ymd.trim().split('-')
        if (parts.size != 3) return null
        val year = parts[0].toIntOrNull() ?: return null
        val month = parts[1].toIntOrNull() ?: return null
        val day = parts[2].toIntOrNull() ?: return null
        return Calendar.getInstance(timeZone).apply {
            clear()
            set(year, month - 1, day, 12, 0, 0)
        }
    }

    private fun calendarForMinuteOfDay(
        base: Calendar,
        minuteOfDay: Int,
        second: Int,
    ): Calendar =
        (base.clone() as Calendar).apply {
            if (minuteOfDay >= 24 * 60) {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
            } else {
                set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
                set(Calendar.MINUTE, minuteOfDay % 60)
            }
            set(Calendar.SECOND, second)
            set(Calendar.MILLISECOND, 0)
        }
}
