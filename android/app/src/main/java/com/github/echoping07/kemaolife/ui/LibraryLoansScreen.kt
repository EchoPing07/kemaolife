package com.github.echoping07.kemaolife.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.LibraryBorrowHistoryItem
import com.github.echoping07.kemaolife.data.LibraryLoan
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.ui.kit.KitM3EGroupMetrics
import com.github.echoping07.kemaolife.ui.kit.StyleButton
import com.github.echoping07.kemaolife.ui.kit.StyleButtonVariant
import com.github.echoping07.kemaolife.ui.kit.StyleConfirmDialog
import com.github.echoping07.kemaolife.ui.kit.StyleGroupItem
import com.github.echoping07.kemaolife.ui.kit.StyleLoadingIndicator
import com.github.echoping07.kemaolife.ui.kit.StyleSectionHeader
import com.github.echoping07.kemaolife.ui.kit.StyleTextField
import com.github.echoping07.kemaolife.ui.theme.LocalAppSemanticColors
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import kotlin.math.abs
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 「服务 → 馆藏借阅」独立二级页（docs/安卓移动端ui重构.md §6.4）：
 * - 共享 `AppViewModel` 的 `lastLibrarySyncAt` / `librarySyncJob` / `libraryActionJob`；
 * - 在借统计卡 + 当前在借（含 `borrowDate → dueDate`、续借次数、逾期/临期语义徽标与 `StyleConfirmDialog` 续借确认）
 *   + 借阅历史（纯本地搜索过滤 + 点击含 `bookRefcode` 条目打开书目详情弹层）。
 */
