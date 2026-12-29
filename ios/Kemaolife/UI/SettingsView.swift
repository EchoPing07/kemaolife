import SwiftUI
import UIKit

struct SettingsView: View {
    @EnvironmentObject var model: AppModel
    @AppStorage(ColorMode.storageKey) private var colorModeRaw = ColorMode.system.rawValue

    var body: some View {
        NavigationStack {
            List {
                Section {
                    NavigationLink {
                        EducationSettingsView()
                    } label: {
                        ServiceRow(title: "教务", subtitle: educationStatus, systemImage: "person.text.rectangle")
                    }
                    NavigationLink {
                        ElectricitySettingsView()
                    } label: {
                        ServiceRow(title: "电费", subtitle: electricityStatus, systemImage: "bolt")
                    }
                    NavigationLink {
                        LibrarySettingsView()
                    } label: {
                        ServiceRow(title: "图书馆", subtitle: libraryStatus, systemImage: "books.vertical")
                    }
                    NavigationLink {
                        CampusSettingsView()
                    } label: {
                        ServiceRow(title: "校园网", subtitle: campusStatus, systemImage: "wifi")
                    }
                } header: {
                    ListSectionHeader(title: "账号与服务")
                }
                Section {
                    Picker(selection: $colorModeRaw) {
                        Text("系统").tag(ColorMode.system.rawValue)
                        Text("浅色").tag(ColorMode.light.rawValue)
                        Text("深色").tag(ColorMode.dark.rawValue)
                    } label: {
                        Label("颜色模式", systemImage: colorModeIcon)
                    }
                } header: {
                    ListSectionHeader(title: "个性化")
                }
                Section {
                    NavigationLink {
                        AboutView()
                    } label: {
                        ServiceRow(title: "关于", subtitle: "版本与开源信息", systemImage: "info.circle")
                    }
                    NavigationLink {
                        LogsView()
                    } label: {
                        ServiceRow(title: "日志", subtitle: Preferences.shared.requestLog ? "正在记录请求" : "查看请求记录", systemImage: "list.bullet.rectangle")
                    }
                    Button(action: openQQ) {
                        ServiceRow(title: "交流", subtitle: "打开 QQ 交流群", systemImage: "bubble.left.and.bubble.right")
                    }
                    .foregroundStyle(.primary)
                    ShareLink(item: "KeMao Life · 科贸生活\n官网：https://echoping07.github.io/kemaolife/\n项目地址：https://github.com/EchoPing07/kemaolife") {
                        ServiceRow(title: "分享", subtitle: "分享官网与项目地址", systemImage: "square.and.arrow.up")
                    }
                    .foregroundStyle(.primary)
                } header: {
                    ListSectionHeader(title: "关于与支持")
                }
            }
            .navigationTitle("设置")
        }
    }

    private var colorModeIcon: String {
        switch ColorMode.resolve(colorModeRaw) {
        case .light: return "sun.max.fill"
        case .dark: return "moon.fill"
        case .system: return "circle.lefthalf.filled"
        }
    }

    private var educationStatus: String {
        model.credentials.hasEducation ? "教务账号已配置" : "尚未配置"
    }

    private var electricityStatus: String {
        let building = model.credentials.isQydkcz ? "7–10 栋" : "1–6 / 11 栋"
        if model.credentials.isQydkcz {
            let accountReady = model.credentials.electricityInheritEducation
                ? model.credentials.hasEducation
                : (!model.credentials.electricityStudentId.isEmpty && !model.credentials.electricityPassword.isEmpty)
            if !accountReady || model.credentials.electricityRoom.isEmpty || model.credentials.electricityOpenId.isEmpty { return "尚未配置" }
        } else if model.credentials.electricityInheritEducation {
            if model.credentials.studentId.isEmpty { return "尚未配置" }
        } else if model.credentials.electricityStudentId.isEmpty {
            return "尚未配置"
        }
        return model.credentials.electricityInheritEducation ? "\(building) · 继承教务" : "\(building) · 独立账号"
    }

