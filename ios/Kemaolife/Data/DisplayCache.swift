import Foundation

/// 冷启动首帧展示镜像。只落 UI 必需字段，不含凭据、Cookie、学号或宿舍标识。
enum DisplayCache {
    private static let version = 1

    static func loadTimetable() -> (week: WeekView, today: DaySchedule?)? {
        guard let obj = read("timetable"), int(obj["version"]) == version else { return nil }
        let days = JSONValue.array(obj["days"]).map(DaySchedule.from)
        guard !days.isEmpty else { return nil }
        let week = WeekView(
            week: JSONValue.int(obj["week"]),
            lastWeek: JSONValue.int(obj["lastWeek"]),
            days: days,
            syncedAt: JSONValue.string(obj["syncedAt"])
        )
        let todayObj = JSONValue.dict(obj["today"])
        let today = todayObj.isEmpty ? nil : DaySchedule.from(todayObj)
        return (week, today)
    }

    static func saveTimetable(week: WeekView, today: DaySchedule?) {
        var obj: [String: Any] = [
            "version": version,
            "week": week.week,
            "lastWeek": week.lastWeek,
            "syncedAt": week.syncedAt,
            "days": week.days.map(dayDict),
        ]
        if let today { obj["today"] = dayDict(today) }
        write("timetable", obj)
    }

    static func clearTimetable() { remove("timetable") }

    static func loadElectricity() -> ElectricityReport? {
        guard let obj = read("electricity"), int(obj["version"]) == version else { return nil }
        let status = JSONValue.dict(obj["status"])
        guard !status.isEmpty else { return nil }
        return ElectricityReport.from(obj)
    }

    static func saveElectricity(_ report: ElectricityReport) {
        var status: [String: Any] = [
            "provider": report.status.provider,
            "balance": report.status.balance,
            "unit": report.status.unit,
            "collectedAt": report.status.collectedAt,
            "meterStatus": report.status.meterStatus,
        ]
        if let todayUse = report.status.todayUse { status["todayUse"] = todayUse }
        if let dailyAvg = report.status.dailyAvg { status["dailyAvg"] = dailyAvg }
        if let estimatedDays = report.status.estimatedDays { status["estimatedDays"] = estimatedDays }
        var obj: [String: Any] = ["version": version, "status": status]
        if !report.status.isQydkcz {
            obj["usage"] = [
                "monthUse": report.monthUse ?? 0,
                "dataUntil": report.dataUntil,
                "days": report.usageDays.map { ["date": $0.date, "use": $0.use] },
            ]
        }
        write("electricity", obj)
    }

    static func clearElectricity() { remove("electricity") }

    static func loadCampus() -> CampusStatus? {
        guard let obj = read("campus"), int(obj["version"]) == version else { return nil }
        return CampusStatus.from(obj)
    }

    static func saveCampus(_ campus: CampusStatus) {
        write("campus", [
            "version": version,
            "state": campus.state,
            "checkedAt": campus.checkedAt,
            "brasName": campus.brasName,
            "brasAddress": campus.brasAddress,
            "vlan": campus.vlan,
            "deviceIp": campus.deviceIp,
            "mac": campus.mac,
        ])
    }

    static func loadGrades() -> GradeReport? {
        guard let obj = read("grades"), int(obj["version"]) == version else { return nil }
        let env = Envelope(ok: true, data: obj, errorCode: 0, errorMessage: "", syncedAt: JSONValue.string(obj["syncedAt"]))
        return GradeReport.from(env)
    }

    static func saveGrades(_ report: GradeReport) {
        write("grades", [
            "version": version,
            "syncedAt": report.syncedAt,
            "summary": [
                "gpa": report.gpa,
                "avgScore": report.avgScore,
                "weightedAvg": report.weightedAvg,
                "totalCredits": report.totalCredits,
                "courseCount": report.courseCount,
                "statsAt": report.statsAt,
                "gpaNote": report.gpaNote,
            ],
            "terms": report.terms,
            "termSummaries": report.termSummaries.map {
                ["term": $0.term, "courseCount": $0.courseCount, "credits": $0.credits]
            },
            "items": report.items.map { item in
                [
                    "term": item.term,
                    "courseCode": item.courseCode,
                    "courseName": item.courseName,
                    "scoreText": item.scoreText,
                    "gpa": item.gpa,
                    "credit": item.credit,
                    "courseAttr": item.courseAttr,
                    "examNature": item.examNature,
                    "examMethod": item.examMethod,
                    "department": item.department,
                    "hours": item.hours,
                    "evalRequired": item.evalRequired,
                    "passed": item.passed,
                ]
            },
        ])
    }

    static func clearGrades() { remove("grades") }

