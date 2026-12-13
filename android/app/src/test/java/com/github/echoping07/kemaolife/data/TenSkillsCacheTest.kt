package com.github.echoping07.kemaolife.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 十项全能展示镜像单测：验证白名单字段往返、版本失效与隐私隔离（P1 / P2 / P6）。
 */
class TenSkillsCacheTest {

    private val sampleReport = TenSkillsReport(
        syncedAt = "2026-12-13T12:00:00+08:00",
        summary = TenSkillsSummary(
            baseScore = 60.0,
            totalScore = 175.5,
            metCount = 4,
            moduleCount = 5,
            rank = TenSkillsRank(
                school = "120/8000",
                college = "18/900",
                grade = "22/2000",
                major = "5/180",
                classRank = "2/45",
            ),
            modules = listOf(
                TenSkillsModule(
                    key = "dy",
                    name = "德育",
                    bonus = 35.0,
                    deduction = 0.0,
                    total = 35.0,
                    scoreLine = 32.0,
                    met = true,
                    deficit = 0.0,
                    statusText = "已达标",
                ),
                TenSkillsModule(
                    key = "ty",
                    name = "体育",
                    bonus = 24.0,
                    deduction = 2.0,
                    total = 22.0,
                    scoreLine = 30.0,
                    met = false,
                    deficit = 8.0,
                    statusText = "未达标",
                ),
            ),
        ),
        warning = TenSkillsWarning(
            asOfDate = "2026-12-13",
            classCompletedCount = 12,
            classCompletedPercent = "26.7%",
            stage = "大二",
            missingScores = listOf("体育差 8 分"),
            missingRequired = listOf("体质健康测试"),
            summaryText = "体育差 8 分，尚有 1 项必修未完成",
        ),
        moduleFilter = "体育",
        kindFilter = "required",
        regularCount = 1,
        requiredCount = 1,
        items = listOf(
            TenSkillsItem(
                kind = "regular",
                module = "德育",
                subCategory = "志愿服务",
                direction = "加分",
                name = "校运会志愿服务",
                activity = "秋季校运会",
                level = "校级",
                award = "优秀志愿者",
                note = "表现突出",
                score = 5.0,
                awardedAt = "2026-11-10",
                source = "第二课堂",
            ),
            TenSkillsItem(
                kind = "required",
                module = "体育",
                subCategory = "必修项目",
                direction = "",
                name = "校园跑达标",
                score = 0.0,
                awardedAt = "2026-10-20",
            ),
        ),
    )

    @Test
    fun `十项全能镜像往返保留总览排名预警与明细并重置筛选条件`() {
        val raw = TenSkillsCache.encode(sampleReport)
        val decoded = requireNotNull(TenSkillsCache.decode(raw))

        assertEquals("2026-12-13T12:00:00+08:00", decoded.syncedAt)
        assertEquals(175.5, decoded.summary.totalScore, 1e-9)
        assertEquals(60.0, decoded.summary.baseScore, 1e-9)
        assertEquals(4, decoded.summary.metCount)
        assertEquals(5, decoded.summary.moduleCount)
        assertEquals("120/8000", decoded.summary.rank.school)
        assertEquals("2/45", decoded.summary.rank.classRank)
        assertEquals(2, decoded.summary.modules.size)
        assertTrue(decoded.summary.modules[0].met)
        assertFalse(decoded.summary.modules[1].met)
        assertEquals(8.0, decoded.summary.modules[1].deficit, 1e-9)

        assertEquals("2026-12-13", decoded.warning.asOfDate)
        assertEquals(12, decoded.warning.classCompletedCount)
        assertEquals("26.7%", decoded.warning.classCompletedPercent)
        assertEquals(listOf("体育差 8 分"), decoded.warning.missingScores)
        assertEquals(listOf("体质健康测试"), decoded.warning.missingRequired)

        // 冷启动镜像始终代表未筛选态。
        assertEquals("", decoded.moduleFilter)
        assertEquals("all", decoded.kindFilter)
        assertEquals(2, decoded.items.size)
        assertEquals("校运会志愿服务", decoded.items[0].name)
        assertEquals(5.0, decoded.items[0].score, 1e-9)
        assertEquals("required", decoded.items[1].kind)
    }

    @Test
    fun `旧版本与损坏内容返回 null`() {
        val raw = TenSkillsCache.encode(sampleReport)
        assertNull(TenSkillsCache.decode(raw.replace("\"version\":${TenSkillsCache.VERSION}", "\"version\":99")))
        assertNull(TenSkillsCache.decode(""))
        assertNull(TenSkillsCache.decode("{"))
        assertNull(TenSkillsCache.decode("{}"))
        assertNull(TenSkillsCache.decode("""{"version":1,"summary":{}}"""))
    }

    @Test
    fun `十项全能镜像严禁含Cookie凭据学号姓名或学生GUID`() {
        val raw = TenSkillsCache.encode(sampleReport)
        for (forbidden in listOf("cookie", "Cookie", "studentId", "stuCard", "guid", "GUID", "password", "AspNetCore")) {
            assertFalse("forbidden token $forbidden found in $raw", raw.contains(forbidden))
        }
    }
}
