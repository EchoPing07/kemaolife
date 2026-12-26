import SwiftUI
import UIKit

struct TimetableView: View {
    @EnvironmentObject var model: AppModel
    @State private var showWeeks = false
    @State private var selected: CourseEntry?
    @State private var exportURL: URL?

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                header
                if let week = model.weekView {
                    TabView(selection: Binding(
                        get: { model.viewingWeek == 0 ? week.week : model.viewingWeek },
                        set: { newValue in Task { await model.changeWeek(newValue) } }
                    )) {
                        ForEach(weekRange(week), id: \.self) { w in
                            WeekGrid(week: w, current: week)
                                .tag(w)
                        }
                    }
                    .tabViewStyle(.page(indexDisplayMode: .never))
                } else {
                    ContentUnavailableView("还没有课表", systemImage: "calendar", description: Text("到设置里填写教务账号后刷新一次。"))
                }
            }
            .navigationTitle("课表")
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("导出") {
                        Task { exportURL = await model.exportTimetable() }
                    }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button("刷新") { Task { await model.syncTimetable(force: true) } }
                }
            }
            .sheet(item: $selected) { entry in
                CourseDetailSheet(entry: entry)
            }
            .onReceive(NotificationCenter.default.publisher(for: .selectCourse)) { note in
                selected = note.object as? CourseEntry
            }
            .sheet(isPresented: $showWeeks) {
                WeekPickerSheet()
            }
            .sheet(isPresented: Binding(get: { exportURL != nil }, set: { if !$0 { exportURL = nil } })) {
                if let exportURL {
                    ShareSheet(items: [exportURL])
                }
            }
        }
    }

    private var header: some View {
        Button { showWeeks = true } label: {
            HStack {
                VStack(alignment: .leading) {
                    Text(Date.now.formatted(date: .abbreviated, time: .omitted))
                        .font(.headline)
                    Text(weekCaption)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                Spacer()
                if model.timetableOffline {
                    Text("离线")
                        .font(.caption)
                        .foregroundStyle(.red)
                } else if let synced = model.weekView?.syncedAt, !synced.isEmpty {
                    Text("同步于 \(synced)")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
            .padding()
        }
        .buttonStyle(.plain)
    }

    private var weekCaption: String {
        if let week = model.weekView?.week, week > 0 {
            let viewing = model.viewingWeek == 0 ? week : model.viewingWeek
            return "第\(viewing)周"
        }
        return "尚未同步课表"
    }

    private func weekRange(_ week: WeekView) -> [Int] {
        let last = max(week.lastWeek, week.week, 1)
        return Array(1...last)
    }
}

struct WeekGrid: View {
    @EnvironmentObject var model: AppModel
    var week: Int
    var current: WeekView
    @State private var loaded: WeekView?

    var body: some View {
        let view = loaded ?? (current.week == week ? current : nil)
        ScrollView {
            if let view {
                HStack(alignment: .top, spacing: 4) {
                    VStack(spacing: 0) {
                        Color.clear.frame(height: 36)
                        ForEach(1...12, id: \.self) { row in
                            Text("\(row)")
                                .font(.caption2)
                                .frame(width: 18, height: 44)
                                .foregroundStyle(.secondary)
                        }
                    }
                    ForEach(view.days, id: \.date) { day in
                        DayColumn(day: day)
                    }
                }
                .padding(.horizontal, 8)
            } else {
                ProgressView().padding()
            }
        }
        .task(id: week) {
            if current.week == week {
                loaded = current
            } else {
                let env = await Task.detached { GoBridge.call(op: "timetable.week", params: ["week": week]) }.value
                if env.ok { loaded = WeekView.from(env) }
            }
        }
    }
}

struct DayColumn: View {
    @EnvironmentObject var model: AppModel
    var day: DaySchedule

    var body: some View {
        VStack(spacing: 0) {
            VStack {
                Text(day.weekdayCn).font(.caption.weight(dayIsToday ? .bold : .regular))
                Text(shortDate).font(.caption2).foregroundStyle(.secondary)
            }
            .frame(height: 36)
            ZStack(alignment: .top) {
                VStack(spacing: 0) {
                    ForEach(0..<12, id: \.self) { _ in
                        Rectangle().fill(Color(.separator).opacity(0.25)).frame(height: 44)
                    }
                }
                GeometryReader { geo in
                    ForEach(CourseLayout.blocks(for: day.entries)) { block in
                        let width = geo.size.width / CGFloat(block.lanes)
                        Button {
                            modelSelect(block.entry)
                        } label: {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(block.entry.name)
                                    .font(.caption2.weight(.semibold))
                                    .lineLimit(Preferences.shared.hideOverflow ? 2 : nil)
                                Text(block.entry.displayLocation(optimize: Preferences.shared.optimizeLocation, prefixAt: Preferences.shared.prefixAt))
                                    .font(.caption2)
                                    .lineLimit(Preferences.shared.hideOverflow ? 1 : nil)
                            }
                            .padding(4)
                            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                            .background(CourseLayout.color(for: block.entry.name))
                            .clipShape(RoundedRectangle(cornerRadius: 6, style: .continuous))
                        }
                        .buttonStyle(.plain)
                        .frame(width: width - 2, height: CGFloat(block.spanRows) * 44 - 2)
                        .offset(x: CGFloat(block.lane) * width, y: CGFloat(block.startRow) * 44)
                    }
                }
                .frame(height: 44 * 12)
            }
        }
        .frame(maxWidth: .infinity)
    }

    private var dayIsToday: Bool {
        day.date == ISO8601DateFormatter.string(from: Date(), timeZone: .current, formatOptions: [.withFullDate])
            || day.date == todayString
    }

    private var todayString: String {
        let f = DateFormatter()
        f.dateFormat = "yyyy-MM-dd"
        return f.string(from: Date())
    }

    private var shortDate: String {
        String(day.date.suffix(5)).replacingOccurrences(of: "-", with: "/")
    }

    private func modelSelect(_ entry: CourseEntry) {
        NotificationCenter.default.post(name: .selectCourse, object: entry)
    }
}

extension Notification.Name {
    static let selectCourse = Notification.Name("selectCourse")
}

struct CourseDetailSheet: View {
    var entry: CourseEntry
    var body: some View {
        NavigationStack {
            List {
                LabeledContent("课程", value: entry.name)
                LabeledContent("节次", value: entry.periods)
                LabeledContent("时间", value: entry.time)
                LabeledContent("教师", value: entry.teacher)
                LabeledContent("地点", value: entry.location)
                LabeledContent("周次", value: entry.weeksText)
            }
            .navigationTitle("课程详情")
        }
        .presentationDetents([.medium])
    }
}

struct WeekPickerSheet: View {
    @EnvironmentObject var model: AppModel
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        NavigationStack {
            List {
                let last = max(model.weekView?.lastWeek ?? 20, 1)
                ForEach(1...last, id: \.self) { week in
                    Button("第\(week)周") {
                        Task { await model.changeWeek(week); dismiss() }
                    }
                }
                Button("返回当前周") {
                    Task { await model.changeWeek(0); dismiss() }
                }
            }
            .navigationTitle("选择周次")
        }
    }
}

struct ShareSheet: UIViewControllerRepresentable {
    var items: [Any]
    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }
    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}
