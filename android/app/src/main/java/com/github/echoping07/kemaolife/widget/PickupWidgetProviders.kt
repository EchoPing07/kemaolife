package com.github.echoping07.kemaolife.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.ui.PickupDestination

/** 1×1 不可拉伸取件码桌面小组件的公共基类（纯呈现层深链快捷入口，0 请求、0 定时）。 */
abstract class PickupWidgetProviderBase internal constructor(
    private val destination: PickupDestination,
    private val layoutResId: Int,
    private val requestCode: Int,
) : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val intent = PickupWidgetTrampolineActivity.buildIntent(context, destination)
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        for (widgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, layoutResId).apply {
                setOnClickPendingIntent(R.id.widget_pickup_root, pendingIntent)
            }
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }
}

/** 淘宝取件码 1×1 桌面小组件。 */
class TaobaoPickupWidgetProvider : PickupWidgetProviderBase(
    destination = PickupDestination.TAOBAO,
    layoutResId = R.layout.widget_pickup_taobao,
    requestCode = 2201,
)

/** 拼多多取件码 1×1 桌面小组件。 */
class PinduoduoPickupWidgetProvider : PickupWidgetProviderBase(
    destination = PickupDestination.PINDUODUO,
    layoutResId = R.layout.widget_pickup_pinduoduo,
    requestCode = 2202,
)
