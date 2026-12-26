import Foundation
import Kemaolife

enum GoBridge {
    private static let lock = NSLock()
    private(set) static var ready = false
    private(set) static var readyError: String?

    static func initialize(config: [String: Any]) -> Envelope {
        lock.lock()
        defer { lock.unlock() }
        let raw = KemaolifeInit(JSONValue.stringify(config)) ?? ""
        let env = Envelope.parse(raw)
        ready = env.ok
        readyError = env.ok ? nil : env.errorMessage
        return env
    }

    static func call(op: String, params: [String: Any] = [:]) -> Envelope {
        if !ready {
            return Envelope(ok: false, data: [:], errorCode: 2001, errorMessage: readyError ?? "门面尚未就绪", syncedAt: "")
        }
        var req = params
        req["op"] = op
        let raw = KemaolifeCall(JSONValue.stringify(req)) ?? ""
        return Envelope.parse(raw)
    }
}
