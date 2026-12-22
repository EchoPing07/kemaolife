//go:build windows

package ui

import (
	"reflect"
	"testing"

	"github.com/EchoPing07/kemaolife/internal/core/classroom"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/tenskills"
	"github.com/EchoPing07/kemaolife/internal/desktop"
	myui "github.com/egoist/mygo/ui"
)

func testMainWindow(page int) *mainWindow {
	w := &mainWindow{
		page: page,
		state: MainWindowState{
			TodayDate: "2026-11-18",
			HasToday:  true,
			Today: model.DaySchedule{
				Date: model.Date{Year: 2026, Month: 11, Day: 18}, Week: 12, WeekdayCn: "三", InSemester: true,
				Entries: []model.Entry{{Name: "示例课程", Periods: "1-2", Time: "08:30~10:00", Location: "示例地点", Teacher: "示例教师"}},
			},
			Week: 12, LastWeek: 20,
			Days: []model.DaySchedule{{Date: model.Date{Year: 2026, Month: 11, Day: 16}, WeekdayCn: "一", InSemester: true,
				Entries: []model.Entry{{Name: "示例课程", Periods: "1-2", Time: "08:30~10:00", Location: "示例地点", Teacher: "示例教师"}}}},
			HasReport: true,
			Report: model.ElectricityReport{
				Status: model.ElectricityStatus{Balance: 20, Unit: "度", CollectedAt: "2026-11-17T08:00:00+08:00"},
				Usage:  &model.ElectricityUsage{YearMonth: "2026-11", MonthUse: 12.5, DataUntil: "2026-11-17", Days: []model.DayUsage{{Date: "2026-11-17", Use: 1.5}}},
			},
			Campus: model.CampusStatus{State: model.CampusOnline, CheckedAt: "2026-11-18T08:00:00+08:00"},
		},
		month: "2026-11",
	}
	w.state.SettingsForm = desktop.ToSettingsForm(desktop.DefaultSettings())
	w.state.SettingsForm.StudentID = "<学号>"
	w.setSettingsForm(w.state.SettingsForm)
	return w
}

func TestTodayPageRendersDTO(t *testing.T) {
	w := testMainWindow(mainPageHome)
	tt := myui.NewTester(w.view, 1180, 760)
	for _, text := range []string{"首页", "示例课程", "20.00", "已在线", "08:30~10:00"} {
		if !tt.HasText(text) {
			t.Errorf("首页缺少 %q；当前文本：%q", text, tt.Texts())
		}
	}
}

func TestElectricityAndCampusPagesRender(t *testing.T) {
	for _, tc := range []struct {
		page int
		want []string
	}{
		{mainPageElectricity, []string{"电费摘要", "20.00", "12.50", "2026-11-17", "数据截至"}},
		{mainPageCampus, []string{"已在线", "登录校园网", "重登", "检查时间："}},
	} {
		w := testMainWindow(tc.page)
		tt := myui.NewTester(w.view, 1180, 760)
		for _, text := range tc.want {
			if !tt.HasText(text) {
				t.Errorf("page=%d 缺少 %q；当前文本：%q", tc.page, text, tt.Texts())
			}
		}
	}
}

func TestSettingsFailedSaveKeepsDraft(t *testing.T) {
	w := testMainWindow(mainPageSettings)
	w.settings.StudentID = "<新学号>"
	w.settings.EduPassword = "<密码>"
	w.settingsDirty = true
	w.handler.OnSaveSettings = func(desktop.SettingsResult) (string, desktop.SettingsForm, bool) {
		return "输入无效", w.state.SettingsForm, false
	}
	tt := myui.NewTester(w.view, 1180, 760)
	if err := tt.Click("保存"); err != nil {
		t.Fatal(err)
	}
	if w.settings.StudentID != "<新学号>" || w.settings.EduPassword != "<密码>" {
		t.Fatal("保存失败不得覆盖当前编辑内容")
	}
	if w.settingsHint != "输入无效" || !w.settingsDirty {
		t.Fatalf("保存失败状态错误：hint=%q dirty=%v", w.settingsHint, w.settingsDirty)
	}
}

func TestSettingsBackgroundUpdateKeepsDraft(t *testing.T) {
	w := testMainWindow(mainPageSettings)
	w.settings.StudentID = "<编辑中的学号>"
	w.settingsDirty = true
	w.state.SettingsForm.StudentID = "<学号>"
	w.state.SettingsForm.PollSeconds = 7200
	w.syncStateForView()
	if w.settings.StudentID != "<编辑中的学号>" || w.settings.PollSeconds != "14400" {
		t.Fatalf("后台更新覆盖了编辑中的表单：%+v", w.settings)
	}
	w.settingsDirty = false
	w.syncStateForView()
	if w.settings.PollSeconds != "7200" {
		t.Fatalf("非编辑状态应回显生效配置：%q", w.settings.PollSeconds)
	}
}

func TestSettingsSuccessfulSaveClearsPasswords(t *testing.T) {
	w := testMainWindow(mainPageSettings)
	w.settings.EduPassword = "<密码>"
	w.settings.LibraryPassword = "<图书馆密码>"
	w.settings.CampusPassword = "<校园网密码>"
	w.settingsDirty = true
	form := w.state.SettingsForm
	form.PollSeconds = 600
	w.handler.OnSaveSettings = func(desktop.SettingsResult) (string, desktop.SettingsForm, bool) {
		return "低于下限，已按 600 秒执行", form, true
	}
	tt := myui.NewTester(w.view, 1180, 760)
	if err := tt.Click("保存"); err != nil {
		t.Fatal(err)
	}
	if w.settings.EduPassword != "" || w.settings.LibraryPassword != "" || w.settings.CampusPassword != "" {
		t.Fatal("保存成功后不得继续回显密码")
	}
	if w.settings.PollSeconds != "600" || w.settingsDirty {
		t.Fatalf("未回显实际生效值：poll=%q dirty=%v", w.settings.PollSeconds, w.settingsDirty)
	}
}

func TestCloneMainStateDoesNotAliasSlices(t *testing.T) {
	avg, days, score, remainDays := 2.5, 4, 88.0, 12
	s := MainWindowState{
		Today: model.DaySchedule{Entries: []model.Entry{{Name: "A"}}},
		Days:  []model.DaySchedule{{Entries: []model.Entry{{Name: "B"}}}},
		GradesReport: model.GradeReport{
			Terms: []string{"2025-2026-1"},
			Items: []model.GradeItem{{CourseName: "示例课程", Score: &score}},
		},
		ClassroomMeta: model.ClassroomMeta{
			Campuses: []model.ClassroomOption{{ID: "C1", Name: "白云校区"}},
			Slots:    []model.ClassroomOption{{ID: "0102", Name: "第一大节"}},
		},
		ClassroomBuildings: []model.ClassroomOption{{ID: "B1", Name: "1号楼"}},
		ClassroomReport: model.ClassroomReport{
			Slots: []model.ClassroomSlot{{Code: "0102", Name: "第一大节"}},
			Items: []model.ClassroomItem{{ID: "R1", Name: "10-302"}},
		},
		TenSkillsReport: model.TenSkillsReport{
			Summary: model.TenSkillsSummary{
				Modules: []model.TenSkillsModule{{Key: "dy", Name: "德育", Total: 35}},
			},
			Warning: model.TenSkillsWarning{
				MissingScores:   []string{"体育缺 2 分"},
				MissingRequired: []string{"安全教育"},
			},
			Items: []model.TenSkillsItem{{Kind: "regular", Module: "德育", Name: "志愿活动"}},
		},
		LibraryBranches:    []model.LibraryBranchOption{{ID: "B1", Name: "主馆"}},
		LibraryHotKeywords: []model.LibraryHotKeyword{{Keyword: "Go", Count: 50}},
		LibrarySearchResult: model.LibrarySearchResult{
			Items: []model.LibraryBookSummary{{Refcode: "1001", Title: "示例书"}},
		},
		LibraryDetail: model.LibraryBookDetail{
			Holdings: []model.LibraryHolding{{Barcode: "<条码>", BranchName: "主馆"}},
		},
		LibraryLoansReport: model.LibraryLoansReport{
			Loans:   []model.LibraryLoan{{Title: "在借书", DaysRemaining: &remainDays}},
			History: []model.LibraryBorrowHistoryItem{{Title: "历史书"}},
		},
		LibraryShelvesReport: model.LibraryShelvesReport{
			Shelves: []model.LibraryShelf{{ID: "S1", Name: "书架一", Items: []model.LibraryShelfItem{{ItemID: "I1", Title: "收藏书"}}}},
		},
		Report: model.ElectricityReport{Status: model.ElectricityStatus{
			DailyAvg: &avg, EstimatedDays: &days,
		}, Usage: &model.ElectricityUsage{Days: []model.DayUsage{{Use: 1}}}},
	}
	clone := cloneMainState(s)
	s.Today.Entries[0].Name = "changed"
	s.Days[0].Entries[0].Name = "changed"
	s.GradesReport.Terms[0] = "changed"
	s.GradesReport.Items[0].CourseName = "changed"
	s.ClassroomMeta.Campuses[0].Name = "changed"
	s.ClassroomMeta.Slots[0].Name = "changed"
	s.ClassroomBuildings[0].Name = "changed"
	s.ClassroomReport.Slots[0].Name = "changed"
	s.ClassroomReport.Items[0].Name = "changed"
	s.TenSkillsReport.Summary.Modules[0].Name = "changed"
	s.TenSkillsReport.Warning.MissingScores[0] = "changed"
	s.TenSkillsReport.Warning.MissingRequired[0] = "changed"
	s.TenSkillsReport.Items[0].Name = "changed"
	s.LibraryBranches[0].Name = "changed"
	s.LibraryHotKeywords[0].Keyword = "changed"
	s.LibrarySearchResult.Items[0].Title = "changed"
	s.LibraryDetail.Holdings[0].BranchName = "changed"
	s.LibraryLoansReport.Loans[0].Title = "changed"
	s.LibraryLoansReport.History[0].Title = "changed"
	s.LibraryShelvesReport.Shelves[0].Items[0].Title = "changed"
	s.Report.Usage.Days[0].Use = 99
	avg, days, score, remainDays = 0, 0, 0, 0
	if clone.Today.Entries[0].Name != "A" || clone.Days[0].Entries[0].Name != "B" ||
		clone.GradesReport.Terms[0] != "2025-2026-1" || clone.GradesReport.Items[0].CourseName != "示例课程" ||
		*clone.GradesReport.Items[0].Score != 88.0 ||
		clone.ClassroomMeta.Campuses[0].Name != "白云校区" ||
		clone.ClassroomMeta.Slots[0].Name != "第一大节" ||
		clone.ClassroomBuildings[0].Name != "1号楼" ||
		clone.ClassroomReport.Slots[0].Name != "第一大节" ||
		clone.ClassroomReport.Items[0].Name != "10-302" ||
		clone.TenSkillsReport.Summary.Modules[0].Name != "德育" ||
		clone.TenSkillsReport.Warning.MissingScores[0] != "体育缺 2 分" ||
		clone.TenSkillsReport.Warning.MissingRequired[0] != "安全教育" ||
		clone.TenSkillsReport.Items[0].Name != "志愿活动" ||
		clone.LibraryBranches[0].Name != "主馆" ||
		clone.LibraryHotKeywords[0].Keyword != "Go" ||
		clone.LibrarySearchResult.Items[0].Title != "示例书" ||
		clone.LibraryDetail.Holdings[0].BranchName != "主馆" ||
		clone.LibraryLoansReport.Loans[0].Title != "在借书" ||
		*clone.LibraryLoansReport.Loans[0].DaysRemaining != 12 ||
		clone.LibraryLoansReport.History[0].Title != "历史书" ||
		clone.LibraryShelvesReport.Shelves[0].Items[0].Title != "收藏书" ||
		clone.Report.Usage.Days[0].Use != 1 || *clone.Report.Status.DailyAvg != 2.5 ||
		*clone.Report.Status.EstimatedDays != 4 {
		t.Fatal("MainWindowState 必须持有 DTO 切片与可选值的副本")
	}
}

