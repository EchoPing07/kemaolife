package com.github.echoping07.kemaolife.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.ui.theme.appShape
import java.util.Locale

/**
 * tab3 · 教务：可扩展的教务功能入口总览页（docs/android.md）。
 *
 * 采用与设置页同源的 `CollapsingScreen` + `ExpressiveGroups` 分组卡片，
 * 当前提供「课程成绩」入口并在有缓存时展示全学期 GPA / 总学分 / 同步时间摘要。
 */
@Composable
internal fun AcademicScreen(
    state: AppState,
    viewModel: AppViewModel,
    onOpenGrades: () -> Unit,
    bottomContentPadding: Dp = PageBottomPadding,
) {
    LaunchedEffect(Unit) { viewModel.onEnterAcademic() }

    CollapsingScreen(
        title = stringResource(R.string.tab_academic),
        bottomContentPadding = bottomContentPadding,
        modifier = Modifier.fillMaxSize(),
    ) {
        Text(
            text = stringResource(R.string.academic_services_group),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 6.dp, bottom = 10.dp),
        )

        GradesEntryCard(
            state = state,
            position = GroupPosition.ONLY,
            onClick = onOpenGrades,
        )
    }
}

@Composable
private fun GradesEntryCard(
    state: AppState,
    position: GroupPosition,
    onClick: () -> Unit,
) {
    val report = state.grades
    val missingCredentials =
        state.credentials.studentId.isBlank() || state.credentials.eduPassword.isBlank()
    val syncedAt = state.gradesSyncedAt.ifBlank { report?.syncedAt.orEmpty() }

    GroupSurface(
        position = position,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 16.dp, top = 18.dp, bottom = 18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(appShape(16.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = TabIcons.Award,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.academic_grades_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = when {
                            report != null -> stringResource(
                                R.string.academic_grades_summary_inline,
                                formatGpa(report.summary.gpa),
                                formatNumber(report.summary.totalCredits),
                                report.summary.courseCount,
                            )
                            missingCredentials -> stringResource(R.string.academic_grades_missing_account)
                            else -> stringResource(R.string.academic_grades_subtitle)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = TabIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(21.dp),
                )
            }

            if (report != null && syncedAt.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (state.gradesStale) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                    ) {
                        Text(
                            text = if (state.gradesStale) {
                                stringResource(R.string.data_stale_short, shortStamp(syncedAt))
                            } else {
                                stringResource(R.string.data_synced_at, shortStamp(syncedAt))
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.gradesStale) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

internal fun formatGpa(value: Double): String = String.format(Locale.US, "%.2f", value)
