//go:build windows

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

// MainWindowState 是主窗口的完整只读快照。UI 只消费 DTO，不查询业务接口。
type MainWindowState struct {
	AccountEpoch uint64

	TodayDate string
	Today     model.DaySchedule
	HasToday  bool

	Week              int
	LastWeek          int
	Days              []model.DaySchedule
	TimetableSyncedAt string
	TimetableOffline  bool
	TimetableLoading  bool
	TimetableError    string

	GradesReport   model.GradeReport
	HasGrades      bool
	GradesSyncedAt string
	GradesLoading  bool
	GradesError    string

	ClassroomMeta             model.ClassroomMeta
	HasClassroomMeta          bool
	ClassroomMetaLoading      bool
	ClassroomBuildingsCampus  string
	ClassroomBuildings        []model.ClassroomOption
	ClassroomBuildingsLoading bool
	ClassroomDefaults         desktop.ClassroomDefaults
	ClassroomSavedCampusID    string
	ClassroomSavedBuildingID  string
	ClassroomReport           model.ClassroomReport
	HasClassroomReport        bool
	ClassroomQueryLoading     bool
	ClassroomError            string

	TenSkillsReport   model.TenSkillsReport
	HasTenSkills      bool
	TenSkillsSyncedAt string
	TenSkillsLoading  bool
	TenSkillsError    string

	LibraryAccountEpoch  uint64
	LibraryConfigured    bool
	LibraryBranches      []model.LibraryBranchOption
	LibraryHotKeywords   []model.LibraryHotKeyword
	LibraryHotLoading    bool
	LibrarySearchResult  model.LibrarySearchResult
	HasLibrarySearch     bool
	LibrarySearchLoading bool
	LibrarySearchError   string
	LibraryDetailRefcode string
	LibraryDetail        model.LibraryBookDetail
	HasLibraryDetail     bool
	LibraryDetailLoading bool
	LibraryDetailError   string
	LibraryLoansReport   model.LibraryLoansReport
	HasLibraryLoans      bool
	LibraryShelvesReport model.LibraryShelvesReport
	HasLibraryShelves    bool
	LibrarySyncedAt      string
	LibrarySyncLoading   bool
	LibrarySyncError     string
	LibraryActionLoading bool
	LibraryActionMessage string
	LibraryActionError   string
	LibraryProbeLoading  bool
	LibraryProbeOK       bool
	LibraryProbeHint     string
	LibraryCoverVersion  uint64

	Report             model.ElectricityReport
	HasReport          bool
	ElectricityLoading bool
	ElectricityError   string

	Campus            model.CampusStatus
	CampusLoading     bool
	CampusError       string
	CampusAutoSkipped bool
	AutoMode          bool
	Version           string
	SettingsForm      desktop.SettingsForm
	SettingsHint      string
	UpdateChecking    bool
	UpdateHint        string
	Refreshing        bool
}

// LibrarySearchRequest 是「找书」页签回传给控制器的检索参数。
type LibrarySearchRequest struct {
	Keyword       string
	Field         string
	AvailableOnly bool
	BranchID      string
	Page          int
}

// MainWindowHandler 是 main 注入的命令出口。网络动作由控制器在后台执行。
type MainWindowHandler struct {
	OnRefreshAll              func()
	OnTimetableWeek           func(int)
	OnTimetableRefresh        func()
	OnGradesEnter             func(term string, onlyFailed bool)
	OnGradesRefresh           func(term string, onlyFailed bool)
	OnGradesFilter            func(term string, onlyFailed bool)
	OnClassroomEnter          func()
	OnClassroomRefreshMeta    func(campusID string)
	OnClassroomCampusChange   func(campusID string)
	OnClassroomBuildingChange func(campusID, buildingID string)
	OnClassroomQuery          func(model.ClassroomQuery)
	OnTenSkillsEnter          func(module, kind string)
	OnTenSkillsRefresh        func(module, kind string)
	OnTenSkillsFilter         func(module, kind string)
	OnLibraryEnter            func()
	OnLibrarySearch           func(LibrarySearchRequest)
	OnLibraryDetail           func(refcode, isbn string)
	OnLibraryAccountTabEnter  func()
	OnLibraryRefresh          func()
	OnLibraryRenew            func(renewRefcode string)
	OnLibraryCreateShelf      func(name, remark string)
	OnLibraryUpdateShelf      func(shelfID, name, remark string)
	OnLibraryDeleteShelf      func(shelfID string)
	OnLibraryAddShelfBook     func(shelfID, bookRefcode string)
	OnLibraryRemoveShelfBook  func(shelfID, itemID string)
	OnLibraryClearActionMsg   func()
	OnLibraryProbe            func(user, password string)
	LookupLibraryCover        func(isbn string) (*myui.Bitmap, bool)
	OnElectricityMonth        func(string)
	OnElectricityPoll         func()
	OnCampusAction            func(string)
	// 返回值依次是页内提示、保存后的生效表单和是否已落盘。
	OnSaveSettings func(desktop.SettingsResult) (string, desktop.SettingsForm, bool)
	OnCheckUpdate  func()
	OnOpenURL      func(string)
}

const (
	mainPageHome = iota
	mainPageTimetable
	mainPageAcademic
	mainPageLibrary
	mainPageElectricity
	mainPageCampus
	mainPageSettings
	mainPageAbout
)

const (
	MainPageHome     = mainPageHome
	MainPageAcademic = mainPageAcademic
	MainPageLibrary  = mainPageLibrary
	MainPageSettings = mainPageSettings
	MainPageAbout    = mainPageAbout
)