func TestDarkThemePagesRender(t *testing.T) {
	for _, page := range []int{mainPageHome, mainPageTimetable, mainPageAcademic, mainPageLibrary, mainPageElectricity, mainPageCampus, mainPageSettings, mainPageAbout} {
		w := testMainWindow(page)
		tt := myui.NewTester(w.view, 960, 640)
		tt.SetDark(true)
		if !mainPaletteForTest(tt) {
			t.Fatalf("page=%d 深色主题未完成渲染", page)
		}
	}
}

func mainPaletteForTest(tt *myui.Tester) bool {
	return tt.HasText("科贸生活") && tt.Image() != nil
}

func TestMainEntryRuns(t *testing.T) {
	got := mainEntryRuns(model.Entry{Periods: "1-2,5,7-9"})
	want := [][2]int{{1, 2}, {5, 5}, {7, 9}}
	if !reflect.DeepEqual(got, want) {
		t.Fatalf("mainEntryRuns() = %v, want %v", got, want)
	}
}

func TestCourseBlocksSpanAndSplitCollisions(t *testing.T) {
	w := &mainWindow{state: MainWindowState{Days: []model.DaySchedule{{Entries: []model.Entry{
		{Name: "A", Periods: "1-3"},
		{Name: "B", Periods: "2-4"},
		{Name: "C", Periods: "4"},
		{Name: "D", Periods: "5-6"},
	}}}}}
	got := w.courseBlocks()
	if len(got) != 4 {
		t.Fatalf("course count = %d, want 4", len(got))
	}
	for i := 0; i < 3; i++ {
		if got[i].columns != 2 {
			t.Errorf("block %s columns = %d, want 2", got[i].entry.Name, got[i].columns)
		}
	}
	if got[0].column == got[1].column {
		t.Error("重叠课程必须分列")
	}
	if got[0].column != got[2].column {
		t.Error("不重叠课程应复用列")
	}
	if got[3].columns != 1 || got[3].column != 0 {
		t.Errorf("独立课程应占满整列: %+v", got[3])
	}
}

func TestTimetableCourseKeysUniqueAcrossDays(t *testing.T) {
	w := testMainWindow(mainPageTimetable)
	w.state.Days = []model.DaySchedule{
		{WeekdayCn: "一", Entries: []model.Entry{{Name: "第十一节课程", Periods: "11-12"}}},
		{WeekdayCn: "二", Entries: []model.Entry{{Name: "第一节课程", Periods: "1-2"}}},
	}
	tt := myui.NewTester(w.view, 1180, 760)
	if !tt.HasText("第十一节课程") || !tt.HasText("第一节课程") {
		t.Fatalf("跨天课程未正确渲染：%q", tt.Texts())
	}
}

func TestTimetableWeekActions(t *testing.T) {
	w := testMainWindow(mainPageTimetable)
	var weeks []int
	w.handler.OnTimetableWeek = func(week int) { weeks = append(weeks, week) }
	tt := myui.NewTester(w.view, 1180, 760)
	if !tt.HasText("示例课程") || !tt.HasText("第 12 周 / 共 20 周") {
		t.Fatalf("课表页未展示周次与课程：%q", tt.Texts())
	}
	if err := tt.Click("上一周"); err != nil {
		t.Fatal(err)
	}
	if err := tt.Click("当周"); err != nil {
		t.Fatal(err)
	}
	if len(weeks) != 2 || weeks[0] != 11 || weeks[1] != 0 {
		t.Fatalf("切周回调 = %v，want [11 0]", weeks)
	}
}

func TestCourseDetailDialogOpensAndCloses(t *testing.T) {
	w := testMainWindow(mainPageHome)
	w.openCourseDetail(w.state.Today, w.state.Today.Entries[0])
	tt := myui.NewTester(w.view, 1180, 760)
	for _, want := range []string{"示例课程", "示例教师", "示例地点", "关闭"} {
		if !tt.HasText(want) {
			t.Fatalf("课程详情弹窗缺少 %q；当前文本：%q", want, tt.Texts())
		}
	}
	if err := tt.Click("关闭"); err != nil {
		t.Fatal(err)
	}
	if w.courseDialogOpen {
		t.Fatal("点击关闭后应关闭课程详情弹窗")
	}
}

func TestTransparentIconsLoadCleanly(t *testing.T) {
	defer CleanupIcon()
	if appTitleBarIcon() == nil {
		t.Fatal("标题栏透明图标解码失败")
	}
	appH, err := AppIcon()
	if err != nil || appH == 0 {
		t.Fatalf("AppIcon() 失败: handle=%v err=%v", appH, err)
	}
	trayH, err := TrayIcon()
	if err != nil || trayH == 0 {
		t.Fatalf("TrayIcon() 失败: handle=%v err=%v", trayH, err)
	}
}

func TestElectricityChartSwitchesBetweenBarAndLine(t *testing.T) {
	w := testMainWindow(mainPageElectricity)
	w.state.Report.Usage.Days = []model.DayUsage{
		{Date: "2026-11-15", Use: 2.5},
		{Date: "2026-11-16", Use: 3.8},
		{Date: "2026-11-17", Use: 3.1},
	}
	tt := myui.NewTester(w.view, 1180, 760)
	if !tt.HasText("柱形图") || !tt.HasText("折线图") || !tt.HasText("每日用电趋势") {
		t.Fatalf("电费页缺少图表切换与标题：%q", tt.Texts())
	}
	if err := tt.Click("折线图"); err != nil {
		t.Fatal(err)
	}
	if w.electricityChart != electricityChartLine {
		t.Fatalf("点击折线图后状态未切换: got=%d want=%d", w.electricityChart, electricityChartLine)
	}
	if tt.Image() == nil {
		t.Fatal("折线图渲染失败")
	}
}

