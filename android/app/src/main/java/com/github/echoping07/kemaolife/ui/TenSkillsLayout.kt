package com.github.echoping07.kemaolife.ui

import com.github.echoping07.kemaolife.data.TenSkillsRank
import com.github.echoping07.kemaolife.data.TenSkillsWarning
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

/**
 * 十项全能页的纯呈现辅助（不含任何 Compose 依赖，便于 JVM 单测直接覆盖）。
 *
 * 筛选、排序与达标判定均由 Go 侧 `tenskills.Query` 完成（AGENTS A3）；
 * 这里仅做比例换算、非空排名提取与展示格式化。
 */

/** 明细类别筛选（与门面 `tenskills.report` 的 `kind` 参数一一对应）。 */
enum class TenSkillsKindFilter(val wire: String) {
    ALL("all"),
    REGULAR("regular"),
    REQUIRED("required"),
}

/** 五育模块固定顺序，供水平 FilterChip 组展示（空串 = 全部）。 */
internal val TEN_SKILLS_MODULE_FILTERS: List<String> = listOf(
    "德育",
    "智育",
    "体育",
    "美育",
    "劳育",
)

/** 五育达标弧形仪表的扫描比例，钳制在 `[0, 1]`。 */
internal fun tenSkillsMetFraction(metCount: Int, moduleCount: Int): Float {
    val total = if (moduleCount > 0) moduleCount else 5
    return (metCount.toFloat() / total.toFloat()).coerceIn(0f, 1f)
}

/** 单个五育模块的线性进度条比例（`total / scoreLine`），钳制在 `[0, 1]`。 */
internal fun tenSkillsModuleProgress(total: Double, scoreLine: Double): Float {
    if (scoreLine <= 0.0 || total.isNaN() || scoreLine.isNaN()) {
        return if (total > 0.0) 1f else 0f
    }
    return (total / scoreLine).coerceIn(0.0, 1.0).toFloat()
}

/** 是否存在需要展示预警卡片的缺分或未修必修项目。 */
internal fun tenSkillsHasWarning(warning: TenSkillsWarning): Boolean =
    warning.missingScores.isNotEmpty() || warning.missingRequired.isNotEmpty()

/** 提取非空的五级排名条目（顺序：全校 / 学院 / 年级 / 专业 / 班级）。 */
internal fun tenSkillsRankEntries(rank: TenSkillsRank): List<Pair<String, String>> =
    listOf(
        "全校" to rank.school,
        "学院" to rank.college,
        "年级" to rank.grade,
        "专业" to rank.major,
        "班级" to rank.classRank,
    ).filter { (_, value) -> value.isNotBlank() }

/** 简洁格式化十项全能分数（保留最多两位小数并去掉尾部多余 0）。 */
internal fun formatTenSkillsScore(value: Double): String {
    if (!value.isFinite()) return "0"
    val rounded = round(value * 100.0) / 100.0
    return if (rounded == rounded.toLong().toDouble()) {
        rounded.toLong().toString()
    } else {
        String.format(Locale.US, "%.2f", rounded)
            .trimEnd('0')
            .trimEnd('.')
    }
}

/** 格式化单条明细右侧的分值胶囊文本。 */
internal fun formatTenSkillsItemBadge(score: Double, direction: String, kind: String): String {
    if (kind == "required" && abs(score) < 1e-9) return "必修"
    val isDeduction = direction.contains("扣") || score < 0.0
    val magnitude = formatTenSkillsScore(abs(score))
    return if (isDeduction) "-$magnitude" else "+$magnitude"
}

/** 判断明细条目是否属于扣分项（决定使用错误语义色还是常规主/次色）。 */
internal fun isTenSkillsDeduction(score: Double, direction: String): Boolean =
    direction.contains("扣") || score < 0.0
