package com.github.echoping07.kemaolife.ui

import com.github.echoping07.kemaolife.data.ClassroomReport
import com.github.echoping07.kemaolife.data.ClassroomSlot
import com.github.echoping07.kemaolife.data.DaySchedule
import com.github.echoping07.kemaolife.data.TenSkillsRank
import com.github.echoping07.kemaolife.data.TenSkillsWarning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClassroomAndTenSkillsLayoutTest {

    @Test
    fun `defaultClassroomSlotForTime aligns with school bell schedule cutoffs`() {
        assertEquals("0102", defaultClassroomSlotForTime(8, 0))
        assertEquals("0102", defaultClassroomSlotForTime(9, 59))
        assertEquals("0304", defaultClassroomSlotForTime(10, 0))
        assertEquals("0304", defaultClassroomSlotForTime(11, 49))
        assertEquals("0506", defaultClassroomSlotForTime(11, 50))
        assertEquals("0708", defaultClassroomSlotForTime(15, 20))
        assertEquals("0910", defaultClassroomSlotForTime(16, 50))
        assertEquals("1112", defaultClassroomSlotForTime(19, 50))
        assertEquals("0102", defaultClassroomSlotForTime(21, 20))
    }

    @Test
    fun `resolveClassroomInitialDraft uses week mode in semester and date mode otherwise`() {
        val inTermDay = DaySchedule(
            date = "2026-12-10",
            week = 14,
            weekday = 4,
            weekdayCn = "四",
            inSemester = true,
            entries = emptyList(),
        )
        val weekDraft = resolveClassroomInitialDraft(
            todayDay = inTermDay,
            currentWeek = 14,
            todayDate = "2026-12-10",
            todayWeekday = 4,
            hour = 10,
            minute = 30,
        )
        assertEquals(ClassroomQueryMode.WEEK, weekDraft.mode)
        assertEquals(14, weekDraft.week)
        assertEquals(4, weekDraft.weekday)
        assertEquals(listOf("0304"), weekDraft.slots)

        val dateDraft = resolveClassroomInitialDraft(
            todayDay = null,
            currentWeek = null,
            todayDate = "2026-08-01",
            todayWeekday = 6,
            hour = 14,
            minute = 15,
        )
        assertEquals(ClassroomQueryMode.DATE, dateDraft.mode)
        assertEquals("2026-08-01", dateDraft.date)
        assertEquals(listOf("0506"), dateDraft.slots)
    }

    @Test
    fun `toggleClassroomSlot preserves canonical ordering and toggles selection`() {
        val step1 = toggleClassroomSlot(listOf("0506"), "0102")
        assertEquals(listOf("0102", "0506"), step1)
        val step2 = toggleClassroomSlot(step1, "0304")
        assertEquals(listOf("0102", "0304", "0506"), step2)
        val step3 = toggleClassroomSlot(step2, "0304")
        assertEquals(listOf("0102", "0506"), step3)
    }

    @Test
    fun `classroomTimeSummary and isValidIsoDate format and validate cleanly`() {
        val weekReport = ClassroomReport(
            mode = "week",
            week = 8,
            weekday = 3,
            slots = listOf(ClassroomSlot("0102", "第一大节"), ClassroomSlot("0304", "第二大节")),
        )
        assertEquals("第8周 · 周三 · 第1节、第2节", classroomTimeSummary(weekReport))

        val dateReport = ClassroomReport(
            mode = "date",
            date = "2026-12-13",
            slots = listOf(ClassroomSlot("0910", "第五大节")),
        )
        assertEquals("2026-12-13 · 第5节", classroomTimeSummary(dateReport))

        assertTrue(isValidIsoDate("2026-12-13"))
        assertFalse(isValidIsoDate("2026-13-01"))
        assertFalse(isValidIsoDate("2026/12/13"))
    }

    @Test
    fun `tenSkills presentation helpers clamp ratios and format badges`() {
        assertEquals(0.8f, tenSkillsMetFraction(4, 5), 1e-6f)
        assertEquals(1f, tenSkillsMetFraction(6, 5), 1e-6f)
        assertEquals(0f, tenSkillsMetFraction(-1, 5), 1e-6f)

        assertEquals(0.5f, tenSkillsModuleProgress(16.0, 32.0), 1e-6f)
        assertEquals(1f, tenSkillsModuleProgress(45.0, 32.0), 1e-6f)
        assertEquals(0f, tenSkillsModuleProgress(0.0, 0.0), 1e-6f)

        val ranks = tenSkillsRankEntries(
            TenSkillsRank(school = "10/5000", college = "", grade = "3/1000", major = "", classRank = "1/40"),
        )
        assertEquals(listOf("全校" to "10/5000", "年级" to "3/1000", "班级" to "1/40"), ranks)

        assertFalse(tenSkillsHasWarning(TenSkillsWarning()))
        assertTrue(tenSkillsHasWarning(TenSkillsWarning(missingScores = listOf("体育差 4 分"))))
        assertTrue(tenSkillsHasWarning(TenSkillsWarning(missingRequired = listOf("体测"))))

        assertEquals("175.5", formatTenSkillsScore(175.50))
        assertEquals("60", formatTenSkillsScore(60.0))
        assertEquals("+5", formatTenSkillsItemBadge(5.0, "加分", "regular"))
        assertEquals("-2.5", formatTenSkillsItemBadge(2.5, "扣分", "regular"))
        assertEquals("必修", formatTenSkillsItemBadge(0.0, "", "required"))
        assertTrue(isTenSkillsDeduction(2.0, "扣分"))
        assertTrue(isTenSkillsDeduction(-1.0, ""))
        assertFalse(isTenSkillsDeduction(3.0, "加分"))
    }
}
