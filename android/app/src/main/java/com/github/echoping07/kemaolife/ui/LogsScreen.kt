package com.github.echoping07.kemaolife.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.LogEntry
import com.github.echoping07.kemaolife.data.LogSummary
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.ui.kit.KitM3EGroupMetrics
import com.github.echoping07.kemaolife.ui.kit.OverlayScope
import com.github.echoping07.kemaolife.ui.kit.StyleBottomSheet
import com.github.echoping07.kemaolife.ui.kit.StyleGroupCard
import com.github.echoping07.kemaolife.ui.kit.StyleGroupItem
import com.github.echoping07.kemaolife.ui.kit.StyleLazyScaffold
import com.github.echoping07.kemaolife.ui.kit.StyleLoadingIndicator
import com.github.echoping07.kemaolife.ui.kit.StyleSwitchRow
import com.github.echoping07.kemaolife.ui.kit.styleVerticalScrollBar
import com.github.echoping07.kemaolife.ui.theme.LocalAppSemanticColors
import com.github.echoping07.kemaolife.ui.theme.LocalUiStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 详情正文分块上限：防止单条 64 KiB+ HTML / 压缩 JSON 构建巨型单 Text 布局。 */
private const val LogChunkMaxLines = 30
private const val LogChunkMaxChars = 2_000

/**
 * 把大段原始标头 / 正文按行与字符上限切成小块，供 `LazyColumn` 按需布局。
 *
 * 正常多行文本优先在换行处切分；无换行的压缩 JSON / HTML 按字符上限切分并避开 UTF-16 代理对。
 */
internal fun splitLogTextChunks(
    text: String,
    maxLines: Int = LogChunkMaxLines,
    maxChars: Int = LogChunkMaxChars,
): List<String> {
    if (text.isBlank()) return emptyList()
    val lineLimit = maxLines.coerceAtLeast(1)
    val charLimit = maxChars.coerceAtLeast(1)
    val chunks = ArrayList<String>((text.length / charLimit) + 1)
    var pos = 0
    val len = text.length
    while (pos < len) {
        val chunkStart = pos
        var linesInChunk = 0
        var chunkEnd = pos
        while (pos < len && linesInChunk < lineLimit) {
            val nl = text.indexOf('\n', pos)
            val lineEnd = if (nl == -1) len else nl
            val nextPos = if (nl == -1) len else nl + 1
            val candidateLen = lineEnd - chunkStart

            if (candidateLen <= charLimit) {
                chunkEnd = lineEnd
                pos = nextPos
                linesInChunk++
                if (nextPos == len && nl != -1) {
                    // 原文以换行结尾时不再额外产出末尾空块。
                    break
                }
            } else if (linesInChunk > 0) {
                // 当前块已有内容，把超出的整行留给下一块。
                break
            } else {
                // 单行本身超过字符上限（如压缩 JSON）：按上限硬切，并避免拆断 UTF-16 代理对。
                var splitEnd = (chunkStart + charLimit).coerceAtMost(lineEnd)
                if (splitEnd < lineEnd &&
                    text[splitEnd - 1].isHighSurrogate() &&
                    text[splitEnd].isLowSurrogate()
                ) {
                    if (splitEnd - 1 > chunkStart) {
                        splitEnd--
                    } else {
                        splitEnd++
                    }
                }
                chunkEnd = splitEnd
                pos = splitEnd
                break
            }
        }
        chunks.add(text.substring(chunkStart, chunkEnd))
    }
    return chunks
}

/**
 * 设置 → 日志（docs/android.md tab3）。
 *
 * 两件事：一根「记录请求」开关，和开关打开后才有的请求列表。
 * 记录完全在 Go 侧完成（`internal/platform.RequestLog`），这里只呈现 ——
 * 标头与正文按原始字节展示，界面上只提示「含账号信息、勿外发」。
 *
 * 本页直接使用 [StyleLazyScaffold] 与 `LazyColumn`（不外包 `verticalScroll`），
 * 使最多 100 条日志按需组合，滚动时不产生多余重组。
 */
