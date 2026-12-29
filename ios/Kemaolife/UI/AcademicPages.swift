import SwiftUI

struct GradesView: View {
    @EnvironmentObject var model: AppModel
    @State private var selected: GradeItem?

    var body: some View {
        Group {
            if let grades = model.grades {
                List {
                    Section {
                        VStack(alignment: .leading, spacing: 12) {
                            HStack(alignment: .firstTextBaseline) {
                                Text(String(format: "%.2f", grades.gpa))
                                    .font(.largeTitle.weight(.semibold))
                                    .monospacedDigit()
                                Text("GPA")
                                    .foregroundStyle(.secondary)
                                Spacer()
                            }
                            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 12) {
                                MetricTile(value: String(format: "%.2f", grades.avgScore), label: "平均成绩")
                                MetricTile(value: String(format: "%.2f", grades.weightedAvg), label: "加权平均")
                                MetricTile(value: String(format: "%.1f", grades.totalCredits), label: "所修学分")
                                MetricTile(value: "\(grades.courseCount)", label: "所修门数")
                            }
                            if !grades.statsAt.isEmpty {
                                Text("统计于 \(IOSFormat.shortStamp(grades.statsAt))")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                        }
                        .padding(.vertical, 4)
                    }

                    Section {
                        Picker("筛选", selection: Binding(
                            get: { model.gradesOnlyFailed ? 2 : (model.gradesOnlyPassed ? 1 : 0) },
                            set: { value in
                                model.gradesOnlyFailed = value == 2
                                model.gradesOnlyPassed = value == 1
                                Task { await model.loadGrades() }
                            }
                        )) {
                            Text("全部").tag(0)
                            Text("及格").tag(1)
                            Text("不及格").tag(2)
                        }
                        .pickerStyle(.segmented)
                        Picker("学期", selection: $model.gradesFilterTerm) {
                            Text("全部学期").tag("")
                            ForEach(grades.terms, id: \.self) { Text($0).tag($0) }
                        }
                        .onChange(of: model.gradesFilterTerm) { _, _ in Task { await model.loadGrades() } }
                    }

                    ForEach(visibleSummaries(grades)) { summary in
                        Section {
                            ForEach(grades.items.filter { $0.term == summary.term }) { item in
                                Button {
                                    selected = item
                                } label: {
                                    HStack(alignment: .top) {
                                        VStack(alignment: .leading, spacing: 3) {
                                            Text(item.courseName)
                                                .foregroundStyle(.primary)
                                            Text("\(item.courseAttr) · \(item.examNature)")
                                                .font(.caption)
                                                .foregroundStyle(.secondary)
                                            Text("\(String(format: "%.1f", item.credit)) 学分 · 绩点 \(String(format: "%.1f", item.gpa))")
                                                .font(.caption)
                                                .foregroundStyle(.secondary)
                                        }
                                        Spacer()
                                        Text(item.scoreText)
                                            .font(.headline)
                                            .foregroundStyle(item.evalRequired ? .orange : (item.passed ? .green : .red))
                                    }
                                }
                            }
                        } header: {
                            ListSectionHeader(title: "\(summary.term) · \(summary.courseCount) 门 · \(String(format: "%.1f", summary.credits)) 学分")
                        }
                    }
                }
            } else {
                ContentUnavailableView {
                    Label("还没有成绩", systemImage: "graduationcap")
                } description: {
                    Text(model.credentials.hasEducation ? "进入本页后会自动同步成绩。" : "填写教务账号后才能查询成绩。")
                } actions: {
                    if !model.credentials.hasEducation {
                        SettingsJumpButton()
                    }
                }
            }
        }
        .navigationTitle("课程成绩")
        .serviceDestination()
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                RefreshToolbarButton(loading: false) {
                    Task { await model.refreshGrades() }
                }
            }
        }
        .refreshable { await model.refreshGrades() }
        .task { await model.loadGrades() }
        .sheet(item: $selected) { item in
            NavigationStack {
                List {
                    LabeledContent("课程", value: item.courseName)
                    LabeledContent("成绩", value: item.scoreText)
                    LabeledContent("绩点", value: String(format: "%.1f", item.gpa))
                    LabeledContent("学分", value: String(format: "%.1f", item.credit))
                    LabeledContent("考核", value: item.examMethod)
                    LabeledContent("开课单位", value: item.department)
                }
                .navigationTitle("成绩详情")
                .navigationBarTitleDisplayMode(.inline)
            }
            .presentationDetents([.medium])
        }
    }

    private func visibleSummaries(_ grades: GradeReport) -> [GradeTermSummary] {
        grades.termSummaries.filter { summary in
            grades.items.contains { $0.term == summary.term }
        }
    }
}

