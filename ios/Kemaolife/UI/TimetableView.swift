import SwiftUI
import UIKit

private enum TimetableMetrics {
    static let rowHeight: CGFloat = 52
    static let headerHeight: CGFloat = 52
    static let weekStripHeight: CGFloat = 52
    static let gutterWidth: CGFloat = 26
    static let gridEndPadding: CGFloat = 8
    static let tabBarClearance: CGFloat = 96
    static let weekdays = ["一", "二", "三", "四", "五", "六", "日"]
}

struct TimetableView: View {
    @EnvironmentObject var model: AppModel
    @State private var showWeeks = false
    @State private var selected: CourseEntry?
    @State private var exportURL: URL?

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                TimetableHeader(
                    todayDate: todayDate,
                    viewingWeek: viewingWeek,
                    currentWeek: currentWeek,
                    isCurrentWeek: isCurrentWeek,
                    todayWeekday: todayWeekday,
                    loading: model.syncing,
                    stale: model.timetableOffline,
                    syncedAt: model.weekView?.syncedAt ?? "",
                    onOpenWeekPicker: { showWeeks = true },
                    onExport: { Task { exportURL = await model.exportTimetable() } },
                    onRefresh: { Task { await model.syncTimetable(force: true) } }
                )
                if let week = model.weekView {
                    TabView(selection: Binding(
                        get: { model.viewingWeek == 0 ? week.week : model.viewingWeek },
                        set: { newValue in Task { await model.changeWeek(newValue) } }
                    )) {
                        ForEach(weekRange(week), id: \.self) { w in
                            WeekPage(week: w, current: week, todayDate: todayDate)
                                .tag(w)
                        }
                    }
                    .tabViewStyle(.page(indexDisplayMode: .never))
                    .ignoresSafeArea(edges: .bottom)
                } else {
                    ContentUnavailableView("还没有课表", systemImage: "calendar", description: Text("到设置里填写教务账号后刷新一次。"))
                }
            }
            .background(Color(.systemBackground))
            .toolbar(.hidden, for: .navigationBar)
            .ignoresSafeArea(edges: .bottom)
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

    private var todayDate: String {
        if let date = model.today?.date, !date.isEmpty { return date }
        return TimetableFormat.isoDate(Date())
    }

    private var viewingWeek: Int? {
        guard let week = model.weekView?.week, week > 0 else { return nil }
        return model.viewingWeek == 0 ? week : model.viewingWeek
    }

    private var currentWeek: Int? {
        guard let week = model.today?.week, week > 0, model.today?.inSemester == true else { return nil }
        return week
    }

    private var isCurrentWeek: Bool {
        model.weekView?.days.contains { $0.date == todayDate } == true
    }

    private var todayWeekday: String {
        model.weekView?.days.first { $0.date == todayDate }?.weekdayCn
            ?? model.today?.weekdayCn
            ?? ""
    }

    private func weekRange(_ week: WeekView) -> [Int] {
        let last = max(week.lastWeek, week.week, 1)
        return Array(1...last)
    }
}

private struct TimetableHeader: View {
    var todayDate: String
    var viewingWeek: Int?
    var currentWeek: Int?
    var isCurrentWeek: Bool
    var todayWeekday: String
    var loading: Bool
    var stale: Bool
    var syncedAt: String
    var onOpenWeekPicker: () -> Void
    var onExport: () -> Void
    var onRefresh: () -> Void

    var body: some View {
        HStack(alignment: .top, spacing: 8) {
            Button(action: onOpenWeekPicker) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(todayDate.isEmpty ? "课表" : TimetableFormat.prettyDate(todayDate))
                        .font(.title2.weight(.semibold))
                        .foregroundStyle(.primary)
                        .lineLimit(1)
                    Text(weekLine)
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(.primary)
                        .lineLimit(1)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel("切换周次")
            .accessibilityValue(weekLine)

            VStack(alignment: .trailing, spacing: 4) {
                HStack(spacing: 4) {
                    Button(action: onExport) {
                        Image(systemName: "square.and.arrow.up")
                            .font(.body.weight(.medium))
                            .frame(width: 36, height: 32)
                    }
                    .accessibilityLabel("导出课表")
                    Button(action: onRefresh) {
                        Group {
                            if loading {
                                ProgressView()
                                    .controlSize(.small)
                            } else {
                                Image(systemName: "arrow.clockwise")
                                    .font(.body.weight(.medium))
                            }
                        }
                        .frame(width: 36, height: 32)
                    }
                    .disabled(loading)
                    .accessibilityLabel("刷新课表")
                }
                .foregroundStyle(.primary)

                if stale {
                    Text(syncedAt.isEmpty ? "离线" : "离线 · \(TimetableFormat.shortStamp(syncedAt))")
                        .font(.caption2.weight(.semibold))
                        .foregroundStyle(.red)
                        .lineLimit(1)
                } else if !syncedAt.isEmpty {
                    Text("同步于 \(TimetableFormat.shortStamp(syncedAt))")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }
            }
        }
        .padding(.horizontal, 16)
        .padding(.top, 8)
        .padding(.bottom, 6)
        .frame(minHeight: TimetableMetrics.headerHeight)
    }