@Composable
internal fun LogsScreen(
    state: AppState,
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit = {},
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val latestOnShowMessage by rememberUpdatedState(onShowMessage)
    val detailOpen = state.logDetail != null
    var saving by remember { mutableStateOf(false) }
    var pendingSnapshot by remember { mutableStateOf<RequestLogSnapshot?>(null) }
    var pendingExportedAt by remember { mutableStateOf("") }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(REQUEST_LOG_ZIP_MIME_TYPE),
    ) { uri ->
        val snapshot = pendingSnapshot
        val exportedAt = pendingExportedAt
        pendingSnapshot = null
        pendingExportedAt = ""
        if (uri == null || snapshot == null) {
            saving = false
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val ok = withContext(NonCancellable + Dispatchers.IO) {
                writeRequestLogZipToUri(appContext, uri, snapshot, exportedAt)
            }
            saving = false
            val message = when {
                !ok -> appContext.getString(R.string.logs_save_failed)
                snapshot.skippedCount > 0 -> appContext.getString(
                    R.string.logs_save_success_skipped,
                    snapshot.entries.size,
                    snapshot.skippedCount,
                )
                else -> appContext.getString(R.string.logs_save_success, snapshot.entries.size)
            }
            latestOnShowMessage(message)
        }
    }

    // 进入本页读一次（0 请求，只读 Go 进程内存）。
    LaunchedEffect(Unit) { viewModel.loadRequestLog() }
    // 离页时释放日志视图快照与暂存导出数据，避免后台常驻大块原始报文。
    DisposableEffect(Unit) {
        onDispose {
            pendingSnapshot = null
            pendingExportedAt = ""
            viewModel.clearRequestLogView()
        }
    }
    // 记录开着且未展开详情弹层 / 未处于保存中时轻量轮询，并在退到后台时随生命周期挂起。
    LaunchedEffect(lifecycleOwner, state.requestLogEnabled, detailOpen, saving) {
        if (!state.requestLogEnabled || detailOpen || saving) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(2_000)
                viewModel.loadRequestLog()
            }
        }
    }

    val listState = rememberLazyListState()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val uiStyle = LocalUiStyle.current
    val baseBody = if (uiStyle == UiStyle.MIUIX) {
        MiuixTheme.textStyles.body2
    } else {
        MaterialTheme.typography.bodyMedium
    }
    val urlStyle = remember(baseBody) { baseBody.copy(fontFamily = FontFamily.Monospace) }
    val hasLogs = state.log?.count?.let { it > 0 } == true

    StyleLazyScaffold(
        title = stringResource(R.string.settings_logs),
        onBack = onBack,
        actions = {
            LogSaveAction(
                enabled = hasLogs && !saving,
                saving = saving,
                onClick = {
                    if (saving) return@LogSaveAction
                    saving = true
                    val now = System.currentTimeMillis()
                    scope.launch {
                        val result = viewModel.exportRequestLogs()
                        result.fold(
                            onSuccess = { snapshot ->
                                if (snapshot.entries.isEmpty()) {
                                    saving = false
                                    latestOnShowMessage(appContext.getString(R.string.logs_save_empty))
                                    return@fold
                                }
                                pendingSnapshot = snapshot
                                pendingExportedAt = formatRequestLogExportTime(now)
                                try {
                                    saveLauncher.launch(buildRequestLogArchiveFilename(now))
                                } catch (_: ActivityNotFoundException) {
                                    pendingSnapshot = null
                                    pendingExportedAt = ""
                                    saving = false
                                    latestOnShowMessage(appContext.getString(R.string.logs_save_failed))
                                }
                            },
                            onFailure = {
                                saving = false
                                latestOnShowMessage(appContext.getString(R.string.logs_save_failed))
                            },
                        )
                    }
                },
            )
            LogClearAction(
                enabled = hasLogs && !saving,
                onClick = viewModel::clearRequestLog,
            )
        },
        listState = listState,
        bottomContentPadding = navBottom + 24.dp,
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "switch", contentType = "switch") {
            StyleGroupCard(modifier = Modifier.padding(top = 8.dp)) {
                StyleSwitchRow(
                    title = stringResource(R.string.logs_record_requests),
                    summary = stringResource(R.string.logs_record_requests_hint),
                    checked = state.requestLogEnabled,
                    onCheckedChange = viewModel::setRequestLog,
                    position = GroupPosition.ONLY,
                )
            }
        }

        if (state.requestLogEnabled) {
            val log = state.log
            when {
                // 还没读过列表：先别下「暂无记录」的结论。
                log == null -> {
                    item(key = "loading", contentType = "loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            StyleLoadingIndicator()
                        }
                    }
                }

                log.entries.isEmpty() -> {
                    item(key = "empty", contentType = "empty") {
                        LogsEmptyCard(text = stringResource(R.string.logs_empty))
                    }
                }

                else -> {
                    items(
                        items = log.entries,
                        key = { it.seq },
                        contentType = { "log_entry" },
                    ) { entry ->
                        // 每条记录独立成卡：它们是并列的一次次请求，不是一组设置项。
                        LogSummaryCard(
                            entry = entry,
                            urlStyle = urlStyle,
                            onClick = { viewModel.openRequestLog(entry.seq) },
                        )
                    }
                }
            }
        }
    }

    // Miuix OverlayBottomSheet 严禁被 if(show) 销毁；保留最后一条详情直至退场动画结束。
    var retainedEntry by remember { mutableStateOf(state.logDetail) }
    LaunchedEffect(state.logDetail) {
        if (state.logDetail != null) {
            retainedEntry = state.logDetail
        }
    }
    LogDetailSheet(
        show = state.logDetail != null,
        entry = state.logDetail ?: retainedEntry,
        onDismiss = viewModel::closeRequestLog,
        onDismissFinished = {
            if (state.logDetail == null) {
                retainedEntry = null
            }
        },
    )
}

