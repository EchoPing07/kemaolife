import Foundation
import Network
import SwiftUI
import UserNotifications
import WidgetKit

@MainActor
final class AppModel: ObservableObject {
    @Published var credentials = KeychainStore.load()
    @Published var selectedTab = 0
    @Published var weekView: WeekView?
    @Published var viewingWeek = 0
    @Published var timetableOffline = false
    @Published var today: DaySchedule?
    @Published var electricity: ElectricityReport?
    @Published var campus = CampusStatus(state: "offline", checkedAt: "", brasName: "", brasAddress: "", vlan: "", deviceIp: "", mac: "")
    @Published var grades: GradeReport?
    @Published var gradesFilterTerm = ""
    @Published var gradesOnlyFailed = false
    @Published var gradesOnlyPassed = false
    @Published var classroomMetaCampuses: [ClassroomOption] = []
    @Published var classroomBuildings: [ClassroomOption] = []
    @Published var classroomSlots: [ClassroomSlot] = []
    @Published var classroomItems: [ClassroomItem] = []
    @Published var classroomSummary = ""
    @Published var tenSkillsSummary = ""
    @Published var tenSkillsModules: [TenSkillsModule] = []
    @Published var tenSkillsItems: [TenSkillsItem] = []
    @Published var tenSkillsWarning = ""
    @Published var libraryBooks: [LibraryBook] = []
    @Published var libraryLoans: [LibraryLoan] = []
    @Published var libraryShelves: [LibraryShelf] = []
    @Published var nfcTags = NfcStore.load()
    @Published var logs: [LogSummary] = []
    @Published var banner: String?
    @Published var initReady = false
    @Published var syncing = false
    @Published var electricityLoading = false
    @Published var campusLoading = false
    @Published var classroomError = ""
    @Published var classroomQuerying = false

    private var lastTimetableSync = Preferences.shared.lastTimetableSyncAt
    private var lastElectricitySync = Preferences.shared.lastElectricitySyncAt
    private var lastGradesSync = Preferences.shared.lastGradesSyncAt
    private var lastTenSkillsSync = Preferences.shared.lastTenSkillsSyncAt
    private var lastLibrarySync = Preferences.shared.lastLibrarySyncAt
    private let monitor = NWPathMonitor()
    private var onWifi = true
    private var started = false
    private var opening = false
    private var launchOpenUntil = Date.distantPast

    init() {
        restoreDisplayCache()
        monitor.pathUpdateHandler = { [weak self] path in
            Task { @MainActor in
                self?.onWifi = path.usesInterfaceType(.wifi)
            }
        }
        monitor.start(queue: DispatchQueue.global(qos: .utility))
    }

    func start() async {
        restoreDisplayCache()
        await initBridge(resetSnapshot: false, resetElectricity: false, resetLibrarySnapshot: false, resetLibrarySession: false)
        await loadCachedTimetable()
        await loadCachedElectricity()
        await loadServiceSummaries()
        started = true
        launchOpenUntil = Date().addingTimeInterval(2)
        await onAppOpen()
    }

    func onSceneActive() async {
        guard started, Date() >= launchOpenUntil else { return }
        await onAppOpen()
    }

    func onAppOpen() async {
        guard started, initReady, !opening else { return }
        opening = true
        defer { opening = false }
        await syncTimetable(force: true)
        await refreshElectricity(force: true)
        await refreshCampus(force: true)
    }

