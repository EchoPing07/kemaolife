package com.github.echoping07.kemaolife.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 三端共享 DTO 的 Kotlin 只读镜像（docs/contract.md §3）。
 *
 * 这里**只做字段投影**，不做任何计算：周次、均量、可用天数全部来自 Go 侧 `core`，
 * 保证三端不会各算一遍算出不同结果（AGENTS A3 / A6）。
 */
data class DaySchedule(
    val date: String,
    val week: Int,
    val weekday: Int,
    val weekdayCn: String,
    val inSemester: Boolean,
    val entries: List<Entry>,
) {
    companion object {
        fun from(obj: JSONObject): DaySchedule = DaySchedule(
            date = obj.optString("date"),
            week = obj.optInt("week"),
            weekday = obj.optInt("weekday"),
            weekdayCn = obj.optString("weekdayCn"),
            inSemester = obj.optBoolean("inSemester"),
            entries = obj.optJSONArray("entries").mapObjects { Entry.from(it) },
        )
    }
}

data class Entry(
    val name: String,
    val periods: String,
    val time: String,
    val teacher: String,
    val location: String,
    val shortLocation: String = "",
    val weeksText: String,
) {
    /**
     * 紧凑视图用：开启优化且 Go 核心给出了精简课室名时展示简称，否则回退原始地点（AGENTS A3）；
     * 开启 `prefixAt` 时在非空课室前加 `@` 便于与课程名、教师区分。
     */
    fun displayLocation(optimize: Boolean, prefixAt: Boolean = false): String {
        val raw = if (optimize && shortLocation.isNotBlank()) shortLocation else location
        if (raw.isBlank()) return ""
        return if (prefixAt && !raw.startsWith("@")) "@$raw" else raw
    }

    companion object {
        fun from(obj: JSONObject): Entry = Entry(
            name = obj.optString("name"),
            periods = obj.optString("periods"),
            time = obj.optString("time"),
            teacher = obj.optString("teacher"),
            location = obj.optString("location"),
            shortLocation = obj.optString("shortLocation"),
            weeksText = obj.optString("weeksText"),
        )
    }
}

/** `timetable.week` 的 data：周次 + 7 天。 */
data class WeekSchedule(val week: Int, val days: List<DaySchedule>) {
    companion object {
        fun from(obj: JSONObject): WeekSchedule = WeekSchedule(
            week = obj.optInt("week"),
            days = obj.optJSONArray("days").mapObjects { DaySchedule.from(it) },
        )
    }
}

/** `timetable.export` 的 data：整学期 CSV + 文件名 + 数据时间（docs/contract.md §6）。 */
data class TimetableExport(
    val csv: String,
    val filename: String,
    val syncedAt: String,
    val lessonCount: Int,
) {
    companion object {
        fun from(obj: JSONObject): TimetableExport = TimetableExport(
            csv = obj.optString("csv"),
            filename = obj.optString("filename"),
            syncedAt = obj.optString("syncedAt"),
            lessonCount = obj.optInt("lessonCount"),
        )
    }
}

/** `timetable.sync` 的 data：同步结果摘要（不含 Cookie）。 */
data class SyncResult(
    val syncedAt: String,
    val week1Monday: String,
    val lastWeek: Int,
    val lessonCount: Int,
) {
    companion object {
        fun from(obj: JSONObject): SyncResult = SyncResult(
            syncedAt = obj.optString("syncedAt"),
            week1Monday = obj.optString("week1Monday"),
            lastWeek = obj.optInt("lastWeek"),
            lessonCount = obj.optInt("lessonCount"),
        )
    }
}

data class ElectricityReport(
    val status: ElectricityStatus,
    val usage: ElectricityUsage? = null,
) {
    companion object {
        fun from(obj: JSONObject): ElectricityReport {
            val usageObj = if (obj.isNull("usage")) null else obj.optJSONObject("usage")
            return ElectricityReport(
                status = ElectricityStatus.from(obj.optJSONObject("status") ?: JSONObject()),
                usage = usageObj?.let { ElectricityUsage.from(it) },
            )
        }
    }
}

data class ElectricityStatus(
    val roomName: String,
    val balance: Double,
    val unit: String,
    val collectedAt: String,
    val dailyAvg: Double?,
    val estimatedDays: Int?,
    val todayUse: Double? = null,
    val provider: String = Credentials.ELECTRICITY_PROVIDER_WANXIAO,
    val meterStatus: String = "",
) {
    val normalizedProvider: String
        get() = Credentials.normalizeElectricityProvider(provider)

    val isQydkcz: Boolean
        get() = normalizedProvider == Credentials.ELECTRICITY_PROVIDER_QYDKCZ

    companion object {
        fun from(obj: JSONObject): ElectricityStatus = ElectricityStatus(
            roomName = obj.optString("roomName"),
            balance = obj.optDouble("balance", 0.0),
            unit = obj.optString("unit"),
            collectedAt = obj.optString("collectedAt"),
            // null 有明确语义：「无数据」/「无法估算」（docs/contract.md §7.3），不能用 0 代替。
            dailyAvg = if (obj.isNull("dailyAvg")) null else obj.optDouble("dailyAvg"),
            estimatedDays = if (obj.isNull("estimatedDays")) null else obj.optInt("estimatedDays"),
            todayUse = if (obj.isNull("todayUse")) null else obj.optDouble("todayUse"),
            provider = Credentials.normalizeElectricityProvider(obj.optString("provider")),
            meterStatus = obj.optString("meterStatus"),
        )
    }
}

