package com.github.echoping07.kemaolife.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.AppPreferences

/** 构造单条课程的 RemoteViews，供 API 31+ `RemoteCollectionItems` 与 API 24–30 `RemoteViewsFactory` 共用。 */
internal fun buildCourseItemRemoteViews(
    context: Context,
    item: WidgetCourseItem,
    sizeMode: TodayWidgetSizeMode = TodayWidgetSizeMode.TWO_ROW_3COL,
    totalItems: Int = 2,
): RemoteViews {
    val useCompactLayout = sizeMode != TodayWidgetSizeMode.TALL && totalItems >= 2
    val layoutRes = if (useCompactLayout) {
        R.layout.widget_today_timetable_item_compact
    } else {
        R.layout.widget_today_timetable_item
    }
    return RemoteViews(context.packageName, layoutRes).apply {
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

        when (sizeMode) {
            TodayWidgetSizeMode.COMPACT_NARROW -> {
                setTextViewTextSize(R.id.widget_course_name, TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextViewTextSize(R.id.widget_course_subtitle, TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTextViewTextSize(R.id.widget_course_time, TypedValue.COMPLEX_UNIT_SP, 10.5f)
            }
            TodayWidgetSizeMode.TWO_ROW_3COL -> {
                // 部分桌面在 2×3 下会对小组件做约 0.85× 缩放，适当放大字号以保持两节课宽松饱满
                setTextViewTextSize(R.id.widget_course_name, TypedValue.COMPLEX_UNIT_SP, 16f)
                setTextViewTextSize(R.id.widget_course_subtitle, TypedValue.COMPLEX_UNIT_SP, 14f)
                setTextViewTextSize(R.id.widget_course_time, TypedValue.COMPLEX_UNIT_SP, 12.5f)
            }
            TodayWidgetSizeMode.TWO_ROW_4COL -> Unit
            TodayWidgetSizeMode.TALL -> {
                setTextViewTextSize(R.id.widget_course_name, TypedValue.COMPLEX_UNIT_SP, 15f)
                setTextViewTextSize(R.id.widget_course_subtitle, TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextViewTextSize(R.id.widget_course_time, TypedValue.COMPLEX_UNIT_SP, 12f)
            }
        }
        // 点击任意课程行均走 ListView 的 PendingIntentTemplate 打开主 App 课表页。
        setOnClickFillInIntent(R.id.widget_course_item_root, Intent())
    }
}

/** 为「今日课程」桌面小组件（API 24–30 回退路径）的可滚动单列 ListView 提供每一条课程视图。 */
class TodayTimetableWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        val widgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        )
        return TodayTimetableRemoteViewsFactory(applicationContext, widgetId)
    }
}

private class TodayTimetableRemoteViewsFactory(
    private val context: Context,
    private val appWidgetId: Int,
) : RemoteViewsService.RemoteViewsFactory {

    @Volatile
    private var items: List<WidgetCourseItem> = emptyList()

    @Volatile
    private var sizeMode: TodayWidgetSizeMode = TodayWidgetSizeMode.TWO_ROW_3COL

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
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(appWidgetId)
            sizeMode = TodayTimetableWidgetLogic.resolveTodayWidgetSizeMode(
                minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0),
                minHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0),
            )
        }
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
        return buildCourseItemRemoteViews(context, item, sizeMode = sizeMode, totalItems = items.size)
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 2

    override fun getItemId(position: Int): Long = position.toLong()

    override fun hasStableIds(): Boolean = false
}
