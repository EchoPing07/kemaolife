package com.github.echoping07.kemaolife.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 服务页 NFC 卡片的校园场景图标枚举（全部对应 Tabler Icons 线性路径）。
 * 持久化只写稳定 [id]，枚举重排或新增不会破坏旧记录。
 */
enum class NfcIconKey(val id: String, val label: String) {
    NFC("nfc", "通用"),
    WASH_MACHINE("wash_machine", "洗衣"),
    DROPLET("droplet", "饮水"),
    BOLT("bolt", "用电"),
    WALLET("wallet", "支付"),
    KEY("key", "门禁"),
    PACKAGE("package", "快递"),
    MAP_PIN("map_pin", "打卡"),
    LINK("link", "链接");

    companion object {
        private val byId = entries.associateBy(NfcIconKey::id)

        fun fromId(id: String?): NfcIconKey = byId[id] ?: NFC
    }
}

/**
 * 本机保存的一条 NFC 碰一碰触发记录（纯呈现层，不进 Go 门面，不随教务/图书馆换号清空）。
 *
 * 至少具备合法安全的 [uri]，或具备 [mimeType] + [rawNdefBase64]（纯 MIME NDEF 标签）。
 * [shortcutColorStart] / [shortcutColorEnd] 仅用于桌面快捷方式 315° 渐变底色，
 * 应用内列表图标底托严格遵循双风格主题规范，不使用此字段。
 */
data class NfcTagRecord(
    val id: String,
    val name: String,
    val uri: String,
    val aarPackage: String = "",
    val mimeType: String = "",
    val rawNdefBase64: String = "",
    val iconKey: NfcIconKey = NfcIconKey.NFC,
    val shortcutColorStart: Int,
    val shortcutColorEnd: Int,
    val createdAtMs: Long,
)

/**
 * NFC 标签本机私有存储：`filesDir/nfc_tags.json`，原子写落盘。
 * 受 `allowBackup=false` 与 `data_extraction_rules.xml`（`domain="root"`）保护，
 * 独立于教务与图书馆账号数据。
 */
class NfcTagStore(private val file: File) {

    constructor(context: Context) : this(File(context.filesDir, FILE_NAME))

    private val lock = Any()

    fun loadAll(): List<NfcTagRecord> = synchronized(lock) {
        if (!file.isFile) return emptyList()
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
        decode(raw)
    }

    fun findById(id: String): NfcTagRecord? {
        if (id.isBlank()) return null
        return loadAll().firstOrNull { it.id == id }
    }

    fun saveAll(records: List<NfcTagRecord>): Boolean = synchronized(lock) {
        if (records.isEmpty()) {
            AppPreferences.deleteCacheFile(file)
            return true
        }
        AppPreferences.writeCacheFile(file, encode(records))
    }

    companion object {
        const val VERSION = 1
        private const val FILE_NAME = "nfc_tags.json"

        const val DEFAULT_SHORTCUT_START: Int = 0xFF2B7FFF.toInt()
        const val DEFAULT_SHORTCUT_END: Int = 0xFF155DFC.toInt()

        fun encode(records: List<NfcTagRecord>): String {
            val arr = JSONArray()
            records.forEach { record ->
                arr.put(
                    JSONObject()
                        .put("id", record.id)
                        .put("name", record.name)
                        .put("uri", record.uri)
                        .put("aarPackage", record.aarPackage)
                        .put("mimeType", record.mimeType)
                        .put("rawNdefBase64", record.rawNdefBase64)
                        .put("iconKey", record.iconKey.id)
                        .put("shortcutColorStart", record.shortcutColorStart)
                        .put("shortcutColorEnd", record.shortcutColorEnd)
                        .put("createdAtMs", record.createdAtMs),
                )
            }
            return JSONObject()
                .put("version", VERSION)
                .put("items", arr)
                .toString()
        }

        /** 空串、损坏 JSON 或版本不匹配返回空列表；单条异常跳过不影响其余记录。 */
        fun decode(raw: String): List<NfcTagRecord> {
            if (raw.isBlank()) return emptyList()
            return try {
                val root = JSONObject(raw)
                if (root.optInt("version", 0) != VERSION) return emptyList()
                val items = root.optJSONArray("items") ?: return emptyList()
                val result = ArrayList<NfcTagRecord>(items.length())
                val seenIds = HashSet<String>(items.length())
                for (i in 0 until items.length()) {
                    val obj = items.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").trim()
                    val name = obj.optString("name", "").trim()
                    val uri = obj.optString("uri", "").trim()
                    val aarPackage = obj.optString("aarPackage", "").trim()
                    val mimeType = obj.optString("mimeType", "").trim()
                    val rawNdefBase64 = obj.optString("rawNdefBase64", "").trim()
                    if (id.isEmpty() || name.isEmpty() || !seenIds.add(id)) continue
                    if (uri.isEmpty() && (mimeType.isEmpty() || rawNdefBase64.isEmpty())) continue
                    val startColor = if (obj.has("shortcutColorStart")) {
                        obj.optInt("shortcutColorStart", DEFAULT_SHORTCUT_START)
                    } else {
                        DEFAULT_SHORTCUT_START
                    }
                    val endColor = if (obj.has("shortcutColorEnd")) {
                        obj.optInt("shortcutColorEnd", DEFAULT_SHORTCUT_END)
                    } else {
                        DEFAULT_SHORTCUT_END
                    }
                    result.add(
                        NfcTagRecord(
                            id = id,
                            name = name,
                            uri = uri,
                            aarPackage = aarPackage,
                            mimeType = mimeType,
                            rawNdefBase64 = rawNdefBase64,
                            iconKey = NfcIconKey.fromId(obj.optString("iconKey", "")),
                            shortcutColorStart = startColor,
                            shortcutColorEnd = endColor,
                            createdAtMs = obj.optLong("createdAtMs", 0L),
                        ),
                    )
                }
                result
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