data class ElectricityUsage(
    val yearMonth: String,
    val monthUse: Double,
    val dataUntil: String,
    val days: List<DayUsage>,
) {
    companion object {
        fun from(obj: JSONObject): ElectricityUsage = ElectricityUsage(
            yearMonth = obj.optString("yearMonth"),
            monthUse = obj.optDouble("monthUse", 0.0),
            dataUntil = obj.optString("dataUntil"),
            days = obj.optJSONArray("days").mapObjects {
                DayUsage(it.optString("date"), it.optDouble("use", 0.0))
            },
        )
    }
}

data class DayUsage(val date: String, val use: Double)

/** 电费告警去重状态：对应 Go `core/alert.State`，由门面原样读写。 */
data class ElectricityAlertState(
    val balanceAlerted: Boolean = false,
    val daysAlerted: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("balanceAlerted", balanceAlerted)
        .put("daysAlerted", daysAlerted)

    companion object {
        fun from(obj: JSONObject?): ElectricityAlertState = ElectricityAlertState(
            balanceAlerted = obj?.optBoolean("balanceAlerted", false) ?: false,
            daysAlerted = obj?.optBoolean("daysAlerted", false) ?: false,
        )
    }
}

/** `electricity.alert` 的 data：由 Go `core/alert.Evaluate` 产出的通知决策与新状态（AGENTS A3）。 */
data class ElectricityAlertDecision(
    val notify: Boolean,
    val title: String,
    val body: String,
    val reason: String,
    val state: ElectricityAlertState,
) {
    companion object {
        fun from(obj: JSONObject): ElectricityAlertDecision = ElectricityAlertDecision(
            notify = obj.optBoolean("notify", false),
            title = obj.optString("title"),
            body = obj.optString("body"),
            reason = obj.optString("reason"),
            state = ElectricityAlertState.from(obj.optJSONObject("state")),
        )
    }
}

/** 校园网三态。`offline` 是正常状态，不是错误（docs/contract.md §7.4）。 */
enum class CampusState(val wire: String) {
    ONLINE("online"),
    UNAUTH("unauth"),
    OFFLINE("offline");

    companion object {
        fun from(wire: String): CampusState =
            entries.firstOrNull { it.wire == wire } ?: OFFLINE
    }
}

data class CampusStatus(
    val state: CampusState,
    val errorMsg: String,
    val checkedAt: String,
    val brasName: String = "",
    val brasAddress: String = "",
    val vlan: String = "",
    val deviceIp: String = "",
    val mac: String = "",
) {
    companion object {
        fun from(obj: JSONObject): CampusStatus = CampusStatus(
            state = CampusState.from(obj.optString("state")),
            errorMsg = obj.optString("errorMsg"),
            checkedAt = obj.optString("checkedAt"),
            brasName = obj.optString("brasName"),
            brasAddress = obj.optString("brasAddress"),
            vlan = obj.optString("vlan"),
            deviceIp = obj.optString("deviceIp"),
            mac = obj.optString("mac"),
        )
    }
}

/** 把 JSON 数组里的对象逐个投影成 T；缺字段时跳过而不是抛异常。 */
private inline fun <T> JSONArray?.mapObjects(block: (JSONObject) -> T): List<T> {
    if (this == null) return emptyList()
    val out = ArrayList<T>(length())
    for (i in 0 until length()) {
        optJSONObject(i)?.let { out.add(block(it)) }
    }
    return out
}

/** 把 JSON 字符串数组投影成非空字符串列表。 */
private fun JSONArray?.toStringList(): List<String> {
    if (this == null) return emptyList()
    val out = ArrayList<String>(length())
    for (i in 0 until length()) {
        val value = optString(i)
        if (value.isNotBlank()) out.add(value)
    }
    return out
}

/**
 * 设置页「测试」按钮的统一回报（`*.probe` 三个 op 同构）。
 *
 * `ok` 是测试动作本身的成败，外面那层信封恒为成功 —— 失败时也要能看到
 * 耗时与脱敏后的原因，否则用户只知道「点了一下没反应」。
 */
data class ProbeResult(
    val ok: Boolean,
    val elapsedMs: Long,
    val code: Int,
    val message: String,
    val detail: Map<String, String>,
    /** `electricity.probe` 同一请求带回的完整报告，供 UI 直接刷新卡片（不再二次联网）。 */
    val report: ElectricityReport? = null,
    /** `campusnet.probe` 同一请求带回的完整判态，供 UI 直接刷新卡片。 */
    val campusStatus: CampusStatus? = null,
) {
    companion object {
        /** 可展示字段白名单：上游新增字段一律丢弃，不把未知内容原样摊给用户（P2）。 */
        private val DETAIL_KEYS = listOf(
            "state", "checkedAt",
            "provider", "balance", "unit", "meterStatus", "collectedAt", "estimatedDays", "monthUse", "dataUntil", "dayCount",
            "syncedAt", "week1Monday", "lastWeek", "lessonCount",
        )

        fun from(obj: JSONObject): ProbeResult {
            val detailObj = obj.optJSONObject("detail")
            val detail = LinkedHashMap<String, String>()
            DETAIL_KEYS.forEach { key ->
                if (detailObj?.has(key) != true) return@forEach
                // null / 空值保留为空串，交给 UI 显示占位符「—」；
                // 既不跳过整个字段，也不把字面量 "null" 印到弹窗上。
                detail[key] = if (detailObj.isNull(key)) "" else detailObj.opt(key)?.toString().orEmpty()
            }
            return ProbeResult(
                ok = obj.optBoolean("ok", false),
                elapsedMs = obj.optLong("elapsedMs", 0L),
                code = obj.optInt("code", 0),
                message = obj.optString("message"),
                detail = detail,
                report = obj.optJSONObject("report")?.let { ElectricityReport.from(it) },
                campusStatus = obj.optJSONObject("campusStatus")?.let { CampusStatus.from(it) },
            )
        }
    }
}

