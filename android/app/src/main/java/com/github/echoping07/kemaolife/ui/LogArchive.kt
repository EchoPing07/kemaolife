package com.github.echoping07.kemaolife.ui

import com.github.echoping07.kemaolife.data.AppException
import com.github.echoping07.kemaolife.data.LogEntry
import com.github.echoping07.kemaolife.data.LogState
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.OutputStream
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 请求日志打包导出的 MIME 类型，供系统文件选择器（SAF）创建 zip 文件使用。 */
internal const val REQUEST_LOG_ZIP_MIME_TYPE = "application/zip"

private const val LogInvalidArgumentCode = 2001
private const val MaxPathSlugLength = 36

/** 一次打包保存前从 Go 内存抓取的完整日志快照（按 `seq` 升序）。 */
internal data class RequestLogSnapshot(
    val entries: List<LogEntry>,
    val skippedCount: Int = 0,
)

/** 生成默认压缩包文件名：`kemaolife-request-logs-YYYYMMDD-HHmmss.zip`。 */
internal fun buildRequestLogArchiveFilename(
    nowMillis: Long,
    timeZone: TimeZone = TimeZone.getDefault(),
): String {
    val formatter = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).apply {
        this.timeZone = timeZone
    }
    return "kemaolife-request-logs-${formatter.format(Date(nowMillis))}.zip"
}

/** 生成 `index.json` 中记录的导出时间（本地时区 `YYYY-MM-DD HH:mm:ss`）。 */
internal fun formatRequestLogExportTime(
    nowMillis: Long,
    timeZone: TimeZone = TimeZone.getDefault(),
): String {
    val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
        this.timeZone = timeZone
    }
    return formatter.format(Date(nowMillis))
}

/**
 * 把列表与逐条详情汇总为按 `seq` 升序排列的完整快照。
 *
 * 抓取期间若最旧条目被 Go 侧 100 条环形缓冲区覆写（错误码 `2001`），
 * 仅跳过该条目并累计 [RequestLogSnapshot.skippedCount]，避免中断整包导出。
 */
internal fun collectRequestLogSnapshot(
    listResult: Result<LogState>,
    fetchDetail: (Long) -> Result<LogEntry>,
): Result<RequestLogSnapshot> {
    val logState = listResult.getOrElse { return Result.failure(it) }
    val summaries = logState.entries.sortedBy { it.seq }
    val collected = ArrayList<LogEntry>(summaries.size)
    var skipped = 0
    for (summary in summaries) {
        val detailResult = fetchDetail(summary.seq)
        val detail = detailResult.getOrNull()
        if (detail != null) {
            collected.add(detail)
            continue
        }
        val ex = detailResult.exceptionOrNull()
        if (ex is AppException && ex.error?.code == LogInvalidArgumentCode) {
            skipped++
            continue
        }
        return Result.failure(ex ?: IllegalStateException("读取日志详情失败"))
    }
    return Result.success(RequestLogSnapshot(entries = collected, skippedCount = skipped))
}

/**
 * 生成单条请求在 zip 内的相对路径：`requests/0001_seq12_GET_200_path_slug.txt`。
 *
 * 只提取 URL path 作为可读后缀，丢弃 query / fragment，避免把敏感参数写进文件名。
 */
internal fun buildRequestLogEntryFilename(index: Int, entry: LogEntry): String {
    val paddedIndex = index.coerceAtLeast(1).toString().padStart(4, '0')
    val method = entry.method
        .uppercase(Locale.US)
        .replace(Regex("[^A-Z0-9]+"), "")
        .ifBlank { "REQ" }
    val status = if (entry.error.isNotBlank() || entry.status <= 0) "ERR" else entry.status.toString()
    val pathSlug = sanitizePathSlug(entry.url)
    return "requests/${paddedIndex}_seq${entry.seq}_${method}_${status}_$pathSlug.txt"
}

