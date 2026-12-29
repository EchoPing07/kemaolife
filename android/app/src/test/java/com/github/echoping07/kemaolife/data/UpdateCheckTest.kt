package com.github.echoping07.kemaolife.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 版本号比较、Release 摘要提取、ABI 资产匹配、URL 白名单与冷却边界单测（纯 JVM，不联网）。 */
class UpdateCheckTest {

    @Test
    fun parsesTagsAndVersionNames() {
        assertEquals(UpdateCheck.Version(0, 5, 2), UpdateCheck.parseVersion("0.5.2"))
        assertEquals(UpdateCheck.Version(0, 5, 2), UpdateCheck.parseVersion("v0.5.2"))
        assertEquals("0.5.2", UpdateCheck.parseVersion("v0.5.2").toString())
    }

    @Test
    fun comparesNumericSegmentsNotStrings() {
        val older = UpdateCheck.parseVersion("v0.9.0")!!
        val newer = UpdateCheck.parseVersion("v0.10.0")!!
        assertTrue(newer > older)
        assertTrue(UpdateCheck.parseVersion("1.0.0")!! > newer)
        assertTrue(UpdateCheck.parseVersion("0.10.1")!! > newer)
        assertTrue(UpdateCheck.parseVersion("0.5.2")!! == UpdateCheck.parseVersion("v0.5.2")!!)
    }

    @Test
    fun rejectsUntrustedShapes() {
        listOf(
            "",
            "v1.2",
            "1.2.3.4",
            "1.2.3-beta",
            "1.2.3; DROP",
            "v1.2.3<script>",
            Int.MAX_VALUE.toString() + ".0.0.0",
            "99999999999999999999.0.0",
        ).forEach { assertNull("不应接受：$it", UpdateCheck.parseVersion(it)) }
    }

    @Test
    fun equalOrOlderRemoteCountsAsUpToDate() {
        val local = UpdateCheck.parseVersion("0.5.2")!!
        listOf("v0.5.2", "v0.5.1", "v0.4.9").forEach { tag ->
            assertTrue("$tag 不应算新版本", UpdateCheck.parseVersion(tag)!! <= local)
        }
        assertTrue(UpdateCheck.parseVersion("v0.5.3")!! > local)
    }

    @Test
    fun validatesTrustedApkNamesAndDownloadUrls() {
        val validFile = "kemaolife-mobile_0.8.1_android_arm64-v8a.apk"
        val validUrl = "https://github.com/EchoPing07/kemaolife/releases/download/v0.8.1/$validFile"
        assertTrue(UpdateCheck.isSafeApkFileName(validFile))
        assertTrue(UpdateCheck.isTrustedDownloadUrl(validUrl, validFile))

        assertFalse(UpdateCheck.isSafeApkFileName("../evil.apk"))
        assertFalse(UpdateCheck.isSafeApkFileName("kemaolife-cli_0.8.1_linux_amd64.tar.gz"))
        assertFalse(UpdateCheck.isSafeApkFileName("kemaolife_0.8.0_android_arm64-v8a.apk"))
        assertFalse(
            UpdateCheck.isTrustedDownloadUrl(
                "https://evil.example.com/EchoPing07/kemaolife/releases/download/v0.8.1/$validFile",
                validFile,
            ),
        )
        assertFalse(
            UpdateCheck.isTrustedDownloadUrl(
                "https://github.com/EchoPing07/kemaolife/releases/download/v0.8.1/other.apk",
                validFile,
            ),
        )
        assertFalse(
            UpdateCheck.isTrustedDownloadUrl(
                "https://github.com/EchoPing07/kemaolife/releases/download/v0.8.1/$validFile?redirect=1",
                validFile,
            ),
        )
    }

    @Test
    fun parsesReleaseAssetsAndMatchesSupportedAbisInOrder() {
        val json = """
            {
              "tag_name": "v0.8.1",
              "body": "## 更新内容\n\n### Mobile\n\n- 支持系统下载安装 ([#42](https://github.com/EchoPing07/kemaolife/pull/42))\n\n### Desktop\n\n- 桌面端改动\n\n### Other\n\n- 优化核心重试逻辑\n\n## 下载\n\n| 系统 | 架构 | 下载 |\n",
              "assets": [
                {
                  "name": "kemaolife-cli_0.8.1_linux_amd64.tar.gz",
                  "size": 5000000,
                  "browser_download_url": "https://github.com/EchoPing07/kemaolife/releases/download/v0.8.1/kemaolife-cli_0.8.1_linux_amd64.tar.gz"
                },
                {
                  "name": "kemaolife-mobile_0.8.1_android_armeabi-v7a.apk",
                  "size": 12000000,
                  "browser_download_url": "https://github.com/EchoPing07/kemaolife/releases/download/v0.8.1/kemaolife-mobile_0.8.1_android_armeabi-v7a.apk"
                },
                {
                  "name": "kemaolife-mobile_0.8.1_android_arm64-v8a.apk",
                  "size": 14500000,
                  "browser_download_url": "https://github.com/EchoPing07/kemaolife/releases/download/v0.8.1/kemaolife-mobile_0.8.1_android_arm64-v8a.apk"
                },
                {
                  "name": "kemaolife-mobile_0.8.1_android_x86_64.apk",
                  "size": 15000000,
                  "browser_download_url": "https://attacker.invalid/kemaolife-mobile_0.8.1_android_x86_64.apk"
                }
              ]
            }
        """.trimIndent()

        val info = UpdateCheck.parseLatestRelease(json)
        assertNotNull(info)
        info!!
        assertEquals(UpdateCheck.Version(0, 8, 1), info.version)
        assertEquals("v0.8.1", info.tagName)
        // 非 Android 包与非官方域名资产必须被过滤掉。
        assertEquals(2, info.assets.size)

        val picked64 = UpdateCheck.selectAssetForAbis(info.assets, listOf("arm64-v8a", "armeabi-v7a"))
        assertEquals("arm64-v8a", picked64?.abi)
        assertEquals(14500000L, picked64?.sizeBytes)

        val picked32 = UpdateCheck.selectAssetForAbis(info.assets, listOf("riscv64", "armeabi-v7a"))
        assertEquals("armeabi-v7a", picked32?.abi)

        assertNull(UpdateCheck.selectAssetForAbis(info.assets, listOf("x86_64")))
    }

