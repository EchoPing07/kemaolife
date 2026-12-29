package com.github.echoping07.kemaolife.data

import com.github.echoping07.kemaolife.ui.AppState
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 只测「信封 → DTO 投影」这一段，不测业务计算。
 *
 * 业务计算（周次、均量、可用天数）全在 Go 侧并有单测，Kotlin 复算一遍只会引入漂移
 * （AGENTS A3）。这里要守住的是：字段名不能拼错、null 与零值不能混淆、失败信封要带 code。
 */
class EnvelopeAndDtoTest {

    @Test
    fun `成功信封解析出 data 与 stale`() {
        val env = Envelope.parse(
            """{"ok":true,"data":{"date":"2026-11-05","week":10,"weekday":4,
               "weekdayCn":"四","inSemester":true,"entries":[]},
               "ts":"2026-11-05T08:00:00+08:00","stale":true,
               "syncedAt":"2026-11-04T21:10:02+08:00"}""",
        )
        assertTrue(env.ok)
        assertTrue(env.stale)
        assertEquals("2026-11-04T21:10:02+08:00", env.syncedAt)

        val day = DaySchedule.from(env.data!!)
        assertEquals("2026-11-05", day.date)
        assertEquals(10, day.week)
        assertEquals("四", day.weekdayCn)
        assertTrue(day.inSemester)
        assertTrue(day.entries.isEmpty())
    }

    @Test
    fun `失败信封带 code 与 message`() {
        val env = Envelope.parse(
            """{"ok":false,"error":{"code":3001,"message":"未配置学号"},"ts":"2026-11-05T08:00:00+08:00"}""",
        )
        assertFalse(env.ok)
        assertNull(env.data)
        assertEquals(3001, env.error?.code)
        assertEquals("未配置学号", env.error?.message)
    }

    @Test
    fun `非法 JSON 归为 4002 而不抛异常`() {
        val env = Envelope.parse("not json")
        assertFalse(env.ok)
        assertEquals(4002, env.error?.code)
    }

    @Test
    fun `电费 dailyAvg 为 null 时保持 null 而不是 0`() {
        // null 有明确语义（无数据 / 无法估算），用 0 代替会让 UI 显示「均量 0 度」，
        // 进而把「没数据」误读成「没用电」（docs/contract.md §7.3）。
        val report = ElectricityReport.from(
            JSONObject(
                """{"status":{"roomName":"<房间>","balance":35.99,"unit":"度",
                   "collectedAt":"2026-11-04T22:41:37+08:00","dailyAvg":null,"estimatedDays":null},
                   "usage":{"yearMonth":"2026-11","monthUse":63.13,"dataUntil":"2026-11-04",
                   "days":[{"date":"2026-11-03","use":11.64},{"date":"2026-11-04","use":11.75}]}}""",
            ),
        )
        assertNull(report.status.dailyAvg)
        assertNull(report.status.estimatedDays)
        assertEquals(Credentials.ELECTRICITY_PROVIDER_WANXIAO, report.status.normalizedProvider)
        assertFalse(report.status.isQydkcz)
        assertEquals(35.99, report.status.balance, 1e-9)
        assertEquals("2026-11-04T22:41:37+08:00", report.status.collectedAt)
        val usage = requireNotNull(report.usage)
        assertEquals(2, usage.days.size)
        assertEquals("2026-11-03", usage.days[0].date)
    }

    @Test
    fun `7-10 栋 qydkcz 电费报告投影兼容 usage 为 null 与 provider`() {
        val report = ElectricityReport.from(
            JSONObject(
                """{"status":{"provider":"qydkcz","roomName":"","roomVerify":"已脱敏",
                   "balance":18.75,"unit":"度","businessType":0,"meterStatus":"正常",
                   "collectedAt":"2026-12-22T20:00:00+08:00","todayUse":null,"dailyAvg":null,"estimatedDays":null},
                   "usage":null}""",
            ),
        )
        assertTrue(report.status.isQydkcz)
        assertEquals(Credentials.ELECTRICITY_PROVIDER_QYDKCZ, report.status.normalizedProvider)
        assertEquals(18.75, report.status.balance, 1e-9)
        assertEquals("正常", report.status.meterStatus)
        assertNull(report.usage)
        assertNull(report.status.todayUse)
        assertNull(report.status.dailyAvg)
        assertNull(report.status.estimatedDays)
    }

