package com.github.echoping07.kemaolife.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.util.Base64
import com.github.echoping07.kemaolife.data.NfcIconKey
import com.github.echoping07.kemaolife.data.NfcTagRecord
import java.nio.charset.Charset
import java.util.Locale

/** 平台无关的原始 NDEF 记录快照，便于在纯 JVM 单测中直接验证解析逻辑。 */
internal data class RawNdefRecord(
    val tnf: Short,
    val type: ByteArray,
    val payload: ByteArray,
)

/** 从一张 NFC 标签解析出的可保存触发元数据。 */
internal data class ParsedNfcTag(
    val uri: String,
    val aarPackage: String,
    val mimeType: String,
    val rawNdefBase64: String,
)

internal enum class NfcLaunchAction {
    VIEW,
    NDEF_DISCOVERED,
}

/** 一次触发尝试描述（纯数据结构，便于单测断言回退链顺序）。 */
internal data class NfcLaunchAttempt(
    val action: NfcLaunchAction,
    val uri: String?,
    val mimeType: String?,
    val packageName: String?,
    val attachRawNdef: Boolean,
)

private const val TNF_WELL_KNOWN: Short = 0x01
private const val TNF_MIME_MEDIA: Short = 0x02
private const val TNF_ABSOLUTE_URI: Short = 0x03
private const val TNF_EXTERNAL_TYPE: Short = 0x04

private val RTD_URI_BYTES = byteArrayOf('U'.code.toByte())
private val RTD_TEXT_BYTES = byteArrayOf('T'.code.toByte())
private const val AAR_EXTERNAL_TYPE = "android.com:pkg"

/** 明确拦截的高风险或非外部跳转 scheme，防止恶意标签注入本机文件 / Intent 提权跳转。 */
private val BLOCKED_SCHEMES = setOf(
    "file",
    "content",
    "intent",
    "javascript",
    "data",
    "blob",
    "android-app",
    "about",
    "vbscript",
)

private val PACKAGE_NAME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")
private val SCHEME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*$")

/**
 * NFC Forum RTD-URI 前缀码表（NFCForum-TS-RTD_URI_1.0，索引 0x00..0x24）。
 * 纯 Kotlin 维护，保证 JVM 单测与真机行为完全一致。
 */
private val NDEF_URI_PREFIXES = arrayOf(
    "",                          // 0x00
    "http://www.",               // 0x01
    "https://www.",              // 0x02
    "http://",                   // 0x03
    "https://",                  // 0x04
    "tel:",                      // 0x05
    "mailto:",                   // 0x06
    "ftp://anonymous:anonymous@",// 0x07
    "ftp://ftp.",                // 0x08
    "ftps://",                   // 0x09
    "sftp://",                   // 0x0A
    "smb://",                    // 0x0B
    "nfs://",                    // 0x0C
    "ftp://",                    // 0x0D
    "dav://",                    // 0x0E
    "news:",                     // 0x0F
    "telnet://",                 // 0x10
    "imap:",                     // 0x11
    "rtsp://",                   // 0x12
    "urn:",                      // 0x13
    "pop:",                      // 0x14
    "sip:",                      // 0x15
    "sips:",                     // 0x16
    "tftp:",                     // 0x17
    "btspp://",                  // 0x18
    "btl2cap://",                // 0x19
    "btgoep://",                 // 0x1A
    "tcpobex://",                // 0x1B
    "irdaobex://",               // 0x1C
    "file://",                   // 0x1D (会被 isSafeNfcUri 拦截)
    "urn:epc:id:",               // 0x1E
    "urn:epc:tag:",              // 0x1F
    "urn:epc:pat:",              // 0x20
    "urn:epc:raw:",              // 0x21
    "urn:epc:",                  // 0x22
    "urn:nfc:",                  // 0x23
)

/**
 * 校验 NFC 读取到的 URI 是否允许保存与触发：
 * 必须包含合法 RFC 3986 scheme、非空主体、无控制字符/空白，且不在高危 scheme 黑名单中。
 */
