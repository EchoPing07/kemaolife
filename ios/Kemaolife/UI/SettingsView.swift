import SwiftUI
import UIKit

struct SettingsView: View {
    @EnvironmentObject var model: AppModel

    var body: some View {
        NavigationStack {
            List {
                Section("账号与服务") {
                    NavigationLink("教务") { EducationSettingsView() }
                    NavigationLink("电费") { ElectricitySettingsView() }
                    NavigationLink("图书馆") { LibrarySettingsView() }
                    NavigationLink("校园网") { CampusSettingsView() }
                }
                Section("个性化") {
                    Picker("颜色模式", selection: Binding(
                        get: { Preferences.shared.colorMode },
                        set: { Preferences.shared.colorMode = $0 }
                    )) {
                        Text("系统").tag("system")
                        Text("浅色").tag("light")
                        Text("深色").tag("dark")
                    }
                }
                Section("关于与支持") {
                    NavigationLink("关于") { AboutView() }
                    NavigationLink("日志") { LogsView() }
                    Button("交流") { openQQ() }
                    ShareLink(item: "KeMao Life · 科贸生活\n官网：https://echoping07.github.io/kemaolife/\n项目地址：https://github.com/EchoPing07/kemaolife") {
                        Text("分享")
                    }
                }
            }
            .navigationTitle("设置")
        }
    }

    private func openQQ() {
        let inner = "http://qm.qq.com/cgi-bin/qm/qr?k=placeholder"
        if let url = URL(string: "https://qm.qq.com/q/rf4PfFM5RA") {
            UIApplication.shared.open(url)
        }
        _ = inner
    }
}

struct EducationSettingsView: View {
    @EnvironmentObject var model: AppModel
    @State private var studentId = ""
    @State private var password = ""
    @State private var interval = 5
    @State private var probe = ""

    var body: some View {
        Form {
            TextField("学号", text: $studentId)
                .textInputAutocapitalization(.never)
            SecureField("教务密码", text: $password)
            Stepper("最小查询间隔 \(interval) 分钟", value: $interval, in: 1...1440)
            Toggle("课室显示优化", isOn: Binding(get: { Preferences.shared.optimizeLocation }, set: { Preferences.shared.optimizeLocation = $0 }))
            Toggle("课室前显示@", isOn: Binding(get: { Preferences.shared.prefixAt }, set: { Preferences.shared.prefixAt = $0 }))
            Toggle("过长隐藏", isOn: Binding(get: { Preferences.shared.hideOverflow }, set: { Preferences.shared.hideOverflow = $0 }))
            Toggle("导出优化课室", isOn: Binding(get: { Preferences.shared.exportOptimizeLocation }, set: { Preferences.shared.exportOptimizeLocation = $0 }))
            Button("保存") {
                var next = model.credentials
                let changed = next.studentId != studentId
                next.studentId = studentId
                if !password.isEmpty { next.eduPassword = password }
                Preferences.shared.timetableIntervalMin = interval
                Task { await model.saveCredentials(next, resetSnapshot: changed, resetElectricity: false, resetLibrarySnapshot: false, resetLibrarySession: false) }
            }
            Button("测试") { Task { probe = await model.probe("timetable.probe") } }
            if !probe.isEmpty { Text(probe).font(.footnote) }
        }
        .navigationTitle("教务")
        .toolbar(.hidden, for: .tabBar)
        .onAppear {
            studentId = model.credentials.studentId
            interval = Preferences.shared.timetableIntervalMin
        }
    }
}

struct ElectricitySettingsView: View {
    @EnvironmentObject var model: AppModel
    @State private var provider = "wanxiao"
    @State private var inherit = true
    @State private var studentId = ""
    @State private var password = ""
    @State private var room = ""
    @State private var customerCode = "3126"
    @State private var probe = ""

