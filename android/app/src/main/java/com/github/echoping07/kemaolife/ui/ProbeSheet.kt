package com.github.echoping07.kemaolife.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.CampusState
import com.github.echoping07.kemaolife.data.Credentials
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.ui.kit.OverlayScope
import com.github.echoping07.kemaolife.ui.kit.StyleBottomSheet
import com.github.echoping07.kemaolife.ui.kit.StyleButton
import com.github.echoping07.kemaolife.ui.kit.StyleButtonVariant
import com.github.echoping07.kemaolife.ui.kit.StyleLoadingIndicator
import com.github.echoping07.kemaolife.ui.kit.m3eGroupShape
import com.github.echoping07.kemaolife.ui.theme.LocalAppSemanticColors
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardDefaults as MiuixCardDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.theme.MiuixTheme

private enum class ProbePhase { RUNNING, IDLE, PASSED, FAILED }

/**
 * 全局「测试」底部弹层（常驻挂载于 `AppRoot` 组合树，严禁外层 `if` 销毁）：
 * - Miuix 模式使用 `OverlayScope.GLOBAL`（`WindowBottomSheet`），带 `OverlaySessionGuard` 守卫退场清理；
 * - MD3E 模式使用官方 `ModalBottomSheet`（`28.dp` 顶角 + `DragHandle` + `MaterialTheme.motionScheme`）；
 * - 展示内容全部来自 Go 侧已脱敏字段（P2），不出现 Cookie、`roomverify`、宿舍号。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ProbeSheet(
    state: ProbeState?,
    onClose: () -> Unit,
    onRetry: (ProbeTarget) -> Unit,
) {
    var retained by remember { mutableStateOf<ProbeState?>(null) }
    if (state != null) {
        retained = state
    }
    val display = state ?: retained
    val uiStyle = LocalUiStyle.current
    val motionEnabled = animationsEnabled()
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val title = display?.let { stringResource(R.string.probe_title) }

    StyleBottomSheet(
        show = state != null,
        onDismissRequest = onClose,
        scope = OverlayScope.GLOBAL,
        title = title,
        onDismissFinished = { retained = null },
    ) {
        val current = display ?: return@StyleBottomSheet
        val result = current.result
        val phase = when {
            current.running -> ProbePhase.RUNNING
            result == null -> ProbePhase.IDLE
            result.ok -> ProbePhase.PASSED
            else -> ProbePhase.FAILED
        }
        val subtitleText = stringResource(R.string.probe_subtitle)

        if (uiStyle == UiStyle.MIUIX) {
            MiuixText(
                text = subtitleText,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        } else {
            Text(
                text = subtitleText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 14.dp),
            )
        }

        val sizeSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
        val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = screenHeight * 0.56f)
                .verticalScroll(rememberScrollState())
                .let { base -> if (motionEnabled) base.animateContentSize(sizeSpec) else base },
        ) {
            AnimatedContent(
                targetState = phase,
                transitionSpec = {
                    if (motionEnabled) {
                        fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec)
                    } else {
                        EnterTransition.None togetherWith ExitTransition.None
                    }
                },
                label = "probeStatusBanner",
            ) { currentPhase ->
                ProbeStatusBanner(
                    phase = currentPhase,
                    elapsedMs = result?.elapsedMs ?: 0L,
                    errorCode = result?.code ?: 0,
                    errorMessage = result?.message.orEmpty(),
                )
            }

            val detailEntries = if (result != null && !current.running) {
                result.detail.entries.toList()
            } else {
                emptyList()
            }
            val isQydkczDetail = result?.report?.status?.isQydkcz == true ||
                result?.detail?.get("provider") == Credentials.ELECTRICITY_PROVIDER_QYDKCZ
            AnimatedVisibility(
                visible = detailEntries.isNotEmpty(),
                enter = if (motionEnabled) {
                    fadeIn(effectsSpec) + expandVertically(sizeSpec)
                } else {
                    EnterTransition.None
                },
                exit = if (motionEnabled) {
                    fadeOut(effectsSpec) + shrinkVertically(sizeSpec)
                } else {
                    ExitTransition.None
                },
            ) {
                ProbeDetailList(entries = detailEntries, isQydkcz = isQydkczDetail)
            }
        }

        Spacer(Modifier.height(18.dp))
        if (uiStyle == UiStyle.MIUIX) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                MiuixTextButton(
                    text = stringResource(android.R.string.cancel),
                    onClick = onClose,
                    colors = MiuixButtonDefaults.textButtonColors(),
                    modifier = Modifier.weight(1f),
                )
                MiuixTextButton(
                    text = stringResource(R.string.action_test_again),
                    onClick = { onRetry(current.target) },
                    enabled = !current.running,
                    colors = MiuixButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            val buttonHeight = ButtonDefaults.MediumContainerHeight
            val buttonShapes = ButtonDefaults.shapesFor(buttonHeight)
            val buttonPadding = ButtonDefaults.contentPaddingFor(buttonHeight)
            val buttonTextStyle = ButtonDefaults.textStyleFor(buttonHeight)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(
                    onClick = onClose,
                    shapes = buttonShapes,
                    contentPadding = buttonPadding,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = buttonHeight),
                ) {
                    Text(
                        text = stringResource(android.R.string.cancel),
                        style = buttonTextStyle,
                        maxLines = 1,
                    )
                }
                StyleButton(
                    text = stringResource(R.string.action_test_again),
                    onClick = { onRetry(current.target) },
                    variant = StyleButtonVariant.PRIMARY,
                    enabled = !current.running,
                    mediumSize = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ProbeDetailList(
    entries: List<Map.Entry<String, String>>,
    isQydkcz: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
    ) {
        if (LocalUiStyle.current == UiStyle.MIUIX) {
            MiuixCard(
                modifier = Modifier.fillMaxWidth(),
                colors = MiuixCardDefaults.defaultColors(
                    color = MiuixTheme.colorScheme.surfaceContainer,
                ),
            ) {
                entries.forEachIndexed { index, (key, value) ->
                    if (index > 0) {
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MiuixText(
                            text = probeFieldLabel(key, isQydkcz),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Spacer(Modifier.width(16.dp))
                        MiuixText(
                            text = probeFieldValue(key, value),
                            style = MiuixTheme.textStyles.body2,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onBackground,
                            textAlign = TextAlign.End,
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                entries.forEachIndexed { index, (key, value) ->
                    val pos = when {
                        entries.size <= 1 -> GroupPosition.ONLY
                        index == 0 -> GroupPosition.FIRST
                        index == entries.lastIndex -> GroupPosition.LAST
                        else -> GroupPosition.MIDDLE
                    }
                    Surface(
                        shape = m3eGroupShape(position = pos, outerCorner = 20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 13.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = probeFieldLabel(key, isQydkcz),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(16.dp))
                            Text(
                                text = probeFieldValue(key, value),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.End,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProbeStatusBanner(
    phase: ProbePhase,
    elapsedMs: Long,
    errorCode: Int,
    errorMessage: String,
) {
    val semantics = LocalAppSemanticColors.current
    val uiStyle = LocalUiStyle.current

    val containerColor = when (phase) {
        ProbePhase.PASSED -> semantics.successContainer
        ProbePhase.FAILED -> semantics.errorContainer
        else -> if (uiStyle == UiStyle.MIUIX) {
            MiuixTheme.colorScheme.surfaceContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    }
    val contentColor = when (phase) {
        ProbePhase.PASSED -> semantics.onSuccessContainer
        ProbePhase.FAILED -> semantics.onErrorContainer
        else -> if (uiStyle == UiStyle.MIUIX) {
            MiuixTheme.colorScheme.onBackground
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    }

    val bannerModifier = if (uiStyle == UiStyle.MIUIX) {
        Modifier
            .fillMaxWidth()
            .squircleBackground(color = containerColor, cornerRadius = 16.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .background(containerColor, RoundedCornerShape(16.dp))
    }

    Column(modifier = bannerModifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
        when (phase) {
            ProbePhase.RUNNING -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StyleLoadingIndicator(size = 24.dp)
                    Spacer(Modifier.width(12.dp))
                    if (uiStyle == UiStyle.MIUIX) {
                        MiuixText(
                            text = stringResource(R.string.probe_running),
                            style = MiuixTheme.textStyles.headline2,
                            color = contentColor,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.probe_running),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = contentColor,
                        )
                    }
                }
            }

            ProbePhase.IDLE -> {
                if (uiStyle == UiStyle.MIUIX) {
                    MiuixText(
                        text = stringResource(R.string.probe_idle),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.probe_idle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            ProbePhase.PASSED -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (uiStyle == UiStyle.MIUIX) {
                        MiuixIcon(
                            imageVector = TabIcons.CircleCheck,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Icon(
                            imageVector = TabIcons.CircleCheck,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    if (uiStyle == UiStyle.MIUIX) {
                        MiuixText(
                            text = stringResource(R.string.probe_passed, elapsedMs),
                            style = MiuixTheme.textStyles.headline2,
                            fontWeight = FontWeight.SemiBold,
                            color = contentColor,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.probe_passed, elapsedMs),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = contentColor,
                        )
                    }
                }
            }

            ProbePhase.FAILED -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (uiStyle == UiStyle.MIUIX) {
                        MiuixIcon(
                            imageVector = TabIcons.AlertCircle,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Icon(
                            imageVector = TabIcons.AlertCircle,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    if (uiStyle == UiStyle.MIUIX) {
                        MiuixText(
                            text = stringResource(R.string.probe_failed, elapsedMs),
                            style = MiuixTheme.textStyles.headline2,
                            fontWeight = FontWeight.SemiBold,
                            color = contentColor,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        MiuixText(
                            text = stringResource(R.string.probe_error_code, errorCode),
                            style = MiuixTheme.textStyles.footnote1,
                            color = contentColor.copy(alpha = 0.8f),
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.probe_failed, elapsedMs),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = contentColor,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.probe_error_code, errorCode),
                            style = MaterialTheme.typography.labelMedium,
                            color = contentColor.copy(alpha = 0.8f),
                        )
                    }
                }
                if (errorMessage.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    if (uiStyle == UiStyle.MIUIX) {
                        MiuixText(
                            text = errorMessage,
                            style = MiuixTheme.textStyles.body2,
                            color = contentColor,
                        )
                    } else {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = contentColor,
                        )
                    }
                }
            }
        }
    }
}

/** 值的中文化 / 简短化：wire 值与完整时间戳都不该原样摊给用户看。 */
@Composable
private fun probeFieldValue(key: String, value: String): String {
    if (value.isBlank()) return "—"
    return when (key) {
        "provider" -> if (value.equals(Credentials.ELECTRICITY_PROVIDER_QYDKCZ, ignoreCase = true)) {
            stringResource(R.string.electricity_provider_qydkcz_full)
        } else {
            stringResource(R.string.electricity_provider_wanxiao_full)
        }
        "state" -> campusStateLabel(CampusState.from(value))
        "syncedAt", "collectedAt", "checkedAt" -> shortStamp(value)
        "week1Monday", "dataUntil" -> if (value.length == 10) prettyDate(value) else value
        else -> value
    }
}

