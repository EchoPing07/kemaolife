package com.github.echoping07.kemaolife.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExpandedFullScreenSearchBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold as M3Scaffold
import androidx.compose.material3.SearchBar as M3SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.LibraryBookSummary
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.ui.kit.BlurredBar
import com.github.echoping07.kemaolife.ui.kit.KitM3EGroupMetrics
import com.github.echoping07.kemaolife.ui.kit.KitMaxContentWidth
import com.github.echoping07.kemaolife.ui.kit.StyleBottomSheet
import com.github.echoping07.kemaolife.ui.kit.StyleButton
import com.github.echoping07.kemaolife.ui.kit.StyleButtonVariant
import com.github.echoping07.kemaolife.ui.kit.StyleGroupItem
import com.github.echoping07.kemaolife.ui.kit.StyleLoadingIndicator
import com.github.echoping07.kemaolife.ui.kit.StyleSectionHeader
import com.github.echoping07.kemaolife.ui.kit.recordKitBackdrop
import com.github.echoping07.kemaolife.ui.kit.rememberKitBackdrop
import com.github.echoping07.kemaolife.ui.kit.styleVerticalScrollBar
import com.github.echoping07.kemaolife.ui.theme.LocalAppSemanticColors
import com.github.echoping07.kemaolife.ui.theme.LocalMiuixBlurActive
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.InputField as MiuixInputField
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.SearchBar as MiuixSearchBar
import top.yukonga.miuix.kmp.basic.SearchClearButton
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.TopAppBar as MiuixTopAppBar
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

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

private enum class LibrarySearchPicker { FIELD, BRANCH }

