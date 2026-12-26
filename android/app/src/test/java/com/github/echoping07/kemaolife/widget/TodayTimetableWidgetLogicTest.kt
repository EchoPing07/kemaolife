package com.github.echoping07.kemaolife.widget

import com.github.echoping07.kemaolife.data.DaySchedule
import com.github.echoping07.kemaolife.data.Entry
import com.github.echoping07.kemaolife.ui.theme.courseBarColorArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class TodayTimetableWidgetLogicTest {
    private val tz = TimeZone.getTimeZone("Asia/Shanghai")

    private fun entry(
        name: String = "高等数学",
        periods: String = "1-2",
        time: String = "08:30~10:00",
        teacher: String = "张老师",
        location: String = "教学楼101(实训室)",
        shortLocation: String = "教学楼101",
    ) = Entry(
        name = name,
        periods = periods,
        time = time,
        teacher = teacher,
        location = location,
        shortLocation = shortLocation,
        weeksText = "1-16周",
    )

    private fun day(
        inSemester: Boolean = true,
        entries: List<Entry> = emptyList(),
    ) = DaySchedule(
        date = "2026-12-02",
        week = 14,
        weekday = 3,
        weekdayCn = "三",
        inSemester = inSemester,
        entries = entries,
    )

    private fun millisAt(
        year: Int,
        month1Based: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int = 0,
    ): Long =
        Calendar
            .getInstance(tz)
            .apply {
                set(year, month1Based - 1, day, hour, minute, second)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

    @Test
    fun `parseEndMinuteOfDay parses standard and hyphen formats`() {
        assertEquals(10 * 60, TodayTimetableWidgetLogic.parseEndMinuteOfDay("08:30~10:00"))
        assertEquals(16 * 60 + 50, TodayTimetableWidgetLogic.parseEndMinuteOfDay("15:30 - 16:50"))
        assertEquals(20 * 60 + 30, TodayTimetableWidgetLogic.parseEndMinuteOfDay("19:00-20:30"))
        assertEquals(24 * 60, TodayTimetableWidgetLogic.parseEndMinuteOfDay("22:00~24:00"))
        assertNull(TodayTimetableWidgetLogic.parseEndMinuteOfDay(""))
        assertNull(TodayTimetableWidgetLogic.parseEndMinuteOfDay("15:30"))
        assertNull(TodayTimetableWidgetLogic.parseEndMinuteOfDay("15:30~25:00"))
        assertNull(TodayTimetableWidgetLogic.parseEndMinuteOfDay("15:30~16:75"))
    }

    @Test
    fun `hides ended courses at exact end minute and preserves unparseable ones`() {
        val morning = entry(name = "早课", time = "08:30~10:00")
        val afternoon = entry(name = "下午课", time = "15:30~16:50")
        val unknown = entry(name = "未知时间课", time = "")
        val list = listOf(morning, afternoon, unknown)

        // 09:59 早课尚未结束
        assertEquals(
            listOf("早课", "下午课", "未知时间课"),
            TodayTimetableWidgetLogic.filterUpcomingEntries(list, 9 * 60 + 59).map { it.name },
        )
        // 10:00 整早课自动隐藏
        assertEquals(
            listOf("下午课", "未知时间课"),
            TodayTimetableWidgetLogic.filterUpcomingEntries(list, 10 * 60).map { it.name },
        )
        // 16:50 整下午课也自动隐藏，无法解析时间的保守保留
        assertEquals(
            listOf("未知时间课"),
            TodayTimetableWidgetLogic.filterUpcomingEntries(list, 16 * 60 + 50).map { it.name },
        )
    }

    @Test
    fun `buildState returns expected empty reasons`() {
        assertEquals(
            TodayWidgetState.Empty(TodayWidgetEmptyReason.NO_DATA),
            TodayTimetableWidgetLogic.buildState(null, 9 * 60, optimizeLocation = true, prefixLocationAt = true, isDark = false),
        )
        assertEquals(
            TodayWidgetState.Empty(TodayWidgetEmptyReason.NOT_IN_SEMESTER),
            TodayTimetableWidgetLogic.buildState(
                day(inSemester = false),
                9 * 60,
                optimizeLocation = true,
                prefixLocationAt = true,
                isDark = false,
            ),
        )
        assertEquals(
            TodayWidgetState.Empty(TodayWidgetEmptyReason.NO_CLASS_TODAY),
            TodayTimetableWidgetLogic.buildState(
                day(entries = emptyList()),
                9 * 60,
                optimizeLocation = true,
                prefixLocationAt = true,
                isDark = false,
            ),
        )
        assertEquals(
            TodayWidgetState.Empty(TodayWidgetEmptyReason.ALL_ENDED_TODAY),
            TodayTimetableWidgetLogic.buildState(
                day(entries = listOf(entry(time = "08:30~10:00"))),
                nowMinuteOfDay = 10 * 60,
                optimizeLocation = true,
                prefixLocationAt = true,
                isDark = false,
            ),
        )
    }

    @Test
    fun `buildState formats subtitle time and reuses course bar color`() {
        val state =
            TodayTimetableWidgetLogic.buildState(
                day = day(entries = listOf(entry(name = "数据结构", time = "15:30~16:50"))),
                nowMinuteOfDay = 14 * 60,
                optimizeLocation = true,
                prefixLocationAt = false,
                isDark = false,
            )
        assertTrue(state is TodayWidgetState.HasCourses)
        val item = (state as TodayWidgetState.HasCourses).items.single()
        assertEquals("数据结构", item.name)
        assertEquals("教学楼101 张老师", item.subtitle)
        assertEquals("15:30 - 16:50", item.timeText)
        assertEquals(courseBarColorArgb("数据结构", dark = false), item.barColorArgb)

        // 开启课室前显示@ 与关闭课室显示优化
        val stateWithAt =
            TodayTimetableWidgetLogic.buildState(
                day = day(entries = listOf(entry(name = "数据结构", time = "", periods = "7-8"))),
                nowMinuteOfDay = 14 * 60,
                optimizeLocation = false,
                prefixLocationAt = true,
                isDark = true,
            ) as TodayWidgetState.HasCourses
        assertEquals("@教学楼101(实训室) 张老师", stateWithAt.items.single().subtitle)
        assertEquals("第7-8节", stateWithAt.items.single().timeText)
        assertEquals(courseBarColorArgb("数据结构", dark = true), stateWithAt.items.single().barColorArgb)
    }

    @Test
    fun `nextRefreshTriggerMillis chains by class end time then rolls over to next day 00-01`() {
        val schedule =
            day(
                entries =
                    listOf(
                        entry(name = "课1", time = "08:30~10:00"),
                        entry(name = "课2", time = "15:30~16:50"),
                    ),
            )

        // 08:00 → 下一次刷新是 10:00:01
        assertEquals(
            millisAt(2026, 12, 2, 10, 0, 1),
            TodayTimetableWidgetLogic.nextRefreshTriggerMillis(
                schedule,
                millisAt(2026, 12, 2, 8, 0, 0),
                tz,
            ),
        )

        // 10:00:01 → 下一次刷新是 16:50:01
        assertEquals(
            millisAt(2026, 12, 2, 16, 50, 1),
            TodayTimetableWidgetLogic.nextRefreshTriggerMillis(
                schedule,
                millisAt(2026, 12, 2, 10, 0, 1),
                tz,
            ),
        )

        // 16:50:01 → 当天已无剩余课程，跳次日 00:01:00
        assertEquals(
            millisAt(2026, 12, 3, 0, 1, 0),
            TodayTimetableWidgetLogic.nextRefreshTriggerMillis(
                schedule,
                millisAt(2026, 12, 2, 16, 50, 1),
                tz,
            ),
        )

        // 无数据时也跳次日 00:01:00
        assertEquals(
            millisAt(2026, 12, 3, 0, 1, 0),
            TodayTimetableWidgetLogic.nextRefreshTriggerMillis(
                null,
                millisAt(2026, 12, 2, 9, 0, 0),
                tz,
            ),
        )
    }

    @Test
    fun `header date and weekday format match M-d and 周X`() {
        val ts = millisAt(2026, 12, 2, 12, 30, 0) // 2026-12-02 是周三
        assertEquals("12.2", TodayTimetableWidgetLogic.formatHeaderDate(ts, tz))
        assertEquals("周三", TodayTimetableWidgetLogic.formatHeaderWeekday(ts, tz))
    }

    @Test
    fun `header title appends current week only when in semester with positive week`() {
        assertEquals(
            "课程表 · 第14周",
            TodayTimetableWidgetLogic.formatHeaderTitle("课程表", day(inSemester = true)),
        )
        assertEquals(
            "课程表",
            TodayTimetableWidgetLogic.formatHeaderTitle("课程表", day(inSemester = false)),
        )
        assertEquals(
            "课程表",
            TodayTimetableWidgetLogic.formatHeaderTitle("课程表", null),
        )
        assertEquals(
            "课程表",
            TodayTimetableWidgetLogic.formatHeaderTitle(
                "课程表",
                day(inSemester = true).copy(week = 0),
            ),
        )
    }

    @Test
    fun `course bar colors are vivid and clearly distinguishable in light and dark modes`() {
        // 覆盖全部 16 个散列桶
        val names = (0 until 128).map { "课程$it" }
        val lightColors = names.map { courseBarColorArgb(it, dark = false) }.distinct()
        val darkColors = names.map { courseBarColorArgb(it, dark = true) }.distinct()

        assertEquals(16, lightColors.size)
        assertEquals(16, darkColors.size)

        fun hslLightnessAndSaturation(argb: Int): Pair<Float, Float> {
            val r = ((argb ushr 16) and 0xFF) / 255f
            val g = ((argb ushr 8) and 0xFF) / 255f
            val b = (argb and 0xFF) / 255f
            val max = maxOf(r, g, b)
            val min = minOf(r, g, b)
            val l = (max + min) / 2f
            val d = max - min
            val s = if (d == 0f) 0f else d / (1f - kotlin.math.abs(2f * l - 1f))
            return l to s
        }

        for (c in lightColors) {
            assertEquals(0xFF, (c ushr 24) and 0xFF)
            val (l, s) = hslLightnessAndSaturation(c)
            assertTrue("浅色竖条明度过低会接近黑色: #${Integer.toHexString(c)} (L=$l)", l in 0.42f..0.72f)
            assertTrue("浅色竖条饱和度不足: #${Integer.toHexString(c)} (S=$s)", s >= 0.45f)
        }
        for (c in darkColors) {
            assertEquals(0xFF, (c ushr 24) and 0xFF)
            val (l, s) = hslLightnessAndSaturation(c)
            assertTrue("深色竖条明度应清晰且不泛白: #${Integer.toHexString(c)} (L=$l)", l in 0.55f..0.82f)
            assertTrue("深色竖条饱和度不足: #${Integer.toHexString(c)} (S=$s)", s >= 0.50f)
        }
    }

    @Test
    fun `evaluateWidgetPinPostCheck distinguishes added prompt and silent drop`() {
        // 收到显式成功回调 → 已确认添加
        assertEquals(
            WidgetPinPostCheck.CONFIRMED_ADDED,
            evaluateWidgetPinPostCheck(
                callbackReceived = true,
                beforeWidgetIds = setOf(10),
                afterWidgetIds = setOf(10),
                isActivityResumed = true,
                hasWindowFocus = true,
            ),
        )
        // 无回调但小组件 ID 新增（典型米系静默添加）→ 已确认添加
        assertEquals(
            WidgetPinPostCheck.CONFIRMED_ADDED,
            evaluateWidgetPinPostCheck(
                callbackReceived = false,
                beforeWidgetIds = setOf(10),
                afterWidgetIds = setOf(10, 11),
                isActivityResumed = true,
                hasWindowFocus = true,
            ),
        )
        // 采样时刻窗口仍失焦或非 Resumed → 系统确认框正在显示
        assertEquals(
            WidgetPinPostCheck.SYSTEM_PROMPT_SHOWN,
            evaluateWidgetPinPostCheck(
                callbackReceived = false,
                beforeWidgetIds = setOf(10),
                afterWidgetIds = setOf(10),
                isActivityResumed = true,
                hasWindowFocus = false,
            ),
        )
        assertEquals(
            WidgetPinPostCheck.SYSTEM_PROMPT_SHOWN,
            evaluateWidgetPinPostCheck(
                callbackReceived = false,
                beforeWidgetIds = emptySet(),
                afterWidgetIds = emptySet(),
                isActivityResumed = false,
                hasWindowFocus = true,
            ),
        )
        // 采样时刻仍在 Resumed 且持焦点，且无回调/无新 ID（ColorOS AddItemActivity 闪退拦截）→ 触发手动引导
        assertEquals(
            WidgetPinPostCheck.SILENTLY_IGNORED,
            evaluateWidgetPinPostCheck(
                callbackReceived = false,
                beforeWidgetIds = setOf(10),
                afterWidgetIds = setOf(10),
                isActivityResumed = true,
                hasWindowFocus = true,
            ),
        )
    }

    @Test
    fun `resolveTodayWidgetSizeMode and header title adapt to narrow 3col 4col and tall sizes`() {
        assertEquals(TodayWidgetSizeMode.COMPACT_NARROW, TodayTimetableWidgetLogic.resolveTodayWidgetSizeMode(175, 165))
        assertEquals(TodayWidgetSizeMode.TWO_ROW_3COL, TodayTimetableWidgetLogic.resolveTodayWidgetSizeMode(264, 165))
        assertEquals(TodayWidgetSizeMode.TWO_ROW_4COL, TodayTimetableWidgetLogic.resolveTodayWidgetSizeMode(360, 165))
        assertEquals(TodayWidgetSizeMode.TWO_ROW_4COL, TodayTimetableWidgetLogic.resolveTodayWidgetSizeMode(0, 0))
        assertEquals(TodayWidgetSizeMode.TALL, TodayTimetableWidgetLogic.resolveTodayWidgetSizeMode(264, 240))

        assertEquals(
            "第14周",
            TodayTimetableWidgetLogic.formatHeaderTitleForSize(
                baseTitle = "课程表",
                compactBaseTitle = "课表",
                day = day(inSemester = true),
                sizeMode = TodayWidgetSizeMode.COMPACT_NARROW,
            ),
        )
        assertEquals(
            "课表",
            TodayTimetableWidgetLogic.formatHeaderTitleForSize(
                baseTitle = "课程表",
                compactBaseTitle = "课表",
                day = day(inSemester = false),
                sizeMode = TodayWidgetSizeMode.COMPACT_NARROW,
            ),
        )
        assertEquals(
            "课程表 · 第14周",
            TodayTimetableWidgetLogic.formatHeaderTitleForSize(
                baseTitle = "课程表",
                compactBaseTitle = "课表",
                day = day(inSemester = true),
                sizeMode = TodayWidgetSizeMode.TWO_ROW_3COL,
            ),
        )
    }

    @Test
    fun `buildNextClassState selects first upcoming course and splits location and time`() {
        val schedule =
            day(
                entries =
                    listOf(
                        entry(name = "早课", time = "08:30~10:00", shortLocation = "1号楼101"),
                        entry(name = "下节高数", time = "10:20~11:50", shortLocation = "2号楼205"),
                        entry(name = "下午课", time = "14:00~15:30", shortLocation = "3号楼301"),
                    ),
            )

        val next =
            TodayTimetableWidgetLogic.buildNextClassState(
                day = schedule,
                nowMinuteOfDay = 10 * 60 + 5,
                optimizeLocation = true,
                prefixLocationAt = true,
                isDark = false,
            )
        assertTrue(next is NextClassWidgetState.HasNext)
        next as NextClassWidgetState.HasNext
        assertEquals("下节高数", next.name)
        assertEquals("@2号楼205", next.locationText)
        assertEquals("10:20 - 11:50", next.timeText)

        assertEquals(
            NextClassWidgetState.Empty(TodayWidgetEmptyReason.ALL_ENDED_TODAY),
            TodayTimetableWidgetLogic.buildNextClassState(
                day = schedule,
                nowMinuteOfDay = 15 * 60 + 30,
                optimizeLocation = true,
                prefixLocationAt = true,
                isDark = false,
            ),
        )
        assertEquals(
            NextClassWidgetState.Empty(TodayWidgetEmptyReason.NO_CLASS_TODAY),
            TodayTimetableWidgetLogic.buildNextClassState(
                day = day(entries = emptyList()),
                nowMinuteOfDay = 9 * 60,
                optimizeLocation = true,
                prefixLocationAt = true,
                isDark = false,
            ),
        )
    }

    @Test
    fun `buildUpcomingState handles week number tomorrow weekend lookahead and empty states`() {
        val fridayMillis = millisAt(2026, 12, 18, 19, 20, 0) // 周五晚上，今天已无课
        val friday =
            DaySchedule(
                date = "2026-12-18",
                week = 16,
                weekday = 5,
                weekdayCn = "五",
                inSemester = true,
                entries = listOf(entry(name = "树木学", time = "11:00~12:00")),
            )
        val saturday =
            DaySchedule(
                date = "2026-12-19",
                week = 16,
                weekday = 6,
                weekdayCn = "六",
                inSemester = true,
                entries =
                    listOf(
                        entry(name = "蔬菜学", time = "09:00~10:00", shortLocation = "6号楼219"),
                        entry(name = "昆虫学", time = "11:00~12:00", shortLocation = "实训室"),
                        entry(name = "生态学", time = "14:00~15:30"),
                    ),
            )

        val stateTomorrow =
            TodayTimetableWidgetLogic.buildUpcomingState(
                today = friday,
                upcomingDays = listOf(saturday),
                nowMillis = fridayMillis,
                optimizeLocation = true,
                prefixLocationAt = true,
                isDark = false,
                timeZone = tz,
            )
        assertEquals("18", stateTomorrow.todayDayNumber)
        assertEquals("周五", stateTomorrow.todayWeekday)
        assertEquals("第16周", stateTomorrow.weekText)
        assertTrue(stateTomorrow.todayItems.isEmpty())
        assertEquals(TodayWidgetEmptyReason.ALL_ENDED_TODAY, stateTomorrow.todayEmptyReason)
        val tomorrowSection = stateTomorrow.sections.single()
        assertEquals("明天", tomorrowSection.header)
        // 不再截取前 2 节，排不排得下交给流式排版决定
        assertEquals(listOf("蔬菜学", "昆虫学", "生态学"), tomorrowSection.items.map { it.name })
        assertEquals("@6号楼219", tomorrowSection.items[0].locationText)
        assertEquals("09:00 - 10:00", tomorrowSection.items[0].timeText)
        assertNull(stateTomorrow.rightEmptyReason)

        // 周末无课时自动顺延展示周一课程
        val saturdayEmpty = saturday.copy(entries = emptyList())
        val sundayEmpty = DaySchedule("2026-12-20", 16, 7, "日", true, emptyList())
        val mondayNext =
            DaySchedule(
                date = "2026-12-21",
                week = 17,
                weekday = 1,
                weekdayCn = "一",
                inSemester = true,
                entries = listOf(entry(name = "植物生理学", time = "08:30~10:00")),
            )
        val stateMonday =
            TodayTimetableWidgetLogic.buildUpcomingState(
                today = friday,
                upcomingDays = listOf(saturdayEmpty, sundayEmpty, mondayNext),
                nowMillis = fridayMillis,
                optimizeLocation = true,
                prefixLocationAt = true,
                isDark = false,
                timeZone = tz,
            )
        assertEquals("12.21 周一", stateMonday.sections.single().header)
        assertEquals(
            "植物生理学",
            stateMonday.sections
                .single()
                .items
                .single()
                .name,
        )

        // 今天还有课时全部保留（不再只取前 2 节）
        val fridayMorning = millisAt(2026, 12, 18, 8, 0, 0)
        val busyFriday =
            friday.copy(
                entries =
                    listOf(
                        entry(name = "A", time = "08:30~10:00"),
                        entry(name = "B", time = "10:20~11:50"),
                        entry(name = "C", time = "14:00~15:30"),
                    ),
            )
        val stateBusy =
            TodayTimetableWidgetLogic.buildUpcomingState(
                today = busyFriday,
                upcomingDays = emptyList(),
                nowMillis = fridayMorning,
                optimizeLocation = true,
                prefixLocationAt = true,
                isDark = false,
                timeZone = tz,
            )
        assertEquals(listOf("A", "B", "C"), stateBusy.todayItems.map { it.name })
        assertEquals(UpcomingRightEmptyReason.NO_UPCOMING_CLASSES, stateBusy.rightEmptyReason)

        // 2~3 列均使用紧凑布局，4 列及以上使用标准布局。
        assertEquals(UpcomingWidgetSizeMode.COMPACT_3COL, TodayTimetableWidgetLogic.resolveUpcomingWidgetSizeMode(180))
        assertEquals(UpcomingWidgetSizeMode.COMPACT_3COL, TodayTimetableWidgetLogic.resolveUpcomingWidgetSizeMode(264))
        assertEquals(UpcomingWidgetSizeMode.REGULAR_4COL, TodayTimetableWidgetLogic.resolveUpcomingWidgetSizeMode(360))
    }

    @Test
    fun `upcoming header label puts week before weekday and stacks when narrow`() {
        assertEquals("第15周 周五", TodayTimetableWidgetLogic.formatUpcomingHeaderLabel("第15周", "周五", stacked = false))
        assertEquals("第15周\n周五", TodayTimetableWidgetLogic.formatUpcomingHeaderLabel("第15周", "周五", stacked = true))
        assertEquals("周五", TodayTimetableWidgetLogic.formatUpcomingHeaderLabel("", "周五", stacked = true))
    }

    private fun card(name: String) = UpcomingCardItem(name, "", "08:30 - 10:00", 0)

    /** 固定行高：课程卡 40、日期标题 14、汇总行 20，行间距 5。 */
    private val fixedHeight: (UpcomingFlowRow) -> Float = { row ->
        when (row) {
            is UpcomingFlowRow.Course -> 40f
            is UpcomingFlowRow.DayHeader -> 14f
            is UpcomingFlowRow.More -> 20f
        }
    }

    private fun names(rows: List<UpcomingFlowRow>): List<String> =
        rows.map { row ->
            when (row) {
                is UpcomingFlowRow.Course -> row.item.name
                is UpcomingFlowRow.DayHeader -> "#${row.text}"
                is UpcomingFlowRow.More -> if (row.partial) "+${row.count}" else "=${row.count}"
            }
        }

    @Test
    fun `upcoming flow continues today into right column before next days`() {
        // 左栏只放得下 1 张卡，右栏 2 张：今天 3 节 = 左 1 + 右 2，明天放不下不出现
        val layout =
            TodayTimetableWidgetLogic.layoutUpcomingFlow(
                todayItems = listOf(card("A"), card("B"), card("C")),
                sections = listOf(UpcomingDaySection("明天", listOf(card("D")))),
                leftCapacity = 60f,
                rightCapacity = 90f,
                rowGap = 5f,
                rowHeight = fixedHeight,
            )
        assertEquals(listOf("A"), names(layout.left))
        assertEquals(listOf("B", "C"), names(layout.right))
    }

    @Test
    fun `upcoming flow summarizes overflow instead of silently dropping courses`() {
        // 今天 5 节：左 1，右栏 2 张后放不下第 4 张 → 回退第 3 张腾位置给「其他 3 节」
        val todayOverflow =
            TodayTimetableWidgetLogic.layoutUpcomingFlow(
                todayItems = listOf(card("A"), card("B"), card("C"), card("D"), card("E")),
                sections = emptyList(),
                leftCapacity = 60f,
                rightCapacity = 90f,
                rowGap = 5f,
                rowHeight = fixedHeight,
            )
        assertEquals(listOf("A"), names(todayOverflow.left))
        assertEquals(listOf("B", "+3"), names(todayOverflow.right))

        // 今天 2 节后右栏只剩「标题 + 汇总」的空间：明天以「N 节课」汇总
        val nextDaySummary =
            TodayTimetableWidgetLogic.layoutUpcomingFlow(
                todayItems = listOf(card("A"), card("B")),
                sections = listOf(UpcomingDaySection("明天", listOf(card("C"), card("D")))),
                leftCapacity = 60f,
                rightCapacity = 90f,
                rowGap = 5f,
                rowHeight = fixedHeight,
            )
        assertEquals(listOf("A"), names(nextDaySummary.left))
        assertEquals(listOf("B", "#明天", "=2"), names(nextDaySummary.right))
    }

    @Test
    fun `upcoming flow fills right column with several days when today is empty`() {
        val layout =
            TodayTimetableWidgetLogic.layoutUpcomingFlow(
                todayItems = emptyList(),
                sections =
                    listOf(
                        UpcomingDaySection("明天", listOf(card("A"))),
                        UpcomingDaySection("后天 · 周日", listOf(card("B"), card("C"))),
                    ),
                leftCapacity = 60f,
                rightCapacity = 150f,
                rowGap = 5f,
                rowHeight = fixedHeight,
            )
        assertTrue(layout.left.isEmpty())
        // 14 + 5+40 + 5+14 + 5+40 = 123，再放第二张需 168 > 150 → 汇总剩余 1 节：123+25=148
        assertEquals(listOf("#明天", "A", "#后天 · 周日", "B", "+1"), names(layout.right))
    }
}