    func initBridge(resetSnapshot: Bool, resetElectricity: Bool, resetLibrarySnapshot: Bool, resetLibrarySession: Bool) async {
        let creds = credentials
        let zone = TimeZone.current
        var config: [String: Any] = [
            "cacheDir": AppGroup.cacheDirectory.path,
            "studentId": creds.studentId,
            "eduPassword": creds.eduPassword,
            "customerCode": creds.customerCode,
            "electricityProvider": creds.electricityProvider,
            "electricitySeparateAuth": !creds.electricityInheritEducation,
            "electricityStudentId": creds.electricityInheritEducation ? "" : creds.electricityStudentId,
            "electricityPassword": creds.electricityInheritEducation ? "" : creds.electricityPassword,
            "electricityRoom": creds.electricityRoom,
            "electricityOpenId": creds.electricityOpenId,
            "libraryUser": creds.libraryUser,
            "libraryPassword": creds.libraryPassword,
            "campusUser": creds.campusUser,
            "campusPassword": creds.campusPassword,
            "campusFingerprint": creds.campusFingerprint,
            "timeZone": zone.identifier,
            "timeZoneOffsetSeconds": zone.secondsFromGMT(),
            "resetSnapshot": resetSnapshot,
            "resetElectricitySession": resetElectricity,
            "resetLibrarySnapshot": resetLibrarySnapshot,
            "resetLibrarySession": resetLibrarySession,
            "requestLog": Preferences.shared.requestLog,
        ]
        let env = await Task.detached { GoBridge.initialize(config: config) }.value
        initReady = env.ok
        if !env.ok { banner = env.errorMessage }
    }

    func saveCredentials(_ next: Credentials, resetSnapshot: Bool, resetElectricity: Bool, resetLibrarySnapshot: Bool, resetLibrarySession: Bool) async {
        credentials = next
        KeychainStore.save(next)
        await initBridge(resetSnapshot: resetSnapshot, resetElectricity: resetElectricity, resetLibrarySnapshot: resetLibrarySnapshot, resetLibrarySession: resetLibrarySession)
        if resetSnapshot {
            weekView = nil
            today = nil
            grades = nil
            tenSkillsSummary = ""
            tenSkillsModules = []
            tenSkillsItems = []
            tenSkillsWarning = ""
            DisplayCache.clearEducation()
        }
        if resetElectricity {
            electricity = nil
            DisplayCache.clearElectricity()
        }
        if resetLibrarySnapshot {
            libraryLoans = []
            libraryShelves = []
            DisplayCache.clearLibrary()
        }
        await onAppOpen()
    }

    func loadCachedTimetable() async {
        let week = viewingWeek
        let env = await call("timetable.week", ["week": week])
        if env.ok {
            weekView = WeekView.from(env)
            if viewingWeek == 0 { viewingWeek = weekView?.week ?? 0 }
        }
        let todayEnv = await call("timetable.today")
        if todayEnv.ok { today = DaySchedule.from(todayEnv.data) }
        if let weekView { DisplayCache.saveTimetable(week: weekView, today: today) }
        publishWidgetSnapshot()
    }

    func syncTimetable(force: Bool) async {
        if !force && Date().timeIntervalSince(lastTimetableSync) < Double(Preferences.shared.timetableIntervalMin * 60) { return }
        lastTimetableSync = Date()
        Preferences.shared.lastTimetableSyncAt = lastTimetableSync
        syncing = true
        let env = await call("timetable.sync")
        syncing = false
        timetableOffline = !env.ok
        if env.ok { await loadCachedTimetable() }
    }

    func changeWeek(_ week: Int) async {
        viewingWeek = week
        await loadCachedTimetable()
    }

    func exportTimetable() async -> URL? {
        let env = await call("timetable.export", ["optimizeLocation": Preferences.shared.exportOptimizeLocation])
        guard env.ok else { banner = env.errorMessage; return nil }
        let csv = JSONValue.string(env.data["csv"])
        let name = JSONValue.string(env.data["filename"]).isEmpty ? "kemaolife-timetable.csv" : JSONValue.string(env.data["filename"])
        let url = FileManager.default.temporaryDirectory.appendingPathComponent(name)
        try? csv.data(using: .utf8)?.write(to: url)
        return url
    }

    func loadCachedElectricity() async {
        if electricity == nil, let cached = DisplayCache.loadElectricity() {
            electricity = cached
        }
    }

    func refreshElectricity(force: Bool) async {
        if !force && Date().timeIntervalSince(lastElectricitySync) < Double(Preferences.shared.electricityIntervalMin * 60) { return }
        lastElectricitySync = Date()
        Preferences.shared.lastElectricitySyncAt = lastElectricitySync
        electricityLoading = true
        let env = await call("electricity.report")
        electricityLoading = false
        if env.ok {
            electricity = ElectricityReport.from(env.data)
            if let electricity { DisplayCache.saveElectricity(electricity) }
            await evaluateElectricityAlert()
        }
    }