    static func loadTenSkills() -> [String: Any]? {
        guard let obj = read("tenskills"), int(obj["version"]) == version else { return nil }
        return obj
    }

    static func saveTenSkills(summary: String, warning: String, modules: [TenSkillsModule], items: [TenSkillsItem]) {
        write("tenskills", [
            "version": version,
            "summaryText": summary,
            "warningText": warning,
            "modules": modules.map {
                [
                    "key": $0.key,
                    "name": $0.name,
                    "total": $0.total,
                    "scoreLine": $0.scoreLine,
                    "met": $0.met,
                    "deficit": $0.deficit,
                ]
            },
            "items": items.map {
                [
                    "kind": $0.kind,
                    "module": $0.module,
                    "name": $0.name,
                    "score": $0.score,
                    "awardedAt": $0.awardedAt,
                    "direction": $0.direction,
                ]
            },
        ])
    }

    static func clearTenSkills() { remove("tenskills") }

    static func loadLibrary() -> (loans: [LibraryLoan], shelves: [LibraryShelf])? {
        guard let obj = read("library"), int(obj["version"]) == version else { return nil }
        let loans = JSONValue.array(obj["loans"]).map {
            LibraryLoan(
                barcode: JSONValue.string($0["barcode"]),
                title: JSONValue.string($0["title"]),
                author: JSONValue.string($0["author"]),
                dueDate: JSONValue.string($0["dueDate"]),
                renewable: JSONValue.bool($0["renewable"]),
                renewRefcode: JSONValue.string($0["renewRefcode"]),
                bookRefcode: JSONValue.string($0["bookRefcode"])
            )
        }
        let shelves = JSONValue.array(obj["shelves"]).map { shelf in
            LibraryShelf(
                id: JSONValue.string(shelf["id"]),
                name: JSONValue.string(shelf["name"]),
                bookCount: JSONValue.int(shelf["bookCount"]),
                remark: JSONValue.string(shelf["remark"]),
                items: JSONValue.array(shelf["items"]).map {
                    LibraryBook(
                        refcode: JSONValue.string($0["refcode"]),
                        title: JSONValue.string($0["title"]),
                        author: JSONValue.string($0["author"]),
                        isbn: "",
                        callNo: JSONValue.string($0["callNo"]),
                        availableCopies: 0,
                        totalCopies: 0
                    )
                }
            )
        }
        return (loans, shelves)
    }

    static func saveLibrary(loans: [LibraryLoan], shelves: [LibraryShelf]) {
        write("library", [
            "version": version,
            "loans": loans.map {
                [
                    "barcode": $0.barcode,
                    "title": $0.title,
                    "author": $0.author,
                    "dueDate": $0.dueDate,
                    "renewable": $0.renewable,
                    "renewRefcode": $0.renewRefcode,
                    "bookRefcode": $0.bookRefcode,
                ]
            },
            "shelves": shelves.map { shelf in
                [
                    "id": shelf.id,
                    "name": shelf.name,
                    "bookCount": shelf.bookCount,
                    "remark": shelf.remark,
                    "items": shelf.items.map {
                        ["refcode": $0.refcode, "title": $0.title, "author": $0.author, "callNo": $0.callNo]
                    },
                ]
            },
        ])
    }

    static func clearLibrary() { remove("library") }

    static func clearEducation() {
        clearTimetable()
        clearGrades()
        clearTenSkills()
    }

    private static func dayDict(_ day: DaySchedule) -> [String: Any] {
        [
            "date": day.date,
            "week": day.week,
            "weekday": day.weekday,
            "weekdayCn": day.weekdayCn,
            "inSemester": day.inSemester,
            "entries": day.entries.map {
                [
                    "name": $0.name,
                    "periods": $0.periods,
                    "time": $0.time,
                    "teacher": $0.teacher,
                    "location": $0.location,
                    "shortLocation": $0.shortLocation,
                    "weeksText": $0.weeksText,
                ]
            },
        ]
    }

    private static func url(_ name: String) -> URL {
        AppGroup.containerURL.appendingPathComponent("display-\(name).json")
    }

    private static func read(_ name: String) -> [String: Any]? {
        guard let data = try? Data(contentsOf: url(name)),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return nil
        }
        return obj
    }

    private static func write(_ name: String, _ obj: [String: Any]) {
        guard JSONSerialization.isValidJSONObject(obj),
              let data = try? JSONSerialization.data(withJSONObject: obj) else { return }
        try? data.write(to: url(name), options: .atomic)
    }

    private static func remove(_ name: String) {
        try? FileManager.default.removeItem(at: url(name))
    }

    private static func int(_ value: Any?) -> Int { JSONValue.int(value) }
}
