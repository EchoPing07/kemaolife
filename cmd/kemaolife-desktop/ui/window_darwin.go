//go:build darwin

package ui

import (
	"fmt"
	"strings"
	"sync"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/desktop"
	"github.com/egoist/mygo"
	myui "github.com/egoist/mygo/ui"
)

const (
	academicSubOverview = iota
	academicSubGrades
	academicSubClassroom
	academicSubTenSkills
)

const (
	sidebarWidthExpanded float32 = 220
	sidebarWidthCompact  float32 = 64
	titleBarDefaultH     float32 = 52
)

type mainWindow struct {
	native  *mygo.Window
	state   MainWindowState
	handler MainWindowHandler
	page    int

	sidebarCompact   bool
	month            string
	monthDirty       bool
	settings         desktop.SettingsResult
	settingsBase     desktop.SettingsForm
	settingsDirty    bool
	settingsHint     string
	timetableScroll  myui.ScrollState
	electricityChart int
	electricityHover int
	courseDialogOpen bool
	courseDialogDay  model.DaySchedule
	courseDialogItem model.Entry

	academicSubPage int
	gradeTerm       string
	gradeOnlyFailed bool
	gradeScroll     myui.ScrollState
	gradeDialogOpen bool
	gradeDialogItem model.GradeItem

	classroomAccountEpoch     uint64
	classroomInitialized      bool
	classroomCampusInit       bool
	classroomBuildingRestored bool
	classroomCampusID         string
	classroomBuildingID       string
	classroomModeIdx          int
	classroomWeek             int
	classroomWeekday          int
	classroomDate             string
	classroomSlots            map[string]bool
	classroomKeyword          string
	classroomScroll           myui.ScrollState

	tenSkillsModule     string
	tenSkillsKind       string
	tenSkillsKindIdx    int
	tenSkillsScroll     myui.ScrollState
	tenSkillsDialogOpen bool
	tenSkillsDialogItem model.TenSkillsItem

	libraryAccountEpoch     uint64
	libraryTabIdx           int
	librarySearchKeyword    string
	librarySearchField      string
	librarySearchAvailOnly  bool
	librarySearchBranchID   string
	librarySearchScroll     myui.ScrollState
	libraryLoansSubIdx      int
	libraryHistoryKeyword   string
	libraryLoansScroll      myui.ScrollState
	librarySelectedShelfID  string
	libraryShelfListScroll  myui.ScrollState
	libraryShelfBooksScroll myui.ScrollState
	libraryDetailOpen       bool
	libraryDetailTitle      string
	libraryDetailISBN       string
	libraryDetailShelfID    string
	libraryDetailScroll     myui.ScrollState
	libraryShelfDialogOpen  bool
	libraryShelfEditID      string
	libraryShelfNameInput   string
	libraryShelfRemarkInput string
	libraryShelfFormErr     string
	libraryConfirmOpen      bool
	libraryConfirmTitle     string
	libraryConfirmBody      string
	libraryConfirmBtnLabel  string
	libraryConfirmAction    func()
}

var (
	mainMu       sync.RWMutex
	mainWnd      *mainWindow
	mainQuitting bool
)

// WhenReady 把窗口操作调度到框架完成初始化之后。
func WhenReady(fn func()) { mygo.App.WhenReady(fn) }

// Run 在主线程进入桌面消息循环。
func Run(ready func()) error {
	mygo.App.SetName("科贸生活")
	if ready != nil {
		mygo.App.WhenReady(ready)
	}
	return mygo.App.Run()
}

// Quit 允许主窗口真正关闭，并结束整个应用。
func Quit() {
	mainMu.Lock()
	mainQuitting = true
	mainMu.Unlock()
	mygo.App.Quit()
}

