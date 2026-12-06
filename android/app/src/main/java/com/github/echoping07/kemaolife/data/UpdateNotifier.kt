package com.github.echoping07.kemaolife.data

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.github.echoping07.kemaolife.MainActivity
import com.github.echoping07.kemaolife.R

/**
 * 新版本系统通知封装：独立渠道（与电费提醒分离），普通提醒强度（IMPORTANCE_DEFAULT）。
 *
 * 复用现有系统通知权限（不额外发起权限申请弹窗）；点击通知直接拉起 App 并打开更新弹层，
 * 同版本只投递一次（去重由调用方持久化维护）。
 */
internal object UpdateNotifier {
    const val CHANNEL_ID = "app_update"
    const val NOTIFICATION_ID = 1002
    const val EXTRA_OPEN_UPDATE = "kemaolife_open_update"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_update_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notification_channel_update_desc)
            }
        manager.createNotificationChannel(channel)
    }

    /** 投递新版本提醒通知；未获通知权限时静默返回 false。 */
    @SuppressLint("MissingPermission")
    fun post(context: Context, version: String, notes: String): Boolean {
        if (!ElectricityNotifier.hasPermission(context)) return false
        ensureChannel(context)

        val tapIntent =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_UPDATE, true)
            }
        val pendingIntent =
            PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val title = context.getString(R.string.update_notification_title, version)
        val previewLines =
            notes
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && it != "移动端" && it != "其他" }
                .take(3)
                .toList()
        val body =
            if (previewLines.isNotEmpty()) {
                previewLines.joinToString("\n")
            } else {
                context.getString(R.string.update_notification_fallback_body)
            }
        val summaryLine = previewLines.firstOrNull() ?: context.getString(R.string.update_notification_fallback_body)

        val notification =
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_update)
                .setContentTitle(title)
                .setContentText(summaryLine)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    /** 取消残留的更新提醒通知（点进更新弹层或完成升级时调用）。 */
    fun cancel(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID) }
    }
}
