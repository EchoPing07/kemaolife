package com.github.echoping07.kemaolife.ui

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.UpdateCheck

/**
 * 版本更新底部弹层（全局挂载在 `AppRoot`，关于页手动点击与系统通知点击共用）。
 *
 * 复用 [ExpressiveModalBottomSheet] 统一拖拽条、圆角与背景层次；内容区限高可滚动、底部按钮贴底。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UpdateCheckSheet(
    state: UpdateCheckState,
    onDismiss: () -> Unit,
    onRetryCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onOpenReleases: () -> Unit,
) {
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.78f
    ExpressiveModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight),
        ) {
            val headerTitle = when (state.status) {
                UpdateCheckStatus.UPDATE_AVAILABLE ->
                    state.remoteVersion?.let { stringResource(R.string.update_available, it) }
                        ?: stringResource(R.string.update_sheet_title)
                else -> stringResource(R.string.update_sheet_title)
            }
            ExpressiveSheetHeader(title = headerTitle)
            Spacer(Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
            ) {
                when (state.status) {
                    UpdateCheckStatus.RUNNING -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 12.dp),
                        ) {
                            ExpressiveLoadingIndicator(size = 24.dp)
                            Spacer(Modifier.width(14.dp))
                            Text(
                                text = stringResource(R.string.update_checking),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    UpdateCheckStatus.UPDATE_AVAILABLE -> {
                        VersionSummaryGroup(state = state, includeNotes = true)
                        Spacer(Modifier.height(12.dp))
                        DownloadStatusSection(state)
                    }

                    UpdateCheckStatus.UP_TO_DATE -> {
                        VersionSummaryGroup(state = state, includeNotes = false)
                        Spacer(Modifier.height(14.dp))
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

                    UpdateCheckStatus.FAILED -> {
                        VersionSummaryGroup(state = state, includeNotes = false)
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.update_failed),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            SheetActionFooter(
                state = state,
                onRetryCheck = onRetryCheck,
                onDownload = onDownload,
                onInstall = onInstall,
                onOpenReleases = onOpenReleases,
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

private data class VersionRowItem(
    val label: String,
    val value: String,
    val highlight: Boolean = false,
)

/** 窄缝分组展示版本信息（当前版本 / 最新版本 / 可选适配安装包 / 可选更新内容），每块之间由 [GroupGap] 留缝。 */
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
    val totalBlocks = rows.size + if (hasNotes) 1 else 0

    rows.forEachIndexed { index, item ->
        if (index > 0) GroupGap()
        ExpressiveSheetGroupSurface(
            position = groupPositionFor(index, totalBlocks),
            modifier = Modifier.fillMaxWidth(),
        ) {
            VersionField(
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
        GroupGap()
        ReleaseNotesCard(
            notes = state.releaseNotes,
            position = groupPositionFor(rows.size, totalBlocks),
        )
    }
}

@Composable
private fun ReleaseNotesCard(
    notes: String,
    position: GroupPosition,
) {
    ExpressiveSheetGroupSurface(
        position = position,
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
                text = notes,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun DownloadStatusSection(state: UpdateCheckState) {
    if (state.assetDownloadUrl == null) {
        Text(
            text = stringResource(R.string.update_no_matching_abi),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
                Text(
                    text = if (hasDeterminate) {
                        stringResource(R.string.update_downloading_progress, percent)
                    } else {
                        stringResource(R.string.update_downloading)
                    },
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
            Spacer(Modifier.height(8.dp))
            if (hasDeterminate) {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.update_downloading_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        UpdateDownloadPhase.READY_TO_INSTALL -> Unit

        UpdateDownloadPhase.NEED_INSTALL_PERMISSION -> {
            Text(
                text = stringResource(R.string.update_install_permission_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        UpdateDownloadPhase.FAILED -> {
            Text(
                text = stringResource(R.string.update_download_failed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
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
                val (label, icon, enabled, action) = when (state.downloadPhase) {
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
                PrimarySheetButton(label = label, icon = icon, enabled = enabled, onClick = action)
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = onOpenReleases,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.update_go_releases),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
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
            Spacer(Modifier.height(6.dp))
            TextButton(
                onClick = onOpenReleases,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.update_go_releases),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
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
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        modifier = Modifier
            .fillMaxWidth()
            .height(ExpressiveSheetButtonHeight),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun VersionField(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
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
