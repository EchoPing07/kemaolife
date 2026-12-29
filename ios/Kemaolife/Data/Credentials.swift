import Foundation

struct Credentials: Codable, Equatable {
    var studentId: String = ""
    var eduPassword: String = ""
    var electricityProvider: String = "wanxiao"
    var electricityInheritEducation: Bool = true
    var electricityStudentId: String = ""
    var electricityPassword: String = ""
    var electricityRoom: String = ""
    var electricityOpenId: String = ""
    var customerCode: String = "3126"
    var libraryUser: String = ""
    var libraryPassword: String = ""
    var campusUser: String = ""
    var campusPassword: String = ""
    var campusFingerprint: String = ""

    // 老版本 Keychain 存档没有后增字段；合成 Decodable 遇到缺失非可选键会抛错导致凭据整体清空，
    // 因此统一用 decodeIfPresent 回落默认值（与 Android CredentialStore 的 optString 语义一致）。
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        studentId = try c.decodeIfPresent(String.self, forKey: .studentId) ?? ""
        eduPassword = try c.decodeIfPresent(String.self, forKey: .eduPassword) ?? ""
        electricityProvider = try c.decodeIfPresent(String.self, forKey: .electricityProvider) ?? "wanxiao"
        electricityInheritEducation = try c.decodeIfPresent(Bool.self, forKey: .electricityInheritEducation) ?? true
        electricityStudentId = try c.decodeIfPresent(String.self, forKey: .electricityStudentId) ?? ""
        electricityPassword = try c.decodeIfPresent(String.self, forKey: .electricityPassword) ?? ""
        electricityRoom = try c.decodeIfPresent(String.self, forKey: .electricityRoom) ?? ""
        electricityOpenId = try c.decodeIfPresent(String.self, forKey: .electricityOpenId) ?? ""
        customerCode = try c.decodeIfPresent(String.self, forKey: .customerCode) ?? "3126"
        libraryUser = try c.decodeIfPresent(String.self, forKey: .libraryUser) ?? ""
        libraryPassword = try c.decodeIfPresent(String.self, forKey: .libraryPassword) ?? ""
        campusUser = try c.decodeIfPresent(String.self, forKey: .campusUser) ?? ""
        campusPassword = try c.decodeIfPresent(String.self, forKey: .campusPassword) ?? ""
        campusFingerprint = try c.decodeIfPresent(String.self, forKey: .campusFingerprint) ?? ""
    }

    init() {}

    var isQydkcz: Bool { electricityProvider == "qydkcz" }

    var hasEducation: Bool { !studentId.isEmpty && !eduPassword.isEmpty }

    var identityChanged: Bool = false

    /// 从微信电费链接提取纯 openId（wechatUserOpenid 优先于 openId）与 meterId；纯文本原样作为 openId。
    static func parseOpenIdInput(_ raw: String) -> (openId: String, meterId: String) {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard trimmed.hasPrefix("http://") || trimmed.hasPrefix("https://") else {
            return (trimmed, "")
        }
        guard let components = URLComponents(string: trimmed),
              let items = components.queryItems else {
            return ("", "")
        }
        var params: [String: String] = [:]
        for item in items where params[item.name] == nil {
            params[item.name] = item.value ?? ""
        }
        let wechatOpenId = (params["wechatUserOpenid"] ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let plainOpenId = (params["openId"] ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let openId = wechatOpenId.isEmpty ? plainOpenId : wechatOpenId
        let meterId = (params["meterId"] ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        return (openId, meterId)
    }
}
