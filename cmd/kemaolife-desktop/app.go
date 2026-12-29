//go:build windows || darwin || linux

package main

import (
	"context"
	"errors"
	"fmt"
	"os"
	"strings"
	"sync"
	"time"

	"github.com/EchoPing07/kemaolife/cmd/kemaolife-desktop/ui"
	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/desktop"
	"github.com/EchoPing07/kemaolife/internal/platform"
	buildversion "github.com/EchoPing07/kemaolife/internal/version"
)

// 版本号取自仓库唯一来源 internal/version.Version，与 CLI 版同源（docs/contract.md §2）。
const version = buildversion.Version

var commit = "unknown"

// defaultCustomerCode 是学校代码内置默认值（学校事实，非个人隐私）。
var defaultCustomerCode = "3126"

// app 聚合常驻进程的全部运行状态。
type desktopApp struct {
	tray *ui.Tray
	tip  *ui.TipSetter
	wnd  uintptr

	settingsMu sync.RWMutex
	settings   desktop.Settings
	store      *desktop.SettingsStore
	secure     core.KVStore

	engine *desktop.Engine

	viewMu                   sync.RWMutex
	view                     ui.MainWindowState
	electricityErr           string
	campusErr                string
	timetableInFlight        bool
	timetableCancel          context.CancelFunc
	gradesSync               *desktop.GradesSyncTracker
	gradesInFlight           bool
	gradesCancel             context.CancelFunc
	gradesTerm               string
	gradesOnlyFailed         bool
	tenSkillsSync            *desktop.TenSkillsSyncTracker
	tenSkillsInFlight        bool
	tenSkillsCancel          context.CancelFunc
	tenSkillsModule          string
	tenSkillsKind            string
	classroomMetaInFlight    bool
	classroomMetaCancel      context.CancelFunc
	classroomBuildingsSeq    uint64
	classroomBuildingsCancel context.CancelFunc
	classroomQueryInFlight   bool
	classroomQueryCancel     context.CancelFunc
	librarySync              *desktop.LibrarySyncTracker
	libraryGenerations       snapshotGeneration
	libraryAccountEpoch      uint64
	librarySyncCancel        context.CancelFunc
	librarySearchSeq         uint64
	librarySearchCancel      context.CancelFunc
	libraryHotwordsLoaded    bool
	libraryHotwordsInFlight  bool
	libraryDetailSeq         uint64
	libraryDetailCancel      context.CancelFunc
	libraryActionInFlight    bool
	libraryActionCancel      context.CancelFunc
	libraryProbeSeq          uint64
	libraryProbeCancel       context.CancelFunc
	libraryCovers            *libraryCoverCache
	libraryCoverBase         string
	accountEpoch             uint64
	snapshotGenerations      snapshotGeneration
	activeJobs               map[string]bool

	stopOnce sync.Once
	stop     chan struct{}
	rootCtx  context.Context
	cancel   context.CancelFunc
}

// backgroundStartup 判断是否以 --background 自启（只认第一个参数）。
func backgroundStartup() bool {
	return len(os.Args) > 1 && os.Args[1] == "--background"
}

// currentSettings 返回当前设置的副本。
func (a *desktopApp) currentSettings() desktop.Settings {
	a.settingsMu.RLock()
	defer a.settingsMu.RUnlock()
	return a.settings
}