    @Test
    fun `凭据分域与 7-10 栋配置完整性及零迁移兼容`() {
        // 老存档缺 provider / password / room：零迁移归为 wanxiao + 继承。
        val legacy = CredentialStore.parseFromJson(
            JSONObject("""{"studentId":"<学号>","eduPassword":"<密码>"}"""),
        )
        assertEquals(Credentials.ELECTRICITY_PROVIDER_WANXIAO, legacy.normalizedElectricityProvider)
        assertFalse(legacy.isQydkcz)
        assertTrue(legacy.electricityInheritEducation)
        assertTrue(legacy.hasCompleteElectricityConfig)

        // 7–10 栋继承教务：需学号 + 教务密码 + 微信 OpenID（保存链接时 meterId 自动写入房间号）。
        val qyInheritIncomplete = Credentials(
            studentId = "<学号>",
            eduPassword = "<密码>",
            electricityProvider = Credentials.ELECTRICITY_PROVIDER_QYDKCZ,
            electricityInheritEducation = true,
            electricityRoom = "",
        )
        assertFalse(qyInheritIncomplete.hasCompleteElectricityConfig)
        val qyInheritComplete = qyInheritIncomplete.copy(
            electricityOpenId = "<openId>",
            electricityRoom = "7-1001",
        )
        assertTrue(qyInheritComplete.hasCompleteElectricityConfig)
        assertEquals("<学号>", qyInheritComplete.electricityAccount)
        assertEquals("<密码>", qyInheritComplete.electricityEffectivePassword)

        // 7–10 栋关闭继承：绝不回落教务密码。
        val qyOwnNoPass = Credentials(
            studentId = "<教务学号>",
            eduPassword = "<教务密码>",
            electricityProvider = Credentials.ELECTRICITY_PROVIDER_QYDKCZ,
            electricityInheritEducation = false,
            electricityStudentId = "<电费学号>",
            electricityPassword = "",
            electricityRoom = "<楼栋>-<房间>",
            electricityOpenId = "<openId>",
        )
        assertEquals("<电费学号>", qyOwnNoPass.electricityAccount)
        assertEquals("", qyOwnNoPass.electricityEffectivePassword)
        assertFalse(qyOwnNoPass.hasCompleteElectricityConfig)

        // mergeForSave：独立模式下密码留空保留旧独立密码；切回继承时清空独立学号与独立密码。
        val prevOwn = qyOwnNoPass.copy(electricityPassword = "<电费密码>")
        val keptOwn = CredentialStore.mergeForSave(
            next = prevOwn.copy(electricityPassword = "", electricityRoom = " <楼栋>-<新房间> "),
            previous = prevOwn,
        )
        assertEquals("<电费密码>", keptOwn.electricityPassword)
        assertEquals("<楼栋>-<新房间>", keptOwn.electricityRoom)

        val backToInherit = CredentialStore.mergeForSave(
            next = prevOwn.copy(electricityInheritEducation = true),
            previous = prevOwn,
        )
        assertEquals("", backToInherit.electricityStudentId)
        assertEquals("", backToInherit.electricityPassword)

        // JSON 往返保留全部新字段。
        val roundTrip = CredentialStore.parseFromJson(CredentialStore.serializeToJson(prevOwn))
        assertEquals(prevOwn, roundTrip)
    }

    @Test
    fun `校园网未知 state 归为 offline 而不是异常`() {
        // 后端若新增状态值，UI 应退化成「不在校园网」而不是崩溃或空白。
        assertEquals(CampusState.OFFLINE, CampusState.from("something-new"))
        assertEquals(CampusState.ONLINE, CampusState.from("online"))
        assertEquals(CampusState.UNAUTH, CampusState.from("unauth"))
    }

