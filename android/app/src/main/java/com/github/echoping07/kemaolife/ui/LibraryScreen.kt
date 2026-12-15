package com.github.echoping07.kemaolife.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.LibraryBookDetail
import com.github.echoping07.kemaolife.data.LibraryBookSummary
import com.github.echoping07.kemaolife.data.LibraryBorrowHistoryItem
import com.github.echoping07.kemaolife.data.LibraryBranchOption
import com.github.echoping07.kemaolife.data.LibraryCoverLoader
import com.github.echoping07.kemaolife.data.LibraryHolding
import com.github.echoping07.kemaolife.data.LibraryLoan
import com.github.echoping07.kemaolife.data.LibraryShelf
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlin.math.abs
import kotlin.math.roundToInt

private val LibraryContentMaxWidth = 600.dp
private val LibraryExpandedTitleSize = 34.sp
private val LibraryExpandedTitleLineHeight = 42.sp
private val LibraryCollapsedTitleHeight = 52.dp
private val LibraryExpandedTitleGap = 12.dp
private val LibraryExpandedTitleHeight = 52.dp

internal data class LibrarySearchFieldOption(val id: String, val label: String)

internal val LIBRARY_SEARCH_FIELDS: List<LibrarySearchFieldOption> = listOf(
    LibrarySearchFieldOption("title", "正题名"),
    LibrarySearchFieldOption("any_title", "题名"),
    LibrarySearchFieldOption("author", "责任者"),
    LibrarySearchFieldOption("subject", "主题"),
    LibrarySearchFieldOption("isbn", "标准号 / ISBN"),
    LibrarySearchFieldOption("call_no", "索书号"),
    LibrarySearchFieldOption("class_no", "分类号"),
    LibrarySearchFieldOption("barcode", "条码号"),
)

private enum class LibraryPickerSheet { FIELD, BRANCH }

private fun libraryCollapseScrollPx(listState: LazyListState, collapseDistancePx: Int): Int =
    if (listState.firstVisibleItemIndex == 0) {
        listState.firstVisibleItemScrollOffset
    } else {
        collapseDistancePx
    }

/**
 * 「服务 → 图书馆」二级页（docs/android.md §5）：
 * - 直接分为「找书 / 借阅 / 书架」三段连体切换，不设「我的图书馆」二级包装；
 * - 「找书」公开实时查询（无需登录）；「借阅」「书架」走独立图书馆凭据 + `CacheOnly` 即时渲染 + 5 分钟节流同步；
 * - 封面通过纯 SDK [LibraryCoverLoader] 加载，首跳拦截 `fengmian/index.jpg` 并回落原生 MD3 默认封面。
 */