struct ClassroomView: View {
    @EnvironmentObject var model: AppModel
    @State private var campusId = ""
    @State private var buildingId = ""
    @State private var week = 1
    @State private var weekday = 1
    @State private var keyword = ""
    @State private var selectedSlots: Set<String> = []
    @State private var didQuery = false

    private let weekdayNames = ["周一", "周二", "周三", "周四", "周五", "周六", "周日"]

    var body: some View {
        Group {
            if !model.credentials.hasEducation {
                ContentUnavailableView {
                    Label("还不能查空教室", systemImage: "building.2")
                } description: {
                    Text("填写教务账号后才能查询空教室。")
                } actions: {
                    SettingsJumpButton()
                }
            } else {
                List {
                    Section {
                        Picker("校区", selection: $campusId) {
                            ForEach(model.classroomMetaCampuses) { Text($0.name).tag($0.id) }
                        }
                        .onChange(of: campusId) { _, new in
                            buildingId = ""
                            Task { await model.loadBuildings(campusId: new) }
                        }
                        Picker("教学楼", selection: $buildingId) {
                            Text("全部楼栋").tag("")
                            ForEach(model.classroomBuildings) { Text($0.name).tag($0.id) }
                        }
                        Picker("周次", selection: $week) {
                            ForEach(1...30, id: \.self) { Text("第\($0)周").tag($0) }
                        }
                        Picker("星期", selection: $weekday) {
                            ForEach(1...7, id: \.self) { Text(weekdayNames[$0 - 1]).tag($0) }
                        }
                    } header: {
                        ListSectionHeader(title: "筛选")
                    }

                    if !model.classroomSlots.isEmpty {
                        Section {
                            ForEach(model.classroomSlots) { slot in
                                Toggle(isOn: Binding(
                                    get: { selectedSlots.contains(slot.code) },
                                    set: { on in
                                        if on { selectedSlots.insert(slot.code) } else { selectedSlots.remove(slot.code) }
                                    }
                                )) {
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(slot.name)
                                        if let time = slotTime(slot) {
                                            Text(time).font(.caption).foregroundStyle(.secondary)
                                        }
                                    }
                                }
                            }
                        } header: {
                            ListSectionHeader(title: "节次")
                        }
                    }

                    Section {
                        TextField("教室关键字", text: $keyword)
                        Button {
                            didQuery = true
                            Task {
                                await model.queryClassroom(
                                    campusId: campusId,
                                    buildingId: buildingId,
                                    week: week,
                                    weekday: weekday,
                                    slots: Array(selectedSlots),
                                    keyword: keyword
                                )
                            }
                        } label: {
                            if model.classroomQuerying {
                                ProgressView()
                                    .frame(maxWidth: .infinity)
                            } else {
                                Text("查询空教室")
                                    .frame(maxWidth: .infinity)
                            }
                        }
                        .disabled(campusId.isEmpty || model.classroomQuerying)
                    }

                    if !model.classroomError.isEmpty {
                        Section {
                            Text(model.classroomError)
                                .foregroundStyle(.red)
                        }
                    }

                    if didQuery, model.classroomError.isEmpty {
                        Section {
                            if model.classroomItems.isEmpty {
                                Text("该时段暂无空闲教室")
                                    .foregroundStyle(.secondary)
                            } else {
                                ForEach(model.classroomItems) { item in
                                    VStack(alignment: .leading, spacing: 3) {
                                        Text(item.name)
                                        Text([item.seats.isEmpty ? "" : "\(item.seats) 座", item.roomType].filter { !$0.isEmpty }.joined(separator: " · "))
                                            .font(.caption)
                                            .foregroundStyle(.secondary)
                                    }
                                }
                            }
                        } header: {
                            ListSectionHeader(title: model.classroomSummary.isEmpty ? "查询结果" : model.classroomSummary)
                        }
                    }
                }
            }
        }
        .navigationTitle("空教室")
        .serviceDestination()
        .task {
            guard model.credentials.hasEducation else { return }
            await model.loadClassroomMeta()
            campusId = Preferences.shared.lastClassroomCampusId.isEmpty ? (model.classroomMetaCampuses.first?.id ?? "") : Preferences.shared.lastClassroomCampusId
            week = model.weekView?.week ?? 1
            weekday = model.today?.weekday ?? 1
        }
    }

    private func slotTime(_ slot: ClassroomSlot) -> String? {
        if !slot.startTime.isEmpty, !slot.endTime.isEmpty {
            return "\(slot.startTime)–\(slot.endTime)"
        }
        switch slot.code {
        case "0102": return "08:30–10:00"
        case "0304": return "10:20–11:50"
        case "0506": return "14:00–15:20"
        case "0708": return "15:30–16:50"
        case "0910": return "18:30–19:50"
        case "1112": return "20:00–21:20"
        default: return nil
        }
    }
}