internal fun isSafeNfcUri(raw: String): Boolean {
    val uri = raw.trim()
    if (uri.isEmpty() || uri.length > 4096) return false
    if (uri.any { it.isWhitespace() || it.code < 0x20 || it.code == 0x7F }) return false
    val colon = uri.indexOf(':')
    if (colon <= 0 || colon == uri.lastIndex) return false
    val scheme = uri.substring(0, colon)
    if (!SCHEME_REGEX.matches(scheme)) return false
    val lowerScheme = scheme.lowercase(Locale.US)
    if (lowerScheme in BLOCKED_SCHEMES) return false
    val rest = uri.substring(colon + 1)
    if (lowerScheme == "http" || lowerScheme == "https") {
        if (!rest.startsWith("//")) return false
        val host = extractUriHost(uri)
        if (host.isNullOrBlank()) return false
    }
    return rest.isNotEmpty()
}

internal fun isValidPackageName(raw: String): Boolean {
    val pkg = raw.trim()
    return pkg.length in 3..128 && PACKAGE_NAME_REGEX.matches(pkg)
}

/** 纯 Kotlin 提取 `scheme://host[:port]/...` 中的 host，便于单测无依赖运行。 */
internal fun extractUriHost(uri: String): String? {
    val sep = uri.indexOf("://")
    if (sep <= 0) return null
    val afterScheme = uri.substring(sep + 3)
    if (afterScheme.isEmpty()) return null
    val authorityEnd = afterScheme.indexOfFirst { it == '/' || it == '?' || it == '#' }
    val authority = if (authorityEnd >= 0) afterScheme.substring(0, authorityEnd) else afterScheme
    val hostPort = authority.substringAfterLast('@')
    if (hostPort.isEmpty()) return null
    val host = if (hostPort.startsWith('[')) {
        hostPort.substringBefore(']').removePrefix("[")
    } else {
        hostPort.substringBefore(':')
    }
    return host.takeIf { it.isNotBlank() }
}

private fun decodeWellKnownUri(payload: ByteArray): String? {
    if (payload.size < 2) return null
    val prefixCode = payload[0].toInt() and 0xFF
    if (prefixCode >= NDEF_URI_PREFIXES.size) return null
    val body = String(payload, 1, payload.size - 1, Charsets.UTF_8)
    return NDEF_URI_PREFIXES[prefixCode] + body
}

private fun decodeWellKnownText(payload: ByteArray): String? {
    if (payload.isEmpty()) return null
    val status = payload[0].toInt() and 0xFF
    val isUtf16 = (status and 0x80) != 0
    val langLen = status and 0x3F
    val textStart = 1 + langLen
    if (textStart >= payload.size) return null
    val charset: Charset = if (isUtf16) Charsets.UTF_16 else Charsets.UTF_8
    return String(payload, textStart, payload.size - textStart, charset).trim()
}

/**
 * 解析一条 NDEF 消息记录列表（api-docs/009）：
 * - 提取首条合法安全的 URI（`RTD_URI` / `TNF_ABSOLUTE_URI`，若无则回退检查 `RTD_TEXT` 中的链接）；
 * - 提取 Android Application Record（`TNF_EXTERNAL_TYPE` + `android.com:pkg`）作为目标包名；
 * - 提取可选 `TNF_MIME_MEDIA` 类型；
 * - 无合法 URI 且无（MIME + 非空原始 NDEF）时返回 null。
 */
