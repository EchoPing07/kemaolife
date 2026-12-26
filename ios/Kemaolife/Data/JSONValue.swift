import Foundation

enum JSONValue {
    static func object(_ raw: String) -> [String: Any] {
        guard let data = raw.data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return [:]
        }
        return obj
    }

    static func stringify(_ obj: [String: Any]) -> String {
        guard let data = try? JSONSerialization.data(withJSONObject: obj, options: []),
              let text = String(data: data, encoding: .utf8) else {
            return "{}"
        }
        return text
    }

    static func dict(_ any: Any?) -> [String: Any] {
        any as? [String: Any] ?? [:]
    }

    static func array(_ any: Any?) -> [[String: Any]] {
        (any as? [Any] ?? []).compactMap { $0 as? [String: Any] }
    }

    static func string(_ any: Any?) -> String {
        if any == nil || any is NSNull { return "" }
        if let s = any as? String { return s }
        return String(describing: any!)
    }

    static func int(_ any: Any?) -> Int {
        if let n = any as? Int { return n }
        if let n = any as? Double { return Int(n) }
        if let s = any as? String { return Int(s) ?? 0 }
        return 0
    }

    static func double(_ any: Any?) -> Double {
        if let n = any as? Double { return n }
        if let n = any as? Int { return Double(n) }
        if let s = any as? String { return Double(s) ?? 0 }
        return 0
    }

    static func bool(_ any: Any?) -> Bool {
        if let b = any as? Bool { return b }
        if let n = any as? Int { return n != 0 }
        return false
    }

    static func optionalDouble(_ obj: [String: Any], _ key: String) -> Double? {
        if obj[key] == nil || obj[key] is NSNull { return nil }
        return double(obj[key])
    }

    static func optionalInt(_ obj: [String: Any], _ key: String) -> Int? {
        if obj[key] == nil || obj[key] is NSNull { return nil }
        return int(obj[key])
    }
}

struct Envelope {
    var ok: Bool
    var data: [String: Any]
    var errorCode: Int
    var errorMessage: String
    var syncedAt: String

    static func parse(_ raw: String) -> Envelope {
        let obj = JSONValue.object(raw)
        let err = JSONValue.dict(obj["error"])
        return Envelope(
            ok: JSONValue.bool(obj["ok"]),
            data: JSONValue.dict(obj["data"]),
            errorCode: JSONValue.int(err["code"]),
            errorMessage: JSONValue.string(err["message"]),
            syncedAt: JSONValue.string(obj["syncedAt"])
        )
    }
}