    private var weekLine: String {
        guard let viewingWeek else { return "尚未同步课表" }
        var parts = ["第\(viewingWeek)周"]
        if isCurrentWeek {
            if !todayWeekday.isEmpty { parts.append("周\(todayWeekday)") }
        } else if let currentWeek {
            parts.append("当前为第\(currentWeek)周")
        } else {
            parts.append("当前不在本学期")
        }
        return parts.joined(separator: "  ")
    }
}

struct WeekPage: View {
    @EnvironmentObject var model: AppModel
    var week: Int
    var current: WeekView
    var todayDate: String
    @State private var loaded: WeekView?

    var body: some View {
        let view = loaded ?? (current.week == week ? current : nil)
        VStack(spacing: 0) {
            if let view {
                if view.days.allSatisfy({ !$0.inSemester }) {
                    WeekStrip(days: view.days, todayDate: todayDate)
                    ContentUnavailableView("不在本学期范围", systemImage: "calendar")
                } else {
                    WeekStrip(days: view.days, todayDate: todayDate)
                    WeekGrid(days: view.days)
                }
            } else {
                ProgressView()
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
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

private struct WeekStrip: View {
    var days: [DaySchedule]
    var todayDate: String

    var body: some View {
        let monthText = days.first.flatMap { day -> String? in
            let parts = day.date.split(separator: "-")
            guard parts.count == 3, let month = Int(parts[1]) else { return nil }
            return String(month)
        } ?? ""
        HStack(spacing: 0) {
            VStack(spacing: 0) {
                Text(monthText)
                Text("月")
            }
            .font(.subheadline.weight(.semibold))
            .foregroundStyle(.primary)
            .frame(width: TimetableMetrics.gutterWidth)

            ForEach(0..<7, id: \.self) { index in
                let day = days.indices.contains(index) ? days[index] : nil
                let isToday = day?.date == todayDate
                let dayNum = day.flatMap { value -> String? in
                    guard let last = value.date.split(separator: "-").last, let n = Int(last) else { return nil }
                    return String(n)
                } ?? ""
                VStack(spacing: 3) {
                    Text(day?.weekdayCn ?? TimetableMetrics.weekdays[index])
                        .font(.caption.weight(isToday ? .heavy : .regular))
                    Text(dayNum)
                        .font(.subheadline.weight(isToday ? .heavy : .medium))
                }
                .foregroundStyle(isToday ? Color.primary : Color.secondary)
                .frame(maxWidth: .infinity)
            }
        }
        .padding(.trailing, TimetableMetrics.gridEndPadding)
        .frame(height: TimetableMetrics.weekStripHeight)
    }
}

struct WeekGrid: View {
    var days: [DaySchedule]

    var body: some View {
        ScrollView {
            HStack(alignment: .top, spacing: 0) {
                VStack(spacing: 0) {
                    ForEach(1...TimetableMetrics.rowCount, id: \.self) { row in
                        Text("\(row)")
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                            .frame(width: TimetableMetrics.gutterWidth, height: TimetableMetrics.rowHeight)
                    }
                }
                ForEach(0..<7, id: \.self) { index in
                    DayColumn(day: days.indices.contains(index) ? days[index] : nil)
                }
            }
            .padding(.trailing, TimetableMetrics.gridEndPadding)
            .padding(.bottom, TimetableMetrics.tabBarClearance)
        }
        .ignoresSafeArea(edges: .bottom)
    }
}

private extension TimetableMetrics {
    static var rowCount: Int { CourseLayout.rows }
}

struct DayColumn: View {
    @Environment(\.colorScheme) private var colorScheme
    var day: DaySchedule?

    var body: some View {
        let blocks = CourseLayout.blocks(for: day?.entries ?? [])
        GeometryReader { geo in
            ForEach(blocks) { block in
                let width = geo.size.width / CGFloat(block.lanes)
                let palette = CourseLayout.palette(for: block.entry.name, dark: colorScheme == .dark)
                Button {
                    NotificationCenter.default.post(name: .selectCourse, object: block.entry)
                } label: {
                    CourseCell(entry: block.entry, spanRows: block.spanRows, textColor: palette.onContainer)
                        .padding(.horizontal, 4)
                        .padding(.vertical, 4)
                        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                        .background(palette.container)
                        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                }
                .buttonStyle(.plain)
                .padding(.horizontal, 1.5)
                .padding(.vertical, 2)
                .frame(width: width, height: CGFloat(block.spanRows) * TimetableMetrics.rowHeight)
                .offset(x: CGFloat(block.lane) * width, y: CGFloat(block.startRow) * TimetableMetrics.rowHeight)
            }
        }
        .frame(maxWidth: .infinity)
        .frame(height: TimetableMetrics.rowHeight * CGFloat(CourseLayout.rows))
    }
}

private struct CourseCell: View {
    var entry: CourseEntry
    var spanRows: Int
    var textColor: Color

    var body: some View {
        let compact = spanRows < 2
        let extended = spanRows >= 4
        let hideOverflow = Preferences.shared.hideOverflow
        let location = entry.displayLocation(optimize: Preferences.shared.optimizeLocation, prefixAt: Preferences.shared.prefixAt)
        VStack(alignment: .leading, spacing: 1) {
            if !compact {
                let start = entry.time.split(separator: "~", maxSplits: 1).first.map(String.init) ?? entry.time
                if !start.isEmpty {
                    Text(start)
                        .font(.system(size: 9, weight: .medium))
                        .foregroundStyle(textColor.opacity(0.82))
                        .lineLimit(1)
                }
            }
            Text(entry.name)
                .font(.system(size: 10, weight: .semibold))
                .foregroundStyle(textColor)
                .lineLimit(nameLineLimit(hideOverflow: hideOverflow, compact: compact, extended: extended))
            if compact {
                let secondary = compactSecondary(location: location)
                if !secondary.isEmpty {
                    metaText(secondary, hideOverflow: hideOverflow, maxLines: hideOverflow ? 1 : nil)
                }
            } else {
                if !location.isEmpty {
                    metaText(location, hideOverflow: hideOverflow, maxLines: hideOverflow ? (extended ? 2 : 1) : nil)
                }
                if !entry.teacher.isEmpty {
                    metaText(entry.teacher, hideOverflow: hideOverflow, maxLines: hideOverflow ? (extended ? 2 : 1) : nil)
                }
            }
        }
    }

    private func compactSecondary(location: String) -> String {
        switch (location.isEmpty, entry.teacher.isEmpty) {
        case (false, false): return "\(location) · \(entry.teacher)"
        case (false, true): return location
        default: return entry.teacher
        }
    }

    private func nameLineLimit(hideOverflow: Bool, compact: Bool, extended: Bool) -> Int? {
        guard hideOverflow else { return nil }
        if compact { return 1 }
        if extended { return 4 }
        return 2
    }

    private func metaText(_ text: String, hideOverflow: Bool, maxLines: Int?) -> some View {
        Text(text)
            .font(.system(size: 9))
            .foregroundStyle(textColor.opacity(0.82))
            .lineLimit(hideOverflow ? maxLines : nil)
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
            .navigationBarTitleDisplayMode(.inline)
        }
        .presentationDetents([.medium])
    }
}

struct WeekPickerSheet: View {
    @EnvironmentObject var model: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var detent: PresentationDetent = .large
    var body: some View {
        NavigationStack {
            let last = max(model.weekView?.lastWeek ?? 20, 1)
            let viewing = model.viewingWeek == 0 ? (model.weekView?.week ?? 0) : model.viewingWeek
            let current = (model.today?.inSemester == true) ? (model.today?.week ?? 0) : 0
            ScrollViewReader { proxy in
                List {
                    ForEach(1...last, id: \.self) { week in
                        Button {
                            Task { await model.changeWeek(week); dismiss() }
                        } label: {
                            HStack {
                                Text("第\(week)周")
                                    .foregroundStyle(.primary)
                                if week == current {
                                    Text("当前周")
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                                Spacer()
                                if week == viewing {
                                    Image(systemName: "checkmark")
                                        .foregroundStyle(.tint)
                                }
                            }
                        }
                        .id(week)
                    }
                }
                .onAppear {
                    let target = viewing > 0 ? viewing : current
                    if target > 0 {
                        proxy.scrollTo(target, anchor: .center)
                    }
                }
            }
            .navigationTitle("选择周次")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button("返回当前周") {
                        Task { await model.changeWeek(0); dismiss() }
                    }
                    .disabled(current == 0 || viewing == current)
                }
            }
        }
        .presentationDetents([.medium, .large], selection: $detent)
    }
}

struct ShareSheet: UIViewControllerRepresentable {
    var items: [Any]
    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }
    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}

private enum TimetableFormat {
    static func prettyDate(_ iso: String) -> String {
        let parts = iso.split(separator: "-")
        guard parts.count == 3, let month = Int(parts[1]), let day = Int(parts[2]) else { return iso }
        return "\(parts[0])/\(month)/\(day)"
    }

    static func shortStamp(_ rfc3339: String) -> String {
        guard rfc3339.count >= 16 else { return rfc3339 }
        let start = rfc3339.index(rfc3339.startIndex, offsetBy: 5)
        let mid = rfc3339.index(rfc3339.startIndex, offsetBy: 10)
        let timeStart = rfc3339.index(rfc3339.startIndex, offsetBy: 11)
        let timeEnd = rfc3339.index(rfc3339.startIndex, offsetBy: 16)
        return rfc3339[start..<mid].replacingOccurrences(of: "-", with: "/") + " " + rfc3339[timeStart..<timeEnd]
    }

    static func isoDate(_ date: Date) -> String {
        let formatter = DateFormatter()
        formatter.calendar = Calendar(identifier: .gregorian)
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.timeZone = .current
        formatter.dateFormat = "yyyy-MM-dd"
        return formatter.string(from: date)
    }
}
