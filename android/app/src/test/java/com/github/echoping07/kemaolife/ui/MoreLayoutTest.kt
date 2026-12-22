package com.github.echoping07.kemaolife.ui

import com.github.echoping07.kemaolife.data.CampusState
import com.github.echoping07.kemaolife.data.CampusStatus
import com.github.echoping07.kemaolife.data.Credentials
import com.github.echoping07.kemaolife.data.DayUsage
import com.github.echoping07.kemaolife.data.ElectricityReport
import com.github.echoping07.kemaolife.data.ElectricityStatus
import com.github.echoping07.kemaolife.data.ElectricityUsage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 速览页电费 14 天趋势窗与校园网 Bento 动作/接入详情的纯呈现辅助函数测试。
 */
class MoreLayoutTest {

    @Test
    fun `electricity chart window keeps latest 14 days and picks peak`() {
        val days = (1..20).map { day ->
            val dd = day.toString().padStart(2, '0')
            // 让第 12 天（窗口内索引 5）成为峰值，验证切片后的峰值下标相对于窗口而非原列表。
            val use = if (day == 12) 9.6 else day * 0.3
            DayUsage(date = "2026-12-$dd", use = use)
        }

        val window = buildElectricityChartWindow(days)

        assertEquals(14, window.days.size)
        assertEquals("2026-12-07", window.days.first().date)
        assertEquals("2026-12-20", window.days.last().date)
        assertEquals(13, window.defaultSelectedIndex)
        assertEquals(5, window.peakIndex)
        assertEquals("2026-12-12", window.peakDay?.date)
        assertEquals(9.6, window.maxUse, 1e-9)
        assertEquals(-1, window.todayIndex)
    }

    @Test
    fun `electricity chart window appends today as 15th bar and selects it`() {
        val days = (1..18).map { day ->
            val dd = day.toString().padStart(2, '0')
            DayUsage(date = "2026-12-$dd", use = day * 0.2)
        }

        val window = buildElectricityChartWindow(
            days = days,
            todayUse = 4.5,
            collectedAt = "2026-12-19T19:45:08+08:00",
        )

        assertEquals(15, window.days.size)
        assertEquals("2026-12-05", window.days.first().date)
        assertEquals("2026-12-19", window.days.last().date)
        assertEquals(4.5, window.days.last().use, 1e-9)
        assertEquals(14, window.todayIndex)
        assertEquals(14, window.defaultSelectedIndex)
        assertEquals(14, window.peakIndex)
    }

    @Test
    fun `electricity chart window skips duplicate or invalid today entry`() {
        val days = listOf(DayUsage("2026-12-18", 2.0), DayUsage("2026-12-19", 3.0))

        // 日期已在 usage.days 中，不重复追加。
        val dup = buildElectricityChartWindow(days, todayUse = 3.5, collectedAt = "2026-12-19T10:00:00+08:00")
        assertEquals(2, dup.days.size)
        assertEquals(-1, dup.todayIndex)

        // collectedAt 无合法日期，不追加。
        val badDate = buildElectricityChartWindow(days, todayUse = 3.5, collectedAt = "not-a-date")
        assertEquals(2, badDate.days.size)
        assertEquals(-1, badDate.todayIndex)

        // todayUse 为 null 或非有限值，不追加。
        assertEquals(days, appendTodayUsage(days, null, "2026-12-20T10:00:00+08:00"))
        assertEquals(days, appendTodayUsage(days, Double.NaN, "2026-12-20T10:00:00+08:00"))
    }

    @Test
    fun `electricity chart window handles empty and all-zero days`() {
        val empty = buildElectricityChartWindow(emptyList())
        assertTrue(empty.days.isEmpty())
        assertEquals(-1, empty.defaultSelectedIndex)
        assertEquals(-1, empty.peakIndex)
        assertNull(empty.peakDay)

        val zeros = listOf(
            DayUsage("2026-12-01", 0.0),
            DayUsage("2026-12-02", 0.0),
        )
        val zeroWindow = buildElectricityChartWindow(zeros)
        assertEquals(2, zeroWindow.days.size)
        assertEquals(-1, zeroWindow.peakIndex)
        assertNull(zeroWindow.peakDay)
        assertEquals(0f, electricityBarRatio(0.0, zeroWindow.maxUse), 1e-6f)
    }

    @Test
    fun `electricity bar ratio clamps tiny positive usage to visible floor`() {
        assertEquals(0.12f, electricityBarRatio(0.01, 10.0), 1e-6f)
        assertEquals(0.5f, electricityBarRatio(5.0, 10.0), 1e-6f)
        assertEquals(1f, electricityBarRatio(12.0, 10.0), 1e-6f)
        assertEquals(0f, electricityBarRatio(Double.NaN, 10.0), 1e-6f)
    }

