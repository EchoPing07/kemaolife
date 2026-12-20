package com.github.echoping07.kemaolife.ui

import com.github.echoping07.kemaolife.data.NfcIconKey
import com.github.echoping07.kemaolife.data.NfcTagRecord
import com.github.echoping07.kemaolife.data.NfcTagStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class NfcTagLogicTest {

    @Test
    fun `isSafeNfcUri accepts safe web and app schemes and rejects dangerous schemes`() {
        assertTrue(isSafeNfcUri("https://ur.alipay.com/demo-tag"))
        assertTrue(isSafeNfcUri("http://wash.example.com/device/1"))
        assertTrue(isSafeNfcUri("alipays://platformapi/startapp?appId=2021000000"))
        assertTrue(isSafeNfcUri("weixin://dl/business/?t=demo"))

        assertFalse(isSafeNfcUri(""))
        assertFalse(isSafeNfcUri("   "))
        assertFalse(isSafeNfcUri("plain text without scheme"))
        assertFalse(isSafeNfcUri("https://"))
        assertFalse(isSafeNfcUri("https://example.com/with space"))
        assertFalse(isSafeNfcUri("file:///etc/passwd"))
        assertFalse(isSafeNfcUri("content://com.example.provider/secret"))
        assertFalse(isSafeNfcUri("intent://scan/#Intent;scheme=zxing;end"))
        assertFalse(isSafeNfcUri("javascript:alert(1)"))
        assertFalse(isSafeNfcUri("data:text/html,<h1>x</h1>"))
        assertFalse(isSafeNfcUri("android-app://com.android.settings"))
    }

    @Test
    fun `parseNdefRecords parses RTD_URI with prefix and Alipay AAR`() {
        val uriRecord = RawNdefRecord(
            tnf = 0x01,
            type = byteArrayOf('U'.code.toByte()),
            payload = byteArrayOf(0x04) + "ur.alipay.com/demo-wash".toByteArray(Charsets.UTF_8),
        )
        val aarRecord = RawNdefRecord(
            tnf = 0x04,
            type = "android.com:pkg".toByteArray(Charsets.UTF_8),
            payload = "com.eg.android.AlipayGphone".toByteArray(Charsets.UTF_8),
        )

        val parsed = parseNdefRecords(listOf(uriRecord, aarRecord), rawNdefBase64 = "RAW_BASE64")
        assertNotNull(parsed)
        assertEquals("https://ur.alipay.com/demo-wash", parsed!!.uri)
        assertEquals("com.eg.android.AlipayGphone", parsed.aarPackage)
        assertEquals("", parsed.mimeType)
        assertEquals("RAW_BASE64", parsed.rawNdefBase64)
        assertEquals("支付宝碰一碰", suggestDefaultTagName(parsed))
    }

    @Test
    fun `parseNdefRecords supports RTD_TEXT url fallback and rejects plain text or file uri`() {
        val textUrlPayload = byteArrayOf(0x02) + "en".toByteArray() +
            "https://wash.example.com/m/02".toByteArray(Charsets.UTF_8)
        val textUrlRecord = RawNdefRecord(0x01, byteArrayOf('T'.code.toByte()), textUrlPayload)
        val parsed = parseNdefRecords(listOf(textUrlRecord), rawNdefBase64 = "RAW")
        assertNotNull(parsed)
        assertEquals("https://wash.example.com/m/02", parsed!!.uri)

        val plainTextPayload = byteArrayOf(0x02) + "zh".toByteArray() + "普通文本无链接".toByteArray(Charsets.UTF_8)
        val plainTextRecord = RawNdefRecord(0x01, byteArrayOf('T'.code.toByte()), plainTextPayload)
        assertNull(parseNdefRecords(listOf(plainTextRecord), rawNdefBase64 = "RAW"))

        // 0x1D = file:// 前缀，必须被拦截。
        val fileUriRecord = RawNdefRecord(0x01, byteArrayOf('U'.code.toByte()), byteArrayOf(0x1D) + "sdcard/a".toByteArray())
        assertNull(parseNdefRecords(listOf(fileUriRecord), rawNdefBase64 = "RAW"))
    }

    @Test
    fun `parseNdefRecords supports absolute uri and mime-only tags`() {
        val absUriRecord = RawNdefRecord(
            tnf = 0x03,
            type = "alipays://platformapi/startapp?appId=1000".toByteArray(Charsets.UTF_8),
            payload = ByteArray(0),
        )
        val parsedAbs = parseNdefRecords(listOf(absUriRecord), rawNdefBase64 = "RAW")
        assertNotNull(parsedAbs)
        assertEquals("alipays://platformapi/startapp?appId=1000", parsedAbs!!.uri)

        val mimeRecord = RawNdefRecord(
            tnf = 0x02,
            type = "application/vnd.campus.tap".toByteArray(Charsets.UTF_8),
            payload = byteArrayOf(1, 2, 3),
        )
        assertNotNull(parseNdefRecords(listOf(mimeRecord), rawNdefBase64 = "RAW_NDEF"))
        assertNull(parseNdefRecords(listOf(mimeRecord), rawNdefBase64 = ""))
    }

    @Test
    fun `nfcLaunchAttempts follows documented fallback order`() {
        val alipaySticker = NfcTagRecord(
            id = "1",
            name = "1号洗衣机",
            uri = "https://ur.alipay.com/demo",
            aarPackage = "com.eg.android.AlipayGphone",
            rawNdefBase64 = "RAW",
            shortcutColorStart = NfcTagStore.DEFAULT_SHORTCUT_START,
            shortcutColorEnd = NfcTagStore.DEFAULT_SHORTCUT_END,
            createdAtMs = 1L,
        )
        val attempts = nfcLaunchAttempts(alipaySticker)
        assertEquals(4, attempts.size)
        assertEquals(
            NfcLaunchAttempt(NfcLaunchAction.NDEF_DISCOVERED, alipaySticker.uri, null, "com.eg.android.AlipayGphone", true),
            attempts[0],
        )
        assertEquals(
            NfcLaunchAttempt(NfcLaunchAction.VIEW, alipaySticker.uri, null, "com.eg.android.AlipayGphone", false),
            attempts[1],
        )
        assertEquals(
            NfcLaunchAttempt(NfcLaunchAction.VIEW, alipaySticker.uri, null, null, false),
            attempts[2],
        )
        assertEquals(
            NfcLaunchAttempt(NfcLaunchAction.NDEF_DISCOVERED, alipaySticker.uri, null, null, true),
            attempts[3],
        )

        val schemeOnly = alipaySticker.copy(
            uri = "alipays://platformapi/startapp?appId=123",
            aarPackage = "",
            rawNdefBase64 = "",
        )
        val schemeAttempts = nfcLaunchAttempts(schemeOnly)
        assertEquals(2, schemeAttempts.size)
        assertEquals("com.eg.android.AlipayGphone", schemeAttempts[0].packageName)
        assertNull(schemeAttempts[1].packageName)

        val blocked = alipaySticker.copy(uri = "file:///etc/hosts", mimeType = "")
        assertTrue(nfcLaunchAttempts(blocked).isEmpty())
    }

    @Test
    fun `suggestIconKey and formatNfcSubtitle match campus keywords cleanly`() {
        assertEquals(NfcIconKey.WASH_MACHINE, suggestIconKey("3楼1号洗衣机", "https://ur.alipay.com/x", ""))
        assertEquals(NfcIconKey.DROPLET, suggestIconKey("宿舍直饮水", "https://example.com", ""))
        assertEquals(NfcIconKey.BOLT, suggestIconKey("楼下充电桩", "https://example.com", ""))
        assertEquals(NfcIconKey.KEY, suggestIconKey("寝室门禁", "https://example.com", ""))
        assertEquals(NfcIconKey.PACKAGE, suggestIconKey("丰巢快递柜", "https://example.com", ""))
        assertEquals(NfcIconKey.MAP_PIN, suggestIconKey("晚自习签到", "https://example.com", ""))
        assertEquals(NfcIconKey.WALLET, suggestIconKey("食堂付款", "https://example.com", ""))
        assertEquals(NfcIconKey.LINK, suggestIconKey("教务主页", "https://example.edu.cn/a", ""))
        assertEquals(NfcIconKey.NFC, suggestIconKey("自定义标签", "https://ur.alipay.com/x", "com.eg.android.AlipayGphone"))

        val record = NfcTagRecord(
            id = "1",
            name = "1号洗衣机",
            uri = "https://ur.alipay.com/demo?secret_token=abc",
            aarPackage = "com.eg.android.AlipayGphone",
            shortcutColorStart = NfcTagStore.DEFAULT_SHORTCUT_START,
            shortcutColorEnd = NfcTagStore.DEFAULT_SHORTCUT_END,
            createdAtMs = 1L,
        )
        assertEquals("支付宝 · ur.alipay.com", formatNfcSubtitle(record))
        assertFalse(formatNfcSubtitle(record).contains("secret_token"))
    }

    @Test
    fun `icon catalog covers every key and random gradient always meets white contrast`() {
        for (key in NfcIconKey.entries) {
            assertTrue("Missing SVG paths for $key", NfcIconCatalog.pathsFor(key).isNotEmpty())
        }

        val rng = Random(20261220)
        val history = mutableListOf<Int>()
        repeat(200) {
            val gradient = NfcIconCatalog.generateRandomGradient(history, rng)
            assertTrue(
                "startColor contrast too low: ${NfcIconCatalog.contrastWithWhite(gradient.startColor)}",
                NfcIconCatalog.contrastWithWhite(gradient.startColor) >= 4.5,
            )
            assertTrue(
                "endColor contrast too low: ${NfcIconCatalog.contrastWithWhite(gradient.endColor)}",
                NfcIconCatalog.contrastWithWhite(gradient.endColor) >= 4.5,
            )
            history.add(gradient.startColor)
            if (history.size > 6) history.removeAt(0)
        }
    }

    @Test
    fun `trampoline validates action and tag id strictly`() {
        assertEquals("tag-123", NfcTrampolineActivity.resolveTagId(NfcTrampolineActivity.ACTION_TRIGGER_NFC, "tag-123"))
        assertEquals("tag-123", NfcTrampolineActivity.resolveTagId(null, " tag-123 "))
        assertNull(NfcTrampolineActivity.resolveTagId("com.evil.ACTION", "tag-123"))
        assertNull(NfcTrampolineActivity.resolveTagId(NfcTrampolineActivity.ACTION_TRIGGER_NFC, ""))
        assertNull(NfcTrampolineActivity.resolveTagId(NfcTrampolineActivity.ACTION_TRIGGER_NFC, "   "))
        assertNull(NfcTrampolineActivity.resolveTagId(NfcTrampolineActivity.ACTION_TRIGGER_NFC, "a".repeat(129)))
        assertEquals("nfc_abc", nfcShortcutId("abc"))
    }
}