    private var libraryStatus: String {
        model.credentials.libraryUser.isEmpty ? "尚未配置" : "图书馆账号已配置"
    }

    private var campusStatus: String {
        model.credentials.campusUser.isEmpty ? "尚未配置" : "校园网账号已配置"
    }

    private func openQQ() {
        if let url = URL(string: "https://qm.qq.com/q/rf4PfFM5RA") {
            UIApplication.shared.open(url)
        }
    }
}

struct EducationSettingsView: View {
    @EnvironmentObject var model: AppModel
    @State private var studentId = ""
    @State private var password = ""
    @State private var interval = 5
    @State private var probing = false
    @State private var showProbe = false
    @State private var probeResult: ProbeResult?

    var body: some View {
        Form {
            Section {
                TextField("学号", text: $studentId)
                    .textInputAutocapitalization(.never)
                    .keyboardType(.asciiCapable)
                SecureField(model.credentials.eduPassword.isEmpty ? "教务密码" : "留空则保持原密码", text: $password)
            } header: {
                ListSectionHeader(title: "账号")
            }
            Section {
                Toggle("课室显示优化", isOn: Binding(get: { Preferences.shared.optimizeLocation }, set: { Preferences.shared.optimizeLocation = $0 }))
                Toggle("课室前显示 @", isOn: Binding(get: { Preferences.shared.prefixAt }, set: { Preferences.shared.prefixAt = $0 }))
                Toggle("过长隐藏", isOn: Binding(get: { Preferences.shared.hideOverflow }, set: { Preferences.shared.hideOverflow = $0 }))
                Toggle("导出优化课室", isOn: Binding(get: { Preferences.shared.exportOptimizeLocation }, set: { Preferences.shared.exportOptimizeLocation = $0 }))
            } header: {
                ListSectionHeader(title: "课表显示")
            }
            Section {
                Stepper("最小查询间隔 \(interval) 分钟", value: $interval, in: 1...1440)
            } header: {
                ListSectionHeader(title: "高级")
            } footer: {
                Text("课表、成绩和十项全能共用这个间隔。开关会立即生效，账号需要保存。")
            }
        }
        .navigationTitle("教务")
        .serviceDestination()
        .toolbar {
            ToolbarItemGroup(placement: .topBarTrailing) {
                Button("测试") { Task { await runProbe() } }
                    .disabled(probing)
                Button("保存") { save() }
                    .fontWeight(.semibold)
            }
        }
        .sheet(isPresented: $showProbe) {
            ProbeSheet(running: probing, result: probeResult) {
                Task { await runProbe() }
            }
        }
        .onAppear {
            studentId = model.credentials.studentId
            interval = Preferences.shared.timetableIntervalMin
        }
    }

    private func save() {
        var next = model.credentials
        let changed = next.studentId != studentId
        next.studentId = studentId
        if !password.isEmpty { next.eduPassword = password }
        Preferences.shared.timetableIntervalMin = interval
        Task { await model.saveCredentials(next, resetSnapshot: changed, resetElectricity: false, resetLibrarySnapshot: false, resetLibrarySession: false) }
    }

    private func runProbe() async {
        showProbe = true
        probing = true
        probeResult = await model.probe("timetable.probe")
        probing = false
    }
}

struct ElectricitySettingsView: View {
    @EnvironmentObject var model: AppModel
    @State private var provider = "wanxiao"
    @State private var inherit = true
    @State private var studentId = ""
    @State private var password = ""
    @State private var room = ""
    @State private var openId = ""
    @State private var customerCode = "3126"
    @State private var interval = 5
    @State private var alertEnabled = true
    @State private var alertMode = "balance"
    @State private var balanceThreshold = 10.0
    @State private var daysThreshold = 3
    @State private var probing = false
    @State private var showProbe = false
    @State private var probeResult: ProbeResult?