    @Test
    fun `校园网动作在 offline 时禁用`() {
        val offline = AppState(campus = CampusStatus(CampusState.OFFLINE, "", ""))
        assertFalse(offline.campusActionsEnabled)

        val online = AppState(campus = CampusStatus(CampusState.ONLINE, "", ""))
        assertTrue(online.campusActionsEnabled)

        // 还没探测过也不能点动作：状态未知时按钮应不可用。
        assertFalse(AppState().campusActionsEnabled)
    }

    @Test
    fun `测试回报 null 值保留为空串并显示占位符`() {
        val probe = ProbeResult.from(
            JSONObject(
                """{"ok":true,"elapsedMs":12,"message":"","detail":{"estimatedDays":null,"collectedAt":""}}""",
            ),
        )
        // null 不能跳过整个字段，也不能序列化成字面量 "null"。
        assertEquals("", probe.detail["estimatedDays"])
        assertEquals("", probe.detail["collectedAt"])
        assertTrue(probe.ok)
        assertEquals(12L, probe.elapsedMs)
    }

    @Test
    fun `测试回报未知字段与动态 payload 被隔离`() {
        val probe = ProbeResult.from(
            JSONObject(
                """{"ok":true,"elapsedMs":1,"message":"","detail":{
                   "balance":35.99,"roomName":"<房间>","roomVerify":"<roomverify>"},
                   "report":{"status":{"balance":35.99,"unit":"度","dailyAvg":null,"estimatedDays":null,
                     "collectedAt":"","roomName":""},
                     "usage":{"yearMonth":"2026-11","monthUse":1.0,"dataUntil":"","days":[]}},
                   "campusStatus":{"state":"online","checkedAt":"","errorMsg":""}}""",
            ),
        )
        // 未知 detail 字段一律丢弃，避免上游新增字段原样摊给用户（P2）。
        assertFalse(probe.detail.containsKey("roomName"))
        assertFalse(probe.detail.containsKey("roomVerify"))
        assertEquals("", probe.report?.status?.roomName)
        assertEquals("2026-11", probe.report?.usage?.yearMonth)
        assertEquals(CampusState.ONLINE, probe.campusStatus?.state)
    }

    @Test
    fun `测试失败回报带固定错误码与中性文案`() {
        val probe = ProbeResult.from(
            JSONObject("""{"ok":false,"elapsedMs":3,"code":3001,"message":"凭据或本地数据不可用"}"""),
        )
        assertFalse(probe.ok)
        assertEquals(3001, probe.code)
        assertEquals("凭据或本地数据不可用", probe.message)
        assertTrue(probe.detail.isEmpty())
    }

    @Test
    fun `凭据老存档缺继承开关时默认打开`() {
        // 与 CredentialStore.fromJson 的兼容口径一致：升级后电费继续复用教务学号。
        val legacy = JSONObject("""{"studentId":"<学号>","eduPassword":"<密码>"}""")
        val inherit = if (legacy.has("electricityInheritEducation")) {
            legacy.optBoolean("electricityInheritEducation")
        } else {
            true
        }
        assertTrue(inherit)
    }

    @Test
    fun `周课表解析出 7 天`() {
        val days = (0 until 7).joinToString(",") {
            """{"date":"2026-11-0${it + 2}","week":10,"weekday":${it + 1},
               "weekdayCn":"一","inSemester":true,"entries":[]}"""
        }
        val env = Envelope.parse("""{"ok":true,"data":{"week":10,"days":[$days]},"ts":""}""")
        val week = WeekSchedule.from(env.data!!)
        assertEquals(10, week.week)
        assertEquals(7, week.days.size)
    }

