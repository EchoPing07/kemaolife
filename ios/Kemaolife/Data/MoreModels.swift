import Foundation

struct ClassroomOption: Identifiable, Hashable {
    var id: String
    var name: String
}

struct ClassroomSlot: Identifiable, Hashable {
    var id: String { code }
    var code: String
    var name: String
    var startTime: String
    var endTime: String
}

struct ClassroomItem: Identifiable {
    var id: String
    var name: String
    var seats: String
    var roomType: String
}

struct TenSkillsModule: Identifiable {
    var id: String { key }
    var key: String
    var name: String
    var total: Double
    var scoreLine: Double
    var met: Bool
    var deficit: Double
}

struct TenSkillsItem: Identifiable {
    var id: String { "\(kind)-\(module)-\(name)-\(awardedAt)" }
    var kind: String
    var module: String
    var name: String
    var score: Double
    var awardedAt: String
    var direction: String
}

struct LibraryBook: Identifiable {
    var id: String { refcode }
    var refcode: String
    var title: String
    var author: String
    var isbn: String
    var callNo: String
    var availableCopies: Int
    var totalCopies: Int
}

struct LibraryLoan: Identifiable {
    var id: String { barcode.isEmpty ? title + dueDate : barcode }
    var barcode: String = ""
    var title: String
    var author: String
    var dueDate: String
    var renewable: Bool
    var renewRefcode: String
    var bookRefcode: String
}

struct LibraryShelf: Identifiable {
    var id: String
    var name: String
    var bookCount: Int
    var remark: String
    var items: [LibraryBook]
}

struct LogSummary: Identifiable {
    var id: Int { seq }
    var seq: Int
    var method: String
    var url: String
    var status: Int
    var durationMs: Int
}

struct ProbeResult {
    var ok: Bool
    var elapsedMs: Int
    var code: Int
    var message: String
    var detail: [(String, String)]
    var electricity: ElectricityReport?
    var campus: CampusStatus?

    static let detailKeys = [
        "state", "checkedAt",
        "provider", "balance", "unit", "meterStatus", "collectedAt", "estimatedDays", "monthUse", "dataUntil", "dayCount",
        "syncedAt", "week1Monday", "lastWeek", "lessonCount",
    ]

    static func from(_ env: Envelope) -> ProbeResult {
        if !env.ok {
            return ProbeResult(ok: false, elapsedMs: 0, code: env.errorCode, message: env.errorMessage, detail: [], electricity: nil, campus: nil)
        }
        let detailObj = JSONValue.dict(env.data["detail"])
        let detail = detailKeys.compactMap { key -> (String, String)? in
            guard detailObj[key] != nil else { return nil }
            let value = JSONValue.string(detailObj[key])
            return (key, value)
        }
        let reportObj = JSONValue.dict(env.data["report"])
        let campusObj = JSONValue.dict(env.data["campusStatus"])
        return ProbeResult(
            ok: JSONValue.bool(env.data["ok"]),
            elapsedMs: JSONValue.int(env.data["elapsedMs"]),
            code: JSONValue.int(env.data["code"]),
            message: JSONValue.string(env.data["message"]),
            detail: detail,
            electricity: reportObj.isEmpty ? nil : ElectricityReport.from(reportObj),
            campus: campusObj.isEmpty ? nil : CampusStatus.from(campusObj)
        )
    }
}

struct NfcTagRecord: Codable, Identifiable, Hashable {
    var id: String
    var name: String
    var uri: String
    var iconKey: String
    var createdAtMs: Double
}

enum NfcStore {
    static var fileURL: URL {
        AppGroup.containerURL.appendingPathComponent("nfc_tags.json")
    }

    static func load() -> [NfcTagRecord] {
        guard let data = try? Data(contentsOf: fileURL),
              let items = try? JSONDecoder().decode([NfcTagRecord].self, from: data) else { return [] }
        return items
    }

    static func save(_ items: [NfcTagRecord]) {
        guard let data = try? JSONEncoder().encode(items) else { return }
        try? data.write(to: fileURL, options: .atomic)
    }
}
