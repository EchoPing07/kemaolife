package com.github.echoping07.kemaolife.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallExtendedFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.LibraryShelf
import com.github.echoping07.kemaolife.data.LibraryShelfItem
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.ui.kit.KitM3EGroupMetrics
import com.github.echoping07.kemaolife.ui.kit.StyleBottomSheet
import com.github.echoping07.kemaolife.ui.kit.StyleButton
import com.github.echoping07.kemaolife.ui.kit.StyleButtonVariant
import com.github.echoping07.kemaolife.ui.kit.StyleConfirmDialog
import com.github.echoping07.kemaolife.ui.kit.StyleGroupItem
import com.github.echoping07.kemaolife.ui.kit.StyleLoadingIndicator
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.FloatingActionButton as MiuixFloatingActionButton
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.theme.MiuixTheme

private sealed interface ShelvesOverlay {
    data class Items(val shelfId: String) : ShelvesOverlay
    data object Create : ShelvesOverlay
    data class Edit(val shelf: LibraryShelf) : ShelvesOverlay
    data class Delete(val shelf: LibraryShelf) : ShelvesOverlay
}

/**
 * 「服务 → 个人书架」独立二级页（docs/安卓移动端ui重构.md §6.4）：
 * - 共享 `AppViewModel` 的 `lastLibrarySyncAt` / `librarySyncJob` / `libraryActionJob`；
 * - 右下角 FAB「新建书架」（Miuix 显式 `Icon(tint = onPrimary)` ↔ MD3E `56.dp` `SmallExtendedFloatingActionButton`）；
 * - 书架列表支持编辑 / 删除二次确认与独立草稿校验；
 * - 架内书目弹层内部采用 `LazyColumn` 并补充展示 `pubYear`，点击条目直接切至书目详情弹层；
 * - 单活 `ShelvesOverlay?` 互斥且全部 Miuix 弹层常驻组合树。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LibraryShelvesScreen(
    state: AppState,
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onOpenLibrarySettings: () -> Unit,
) {
    LaunchedEffect(Unit) { viewModel.selectLibrarySection(LibrarySection.SHELVES) }
    DisposableEffect(Unit) {
        onDispose { viewModel.onExitLibrary() }
    }

    val uiStyle = LocalUiStyle.current
    val listState = rememberLazyListState()

    var activeOverlay by remember { mutableStateOf<ShelvesOverlay?>(null) }
    var retainedItemsShelf by remember { mutableStateOf<LibraryShelf?>(null) }
    var retainedDeleteShelf by remember { mutableStateOf<LibraryShelf?>(null) }
    var editorSessionKey by remember { mutableLongStateOf(0L) }
    var editorTargetShelf by remember { mutableStateOf<LibraryShelf?>(null) }

    val missingLibraryCreds =
        state.credentials.libraryUser.isBlank() || state.credentials.libraryPassword.isBlank()
    val shelvesReport = state.libraryShelves
    val syncedAt = state.librarySyncedAt
    val subtitle = remember(syncedAt, state.libraryStale) {
        when {
            syncedAt.isBlank() -> null
            state.libraryStale -> "离线 · ${shortStamp(syncedAt)}"
            else -> "同步于 ${shortStamp(syncedAt)}"
        }
    }

    // 同步当前展示的书架最新快照（移除书目后列表即时刷新）。
    val currentItemsShelf = (activeOverlay as? ShelvesOverlay.Items)?.let { target ->
        shelvesReport?.shelves?.firstOrNull { it.id == target.shelfId }
    }
    if (currentItemsShelf != null) {
        retainedItemsShelf = currentItemsShelf
    } else if (activeOverlay is ShelvesOverlay.Items) {
        activeOverlay = null
    }

    val currentDeleteShelf = (activeOverlay as? ShelvesOverlay.Delete)?.shelf
    if (currentDeleteShelf != null) {
        retainedDeleteShelf = currentDeleteShelf
    }

    val openOverlay: (ShelvesOverlay) -> Unit = { next ->
        if (state.libraryBookDetailOpen) {
            viewModel.closeLibraryBookDetail()
        }
        when (next) {
            ShelvesOverlay.Create -> {
                editorTargetShelf = null
                editorSessionKey += 1L
            }
            is ShelvesOverlay.Edit -> {
                editorTargetShelf = next.shelf
                editorSessionKey += 1L
            }
            else -> Unit
        }
        activeOverlay = next
    }

    LibraryPageLazyScaffold(
        title = "个人书架",
        subtitle = subtitle,
        onBack = onBack,
        listState = listState,
        bottomContentPadding = 92.dp,
        isRefreshing = state.librarySyncing,
        onRefresh = viewModel::refreshLibrary,
        actions = {
            LibraryRefreshTopAction(
                loading = state.librarySyncing || state.libraryLoading,
                result = viewModel.libraryFeedback.result,
                onClick = viewModel::refreshLibrary,
            )
        },
        floatingActionButton = if (shelvesReport != null) {
            {
                when (uiStyle) {
                    UiStyle.MIUIX -> {
                        // Miuix FloatingActionButton 内部默认前景色为 onSurface，必须显式设置 onPrimary。
                        MiuixFloatingActionButton(
                            onClick = {
                                if (!state.libraryActing) openOverlay(ShelvesOverlay.Create)
                            },
                        ) {
                            MiuixIcon(
                                imageVector = TabIcons.Plus,
                                contentDescription = stringResource(R.string.library_shelves_create),
                                tint = MiuixTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                    UiStyle.M3E -> {
                        SmallExtendedFloatingActionButton(
                            onClick = {
                                if (!state.libraryActing) openOverlay(ShelvesOverlay.Create)
                            },
                        ) {
                            Icon(
                                imageVector = TabIcons.Plus,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.library_shelves_create))
                        }
                    }
                }
            }
        } else {
            null
        },
        overlays = {
            // 1. 架内书目弹层（常驻组合树，内部采用 LazyColumn 并补全 pubYear）。
            LibraryShelfItemsOverlay(
                show = activeOverlay is ShelvesOverlay.Items && currentItemsShelf != null,
                shelf = currentItemsShelf ?: retainedItemsShelf,
                acting = state.libraryActing,
                onDismiss = { activeOverlay = null },
                onDismissFinished = {
                    if (activeOverlay !is ShelvesOverlay.Items) {
                        retainedItemsShelf = null
                    }
                },
                onOpenBook = { refcode ->
                    activeOverlay = null
                    viewModel.openLibraryBookDetail(refcode)
                },
                onRemoveItem = { shelfId, itemId ->
                    viewModel.removeBookFromLibraryShelf(shelfId, itemId)
                },
            )

            // 2. 新建 / 编辑书架弹层（常驻组合树 + 独立草稿 + OverlaySessionGuard + FocusRequester + 内联错误校验）。
            val isEditing = activeOverlay is ShelvesOverlay.Edit
            val showEditor = activeOverlay is ShelvesOverlay.Create || isEditing
            val editShelf = (activeOverlay as? ShelvesOverlay.Edit)?.shelf ?: editorTargetShelf
            LibraryShelfEditorSheet(
                show = showEditor,
                sessionKey = editorSessionKey,
                title = stringResource(
                    if (editShelf != null) R.string.library_shelves_edit else R.string.library_shelves_create,
                ),
                initialName = editShelf?.name.orEmpty(),
                initialRemark = editShelf?.remark.orEmpty(),
                acting = state.libraryActing,
                onDismiss = { activeOverlay = null },
                onDismissFinished = {
                    if (activeOverlay !is ShelvesOverlay.Create && activeOverlay !is ShelvesOverlay.Edit) {
                        editorTargetShelf = null
                    }
                },
                onSubmit = { name, remark ->
                    val current = (activeOverlay as? ShelvesOverlay.Edit)?.shelf
                    if (current != null) {
                        viewModel.updateLibraryShelf(current.id, name, remark) {
                            activeOverlay = null
                        }
                    } else {
                        viewModel.createLibraryShelf(name, remark) {
                            activeOverlay = null
                        }
                    }
                },
            )

            // 3. 删除书架二次确认弹窗（常驻组合树）。
            val deleteShelf = currentDeleteShelf ?: retainedDeleteShelf
            StyleConfirmDialog(
                show = activeOverlay is ShelvesOverlay.Delete,
                title = stringResource(R.string.library_shelves_delete),
                message = stringResource(
                    R.string.library_shelves_delete_confirm,
                    deleteShelf?.name.orEmpty(),
                ),
                confirmText = stringResource(R.string.library_action_delete),
                cancelText = stringResource(android.R.string.cancel),
                destructive = true,
                onDismissRequest = { activeOverlay = null },
                onDismissFinished = {
                    if (activeOverlay !is ShelvesOverlay.Delete) {
                        retainedDeleteShelf = null
                    }
                },
                onConfirm = {
                    val sid = (activeOverlay as? ShelvesOverlay.Delete)?.shelf?.id.orEmpty()
                    activeOverlay = null
                    if (sid.isNotBlank()) {
                        viewModel.deleteLibraryShelf(sid)
                    }
                },
            )

            // 4. 书目详情宿主（单活互斥）。
            LibraryBookDetailHost(
                state = state,
                viewModel = viewModel,
                onOpenLibrarySettings = onOpenLibrarySettings,
                externalOverlayActive = activeOverlay != null,
            )
        },
    ) {
        when {
            shelvesReport == null && (state.librarySyncing || state.libraryLoading) -> {
                item(key = "shelves_loading", contentType = "loading") {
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

            shelvesReport == null -> {
                item(key = "shelves_guide", contentType = "guide") {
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
                if (syncedAt.isNotBlank()) {
                    item(key = "shelves_sync_row", contentType = "sync_row") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = if (uiStyle == UiStyle.MIUIX) 16.dp else 20.dp)
                                .padding(top = 4.dp, bottom = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val totalBooks = remember(shelvesReport) {
                                shelvesReport.shelves.sumOf { it.bookCount }
                            }
                            LibrarySecondaryText(
                                text = "共 ${shelvesReport.shelfCount} 个书架 · $totalBooks 本收藏",
                                footnote = true,
                            )
                            LibrarySyncPill(syncedAt = syncedAt, stale = state.libraryStale)
                        }
                    }
                }

                if (shelvesReport.shelves.isEmpty()) {
                    item(key = "shelves_empty", contentType = "empty") {
                        LibraryMessageCard(text = "还没有个人书架，点击右下角按钮新建一个")
                    }
                } else {
                    itemsIndexed(
                        items = shelvesReport.shelves,
                        key = { idx, sh -> "shelf_${sh.id}_$idx" },
                        contentType = { _, _ -> "shelf_item" },
                    ) { index, shelf ->
                        LibraryShelfCardItem(
                            shelf = shelf,
                            acting = state.libraryActing,
                            position = groupPositionFor(index, shelvesReport.shelves.size),
                            onOpen = { openOverlay(ShelvesOverlay.Items(shelf.id)) },
                            onEdit = { openOverlay(ShelvesOverlay.Edit(shelf)) },
                            onDelete = { openOverlay(ShelvesOverlay.Delete(shelf)) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryShelfCardItem(
    shelf: LibraryShelf,
    acting: Boolean,
    position: GroupPosition,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val uiStyle = LocalUiStyle.current

    val rowBody: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (uiStyle == UiStyle.MIUIX) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .squircleBackground(
                            color = MiuixTheme.colorScheme.primary.copy(alpha = 0.14f),
                            cornerRadius = 12.dp,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    MiuixIcon(
                        imageVector = TabIcons.Books,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.size(21.dp),
                    )
                }
            } else {
                Icon(
                    imageVector = TabIcons.Books,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (uiStyle == UiStyle.MIUIX) {
                        MiuixText(
                            text = shelf.name,
                            style = MiuixTheme.textStyles.headline2,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    } else {
                        Text(
                            text = shelf.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    LibraryStatusBadge(
                        text = stringResource(R.string.library_shelves_book_count, shelf.bookCount),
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
                val meta = listOf(shelf.remark, shelf.createdAt)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                if (meta.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    LibrarySecondaryText(text = meta, maxLines = 1)
                }
            }
            if (uiStyle == UiStyle.MIUIX) {
                MiuixIconButton(onClick = onEdit, enabled = !acting) {
                    MiuixIcon(
                        imageVector = TabIcons.Pencil,
                        contentDescription = stringResource(R.string.library_shelves_edit),
                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                        modifier = Modifier.size(19.dp),
                    )
                }
                MiuixIconButton(onClick = onDelete, enabled = !acting) {
                    MiuixIcon(
                        imageVector = TabIcons.Trash,
                        contentDescription = stringResource(R.string.library_shelves_delete),
                        tint = MiuixTheme.colorScheme.error,
                        modifier = Modifier.size(19.dp),
                    )
                }
            } else {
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

    when (uiStyle) {
        UiStyle.MIUIX -> {
            MiuixCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 10.dp),
                showIndication = true,
                onClick = onOpen,
            ) {
                rowBody()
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
                    onClick = onOpen,
                ) {
                    rowBody()
                }
            }
        }
    }
}

@Composable
private fun LibraryShelfItemsOverlay(
    show: Boolean,
    shelf: LibraryShelf?,
    acting: Boolean,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit,
    onOpenBook: (String) -> Unit,
    onRemoveItem: (shelfId: String, itemId: String) -> Unit,
) {
    val uiStyle = LocalUiStyle.current
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp

    StyleBottomSheet(
        show = show,
        onDismissRequest = onDismiss,
        onDismissFinished = onDismissFinished,
        title = shelf?.name,
    ) {
        if (shelf == null) return@StyleBottomSheet
        val subtitle = listOf(
            shelf.remark,
            stringResource(R.string.library_shelves_book_count, shelf.items.size),
        ).filter { it.isNotBlank() }.joinToString(" · ")
        if (subtitle.isNotBlank()) {
            LibrarySecondaryText(
                text = subtitle,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }

        if (shelf.items.isEmpty()) {
            LibrarySecondaryText(
                text = stringResource(R.string.library_shelves_items_empty),
                modifier = Modifier.padding(vertical = 16.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = screenHeight * 0.56f),
                verticalArrangement = Arrangement.spacedBy(
                    if (uiStyle == UiStyle.MIUIX) 8.dp else KitM3EGroupMetrics.SegmentedGap,
                ),
            ) {
                itemsIndexed(
                    items = shelf.items,
                    key = { idx, item -> "shelf_item_${item.itemId}_$idx" },
                ) { idx, item ->
                    LibraryShelfBookRow(
                        item = item,
                        acting = acting,
                        position = groupPositionFor(idx, shelf.items.size),
                        onOpen = {
                            if (item.bookRefcode.isNotBlank()) {
                                onOpenBook(item.bookRefcode)
                            }
                        },
                        onRemove = { onRemoveItem(shelf.id, item.itemId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryShelfBookRow(
    item: LibraryShelfItem,
    acting: Boolean,
    position: GroupPosition,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
) {
    val uiStyle = LocalUiStyle.current
    val clickable = item.bookRefcode.isNotBlank()
    // 补全展示 pubYear（作者 · 出版社 · 出版年 · 索书号）。
    val sub = listOf(item.author, item.publisher, item.pubYear, item.callNo)
        .filter { it.isNotBlank() }
        .joinToString(" · ")

    val rowBody: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                if (uiStyle == UiStyle.MIUIX) {
                    MiuixText(
                        text = item.title,
                        style = MiuixTheme.textStyles.headline2,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (sub.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    LibrarySecondaryText(text = sub, maxLines = 2)
                }
            }
            Spacer(Modifier.width(8.dp))
            StyleButton(
                text = stringResource(R.string.library_shelves_remove_book),
                onClick = onRemove,
                variant = StyleButtonVariant.TONAL,
                enabled = !acting,
            )
        }
    }

    when (uiStyle) {
        UiStyle.MIUIX -> {
            if (clickable) {
                MiuixCard(
                    modifier = Modifier.fillMaxWidth(),
                    showIndication = true,
                    onClick = onOpen,
                ) {
                    rowBody()
                }
            } else {
                MiuixCard(modifier = Modifier.fillMaxWidth()) {
                    rowBody()
                }
            }
        }
        UiStyle.M3E -> {
            StyleGroupItem(
                position = position,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                outerCorner = KitM3EGroupMetrics.DenseOuterCorner,
                onClick = if (clickable) onOpen else null,
            ) {
                rowBody()
            }
        }
    }
}
