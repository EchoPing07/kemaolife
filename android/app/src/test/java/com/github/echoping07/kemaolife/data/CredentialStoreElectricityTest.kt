package com.github.echoping07.kemaolife.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 微信 OpenID（`electricityOpenId`）的 Keystore JSON 存取、`mergeForSave` 链接提取与 `qydkcz` 完整性口径。
 *
 * 只测纯函数（merge / serialize / parse / 完整性判断），Keystore 加解密本身由 Android 框架负责。
 */
class CredentialStoreElectricityTest {

    private fun qydkczCredentials(openId: String = "", room: String = "") = Credentials(
        studentId = "<学号>",
        eduPassword = "<教务密码>",
        electricityProvider = Credentials.ELECTRICITY_PROVIDER_QYDKCZ,
        electricityInheritEducation = true,
        electricityRoom = room,
        electricityOpenId = openId,
    )

    @Test
    fun `mergeForSave 传带 wechatUserOpenid 与 meterId 的链接提取纯 openId 并覆盖房间号`() {
        val previous = qydkczCredentials(openId = "old-openid", room = "7-1001")
        val merged = CredentialStore.mergeForSave(
            next = qydkczCredentials(
                openId = "  https://qydkcz.gdkm.edu.cn/kddz/wechat/accredit/electricmeter?wechatUserOpenid=oid-test-1&meterId=7-1005  ",
                room = "7-1001",
            ),
            previous = previous,
        )
        assertEquals("oid-test-1", merged.electricityOpenId)
        assertEquals("7-1005", merged.electricityRoom)
    }

    @Test
    fun `mergeForSave 链接无 meterId 时保留原房间号`() {
        val previous = qydkczCredentials(openId = "old-openid", room = "7-1001")
        val merged = CredentialStore.mergeForSave(
            next = qydkczCredentials(
                openId = "https://qydkcz.gdkm.edu.cn/page?openId=oid-test-2",
                room = " 7-1001 ",
            ),
            previous = previous,
        )
        assertEquals("oid-test-2", merged.electricityOpenId)
        assertEquals("7-1001", merged.electricityRoom)
    }

    @Test
    fun `mergeForSave 纯 openId 去空白原样保存且房间号不变`() {
        val merged = CredentialStore.mergeForSave(
            next = qydkczCredentials(openId = "  oid-plain-1  ", room = "7-1001"),
            previous = qydkczCredentials(openId = "old-openid", room = "7-1001"),
        )
        assertEquals("oid-plain-1", merged.electricityOpenId)
        assertEquals("7-1001", merged.electricityRoom)

        // 清空输入即清空 openId；与房间号一致不做「留空保留旧值」。
        val cleared = CredentialStore.mergeForSave(
            next = qydkczCredentials(openId = "   ", room = "7-1001"),
            previous = qydkczCredentials(openId = "old-openid", room = "7-1001"),
        )
        assertEquals("", cleared.electricityOpenId)
        assertEquals("7-1001", cleared.electricityRoom)
    }

    @Test
    fun `mergeForSave 无效链接不把整条 URL 存为 openId`() {
        val merged = CredentialStore.mergeForSave(
            next = qydkczCredentials(
                openId = "https://qydkcz.gdkm.edu.cn/page?foo=bar",
                room = "7-1001",
            ),
            previous = qydkczCredentials(openId = "old-openid", room = "7-1001"),
        )
        assertEquals("", merged.electricityOpenId)
        assertEquals("7-1001", merged.electricityRoom)
    }

    @Test
    fun `serializeToJson 与 parseFromJson 以 electricityOpenId 为 key 往返`() {
        val original = qydkczCredentials(openId = "oid-test-1", room = "7-1005")
        val json = CredentialStore.serializeToJson(original)
        assertEquals(original.electricityOpenId, json.getString("electricityOpenId"))
        assertEquals(original, CredentialStore.parseFromJson(json))
    }

    @Test
    fun `老存档缺 electricityOpenId 字段解析为空串`() {
        val parsed = CredentialStore.parseFromJson(
            JSONObject(
                """{"studentId":"<学号>","eduPassword":"<密码>","electricityProvider":"qydkcz","electricityRoom":"<楼栋>-<房间>"}""",
            ),
        )
        assertEquals("", parsed.electricityOpenId)
    }

    @Test
    fun `qydkcz 完整性检查 OpenID 与学号密码且不因房间号为空卡死`() {
        val base = qydkczCredentials()
        assertFalse(base.hasCompleteElectricityConfig)

        // 继承教务时 electricityAccount 来自 studentId。
        val complete = base.copy(electricityOpenId = "  <openId>  ")
        assertTrue(complete.hasCompleteElectricityConfig)

        // 房间号留空也放行：保存链接会自动写入 meterId；缺房间号时 Go 回明确 3001。
        assertTrue(complete.copy(electricityRoom = "").hasCompleteElectricityConfig)

        // 缺 OpenID / 缺密码均不完整；wanxiao 不要求 OpenID。
        assertFalse(complete.copy(electricityOpenId = "   ").hasCompleteElectricityConfig)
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
                electricityOpenId = "",
            ).hasCompleteElectricityConfig,
        )
    }
}
