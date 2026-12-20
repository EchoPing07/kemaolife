package com.github.echoping07.kemaolife.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class NfcTagStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `encode and decode round-trips all fields faithfully`() {
        val records = listOf(
            NfcTagRecord(
                id = "tag-1",
                name = "3楼1号洗衣机",
                uri = "https://ur.alipay.com/demo-wash-01",
                aarPackage = "com.eg.android.AlipayGphone",
                mimeType = "",
                rawNdefBase64 = "0wEFdXMuYWxpcGF5LmNvbS9kZW1v",
                iconKey = NfcIconKey.WASH_MACHINE,
                shortcutColorStart = 0xFF1E88E5.toInt(),
                shortcutColorEnd = 0xFF1565C0.toInt(),
                createdAtMs = 1730000000000L,
            ),
            NfcTagRecord(
                id = "tag-2",
                name = "纯MIME应用标签",
                uri = "",
                aarPackage = "com.example.campus",
                mimeType = "application/vnd.example.tap",
                rawNdefBase64 = "AQIDBA==",
                iconKey = NfcIconKey.KEY,
                shortcutColorStart = 0xFF00897B.toInt(),
                shortcutColorEnd = 0xFF00695C.toInt(),
                createdAtMs = 1730000001000L,
            ),
        )

        val encoded = NfcTagStore.encode(records)
        val decoded = NfcTagStore.decode(encoded)
        assertEquals(records, decoded)
    }

    @Test
    fun `decode drops wrong version, corrupted json, duplicate ids, and unusable entries`() {
        assertTrue(NfcTagStore.decode("").isEmpty())
        assertTrue(NfcTagStore.decode("{broken").isEmpty())
        assertTrue(NfcTagStore.decode("""{"version":999,"items":[]}""").isEmpty())

        val mixed = """
            {
              "version": 1,
              "items": [
                {"id": "dup", "name": "首条", "uri": "https://example.com/a", "iconKey": "unknown_key"},
                {"id": "dup", "name": "重复应跳过", "uri": "https://example.com/b"},
                {"id": "empty-target", "name": "无链接无MIME", "uri": "", "mimeType": "", "rawNdefBase64": ""},
                {"id": "mime-no-raw", "name": "缺原始字节", "uri": "", "mimeType": "application/vnd.test", "rawNdefBase64": ""},
                {"id": "blank-name", "name": "   ", "uri": "https://example.com/c"}
              ]
            }
        """.trimIndent()

        val decoded = NfcTagStore.decode(mixed)
        assertEquals(1, decoded.size)
        assertEquals("dup", decoded[0].id)
        assertEquals("首条", decoded[0].name)
        assertEquals(NfcIconKey.NFC, decoded[0].iconKey)
    }

    @Test
    fun `store persists atomically and deletes file when list becomes empty`() {
        val file = File(tempFolder.root, "nfc_tags.json")
        val store = NfcTagStore(file)
        assertTrue(store.loadAll().isEmpty())
        assertNull(store.findById("missing"))

        val record = NfcTagRecord(
            id = "tag-wash",
            name = "宿舍烘干机",
            uri = "https://ur.alipay.com/demo-dryer",
            aarPackage = "com.eg.android.AlipayGphone",
            iconKey = NfcIconKey.WASH_MACHINE,
            shortcutColorStart = NfcTagStore.DEFAULT_SHORTCUT_START,
            shortcutColorEnd = NfcTagStore.DEFAULT_SHORTCUT_END,
            createdAtMs = 123456L,
        )
        assertTrue(store.saveAll(listOf(record)))
        assertTrue(file.isFile)
        assertEquals(record, store.findById("tag-wash"))
        assertEquals(listOf(record), store.loadAll())

        assertTrue(store.saveAll(emptyList()))
        assertFalse(file.exists())
        assertTrue(store.loadAll().isEmpty())
    }
}