func TestMainEntryLocationDisplayOptions(t *testing.T) {
	entry := model.Entry{
		Location:      "10-302软件实训室",
		ShortLocation: "10-302",
	}
	if got := mainEntryLocation(entry, timetableDisplayOptions{optimizeLocation: true, prefixLocationAt: true}); got != "@10-302" {
		t.Fatalf("默认优化+@ = %q, want @10-302", got)
	}
	if got := mainEntryLocation(entry, timetableDisplayOptions{optimizeLocation: true, prefixLocationAt: false}); got != "10-302" {
		t.Fatalf("仅优化 = %q, want 10-302", got)
	}
	if got := mainEntryLocation(entry, timetableDisplayOptions{optimizeLocation: false, prefixLocationAt: true}); got != "@10-302软件实训室" {
		t.Fatalf("仅@ = %q, want @10-302软件实训室", got)
	}
	if got := mainEntryLocation(model.Entry{Location: "@A-101"}, timetableDisplayOptions{optimizeLocation: true, prefixLocationAt: true}); got != "@A-101" {
		t.Fatalf("已有@不应重复添加: got %q", got)
	}
	if got := mainEntryLocation(model.Entry{}, timetableDisplayOptions{optimizeLocation: true, prefixLocationAt: true}); got != "" {
		t.Fatalf("空地点不应输出@: got %q", got)
	}
}

func TestTimetableAndTodayRespectLocationDisplaySettings(t *testing.T) {
	entry := model.Entry{
		Name:          "示例课程",
		Periods:       "1-2",
		Time:          "08:30~10:00",
		Location:      "10-302软件实训室",
		ShortLocation: "10-302",
		Teacher:       "示例教师",
	}

	// 默认：课室显示优化=开、课室前显示@=开、过长隐藏=关。
	for _, page := range []int{mainPageHome, mainPageTimetable} {
		w := testMainWindow(page)
		w.state.Today.Entries = []model.Entry{entry}
		w.state.Days[0].Entries = []model.Entry{entry}
		tt := myui.NewTester(w.view, 1180, 760)
		if !tt.HasText("@10-302") {
			t.Errorf("page=%d 默认应展示精简带@课室；当前文本：%q", page, tt.Texts())
		}
		// 课程详情弹窗始终显示原始完整地点，不加 @。
		w.openCourseDetail(w.state.Today, entry)
		ttDetail := myui.NewTester(w.view, 1180, 760)
		if !ttDetail.HasText("10-302软件实训室") {
			t.Errorf("page=%d 课程详情弹窗应展示原始完整地点；当前文本：%q", page, ttDetail.Texts())
		}
	}

	// 关闭优化与 @，开启过长隐藏：展示原始地点且不带 @。
	for _, page := range []int{mainPageHome, mainPageTimetable} {
		w := testMainWindow(page)
		w.state.Today.Entries = []model.Entry{entry}
		w.state.Days[0].Entries = []model.Entry{entry}
		w.state.SettingsForm.OptimizeLocationDisplay = false
		w.state.SettingsForm.PrefixLocationAt = false
		w.state.SettingsForm.HideTimetableOverflow = true
		tt := myui.NewTester(w.view, 1180, 760)
		if !tt.HasText("10-302软件实训室") || tt.HasText("@10-302") {
			t.Errorf("page=%d 关闭优化与@后应展示原始地点；当前文本：%q", page, tt.Texts())
		}
		if !tt.HasText("示例教师") {
			t.Errorf("page=%d 应展示任课教师；当前文本：%q", page, tt.Texts())
		}
	}
}

func TestTimetableGridDisplaysTeacher(t *testing.T) {
	w := testMainWindow(mainPageTimetable)
	w.state.Days = []model.DaySchedule{
		{
			Date: model.Date{Year: 2026, Month: 11, Day: 16}, WeekdayCn: "一", InSemester: true,
			Entries: []model.Entry{
				{Name: "两节课程", Periods: "1-2", Location: "10-302软件实训室", ShortLocation: "10-302", Teacher: "教师甲"},
				{Name: "无师课程", Periods: "3-4", Location: "教学楼201", ShortLocation: "201", Teacher: ""},
				{Name: "单节课程", Periods: "5", Location: "实验楼A101", ShortLocation: "A101", Teacher: "教师乙"},
				{Name: "四节实验", Periods: "9-12", Location: "6号楼-219实训室", ShortLocation: "6号楼-219", Teacher: "教师丙"},
			},
		},
	}

	// 覆盖默认尺寸与最小尺寸，确认均完整渲染教师与地点且无多余分隔符。
	for _, sz := range [][2]int{{1180, 760}, {960, 640}} {
		tt := myui.NewTester(w.view, sz[0], sz[1])
		for _, want := range []string{"1-2 节 · 教师甲", "@10-302", "3-4 节", "@201", "@A101 · 教师乙", "9-12 节 · 教师丙", "@6号楼-219"} {
			if !tt.HasText(want) {
				t.Errorf("size=%dx%d 课表网格缺少 %q；当前文本：%q", sz[0], sz[1], want, tt.Texts())
			}
		}
		if tt.HasText("3-4 节 ·") {
			t.Errorf("size=%dx%d 无教师课程不应出现多余分隔符；当前文本：%q", sz[0], sz[1], tt.Texts())
		}
	}
}

func TestSidebarCompactToggleAndTimetableRender(t *testing.T) {
	for _, page := range []int{mainPageHome, mainPageTimetable, mainPageAcademic, mainPageLibrary, mainPageElectricity, mainPageCampus, mainPageSettings, mainPageAbout} {
		w := testMainWindow(page)
		w.sidebarCompact = true
		tt := myui.NewTester(w.view, 960, 640)
		if !mainPaletteForTest(tt) {
			t.Fatalf("page=%d 折叠侧栏未完成渲染", page)
		}
		if w.sidebarWidth() != sidebarWidthCompact {
			t.Fatalf("折叠态宽度错误: got %v, want %v", w.sidebarWidth(), sidebarWidthCompact)
		}
	}
}

func TestSettingsThemeModeSwitchAndSave(t *testing.T) {
	w := testMainWindow(mainPageSettings)
	var gotTheme string
	w.handler.OnSaveSettings = func(res desktop.SettingsResult) (string, desktop.SettingsForm, bool) {
		gotTheme = res.ThemeMode
		form := w.state.SettingsForm
		form.ThemeMode = res.ThemeMode
		return "已保存", form, true
	}
	tt := myui.NewTester(w.view, 1180, 760)
	if err := tt.Click("深色"); err != nil {
		t.Fatal(err)
	}
	if !w.settingsDirty || w.settings.ThemeMode != desktop.ThemeDark {
		t.Fatalf("选择深色主题未更新草稿: dirty=%v mode=%q", w.settingsDirty, w.settings.ThemeMode)
	}
	if err := tt.Click("保存"); err != nil {
		t.Fatal(err)
	}
	if gotTheme != desktop.ThemeDark {
		t.Fatalf("保存回传 ThemeMode = %q, want %q", gotTheme, desktop.ThemeDark)
	}
}

func TestAboutPageRendersAndChecksUpdate(t *testing.T) {
	w := testMainWindow(mainPageAbout)
	w.state.Version = "0.6.6 (abc1234)"
	checked := false
	openedURL := ""
	w.handler.OnCheckUpdate = func() { checked = true }
	w.handler.OnOpenURL = func(u string) { openedURL = u }

	tt := myui.NewTester(w.view, 1180, 760)
	for _, want := range []string{"关于", "0.6.6 (abc1234)", "开源仓库", "版本发布", "QQ 交流群", "MIT", "检查更新"} {
		if !tt.HasText(want) {
			t.Fatalf("关于页缺少 %q；当前文本：%q", want, tt.Texts())
		}
	}
	if err := tt.Click("检查更新"); err != nil {
		t.Fatal(err)
	}
	if !checked {
		t.Fatal("点击检查更新未触发 OnCheckUpdate")
	}
	if err := tt.Click("打开仓库"); err != nil {
		t.Fatal(err)
	}
	if openedURL != aboutRepoURL {
		t.Fatalf("点击打开仓库 URL = %q, want %q", openedURL, aboutRepoURL)
	}
}

func TestAllPagesRenderAcrossWindowSizes(t *testing.T) {
	sizes := [][2]int{{960, 640}, {1180, 760}, {1440, 900}}
	pages := []int{mainPageHome, mainPageTimetable, mainPageAcademic, mainPageLibrary, mainPageElectricity, mainPageCampus, mainPageSettings, mainPageAbout}
	for _, sz := range sizes {
		for _, compact := range []bool{false, true} {
			for _, page := range pages {
				w := testMainWindow(page)
				w.sidebarCompact = compact
				tt := myui.NewTester(w.view, sz[0], sz[1])
				if !mainPaletteForTest(tt) {
					t.Fatalf("size=%dx%d compact=%v page=%d 渲染失败", sz[0], sz[1], compact, page)
				}
			}
		}
	}
}

