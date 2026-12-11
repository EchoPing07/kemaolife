package com.github.echoping07.kemaolife.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 课程成绩展示镜像（docs/android.md「缓存优先与触发策略」）：
 * 与课表/电费镜像同口径，只写 UI 必需字段，不含 Cookie / 凭据 / 学号 / 教务内部 ID。
 */
class GradesCacheTest {

    private val sampleReport = GradeReport(
        syncedAt = "2026-12-10T12:00:00+08:00",
        summary = GradeSummary(
            courseCount = 2,
            totalCredits = 5.0,
            gpa = 3.45,
            weightedAvg = 85.0,
            avgScore = 85.0,
            statsAt = "2026-12-10 12:00:00",
            gpaNote = "教务官方统计说明",
        ),
        terms = listOf("2025-2026-2", "2025-2026-1"),
        term = "",
        onlyFailed = false,
        termCourseCount = 2,
        termCredits = 5.0,
        termSummaries = listOf(
            GradeTermSummary(term = "2025-2026-2", courseCount = 1, credits = 3.0),
            GradeTermSummary(term = "2025-2026-1", courseCount = 1, credits = 2.0),
        ),
        items = listOf(
            GradeItem(
                term = "2025-2026-2",
                courseCode = "CS101",
                courseName = "程序设计",
                department = "计算机学院",
                score = 90.0,
                scoreText = "90",
                gpa = 4.0,
                credit = 3.0,
                hours = 48.0,
                examMethod = "考试",
                examNature = "正常考试",
                courseAttr = "必修",
                courseNature = "专业必修课",
                evalRequired = false,
                passed = true,
            ),
            GradeItem(
                term = "2025-2026-1",
                courseCode = "PE101",
                courseName = "体育",
                department = "体育部",
                score = 88.0,
                scoreText = "88",
                gpa = 3.8,
                credit = 2.0,
                hours = 32.0,
                examMethod = "考查",
                examNature = "正常考试",
                courseAttr = "必修",
                courseNature = "公共必修课",
                evalRequired = true,
                passed = true,
            ),
        ),
    )

    @Test
    fun `成绩镜像往返保留汇总与课程明细且屏蔽未评教`() {
        val raw = GradesCache.encode(sampleReport)
        val decoded = requireNotNull(GradesCache.decode(raw))

        assertEquals("2026-12-10T12:00:00+08:00", decoded.syncedAt)
        assertEquals(3.45, decoded.summary.gpa, 1e-9)
        assertEquals(5.0, decoded.summary.totalCredits, 1e-9)
        assertEquals(2, decoded.summary.courseCount)
        assertEquals(listOf("2025-2026-2", "2025-2026-1"), decoded.terms)
        assertEquals(2, decoded.items.size)
        assertEquals(listOf("2025-2026-2", "2025-2026-1"), decoded.termSummaries.map { it.term })
        assertEquals(3.0, decoded.termSummaries[0].credits, 1e-9)

        val first = decoded.items[0]
        assertEquals("程序设计", first.courseName)
        assertEquals(90.0, first.score!!, 1e-9)
        assertTrue(first.passed)

        val evalItem = decoded.items[1]
        assertTrue(evalItem.evalRequired)
        assertNull(evalItem.score)
        assertEquals("请评教", evalItem.scoreText)
        assertEquals(0.0, evalItem.gpa, 1e-9)
        assertFalse(evalItem.passed)
    }

    @Test
    fun `旧版本与损坏内容必须失效`() {
        val raw = GradesCache.encode(sampleReport)
        assertNull(GradesCache.decode(raw.replace("\"version\":${GradesCache.VERSION}", "\"version\":99")))
        assertNull(GradesCache.decode(""))
        assertNull(GradesCache.decode("{"))
        assertNull(GradesCache.decode("{}"))
        assertNull(GradesCache.decode("""{"version":1,"summary":{}}"""))
    }

    @Test
    fun `镜像不含Cookie凭据或教务内部ID`() {
        val raw = GradesCache.encode(sampleReport)
        for (forbidden in listOf("cookie", "Cookie", "studentId", "xs0101id", "cj0708id", "jx0404id")) {
            assertFalse("forbidden key $forbidden found in $raw", raw.contains(forbidden))
        }
        val legacy = JSONObject()
            .put("version", GradesCache.VERSION)
            .put("syncedAt", "2026-12-10T12:00:00+08:00")
            .put("summary", JSONObject())
            .put("items", JSONArray())
        val empty = requireNotNull(GradesCache.decode(legacy.toString()))
        assertTrue(empty.items.isEmpty())
        // 老镜像没有 termSummaries：按缺省处理，不在 Kotlin 侧补算。
        assertTrue(empty.termSummaries.isEmpty())
    }
}