const (
	academicSubOverview = iota
	academicSubGrades
	academicSubClassroom
	academicSubTenSkills
)

const (
	sidebarWidthExpanded float32 = 212
	sidebarWidthCompact  float32 = 56
	titleBarDefaultH     float32 = 48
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
	mainMu           sync.RWMutex
	mainWnd          *mainWindow
	mainQuitting     bool
	titleBarIconOnce sync.Once
	titleBarIconImg  myui.ImageSource
)

func appTitleBarIcon() myui.ImageSource {
	titleBarIconOnce.Do(func() {
		if img, err := myui.DecodeImage(iconPNG); err == nil {
			titleBarIconImg = img
		}
	})
	return titleBarIconImg
}

// OpenMainWindow 创建或唤起唯一主窗口。owner 与 icon 仍由旧托盘装配传入。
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
		TitleBarStyle:   mygo.TitleBarHidden,
		TitleBarHeight:  int(titleBarDefaultH),
		Vibrancy:        mygo.VibrancyMica,
		BackgroundColor: "light-dark(#f3f3f3, #202020)",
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

	root := myui.Column(c).Fill()
	if !c.Vibrancy() {
		root.Background(p.shell)
	}
	root.Children(func() {
		// Win11 透明标题栏：最左放置导航折叠按钮（不拦截拖拽），右侧整段承载 DragWindow。
		myui.Row(c).Height(titleHeight).Padding(0, bar.Right+12, 0, 12).AlignItems(myui.Center).Gap(6).Children(func() {
			toggleTip := "折叠导航栏"
			if w.sidebarCompact {
				toggleTip = "展开导航栏"
			}
			if fluentIconButton(c, "sidebar-toggle", mainIcons.menu, toggleTip, true).Clicked() {
				w.sidebarCompact = !w.sidebarCompact
			}
			myui.Row(c).Grow(1).FillHeight().AlignItems(myui.Center).Gap(8).DragWindow().Children(func() {
				titleColor := c.Theme().Text
				if !c.WindowActive() {
					titleColor = c.Theme().TextMuted
				}
				if img := appTitleBarIcon(); img != nil {
					el := myui.Image(c, img).Size(18, 18)
					if !c.WindowActive() {
						el.Opacity(0.65)
					}
				} else {
					iconColor := tAccent(c)
					if !c.WindowActive() {
						iconColor = c.Theme().TextMuted
					}
					myui.Icon(c, mainIcons.app).FontSize(16).TextColor(iconColor)
				}
				myui.Text(c, "科贸生活").FontSize(12).FontWeight(500).TextColor(titleColor)
			})
		})

		myui.Row(c).Grow(1).Height(0).AlignItems(myui.Stretch).Children(func() {
			w.paintSidebar(c)
			// 整窗通铺纯净 Mica 淡色调，内容区不加多余灰底套娃，白/深灰卡片直接浮在 Mica 上。
			myui.Column(c).Grow(1).MinWidth(0).FillHeight().Clip().Children(func() {
				pageKey := w.page * 10
				if w.page == mainPageAcademic {
					pageKey += w.academicSubPage
				}
				myui.Column(c.Key(pageKey)).Fill().Transition(myui.ElementTransition{
					Duration: 160 * time.Millisecond,
					Enter:    &myui.Motion{Y: 8, Opacity: 0},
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

func (w *mainWindow) paintSidebar(c *myui.Context) {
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
	myui.Column(c).Width(w.sidebarWidth()).Shrink(0).FillHeight().Padding(4, padX, 14, padX).Gap(3).Children(func() {
		for _, item := range primaryNav {
			w.paintNavButton(c, item, p)
		}
		myui.Spacer(c)
		myui.Box(c).Height(1).Background(p.hairline).Margin(6, 6)
		for _, item := range footerNav {
			w.paintNavButton(c, item, p)
		}
	})
}

func (w *mainWindow) paintNavButton(c *myui.Context, item navItem, p mainColors) {
	t := c.Theme()
	active := w.page == item.page
	button := myui.ButtonBase(c.Key(item.name)).Height(38).Radius(4).
		AlignItems(myui.Center).Label(item.name)
	if w.sidebarCompact {
		button.Padding(0, 6, 0, 2).Gap(4).Justify(myui.Center).Tooltip(item.name)
	} else {
		button.Padding(0, 12, 0, 4).Gap(10).Justify(myui.Start)
	}

	indicatorColor := myui.Transparent
	iconColor := t.TextMuted
	textColor := t.Text
	if active {
		indicatorColor = t.Accent
		iconColor = t.Text
		if !c.WindowActive() {
			indicatorColor = t.TextMuted
			iconColor = t.TextMuted
		}
	} else if button.Hovered() {
		iconColor = t.Text
	}

	button.Children(func() {
		// Win11 NavigationView 标志性的 3px 圆角选中指示条，切页时纵向滑移。
		ind := myui.Box(c).Width(3).Height(16).Radius(2).Background(indicatorColor).Shrink(0)
		if active {
			ind.Transition(myui.ElementTransition{
				Match:    "nav-indicator",
				Duration: 180 * time.Millisecond,
			})
		}
		myui.Icon(c, item.icon).FontSize(16).TextColor(iconColor).Shrink(0)
		if !w.sidebarCompact {
			label := myui.Text(c, item.name).FontSize(14).TextColor(textColor).SingleLine()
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