    func refreshCampus(force: Bool) async {
        if Preferences.shared.wifiOnlyCampus && !onWifi {
            campus = CampusStatus(state: "offline", checkedAt: campus.checkedAt, brasName: "", brasAddress: "", vlan: "", deviceIp: "", mac: "")
            return
        }
        campusLoading = true
        let env = await call("campusnet.status")
        campusLoading = false
        if env.ok {
            campus = CampusStatus.from(env.data)
            DisplayCache.saveCampus(campus)
        }
    }

    func refreshOverview(force: Bool) async {
        await syncTimetable(force: force)
        await refreshElectricity(force: force)
        await refreshCampus(force: force)
    }

    func loadServiceSummaries() async {
        let gradesEnv = await call("grades.list")
        if gradesEnv.ok {
            grades = GradeReport.from(gradesEnv)
            if let grades { DisplayCache.saveGrades(grades) }
        }
        let tenEnv = await call("tenskills.report", ["kind": "all"])
        if tenEnv.ok { applyTenSkills(tenEnv) }
        await loadCachedLibraryLoans()
        await loadCachedLibraryShelves()
    }

    var campusHasDetails: Bool {
        ![campus.brasName, campus.brasAddress, campus.vlan, campus.deviceIp, campus.mac].allSatisfy(\.isEmpty)
    }

    func campusAction(_ op: String) async {
        if Preferences.shared.wifiOnlyCampus && !onWifi {
            banner = "需连接校园网 WiFi"
            return
        }
        let env = await call(op)
        if !env.ok { banner = env.errorMessage }
        await refreshCampus(force: true)
    }

    func loadGrades() async {
        var params: [String: Any] = ["onlyFailed": gradesOnlyFailed, "onlyPassed": gradesOnlyPassed]
        if !gradesFilterTerm.isEmpty { params["term"] = gradesFilterTerm }
        let env = await call("grades.list", params)
        if env.ok {
            grades = GradeReport.from(env)
            if gradesFilterTerm.isEmpty && !gradesOnlyFailed && !gradesOnlyPassed, let grades {
                DisplayCache.saveGrades(grades)
            }
        }
        if Date().timeIntervalSince(lastGradesSync) >= Double(Preferences.shared.timetableIntervalMin * 60) {
            lastGradesSync = Date()
            Preferences.shared.lastGradesSyncAt = lastGradesSync
            let sync = await call("grades.sync")
            if sync.ok {
                let again = await call("grades.list", params)
                if again.ok {
                    grades = GradeReport.from(again)
                    if gradesFilterTerm.isEmpty && !gradesOnlyFailed && !gradesOnlyPassed, let grades {
                        DisplayCache.saveGrades(grades)
                    }
                }
            }
        }
    }

    func refreshGrades() async {
        lastGradesSync = Date()
        Preferences.shared.lastGradesSyncAt = lastGradesSync
        let sync = await call("grades.sync")
        if !sync.ok { banner = sync.errorMessage }
        await loadGrades()
    }

    func loadClassroomMeta() async {
        let env = await call("classroom.meta")
        if env.ok {
            classroomMetaCampuses = JSONValue.array(env.data["campuses"]).map {
                ClassroomOption(id: JSONValue.string($0["id"]), name: JSONValue.string($0["name"]))
            }
            classroomSlots = JSONValue.array(env.data["slots"]).map {
                ClassroomSlot(
                    code: JSONValue.string($0["id"]),
                    name: JSONValue.string($0["name"]),
                    startTime: JSONValue.string($0["startTime"]),
                    endTime: JSONValue.string($0["endTime"])
                )
            }
            classroomError = ""
            let campusId = Preferences.shared.lastClassroomCampusId.isEmpty ? (classroomMetaCampuses.first?.id ?? "") : Preferences.shared.lastClassroomCampusId
            await loadBuildings(campusId: campusId)
        } else {
            classroomError = env.errorMessage
        }
    }

