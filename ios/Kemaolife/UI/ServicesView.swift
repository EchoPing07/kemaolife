import SwiftUI
import CoreNFC
import UIKit

struct ServicesView: View {
    var body: some View {
        NavigationStack {
            List {
                Section("教务") {
                    NavigationLink("课程成绩") { GradesView() }
                    NavigationLink("空教室") { ClassroomView() }
                    NavigationLink("十项全能") { TenSkillsView() }
                }
                Section("图书馆") {
                    NavigationLink("馆藏找书") { LibrarySearchView() }
                    NavigationLink("馆藏借阅") { LibraryLoansView() }
                    NavigationLink("个人书架") { LibraryShelvesView() }
                }
                Section("快递取件") {
                    Button("淘宝身份码") { PickupOpener.openTaobao() }
                    Button("拼多多身份码") { PickupOpener.openPinduoduo() }
                }
                Section("NFC") {
                    NavigationLink("碰一碰标签") { NfcListView() }
                }
            }
            .navigationTitle("服务")
        }
    }
}

struct GradesView: View {
    @EnvironmentObject var model: AppModel
    @State private var selected: GradeItem?

    var body: some View {
        List {
            if let grades = model.grades {
                Section {
                    LabeledContent("GPA", value: String(format: "%.2f", grades.gpa))
                    LabeledContent("平均成绩", value: String(format: "%.2f", grades.avgScore))
                    LabeledContent("加权平均", value: String(format: "%.2f", grades.weightedAvg))
                    LabeledContent("所修学分", value: String(format: "%.1f", grades.totalCredits))
                    LabeledContent("所修门数", value: "\(grades.courseCount)")
                    if !grades.statsAt.isEmpty { Text("统计于 \(grades.statsAt)").font(.caption).foregroundStyle(.secondary) }
                }
                Section {
                    Picker("筛选", selection: Binding(
                        get: { model.gradesOnlyFailed ? 2 : (model.gradesOnlyPassed ? 1 : 0) },
                        set: { value in
                            model.gradesOnlyFailed = value == 2
                            model.gradesOnlyPassed = value == 1
                            Task { await model.loadGrades() }
                        }
                    )) {
                        Text("全部").tag(0)
                        Text("及格").tag(1)
                        Text("不及格").tag(2)
                    }
                    .pickerStyle(.segmented)
                    Picker("学期", selection: $model.gradesFilterTerm) {
                        Text("全部学期").tag("")
                        ForEach(grades.terms, id: \.self) { Text($0).tag($0) }
                    }
                    .onChange(of: model.gradesFilterTerm) { _, _ in Task { await model.loadGrades() } }
                }
                ForEach(grades.termSummaries) { summary in
                    Section("\(summary.term) · \(summary.courseCount) 门 · \(String(format: "%.1f", summary.credits)) 学分") {
                        ForEach(grades.items.filter { $0.term == summary.term }) { item in
                            Button {
                                selected = item
                            } label: {
                                HStack {
                                    VStack(alignment: .leading) {
                                        Text(item.courseName)
                                        Text("\(item.courseAttr) · \(item.examNature)").font(.caption).foregroundStyle(.secondary)
                                    }
                                    Spacer()
                                    Text(item.scoreText)
                                        .foregroundStyle(item.evalRequired ? .orange : (item.passed ? .green : .red))
                                }
                            }
                        }
                    }
                }
            } else {
                ContentUnavailableView("还没有成绩", systemImage: "graduationcap", description: Text("填写教务账号后进入本页会自动同步。"))
            }
        }
        .navigationTitle("课程成绩")
        .toolbar(.hidden, for: .tabBar)
        .toolbar { Button("刷新") { Task { await model.refreshGrades() } } }
        .task { await model.loadGrades() }
        .sheet(item: $selected) { item in
            NavigationStack {
                List {
                    LabeledContent("课程", value: item.courseName)
                    LabeledContent("成绩", value: item.scoreText)
                    LabeledContent("绩点", value: String(format: "%.1f", item.gpa))
                    LabeledContent("学分", value: String(format: "%.1f", item.credit))
                    LabeledContent("考核", value: item.examMethod)
                    LabeledContent("开课单位", value: item.department)
                }
                .navigationTitle("成绩详情")
            }
            .presentationDetents([.medium])
        }
    }
}