    var body: some View {
        Form {
            Section {
                Picker("楼栋", selection: $provider) {
                    Text("1–6 栋 / 11 栋").tag("wanxiao")
                    Text("7–10 栋").tag("qydkcz")
                }
            } header: {
                ListSectionHeader(title: "楼栋")
            }
            Section {
                Toggle("继承教务账号与密码", isOn: $inherit)
                if inherit {
                    LabeledContent("当前学号", value: model.credentials.studentId.isEmpty ? "尚未填写教务学号" : model.credentials.studentId)
                } else {
                    TextField("电费学号", text: $studentId)
                        .textInputAutocapitalization(.never)
                        .keyboardType(.asciiCapable)
                    if provider == "qydkcz" {
                        SecureField("电费密码", text: $password)
                    }
                }
                if provider == "qydkcz" {
                    TextField("房间号，如 7-1001", text: $room)
                        .textInputAutocapitalization(.never)
                    VStack(alignment: .leading, spacing: 4) {
                        TextField("粘贴链接或 OpenID", text: $openId)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                        Text("微信电费页右上角「复制链接」粘贴即可，自动填入房间号")
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                    }
                }
            } header: {
                ListSectionHeader(title: "账号")
            }
            Section {
                Toggle("低电费提醒", isOn: $alertEnabled)
                if alertEnabled {
                    Picker("提醒方式", selection: $alertMode) {
                        Text("按剩余电量").tag("balance")
                        if provider != "qydkcz" {
                            Text("按可用天数").tag("days")
                        }
                    }
                    if alertMode == "days", provider != "qydkcz" {
                        Stepper("可用天数 ≤ \(daysThreshold) 天", value: $daysThreshold, in: 1...30)
                    } else {
                        Stepper("剩余电量 ≤ \(String(format: "%.0f", balanceThreshold)) 度", value: $balanceThreshold, in: 1...100)
                    }
                }
            } header: {
                ListSectionHeader(title: "通知")
            }
            Section {
                if provider == "wanxiao" {
                    HStack {
                        Text("学校代码")
                        Spacer()
                        TextField("3126", text: $customerCode)
                            .keyboardType(.numberPad)
                            .multilineTextAlignment(.trailing)
                            .frame(maxWidth: 120)
                    }
                }
                Stepper("最小查询间隔 \(interval) 分钟", value: $interval, in: 1...1440)
            } header: {
                ListSectionHeader(title: "高级")
            }
        }
        .navigationTitle("电费")
        .serviceDestination()
        .sheet(isPresented: $showProbe) {
            ProbeSheet(running: probing, result: probeResult) {
                Task { await runProbe() }
            }
        }
        .toolbar {
            ToolbarItemGroup(placement: .topBarTrailing) {
                Button("测试") { Task { await runProbe() } }
                    .disabled(probing)
                Button("保存") { save() }
                    .fontWeight(.semibold)
            }
        }
        .onAppear {
            provider = model.credentials.electricityProvider
            inherit = model.credentials.electricityInheritEducation
            studentId = model.credentials.electricityStudentId
            room = model.credentials.electricityRoom
            openId = model.credentials.electricityOpenId
            customerCode = model.credentials.customerCode
            interval = Preferences.shared.electricityIntervalMin
            alertEnabled = Preferences.shared.electricityAlertEnabled
            alertMode = Preferences.shared.electricityAlertMode
            balanceThreshold = Preferences.shared.balanceThreshold
            daysThreshold = Preferences.shared.daysThreshold
        }
        .onChange(of: provider) { _, new in
            if new == "qydkcz" { alertMode = "balance" }
        }
    }

