package com.github.echoping07.kemaolife.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton as M3TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.data.UpdateCheck
import com.github.echoping07.kemaolife.ui.kit.OverlayScope
import com.github.echoping07.kemaolife.ui.kit.StyleBottomSheet
import com.github.echoping07.kemaolife.ui.kit.StyleButton
import com.github.echoping07.kemaolife.ui.kit.StyleButtonVariant
import com.github.echoping07.kemaolife.ui.kit.StyleLinearProgress
import com.github.echoping07.kemaolife.ui.kit.StyleLoadingIndicator
import com.github.echoping07.kemaolife.ui.kit.m3eGroupShape
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardDefaults as MiuixCardDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator as MiuixLinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 全局版本更新底部弹层（常驻挂载于 `AppRoot` 组合树，关于页手动检查与系统通知点击共用）：
 * - Miuix 模式使用 `OverlayScope.GLOBAL`（`WindowBottomSheet`），检查中用 `InfiniteProgressIndicator`，
 *   下载进度用 `LinearProgressIndicator(progress = { ... })`；
 * - MD3E 模式使用官方 `ModalBottomSheet`（`28.dp` 顶角 + `DragHandle`），检查更新用 `LoadingIndicator`，
 *   独立触发的 APK 下载进度用 `LinearWavyProgressIndicator(progress = { ... })`（两阶段完全分离，不做同态变形）。
 */