struct ClassroomView: View {
    @EnvironmentObject var model: AppModel
    @State private var campusId = ""
    @State private var buildingId = ""
    @State private var week = 1
    @State private var weekday = 1
    @State private var keyword = ""
    @State private var selectedSlots: Set<String> = []

    var body: some View {
        List {
            Section("筛选") {
                Picker("校区", selection: $campusId) {
                    ForEach(model.classroomMetaCampuses) { Text($0.name).tag($0.id) }
                }
                .onChange(of: campusId) { _, new in Task { await model.loadBuildings(campusId: new) } }
                Picker("教学楼", selection: $buildingId) {
                    Text("全部楼栋").tag("")
                    ForEach(model.classroomBuildings) { Text($0.name).tag($0.id) }
                }
                Stepper("第\(week)周", value: $week, in: 1...30)
                Stepper("星期\(weekday)", value: $weekday, in: 1...7)
                ForEach(model.classroomSlots) { slot in
                    Toggle(slot.name, isOn: Binding(
                        get: { selectedSlots.contains(slot.code) },
                        set: { on in if on { selectedSlots.insert(slot.code) } else { selectedSlots.remove(slot.code) } }
                    ))
                }
                TextField("关键字", text: $keyword)
                Button("查询空教室") {
                    Task { await model.queryClassroom(campusId: campusId, buildingId: buildingId, week: week, weekday: weekday, slots: Array(selectedSlots), keyword: keyword) }
                }
            }
            if !model.classroomSummary.isEmpty {
                Section(model.classroomSummary) {
                    ForEach(model.classroomItems) { item in
                        VStack(alignment: .leading) {
                            Text(item.name)
                            Text("\(item.seats) \(item.roomType)").font(.caption).foregroundStyle(.secondary)
                        }
                    }
                }
            }
        }
        .navigationTitle("空教室")
        .toolbar(.hidden, for: .tabBar)
        .task {
            await model.loadClassroomMeta()
            campusId = Preferences.shared.lastClassroomCampusId.isEmpty ? (model.classroomMetaCampuses.first?.id ?? "") : Preferences.shared.lastClassroomCampusId
            week = model.weekView?.week ?? 1
        }
    }
}

struct TenSkillsView: View {
    @EnvironmentObject var model: AppModel
    @State private var kind = "all"
    @State private var module = ""

    var body: some View {
        List {
            Section {
                Text(model.tenSkillsSummary.isEmpty ? "尚未同步十项全能" : model.tenSkillsSummary)
                if !model.tenSkillsWarning.isEmpty { Text(model.tenSkillsWarning).font(.footnote) }
                ForEach(model.tenSkillsModules) { item in
                    VStack(alignment: .leading) {
                        HStack {
                            Text(item.name)
                            Spacer()
                            Text(item.met ? "达标" : "差 \(String(format: "%.1f", item.deficit))")
                                .foregroundStyle(item.met ? .green : .orange)
                        }
                        ProgressView(value: min(item.total / max(item.scoreLine, 1), 1))
                    }
                }
            }
            Section {
                Picker("类别", selection: $kind) {
                    Text("全部").tag("all")
                    Text("五育").tag("regular")
                    Text("必修").tag("required")
                }
                .pickerStyle(.segmented)
                .onChange(of: kind) { _, _ in Task { await model.loadTenSkills(module: module, kind: kind) } }
            }
            ForEach(model.tenSkillsItems) { item in
                VStack(alignment: .leading) {
                    Text(item.name)
                    Text("\(item.module) · \(item.direction) · \(String(format: "%.1f", item.score))").font(.caption).foregroundStyle(.secondary)
                }
            }
        }
        .navigationTitle("十项全能")
        .toolbar(.hidden, for: .tabBar)
        .task { await model.loadTenSkills(module: module, kind: kind) }
        .toolbar { Button("刷新") { Task { await model.loadTenSkills(module: module, kind: kind) } } }
    }
}