/** probe 回报字段 → 中文标签；未知字段原样显示，方便上游加字段时不用改客户端。 */
@Composable
private fun probeFieldLabel(key: String, isQydkcz: Boolean = false): String = when (key) {
    "syncedAt" -> stringResource(R.string.probe_field_synced_at)
    "week1Monday" -> stringResource(R.string.probe_field_week1)
    "lastWeek" -> stringResource(R.string.probe_field_last_week)
    "lessonCount" -> stringResource(R.string.probe_field_lesson_count)
    "provider" -> stringResource(R.string.probe_field_provider)
    "balance" -> stringResource(R.string.probe_field_balance)
    "unit" -> stringResource(R.string.probe_field_unit)
    "meterStatus" -> stringResource(R.string.probe_field_meter_status)
    "collectedAt" -> stringResource(
        if (isQydkcz) R.string.data_queried_at_plain else R.string.data_collected_at_plain,
    )
    "estimatedDays" -> stringResource(R.string.metric_estimated_days)
    "monthUse" -> stringResource(R.string.metric_month_usage)
    "dataUntil" -> stringResource(R.string.probe_field_data_until)
    "dayCount" -> stringResource(R.string.probe_field_day_count)
    "state" -> stringResource(R.string.probe_field_state)
    "checkedAt" -> stringResource(R.string.probe_field_checked_at)
    else -> key
}
