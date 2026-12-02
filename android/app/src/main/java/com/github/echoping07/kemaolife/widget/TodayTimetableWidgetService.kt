package com.github.echoping07.kemaolife.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.AppPreferences

/** 构造单条课程的 RemoteViews，供 API 31+ `RemoteCollectionItems` 与 API 24–30 `RemoteViewsFactory` 共用。 */
internal fun buildCourseItemRemoteViews(context: Context, item: WidgetCourseItem): RemoteViews =
    RemoteViews(context.packageName, R.layout.widget_today_timetable_item).apply {
        setInt(R.id.widget_course_bar, "setColorFilter", item.barColorArgb)
        setTextViewText(R.id.widget_course_name, item.name)
        if (item.subtitle.isNotEmpty()) {
            setViewVisibility(R.id.widget_course_subtitle, View.VISIBLE)
            setTextViewText(R.id.widget_course_subtitle, item.subtitle)
        } else {
            setViewVisibility(R.id.widget_course_subtitle, View.GONE)
        }
        if (item.timeText.isNotEmpty()) {
            setViewVisibility(R.id.widget_course_time, View.VISIBLE)
            setTextViewText(R.id.widget_course_time, item.timeText)
        } else {
            setViewVisibility(R.id.widget_course_time, View.GONE)
        }
        // 点击任意课程行均走 ListView 的 PendingIntentTemplate 打开主 App 课表页。
        setOnClickFillInIntent(R.id.widget_course_item_root, Intent())
    }

/** 为「今日课程」桌面小组件（API 24–30 回退路径）的可滚动单列 ListView 提供每一条课程视图。 */
class TodayTimetableWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        TodayTimetableRemoteViewsFactory(applicationContext)
}

private class TodayTimetableRemoteViewsFactory(
    private val context: Context,
) : RemoteViewsService.RemoteViewsFactory {

    @Volatile
    private var items: List<WidgetCourseItem> = emptyList()

    override fun onCreate() = Unit

    override fun onDataSetChanged() {
        val nowMillis = System.currentTimeMillis()
        val prefs = AppPreferences(context)
        val day = TodayTimetableWidgetDataLoader.loadToday(context, nowMillis)
        val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val state = TodayTimetableWidgetLogic.buildState(
            day = day,
            nowMinuteOfDay = TodayTimetableWidgetLogic.nowMinuteOfDay(nowMillis),
            optimizeLocation = prefs.optimizeLocationDisplay,
            prefixLocationAt = prefs.prefixLocationAt,
            isDark = isDark,
        )
        items = when (state) {
            is TodayWidgetState.HasCourses -> state.items
            is TodayWidgetState.Empty -> emptyList()
        }
    }

    override fun onDestroy() {
        items = emptyList()
    }

    override fun getCount(): Int = items.size

    override fun getViewAt(position: Int): RemoteViews {
        val item = items.getOrNull(position)
            ?: return RemoteViews(context.packageName, R.layout.widget_today_timetable_item)
        return buildCourseItemRemoteViews(context, item)
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long = position.toLong()

    override fun hasStableIds(): Boolean = false
}