// applySettings 校验、落盘并生效一次设置保存（设置窗口的回调）。
func (a *desktopApp) applySettings(res desktop.SettingsResult) error {
	previous := a.currentSettings()
	next, err := desktop.ParseSettingsResult(res, previous)
	if err != nil {
		return err
	}

	if _, err := a.store.Save(next); err != nil {
		return err
	}

	// 落盘成功即生效：内存配置先更新，自启写注册表失败也不能让
	// 内存与磁盘不一致（否则下一轮轮询仍用旧配置，界面却显示新值）。
	a.settingsMu.Lock()
	a.settings = next
	a.settingsMu.Unlock()
	ui.ApplyThemeMode(next.ThemeMode)

	a.handleEduAccountChange(previous, next)
	a.handleElectricitySettingsChange(previous, next)
	a.handleLibraryAccountChange(previous, next)
	a.refreshTrayTip()
	// 模式切换会改变按钮组，立即重建一次菜单状态。
	ui.PostTrigger(a.wnd, ui.WM_QUERY_DONE)

	// 自启开关立刻写注册表；失败要明确告知，不能「提示已保存但实际没生效」。
	if err := platform.SetAutoStart(next.AutoStart); err != nil {
		return fmt.Errorf("配置已保存，但写入开机自启失败：%w", err)
	}
	if desktop.SettingsWereClamped(res, next) {
		return desktop.ErrSettingsClamped
	}
	return nil
}

// handleEduAccountChange 在学号或教务密码变更时清理旧会话与旧账号缓存。
func (a *desktopApp) handleEduAccountChange(previous, next desktop.Settings) {
	if strings.TrimSpace(previous.StudentID) != strings.TrimSpace(next.StudentID) {
		// 先推进代次再取消与删除：即使旧同步已收到响应，也不能写回新账号快照。
		a.snapshotGenerations.next()
		a.viewMu.Lock()
		a.accountEpoch++
		epoch := a.accountEpoch
		ttCancel := a.timetableCancel
		a.timetableCancel = nil
		a.timetableInFlight = false
		grCancel := a.gradesCancel
		a.gradesCancel = nil
		a.gradesInFlight = false
		a.gradesTerm = ""
		a.gradesOnlyFailed = false
		tsCancel := a.tenSkillsCancel
		a.tenSkillsCancel = nil
		a.tenSkillsInFlight = false
		a.tenSkillsModule = ""
		a.tenSkillsKind = ""
		cmCancel := a.classroomMetaCancel
		a.classroomMetaCancel = nil
		a.classroomMetaInFlight = false
		cbCancel := a.classroomBuildingsCancel
		a.classroomBuildingsCancel = nil
		a.classroomBuildingsSeq++
		cqCancel := a.classroomQueryCancel
		a.classroomQueryCancel = nil
		a.classroomQueryInFlight = false
		prevLib := a.view
		a.view = ui.MainWindowState{
			AccountEpoch:         epoch,
			TimetableError:       "教务账号已更改，请重新同步课表",
			LibraryAccountEpoch:  prevLib.LibraryAccountEpoch,
			LibraryConfigured:    prevLib.LibraryConfigured,
			LibraryBranches:      prevLib.LibraryBranches,
			LibraryHotKeywords:   prevLib.LibraryHotKeywords,
			LibraryHotLoading:    prevLib.LibraryHotLoading,
			LibrarySearchResult:  prevLib.LibrarySearchResult,
			HasLibrarySearch:     prevLib.HasLibrarySearch,
			LibrarySearchLoading: prevLib.LibrarySearchLoading,
			LibrarySearchError:   prevLib.LibrarySearchError,
			LibraryDetailRefcode: prevLib.LibraryDetailRefcode,
			LibraryDetail:        prevLib.LibraryDetail,
			HasLibraryDetail:     prevLib.HasLibraryDetail,
			LibraryDetailLoading: prevLib.LibraryDetailLoading,
			LibraryDetailError:   prevLib.LibraryDetailError,
			LibraryLoansReport:   prevLib.LibraryLoansReport,
			HasLibraryLoans:      prevLib.HasLibraryLoans,
			LibraryShelvesReport: prevLib.LibraryShelvesReport,
			HasLibraryShelves:    prevLib.HasLibraryShelves,
			LibrarySyncedAt:      prevLib.LibrarySyncedAt,
			LibrarySyncLoading:   prevLib.LibrarySyncLoading,
			LibrarySyncError:     prevLib.LibrarySyncError,
			LibraryActionLoading: prevLib.LibraryActionLoading,
			LibraryActionMessage: prevLib.LibraryActionMessage,
			LibraryActionError:   prevLib.LibraryActionError,
			LibraryProbeLoading:  prevLib.LibraryProbeLoading,
			LibraryProbeOK:       prevLib.LibraryProbeOK,
			LibraryProbeHint:     prevLib.LibraryProbeHint,
			LibraryCoverVersion:  prevLib.LibraryCoverVersion,
		}
		a.viewMu.Unlock()
		for _, fn := range []context.CancelFunc{ttCancel, grCancel, tsCancel, cmCancel, cbCancel, cqCancel} {
			if fn != nil {
				fn()
			}
		}
		desktop.ClearEduAccountData(a.secure, true, false, a.ensureGradesSync(), a.ensureTenSkillsSync())
		return
	}
	if previous.EduPassword != next.EduPassword {
		desktop.ClearEduAccountData(a.secure, false, true, a.ensureGradesSync(), a.ensureTenSkillsSync())
	}
}

