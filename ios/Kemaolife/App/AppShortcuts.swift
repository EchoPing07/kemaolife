import AppIntents
import UIKit

struct OpenTimetableIntent: AppIntent {
    static var title: LocalizedStringResource = "打开课表"
    static var openAppWhenRun = true

    func perform() async throws -> some IntentResult {
        .result()
    }
}

struct OpenTaobaoCodeIntent: AppIntent {
    static var title: LocalizedStringResource = "淘宝身份码"
    static var openAppWhenRun = false

    func perform() async throws -> some IntentResult {
        await MainActor.run { PickupOpener.openTaobao() }
        return .result()
    }
}

struct OpenPinduoduoCodeIntent: AppIntent {
    static var title: LocalizedStringResource = "拼多多身份码"
    static var openAppWhenRun = false

    func perform() async throws -> some IntentResult {
        await MainActor.run { PickupOpener.openPinduoduo() }
        return .result()
    }
}

struct KemaolifeShortcuts: AppShortcutsProvider {
    static var appShortcuts: [AppShortcut] {
        AppShortcut(intent: OpenTimetableIntent(), phrases: ["打开\(.applicationName)课表"], shortTitle: "课表", systemImageName: "calendar")
        AppShortcut(intent: OpenTaobaoCodeIntent(), phrases: ["用\(.applicationName)打开淘宝身份码"], shortTitle: "淘宝身份码", systemImageName: "qrcode")
        AppShortcut(intent: OpenPinduoduoCodeIntent(), phrases: ["用\(.applicationName)打开拼多多身份码"], shortTitle: "拼多多身份码", systemImageName: "qrcode")
    }
}