    @Test
    fun `课节投影 shortLocation 并按开关回退原始地点`() {
        val full = Entry.from(
            JSONObject(
                """{"name":"植物保护","periods":"1-2","time":"08:30~10:00","teacher":"教师甲",
                   "location":"6号楼-219植保实训室（华南园艺植物协同创新中心）",
                   "shortLocation":"6号楼-219","weeksText":"1-16周"}""",
            ),
        )
        assertEquals("6号楼-219", full.shortLocation)
        assertEquals("6号楼-219", full.displayLocation(optimize = true))
        assertEquals("@6号楼-219", full.displayLocation(optimize = true, prefixAt = true))
        assertEquals("6号楼-219植保实训室（华南园艺植物协同创新中心）", full.displayLocation(optimize = false))
        assertEquals("@6号楼-219植保实训室（华南园艺植物协同创新中心）", full.displayLocation(optimize = false, prefixAt = true))

        // 老缓存 / 老版本缺少 shortLocation 时，开启优化也安全回退到原始 location。
        val legacy = Entry.from(
            JSONObject(
                """{"name":"高等数学","periods":"3-4","time":"10:20~11:50","teacher":"教师乙",
                   "location":"3号楼-101","weeksText":"1-16周"}""",
            ),
        )
        assertEquals("", legacy.shortLocation)
        assertEquals("3号楼-101", legacy.displayLocation(optimize = true))
        assertEquals("@3号楼-101", legacy.displayLocation(optimize = true, prefixAt = true))

        // 空课室不加 @；已有 @ 前缀不重复拼接。
        val emptyLoc = legacy.copy(location = "")
        assertEquals("", emptyLoc.displayLocation(optimize = true, prefixAt = true))
        val prefixed = legacy.copy(location = "@3号楼-101")
        assertEquals("@3号楼-101", prefixed.displayLocation(optimize = false, prefixAt = true))

        assertTrue(AppState().optimizeLocationDisplay)
        assertTrue(AppState().prefixLocationAt)
        assertFalse(AppState().hideTimetableOverflow)
        assertFalse(AppState().optimizeLocationExport)
    }

    @Test
    fun `导出信封投影出 csv 与数据时间`() {
        // 导出 op 的 data：csv 正文逐字透传，文件名与数据时间由 Go 侧给出，
        // Kotlin 只做字段投影，不重排、不重拼（AGENTS A3）。
        val header = "课程名称,星期,开始节数,结束节数,老师,地点,周数"
        val row = "高等数学,1,1,2,无,无,1-5"
        val csv = BOM + header + CRLF + row + CRLF

        val envelope = JSONObject()
            .put("ok", true)
            .put("ts", "2026-11-09T22:00:00+08:00")
            .put("syncedAt", "2026-11-09T21:10:02+08:00")
            .put(
                "data",
                JSONObject()
                    .put("csv", csv)
                    .put("filename", "kemaolife-timetable-20261109-2110.csv")
                    .put("syncedAt", "2026-11-09T21:10:02+08:00")
                    .put("lessonCount", 1),
            )

        val env = Envelope.parse(envelope.toString())
        assertTrue(env.ok)
        val export = TimetableExport.from(env.data!!)
        // 正文逐字透传：BOM 与 CRLF 都不能被 Kotlin 侧改写，否则 WPS 打开会乱码 / 串行。
        assertEquals(csv, export.csv)
        assertTrue(export.csv.startsWith(BOM + header))
        assertTrue(export.csv.contains(row))
        assertEquals("kemaolife-timetable-20261109-2110.csv", export.filename)
        assertEquals("2026-11-09T21:10:02+08:00", export.syncedAt)
        assertEquals(1, export.lessonCount)
    }

    @Test
    fun `日志开关默认关闭且列表为空`() {
        // 请求记录默认关闭（docs/contract.md §6 规则 10）：UI 不能因为解析缺字段就显示「已开启」。
        val state = LogState.from(JSONObject("""{"enabled":false,"count":0}"""))
        assertFalse(state.enabled)
        assertEquals(0, state.count)
        assertTrue(state.entries.isEmpty())
    }

