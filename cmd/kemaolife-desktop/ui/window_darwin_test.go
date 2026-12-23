//go:build darwin

package ui

import (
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

func TestHomeEmptyAndCached(t *testing.T) {
	empty := testMainWindow(mainPageHome)
	empty.state.HasToday = false
	empty.state.HasReport = false
	empty.state.Today = model.DaySchedule{}
	empty.state.Campus = model.CampusStatus{}
	ttEmpty := myui.NewTester(empty.view, 1180, 760)
	for _, want := range []string{"首页", "暂无今日课表", "刷新全部", "电费", "校园网"} {
		if !ttEmpty.HasText(want) {
			t.Errorf("首页空态缺少 %q；当前文本：%q", want, ttEmpty.Texts())
		}
	}

	cached := testMainWindow(mainPageHome)
	ttCached := myui.NewTester(cached.view, 1180, 760)
	for _, want := range []string{"首页", "示例课程", "20.00", "已在线", "08:30~10:00"} {
		if !ttCached.HasText(want) {
			t.Errorf("首页缓存态缺少 %q；当前文本：%q", want, ttCached.Texts())
		}
	}
}

func TestTimetableWeekRenderAndSwitch(t *testing.T) {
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

func TestSettingsSaveCallback(t *testing.T) {
	w := testMainWindow(mainPageSettings)
	w.settings.StudentID = "<新学号>"
	w.settings.EduPassword = "<密码>"
	w.settingsDirty = true
	var got desktop.SettingsResult
	form := w.state.SettingsForm
	form.StudentID = "<新学号>"
	w.handler.OnSaveSettings = func(res desktop.SettingsResult) (string, desktop.SettingsForm, bool) {
		got = res
		return "已保存", form, true
	}
	tt := myui.NewTester(w.view, 1180, 900)
	if err := tt.Click("保存"); err != nil {
		t.Fatal(err)
	}
	if got.StudentID != "<新学号>" || got.EduPassword != "<密码>" {
		t.Fatalf("保存回调未带上草稿：%+v", got)
	}
	if w.settings.EduPassword != "" || w.settingsDirty {
		t.Fatalf("保存成功后应清空密码并结束编辑：password=%q dirty=%v", w.settings.EduPassword, w.settingsDirty)
	}
}

func TestCampusActionButtonsByAutoMode(t *testing.T) {
	manual := testMainWindow(mainPageCampus)
	manual.state.AutoMode = false
	var actions []string
	manual.handler.OnCampusAction = func(action string) { actions = append(actions, action) }
	ttManual := myui.NewTester(manual.view, 1180, 760)
	for _, want := range []string{"登录校园网", "下线", "重登", "立即探测", "手动模式"} {
		if !ttManual.HasText(want) {
			t.Fatalf("手动模式缺少 %q；当前文本：%q", want, ttManual.Texts())
		}
	}
	if err := ttManual.Click("登录校园网"); err != nil {
		t.Fatal(err)
	}
	if len(actions) != 1 || actions[0] != "login" {
		t.Fatalf("手动模式登录回调 = %v", actions)
	}

	auto := testMainWindow(mainPageCampus)
	auto.state.AutoMode = true
	ttAuto := myui.NewTester(auto.view, 1180, 760)
	if ttAuto.HasText("登录校园网") || ttAuto.HasText("下线") {
		t.Fatalf("自动模式不应展示手动登录/下线；当前文本：%q", ttAuto.Texts())
	}
	if !ttAuto.HasText("重登") || !ttAuto.HasText("自动模式") {
		t.Fatalf("自动模式应保留重登与模式标记；当前文本：%q", ttAuto.Texts())
	}
}

func TestAllPagesRender(t *testing.T) {
	pages := []int{mainPageHome, mainPageTimetable, mainPageAcademic, mainPageLibrary, mainPageElectricity, mainPageCampus, mainPageSettings, mainPageAbout}
	for _, page := range pages {
		w := testMainWindow(page)
		tt := myui.NewTester(w.view, 1180, 760)
		if !tt.HasText("科贸生活") || tt.Image() == nil {
			t.Fatalf("page=%d 渲染失败：%q", page, tt.Texts())
		}
		for _, nav := range []string{"首页", "课表", "教务", "图书馆", "电费", "校园网", "设置", "关于"} {
			if !tt.HasText(nav) {
				t.Fatalf("page=%d 导航缺少 %q；当前文本：%q", page, nav, tt.Texts())
			}
		}
	}
}

func TestQydkczElectricityHidesUsage(t *testing.T) {
	w := testMainWindow(mainPageElectricity)
	w.state.SettingsForm.ElectricityProvider = model.ElectricityProviderQydkcz
	w.setSettingsForm(w.state.SettingsForm)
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
	tt := myui.NewTester(w.view, 1180, 760)
	for _, want := range []string{"电费摘要", "7–10 栋", "剩余电量", "42.50", "电表状态", "正常"} {
		if !tt.HasText(want) {
			t.Fatalf("7–10 栋电费页缺少 %q；当前文本：%q", want, tt.Texts())
		}
	}
	if tt.HasText("每日用电趋势") || tt.HasText("约有 1 天延迟") {
		t.Fatalf("7–10 栋电费页不应包含用量图表；当前文本：%q", tt.Texts())
	}
}