/**
 * `log.list` / `log.enable` / `log.clear` 的 `data`：开关状态 + 条数 + 摘要列表。
 *
 * 列表项刻意不含正文：一次抓十几条请求，把整份正文都塞进 state 会让首帧变慢，
 * 而且看列表时并不需要它。正文走 [LogEntry]，点开某条时才取（docs/contract.md §6 规则 10）。
 */
data class LogState(
    val enabled: Boolean,
    val count: Int,
    val entries: List<LogSummary>,
) {
    companion object {
        fun from(obj: JSONObject): LogState = LogState(
            enabled = obj.optBoolean("enabled", false),
            count = obj.optInt("count", 0),
            entries = obj.optJSONArray("entries").mapObjects { LogSummary.from(it) },
        )
    }
}

/** 日志列表项：方法、URL、状态码与耗时；`error` 非空表示这次请求根本没走完。 */
data class LogSummary(
    val seq: Long,
    val at: String,
    val method: String,
    val url: String,
    val status: Int,
    val durationMs: Long,
    val error: String,
) {
    /** 列表右上角的时间：`at` 是 `YYYY-MM-DDTHH:mm:ss.SSS`，只留时分秒。 */
    val clock: String
        get() = if (at.length >= 19) at.substring(11, 19) else at

    companion object {
        fun from(obj: JSONObject): LogSummary = LogSummary(
            seq = obj.optLong("seq"),
            at = obj.optString("at"),
            method = obj.optString("method"),
            url = obj.optString("url"),
            status = obj.optInt("status"),
            durationMs = obj.optLong("durationMs"),
            error = obj.optString("error"),
        )
    }
}

/**
 * `log.detail` 的 `data`：一条完整记录。
 *
 * 标头与正文都是**原始字节**（Go 侧不做字段级脱敏）：排查协议需要看清真实报文。
 * Kotlin 也只在详情页原样展示，不再二次处理 —— 记录只留在本机内存，
 * 与「不入仓库」的隐私口径（P1 / P3）各管一头。
 */
data class LogEntry(
    val seq: Long,
    val at: String,
    val method: String,
    val url: String,
    val status: Int,
    val durationMs: Long,
    val requestHeaders: String,
    val requestBody: String,
    val responseHeaders: String,
    val responseBody: String,
    val error: String,
) {
    /** 详情标题下的时间：`YYYY-MM-DDTHH:mm:ss.SSS` → `YYYY-MM-DD HH:mm:ss.SSS`。 */
    val stamp: String
        get() = if (at.length >= 10) at.replace('T', ' ') else at

    companion object {
        fun from(obj: JSONObject): LogEntry = LogEntry(
            seq = obj.optLong("seq"),
            at = obj.optString("at"),
            method = obj.optString("method"),
            url = obj.optString("url"),
            status = obj.optInt("status"),
            durationMs = obj.optLong("durationMs"),
            requestHeaders = obj.optString("requestHeaders"),
            requestBody = obj.optString("requestBody"),
            responseHeaders = obj.optString("responseHeaders"),
            responseBody = obj.optString("responseBody"),
            error = obj.optString("error"),
        )
    }
}

/**
 * 教务官方全学期成绩汇总（`GradeSummary`，docs/contract.md §7.5）。
 * 只做字段投影，不自行重算 GPA 或学分（AGENTS A3）。
 */
data class GradeSummary(
    val courseCount: Int = 0,
    val totalCredits: Double = 0.0,
    val gpa: Double = 0.0,
    val weightedAvg: Double = 0.0,
    val avgScore: Double = 0.0,
    val statsAt: String = "",
    val gpaNote: String = "",
) {
    companion object {
        fun from(obj: JSONObject): GradeSummary = GradeSummary(
            courseCount = obj.optInt("courseCount", 0),
            totalCredits = obj.optDouble("totalCredits", 0.0),
            gpa = obj.optDouble("gpa", 0.0),
            weightedAvg = obj.optDouble("weightedAvg", 0.0),
            avgScore = obj.optDouble("avgScore", 0.0),
            statsAt = obj.optString("statsAt"),
            gpaNote = obj.optString("gpaNote"),
        )
    }
}

/**
 * 单门课程成绩（`GradeItem`，docs/contract.md §7.5；不含任何教务内部 ID）。
 */
