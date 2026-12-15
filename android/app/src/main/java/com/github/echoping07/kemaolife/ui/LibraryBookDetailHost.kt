package com.github.echoping07.kemaolife.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.LibraryBookDetail
import com.github.echoping07.kemaolife.data.LibraryCoverLoader
import com.github.echoping07.kemaolife.data.LibraryHolding
import com.github.echoping07.kemaolife.data.LibraryShelf
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.ui.kit.BlurredBar
import com.github.echoping07.kemaolife.ui.kit.KitM3EGroupMetrics
import com.github.echoping07.kemaolife.ui.kit.KitMaxContentWidth
import com.github.echoping07.kemaolife.ui.kit.StyleBottomSheet
import com.github.echoping07.kemaolife.ui.kit.StyleButton
import com.github.echoping07.kemaolife.ui.kit.StyleButtonVariant
import com.github.echoping07.kemaolife.ui.kit.StyleGroupItem
import com.github.echoping07.kemaolife.ui.kit.StyleLazyScaffold
import com.github.echoping07.kemaolife.ui.kit.StyleLoadingIndicator
import com.github.echoping07.kemaolife.ui.kit.recordKitBackdrop
import com.github.echoping07.kemaolife.ui.kit.rememberKitBackdrop
import com.github.echoping07.kemaolife.ui.kit.styleVerticalScrollBar
import com.github.echoping07.kemaolife.ui.theme.LocalAppSemanticColors
import com.github.echoping07.kemaolife.ui.theme.LocalMiuixBlurActive
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.basic.TopAppBar as MiuixTopAppBar
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

private enum class LibraryDetailHostOverlay {
    NONE,
    DETAIL,
    COLLECT,
    CREATE_SHELF,
}

/**
 * 图书馆三页共用的「书目详情 → 选架收藏 → 新建书架」单活弹层宿主：
 * - 所有 Miuix `OverlayBottomSheet` 常驻组合树，单活互斥且由 `StyleBottomSheet` 内置 `OverlaySessionGuard` 守卫退场清理；
 * - 详情页底部「收藏到书架」固定吸底不随简介滚动消失，补全 `views`、`personalAuthor` 与复本 `magazineNo`；
 * - 仅点击「收藏到书架」且未配图书馆凭据时引导至 `SettingsPage.LIBRARY`，不污染公开找书流程。
 */
