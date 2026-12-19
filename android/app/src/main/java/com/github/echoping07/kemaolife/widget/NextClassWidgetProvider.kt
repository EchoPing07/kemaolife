package com.github.echoping07.kemaolife.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.AppPreferences
import java.util.concurrent.Executors

/**
 * 「下节课」（1×2）桌面小组件：
 *
 * - 纯离线读本地课表（0 网络请求）；
 * - 展示当天当前正在进行或即将开始的下一节课（课程名、上课地点与时间分行展示）；
 * - 当天无剩余课程时统一展示带 🎉 的空态（与「今日课程」一致）。
 */
class NextClassWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_WIDGET_PINNED -> {
                WidgetUpdater.markPinCallbackReceived()
                Toast.makeText(
                    context.applicationContext,
                    context.getString(R.string.widget_pin_success, context.getString(R.string.widget_next_class_label)),
                    Toast.LENGTH_SHORT,
                ).show()
                val manager = AppWidgetManager.getInstance(context)
                val pinnedId = intent.getIntExtra(
                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID,
                )
                val ids = if (pinnedId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    intArrayOf(pinnedId)
                } else {
                    manager.getAppWidgetIds(
                        ComponentName(context, NextClassWidgetProvider::class.java),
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
                val ids = manager.getAppWidgetIds(
                    ComponentName(context, NextClassWidgetProvider::class.java),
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
                val state = TodayTimetableWidgetLogic.buildNextClassState(
                    day = day,
                    nowMinuteOfDay = TodayTimetableWidgetLogic.nowMinuteOfDay(nowMillis),
                    optimizeLocation = prefs.optimizeLocationDisplay,
                    prefixLocationAt = prefs.prefixLocationAt,
                    isDark = isDark,
                )
                val views = buildRemoteViews(appContext, state)
                for (widgetId in appWidgetIds) {
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
                WidgetAlarmScheduler.scheduleNext(appContext, day, nowMillis)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun buildRemoteViews(
        context: Context,
        state: NextClassWidgetState,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_next_class)
        val openAppIntent = TodayTimetableWidgetProvider.createOpenTimetableIntent(context)
        val rootPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_OPEN_APP_ROOT,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.widget_next_root, rootPendingIntent)

        when (state) {
            is NextClassWidgetState.HasNext -> {
                views.setInt(R.id.widget_next_bar, "setColorFilter", state.barColorArgb)
                views.setTextViewText(R.id.widget_next_title, state.name)
                if (state.locationText.isNotEmpty()) {
                    views.setViewVisibility(R.id.widget_next_location, View.VISIBLE)
                    views.setTextViewText(R.id.widget_next_location, state.locationText)
                } else {
                    views.setViewVisibility(R.id.widget_next_location, View.GONE)
                }
                if (state.timeText.isNotEmpty()) {
                    views.setViewVisibility(R.id.widget_next_time, View.VISIBLE)
                    views.setTextViewText(R.id.widget_next_time, state.timeText)
                } else {
                    views.setViewVisibility(R.id.widget_next_time, View.GONE)
                }
            }

            is NextClassWidgetState.Empty -> {
                val mutedBar = ContextCompat.getColor(context, R.color.widget_bar_muted)
                views.setInt(R.id.widget_next_bar, "setColorFilter", mutedBar)
                val (titleRes, subtitleRes) = when (state.reason) {
                    TodayWidgetEmptyReason.NO_DATA ->
                        R.string.widget_next_class_no_data_title to R.string.widget_next_class_no_data_subtitle
                    TodayWidgetEmptyReason.NOT_IN_SEMESTER ->
                        R.string.widget_next_class_not_in_semester_title to R.string.widget_next_class_not_in_semester_subtitle
                    TodayWidgetEmptyReason.NO_CLASS_TODAY,
                    TodayWidgetEmptyReason.ALL_ENDED_TODAY,
                    -> R.string.widget_next_class_empty_title to R.string.widget_next_class_empty_subtitle
                }
                views.setTextViewText(R.id.widget_next_title, context.getString(titleRes))
                views.setViewVisibility(R.id.widget_next_location, View.GONE)
                views.setViewVisibility(R.id.widget_next_time, View.VISIBLE)
                views.setTextViewText(R.id.widget_next_time, context.getString(subtitleRes))
            }
        }
        return views
    }

    companion object {
        const val ACTION_WIDGET_PINNED = "com.github.echoping07.kemaolife.widget.ACTION_NEXT_CLASS_PINNED"
        private const val REQUEST_OPEN_APP_ROOT = 2111
        private val worker = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "next-class-widget").apply { isDaemon = true }
        }
    }
}