    var body: some View {
        Form {
            Picker("楼栋", selection: $provider) {
                Text("1–6 栋 / 11 栋").tag("wanxiao")
                Text("7–10 栋").tag("qydkcz")
            }
            Toggle("继承教务账号与密码", isOn: $inherit)
            if !inherit {
                TextField("电费学号", text: $studentId)
                if provider == "qydkcz" { SecureField("电费密码", text: $password) }
            }
            if provider == "qydkcz" { TextField("房间号，如 7-1001", text: $room) }
            if provider == "wanxiao" { TextField("学校代码", text: $customerCode) }
            Toggle("低电费提醒", isOn: Binding(get: { Preferences.shared.electricityAlertEnabled }, set: { Preferences.shared.electricityAlertEnabled = $0 }))
            Button("保存") {
                var next = model.credentials
                let changed = next.electricityProvider != provider || next.electricityRoom != room || next.electricityInheritEducation != inherit
                next.electricityProvider = provider
                next.electricityInheritEducation = inherit
                next.electricityStudentId = inherit ? "" : studentId
                if !password.isEmpty { next.electricityPassword = password }
                next.electricityRoom = room
                next.customerCode = customerCode
                Task { await model.saveCredentials(next, resetSnapshot: false, resetElectricity: changed, resetLibrarySnapshot: false, resetLibrarySession: false) }
            }
            Button("测试") { Task { probe = await model.probe("electricity.probe") } }
            if !probe.isEmpty { Text(probe).font(.footnote) }
        }
        .navigationTitle("电费")
        .toolbar(.hidden, for: .tabBar)
        .onAppear {
            provider = model.credentials.electricityProvider
            inherit = model.credentials.electricityInheritEducation
            studentId = model.credentials.electricityStudentId
            room = model.credentials.electricityRoom
            customerCode = model.credentials.customerCode
        }
    }
}

struct LibrarySettingsView: View {
    @EnvironmentObject var model: AppModel
    @State private var user = ""
    @State private var password = ""
    @State private var probe = ""
    var body: some View {
        Form {
            TextField("图书馆账号", text: $user)
            SecureField("图书馆密码", text: $password)
            Text("一般为学号，初始密码通常为身份证后 6 位").font(.footnote).foregroundStyle(.secondary)
            Button("保存") {
                var next = model.credentials
                let changed = next.libraryUser != user
                next.libraryUser = user
                if !password.isEmpty { next.libraryPassword = password }
                Task { await model.saveCredentials(next, resetSnapshot: false, resetElectricity: false, resetLibrarySnapshot: changed, resetLibrarySession: !changed && !password.isEmpty) }
            }
            Button("测试") { Task { probe = await model.probe("library.probe") } }
            if !probe.isEmpty { Text(probe).font(.footnote) }
        }
        .navigationTitle("图书馆")
        .toolbar(.hidden, for: .tabBar)
        .onAppear { user = model.credentials.libraryUser }
    }
}

struct CampusSettingsView: View {
    @EnvironmentObject var model: AppModel
    @State private var user = ""
    @State private var password = ""
    @State private var fingerprint = ""
    @State private var probe = ""
    var body: some View {
        Form {
            TextField("校园网账号", text: $user)
            SecureField("校园网密码", text: $password)
            TextField("指纹（选填）", text: $fingerprint)
            Toggle("仅在 WiFi 下探测", isOn: Binding(get: { Preferences.shared.wifiOnlyCampus }, set: { Preferences.shared.wifiOnlyCampus = $0 }))
            Button("保存") {
                var next = model.credentials
                next.campusUser = user
                if !password.isEmpty { next.campusPassword = password }
                next.campusFingerprint = fingerprint
                Task { await model.saveCredentials(next, resetSnapshot: false, resetElectricity: false, resetLibrarySnapshot: false, resetLibrarySession: false) }
            }
            Button("测试") { Task { probe = await model.probe("campusnet.probe") } }
            if !probe.isEmpty { Text(probe).font(.footnote) }
        }
        .navigationTitle("校园网")
        .toolbar(.hidden, for: .tabBar)
        .onAppear {
            user = model.credentials.campusUser
            fingerprint = model.credentials.campusFingerprint
        }
    }
}

struct AboutView: View {
    @State private var latest = ""
    var body: some View {
        List {
            LabeledContent("版本", value: "0.11.0")
            Link("官网", destination: URL(string: "https://echoping07.github.io/kemaolife/")!)
            Link("GitHub", destination: URL(string: "https://github.com/EchoPing07/kemaolife")!)
            Button("检查更新") { Task { await check() } }
            if !latest.isEmpty { Text(latest) }
        }
        .navigationTitle("关于")
        .toolbar(.hidden, for: .tabBar)
    }

    private func check() async {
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
            Toggle("记录请求", isOn: Binding(
                get: { Preferences.shared.requestLog },
                set: { value in Task { await model.setRequestLog(value) } }
            ))
            ForEach(model.logs) { item in
                VStack(alignment: .leading) {
                    Text("\(item.method) \(item.status) · \(item.durationMs) ms")
                    Text(item.url).font(.caption).foregroundStyle(.secondary)
                }
            }
        }
        .navigationTitle("日志")
        .toolbar(.hidden, for: .tabBar)
        .task { await model.loadLogs() }
    }
}