    func loadBuildings(campusId: String) async {
        Preferences.shared.lastClassroomCampusId = campusId
        let env = await call("classroom.buildings", ["campusId": campusId])
        if env.ok {
            classroomBuildings = JSONValue.array(env.data["buildings"]).map {
                ClassroomOption(id: JSONValue.string($0["id"]), name: JSONValue.string($0["name"]))
            }
        }
    }

    func queryClassroom(campusId: String, buildingId: String, week: Int, weekday: Int, slots: [String], keyword: String) async {
        Preferences.shared.lastClassroomBuildingId = buildingId
        var params: [String: Any] = [
            "campusId": campusId,
            "week": week,
            "weekday": weekday,
            "keyword": keyword,
        ]
        if !buildingId.isEmpty { params["buildingId"] = buildingId }
        if !slots.isEmpty { params["slots"] = slots.joined(separator: ",") }
        classroomQuerying = true
        let env = await call("classroom.query", params)
        classroomQuerying = false
        if env.ok {
            classroomItems = JSONValue.array(env.data["items"]).map {
                ClassroomItem(id: JSONValue.string($0["id"]), name: JSONValue.string($0["name"]), seats: JSONValue.string($0["seats"]), roomType: JSONValue.string($0["roomType"]))
            }
            classroomSummary = "空闲 \(JSONValue.int(env.data["freeCount"])) / 共 \(JSONValue.int(env.data["totalCount"])) 间"
            classroomError = ""
        } else {
            classroomError = env.errorMessage
        }
    }

    func loadTenSkills(module: String, kind: String) async {
        var params: [String: Any] = ["kind": kind]
        if !module.isEmpty { params["module"] = module }
        let env = await call("tenskills.report", params)
        applyTenSkills(env)
        if Date().timeIntervalSince(lastTenSkillsSync) >= Double(Preferences.shared.timetableIntervalMin * 60) {
            lastTenSkillsSync = Date()
            Preferences.shared.lastTenSkillsSyncAt = lastTenSkillsSync
            let sync = await call("tenskills.sync")
            if sync.ok {
                applyTenSkills(await call("tenskills.report", params))
            }
        }
    }

    private func applyTenSkills(_ env: Envelope) {
        guard env.ok else { return }
        let summary = JSONValue.dict(env.data["summary"])
        tenSkillsSummary = "总分 \(JSONValue.double(summary["totalScore"])) · 达标 \(JSONValue.int(summary["metCount"]))/\(JSONValue.int(summary["moduleCount"]))"
        tenSkillsModules = JSONValue.array(summary["modules"]).map {
            TenSkillsModule(key: JSONValue.string($0["key"]), name: JSONValue.string($0["name"]), total: JSONValue.double($0["total"]), scoreLine: JSONValue.double($0["scoreLine"]), met: JSONValue.bool($0["met"]), deficit: JSONValue.double($0["deficit"]))
        }
        tenSkillsItems = JSONValue.array(env.data["items"]).map {
            TenSkillsItem(kind: JSONValue.string($0["kind"]), module: JSONValue.string($0["module"]), name: JSONValue.string($0["name"]), score: JSONValue.double($0["score"]), awardedAt: JSONValue.string($0["awardedAt"]), direction: JSONValue.string($0["direction"]))
        }
        tenSkillsWarning = JSONValue.string(JSONValue.dict(env.data["warning"])["summaryText"])
        DisplayCache.saveTenSkills(summary: tenSkillsSummary, warning: tenSkillsWarning, modules: tenSkillsModules, items: tenSkillsItems)
    }

    func searchLibrary(keyword: String) async {
        let env = await call("library.search", ["keyword": keyword])
        if env.ok {
            libraryBooks = JSONValue.array(env.data["items"]).map {
                LibraryBook(refcode: JSONValue.string($0["refcode"]), title: JSONValue.string($0["title"]), author: JSONValue.string($0["author"]), isbn: JSONValue.string($0["isbn"]), callNo: JSONValue.string($0["callNo"]), availableCopies: JSONValue.int($0["availableCopies"]), totalCopies: JSONValue.int($0["totalCopies"]))
            }
        } else {
            banner = env.errorMessage
        }
    }