// handleElectricitySettingsChange 在电费楼栋、继承开关、电费/教务凭据、房间号或微信 OpenID 变更时
// 清理旧 qydkcz 会话，并在切换楼栋/房间号等场景清空内存中的旧电费报告，避免数据残留。
func (a *desktopApp) handleElectricitySettingsChange(previous, next desktop.Settings) {
	clearSession, clearReport := desktop.ElectricitySettingsChanges(previous, next)
	if clearSession && a.secure != nil {
		_ = app.ClearElectricitySession(app.Deps{Store: a.secure})
	}
	if clearReport {
		a.viewMu.Lock()
		a.electricityErr = ""
		a.view.ElectricityError = ""
		a.viewMu.Unlock()
		if a.engine != nil {
			a.engine.ClearElectricityReport()
		}
	}
}

// openSettings 在同一个 ready 回调里创建窗口并切到「设置」页，
// 避免首次启动时页面切换先于窗口创建而丢失。
func (a *desktopApp) openSettings() {
	ui.WhenReady(func() {
		a.openMainReady()
		ui.OpenMainPage(ui.MainPageSettings)
	})
}

// saveSettingsFromPage 在主窗口设置页保存，返回提示、生效表单与是否已落盘。
// 钳制与保存失败都留在页内，只有完全成功才提示「已保存」。
func (a *desktopApp) saveSettingsFromPage(res desktop.SettingsResult) (hint string, form desktop.SettingsForm, saved bool) {
	previous := a.currentSettings()
	defer func() {
		form = desktop.ToSettingsForm(a.currentSettings())
		saved = saved || a.currentSettings() != previous
		a.refreshMainWindow()
	}()
	if err := a.applySettings(res); err != nil {
		if errors.Is(err, desktop.ErrSettingsClamped) {
			return desktop.ClampedSettingsHint(a.currentSettings()), form, true
		}
		return err.Error(), form, false
	}
	return "已保存", form, true
}

// buildMenu 按当前状态与模式生成托盘右键菜单。
//
// 两行只读状态在上，按钮组按模式切换（docs/windows.md）：
// 手动模式给 登录 / 下线 / 重登；自动模式只给 重登。
func (a *desktopApp) buildMenu() []ui.MenuItem {
	s := a.currentSettings()
	st := a.engine.Status()
	campusLine, powerLine := desktop.TrayLine(st)

	items := []ui.MenuItem{
		{Title: "打开科贸生活", ID: ui.IDOpenMain},
		{Sep: true},
		{Title: campusLine, ID: ui.IDStatusCampus, Grayed: true},
		{Title: powerLine, ID: ui.IDStatusPower, Grayed: true},
		{Sep: true},
	}

	if !s.AutoMode {
		// 手动模式：三个动作都交给用户。
		items = append(items,
			ui.MenuItem{Title: "登录校园网", ID: ui.IDLogin},
			ui.MenuItem{Title: "下线", ID: ui.IDLogout},
		)
	}
	// 自动模式仍保留重登：自动登录只在未认证时触发，
	// 顶号 / 换账号这类情况必须由用户主动发起（docs/windows.md §10）。
	items = append(items,
		ui.MenuItem{Title: "重登", ID: ui.IDRelogin},
		ui.MenuItem{Title: "立即探测校园网", ID: ui.IDProbe},
		ui.MenuItem{Sep: true},
		ui.MenuItem{Title: "立即查询电费", ID: ui.IDRefresh},
		ui.MenuItem{Title: "设置…", ID: ui.IDSettings},
		ui.MenuItem{Sep: true},
		ui.MenuItem{Title: "退出", ID: ui.IDExit},
	)
	return items
}

