import Foundation

struct WidgetCourse: Codable, Hashable {
    var name: String
    var location: String
    var teacher: String
    var time: String
    var periods: String
}

struct WidgetDay: Codable, Hashable {
    var date: String
    var weekdayCn: String
    var week: Int
    var inSemester: Bool
    var courses: [WidgetCourse]
}

struct WidgetSnapshot: Codable {
    var syncedAt: String
    var today: WidgetDay?
    var upcoming: [WidgetDay]
    var optimizeLocation: Bool
    var prefixAt: Bool

    static let empty = WidgetSnapshot(syncedAt: "", today: nil, upcoming: [], optimizeLocation: true, prefixAt: true)

    static func load() -> WidgetSnapshot {
        guard let data = try? Data(contentsOf: AppGroup.widgetCacheURL),
              let snap = try? JSONDecoder().decode(WidgetSnapshot.self, from: data) else {
            return .empty
        }
        return snap
    }

    func save() {
        guard let data = try? JSONEncoder().encode(self) else { return }
        try? data.write(to: AppGroup.widgetCacheURL, options: .atomic)
    }
}