data class GradeItem(
    val term: String,
    val courseCode: String,
    val courseName: String,
    val department: String = "",
    val score: Double? = null,
    val scoreText: String = "",
    val gpa: Double = 0.0,
    val credit: Double = 0.0,
    val hours: Double = 0.0,
    val examMethod: String = "",
    val examNature: String = "",
    val courseAttr: String = "",
    val courseNature: String = "",
    val flag: String = "",
    val retakeTerm: String = "",
    val evalRequired: Boolean = false,
    val passed: Boolean = false,
) {
    companion object {
        fun from(obj: JSONObject): GradeItem {
            val evalRequired = obj.optBoolean("evalRequired", false)
            return GradeItem(
                term = obj.optString("term"),
                courseCode = obj.optString("courseCode"),
                courseName = obj.optString("courseName"),
                department = obj.optString("department"),
                score = if (evalRequired || obj.isNull("score")) null else obj.optDouble("score"),
                scoreText = if (evalRequired) "请评教" else obj.optString("scoreText"),
                gpa = if (evalRequired) 0.0 else obj.optDouble("gpa", 0.0),
                credit = obj.optDouble("credit", 0.0),
                hours = obj.optDouble("hours", 0.0),
                examMethod = obj.optString("examMethod"),
                examNature = obj.optString("examNature"),
                courseAttr = obj.optString("courseAttr"),
                courseNature = obj.optString("courseNature"),
                flag = obj.optString("flag"),
                retakeTerm = obj.optString("retakeTerm"),
                evalRequired = evalRequired,
                passed = if (evalRequired) false else obj.optBoolean("passed", false),
            )
        }
    }
}

/**
 * 单学期小计（`GradeTermSummary`，docs/contract.md §7.5）。
 *
 * 分组头小计的唯一来源：不在 Kotlin 侧累加 `items[].credit`（AGENTS A3），
 * 否则「筛掉未评教条目后的学期小计」会与 Go 侧筛选口径分叉。
 */
data class GradeTermSummary(
    val term: String = "",
    val courseCount: Int = 0,
    val credits: Double = 0.0,
) {
    companion object {
        fun from(obj: JSONObject): GradeTermSummary = GradeTermSummary(
            term = obj.optString("term"),
            courseCount = obj.optInt("courseCount", 0),
            credits = obj.optDouble("credits", 0.0),
        )
    }
}

/**
 * `grades.list` 的 `data`（`GradeReport`，docs/contract.md §7.5）。
 */
data class GradeReport(
    val syncedAt: String = "",
    val summary: GradeSummary = GradeSummary(),
    val terms: List<String> = emptyList(),
    val term: String = "",
    val onlyFailed: Boolean = false,
    val onlyPassed: Boolean = false,
    val termCourseCount: Int = 0,
    val termCredits: Double = 0.0,
    val termSummaries: List<GradeTermSummary> = emptyList(),
    val items: List<GradeItem> = emptyList(),
) {
    companion object {
        fun from(obj: JSONObject): GradeReport = GradeReport(
            syncedAt = obj.optString("syncedAt"),
            summary = GradeSummary.from(obj.optJSONObject("summary") ?: JSONObject()),
            terms = obj.optJSONArray("terms").toStringList(),
            term = obj.optString("term"),
            onlyFailed = obj.optBoolean("onlyFailed", false),
            onlyPassed = obj.optBoolean("onlyPassed", false),
            termCourseCount = obj.optInt("termCourseCount", 0),
            termCredits = obj.optDouble("termCredits", 0.0),
            termSummaries = obj.optJSONArray("termSummaries").mapObjects { GradeTermSummary.from(it) },
            items = obj.optJSONArray("items").mapObjects { GradeItem.from(it) },
        )
    }
}

/** `grades.sync` 的 `data`：同步摘要（不含 Cookie 与内部 ID）。 */
data class GradeSyncResult(
    val syncedAt: String,
    val itemCount: Int,
    val courseCount: Int,
    val totalCredits: Double,
    val gpa: Double,
) {
    companion object {
        fun from(obj: JSONObject): GradeSyncResult = GradeSyncResult(
            syncedAt = obj.optString("syncedAt"),
            itemCount = obj.optInt("itemCount", 0),
            courseCount = obj.optInt("courseCount", 0),
            totalCredits = obj.optDouble("totalCredits", 0.0),
            gpa = obj.optDouble("gpa", 0.0),
        )
    }
}

// ---- 空教室（docs/contract.md §7.6） --------------------------------------

/** 空教室通用下拉选项（校区 / 教学楼 / 默认大节）。 */
data class ClassroomOption(
    val id: String,
    val name: String,
) {
    companion object {
        fun from(obj: JSONObject): ClassroomOption = ClassroomOption(
            id = obj.optString("id"),
            name = obj.optString("name"),
        )
    }
}

/** 空教室查询返回的时间槽（大节）。 */
data class ClassroomSlot(
    val code: String,
    val name: String,
    val startTime: String = "",
    val endTime: String = "",
) {
    companion object {
        fun from(obj: JSONObject): ClassroomSlot = ClassroomSlot(
            code = obj.optString("code"),
            name = obj.optString("name"),
            startTime = obj.optString("startTime"),
            endTime = obj.optString("endTime"),
        )
    }
}

/** `classroom.meta` 的 `data`（当前学期、节次模式、校区与大节字典）。 */
data class ClassroomMeta(
    val term: String = "",
    val periodModeId: String = "",
    val campuses: List<ClassroomOption> = emptyList(),
    val slots: List<ClassroomOption> = emptyList(),
    val updatedAt: String = "",
) {
    companion object {
        fun from(obj: JSONObject): ClassroomMeta = ClassroomMeta(
            term = obj.optString("term"),
            periodModeId = obj.optString("periodModeId"),
            campuses = obj.optJSONArray("campuses").mapObjects { ClassroomOption.from(it) },
            slots = obj.optJSONArray("slots").mapObjects { ClassroomOption.from(it) },
            updatedAt = obj.optString("updatedAt"),
        )
    }
}

