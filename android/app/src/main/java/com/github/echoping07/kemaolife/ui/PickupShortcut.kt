package com.github.echoping07.kemaolife.ui

import android.content.Context
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.github.echoping07.kemaolife.R

/** 取件码桌面快捷方式的静态元数据，ID 与 action 须与 `res/xml/shortcuts.xml` 保持一致。 */
internal data class PickupShortcutSpec(
    val id: String,
    val action: String,
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
)

internal fun pickupShortcutSpec(destination: PickupDestination): PickupShortcutSpec = when (destination) {
    PickupDestination.TAOBAO -> PickupShortcutSpec(
        id = "pickup_taobao",
        action = PickupTrampolineActivity.ACTION_OPEN_TAOBAO,
        labelRes = R.string.shortcut_pickup_taobao_label,
        iconRes = R.drawable.ic_shortcut_taobao,
    )
    PickupDestination.PINDUODUO -> PickupShortcutSpec(
        id = "pickup_pinduoduo",
        action = PickupTrampolineActivity.ACTION_OPEN_PINDUODUO,
        labelRes = R.string.shortcut_pickup_pinduoduo_label,
        iconRes = R.drawable.ic_shortcut_pinduoduo,
    )
}

/**
 * 请求系统桌面固定一枚原生尺寸的取件码快捷方式（Android 8+ 零权限支持）。
 *
 * 使用 [IconCompat.createWithResource] 指向 `adaptive-icon` 资源，让系统桌面按当前图标包
 * 形状（圆角矩形 / 圆形 / 超椭圆）与原生 App 图标尺寸渲染，避免 1×1 小组件过大且风格割裂。
 */
internal fun pinPickupShortcut(context: Context, destination: PickupDestination) {
    if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
        Toast.makeText(context, R.string.pickup_pin_unsupported, Toast.LENGTH_SHORT).show()
        return
    }
    val spec = pickupShortcutSpec(destination)
    val label = context.getString(spec.labelRes)
    val info = ShortcutInfoCompat.Builder(context, spec.id)
        .setShortLabel(label)
        .setLongLabel(label)
        .setIcon(IconCompat.createWithResource(context, spec.iconRes))
        .setIntent(PickupTrampolineActivity.buildIntent(context, destination))
        .build()

    val requested = runCatching {
        ShortcutManagerCompat.requestPinShortcut(context, info, null)
    }.getOrDefault(false)

    if (!requested) {
        Toast.makeText(context, R.string.pickup_pin_failed, Toast.LENGTH_SHORT).show()
    }
}
