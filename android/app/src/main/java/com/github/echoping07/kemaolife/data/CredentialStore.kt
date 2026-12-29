package com.github.echoping07.kemaolife.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 凭据存储：Android Keystore（P5）。
 *
 * 做法：Keystore 里生成一把不可导出的 AES 密钥，用它以 AES/GCM 加密凭据 JSON，
 * 密文（IV + 数据）落到应用私有 SharedPreferences。明文永远不落盘、不进日志。
 *
 * 为什么不用 EncryptedSharedPreferences：那需要额外依赖（security-crypto 已废弃且
 * 需要新依赖，AGENTS A5 要求先确认）。这里用标准库 + Keystore 直接实现，能力等价：
 *  - 密钥材料在 TEE / StrongBox 内，进程拿不到；
 *  - 换机、清数据后密文无法解密，属于预期行为（不做云端同步）。
 */
class CredentialStore(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * 读凭据；没有存档或解密失败时返回默认值。
     *
     * 解密失败不抛给 UI：可能是换机 / 系统重置了 Keystore。此时按「未配置」处理，
     * 让用户重新填一次，比一个永远打不开的崩溃页好。
     */
    fun load(): Credentials {
        val stored = prefs.getString(KEY_CIPHERTEXT, null) ?: return Credentials()
        return try {
            val raw = Blob.decode(stored)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(GCM_TAG_BITS, raw.iv))
            val plain = cipher.doFinal(raw.data)
            fromJson(JSONObject(String(plain, Charsets.UTF_8)))
        } catch (e: Exception) {
            Credentials()
        }
    }

    /**
     * 写凭据。
     *
     * 空密码字段的语义是「不修改」：教务密码与校园网密码都是不可回显的，
     * 保存时只填了别的字段不应该把已存密码冲掉。用 [previous] 把旧值补回去。
     */
    fun save(next: Credentials, previous: Credentials): Credentials {
        val merged = mergeForSave(next, previous)
        persist(merged)
        return merged
    }

    private fun persist(credentials: Credentials) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val data = cipher.doFinal(credentials.toJson().toString().toByteArray(Charsets.UTF_8))
        // 凭据密文必须同步落盘：apply() 异步写，进程被杀会让用户以为已保存实际回退。
        // save() 由 ViewModel 在 IO 调度器上调用，不会阻塞主线程。
        prefs.edit().putString(KEY_CIPHERTEXT, Blob(cipher.iv, data).encode()).commit()
    }

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                // 不设 setUserAuthenticationRequired：查询课表不应强制每次解锁。
                // 设备已解锁即可用，符合「打开即用」的产品定位。
                .build(),
        )
        return generator.generateKey()
    }

    private fun Credentials.toJson() = serializeToJson(this)

    private fun fromJson(obj: JSONObject) = parseFromJson(obj)

    /** 密文打包：IV 长度固定 12 字节，前缀拼接后整体 Base64。 */
    private class Blob(val iv: ByteArray, val data: ByteArray) {
        fun encode(): String {
            val out = ByteArray(1 + iv.size + data.size)
            out[0] = iv.size.toByte()
            iv.copyInto(out, 1)
            data.copyInto(out, 1 + iv.size)
            return Base64.encodeToString(out, Base64.NO_WRAP)
        }

        companion object {
            fun decode(s: String): Blob {
                val raw = Base64.decode(s, Base64.NO_WRAP)
                val ivLen = raw[0].toInt()
                require(ivLen in 12..16) { "非法 IV 长度" }
                return Blob(
                    iv = raw.copyOfRange(1, 1 + ivLen),
                    data = raw.copyOfRange(1 + ivLen, raw.size),
                )
            }
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "kemaolife.credentials"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val PREFS_NAME = "kemaolife.credentials"
        private const val KEY_CIPHERTEXT = "ciphertext"

        /**
         * 合并保存逻辑（纯函数，便于单测验证空密码保留与继承清理语义）：
         * - 教务 / 图书馆 / 校园网 / 独立电费密码留空表示保留旧值；
         * - 开启「继承教务账号与密码」或清空独立电费学号时清空独立电费密码，绝不残留旧值。
         */
        internal fun mergeForSave(next: Credentials, previous: Credentials): Credentials {
            val inherit = next.electricityInheritEducation
            val ownAccount = if (inherit) "" else next.electricityStudentId.trim()
            val (openId, meterId) = parseOpenIdLinkInput(next.electricityOpenId)
            return next.copy(
                electricityProvider = Credentials.normalizeElectricityProvider(next.electricityProvider),
                electricityStudentId = ownAccount,
                electricityPassword = if (inherit || ownAccount.isBlank()) {
                    ""
                } else {
                    next.electricityPassword.ifBlank { previous.electricityPassword }
                },
                electricityRoom = meterId.ifBlank { next.electricityRoom.trim() },
                electricityOpenId = openId,
                eduPassword = next.eduPassword.ifBlank { previous.eduPassword },
                libraryPassword = if (next.libraryUser.isBlank()) {
                    ""
                } else {
                    next.libraryPassword.ifBlank { previous.libraryPassword }
                },
                campusPassword = next.campusPassword.ifBlank { previous.campusPassword },
            )
        }

        /** 从链接 query 提取 openId（wechatUserOpenid 优先）与 meterId；纯字符串原样作为 openId。用 java.net.URI 保证 JVM 单测可跑。 */
        private fun parseOpenIdLinkInput(raw: String): Pair<String, String> {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
                return trimmed to ""
            }
            val query = runCatching { java.net.URI(trimmed).rawQuery }.getOrNull() ?: return "" to ""
            val params = mutableMapOf<String, String>()
            for (part in query.split('&')) {
                val eq = part.indexOf('=')
                if (eq <= 0) continue
                val key = runCatching {
                    java.net.URLDecoder.decode(part.substring(0, eq), java.nio.charset.StandardCharsets.UTF_8)
                }.getOrNull() ?: continue
                val value = runCatching {
                    java.net.URLDecoder.decode(part.substring(eq + 1), java.nio.charset.StandardCharsets.UTF_8)
                }.getOrNull() ?: continue
                if (key !in params) params[key] = value
            }
            val openId = (params["wechatUserOpenid"].orEmpty().ifBlank { params["openId"].orEmpty() }).trim()
            return openId to params["meterId"].orEmpty().trim()
        }

        internal fun serializeToJson(credentials: Credentials): JSONObject = JSONObject()
            .put("studentId", credentials.studentId)
            .put("eduPassword", credentials.eduPassword)
            .put("electricityProvider", credentials.normalizedElectricityProvider)
            .put("electricityInheritEducation", credentials.electricityInheritEducation)
            .put("electricityStudentId", credentials.electricityStudentId)
            .put("electricityPassword", credentials.electricityPassword)
            .put("electricityRoom", credentials.electricityRoom)
            .put("electricityOpenId", credentials.electricityOpenId)
            .put("customerCode", credentials.customerCode)
            .put("libraryUser", credentials.libraryUser)
            .put("libraryPassword", credentials.libraryPassword)
            .put("campusUser", credentials.campusUser)
            .put("campusPassword", credentials.campusPassword)
            .put("campusFingerprint", credentials.campusFingerprint)

        // 老存档没有新电费/图书馆字段：缺 `electricityProvider` 归 `wanxiao`，
        // 缺 `electricityInheritEducation` 按「继承」处理，保证老用户零迁移升级。
        internal fun parseFromJson(obj: JSONObject): Credentials = Credentials(
            studentId = obj.optString("studentId"),
            eduPassword = obj.optString("eduPassword"),
            electricityProvider = Credentials.normalizeElectricityProvider(obj.optString("electricityProvider")),
            electricityInheritEducation = if (obj.has("electricityInheritEducation")) {
                obj.optBoolean("electricityInheritEducation")
            } else {
                true
            },
            electricityStudentId = obj.optString("electricityStudentId"),
            electricityPassword = obj.optString("electricityPassword"),
            electricityRoom = obj.optString("electricityRoom"),
            electricityOpenId = obj.optString("electricityOpenId"),
            customerCode = obj.optString("customerCode").ifBlank { Credentials.DEFAULT_CUSTOMER_CODE },
            libraryUser = obj.optString("libraryUser"),
            libraryPassword = obj.optString("libraryPassword"),
            campusUser = obj.optString("campusUser"),
            campusPassword = obj.optString("campusPassword"),
            campusFingerprint = obj.optString("campusFingerprint"),
        )
    }
}