    @Test
    fun extractsOnlyMobileAndOtherNotesAndCleansMarkdown() {
        val body = """
            ## 更新内容

            > [!IMPORTANT]
            > 本版请直接**覆盖安装**，不要先卸载。

            ### Mobile

            - 新增「版本更新」自动检查 ([详见文档](https://example.com)) ([#31](https://github.com/EchoPing07/kemaolife/pull/31))
            - 修复 `課表` 切周闪烁

            ### Desktop

            - 修复托盘菜单文案

            ### CLI

            - 新增导出参数

            ### Other

            - 调整核心超时配置 ([#32](https://github.com/EchoPing07/kemaolife/pull/32))

            ## 下载

            ### Mobile
            | Android | arm64-v8a | apk |
        """.trimIndent()

        val notes = UpdateCheck.extractReleaseNotes(body)
        assertTrue(notes.contains("本版请直接覆盖安装，不要先卸载。"))
        assertTrue(notes.contains("移动端"))
        assertTrue(notes.contains("• 新增「版本更新」自动检查 (详见文档)"))
        assertTrue(notes.contains("通用"))
        assertTrue(notes.contains("• 调整核心超时配置"))
        assertFalse(notes.contains("Desktop"))
        assertFalse(notes.contains("托盘菜单"))
        assertFalse(notes.contains("CLI"))
        assertFalse(notes.contains("导出参数"))
        assertFalse(notes.contains("[!IMPORTANT]"))
        assertFalse(notes.contains("#31"))
        assertFalse(notes.contains("arm64-v8a"))
    }

    @Test
    fun extractsSingleGroupWithoutRedundantGroupHeader() {
        val mobileOnly = """
            ## 更新内容

            ### Mobile

            - 仅移动端优化

            ### Desktop

            - 桌面端优化

            ## 下载
        """.trimIndent()

        val notes = UpdateCheck.extractReleaseNotes(mobileOnly)
        assertEquals("• 仅移动端优化", notes)
    }

    @Test
    fun extractsOverrideReleaseNotesWithoutSubHeadings() {
        val overrideBody = """
            ## 更新内容

            > [!IMPORTANT]
            > 请直接覆盖安装，保留本地凭据。

            - 本版统一优化了更新检测体验。

            ## 下载
            ...
        """.trimIndent()

        val notes = UpdateCheck.extractReleaseNotes(overrideBody)
        assertEquals("请直接覆盖安装，保留本地凭据。\n\n• 本版统一优化了更新检测体验。", notes)
        assertEquals("", UpdateCheck.extractReleaseNotes("不包含标准标题的自由文本"))
    }

    @Test
    fun extractsNewFormatOnlyCommonAndAndroidGroups() {
        val body = """
            ## 更新内容

            > [!IMPORTANT]
            > 本版请直接**覆盖安装**，保留凭据。

            ### 通用更新

            - 核心超时与重试优化 ([#41](https://github.com/EchoPing07/kemaolife/pull/41))

            ### Android

            - 课表桌面小组件刷新更稳定

            ### iOS

            - iOS 专属小组件样式调整

            ### 桌面端

            - 三桌面托盘提示优化
            - **[仅 Windows]** SmartScreen 提示说明

            ### CLI 与工具

            - CLI 新增 JSON 字段

            ## 下载

            | 形态 | 平台 | 下载 | 说明 |
            | 移动端 | Android | arm64-v8a | 下载表文字 |
        """.trimIndent()

        val notes = UpdateCheck.extractReleaseNotes(body)
        assertTrue(notes.isNotEmpty())
        assertTrue(notes.contains("本版请直接覆盖安装，保留凭据。"))
        assertTrue(notes.contains("通用"))
        assertTrue(notes.contains("• 核心超时与重试优化"))
        assertTrue(notes.contains("Android"))
        assertTrue(notes.contains("• 课表桌面小组件刷新更稳定"))
        assertFalse(notes.contains("iOS 专属"))
        assertFalse(notes.contains("三桌面托盘"))
        assertFalse(notes.contains("仅 Windows"))
        assertFalse(notes.contains("SmartScreen"))
        assertFalse(notes.contains("CLI"))
        assertFalse(notes.contains("下载表文字"))
        assertFalse(notes.contains("[!IMPORTANT]"))
        assertFalse(notes.contains("#41"))
    }

