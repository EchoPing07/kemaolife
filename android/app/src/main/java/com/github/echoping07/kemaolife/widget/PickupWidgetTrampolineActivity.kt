package com.github.echoping07.kemaolife.widget

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.ui.PickupDestination
import com.github.echoping07.kemaolife.ui.openPickupCode

/**
 * 桌面取件码小组件的透明中转 Activity（无界面、不进最近任务、不初始化 Go 门面）。
 *
 * 为什么需要透明 Activity 而不是直接在 BroadcastReceiver 里 `startActivity`：
 * Android 10+ 限制从后台广播启动 Activity；用 `PendingIntent.getActivity` 拉起本透明页
 * 即可合规执行 [openPickupCode] 的多候选回退链（私有 scheme → H5 钉包名 → 浏览器 → Toast），
 * 执行完立即 `finish()`，不拉起主界面也不污染任务栈。
 */
class PickupWidgetTrampolineActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val destination = resolveDestination(intent?.getStringExtra(EXTRA_DESTINATION))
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

        internal fun buildIntent(context: Context, destination: PickupDestination): Intent =
            Intent(context, PickupWidgetTrampolineActivity::class.java).apply {
                action = "com.github.echoping07.kemaolife.widget.OPEN_PICKUP_${destination.name}"
                putExtra(EXTRA_DESTINATION, destination.name)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }

        internal fun resolveDestination(raw: String?): PickupDestination? =
            PickupDestination.entries.firstOrNull { it.name == raw }

        private fun titleRes(destination: PickupDestination): Int = when (destination) {
            PickupDestination.TAOBAO -> R.string.pickup_taobao
            PickupDestination.PINDUODUO -> R.string.pickup_pinduoduo
        }
    }
}