func sampleGradeReport() model.GradeReport {
	scorePass := 88.0
	scoreFail := 52.0
	return model.GradeReport{
		SyncedAt: "2026-12-10T10:00:00+08:00",
		Summary: model.GradeSummary{
			CourseCount:  3,
			TotalCredits: 7.5,
			GPA:          3.45,
			WeightedAvg:  84.2,
			AvgScore:     82.0,
			StatsAt:      "2026-12-10 09:50:00",
			GPANote:      "统计范围说明示例",
		},
		Terms:           []string{"2025-2026-1", "2024-2025-2"},
		TermCourseCount: 3,
		TermCredits:     7.5,
		Items: []model.GradeItem{
			{
				Term:         "2025-2026-1",
				CourseCode:   "CS101",
				CourseName:   "示例必修课",
				Department:   "计算机学院",
				Score:        &scorePass,
				ScoreText:    "88",
				GPA:          3.8,
				Credit:       3.0,
				Hours:        48,
				ExamMethod:   "考试",
				ExamNature:   "正常考试",
				CourseAttr:   "必修",
				CourseNature: "专业必修课",
				Passed:       true,
			},
			{
				Term:         "2025-2026-1",
				CourseCode:   "CS102",
				CourseName:   "示例待评教课",
				Department:   "计算机学院",
				Score:        nil,
				ScoreText:    "请评教",
				GPA:          0,
				Credit:       2.5,
				Hours:        40,
				ExamMethod:   "考查",
				ExamNature:   "正常考试",
				CourseAttr:   "必修",
				CourseNature: "学科基础课",
				EvalRequired: true,
				Passed:       false,
			},
			{
				Term:         "2024-2025-2",
				CourseCode:   "MA101",
				CourseName:   "示例重修课",
				Department:   "基础教学部",
				Score:        &scoreFail,
				ScoreText:    "52",
				GPA:          0,
				Credit:       2.0,
				Hours:        32,
				ExamMethod:   "考试",
				ExamNature:   "重修",
				CourseAttr:   "必修",
				CourseNature: "公共基础课",
				Flag:         "成绩标识示例",
				RetakeTerm:   "2025-2026-1",
				Passed:       false,
			},
		},
	}
}

func TestSidebarEightPagesAndHomeUnchanged(t *testing.T) {
	w := testMainWindow(mainPageHome)
	w.state.HasGrades = true
	w.state.GradesSyncedAt = "2026-12-10 10:00"
	w.state.GradesReport = sampleGradeReport()

	libEntered := 0
	w.handler.OnLibraryEnter = func() { libEntered++ }

	tt := myui.NewTester(w.view, 1180, 760)
	for _, nav := range []string{"首页", "课表", "教务", "图书馆", "电费", "校园网", "设置", "关于"} {
		if !tt.HasText(nav) {
			t.Fatalf("导航栏缺少 %q；当前文本：%q", nav, tt.Texts())
		}
	}
	if tt.HasText("官方全学期汇总") || tt.HasText("课程成绩") {
		t.Fatalf("首页不应增加成绩摘要卡；当前文本：%q", tt.Texts())
	}

	if err := tt.Click("教务"); err != nil {
		t.Fatal(err)
	}
	if w.page != mainPageAcademic || w.academicSubPage != academicSubOverview {
		t.Fatalf("点击教务应进入教务功能入口页: page=%d sub=%d", w.page, w.academicSubPage)
	}

	if err := tt.Click("图书馆"); err != nil {
		t.Fatal(err)
	}
	if w.page != mainPageLibrary || libEntered != 1 {
		t.Fatalf("点击图书馆应进入图书馆一级页并触发 OnLibraryEnter: page=%d entered=%d", w.page, libEntered)
	}
}

func TestAcademicOverviewAndGradesSubviewFlow(t *testing.T) {
	w := testMainWindow(mainPageAcademic)
	w.state.HasGrades = true
	w.state.GradesSyncedAt = "2026-12-10 10:00"
	w.state.GradesReport = sampleGradeReport()

	var entered, refreshed, filtered int
	var lastTerm string
	var lastOnlyFailed bool
	w.handler.OnGradesEnter = func(term string, onlyFailed bool) {
		entered++
		lastTerm, lastOnlyFailed = term, onlyFailed
	}
	w.handler.OnGradesRefresh = func(term string, onlyFailed bool) {
		refreshed++
		lastTerm, lastOnlyFailed = term, onlyFailed
	}
	w.handler.OnGradesFilter = func(term string, onlyFailed bool) {
		filtered++
		lastTerm, lastOnlyFailed = term, onlyFailed
		w.state.GradesReport.Term = term
		w.state.GradesReport.OnlyFailed = onlyFailed
		w.state.GradesReport.TermCourseCount = 1
		w.state.GradesReport.TermCredits = 3.0
	}

	tt := myui.NewTester(w.view, 1180, 760)
	for _, want := range []string{"教务", "课程成绩", "GPA 3.45", "总学分 7.5", "同步于 2026-12-10 10:00"} {
		if !tt.HasText(want) {
			t.Fatalf("教务入口页缺少 %q；当前文本：%q", want, tt.Texts())
		}
	}

	if err := tt.Click("课程成绩"); err != nil {
		t.Fatal(err)
	}
	if entered != 1 || w.academicSubPage != academicSubGrades {
		t.Fatalf("点击课程成绩未进入子视图: entered=%d sub=%d", entered, w.academicSubPage)
	}

	ttSub := myui.NewTester(w.view, 1180, 760)
	for _, want := range []string{
		"课程成绩", "刷新成绩", "统计于 2026-12-10 09:50:00", "同步于 2026-12-10 10:00",
		"平均学分绩点 GPA", "3.45", "平均成绩", "82.00", "所修总学分", "7.5", "所修门数", "3",
		"统计范围说明示例", "全部学期", "仅看不及格", "示例必修课", "示例待评教课", "请评教", "示例重修课",
	} {
		if !ttSub.HasText(want) {
			t.Fatalf("课程成绩子视图缺少 %q；当前文本：%q", want, ttSub.Texts())
		}
	}

	if err := ttSub.Click("刷新成绩"); err != nil {
		t.Fatal(err)
	}
	if refreshed != 1 {
		t.Fatalf("点击刷新成绩应触发 OnGradesRefresh, got %d", refreshed)
	}

	if err := ttSub.Click("2025-2026-1"); err != nil {
		t.Fatal(err)
	}
	if filtered != 1 || lastTerm != "2025-2026-1" || lastOnlyFailed {
		t.Fatalf("点击学期筛选状态异常: filtered=%d term=%q onlyFailed=%v", filtered, lastTerm, lastOnlyFailed)
	}

	ttFiltered := myui.NewTester(w.view, 1180, 760)
	if !ttFiltered.HasText("当前筛选 1 门 · 共 3 学分") {
		t.Fatalf("筛选后应展示本地小计行；当前文本：%q", ttFiltered.Texts())
	}

	if err := ttFiltered.Click("仅看不及格"); err != nil {
		t.Fatal(err)
	}
	if filtered != 2 || lastTerm != "2025-2026-1" || !lastOnlyFailed {
		t.Fatalf("点击仅看不及格状态异常: filtered=%d term=%q onlyFailed=%v", filtered, lastTerm, lastOnlyFailed)
	}

	if err := ttFiltered.Click("示例重修课"); err != nil {
		t.Fatal(err)
	}
	if !w.gradeDialogOpen {
		t.Fatal("点击课程行应打开单科详情弹层")
	}
	ttDlg := myui.NewTester(w.view, 1180, 760)
	for _, want := range []string{"MA101", "基础教学部", "32 学时", "考试", "重修", "公共基础课", "成绩标识示例", "2025-2026-1", "关闭"} {
		if !ttDlg.HasText(want) {
			t.Fatalf("成绩详情弹层缺少 %q；当前文本：%q", want, ttDlg.Texts())
		}
	}
	if err := ttDlg.Click("关闭"); err != nil {
		t.Fatal(err)
	}
	if w.gradeDialogOpen {
		t.Fatal("点击关闭后应关闭成绩详情弹层")
	}

	if err := ttDlg.Click("返回教务"); err != nil {
		t.Fatal(err)
	}
	if w.academicSubPage != academicSubOverview {
		t.Fatalf("点击返回教务应回到入口总览, got sub=%d", w.academicSubPage)
	}
}

func TestGradesEmptyStateErrorPreservationAndDarkTheme(t *testing.T) {
	wEmpty := testMainWindow(mainPageAcademic)
	wEmpty.academicSubPage = academicSubGrades
	ttEmpty := myui.NewTester(wEmpty.view, 960, 640)
	if !ttEmpty.HasText("尚未同步成绩") || !ttEmpty.HasText("刷新成绩") {
		t.Fatalf("无快照时应展示空态引导；当前文本：%q", ttEmpty.Texts())
	}

	wErr := testMainWindow(mainPageAcademic)
	wErr.academicSubPage = academicSubGrades
	wErr.state.HasGrades = true
	wErr.state.GradesSyncedAt = "2026-12-10 10:00"
	wErr.state.GradesReport = sampleGradeReport()
	wErr.state.GradesError = "教务接口暂时不可用，请稍后重试"

	ttErr := myui.NewTester(wErr.view, 960, 640)
	ttErr.SetDark(true)
	if !ttErr.HasText("教务接口暂时不可用，请稍后重试") || !ttErr.HasText("示例必修课") {
		t.Fatalf("同步失败应保留旧数据并展示错误提示；当前文本：%q", ttErr.Texts())
	}
	if ttErr.Image() == nil {
		t.Fatal("深色主题课程成绩子视图渲染失败")
	}
}

func sampleClassroomReport() model.ClassroomReport {
	return model.ClassroomReport{
		Term:         "2026-2027-1",
		CampusID:     "C1",
		CampusName:   "白云校区",
		BuildingID:   "B1",
		BuildingName: "1号教学楼",
		Mode:         classroom.ModeWeek,
		Week:         12,
		Weekday:      3,
		Slots: []model.ClassroomSlot{
			{Code: classroom.Slot0102, Name: "第一大节", StartTime: "08:30", EndTime: "10:00"},
			{Code: classroom.Slot0304, Name: "第二大节", StartTime: "10:20", EndTime: "11:50"},
		},
		TotalCount: 10,
		FreeCount:  2,
		Items: []model.ClassroomItem{
			{ID: "R101", Name: "1-302", Seats: "(60/60)", RoomType: "多媒体教室"},
			{ID: "R102", Name: "1-405实训室", Seats: "(40/40)", RoomType: "机房"},
		},
		CheckedAt: "2026-12-10T10:05:00+08:00",
	}
}

