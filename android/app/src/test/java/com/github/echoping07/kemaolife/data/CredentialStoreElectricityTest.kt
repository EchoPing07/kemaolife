package com.github.echoping07.kemaolife.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 微信电费凭证（`electricityWechatId`）的 Keystore JSON 存取与 `qydkcz` 完整性口径。
 *
 * 只测纯函数（merge / serialize / parse / 完整性判断），Keystore 加解密本身由 Android 框架负责。
 */
class CredentialStoreElectricityTest {

    private fun qydkczCredentials(wechatId: String = "") = Credentials(
        studentId = "<学号>",
        eduPassword = "<教务密码>",
        electricityProvider = Credentials.ELECTRICITY_PROVIDER_QYDKCZ,
        electricityInheritEducation = true,
        electricityWechatId = wechatId,
    )

    @Test
    fun `mergeForSave 对 electricityWechatId 去空白并直接覆盖旧值`() {
        val previous = qydkczCredentials(wechatId = "old-openid")
        val merged = CredentialStore.mergeForSave(
            next = qydkczCredentials(wechatId = "  https://example.invalid/?meterId=<meter>  "),
            previous = previous,
        )
        assertEquals("https://example.invalid/?meterId=<meter>", merged.electricityWechatId)

        // 与 electricityRoom 一致：清空输入即清空，不做「留空保留旧值」。
        val cleared = CredentialStore.mergeForSave(
            next = qydkczCredentials(wechatId = "   "),
            previous = previous,
        )
        assertEquals("", cleared.electricityWechatId)
    }

    @Test
    fun `serializeToJson 与 parseFromJson 往返保留 electricityWechatId`() {
        val original = qydkczCredentials(
            wechatId = "https://example.invalid/page?openId=abc&meterId=7-1001",
        )
        val json = CredentialStore.serializeToJson(original)
        assertEquals(original.electricityWechatId, json.getString("electricityWechatId"))
        assertEquals(original, CredentialStore.parseFromJson(json))
    }

    @Test
    fun `老存档缺 electricityWechatId 字段解析为空串`() {
        val parsed = CredentialStore.parseFromJson(
            JSONObject(
                """{"studentId":"<学号>","eduPassword":"<密码>","electricityProvider":"qydkcz","electricityRoom":"<楼栋>-<房间>"}""",
            ),
        )
        assertEquals("", parsed.electricityWechatId)
    }

    @Test
    fun `qydkcz 完整性检查微信凭证与学号密码且不因房间号为空卡死`() {
        val base = qydkczCredentials()
        assertFalse(base.hasCompleteElectricityConfig)

        // 继承教务时 electricityAccount 来自 studentId。
        val complete = base.copy(electricityWechatId = "  <openId>  ")
        assertTrue(complete.hasCompleteElectricityConfig)

        // 房间号留空也放行：链接含 meterId 时由 Go 补全；缺房间号时 Go 回明确 3001。
        assertTrue(complete.copy(electricityRoom = "").hasCompleteElectricityConfig)

        // 缺微信凭证 / 缺密码均不完整；wanxiao 不要求微信凭证。
        assertFalse(complete.copy(electricityWechatId = "   ").hasCompleteElectricityConfig)
        assertFalse(
            complete.copy(
                electricityInheritEducation = false,
                electricityStudentId = "<电费学号>",
                electricityPassword = "",
            ).hasCompleteElectricityConfig,
        )
        assertTrue(
            complete.copy(
                electricityProvider = Credentials.ELECTRICITY_PROVIDER_WANXIAO,
                electricityWechatId = "",
            ).hasCompleteElectricityConfig,
        )
    }
}
