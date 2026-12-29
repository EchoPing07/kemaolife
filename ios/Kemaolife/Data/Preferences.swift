import Foundation

/// 颜色模式的唯一存储键与合法值；界面用 `@AppStorage` 订阅，保证切换立刻生效。
enum ColorMode: String, CaseIterable {
    case system
    case light
    case dark

    static let storageKey = "colorMode"

    static func resolve(_ raw: String?) -> ColorMode {
        ColorMode(rawValue: raw ?? "") ?? .system
    }
}

final class Preferences {
    static let shared = Preferences()
    private let defaults = UserDefaults.standard

    var timetableIntervalMin: Int {
        get { clamp(defaults.object(forKey: "timetableIntervalMin") as? Int ?? 5) }
        set { defaults.set(clamp(newValue), forKey: "timetableIntervalMin") }
    }

    var electricityIntervalMin: Int {
        get { clamp(defaults.object(forKey: "electricityIntervalMin") as? Int ?? 5) }
        set { defaults.set(clamp(newValue), forKey: "electricityIntervalMin") }
    }

    var libraryIntervalMin: Int {
        get { clamp(defaults.object(forKey: "libraryIntervalMin") as? Int ?? 5) }
        set { defaults.set(clamp(newValue), forKey: "libraryIntervalMin") }
    }

    var optimizeLocation: Bool {
        get { defaults.object(forKey: "optimizeLocation") as? Bool ?? true }
        set { defaults.set(newValue, forKey: "optimizeLocation") }
    }

    var prefixAt: Bool {
        get { defaults.object(forKey: "prefixAt") as? Bool ?? true }
        set { defaults.set(newValue, forKey: "prefixAt") }
    }

    var hideOverflow: Bool {
        get { defaults.bool(forKey: "hideOverflow") }
        set { defaults.set(newValue, forKey: "hideOverflow") }
    }

    var exportOptimizeLocation: Bool {
        get { defaults.bool(forKey: "exportOptimizeLocation") }
        set { defaults.set(newValue, forKey: "exportOptimizeLocation") }
    }

    var wifiOnlyCampus: Bool {
        get { defaults.object(forKey: "wifiOnlyCampus") as? Bool ?? true }
        set { defaults.set(newValue, forKey: "wifiOnlyCampus") }
    }

    var electricityAlertEnabled: Bool {
        get { defaults.object(forKey: "electricityAlertEnabled") as? Bool ?? true }
        set { defaults.set(newValue, forKey: "electricityAlertEnabled") }
    }

    var electricityAlertMode: String {
        get { defaults.string(forKey: "electricityAlertMode") ?? "balance" }
        set { defaults.set(newValue, forKey: "electricityAlertMode") }
    }

    var balanceThreshold: Double {
        get { defaults.object(forKey: "balanceThreshold") as? Double ?? 10 }
        set { defaults.set(newValue, forKey: "balanceThreshold") }
    }

    var daysThreshold: Int {
        get { defaults.object(forKey: "daysThreshold") as? Int ?? 3 }
        set { defaults.set(newValue, forKey: "daysThreshold") }
    }

    var requestLog: Bool {
        get { defaults.bool(forKey: "requestLog") }
        set { defaults.set(newValue, forKey: "requestLog") }
    }

    var lastClassroomCampusId: String {
        get { defaults.string(forKey: "lastClassroomCampusId") ?? "" }
        set { defaults.set(newValue, forKey: "lastClassroomCampusId") }
    }

    var lastClassroomBuildingId: String {
        get { defaults.string(forKey: "lastClassroomBuildingId") ?? "" }
        set { defaults.set(newValue, forKey: "lastClassroomBuildingId") }
    }

    var lastTimetableSyncAt: Date {
        get { date(forKey: "lastTimetableSyncAt") }
        set { defaults.set(newValue.timeIntervalSince1970, forKey: "lastTimetableSyncAt") }
    }

    var lastElectricitySyncAt: Date {
        get { date(forKey: "lastElectricitySyncAt") }
        set { defaults.set(newValue.timeIntervalSince1970, forKey: "lastElectricitySyncAt") }
    }

    var lastGradesSyncAt: Date {
        get { date(forKey: "lastGradesSyncAt") }
        set { defaults.set(newValue.timeIntervalSince1970, forKey: "lastGradesSyncAt") }
    }

    var lastTenSkillsSyncAt: Date {
        get { date(forKey: "lastTenSkillsSyncAt") }
        set { defaults.set(newValue.timeIntervalSince1970, forKey: "lastTenSkillsSyncAt") }
    }

    var lastLibrarySyncAt: Date {
        get { date(forKey: "lastLibrarySyncAt") }
        set { defaults.set(newValue.timeIntervalSince1970, forKey: "lastLibrarySyncAt") }
    }

    private func date(forKey key: String) -> Date {
        let raw = defaults.double(forKey: key)
        return raw > 0 ? Date(timeIntervalSince1970: raw) : .distantPast
    }

    private func clamp(_ value: Int) -> Int { min(1440, max(1, value)) }
}
