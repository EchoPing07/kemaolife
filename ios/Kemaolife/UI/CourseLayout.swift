import SwiftUI

enum CourseLayout {
    static let rows = 12

    struct Block: Identifiable {
        var id: String { entry.id + "-\(lane)" }
        var entry: CourseEntry
        var startRow: Int
        var spanRows: Int
        var lane: Int
        var lanes: Int
    }

    static func blocks(for entries: [CourseEntry]) -> [Block] {
        struct Item {
            var entry: CourseEntry
            var start: Int
            var span: Int
            var lane: Int = 0
        }
        var items: [Item] = entries.compactMap { entry in
            let nums = parsePeriods(entry.periods)
            guard let minN = nums.min(), let maxN = nums.max() else { return nil }
            let start = min(max(minN - 1, 0), rows - 1)
            let end = min(max(maxN - 1, start), rows - 1)
            return Item(entry: entry, start: start, span: end - start + 1)
        }.sorted { $0.start < $1.start }

        var out: [Block] = []
        var cluster: [Item] = []
        var clusterEnd = 0
        var laneEnds: [Int] = []

        func flush() {
            let lanes = max(laneEnds.count, 1)
            for item in cluster {
                out.append(Block(entry: item.entry, startRow: item.start, spanRows: item.span, lane: item.lane, lanes: lanes))
            }
            cluster.removeAll()
            laneEnds.removeAll()
            clusterEnd = 0
        }

        for var item in items {
            if !cluster.isEmpty && item.start >= clusterEnd { flush() }
            var lane = laneEnds.firstIndex { $0 <= item.start } ?? -1
            if lane < 0 {
                lane = laneEnds.count
                laneEnds.append(0)
            }
            laneEnds[lane] = item.start + item.span
            item.lane = lane
            cluster.append(item)
            clusterEnd = max(clusterEnd, item.start + item.span)
        }
        flush()
        return out
    }

    static func parsePeriods(_ periods: String) -> [Int] {
        var out: [Int] = []
        for part in periods.split(whereSeparator: { ",，、;".contains($0) }) {
            let trimmed = part.trimmingCharacters(in: .whitespaces)
            if trimmed.isEmpty { continue }
            let range = trimmed.split(whereSeparator: { "-—~".contains($0) })
            if range.count == 2, let from = Int(range[0].trimmingCharacters(in: .whitespaces)), let to = Int(range[1].trimmingCharacters(in: .whitespaces)), from <= to {
                for n in from...to where (1...rows).contains(n) { out.append(n) }
                continue
            }
            for token in range {
                if let n = Int(token.trimmingCharacters(in: .whitespaces)), (1...rows).contains(n) { out.append(n) }
            }
        }
        return out
    }

    static func color(for name: String) -> Color {
        let palette: [Color] = [
            Color(red: 1.00, green: 0.85, blue: 0.86),
            Color(red: 1.00, green: 0.88, blue: 0.80),
            Color(red: 1.00, green: 0.94, blue: 0.76),
            Color(red: 0.87, green: 0.95, blue: 0.82),
            Color(red: 0.79, green: 0.95, blue: 0.89),
            Color(red: 0.81, green: 0.91, blue: 1.00),
            Color(red: 0.89, green: 0.87, blue: 1.00),
            Color(red: 0.98, green: 0.85, blue: 0.93),
        ]
        let hash = abs(name.utf8.reduce(0) { ($0 &* 31) &+ Int($1) })
        return palette[hash % palette.count]
    }
}