struct LibrarySearchView: View {
    @EnvironmentObject var model: AppModel
    @State private var keyword = ""
    var body: some View {
        List {
            TextField("检索书名", text: $keyword)
                .onSubmit { Task { await model.searchLibrary(keyword: keyword) } }
            Button("搜索") { Task { await model.searchLibrary(keyword: keyword) } }
            ForEach(model.libraryBooks) { book in
                VStack(alignment: .leading) {
                    Text(book.title)
                    Text("\(book.author) · \(book.callNo) · 可借 \(book.availableCopies)/\(book.totalCopies)")
                        .font(.caption).foregroundStyle(.secondary)
                }
            }
        }
        .navigationTitle("馆藏找书")
        .toolbar(.hidden, for: .tabBar)
    }
}

struct LibraryLoansView: View {
    @EnvironmentObject var model: AppModel
    var body: some View {
        List(model.libraryLoans) { loan in
            VStack(alignment: .leading, spacing: 6) {
                Text(loan.title)
                Text("应还 \(loan.dueDate)").font(.caption).foregroundStyle(.secondary)
                if loan.renewable {
                    Button("续借") { Task { await model.renewLoan(loan) } }
                }
            }
        }
        .navigationTitle("馆藏借阅")
        .toolbar(.hidden, for: .tabBar)
        .task { await model.loadLibraryLoans() }
    }
}

struct LibraryShelvesView: View {
    @EnvironmentObject var model: AppModel
    @State private var newName = ""
    var body: some View {
        List {
            Section {
                TextField("新书架名称", text: $newName)
                Button("新建书架") {
                    Task { await model.createShelf(name: newName); newName = "" }
                }
            }
            ForEach(model.libraryShelves) { shelf in
                Section("\(shelf.name) · \(shelf.bookCount)") {
                    ForEach(shelf.items) { book in
                        Text(book.title)
                    }
                }
            }
        }
        .navigationTitle("个人书架")
        .toolbar(.hidden, for: .tabBar)
        .task { await model.loadLibraryShelves() }
    }
}

enum PickupOpener {
    static func openTaobao() {
        open(candidates: [
            "taobao://m.taobao.com/tbopen/index.html?h5Url=https%3A%2F%2Fpages-fast.m.taobao.com%2Fwow%2Fz%2Funiapp%2F1011717%2Flast-mile-fe%2Fend-collect-platform%2Fidentity-code%3Fx-ssr%3Dtrue",
            "tbopen://m.taobao.com/tbopen/index.html?h5Url=https%3A%2F%2Fpages-fast.m.taobao.com%2Fwow%2Fz%2Funiapp%2F1011717%2Flast-mile-fe%2Fend-collect-platform%2Fidentity-code%3Fx-ssr%3Dtrue",
            "https://pages-fast.m.taobao.com/wow/z/uniapp/1011717/last-mile-fe/end-collect-platform/identity-code?x-ssr=true",
        ])
    }

    static func openPinduoduo() {
        open(candidates: [
            "pinduoduo://com.xunmeng.pinduoduo/mdkd/package?tab=ID_CODE&entry_source=11&refer_page_name=login&refer_page_sn=10169",
            "pinduoduo://com.xunmeng.pinduoduo/mdkd/package?tab=ID_CODE&entry_source=11",
            "pinduoduo://com.xunmeng.pinduoduo/mdkd/package",
            "https://m.pinduoduo.net/mdkd/package?entry_source=18&extra_params=from_wx_jump%3D1&p_channel=0",
        ])
    }

    static func open(candidates: [String]) {
        for item in candidates {
            if let url = URL(string: item), UIApplication.shared.canOpenURL(url) {
                UIApplication.shared.open(url)
                return
            }
        }
        if let last = candidates.last, let url = URL(string: last) {
            UIApplication.shared.open(url)
        }
    }
}