internal fun parseNdefRecords(
    records: List<RawNdefRecord>,
    rawNdefBase64: String = "",
): ParsedNfcTag? {
    if (records.isEmpty()) return null

    var uri = ""
    var textFallbackUri = ""
    var aarPackage = ""
    var mimeType = ""

    for (record in records) {
        when (record.tnf) {
            TNF_WELL_KNOWN -> {
                if (record.type.contentEquals(RTD_URI_BYTES) && uri.isEmpty()) {
                    val decoded = decodeWellKnownUri(record.payload)?.trim().orEmpty()
                    if (isSafeNfcUri(decoded)) uri = decoded
                } else if (record.type.contentEquals(RTD_TEXT_BYTES) && textFallbackUri.isEmpty()) {
                    val decoded = decodeWellKnownText(record.payload).orEmpty()
                    if (isSafeNfcUri(decoded)) textFallbackUri = decoded
                }
            }

            TNF_ABSOLUTE_URI -> {
                if (uri.isEmpty()) {
                    // 按 NFC Forum 规范，TNF_ABSOLUTE_URI 的 URI 位于 type 字段；兼容少数写在 payload 的实现。
                    val fromType = String(record.type, Charsets.UTF_8).trim()
                    val fromPayload = String(record.payload, Charsets.UTF_8).trim()
                    when {
                        isSafeNfcUri(fromType) -> uri = fromType
                        isSafeNfcUri(fromPayload) -> uri = fromPayload
                    }
                }
            }

            TNF_EXTERNAL_TYPE -> {
                val extType = String(record.type, Charsets.UTF_8).trim()
                if (extType == AAR_EXTERNAL_TYPE && aarPackage.isEmpty()) {
                    val candidatePkg = String(record.payload, Charsets.UTF_8).trim()
                    if (isValidPackageName(candidatePkg)) aarPackage = candidatePkg
                }
            }

            TNF_MIME_MEDIA -> {
                if (mimeType.isEmpty()) {
                    val candidateMime = String(record.type, Charsets.UTF_8).trim().lowercase(Locale.US)
                    if (candidateMime.contains('/') && candidateMime.length <= 128 &&
                        candidateMime.none { it.isWhitespace() || it.code < 0x20 }
                    ) {
                        mimeType = candidateMime
                    }
                }
            }
        }
    }

    if (uri.isEmpty() && textFallbackUri.isNotEmpty()) {
        uri = textFallbackUri
    }

    if (uri.isEmpty() && (mimeType.isEmpty() || rawNdefBase64.isBlank())) {
        return null
    }

    return ParsedNfcTag(
        uri = uri,
        aarPackage = aarPackage,
        mimeType = mimeType,
        rawNdefBase64 = rawNdefBase64,
    )
}

/** 将 Android [NdefMessage] 转为 [ParsedNfcTag]，同时保留原始 NDEF 字节供高保真触发。 */
internal fun parseNdefMessage(message: NdefMessage): ParsedNfcTag? {
    val rawRecords = message.records.map { rec ->
        RawNdefRecord(
            tnf = rec.tnf,
            type = rec.type ?: ByteArray(0),
            payload = rec.payload ?: ByteArray(0),
        )
    }
    val rawBase64 = runCatching {
        Base64.encodeToString(message.toByteArray(), Base64.NO_WRAP)
    }.getOrDefault("")
    return parseNdefRecords(rawRecords, rawBase64)
}

internal fun inferPackageFromUriScheme(uri: String): String? {
    val scheme = uri.substringBefore(':', "").lowercase(Locale.US)
    return when (scheme) {
        "alipays", "alipay" -> "com.eg.android.AlipayGphone"
        "weixin", "wechat" -> "com.tencent.mm"
        "taobao", "tbopen" -> "com.taobao.taobao"
        "pinduoduo" -> "com.xunmeng.pinduoduo"
        "imeituan" -> "com.sankuai.meituan"
        "openapp.jdmobile", "openjd" -> "com.jingdong.app.mall"
        else -> null
    }
}

internal fun knownAppDisplayName(packageName: String, uri: String): String? {
    val pkg = packageName.trim()
    val byPkg = when (pkg) {
        "com.eg.android.AlipayGphone" -> "支付宝"
        "com.tencent.mm" -> "微信"
        "com.taobao.taobao" -> "淘宝"
        "com.xunmeng.pinduoduo" -> "拼多多"
        "com.sankuai.meituan" -> "美团"
        "com.jingdong.app.mall" -> "京东"
        "com.tencent.mobileqq" -> "QQ"
        else -> null
    }
    if (byPkg != null) return byPkg

    val lowerUri = uri.lowercase(Locale.US)
    val host = extractUriHost(lowerUri).orEmpty()
    return when {
        lowerUri.startsWith("alipays://") || lowerUri.startsWith("alipay://") ||
            host == "alipay.com" || host.endsWith(".alipay.com") -> "支付宝"
        lowerUri.startsWith("weixin://") || lowerUri.startsWith("wechat://") ||
            host == "weixin.qq.com" || host.endsWith(".weixin.qq.com") -> "微信"
        lowerUri.startsWith("taobao://") || lowerUri.startsWith("tbopen://") -> "淘宝"
        lowerUri.startsWith("pinduoduo://") -> "拼多多"
        else -> null
    }
}

