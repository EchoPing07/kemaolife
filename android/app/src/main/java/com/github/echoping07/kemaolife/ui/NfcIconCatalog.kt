package com.github.echoping07.kemaolife.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.data.NfcIconKey
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

/** 桌面快捷方式 315° 线性渐变色对（ARGB 整数）。 */
internal data class ShortcutGradientColors(
    val startColor: Int,
    val endColor: Int,
)

/**
 * NFC 场景图标单一路径数据源（全部取自 Tabler Icons outline 24×24，MIT License）与
 * 桌面快捷方式高对比度随机渐变配色生成器。
 *
 * Compose 列表图标（[imageVectorFor]）与桌面快捷方式离屏绘制（[pathsFor]）
 * 共用同一份官方 SVG 路径字符串，保证应用内与桌面图案完全一致。
 */
internal object NfcIconCatalog {

    private val pathMap: Map<NfcIconKey, List<String>> = mapOf(
        // Tabler outline/nfc.svg
        NfcIconKey.NFC to listOf(
            "M11 20a3 3 0 0 1 -3 -3v-11l5 5",
            "M13 4a3 3 0 0 1 3 3v11l-5 -5",
            "M4 7a3 3 0 0 1 3 -3h10a3 3 0 0 1 3 3v10a3 3 0 0 1 -3 3h-10a3 3 0 0 1 -3 -3l0 -10",
        ),
        // Tabler outline/wash-machine.svg
        NfcIconKey.WASH_MACHINE to listOf(
            "M5 5a2 2 0 0 1 2 -2h10a2 2 0 0 1 2 2v14a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2z",
            "M8 14a4 4 0 1 0 8 0a4 4 0 1 0 -8 0",
            "M8 6h.01",
            "M11 6h.01",
            "M14 6h2",
        ),
        // Tabler outline/droplet.svg
        NfcIconKey.DROPLET to listOf(
            "M7.502 19.423c2.602 2.105 6.395 2.105 8.996 0s3.262 -5.708 1.566 -8.546l-4.89 -7.26c-.42 -.625 -1.287 -.803 -1.936 -.397a1.4 1.4 0 0 0 -.41 .397l-4.893 7.26c-1.695 2.838 -1.035 6.441 1.567 8.546",
        ),
        // Tabler outline/bolt.svg
        NfcIconKey.BOLT to listOf(
            "M13 3v7h6l-8 11v-7h-6l8 -11z",
        ),
        // Tabler outline/wallet.svg
        NfcIconKey.WALLET to listOf(
            "M17 8v-3a1 1 0 0 0 -1 -1h-10a2 2 0 0 0 0 4h12a1 1 0 0 1 1 1v3m0 4v3a1 1 0 0 1 -1 1h-12a2 2 0 0 1 -2 -2v-12",
            "M20 12v4h-4a2 2 0 0 1 0 -4h4",
        ),
        // Tabler outline/key.svg
        NfcIconKey.KEY to listOf(
            "M16.555 3.843l3.602 3.602a2.877 2.877 0 0 1 0 4.069l-2.643 2.643a2.877 2.877 0 0 1 -4.069 0l-.301 -.301l-6.558 6.558a2 2 0 0 1 -1.239 .578l-.175 .008h-1.172a1 1 0 0 1 -.993 -.883l-.007 -.117v-1.172a2 2 0 0 1 .467 -1.284l.119 -.13l.414 -.414h2v-2h2v-2l2.144 -2.144l-.301 -.301a2.877 2.877 0 0 1 0 -4.069l2.643 -2.643a2.877 2.877 0 0 1 4.069 0",
            "M15 9h.01",
        ),
        // Tabler outline/package.svg
        NfcIconKey.PACKAGE to listOf(
            "M12 3l8 4.5l0 9l-8 4.5l-8 -4.5l0 -9l8 -4.5",
            "M12 12l8 -4.5",
            "M12 12l0 9",
            "M12 12l-8 -4.5",
            "M16 5.25l-8 4.5",
        ),
        // Tabler outline/map-pin.svg
        NfcIconKey.MAP_PIN to listOf(
            "M9 11a3 3 0 1 0 6 0a3 3 0 0 0 -6 0",
            "M17.657 16.657l-4.243 4.243a2 2 0 0 1 -2.827 0l-4.244 -4.243a8 8 0 1 1 11.314 0z",
        ),
        // Tabler outline/link.svg
        NfcIconKey.LINK to listOf(
            "M9 15l6 -6",
            "M11 6l.463 -.536a5 5 0 0 1 7.071 7.072l-.534 .464",
            "M13 18l-.397 .534a5.068 5.068 0 0 1 -7.127 0a4.972 4.972 0 0 1 0 -7.071l.524 -.463",
        ),
    )