@Composable
internal fun LibraryLoansScreen(
    state: AppState,
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onOpenLibrarySettings: () -> Unit,
) {
    LaunchedEffect(Unit) { viewModel.selectLibrarySection(LibrarySection.LOANS) }
    DisposableEffect(Unit) {
        onDispose { viewModel.onExitLibrary() }
    }

    val uiStyle = LocalUiStyle.current
    val listState = rememberLazyListState()
    val historyQueryState = rememberTextFieldState()
    val historyQuery = historyQueryState.text.toString()

    var renewConfirmLoan by remember { mutableStateOf<LibraryLoan?>(null) }
    var retainedRenewLoan by remember { mutableStateOf<LibraryLoan?>(null) }
    if (renewConfirmLoan != null) {
        retainedRenewLoan = renewConfirmLoan
    }

    val missingLibraryCreds =
        state.credentials.libraryUser.isBlank() || state.credentials.libraryPassword.isBlank()
    val loansReport = state.libraryLoans
    val syncedAt = state.librarySyncedAt
    val subtitle = remember(syncedAt, state.libraryStale) {
        when {
            syncedAt.isBlank() -> null
            state.libraryStale -> "离线 · ${shortStamp(syncedAt)}"
            else -> "同步于 ${shortStamp(syncedAt)}"
        }
    }

    val filteredHistory = remember(loansReport, historyQuery) {
        val list = loansReport?.history.orEmpty()
        val q = historyQuery.trim()
        if (q.isEmpty()) {
            list
        } else {
            list.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.author.contains(q, ignoreCase = true) ||
                    it.barcode.contains(q, ignoreCase = true) ||
                    it.branchName.contains(q, ignoreCase = true)
            }
        }
    }

    val openRenewDialog: (LibraryLoan) -> Unit = { loan ->
        if (state.libraryBookDetailOpen) {
            viewModel.closeLibraryBookDetail()
        }
        renewConfirmLoan = loan
    }

    val openBookDetail: (String) -> Unit = { refcode ->
        if (refcode.isNotBlank()) {
            renewConfirmLoan = null
            viewModel.openLibraryBookDetail(refcode)
        }
    }

    LibraryPageLazyScaffold(
        title = "馆藏借阅",
        subtitle = subtitle,
        onBack = onBack,
        listState = listState,
        isRefreshing = state.librarySyncing,
        onRefresh = viewModel::refreshLibrary,
        actions = {
            LibraryRefreshTopAction(
                loading = state.librarySyncing || state.libraryLoading,
                result = viewModel.libraryFeedback.result,
                onClick = viewModel::refreshLibrary,
            )
        },
        overlays = {
            // 续借二次确认弹窗（常驻组合树，单活互斥，退场结束后清理缓存目标）。
            val confirmLoan = renewConfirmLoan ?: retainedRenewLoan
            StyleConfirmDialog(
                show = renewConfirmLoan != null,
                title = stringResource(R.string.library_loan_renew_confirm_title),
                message = stringResource(
                    R.string.library_loan_renew_confirm_body,
                    confirmLoan?.title.orEmpty(),
                ),
                confirmText = stringResource(R.string.library_loan_renew),
                cancelText = stringResource(android.R.string.cancel),
                destructive = false,
                onDismissRequest = { renewConfirmLoan = null },
                onDismissFinished = {
                    if (renewConfirmLoan == null) retainedRenewLoan = null
                },
                onConfirm = {
                    val code = renewConfirmLoan?.renewRefcode.orEmpty()
                    renewConfirmLoan = null
                    if (code.isNotBlank()) {
                        viewModel.renewLibraryLoan(code)
                    }
                },
            )

            LibraryBookDetailHost(
                state = state,
                viewModel = viewModel,
                onOpenLibrarySettings = onOpenLibrarySettings,
                externalOverlayActive = renewConfirmLoan != null,
            )
        },
    ) {
        when {
            loansReport == null && (state.librarySyncing || state.libraryLoading) -> {
                item(key = "loans_loading", contentType = "loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        StyleLoadingIndicator(size = 34.dp)
                    }
                }
            }

            loansReport == null -> {
                item(key = "loans_guide", contentType = "guide") {
                    Spacer(Modifier.height(8.dp))
                    LibraryAuthGuideCard(
                        missingCredentials = missingLibraryCreds,
                        errorText = state.libraryError,
                        onRefresh = viewModel::refreshLibrary,
                        onOpenSettings = onOpenLibrarySettings,
                    )
                }
            }

            else -> {
                val overdueCount = loansReport.loans.count { it.overdue }
                val dueSoonCount = loansReport.loans.count {
                    !it.overdue && (it.daysRemaining ?: Int.MAX_VALUE) in 0..3
                }

                item(key = "loans_hero", contentType = "hero") {
                    Spacer(Modifier.height(4.dp))
                    LibraryLoansHeroCard(
                        loanCount = loansReport.loanCount,
                        historyCount = loansReport.historyCount,
                        overdueCount = overdueCount,
                        dueSoonCount = dueSoonCount,
                        syncedAt = syncedAt,
                        stale = state.libraryStale,
                    )
                }

                item(key = "current_loans_header", contentType = "section_header") {
                    StyleSectionHeader(
                        title = "${stringResource(R.string.library_loans_current_title)}（${loansReport.loans.size}）",
                    )
                }

                if (loansReport.loans.isEmpty()) {
                    item(key = "current_loans_empty", contentType = "empty") {
                        LibraryMessageCard(text = stringResource(R.string.library_loans_empty))
                    }
                } else {
                    itemsIndexed(
                        items = loansReport.loans,
                        key = { idx, loan -> "loan_${loan.barcode}_$idx" },
                        contentType = { _, _ -> "loan_item" },
                    ) { index, loan ->
                        LibraryLoanCardItem(
                            loan = loan,
                            acting = state.libraryActing,
                            position = groupPositionFor(index, loansReport.loans.size),
                            onOpenDetail = { openBookDetail(loan.bookRefcode) },
                            onRenew = { openRenewDialog(loan) },
                        )
                    }
                }

                item(key = "history_header", contentType = "section_header") {
                    StyleSectionHeader(
                        title = "${stringResource(R.string.library_loans_history_title)}（${filteredHistory.size}）",
                    )
                }

                if (loansReport.history.isNotEmpty()) {
                    item(key = "history_search", contentType = "search") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = if (uiStyle == UiStyle.MIUIX) 12.dp else 16.dp)
                                .padding(bottom = 10.dp),
                        ) {
                            StyleTextField(
                                state = historyQueryState,
                                label = stringResource(R.string.library_history_filter_hint),
                                leadingIcon = {
                                    if (uiStyle == UiStyle.MIUIX) {
                                        MiuixIcon(
                                            imageVector = TabIcons.Search,
                                            contentDescription = null,
                                            tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                            modifier = Modifier
                                                .padding(start = 12.dp)
                                                .size(18.dp),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = TabIcons.Search,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                },
                                trailingIcon = if (historyQuery.isNotEmpty()) {
                                    {
                                        if (uiStyle == UiStyle.MIUIX) {
                                            MiuixIconButton(
                                                onClick = { historyQueryState.edit { replace(0, length, "") } },
                                                modifier = Modifier.padding(end = 6.dp),
                                            ) {
                                                MiuixIcon(
                                                    imageVector = TabIcons.Clear,
                                                    contentDescription = "清空",
                                                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        } else {
                                            IconButton(
                                                onClick = { historyQueryState.edit { replace(0, length, "") } },
                                            ) {
                                                Icon(
                                                    imageVector = TabIcons.Clear,
                                                    contentDescription = "清空",
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }

                if (filteredHistory.isEmpty()) {
                    item(key = "history_empty", contentType = "empty") {
                        LibraryMessageCard(text = stringResource(R.string.library_history_empty))
                    }
                } else {
                    itemsIndexed(
                        items = filteredHistory,
                        key = { idx, item -> "hist_${item.barcode}_${item.borrowDate}_$idx" },
                        contentType = { _, _ -> "history_item" },
                    ) { index, item ->
                        LibraryHistoryCardItem(
                            item = item,
                            position = groupPositionFor(index, filteredHistory.size),
                            onClick = { openBookDetail(item.bookRefcode) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LibraryLoansHeroCard(
    loanCount: Int,
    historyCount: Int,
    overdueCount: Int,
    dueSoonCount: Int,
    syncedAt: String,
    stale: Boolean,
) {
    val semantic = LocalAppSemanticColors.current

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            MiuixCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MiuixText(
                            text = "借阅概览",
                            style = MiuixTheme.textStyles.headline1,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onBackground,
                        )
                        LibrarySyncPill(syncedAt = syncedAt, stale = stale)
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .squircleBackground(
                                    color = MiuixTheme.colorScheme.secondaryContainer,
                                    cornerRadius = 12.dp,
                                )
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            MiuixText(
                                text = "$loanCount",
                                style = MiuixTheme.textStyles.title2,
                                fontWeight = FontWeight.Bold,
                                color = MiuixTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.height(2.dp))
                            MiuixText(
                                text = stringResource(R.string.library_loans_current_title),
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .squircleBackground(
                                    color = MiuixTheme.colorScheme.secondaryContainer,
                                    cornerRadius = 12.dp,
                                )
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            MiuixText(
                                text = "$historyCount",
                                style = MiuixTheme.textStyles.title2,
                                fontWeight = FontWeight.Bold,
                                color = MiuixTheme.colorScheme.onBackground,
                            )
                            Spacer(Modifier.height(2.dp))
                            MiuixText(
                                text = stringResource(R.string.library_loans_history_title),
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                    if (overdueCount > 0 || dueSoonCount > 0) {
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (overdueCount > 0) {
                                LibraryStatusBadge(
                                    text = "已逾期 $overdueCount 本",
                                    containerColor = semantic.errorContainer,
                                    contentColor = semantic.onErrorContainer,
                                )
                            }
                            if (dueSoonCount > 0) {
                                LibraryStatusBadge(
                                    text = "临期 $dueSoonCount 本",
                                    containerColor = semantic.warningContainer,
                                    contentColor = semantic.onWarningContainer,
                                )
                            }
                        }
                    }
                }
            }
        }

        UiStyle.M3E -> {
            // 32dp extraLargeIncreased Hero 卡，内边距 16dp → 内部同心指标块 16dp（32 - 16）。
            Surface(
                shape = MaterialTheme.shapes.extraLargeIncreased,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 12.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "借阅概览",
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        LibrarySyncPill(syncedAt = syncedAt, stale = stale)
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                                Text(
                                    text = "$loanCount",
                                    style = MaterialTheme.typography.headlineSmallEmphasized,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = stringResource(R.string.library_loans_current_title),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                                Text(
                                    text = "$historyCount",
                                    style = MaterialTheme.typography.headlineSmallEmphasized,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.library_loans_history_title),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (overdueCount > 0 || dueSoonCount > 0) {
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (overdueCount > 0) {
                                LibraryStatusBadge(
                                    text = "已逾期 $overdueCount 本",
                                    containerColor = semantic.errorContainer,
                                    contentColor = semantic.onErrorContainer,
                                )
                            }
                            if (dueSoonCount > 0) {
                                LibraryStatusBadge(
                                    text = "临期 $dueSoonCount 本",
                                    containerColor = semantic.warningContainer,
                                    contentColor = semantic.onWarningContainer,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryLoanCardItem(
    loan: LibraryLoan,
    acting: Boolean,
    position: GroupPosition,
    onOpenDetail: () -> Unit,
    onRenew: () -> Unit,
) {
    val uiStyle = LocalUiStyle.current
    val clickable = loan.bookRefcode.isNotBlank()

    val body: @Composable () -> Unit = {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (uiStyle == UiStyle.MIUIX) {
                        MiuixText(
                            text = loan.title,
                            style = MiuixTheme.textStyles.headline2,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Text(
                            text = loan.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (loan.author.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        LibrarySecondaryText(text = loan.author, maxLines = 1)
                    }
                }
                Spacer(Modifier.width(8.dp))
                LoanSemanticDueBadge(loan = loan)
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val dateSpan = when {
                        loan.borrowDate.isNotBlank() && loan.dueDate.isNotBlank() ->
                            "${loan.borrowDate} → ${loan.dueDate}"
                        loan.dueDate.isNotBlank() ->
                            stringResource(R.string.library_loan_due, loan.dueDate)
                        loan.borrowDate.isNotBlank() ->
                            stringResource(R.string.library_loan_borrow, loan.borrowDate)
                        else -> ""
                    }
                    val renewText = stringResource(R.string.library_loan_renew_count, loan.renewCount)
                    val metaLine = listOf(dateSpan, renewText).filter { it.isNotBlank() }.joinToString(" · ")
                    if (metaLine.isNotBlank()) {
                        LibrarySecondaryText(text = metaLine, footnote = true)
                    }
                    if (loan.barcode.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        LibrarySecondaryText(
                            text = stringResource(R.string.library_holding_barcode, loan.barcode),
                            footnote = true,
                        )
                    }
                }
                if (loan.renewable) {
                    Spacer(Modifier.width(8.dp))
                    StyleButton(
                        text = stringResource(R.string.library_loan_renew),
                        onClick = onRenew,
                        variant = StyleButtonVariant.TONAL,
                        enabled = !acting,
                    )
                }
            }
        }
    }

    when (uiStyle) {
        UiStyle.MIUIX -> {
            if (clickable) {
                MiuixCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 10.dp),
                    showIndication = true,
                    onClick = onOpenDetail,
                ) {
                    body()
                }
            } else {
                MiuixCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 10.dp),
                ) {
                    body()
                }
            }
        }

        UiStyle.M3E -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(
                        bottom = if (position == GroupPosition.LAST || position == GroupPosition.ONLY) {
                            12.dp
                        } else {
                            KitM3EGroupMetrics.SegmentedGap
                        },
                    ),
            ) {
                StyleGroupItem(
                    position = position,
                    outerCorner = KitM3EGroupMetrics.DenseOuterCorner,
                    onClick = if (clickable) onOpenDetail else null,
                ) {
                    body()
                }
            }
        }
    }
}

@Composable
private fun LoanSemanticDueBadge(loan: LibraryLoan) {
    val semantic = LocalAppSemanticColors.current
    val days = loan.daysRemaining
    val (bg, fg, label) = when {
        loan.overdue -> Triple(
            semantic.errorContainer,
            semantic.onErrorContainer,
            if (days != null && days < 0) {
                stringResource(R.string.library_loan_overdue, abs(days))
            } else {
                stringResource(R.string.library_loan_overdue_plain)
            },
        )
        days == 0 -> Triple(
            semantic.warningContainer,
            semantic.onWarningContainer,
            stringResource(R.string.library_loan_due_today),
        )
        days != null && days in 1..3 -> Triple(
            semantic.warningContainer,
            semantic.onWarningContainer,
            stringResource(R.string.library_loan_days_left, days),
        )
        days != null && days > 3 -> Triple(
            semantic.infoContainer,
            semantic.onInfoContainer,
            stringResource(R.string.library_loan_days_left, days),
        )
        else -> return
    }
    LibraryStatusBadge(text = label, containerColor = bg, contentColor = fg)
}

@Composable
private fun LibraryHistoryCardItem(
    item: LibraryBorrowHistoryItem,
    position: GroupPosition,
    onClick: () -> Unit,
) {
    val uiStyle = LocalUiStyle.current
    val clickable = item.bookRefcode.isNotBlank()

    val body: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                if (uiStyle == UiStyle.MIUIX) {
                    MiuixText(
                        text = item.title,
                        style = MiuixTheme.textStyles.body1,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val sub = listOf(item.author, item.branchName)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                if (sub.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    LibrarySecondaryText(text = sub, maxLines = 1)
                }
                val dates = buildString {
                    if (item.borrowDate.isNotBlank()) {
                        append(stringResource(R.string.library_loan_borrow, item.borrowDate))
                    }
                    if (item.returnDate.isNotBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(stringResource(R.string.library_loan_return, item.returnDate))
                    }
                }
                if (dates.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    LibrarySecondaryText(text = dates, footnote = true)
                }
            }
            if (clickable) {
                Spacer(Modifier.width(8.dp))
                if (uiStyle == UiStyle.MIUIX) {
                    MiuixIcon(
                        imageVector = TabIcons.ChevronRight,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Icon(
                        imageVector = TabIcons.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }

    when (uiStyle) {
        UiStyle.MIUIX -> {
            if (clickable) {
                MiuixCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 8.dp),
                    showIndication = true,
                    onClick = onClick,
                ) {
                    body()
                }
            } else {
                MiuixCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 8.dp),
                ) {
                    body()
                }
            }
        }

        UiStyle.M3E -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(
                        bottom = if (position == GroupPosition.LAST || position == GroupPosition.ONLY) {
                            12.dp
                        } else {
                            KitM3EGroupMetrics.SegmentedGap
                        },
                    ),
            ) {
                StyleGroupItem(
                    position = position,
                    outerCorner = KitM3EGroupMetrics.DenseOuterCorner,
                    onClick = if (clickable) onClick else null,
                ) {
                    body()
                }
            }
        }
    }
}