internal fun suggestDefaultTagName(parsed: ParsedNfcTag): String {
    val appName = knownAppDisplayName(parsed.aarPackage, parsed.uri)
    if (appName != null) return "${appName}碰一碰"
    val host = extractUriHost(parsed.uri)
    if (!host.isNullOrBlank()) return host
    if (parsed.mimeType.isNotBlank()) return "NFC 应用标签"
    return "NFC 标签"
}

/** 按名称关键词优先、其次按目标 App / 协议类型推荐最贴合的校园场景图标。 */
internal fun suggestIconKey(name: String, uri: String, aarPackage: String): NfcIconKey {
    val lowerName = name.lowercase(Locale.US)
    return when {
        listOf("洗衣", "烘干", "洗烘", "滚筒", "脱水", "wash").any { it in lowerName } ->
            NfcIconKey.WASH_MACHINE
        listOf("饮水", "热水", "直饮", "洗澡", "淋浴", "水机", "开水", "水").any { it in lowerName } ->
            NfcIconKey.DROPLET
        listOf("充电", "吹风", "电桩", "电瓶", "电费", "空调", "用电").any { it in lowerName } ->
            NfcIconKey.BOLT
        listOf("门禁", "开门", "开锁", "宿门", "储物柜", "存包", "锁", "门").any { it in lowerName } ->
            NfcIconKey.KEY
        listOf("快递", "驿站", "菜鸟", "丰巢", "包裹", "取件").any { it in lowerName } ->
            NfcIconKey.PACKAGE
        listOf("签到", "打卡", "考勤", "签退", "自习").any { it in lowerName } ->
            NfcIconKey.MAP_PIN
        listOf("支付", "付款", "收款", "买单", "消费", "饭卡", "食堂").any { it in lowerName } ->
            NfcIconKey.WALLET
        knownAppDisplayName(aarPackage, uri) != null ->
            NfcIconKey.NFC
        uri.startsWith("http://", ignoreCase = true) || uri.startsWith("https://", ignoreCase = true) ->
            NfcIconKey.LINK
        else -> NfcIconKey.NFC
    }
}

/** 面向服务页列表行的精简副标题：不暴露冗长查询参数。 */
internal fun formatNfcSubtitle(record: NfcTagRecord): String {
    val appName = knownAppDisplayName(record.aarPackage, record.uri)
    val host = extractUriHost(record.uri)
    return when {
        appName != null && !host.isNullOrBlank() -> "$appName · $host"
        appName != null -> "$appName · 碰一碰"
        !host.isNullOrBlank() -> host
        record.aarPackage.isNotBlank() -> record.aarPackage
        record.mimeType.isNotBlank() -> record.mimeType
        record.uri.isNotBlank() -> record.uri.substringBefore('?')
        else -> "NFC 快捷触发"
    }
}

/**
 * 按 api-docs/009 §3 生成触发回退链（纯函数，便于单测）：
 * 1. 带 AAR 包名时：优先以 `ACTION_NDEF_DISCOVERED`（带原始 `NdefMessage` + 钉包名）还原系统 NFC 分发，
 *    再尝试 `ACTION_VIEW` 钉包名（兼容 App Links / 私有 scheme），再回退系统默认 `ACTION_VIEW` 与不钉包名 `ACTION_NDEF_DISCOVERED`；
 * 2. 无 AAR 但命中已知私有 scheme（如 `alipays://` / `weixin://`）时：先钉包名 `ACTION_VIEW`，再系统默认 `ACTION_VIEW` 与可选 `ACTION_NDEF_DISCOVERED`；
 * 3. 纯 MIME 标签（无 URI）：仅按 `ACTION_NDEF_DISCOVERED`（有 AAR 先钉包名，再不钉包名）。
 */