@Composable
internal fun UpdateCheckSheet(
    state: UpdateCheckState?,
    onDismiss: () -> Unit,
    onRetryCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onOpenReleases: () -> Unit,
) {
    var retained by remember { mutableStateOf<UpdateCheckState?>(null) }
    if (state != null) {
        retained = state
    }
    val display = state ?: retained
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.78f
    val headerTitle = display?.let {
        when (it.status) {
            UpdateCheckStatus.UPDATE_AVAILABLE ->
                it.remoteVersion?.let { ver -> stringResource(R.string.update_available, ver) }
                    ?: stringResource(R.string.update_sheet_title)
            else -> stringResource(R.string.update_sheet_title)
        }
    }

    StyleBottomSheet(
        show = state != null,
        onDismissRequest = onDismiss,
        scope = OverlayScope.GLOBAL,
        title = headerTitle,
        onDismissFinished = { retained = null },
    ) {
        val current = display ?: return@StyleBottomSheet
        val uiStyle = LocalUiStyle.current

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
            ) {
                when (current.status) {
                    UpdateCheckStatus.RUNNING -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 14.dp),
                        ) {
                            StyleLoadingIndicator(size = 28.dp)
                            Spacer(Modifier.width(14.dp))
                            if (uiStyle == UiStyle.MIUIX) {
                                MiuixText(
                                    text = stringResource(R.string.update_checking),
                                    style = MiuixTheme.textStyles.body1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.update_checking),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    UpdateCheckStatus.UPDATE_AVAILABLE -> {
                        VersionSummaryGroup(state = current, includeNotes = true)
                        Spacer(Modifier.height(12.dp))
                        DownloadStatusSection(current)
                    }

                    UpdateCheckStatus.UP_TO_DATE -> {
                        VersionSummaryGroup(state = current, includeNotes = false)
                        Spacer(Modifier.height(14.dp))
                        if (uiStyle == UiStyle.MIUIX) {
                            MiuixText(
                                text = stringResource(R.string.update_up_to_date),
                                style = MiuixTheme.textStyles.headline2,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(6.dp))
                            MiuixText(
                                text = stringResource(R.string.update_sheet_up_to_date_note),
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.update_up_to_date),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.update_sheet_up_to_date_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    UpdateCheckStatus.FAILED -> {
                        VersionSummaryGroup(state = current, includeNotes = false)
                        Spacer(Modifier.height(14.dp))
                        if (uiStyle == UiStyle.MIUIX) {
                            MiuixText(
                                text = stringResource(R.string.update_failed),
                                style = MiuixTheme.textStyles.headline2,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.error,
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.update_failed),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            SheetActionFooter(
                state = current,
                onRetryCheck = onRetryCheck,
                onDownload = onDownload,
                onInstall = onInstall,
                onOpenReleases = onOpenReleases,
            )
        }
    }
}

private data class VersionRowItem(
    val label: String,
    val value: String,
    val highlight: Boolean = false,
)

@Composable
private fun VersionSummaryGroup(
    state: UpdateCheckState,
    includeNotes: Boolean,
) {
    val rows = buildList {
        add(
            VersionRowItem(
                label = stringResource(R.string.update_current_version),
                value = "v${state.currentVersion}",
            ),
        )
        add(
            VersionRowItem(
                label = stringResource(R.string.update_remote_version),
                value = state.remoteVersion?.let { "v$it" } ?: stringResource(R.string.update_value_unknown),
                highlight = state.status == UpdateCheckStatus.UPDATE_AVAILABLE,
            ),
        )
        if (state.status == UpdateCheckStatus.UPDATE_AVAILABLE && state.matchedAbi != null) {
            val sizeLabel = UpdateCheck.formatFileSize(state.assetSizeBytes)
            val abiText = if (sizeLabel.isNotEmpty()) "${state.matchedAbi} · $sizeLabel" else state.matchedAbi
            add(
                VersionRowItem(
                    label = stringResource(R.string.update_matched_abi),
                    value = abiText,
                ),
            )
        }
    }
    val hasNotes = includeNotes && state.releaseNotes.isNotBlank()

    if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixCard(
            modifier = Modifier.fillMaxWidth(),
            colors = MiuixCardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
        ) {
            rows.forEachIndexed { index, item ->
                if (index > 0) {
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                }
                VersionFieldMiuix(
                    label = item.label,
                    value = item.value,
                    valueColor = if (item.highlight) {
                        MiuixTheme.colorScheme.primary
                    } else {
                        MiuixTheme.colorScheme.onBackground
                    },
                )
            }
        }
        if (hasNotes) {
            Spacer(Modifier.height(10.dp))
            MiuixCard(
                modifier = Modifier.fillMaxWidth(),
                colors = MiuixCardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    MiuixText(
                        text = stringResource(R.string.update_notes_title),
                        style = MiuixTheme.textStyles.subtitle,
                        color = MiuixTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(8.dp))
                    MiuixText(
                        text = state.releaseNotes,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onBackground,
                    )
                }
            }
        }
    } else {
        val totalBlocks = rows.size + if (hasNotes) 1 else 0
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            rows.forEachIndexed { index, item ->
                val pos = positionFor(index, totalBlocks)
                Surface(
                    shape = m3eGroupShape(position = pos, outerCorner = 20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    VersionFieldM3E(
                        label = item.label,
                        value = item.value,
                        valueColor = if (item.highlight) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }
            if (hasNotes) {
                Surface(
                    shape = m3eGroupShape(position = positionFor(rows.size, totalBlocks), outerCorner = 20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                        Text(
                            text = stringResource(R.string.update_notes_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = state.releaseNotes,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DownloadStatusSection(state: UpdateCheckState) {
    val uiStyle = LocalUiStyle.current
    if (state.assetDownloadUrl == null) {
        if (uiStyle == UiStyle.MIUIX) {
            MiuixText(
                text = stringResource(R.string.update_no_matching_abi),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        } else {
            Text(
                text = stringResource(R.string.update_no_matching_abi),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    when (state.downloadPhase) {
        UpdateDownloadPhase.IDLE -> Unit

        UpdateDownloadPhase.DOWNLOADING -> {
            val total = state.totalBytes
            val downloaded = state.downloadedBytes
            val hasDeterminate = total > 0L && downloaded >= 0L
            val fraction = if (hasDeterminate) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
            val percent = (fraction * 100f).toInt()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val statusLabel = if (hasDeterminate) {
                    stringResource(R.string.update_downloading_progress, percent)
                } else {
                    stringResource(R.string.update_downloading)
                }
                if (uiStyle == UiStyle.MIUIX) {
                    MiuixText(
                        text = statusLabel,
                        style = MiuixTheme.textStyles.subtitle,
                        color = MiuixTheme.colorScheme.primary,
                    )
                    if (hasDeterminate) {
                        MiuixText(
                            text = "${UpdateCheck.formatFileSize(downloaded)} / ${UpdateCheck.formatFileSize(total)}",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                } else {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (hasDeterminate) {
                        Text(
                            text = "${UpdateCheck.formatFileSize(downloaded)} / ${UpdateCheck.formatFileSize(total)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (hasDeterminate) {
                // Miuix 走 LinearProgressIndicator(progress = { ... })，MD3E 走 LinearWavyProgressIndicator(progress = { ... })。
                StyleLinearProgress(
                    progress = { fraction },
                    wavy = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                if (uiStyle == UiStyle.MIUIX) {
                    MiuixLinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else if (animationsEnabled()) {
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else {
                    androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
            Spacer(Modifier.height(6.dp))
            if (uiStyle == UiStyle.MIUIX) {
                MiuixText(
                    text = stringResource(R.string.update_downloading_hint),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            } else {
                Text(
                    text = stringResource(R.string.update_downloading_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        UpdateDownloadPhase.READY_TO_INSTALL -> Unit

        UpdateDownloadPhase.NEED_INSTALL_PERMISSION -> {
            if (uiStyle == UiStyle.MIUIX) {
                MiuixText(
                    text = stringResource(R.string.update_install_permission_hint),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.primary,
                )
            } else {
                Text(
                    text = stringResource(R.string.update_install_permission_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        UpdateDownloadPhase.FAILED -> {
            if (uiStyle == UiStyle.MIUIX) {
                MiuixText(
                    text = stringResource(R.string.update_download_failed),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.error,
                )
            } else {
                Text(
                    text = stringResource(R.string.update_download_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun SheetActionFooter(
    state: UpdateCheckState,
    onRetryCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onOpenReleases: () -> Unit,
) {
    when (state.status) {
        UpdateCheckStatus.UPDATE_AVAILABLE -> {
            val hasAsset = state.assetDownloadUrl != null && state.assetFileName != null
            if (hasAsset) {
                val spec = when (state.downloadPhase) {
                    UpdateDownloadPhase.IDLE -> ActionSpec(
                        label = stringResource(R.string.update_download_action),
                        icon = TabIcons.Export,
                        enabled = true,
                        onClick = onDownload,
                    )
                    UpdateDownloadPhase.DOWNLOADING -> ActionSpec(
                        label = stringResource(R.string.update_downloading),
                        icon = TabIcons.Export,
                        enabled = false,
                        onClick = {},
                    )
                    UpdateDownloadPhase.READY_TO_INSTALL -> ActionSpec(
                        label = stringResource(R.string.update_install_action),
                        icon = TabIcons.Check,
                        enabled = true,
                        onClick = onInstall,
                    )
                    UpdateDownloadPhase.NEED_INSTALL_PERMISSION -> ActionSpec(
                        label = stringResource(R.string.update_install_permission_action),
                        icon = TabIcons.Settings,
                        enabled = true,
                        onClick = onInstall,
                    )
                    UpdateDownloadPhase.FAILED -> ActionSpec(
                        label = stringResource(R.string.update_retry_download),
                        icon = TabIcons.Refresh,
                        enabled = true,
                        onClick = onDownload,
                    )
                }
                PrimarySheetButton(label = spec.label, icon = spec.icon, enabled = spec.enabled, onClick = spec.onClick)
                Spacer(Modifier.height(8.dp))
                SecondarySheetLinkButton(
                    label = stringResource(R.string.update_go_releases),
                    onClick = onOpenReleases,
                )
            } else {
                PrimarySheetButton(
                    label = stringResource(R.string.update_go_releases),
                    icon = TabIcons.Export,
                    enabled = true,
                    onClick = onOpenReleases,
                )
            }
        }

        UpdateCheckStatus.FAILED -> {
            PrimarySheetButton(
                label = stringResource(R.string.update_retry_check),
                icon = TabIcons.Refresh,
                enabled = true,
                onClick = onRetryCheck,
            )
            Spacer(Modifier.height(8.dp))
            SecondarySheetLinkButton(
                label = stringResource(R.string.update_go_releases),
                onClick = onOpenReleases,
            )
        }

        UpdateCheckStatus.RUNNING,
        UpdateCheckStatus.UP_TO_DATE,
        -> {
            PrimarySheetButton(
                label = stringResource(R.string.update_go_releases),
                icon = TabIcons.Export,
                enabled = true,
                onClick = onOpenReleases,
            )
        }
    }
}

private data class ActionSpec(
    val label: String,
    val icon: ImageVector,
    val enabled: Boolean,
    val onClick: () -> Unit,
)

@Composable
private fun PrimarySheetButton(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    StyleButton(
        text = label,
        onClick = onClick,
        variant = StyleButtonVariant.PRIMARY,
        enabled = enabled,
        mediumSize = true,
        icon = icon,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SecondarySheetLinkButton(
    label: String,
    onClick: () -> Unit,
) {
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixTextButton(
            text = label,
            onClick = onClick,
            colors = MiuixButtonDefaults.textButtonColors(),
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        M3TextButton(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun VersionFieldMiuix(
    label: String,
    value: String,
    valueColor: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiuixText(
            text = label,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.weight(1f),
        )
        MiuixText(
            text = value,
            style = MiuixTheme.textStyles.body2,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
        )
    }
}

@Composable
private fun VersionFieldM3E(
    label: String,
    value: String,
    valueColor: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
        )
    }
}

private fun positionFor(index: Int, count: Int): GroupPosition = when {
    count <= 1 -> GroupPosition.ONLY
    index == 0 -> GroupPosition.FIRST
    index == count - 1 -> GroupPosition.LAST
    else -> GroupPosition.MIDDLE
}