@Composable
internal fun LibraryScreen(
    state: AppState,
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onOpenLibrarySettings: () -> Unit,
) {
    LaunchedEffect(Unit) { viewModel.onEnterLibrary() }
    DisposableEffect(Unit) {
        onDispose { viewModel.onExitLibrary() }
    }

    var activePicker by remember { mutableStateOf<LibraryPickerSheet?>(null) }
    var renewConfirmLoan by remember { mutableStateOf<LibraryLoan?>(null) }
    var historyQuery by remember { mutableStateOf("") }
    var activeShelfId by remember { mutableStateOf<String?>(null) }
    var showCreateShelf by remember { mutableStateOf(false) }
    var editingShelf by remember { mutableStateOf<LibraryShelf?>(null) }
    var deletingShelf by remember { mutableStateOf<LibraryShelf?>(null) }
    var collectTargetBook by remember { mutableStateOf<LibraryBookDetail?>(null) }

    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val collapseDistancePx = with(density) { (LibraryExpandedTitleGap + LibraryExpandedTitleHeight).toPx().roundToInt() }
    val expandedTitleHeightPx = with(density) { LibraryExpandedTitleHeight.toPx() }
    val motionEnabled = animationsEnabled()
    val title = stringResource(R.string.service_library_title)
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.union(WindowInsets.ime).asPaddingValues().calculateBottomPadding()

    val missingLibraryCreds =
        state.credentials.libraryUser.isBlank() || state.credentials.libraryPassword.isBlank()
    val syncedAt = state.librarySyncedAt
    val searchLabel = stringResource(R.string.library_tab_search)
    val loansLabel = stringResource(R.string.library_tab_loans)
    val shelvesLabel = stringResource(R.string.library_tab_shelves)
    val sectionOptions = remember(searchLabel, loansLabel, shelvesLabel) {
        listOf(
            SegmentedOption(LibrarySection.SEARCH, searchLabel, TabIcons.Search),
            SegmentedOption(LibrarySection.LOANS, loansLabel, TabIcons.Bookmark),
            SegmentedOption(LibrarySection.SHELVES, shelvesLabel, TabIcons.Books),
        )
    }

    val loansReport = state.libraryLoans
    val shelvesReport = state.libraryShelves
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = PageHorizontalPadding,
                end = PageHorizontalPadding,
                top = statusBarTop + LibraryCollapsedTitleHeight,
                bottom = bottomInset + PageBottomPadding,
            ),
        ) {
            item(key = "header", contentType = "header") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(LibraryExpandedTitleGap))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = LibraryExpandedTitleSize,
                            lineHeight = LibraryExpandedTitleLineHeight,
                        ),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(LibraryExpandedTitleHeight)
                            .graphicsLayer {
                                val scrollPx = libraryCollapseScrollPx(listState, collapseDistancePx)
                                val progress = collapsingTitleProgress(scrollPx, collapseDistancePx)
                                translationY = if (motionEnabled) -expandedTitleHeightPx * progress else 0f
                                alpha = 1f - progress
                            },
                    )
                    Spacer(Modifier.height(14.dp))
                }
            }

            item(key = "section_switch", contentType = "section_switch") {
                LibraryCenteredBlock { blockModifier ->
                    ConnectedSegmentedGroup(
                        options = sectionOptions,
                        selected = state.librarySection,
                        onSelect = viewModel::selectLibrarySection,
                        height = 46.dp,
                        selectedWeight = 1.25f,
                        itemHorizontalPadding = 6.dp,
                        modifier = blockModifier.padding(bottom = 16.dp),
                    )
                }
            }

            when (state.librarySection) {
                LibrarySection.SEARCH -> {
                    item(key = "search_card", contentType = "search_card") {
                        LibraryCenteredBlock { blockModifier ->
                            LibrarySearchCard(
                                state = state,
                                onKeywordChange = viewModel::setLibrarySearchKeyword,
                                onSearch = { viewModel.searchLibrary(1) },
                                onPickField = { activePicker = LibraryPickerSheet.FIELD },
                                onPickBranch = { activePicker = LibraryPickerSheet.BRANCH },
                                onToggleAvailable = {
                                    viewModel.setLibrarySearchAvailableOnly(!state.librarySearchAvailableOnly)
                                },
                                modifier = blockModifier,
                            )
                        }
                    }

                    if (state.librarySearchLoading) {
                        item(key = "search_loading", contentType = "search_loading") {
                            LibraryCenteredBlock { blockModifier ->
                                Spacer(Modifier.height(16.dp))
                                LoadingBlock(modifier = blockModifier)
                            }
                        }
                    } else if (state.librarySearchError != null) {
                        item(key = "search_error", contentType = "search_error") {
                            LibraryCenteredBlock { blockModifier ->
                                Spacer(Modifier.height(14.dp))
                                LibraryMessageCard(
                                    text = state.librarySearchError,
                                    isError = true,
                                    modifier = blockModifier,
                                )
                            }
                        }
                    } else if (state.librarySearchResult != null) {
                        val result = state.librarySearchResult
                        if (result.items.isEmpty()) {
                            item(key = "search_empty", contentType = "search_empty") {
                                LibraryCenteredBlock { blockModifier ->
                                    Spacer(Modifier.height(14.dp))
                                    LibraryMessageCard(
                                        text = stringResource(R.string.library_search_empty),
                                        modifier = blockModifier,
                                    )
                                }
                            }
                        } else {
                            item(key = "search_pager_top", contentType = "search_pager") {
                                LibraryCenteredBlock { blockModifier ->
                                    Spacer(Modifier.height(14.dp))
                                    LibraryPagerRow(
                                        page = result.page,
                                        totalPages = result.totalPages,
                                        onPrev = { viewModel.searchLibrary((result.page - 1).coerceAtLeast(1)) },
                                        onNext = { viewModel.searchLibrary(result.page + 1) },
                                        modifier = blockModifier,
                                    )
                                    Spacer(Modifier.height(10.dp))
                                }
                            }
                            itemsIndexed(
                                items = result.items,
                                key = { idx, item -> "book_${item.refcode}_$idx" },
                                contentType = { _, _ -> "book_item" },
                            ) { index, book ->
                                LibraryCenteredBlock { blockModifier ->
                                    if (index > 0) GroupGap()
                                    LibraryBookResultRow(
                                        book = book,
                                        position = groupPositionFor(index, result.items.size),
                                        onClick = { viewModel.openLibraryBookDetail(book.refcode) },
                                        modifier = blockModifier,
                                    )
                                }
                            }
                            if (result.totalPages > 1) {
                                item(key = "search_pager_bottom", contentType = "search_pager") {
                                    LibraryCenteredBlock { blockModifier ->
                                        Spacer(Modifier.height(12.dp))
                                        LibraryPagerRow(
                                            page = result.page,
                                            totalPages = result.totalPages,
                                            onPrev = { viewModel.searchLibrary((result.page - 1).coerceAtLeast(1)) },
                                            onNext = { viewModel.searchLibrary(result.page + 1) },
                                            modifier = blockModifier,
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        if (state.libraryHotKeywords.isNotEmpty()) {
                            item(key = "hot_keywords", contentType = "hot_keywords") {
                                LibraryCenteredBlock { blockModifier ->
                                    Spacer(Modifier.height(16.dp))
                                    LibraryHotKeywordsSection(
                                        keywords = state.libraryHotKeywords.map { it.keyword },
                                        onSelect = { kw ->
                                            viewModel.setLibrarySearchKeyword(kw)
                                            viewModel.searchLibrary(1)
                                        },
                                        modifier = blockModifier,
                                    )
                                }
                            }
                        }
                        item(key = "search_idle", contentType = "search_idle") {
                            LibraryCenteredBlock { blockModifier ->
                                Spacer(Modifier.height(14.dp))
                                LibraryMessageCard(
                                    text = stringResource(R.string.library_search_idle_hint),
                                    modifier = blockModifier,
                                )
                            }
                        }
                    }
                }

                LibrarySection.LOANS -> {
                    when {
                        loansReport == null && (state.librarySyncing || state.libraryLoading) -> {
                            item(key = "loans_loading", contentType = "loading") {
                                LibraryCenteredBlock { blockModifier -> LoadingBlock(modifier = blockModifier) }
                            }
                        }

                        loansReport == null -> {
                            item(key = "loans_empty_guide", contentType = "empty_guide") {
                                LibraryCenteredBlock { blockModifier ->
                                    LibraryAuthGuideCard(
                                        missingCredentials = missingLibraryCreds,
                                        errorText = state.libraryError,
                                        onRefresh = viewModel::refreshLibrary,
                                        onOpenSettings = onOpenLibrarySettings,
                                        modifier = blockModifier,
                                    )
                                }
                            }
                        }

                        else -> {
                            item(key = "loans_hero", contentType = "loans_hero") {
                                LibraryCenteredBlock { blockModifier ->
                                    LibraryLoansSummaryCard(
                                        loanCount = loansReport.loanCount,
                                        historyCount = loansReport.historyCount,
                                        syncedAt = syncedAt,
                                        stale = state.libraryStale,
                                        modifier = blockModifier,
                                    )
                                }
                            }

                            item(key = "current_loans_header", contentType = "section_header") {
                                LibraryCenteredBlock { blockModifier ->
                                    LibrarySectionHeader(
                                        title = stringResource(R.string.library_loans_current_title),
                                        count = loansReport.loans.size,
                                        modifier = blockModifier.padding(top = 18.dp, bottom = 8.dp),
                                    )
                                }
                            }

                            if (loansReport.loans.isEmpty()) {
                                item(key = "current_loans_empty", contentType = "empty_text") {
                                    LibraryCenteredBlock { blockModifier ->
                                        LibraryMessageCard(
                                            text = stringResource(R.string.library_loans_empty),
                                            modifier = blockModifier,
                                        )
                                    }
                                }
                            } else {
                                itemsIndexed(
                                    items = loansReport.loans,
                                    key = { idx, loan -> "loan_${loan.barcode}_$idx" },
                                    contentType = { _, _ -> "loan_item" },
                                ) { index, loan ->
                                    LibraryCenteredBlock { blockModifier ->
                                        if (index > 0) GroupGap()
                                        LibraryLoanRow(
                                            loan = loan,
                                            acting = state.libraryActing,
                                            position = groupPositionFor(index, loansReport.loans.size),
                                            onOpenDetail = {
                                                if (loan.bookRefcode.isNotBlank()) {
                                                    viewModel.openLibraryBookDetail(loan.bookRefcode)
                                                }
                                            },
                                            onRenew = { renewConfirmLoan = loan },
                                            modifier = blockModifier,
                                        )
                                    }
                                }
                            }

                            item(key = "history_header", contentType = "section_header") {
                                LibraryCenteredBlock { blockModifier ->
                                    LibrarySectionHeader(
                                        title = stringResource(R.string.library_loans_history_title),
                                        count = filteredHistory.size,
                                        modifier = blockModifier.padding(top = 20.dp, bottom = 8.dp),
                                    )
                                    if (loansReport.history.isNotEmpty()) {
                                        OutlinedTextField(
                                            value = historyQuery,
                                            onValueChange = { historyQuery = it },
                                            placeholder = { Text(stringResource(R.string.library_history_filter_hint)) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = TabIcons.Search,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            },
                                            trailingIcon = {
                                                if (historyQuery.isNotEmpty()) {
                                                    IconButton(onClick = { historyQuery = "" }) {
                                                        Icon(
                                                            imageVector = TabIcons.Clear,
                                                            contentDescription = "清空",
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                    }
                                                }
                                            },
                                            singleLine = true,
                                            shape = RoundedCornerShape(PageCorners.Field),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                            ),
                                            modifier = blockModifier.padding(bottom = 10.dp),
                                        )
                                    }
                                }
                            }

                            if (filteredHistory.isEmpty()) {
                                item(key = "history_empty", contentType = "empty_text") {
                                    LibraryCenteredBlock { blockModifier ->
                                        LibraryMessageCard(
                                            text = stringResource(R.string.library_history_empty),
                                            modifier = blockModifier,
                                        )
                                    }
                                }
                            } else {
                                itemsIndexed(
                                    items = filteredHistory,
                                    key = { idx, item -> "hist_${item.barcode}_${item.borrowDate}_$idx" },
                                    contentType = { _, _ -> "history_item" },
                                ) { index, item ->
                                    LibraryCenteredBlock { blockModifier ->
                                        if (index > 0) GroupGap()
                                        LibraryHistoryRow(
                                            item = item,
                                            position = groupPositionFor(index, filteredHistory.size),
                                            onClick = {
                                                if (item.bookRefcode.isNotBlank()) {
                                                    viewModel.openLibraryBookDetail(item.bookRefcode)
                                                }
                                            },
                                            modifier = blockModifier,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                LibrarySection.SHELVES -> {
                    when {
                        shelvesReport == null && (state.librarySyncing || state.libraryLoading) -> {
                            item(key = "shelves_loading", contentType = "loading") {
                                LibraryCenteredBlock { blockModifier -> LoadingBlock(modifier = blockModifier) }
                            }
                        }

                        shelvesReport == null -> {
                            item(key = "shelves_empty_guide", contentType = "empty_guide") {
                                LibraryCenteredBlock { blockModifier ->
                                    LibraryAuthGuideCard(
                                        missingCredentials = missingLibraryCreds,
                                        errorText = state.libraryError,
                                        onRefresh = viewModel::refreshLibrary,
                                        onOpenSettings = onOpenLibrarySettings,
                                        modifier = blockModifier,
                                    )
                                }
                            }
                        }

                        else -> {
                            item(key = "shelves_toolbar", contentType = "shelves_toolbar") {
                                LibraryCenteredBlock { blockModifier ->
                                    Row(
                                        modifier = blockModifier.padding(bottom = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        LibrarySyncPill(syncedAt = syncedAt, stale = state.libraryStale)
                                        Button(
                                            onClick = { showCreateShelf = true },
                                            enabled = !state.libraryActing,
                                            shape = CircleShape,
                                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                        ) {
                                            Icon(
                                                imageVector = TabIcons.Plus,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(stringResource(R.string.library_shelves_create))
                                        }
                                    }
                                }
                            }

                            if (shelvesReport.shelves.isEmpty()) {
                                item(key = "shelves_empty", contentType = "empty_text") {
                                    LibraryCenteredBlock { blockModifier ->
                                        LibraryMessageCard(
                                            text = stringResource(R.string.library_shelves_empty),
                                            modifier = blockModifier,
                                        )
                                    }
                                }
                            } else {
                                itemsIndexed(
                                    items = shelvesReport.shelves,
                                    key = { idx, sh -> "shelf_${sh.id}_$idx" },
                                    contentType = { _, _ -> "shelf_item" },
                                ) { index, shelf ->
                                    LibraryCenteredBlock { blockModifier ->
                                        if (index > 0) GroupGap()
                                        LibraryShelfRow(
                                            shelf = shelf,
                                            acting = state.libraryActing,
                                            position = groupPositionFor(index, shelvesReport.shelves.size),
                                            onOpen = { activeShelfId = shelf.id },
                                            onEdit = { editingShelf = shelf },
                                            onDelete = { deletingShelf = shelf },
                                            modifier = blockModifier,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 固定顶部折叠标题栏（与 ClassroomScreen / TenSkillsScreen 同构）。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .statusBarsPadding()
                .height(LibraryCollapsedTitleHeight)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                Icon(
                    imageVector = TabIcons.ArrowLeft,
                    contentDescription = stringResource(R.string.action_back),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
                    .graphicsLayer {
                        val scrollPx = libraryCollapseScrollPx(listState, collapseDistancePx)
                        alpha = collapsingTitleProgress(scrollPx, collapseDistancePx)
                    },
            )
            if (state.librarySection != LibrarySection.SEARCH) {
                RefreshAction(
                    loading = state.librarySyncing || state.libraryLoading,
                    result = viewModel.libraryFeedback.result,
                    onClick = viewModel::refreshLibrary,
                    modifier = Modifier.size(44.dp),
                )
            }
        }
    }

    // 检索字段 / 馆藏地选择器底部弹层。
    when (activePicker) {
        LibraryPickerSheet.FIELD -> {
            LibraryOptionPickerSheet(
                title = stringResource(R.string.library_pick_field),
                options = LIBRARY_SEARCH_FIELDS.map { it.id to it.label },
                selectedId = state.librarySearchField,
                onDismiss = { activePicker = null },
                onSelect = { id ->
                    viewModel.setLibrarySearchField(id)
                    activePicker = null
                },
            )
        }

        LibraryPickerSheet.BRANCH -> {
            val allLabel = stringResource(R.string.library_all_branches)
            val options = remember(state.libraryBranches, allLabel) {
                listOf("" to allLabel) + state.libraryBranches.map { it.id to it.name }
            }
            LibraryOptionPickerSheet(
                title = stringResource(R.string.library_pick_branch),
                options = options,
                selectedId = state.librarySearchBranchId,
                onDismiss = { activePicker = null },
                onSelect = { id ->
                    viewModel.setLibrarySearchBranchId(id)
                    activePicker = null
                },
            )
        }

        null -> Unit
    }

    // 书目详情与复本底部面板。
    if (state.libraryBookDetailOpen) {
        LibraryBookDetailSheet(
            detail = state.libraryBookDetail,
            loading = state.libraryBookDetailLoading,
            error = state.libraryBookDetailError,
            onDismiss = viewModel::closeLibraryBookDetail,
            onCollect = { detail ->
                if (missingLibraryCreds) {
                    viewModel.closeLibraryBookDetail()
                    onOpenLibrarySettings()
                } else {
                    collectTargetBook = detail
                }
            },
        )
    }

    // 收藏到书架选择器。
    collectTargetBook?.let { book ->
        val shelves = state.libraryShelves?.shelves.orEmpty()
        LibraryCollectShelfSheet(
            bookTitle = book.title,
            shelves = shelves,
            acting = state.libraryActing,
            onDismiss = { collectTargetBook = null },
            onSelectShelf = { shelfId ->
                viewModel.addBookToLibraryShelf(shelfId, book.refcode) {
                    collectTargetBook = null
                }
            },
            onCreateShelf = {
                collectTargetBook = null
                showCreateShelf = true
            },
        )
    }

    // 续借确认弹层。
    renewConfirmLoan?.let { loan ->
        LibraryConfirmSheet(
            title = stringResource(R.string.library_loan_renew_confirm_title),
            body = stringResource(R.string.library_loan_renew_confirm_body, loan.title),
            confirmLabel = stringResource(R.string.library_loan_renew),
            destructive = false,
            onDismiss = { renewConfirmLoan = null },
            onConfirm = {
                val code = loan.renewRefcode
                renewConfirmLoan = null
                viewModel.renewLibraryLoan(code)
            },
        )
    }

    // 查看书架内书目底部面板。
    activeShelfId?.let { sid ->
        val shelf = shelvesReport?.shelves?.firstOrNull { it.id == sid }
        if (shelf == null) {
            activeShelfId = null
        } else {
            LibraryShelfItemsSheet(
                shelf = shelf,
                acting = state.libraryActing,
                onDismiss = { activeShelfId = null },
                onOpenBook = { refcode ->
                    activeShelfId = null
                    viewModel.openLibraryBookDetail(refcode)
                },
                onRemoveItem = { itemId ->
                    viewModel.removeBookFromLibraryShelf(shelf.id, itemId)
                },
            )
        }
    }

    // 新建书架。
    if (showCreateShelf) {
        LibraryShelfEditorSheet(
            title = stringResource(R.string.library_shelves_create),
            initialName = "",
            initialRemark = "",
            acting = state.libraryActing,
            onDismiss = { showCreateShelf = false },
            onSubmit = { name, remark ->
                viewModel.createLibraryShelf(name, remark) {
                    showCreateShelf = false
                }
            },
        )
    }

    // 编辑书架。
    editingShelf?.let { shelf ->
        LibraryShelfEditorSheet(
            title = stringResource(R.string.library_shelves_edit),
            initialName = shelf.name,
            initialRemark = shelf.remark,
            acting = state.libraryActing,
            onDismiss = { editingShelf = null },
            onSubmit = { name, remark ->
                viewModel.updateLibraryShelf(shelf.id, name, remark) {
                    editingShelf = null
                }
            },
        )
    }

    // 删除书架确认。
    deletingShelf?.let { shelf ->
        LibraryConfirmSheet(
            title = stringResource(R.string.library_shelves_delete),
            body = stringResource(R.string.library_shelves_delete_confirm, shelf.name),
            confirmLabel = stringResource(R.string.library_action_delete),
            destructive = true,
            onDismiss = { deletingShelf = null },
            onConfirm = {
                val sid = shelf.id
                deletingShelf = null
                viewModel.deleteLibraryShelf(sid)
            },
        )
    }
}

@Composable
private fun LibraryCenteredBlock(content: @Composable (Modifier) -> Unit) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        content(Modifier.fillMaxWidth().widthIn(max = LibraryContentMaxWidth))
    }
}

@Composable
private fun LibraryBookCover(
    isbn: String,
    title: String,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    var bitmap by remember(isbn) { mutableStateOf<ImageBitmap?>(LibraryCoverLoader.peekCached(isbn)) }
    LaunchedEffect(isbn) {
        if (isbn.isNotBlank() && bitmap == null) {
            bitmap = LibraryCoverLoader.loadCover(isbn)
        }
    }
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .size(width = width, height = height)
            .clip(shape)
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            // 原生 MD3 默认封面：柔和容器底 + 书脊线条 + 书本图标。
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(5.dp)
                    .height(height)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
            )
            Icon(
                imageVector = TabIcons.Book,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.65f),
                modifier = Modifier.size((width.value * 0.42f).dp),
            )
        }
    }
}

@Composable
private fun LibrarySearchCard(
    state: AppState,
    onKeywordChange: (String) -> Unit,
    onSearch: () -> Unit,
    onPickField: () -> Unit,
    onPickBranch: () -> Unit,
    onToggleAvailable: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val fieldLabel = LIBRARY_SEARCH_FIELDS.firstOrNull { it.id == state.librarySearchField }?.label ?: "正题名"
    val branchLabel = state.libraryBranches.firstOrNull { it.id == state.librarySearchBranchId }?.name
        ?: stringResource(R.string.library_all_branches)

    GroupSurface(position = GroupPosition.ONLY, modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp)) {
            OutlinedTextField(
                value = state.librarySearchKeyword,
                onValueChange = onKeywordChange,
                placeholder = { Text(stringResource(R.string.library_search_placeholder)) },
                leadingIcon = {
                    Icon(
                        imageVector = TabIcons.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                },
                trailingIcon = {
                    if (state.librarySearchKeyword.isNotEmpty()) {
                        IconButton(onClick = { onKeywordChange("") }) {
                            Icon(
                                imageVector = TabIcons.Clear,
                                contentDescription = "清空",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    keyboard?.hide()
                    onSearch()
                }),
                shape = RoundedCornerShape(PageCorners.Field),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LibraryFilterChipPill(
                    label = fieldLabel,
                    selected = state.librarySearchField != "title",
                    onClick = onPickField,
                    modifier = Modifier.weight(1f),
                )
                LibraryFilterChipPill(
                    label = branchLabel,
                    selected = state.librarySearchBranchId.isNotBlank(),
                    onClick = onPickBranch,
                    modifier = Modifier.weight(1.25f),
                )
                LibraryFilterChipPill(
                    label = stringResource(R.string.library_filter_available),
                    selected = state.librarySearchAvailableOnly,
                    onClick = onToggleAvailable,
                )
            }

            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    keyboard?.hide()
                    onSearch()
                },
                enabled = state.librarySearchKeyword.isNotBlank() && !state.librarySearchLoading,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
            ) {
                Icon(
                    imageVector = TabIcons.Search,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.library_search_action),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun LibraryFilterChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "libChipBg",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "libChipFg",
    )
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = bg,
        modifier = modifier.height(36.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryHotKeywordsSection(
    keywords: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.library_hot_keywords),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            keywords.take(16).forEach { kw ->
                Surface(
                    onClick = { onSelect(kw) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Text(
                        text = kw,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryBookResultRow(
    book: LibraryBookSummary,
    position: GroupPosition,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GroupSurface(position = position, onClick = onClick, modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            LibraryBookCover(
                isbn = book.isbn,
                title = book.title,
                width = 56.dp,
                height = 78.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = listOf(book.author, book.publisher, book.pubYear)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                if (meta.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val hasAvail = book.availableCopies > 0
                    Surface(
                        shape = CircleShape,
                        color = if (hasAvail) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.library_copies_badge, book.availableCopies, book.totalCopies),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (hasAvail) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                    if (book.callNo.isNotBlank()) {
                        Text(
                            text = book.callNo,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryPagerRow(
    page: Int,
    totalPages: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalButton(
            onClick = onPrev,
            enabled = page > 1,
            shape = CircleShape,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Icon(TabIcons.ChevronLeft, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.library_page_prev))
        }
        Text(
            text = stringResource(R.string.library_page_indicator, page, totalPages.coerceAtLeast(1)),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FilledTonalButton(
            onClick = onNext,
            enabled = page < totalPages,
            shape = CircleShape,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Text(stringResource(R.string.library_page_next))
            Spacer(Modifier.width(4.dp))
            Icon(TabIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun LibraryLoansSummaryCard(
    loanCount: Int,
    historyCount: Int,
    syncedAt: String,
    stale: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(PageCorners.Card),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.library_tab_loans),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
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
                    shape = RoundedCornerShape(PageCorners.Nested),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Text(
                            text = "$loanCount",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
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
                    shape = RoundedCornerShape(PageCorners.Nested),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Text(
                            text = "$historyCount",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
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
        }
    }
}

@Composable
private fun LibrarySyncPill(syncedAt: String, stale: Boolean) {
    if (syncedAt.isBlank()) return
    val text = if (stale) {
        stringResource(R.string.data_stale_short, shortStamp(syncedAt))
    } else {
        stringResource(R.string.data_synced_at, shortStamp(syncedAt))
    }
    Surface(
        shape = CircleShape,
        color = if (stale) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (stale) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun LibrarySectionHeader(title: String, count: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun LibraryLoanRow(
    loan: LibraryLoan,
    acting: Boolean,
    position: GroupPosition,
    onOpenDetail: () -> Unit,
    onRenew: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GroupSurface(
        position = position,
        onClick = if (loan.bookRefcode.isNotBlank()) onOpenDetail else null,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = loan.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (loan.author.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = loan.author,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                LoanDueBadge(loan)
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${stringResource(R.string.library_loan_due, loan.dueDate)} · ${stringResource(R.string.library_loan_renew_count, loan.renewCount)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (loan.barcode.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.library_holding_barcode, loan.barcode),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        )
                    }
                }
                if (loan.renewable) {
                    FilledTonalButton(
                        onClick = onRenew,
                        enabled = !acting,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.library_loan_renew),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LoanDueBadge(loan: LibraryLoan) {
    val days = loan.daysRemaining
    val (bg, fg, label) = when {
        loan.overdue -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            if (days != null && days < 0) {
                stringResource(R.string.library_loan_overdue, abs(days))
            } else {
                stringResource(R.string.library_loan_overdue_plain)
            },
        )
        days == 0 -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            stringResource(R.string.library_loan_due_today),
        )
        days != null && days > 0 -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            stringResource(R.string.library_loan_days_left, days),
        )
        else -> return
    }
    Surface(shape = CircleShape, color = bg) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun LibraryHistoryRow(
    item: LibraryBorrowHistoryItem,
    position: GroupPosition,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GroupSurface(
        position = position,
        onClick = if (item.bookRefcode.isNotBlank()) onClick else null,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = listOf(item.author, item.branchName).filter { it.isNotBlank() }.joinToString(" · ")
            if (sub.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(4.dp))
            val dates = buildString {
                if (item.borrowDate.isNotBlank()) append(stringResource(R.string.library_loan_borrow, item.borrowDate))
                if (item.returnDate.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(stringResource(R.string.library_loan_return, item.returnDate))
                }
            }
            if (dates.isNotBlank()) {
                Text(
                    text = dates,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LibraryShelfRow(
    shelf: LibraryShelf,
    acting: Boolean,
    position: GroupPosition,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GroupSurface(position = position, onClick = onOpen, modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = TabIcons.Books,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = shelf.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.library_shelves_book_count, shelf.bookCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                val meta = listOf(shelf.remark, shelf.createdAt).filter { it.isNotBlank() }.joinToString(" · ")
                if (meta.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onEdit, enabled = !acting) {
                Icon(
                    imageVector = TabIcons.Pencil,
                    contentDescription = stringResource(R.string.library_shelves_edit),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                )
            }
            IconButton(onClick = onDelete, enabled = !acting) {
                Icon(
                    imageVector = TabIcons.Trash,
                    contentDescription = stringResource(R.string.library_shelves_delete),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

@Composable
private fun LibraryAuthGuideCard(
    missingCredentials: Boolean,
    errorText: String?,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GroupSurface(position = GroupPosition.ONLY, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = TabIcons.Book,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = when {
                    missingCredentials -> stringResource(R.string.library_missing_credentials)
                    !errorText.isNullOrBlank() -> errorText
                    else -> stringResource(R.string.library_empty_cache)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            if (missingCredentials) {
                Button(onClick = onOpenSettings, shape = CircleShape) {
                    Text(stringResource(R.string.library_go_settings))
                }
            } else {
                FilledTonalButton(onClick = onRefresh, shape = CircleShape) {
                    Text(stringResource(R.string.action_refresh))
                }
            }
        }
    }
}

@Composable
private fun LibraryMessageCard(
    text: String,
    isError: Boolean = false,
    modifier: Modifier = Modifier,
) {
    GroupSurface(position = GroupPosition.ONLY, modifier = modifier) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryOptionPickerSheet(
    title: String,
    options: List<Pair<String, String>>,
    selectedId: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    ExpressiveModalBottomSheet(onDismissRequest = onDismiss) {
        ExpressiveSheetHeader(title = title)
        Spacer(Modifier.height(14.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = screenHeight * 0.56f)
                .verticalScroll(rememberScrollState()),
        ) {
            options.forEachIndexed { index, (id, label) ->
                if (index > 0) GroupGap()
                val isSelected = id == selectedId
                ExpressiveSheetGroupSurface(
                    position = groupPositionFor(index, options.size),
                    containerColor = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    onClick = { onSelect(id) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.weight(1f),
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = TabIcons.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryBookDetailSheet(
    detail: LibraryBookDetail?,
    loading: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onCollect: (LibraryBookDetail) -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    ExpressiveModalBottomSheet(onDismissRequest = onDismiss) {
        ExpressiveSheetHeader(title = stringResource(R.string.library_detail_title))
        Spacer(Modifier.height(14.dp))

        when {
            loading -> {
                LoadingBlock(modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(20.dp))
            }

            error != null -> {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
                Spacer(Modifier.height(16.dp))
            }

            detail != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = screenHeight * 0.66f)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                    ) {
                        LibraryBookCover(
                            isbn = detail.isbn,
                            title = detail.title,
                            width = 76.dp,
                            height = 108.dp,
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = detail.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            if (detail.author.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = detail.author,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            val pub = listOf(detail.publisher, detail.pubYear).filter { it.isNotBlank() }.joinToString(" · ")
                            if (pub.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = pub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (detail.docType.isNotBlank()) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                    ) {
                                        Text(
                                            text = detail.docType,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (detail.availableCopies > 0) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    },
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.library_copies_badge,
                                            detail.availableCopies,
                                            detail.totalCopies,
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (detail.availableCopies > 0) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { onCollect(detail) },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                    ) {
                        Icon(TabIcons.Bookmark, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.library_detail_collect),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    val metaFields = listOf(
                        stringResource(R.string.library_detail_call_no) to detail.callNo,
                        stringResource(R.string.library_detail_isbn) to detail.isbn,
                        stringResource(R.string.library_detail_class_no) to detail.classNo,
                        stringResource(R.string.library_detail_subject) to detail.subject,
                        stringResource(R.string.library_detail_price) to detail.price,
                        stringResource(R.string.library_detail_physical) to detail.physicalDesc,
                        stringResource(R.string.library_detail_summary) to detail.summary,
                    ).filter { it.second.isNotBlank() }

                    if (metaFields.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        metaFields.forEachIndexed { idx, (label, value) ->
                            if (idx > 0) GroupGap()
                            ExpressiveSheetGroupSurface(
                                position = groupPositionFor(idx, metaFields.size),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = value,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = stringResource(
                            R.string.library_detail_holdings,
                            detail.availableCopies,
                            detail.totalCopies,
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    if (detail.holdings.isEmpty()) {
                        Text(
                            text = stringResource(R.string.library_detail_no_holdings),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        detail.holdings.forEachIndexed { idx, h ->
                            if (idx > 0) GroupGap()
                            HoldingSheetRow(
                                holding = h,
                                position = groupPositionFor(idx, detail.holdings.size),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun HoldingSheetRow(holding: LibraryHolding, position: GroupPosition) {
    ExpressiveSheetGroupSurface(
        position = position,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = holding.branchName.ifBlank { "—" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                val info = buildList {
                    if (holding.callNo.isNotBlank()) add(holding.callNo)
                    if (holding.barcode.isNotBlank()) add(stringResource(R.string.library_holding_barcode, holding.barcode))
                    if (holding.shelfNo.isNotBlank()) add(stringResource(R.string.library_holding_shelf, holding.shelfNo))
                }.joinToString(" · ")
                if (info.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = info,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val statusLine = listOf(holding.state, holding.circulation).filter { it.isNotBlank() }.joinToString(" / ")
                if (statusLine.isNotBlank()) {
                    Text(
                        text = statusLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = CircleShape,
                color = if (holding.available) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
            ) {
                Text(
                    text = stringResource(
                        if (holding.available) R.string.library_holding_available else R.string.library_holding_unavailable,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (holding.available) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryCollectShelfSheet(
    bookTitle: String,
    shelves: List<LibraryShelf>,
    acting: Boolean,
    onDismiss: () -> Unit,
    onSelectShelf: (String) -> Unit,
    onCreateShelf: () -> Unit,
) {
    ExpressiveModalBottomSheet(onDismissRequest = onDismiss) {
        ExpressiveSheetHeader(
            title = stringResource(R.string.library_shelves_pick_title),
            subtitle = stringResource(R.string.library_shelves_pick_subtitle, bookTitle),
        )
        Spacer(Modifier.height(14.dp))
        if (shelves.isEmpty()) {
            Text(
                text = stringResource(R.string.library_shelves_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onCreateShelf,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(ExpressiveSheetButtonHeight),
            ) {
                Text(stringResource(R.string.library_shelves_create))
            }
        } else {
            shelves.forEachIndexed { idx, shelf ->
                if (idx > 0) GroupGap()
                ExpressiveSheetGroupSurface(
                    position = groupPositionFor(idx, shelves.size),
                    onClick = if (!acting) ({ onSelectShelf(shelf.id) }) else null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = shelf.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = stringResource(R.string.library_shelves_book_count, shelf.bookCount),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryShelfItemsSheet(
    shelf: LibraryShelf,
    acting: Boolean,
    onDismiss: () -> Unit,
    onOpenBook: (String) -> Unit,
    onRemoveItem: (String) -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    ExpressiveModalBottomSheet(onDismissRequest = onDismiss) {
        ExpressiveSheetHeader(
            title = shelf.name,
            subtitle = listOf(shelf.remark, stringResource(R.string.library_shelves_book_count, shelf.items.size))
                .filter { it.isNotBlank() }
                .joinToString(" · "),
        )
        Spacer(Modifier.height(14.dp))
        if (shelf.items.isEmpty()) {
            Text(
                text = stringResource(R.string.library_shelves_items_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = screenHeight * 0.56f)
                    .verticalScroll(rememberScrollState()),
            ) {
                shelf.items.forEachIndexed { idx, item ->
                    if (idx > 0) GroupGap()
                    ExpressiveSheetGroupSurface(
                        position = groupPositionFor(idx, shelf.items.size),
                        onClick = if (item.bookRefcode.isNotBlank()) ({ onOpenBook(item.bookRefcode) }) else null,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val sub = listOf(item.author, item.publisher, item.callNo)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · ")
                                if (sub.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            FilledTonalButton(
                                onClick = { onRemoveItem(item.itemId) },
                                enabled = !acting,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.library_shelves_remove_book),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryShelfEditorSheet(
    title: String,
    initialName: String,
    initialRemark: String,
    acting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (name: String, remark: String) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var remark by remember(initialRemark) { mutableStateOf(initialRemark) }

    ExpressiveModalBottomSheet(onDismissRequest = onDismiss) {
        ExpressiveSheetHeader(title = title)
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.library_shelves_name_label)) },
            singleLine = true,
            shape = RoundedCornerShape(PageCorners.Field),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = remark,
            onValueChange = { remark = it },
            label = { Text(stringResource(R.string.library_shelves_remark_label)) },
            singleLine = true,
            shape = RoundedCornerShape(PageCorners.Field),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !acting,
                shape = CircleShape,
                modifier = Modifier.weight(1f).height(ExpressiveSheetButtonHeight),
            ) {
                Text(stringResource(android.R.string.cancel))
            }
            Button(
                onClick = { onSubmit(name, remark) },
                enabled = name.isNotBlank() && !acting,
                shape = CircleShape,
                modifier = Modifier.weight(1.3f).height(ExpressiveSheetButtonHeight),
            ) {
                Text(stringResource(R.string.library_action_confirm), fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryConfirmSheet(
    title: String,
    body: String,
    confirmLabel: String,
    destructive: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    ExpressiveModalBottomSheet(onDismissRequest = onDismiss) {
        ExpressiveSheetHeader(title = title, subtitle = body)
        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier.weight(1f).height(ExpressiveSheetButtonHeight),
            ) {
                Text(stringResource(android.R.string.cancel))
            }
            Button(
                onClick = onConfirm,
                shape = CircleShape,
                colors = if (destructive) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
                modifier = Modifier.weight(1.3f).height(ExpressiveSheetButtonHeight),
            ) {
                Text(confirmLabel, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}
