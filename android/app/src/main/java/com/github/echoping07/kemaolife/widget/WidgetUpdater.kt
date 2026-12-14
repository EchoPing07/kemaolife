package com.github.echoping07.kemaolife.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.concurrent.atomic.AtomicLong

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
 * 「今日课程」桌面小组件的更新与固定入口：
 * - App 内课表数据或课室显示偏好变更时，主动通知已添加的小组件刷新；
 * - 支持在 Android 8.0+ 上一键请求桌面固定「今日课程」小组件，并附带显式回调与状态观测。
 */
internal object WidgetUpdater {

    private const val REQUEST_PIN_CALLBACK = 2103
    private val pinCallbackEpoch = AtomicLong(0L)

    internal fun markPinCallbackReceived() {
        pinCallbackEpoch.incrementAndGet()
    }

    internal fun hasPinCallbackSince(epochBefore: Long): Boolean =
        pinCallbackEpoch.get() > epochBefore

    fun getCurrentTimetableWidgetIds(context: Context): Set<Int> {
        val manager = AppWidgetManager.getInstance(context) ?: return emptySet()
        val provider = ComponentName(context, TodayTimetableWidgetProvider::class.java)
        return runCatching { manager.getAppWidgetIds(provider).toSet() }.getOrDefault(emptySet())
    }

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
     *
     * 直接使用前景 Activity [context] 调用，并传入显式 [PendingIntent] 成功回调；
     * 返回 [WidgetPinSession] 供调用方进一步识别部分定制桌面（如 ColorOS）返回 `true`
     * 却静默吞掉弹窗的场景。
     */
    fun requestPinTodayTimetableWidget(context: Context): WidgetPinSession {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return WidgetPinSession(WidgetPinRequestResult.UNSUPPORTED)
        }
        val manager = AppWidgetManager.getInstance(context)
        if (manager == null || !manager.isRequestPinAppWidgetSupported) {
            return WidgetPinSession(WidgetPinRequestResult.UNSUPPORTED)
        }
        val provider = ComponentName(context, TodayTimetableWidgetProvider::class.java)
        val beforeIds = runCatching { manager.getAppWidgetIds(provider).toSet() }.getOrDefault(emptySet())
        val epochBefore = pinCallbackEpoch.get()

        // 显式 Intent 搭配 FLAG_MUTABLE（API 31+ 合规）以便系统回填 EXTRA_APPWIDGET_ID。
        val callbackIntent = Intent(context, TodayTimetableWidgetProvider::class.java).apply {
            action = TodayTimetableWidgetProvider.ACTION_WIDGET_PINNED
        }
        val callbackFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val successCallback = PendingIntent.getBroadcast(
            context,
            REQUEST_PIN_CALLBACK,
            callbackIntent,
            callbackFlags,
        )

        val requested = runCatching {
            manager.requestPinAppWidget(provider, null, successCallback)
        }.getOrDefault(false)

        return if (requested) {
            WidgetPinSession(
                result = WidgetPinRequestResult.REQUESTED,
                beforeWidgetIds = beforeIds,
                callbackEpochBefore = epochBefore,
            )
        } else {
            WidgetPinSession(
                result = WidgetPinRequestResult.FAILED,
                beforeWidgetIds = beforeIds,
                callbackEpochBefore = epochBefore,
            )
        }
    }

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