@Composable
internal fun LibraryBookDetailHost(
    state: AppState,
    viewModel: AppViewModel,
    onOpenLibrarySettings: () -> Unit,
    externalOverlayActive: Boolean = false,
    onOverlayActiveChange: (Boolean) -> Unit = {},
) {
    val missingLibraryCreds =
        state.credentials.libraryUser.isBlank() || state.credentials.libraryPassword.isBlank()

    var collectTargetBook by remember { mutableStateOf<LibraryBookDetail?>(null) }
    var retainedCollectBook by remember { mutableStateOf<LibraryBookDetail?>(null) }
    var showCreateShelf by remember { mutableStateOf(false) }
    var pendingCollectAfterCreate by remember { mutableStateOf<LibraryBookDetail?>(null) }
    var retainedDetail by remember { mutableStateOf<LibraryBookDetail?>(null) }
    var retainedDetailError by remember { mutableStateOf<String?>(null) }
    var createSessionKey by remember { mutableLongStateOf(0L) }

    if (state.libraryBookDetail != null) {
        retainedDetail = state.libraryBookDetail
    }
    if (state.libraryBookDetailError != null) {
        retainedDetailError = state.libraryBookDetailError
    } else if (state.libraryBookDetail != null || state.libraryBookDetailLoading) {
        retainedDetailError = null
    }
    if (collectTargetBook != null) {
        retainedCollectBook = collectTargetBook
    }

    val activeOverlay = when {
        externalOverlayActive -> LibraryDetailHostOverlay.NONE
        showCreateShelf -> LibraryDetailHostOverlay.CREATE_SHELF
        collectTargetBook != null -> LibraryDetailHostOverlay.COLLECT
        state.libraryBookDetailOpen -> LibraryDetailHostOverlay.DETAIL
        else -> LibraryDetailHostOverlay.NONE
    }

    LaunchedEffect(activeOverlay) {
        onOverlayActiveChange(activeOverlay != LibraryDetailHostOverlay.NONE)
    }

    // 1. 书目详情与复本弹层（常驻组合树）
    LibraryBookDetailSheet(
        show = activeOverlay == LibraryDetailHostOverlay.DETAIL,
        detail = state.libraryBookDetail ?: retainedDetail,
        loading = state.libraryBookDetailLoading,
        error = state.libraryBookDetailError ?: retainedDetailError,
        onDismiss = viewModel::closeLibraryBookDetail,
        onDismissFinished = {
            if (!state.libraryBookDetailOpen) {
                retainedDetail = null
                retainedDetailError = null
            }
        },
        onCollect = { detail ->
            if (missingLibraryCreds) {
                viewModel.closeLibraryBookDetail()
                onOpenLibrarySettings()
            } else {
                viewModel.closeLibraryBookDetail()
                collectTargetBook = detail
            }
        },
    )

    // 2. 收藏到书架选择弹层（常驻组合树）
    val shelves = state.libraryShelves?.shelves.orEmpty()
    LibraryCollectShelfSheet(
        show = activeOverlay == LibraryDetailHostOverlay.COLLECT,
        book = collectTargetBook ?: retainedCollectBook,
        shelves = shelves,
        acting = state.libraryActing,
        onDismiss = { collectTargetBook = null },
        onDismissFinished = {
            if (collectTargetBook == null) {
                retainedCollectBook = null
            }
        },
        onSelectShelf = { shelfId ->
            val target = collectTargetBook ?: return@LibraryCollectShelfSheet
            viewModel.addBookToLibraryShelf(shelfId, target.refcode) {
                collectTargetBook = null
            }
        },
        onCreateShelf = {
            pendingCollectAfterCreate = collectTargetBook
            collectTargetBook = null
            createSessionKey += 1L
            showCreateShelf = true
        },
    )

    // 3. 新建书架弹层（常驻组合树 + 独立草稿 + FocusRequester + 内联错误校验）
    LibraryShelfEditorSheet(
        show = activeOverlay == LibraryDetailHostOverlay.CREATE_SHELF,
        sessionKey = createSessionKey,
        title = stringResource(R.string.library_shelves_create),
        initialName = "",
        initialRemark = "",
        acting = state.libraryActing,
        onDismiss = {
            showCreateShelf = false
            pendingCollectAfterCreate = null
        },
        onSubmit = { name, remark ->
            viewModel.createLibraryShelf(name, remark) {
                showCreateShelf = false
                val pending = pendingCollectAfterCreate
                pendingCollectAfterCreate = null
                if (pending != null) {
                    collectTargetBook = pending
                }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryBookDetailSheet(
    show: Boolean,
    detail: LibraryBookDetail?,
    loading: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit,
    onCollect: (LibraryBookDetail) -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val uiStyle = LocalUiStyle.current
    val semantic = LocalAppSemanticColors.current

    StyleBottomSheet(
        show = show,
        onDismissRequest = onDismiss,
        onDismissFinished = onDismissFinished,
        title = stringResource(R.string.library_detail_title),
    ) {
        when {
            loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    StyleLoadingIndicator(size = 32.dp)
                }
            }

            error != null -> {
                val errColor = if (uiStyle == UiStyle.MIUIX) {
                    MiuixTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.error
                }
                Text(
                    text = error,
                    style = if (uiStyle == UiStyle.MIUIX) MiuixTheme.textStyles.body2 else MaterialTheme.typography.bodyMedium,
                    color = errColor,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }

            detail != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = screenHeight * 0.78f),
                ) {
                    // 可滚动正文区域，保证底部操作栏固定吸底不随长简介滚动消失。
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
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
                                if (uiStyle == UiStyle.MIUIX) {
                                    MiuixText(
                                        text = detail.title,
                                        style = MiuixTheme.textStyles.headline1,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.onBackground,
                                    )
                                } else {
                                    Text(
                                        text = detail.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                if (detail.author.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    LibrarySecondaryText(text = detail.author)
                                }
                                if (detail.personalAuthor.isNotBlank() && detail.personalAuthor != detail.author) {
                                    Spacer(Modifier.height(2.dp))
                                    LibrarySecondaryText(text = "个人责任者：${detail.personalAuthor}")
                                }
                                val pub = listOf(detail.publisher, detail.pubYear)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · ")
                                if (pub.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    LibrarySecondaryText(text = pub)
                                }
                                Spacer(Modifier.height(8.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (detail.docType.isNotBlank()) {
                                        LibraryStatusBadge(
                                            text = detail.docType,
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
                                    val hasAvail = detail.availableCopies > 0
                                    LibraryStatusBadge(
                                        text = stringResource(
                                            R.string.library_copies_badge,
                                            detail.availableCopies,
                                            detail.totalCopies,
                                        ),
                                        containerColor = if (hasAvail) semantic.successContainer else semantic.neutralContainer,
                                        contentColor = if (hasAvail) semantic.onSuccessContainer else semantic.onNeutralContainer,
                                    )
                                    if (detail.views > 0) {
                                        LibraryStatusBadge(
                                            text = "浏览 ${detail.views}",
                                            containerColor = semantic.neutralContainer,
                                            contentColor = semantic.onNeutralContainer,
                                        )
                                    }
                                }
                            }
                        }

                        val metaFields = buildList {
                            if (detail.callNo.isNotBlank()) add(stringResource(R.string.library_detail_call_no) to detail.callNo)
                            if (detail.isbn.isNotBlank()) add(stringResource(R.string.library_detail_isbn) to detail.isbn)
                            if (detail.personalAuthor.isNotBlank()) add("个人责任者" to detail.personalAuthor)
                            if (detail.classNo.isNotBlank()) add(stringResource(R.string.library_detail_class_no) to detail.classNo)
                            if (detail.subject.isNotBlank()) add(stringResource(R.string.library_detail_subject) to detail.subject)
                            if (detail.price.isNotBlank()) add(stringResource(R.string.library_detail_price) to detail.price)
                            if (detail.physicalDesc.isNotBlank()) add(stringResource(R.string.library_detail_physical) to detail.physicalDesc)
                            if (detail.views > 0) add("浏览次数" to "${detail.views}")
                            if (detail.summary.isNotBlank()) add(stringResource(R.string.library_detail_summary) to detail.summary)
                        }

                        if (metaFields.isNotEmpty()) {
                            Spacer(Modifier.height(14.dp))
                            LibraryDetailMetaGroup(fields = metaFields)
                        }

                        Spacer(Modifier.height(16.dp))
                        val holdingsTitle = stringResource(
                            R.string.library_detail_holdings,
                            detail.availableCopies,
                            detail.totalCopies,
                        )
                        if (uiStyle == UiStyle.MIUIX) {
                            SmallTitle(
                                text = holdingsTitle,
                                insideMargin = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                            )
                        } else {
                            Text(
                                text = holdingsTitle,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        }

                        if (detail.holdings.isEmpty()) {
                            LibrarySecondaryText(
                                text = stringResource(R.string.library_detail_no_holdings),
                                modifier = Modifier.padding(vertical = 6.dp),
                            )
                        } else {
                            LibraryDetailHoldingsGroup(holdings = detail.holdings)
                        }
                        Spacer(Modifier.height(12.dp))
                    }

                    // 固定吸底操作栏：不随长简介滚动消失。
                    if (uiStyle == UiStyle.MIUIX) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.5.dp)
                                .background(MiuixTheme.colorScheme.dividerLine),
                        )
                    } else {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    Spacer(Modifier.height(12.dp))
                    StyleButton(
                        text = stringResource(R.string.library_detail_collect),
                        onClick = { onCollect(detail) },
                        variant = StyleButtonVariant.PRIMARY,
                        mediumSize = true,
                        icon = TabIcons.Bookmark,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryDetailMetaGroup(fields: List<Pair<String, String>>) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            MiuixCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    fields.forEachIndexed { idx, (label, value) ->
                        if (idx > 0) {
                            Spacer(Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(0.5.dp)
                                    .background(MiuixTheme.colorScheme.dividerLine),
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        MiuixText(
                            text = label,
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Spacer(Modifier.height(2.dp))
                        MiuixText(
                            text = value,
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onBackground,
                        )
                    }
                }
            }
        }
        UiStyle.M3E -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(KitM3EGroupMetrics.SegmentedGap),
            ) {
                fields.forEachIndexed { idx, (label, value) ->
                    StyleGroupItem(
                        position = groupPositionFor(idx, fields.size),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        outerCorner = KitM3EGroupMetrics.DenseOuterCorner,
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
        }
    }
}

@Composable
private fun LibraryDetailHoldingsGroup(holdings: List<LibraryHolding>) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            MiuixCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    holdings.forEachIndexed { idx, h ->
                        if (idx > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .height(0.5.dp)
                                    .background(MiuixTheme.colorScheme.dividerLine),
                            )
                        }
                        HoldingRowContent(holding = h)
                    }
                }
            }
        }
        UiStyle.M3E -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(KitM3EGroupMetrics.SegmentedGap),
            ) {
                holdings.forEachIndexed { idx, h ->
                    StyleGroupItem(
                        position = groupPositionFor(idx, holdings.size),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        outerCorner = KitM3EGroupMetrics.DenseOuterCorner,
                    ) {
                        HoldingRowContent(holding = h)
                    }
                }
            }
        }
    }
}

