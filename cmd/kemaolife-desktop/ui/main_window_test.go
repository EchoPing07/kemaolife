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
				Usage:  model.ElectricityUsage{YearMonth: "2026-11", MonthUse: 12.5, DataUntil: "2026-11-17", Days: []model.DayUsage{{Date: "2026-11-17", Use: 1.5}}},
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
	if w.settings.EduPassword != "" || w.settings.CampusPassword != "" {
		t.Fatal("保存成功后不得继续回显密码")
	}
	if w.settings.PollSeconds != "600" || w.settingsDirty {
		t.Fatalf("未回显实际生效值：poll=%q dirty=%v", w.settings.PollSeconds, w.settingsDirty)
	}
}

func TestCloneMainStateDoesNotAliasSlices(t *testing.T) {
	avg, days, score := 2.5, 4, 88.0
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
		Report: model.ElectricityReport{Status: model.ElectricityStatus{
			DailyAvg: &avg, EstimatedDays: &days,
		}, Usage: model.ElectricityUsage{Days: []model.DayUsage{{Use: 1}}}},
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
	s.Report.Usage.Days[0].Use = 99
	avg, days, score = 0, 0, 0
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
		clone.Report.Usage.Days[0].Use != 1 || *clone.Report.Status.DailyAvg != 2.5 ||
		*clone.Report.Status.EstimatedDays != 4 {
		t.Fatal("MainWindowState 必须持有 DTO 切片与可选值的副本")
	}
}

func TestDarkThemePagesRender(t *testing.T) {
	for _, page := range []int{mainPageHome, mainPageTimetable, mainPageAcademic, mainPageElectricity, mainPageCampus, mainPageSettings, mainPageAbout} {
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
	for _, page := range []int{mainPageHome, mainPageTimetable, mainPageAcademic, mainPageElectricity, mainPageCampus, mainPageSettings, mainPageAbout} {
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
	pages := []int{mainPageHome, mainPageTimetable, mainPageAcademic, mainPageElectricity, mainPageCampus, mainPageSettings, mainPageAbout}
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

func TestSidebarSevenPagesAndHomeUnchanged(t *testing.T) {
	w := testMainWindow(mainPageHome)
	w.state.HasGrades = true
	w.state.GradesSyncedAt = "2026-12-10 10:00"
	w.state.GradesReport = sampleGradeReport()

	tt := myui.NewTester(w.view, 1180, 760)
	for _, nav := range []string{"首页", "课表", "教务", "电费", "校园网", "设置", "关于"} {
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
