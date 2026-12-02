package com.github.echoping07.kemaolife.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.github.echoping07.kemaolife.R

/**
 * 桌面快捷方式（静态 App Shortcuts 与固定桌面快捷方式）的透明中转 Activity：
 * 无界面、不进最近任务、不初始化 Go 门面、0 网络请求。
 *
 * 只接受白名单内的 [PickupDestination]（按专属 action 或 extra 解析），
 * 执行与「更多」页一致的多候选深链回退链（[openPickupCode]）后立即 `finish()`。
 */
class PickupTrampolineActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val destination = resolveDestination(
            action = intent?.action,
            extra = intent?.getStringExtra(EXTRA_DESTINATION),
        )
        if (destination != null) {
            val title = getString(titleRes(destination))
            openPickupCode(this, destination, title)
        }
        finish()
        disableTransitions()
    }

    @Suppress("DEPRECATION")
    private fun disableTransitions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            overridePendingTransition(0, 0)
        }
    }

    companion object {
        const val EXTRA_DESTINATION = "pickup_destination"
        const val ACTION_OPEN_TAOBAO = "com.github.echoping07.kemaolife.action.OPEN_PICKUP_TAOBAO"
        const val ACTION_OPEN_PINDUODUO = "com.github.echoping07.kemaolife.action.OPEN_PICKUP_PINDUODUO"

        internal fun buildIntent(context: Context, destination: PickupDestination): Intent =
            Intent(context, PickupTrampolineActivity::class.java).apply {
                action = actionFor(destination)
                putExtra(EXTRA_DESTINATION, destination.name)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }

        internal fun actionFor(destination: PickupDestination): String = when (destination) {
            PickupDestination.TAOBAO -> ACTION_OPEN_TAOBAO
            PickupDestination.PINDUODUO -> ACTION_OPEN_PINDUODUO
        }

        internal fun resolveDestination(action: String?, extra: String?): PickupDestination? {
            PickupDestination.entries.firstOrNull { it.name == extra }?.let { return it }
            return when (action) {
                ACTION_OPEN_TAOBAO -> PickupDestination.TAOBAO
                ACTION_OPEN_PINDUODUO -> PickupDestination.PINDUODUO
                else -> null
            }
        }

        private fun titleRes(destination: PickupDestination): Int = when (destination) {
            PickupDestination.TAOBAO -> R.string.pickup_taobao
            PickupDestination.PINDUODUO -> R.string.pickup_pinduoduo
        }
    }
}
