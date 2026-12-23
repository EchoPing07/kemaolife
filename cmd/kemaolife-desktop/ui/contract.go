package ui

import (
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/desktop"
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