func sampleTenSkillsReport(allMet bool) model.TenSkillsReport {
	metCount := 3
	warning := model.TenSkillsWarning{
		AsOfDate:              "2026-12-10",
		Stage:                 "大二",
		ClassCompletedPercent: "65%",
		SummaryText:           "当前尚有 2 个五育维度未达标，请尽快补修。",
		MissingScores:         []string{"体育缺 4 分", "劳育缺 6 分"},
		MissingRequired:       []string{"劳动教育实践"},
	}
	tyMet, lyMet := false, false
	tyDef, lyDef := 4.0, 6.0
	if allMet {
		metCount = 5
		tyMet, lyMet = true, true
		tyDef, lyDef = 0, 0
		warning = model.TenSkillsWarning{
			AsOfDate:    "2026-12-10",
			SummaryText: "已完成本阶段全部置换要求。",
		}
	}
	return model.TenSkillsReport{
		SyncedAt: "2026-12-10T10:00:00+08:00",
		Summary: model.TenSkillsSummary{
			BaseScore:   60,
			TotalScore:  88.5,
			MetCount:    metCount,
			ModuleCount: 5,
			Rank: model.TenSkillsRank{
				School:  "120/5000",
				College: "18/600",
				Class:   "3/45",
			},
			Modules: []model.TenSkillsModule{
				{Key: "dy", Name: "德育", Bonus: 16, Deduction: 0, Total: 36, ScoreLine: 32, Met: true, StatusText: "已达标"},
				{Key: "zy", Name: "智育", Bonus: 12, Deduction: 1, Total: 26, ScoreLine: 24, Met: true, StatusText: "已达标"},
				{Key: "ty", Name: "体育", Bonus: 8, Deduction: 0, Total: 16, ScoreLine: 20, Met: tyMet, Deficit: tyDef},
				{Key: "my", Name: "美育", Bonus: 10, Deduction: 0, Total: 18, ScoreLine: 16, Met: true, StatusText: "已达标"},
				{Key: "ly", Name: "劳育", Bonus: 4, Deduction: 0, Total: 10, ScoreLine: 16, Met: lyMet, Deficit: lyDef},
			},
		},
		Warning:       warning,
		RegularCount:  2,
		RequiredCount: 1,
		Items: []model.TenSkillsItem{
			{
				Kind:        tenskills.KindRegular,
				Module:      "德育",
				SubCategory: "志愿公益",
				Direction:   "加分",
				Name:        "迎新志愿服务",
				Activity:    "2026 秋季迎新活动",
				Level:       "校级",
				Award:       "优秀志愿者",
				Note:        "全程参与志愿引导",
				Score:       3.5,
				AwardedAt:   "2026-09-12",
				Source:      "第二课堂平台",
			},
			{
				Kind:        tenskills.KindRegular,
				Module:      "智育",
				SubCategory: "纪律规范",
				Direction:   "扣分",
				Name:        "考勤扣分示例",
				Score:       -1,
				AwardedAt:   "2026-10-05",
			},
			{
				Kind:      tenskills.KindRequired,
				Module:    "美育",
				Direction: "加分",
				Name:      "美育素质必修课",
				Score:     6,
				AwardedAt: "2026-11-01",
				Source:    "必修模块",
			},
		},
	}
}

func TestAcademicOverviewThreeEntryCards(t *testing.T) {
	// 1. 无缓存时：展示三张卡片与默认副标题。
	wEmpty := testMainWindow(mainPageAcademic)
	var enteredClassroom, enteredTenSkills int
	wEmpty.handler.OnClassroomEnter = func() { enteredClassroom++ }
	wEmpty.handler.OnTenSkillsEnter = func(string, string) { enteredTenSkills++ }

	ttEmpty := myui.NewTester(wEmpty.view, 1180, 760)
	for _, want := range []string{
		"课程成绩", "空教室", "按校区与节次查询空闲教室",
		"十项全能", "第二课堂五育积分与达标进度",
	} {
		if !ttEmpty.HasText(want) {
			t.Fatalf("教务总览页（无缓存）缺少 %q；当前文本：%q", want, ttEmpty.Texts())
		}
	}

	if err := ttEmpty.Click("空教室"); err != nil {
		t.Fatal(err)
	}
	if enteredClassroom != 1 || wEmpty.academicSubPage != academicSubClassroom {
		t.Fatalf("点击空教室未进入子视图: entered=%d sub=%d", enteredClassroom, wEmpty.academicSubPage)
	}

	// 2. 有十项全能缓存时：展示总分、达标数与同步时间，并可进入十项全能子视图。
	wCached := testMainWindow(mainPageAcademic)
	wCached.state.HasTenSkills = true
	wCached.state.TenSkillsSyncedAt = "2026-12-10 10:00"
	wCached.state.TenSkillsReport = sampleTenSkillsReport(false)
	wCached.handler.OnTenSkillsEnter = func(string, string) { enteredTenSkills++ }

	ttCached := myui.NewTester(wCached.view, 1180, 760)
	for _, want := range []string{"十项全能", "总分 88.5 · 达标 3/5", "同步于 2026-12-10 10:00"} {
		if !ttCached.HasText(want) {
			t.Fatalf("教务总览页（有缓存）缺少 %q；当前文本：%q", want, ttCached.Texts())
		}
	}
	if err := ttCached.Click("十项全能"); err != nil {
		t.Fatal(err)
	}
	if enteredTenSkills != 1 || wCached.academicSubPage != academicSubTenSkills {
		t.Fatalf("点击十项全能未进入子视图: entered=%d sub=%d", enteredTenSkills, wCached.academicSubPage)
	}
}

func TestClassroomSubviewFlowLocalFilterAndDarkTheme(t *testing.T) {
	w := testMainWindow(mainPageAcademic)
	w.academicSubPage = academicSubClassroom
	w.state.HasClassroomMeta = true
	w.state.ClassroomMeta = model.ClassroomMeta{
		Term: "2026-2027-1",
		Campuses: []model.ClassroomOption{
			{ID: "C1", Name: "白云校区"},
			{ID: "C2", Name: "天河校区"},
		},
		Slots:     classroom.DefaultSlots(),
		UpdatedAt: "2026-12-10T09:00:00+08:00",
	}
	w.state.ClassroomDefaults = desktop.ClassroomDefaults{
		Mode:     classroom.ModeWeek,
		Week:     12,
		LastWeek: 18,
		Weekday:  3,
		Date:     "2026-12-10",
		SlotCode: classroom.Slot0102,
	}
	w.state.ClassroomBuildingsCampus = "C1"
	w.state.ClassroomBuildings = []model.ClassroomOption{
		{ID: "B1", Name: "1号教学楼"},
	}
	w.state.HasClassroomReport = true
	w.state.ClassroomReport = sampleClassroomReport()

	var gotQuery model.ClassroomQuery
	var queryCount, refreshMetaCount int
	w.handler.OnClassroomQuery = func(q model.ClassroomQuery) {
		queryCount++
		gotQuery = q
	}
	w.handler.OnClassroomRefreshMeta = func(string) {
		refreshMetaCount++
	}

	tt := myui.NewTester(w.view, 1180, 760)
	for _, want := range []string{
		"空教室", "2026-2027-1", "第 12 周", "0102", "0304",
		"空闲 2 / 共 10 间", "1-302", "座位 (60/60)", "多媒体教室", "1-405实训室",
	} {
		if !tt.HasText(want) {
			t.Fatalf("空教室子视图缺少 %q；当前文本：%q", want, tt.Texts())
		}
	}

	// 多选第二个大节 0304 后点击查询。
	if err := tt.Click("0304"); err != nil {
		t.Fatal(err)
	}
	if err := tt.Click("查询"); err != nil {
		t.Fatal(err)
	}
	if queryCount != 1 || gotQuery.Week != 12 || gotQuery.Weekday != 3 ||
		!reflect.DeepEqual(gotQuery.Slots, []string{classroom.Slot0102, classroom.Slot0304}) {
		t.Fatalf("空教室查询参数异常: count=%d q=%+v", queryCount, gotQuery)
	}

	// 点击刷新字典。
	if err := tt.Click("刷新字典"); err != nil {
		t.Fatal(err)
	}
	if refreshMetaCount != 1 {
		t.Fatalf("点击刷新字典应触发 OnClassroomRefreshMeta, got %d", refreshMetaCount)
	}

	// 切换按日期模式再查询。
	if err := tt.Click("按日期"); err != nil {
		t.Fatal(err)
	}
	if err := tt.Click("查询"); err != nil {
		t.Fatal(err)
	}
	if queryCount != 2 || gotQuery.Date != "2026-12-10" || gotQuery.Week != 0 {
		t.Fatalf("按日期模式查询参数异常: q=%+v", gotQuery)
	}

	// 本地关键字过滤。
	w.classroomKeyword = "实训"
	ttFiltered := myui.NewTester(w.view, 1180, 760)
	if !ttFiltered.HasText("1-405实训室") || ttFiltered.HasText("1-302") || !ttFiltered.HasText("过滤命中 1 间") {
		t.Fatalf("本地关键字过滤结果异常；当前文本：%q", ttFiltered.Texts())
	}

	// 过滤无结果时展示清空按钮。
	w.classroomKeyword = "不存在的教室"
	ttNoMatch := myui.NewTester(w.view, 1180, 760)
	if !ttNoMatch.HasText("没有匹配关键词的空闲教室") {
		t.Fatalf("无匹配时应展示空态；当前文本：%q", ttNoMatch.Texts())
	}
	if err := ttNoMatch.Click("清空过滤词"); err != nil {
		t.Fatal(err)
	}
	if w.classroomKeyword != "" {
		t.Fatal("点击清空过滤词应重置关键字")
	}

	// 深色主题与最小窗口尺寸渲染 + 返回教务。
	w.state.ClassroomError = "教务接口暂时不可用"
	ttDark := myui.NewTester(w.view, 960, 640)
	ttDark.SetDark(true)
	if !ttDark.HasText("教务接口暂时不可用") || ttDark.Image() == nil {
		t.Fatal("深色主题空教室子视图渲染失败")
	}
	if err := ttDark.Click("返回教务"); err != nil {
		t.Fatal(err)
	}
	if w.academicSubPage != academicSubOverview {
		t.Fatalf("点击返回教务应回到总览页, got %d", w.academicSubPage)
	}
}

