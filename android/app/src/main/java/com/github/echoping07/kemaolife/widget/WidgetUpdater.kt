package com.github.echoping07.kemaolife.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import com.github.echoping07.kemaolife.R

/**
 * 「今日课程」桌面小组件的更新与固定入口：
 * - App 内课表数据或课室显示偏好变更时，主动通知已添加的小组件刷新；
 * - 支持在 Android 8.0+ 上一键请求桌面固定「今日课程」小组件。
 */
internal object WidgetUpdater {

    fun refreshTimetableWidgets(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val component = ComponentName(appContext, TodayTimetableWidgetProvider::class.java)
        val ids = manager.getAppWidgetIds(component)
        if (ids.isEmpty()) return

        val intent = Intent(appContext, TodayTimetableWidgetProvider::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        }
        appContext.sendBroadcast(intent)
    }

    /**
     * 请求系统桌面固定一枚「今日课程」小组件（Android 8.0+ 零权限支持）。
     * 与取件码快捷方式保持一致：不支持或系统拒绝时仅做短提示，不中断当前界面。
     */
    fun pinTodayTimetableWidget(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            Toast.makeText(context, R.string.widget_pin_unsupported, Toast.LENGTH_SHORT).show()
            return
        }
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        if (manager == null || !manager.isRequestPinAppWidgetSupported) {
            Toast.makeText(context, R.string.widget_pin_unsupported, Toast.LENGTH_SHORT).show()
            return
        }
        val provider = ComponentName(appContext, TodayTimetableWidgetProvider::class.java)
        val requested = runCatching {
            manager.requestPinAppWidget(provider, null, null)
        }.getOrDefault(false)
        if (!requested) {
            Toast.makeText(context, R.string.widget_pin_failed, Toast.LENGTH_SHORT).show()
        }
    }
}
