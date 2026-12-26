import Foundation

enum AppGroup {
    static let id = "group.com.github.echoping07.kemaolife"

    static var containerURL: URL {
        if let url = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: id) {
            return url
        }
        return FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
    }

    static var cacheDirectory: URL {
        let url = containerURL.appendingPathComponent("go-cache", isDirectory: true)
        try? FileManager.default.createDirectory(at: url, withIntermediateDirectories: true)
        return url
    }

    static var widgetCacheURL: URL {
        containerURL.appendingPathComponent("widget-timetable.json")
    }
}
