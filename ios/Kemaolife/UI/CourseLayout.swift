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

    struct Palette {
        var container: Color
        var onContainer: Color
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

    static func palette(for name: String, dark: Bool) -> Palette {
        let pairs = dark ? darkPairs : lightPairs
        let hash = abs(name.utf8.reduce(0) { ($0 &* 31) &+ Int($1) })
        return pairs[hash % pairs.count]
    }

    // 与 Android 课表同一套 8 色系：浅色用浅底深字，深色用深底浅字，保证色块上的课名可读。
    private static let lightPairs: [Palette] = [
        Palette(container: Color(red: 1.00, green: 0.851, blue: 0.863), onContainer: Color(red: 0.431, green: 0.071, blue: 0.125)),
        Palette(container: Color(red: 1.00, green: 0.878, blue: 0.800), onContainer: Color(red: 0.420, green: 0.180, blue: 0.000)),
        Palette(container: Color(red: 1.00, green: 0.937, blue: 0.757), onContainer: Color(red: 0.310, green: 0.231, blue: 0.000)),
        Palette(container: Color(red: 0.867, green: 0.953, blue: 0.816), onContainer: Color(red: 0.122, green: 0.255, blue: 0.075)),
        Palette(container: Color(red: 0.788, green: 0.945, blue: 0.890), onContainer: Color(red: 0.000, green: 0.220, blue: 0.173)),
        Palette(container: Color(red: 0.812, green: 0.906, blue: 1.00), onContainer: Color(red: 0.039, green: 0.208, blue: 0.341)),
        Palette(container: Color(red: 0.890, green: 0.867, blue: 1.00), onContainer: Color(red: 0.169, green: 0.122, blue: 0.388)),
        Palette(container: Color(red: 0.984, green: 0.851, blue: 0.933), onContainer: Color(red: 0.341, green: 0.141, blue: 0.267)),
    ]

    private static let darkPairs: [Palette] = [
        Palette(container: Color(red: 0.361, green: 0.165, blue: 0.192), onContainer: Color(red: 1.00, green: 0.851, blue: 0.863)),
        Palette(container: Color(red: 0.361, green: 0.227, blue: 0.133), onContainer: Color(red: 1.00, green: 0.878, blue: 0.800)),
        Palette(container: Color(red: 0.298, green: 0.235, blue: 0.063), onContainer: Color(red: 1.00, green: 0.937, blue: 0.757)),
        Palette(container: Color(red: 0.173, green: 0.290, blue: 0.118), onContainer: Color(red: 0.867, green: 0.953, blue: 0.816)),
        Palette(container: Color(red: 0.055, green: 0.290, blue: 0.235), onContainer: Color(red: 0.788, green: 0.945, blue: 0.890)),
        Palette(container: Color(red: 0.110, green: 0.247, blue: 0.361), onContainer: Color(red: 0.812, green: 0.906, blue: 1.00)),
        Palette(container: Color(red: 0.227, green: 0.184, blue: 0.431), onContainer: Color(red: 0.890, green: 0.867, blue: 1.00)),
        Palette(container: Color(red: 0.329, green: 0.141, blue: 0.255), onContainer: Color(red: 0.984, green: 0.851, blue: 0.933)),
    ]
}
