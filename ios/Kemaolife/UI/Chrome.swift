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
    var role: ButtonRole? = nil
    var action: () -> Void

    var body: some View {
        if #available(iOS 26, *) {
            if prominent {
                Button(title, role: role, action: action)
                    .buttonStyle(.glassProminent)
            } else {
                Button(title, role: role, action: action)
                    .buttonStyle(.glass)
            }
        } else if prominent {
            Button(title, role: role, action: action)
                .buttonStyle(.borderedProminent)
        } else {
            Button(title, role: role, action: action)
                .buttonStyle(.bordered)
        }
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

extension View {
    func serviceDestination() -> some View {
        toolbar(.hidden, for: .tabBar)
    }
}