    @Test
    fun `日志列表保留后端顺序并投影状态码与耗时`() {
        val state = LogState.from(
            JSONObject(
                """{"enabled":true,"count":2,"entries":[
                   {"seq":9,"at":"2026-11-11T19:11:42.100","method":"POST",
                    "url":"http://<探测地址>/v1/chat/completions","status":200,"durationMs":5181},
                   {"seq":8,"at":"2026-11-11T19:11:25.900","method":"GET",
                    "url":"http://<探测地址>/v1/models","status":0,"durationMs":270,
                    "error":"网络不可达"}]}""",
            ),
        )
        assertTrue(state.enabled)
        assertEquals(2, state.count)
        // 顺序由 Go 侧给出（新的在前），Kotlin 不重排。
        assertEquals(9L, state.entries[0].seq)
        assertEquals("19:11:42", state.entries[0].clock)
        assertEquals(5181L, state.entries[0].durationMs)
        assertEquals("网络不可达", state.entries[1].error)
    }

    @Test
    fun `日志详情逐字透传原始标头与正文`() {
        // 记录的是完整原始报文（Go 侧不做字段级脱敏）：Kotlin 只做字段投影，
        // 不得改写、裁剪或再过滤一遍 —— 否则详情页看到的就不是发出的那个请求了。
        val entry = LogEntry.from(
            JSONObject(
                """{"seq":9,"at":"2026-11-11T19:11:40.490","method":"POST",
                   "url":"http://<探测地址>/api","status":200,"durationMs":3238,
                   "requestHeaders":"Cookie: <会话值>","requestBody":"passwd=<密码>",
                   "responseHeaders":"Content-Type: application/json",
                   "responseBody":"{\"result\":\"0\"}"}""",
            ),
        )
        assertEquals("2026-11-11 19:11:40.490", entry.stamp)
        // 夹具里只用占位符（P1 / P3），真实值不会进仓库。
        assertEquals("Cookie: <会话值>", entry.requestHeaders)
        assertEquals("passwd=<密码>", entry.requestBody)
        assertEquals("""{"result":"0"}""", entry.responseBody)
    }

    @Test
    fun `电费告警判定信封投影出通知正文与去重状态`() {
        val env = Envelope.parse(
            """{"ok":true,"data":{"notify":true,"title":"宿舍电费提醒",
               "body":"剩余 8.50 度，已低于 10 度阈值\n数据截至 2026-11-06 22:48（电表约 1 天延迟）",
               "reason":"balance","state":{"balanceAlerted":true,"daysAlerted":false}},
               "ts":"2026-11-06T22:50:00+08:00"}""",
        )
        assertTrue(env.ok)
        val decision = ElectricityAlertDecision.from(env.data!!)
        assertTrue(decision.notify)
        assertEquals("宿舍电费提醒", decision.title)
        assertTrue(decision.body.contains("数据截至"))
        assertEquals("balance", decision.reason)
        assertTrue(decision.state.balanceAlerted)
        assertFalse(decision.state.daysAlerted)

        val stateJson = decision.state.toJson()
        assertTrue(stateJson.getBoolean("balanceAlerted"))
        assertFalse(stateJson.getBoolean("daysAlerted"))
    }

