package com.github.echoping07.kemaolife.ui

import com.github.echoping07.kemaolife.data.ApiError
import com.github.echoping07.kemaolife.data.AppException
import com.github.echoping07.kemaolife.data.LogEntry
import com.github.echoping07.kemaolife.data.LogState
import com.github.echoping07.kemaolife.data.LogSummary
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.TimeZone
import java.util.zip.ZipInputStream

class LogArchiveTest {

    @Test
    fun `archive filename uses local timestamp`() {
        val tz = TimeZone.getTimeZone("Asia/Shanghai")
        // 2026-12-21T15:21:03Z == 2026-12-21 23:21:03 +08:00
        val name = buildRequestLogArchiveFilename(1797866463000L, tz)
        assertEquals("kemaolife-request-logs-20261221-232103.zip", name)
        assertEquals("2026-12-21 23:21:03", formatRequestLogExportTime(1797866463000L, tz))
    }

    @Test
    fun `entry filename strips query string and sanitizes path`() {
        val okEntry = LogEntry(
            seq = 12,
            at = "2026-12-21T23:20:01.123",
            method = "post",
            url = "https://example.edu/api/v1/items/list?token=<token>#frag",
            status = 200,
            durationMs = 88,
            requestHeaders = "",
            requestBody = "",
            responseHeaders = "",
            responseBody = "",
            error = "",
        )
        val okName = buildRequestLogEntryFilename(3, okEntry)
        assertEquals("requests/0003_seq12_POST_200_api_v1_items_list.txt", okName)
        assertFalse(okName.contains("token"))
        assertFalse(okName.contains("frag"))

        val errEntry = okEntry.copy(
            seq = 13,
            method = "GET",
            url = "https://example.edu/",
            status = 0,
            error = "timeout",
        )
        assertEquals("requests/0004_seq13_GET_ERR_root.txt", buildRequestLogEntryFilename(4, errEntry))

        val longPathEntry = okEntry.copy(
            seq = 14,
            url = "https://example.edu/" + "segment/".repeat(10),
        )
        val longName = buildRequestLogEntryFilename(14, longPathEntry)
        assertTrue(longName.startsWith("requests/0014_seq14_POST_200_"))
        assertTrue(longName.endsWith(".txt"))
        assertTrue(longName.length <= "requests/0014_seq14_POST_200_".length + 36 + ".txt".length)
    }

    @Test
    fun `formatRequestLogEntry preserves verbatim bodies and marks blanks`() {
        val entry = LogEntry(
            seq = 7,
            at = "2026-12-21T23:20:01.123",
            method = "POST",
            url = "https://example.edu/submit",
            status = 200,
            durationMs = 152,
            requestHeaders = "Content-Type: application/json",
            requestBody = "",
            responseHeaders = "Content-Type: text/plain\n",
            responseBody = "第一行\n第二行",
            error = "",
        )
        val text = formatRequestLogEntry(entry)
        assertTrue(text.contains("# Request #7\n"))
        assertTrue(text.contains("Time: 2026-12-21 23:20:01.123\n"))
        assertTrue(text.contains("Status: 200\n"))
        assertTrue(text.contains("Duration: 152ms\n"))
        assertFalse(text.contains("Error: "))
        assertTrue(text.contains("=== Request Headers ===\nContent-Type: application/json\n\n"))
        assertTrue(text.contains("=== Request Body ===\n(empty)\n\n"))
        assertTrue(text.contains("=== Response Headers ===\nContent-Type: text/plain\n\n"))
        assertTrue(text.endsWith("=== Response Body ===\n第一行\n第二行\n"))
    }

    @Test
    fun `writeRequestLogZip writes valid index and UTF-8 entry files`() {
        val entry1 = LogEntry(
            seq = 1,
            at = "2026-12-21T23:19:00.000",
            method = "GET",
            url = "https://example.edu/a?x=1",
            status = 200,
            durationMs = 15,
            requestHeaders = "Accept: */*",
            requestBody = "",
            responseHeaders = "Content-Type: text/html",
            responseBody = "<p>你好世界</p>",
            error = "",
        )
        val entry2 = LogEntry(
            seq = 2,
            at = "2026-12-21T23:19:02.000",
            method = "POST",
            url = "https://example.edu/b",
            status = 0,
            durationMs = 3000,
            requestHeaders = "",
            requestBody = "k=v",
            responseHeaders = "",
            responseBody = "",
            error = "network error",
        )
        val out = ByteArrayOutputStream()
        writeRequestLogZip(
            out = out,
            snapshot = RequestLogSnapshot(entries = listOf(entry1, entry2), skippedCount = 1),
            exportedAt = "2026-12-21 23:21:03",
        )

        val files = LinkedHashMap<String, String>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray()), Charsets.UTF_8).use { zip ->
            var ze = zip.nextEntry
            while (ze != null) {
                files[ze.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
                ze = zip.nextEntry
            }
        }

        assertEquals(3, files.size)
        val index = JSONObject(files.getValue("index.json"))
        assertEquals("2026-12-21 23:21:03", index.getString("exportedAt"))
        assertEquals(2, index.getInt("totalCount"))
        assertEquals(1, index.getInt("skippedCount"))
        val arr = index.getJSONArray("entries")
        assertEquals(2, arr.length())

        val file1 = arr.getJSONObject(0).getString("file")
        val file2 = arr.getJSONObject(1).getString("file")
        assertTrue(files.getValue(file1).contains("<p>你好世界</p>"))
        assertTrue(files.getValue(file2).contains("Error: network error"))
        assertTrue(files.getValue(file2).contains("k=v"))
    }

    @Test
    fun `collectRequestLogSnapshot sorts ascending and skips evicted 2001 entries`() {
        val list = LogState(
            enabled = true,
            count = 3,
            entries = listOf(
                summary(seq = 30),
                summary(seq = 10),
                summary(seq = 20),
            ),
        )
        val result = collectRequestLogSnapshot(Result.success(list)) { seq ->
            when (seq) {
                10L -> Result.failure(AppException(ApiError(2001, "日志条目已不存在")))
                else -> Result.success(entry(seq))
            }
        }
        assertTrue(result.isSuccess)
        val snapshot = result.getOrThrow()
        assertEquals(listOf(20L, 30L), snapshot.entries.map { it.seq })
        assertEquals(1, snapshot.skippedCount)
    }

    @Test
    fun `collectRequestLogSnapshot propagates non-2001 errors`() {
        val list = LogState(
            enabled = true,
            count = 1,
            entries = listOf(summary(seq = 1)),
        )
        val result = collectRequestLogSnapshot(Result.success(list)) {
            Result.failure(AppException(ApiError(4001, "调用失败")))
        }
        assertTrue(result.isFailure)
    }

    private fun summary(seq: Long) = LogSummary(
        seq = seq,
        at = "2026-12-21T23:20:00.000",
        method = "GET",
        url = "https://example.edu/s/$seq",
        status = 200,
        durationMs = 10,
        error = "",
    )

    private fun entry(seq: Long) = LogEntry(
        seq = seq,
        at = "2026-12-21T23:20:00.000",
        method = "GET",
        url = "https://example.edu/s/$seq",
        status = 200,
        durationMs = 10,
        requestHeaders = "",
        requestBody = "",
        responseHeaders = "",
        responseBody = "",
        error = "",
    )
}