/** `classroom.buildings` 的 `data`（所属校区与教学楼列表）。 */
data class ClassroomBuildingList(
    val campusId: String = "",
    val buildings: List<ClassroomOption> = emptyList(),
) {
    companion object {
        fun from(obj: JSONObject): ClassroomBuildingList = ClassroomBuildingList(
            campusId = obj.optString("campusId"),
            buildings = obj.optJSONArray("buildings").mapObjects { ClassroomOption.from(it) },
        )
    }
}

/** `classroom.query` 的请求入参（按周 `week`+`weekday` 与按日期 `date` 互斥）。 */
data class ClassroomQuery(
    val term: String = "",
    val campusId: String = "",
    val buildingId: String = "",
    val week: Int = 0,
    val weekday: Int = 0,
    val date: String = "",
    val slots: List<String> = emptyList(),
    val keyword: String = "",
)

/** 单间空闲教室条目。 */
data class ClassroomItem(
    val id: String,
    val name: String,
    val seats: String = "",
    val roomType: String = "",
) {
    companion object {
        fun from(obj: JSONObject): ClassroomItem = ClassroomItem(
            id = obj.optString("id"),
            name = obj.optString("name"),
            seats = obj.optString("seats"),
            roomType = obj.optString("roomType"),
        )
    }
}

/** `classroom.query` 的 `data`（实时空教室报告，不落盘占座缓存）。 */
data class ClassroomReport(
    val term: String = "",
    val campusId: String = "",
    val campusName: String = "",
    val buildingId: String = "",
    val buildingName: String = "",
    val mode: String = "",
    val week: Int = 0,
    val weekday: Int = 0,
    val date: String = "",
    val slots: List<ClassroomSlot> = emptyList(),
    val totalCount: Int = 0,
    val freeCount: Int = 0,
    val items: List<ClassroomItem> = emptyList(),
    val checkedAt: String = "",
) {
    companion object {
        fun from(obj: JSONObject): ClassroomReport = ClassroomReport(
            term = obj.optString("term"),
            campusId = obj.optString("campusId"),
            campusName = obj.optString("campusName"),
            buildingId = obj.optString("buildingId"),
            buildingName = obj.optString("buildingName"),
            mode = obj.optString("mode"),
            week = obj.optInt("week", 0),
            weekday = obj.optInt("weekday", 0),
            date = obj.optString("date"),
            slots = obj.optJSONArray("slots").mapObjects { ClassroomSlot.from(it) },
            totalCount = obj.optInt("totalCount", 0),
            freeCount = obj.optInt("freeCount", 0),
            items = obj.optJSONArray("items").mapObjects { ClassroomItem.from(it) },
            checkedAt = obj.optString("checkedAt"),
        )
    }
}

// ---- 十项全能（docs/contract.md §7.7） ------------------------------------

/** 五级排名概况（全校 / 学院 / 年级 / 专业 / 班级）。 */
data class TenSkillsRank(
    val school: String = "",
    val college: String = "",
    val grade: String = "",
    val major: String = "",
    val classRank: String = "",
) {
    companion object {
        fun from(obj: JSONObject): TenSkillsRank = TenSkillsRank(
            school = obj.optString("school"),
            college = obj.optString("college"),
            grade = obj.optString("grade"),
            major = obj.optString("major"),
            classRank = obj.optString("class"),
        )
    }
}

/** 五育单个模块（德育 / 智育 / 体育 / 美育 / 劳育）的积分与达标进度。 */
data class TenSkillsModule(
    val key: String = "",
    val name: String = "",
    val bonus: Double = 0.0,
    val deduction: Double = 0.0,
    val total: Double = 0.0,
    val scoreLine: Double = 0.0,
    val met: Boolean = false,
    val deficit: Double = 0.0,
    val statusText: String = "",
) {
    companion object {
        fun from(obj: JSONObject): TenSkillsModule = TenSkillsModule(
            key = obj.optString("key"),
            name = obj.optString("name"),
            bonus = obj.optDouble("bonus", 0.0),
            deduction = obj.optDouble("deduction", 0.0),
            total = obj.optDouble("total", 0.0),
            scoreLine = obj.optDouble("scoreLine", 0.0),
            met = obj.optBoolean("met", false),
            deficit = obj.optDouble("deficit", 0.0),
            statusText = obj.optString("statusText"),
        )
    }
}

/** 学分置换缺分与未修必修预警（Go 侧已清洗 HTML 与个人隐私）。 */
data class TenSkillsWarning(
    val asOfDate: String = "",
    val classCompletedCount: Int = 0,
    val classCompletedPercent: String = "",
    val stage: String = "",
    val missingScores: List<String> = emptyList(),
    val missingRequired: List<String> = emptyList(),
    val summaryText: String = "",
) {
    companion object {
        fun from(obj: JSONObject): TenSkillsWarning = TenSkillsWarning(
            asOfDate = obj.optString("asOfDate"),
            classCompletedCount = obj.optInt("classCompletedCount", 0),
            classCompletedPercent = obj.optString("classCompletedPercent"),
            stage = obj.optString("stage"),
            missingScores = obj.optJSONArray("missingScores").toStringList(),
            missingRequired = obj.optJSONArray("missingRequired").toStringList(),
            summaryText = obj.optString("summaryText"),
        )
    }
}