    @Test
    fun `grades sync 与 grades list 信封投影保留汇总与未评教屏蔽`() {
        val syncEnv = Envelope.parse(
            """{"ok":true,"data":{"syncedAt":"2026-12-10T12:00:00+08:00","itemCount":2,"courseCount":2,"totalCredits":5.0,"gpa":3.45},
               "ts":"2026-12-10T12:00:01+08:00","syncedAt":"2026-12-10T12:00:00+08:00"}""",
        )
        assertTrue(syncEnv.ok)
        val syncResult = GradeSyncResult.from(syncEnv.data!!)
        assertEquals(2, syncResult.itemCount)
        assertEquals(3.45, syncResult.gpa, 1e-9)

        val listEnv = Envelope.parse(
            """{"ok":true,"stale":false,"syncedAt":"2026-12-10T12:00:00+08:00",
               "ts":"2026-12-10T12:00:02+08:00",
               "data":{
                 "syncedAt":"2026-12-10T12:00:00+08:00",
                 "summary":{"courseCount":2,"totalCredits":5.0,"gpa":3.45,"weightedAvg":84.2,"avgScore":85.0,"statsAt":"2026-12-10 12:00:00","gpaNote":"官方说明"},
                 "terms":["2025-2026-2","2025-2026-1"],
                 "term":"2025-2026-2",
                 "onlyFailed":false,
                 "termCourseCount":2,
                 "termCredits":5.0,
                 "items":[
                   {"term":"2025-2026-2","courseCode":"CS101","courseName":"程序设计","score":null,"scoreText":"未认定","gpa":0,"credit":3.0,"examMethod":"考试","examNature":"正常考试","courseAttr":"必修","courseNature":"专业必修课","evalRequired":false,"passed":false},
                   {"term":"2025-2026-2","courseCode":"PE101","courseName":"体育","score":88,"scoreText":"88","gpa":3.8,"credit":2.0,"examMethod":"考查","examNature":"正常考试","courseAttr":"必修","courseNature":"公共必修课","evalRequired":true,"passed":true}
                 ]
               }}""",
        )
        assertTrue(listEnv.ok)
        assertFalse(listEnv.stale)
        val report = GradeReport.from(listEnv.data!!)
        assertEquals(2, report.summary.courseCount)
        assertEquals("官方说明", report.summary.gpaNote)
        assertEquals(listOf("2025-2026-2", "2025-2026-1"), report.terms)
        assertEquals("2025-2026-2", report.term)
        assertEquals(2, report.items.size)

        val uncertified = report.items[0]
        assertNull(uncertified.score)
        assertEquals("未认定", uncertified.scoreText)
        assertFalse(uncertified.passed)

        val evalRequired = report.items[1]
        assertTrue(evalRequired.evalRequired)
        assertNull(evalRequired.score)
        assertEquals("请评教", evalRequired.scoreText)
        assertEquals(0.0, evalRequired.gpa, 1e-9)
        assertFalse(evalRequired.passed)
    }

    @Test
    fun `classroom meta buildings query 信封投影与契约字段一致`() {
        val metaEnv = Envelope.parse(
            """{"ok":true,"ts":"2026-12-13T10:00:00+08:00","data":{
               "term":"2026-2027-1","periodModeId":"default-mode",
               "campuses":[{"id":"c1","name":"白云校区"},{"id":"c2","name":"天河校区"}],
               "slots":[{"id":"0102","name":"第一大节"},{"id":"0304","name":"第二大节"}],
               "updatedAt":"2026-12-13T09:00:00+08:00"}}""",
        )
        assertTrue(metaEnv.ok)
        val meta = ClassroomMeta.from(metaEnv.data!!)
        assertEquals("2026-2027-1", meta.term)
        assertEquals("default-mode", meta.periodModeId)
        assertEquals(2, meta.campuses.size)
        assertEquals("白云校区", meta.campuses[0].name)
        assertEquals("0102", meta.slots[0].id)

        val bEnv = Envelope.parse(
            """{"ok":true,"ts":"2026-12-13T10:00:01+08:00","data":{
               "campusId":"c1","buildings":[{"id":"b1","name":"1号教学楼"}]}}""",
        )
        val bList = ClassroomBuildingList.from(bEnv.data!!)
        assertEquals("c1", bList.campusId)
        assertEquals(1, bList.buildings.size)
        assertEquals("1号教学楼", bList.buildings[0].name)

        val qEnv = Envelope.parse(
            """{"ok":true,"ts":"2026-12-13T10:00:02+08:00","data":{
               "term":"2026-2027-1","campusId":"c1","campusName":"白云校区",
               "buildingId":"b1","buildingName":"1号教学楼",
               "mode":"week","week":10,"weekday":4,
               "slots":[{"code":"0102","name":"第一大节","startTime":"08:30","endTime":"10:00"}],
               "totalCount":20,"freeCount":12,
               "items":[{"id":"r1","name":"1-101","seats":"(50/50)","roomType":"多媒体教室"}],
               "checkedAt":"2026-12-13T10:00:02+08:00"}}""",
        )
        val report = ClassroomReport.from(qEnv.data!!)
        assertEquals("week", report.mode)
        assertEquals(10, report.week)
        assertEquals(4, report.weekday)
        assertEquals(20, report.totalCount)
        assertEquals(12, report.freeCount)
        assertEquals(1, report.items.size)
        assertEquals("1-101", report.items[0].name)
        assertEquals("(50/50)", report.items[0].seats)
        assertEquals("多媒体教室", report.items[0].roomType)
    }

