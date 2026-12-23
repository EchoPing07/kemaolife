//go:build darwin

package ui

import (
	"fmt"
	"strings"
	"sync"

	"github.com/EchoPing07/kemaolife/internal/desktop"
	"github.com/egoist/mygo"
	myui "github.com/egoist/mygo/ui"
)

var pageNames = []string{"首页", "课表", "教务", "图书馆", "电费", "校园网", "设置", "关于"}

type mainWindow struct {
	native  *mygo.Window
	state   MainWindowState
	handler MainWindowHandler
	page    int
}

var (
	mainMu       sync.RWMutex
	mainWnd      *mainWindow
	mainQuitting bool
)

// ApplyThemeMode 将设置中的外观主题同步到 MyGo 全局主题源。
func ApplyThemeMode(mode string) {
	switch desktop.NormalizeThemeMode(mode) {
	case desktop.ThemeLight:
		mygo.Theme.SetSource(mygo.ThemeLight)
	case desktop.ThemeDark:
		mygo.Theme.SetSource(mygo.ThemeDark)
	default:
		mygo.Theme.SetSource(mygo.ThemeSystem)
	}
}

// OpenMainWindow 创建或唤起唯一主窗口。owner / icon 在 darwin 上不用。
func OpenMainWindow(owner, icon uintptr, state MainWindowState, h MainWindowHandler) (err error) {
	_ = owner
	_ = icon
	defer func() {
		if r := recover(); r != nil {
			err = fmt.Errorf("创建主窗口失败: %v", r)
		}
	}()
	if h.OnOpenURL == nil {
		h.OnOpenURL = OpenExternalURL
	}

	mainMu.Lock()
	if w := mainWnd; w != nil && w.native != nil {
		w.handler = h
		w.state = cloneMainState(state)
		w.page = mainPageHome
		native := w.native
		mainMu.Unlock()
		native.Update(func() {})
		native.Show()
		native.Focus()
		return nil
	}
	mainMu.Unlock()

	w := &mainWindow{state: cloneMainState(state), handler: h, page: mainPageHome}
	native := mygo.NewWindow(mygo.WindowOptions{
		Title:          "科贸生活",
		Width:          980,
		Height:         680,
		MinWidth:       720,
		MinHeight:      480,
		UseContentSize: true,
		Content:        myui.View(w.view),
	})
	w.native = native
	_ = native.SetIcon(iconPNG)
	native.OnClose(func(e *mygo.CloseEvent) {
		mainMu.RLock()
		quitting := mainQuitting
		mainMu.RUnlock()
		if !quitting {
			e.PreventDefault()
			native.Hide()
		}
	})
	mainMu.Lock()
	mainWnd = w
	mainMu.Unlock()
	native.Show()
	native.Focus()
	return nil
}

// OpenMainPage 切换主窗口页面并显示窗口。
func OpenMainPage(page int) {
	mainMu.Lock()
	w := mainWnd
	mainMu.Unlock()
	if w == nil || w.native == nil {
		return
	}
	w.native.Update(func() {
		if page >= 0 && page < len(pageNames) {
			w.page = page
		}
	})
	w.native.Show()
	w.native.Focus()
}

// ShowMainWindow 显示已创建的主窗口。
func ShowMainWindow() {
	mainMu.Lock()
	w := mainWnd
	mainMu.Unlock()
	if w != nil && w.native != nil {
		w.native.Show()
		w.native.Focus()
	}
}

// UpdateMainWindow 原子替换展示快照。
func UpdateMainWindow(state MainWindowState) {
	mainMu.Lock()
	w := mainWnd
	mainMu.Unlock()
	if w == nil || w.native == nil {
		return
	}
	w.native.Update(func() {
		w.state = cloneMainState(state)
	})
}

func (w *mainWindow) view(c *myui.Context) {
	theme := c.Theme()
	myui.Column(c).Fill().Padding(24).Gap(10).Children(func() {
		myui.Text(c, "科贸生活").FontSize(22).TextColor(theme.Text)
		myui.Text(c, "macOS 桌面壳占位界面，页面绘制由 UI 实现替换。").FontSize(13).TextColor(theme.TextMuted)
		myui.Text(c, "页面").FontSize(15).TextColor(theme.Text)
		for i, name := range pageNames {
			label := name
			if i == w.page {
				label = "▸ " + name
			}
			myui.Text(c, label).FontSize(14).TextColor(theme.Text)
		}
		myui.Text(c, "状态").FontSize(15).TextColor(theme.Text)
		for _, line := range stubStateLines(w.state) {
			myui.Text(c, line).FontSize(13).TextColor(theme.TextMuted)
		}
	})
}

func stubStateLines(s MainWindowState) []string {
	campus := string(s.Campus.State)
	if campus == "" {
		campus = "尚未探测"
	}
	power := "尚未查询"
	if s.HasReport {
		power = "已有电费报告"
	}
	today := s.TodayDate
	if today == "" {
		today = "—"
	}
	student := "未填写学号"
	if strings.TrimSpace(s.SettingsForm.StudentID) != "" {
		student = "已填写学号"
	}
	lines := []string{
		"版本：" + mainTextOr(s.Version, "开发版"),
		"今天：" + today,
		"校园网：" + campus,
		"电费：" + power,
		"账号：" + student,
	}
	if s.TimetableError != "" {
		lines = append(lines, "课表："+s.TimetableError)
	}
	if s.ElectricityError != "" {
		lines = append(lines, "电费错误："+s.ElectricityError)
	}
	if s.CampusError != "" {
		lines = append(lines, "校园网错误："+s.CampusError)
	}
	return lines
}

func mainTextOr(v, fallback string) string {
	if strings.TrimSpace(v) == "" {
		return fallback
	}
	return v
}
