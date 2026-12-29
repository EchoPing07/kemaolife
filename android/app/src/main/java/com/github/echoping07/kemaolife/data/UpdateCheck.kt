package com.github.echoping07.kemaolife.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * 版本更新检查、Release 摘要提取、本机 ABI 资产匹配与冷却判断（docs/android.md §8）。
 *
 * 为什么不走 Go 门面：这是第 4 类外部目标，与三个功能域无关，也不读本机快照 /
 * 凭据；新增门面 `op` 会把一个纯呈现层的公开信息查询塞进 core 的契约面。
 * 这里只用 JDK 标准库，不新增第三方依赖（AGENTS A5）。
 *
 * 为什么用 VERSION_NAME 而不是 VERSION_CODE：本地构建未注入 `-PversionCode`
 * 时默认是 1，用它比较会让所有调试构建永远显示「有新版本」。
 */
object UpdateCheck {
    /** 官方端点返回最新的非 draft、非 prerelease release。 */
    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/EchoPing07/kemaolife/releases/latest"
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 8_000

    /** 自动检查冷却：成功后 24 小时，失败后 6 小时（docs/android.md §8）。 */
    const val SUCCESS_COOLDOWN_MS = 24L * 60L * 60L * 1000L
    const val FAILURE_COOLDOWN_MS = 6L * 60L * 60L * 1000L

    private const val MAX_NOTES_LINES = 18
    private const val MAX_NOTES_CHARS = 800

    // 发布 tag 由 release.yml 限定为 vX.Y.Z；`v` 前缀可选，三段都必须是十进制数。
    // 解析后按数值重排展示，不把上游字符串原样带进 UI（P2）。
    private val VERSION_PATTERN = Regex("""^v?(\d+)\.(\d+)\.(\d+)$""")

    // 与 release.yml / render_release_notes.py 的 Android 产物命名严格对齐。
    private val ANDROID_APK_NAME_PATTERN =
        Regex("""^kemaolife-mobile_(\d+\.\d+\.\d+)_android_(arm64-v8a|armeabi-v7a|x86_64|x86)\.apk$""")

    private val TRUSTED_DOWNLOAD_URL_PREFIX =
        Regex("""^https://github\.com/EchoPing07/kemaolife/releases/download/v?\d+\.\d+\.\d+/""")

    private val TRAILING_PR_LINK_PATTERN = Regex("""\s*\(\[#\d+]\(https?://[^)]+\)\)\s*$""")
    private val MARKDOWN_LINK_PATTERN = Regex("""\[([^\]]+)]\([^)]+\)""")
    private val GITHUB_ALERT_LINE_PATTERN = Regex("""^>\s*\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)]\s*$""", RegexOption.IGNORE_CASE)

    data class Version(val major: Int, val minor: Int, val patch: Int) : Comparable<Version> {
        // 三段数值比较：字符串字典序会把 0.10.0 判成比 0.9.0 旧。
        override fun compareTo(other: Version): Int = when {
            major != other.major -> major.compareTo(other.major)
            minor != other.minor -> minor.compareTo(other.minor)
            else -> patch.compareTo(other.patch)
        }

        override fun toString(): String = "$major.$minor.$patch"
    }

    /** 单个可信 Android APK Release 资产。 */
    data class ReleaseAsset(
        val abi: String,
        val fileName: String,
        val downloadUrl: String,
        val sizeBytes: Long,
    )

    /** 远端最新 Release 解析结果（仅保留白名单校验后的版本、摘要与 APK 资产）。 */
    data class ReleaseInfo(
        val version: Version,
        val tagName: String,
        val notes: String,
        val assets: List<ReleaseAsset>,
    )