    func loadCachedLibraryLoans() async {
        let env = await call("library.loans")
        if env.ok {
            libraryLoans = Self.parseLoans(env.data)
            DisplayCache.saveLibrary(loans: libraryLoans, shelves: libraryShelves)
        }
    }

    func loadCachedLibraryShelves() async {
        let env = await call("library.shelves")
        if env.ok {
            libraryShelves = Self.parseShelves(env.data)
            DisplayCache.saveLibrary(loans: libraryLoans, shelves: libraryShelves)
        }
    }

    func loadLibraryLoans() async {
        await loadCachedLibraryLoans()
        await syncLibraryIfNeeded()
        await loadCachedLibraryLoans()
    }

    func loadLibraryShelves() async {
        await loadCachedLibraryShelves()
        await syncLibraryIfNeeded()
        await loadCachedLibraryShelves()
    }

    private static func parseLoans(_ data: [String: Any]) -> [LibraryLoan] {
        JSONValue.array(data["loans"]).map {
            LibraryLoan(barcode: JSONValue.string($0["barcode"]), title: JSONValue.string($0["title"]), author: JSONValue.string($0["author"]), dueDate: JSONValue.string($0["dueDate"]), renewable: JSONValue.bool($0["renewable"]), renewRefcode: JSONValue.string($0["renewRefcode"]), bookRefcode: JSONValue.string($0["bookRefcode"]))
        }
    }

    private static func parseShelves(_ data: [String: Any]) -> [LibraryShelf] {
        JSONValue.array(data["shelves"]).map { shelf in
            LibraryShelf(
                id: JSONValue.string(shelf["id"]),
                name: JSONValue.string(shelf["name"]),
                bookCount: JSONValue.int(shelf["bookCount"]),
                remark: JSONValue.string(shelf["remark"]),
                items: JSONValue.array(shelf["items"]).map {
                    LibraryBook(refcode: JSONValue.string($0["bookRefcode"]), title: JSONValue.string($0["title"]), author: JSONValue.string($0["author"]), isbn: "", callNo: JSONValue.string($0["callNo"]), availableCopies: 0, totalCopies: 0)
                }
            )
        }
    }

    func renewLoan(_ loan: LibraryLoan) async {
        let env = await call("library.loan.renew", ["refcode": loan.renewRefcode])
        banner = env.ok ? "续借成功" : env.errorMessage
        await loadLibraryLoans()
    }

    func createShelf(name: String) async {
        let env = await call("library.shelf.create", ["name": name])
        if !env.ok { banner = env.errorMessage }
        await loadLibraryShelves()
    }

    func loadLogs() async {
        let env = await call("log.list", ["limit": 100])
        if env.ok {
            logs = JSONValue.array(env.data["entries"]).map {
                LogSummary(seq: JSONValue.int($0["seq"]), method: JSONValue.string($0["method"]), url: JSONValue.string($0["url"]), status: JSONValue.int($0["status"]), durationMs: JSONValue.int($0["durationMs"]))
            }
        }
    }

    func setRequestLog(_ enabled: Bool) async {
        Preferences.shared.requestLog = enabled
        _ = await call("log.enable", ["enabled": enabled])
        await loadLogs()
    }

    func probe(_ op: String) async -> ProbeResult {
        let result = ProbeResult.from(await call(op))
        if let report = result.electricity {
            electricity = report
            DisplayCache.saveElectricity(report)
            await evaluateElectricityAlert()
        }
        if let status = result.campus {
            campus = status
            DisplayCache.saveCampus(status)
        }
        if op == "timetable.probe", result.ok {
            await loadCachedTimetable()
        }
        return result
    }

