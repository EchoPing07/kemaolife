import Foundation

struct CourseEntry: Identifiable, Hashable {
    var id: String { "\(name)-\(periods)-\(location)-\(teacher)" }
    var name: String
    var periods: String
    var time: String
    var teacher: String
    var location: String
    var shortLocation: String
    var weeksText: String

    func displayLocation(optimize: Bool, prefixAt: Bool) -> String {
        let raw = (optimize && !shortLocation.isEmpty) ? shortLocation : location
        if raw.isEmpty { return "" }
        if prefixAt && !raw.hasPrefix("@") { return "@\(raw)" }
        return raw
    }

    static func from(_ obj: [String: Any]) -> CourseEntry {
        CourseEntry(
            name: JSONValue.string(obj["name"]),
            periods: JSONValue.string(obj["periods"]),
            time: JSONValue.string(obj["time"]),
            teacher: JSONValue.string(obj["teacher"]),
            location: JSONValue.string(obj["location"]),
            shortLocation: JSONValue.string(obj["shortLocation"]),
            weeksText: JSONValue.string(obj["weeksText"])
        )
    }
}

struct DaySchedule {
    var date: String
    var week: Int
    var weekday: Int
    var weekdayCn: String
    var inSemester: Bool
    var entries: [CourseEntry]

    static func from(_ obj: [String: Any]) -> DaySchedule {
        DaySchedule(
            date: JSONValue.string(obj["date"]),
            week: JSONValue.int(obj["week"]),
            weekday: JSONValue.int(obj["weekday"]),
            weekdayCn: JSONValue.string(obj["weekdayCn"]),
            inSemester: JSONValue.bool(obj["inSemester"]),
            entries: JSONValue.array(obj["entries"]).map(CourseEntry.from)
        )
    }
}

struct WeekView {
    var week: Int
    var lastWeek: Int
    var days: [DaySchedule]
    var syncedAt: String

    static func from(_ env: Envelope) -> WeekView {
        WeekView(
            week: JSONValue.int(env.data["week"]),
            lastWeek: JSONValue.int(env.data["lastWeek"]),
            days: JSONValue.array(env.data["days"]).map(DaySchedule.from),
            syncedAt: env.syncedAt
        )
    }
}

struct ElectricityStatus {
    var provider: String
    var balance: Double
    var unit: String
    var collectedAt: String
    var todayUse: Double?
    var dailyAvg: Double?
    var estimatedDays: Int?
    var meterStatus: String
    var isQydkcz: Bool { provider == "qydkcz" }

    static func from(_ obj: [String: Any]) -> ElectricityStatus {
        ElectricityStatus(
            provider: JSONValue.string(obj["provider"]).isEmpty ? "wanxiao" : JSONValue.string(obj["provider"]),
            balance: JSONValue.double(obj["balance"]),
            unit: JSONValue.string(obj["unit"]),
            collectedAt: JSONValue.string(obj["collectedAt"]),
            todayUse: JSONValue.optionalDouble(obj, "todayUse"),
            dailyAvg: JSONValue.optionalDouble(obj, "dailyAvg"),
            estimatedDays: JSONValue.optionalInt(obj, "estimatedDays"),
            meterStatus: JSONValue.string(obj["meterStatus"])
        )
    }
}

struct DayUsage: Identifiable {
    var id: String { date }
    var date: String
    var use: Double
}

struct ElectricityReport {
    var status: ElectricityStatus
    var usageDays: [DayUsage]
    var monthUse: Double?
    var dataUntil: String

    static func from(_ obj: [String: Any]) -> ElectricityReport {
        let usage = JSONValue.dict(obj["usage"])
        let days = JSONValue.array(usage["days"]).map {
            DayUsage(date: JSONValue.string($0["date"]), use: JSONValue.double($0["use"]))
        }
        return ElectricityReport(
            status: ElectricityStatus.from(JSONValue.dict(obj["status"])),
            usageDays: days,
            monthUse: usage.isEmpty ? nil : JSONValue.double(usage["monthUse"]),
            dataUntil: JSONValue.string(usage["dataUntil"])
        )
    }
}