    /** 持久化到本地的新版本元数据缓存，用于点击通知秒开弹层与设置/关于页安静提示。 */
    data class CachedUpdate(
        val version: String,
        val notes: String = "",
        val abi: String? = null,
        val fileName: String? = null,
        val downloadUrl: String? = null,
        val sizeBytes: Long = 0L,
    ) {
        fun toJson(): String =
            JSONObject()
                .put("version", version)
                .put("notes", notes)
                .put("abi", abi ?: JSONObject.NULL)
                .put("fileName", fileName ?: JSONObject.NULL)
                .put("downloadUrl", downloadUrl ?: JSONObject.NULL)
                .put("sizeBytes", sizeBytes)
                .toString()

        companion object {
            fun fromJson(raw: String): CachedUpdate? {
                if (raw.isBlank()) return null
                return runCatching {
                    val obj = JSONObject(raw)
                    val ver = parseVersion(obj.optString("version", "")) ?: return null
                    val notes = obj.optString("notes", "").take(MAX_NOTES_CHARS)
                    val abi = obj.optString("abi", "").ifBlank { null }
                    val fileName = obj.optString("fileName", "").ifBlank { null }
                    val downloadUrl = obj.optString("downloadUrl", "").ifBlank { null }
                    val sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L)
                    val validAsset =
                        abi != null &&
                            fileName != null &&
                            downloadUrl != null &&
                            isTrustedDownloadUrl(downloadUrl, fileName)
                    CachedUpdate(
                        version = ver.toString(),
                        notes = notes,
                        abi = if (validAsset) abi else null,
                        fileName = if (validAsset) fileName else null,
                        downloadUrl = if (validAsset) downloadUrl else null,
                        sizeBytes = if (validAsset) sizeBytes else 0L,
                    )
                }.getOrNull()
            }
        }
    }

    /** 非法格式（含溢出、附加后缀）一律返回 null，由调用方归入检查失败。 */
    fun parseVersion(raw: String): Version? {
        val match = VERSION_PATTERN.matchEntire(raw.trim()) ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].toIntOrNull() ?: return null
        val patch = match.groupValues[3].toIntOrNull() ?: return null
        return Version(major, minor, patch)
    }

    /** 校验 APK 文件名是否符合发布命名规范（同时防止路径穿越）。 */
    fun isSafeApkFileName(fileName: String): Boolean =
        ANDROID_APK_NAME_PATTERN.matches(fileName)

    /** 校验下载链接必须指向本仓库官方 GitHub Releases 且末尾与白名单文件名一致。 */
    fun isTrustedDownloadUrl(url: String, fileName: String): Boolean {
        if (!isSafeApkFileName(fileName)) return false
        val trimmed = url.trim()
        val match = TRUSTED_DOWNLOAD_URL_PREFIX.find(trimmed) ?: return false
        return trimmed.substring(match.range.last + 1) == fileName
    }

    /**
     * 按本机支持的 ABI 优先顺序选出最匹配的 APK 资产。
     * `Build.SUPPORTED_ABIS` 已按设备首选顺序排列（如 arm64-v8a → armeabi-v7a）。
     */
    fun selectAssetForAbis(assets: List<ReleaseAsset>, supportedAbis: List<String>): ReleaseAsset? {
        if (assets.isEmpty() || supportedAbis.isEmpty()) return null
        val byAbi = assets.associateBy { it.abi }
        for (abi in supportedAbis) {
            byAbi[abi]?.let { return it }
        }
        return null
    }

    /**
     * 自动检查冷却判定（纯函数，wall-clock 毫秒，跨重启生效）。
     *
     * `lastCheckAtMs <= 0` 表示从未自动检查；系统时钟回拨（`nowMs < lastCheckAtMs`）视为到期，
     * 避免永久抑制更新检测。成功后冷却 24 小时，失败后短冷却 6 小时。
     */
    fun isAutoCheckDue(
        lastCheckAtMs: Long,
        lastSucceeded: Boolean,
        nowMs: Long,
    ): Boolean {
        if (lastCheckAtMs <= 0L) return true
        if (nowMs < lastCheckAtMs) return true
        val cooldown = if (lastSucceeded) SUCCESS_COOLDOWN_MS else FAILURE_COOLDOWN_MS
        return nowMs - lastCheckAtMs >= cooldown
    }

    /** 解析 GitHub `releases/latest` JSON；只提取白名单字段，不透传上游错误文本。 */
    fun parseLatestRelease(rawJson: String): ReleaseInfo? {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
        val rawTag = root.optString("tag_name", "").trim()
        val version = parseVersion(rawTag) ?: return null
        val notes = extractReleaseNotes(root.optString("body", ""))
        val assets = parseAssets(root.optJSONArray("assets"))
        return ReleaseInfo(
            version = version,
            tagName = "v$version",
            notes = notes,
            assets = assets,
        )
    }

    private fun parseAssets(array: JSONArray?): List<ReleaseAsset> {
        if (array == null) return emptyList()
        val out = mutableListOf<ReleaseAsset>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val name = item.optString("name", "").trim()
            val match = ANDROID_APK_NAME_PATTERN.matchEntire(name) ?: continue
            val abi = match.groupValues[2]
            val url = item.optString("browser_download_url", "").trim()
            if (!isTrustedDownloadUrl(url, name)) continue
            val size = item.optLong("size", 0L).coerceAtLeast(0L)
            out += ReleaseAsset(
                abi = abi,
                fileName = name,
                downloadUrl = url,
                sizeBytes = size,
            )
        }
        return out
    }

    /**
     * 从固定格式的 Release 正文（render_release_notes.py）里只截取 `## 更新内容` 到下一个
     * 二级标题（如 `## 下载`）之间与本机相关的纯文本摘要：
     * - 白名单三级标题：`通用更新` / `Other`（标签「通用」）、`Android`（标签「Android」），
     *   并兼容旧版正文的 `Mobile`（标签「移动端」）。
     * - 忽略 `iOS` / `桌面端` / `Desktop` / `CLI` / `CLI 与工具` 及其他未知三级标题；
     *   若所有三级标题均被忽略且前言为空，返回空字符串交由上层 fallback 展示。
     * - 第一个 `### ` 之前的前言（如 `> [!IMPORTANT]` 提示）清洗后放在最前面；
     *   非空分组多于一个时加分组短标签行，只有一个分组时不加标签。
     * - 兼容旧格式 `Mobile` + `Other` 会被同时提取；无三级标题的自由文本覆盖文件保留整段。
     */
    fun extractReleaseNotes(rawBody: String): String {
        if (rawBody.isBlank()) return ""
        val lines = rawBody.replace("\r\n", "\n").replace('\r', '\n').split('\n')

        val startIndex = lines.indexOfFirst { it.trim() == "## 更新内容" }
        if (startIndex < 0) return ""
        val sectionLines = mutableListOf<String>()
        for (i in (startIndex + 1) until lines.size) {
            val trimmed = lines[i].trim()
            if (trimmed.startsWith("## ")) break
            sectionLines += lines[i]
        }
        if (sectionLines.isEmpty()) return ""

        val hasSubHeadings = sectionLines.any { it.trim().startsWith("### ") }
        val collected = mutableListOf<String>()
        if (!hasSubHeadings) {
            collected += cleanMarkdownLines(sectionLines)
        } else {
            val preamble = mutableListOf<String>()
            val groups = mutableListOf<Pair<String, MutableList<String>>>()
            var currentLines: MutableList<String>? = preamble
            for (line in sectionLines) {
                val trimmed = line.trim()
                if (trimmed.startsWith("### ")) {
                    val heading = trimmed.removePrefix("### ").trim()
                    val label = when {
                        heading == "通用更新" || heading == "Other" -> "通用"
                        heading.equals("android", ignoreCase = true) -> "Android"
                        heading.equals("mobile", ignoreCase = true) -> "移动端"
                        else -> null
                    }
                    val bucket = mutableListOf<String>()
                    if (label != null) groups += label to bucket
                    currentLines = if (label != null) bucket else null
                    continue
                }
                currentLines?.add(line)
            }

            val cleanPreamble = cleanMarkdownLines(preamble)
            if (cleanPreamble.isNotEmpty()) collected += cleanPreamble
            val nonEmptyGroups = groups.mapNotNull { (label, groupLines) ->
                val cleaned = cleanMarkdownLines(groupLines)
                if (cleaned.isEmpty()) null else label to cleaned
            }
            val showGroupLabels = nonEmptyGroups.size > 1
            for ((label, cleaned) in nonEmptyGroups) {
                if (collected.isNotEmpty()) collected += ""
                if (showGroupLabels) collected += label
                collected += cleaned
            }
        }

        if (collected.isEmpty()) return ""
        return limitSummary(collected)
    }

    private fun cleanMarkdownLines(lines: List<String>): List<String> {
        val result = mutableListOf<String>()
        var lastBlank = true
        for (raw in lines) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                if (!lastBlank) {
                    result += ""
                    lastBlank = true
                }
                continue
            }
            if (GITHUB_ALERT_LINE_PATTERN.matches(trimmed)) continue

            var text = trimmed
            if (text.startsWith(">")) {
                text = text.removePrefix(">").trim()
                if (text.isEmpty()) continue
            }
            text = TRAILING_PR_LINK_PATTERN.replace(text, "")
            text = MARKDOWN_LINK_PATTERN.replace(text) { it.groupValues[1] }
            text = text.replace("`", "").replace("**", "").replace("__", "").trim()
            if (text.startsWith("- ")) {
                text = "• " + text.removePrefix("- ").trim()
            } else if (text.startsWith("* ")) {
                text = "• " + text.removePrefix("* ").trim()
            }
            if (text.isEmpty()) continue
            result += text
            lastBlank = false
        }
        while (result.isNotEmpty() && result.last().isEmpty()) {
            result.removeAt(result.lastIndex)
        }
        return result
    }

    private fun limitSummary(lines: List<String>): String {
        val sb = StringBuilder()
        var lineCount = 0
        var truncated = false
        for (line in lines) {
            if (lineCount >= MAX_NOTES_LINES) {
                truncated = true
                break
            }
            val separator = if (sb.isEmpty()) "" else "\n"
            if (sb.length + separator.length + line.length > MAX_NOTES_CHARS) {
                val remain = MAX_NOTES_CHARS - sb.length - separator.length - 1
                if (remain > 0) {
                    sb.append(separator).append(line.take(remain))
                }
                truncated = true
                break
            }
            sb.append(separator).append(line)
            if (line.isNotEmpty()) lineCount++
        }
        val text = sb.toString().trimEnd()
        return if (truncated && !text.endsWith("…")) "$text…" else text
    }

    /** 格式化 APK 文件体积，例如 `12.4 MB` / `860 KB`。 */
    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val kb = 1024.0
        val mb = kb * 1024.0
        return when {
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    /**
     * 请求远端最新 Release 信息。上游错误正文 / 响应头都不回传给 UI：只抛不含明细的异常，
     * 调用方一律用本地固定文案展示（P2）。请求不带凭据、Cookie、学号或设备标识。
     */
    fun fetchLatestRelease(): ReleaseInfo {
        val connection = (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            requestMethod = "GET"
            // HttpURLConnection 默认跟随重定向，此处不改写全局设置。
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "kemaolife-android")
        }
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IllegalStateException()
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return parseLatestRelease(body) ?: throw IllegalStateException()
        } finally {
            connection.disconnect()
        }
    }
}