@Composable
private fun HoldingRowContent(holding: LibraryHolding) {
    val uiStyle = LocalUiStyle.current
    val semantic = LocalAppSemanticColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (uiStyle == UiStyle.MIUIX) {
                MiuixText(
                    text = holding.branchName.ifBlank { "—" },
                    style = MiuixTheme.textStyles.headline2,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onBackground,
                )
            } else {
                Text(
                    text = holding.branchName.ifBlank { "—" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            val info = buildList {
                if (holding.callNo.isNotBlank()) add(holding.callNo)
                if (holding.barcode.isNotBlank()) add(stringResource(R.string.library_holding_barcode, holding.barcode))
                if (holding.shelfNo.isNotBlank()) add(stringResource(R.string.library_holding_shelf, holding.shelfNo))
                if (holding.magazineNo.isNotBlank()) add("卷期 ${holding.magazineNo}")
            }.joinToString(" · ")
            if (info.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                LibrarySecondaryText(text = info)
            }
            val statusLine = listOf(holding.state, holding.circulation)
                .filter { it.isNotBlank() }
                .joinToString(" / ")
            if (statusLine.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                LibrarySecondaryText(text = statusLine, footnote = true)
            }
        }
        Spacer(Modifier.width(8.dp))
        LibraryStatusBadge(
            text = stringResource(
                if (holding.available) R.string.library_holding_available else R.string.library_holding_unavailable,
            ),
            containerColor = if (holding.available) semantic.successContainer else semantic.neutralContainer,
            contentColor = if (holding.available) semantic.onSuccessContainer else semantic.onNeutralContainer,
        )
    }
}

@Composable
private fun LibraryCollectShelfSheet(
    show: Boolean,
    book: LibraryBookDetail?,
    shelves: List<LibraryShelf>,
    acting: Boolean,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit,
    onSelectShelf: (String) -> Unit,
    onCreateShelf: () -> Unit,
) {
    val uiStyle = LocalUiStyle.current
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp

    StyleBottomSheet(
        show = show,
        onDismissRequest = onDismiss,
        onDismissFinished = onDismissFinished,
        title = stringResource(R.string.library_shelves_pick_title),
    ) {
        val bookTitle = book?.title.orEmpty()
        if (bookTitle.isNotBlank()) {
            LibrarySecondaryText(
                text = stringResource(R.string.library_shelves_pick_subtitle, bookTitle),
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
        if (shelves.isEmpty()) {
            LibrarySecondaryText(
                text = stringResource(R.string.library_shelves_empty),
                modifier = Modifier.padding(vertical = 8.dp),
            )
            Spacer(Modifier.height(12.dp))
            StyleButton(
                text = stringResource(R.string.library_shelves_create),
                onClick = onCreateShelf,
                variant = StyleButtonVariant.PRIMARY,
                mediumSize = true,
                icon = TabIcons.Plus,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = screenHeight * 0.45f),
                verticalArrangement = Arrangement.spacedBy(
                    if (uiStyle == UiStyle.MIUIX) 8.dp else KitM3EGroupMetrics.SegmentedGap,
                ),
            ) {
                itemsIndexed(
                    items = shelves,
                    key = { idx, sh -> "collect_shelf_${sh.id}_$idx" },
                ) { idx, shelf ->
                    val onPick = { if (!acting) onSelectShelf(shelf.id) }
                    if (uiStyle == UiStyle.MIUIX) {
                        MiuixCard(
                            modifier = Modifier.fillMaxWidth(),
                            showIndication = true,
                            onClick = onPick,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MiuixText(
                                    text = shelf.name,
                                    style = MiuixTheme.textStyles.headline2,
                                    color = MiuixTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                MiuixText(
                                    text = stringResource(R.string.library_shelves_book_count, shelf.bookCount),
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    } else {
                        StyleGroupItem(
                            position = groupPositionFor(idx, shelves.size),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            outerCorner = KitM3EGroupMetrics.DenseOuterCorner,
                            onClick = if (!acting) onPick else null,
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
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.library_shelves_book_count, shelf.bookCount),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            StyleButton(
                text = stringResource(R.string.library_shelves_create),
                onClick = onCreateShelf,
                variant = StyleButtonVariant.TONAL,
                enabled = !acting,
                icon = TabIcons.Plus,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * 书架新建/编辑弹层（供 `LibraryBookDetailHost` 与 `LibraryShelvesScreen` 共用）：
 * - 独立草稿 `TextFieldState`（取消/返回不污染已保存数据），退场动画结束经 `OverlaySessionGuard` 清理；
 * - 打开时通过 `FocusRequester` 自动聚焦书架名称并单次将光标置于末尾；
 * - 名称为空时在输入框外部展示内联错误并阻止无效提交；
 * - Miuix 按钮行遵循「左取消右确认、等宽、20.dp 间距」规范。
 */
@Composable
internal fun LibraryShelfEditorSheet(
    show: Boolean,
    sessionKey: Long,
    title: String,
    initialName: String,
    initialRemark: String,
    acting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (name: String, remark: String) -> Unit,
    onDismissFinished: (() -> Unit)? = null,
) {
    val uiStyle = LocalUiStyle.current
    val keyboard = LocalSoftwareKeyboardController.current
    val nameState = rememberTextFieldState()
    val remarkState = rememberTextFieldState()
    val nameFocusRequester = remember { FocusRequester() }
    var retainedTitle by remember { mutableStateOf(title) }
    var nameError by remember { mutableStateOf<String?>(null) }

    if (show && title.isNotBlank()) {
        retainedTitle = title
    }

    LaunchedEffect(show, sessionKey) {
        if (show) {
            nameState.edit {
                replace(0, length, initialName)
                selection = TextRange(initialName.length)
            }
            remarkState.edit {
                replace(0, length, initialRemark)
                selection = TextRange(initialRemark.length)
            }
            nameError = null
            runCatching { nameFocusRequester.requestFocus() }
            keyboard?.show()
        }
    }

    val trySubmit: () -> Unit = {
        val trimmedName = nameState.text.toString().trim()
        if (trimmedName.isEmpty()) {
            nameError = "请输入书架名称"
        } else if (!acting) {
            nameError = null
            keyboard?.hide()
            onSubmit(trimmedName, remarkState.text.toString().trim())
        }
    }

    StyleBottomSheet(
        show = show,
        onDismissRequest = {
            keyboard?.hide()
            onDismiss()
        },
        onDismissFinished = {
            nameError = null
            nameState.edit { replace(0, length, "") }
            remarkState.edit { replace(0, length, "") }
            onDismissFinished?.invoke()
        },
        title = retainedTitle,
    ) {
        val currentNameBlank = nameState.text.toString().trim().isEmpty()
        if (!currentNameBlank && nameError != null) {
            nameError = null
        }

        when (uiStyle) {
            UiStyle.MIUIX -> {
                MiuixTextField(
                    state = nameState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(nameFocusRequester),
                    label = stringResource(R.string.library_shelves_name_label),
                    useLabelAsPlaceholder = true,
                    enabled = !acting,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                if (!nameError.isNullOrBlank()) {
                    MiuixText(
                        text = nameError.orEmpty(),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.error,
                        modifier = Modifier.padding(start = 4.dp, top = 6.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                MiuixTextField(
                    state = remarkState,
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(R.string.library_shelves_remark_label),
                    useLabelAsPlaceholder = true,
                    enabled = !acting,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    onKeyboardAction = { trySubmit() },
                )
                Spacer(Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    MiuixTextButton(
                        text = stringResource(android.R.string.cancel),
                        onClick = {
                            keyboard?.hide()
                            onDismiss()
                        },
                        enabled = !acting,
                        colors = MiuixButtonDefaults.textButtonColors(),
                        modifier = Modifier.weight(1f),
                    )
                    MiuixTextButton(
                        text = stringResource(R.string.library_action_confirm),
                        onClick = trySubmit,
                        enabled = !acting,
                        colors = MiuixButtonDefaults.textButtonColorsPrimary(),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            UiStyle.M3E -> {
                OutlinedTextField(
                    state = nameState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(nameFocusRequester),
                    enabled = !acting,
                    label = { Text(stringResource(R.string.library_shelves_name_label)) },
                    isError = !nameError.isNullOrBlank(),
                    supportingText = nameError?.let { err -> { Text(err) } },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    state = remarkState,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !acting,
                    label = { Text(stringResource(R.string.library_shelves_remark_label)) },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    onKeyboardAction = { trySubmit() },
                )
                Spacer(Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    StyleButton(
                        text = stringResource(android.R.string.cancel),
                        onClick = {
                            keyboard?.hide()
                            onDismiss()
                        },
                        variant = StyleButtonVariant.TONAL,
                        enabled = !acting,
                        modifier = Modifier.weight(1f),
                    )
                    StyleButton(
                        text = stringResource(R.string.library_action_confirm),
                        onClick = trySubmit,
                        variant = StyleButtonVariant.PRIMARY,
                        loading = acting,
                        enabled = !acting,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

// ---- 图书馆三页共享呈现组件 -----------------------------------------------

/** 书目封面（沿用 `LibraryCoverLoader` 首跳拦截 `fengmian/index.jpg`，无封面回落原生占位）。 */
@Composable
internal fun LibraryBookCover(
    isbn: String,
    title: String,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    val uiStyle = LocalUiStyle.current
    var bitmap by remember(isbn) { mutableStateOf<ImageBitmap?>(LibraryCoverLoader.peekCached(isbn)) }
    LaunchedEffect(isbn) {
        if (isbn.isNotBlank() && bitmap == null) {
            bitmap = LibraryCoverLoader.loadCover(isbn)
        }
    }
    val containerColor = if (uiStyle == UiStyle.MIUIX) {
        MiuixTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val spineColor = if (uiStyle == UiStyle.MIUIX) {
        MiuixTheme.colorScheme.primary.copy(alpha = 0.28f)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
    }
    val iconTint = if (uiStyle == UiStyle.MIUIX) {
        MiuixTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.65f)
    }

    val boxModifier = if (uiStyle == UiStyle.MIUIX) {
        modifier
            .size(width = width, height = height)
            .squircleSurface(color = containerColor, cornerRadius = 12.dp)
    } else {
        modifier
            .size(width = width, height = height)
            .clip(RoundedCornerShape(12.dp))
            .background(containerColor)
    }

    Box(
        modifier = boxModifier,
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
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(5.dp)
                    .height(height)
                    .background(spineColor),
            )
            if (uiStyle == UiStyle.MIUIX) {
                MiuixIcon(
                    imageVector = TabIcons.Book,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size((width.value * 0.42f).dp),
                )
            } else {
                Icon(
                    imageVector = TabIcons.Book,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size((width.value * 0.42f).dp),
                )
            }
        }
    }
}

@Composable
internal fun LibraryStatusBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            Box(
                modifier = modifier
                    .clip(CircleShape)
                    .background(containerColor)
                    .padding(horizontal = 9.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                MiuixText(
                    text = text,
                    style = MiuixTheme.textStyles.footnote2,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        UiStyle.M3E -> {
            Surface(
                shape = CircleShape,
                color = containerColor,
                modifier = modifier,
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
internal fun LibrarySyncPill(
    syncedAt: String,
    stale: Boolean,
    modifier: Modifier = Modifier,
) {
    if (syncedAt.isBlank()) return
    val semantic = LocalAppSemanticColors.current
    val text = if (stale) {
        stringResource(R.string.data_stale_short, shortStamp(syncedAt))
    } else {
        stringResource(R.string.data_synced_at, shortStamp(syncedAt))
    }
    val bg = if (stale) {
        semantic.errorContainer
    } else if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fg = if (stale) {
        semantic.onErrorContainer
    } else if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    LibraryStatusBadge(text = text, containerColor = bg, contentColor = fg, modifier = modifier)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LibraryAuthGuideCard(
    missingCredentials: Boolean,
    errorText: String?,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiStyle = LocalUiStyle.current
    val message = when {
        missingCredentials -> stringResource(R.string.library_missing_credentials)
        !errorText.isNullOrBlank() -> errorText
        else -> stringResource(R.string.library_empty_cache)
    }

    val body: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (uiStyle == UiStyle.MIUIX) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .squircleBackground(
                            color = MiuixTheme.colorScheme.primary.copy(alpha = 0.14f),
                            cornerRadius = 16.dp,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    MiuixIcon(
                        imageVector = TabIcons.Book,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(MaterialShapes.Arch.toShape())
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = TabIcons.Book,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            if (uiStyle == UiStyle.MIUIX) {
                MiuixText(
                    text = message,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center,
                )
            } else {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(18.dp))
            if (missingCredentials) {
                StyleButton(
                    text = stringResource(R.string.library_go_settings),
                    onClick = onOpenSettings,
                    variant = StyleButtonVariant.PRIMARY,
                )
            } else {
                StyleButton(
                    text = stringResource(R.string.action_refresh),
                    onClick = onRefresh,
                    variant = StyleButtonVariant.TONAL,
                    icon = TabIcons.Refresh,
                )
            }
        }
    }

    when (uiStyle) {
        UiStyle.MIUIX -> {
            MiuixCard(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                body()
            }
        }
        UiStyle.M3E -> {
            StyleGroupItem(
                position = GroupPosition.ONLY,
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 12.dp),
            ) {
                body()
            }
        }
    }
}

@Composable
internal fun LibraryMessageCard(
    text: String,
    isError: Boolean = false,
    modifier: Modifier = Modifier,
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            MiuixCard(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                MiuixText(
                    text = text,
                    style = MiuixTheme.textStyles.body2,
                    color = if (isError) MiuixTheme.colorScheme.error else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                )
            }
        }
        UiStyle.M3E -> {
            StyleGroupItem(
                position = GroupPosition.ONLY,
                outerCorner = KitM3EGroupMetrics.DenseOuterCorner,
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 12.dp),
            ) {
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
    }
}

@Composable
internal fun LibraryRefreshTopAction(
    loading: Boolean,
    result: ActionFeedback?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalAppSemanticColors.current
    val desc = stringResource(R.string.action_refresh)
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            MiuixIconButton(
                onClick = onClick,
                enabled = !loading,
                modifier = modifier.padding(end = 12.dp),
            ) {
                when {
                    loading -> StyleLoadingIndicator(
                        inlineButton = true,
                        color = MiuixTheme.colorScheme.primary,
                        size = 20.dp,
                    )
                    result != null -> {
                        val (icon, tint) = when (result) {
                            ActionFeedback.SUCCESS -> TabIcons.Check to semantic.success
                            ActionFeedback.FAILURE -> TabIcons.Clear to semantic.error
                            ActionFeedback.UNAVAILABLE -> TabIcons.ExclamationMark to semantic.warning
                        }
                        MiuixIcon(
                            imageVector = icon,
                            contentDescription = desc,
                            tint = tint,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    else -> MiuixIcon(
                        imageVector = TabIcons.Refresh,
                        contentDescription = desc,
                        tint = MiuixTheme.colorScheme.onBackground,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        UiStyle.M3E -> {
            IconButton(
                onClick = onClick,
                enabled = !loading,
                modifier = modifier,
            ) {
                when {
                    loading -> StyleLoadingIndicator(
                        inlineButton = true,
                        color = MaterialTheme.colorScheme.primary,
                        size = 20.dp,
                    )
                    result != null -> ActionResultIcon(result = result, modifier = Modifier.size(20.dp))
                    else -> Icon(
                        imageVector = TabIcons.Refresh,
                        contentDescription = desc,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun LibrarySecondaryText(
    text: String,
    modifier: Modifier = Modifier,
    footnote: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            MiuixText(
                text = text,
                style = if (footnote) MiuixTheme.textStyles.footnote1 else MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = modifier,
            )
        }
        UiStyle.M3E -> {
            Text(
                text = text,
                style = if (footnote) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = modifier,
            )
        }
    }
}

/**
 * 图书馆列表页骨架：在 Miuix 侧将 [overlays] 放置在 `MiuixScaffold` 内、`recordKitBackdrop` 外，
 * 确保 `OverlayBottomSheet` / `OverlayDialog` 挂载到页面级 Miuix 弹层宿主且不被录进顶栏模糊层；
 * 在 MD3E 侧直接复用 `StyleLazyScaffold`。
 */
@Composable
internal fun LibraryPageLazyScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    bottomContentPadding: Dp = 24.dp,
    isRefreshing: Boolean? = null,
    onRefresh: (() -> Unit)? = null,
    floatingActionButton: (@Composable () -> Unit)? = null,
    overlays: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            val layoutDirection = LocalLayoutDirection.current
            val refreshEnabled = isRefreshing != null && onRefresh != null
            val blurActive = LocalMiuixBlurActive.current
            val surfaceColor = MiuixTheme.colorScheme.surface
            val pageBackdrop = rememberKitBackdrop(enabled = blurActive, backgroundColor = surfaceColor)
            val useBlur = blurActive && pageBackdrop != null
            val scrollBehavior = MiuixScrollBehavior()

            MiuixScaffold(
                modifier = modifier.fillMaxSize(),
                topBar = {
                    BlurredBar(
                        backdrop = pageBackdrop,
                        blurActive = useBlur,
                        containerColor = surfaceColor,
                        blurAlpha = 0.8f,
                    ) {
                        MiuixTopAppBar(
                            title = title,
                            subtitle = subtitle.orEmpty(),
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
                            actions = actions,
                        )
                    }
                },
                floatingActionButton = { floatingActionButton?.invoke() },
            ) { innerPadding ->
                val listContentPadding = remember(innerPadding, bottomContentPadding, layoutDirection) {
                    PaddingValues(
                        start = innerPadding.calculateStartPadding(layoutDirection),
                        top = innerPadding.calculateTopPadding(),
                        end = innerPadding.calculateEndPadding(layoutDirection),
                        bottom = innerPadding.calculateBottomPadding() + bottomContentPadding,
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .recordKitBackdrop(pageBackdrop)
                        .background(surfaceColor),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val listBody: @Composable () -> Unit = {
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
                            content = content,
                        )
                    }

                    if (refreshEnabled) {
                        PullToRefresh(
                            isRefreshing = isRefreshing,
                            onRefresh = onRefresh,
                            contentPadding = innerPadding,
                            topAppBarScrollBehavior = null,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                listBody()
                            }
                        }
                    } else {
                        listBody()
                    }
                }

                // 弹层位于 MiuixScaffold 内、recordKitBackdrop 外。
                overlays()
            }
        }

        UiStyle.M3E -> {
            StyleLazyScaffold(
                title = title,
                subtitle = subtitle,
                onBack = onBack,
                actions = actions,
                listState = listState,
                bottomContentPadding = bottomContentPadding,
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                floatingActionButton = floatingActionButton,
                modifier = modifier,
                content = content,
            )
            overlays()
        }
    }
}