struct CampusStatus {
    var state: String
    var checkedAt: String
    var brasName: String
    var brasAddress: String
    var vlan: String
    var deviceIp: String
    var mac: String

    static func from(_ obj: [String: Any]) -> CampusStatus {
        CampusStatus(
            state: JSONValue.string(obj["state"]).isEmpty ? "offline" : JSONValue.string(obj["state"]),
            checkedAt: JSONValue.string(obj["checkedAt"]),
            brasName: JSONValue.string(obj["brasName"]),
            brasAddress: JSONValue.string(obj["brasAddress"]),
            vlan: JSONValue.string(obj["vlan"]),
            deviceIp: JSONValue.string(obj["deviceIp"]),
            mac: JSONValue.string(obj["mac"])
        )
    }
}

struct GradeItem: Identifiable {
    var id: String { "\(term)-\(courseCode)-\(examNature)" }
    var term: String
    var courseCode: String
    var courseName: String
    var scoreText: String
    var gpa: Double
    var credit: Double
    var courseAttr: String
    var examNature: String
    var examMethod: String
    var department: String
    var hours: Double
    var evalRequired: Bool
    var passed: Bool

    static func from(_ obj: [String: Any]) -> GradeItem {
        let eval = JSONValue.bool(obj["evalRequired"])
        return GradeItem(
            term: JSONValue.string(obj["term"]),
            courseCode: JSONValue.string(obj["courseCode"]),
            courseName: JSONValue.string(obj["courseName"]),
            scoreText: eval ? "请评教" : JSONValue.string(obj["scoreText"]),
            gpa: eval ? 0 : JSONValue.double(obj["gpa"]),
            credit: JSONValue.double(obj["credit"]),
            courseAttr: JSONValue.string(obj["courseAttr"]),
            examNature: JSONValue.string(obj["examNature"]),
            examMethod: JSONValue.string(obj["examMethod"]),
            department: JSONValue.string(obj["department"]),
            hours: JSONValue.double(obj["hours"]),
            evalRequired: eval,
            passed: eval ? false : JSONValue.bool(obj["passed"])
        )
    }
}

struct GradeTermSummary: Identifiable {
    var id: String { term }
    var term: String
    var courseCount: Int
    var credits: Double
}

struct GradeReport {
    var syncedAt: String
    var gpa: Double
    var avgScore: Double
    var weightedAvg: Double
    var totalCredits: Double
    var courseCount: Int
    var statsAt: String
    var gpaNote: String
    var terms: [String]
    var termSummaries: [GradeTermSummary]
    var items: [GradeItem]

    static func from(_ env: Envelope) -> GradeReport {
        let summary = JSONValue.dict(env.data["summary"])
        return GradeReport(
            syncedAt: env.syncedAt.isEmpty ? JSONValue.string(env.data["syncedAt"]) : env.syncedAt,
            gpa: JSONValue.double(summary["gpa"]),
            avgScore: JSONValue.double(summary["avgScore"]),
            weightedAvg: JSONValue.double(summary["weightedAvg"]),
            totalCredits: JSONValue.double(summary["totalCredits"]),
            courseCount: JSONValue.int(summary["courseCount"]),
            statsAt: JSONValue.string(summary["statsAt"]),
            gpaNote: JSONValue.string(summary["gpaNote"]),
            terms: (env.data["terms"] as? [Any] ?? []).map { JSONValue.string($0) },
            termSummaries: JSONValue.array(env.data["termSummaries"]).map {
                GradeTermSummary(term: JSONValue.string($0["term"]), courseCount: JSONValue.int($0["courseCount"]), credits: JSONValue.double($0["credits"]))
            },
            items: JSONValue.array(env.data["items"]).map(GradeItem.from)
        )
    }
}