private fun sanitizePathSlug(rawUrl: String): String {
    val rawPath = try {
        URI(rawUrl).rawPath.orEmpty()
    } catch (_: Exception) {
        // 兜底截掉 query 与 fragment，避免异常 URL 带入敏感参数。
        rawUrl.substringBefore('?').substringBefore('#').substringAfter("://", rawUrl).substringAfter('/', "")
    }
    val cleaned = rawPath
        .trim('/')
        .replace(Regex("[^A-Za-z0-9_-]+"), "_")
        .replace(Regex("_+"), "_")
        .trim('_')
    if (cleaned.isEmpty()) return "root"
    return if (cleaned.length > MaxPathSlugLength) cleaned.substring(0, MaxPathSlugLength).trimEnd('_').ifEmpty { "root" } else cleaned
}

/** 把单条请求格式化为保留原始换行的可读 UTF-8 文本。 */
internal fun formatRequestLogEntry(entry: LogEntry): String {
    val sb = StringBuilder(256 + entry.requestHeaders.length + entry.requestBody.length + entry.responseHeaders.length + entry.responseBody.length)
    sb.append("# Request #").append(entry.seq).append('\n')
    sb.append("Time: ").append(entry.stamp.ifBlank { entry.at }).append('\n')
    sb.append("Method: ").append(entry.method.ifBlank { "—" }).append('\n')
    sb.append("URL: ").append(entry.url).append('\n')
    sb.append("Status: ").append(if (entry.error.isNotBlank() || entry.status <= 0) "FAILED (${entry.status})" else entry.status).append('\n')
    sb.append("Duration: ").append(entry.durationMs).append("ms\n")
    if (entry.error.isNotBlank()) {
        sb.append("Error: ").append(entry.error).append('\n')
    }
    sb.append('\n')
    appendLogSection(sb, "Request Headers", entry.requestHeaders)
    appendLogSection(sb, "Request Body", entry.requestBody)
    appendLogSection(sb, "Response Headers", entry.responseHeaders)
    appendLogSection(sb, "Response Body", entry.responseBody, trailingBlankLine = false)
    return sb.toString()
}

private fun appendLogSection(
    sb: StringBuilder,
    title: String,
    content: String,
    trailingBlankLine: Boolean = true,
) {
    sb.append("=== ").append(title).append(" ===\n")
    if (content.isEmpty()) {
        sb.append("(empty)")
    } else {
        sb.append(content)
    }
    if (!content.endsWith('\n')) {
        sb.append('\n')
    }
    if (trailingBlankLine) {
        sb.append('\n')
    }
}

/**
 * 把全部请求记录打包写入 zip 流：
 * - `index.json`：导出元数据与每条请求的摘要及归档路径；
 * - `requests/xxxx_....txt`：每条请求的原始标头、正文与响应元数据。
 *
 * 调用方负责关闭传入的 [out]；这里只调用 `finish()` 与 `flush()` 保证 zip 目录表落完整。
 */
internal fun writeRequestLogZip(
    out: OutputStream,
    snapshot: RequestLogSnapshot,
    exportedAt: String,
) {
    val zip = ZipOutputStream(BufferedOutputStream(out), Charsets.UTF_8)
    val indexEntries = JSONArray()
    val entryFiles = ArrayList<String>(snapshot.entries.size)

    snapshot.entries.forEachIndexed { idx, entry ->
        val fileName = buildRequestLogEntryFilename(idx + 1, entry)
        entryFiles.add(fileName)
        indexEntries.put(
            JSONObject()
                .put("index", idx + 1)
                .put("seq", entry.seq)
                .put("at", entry.at)
                .put("method", entry.method)
                .put("url", entry.url)
                .put("status", entry.status)
                .put("durationMs", entry.durationMs)
                .put("error", entry.error)
                .put("file", fileName),
        )
    }

    val indexJson = JSONObject()
        .put("exportedAt", exportedAt)
        .put("totalCount", snapshot.entries.size)
        .put("skippedCount", snapshot.skippedCount)
        .put("entries", indexEntries)
        .toString(2)

    zip.putNextEntry(ZipEntry("index.json"))
    zip.write(indexJson.toByteArray(Charsets.UTF_8))
    zip.closeEntry()

    snapshot.entries.forEachIndexed { idx, entry ->
        zip.putNextEntry(ZipEntry(entryFiles[idx]))
        zip.write(formatRequestLogEntry(entry).toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    zip.finish()
    zip.flush()
}