func TestTenSkillsSubviewWarningProgressFilterDialogAndDarkTheme(t *testing.T) {
	w := testMainWindow(mainPageAcademic)
	w.academicSubPage = academicSubTenSkills
	w.state.HasTenSkills = true
	w.state.TenSkillsSyncedAt = "2026-12-10 10:00"
	w.state.TenSkillsReport = sampleTenSkillsReport(false)

	var refreshed, filtered int
	var gotModule, gotKind string
	w.handler.OnTenSkillsRefresh = func(mod, kind string) {
		refreshed++
		gotModule, gotKind = mod, kind
	}
	w.handler.OnTenSkillsFilter = func(mod, kind string) {
		filtered++
		gotModule, gotKind = mod, kind
	}

	tt := myui.NewTester(w.view, 1180, 760)
	for _, want := range []string{
		"十项全能", "88.5", "60", "达标 3/5",
		"全校", "120/5000", "学院", "18/600", "班级", "3/45",
		"达标预警提醒", "当前尚有 2 个五育维度未达标，请尽快补修。", "体育缺 4 分", "劳动教育实践",
		"德育", "智育", "体育", "美育", "劳育",
		"迎新志愿服务", "考勤扣分示例", "美育素质必修课",
	} {
		if !tt.HasText(want) {
			t.Fatalf("十项全能子视图缺少 %q；当前文本：%q", want, tt.Texts())
		}
	}
	// 非空排名才展示：sample 中 Grade 与 Major 为空，不应渲染「年级」「专业」排名胶囊。
	if tt.HasText("年级") || tt.HasText("专业") {
		t.Fatalf("空的排名维度不应展示；当前文本：%q", tt.Texts())
	}

	// 手动刷新。
	if err := tt.Click("刷新"); err != nil {
		t.Fatal(err)
	}
	if refreshed != 1 {
		t.Fatalf("点击刷新应触发 OnTenSkillsRefresh, got %d", refreshed)
	}

	// 切换分段与模块过滤（纯本地）。
	if err := tt.Click("必修项目"); err != nil {
		t.Fatal(err)
	}
	if filtered != 1 || gotKind != tenskills.KindRequired || gotModule != "" {
		t.Fatalf("切换必修项目筛选异常: filtered=%d mod=%q kind=%q", filtered, gotModule, gotKind)
	}
	if err := tt.Click("德"); err != nil {
		t.Fatal(err)
	}
	if filtered != 2 || gotModule != "德育" || gotKind != tenskills.KindRequired {
		t.Fatalf("切换德育筛选异常: filtered=%d mod=%q kind=%q", filtered, gotModule, gotKind)
	}

	// 点击明细项弹出详情弹窗并关闭。
	if err := tt.Click("迎新志愿服务"); err != nil {
		t.Fatal(err)
	}
	if !w.tenSkillsDialogOpen {
		t.Fatal("点击十项全能明细行应打开详情弹窗")
	}
	ttDlg := myui.NewTester(w.view, 1180, 760)
	for _, want := range []string{"迎新志愿服务", "2026 秋季迎新活动", "志愿公益", "优秀志愿者", "全程参与志愿引导", "第二课堂平台", "关闭"} {
		if !ttDlg.HasText(want) {
			t.Fatalf("十项全能详情弹窗缺少 %q；当前文本：%q", want, ttDlg.Texts())
		}
	}
	if err := ttDlg.Click("关闭"); err != nil {
		t.Fatal(err)
	}
	if w.tenSkillsDialogOpen {
		t.Fatal("点击关闭后应关闭十项全能详情弹窗")
	}

	// 全部达标态：温和展示已达标横幅。
	w.state.TenSkillsReport = sampleTenSkillsReport(true)
	ttMet := myui.NewTester(w.view, 1180, 760)
	if !ttMet.HasText("五育积分与必修项目均已达标") || ttMet.HasText("达标预警提醒") {
		t.Fatalf("全部达标态应温和提示已达标且不显示预警框；当前文本：%q", ttMet.Texts())
	}

	// 无缓存空态。
	wEmpty := testMainWindow(mainPageAcademic)
	wEmpty.academicSubPage = academicSubTenSkills
	ttEmpty := myui.NewTester(wEmpty.view, 960, 640)
	if !ttEmpty.HasText("尚未同步十项全能") {
		t.Fatalf("无快照时应展示空态引导；当前文本：%q", ttEmpty.Texts())
	}

	// 深色主题与错误保留态。
	w.state.TenSkillsError = "十项全能服务暂时不可用"
	ttDark := myui.NewTester(w.view, 960, 640)
	ttDark.SetDark(true)
	if !ttDark.HasText("十项全能服务暂时不可用") || !ttDark.HasText("88.5") || ttDark.Image() == nil {
		t.Fatal("深色主题十项全能子视图渲染失败")
	}
}

func TestLibrarySearchDetailAndCollectFlow(t *testing.T) {
	w := testMainWindow(mainPageLibrary)
	w.state.LibraryConfigured = true
	w.state.LibraryBranches = []model.LibraryBranchOption{
		{ID: "B01", Name: "白云校区主馆"},
		{ID: "B02", Name: "天河校区馆"},
	}
	w.state.LibraryHotKeywords = []model.LibraryHotKeyword{
		{Keyword: "Python", Count: 120},
		{Keyword: "算法", Count: 80},
	}
	w.state.HasLibrarySearch = true
	w.state.LibrarySearchResult = model.LibrarySearchResult{
		Keyword:    "Python",
		Field:      "title",
		Page:       1,
		TotalPages: 2,
		PageSize:   20,
		Items: []model.LibraryBookSummary{
			{
				Refcode:         "900141479",
				DocType:         "中文图书",
				Title:           "Python编程示例",
				CallNo:          "TP311.56/100",
				Author:          "示例作者",
				Publisher:       "示例出版社",
				PubYear:         "2025",
				ISBN:            "978-7-000-00001-1",
				TotalCopies:     3,
				AvailableCopies: 2,
			},
		},
	}
	w.state.HasLibraryShelves = true
	w.state.LibraryShelvesReport = model.LibraryShelvesReport{
		SyncedAt:   "2026-12-14T10:00:00+08:00",
		ShelfCount: 1,
		Shelves: []model.LibraryShelf{
			{ID: "SH1", Name: "专业必读", BookCount: 0},
		},
	}

	var searchedReq LibrarySearchRequest
	var detailRef, detailISBN string
	var collectShelf, collectBook string
	w.handler.OnLibrarySearch = func(req LibrarySearchRequest) { searchedReq = req }
	w.handler.OnLibraryDetail = func(refcode, isbn string) {
		detailRef, detailISBN = refcode, isbn
		w.state.HasLibraryDetail = true
		w.state.LibraryDetail = model.LibraryBookDetail{
			Refcode:         refcode,
			DocType:         "中文图书",
			Title:           "Python编程示例",
			Author:          "示例作者",
			Publisher:       "示例出版社",
			PubYear:         "2025",
			ISBN:            isbn,
			CallNo:          "TP311.56/100",
			TotalCopies:     3,
			AvailableCopies: 2,
			Holdings: []model.LibraryHolding{
				{Barcode: "<条码1>", CallNo: "TP311.56/100", BranchName: "白云校区主馆", State: "可借", Circulation: "在馆", Available: true},
				{Barcode: "<条码2>", CallNo: "TP311.56/100", BranchName: "天河校区馆", State: "借出", Circulation: "已借出", Available: false},
			},
		}
	}
	w.handler.OnLibraryAddShelfBook = func(shelfID, bookRefcode string) {
		collectShelf, collectBook = shelfID, bookRefcode
	}

	tt := myui.NewTester(w.view, 1180, 760)
	for _, want := range []string{"图书馆", "找书", "借阅", "书架", "热门检索", "算法", "Python编程示例", "可借 2 / 馆藏 3", "第 1 / 2 页"} {
		if !tt.HasText(want) {
			t.Fatalf("找书页缺少 %q；当前文本：%q", want, tt.Texts())
		}
	}
	if tt.HasText("我的图书馆") {
		t.Fatalf("不得出现「我的图书馆」二级包装；当前文本：%q", tt.Texts())
	}

	// 点击热门检索词立即发起搜索。
	if err := tt.Click("算法"); err != nil {
		t.Fatal(err)
	}
	if searchedReq.Keyword != "算法" || searchedReq.Page != 1 {
		t.Fatalf("点击热门词未触发检索: %+v", searchedReq)
	}

	// 点击书目卡片打开详情并收藏到书架。
	if err := tt.Click("Python编程示例"); err != nil {
		t.Fatal(err)
	}
	if !w.libraryDetailOpen || detailRef != "900141479" || detailISBN != "978-7-000-00001-1" {
		t.Fatalf("点击图书未打开详情: open=%v ref=%q isbn=%q", w.libraryDetailOpen, detailRef, detailISBN)
	}
	ttDetail := myui.NewTester(w.view, 1180, 760)
	for _, want := range []string{"馆藏复本", "白云校区主馆", "天河校区馆", "收藏到书架", "关闭"} {
		if !ttDetail.HasText(want) {
			t.Fatalf("书目详情弹窗缺少 %q；当前文本：%q", want, ttDetail.Texts())
		}
	}
	if err := ttDetail.Click("收藏到书架"); err != nil {
		t.Fatal(err)
	}
	if collectShelf != "SH1" || collectBook != "900141479" {
		t.Fatalf("点击收藏到书架参数异常: shelf=%q book=%q", collectShelf, collectBook)
	}
}