    private func save() {
        var next = model.credentials
        let parsed = Credentials.parseOpenIdInput(openId)
        let nextRoom = parsed.meterId.isEmpty ? room.trimmingCharacters(in: .whitespacesAndNewlines) : parsed.meterId
        let nextOpenId = parsed.openId
        let changed = next.electricityProvider != provider || next.electricityRoom != nextRoom || next.electricityInheritEducation != inherit || next.electricityOpenId != nextOpenId
        next.electricityProvider = provider
        next.electricityInheritEducation = inherit
        next.electricityStudentId = inherit ? "" : studentId
        if !password.isEmpty { next.electricityPassword = password }
        next.electricityRoom = nextRoom
        next.electricityOpenId = nextOpenId
        next.customerCode = customerCode
        Preferences.shared.electricityIntervalMin = interval
        Preferences.shared.electricityAlertEnabled = alertEnabled
        Preferences.shared.electricityAlertMode = alertMode
        Preferences.shared.balanceThreshold = balanceThreshold
        Preferences.shared.daysThreshold = daysThreshold
        Task { await model.saveCredentials(next, resetSnapshot: false, resetElectricity: changed, resetLibrarySnapshot: false, resetLibrarySession: false) }
    }

    private func runProbe() async {
        showProbe = true
        probing = true
        probeResult = await model.probe("electricity.probe")
        probing = false
    }
}

struct LibrarySettingsView: View {
    @EnvironmentObject var model: AppModel
    @State private var user = ""
    @State private var password = ""
    @State private var interval = 5
    @State private var probing = false
    @State private var showProbe = false
    @State private var probeResult: ProbeResult?

    var body: some View {
        Form {
            Section {
                TextField("图书馆账号", text: $user)
                    .textInputAutocapitalization(.never)
                SecureField(model.credentials.libraryPassword.isEmpty ? "图书馆密码" : "留空则保持原密码", text: $password)
            } header: {
                ListSectionHeader(title: "账号")
            } footer: {
                Text("一般为学号，初始密码通常为身份证后 6 位。")
            }
            Section {
                Stepper("最小查询间隔 \(interval) 分钟", value: $interval, in: 1...1440)
            } header: {
                ListSectionHeader(title: "高级")
            }
        }
        .navigationTitle("图书馆")
        .serviceDestination()
        .sheet(isPresented: $showProbe) {
            ProbeSheet(running: probing, result: probeResult) {
                Task { await runProbe() }
            }
        }
        .toolbar {
            ToolbarItemGroup(placement: .topBarTrailing) {
                Button("测试") { Task { await runProbe() } }
                    .disabled(probing)
                Button("保存") { save() }
                    .fontWeight(.semibold)
            }
        }
        .onAppear {
            user = model.credentials.libraryUser
            interval = Preferences.shared.libraryIntervalMin
        }
    }

    private func save() {
        var next = model.credentials
        let changed = next.libraryUser != user
        next.libraryUser = user
        if !password.isEmpty { next.libraryPassword = password }
        Preferences.shared.libraryIntervalMin = interval
        Task { await model.saveCredentials(next, resetSnapshot: false, resetElectricity: false, resetLibrarySnapshot: changed, resetLibrarySession: !changed && !password.isEmpty) }
    }

    private func runProbe() async {
        showProbe = true
        probing = true
        probeResult = await model.probe("library.probe")
        probing = false
    }
}

struct CampusSettingsView: View {
    @EnvironmentObject var model: AppModel
    @State private var user = ""
    @State private var password = ""
    @State private var fingerprint = ""
    @State private var probing = false
    @State private var showProbe = false
    @State private var probeResult: ProbeResult?

    var body: some View {
        Form {
            Section {
                TextField("校园网账号", text: $user)
                    .textInputAutocapitalization(.never)
                SecureField(model.credentials.campusPassword.isEmpty ? "校园网密码" : "留空则保持原密码", text: $password)
                TextField("指纹（选填）", text: $fingerprint)
                    .textInputAutocapitalization(.never)
            } header: {
                ListSectionHeader(title: "账号")
            }
            Section {
                Toggle("仅在 Wi-Fi 下探测", isOn: Binding(get: { Preferences.shared.wifiOnlyCampus }, set: { Preferences.shared.wifiOnlyCampus = $0 }))
            } footer: {
                Text("打开后，非 Wi-Fi 环境不会探测、登录或下线。这个开关会立即生效。")
            }
        }
        .navigationTitle("校园网")
        .serviceDestination()
        .sheet(isPresented: $showProbe) {
            ProbeSheet(running: probing, result: probeResult) {
                Task { await runProbe() }
            }
        }
        .toolbar {
            ToolbarItemGroup(placement: .topBarTrailing) {
                Button("测试") { Task { await runProbe() } }
                    .disabled(probing)
                Button("保存") { save() }
                    .fontWeight(.semibold)
            }
        }
        .onAppear {
            user = model.credentials.campusUser
            fingerprint = model.credentials.campusFingerprint
        }
    }

