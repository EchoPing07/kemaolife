package com.github.echoping07.kemaolife.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.github.echoping07.kemaolife.data.DaySchedule

/**
 * 课表桌面小组件的链式下课刷新调度器：
 *
 * 每次只挂 **1 个** 非唤醒单次闹钟（`AlarmManager.RTC`）：
 * - 指向今天下一节尚未结束课程的下课时刻（+1 秒），触发后统一刷新所有已添加的课表小组件并自动接力挂下一节；
 * - 当天课程全部结束 / 没课 / 非学期 / 无数据时，指向次日 `00:01` 跨天切日。
 *
 * 不使用精确闹钟 API，不需要 `SCHEDULE_EXACT_ALARM` / 自启动 / 后台服务权限，
 * 锁屏深睡时不唤醒 CPU，在亮屏或系统维护窗口自然触发。
 */
internal object WidgetAlarmScheduler {

    const val ACTION_REFRESH_ALARM = "com.github.echoping07.kemaolife.widget.ACTION_TIMETABLE_REFRESH"
    private const val REQUEST_CODE = 2001

    fun scheduleNext(
        context: Context,
        day: DaySchedule?,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAtMillis = TodayTimetableWidgetLogic.nextRefreshTriggerMillis(day, nowMillis)
        alarmManager.set(AlarmManager.RTC, triggerAtMillis, buildPendingIntent(context))
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        alarmManager.cancel(buildPendingIntent(context))
    }

    private fun buildPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, TimetableWidgetAlarmReceiver::class.java).apply {
            action = ACTION_REFRESH_ALARM
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
