import SwiftUI
import UIKit

struct OverviewView: View {
    @EnvironmentObject var model: AppModel
    @Environment(\.colorScheme) private var colorScheme
    @State private var showCampusDetail = false
    @State private var selectedCourse: CourseEntry?
    @State private var selectedUsage: DayUsage?

    var body: some View {
        NavigationStack {
            List {
                if missingSetup {
                    Section {
                        VStack(alignment: .leading, spacing: 10) {
                            Text(setupMessage)
                                .foregroundStyle(.secondary)
                            SettingsJumpButton(title: "去填写账号")
                        }
                        .padding(.vertical, 4)
                    }
                }

                Section {
                    todayContent
                } header: {
                    ListSectionHeader(title: "今日课程")
                }

                Section {
                    electricityContent
                } header: {
                    ListSectionHeader(title: "电费")
                }

                Section {
                    campusContent
                } header: {
                    ListSectionHeader(title: "校园网")
                }
            }
            .navigationTitle("速览")
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    RefreshToolbarButton(loading: model.syncing || model.electricityLoading || model.campusLoading) {
                        Task { await model.refreshOverview(force: true) }
                    }
                }
            }
            .refreshable { await model.refreshOverview(force: true) }
            .task { await model.refreshOverview(force: false) }
            .sheet(item: $selectedCourse) { CourseDetailSheet(entry: $0) }
            .sheet(isPresented: $showCampusDetail) {
                CampusDetailSheet(campus: model.campus)
            }
        }
    }

    private var missingSetup: Bool {
        !model.credentials.hasEducation || !hasElectricityConfig
    }

    private var hasElectricityConfig: Bool {
        if model.credentials.isQydkcz {
            let accountReady = model.credentials.electricityInheritEducation
                ? model.credentials.hasEducation
                : (!model.credentials.electricityStudentId.isEmpty && !model.credentials.electricityPassword.isEmpty)
            return accountReady && !model.credentials.electricityRoom.isEmpty && !model.credentials.electricityOpenId.isEmpty
        }
        if model.credentials.electricityInheritEducation {
            return !model.credentials.studentId.isEmpty
        }
        return !model.credentials.electricityStudentId.isEmpty
    }

    private var setupMessage: String {
        switch (model.credentials.hasEducation, hasElectricityConfig) {
        case (false, false): return "填写教务和电费账号后，这里会显示今日课程和宿舍电费。"
        case (false, true): return "填写教务账号后，这里会显示今日课程。"
        default: return "填写电费账号后，这里会显示宿舍剩余电量。"
        }
    }

    @ViewBuilder
    private var todayContent: some View {
        if let today = model.today, !today.inSemester {
            Text("当前不在学期内")
                .foregroundStyle(.secondary)
        } else if let today = model.today, !today.entries.isEmpty {
            ForEach(today.entries) { entry in
                Button {
                    selectedCourse = entry
                } label: {
                    TodayCourseRow(entry: entry, dark: colorScheme == .dark)
                }
                .buttonStyle(.plain)
            }
        } else {
            Text("今天没课")
                .foregroundStyle(.secondary)
        }
    }

    @ViewBuilder
    private var electricityContent: some View {
        if let report = model.electricity {
            let unit = report.status.unit.isEmpty ? "度" : report.status.unit
            VStack(alignment: .leading, spacing: 14) {
                HStack(alignment: .top, spacing: 12) {
                    VStack(alignment: .leading, spacing: 4) {
                        HStack(alignment: .firstTextBaseline, spacing: 6) {
                            Text(String(format: "%.2f", report.status.balance))
                                .font(.largeTitle.weight(.semibold))
                                .monospacedDigit()
                            Text(unit)
                                .font(.headline)
                                .foregroundStyle(.secondary)
                        }
                        Text("剩余电量")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    }
                    Spacer(minLength: 8)
                    VStack(alignment: .trailing, spacing: 4) {
                        if report.status.isQydkcz {
                            if !report.status.meterStatus.isEmpty {
                                Text(report.status.meterStatus)
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(.secondary)
                            }
                        } else if let days = report.status.estimatedDays {
                            Text("\(days)")
                                .font(.title.weight(.semibold))
                                .monospacedDigit()
                            Text("可用天数")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                }

                if !report.status.isQydkcz {
                    HStack(spacing: 12) {
                        if let month = report.monthUse {
                            MetricTile(value: String(format: "%.2f", month), label: "本月已用")
                        }
                        if let todayUse = report.status.todayUse {
                            MetricTile(value: String(format: "%.2f", todayUse), label: "今日已用")
                        }
                        if let dailyAvg = report.status.dailyAvg {
                            MetricTile(value: String(format: "%.2f", dailyAvg), label: "日均用电")
                        }
                    }
                    ElectricityBars(days: report.usageDays, todayUse: report.status.todayUse, selected: $selectedUsage)
                }

                if selectedUsage != nil || !report.status.collectedAt.isEmpty {
                    HStack(alignment: .firstTextBaseline, spacing: 8) {
                        if let selectedUsage, !report.status.isQydkcz {
                            Text(usageCaption(selectedUsage))
                        }
                        Spacer(minLength: 8)
                        if !report.status.collectedAt.isEmpty {
                            Text(report.status.isQydkcz ? "查询于 \(IOSFormat.shortStamp(report.status.collectedAt))" : "数据截至 \(IOSFormat.shortStamp(report.status.collectedAt))")
                        }
                    }
                    .font(.caption)
                    .foregroundStyle(.secondary)
                }
            }
            .padding(.vertical, 4)
        } else if model.electricityLoading {
            HStack {
                ProgressView()
                Text("正在查询电费")
                    .foregroundStyle(.secondary)
            }
        } else {
            Text("尚未查询到电费")
                .foregroundStyle(.secondary)
        }
    }

    private func usageCaption(_ day: DayUsage) -> String {
        let amount = String(format: "%.2f", day.use)
        if day.date == "今日" {
            return "今日用了 \(amount) 度"
        }
        let stamp = day.date.count >= 10 ? String(day.date.suffix(5)).replacingOccurrences(of: "-", with: "/") : day.date
        return "\(stamp) 用了 \(amount) 度"
    }

    @ViewBuilder
    private var campusContent: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .firstTextBaseline) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(campusText)
                        .font(.title3.weight(.semibold))
                    if !model.campus.checkedAt.isEmpty {
                        Text("探测于 \(IOSFormat.shortStamp(model.campus.checkedAt))")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    } else if Preferences.shared.wifiOnlyCampus {
                        Text("仅在 Wi-Fi 下探测")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
                Spacer()
                if model.campusHasDetails {
                    Button("详情") { showCampusDetail = true }
                }
            }

            if model.campus.state != "offline" {
                if #available(iOS 26, *) {
                    GlassEffectContainer(spacing: 10) {
                        HStack(spacing: 10) {
                            campusActions
                        }
                    }
                } else {
                    HStack(spacing: 10) {
                        campusActions
                    }
                }
            }
        }
        .padding(.vertical, 4)
    }

    @ViewBuilder
    private var campusActions: some View {
        if model.campus.state == "unauth" {
            GlassActionButton(title: "登录", prominent: true, fillsWidth: true) {
                Task { await model.campusAction("campusnet.login") }
            }
        } else {
            GlassActionButton(title: "下线", prominent: true, fillsWidth: true) {
                Task { await model.campusAction("campusnet.logout") }
            }
        }
        GlassActionButton(title: "重登", fillsWidth: true) {
            Task { await model.campusAction("campusnet.relogin") }
        }
    }

    private var campusText: String {
        switch model.campus.state {
        case "online": return "已在线"
        case "unauth": return "未认证"
        default: return "不在校园网"
        }
    }
}