    @Test
    fun returnsEmptyWhenOnlyNonAndroidHeadingsWithoutPreamble() {
        val body = """
            ## 更新内容

            ### iOS

            - 仅 iOS 改动

            ### 桌面端

            - 桌面端改动

            ## 下载

            | 形态 | 平台 | 下载 | 说明 |
        """.trimIndent()
        assertEquals("", UpdateCheck.extractReleaseNotes(body))
    }

    @Test
    fun extractsLegacyMobileAndOtherAndIgnoresDesktop() {
        val body = """
            ## 更新内容

            ### Mobile

            - 旧版移动端修复

            ### Desktop

            - 旧版桌面端修复

            ### Other

            - 旧版核心修复

            ## 下载
        """.trimIndent()
        val notes = UpdateCheck.extractReleaseNotes(body)
        assertEquals("移动端\n• 旧版移动端修复\n\n通用\n• 旧版核心修复", notes)
        assertFalse(notes.contains("旧版桌面端"))
    }

    @Test
    fun extractsFreeTextOverrideUpToDownloadSection() {
        val body = """
            ## 更新内容

            本版为自由文本说明，含**加粗**与 `代码`。

            - 条目一
            - 条目二

            ## 下载

            不应出现的下载内容
        """.trimIndent()
        assertEquals("本版为自由文本说明，含加粗与 代码。\n\n• 条目一\n• 条目二", UpdateCheck.extractReleaseNotes(body))
    }

    @Test
    fun enforces24hSuccessAnd6hFailureCooldowns() {
        val base = 1_700_000_000_000L
        assertTrue(UpdateCheck.isAutoCheckDue(0L, lastSucceeded = true, nowMs = base))

        // 成功：24 小时内冷却，满 24 小时到期。
        assertFalse(
            UpdateCheck.isAutoCheckDue(
                lastCheckAtMs = base,
                lastSucceeded = true,
                nowMs = base + UpdateCheck.SUCCESS_COOLDOWN_MS - 1L,
            ),
        )
        assertTrue(
            UpdateCheck.isAutoCheckDue(
                lastCheckAtMs = base,
                lastSucceeded = true,
                nowMs = base + UpdateCheck.SUCCESS_COOLDOWN_MS,
            ),
        )

        // 失败：6 小时内冷却，满 6 小时到期。
        assertFalse(
            UpdateCheck.isAutoCheckDue(
                lastCheckAtMs = base,
                lastSucceeded = false,
                nowMs = base + UpdateCheck.FAILURE_COOLDOWN_MS - 1L,
            ),
        )
        assertTrue(
            UpdateCheck.isAutoCheckDue(
                lastCheckAtMs = base,
                lastSucceeded = false,
                nowMs = base + UpdateCheck.FAILURE_COOLDOWN_MS,
            ),
        )

        // 系统时间回拨视为到期，不永久抑制。
        assertTrue(
            UpdateCheck.isAutoCheckDue(
                lastCheckAtMs = base + 10_000L,
                lastSucceeded = true,
                nowMs = base,
            ),
        )
    }

    @Test
    fun roundTripsCachedUpdateAndDropsUntrustedUrl() {
        val validFile = "kemaolife-mobile_0.8.1_android_arm64-v8a.apk"
        val validUrl = "https://github.com/EchoPing07/kemaolife/releases/download/v0.8.1/$validFile"
        val cache = UpdateCheck.CachedUpdate(
            version = "0.8.1",
            notes = "• 修复问题",
            abi = "arm64-v8a",
            fileName = validFile,
            downloadUrl = validUrl,
            sizeBytes = 12_345_678L,
        )
        val decoded = UpdateCheck.CachedUpdate.fromJson(cache.toJson())
        assertEquals(cache, decoded)

        val tampered = UpdateCheck.CachedUpdate(
            version = "0.8.1",
            notes = "• 修复问题",
            abi = "arm64-v8a",
            fileName = validFile,
            downloadUrl = "https://evil.example.com/$validFile",
            sizeBytes = 12_345_678L,
        )
        val decodedTampered = UpdateCheck.CachedUpdate.fromJson(tampered.toJson())
        assertNotNull(decodedTampered)
        assertEquals("0.8.1", decodedTampered?.version)
        assertNull(decodedTampered?.downloadUrl)
        assertNull(decodedTampered?.fileName)
    }

    @Test
    fun formatsFileSizes() {
        assertEquals("", UpdateCheck.formatFileSize(0L))
        assertEquals("512 B", UpdateCheck.formatFileSize(512L))
        assertEquals("100 KB", UpdateCheck.formatFileSize(100L * 1024L))
        assertEquals("14.5 MB", UpdateCheck.formatFileSize((14.5 * 1024 * 1024).toLong()))
    }
}
