package com.github.echoping07.kemaolife.widget

import android.content.Context
import com.github.echoping07.kemaolife.KemaolifeApplication
import com.github.echoping07.kemaolife.data.AppPreferences
import com.github.echoping07.kemaolife.data.Bridge
import com.github.echoping07.kemaolife.data.CredentialStore
import com.github.echoping07.kemaolife.data.DaySchedule
import com.github.echoping07.kemaolife.data.Repository
import com.github.echoping07.kemaolife.data.TimetableCache
import java.util.Calendar
import java.util.TimeZone

internal data class UpcomingWidgetData(
    val today: DaySchedule?,
    val upcomingDays: List<DaySchedule>,
)

/**
 * 桌面课表小组件的数据加载器（全程 0 网络请求，仅在后台线程调用）：
 *
 * 1. 优先读 Kotlin 展示镜像（`timetable_cache.json` 与 `widget_next_week_cache.json`），
 *    命中时毫秒级返回且不触碰 JNI；
 * 2. 若镜像未命中（例如跨周且用户尚未打开过 App），通过进程级共享 [Bridge] 调 Go 门面
 *    `timetable.today` / `timetable.week` / `timetable.date`（`CacheOnly`，0 请求）
 *    从整学期本地快照计算，并回写镜像供后续刷新复用。
 */
internal object TodayTimetableWidgetDataLoader {

    private const val UPCOMING_LOOKAHEAD_DAYS = 7

    fun loadToday(context: Context, nowMillis: Long = System.currentTimeMillis()): DaySchedule? {
        val appContext = context.applicationContext
        val prefs = AppPreferences(appContext)
        val todayDate = TodayTimetableWidgetLogic.formatYmd(nowMillis)

        // 快速路径：命中本周展示镜像，直接返回，避免冷启动拉起 Go runtime。
        val cachedWeek = TimetableCache.decode(prefs.timetableCacheJson)
        val cachedToday = cachedWeek?.schedule?.days?.firstOrNull { it.date == todayDate }
        if (cachedToday != null) return cachedToday

        val repo = openCacheOnlyRepo(appContext, prefs) ?: return null
        val today = repo.today().getOrNull()?.schedule ?: return null

        // 顺手更新本周（及下周）展示镜像，让当天后续几次下课刷新都能走毫秒级文件缓存。
        repo.week(0).onSuccess { weekView ->
            prefs.timetableCacheJson = TimetableCache.encode(weekView.schedule, weekView.syncedAt)
            if (weekView.schedule.week > 0) {
                repo.week(weekView.schedule.week + 1).onSuccess { nextWeek ->
                    prefs.widgetNextWeekCacheJson = TimetableCache.encode(nextWeek.schedule, nextWeek.syncedAt)
                }
            }
        }
        return today
    }

    fun loadTodayAndUpcoming(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
    ): UpcomingWidgetData {
        val appContext = context.applicationContext
        val prefs = AppPreferences(appContext)
        val tz = TimeZone.getDefault()
        val todayDate = TodayTimetableWidgetLogic.formatYmd(nowMillis, tz)
        val upcomingDates = buildUpcomingDates(nowMillis, UPCOMING_LOOKAHEAD_DAYS, tz)

        val daysByDate = LinkedHashMap<String, DaySchedule>()
        TimetableCache.decode(prefs.timetableCacheJson)?.schedule?.days?.forEach { day ->
            daysByDate[day.date] = day
        }
        TimetableCache.decode(prefs.widgetNextWeekCacheJson)?.schedule?.days?.forEach { day ->
            daysByDate.putIfAbsent(day.date, day)
        }

        if (hasResolvedUpcoming(daysByDate, todayDate, upcomingDates)) {
            return UpcomingWidgetData(
                today = daysByDate[todayDate],
                upcomingDays = upcomingDates.mapNotNull { daysByDate[it] },
            )
        }

        val repo = openCacheOnlyRepo(appContext, prefs)
        if (repo != null) {
            val week0 = repo.week(0).getOrNull()
            if (week0 != null) {
                prefs.timetableCacheJson = TimetableCache.encode(week0.schedule, week0.syncedAt)
                week0.schedule.days.forEach { daysByDate[it.date] = it }

                if (week0.schedule.week != 0) {
                    val nextWeek = repo.week(week0.schedule.week + 1).getOrNull()
                    if (nextWeek != null) {
                        prefs.widgetNextWeekCacheJson =
                            TimetableCache.encode(nextWeek.schedule, nextWeek.syncedAt)
                        nextWeek.schedule.days.forEach { daysByDate[it.date] = it }
                    }
                }
            }

            if (todayDate !in daysByDate) {
                repo.today().getOrNull()?.schedule?.let { daysByDate[it.date] = it }
            }
            if (!hasResolvedUpcoming(daysByDate, todayDate, upcomingDates)) {
                for (date in upcomingDates) {
                    if (date !in daysByDate) {
                        repo.date(date).getOrNull()?.schedule?.let { daysByDate[it.date] = it }
                    }
                    val foundActive = daysByDate[date]?.let { it.inSemester && it.entries.isNotEmpty() } == true
                    if (foundActive) break
                }
            }
        }

        return UpcomingWidgetData(
            today = daysByDate[todayDate],
            upcomingDays = upcomingDates.mapNotNull { daysByDate[it] },
        )
    }

    private fun openCacheOnlyRepo(appContext: Context, prefs: AppPreferences): Repository? {
        val bridge = (appContext as? KemaolifeApplication)?.bridge ?: Bridge(appContext)
        if (!bridge.isReady() && !bridge.hasSnapshotFiles()) return null

        val ready = if (bridge.isReady()) {
            true
        } else {
            val credentials = runCatching { CredentialStore(appContext).load() }.getOrNull()
                ?: return null
            bridge.ensureReady(credentials, requestLog = prefs.requestLogEnabled)
        }
        if (!ready) return null
        return Repository(bridge)
    }

    private fun buildUpcomingDates(nowMillis: Long, count: Int, tz: TimeZone): List<String> {
        val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMillis }
        return buildList(count) {
            repeat(count) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
                add(TodayTimetableWidgetLogic.formatYmd(cal.timeInMillis, tz))
            }
        }
    }

    private fun hasResolvedUpcoming(
        daysByDate: Map<String, DaySchedule>,
        todayDate: String,
        upcomingDates: List<String>,
    ): Boolean {
        if (todayDate !in daysByDate) return false
        for (date in upcomingDates) {
            val day = daysByDate[date] ?: return false
            if (day.inSemester && day.entries.isNotEmpty()) return true
        }
        return true
    }
}