    private func save() {
        var next = model.credentials
        next.campusUser = user
        if !password.isEmpty { next.campusPassword = password }
        next.campusFingerprint = fingerprint
        Task { await model.saveCredentials(next, resetSnapshot: false, resetElectricity: false, resetLibrarySnapshot: false, resetLibrarySession: false) }
    }

    private func runProbe() async {
        showProbe = true
        probing = true
        probeResult = await model.probe("campusnet.probe")
        probing = false
    }
}

struct AboutView: View {
    @State private var latest = ""
    @State private var checking = false

    var body: some View {
        List {
            LabeledContent("版本", value: appVersion)
            Link(destination: URL(string: "https://echoping07.github.io/kemaolife/")!) {
                Label("官网", systemImage: "safari")
            }
            .foregroundStyle(.primary)
            Link(destination: URL(string: "https://github.com/EchoPing07/kemaolife")!) {
                Label("GitHub", systemImage: "chevron.left.forwardslash.chevron.right")
            }
            .foregroundStyle(.primary)
            Button {
                Task { await check() }
            } label: {
                if checking {
                    ProgressView()
                } else {
                    Label("检查更新", systemImage: "arrow.triangle.2.circlepath")
                }
            }
            .foregroundStyle(.primary)
            .disabled(checking)
            if !latest.isEmpty {
                Text(latest)
                    .foregroundStyle(.secondary)
            }
        }
        .navigationTitle("关于")
        .serviceDestination()
    }

    private var appVersion: String {
        Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "0.11.0"
    }

    private func check() async {
        checking = true
        defer { checking = false }
        guard let url = URL(string: "https://api.github.com/repos/EchoPing07/kemaolife/releases/latest") else { return }
        do {
            let (data, _) = try await URLSession.shared.data(from: url)
            let obj = try JSONSerialization.jsonObject(with: data) as? [String: Any]
            let tag = (obj?["tag_name"] as? String) ?? ""
            latest = tag.isEmpty ? "检查失败" : "最新版本 \(tag)"
        } catch {
            latest = "检查失败"
        }
    }
}

struct LogsView: View {
    @EnvironmentObject var model: AppModel

    var body: some View {
        List {
            Section {
                Toggle("记录请求", isOn: Binding(
                    get: { Preferences.shared.requestLog },
                    set: { value in Task { await model.setRequestLog(value) } }
                ))
            } footer: {
                Text("打开后，后续查询会留下方法、地址、状态和耗时。")
            }
            if model.logs.isEmpty {
                Section {
                    Text(Preferences.shared.requestLog ? "还没有请求记录。刷新一次课表或电费后再回来看。" : "打开上面的开关并刷新一次，就能看到请求记录。")
                        .foregroundStyle(.secondary)
                }
            } else {
                Section {
                    ForEach(model.logs) { item in
                        VStack(alignment: .leading, spacing: 4) {
                            Text("\(item.method)  \(item.status)")
                                .font(.headline)
                            Text(item.url)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                            Text("\(item.durationMs) ms")
                                .font(.caption2)
                                .foregroundStyle(.tertiary)
                        }
                        .padding(.vertical, 2)
                    }
                } header: {
                    ListSectionHeader(title: "最近请求")
                }
            }
        }
        .navigationTitle("日志")
        .serviceDestination()
        .task { await model.loadLogs() }
        .refreshable { await model.loadLogs() }
    }
}
