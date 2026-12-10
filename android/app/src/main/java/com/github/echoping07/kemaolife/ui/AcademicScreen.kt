package com.github.echoping07.kemaolife.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.R
import java.util.Locale

/**
 * tab3 · 教务：可扩展的教务功能入口总览页（docs/android.md）。
 *
 * 采用与设置页一致的 `CollapsingScreen` + `SettingsRow` 无背景图标列表项；
 * 当前提供「课程成绩」入口，有缓存时副标题呈现 GPA / 总学分 / 所修门数摘要，同步时间仅在子页面展示。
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
            modifier = Modifier.padding(top = 22.dp, bottom = 8.dp),
        )

        GradesEntryRow(
            state = state,
            position = GroupPosition.ONLY,
            onClick = onOpenGrades,
        )
    }
}

@Composable
private fun GradesEntryRow(
    state: AppState,
    position: GroupPosition,
    onClick: () -> Unit,
) {
    val report = state.grades
    val missingCredentials =
        state.credentials.studentId.isBlank() || state.credentials.eduPassword.isBlank()

    SettingsRow(
        icon = TabIcons.Award,
        title = stringResource(R.string.academic_grades_title),
        supporting = when {
            report != null -> stringResource(
                R.string.academic_grades_summary_inline,
                formatGpa(report.summary.gpa),
                formatNumber(report.summary.totalCredits),
                report.summary.courseCount,
            )
            missingCredentials -> stringResource(R.string.academic_grades_missing_account)
            else -> stringResource(R.string.academic_grades_subtitle)
        },
        onClick = onClick,
        position = position,
    )
}

internal fun formatGpa(value: Double): String = String.format(Locale.US, "%.2f", value)