    @Test
    fun `tenskills sync 与 report 信封投影覆盖五级排名五育模块预警与明细`() {
        val syncEnv = Envelope.parse(
            """{"ok":true,"syncedAt":"2026-12-13T12:00:00+08:00","ts":"2026-12-13T12:00:01+08:00",
               "data":{"syncedAt":"2026-12-13T12:00:00+08:00","totalScore":180.5,"baseScore":60,"metCount":5,"regularCount":10,"requiredCount":3}}""",
        )
        assertTrue(syncEnv.ok)
        val syncRes = TenSkillsSyncResult.from(syncEnv.data!!)
        assertEquals(180.5, syncRes.totalScore, 1e-9)
        assertEquals(5, syncRes.metCount)
        assertEquals(10, syncRes.regularCount)
        assertEquals(3, syncRes.requiredCount)

        val repEnv = Envelope.parse(
            """{"ok":true,"stale":false,"syncedAt":"2026-12-13T12:00:00+08:00","ts":"2026-12-13T12:00:02+08:00",
               "data":{
                 "syncedAt":"2026-12-13T12:00:00+08:00",
                 "summary":{
                   "baseScore":60,"totalScore":180.5,"metCount":5,"moduleCount":5,
                   "rank":{"school":"10/5000","college":"3/800","grade":"4/1200","major":"1/100","class":"1/40"},
                   "modules":[{"key":"dy","name":"德育","bonus":36,"deduction":0,"total":36,"scoreLine":32,"met":true,"deficit":0,"statusText":"已达标"}]
                 },
                 "warning":{
                   "asOfDate":"2026-12-13","classCompletedCount":20,"classCompletedPercent":"50%",
                   "stage":"大三","missingScores":[],"missingRequired":[],"summaryText":"已达标"
                 },
                 "moduleFilter":"德育","kindFilter":"regular","regularCount":1,"requiredCount":0,
                 "items":[{"kind":"regular","module":"德育","subCategory":"志愿服务","direction":"加分","name":"义务献血","activity":"校园献血","level":"校级","award":"荣誉证书","note":"备注","score":4.5,"awardedAt":"2026-10-01","source":"系统"}]
               }}""",
        )
        assertTrue(repEnv.ok)
        assertFalse(repEnv.stale)
        val report = TenSkillsReport.from(repEnv.data!!)
        assertEquals("1/40", report.summary.rank.classRank)
        assertEquals("10/5000", report.summary.rank.school)
        assertEquals(1, report.summary.modules.size)
        assertEquals("德育", report.moduleFilter)
        assertEquals("regular", report.kindFilter)
        assertEquals(1, report.items.size)
        assertEquals(4.5, report.items[0].score, 1e-9)
    }

    private companion object {
        /** UTF-8 BOM：用码位构造，源码里不出现不可见字符。 */
        val BOM: String = String(Character.toChars(0xFEFF))

        /** CRLF：同上，避免源码里的行尾被编辑器 / 版本控制改写。 */
        val CRLF: String = String(charArrayOf(13.toChar(), 10.toChar()))
    }
}
