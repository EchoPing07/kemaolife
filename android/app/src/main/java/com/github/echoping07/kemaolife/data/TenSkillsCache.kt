package com.github.echoping07.kemaolife.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 十项全能的本地展示镜像（docs/android.md「缓存优先与触发策略」）。
 *
 * 与 [TimetableCache] / [GradesCache] / [ElectricityCache] 同口径：Kotlin 只按白名单持久化
 * UI 必需脱敏字段（总分 / 基础分 / 达标数 / 五级排名 / 五育模块 / 预警 / 明细 / 同步时间），
 * 严禁含 Cookie / 凭据 / 学号 / 姓名 / 学生 GUID / 班级 / 专业 / 教师工号姓名（P1 / P2 / P6），
 * 也不自行重算总分或排序（AGENTS A3）。
 *
 * 镜像落在应用私有 `filesDir/tenskills_cache.json`，`allowBackup=false` 且
 * `data_extraction_rules.xml` 已排除全部私有数据（`domain="root"`）。
 */
object TenSkillsCache {

    const val VERSION = 1

    fun encode(report: TenSkillsReport, syncedAt: String = report.syncedAt): String {
        val rank = JSONObject()
            .put("school", report.summary.rank.school)
            .put("college", report.summary.rank.college)
            .put("grade", report.summary.rank.grade)
            .put("major", report.summary.rank.major)
            .put("class", report.summary.rank.classRank)

        val modules = JSONArray().also { arr ->
            report.summary.modules.forEach { m ->
                arr.put(
                    JSONObject()
                        .put("key", m.key)
                        .put("name", m.name)
                        .put("bonus", m.bonus)
                        .put("deduction", m.deduction)
                        .put("total", m.total)
                        .put("scoreLine", m.scoreLine)
                        .put("met", m.met)
                        .put("deficit", m.deficit)
                        .put("statusText", m.statusText),
                )
            }
        }

        val summary = JSONObject()
            .put("baseScore", report.summary.baseScore)
            .put("totalScore", report.summary.totalScore)
            .put("metCount", report.summary.metCount)
            .put("moduleCount", report.summary.moduleCount)
            .put("rank", rank)
            .put("modules", modules)

        val warning = JSONObject()
            .put("asOfDate", report.warning.asOfDate)
            .put("classCompletedCount", report.warning.classCompletedCount)
            .put("classCompletedPercent", report.warning.classCompletedPercent)
            .put("stage", report.warning.stage)
            .put("missingScores", JSONArray(report.warning.missingScores))
            .put("missingRequired", JSONArray(report.warning.missingRequired))
            .put("summaryText", report.warning.summaryText)

        val items = JSONArray().also { arr ->
            report.items.forEach { arr.put(it.toJson()) }
        }

        return JSONObject()
            .put("version", VERSION)
            .put("syncedAt", syncedAt)
            .put("summary", summary)
            .put("warning", warning)
            .put("regularCount", report.regularCount)
            .put("requiredCount", report.requiredCount)
            .put("items", items)
            .toString()
    }

    /** 空串、损坏内容、版本不匹配或缺必要节点一律视为「没有缓存」，由调用方走中性空态。 */
    fun decode(raw: String): TenSkillsReport? {
        if (raw.isBlank()) return null
        return try {
            val obj = JSONObject(raw)
            if (obj.optInt("version", 0) != VERSION) return null
            val summaryObj = obj.optJSONObject("summary") ?: return null
            val itemsArray = obj.optJSONArray("items") ?: return null
            val parsedItems = ArrayList<TenSkillsItem>(itemsArray.length())
            for (i in 0 until itemsArray.length()) {
                val itemObj = itemsArray.optJSONObject(i) ?: return null
                parsedItems.add(TenSkillsItem.from(itemObj))
            }
            val base = TenSkillsReport.from(obj)
            base.copy(
                summary = TenSkillsSummary.from(summaryObj),
                moduleFilter = "",
                kindFilter = "all",
                items = parsedItems,
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun TenSkillsItem.toJson(): JSONObject = JSONObject()
        .put("kind", kind)
        .put("module", module)
        .put("subCategory", subCategory)
        .put("direction", direction)
        .put("name", name)
        .put("activity", activity)
        .put("level", level)
        .put("award", award)
        .put("note", note)
        .put("score", score)
        .put("awardedAt", awardedAt)
        .put("source", source)
}
