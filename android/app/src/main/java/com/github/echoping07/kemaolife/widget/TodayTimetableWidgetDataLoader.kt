package com.github.echoping07.kemaolife.widget

import android.content.Context
import com.github.echoping07.kemaolife.KemaolifeApplication
import com.github.echoping07.kemaolife.data.AppPreferences
import com.github.echoping07.kemaolife.data.Bridge
import com.github.echoping07.kemaolife.data.CredentialStore
import com.github.echoping07.kemaolife.data.DaySchedule
import com.github.echoping07.kemaolife.data.Repository
import com.github.echoping07.kemaolife.data.TimetableCache
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 当天课表小组件的数据加载器（全程 0 网络请求，仅在后台线程调用）：
 *
 * 1. 优先读 Kotlin 展示镜像（`timetable_cache.json`），同一周内毫秒级命中且不触碰 JNI；
 * 2. 若镜像未命中（例如跨周且用户尚未打开过 App），通过进程级共享 [Bridge] 调 Go 门面
 *    `timetable.today`（`CacheOnly`，0 请求）从整学期本地快照算出当天课表，
 *    并顺手回写当周镜像供当日后续下课刷新复用。
 */
internal object TodayTimetableWidgetDataLoader {

    fun loadToday(context: Context, nowMillis: Long = System.currentTimeMillis()): DaySchedule? {
        val appContext = context.applicationContext
        val prefs = AppPreferences(appContext)
        val todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))

        // 快速路径：命中本周展示镜像，直接返回，避免冷启动拉起 Go runtime。
        val cachedWeek = TimetableCache.decode(prefs.timetableCacheJson)
        val cachedToday = cachedWeek?.schedule?.days?.firstOrNull { it.date == todayDate }
        if (cachedToday != null) return cachedToday

        // 跨周或镜像缺失：从整学期 Go 快照纯本地计算（AGENTS A3：不在 Kotlin 算周次）。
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

        val repo = Repository(bridge)
        val today = repo.today().getOrNull()?.schedule ?: return null

        // 顺手更新本周展示镜像，让当天后续几次下课刷新都能走毫秒级文件缓存。
        repo.week(0).onSuccess { weekView ->
            prefs.timetableCacheJson = TimetableCache.encode(weekView.schedule, weekView.syncedAt)
        }
        return today
    }
}