    private val vectorCache = HashMap<NfcIconKey, ImageVector>()

    fun pathsFor(key: NfcIconKey): List<String> = pathMap[key] ?: pathMap.getValue(NfcIconKey.NFC)

    fun imageVectorFor(key: NfcIconKey): ImageVector = vectorCache.getOrPut(key) {
        ImageVector.Builder("Nfc_${key.id}", 24.dp, 24.dp, 24f, 24f).apply {
            pathsFor(key).forEach { data ->
                addPath(
                    pathData = addPathNodes(data),
                    fill = null,
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 2f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                    pathFillType = PathFillType.NonZero,
                )
            }
        }.build()
    }

    /**
     * 随机生成一对用于 315° 桌面快捷方式的高对比度双色渐变：
     * - 尽量与已有记录的色相保持夹角，减少多枚快捷方式并排时撞色；
     * - 强制校验 startColor 与 endColor 相对纯白前景（`#FFFFFF`）的 WCAG 对比度均 ≥ 4.5:1，
     *   避免随机到亮黄 / 浅青导致白色线性图标难以辨认。
     */
    fun generateRandomGradient(
        existingStartColors: List<Int> = emptyList(),
        random: Random = Random.Default,
    ): ShortcutGradientColors {
        val existingHues = existingStartColors.map(::extractHue)
        var bestHue = random.nextFloat() * 360f
        var bestMinDistance = -1f
        val candidates = if (existingHues.isEmpty()) 1 else 12
        repeat(candidates) {
            val candidateHue = random.nextFloat() * 360f
            val minDistance = if (existingHues.isEmpty()) {
                360f
            } else {
                existingHues.minOf { angularDistance(candidateHue, it) }
            }
            if (minDistance > bestMinDistance) {
                bestMinDistance = minDistance
                bestHue = candidateHue
            }
        }

        val saturation = 0.70f + random.nextFloat() * 0.18f // 0.70..0.88，鲜明不刺眼
        val startHue = normalizeHue(bestHue - 8f)
        val endHue = normalizeHue(bestHue + 10f)

        val startLightness = enforceWhiteContrast(
            hue = startHue,
            saturation = saturation,
            initialLightness = 0.50f,
            minContrast = 4.55,
        )
        val endLightness = enforceWhiteContrast(
            hue = endHue,
            saturation = (saturation + 0.06f).coerceAtMost(0.92f),
            initialLightness = (startLightness - 0.09f).coerceAtLeast(0.24f),
            minContrast = 5.2,
        )

        return ShortcutGradientColors(
            startColor = hslToArgb(startHue, saturation, startLightness),
            endColor = hslToArgb(endHue, (saturation + 0.06f).coerceAtMost(0.92f), endLightness),
        )
    }

    internal fun contrastWithWhite(argb: Int): Double {
        val lum = relativeLuminance(argb)
        return 1.05 / (lum + 0.05)
    }

    internal fun extractHue(argb: Int): Float {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        if (delta <= 1e-5f) return 0f
        val raw = when (maxC) {
            r -> ((g - b) / delta) % 6f
            g -> (b - r) / delta + 2f
            else -> (r - g) / delta + 4f
        } * 60f
        return normalizeHue(raw)
    }

    private fun angularDistance(a: Float, b: Float): Float {
        val diff = abs(normalizeHue(a) - normalizeHue(b))
        return min(diff, 360f - diff)
    }

    private fun normalizeHue(h: Float): Float {
        val mod = h % 360f
        return if (mod < 0f) mod + 360f else mod
    }

    private fun enforceWhiteContrast(
        hue: Float,
        saturation: Float,
        initialLightness: Float,
        minContrast: Double,
    ): Float {
        var lightness = initialLightness.coerceIn(0.18f, 0.56f)
        while (lightness > 0.18f && contrastWithWhite(hslToArgb(hue, saturation, lightness)) < minContrast) {
            lightness = (lightness - 0.015f).coerceAtLeast(0.18f)
        }
        return lightness
    }

    internal fun hslToArgb(hue: Float, saturation: Float, lightness: Float): Int {
        val h = normalizeHue(hue)
        val s = saturation.coerceIn(0f, 1f)
        val l = lightness.coerceIn(0f, 1f)
        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = l - c / 2f
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun relativeLuminance(argb: Int): Double {
        fun linear(channel: Int): Double {
            val s = channel / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        val r = linear((argb ushr 16) and 0xFF)
        val g = linear((argb ushr 8) and 0xFF)
        val b = linear(argb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }
}
