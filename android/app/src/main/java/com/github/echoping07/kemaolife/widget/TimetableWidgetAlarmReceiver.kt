package com.github.echoping07.kemaolife.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 接收链式下课刷新闹钟（`AlarmManager.RTC`）与系统日期/时间变化广播，
 * 统一触发当前桌面上所有已添加的课表小组件（「今日课程」「下节课」「近日课程」）刷新。
 */
class TimetableWidgetAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            WidgetAlarmScheduler.ACTION_REFRESH_ALARM,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> WidgetUpdater.refreshTimetableWidgets(context)
        }
    }
}
