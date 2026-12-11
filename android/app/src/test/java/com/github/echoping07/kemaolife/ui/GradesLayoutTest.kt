package com.github.echoping07.kemaolife.ui

import com.github.echoping07.kemaolife.data.GradeItem
import com.github.echoping07.kemaolife.data.GradeTermSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 成绩页分组与展示刻度的纯函数测试。
 *
 * 只覆盖「学期文本拆解 / 相邻同学期合并 / GPA 弧比例」三段呈现计算；
 * 成绩筛选与排序口径唯一来源是 Go 侧 `grades.Query`（AGENTS A3），这里不重复实现。
 */
class GradesLayoutTest {
    private fun item(
        term: String,
        name: String,
    ) = GradeItem(
        term = term,
        courseCode = "",
        courseName = name,
    )

    @Test
    fun `term id is split into years and index`() {
        assertEquals(
            GradeTermParts(startYear = "2024", endYear = "2025", index = "1"),
            parseGradeTerm("2024-2025-1"),
        )
        assertEquals(
            GradeTermParts(startYear = "2025", endYear = "2026", index = "2"),
            parseGradeTerm(" 2025-2026-2 "),
        )
    }

    @Test
    fun `unparsable term falls back to raw text`() {
        assertNull(parseGradeTerm(""))
        assertNull(parseGradeTerm("2024-2025"))
        assertNull(parseGradeTerm("2024-2025-0"))
        assertNull(parseGradeTerm("2024-2025-12"))
        assertNull(parseGradeTerm("2024-2026-1"))
        assertNull(parseGradeTerm("第一学期"))
    }

    @Test
    fun `gpa fraction is clamped into unit range`() {
        assertEquals(0.5f, gradeGpaFraction(2.5), 1e-6f)
        assertEquals(1f, gradeGpaFraction(5.0), 1e-6f)
        // 超满刻度与负值都钳住，弧不会画出界。
        assertEquals(1f, gradeGpaFraction(5.4), 1e-6f)
        assertEquals(0f, gradeGpaFraction(-1.0), 1e-6f)
        assertEquals(0f, gradeGpaFraction(Double.NaN), 1e-6f)
        assertEquals(0f, gradeGpaFraction(3.0, fullScale = 0.0), 1e-6f)
    }

    @Test
    fun `adjacent same-term items merge into one group`() {
        val groups =
            groupGradesByTerm(
                listOf(
                    item("2025-2026-2", "A"),
                    item("2025-2026-2", "B"),
                    item("2025-2026-1", "C"),
                ),
            )
        assertEquals(2, groups.size)
        assertEquals("2025-2026-2", groups[0].term)
        assertEquals(listOf("A", "B"), groups[0].items.map { it.courseName })
        assertEquals("2025-2026-1", groups[1].term)
        assertEquals(listOf("C"), groups[1].items.map { it.courseName })
    }

    @Test
    fun `group subtotals come from go term summaries`() {
        // 门数与学分都取 Go 侧小计，不在 Kotlin 侧重算：筛掉未评教后的口径以此为准。
        val groups =
            groupGradesByTerm(
                items =
                    listOf(
                        item("2025-2026-2", "A"),
                        item("2025-2026-2", "B"),
                        item("2025-2026-1", "C"),
                    ),
                termSummaries =
                    listOf(
                        GradeTermSummary(term = "2025-2026-2", courseCount = 2, credits = 6.5),
                        GradeTermSummary(term = "2025-2026-1", courseCount = 1, credits = 3.0),
                    ),
            )
        assertEquals(2, groups[0].courseCount)
        assertEquals(6.5, groups[0].credits!!, 1e-9)
        assertEquals(1, groups[1].courseCount)
        assertEquals(3.0, groups[1].credits!!, 1e-9)
    }

    @Test
    fun `missing term summary falls back to item count without credits`() {
        // 老缓存没有 termSummaries：门数回落为块内条数，学分留空（分组头不显示学分药丸）。
        val groups =
            groupGradesByTerm(
                items =
                    listOf(
                        item("2025-2026-2", "A"),
                        item("2025-2026-2", "B"),
                        item("2025-2026-1", "C"),
                    ),
                termSummaries = listOf(GradeTermSummary(term = "2025-2026-1", courseCount = 1, credits = 3.0)),
            )
        assertEquals(2, groups[0].courseCount)
        assertNull(groups[0].credits)
        assertEquals(3.0, groups[1].credits!!, 1e-9)
    }

    @Test
    fun `blank term summary key still matches blank term group`() {
        // 空学期标识的条目归到同一个空串块，Go 侧小计也以空串为键，两边必须对得上。
        val groups =
            groupGradesByTerm(
                items = listOf(item("", "A"), item("", "B")),
                termSummaries = listOf(GradeTermSummary(term = "", courseCount = 2, credits = 2.5)),
            )
        assertEquals(1, groups.size)
        assertEquals(2, groups[0].courseCount)
        assertEquals(2.5, groups[0].credits!!, 1e-9)
    }

    @Test
    fun `grouping keeps upstream order and never merges across gaps`() {
        // 上游已按学期降序 + 课程编号升序排好；分组只合并相邻块，不重排也不跨块合并。
        val groups =
            groupGradesByTerm(
                listOf(
                    item("2025-2026-2", "A"),
                    item("2025-2026-1", "B"),
                    item("2025-2026-2", "C"),
                ),
            )
        assertEquals(listOf("2025-2026-2", "2025-2026-1", "2025-2026-2"), groups.map { it.term })
        assertEquals(listOf("A", "B", "C"), groups.flatMap { group -> group.items.map { it.courseName } })
    }

    @Test
    fun `empty input yields no groups`() {
        assertEquals(emptyList<GradeTermGroup>(), groupGradesByTerm(emptyList()))
    }

    @Test
    fun `blank term items stay in one unnamed group`() {
        val groups = groupGradesByTerm(listOf(item("", "A"), item("", "B")))
        assertEquals(1, groups.size)
        assertEquals("", groups[0].term)
        assertEquals(2, groups[0].items.size)
    }
}