/** 单条十项全能积分明细（常规五育加扣分或必修项目）。 */
data class TenSkillsItem(
    val kind: String = "",
    val module: String = "",
    val subCategory: String = "",
    val direction: String = "",
    val name: String = "",
    val activity: String = "",
    val level: String = "",
    val award: String = "",
    val note: String = "",
    val score: Double = 0.0,
    val awardedAt: String = "",
    val source: String = "",
) {
    companion object {
        fun from(obj: JSONObject): TenSkillsItem = TenSkillsItem(
            kind = obj.optString("kind"),
            module = obj.optString("module"),
            subCategory = obj.optString("subCategory"),
            direction = obj.optString("direction"),
            name = obj.optString("name"),
            activity = obj.optString("activity"),
            level = obj.optString("level"),
            award = obj.optString("award"),
            note = obj.optString("note"),
            score = obj.optDouble("score", 0.0),
            awardedAt = obj.optString("awardedAt"),
            source = obj.optString("source"),
        )
    }
}

/** 第二课堂五育总览与五级排名。 */
data class TenSkillsSummary(
    val baseScore: Double = 0.0,
    val totalScore: Double = 0.0,
    val metCount: Int = 0,
    val moduleCount: Int = 5,
    val rank: TenSkillsRank = TenSkillsRank(),
    val modules: List<TenSkillsModule> = emptyList(),
) {
    companion object {
        fun from(obj: JSONObject): TenSkillsSummary = TenSkillsSummary(
            baseScore = obj.optDouble("baseScore", 0.0),
            totalScore = obj.optDouble("totalScore", 0.0),
            metCount = obj.optInt("metCount", 0),
            moduleCount = obj.optInt("moduleCount", 5),
            rank = TenSkillsRank.from(obj.optJSONObject("rank") ?: JSONObject()),
            modules = obj.optJSONArray("modules").mapObjects { TenSkillsModule.from(it) },
        )
    }
}

/** `tenskills.report` 的 `data`（不含 Cookie 与学生隐私标识）。 */
data class TenSkillsReport(
    val syncedAt: String = "",
    val summary: TenSkillsSummary = TenSkillsSummary(),
    val warning: TenSkillsWarning = TenSkillsWarning(),
    val moduleFilter: String = "",
    val kindFilter: String = "all",
    val regularCount: Int = 0,
    val requiredCount: Int = 0,
    val items: List<TenSkillsItem> = emptyList(),
) {
    companion object {
        fun from(obj: JSONObject): TenSkillsReport = TenSkillsReport(
            syncedAt = obj.optString("syncedAt"),
            summary = TenSkillsSummary.from(obj.optJSONObject("summary") ?: JSONObject()),
            warning = TenSkillsWarning.from(obj.optJSONObject("warning") ?: JSONObject()),
            moduleFilter = obj.optString("moduleFilter"),
            kindFilter = obj.optString("kindFilter", "all").ifBlank { "all" },
            regularCount = obj.optInt("regularCount", 0),
            requiredCount = obj.optInt("requiredCount", 0),
            items = obj.optJSONArray("items").mapObjects { TenSkillsItem.from(it) },
        )
    }
}

/** `tenskills.sync` 的 `data`：同步摘要（不含 Cookie 与个人隐私）。 */
data class TenSkillsSyncResult(
    val syncedAt: String = "",
    val totalScore: Double = 0.0,
    val baseScore: Double = 0.0,
    val metCount: Int = 0,
    val regularCount: Int = 0,
    val requiredCount: Int = 0,
) {
    companion object {
        fun from(obj: JSONObject): TenSkillsSyncResult = TenSkillsSyncResult(
            syncedAt = obj.optString("syncedAt"),
            totalScore = obj.optDouble("totalScore", 0.0),
            baseScore = obj.optDouble("baseScore", 0.0),
            metCount = obj.optInt("metCount", 0),
            regularCount = obj.optInt("regularCount", 0),
            requiredCount = obj.optInt("requiredCount", 0),
        )
    }
}

// ---- 图书馆（docs/contract.md §7.8） --------------------------------------

/** 馆藏地选项（`library.branches`）。 */
data class LibraryBranchOption(
    val id: String,
    val name: String,
) {
    companion object {
        fun from(obj: JSONObject): LibraryBranchOption = LibraryBranchOption(
            id = obj.optString("id"),
            name = obj.optString("name"),
        )
    }
}

/** 热门检索词（`library.hotwords`）。 */
data class LibraryHotKeyword(
    val keyword: String,
    val count: Int = 0,
) {
    companion object {
        fun from(obj: JSONObject): LibraryHotKeyword = LibraryHotKeyword(
            keyword = obj.optString("keyword"),
            count = obj.optInt("count", 0),
        )
    }
}

