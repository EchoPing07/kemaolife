package com.github.echoping07.kemaolife.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.widget.Toast
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.PathParser
import androidx.core.graphics.drawable.IconCompat
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.NfcTagRecord

internal const val NFC_SHORTCUT_ID_PREFIX = "nfc_"

internal fun nfcShortcutId(tagId: String): String = "$NFC_SHORTCUT_ID_PREFIX$tagId"

/**
 * 离屏渲染一枚 NFC 桌面快捷方式图标：
 * - Android 8.0+：`432×432px` 高清 AdaptiveBitmap（含出血区 315° 渐变底 + 66dp 安全区纯白 Tabler 场景图标，
 *   安全区缩放比例与描边粗细严格对齐 `ic_shortcut_taobao_fg.xml` 的 `scale 1.8 / translate 32.4 / stroke 2.1`）；
 * - Android 7.0–7.1：`192×192px` 圆角矩形兜底位图（对齐 `ic_shortcut_taobao.xml`）。
 */
internal fun renderNfcShortcutIcon(record: NfcTagRecord): IconCompat {
    val paths = NfcIconCatalog.pathsFor(record.iconKey)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val size = 432
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                size.toFloat(),
                size.toFloat(),
                record.shortcutColorStart,
                record.shortcutColorEnd,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)

        // 108dp 坐标系 × 4 = 432px；scale 1.8 × 4 = 7.2，translate 32.4 × 4 = 129.6。
        drawTablerPaths(
            canvas = canvas,
            pathStrings = paths,
            scale = 7.2f,
            translate = 129.6f,
            strokeWidthPx = 2.1f * 7.2f,
        )
        return IconCompat.createWithAdaptiveBitmap(bitmap)
    }

    val size = 192
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val inset = 8f
    val rect = RectF(inset, inset, size - inset, size - inset)
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            rect.left,
            rect.top,
            rect.right,
            rect.bottom,
            record.shortcutColorStart,
            record.shortcutColorEnd,
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRoundRect(rect, 48f, 48f, bgPaint)

    // 48dp 坐标系 × 4 = 192px；scale 1.08 × 4 = 4.32，translate 11.04 × 4 = 44.16。
    drawTablerPaths(
        canvas = canvas,
        pathStrings = paths,
        scale = 4.32f,
        translate = 44.16f,
        strokeWidthPx = 2.1f * 4.32f,
    )
    return IconCompat.createWithBitmap(bitmap)
}

private fun drawTablerPaths(
    canvas: Canvas,
    pathStrings: List<String>,
    scale: Float,
    translate: Float,
    strokeWidthPx: Float,
) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = strokeWidthPx
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val matrix = Matrix().apply {
        postScale(scale, scale)
        postTranslate(translate, translate)
    }
    pathStrings.forEach { data ->
        val path = runCatching { PathParser.createPathFromPathData(data) }.getOrNull() ?: return@forEach
        path.transform(matrix)
        canvas.drawPath(path, paint)
    }
}

private fun buildNfcShortcutInfo(context: Context, record: NfcTagRecord): ShortcutInfoCompat =
    ShortcutInfoCompat.Builder(context, nfcShortcutId(record.id))
        .setShortLabel(record.name)
        .setLongLabel(record.name)
        .setIcon(renderNfcShortcutIcon(record))
        .setIntent(NfcTrampolineActivity.buildIntent(context, record.id))
        .build()

/** 请求系统桌面固定一枚 NFC 快捷方式（Android 8+ 零权限支持）。 */
internal fun pinNfcShortcut(
    context: Context,
    record: NfcTagRecord,
    onFeedback: ((String) -> Unit)? = null,
) {
    val notify: (String) -> Unit = onFeedback ?: { msg ->
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }
    if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
        notify(context.getString(R.string.nfc_pin_unsupported))
        return
    }
    val requested = runCatching {
        ShortcutManagerCompat.requestPinShortcut(context, buildNfcShortcutInfo(context, record), null)
    }.getOrDefault(false)
    if (!requested) {
        notify(context.getString(R.string.nfc_pin_failed))
    }
}

/** 记录重命名、换图标或换色后，静默同步更新桌面已固定的快捷方式。 */
internal fun updateNfcShortcut(context: Context, record: NfcTagRecord) {
    try {
        ShortcutManagerCompat.updateShortcuts(context, listOf(buildNfcShortcutInfo(context, record)))
    } catch (_: Exception) {
    }
}

/** 删除记录时同步禁用桌面已固定的快捷方式（Android 不允许应用静默移除已固定图标）。 */
internal fun disableNfcShortcut(context: Context, tagId: String) {
    try {
        ShortcutManagerCompat.disableShortcuts(
            context,
            listOf(nfcShortcutId(tagId)),
            context.getString(R.string.nfc_shortcut_deleted_hint),
        )
    } catch (_: Exception) {
    }
}