    @Test
    fun `sparse days center bars with clamped width and hit test matches`() {
        val geometry = computeElectricityBarGeometry(
            totalWidth = 300f,
            count = 3,
            gap = 10f,
            maxBarWidth = 20f,
        )
        assertEquals(20f, geometry.barWidth, 1e-4f)
        // 内容总宽 = 3 * 20 + 2 * 10 = 80 -> 左右各留 110。
        assertEquals(110f, geometry.startOffset, 1e-4f)

        assertEquals(0, hitTestElectricityBarIndex(touchX = 0f, count = 3, geometry = geometry))
        assertEquals(0, hitTestElectricityBarIndex(touchX = 120f, count = 3, geometry = geometry))
        assertEquals(1, hitTestElectricityBarIndex(touchX = 150f, count = 3, geometry = geometry))
        assertEquals(2, hitTestElectricityBarIndex(touchX = 180f, count = 3, geometry = geometry))
        assertEquals(2, hitTestElectricityBarIndex(touchX = 299f, count = 3, geometry = geometry))
    }

    @Test
    fun `full 14-day window stretches across canvas width`() {
        val geometry = computeElectricityBarGeometry(
            totalWidth = 292f,
            count = 14,
            gap = 6f,
            maxBarWidth = 22f,
        )
        assertEquals(0f, geometry.startOffset, 1e-4f)
        assertEquals((292f - 13f * 6f) / 14f, geometry.barWidth, 1e-4f)
        assertEquals(13, hitTestElectricityBarIndex(touchX = 290f, count = 14, geometry = geometry))
    }

    @Test
    fun `shortMonthDay trims year prefix and preserves fallback`() {
        assertEquals("12-14", shortMonthDay("2026-12-14"))
        assertEquals("12-14", shortMonthDay(" 2026-12-14 08:00 "))
        assertEquals("12/14", shortMonthDay("12/14"))
        assertEquals("", shortMonthDay(""))
    }

    @Test
    fun `campus primary action switches between login and logout by state`() {
        assertEquals(CampusAction.LOGOUT, resolveCampusPrimaryAction(CampusState.ONLINE))
        assertEquals(CampusAction.LOGIN, resolveCampusPrimaryAction(CampusState.UNAUTH))
        assertEquals(CampusAction.LOGIN, resolveCampusPrimaryAction(CampusState.OFFLINE))
        assertEquals(CampusAction.LOGIN, resolveCampusPrimaryAction(null))
    }

    @Test
    fun `campus action row is hidden when offline, unknown, or wifi-skipped`() {
        assertTrue(shouldShowCampusActionRow(CampusState.ONLINE, skipped = false))
        assertTrue(shouldShowCampusActionRow(CampusState.UNAUTH, skipped = false))
        assertFalse(shouldShowCampusActionRow(CampusState.ONLINE, skipped = true))
        assertFalse(shouldShowCampusActionRow(CampusState.OFFLINE, skipped = false))
        assertFalse(shouldShowCampusActionRow(null, skipped = false))
    }

    @Test
    fun `electricity balance only mode triggers for qydkcz or null usage`() {
        val wanxiao = ElectricityReport(
            status = ElectricityStatus(
                roomName = "",
                balance = 30.0,
                unit = "度",
                collectedAt = "2026-12-22T12:00:00+08:00",
                dailyAvg = 3.0,
                estimatedDays = 10,
                provider = Credentials.ELECTRICITY_PROVIDER_WANXIAO,
            ),
            usage = ElectricityUsage("2026-12", 20.0, "2026-12-21", emptyList()),
        )
        assertFalse(isElectricityBalanceOnly(wanxiao))
        assertTrue(isElectricityBalanceOnly(wanxiao.copy(usage = null)))

        val qydkcz = wanxiao.copy(
            status = wanxiao.status.copy(provider = Credentials.ELECTRICITY_PROVIDER_QYDKCZ),
            usage = null,
        )
        assertTrue(isElectricityBalanceOnly(qydkcz))
    }

    @Test
    fun `campus access details detects any non-blank field`() {
        assertFalse(hasCampusAccessDetails(null))
        assertFalse(hasCampusAccessDetails(CampusStatus(CampusState.ONLINE, "", "")))
        assertTrue(
            hasCampusAccessDetails(
                CampusStatus(
                    state = CampusState.ONLINE,
                    errorMsg = "",
                    checkedAt = "",
                    vlan = "100",
                ),
            ),
        )
    }
}