/** 公开书目检索单条概要（`LibraryBookSummary`）。 */
data class LibraryBookSummary(
    val refcode: String,
    val docType: String = "",
    val title: String,
    val callNo: String = "",
    val author: String = "",
    val publisher: String = "",
    val pubYear: String = "",
    val isbn: String = "",
    val totalCopies: Int = 0,
    val availableCopies: Int = 0,
) {
    companion object {
        fun from(obj: JSONObject): LibraryBookSummary = LibraryBookSummary(
            refcode = obj.optString("refcode"),
            docType = obj.optString("docType"),
            title = obj.optString("title"),
            callNo = obj.optString("callNo"),
            author = obj.optString("author"),
            publisher = obj.optString("publisher"),
            pubYear = obj.optString("pubYear"),
            isbn = obj.optString("isbn"),
            totalCopies = obj.optInt("totalCopies", 0),
            availableCopies = obj.optInt("availableCopies", 0),
        )
    }
}

/** `library.search` 的分页结果。 */
data class LibrarySearchResult(
    val keyword: String = "",
    val field: String = "title",
    val availableOnly: Boolean = false,
    val branchId: String = "",
    val page: Int = 1,
    val totalPages: Int = 0,
    val pageSize: Int = 20,
    val items: List<LibraryBookSummary> = emptyList(),
) {
    companion object {
        fun from(obj: JSONObject): LibrarySearchResult = LibrarySearchResult(
            keyword = obj.optString("keyword"),
            field = obj.optString("field", "title").ifBlank { "title" },
            availableOnly = obj.optBoolean("availableOnly", false),
            branchId = obj.optString("branchId"),
            page = obj.optInt("page", 1),
            totalPages = obj.optInt("totalPages", 0),
            pageSize = obj.optInt("pageSize", 20),
            items = obj.optJSONArray("items").mapObjects { LibraryBookSummary.from(it) },
        )
    }
}

/** 单册馆藏复本明细（`LibraryHolding`）。 */
data class LibraryHolding(
    val barcode: String = "",
    val callNo: String = "",
    val branchName: String = "",
    val shelfNo: String = "",
    val magazineNo: String = "",
    val state: String = "",
    val circulation: String = "",
    val docType: String = "",
    val available: Boolean = false,
) {
    companion object {
        fun from(obj: JSONObject): LibraryHolding = LibraryHolding(
            barcode = obj.optString("barcode"),
            callNo = obj.optString("callNo"),
            branchName = obj.optString("branchName"),
            shelfNo = obj.optString("shelfNo"),
            magazineNo = obj.optString("magazineNo"),
            state = obj.optString("state"),
            circulation = obj.optString("circulation"),
            docType = obj.optString("docType"),
            available = obj.optBoolean("available", false),
        )
    }
}

/** `library.detail` 的完整书目详情与复本。 */
data class LibraryBookDetail(
    val refcode: String,
    val docType: String = "",
    val views: Int = 0,
    val title: String,
    val author: String = "",
    val personalAuthor: String = "",
    val publisher: String = "",
    val pubYear: String = "",
    val isbn: String = "",
    val price: String = "",
    val physicalDesc: String = "",
    val subject: String = "",
    val classNo: String = "",
    val summary: String = "",
    val callNo: String = "",
    val ratingVotes: Int = 0,
    val totalCopies: Int = 0,
    val availableCopies: Int = 0,
    val holdings: List<LibraryHolding> = emptyList(),
) {
    companion object {
        fun from(obj: JSONObject): LibraryBookDetail = LibraryBookDetail(
            refcode = obj.optString("refcode"),
            docType = obj.optString("docType"),
            views = obj.optInt("views", 0),
            title = obj.optString("title"),
            author = obj.optString("author"),
            personalAuthor = obj.optString("personalAuthor"),
            publisher = obj.optString("publisher"),
            pubYear = obj.optString("pubYear"),
            isbn = obj.optString("isbn"),
            price = obj.optString("price"),
            physicalDesc = obj.optString("physicalDesc"),
            subject = obj.optString("subject"),
            classNo = obj.optString("classNo"),
            summary = obj.optString("summary"),
            callNo = obj.optString("callNo"),
            ratingVotes = obj.optInt("ratingVotes", 0),
            totalCopies = obj.optInt("totalCopies", 0),
            availableCopies = obj.optInt("availableCopies", 0),
            holdings = obj.optJSONArray("holdings").mapObjects { LibraryHolding.from(it) },
        )
    }
}

/** 当前在借单条记录（`LibraryLoan`）。 */
data class LibraryLoan(
    val renewRefcode: String = "",
    val bookRefcode: String = "",
    val barcode: String = "",
    val title: String = "",
    val author: String = "",
    val borrowDate: String = "",
    val dueDate: String = "",
    val renewCount: Int = 0,
    val renewable: Boolean = false,
    val daysRemaining: Int? = null,
    val overdue: Boolean = false,
) {
    companion object {
        fun from(obj: JSONObject): LibraryLoan = LibraryLoan(
            renewRefcode = obj.optString("renewRefcode"),
            bookRefcode = obj.optString("bookRefcode"),
            barcode = obj.optString("barcode"),
            title = obj.optString("title"),
            author = obj.optString("author"),
            borrowDate = obj.optString("borrowDate"),
            dueDate = obj.optString("dueDate"),
            renewCount = obj.optInt("renewCount", 0),
            renewable = obj.optBoolean("renewable", false),
            daysRemaining = if (obj.has("daysRemaining") && !obj.isNull("daysRemaining")) {
                obj.optInt("daysRemaining")
            } else {
                null
            },
            overdue = obj.optBoolean("overdue", false),
        )
    }
}

