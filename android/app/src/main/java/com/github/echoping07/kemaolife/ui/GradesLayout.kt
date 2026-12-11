package com.github.echoping07.kemaolife.ui

import com.github.echoping07.kemaolife.data.GradeItem
import com.github.echoping07.kemaolife.data.GradeTermSummary

/**
 * 成绩页的呈现计算（不含任何 Compose 依赖，便于 JVM 单测直接加载）。
 *
 * 筛选与排序口径唯一来源是 Go 侧 `grades.Query`（AGENTS A3），这里只做
 * 「学期文本拆解 / 相邻同学期合并 / GPA 弧比例」三段纯展示换算。
 */

private val GradeTermIdPattern = Regex("""^(\d{4})-(\d{4})-([1-9])$""")

/**
 * GPA 弧形仪表的满刻度。
 *
 * 上游接口不返回绩点上限，这里取教务 5 分制（`(分数 - 50) / 10`：60 分 → 1.0、85 分 → 3.5、92 分 → 4.2）；
 * 只影响弧的扫描比例，不改动官方 GPA 数值本身，超过满刻度时弧钳到满。
 */
internal const val GRADE_GPA_FULL_SCALE = 5.0

/** 学期标识的展示拆解；无法解析时返回 null，界面回落到原始字符串。 */
internal data class GradeTermParts(
    val startYear: String,
    val endYear: String,
    val index: String,
)

/**
 * `YYYY-YYYY-N` → 学年起止与学期序号。
 *
 * 只做文本拆解，不推断学期先后（排序由 Go 侧负责）；形态不匹配（如上游只给 `xqmc` 的自由文本）时返回 null，
 * 由调用方原样展示。
 */
internal fun parseGradeTerm(term: String): GradeTermParts? {
    val match = GradeTermIdPattern.matchEntire(term.trim()) ?: return null
    val (start, end, index) = match.destructured
    if (end.toInt() != start.toInt() + 1) return null
    return GradeTermParts(startYear = start, endYear = end, index = index)
}

/** GPA 相对满刻度的扫描比例，负值与超限都钳到 `[0, 1]`。 */
internal fun gradeGpaFraction(
    gpa: Double,
    fullScale: Double = GRADE_GPA_FULL_SCALE,
): Float {
    if (fullScale <= 0.0 || gpa.isNaN()) return 0f
    return (gpa / fullScale).coerceIn(0.0, 1.0).toFloat()
}

/**
 * 一个学期的连续成绩块。
 *
 * [courseCount] / [credits] 来自 Go 侧 `termSummaries`；老缓存没有该字段时
 * [credits] 为 null（分组头不显示学分药丸），[courseCount] 回落为块内条数。
 */
internal data class GradeTermGroup(
    val term: String,
    val items: List<GradeItem>,
    val courseCount: Int,
    val credits: Double?,
)

/**
 * 成绩页的及格状态筛选（呈现层状态；实际筛选由 Go 侧 `grades.Query` 执行）。
 *
 * 与门面的两个互斥参数一一对应：`onlyFailed` 与 `onlyPassed`。
 * 与 [SettingsPage] 同为公开枚举：`AppState` 是公开数据类，字段类型不能是 internal。
 */
enum class GradePassFilter {
    ALL,
    PASSED,
    FAILED,
    ;

    val onlyFailed: Boolean get() = this == FAILED
    val onlyPassed: Boolean get() = this == PASSED
}

/**
 * 把已按学期降序排好的成绩列表切成连续同学期分组，并挂上 Go 侧的学期小计。
 *
 * 只合并相邻同学期条目，不重排、不跨块合并，因此不会推翻 Go 侧的显式排序。
 * 门数与学分均取 `termSummaries`（按学期标识查表，不在 Kotlin 侧累加学分）；
 * 查不到（如老缓存）时门数回落为块内条数、学分留空。
 */
internal fun groupGradesByTerm(
    items: List<GradeItem>,
    termSummaries: List<GradeTermSummary> = emptyList(),
): List<GradeTermGroup> {
    if (items.isEmpty()) return emptyList()
    val summariesByTerm = termSummaries.associateBy { it.term }
    val groups = mutableListOf<GradeTermGroup>()
    var i = 0
    while (i < items.size) {
        val term = items[i].term
        var end = i + 1
        while (end < items.size && items[end].term == term) end++
        val chunk = items.subList(i, end).toList()
        val summary = summariesByTerm[term]
        groups += GradeTermGroup(
            term = term,
            items = chunk,
            courseCount = summary?.courseCount ?: chunk.size,
            credits = summary?.credits,
        )
        i = end
    }
    return groups
}
