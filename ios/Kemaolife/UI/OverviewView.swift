import SwiftUI
import UIKit

struct OverviewView: View {
    @EnvironmentObject var model: AppModel
    @State private var showCampusDetail = false

    var body: some View {
        NavigationStack {
            List {
                Section("今日概览") {
                    if let today = model.today, !today.entries.isEmpty {
                        ForEach(today.entries) { entry in
                            VStack(alignment: .leading, spacing: 4) {
                                Text(entry.name).font(.headline)
                                Text("\(entry.time)  \(entry.displayLocation(optimize: Preferences.shared.optimizeLocation, prefixAt: Preferences.shared.prefixAt))")
                                    .font(.subheadline)
                                    .foregroundStyle(.secondary)
                            }
                        }
                    } else {
                        Text(model.today?.inSemester == false ? "当前不在学期内" : "今天没课啦")
                            .foregroundStyle(.secondary)
                    }
                    Button("刷新课表") { Task { await model.syncTimetable(force: true) } }
                }
                Section("电费情况") {
                    if let report = model.electricity {
                        LabeledContent("剩余", value: String(format: "%.2f %@", report.status.balance, report.status.unit.isEmpty ? "度" : report.status.unit))
                        if report.status.isQydkcz {
                            Text("查询于 \(report.status.collectedAt)").font(.caption).foregroundStyle(.secondary)
                        } else {
                            if let days = report.status.estimatedDays {
                                LabeledContent("可用天数", value: "\(days) 天")
                            }
                            if let month = report.monthUse {
                                LabeledContent("本月已用", value: String(format: "%.2f 度", month))
                            }
                            Text("数据截至 \(report.status.collectedAt)").font(.caption).foregroundStyle(.secondary)
                            ElectricityBars(days: report.usageDays, todayUse: report.status.todayUse)
                        }
                    } else {
                        Text("尚未查询到电费").foregroundStyle(.secondary)
                    }
                    Button("刷新电费") { Task { await model.refreshElectricity(force: true) } }
                }
                Section("校园网情况") {
                    LabeledContent("状态", value: campusText)
                    if !model.campus.checkedAt.isEmpty {
                        Text("探测于 \(model.campus.checkedAt)").font(.caption).foregroundStyle(.secondary)
                    }
                    Button("详情") { showCampusDetail = true }
                    if model.campus.state != "offline" {
                        HStack {
                            if model.campus.state == "unauth" {
                                Button("登录") { Task { await model.campusAction("campusnet.login") } }
                            } else {
                                Button("下线") { Task { await model.campusAction("campusnet.logout") } }
                            }
                            Button("重登") { Task { await model.campusAction("campusnet.relogin") } }
                        }
                    }
                    Button("刷新状态") { Task { await model.refreshCampus(force: true) } }
                }
            }
            .navigationTitle("速览")
            .task { await model.refreshElectricity(force: false); await model.refreshCampus(force: false) }
            .sheet(isPresented: $showCampusDetail) {
                NavigationStack {
                    List {
                        campusRow("BRAS", model.campus.brasName)
                        campusRow("地址", model.campus.brasAddress)
                        campusRow("VLAN", model.campus.vlan)
                        campusRow("本机 IP", model.campus.deviceIp)
                        campusRow("MAC", model.campus.mac)
                    }
                    .navigationTitle("接入详情")
                }
                .presentationDetents([.medium])
            }
        }
    }

    private var campusText: String {
        switch model.campus.state {
        case "online": return "已在线"
        case "unauth": return "未认证"
        default: return "不在校园网"
        }
    }

    @ViewBuilder
    private func campusRow(_ title: String, _ value: String) -> some View {
        if !value.isEmpty {
            Button {
                UIPasteboard.general.string = value
            } label: {
                LabeledContent(title, value: value)
            }
        }
    }
}

struct ElectricityBars: View {
    var days: [DayUsage]
    var todayUse: Double?
    var body: some View {
        let items = Array(days.suffix(14))
        let maxUse = max(items.map(\.use).max() ?? 1, todayUse ?? 0, 0.1)
        HStack(alignment: .bottom, spacing: 4) {
            ForEach(items) { day in
                VStack {
                    Capsule().fill(Color.accentColor.opacity(0.8))
                        .frame(height: CGFloat(day.use / maxUse) * 64)
                    Text(String(day.date.suffix(2))).font(.system(size: 8)).foregroundStyle(.secondary)
                }
            }
            if let todayUse {
                VStack {
                    Capsule().fill(Color.orange)
                        .frame(height: CGFloat(todayUse / maxUse) * 64)
                    Text("今日").font(.system(size: 8))
                }
            }
        }
        .frame(height: 88)
    }
}