/** 借阅历史单条记录（`LibraryBorrowHistoryItem`）。 */
data class LibraryBorrowHistoryItem(
    val bookRefcode: String = "",
    val barcode: String = "",
    val title: String = "",
    val author: String = "",
    val borrowDate: String = "",
    val returnDate: String = "",
    val branchName: String = "",
) {
    companion object {
        fun from(obj: JSONObject): LibraryBorrowHistoryItem = LibraryBorrowHistoryItem(
            bookRefcode = obj.optString("bookRefcode"),
            barcode = obj.optString("barcode"),
            title = obj.optString("title"),
            author = obj.optString("author"),
            borrowDate = obj.optString("borrowDate"),
            returnDate = obj.optString("returnDate"),
            branchName = obj.optString("branchName"),
        )
    }
}

/** `library.loans` 的 `data`（在借 + 借阅历史）。 */
data class LibraryLoansReport(
    val syncedAt: String = "",
    val loanCount: Int = 0,
    val historyCount: Int = 0,
    val loans: List<LibraryLoan> = emptyList(),
    val history: List<LibraryBorrowHistoryItem> = emptyList(),
) {
    companion object {
        fun from(obj: JSONObject): LibraryLoansReport = LibraryLoansReport(
            syncedAt = obj.optString("syncedAt"),
            loanCount = obj.optInt("loanCount", 0),
            historyCount = obj.optInt("historyCount", 0),
            loans = obj.optJSONArray("loans").mapObjects { LibraryLoan.from(it) },
            history = obj.optJSONArray("history").mapObjects { LibraryBorrowHistoryItem.from(it) },
        )
    }
}

/** 书架内单条收藏书目（`LibraryShelfItem`）。 */
data class LibraryShelfItem(
    val itemId: String = "",
    val bookRefcode: String = "",
    val title: String = "",
    val author: String = "",
    val publisher: String = "",
    val pubYear: String = "",
    val callNo: String = "",
) {
    companion object {
        fun from(obj: JSONObject): LibraryShelfItem = LibraryShelfItem(
            itemId = obj.optString("itemId"),
            bookRefcode = obj.optString("bookRefcode"),
            title = obj.optString("title"),
            author = obj.optString("author"),
            publisher = obj.optString("publisher"),
            pubYear = obj.optString("pubYear"),
            callNo = obj.optString("callNo"),
        )
    }
}

/** 个人书架及架内书目（`LibraryShelf`）。 */
data class LibraryShelf(
    val id: String = "",
    val name: String = "",
    val bookCount: Int = 0,
    val createdAt: String = "",
    val remark: String = "",
    val items: List<LibraryShelfItem> = emptyList(),
) {
    companion object {
        fun from(obj: JSONObject): LibraryShelf = LibraryShelf(
            id = obj.optString("id"),
            name = obj.optString("name"),
            bookCount = obj.optInt("bookCount", 0),
            createdAt = obj.optString("createdAt"),
            remark = obj.optString("remark"),
            items = obj.optJSONArray("items").mapObjects { LibraryShelfItem.from(it) },
        )
    }
}

/** `library.shelves` 的 `data`。 */
data class LibraryShelvesReport(
    val syncedAt: String = "",
    val shelfCount: Int = 0,
    val shelves: List<LibraryShelf> = emptyList(),
) {
    companion object {
        fun from(obj: JSONObject): LibraryShelvesReport = LibraryShelvesReport(
            syncedAt = obj.optString("syncedAt"),
            shelfCount = obj.optInt("shelfCount", 0),
            shelves = obj.optJSONArray("shelves").mapObjects { LibraryShelf.from(it) },
        )
    }
}

/** `library.sync` 的 `data`。 */
data class LibrarySyncResult(
    val syncedAt: String = "",
    val loanCount: Int = 0,
    val historyCount: Int = 0,
    val shelfCount: Int = 0,
    val shelfBookCount: Int = 0,
) {
    companion object {
        fun from(obj: JSONObject): LibrarySyncResult = LibrarySyncResult(
            syncedAt = obj.optString("syncedAt"),
            loanCount = obj.optInt("loanCount", 0),
            historyCount = obj.optInt("historyCount", 0),
            shelfCount = obj.optInt("shelfCount", 0),
            shelfBookCount = obj.optInt("shelfBookCount", 0),
        )
    }
}

/** `library.loan.renew` / `library.shelf.*` 的 `data`。 */
data class LibraryActionResult(
    val ok: Boolean = false,
    val action: String = "",
    val message: String = "",
    val syncedAt: String = "",
) {
    companion object {
        fun from(obj: JSONObject): LibraryActionResult = LibraryActionResult(
            ok = obj.optBoolean("ok", false),
            action = obj.optString("action"),
            message = obj.optString("message"),
            syncedAt = obj.optString("syncedAt"),
        )
    }
}

/** 解析 `library.branches` 的 `{ "branches": [...] }`。 */
internal fun parseLibraryBranches(obj: JSONObject): List<LibraryBranchOption> =
    obj.optJSONArray("branches").mapObjects { LibraryBranchOption.from(it) }

/** 解析 `library.hotwords` 的 `{ "items": [...] }`。 */
internal fun parseLibraryHotKeywords(obj: JSONObject): List<LibraryHotKeyword> =
    obj.optJSONArray("items").mapObjects { LibraryHotKeyword.from(it) }