func TestLibraryLoansRenewHistoryAndShelvesCRUDFlow(t *testing.T) {
	daysLeft := 3
	overdueDays := -2
	w := testMainWindow(mainPageLibrary)
	w.state.LibraryConfigured = true
	w.state.LibrarySyncedAt = "2026-12-14 10:00"
	w.state.HasLibraryLoans = true
	w.state.LibraryLoansReport = model.LibraryLoansReport{
		SyncedAt:     "2026-12-14T10:00:00+08:00",
		LoanCount:    2,
		HistoryCount: 2,
		Loans: []model.LibraryLoan{
			{RenewRefcode: "RN1", BookRefcode: "B1", Barcode: "<条码A>", Title: "数据结构示例", Author: "作者甲", BorrowDate: "2026-11-20", DueDate: "2026-12-17", RenewCount: 0, Renewable: true, DaysRemaining: &daysLeft},
			{RenewRefcode: "", BookRefcode: "B2", Barcode: "<条码B>", Title: "操作系统示例", Author: "作者乙", BorrowDate: "2026-10-01", DueDate: "2026-12-12", RenewCount: 1, Renewable: false, DaysRemaining: &overdueDays, Overdue: true},
		},
		History: []model.LibraryBorrowHistoryItem{
			{BookRefcode: "H1", Barcode: "<历史1>", Title: "编译原理示例", Author: "作者丙", BorrowDate: "2026-09-01", ReturnDate: "2026-09-20", BranchName: "白云校区主馆"},
			{BookRefcode: "H2", Barcode: "<历史2>", Title: "计算机网络示例", Author: "作者丁", BorrowDate: "2026-08-01", ReturnDate: "2026-08-18", BranchName: "天河校区馆"},
		},
	}
	w.state.HasLibraryShelves = true
	w.state.LibraryShelvesReport = model.LibraryShelvesReport{
		SyncedAt:   "2026-12-14T10:00:00+08:00",
		ShelfCount: 1,
		Shelves: []model.LibraryShelf{
			{
				ID: "SH1", Name: "专业必读", BookCount: 1, CreatedAt: "2026-10-01", Remark: "期末复习",
				Items: []model.LibraryShelfItem{
					{ItemID: "IT1", BookRefcode: "B1", Title: "数据结构示例", Author: "作者甲", CallNo: "TP311/1"},
				},
			},
		},
	}

	var acctEnters int
	var renewedRef, createdName, createdRemark, deletedShelf, removedShelf, removedItem, detailRef string
	w.handler.OnLibraryAccountTabEnter = func() { acctEnters++ }
	w.handler.OnLibraryRenew = func(ref string) { renewedRef = ref }
	w.handler.OnLibraryCreateShelf = func(name, remark string) { createdName, createdRemark = name, remark }
	w.handler.OnLibraryDeleteShelf = func(id string) { deletedShelf = id }
	w.handler.OnLibraryRemoveShelfBook = func(sid, iid string) { removedShelf, removedItem = sid, iid }
	w.handler.OnLibraryDetail = func(ref, _ string) { detailRef = ref }

	// 1. 切到「借阅」并续借（需确认弹窗）。
	tt := myui.NewTester(w.view, 1180, 760)
	if err := tt.Click("借阅"); err != nil {
		t.Fatal(err)
	}
	if w.libraryTabIdx != libraryTabLoans || acctEnters != 1 {
		t.Fatalf("切换借阅页签异常: tab=%d enters=%d", w.libraryTabIdx, acctEnters)
	}
	ttLoans := myui.NewTester(w.view, 1180, 760)
	for _, want := range []string{"数据结构示例", "剩余 3 天", "已逾期 2 天", "续借", "不可续借"} {
		if !ttLoans.HasText(want) {
			t.Fatalf("在借列表缺少 %q；当前文本：%q", want, ttLoans.Texts())
		}
	}
	if err := ttLoans.Click("续借"); err != nil {
		t.Fatal(err)
	}
	if !w.libraryConfirmOpen {
		t.Fatal("点击续借应弹出确认框")
	}
	ttConfirm := myui.NewTester(w.view, 1180, 760)
	if err := ttConfirm.Click("确认续借"); err != nil {
		t.Fatal(err)
	}
	if renewedRef != "RN1" {
		t.Fatalf("确认续借未调用 OnLibraryRenew: got %q", renewedRef)
	}

	// 2. 切到「借阅历史」做本地过滤并点击进入详情。
	if err := ttConfirm.Click("借阅历史"); err != nil {
		t.Fatal(err)
	}
	w.libraryHistoryKeyword = "编译"
	ttHist := myui.NewTester(w.view, 1180, 760)
	if !ttHist.HasText("编译原理示例") || ttHist.HasText("计算机网络示例") {
		t.Fatalf("借阅历史本地过滤异常；当前文本：%q", ttHist.Texts())
	}
	if err := ttHist.Click("编译原理示例"); err != nil {
		t.Fatal(err)
	}
	if detailRef != "H1" || !w.libraryDetailOpen {
		t.Fatalf("点击历史图书应打开详情: ref=%q open=%v", detailRef, w.libraryDetailOpen)
	}
	w.libraryDetailOpen = false

	// 3. 切到「书架」：移出单书、新建书架、删除书架确认。
	w.libraryTabIdx = libraryTabShelves
	ttShelf := myui.NewTester(w.view, 1180, 760)
	for _, want := range []string{"专业必读", "期末复习", "数据结构示例", "移出", "新建书架"} {
		if !ttShelf.HasText(want) {
			t.Fatalf("书架页签缺少 %q；当前文本：%q", want, ttShelf.Texts())
		}
	}
	if err := ttShelf.Click("移出"); err != nil {
		t.Fatal(err)
	}
	if removedShelf != "SH1" || removedItem != "IT1" {
		t.Fatalf("点击移出参数异常: shelf=%q item=%q", removedShelf, removedItem)
	}

	if err := ttShelf.Click("新建书架"); err != nil {
		t.Fatal(err)
	}
	w.libraryShelfNameInput = "算法合集"
	w.libraryShelfRemarkInput = "备考"
	ttCreate := myui.NewTester(w.view, 1180, 760)
	if err := ttCreate.Click("创建"); err != nil {
		t.Fatal(err)
	}
	if createdName != "算法合集" || createdRemark != "备考" {
		t.Fatalf("新建书架回调异常: name=%q remark=%q", createdName, createdRemark)
	}

	if err := ttCreate.Click("删除书架"); err != nil {
		t.Fatal(err)
	}
	ttDel := myui.NewTester(w.view, 1180, 760)
	if err := ttDel.Click("确认删除"); err != nil {
		t.Fatal(err)
	}
	if deletedShelf != "SH1" {
		t.Fatalf("确认删除书架回调异常: got %q", deletedShelf)
	}
}

