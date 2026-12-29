import SwiftUI

enum IOSFormat {
    static func shortStamp(_ raw: String) -> String {
        guard raw.count >= 16 else { return raw }
        let start = raw.index(raw.startIndex, offsetBy: 5)
        let mid = raw.index(raw.startIndex, offsetBy: 10)
        let timeStart = raw.index(raw.startIndex, offsetBy: 11)
        let timeEnd = raw.index(raw.startIndex, offsetBy: 16)
        return raw[start..<mid].replacingOccurrences(of: "-", with: "/") + " " + raw[timeStart..<timeEnd]
    }

    static func startTime(_ range: String) -> String {
        range.split(separator: "~", maxSplits: 1).first.map(String.init) ?? range
    }
}

struct RefreshToolbarButton: View {
    var loading: Bool
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            if loading {
                ProgressView()
            } else {
                Image(systemName: "arrow.clockwise")
            }
        }
        .disabled(loading)
        .accessibilityLabel("刷新")
    }
}

struct SettingsJumpButton: View {
    @EnvironmentObject var model: AppModel
    var title: String = "去设置"

    var body: some View {
        Button(title) { model.selectedTab = 3 }
    }
}

struct GlassActionButton: View {
    var title: String
    var prominent: Bool = false
    var fillsWidth: Bool = false
    var role: ButtonRole? = nil
    var action: () -> Void

    var body: some View {
        Group {
            if #available(iOS 26, *) {
                if prominent {
                    actionButton
                        .buttonStyle(.glassProminent)
                } else {
                    actionButton
                        .buttonStyle(.glass)
                }
            } else if prominent {
                actionButton
                    .buttonStyle(.borderedProminent)
            } else {
                actionButton
                    .buttonStyle(.bordered)
            }
        }
    }

    private var actionButton: some View {
        Button(role: role, action: action) {
            Text(title)
                .frame(maxWidth: fillsWidth ? .infinity : nil)
        }
    }
}

struct ListSectionHeader: View {
    var title: String

    var body: some View {
        Text(title)
            .listRowInsets(EdgeInsets(top: 8, leading: 0, bottom: 6, trailing: 0))
    }
}

struct ServiceRow: View {
    var title: String
    var subtitle: String
    var systemImage: String

    var body: some View {
        Label {
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                if !subtitle.isEmpty {
                    Text(subtitle)
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }
            }
        } icon: {
            Image(systemName: systemImage)
        }
    }
}

struct MetricTile: View {
    var value: String
    var label: String

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(value)
                .font(.title3.weight(.semibold))
                .monospacedDigit()
            Text(label)
                .font(.caption)
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

struct ProbeSheet: View {
    var running: Bool
    var result: ProbeResult?
    var onRetry: () -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            List {
                Section {
                    if running {
                        HStack {
                            ProgressView()
                            Text("正在测试")
                        }
                    } else if let result {
                        LabeledContent("结果", value: result.ok ? "成功" : "失败")
                        LabeledContent("耗时", value: "\(result.elapsedMs) ms")
                        if result.code != 0 {
                            LabeledContent("错误码", value: "\(result.code)")
                        }
                        if !result.message.isEmpty {
                            Text(result.message)
                                .foregroundStyle(result.ok ? Color.primary : Color.red)
                        }
                    }
                }
                if let result, !running, !result.detail.isEmpty {
                    Section {
                        ForEach(result.detail, id: \.0) { item in
                            LabeledContent(probeLabel(item.0), value: item.1.isEmpty ? "—" : item.1)
                        }
                    } header: {
                        ListSectionHeader(title: "摘要")
                    }
                }
            }
            .navigationTitle("测试")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("再测一次", action: onRetry)
                        .disabled(running)
                }
            }
        }
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }

    private func probeLabel(_ key: String) -> String {
        switch key {
        case "state": return "状态"
        case "checkedAt": return "探测时刻"
        case "provider": return "电费类型"
        case "balance": return "剩余电量"
        case "unit": return "单位"
        case "meterStatus": return "电表状态"
        case "collectedAt": return "采集时刻"
        case "estimatedDays": return "可用天数"
        case "monthUse": return "本月已用"
        case "dataUntil": return "数据截至"
        case "dayCount": return "天数"
        case "syncedAt": return "同步时刻"
        case "week1Monday": return "第一周周一"
        case "lastWeek": return "最后一周"
        case "lessonCount": return "课节数"
        default: return key
        }
    }
}

extension View {
    func serviceDestination() -> some View {
        toolbar(.hidden, for: .tabBar)
    }
}