struct NfcListView: View {
    @EnvironmentObject var model: AppModel
    @State private var scanning = false
    var body: some View {
        List {
            ForEach(model.nfcTags) { tag in
                Button(tag.name) {
                    if let url = URL(string: tag.uri) { UIApplication.shared.open(url) }
                }
            }
            .onDelete { index in
                model.nfcTags.remove(atOffsets: index)
                NfcStore.save(model.nfcTags)
            }
            Button("添加 NFC 标签") { scanning = true }
        }
        .navigationTitle("NFC")
        .toolbar(.hidden, for: .tabBar)
        .sheet(isPresented: $scanning) {
            NfcScanSheet { uri in
                let record = NfcTagRecord(id: UUID().uuidString, name: uri, uri: uri, iconKey: "nfc", createdAtMs: Date().timeIntervalSince1970 * 1000)
                model.nfcTags.append(record)
                NfcStore.save(model.nfcTags)
            }
        }
    }
}

struct NfcScanSheet: View {
    var onRead: (String) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var message = "把标签靠近 iPhone 顶部"
    var body: some View {
        NavigationStack {
            VStack(spacing: 16) {
                Text(message)
                Button("开始读取") {
                    NfcReader.shared.begin { result in
                        switch result {
                        case .success(let uri):
                            onRead(uri)
                            dismiss()
                        case .failure(let error):
                            message = error.localizedDescription
                        }
                    }
                }
            }
            .padding()
            .navigationTitle("读取 NFC 标签")
            .toolbar { Button("关闭") { dismiss() } }
        }
    }
}

final class NfcReader: NSObject, NFCNDEFReaderSessionDelegate {
    static let shared = NfcReader()
    private var session: NFCNDEFReaderSession?
    private var handler: ((Result<String, Error>) -> Void)?

    func begin(handler: @escaping (Result<String, Error>) -> Void) {
        self.handler = handler
        guard NFCNDEFReaderSession.readingAvailable else {
            handler(.failure(NSError(domain: "nfc", code: 1, userInfo: [NSLocalizedDescriptionKey: "此设备不支持 NFC 读取"])))
            return
        }
        session = NFCNDEFReaderSession(delegate: self, queue: nil, invalidateAfterFirstRead: true)
        session?.alertMessage = "靠近碰一碰标签"
        session?.begin()
    }

    func readerSession(_ session: NFCNDEFReaderSession, didInvalidateWithError error: Error) {}

    func readerSession(_ session: NFCNDEFReaderSession, didDetectNDEFs messages: [NFCNDEFMessage]) {
        for message in messages {
            for record in message.records {
                if let uri = Self.uri(from: record), Self.isSafe(uri) {
                    DispatchQueue.main.async { self.handler?(.success(uri)) }
                    return
                }
            }
        }
        DispatchQueue.main.async {
            self.handler?(.failure(NSError(domain: "nfc", code: 2, userInfo: [NSLocalizedDescriptionKey: "未读到可用链接"])))
        }
    }

    static func uri(from record: NFCNDEFPayload) -> String? {
        if record.typeNameFormat == .nfcWellKnown, record.type == Data([0x55]), record.payload.count > 1 {
            let prefixes = ["", "http://www.", "https://www.", "http://", "https://"]
            let code = Int(record.payload[0])
            let prefix = code < prefixes.count ? prefixes[code] : ""
            let rest = String(data: record.payload.dropFirst(), encoding: .utf8) ?? ""
            return prefix + rest
        }
        if record.typeNameFormat == .absoluteURI {
            return String(data: record.type, encoding: .utf8)
        }
        return nil
    }

    static func isSafe(_ uri: String) -> Bool {
        guard uri.count <= 4096, let url = URL(string: uri), let scheme = url.scheme?.lowercased() else { return false }
        let blocked = ["file", "content", "intent", "javascript", "data", "blob", "about", "vbscript"]
        if blocked.contains(scheme) { return false }
        if scheme == "http" || scheme == "https" { return !(url.host ?? "").isEmpty }
        return true
    }
}