struct TenSkillsView: View {
    @EnvironmentObject var model: AppModel
    @State private var kind = "all"
    @State private var selected: TenSkillsItem?

    var body: some View {
        Group {
            if model.tenSkillsSummary.isEmpty && model.tenSkillsModules.isEmpty {
                ContentUnavailableView {
                    Label("还没有十项全能", systemImage: "trophy")
                } description: {
                    Text(model.credentials.hasEducation ? "进入本页后会自动同步积分。" : "填写教务账号后才能查询十项全能。")
                } actions: {
                    if !model.credentials.hasEducation {
                        SettingsJumpButton()
                    }
                }
            } else {
                List {
                    Section {
                        Text(model.tenSkillsSummary)
                            .font(.headline)
                        if !model.tenSkillsWarning.isEmpty {
                            Text(model.tenSkillsWarning)
                                .font(.footnote)
                                .foregroundStyle(.secondary)
                        }
                    } header: {
                        ListSectionHeader(title: "汇总")
                    }
                    if !model.tenSkillsModules.isEmpty {
                        Section {
                            ForEach(model.tenSkillsModules) { item in
                                VStack(alignment: .leading, spacing: 6) {
                                    HStack {
                                        Text(item.name)
                                        Spacer()
                                        Text(item.met ? "达标" : "差 \(String(format: "%.1f", item.deficit))")
                                            .foregroundStyle(item.met ? .green : .orange)
                                    }
                                    ProgressView(value: min(item.total / max(item.scoreLine, 1), 1))
                                    Text("\(String(format: "%.1f", item.total)) / \(String(format: "%.1f", item.scoreLine))")
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                                .padding(.vertical, 2)
                            }
                        } header: {
                            ListSectionHeader(title: "模块")
                        }
                    }
                    Section {
                        Picker("类别", selection: $kind) {
                            Text("全部").tag("all")
                            Text("五育").tag("regular")
                            Text("必修").tag("required")
                        }
                        .pickerStyle(.segmented)
                        .onChange(of: kind) { _, _ in Task { await model.loadTenSkills(module: "", kind: kind) } }
                    }
                    Section {
                        if model.tenSkillsItems.isEmpty {
                            Text("没有符合筛选的记录")
                                .foregroundStyle(.secondary)
                        } else {
                            ForEach(model.tenSkillsItems) { item in
                                Button {
                                    selected = item
                                } label: {
                                    VStack(alignment: .leading, spacing: 3) {
                                        Text(item.name).foregroundStyle(.primary)
                                        Text("\(item.module) · \(item.direction) · \(String(format: "%.1f", item.score))")
                                            .font(.caption)
                                            .foregroundStyle(.secondary)
                                    }
                                }
                            }
                        }
                    } header: {
                        ListSectionHeader(title: "明细")
                    }
                }
            }
        }
        .navigationTitle("十项全能")
        .serviceDestination()
        .task { await model.loadTenSkills(module: "", kind: kind) }
        .refreshable { await model.loadTenSkills(module: "", kind: kind) }
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                RefreshToolbarButton(loading: false) {
                    Task { await model.loadTenSkills(module: "", kind: kind) }
                }
            }
        }
        .sheet(item: $selected) { item in
            NavigationStack {
                List {
                    LabeledContent("项目", value: item.name)
                    LabeledContent("模块", value: item.module)
                    LabeledContent("方向", value: item.direction)
                    LabeledContent("积分", value: String(format: "%.1f", item.score))
                    if !item.awardedAt.isEmpty {
                        LabeledContent("时间", value: item.awardedAt)
                    }
                }
                .navigationTitle("积分详情")
                .navigationBarTitleDisplayMode(.inline)
            }
            .presentationDetents([.medium])
        }
    }
}
