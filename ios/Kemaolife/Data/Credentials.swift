import Foundation

struct Credentials: Codable, Equatable {
    var studentId: String = ""
    var eduPassword: String = ""
    var electricityProvider: String = "wanxiao"
    var electricityInheritEducation: Bool = true
    var electricityStudentId: String = ""
    var electricityPassword: String = ""
    var electricityRoom: String = ""
    var customerCode: String = "3126"
    var libraryUser: String = ""
    var libraryPassword: String = ""
    var campusUser: String = ""
    var campusPassword: String = ""
    var campusFingerprint: String = ""

    var isQydkcz: Bool { electricityProvider == "qydkcz" }

    var hasEducation: Bool { !studentId.isEmpty && !eduPassword.isEmpty }

    var identityChanged: Bool = false
}