func TestLibraryNotConfiguredGuideAndSettingsProbe(t *testing.T) {
	w := testMainWindow(mainPageLibrary)
	w.libraryTabIdx = libraryTabLoans
	w.state.LibraryConfigured = false
	tt := myui.NewTester(w.view, 1180, 760)
	if !tt.HasText("尚未配置图书馆账号") || !tt.HasText("前往设置") {
		t.Fatalf("未配置图书馆账号时应引导前往设置；当前文本：%q", tt.Texts())
	}
	if err := tt.Click("前往设置"); err != nil {
		t.Fatal(err)
	}
	if w.page != mainPageSettings {
		t.Fatalf("点击前往设置应跳转到设置页, got page=%d", w.page)
	}

	// 设置页「图书馆」分组与测试连接。
	w.settings.LibraryUser = "<图书馆账号>"
	w.settings.LibraryPassword = "<图书馆密码>"
	var probeUser, probePass string
	w.handler.OnLibraryProbe = func(u, p string) { probeUser, probePass = u, p }
	ttSet := myui.NewTester(w.view, 1180, 1000)
	for _, want := range []string{"图书馆账号", "图书馆密码", "一般为学号，初始密码通常为身份证后 6 位", "测试连接"} {
		if !ttSet.HasText(want) {
			t.Fatalf("设置页缺少图书馆字段 %q；当前文本：%q", want, ttSet.Texts())
		}
	}
	if err := ttSet.Click("测试连接"); err != nil {
		t.Fatal(err)
	}
	if probeUser != "<图书馆账号>" || probePass != "<图书馆密码>" {
		t.Fatalf("点击测试连接回调参数异常: user=%q pass=%q", probeUser, probePass)
	}
}

func TestQydkczSettingsControlsAndVisibility(t *testing.T) {
	// 1. 默认 1–6 栋 / 11 栋 + 开启继承：显示学校代码与可用天数生效范围提示，隐藏房间号与独立电费输入框。
	w := testMainWindow(mainPageSettings)
	ttWanxiao := myui.NewTester(w.view, 1180, 1600)
	for _, want := range []string{"电费楼栋", "1–6 栋 / 11 栋", "7–10 栋", "继承教务账号与密码", "学校代码", "预计可用天数阈值仅 1–6/11 栋生效"} {
		if !ttWanxiao.HasText(want) {
			t.Fatalf("wanxiao 设置页缺少 %q；当前文本：%q", want, ttWanxiao.Texts())
		}
	}
	for _, forbid := range []string{"独立电费学号", "独立电费密码", "房间号"} {
		if ttWanxiao.HasText(forbid) {
			t.Fatalf("wanxiao 继承模式不应显示 %q", forbid)
		}
	}

	// 2. wanxiao 关闭继承：显示独立电费学号与学校代码，隐藏独立电费密码与房间号。
	w.settings.ElectricitySeparateAuth = true
	ttWanxiaoSep := myui.NewTester(w.view, 1180, 1600)
	if !ttWanxiaoSep.HasText("独立电费学号") || !ttWanxiaoSep.HasText("学校代码") {
		t.Fatalf("wanxiao 关闭继承应显示独立电费学号与学校代码；当前文本：%q", ttWanxiaoSep.Texts())
	}
	if ttWanxiaoSep.HasText("独立电费密码") || ttWanxiaoSep.HasText("房间号") {
		t.Fatalf("wanxiao 关闭继承不应显示独立电费密码或房间号")
	}

	// 3. 切到 7–10 栋 + 关闭继承：显示独立电费学号、独立电费密码、房间号与「7–10 栋不生效」，隐藏学校代码。
	if err := ttWanxiaoSep.Click("7–10 栋"); err != nil {
		t.Fatal(err)
	}
	if w.settings.ElectricityProvider != model.ElectricityProviderQydkcz {
		t.Fatalf("点击 7–10 栋后 provider = %q", w.settings.ElectricityProvider)
	}
	ttQydkczSep := myui.NewTester(w.view, 1180, 1600)
	for _, want := range []string{"独立电费学号", "独立电费密码", "房间号", "7–10 栋不生效", "预计可用天数阈值仅 1–6/11 栋生效"} {
		if !ttQydkczSep.HasText(want) {
			t.Fatalf("qydkcz 独立模式缺少 %q；当前文本：%q", want, ttQydkczSep.Texts())
		}
	}
	if ttQydkczSep.HasText("学校代码") {
		t.Fatal("qydkcz 模式应隐藏学校代码")
	}

	// 4. 7–10 栋 + 开启继承：仅显示房间号，隐藏独立电费学号/密码与学校代码。
	w.settings.ElectricitySeparateAuth = false
	ttQydkczInherit := myui.NewTester(w.view, 1180, 1600)
	if !ttQydkczInherit.HasText("房间号") {
		t.Fatal("qydkcz 继承模式应显示房间号")
	}
	hasExact := func(texts []string, target string) bool {
		for _, item := range texts {
			if item == target {
				return true
			}
		}
		return false
	}
	for _, forbid := range []string{"学校代码", "独立电费学号", "独立电费密码"} {
		if hasExact(ttQydkczInherit.Texts(), forbid) {
			t.Fatalf("qydkcz 继承模式不应显示 %q", forbid)
		}
	}

	// 5. 保存成功后清空独立电费密码输入框。
	w.settings.ElectricitySeparateAuth = true
	w.settings.ElectricityPassword = "<独立电费密码>"
	w.settingsDirty = true
	savedForm := w.state.SettingsForm
	savedForm.ElectricityProvider = model.ElectricityProviderQydkcz
	savedForm.ElectricitySeparateAuth = true
	w.handler.OnSaveSettings = func(desktop.SettingsResult) (string, desktop.SettingsForm, bool) {
		return "已保存", savedForm, true
	}
	ttSave := myui.NewTester(w.view, 1180, 760)
	if err := ttSave.Click("保存"); err != nil {
		t.Fatal(err)
	}
	if w.settings.ElectricityPassword != "" {
		t.Fatalf("保存成功后不得继续回显独立电费密码: %q", w.settings.ElectricityPassword)
	}
}

func TestQydkczElectricityAndHomePagesRender(t *testing.T) {
	newQydkczWindow := func(page int, hasReport bool) *mainWindow {
		w := testMainWindow(page)
		w.state.SettingsForm.ElectricityProvider = model.ElectricityProviderQydkcz
		w.setSettingsForm(w.state.SettingsForm)
		w.state.HasReport = hasReport
		if hasReport {
			w.state.Report = model.ElectricityReport{
				Status: model.ElectricityStatus{
					Provider:    model.ElectricityProviderQydkcz,
					Balance:     42.5,
					Unit:        "度",
					MeterStatus: "正常",
					CollectedAt: "2026-12-22T14:30:00+08:00",
				},
				Usage: nil,
			}
		} else {
			w.state.Report = model.ElectricityReport{}
		}
		return w
	}

	// 1. 7–10 栋电费页（有报告）：仅剩余电量/状态/查询时间 + 说明卡，不含延迟、统计至、图表与用量项。
	wElec := newQydkczWindow(mainPageElectricity, true)
	ttElec := myui.NewTester(wElec.view, 1180, 760)
	for _, want := range []string{"电费摘要", "7–10 栋", "剩余电量", "42.50", "电表状态", "正常", "查询于 2026-12-22 14:30", "7–10 栋电表说明"} {
		if !ttElec.HasText(want) {
			t.Fatalf("7–10 栋电费页缺少 %q；当前文本：%q", want, ttElec.Texts())
		}
	}
	for _, forbid := range []string{"约有 1 天延迟", "用量统计至", "今日已用", "本月用量", "近 7 日均量", "预计可用", "每日用电趋势", "每日明细", "本月合计"} {
		if ttElec.HasText(forbid) {
			t.Fatalf("7–10 栋电费页不应包含 %q；当前文本：%q", forbid, ttElec.Texts())
		}
	}

	// 2. 7–10 栋电费页（无报告 + 深色窄窗）：不 panic 且不含延迟与图表。
	wEmpty := newQydkczWindow(mainPageElectricity, false)
	ttEmpty := myui.NewTester(wEmpty.view, 960, 640)
	ttEmpty.SetDark(true)
	if !ttEmpty.HasText("7–10 栋电表说明") || ttEmpty.HasText("约有 1 天延迟") || ttEmpty.HasText("每日用电趋势") || ttEmpty.Image() == nil {
		t.Fatalf("7–10 栋空态电费页渲染异常：%q", ttEmpty.Texts())
	}

	// 3. 7–10 栋首页摘要卡：只显示剩余电量、状态与查询于，不显示可用天数与 1 天延迟。
	wHome := newQydkczWindow(mainPageHome, true)
	ttHome := myui.NewTester(wHome.view, 1180, 760)
	for _, want := range []string{"42.50", "7–10 栋", "正常", "查询于 2026-12-22 14:30"} {
		if !ttHome.HasText(want) {
			t.Fatalf("7–10 栋首页缺少 %q；当前文本：%q", want, ttHome.Texts())
		}
	}
	for _, forbid := range []string{"约有 1 天延迟", "数据截至", "预计可用", "近 7 日均"} {
		if ttHome.HasText(forbid) {
			t.Fatalf("7–10 栋首页不应包含 %q；当前文本：%q", forbid, ttHome.Texts())
		}
	}

	// 4. 配置仍为 wanxiao 但当前报告 Usage==nil：电费页与首页均安全降级不 panic。
	for _, page := range []int{mainPageHome, mainPageElectricity} {
		wNilUsage := testMainWindow(page)
		wNilUsage.state.Report.Usage = nil
		ttNil := myui.NewTester(wNilUsage.view, 960, 640)
		if ttNil.HasText("约有 1 天延迟") || ttNil.Image() == nil {
			t.Fatalf("Usage==nil 降级渲染异常 (page=%d): %q", page, ttNil.Texts())
		}
	}
}