// handleCommand 分派托盘菜单命令。
//
// 分两条路：⚠️ 所有网络动作必须离开 UI 线程。窗口过程在消息循环里同步执行，
// 一个 5s 探测 / 3s 认证生效等待 / 3 个电费请求就能让右键菜单卡成「无响应」。
// 网络动作在 goroutine 里跑，结果经 PostStatus / PostTrigger 回到 UI 线程。
type campusJob func(context.Context, app.CampusDeps) error

var campusJobs = map[int]campusJob{
	ui.IDLogin:   app.LoginCampusNetwork,
	ui.IDLogout:  app.LogoutCampusNetwork,
	ui.IDRelogin: app.ReloginCampusNetwork,
}

func (a *desktopApp) handleCommand(id int) {
	if job, ok := campusJobs[id]; ok {
		a.runAsync(func(ctx context.Context) {
			a.reportCampusErr(ctx, job(ctx, a.engine.CampusDeps()))
		})
		return
	}

	switch id {
	case ui.IDOpenMain:
		a.openMain()
	case ui.IDProbe:
		a.runAsync(func(ctx context.Context) { a.engine.ProbeCampus(ctx) })
	case ui.IDRefresh:
		a.runAsync(func(ctx context.Context) {
			if err := a.engine.PollOnce(ctx); err != nil {
				a.engine.ReportError(err)
			}
		})
	case ui.IDSettings:
		a.openSettings()
	case ui.IDExit:
		a.shutdown()
	}
}

// runAsync 在后台执行网络动作，完成后把状态刷新推回 UI 线程。
func (a *desktopApp) runAsync(fn func(context.Context)) {
	go func() {
		ctx, cancel := a.commandContext()
		defer cancel()
		fn(ctx)
		ui.PostTrigger(a.wnd, ui.WM_QUERY_DONE)
	}()
}

// reportCampusErr 把校园网动作结果反映到托盘（不弹窗打断用户）。
func (a *desktopApp) reportCampusErr(ctx context.Context, err error) {
	a.engine.ReportError(err)
	a.engine.RefreshCampusStatus(ctx)
}

// commandContext 给用户点击触发的动作 60s：Portal 有 3s 生效等待 + 复探，
// 电费要发 3 个请求，30s 太紧。
func (a *desktopApp) commandContext() (context.Context, context.CancelFunc) {
	parent := a.rootCtx
	if parent == nil {
		parent = context.Background()
	}
	return context.WithTimeout(parent, 60*time.Second)
}

// refreshTrayTip 用引擎当前状态刷新托盘提示。
func (a *desktopApp) refreshTrayTip() {
	if a.tip == nil || a.engine == nil {
		return
	}
	a.tip.Set(desktop.FormatStatus(a.engine.Status()))
}

// shutdown 退出流程：先停轮询，再注销托盘，最后结束消息循环。
//
// 顺序很重要：先停轮询能避免退出时还在打学校接口，
// 先摘图标能避免「进程已退出但托盘还留着死图标」。
func (a *desktopApp) shutdown() {
	a.stopOnce.Do(func() { close(a.stop) })
	if a.cancel != nil {
		a.cancel()
	}
	if a.tray != nil {
		a.tray.Remove()
	}
	ui.Quit()
}
