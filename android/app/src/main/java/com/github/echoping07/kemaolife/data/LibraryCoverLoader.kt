package com.github.echoping07.kemaolife.data

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Collections

/**
 * 纯 Android SDK 图书封面加载器（零第三方依赖，AGENTS A5；协议事实见 api-docs/008 §5）：
 *
 * 1. 首跳请求 `http://113.57.8.87:10018/requestroot/getfmbyis.ashx?isbn=<isbn>`，
 *    强制 `instanceFollowRedirects = false` 拦截 `302 Location`；
 * 2. 若 `Location` 包含 `fengmian/index.jpg`（上游默认占位图）或非 `https://`，直接返回 `null`
 *    交给 UI 渲染 MD3 原生默认封面，绝不请求 `cxznlibwx.com` 明文站点；
 * 3. 若 `Location` 为 `https://...` 真实封面，读取字节（上限 2 MiB），按目标尺寸降采样解码为
 *    [ImageBitmap] 并存入有界 [LruCache]，避免大封面图推高内存。
 */
object LibraryCoverLoader {

    const val COVER_GATEWAY_BASE = "http://113.57.8.87:10018/requestroot/getfmbyis.ashx"
    const val FALLBACK_COVER_MARKER = "fengmian/index.jpg"
    const val MAX_COVER_BYTES = 2 * 1024 * 1024
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 8_000
    private const val TARGET_MAX_SIDE_PX = 360
    private const val MAX_CACHED_IMAGES = 64
    private const val MAX_MISSING_CACHE = 128

    // 进程级有界内存缓存：最多缓存 64 张解码后的小尺寸封面。
    private val bitmapCache = object : LruCache<String, ImageBitmap>(MAX_CACHED_IMAGES) {}

    // 已知无封面的 ISBN 负缓存（有界），防止滚动列表反复打封面网关。
    private val missingCache: MutableSet<String> = Collections.synchronizedSet(LinkedHashSet())

    /** 规范化 ISBN 并构造封面网关地址；空白 ISBN 返回 null。 */
    fun coverGatewayUrl(isbn: String): String? {
        val cleaned = isbn.trim()
        if (cleaned.isEmpty()) return null
        val encoded = URLEncoder.encode(cleaned, "UTF-8")
        return "$COVER_GATEWAY_BASE?isbn=$encoded"
    }

    /** 判断跳转目标是否为上游无封面占位图（`fengmian/index.jpg`）。 */
    fun isFallbackCoverLocation(location: String?): Boolean {
        val trimmed = location?.trim().orEmpty()
        if (trimmed.isEmpty()) return true
        return trimmed.contains(FALLBACK_COVER_MARKER, ignoreCase = true)
    }

    /**
     * 校验封面网关首跳响应：
     * - 仅放行 3xx 重定向且目标为非占位图的 `https://` 地址；
     * - 占位图（`fengmian/index.jpg`）、非重定向、明文 HTTP 重定向一律视为「无封面」返回 null。
     */
    fun resolveCoverRedirectLocation(statusCode: Int, location: String?): String? {
        if (statusCode !in setOf(301, 302, 303, 307, 308)) return null
        val target = location?.trim().orEmpty()
        if (isFallbackCoverLocation(target)) return null
        if (!target.startsWith("https://", ignoreCase = true)) return null
        return target
    }

    /** 计算下采样倍率（2 的幂），限制内存占用。 */
    internal fun computeInSampleSize(width: Int, height: Int, maxSide: Int = TARGET_MAX_SIDE_PX): Int {
        if (width <= 0 || height <= 0 || maxSide <= 0) return 1
        var sample = 1
        var w = width
        var h = height
        while (w / 2 >= maxSide && h / 2 >= maxSide) {
            sample *= 2
            w /= 2
            h /= 2
        }
        return sample
    }

    /** 读取内存中已缓存的封面（主线程可安全直接读，避免闪屏）。 */
    fun peekCached(isbn: String): ImageBitmap? {
        val key = isbn.trim()
        if (key.isEmpty()) return null
        return bitmapCache.get(key)
    }

    /** 异步加载图书封面；无封面、占位图或网络失败均返回 null。 */
    suspend fun loadCover(isbn: String): ImageBitmap? {
        val key = isbn.trim()
        if (key.isEmpty()) return null
        bitmapCache.get(key)?.let { return it }
        if (missingCache.contains(key)) return null

        return withContext(Dispatchers.IO) {
            bitmapCache.get(key)?.let { return@withContext it }
            if (missingCache.contains(key)) return@withContext null

            val gatewayUrl = coverGatewayUrl(key) ?: return@withContext null
            val resolvedHttpsUrl = resolveGatewayHop(gatewayUrl)
            if (resolvedHttpsUrl == null) {
                rememberMissing(key)
                return@withContext null
            }

            val bytes = downloadImageBytes(resolvedHttpsUrl) ?: return@withContext null
            val bitmap = decodeScaledBitmap(bytes) ?: return@withContext null
            bitmapCache.put(key, bitmap)
            bitmap
        }
    }

    private fun rememberMissing(key: String) {
        synchronized(missingCache) {
            if (missingCache.size >= MAX_MISSING_CACHE) {
                missingCache.clear()
            }
            missingCache.add(key)
        }
    }

    /** 首跳禁跟随重定向，仅解析 Location。 */
    private fun resolveGatewayHop(gatewayUrl: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(gatewayUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
            }
            val code = conn.responseCode
            val location = conn.getHeaderField("Location")
            resolveCoverRedirectLocation(code, location)
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /** 下载 HTTPS 真实封面，严格限制 2 MiB 上限。 */
    private fun downloadImageBytes(httpsUrl: String): ByteArray? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(httpsUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            val contentLength = conn.contentLengthLong
            if (contentLength > MAX_COVER_BYTES) return null

            conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > MAX_COVER_BYTES) return null
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun decodeScaledBitmap(bytes: ByteArray): ImageBitmap? {
        if (bytes.isEmpty()) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight)
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
        } catch (_: Throwable) {
            null
        }
    }
}