// OpenMainWindow 创建或唤起唯一主窗口。owner 与 icon 由进程壳传入，窗口自行嵌入图标。
func OpenMainWindow(owner, icon uintptr, state MainWindowState, h MainWindowHandler) (err error) {
	_ = owner
	_ = icon
	defer func() {
		if r := recover(); r != nil {
			err = fmt.Errorf("创建主窗口失败: %v", r)
		}
	}()

	mainMu.Lock()
	if w := mainWnd; w != nil && w.native != nil {
		w.handler = h
		w.state = cloneMainState(state)
		w.page = mainPageHome
		w.academicSubPage = academicSubOverview
		w.gradeDialogOpen = false
		w.tenSkillsDialogOpen = false
		w.closeLibraryDialogs()
		w.syncStateForView()
		mainMu.Unlock()
		w.native.Update(func() {})
		w.native.Show()
		w.native.Focus()
		return nil
	}
	mainMu.Unlock()

	w := &mainWindow{
		state: cloneMainState(state), handler: h, page: mainPageHome,
		month: mainDisplayMonth(state),
	}
	w.setSettingsForm(state.SettingsForm)
	native := mygo.NewWindow(mygo.WindowOptions{
		Title:           "科贸生活",
		Width:           1180,
		Height:          760,
		MinWidth:        960,
		MinHeight:       640,
		UseContentSize:  true,
		TitleBarStyle:   mygo.TitleBarHiddenInset,
		TitleBarHeight:  int(titleBarDefaultH),
		Vibrancy:        mygo.VibrancySidebar,
		BackgroundColor: "light-dark(#f5f5f7, #1c1c1e)",
		Content:         myui.View(w.view),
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
	return nil
}

func OpenMainPage(page int) {
	mainMu.Lock()
	w := mainWnd
	mainMu.Unlock()
	if w == nil || w.native == nil {
		return
	}
	w.native.Update(func() {
		w.page = page
		if page == mainPageAcademic {
			w.academicSubPage = academicSubOverview
		}
		w.courseDialogOpen = false
		w.gradeDialogOpen = false
		w.tenSkillsDialogOpen = false
		w.closeLibraryDialogs()
		if page == mainPageLibrary {
			w.onEnterLibraryPage()
		}
	})
	w.native.Show()
	w.native.Focus()
}

func ShowMainWindow() {
	mainMu.Lock()
	w := mainWnd
	mainMu.Unlock()
	if w != nil && w.native != nil {
		w.native.Show()
		w.native.Focus()
	}
}

// UpdateMainWindow 原子替换展示快照。编辑中的设置表单不被后台状态覆盖。
func UpdateMainWindow(state MainWindowState) {
	mainMu.Lock()
	w := mainWnd
	mainMu.Unlock()
	if w == nil || w.native == nil {
		return
	}
	w.native.Update(func() {
		if w.state.Week != state.Week {
			w.timetableScroll.Y = 0
		}
		if w.state.GradesReport.Term != state.GradesReport.Term ||
			w.state.GradesReport.OnlyFailed != state.GradesReport.OnlyFailed {
			w.gradeScroll.Y = 0
		}
		if w.state.TenSkillsReport.ModuleFilter != state.TenSkillsReport.ModuleFilter ||
			w.state.TenSkillsReport.KindFilter != state.TenSkillsReport.KindFilter {
			w.tenSkillsScroll.Y = 0
		}
		w.state = cloneMainState(state)
		w.syncStateForView()
	})
}

func (w *mainWindow) syncStateForView() {
	month := mainDisplayMonth(w.state)
	if w.monthDirty && w.state.HasReport && w.state.Report.Usage != nil &&
		strings.TrimSpace(w.state.Report.Usage.YearMonth) == strings.TrimSpace(w.month) {
		w.monthDirty = false
	}
	if month != "" && !w.monthDirty {
		w.month = month
	}
	if w.state.AccountEpoch != w.classroomAccountEpoch {
		w.classroomAccountEpoch = w.state.AccountEpoch
		w.classroomInitialized = false
		w.classroomCampusInit = false
		w.classroomBuildingRestored = false
		w.classroomCampusID = ""
		w.classroomBuildingID = ""
		w.classroomKeyword = ""
		w.classroomScroll.Y = 0
		w.tenSkillsModule = ""
		w.tenSkillsKind = ""
		w.tenSkillsKindIdx = 0
		w.tenSkillsDialogOpen = false
		w.tenSkillsScroll.Y = 0
	}
	w.syncClassroomViewState()
	if !w.state.HasGrades {
		w.gradeTerm = ""
		w.gradeOnlyFailed = false
		w.gradeDialogOpen = false
	}
	if !w.state.HasTenSkills {
		w.tenSkillsModule = ""
		w.tenSkillsKind = ""
		w.tenSkillsKindIdx = 0
		w.tenSkillsDialogOpen = false
	}
	w.syncLibraryViewState()
	if !w.settingsDirty && w.state.SettingsForm != w.settingsBase {
		w.setSettingsForm(w.state.SettingsForm)
	}
}

func (w *mainWindow) openCourseDetail(day model.DaySchedule, entry model.Entry) {
	w.courseDialogDay = day
	w.courseDialogItem = entry
	w.courseDialogOpen = true
}

func (w *mainWindow) sidebarWidth() float32 {
	if w.sidebarCompact {
		return sidebarWidthCompact
	}
	return sidebarWidthExpanded
}

func (w *mainWindow) view(c *myui.Context) {
	applyMainTheme(c)
	p := mainPalette(c)
	bar := c.TitleBar()
	titleHeight := maxFloat(bar.Height, titleBarDefaultH)
	if c.Vibrancy() {
		c.Root().Background(myui.Transparent)
	}

	root := myui.Row(c).Fill().AlignItems(myui.Stretch)
	if !c.Vibrancy() {
		root.Background(p.shell)
	}
	root.Children(func() {
		w.paintSidebar(c, titleHeight, bar.Left)

		myui.Column(c).Grow(1).MinWidth(0).FillHeight().Clip().Background(p.shell).Children(func() {
			myui.Row(c).Height(titleHeight).FillWidth().Padding(0, bar.Right+16, 0, 16).
				AlignItems(myui.Center).Gap(10).DragWindow().Children(func() {
				titleColor := c.Theme().Text
				if !c.WindowActive() {
					titleColor = c.Theme().TextMuted
				}
				if img := appTitleBarIcon(); img != nil {
					el := myui.Image(c, img).Size(18, 18)
					if !c.WindowActive() {
						el.Opacity(0.65)
					}
				}
				myui.Text(c, "科贸生活").FontSize(13).FontWeight(600).TextColor(titleColor)
				myui.Spacer(c)
				toggleTip := "隐藏边栏"
				if w.sidebarCompact {
					toggleTip = "显示边栏"
				}
				if macIconButton(c, "sidebar-toggle", mainIcons.menu, toggleTip, true).Clicked() {
					w.sidebarCompact = !w.sidebarCompact
				}
			})

			pageKey := w.page * 10
			if w.page == mainPageAcademic {
				pageKey += w.academicSubPage
			}
			myui.Column(c.Key(pageKey)).Grow(1).Height(0).FillWidth().Transition(myui.ElementTransition{
				Duration: 160 * time.Millisecond,
				Enter:    &myui.Motion{Y: 6, Opacity: 0},
			}).Children(func() {
				switch w.page {
				case mainPageHome:
					w.paintHome(c)
				case mainPageTimetable:
					w.paintTimetable(c)
				case mainPageAcademic:
					w.paintAcademic(c)
				case mainPageLibrary:
					w.paintLibrary(c)
				case mainPageElectricity:
					w.paintElectricity(c)
				case mainPageCampus:
					w.paintCampus(c)
				case mainPageSettings:
					w.paintSettings(c)
				case mainPageAbout:
					w.paintAbout(c)
				}
			})
		})
	})

	w.paintCourseDialog(c)
	w.paintGradeDialog(c)
	w.paintTenSkillsDialog(c)
	w.paintLibraryDialogs(c)
}

type navItem struct {
	page int
	name string
	icon *myui.SVG
}

func (w *mainWindow) paintSidebar(c *myui.Context, titleHeight, trafficLeft float32) {
	p := mainPalette(c)
	primaryNav := []navItem{
		{mainPageHome, "首页", mainIcons.home},
		{mainPageTimetable, "课表", mainIcons.calendar},
		{mainPageAcademic, "教务", mainIcons.app},
		{mainPageLibrary, "图书馆", mainIcons.books},
		{mainPageElectricity, "电费", mainIcons.electricity},
		{mainPageCampus, "校园网", mainIcons.network},
	}
	footerNav := []navItem{
		{mainPageSettings, "设置", mainIcons.settings},
		{mainPageAbout, "关于", mainIcons.info},
	}

	padX := float32(10)
	if w.sidebarCompact {
		padX = 8
	}
	side := myui.Column(c).Width(w.sidebarWidth()).Shrink(0).FillHeight().Padding(0, padX, 12, padX).Gap(2)
	if !c.Vibrancy() {
		side.Background(p.cardSecondary)
	}
	side.Children(func() {
		myui.Row(c).Height(titleHeight).FillWidth().Padding(0, 4, 0, maxFloat(trafficLeft, 8)).
			AlignItems(myui.Center).DragWindow().Children(func() {})
		for _, item := range primaryNav {
			w.paintNavButton(c, item, p)
		}
		myui.Spacer(c)
		myui.Box(c).Height(1).Background(p.hairline).Margin(8, 6)
		for _, item := range footerNav {
			w.paintNavButton(c, item, p)
		}
	})
}

func (w *mainWindow) paintNavButton(c *myui.Context, item navItem, p mainColors) {
	t := c.Theme()
	active := w.page == item.page
	button := myui.ButtonBase(c.Key(item.name)).Height(32).Radius(8).
		AlignItems(myui.Center).Label(item.name)
	if w.sidebarCompact {
		button.Padding(0, 8).Gap(0).Justify(myui.Center).Tooltip(item.name)
	} else {
		button.Padding(0, 10).Gap(10).Justify(myui.Start)
	}

	iconColor := t.TextMuted
	textColor := t.Text
	if active {
		iconColor = t.Accent
		textColor = t.Text
		if !c.WindowActive() {
			iconColor = t.TextMuted
		}
	} else if button.Hovered() {
		iconColor = t.Text
	}

	button.Children(func() {
		myui.Icon(c, item.icon).FontSize(16).TextColor(iconColor).Shrink(0)
		if !w.sidebarCompact {
			label := myui.Text(c, item.name).FontSize(13).TextColor(textColor).SingleLine()
			if active {
				label.FontWeight(600)
			}
		}
	})

	switch {
	case button.Pressed():
		button.Background(p.navPressed)
	case active:
		button.Background(p.navActive)
	case button.Hovered():
		button.Background(p.navHover)
	}
	if button.Clicked() {
		w.page = item.page
		if item.page == mainPageAcademic {
			w.academicSubPage = academicSubOverview
		}
		w.courseDialogOpen = false
		w.gradeDialogOpen = false
		w.tenSkillsDialogOpen = false
		w.closeLibraryDialogs()
		if item.page == mainPageLibrary {
			w.onEnterLibraryPage()
		}
	}
}

func mainDisplayMonth(s MainWindowState) string {
	if s.Report.Usage != nil {
		if month := strings.TrimSpace(s.Report.Usage.YearMonth); month != "" {
			return month
		}
	}
	if len(s.TodayDate) >= 7 {
		return s.TodayDate[:7]
	}
	if !s.Today.Date.IsZero() {
		if value := s.Today.Date.String(); len(value) >= 7 {
			return value[:7]
		}
	}
	return ""
}

func maxFloat(a, b float32) float32 {
	if a > b {
		return a
	}
	return b
}
func cloneMainState(s MainWindowState) MainWindowState {
	out := s
	out.Today.Entries = append([]model.Entry(nil), s.Today.Entries...)
	out.Days = make([]model.DaySchedule, len(s.Days))
	for i, day := range s.Days {
		out.Days[i] = day
		out.Days[i].Entries = append([]model.Entry(nil), day.Entries...)
	}
	if s.GradesReport.Terms != nil {
		out.GradesReport.Terms = append([]string(nil), s.GradesReport.Terms...)
	}
	if s.GradesReport.Items != nil {
		out.GradesReport.Items = make([]model.GradeItem, len(s.GradesReport.Items))
		for i, item := range s.GradesReport.Items {
			out.GradesReport.Items[i] = item
			if item.Score != nil {
				v := *item.Score
				out.GradesReport.Items[i].Score = &v
			}
		}
	}
	if s.GradesReport.TermSummaries != nil {
		out.GradesReport.TermSummaries = append([]model.GradeTermSummary(nil), s.GradesReport.TermSummaries...)
	}
	if s.ClassroomMeta.Campuses != nil {
		out.ClassroomMeta.Campuses = append([]model.ClassroomOption(nil), s.ClassroomMeta.Campuses...)
	}
	if s.ClassroomMeta.Slots != nil {
		out.ClassroomMeta.Slots = append([]model.ClassroomOption(nil), s.ClassroomMeta.Slots...)
	}
	if s.ClassroomBuildings != nil {
		out.ClassroomBuildings = append([]model.ClassroomOption(nil), s.ClassroomBuildings...)
	}
	if s.ClassroomReport.Slots != nil {
		out.ClassroomReport.Slots = append([]model.ClassroomSlot(nil), s.ClassroomReport.Slots...)
	}
	if s.ClassroomReport.Items != nil {
		out.ClassroomReport.Items = append([]model.ClassroomItem(nil), s.ClassroomReport.Items...)
	}
	if s.TenSkillsReport.Summary.Modules != nil {
		out.TenSkillsReport.Summary.Modules = append([]model.TenSkillsModule(nil), s.TenSkillsReport.Summary.Modules...)
	}
	if s.TenSkillsReport.Warning.MissingScores != nil {
		out.TenSkillsReport.Warning.MissingScores = append([]string(nil), s.TenSkillsReport.Warning.MissingScores...)
	}
	if s.TenSkillsReport.Warning.MissingRequired != nil {
		out.TenSkillsReport.Warning.MissingRequired = append([]string(nil), s.TenSkillsReport.Warning.MissingRequired...)
	}
	if s.TenSkillsReport.Items != nil {
		out.TenSkillsReport.Items = append([]model.TenSkillsItem(nil), s.TenSkillsReport.Items...)
	}
	if s.LibraryBranches != nil {
		out.LibraryBranches = append([]model.LibraryBranchOption(nil), s.LibraryBranches...)
	}
	if s.LibraryHotKeywords != nil {
		out.LibraryHotKeywords = append([]model.LibraryHotKeyword(nil), s.LibraryHotKeywords...)
	}
	if s.LibrarySearchResult.Items != nil {
		out.LibrarySearchResult.Items = append([]model.LibraryBookSummary(nil), s.LibrarySearchResult.Items...)
	}
	if s.LibraryDetail.Holdings != nil {
		out.LibraryDetail.Holdings = append([]model.LibraryHolding(nil), s.LibraryDetail.Holdings...)
	}
	if s.LibraryLoansReport.Loans != nil {
		out.LibraryLoansReport.Loans = make([]model.LibraryLoan, len(s.LibraryLoansReport.Loans))
		for i, l := range s.LibraryLoansReport.Loans {
			out.LibraryLoansReport.Loans[i] = l
			if l.DaysRemaining != nil {
				v := *l.DaysRemaining
				out.LibraryLoansReport.Loans[i].DaysRemaining = &v
			}
		}
	}
	if s.LibraryLoansReport.History != nil {
		out.LibraryLoansReport.History = append([]model.LibraryBorrowHistoryItem(nil), s.LibraryLoansReport.History...)
	}
	if s.LibraryShelvesReport.Shelves != nil {
		out.LibraryShelvesReport.Shelves = make([]model.LibraryShelf, len(s.LibraryShelvesReport.Shelves))
		for i, sh := range s.LibraryShelvesReport.Shelves {
			out.LibraryShelvesReport.Shelves[i] = sh
			if sh.Items != nil {
				out.LibraryShelvesReport.Shelves[i].Items = append([]model.LibraryShelfItem(nil), sh.Items...)
			}
		}
	}
	if s.Report.Usage != nil {
		u := *s.Report.Usage
		u.Days = append([]model.DayUsage(nil), s.Report.Usage.Days...)
		out.Report.Usage = &u
	}
	if s.Report.Status.TodayUse != nil {
		v := *s.Report.Status.TodayUse
		out.Report.Status.TodayUse = &v
	}
	if s.Report.Status.DailyAvg != nil {
		v := *s.Report.Status.DailyAvg
		out.Report.Status.DailyAvg = &v
	}
	if s.Report.Status.EstimatedDays != nil {
		v := *s.Report.Status.EstimatedDays
		out.Report.Status.EstimatedDays = &v
	}
	return out
}