@Composable
private fun LogsEmptyCard(text: String) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            MiuixCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    MiuixIcon(
                        imageVector = TabIcons.Bug,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                        modifier = Modifier.size(34.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    MiuixText(
                        text = text,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        UiStyle.M3E -> {
            StyleGroupCard {
                StyleGroupItem(position = GroupPosition.ONLY) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = TabIcons.Bug,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.size(34.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/** 列表项：方法 + 时间一行，URL 一行，状态码语义胶囊 + 耗时一行。 */
@Composable
private fun LogSummaryCard(
    entry: LogSummary,
    urlStyle: TextStyle,
    onClick: () -> Unit,
) {
    val uiStyle = LocalUiStyle.current
    val cardContent: @Composable () -> Unit = {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (uiStyle == UiStyle.MIUIX) {
                    MiuixText(
                        text = entry.method.ifBlank { "—" },
                        style = MiuixTheme.textStyles.subtitle,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.weight(1f))
                    MiuixText(
                        text = entry.clock,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                } else {
                    Text(
                        text = entry.method.ifBlank { "—" },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = entry.clock,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (uiStyle == UiStyle.MIUIX) {
                MiuixText(
                    text = entry.url.ifBlank { "—" },
                    style = urlStyle,
                    color = MiuixTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 6.dp),
                )
            } else {
                Text(
                    text = entry.url.ifBlank { "—" },
                    style = urlStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Row(
                modifier = Modifier.padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusCodePill(entry = entry)
                Spacer(Modifier.width(12.dp))
                if (uiStyle == UiStyle.MIUIX) {
                    MiuixText(
                        text = stringResource(R.string.logs_duration, entry.durationMs),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.logs_duration, entry.durationMs),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    when (uiStyle) {
        UiStyle.MIUIX -> {
            MiuixCard(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                cardContent()
            }
        }
        UiStyle.M3E -> {
            Surface(
                onClick = onClick,
                shape = RoundedCornerShape(KitM3EGroupMetrics.DenseOuterCorner),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 10.dp),
            ) {
                cardContent()
            }
        }
    }
}

/** 状态码语义胶囊：2xx 绿色成功、4xx-5xx 琥珀警告、网络异常/0 状态红色错误、3xx 蓝色信息。 */
@Composable
private fun StatusCodePill(entry: LogSummary) {
    val semantic = LocalAppSemanticColors.current
    val (containerColor, contentColor) = when {
        entry.error.isNotBlank() || entry.status <= 0 ->
            semantic.errorContainer to semantic.onErrorContainer
        entry.status in 200..299 ->
            semantic.successContainer to semantic.onSuccessContainer
        entry.status >= 400 ->
            semantic.warningContainer to semantic.onWarningContainer
        else ->
            semantic.infoContainer to semantic.onInfoContainer
    }
    val label = if (entry.error.isNotBlank()) {
        stringResource(R.string.logs_status_failed)
    } else {
        stringResource(R.string.logs_status, entry.status)
    }
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (LocalUiStyle.current == UiStyle.MIUIX) {
            MiuixText(
                text = label,
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
            )
        } else {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

/**
 * 详情弹层：时间 / URL / 方法 / 状态码 / 耗时 + 分块虚拟化的标头与正文。
 *
 * 使用 [StyleBottomSheet] 常驻组合树，避免 `if (show)` 截断 Miuix `OverlayBottomSheet` 退场动画；
 * 标头与正文经 [splitLogTextChunks] 预切分后以 `LazyColumn` + [styleVerticalScrollBar] 按需渲染。
 */
@Composable
private fun LogDetailSheet(
    show: Boolean,
    entry: LogEntry?,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val detailListState = rememberLazyListState()
    val uiStyle = LocalUiStyle.current

    StyleBottomSheet(
        show = show,
        onDismissRequest = onDismiss,
        scope = OverlayScope.PAGE,
        title = stringResource(R.string.logs_detail_title),
        onDismissFinished = onDismissFinished,
    ) {
        if (entry == null) return@StyleBottomSheet

        val requestHeaderChunks = remember(entry.requestHeaders) { splitLogTextChunks(entry.requestHeaders) }
        val requestBodyChunks = remember(entry.requestBody) { splitLogTextChunks(entry.requestBody) }
        val responseHeaderChunks = remember(entry.responseHeaders) { splitLogTextChunks(entry.responseHeaders) }
        val responseBodyChunks = remember(entry.responseBody) { splitLogTextChunks(entry.responseBody) }

        val requestHeadersTitle = stringResource(R.string.logs_request_headers)
        val requestBodyTitle = stringResource(R.string.logs_request_body)
        val responseHeadersTitle = stringResource(R.string.logs_response_headers)
        val responseBodyTitle = stringResource(R.string.logs_response_body)

        val blockCorner = 12.dp
        val onlyBlockShape = RoundedCornerShape(blockCorner)
        val topBlockShape = RoundedCornerShape(
            topStart = blockCorner,
            topEnd = blockCorner,
            bottomEnd = 0.dp,
            bottomStart = 0.dp,
        )
        val bottomBlockShape = RoundedCornerShape(
            topStart = 0.dp,
            topEnd = 0.dp,
            bottomEnd = blockCorner,
            bottomStart = blockCorner,
        )
        val blockBackgroundColor = if (uiStyle == UiStyle.MIUIX) {
            MiuixTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        }
        val baseMonoBody = if (uiStyle == UiStyle.MIUIX) {
            MiuixTheme.textStyles.footnote1
        } else {
            MaterialTheme.typography.bodySmall
        }
        val monoBlockStyle = remember(baseMonoBody) {
            baseMonoBody.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
        }

        LazyColumn(
            state = detailListState,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = screenHeight * 0.72f)
                .styleVerticalScrollBar(scrollState = detailListState),
        ) {
            item(key = "meta", contentType = "meta") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DetailField(stringResource(R.string.logs_field_time), entry.stamp)
                    DetailField(stringResource(R.string.logs_field_url), entry.url, monospace = true)
                    DetailField(stringResource(R.string.logs_field_method), entry.method)
                    DetailField(
                        stringResource(R.string.logs_field_status),
                        if (entry.error.isNotBlank()) {
                            stringResource(R.string.logs_status_failed)
                        } else {
                            entry.status.toString()
                        },
                    )
                    DetailField(
                        stringResource(R.string.logs_field_duration),
                        stringResource(R.string.logs_duration, entry.durationMs),
                    )
                    if (entry.error.isNotBlank()) {
                        DetailField(stringResource(R.string.logs_field_error), entry.error)
                    }
                }
            }

            logTextBlock(
                keyPrefix = "req_headers",
                title = requestHeadersTitle,
                chunks = requestHeaderChunks,
                uiStyle = uiStyle,
                onlyShape = onlyBlockShape,
                topShape = topBlockShape,
                bottomShape = bottomBlockShape,
                backgroundColor = blockBackgroundColor,
                textStyle = monoBlockStyle,
            )
            logTextBlock(
                keyPrefix = "req_body",
                title = requestBodyTitle,
                chunks = requestBodyChunks,
                uiStyle = uiStyle,
                onlyShape = onlyBlockShape,
                topShape = topBlockShape,
                bottomShape = bottomBlockShape,
                backgroundColor = blockBackgroundColor,
                textStyle = monoBlockStyle,
            )
            logTextBlock(
                keyPrefix = "resp_headers",
                title = responseHeadersTitle,
                chunks = responseHeaderChunks,
                uiStyle = uiStyle,
                onlyShape = onlyBlockShape,
                topShape = topBlockShape,
                bottomShape = bottomBlockShape,
                backgroundColor = blockBackgroundColor,
                textStyle = monoBlockStyle,
            )
            logTextBlock(
                keyPrefix = "resp_body",
                title = responseBodyTitle,
                chunks = responseBodyChunks,
                uiStyle = uiStyle,
                onlyShape = onlyBlockShape,
                topShape = topBlockShape,
                bottomShape = bottomBlockShape,
                backgroundColor = blockBackgroundColor,
                textStyle = monoBlockStyle,
            )

            item(key = "mask_hint", contentType = "hint") {
                if (uiStyle == UiStyle.MIUIX) {
                    MiuixText(
                        text = stringResource(R.string.logs_mask_hint),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 6.dp, bottom = 8.dp),
                    )
                } else {
                    Text(
                        text = stringResource(R.string.logs_mask_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp, bottom = 8.dp),
                    )
                }
            }
        }
    }
}

/** 标头 / 正文虚拟化分块：标题 + 首尾圆角、中间无缝拼接的等宽文本框；空内容整块省略。 */
private fun LazyListScope.logTextBlock(
    keyPrefix: String,
    title: String,
    chunks: List<String>,
    uiStyle: UiStyle,
    onlyShape: Shape,
    topShape: Shape,
    bottomShape: Shape,
    backgroundColor: Color,
    textStyle: TextStyle,
) {
    if (chunks.isEmpty()) return
    item(key = "${keyPrefix}_title", contentType = "block_title") {
        if (uiStyle == UiStyle.MIUIX) {
            MiuixText(
                text = title,
                style = MiuixTheme.textStyles.subtitle,
                color = MiuixTheme.colorScheme.onBackground,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 8.dp),
            )
        } else {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 8.dp),
            )
        }
    }
    itemsIndexed(
        items = chunks,
        key = { index, _ -> "${keyPrefix}_$index" },
        contentType = { _, _ -> "block_chunk" },
    ) { index, chunk ->
        val isFirst = index == 0
        val isLast = index == chunks.lastIndex
        val shape = when {
            isFirst && isLast -> onlyShape
            isFirst -> topShape
            isLast -> bottomShape
            else -> RectangleShape
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = if (isLast) 4.dp else 0.dp)
                .clip(shape)
                .background(backgroundColor)
                .padding(
                    start = 12.dp,
                    end = 12.dp,
                    top = if (isFirst) 12.dp else 0.dp,
                    bottom = if (isLast) 12.dp else 0.dp,
                ),
        ) {
            SelectionContainer {
                if (uiStyle == UiStyle.MIUIX) {
                    MiuixText(
                        text = chunk,
                        style = textStyle,
                        color = MiuixTheme.colorScheme.onSecondaryContainer,
                    )
                } else {
                    Text(
                        text = chunk,
                        style = textStyle,
                    )
                }
            }
        }
    }
}

/** 详情字段：小号灰色标签 + 正文值（长值换行，不截断）。 */
@Composable
private fun DetailField(label: String, value: String, monospace: Boolean = false) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
    ) {
        when (LocalUiStyle.current) {
            UiStyle.MIUIX -> {
                MiuixText(
                    text = label,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                val valueStyle = MiuixTheme.textStyles.body2
                MiuixText(
                    text = value.ifBlank { "—" },
                    style = if (monospace) {
                        valueStyle.copy(fontFamily = FontFamily.Monospace)
                    } else {
                        valueStyle
                    },
                    color = MiuixTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            UiStyle.M3E -> {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = value.ifBlank { "—" },
                    style = if (monospace) {
                        MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

private fun writeRequestLogZipToUri(
    context: Context,
    uri: Uri,
    snapshot: RequestLogSnapshot,
    exportedAt: String,
): Boolean {
    for (mode in listOf("wt", "w")) {
        try {
            val out = context.contentResolver.openOutputStream(uri, mode) ?: continue
            out.use { stream ->
                writeRequestLogZip(
                    out = stream,
                    snapshot = snapshot,
                    exportedAt = exportedAt,
                )
            }
            return true
        } catch (_: IllegalArgumentException) {
            continue
        } catch (_: Exception) {
            return false
        }
    }
    return false
}

/** 日志页右上角的「保存」按钮：打包导出当前全部请求记录为 zip。 */
@Composable
internal fun LogSaveAction(
    enabled: Boolean,
    saving: Boolean,
    onClick: () -> Unit,
) {
    val label = stringResource(R.string.logs_save)
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            MiuixIconButton(
                onClick = onClick,
                enabled = enabled,
            ) {
                if (saving) {
                    StyleLoadingIndicator(inlineButton = false, size = 20.dp)
                } else {
                    MiuixIcon(
                        imageVector = TabIcons.Save,
                        contentDescription = label,
                        tint = if (enabled) {
                            MiuixTheme.colorScheme.onBackground
                        } else {
                            MiuixTheme.colorScheme.disabledOnSurface
                        },
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        UiStyle.M3E -> {
            IconButton(onClick = onClick, enabled = enabled) {
                if (saving) {
                    StyleLoadingIndicator(inlineButton = false, size = 20.dp)
                } else {
                    Icon(
                        imageVector = TabIcons.Save,
                        contentDescription = label,
                        tint = if (enabled) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                        },
                        modifier = Modifier.size(23.dp),
                    )
                }
            }
        }
    }
}

/** 日志页右上角的「清空」按钮；样式与业务域设置页的「测试」按钮一致。 */
@Composable
internal fun LogClearAction(enabled: Boolean, onClick: () -> Unit) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            MiuixIconButton(
                onClick = onClick,
                enabled = enabled,
                modifier = Modifier.padding(end = 12.dp),
            ) {
                MiuixIcon(
                    imageVector = TabIcons.Trash,
                    contentDescription = stringResource(R.string.logs_clear),
                    tint = if (enabled) {
                        MiuixTheme.colorScheme.onBackground
                    } else {
                        MiuixTheme.colorScheme.disabledOnSurface
                    },
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        UiStyle.M3E -> {
            IconButton(onClick = onClick, enabled = enabled) {
                Icon(
                    imageVector = TabIcons.Trash,
                    contentDescription = stringResource(R.string.logs_clear),
                    tint = if (enabled) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    },
                    modifier = Modifier.size(23.dp),
                )
            }
        }
    }
}
