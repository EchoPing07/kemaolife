//go:build windows

package ui

import (
	"reflect"
	"testing"

	"github.com/EchoPing07/kemaolife/internal/core/model"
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
		Report: model.ElectricityReport{Status: model.ElectricityStatus{
			DailyAvg: &avg, EstimatedDays: &days,
		}, Usage: model.ElectricityUsage{Days: []model.DayUsage{{Use: 1}}}},
	}
	clone := cloneMainState(s)
	s.Today.Entries[0].Name = "changed"
	s.Days[0].Entries[0].Name = "changed"
	s.GradesReport.Terms[0] = "changed"
	s.GradesReport.Items[0].CourseName = "changed"
	s.Report.Usage.Days[0].Use = 99
	avg, days, score = 0, 0, 0
	if clone.Today.Entries[0].Name != "A" || clone.Days[0].Entries[0].Name != "B" ||
		clone.GradesReport.Terms[0] != "2025-2026-1" || clone.GradesReport.Items[0].CourseName != "示例课程" ||
		*clone.GradesReport.Items[0].Score != 88.0 ||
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
