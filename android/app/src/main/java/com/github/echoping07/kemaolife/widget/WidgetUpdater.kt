package com.github.echoping07.kemaolife.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.concurrent.atomic.AtomicLong

/** 支持添加到桌面的三种课表小组件样式。 */
internal enum class TimetableWidgetStyle(
    val providerClass: Class<*>,
    val pinnedAction: String,
    val pinCallbackRequestCode: Int,
) {
    TODAY(
        providerClass = TodayTimetableWidgetProvider::class.java,
        pinnedAction = TodayTimetableWidgetProvider.ACTION_WIDGET_PINNED,
        pinCallbackRequestCode = 2103,
    ),
    NEXT_CLASS(
        providerClass = NextClassWidgetProvider::class.java,
        pinnedAction = NextClassWidgetProvider.ACTION_WIDGET_PINNED,
        pinCallbackRequestCode = 2104,
    ),
    UPCOMING(
        providerClass = UpcomingTimetableWidgetProvider::class.java,
        pinnedAction = UpcomingTimetableWidgetProvider.ACTION_WIDGET_PINNED,
        pinCallbackRequestCode = 2105,
    ),
}

internal enum class WidgetPinRequestResult {
    /** 请求已交由系统桌面处理，需要继续观察弹窗、回调或小组件数量变化。 */
    REQUESTED,

    /** 当前系统版本（< Android 8）或默认桌面明确不支持程序化固定小组件。 */
    UNSUPPORTED,

    /** 系统拒绝了固定请求或抛出异常。 */
    FAILED,
}

internal enum class WidgetPinPostCheck {
    /** 小组件已确认添加（收到成功回调，或桌面小组件实例 ID 已增加，如米系静默添加）。 */
    CONFIRMED_ADDED,

    /** 系统桌面已接管前台（Activity 暂停或窗口失焦，说明系统确认弹窗已弹出）。 */
    SYSTEM_PROMPT_SHOWN,

    /** 请求返回 true 但系统既未弹窗也未新增小组件（ColorOS 等定制桌面静默拦截）。 */
    SILENTLY_IGNORED,
}

internal data class WidgetPinSession(
    val result: WidgetPinRequestResult,
    val style: TimetableWidgetStyle = TimetableWidgetStyle.TODAY,
    val beforeWidgetIds: Set<Int> = emptySet(),
    val callbackEpochBefore: Long = 0L,
)

/**
 * 在调用 `requestPinAppWidget` 返回 `true` 并等待过渡窗口后，根据回调、小组件 ID 变化与
 * **采样时刻的当前**前台/焦点状态区分三种结果（纯函数，便于单测覆盖）：
 * - 收到回调或小组件 ID 集合新增 → [WidgetPinPostCheck.CONFIRMED_ADDED]；
 * - 采样时刻仍处于非 Resumed 或无窗口焦点 → [WidgetPinPostCheck.SYSTEM_PROMPT_SHOWN]；
 * - 否则（含 ColorOS `AddItemActivity.isAllowedAddWidget` 瞬闪 10ms 后 `finish()` 静默拦截）
 *   → [WidgetPinPostCheck.SILENTLY_IGNORED]。
 */
internal fun evaluateWidgetPinPostCheck(
    callbackReceived: Boolean,
    beforeWidgetIds: Set<Int>,
    afterWidgetIds: Set<Int>,
    isActivityResumed: Boolean,
    hasWindowFocus: Boolean,
): WidgetPinPostCheck = when {
    callbackReceived || afterWidgetIds.any { it !in beforeWidgetIds } -> WidgetPinPostCheck.CONFIRMED_ADDED
    !isActivityResumed || !hasWindowFocus -> WidgetPinPostCheck.SYSTEM_PROMPT_SHOWN
    else -> WidgetPinPostCheck.SILENTLY_IGNORED
}

/**
 * 桌面小组件的更新与固定入口：
 * - App 内课表数据或课室显示偏好变更时，主动通知三种样式的所有已添加小组件刷新；
 * - 支持在 Android 8.0+ 上一键请求桌面固定指定样式的小组件，并附带显式回调与状态观测。
 */
internal object WidgetUpdater {

    private val pinCallbackEpoch = AtomicLong(0L)

    internal fun markPinCallbackReceived() {
        pinCallbackEpoch.incrementAndGet()
    }

    internal fun hasPinCallbackSince(epochBefore: Long): Boolean =
        pinCallbackEpoch.get() > epochBefore

    fun getCurrentTimetableWidgetIds(
        context: Context,
        style: TimetableWidgetStyle = TimetableWidgetStyle.TODAY,
    ): Set<Int> {
        val manager = AppWidgetManager.getInstance(context) ?: return emptySet()
        val provider = ComponentName(context, style.providerClass)
        return runCatching { manager.getAppWidgetIds(provider).toSet() }.getOrDefault(emptySet())
    }

    fun hasAnyTimetableWidgets(context: Context): Boolean =
        TimetableWidgetStyle.entries.any { getCurrentTimetableWidgetIds(context, it).isNotEmpty() }

    fun refreshTimetableWidgets(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext) ?: return
        for (style in TimetableWidgetStyle.entries) {
            val component = ComponentName(appContext, style.providerClass)
            val ids = runCatching { manager.getAppWidgetIds(component) }.getOrNull() ?: continue
            if (ids.isEmpty()) continue
            val intent = Intent(appContext, style.providerClass).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            }
            appContext.sendBroadcast(intent)
        }
    }

    /**
     * 请求系统桌面固定一枚指定样式的课表小组件（Android 8.0+ 零权限支持）。
     */
    fun requestPinTimetableWidget(
        context: Context,
        style: TimetableWidgetStyle = TimetableWidgetStyle.TODAY,
    ): WidgetPinSession {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return WidgetPinSession(WidgetPinRequestResult.UNSUPPORTED, style = style)
        }
        val manager = AppWidgetManager.getInstance(context)
        if (manager == null || !manager.isRequestPinAppWidgetSupported) {
            return WidgetPinSession(WidgetPinRequestResult.UNSUPPORTED, style = style)
        }
        val provider = ComponentName(context, style.providerClass)
        val beforeIds = runCatching { manager.getAppWidgetIds(provider).toSet() }.getOrDefault(emptySet())
        val epochBefore = pinCallbackEpoch.get()

        // 显式 Intent 搭配 FLAG_MUTABLE（API 31+ 合规）以便系统回填 EXTRA_APPWIDGET_ID。
        val callbackIntent = Intent(context, style.providerClass).apply {
            action = style.pinnedAction
        }
        val callbackFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val successCallback = PendingIntent.getBroadcast(
            context,
            style.pinCallbackRequestCode,
            callbackIntent,
            callbackFlags,
        )

        val requested = runCatching {
            manager.requestPinAppWidget(provider, null, successCallback)
        }.getOrDefault(false)

        return if (requested) {
            WidgetPinSession(
                result = WidgetPinRequestResult.REQUESTED,
                style = style,
                beforeWidgetIds = beforeIds,
                callbackEpochBefore = epochBefore,
            )
        } else {
            WidgetPinSession(
                result = WidgetPinRequestResult.FAILED,
                style = style,
                beforeWidgetIds = beforeIds,
                callbackEpochBefore = epochBefore,
            )
        }
    }

    fun requestPinTodayTimetableWidget(context: Context): WidgetPinSession =
        requestPinTimetableWidget(context, TimetableWidgetStyle.TODAY)

    /** 回到系统桌面，便于在应用内直添小组件受限的系统上直接双指捏合或长按添加。 */
    fun openHomeScreen(context: Context): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}
