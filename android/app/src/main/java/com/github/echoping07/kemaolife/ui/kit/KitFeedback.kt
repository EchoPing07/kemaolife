package com.github.echoping07.kemaolife.ui.kit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator as M3CircularProgressIndicator
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator as M3LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.ui.animationsEnabled
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator as MiuixCircularProgressIndicator
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator as MiuixLinearProgressIndicator
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults as MiuixProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 双风格不确定态加载指示器：
 * - 按钮内部小尺寸（`inlineButton = true`）：MD3E 使用扁平无轨道 `CircularProgressIndicator(trackColor = Transparent)`，
 *   与按钮前景同色；
 * - 独立等待（`inlineButton = false`）：MD3E 使用官方波浪线条圆环 `CircularWavyProgressIndicator`，
 *   Miuix 保持原生 `InfiniteProgressIndicator`；
 * - 系统关闭动画（`!animationsEnabled()`）时全部退化为静态圆弧。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun StyleLoadingIndicator(
    modifier: Modifier = Modifier,
    inlineButton: Boolean = false,
    color: Color? = null,
    size: Dp = if (inlineButton) 18.dp else 36.dp,
) {
    val motionEnabled = animationsEnabled()
    val uiStyle = LocalUiStyle.current

    if (!motionEnabled) {
        val resolvedColor = color ?: when {
            inlineButton -> LocalContentColor.current
            uiStyle == UiStyle.MIUIX -> MiuixTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.primary
        }
        val strokePx = with(LocalDensity.current) { (if (inlineButton) 2.dp else 3.dp).toPx() }
        val stroke = remember(strokePx) { Stroke(width = strokePx, cap = StrokeCap.Round) }
        Canvas(modifier = modifier.size(size)) {
            drawArc(
                color = resolvedColor,
                startAngle = -90f,
                sweepAngle = 270f,
                useCenter = false,
                style = stroke,
            )
        }
        return
    }

    when (uiStyle) {
        UiStyle.MIUIX -> {
            val resolvedColor = color ?: if (inlineButton) {
                LocalContentColor.current
            } else {
                MiuixTheme.colorScheme.primary
            }
            if (inlineButton) {
                MiuixCircularProgressIndicator(
                    modifier = modifier,
                    size = size,
                    strokeWidth = 2.dp,
                    colors = MiuixProgressIndicatorDefaults.progressIndicatorColors(
                        foregroundColor = resolvedColor,
                        backgroundColor = Color.Transparent,
                    ),
                )
            } else {
                InfiniteProgressIndicator(
                    modifier = modifier,
                    color = resolvedColor,
                    size = size,
                )
            }
        }
        UiStyle.M3E -> {
            if (inlineButton) {
                M3CircularProgressIndicator(
                    modifier = modifier.size(size),
                    color = color ?: LocalContentColor.current,
                    trackColor = Color.Transparent,
                    strokeWidth = 2.dp,
                )
            } else {
                val resolvedColor = color ?: MaterialTheme.colorScheme.primary
                if (size < 28.dp) {
                    val strokeWidthDp = if (size <= 22.dp) 2.2.dp else 2.8.dp
                    val strokePx = with(LocalDensity.current) { strokeWidthDp.toPx() }
                    val wavyStroke = remember(strokePx) { Stroke(width = strokePx, cap = StrokeCap.Round) }
                    CircularWavyProgressIndicator(
                        modifier = modifier.size(size),
                        color = resolvedColor,
                        stroke = wavyStroke,
                        trackStroke = wavyStroke,
                        gapSize = 2.dp,
                        wavelength = if (size <= 22.dp) 9.dp else 11.dp,
                    )
                } else {
                    CircularWavyProgressIndicator(
                        modifier = modifier.size(size),
                        color = resolvedColor,
                    )
                }
            }
        }
    }
}

/**
 * 双风格确定态线性进度条（`progress` 强制延迟 lambda，防止高频进度更新引发每帧重组）：
 * - Miuix：`LinearProgressIndicator(progress = progress)`；
 * - MD3E：长任务确定态（如 APK 下载）传 `wavy = true` 使用 `LinearWavyProgressIndicator(progress = progress)`；
 *   静态统计看板（如五育进度）保持 `wavy = false` 使用清晰稳定的官方 `LinearProgressIndicator(progress = progress)`。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun StyleLinearProgress(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    wavy: Boolean = false,
    color: Color? = null,
    trackColor: Color? = null,
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            val colors = MiuixProgressIndicatorDefaults.progressIndicatorColors(
                foregroundColor = color ?: MiuixTheme.colorScheme.primary,
                backgroundColor = trackColor ?: MiuixTheme.colorScheme.secondaryContainer,
            )
            MiuixLinearProgressIndicator(
                progress = progress,
                modifier = modifier.fillMaxWidth(),
                colors = colors,
            )
        }
        UiStyle.M3E -> {
            val resolvedColor = color ?: MaterialTheme.colorScheme.primary
            val resolvedTrack = trackColor ?: MaterialTheme.colorScheme.secondaryContainer
            if (wavy && animationsEnabled()) {
                LinearWavyProgressIndicator(
                    progress = progress,
                    modifier = modifier.fillMaxWidth(),
                    color = resolvedColor,
                    trackColor = resolvedTrack,
                )
            } else {
                M3LinearProgressIndicator(
                    progress = progress,
                    modifier = modifier.fillMaxWidth(),
                    color = resolvedColor,
                    trackColor = resolvedTrack,
                )
            }
        }
    }
}

/** 全局 `SnackbarHost` 双风格呈现：保持同一宿主状态，随 `LocalUiStyle` 呈现原生视觉。 */
@Composable
internal fun StyleSnackbar(
    snackbarData: SnackbarData,
    modifier: Modifier = Modifier,
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            val actionLabel = snackbarData.visuals.actionLabel
            Surface(
                modifier = modifier
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MiuixTheme.colorScheme.onSecondaryVariant,
                contentColor = MiuixTheme.colorScheme.secondaryVariant,
                shadowElevation = 4.dp,
            ) {
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    MiuixText(
                        text = snackbarData.visuals.message,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.secondaryVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (actionLabel != null) {
                        TextButton(onClick = { snackbarData.performAction() }) {
                            MiuixText(
                                text = actionLabel,
                                style = MiuixTheme.textStyles.subtitle,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
        UiStyle.M3E -> {
            Snackbar(
                snackbarData = snackbarData,
                modifier = modifier,
                shape = MaterialTheme.shapes.medium,
            )
        }
    }
}
