package com.github.echoping07.kemaolife.ui

import com.github.echoping07.kemaolife.data.ClassroomOption
import com.github.echoping07.kemaolife.data.ClassroomReport
import com.github.echoping07.kemaolife.data.DaySchedule

/**
 * 空教室页的纯呈现辅助（不含任何 Compose 依赖，便于 JVM 单测直接覆盖）。
 *
 * 真正的空闲判定、元数据解析与排序均在 Go 侧执行（AGENTS A3）；
 * 这里仅负责初始表单预填、大节标签与时段摘要拼装。
 */

/** 空教室查询模式：按周次/星期（`jyms=0`）或按指定日期（`jyms=1`）。 */
enum class ClassroomQueryMode {
    WEEK,
    DATE,
}

/** 表单初始预填草稿。 */
internal data class ClassroomInitialDraft(
    val mode: ClassroomQueryMode,
    val week: Int,
    val weekday: Int,
    val date: String,
    val slots: List<String>,
)

/** 学校 6 大节标准列表（`meta.slots` 尚未返回时用于展示筛选芯片）。 */
internal val DEFAULT_CLASSROOM_SLOTS: List<ClassroomOption> = listOf(
    ClassroomOption("0102", "第一大节"),
    ClassroomOption("0304", "第二大节"),
    ClassroomOption("0506", "第三大节"),
    ClassroomOption("0708", "第四大节"),
    ClassroomOption("0910", "第五大节"),
    ClassroomOption("1112", "第六大节"),
)

private data class ClassroomSlotChipSpec(
    val code: String,
    val chipLabel: String,
    val shortLabel: String,
    val endMinute: Int,
)

private val CLASSROOM_SLOT_SPECS = listOf(
    ClassroomSlotChipSpec("0102", "第1节 01-02", "第1节", 10 * 60 + 0),
    ClassroomSlotChipSpec("0304", "第2节 03-04", "第2节", 11 * 60 + 50),
    ClassroomSlotChipSpec("0506", "第3节 05-06", "第3节", 15 * 60 + 20),
    ClassroomSlotChipSpec("0708", "第4节 07-08", "第4节", 16 * 60 + 50),
    ClassroomSlotChipSpec("0910", "第5节 09-10", "第5节", 19 * 60 + 50),
    ClassroomSlotChipSpec("1112", "第6节 11-12", "第6节", 21 * 60 + 20),
)

private val CLASSROOM_WEEKDAYS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

/** FilterChip 上展示的紧凑大节文案（`第1节 01-02` .. `第6节 11-12`）。 */
internal fun classroomSlotChipLabel(code: String, fallbackName: String = ""): String =
    CLASSROOM_SLOT_SPECS.firstOrNull { it.code == code }?.chipLabel
        ?: fallbackName.ifBlank { code }

/** 统计药丸里使用的简短大节名（`第1节` .. `第6节`）。 */
internal fun classroomSlotShortLabel(code: String, fallbackName: String = ""): String =
    CLASSROOM_SLOT_SPECS.firstOrNull { it.code == code }?.shortLabel
        ?: fallbackName.ifBlank { code }

/** 星期 1..7 映射为中文短标签（`周一`..`周日`）。 */
internal fun classroomWeekdayLabel(weekday: Int): String =
    CLASSROOM_WEEKDAYS.getOrNull(weekday - 1) ?: "周一"

/**
 * 按本地时钟小时/分钟预填默认大节（与 Go 侧 `ResolveSlotByTime` 口径对齐，仅用于 UI 芯片初始预选；
 * 真正查询若未选任何节次也会由 Go 侧按时钟补齐）。
 */
internal fun defaultClassroomSlotForTime(hour: Int, minute: Int): String {
    val totalMinutes = hour.coerceIn(0, 23) * 60 + minute.coerceIn(0, 59)
    for (spec in CLASSROOM_SLOT_SPECS) {
        if (totalMinutes < spec.endMinute) return spec.code
    }
    return "0102"
}

/**
 * 推导进入空教室页时的默认时段草稿：
 * - 本地课表处于学期内（有合法当周周次）→ 按周模式，预填当周周次 + 今天星期；
 * - 否则（无课表或假期）→ 按日期模式，预填今天日期；
 * - 大节预填当前 / 下一大节。
 */
internal fun resolveClassroomInitialDraft(
    todayDay: DaySchedule?,
    currentWeek: Int?,
    todayDate: String,
    todayWeekday: Int,
    hour: Int,
    minute: Int,
): ClassroomInitialDraft {
    val safeWeekday = todayWeekday.coerceIn(1, 7)
    val defaultSlot = listOf(defaultClassroomSlotForTime(hour, minute))
    val resolvedWeek = when {
        todayDay != null && todayDay.inSemester && todayDay.week in 1..30 -> todayDay.week
        currentWeek != null && currentWeek in 1..30 -> currentWeek
        else -> 0
    }
    return if (resolvedWeek > 0) {
        val weekday = if (todayDay != null && todayDay.weekday in 1..7) todayDay.weekday else safeWeekday
        ClassroomInitialDraft(
            mode = ClassroomQueryMode.WEEK,
            week = resolvedWeek,
            weekday = weekday,
            date = todayDate,
            slots = defaultSlot,
        )
    } else {
        ClassroomInitialDraft(
            mode = ClassroomQueryMode.DATE,
            week = 1,
            weekday = safeWeekday,
            date = todayDate,
            slots = defaultSlot,
        )
    }
}

/** 切换单个大节选中状态，并按 0102..1112 顺序保持稳定排列。 */
internal fun toggleClassroomSlot(current: List<String>, code: String): List<String> {
    val next = current.toMutableSet()
    if (!next.add(code)) {
        next.remove(code)
    }
    val order = CLASSROOM_SLOT_SPECS.mapIndexed { index, spec -> spec.code to index }.toMap()
    return next.sortedBy { order[it] ?: Int.MAX_VALUE }
}

/** 结果头部时段摘要标签（如 `第10周 · 周四 · 第1节、第2节` 或 `2026-12-10 · 第3节`）。 */
internal fun classroomTimeSummary(report: ClassroomReport): String {
    val timePart = when {
        report.mode == "date" && report.date.isNotBlank() -> report.date
        report.week > 0 -> "第${report.week}周 · ${classroomWeekdayLabel(report.weekday)}"
        report.date.isNotBlank() -> report.date
        else -> ""
    }
    val slotsPart = report.slots.joinToString("、") { slot ->
        classroomSlotShortLabel(slot.code, slot.name)
    }
    return listOf(timePart, slotsPart).filter { it.isNotBlank() }.joinToString(" · ")
}

/** 简单校验按日期输入的 `YYYY-MM-DD` 格式，用于按钮提示与输入防呆。 */
internal fun isValidIsoDate(raw: String): Boolean {
    val trimmed = raw.trim()
    val match = Regex("""^(\d{4})-(\d{2})-(\d{2})$""").matchEntire(trimmed) ?: return false
    val month = match.groupValues[2].toIntOrNull() ?: return false
    val day = match.groupValues[3].toIntOrNull() ?: return false
    return month in 1..12 && day in 1..31
}
