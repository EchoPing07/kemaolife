package com.github.echoping07.kemaolife.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import com.github.echoping07.kemaolife.MainActivity
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.AppPreferences
import com.github.echoping07.kemaolife.data.DaySchedule
import com.github.echoping07.kemaolife.data.ElectricityNotifier
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * 「今日课程」桌面小组件（默认 2×3，最小 2×2，不限制最大尺寸，单列）：
 *
 * - 纯离线读本地课表（不发网络请求、不放刷新按钮）；
 * - 遵循系统浅/深色 + Android 12+ 莫奈动态取色；
 * - 按宿主宽高自适应头部与单行/双行课名，避免 2×2 / 2×4 下第二节课被截断；
 * - 到达下课时间后自动隐藏已结束课程，当天无剩余课程统一展示带 🎉 的空态。
 */
class TodayTimetableWidgetProvider : AppWidgetProvider() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_WIDGET_PINNED -> {
                WidgetUpdater.markPinCallbackReceived()
                Toast
                    .makeText(
                        context.applicationContext,
                        context.getString(R.string.widget_pin_success, context.getString(R.string.widget_timetable_label)),
                        Toast.LENGTH_SHORT,
                    ).show()
                val manager = AppWidgetManager.getInstance(context)
                val pinnedId =
                    intent.getIntExtra(
                        AppWidgetManager.EXTRA_APPWIDGET_ID,
                        AppWidgetManager.INVALID_APPWIDGET_ID,
                    )
                val ids =
                    if (pinnedId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                        intArrayOf(pinnedId)
                    } else {
                        manager.getAppWidgetIds(
                            ComponentName(context, TodayTimetableWidgetProvider::class.java),
                        )
                    }
                if (ids.isNotEmpty()) {
                    refreshAsync(context, manager, ids)
                }
            }

            WidgetAlarmScheduler.ACTION_REFRESH_ALARM,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> {
                val manager = AppWidgetManager.getInstance(context)
                val ids =
                    manager.getAppWidgetIds(
                        ComponentName(context, TodayTimetableWidgetProvider::class.java),
                    )
                if (ids.isNotEmpty()) {
                    refreshAsync(context, manager, ids)
                }
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        if (appWidgetIds.isEmpty()) return
        refreshAsync(context, appWidgetManager, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        refreshAsync(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        if (!WidgetUpdater.hasAnyTimetableWidgets(context)) {
            WidgetAlarmScheduler.cancel(context)
        }
    }

    private fun refreshAsync(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        worker.execute {
            try {
                val nowMillis = System.currentTimeMillis()
                val prefs = AppPreferences(appContext)
                val day = TodayTimetableWidgetDataLoader.loadToday(appContext, nowMillis)
                val isDark =
                    (appContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                        Configuration.UI_MODE_NIGHT_YES
                val state =
                    TodayTimetableWidgetLogic.buildState(
                        day = day,
                        nowMinuteOfDay = TodayTimetableWidgetLogic.nowMinuteOfDay(nowMillis),
                        optimizeLocation = prefs.optimizeLocationDisplay,
                        prefixLocationAt = prefs.prefixLocationAt,
                        isDark = isDark,
                    )
                val headerDate = TodayTimetableWidgetLogic.formatHeaderDate(nowMillis)
                val headerWeekday = TodayTimetableWidgetLogic.formatHeaderWeekday(nowMillis)

                for (widgetId in appWidgetIds) {
                    val options = appWidgetManager.getAppWidgetOptions(widgetId)
                    val sizeMode =
                        TodayTimetableWidgetLogic.resolveTodayWidgetSizeMode(
                            minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0),
                            minHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0),
                        )
                    val views =
                        buildRemoteViews(
                            context = appContext,
                            appWidgetId = widgetId,
                            day = day,
                            headerDate = headerDate,
                            headerWeekday = headerWeekday,
                            state = state,
                            sizeMode = sizeMode,
                        )
                    appWidgetManager.updateAppWidget(widgetId, views)
                    if (state is TodayWidgetState.HasCourses && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                        @Suppress("DEPRECATION")
                        appWidgetManager.notifyAppWidgetViewDataChanged(
                            widgetId,
                            R.id.widget_course_list,
                        )
                    }
                }
                WidgetAlarmScheduler.scheduleNext(appContext, day, nowMillis)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun buildRemoteViews(
        context: Context,
        appWidgetId: Int,
        day: DaySchedule?,
        headerDate: String,
        headerWeekday: String,
        state: TodayWidgetState,
        sizeMode: TodayWidgetSizeMode,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_today_timetable)
        val headerTitle =
            TodayTimetableWidgetLogic.formatHeaderTitleForSize(
                baseTitle = context.getString(R.string.widget_timetable_header),
                compactBaseTitle = context.getString(R.string.widget_timetable_header_compact),
                day = day,
                sizeMode = sizeMode,
            )
        views.setTextViewText(R.id.widget_header_title, headerTitle)
        views.setTextViewText(R.id.widget_header_date, headerDate)
        views.setTextViewText(R.id.widget_header_weekday, headerWeekday)

        val (padH, padV, headerSp) =
            when (sizeMode) {
                TodayWidgetSizeMode.COMPACT_NARROW -> Triple(12, 10, 11.5f)
                TodayWidgetSizeMode.TWO_ROW_3COL -> Triple(15, 12, 13.5f)
                TodayWidgetSizeMode.TWO_ROW_4COL -> Triple(14, 10, 12f)
                TodayWidgetSizeMode.TALL -> Triple(16, 14, 13f)
            }
        val density = context.resources.displayMetrics.density
        val padHPx = (padH * density).roundToInt()
        val padVPx = (padV * density).roundToInt()
        views.setViewPadding(R.id.widget_timetable_root, padHPx, padVPx, padHPx, padVPx)
        views.setTextViewTextSize(R.id.widget_header_title, TypedValue.COMPLEX_UNIT_SP, headerSp)
        views.setTextViewTextSize(R.id.widget_header_date, TypedValue.COMPLEX_UNIT_SP, headerSp)
        views.setTextViewTextSize(R.id.widget_header_weekday, TypedValue.COMPLEX_UNIT_SP, headerSp)

        val openAppIntent = createOpenTimetableIntent(context)
        val rootPendingIntent =
            PendingIntent.getActivity(
                context,
                REQUEST_OPEN_APP_ROOT,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        views.setOnClickPendingIntent(R.id.widget_timetable_root, rootPendingIntent)

        when (state) {
            is TodayWidgetState.HasCourses -> {
                views.setViewVisibility(R.id.widget_course_list, View.VISIBLE)
                views.setViewVisibility(R.id.widget_empty_text, View.GONE)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val collection =
                        RemoteViews.RemoteCollectionItems
                            .Builder()
                            .apply {
                                state.items.forEachIndexed { index, item ->
                                    addItem(
                                        index.toLong(),
                                        buildCourseItemRemoteViews(
                                            context = context,
                                            item = item,
                                            sizeMode = sizeMode,
                                            totalItems = state.items.size,
                                        ),
                                    )
                                }
                                setHasStableIds(false)
                                setViewTypeCount(2)
                            }.build()
                    views.setRemoteAdapter(R.id.widget_course_list, collection)
                } else {
                    val serviceIntent =
                        Intent(context, TodayTimetableWidgetService::class.java).apply {
                            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                            data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
                        }
                    @Suppress("DEPRECATION")
                    views.setRemoteAdapter(R.id.widget_course_list, serviceIntent)
                }

                val templateFlags =
                    PendingIntent.FLAG_UPDATE_CURRENT or
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val itemTemplateIntent =
                    PendingIntent.getActivity(
                        context,
                        REQUEST_OPEN_APP_ITEM,
                        openAppIntent,
                        templateFlags,
                    )
                views.setPendingIntentTemplate(R.id.widget_course_list, itemTemplateIntent)
            }

            is TodayWidgetState.Empty -> {
                views.setViewVisibility(R.id.widget_course_list, View.GONE)
                views.setViewVisibility(R.id.widget_empty_text, View.VISIBLE)
                views.setTextViewText(
                    R.id.widget_empty_text,
                    context.getString(emptyMessageRes(state.reason)),
                )
            }
        }
        return views
    }

    private fun emptyMessageRes(reason: TodayWidgetEmptyReason): Int =
        when (reason) {
            TodayWidgetEmptyReason.NO_DATA -> R.string.widget_timetable_no_data

            TodayWidgetEmptyReason.NOT_IN_SEMESTER -> R.string.timetable_not_in_semester

            TodayWidgetEmptyReason.NO_CLASS_TODAY,
            TodayWidgetEmptyReason.ALL_ENDED_TODAY,
            -> R.string.timetable_no_class
        }

    companion object {
        const val ACTION_WIDGET_PINNED = "com.github.echoping07.kemaolife.widget.ACTION_TIMETABLE_PINNED"
        private const val REQUEST_OPEN_APP_ROOT = 2101
        private const val REQUEST_OPEN_APP_ITEM = 2102
        private val worker =
            Executors.newSingleThreadExecutor { runnable ->
                Thread(runnable, "timetable-widget").apply { isDaemon = true }
            }

        internal fun createOpenTimetableIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(ElectricityNotifier.EXTRA_OPEN_TAB, MainActivity.TAB_TIMETABLE)
            }
    }
}
