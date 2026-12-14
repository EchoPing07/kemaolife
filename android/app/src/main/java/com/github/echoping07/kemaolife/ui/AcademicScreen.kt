package com.github.echoping07.kemaolife.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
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
 * tab3 · 服务：可扩展的校园功能入口总览页（docs/android.md）。
 *
 * 采用与设置页一致的 `CollapsingScreen` + `SettingsRow` 无背景图标列表项；
 * 提供「课程成绩」「空教室」「十项全能」「图书馆」四项分组入口与「身份码」卡片，
 * 同步时间仅在各自二级页展示。
 */
@Composable
internal fun AcademicScreen(
    state: AppState,
    viewModel: AppViewModel,
    onOpenGrades: () -> Unit,
    onOpenClassroom: () -> Unit,
    onOpenTenSkills: () -> Unit,
    onOpenLibrary: () -> Unit,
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
            position = GroupPosition.FIRST,
            onClick = onOpenGrades,
        )
        GroupGap()
        ClassroomEntryRow(
            state = state,
            position = GroupPosition.MIDDLE,
            onClick = onOpenClassroom,
        )
        GroupGap()
        TenSkillsEntryRow(
            state = state,
            position = GroupPosition.MIDDLE,
            onClick = onOpenTenSkills,
        )
        GroupGap()
        LibraryEntryRow(
            state = state,
            position = GroupPosition.LAST,
            onClick = onOpenLibrary,
        )

        Spacer(Modifier.height(20.dp))
        PickupCodeCard()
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

@Composable
private fun ClassroomEntryRow(
    state: AppState,
    position: GroupPosition,
    onClick: () -> Unit,
) {
    val missingCredentials =
        state.credentials.studentId.isBlank() || state.credentials.eduPassword.isBlank()

    SettingsRow(
        icon = TabIcons.Building,
        title = stringResource(R.string.academic_classroom_title),
        supporting = if (missingCredentials) {
            stringResource(R.string.academic_grades_missing_account)
        } else {
            stringResource(R.string.academic_classroom_subtitle)
        },
        onClick = onClick,
        position = position,
    )
}

@Composable
private fun TenSkillsEntryRow(
    state: AppState,
    position: GroupPosition,
    onClick: () -> Unit,
) {
    val report = state.tenSkills
    val missingCredentials =
        state.credentials.studentId.isBlank() || state.credentials.eduPassword.isBlank()

    SettingsRow(
        icon = TabIcons.Trophy,
        title = stringResource(R.string.academic_tenskills_title),
        supporting = when {
            report != null -> {
                val totalModules = if (report.summary.moduleCount > 0) report.summary.moduleCount else 5
                stringResource(
                    R.string.academic_tenskills_summary_inline,
                    formatTenSkillsScore(report.summary.totalScore),
                    report.summary.metCount,
                    totalModules,
                )
            }
            missingCredentials -> stringResource(R.string.academic_grades_missing_account)
            else -> stringResource(R.string.academic_tenskills_subtitle)
        },
        onClick = onClick,
        position = position,
    )
}

@Composable
private fun LibraryEntryRow(
    state: AppState,
    position: GroupPosition,
    onClick: () -> Unit,
) {
    val loans = state.libraryLoans
    val shelves = state.libraryShelves

    SettingsRow(
        icon = TabIcons.Book,
        title = stringResource(R.string.service_library_title),
        supporting = if (loans != null || shelves != null) {
            stringResource(
                R.string.service_library_summary_inline,
                loans?.loanCount ?: 0,
                shelves?.shelfCount ?: 0,
            )
        } else {
            stringResource(R.string.service_library_subtitle)
        },
        onClick = onClick,
        position = position,
    )
}

internal fun formatGpa(value: Double): String = String.format(Locale.US, "%.2f", value)