/**
 * 「服务 → 馆藏找书」独立二级页（docs/安卓移动端ui重构.md §6.4）：
 * - 公开实时查询，不触发 `library.sync`、不检查图书馆凭据；
 * - Miuix 侧使用普通 `SearchBar + InputField`（禁用 `GlassSearchOverlay`）+ 超椭圆书目卡；
 * - MD3E 侧使用官方 slot + state `SearchBar` + `FilterChip` + `SuggestionChip` + Connected 分页条；
 * - 系统返回分层消费：展开搜索框/软键盘 → 页内筛选/详情弹层 → 弹出二级页路由。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LibrarySearchScreen(
    state: AppState,
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onOpenLibrarySettings: () -> Unit,
) {
    LaunchedEffect(Unit) { viewModel.selectLibrarySection(LibrarySection.SEARCH) }
    DisposableEffect(Unit) {
        onDispose { viewModel.onExitLibrary() }
    }

    val uiStyle = LocalUiStyle.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val layoutDirection = LocalLayoutDirection.current

    var activePicker by remember { mutableStateOf<LibrarySearchPicker?>(null) }
    var retainedPicker by remember { mutableStateOf<LibrarySearchPicker?>(null) }
    var detailHostActive by remember { mutableStateOf(false) }
    var miuixSearchExpanded by rememberSaveable { mutableStateOf(false) }

    if (activePicker != null) {
        retainedPicker = activePicker
    }

    val openPicker: (LibrarySearchPicker) -> Unit = { picker ->
        keyboard?.hide()
        miuixSearchExpanded = false
        if (state.libraryBookDetailOpen) {
            viewModel.closeLibraryBookDetail()
        }
        activePicker = picker
    }

    val openBookDetail: (String) -> Unit = { refcode ->
        keyboard?.hide()
        activePicker = null
        viewModel.openLibraryBookDetail(refcode)
    }

    val fieldLabel = LIBRARY_SEARCH_FIELDS.firstOrNull { it.id == state.librarySearchField }?.label ?: "正题名"
    val allBranchesLabel = stringResource(R.string.library_all_branches)
    val branchLabel = state.libraryBranches.firstOrNull { it.id == state.librarySearchBranchId }?.name ?: allBranchesLabel
    val title = "馆藏找书"

    when (uiStyle) {
        UiStyle.MIUIX -> {
            // 系统返回分层消费：搜索展开态优先于二级页出栈（弹层打开时由 OverlayBottomSheet 自身消费返回）。
            BackHandler(enabled = miuixSearchExpanded && activePicker == null && !detailHostActive) {
                keyboard?.hide()
                miuixSearchExpanded = false
            }

            val blurActive = LocalMiuixBlurActive.current
            val surfaceColor = MiuixTheme.colorScheme.surface
            val pageBackdrop = rememberKitBackdrop(enabled = blurActive, backgroundColor = surfaceColor)
            val useBlur = blurActive && pageBackdrop != null
            val scrollBehavior = MiuixScrollBehavior()

            MiuixScaffold(
                modifier = Modifier.fillMaxSize(),
                topBar = {
                    BlurredBar(
                        backdrop = pageBackdrop,
                        blurActive = useBlur,
                        containerColor = surfaceColor,
                        blurAlpha = 0.8f,
                    ) {
                        MiuixTopAppBar(
                            title = title,
                            color = if (useBlur) Color.Transparent else surfaceColor,
                            scrollBehavior = scrollBehavior,
                            navigationIcon = {
                                MiuixIconButton(
                                    onClick = onBack,
                                    modifier = Modifier.padding(start = 12.dp),
                                ) {
                                    MiuixIcon(
                                        imageVector = TabIcons.ArrowLeft,
                                        contentDescription = stringResource(R.string.action_back),
                                        tint = MiuixTheme.colorScheme.onBackground,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            },
                        )
                    }
                },
            ) { innerPadding ->
                val listContentPadding = remember(innerPadding, layoutDirection) {
                    PaddingValues(
                        start = innerPadding.calculateStartPadding(layoutDirection),
                        top = innerPadding.calculateTopPadding(),
                        end = innerPadding.calculateEndPadding(layoutDirection),
                        bottom = innerPadding.calculateBottomPadding() + 24.dp,
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .recordKitBackdrop(pageBackdrop)
                        .background(surfaceColor),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = KitMaxContentWidth)
                            .styleVerticalScrollBar(scrollState = listState, trackPadding = listContentPadding)
                            .scrollEndHaptic()
                            .overScrollVertical(
                                onOffsetChanged = { scrollBehavior.state.overscrollOffset = it },
                            )
                            .nestedScroll(scrollBehavior.nestedScrollConnection)
                            .consumeWindowInsets(innerPadding),
                        contentPadding = listContentPadding,
                        overscrollEffect = null,
                    ) {
                        item(key = "miuix_search_bar", contentType = "search_bar") {
                            MiuixLibrarySearchBarSection(
                                query = state.librarySearchKeyword,
                                expanded = miuixSearchExpanded,
                                hotKeywords = state.libraryHotKeywords.map { it.keyword },
                                loading = state.librarySearchLoading,
                                onQueryChange = viewModel::setLibrarySearchKeyword,
                                onExpandedChange = { miuixSearchExpanded = it },
                                onSearch = {
                                    keyboard?.hide()
                                    miuixSearchExpanded = false
                                    viewModel.searchLibrary(1)
                                },
                                onSelectHotKeyword = { kw ->
                                    keyboard?.hide()
                                    viewModel.setLibrarySearchKeyword(kw)
                                    miuixSearchExpanded = false
                                    viewModel.searchLibrary(1)
                                },
                            )
                        }

                        item(key = "miuix_filters", contentType = "filters") {
                            MiuixLibraryFilterBar(
                                fieldLabel = fieldLabel,
                                fieldActive = state.librarySearchField != "title",
                                branchLabel = branchLabel,
                                branchActive = state.librarySearchBranchId.isNotBlank(),
                                availableOnly = state.librarySearchAvailableOnly,
                                onPickField = { openPicker(LibrarySearchPicker.FIELD) },
                                onPickBranch = { openPicker(LibrarySearchPicker.BRANCH) },
                                onToggleAvailable = {
                                    viewModel.setLibrarySearchAvailableOnly(!state.librarySearchAvailableOnly)
                                },
                            )
                        }

                        librarySearchBodyItems(
                            state = state,
                            onSelectHotKeyword = { kw ->
                                keyboard?.hide()
                                viewModel.setLibrarySearchKeyword(kw)
                                miuixSearchExpanded = false
                                viewModel.searchLibrary(1)
                            },
                            onOpenBook = openBookDetail,
                            onPageChange = { targetPage ->
                                viewModel.searchLibrary(targetPage)
                                scope.launch { listState.animateScrollToItem(0) }
                            },
                        )
                    }
                }

                // 页内筛选与详情弹层均置于 MiuixScaffold 内部，复用当前页面宿主。
                LibrarySearchPickerSheet(
                    picker = activePicker,
                    retainedPicker = retainedPicker,
                    state = state,
                    onDismiss = { activePicker = null },
                    onDismissFinished = {
                        if (activePicker == null) retainedPicker = null
                    },
                    onSelectField = { id ->
                        viewModel.setLibrarySearchField(id)
                        activePicker = null
                    },
                    onSelectBranch = { id ->
                        viewModel.setLibrarySearchBranchId(id)
                        activePicker = null
                    },
                )

                LibraryBookDetailHost(
                    state = state,
                    viewModel = viewModel,
                    onOpenLibrarySettings = onOpenLibrarySettings,
                    externalOverlayActive = activePicker != null,
                    onOverlayActiveChange = { detailHostActive = it },
                )
            }
        }

        UiStyle.M3E -> {
            val searchBarState = rememberSearchBarState()
            val textFieldState = rememberTextFieldState(initialText = state.librarySearchKeyword)
            val isM3SearchExpanded =
                searchBarState.targetValue == SearchBarValue.Expanded ||
                    searchBarState.currentValue == SearchBarValue.Expanded

            // 双向同步 ViewModel 关键词与官方 state-based TextFieldState。
            LaunchedEffect(textFieldState) {
                snapshotFlow { textFieldState.text.toString() }
                    .distinctUntilChanged()
                    .collect { current ->
                        if (current != state.librarySearchKeyword) {
                            viewModel.setLibrarySearchKeyword(current)
                        }
                    }
            }
            LaunchedEffect(state.librarySearchKeyword) {
                if (textFieldState.text.toString() != state.librarySearchKeyword) {
                    textFieldState.edit {
                        replace(0, length, state.librarySearchKeyword)
                        selection = TextRange(state.librarySearchKeyword.length)
                    }
                }
            }

            BackHandler(enabled = isM3SearchExpanded && activePicker == null && !detailHostActive) {
                keyboard?.hide()
                scope.launch { searchBarState.animateToCollapsed() }
            }

            val submitM3Search: (String) -> Unit = { raw ->
                val kw = raw.trim()
                keyboard?.hide()
                viewModel.setLibrarySearchKeyword(kw)
                scope.launch { searchBarState.animateToCollapsed() }
                viewModel.searchLibrary(1)
            }

            val inputField = @Composable {
                SearchBarDefaults.InputField(
                    textFieldState = textFieldState,
                    searchBarState = searchBarState,
                    onSearch = submitM3Search,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.library_search_placeholder),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = {
                        if (isM3SearchExpanded) {
                            IconButton(
                                onClick = {
                                    keyboard?.hide()
                                    scope.launch { searchBarState.animateToCollapsed() }
                                },
                            ) {
                                Icon(
                                    imageVector = TabIcons.ArrowLeft,
                                    contentDescription = stringResource(R.string.action_back),
                                )
                            }
                        } else {
                            Icon(
                                imageVector = TabIcons.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                    trailingIcon = {
                        if (textFieldState.text.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    textFieldState.edit { replace(0, length, "") }
                                    viewModel.setLibrarySearchKeyword("")
                                },
                            ) {
                                Icon(
                                    imageVector = TabIcons.Clear,
                                    contentDescription = "清空",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    },
                )
            }

            val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

            M3Scaffold(
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                containerColor = MaterialTheme.colorScheme.surface,
                topBar = {
                    LargeFlexibleTopAppBar(
                        title = {
                            Text(
                                text = title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = onBack) {
                                Icon(
                                    imageVector = TabIcons.ArrowLeft,
                                    contentDescription = stringResource(R.string.action_back),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        scrollBehavior = scrollBehavior,
                    )
                },
            ) { innerPadding ->
                val listContentPadding = remember(innerPadding, layoutDirection) {
                    PaddingValues(
                        start = innerPadding.calculateStartPadding(layoutDirection),
                        top = innerPadding.calculateTopPadding(),
                        end = innerPadding.calculateEndPadding(layoutDirection),
                        bottom = innerPadding.calculateBottomPadding() + 24.dp,
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = KitMaxContentWidth)
                            .styleVerticalScrollBar(scrollState = listState, trackPadding = listContentPadding)
                            .consumeWindowInsets(innerPadding),
                        contentPadding = listContentPadding,
                    ) {
                        item(key = "m3_search_bar", contentType = "search_bar") {
                            M3SearchBar(
                                state = searchBarState,
                                inputField = inputField,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }

                        item(key = "m3_filters", contentType = "filters") {
                            M3LibraryFilterBar(
                                fieldLabel = fieldLabel,
                                fieldActive = state.librarySearchField != "title",
                                branchLabel = branchLabel,
                                branchActive = state.librarySearchBranchId.isNotBlank(),
                                availableOnly = state.librarySearchAvailableOnly,
                                onPickField = { openPicker(LibrarySearchPicker.FIELD) },
                                onPickBranch = { openPicker(LibrarySearchPicker.BRANCH) },
                                onToggleAvailable = {
                                    viewModel.setLibrarySearchAvailableOnly(!state.librarySearchAvailableOnly)
                                },
                            )
                        }

                        librarySearchBodyItems(
                            state = state,
                            onSelectHotKeyword = { kw ->
                                submitM3Search(kw)
                            },
                            onOpenBook = openBookDetail,
                            onPageChange = { targetPage ->
                                viewModel.searchLibrary(targetPage)
                                scope.launch { listState.animateScrollToItem(0) }
                            },
                        )
                    }
                }
            }

            ExpandedFullScreenSearchBar(
                state = searchBarState,
                inputField = inputField,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    if (textFieldState.text.toString().isNotBlank()) {
                        StyleButton(
                            text = "${stringResource(R.string.library_search_action)}「${textFieldState.text}」",
                            onClick = { submitM3Search(textFieldState.text.toString()) },
                            variant = StyleButtonVariant.PRIMARY,
                            icon = TabIcons.Search,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(16.dp))
                    }
                    if (state.libraryHotKeywords.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.library_hot_keywords),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        M3HotKeywordsFlow(
                            keywords = state.libraryHotKeywords.map { it.keyword },
                            onSelect = submitM3Search,
                        )
                    }
                }
            }

            LibrarySearchPickerSheet(
                picker = activePicker,
                retainedPicker = retainedPicker,
                state = state,
                onDismiss = { activePicker = null },
                onDismissFinished = {
                    if (activePicker == null) retainedPicker = null
                },
                onSelectField = { id ->
                    viewModel.setLibrarySearchField(id)
                    activePicker = null
                },
                onSelectBranch = { id ->
                    viewModel.setLibrarySearchBranchId(id)
                    activePicker = null
                },
            )

            LibraryBookDetailHost(
                state = state,
                viewModel = viewModel,
                onOpenLibrarySettings = onOpenLibrarySettings,
                externalOverlayActive = activePicker != null,
                onOverlayActiveChange = { detailHostActive = it },
            )
        }
    }
}

private fun LazyListScope.librarySearchBodyItems(
    state: AppState,
    onSelectHotKeyword: (String) -> Unit,
    onOpenBook: (String) -> Unit,
    onPageChange: (Int) -> Unit,
) {
    when {
        state.librarySearchLoading -> {
            item(key = "search_loading", contentType = "loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    StyleLoadingIndicator(size = 34.dp)
                }
            }
        }

        state.librarySearchError != null -> {
            item(key = "search_error", contentType = "error") {
                Spacer(Modifier.height(8.dp))
                LibraryMessageCard(
                    text = state.librarySearchError,
                    isError = true,
                )
            }
        }

        state.librarySearchResult != null -> {
            val result = state.librarySearchResult
            if (result.items.isEmpty()) {
                item(key = "search_empty", contentType = "empty") {
                    Spacer(Modifier.height(8.dp))
                    LibraryMessageCard(text = stringResource(R.string.library_search_empty))
                }
            } else {
                item(key = "search_count_header", contentType = "section_header") {
                    val pageHint = stringResource(
                        R.string.library_page_indicator,
                        result.page,
                        result.totalPages.coerceAtLeast(1),
                    )
                    StyleSectionHeader(title = "检索结果 · $pageHint")
                }

                itemsIndexed(
                    items = result.items,
                    key = { idx, item -> "book_${item.refcode}_$idx" },
                    contentType = { _, _ -> "book_item" },
                ) { index, book ->
                    LibraryBookResultCard(
                        book = book,
                        position = groupPositionFor(index, result.items.size),
                        onClick = { onOpenBook(book.refcode) },
                    )
                }

                if (result.totalPages > 1) {
                    item(key = "search_pager_bottom", contentType = "pager") {
                        LibraryPaginationBar(
                            page = result.page,
                            totalPages = result.totalPages,
                            onPrev = { onPageChange((result.page - 1).coerceAtLeast(1)) },
                            onNext = { onPageChange(result.page + 1) },
                        )
                    }
                }
            }
        }

        else -> {
            if (state.libraryHotKeywords.isNotEmpty()) {
                item(key = "hot_keywords", contentType = "hot_keywords") {
                    LibraryHotKeywordsBlock(
                        keywords = state.libraryHotKeywords.map { it.keyword },
                        onSelect = onSelectHotKeyword,
                    )
                }
            }
            item(key = "search_idle", contentType = "idle") {
                Spacer(Modifier.height(8.dp))
                LibraryMessageCard(text = stringResource(R.string.library_search_idle_hint))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MiuixLibrarySearchBarSection(
    query: String,
    expanded: Boolean,
    hotKeywords: List<String>,
    loading: Boolean,
    onQueryChange: (String) -> Unit,
    onExpandedChange: (Boolean) -> Unit,
    onSearch: () -> Unit,
    onSelectHotKeyword: (String) -> Unit,
) {
    MiuixSearchBar(
        inputField = {
            MiuixInputField(
                query = query,
                onQueryChange = onQueryChange,
                onSearch = { onSearch() },
                expanded = expanded,
                onExpandedChange = onExpandedChange,
                label = stringResource(R.string.library_search_placeholder),
                leadingIcon = {
                    MiuixIcon(
                        imageVector = TabIcons.Search,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                        modifier = Modifier
                            .padding(start = 16.dp, end = 8.dp)
                            .size(18.dp),
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        SearchClearButton(
                            onClick = { onQueryChange("") },
                            contentDescription = "清空",
                        )
                    }
                },
            )
        },
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        outsideEndAction = {
            MiuixText(
                text = if (query.isNotBlank()) stringResource(R.string.library_search_action) else stringResource(android.R.string.cancel),
                style = MiuixTheme.textStyles.main,
                color = MiuixTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(start = 12.dp)
                    .clickable {
                        if (query.isNotBlank()) {
                            onSearch()
                        } else {
                            onExpandedChange(false)
                        }
                    },
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 6.dp),
        ) {
            if (query.isNotBlank()) {
                StyleButton(
                    text = "${stringResource(R.string.library_search_action)}「$query」",
                    onClick = onSearch,
                    variant = StyleButtonVariant.PRIMARY,
                    loading = loading,
                    icon = TabIcons.Search,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
            }
            if (hotKeywords.isNotEmpty()) {
                SmallTitle(
                    text = stringResource(R.string.library_hot_keywords),
                    insideMargin = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    hotKeywords.take(12).forEach { kw ->
                        MiuixCapsuleChip(
                            label = kw,
                            selected = false,
                            onClick = { onSelectHotKeyword(kw) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiuixLibraryFilterBar(
    fieldLabel: String,
    fieldActive: Boolean,
    branchLabel: String,
    branchActive: Boolean,
    availableOnly: Boolean,
    onPickField: () -> Unit,
    onPickBranch: () -> Unit,
    onToggleAvailable: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiuixCapsuleChip(
            label = fieldLabel,
            selected = fieldActive,
            showDropdown = true,
            onClick = onPickField,
        )
        MiuixCapsuleChip(
            label = branchLabel,
            selected = branchActive,
            showDropdown = true,
            onClick = onPickBranch,
        )
        MiuixCapsuleChip(
            label = stringResource(R.string.library_filter_available),
            selected = availableOnly,
            showCheck = availableOnly,
            onClick = onToggleAvailable,
        )
    }
}

@Composable
private fun MiuixCapsuleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    showDropdown: Boolean = false,
    showCheck: Boolean = false,
) {
    val bg = if (selected) {
        MiuixTheme.colorScheme.tertiaryContainer
    } else {
        MiuixTheme.colorScheme.surfaceContainer
    }
    val fg = if (selected) {
        MiuixTheme.colorScheme.onTertiaryContainer
    } else {
        MiuixTheme.colorScheme.onBackground
    }
    Row(
        modifier = Modifier
            .height(36.dp)
            .squircleBackground(color = bg, cornerRadius = 18.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (showCheck) {
            MiuixIcon(
                imageVector = TabIcons.Check,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp),
            )
        }
        MiuixText(
            text = label,
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (showDropdown) {
            MiuixIcon(
                imageVector = TabIcons.ChevronDown,
                contentDescription = null,
                tint = fg.copy(alpha = 0.72f),
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun M3LibraryFilterBar(
    fieldLabel: String,
    fieldActive: Boolean,
    branchLabel: String,
    branchActive: Boolean,
    availableOnly: Boolean,
    onPickField: () -> Unit,
    onPickBranch: () -> Unit,
    onToggleAvailable: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(
            selected = fieldActive,
            onClick = onPickField,
            label = { Text(fieldLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = {
                Icon(
                    imageVector = TabIcons.ChevronDown,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            },
        )
        FilterChip(
            selected = branchActive,
            onClick = onPickBranch,
            label = { Text(branchLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = {
                Icon(
                    imageVector = TabIcons.ChevronDown,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            },
        )
        FilterChip(
            selected = availableOnly,
            onClick = onToggleAvailable,
            label = { Text(stringResource(R.string.library_filter_available), maxLines = 1) },
            leadingIcon = if (availableOnly) {
                {
                    Icon(
                        imageVector = TabIcons.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
            } else {
                null
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryHotKeywordsBlock(
    keywords: List<String>,
    onSelect: (String) -> Unit,
) {
    StyleSectionHeader(title = stringResource(R.string.library_hot_keywords))
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                keywords.take(16).forEach { kw ->
                    MiuixCapsuleChip(
                        label = kw,
                        selected = false,
                        onClick = { onSelect(kw) },
                    )
                }
            }
        }
        UiStyle.M3E -> {
            M3HotKeywordsFlow(
                keywords = keywords,
                onSelect = onSelect,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun M3HotKeywordsFlow(
    keywords: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        keywords.take(16).forEach { kw ->
            SuggestionChip(
                onClick = { onSelect(kw) },
                label = { Text(kw, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryBookResultCard(
    book: LibraryBookSummary,
    position: GroupPosition,
    onClick: () -> Unit,
) {
    val uiStyle = LocalUiStyle.current
    val semantic = LocalAppSemanticColors.current

    val rowContent: @Composable () -> Unit = {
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
                if (uiStyle == UiStyle.MIUIX) {
                    MiuixText(
                        text = book.title,
                        style = MiuixTheme.textStyles.headline2,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = book.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val meta = listOf(book.author, book.publisher, book.pubYear)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                if (meta.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    LibrarySecondaryText(text = meta, maxLines = 2)
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    val hasAvail = book.availableCopies > 0
                    LibraryStatusBadge(
                        text = stringResource(R.string.library_copies_badge, book.availableCopies, book.totalCopies),
                        containerColor = if (hasAvail) semantic.successContainer else semantic.neutralContainer,
                        contentColor = if (hasAvail) semantic.onSuccessContainer else semantic.onNeutralContainer,
                    )
                    if (book.docType.isNotBlank()) {
                        LibraryStatusBadge(
                            text = book.docType,
                            containerColor = if (uiStyle == UiStyle.MIUIX) {
                                MiuixTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                            contentColor = if (uiStyle == UiStyle.MIUIX) {
                                MiuixTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                        )
                    }
                    if (book.callNo.isNotBlank()) {
                        LibrarySecondaryText(
                            text = book.callNo,
                            footnote = true,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    when (uiStyle) {
        UiStyle.MIUIX -> {
            MiuixCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 10.dp),
                showIndication = true,
                onClick = onClick,
            ) {
                rowContent()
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
                    onClick = onClick,
                ) {
                    rowContent()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun LibraryPaginationBar(
    page: Int,
    totalPages: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    val safeTotal = totalPages.coerceAtLeast(1)
    val indicator = stringResource(R.string.library_page_indicator, page, safeTotal)

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiuixTextButton(
                    text = stringResource(R.string.library_page_prev),
                    onClick = onPrev,
                    enabled = page > 1,
                    colors = MiuixButtonDefaults.textButtonColors(),
                    modifier = Modifier.weight(1f),
                )
                MiuixText(
                    text = indicator,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                MiuixTextButton(
                    text = stringResource(R.string.library_page_next),
                    onClick = onNext,
                    enabled = page < safeTotal,
                    colors = MiuixButtonDefaults.textButtonColors(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        UiStyle.M3E -> {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                FilledTonalToggleButton(
                    checked = false,
                    onCheckedChange = { onPrev() },
                    enabled = page > 1,
                    shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(TabIcons.ChevronLeft, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.library_page_prev), maxLines = 1)
                }
                FilledTonalToggleButton(
                    checked = true,
                    onCheckedChange = {},
                    enabled = false,
                    shapes = ButtonGroupDefaults.connectedMiddleButtonShapes(),
                    modifier = Modifier.weight(1.1f),
                ) {
                    Text(
                        text = indicator,
                        style = MaterialTheme.typography.labelLargeEmphasized,
                        maxLines = 1,
                    )
                }
                FilledTonalToggleButton(
                    checked = false,
                    onCheckedChange = { onNext() },
                    enabled = page < safeTotal,
                    shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.library_page_next), maxLines = 1)
                    Spacer(Modifier.width(4.dp))
                    Icon(TabIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun LibrarySearchPickerSheet(
    picker: LibrarySearchPicker?,
    retainedPicker: LibrarySearchPicker?,
    state: AppState,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit,
    onSelectField: (String) -> Unit,
    onSelectBranch: (String) -> Unit,
) {
    val active = picker ?: retainedPicker
    val uiStyle = LocalUiStyle.current
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val allBranchesLabel = stringResource(R.string.library_all_branches)

    val title = when (active) {
        LibrarySearchPicker.FIELD -> stringResource(R.string.library_pick_field)
        LibrarySearchPicker.BRANCH -> stringResource(R.string.library_pick_branch)
        null -> null
    }
    val options = when (active) {
        LibrarySearchPicker.FIELD -> LIBRARY_SEARCH_FIELDS.map { it.id to it.label }
        LibrarySearchPicker.BRANCH -> listOf("" to allBranchesLabel) + state.libraryBranches.map { it.id to it.name }
        null -> emptyList()
    }
    val selectedId = when (active) {
        LibrarySearchPicker.FIELD -> state.librarySearchField
        LibrarySearchPicker.BRANCH -> state.librarySearchBranchId
        null -> ""
    }

    StyleBottomSheet(
        show = picker != null,
        onDismissRequest = onDismiss,
        onDismissFinished = onDismissFinished,
        title = title,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = screenHeight * 0.56f),
            verticalArrangement = Arrangement.spacedBy(
                if (uiStyle == UiStyle.MIUIX) 8.dp else KitM3EGroupMetrics.SegmentedGap,
            ),
        ) {
            itemsIndexed(
                items = options,
                key = { idx, (id, _) -> "opt_${active?.name}_${id}_$idx" },
            ) { idx, (id, label) ->
                val isSelected = id == selectedId
                val onPick = {
                    when (active) {
                        LibrarySearchPicker.FIELD -> onSelectField(id)
                        LibrarySearchPicker.BRANCH -> onSelectBranch(id)
                        null -> Unit
                    }
                }
                when (uiStyle) {
                    UiStyle.MIUIX -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .squircleBackground(
                                    color = if (isSelected) {
                                        MiuixTheme.colorScheme.tertiaryContainer
                                    } else {
                                        MiuixTheme.colorScheme.surfaceContainer
                                    },
                                    cornerRadius = 14.dp,
                                )
                                .clickable(onClick = onPick)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MiuixText(
                                text = label,
                                style = MiuixTheme.textStyles.body1,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) {
                                    MiuixTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MiuixTheme.colorScheme.onBackground
                                },
                                modifier = Modifier.weight(1f),
                            )
                            if (isSelected) {
                                MiuixIcon(
                                    imageVector = TabIcons.Check,
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                    UiStyle.M3E -> {
                        StyleGroupItem(
                            position = groupPositionFor(idx, options.size),
                            containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            outerCorner = KitM3EGroupMetrics.DenseOuterCorner,
                            onClick = onPick,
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
            }
        }
    }
}
