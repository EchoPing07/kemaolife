package com.github.echoping07.kemaolife.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 课程成绩的本地展示镜像（docs/android.md「缓存优先与触发策略」）。
 *
 * 与 [TimetableCache] / [ElectricityCache] 同口径：Kotlin 只按白名单持久化 UI 必需展示字段，
 * 不含 Cookie / 凭据 / 学号 / 教务内部 ID（`xs0101id` / `cj0708id` / `jx0404id`），也不自行重算 GPA
 * 或排序（AGENTS A3、P1 / P2 / P6）。
 *
 * 镜像落在应用私有 `filesDir/grades_cache.json`，`allowBackup=false` 且
 * `data_extraction_rules.xml` 已排除全部私有数据（`domain="root"`）。
 */
object GradesCache {

    const val VERSION = 1

    fun encode(report: GradeReport, syncedAt: String = report.syncedAt): String {
        val summary = JSONObject()
            .put("courseCount", report.summary.courseCount)
            .put("totalCredits", report.summary.totalCredits)
            .put("gpa", report.summary.gpa)
            .put("weightedAvg", report.summary.weightedAvg)
            .put("avgScore", report.summary.avgScore)
            .put("statsAt", report.summary.statsAt)
            .put("gpaNote", report.summary.gpaNote)
        val terms = JSONArray().also { arr ->
            report.terms.forEach { arr.put(it) }
        }
        val termSummaries = JSONArray().also { arr ->
            report.termSummaries.forEach { s ->
                arr.put(
                    JSONObject()
                        .put("term", s.term)
                        .put("courseCount", s.courseCount)
                        .put("credits", s.credits),
                )
            }
        }
        val items = JSONArray().also { arr ->
            report.items.forEach { arr.put(it.toJson()) }
        }
        return JSONObject()
            .put("version", VERSION)
            .put("syncedAt", syncedAt)
            .put("summary", summary)
            .put("terms", terms)
            .put("termCourseCount", report.termCourseCount)
            .put("termCredits", report.termCredits)
            .put("termSummaries", termSummaries)
            .put("items", items)
            .toString()
    }

    /** 空串、损坏内容、版本不匹配或缺必要节点一律视为「没有缓存」，由调用方走中性空态。 */
    fun decode(raw: String): GradeReport? {
        if (raw.isBlank()) return null
        return try {
            val obj = JSONObject(raw)
            if (obj.optInt("version", 0) != VERSION) return null
            val summaryObj = obj.optJSONObject("summary") ?: return null
            val itemsArray = obj.optJSONArray("items") ?: return null
            val base = GradeReport.from(obj)
            val parsedItems = ArrayList<GradeItem>(itemsArray.length())
            for (i in 0 until itemsArray.length()) {
                val itemObj = itemsArray.optJSONObject(i) ?: return null
                parsedItems.add(GradeItem.from(itemObj))
            }
            base.copy(
                summary = GradeSummary.from(summaryObj),
                term = "",
                onlyFailed = false,
                onlyPassed = false,
                items = parsedItems,
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun GradeItem.toJson(): JSONObject = JSONObject()
        .put("term", term)
        .put("courseCode", courseCode)
        .put("courseName", courseName)
        .put("department", department)
        .put("score", if (evalRequired || score == null) JSONObject.NULL else score)
        .put("scoreText", if (evalRequired) "请评教" else scoreText)
        .put("gpa", if (evalRequired) 0.0 else gpa)
        .put("credit", credit)
        .put("hours", hours)
        .put("examMethod", examMethod)
        .put("examNature", examNature)
        .put("courseAttr", courseAttr)
        .put("courseNature", courseNature)
        .put("flag", flag)
        .put("retakeTerm", retakeTerm)
        .put("evalRequired", evalRequired)
        .put("passed", if (evalRequired) false else passed)
}