internal fun nfcLaunchAttempts(record: NfcTagRecord): List<NfcLaunchAttempt> {
    val hasRawNdef = record.rawNdefBase64.isNotBlank()
    val aar = record.aarPackage.takeIf { isValidPackageName(it) }
    val safeUri = record.uri.takeIf { isSafeNfcUri(it) }
    val attempts = ArrayList<NfcLaunchAttempt>(4)

    if (safeUri != null) {
        if (aar != null) {
            if (hasRawNdef) {
                attempts.add(
                    NfcLaunchAttempt(
                        action = NfcLaunchAction.NDEF_DISCOVERED,
                        uri = safeUri,
                        mimeType = null,
                        packageName = aar,
                        attachRawNdef = true,
                    ),
                )
            }
            attempts.add(
                NfcLaunchAttempt(
                    action = NfcLaunchAction.VIEW,
                    uri = safeUri,
                    mimeType = null,
                    packageName = aar,
                    attachRawNdef = false,
                ),
            )
        } else {
            val inferred = inferPackageFromUriScheme(safeUri)
            if (inferred != null) {
                attempts.add(
                    NfcLaunchAttempt(
                        action = NfcLaunchAction.VIEW,
                        uri = safeUri,
                        mimeType = null,
                        packageName = inferred,
                        attachRawNdef = false,
                    ),
                )
            }
        }
        attempts.add(
            NfcLaunchAttempt(
                action = NfcLaunchAction.VIEW,
                uri = safeUri,
                mimeType = null,
                packageName = null,
                attachRawNdef = false,
            ),
        )
        if (hasRawNdef) {
            attempts.add(
                NfcLaunchAttempt(
                    action = NfcLaunchAction.NDEF_DISCOVERED,
                    uri = safeUri,
                    mimeType = null,
                    packageName = null,
                    attachRawNdef = true,
                ),
            )
        }
    } else if (record.mimeType.isNotBlank() && hasRawNdef) {
        if (aar != null) {
            attempts.add(
                NfcLaunchAttempt(
                    action = NfcLaunchAction.NDEF_DISCOVERED,
                    uri = null,
                    mimeType = record.mimeType,
                    packageName = aar,
                    attachRawNdef = true,
                ),
            )
        }
        attempts.add(
            NfcLaunchAttempt(
                action = NfcLaunchAction.NDEF_DISCOVERED,
                uri = null,
                mimeType = record.mimeType,
                packageName = null,
                attachRawNdef = true,
            ),
        )
    }

    return attempts
}

/**
 * 执行 NFC 记录触发（不发网络请求、不读凭据、不依赖 Go 门面）：
 * 逐条按 [nfcLaunchAttempts] 调用 `startActivity`，首个有接收者且启动成功即返回 true。
 */
internal fun triggerNfcTag(context: Context, record: NfcTagRecord): Boolean {
    val decodedMessage: NdefMessage? = if (record.rawNdefBase64.isNotBlank()) {
        runCatching {
            val bytes = Base64.decode(record.rawNdefBase64, Base64.DEFAULT)
            NdefMessage(bytes)
        }.getOrNull()
    } else {
        null
    }

    for (attempt in nfcLaunchAttempts(record)) {
        val intent = when (attempt.action) {
            NfcLaunchAction.VIEW -> Intent(Intent.ACTION_VIEW, Uri.parse(attempt.uri ?: continue))
            NfcLaunchAction.NDEF_DISCOVERED -> {
                Intent(NfcAdapter.ACTION_NDEF_DISCOVERED).apply {
                    when {
                        attempt.uri != null -> data = Uri.parse(attempt.uri)
                        attempt.mimeType != null -> type = attempt.mimeType
                    }
                    if (attempt.attachRawNdef && decodedMessage != null) {
                        putExtra(NfcAdapter.EXTRA_NDEF_MESSAGES, arrayOf(decodedMessage))
                    }
                }
            }
        }
        if (attempt.packageName != null) {
            intent.setPackage(attempt.packageName)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (context !is Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
            return true
        } catch (_: Exception) {
            // 无接收者或目标 App 拒绝该 Intent 形状，继续回退链下一条。
        }
    }
    return false
}
