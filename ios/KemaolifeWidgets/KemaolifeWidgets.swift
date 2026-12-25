import SwiftUI
import WidgetKit

struct TimetableEntry: TimelineEntry {
    var date: Date
    var snapshot: WidgetSnapshot
}

struct TimetableProvider: TimelineProvider {
    func placeholder(in context: Context) -> TimetableEntry {
        TimetableEntry(date: Date(), snapshot: .empty)
    }

    func getSnapshot(in context: Context, completion: @escaping (TimetableEntry) -> Void) {
        completion(TimetableEntry(date: Date(), snapshot: WidgetSnapshot.load()))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<TimetableEntry>) -> Void) {
        let entry = TimetableEntry(date: Date(), snapshot: WidgetSnapshot.load())
        let next = Calendar.current.date(byAdding: .minute, value: 15, to: Date()) ?? Date().addingTimeInterval(900)
        completion(Timeline(entries: [entry], policy: .after(next)))
    }
}

struct TodayWidgetView: View {
    var entry: TimetableEntry
    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("今日课程").font(.headline)
            if let today = entry.snapshot.today, !today.courses.isEmpty {
                ForEach(today.courses.prefix(4), id: \.name) { course in
                    VStack(alignment: .leading, spacing: 2) {
                        Text(course.name).font(.caption.weight(.semibold)).lineLimit(1)
                        Text("\(course.time) \(course.location)").font(.caption2).foregroundStyle(.secondary).lineLimit(1)
                    }
                }
            } else {
                Text("今天没课啦").font(.caption).foregroundStyle(.secondary)
            }
            Spacer(minLength: 0)
        }
        .padding()
    }
}

struct NextClassWidgetView: View {
    var entry: TimetableEntry
    var body: some View {
        VStack(alignment: .leading) {
            Text("下节课").font(.caption).foregroundStyle(.secondary)
            if let course = entry.snapshot.today?.courses.first {
                Text(course.name).font(.headline).lineLimit(2)
                Text(course.location).font(.caption)
                Text(course.time).font(.caption2).foregroundStyle(.secondary)
            } else {
                Text("今天没课啦")
            }
            Spacer(minLength: 0)
        }
        .padding()
    }
}

struct UpcomingWidgetView: View {
    var entry: TimetableEntry
    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("近日课程").font(.headline)
            ForEach(entry.snapshot.upcoming.prefix(3), id: \.date) { day in
                if let course = day.courses.first {
                    Text("周\(day.weekdayCn) \(course.name)").font(.caption).lineLimit(1)
                }
            }
            Spacer(minLength: 0)
        }
        .padding()
    }
}

struct TodayTimetableWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "TodayTimetable", provider: TimetableProvider()) { entry in
            TodayWidgetView(entry: entry)
        }
        .configurationDisplayName("今日课程")
        .description("查看今天的课表")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
    }
}

struct NextClassWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "NextClass", provider: TimetableProvider()) { entry in
            NextClassWidgetView(entry: entry)
        }
        .configurationDisplayName("下节课")
        .description("查看当前或下一节课")
        .supportedFamilies([.systemSmall])
    }
}

struct UpcomingTimetableWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "UpcomingTimetable", provider: TimetableProvider()) { entry in
            UpcomingWidgetView(entry: entry)
        }
        .configurationDisplayName("近日课程")
        .description("查看今天剩余和近日课程")
        .supportedFamilies([.systemMedium, .systemLarge])
    }
}

@main
struct KemaolifeWidgetsBundle: WidgetBundle {
    var body: some Widget {
        TodayTimetableWidget()
        NextClassWidget()
        UpcomingTimetableWidget()
    }
}