    private func restoreDisplayCache() {
        if weekView == nil, let cached = DisplayCache.loadTimetable() {
            weekView = cached.week
            today = cached.today
            if viewingWeek == 0 { viewingWeek = cached.week.week }
        }
        if electricity == nil {
            electricity = DisplayCache.loadElectricity()
        }
        if campus.checkedAt.isEmpty, let cached = DisplayCache.loadCampus() {
            campus = cached
        }
        if grades == nil {
            grades = DisplayCache.loadGrades()
        }
        if tenSkillsSummary.isEmpty, let cached = DisplayCache.loadTenSkills() {
            tenSkillsSummary = JSONValue.string(cached["summaryText"])
            tenSkillsWarning = JSONValue.string(cached["warningText"])
            tenSkillsModules = JSONValue.array(cached["modules"]).map {
                TenSkillsModule(key: JSONValue.string($0["key"]), name: JSONValue.string($0["name"]), total: JSONValue.double($0["total"]), scoreLine: JSONValue.double($0["scoreLine"]), met: JSONValue.bool($0["met"]), deficit: JSONValue.double($0["deficit"]))
            }
            tenSkillsItems = JSONValue.array(cached["items"]).map {
                TenSkillsItem(kind: JSONValue.string($0["kind"]), module: JSONValue.string($0["module"]), name: JSONValue.string($0["name"]), score: JSONValue.double($0["score"]), awardedAt: JSONValue.string($0["awardedAt"]), direction: JSONValue.string($0["direction"]))
            }
        }
        if libraryLoans.isEmpty && libraryShelves.isEmpty, let cached = DisplayCache.loadLibrary() {
            libraryLoans = cached.loans
            libraryShelves = cached.shelves
        }
    }

    private func syncLibraryIfNeeded() async {
        guard !credentials.libraryUser.isEmpty else { return }
        if Date().timeIntervalSince(lastLibrarySync) < Double(Preferences.shared.libraryIntervalMin * 60) { return }
        lastLibrarySync = Date()
        Preferences.shared.lastLibrarySyncAt = lastLibrarySync
        _ = await call("library.sync")
    }

    private func evaluateElectricityAlert() async {
        guard Preferences.shared.electricityAlertEnabled, let report = electricity else { return }
        var status: [String: Any] = [
            "provider": report.status.provider,
            "balance": report.status.balance,
            "unit": report.status.unit,
            "collectedAt": report.status.collectedAt,
        ]
        if let days = report.status.estimatedDays { status["estimatedDays"] = days }
        let env = await call("electricity.alert", [
            "status": status,
            "mode": Preferences.shared.electricityAlertMode,
            "balanceThreshold": Preferences.shared.balanceThreshold,
            "daysThreshold": Preferences.shared.daysThreshold,
        ])
        guard env.ok, JSONValue.bool(env.data["notify"]) else { return }
        let content = UNMutableNotificationContent()
        content.title = JSONValue.string(env.data["title"])
        content.body = JSONValue.string(env.data["body"])
        let req = UNNotificationRequest(identifier: "electricity-alert", content: content, trigger: nil)
        try? await UNUserNotificationCenter.current().add(req)
    }

    private func publishWidgetSnapshot() {
        let prefs = Preferences.shared
        func mapDay(_ day: DaySchedule) -> WidgetDay {
            WidgetDay(
                date: day.date,
                weekdayCn: day.weekdayCn,
                week: day.week,
                inSemester: day.inSemester,
                courses: day.entries.map {
                    WidgetCourse(name: $0.name, location: $0.displayLocation(optimize: prefs.optimizeLocation, prefixAt: prefs.prefixAt), teacher: $0.teacher, time: $0.time, periods: $0.periods)
                }
            )
        }
        var upcoming: [WidgetDay] = []
        if let weekView {
            upcoming = weekView.days.map(mapDay)
        }
        let snap = WidgetSnapshot(
            syncedAt: weekView?.syncedAt ?? "",
            today: today.map(mapDay),
            upcoming: upcoming,
            optimizeLocation: prefs.optimizeLocation,
            prefixAt: prefs.prefixAt
        )
        snap.save()
        WidgetCenter.shared.reloadAllTimelines()
    }

    private func call(_ op: String, _ params: [String: Any] = [:]) async -> Envelope {
        await Task.detached { GoBridge.call(op: op, params: params) }.value
    }
}
