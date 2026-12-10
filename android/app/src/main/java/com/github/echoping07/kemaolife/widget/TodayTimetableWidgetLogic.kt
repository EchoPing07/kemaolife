package com.github.echoping07.kemaolife.widget

import com.github.echoping07.kemaolife.data.DaySchedule
import com.github.echoping07.kemaolife.data.Entry
import com.github.echoping07.kemaolife.ui.theme.courseBarColorArgb
import java.util.Calendar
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
    data class HasCourses(val items: List<WidgetCourseItem>) : TodayWidgetState()
    data class Empty(val reason: TodayWidgetEmptyReason) : TodayWidgetState()
}

/**
 * 当天课表小组件的纯函数逻辑（无 Android 依赖，便于 JVM 单测直接覆盖）：
 * - 按当前时刻过滤已结束课程（`now >= endTime` 自动隐藏）；
 * - 生成单条课程的副标题（地点 + 教师）、格式化时间段与左侧彩色竖条；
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
    fun filterUpcomingEntries(entries: List<Entry>, nowMinuteOfDay: Int): List<Entry> =
        entries.filter { entry ->
            val endMinute = parseEndMinuteOfDay(entry.time)
            endMinute == null || endMinute > nowMinuteOfDay
        }

    /** 统一格式化时间段：`"15:30~16:50"` → `"15:30 - 16:50"`；缺时间段时回退节次。 */
    fun formatDisplayTime(timeRange: String, periods: String): String {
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
        val items = upcoming.map { entry ->
            WidgetCourseItem(
                name = entry.name.trim(),
                subtitle = formatCourseSubtitle(entry, optimizeLocation, prefixLocationAt),
                timeText = formatDisplayTime(entry.time, entry.periods),
                barColorArgb = courseBarColorArgb(entry.name, isDark),
            )
        }
        return TodayWidgetState.HasCourses(items)
    }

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

        val nextDay = (nowCal.clone() as Calendar).apply {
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
    fun formatHeaderTitle(baseTitle: String, day: DaySchedule?): String {
        val week = day?.takeIf { it.inSemester && it.week > 0 }?.week ?: return baseTitle
        return "$baseTitle · 第${week}周"
    }

    /** 顶栏日期格式：`M.d`（如 `12.2`）。 */
    fun formatHeaderDate(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        return "${cal.get(Calendar.MONTH) + 1}.${cal.get(Calendar.DAY_OF_MONTH)}"
    }

    /** 顶栏星期格式：`周一` .. `周日`。 */
    fun formatHeaderWeekday(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val cn = when (cal.get(Calendar.DAY_OF_WEEK)) {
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

    private fun calendarForMinuteOfDay(base: Calendar, minuteOfDay: Int, second: Int): Calendar =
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