private struct TodayCourseRow: View {
    var entry: CourseEntry
    var dark: Bool

    var body: some View {
        let palette = CourseLayout.palette(for: entry.name, dark: dark)
        let location = entry.displayLocation(optimize: Preferences.shared.optimizeLocation, prefixAt: Preferences.shared.prefixAt)
        HStack(alignment: .top, spacing: 12) {
            RoundedRectangle(cornerRadius: 2, style: .continuous)
                .fill(palette.container)
                .frame(width: 4, height: 36)
            VStack(alignment: .leading, spacing: 3) {
                Text(entry.name)
                    .font(.headline)
                    .foregroundStyle(.primary)
                Text([location, entry.teacher].filter { !$0.isEmpty }.joined(separator: " · "))
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }
            Spacer(minLength: 8)
            VStack(alignment: .trailing, spacing: 3) {
                Text(IOSFormat.startTime(entry.time))
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.primary)
                if !entry.periods.isEmpty {
                    Text(entry.periods)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
        }
        .padding(.vertical, 4)
        .contentShape(Rectangle())
    }
}

struct CampusDetailSheet: View {
    var campus: CampusStatus
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            List {
                campusRow("BRAS", campus.brasName)
                campusRow("地址", campus.brasAddress)
                campusRow("VLAN", campus.vlan)
                campusRow("本机 IP", campus.deviceIp)
                campusRow("MAC", campus.mac)
            }
            .navigationTitle("接入详情")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                }
            }
        }
        .presentationDetents([.medium])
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
    @Binding var selected: DayUsage?

    var body: some View {
        let items = Array(days.suffix(14))
        let maxUse = max(items.map(\.use).max() ?? 1, todayUse ?? 0, 0.1)
        HStack(alignment: .bottom, spacing: 4) {
            ForEach(items) { day in
                bar(day: day, maxUse: maxUse, tint: Color.accentColor.opacity(selected?.id == day.id ? 1 : 0.75), label: String(day.date.suffix(2)))
            }
            if let todayUse {
                let today = DayUsage(date: "今日", use: todayUse)
                bar(day: today, maxUse: maxUse, tint: Color.orange, label: "今日")
            }
        }
        .frame(maxWidth: .infinity)
        .frame(height: 108)
        .onAppear {
            if selected == nil {
                if let todayUse {
                    selected = DayUsage(date: "今日", use: todayUse)
                } else {
                    selected = items.last
                }
            }
        }
    }

    private func bar(day: DayUsage, maxUse: Double, tint: Color, label: String) -> some View {
        Button {
            selected = day
        } label: {
            VStack(spacing: 4) {
                Capsule()
                    .fill(tint)
                    .frame(maxWidth: 12)
                    .frame(height: max(6, CGFloat(day.use / maxUse) * 72))
                Text(label)
                    .font(.caption2)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
            }
            .frame(maxWidth: .infinity)
        }
        .buttonStyle(.plain)
        .accessibilityLabel("\(day.date) 用电 \(String(format: "%.2f", day.use)) 度")
    }
}
