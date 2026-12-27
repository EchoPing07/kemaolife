//go:build windows || darwin || linux

package main

import (
	"context"
	"strings"
	"sync"
	"time"

	"github.com/EchoPing07/kemaolife/cmd/kemaolife-desktop/ui"
	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/desktop"
	"github.com/egoist/mygo"
)

// openMain 可来自启动早期的托盘消息，统一等待框架就绪后再操作窗口。
func (a *desktopApp) openMain() { ui.WhenReady(a.openMainReady) }

// openMainReady 只在 UI 线程创建或唤起窗口；所有业务回调只启动后台任务。
func (a *desktopApp) openMainReady() {
	state := a.mainState()
	icon, _ := ui.AppIcon()
	if err := ui.OpenMainWindow(a.wnd, icon, state, ui.MainWindowHandler{
		OnRefreshAll:              a.refreshAll,
		OnTimetableWeek:           a.selectTimetableWeek,
		OnTimetableRefresh:        func() { a.startTimetableSync() },
		OnGradesEnter:             a.enterGradesSubview,
		OnGradesRefresh:           a.refreshGrades,
		OnGradesFilter:            a.filterGrades,
		OnClassroomEnter:          a.enterClassroomSubview,
		OnClassroomRefreshMeta:    a.refreshClassroomMeta,
		OnClassroomCampusChange:   a.changeClassroomCampus,
		OnClassroomBuildingChange: a.changeClassroomBuilding,
		OnClassroomQuery:          a.queryClassrooms,
		OnTenSkillsEnter:          a.enterTenSkillsSubview,
		OnTenSkillsRefresh:        a.refreshTenSkills,
		OnTenSkillsFilter:         a.filterTenSkills,
		OnLibraryEnter:            a.enterLibraryPage,
		OnLibrarySearch:           a.searchLibraryBooks,
		OnLibraryDetail:           a.openLibraryBookDetail,
		OnLibraryAccountTabEnter:  a.enterLibraryAccountTab,
		OnLibraryRefresh:          a.refreshLibrary,
		OnLibraryRenew:            a.renewLibraryLoan,
		OnLibraryCreateShelf:      a.createLibraryShelf,
		OnLibraryUpdateShelf:      a.updateLibraryShelf,
		OnLibraryDeleteShelf:      a.deleteLibraryShelf,
		OnLibraryAddShelfBook:     a.addBookToLibraryShelf,
		OnLibraryRemoveShelfBook:  a.removeBookFromLibraryShelf,
		OnLibraryClearActionMsg:   a.clearLibraryActionFeedback,
		OnLibraryProbe:            a.probeLibrary,
		LookupLibraryCover:        a.lookupLibraryCover,
		OnElectricityMonth:        a.startElectricityQuery,
		OnElectricityPoll:         a.startElectricityPoll,
		OnCampusAction:            a.startCampusAction,
		OnSaveSettings:            a.saveSettingsFromPage,
		OnCheckUpdate:             func() { a.startUpdateCheck(true) },
		OnOpenURL:                 openExternalURL,
	}); err != nil {
		ui.MessageBox(desktopAppName, "打开主窗口失败："+err.Error(), ui.MB_OK|ui.MB_ICONERROR)
		return
	}
	ui.OpenMainPage(ui.MainPageHome)
}

const desktopAppName = "科贸生活"

// openExternalURL 用系统默认浏览器打开链接。关于页在 handler 为空时也会走同一条路。
func openExternalURL(raw string) {
	go func() {
		_ = mygo.Shell.OpenExternal(raw)
	}()
}

// mainState 聚合三个功能域的只读状态。各域错误互不覆盖。
func (a *desktopApp) mainState() ui.MainWindowState {
	a.viewMu.Lock()
	state := a.view
	state.AccountEpoch = a.accountEpoch
	state.Version = version + " (" + commit + ")"
	state.Days = append([]model.DaySchedule(nil), a.view.Days...)
	state.GradesReport = cloneGradeReport(a.view.GradesReport)
	state.ClassroomMeta = cloneClassroomMeta(a.view.ClassroomMeta)
	state.ClassroomBuildings = append([]model.ClassroomOption(nil), a.view.ClassroomBuildings...)
	state.ClassroomReport = cloneClassroomReport(a.view.ClassroomReport)
	state.TenSkillsReport = cloneTenSkillsReport(a.view.TenSkillsReport)
	state.LibraryAccountEpoch = a.libraryAccountEpoch
	state.LibraryBranches = append([]model.LibraryBranchOption(nil), a.view.LibraryBranches...)
	if len(state.LibraryBranches) == 0 {
		state.LibraryBranches = app.ListLibraryBranches()
	}
	state.LibraryHotKeywords = append([]model.LibraryHotKeyword(nil), a.view.LibraryHotKeywords...)
	state.LibrarySearchResult = cloneLibrarySearchResult(a.view.LibrarySearchResult)
	state.LibraryDetail = cloneLibraryBookDetail(a.view.LibraryDetail)
	state.LibraryLoansReport = cloneLibraryLoansReport(a.view.LibraryLoansReport)
	state.LibraryShelvesReport = cloneLibraryShelvesReport(a.view.LibraryShelvesReport)
	electricityErr, campusErr := a.electricityErr, a.campusErr
	a.viewMu.Unlock()

	status := a.engine.Status()
	state.Report = status.Report
	state.HasReport = status.HasReport
	state.Campus = status.CampusStatus
	state.CampusAutoSkipped = status.CampusAutoSkipped
	if status.ElectricityError != "" {
		state.ElectricityError = status.ElectricityError
	} else if electricityErr != "" {
		state.ElectricityError = electricityErr
	}
	if status.CampusError != "" {
		state.CampusError = status.CampusError
	} else if campusErr != "" {
		state.CampusError = campusErr
	}
	settings := a.currentSettings()
	state.AutoMode = settings.AutoMode
	state.LibraryConfigured = strings.TrimSpace(settings.LibraryUser) != "" && settings.LibraryPassword != ""
	state.SettingsForm = desktop.ToSettingsForm(settings)
	if state.ClassroomSavedCampusID == "" {
		state.ClassroomSavedCampusID = settings.ClassroomCampusID
	}
	if state.ClassroomSavedBuildingID == "" && state.ClassroomSavedCampusID == settings.ClassroomCampusID {
		state.ClassroomSavedBuildingID = settings.ClassroomBuildingID
	}
	// 今天的课表还未回来时，用本周缓存的对应天兜底，避免首帧显示「暂无」。
	if !state.HasToday && len(state.Days) > 0 {
		today := a.engine.Deps().Clock.Now()
		for _, day := range state.Days {
			if day.Date.String() == today.Format("2006-01-02") {
				state.Today = day
				state.HasToday = true
				break
			}
		}
	}
	if state.TodayDate == "" {
		state.TodayDate = a.engine.Deps().Clock.Now().Format("2006-01-02")
	}
	return state
}

// refreshMainWindow 是后台任务回到 UI 线程的唯一更新入口。
func (a *desktopApp) refreshMainWindow() {
	a.refreshTrayTip()
	ui.UpdateMainWindow(a.mainState())
}

func (a *desktopApp) postMainUpdate() { ui.PostTrigger(a.wnd, ui.WM_QUERY_DONE) }

// bootstrapTimetable 先读 DPAPI 快照，再尝试一次独立同步；失败不丢缓存。
func (a *desktopApp) bootstrapTimetable() {
	ctx, cancel, generation, ok := a.beginTimetable()
	if !ok {
		return
	}
	defer a.finishTimetable(cancel, generation)

	cfg := a.currentSettings().TimetableConfig()
	if err := a.loadCachedTimetable(ctx, cfg, generation); err != nil {
		a.viewMu.Lock()
		if generation == a.snapshotGenerations.current() {
			a.view.TimetableError = model.MessageOf(err)
		}
		a.viewMu.Unlock()
	}
	if strings.TrimSpace(cfg.StudentID) == "" || cfg.EduPassword == "" {
		return
	}
	a.syncTimetable(ctx, cfg, generation)
}

func (a *desktopApp) startTimetableSync() {
	ctx, cancel, generation, ok := a.beginTimetable()
	if !ok {
		return
	}
	defer a.finishTimetable(cancel, generation)
	a.syncTimetable(ctx, a.currentSettings().TimetableConfig(), generation)
}

func (a *desktopApp) beginTimetable() (context.Context, context.CancelFunc, uint64, bool) {
	a.viewMu.Lock()
	if a.timetableInFlight {
		a.viewMu.Unlock()
		return nil, nil, 0, false
	}
	ctx, cancel := a.commandContext()
	a.timetableInFlight = true
	a.timetableCancel = cancel
	generation := a.snapshotGenerations.next()
	a.view.TimetableLoading = true
	a.view.TimetableError = ""
	a.viewMu.Unlock()
	a.postMainUpdate()
	return ctx, cancel, generation, true
}

func (a *desktopApp) finishTimetable(cancel context.CancelFunc, generation uint64) {
	cancel()
	a.viewMu.Lock()
	if generation == a.snapshotGenerations.current() {
		a.timetableInFlight = false
		a.timetableCancel = nil
		a.view.TimetableLoading = false
	}
	a.viewMu.Unlock()
	a.postMainUpdate()
}

func (a *desktopApp) timetableDeps(generation uint64) app.Deps {
	d := a.engine.Deps()
	d.Store = generationSnapshotStore{inner: a.secure, gens: &a.snapshotGenerations, gen: generation}
	return d
}

func (a *desktopApp) syncTimetable(ctx context.Context, cfg model.Config, generation uint64) {
	_, err := app.SyncTimetable(ctx, a.timetableDeps(generation), cfg)
	if err != nil {
		a.viewMu.Lock()
		if generation == a.snapshotGenerations.current() {
			a.view.TimetableOffline = a.view.HasToday || len(a.view.Days) != 0
			a.view.TimetableError = model.MessageOf(err)
		}
		a.viewMu.Unlock()
		return
	}
	if err := a.loadCachedTimetable(ctx, cfg, generation); err != nil {
		a.viewMu.Lock()
		if generation == a.snapshotGenerations.current() {
			a.view.TimetableOffline = a.view.HasToday || len(a.view.Days) != 0
			a.view.TimetableError = model.MessageOf(err)
		}
		a.viewMu.Unlock()
		return
	}
	a.viewMu.Lock()
	if generation == a.snapshotGenerations.current() {
		a.view.TimetableOffline = false
		a.view.TimetableError = ""
	}
	a.viewMu.Unlock()
}

func (a *desktopApp) loadCachedTimetable(ctx context.Context, cfg model.Config, generation uint64) error {
	d := a.timetableDeps(generation)
	today, err := app.GetSchedule(ctx, d, cfg, model.NewDate(d.Clock.Now()), app.CacheOnly)
	if err != nil {
		return err
	}
	a.viewMu.RLock()
	week := a.view.Week
	a.viewMu.RUnlock()
	current, err := app.GetWeekSchedule(ctx, d, cfg, week, app.CacheOnly)
	if err != nil {
		return err
	}
	a.viewMu.Lock()
	if generation != a.snapshotGenerations.current() {
		a.viewMu.Unlock()
		return nil
	}
	a.view.HasToday = true
	a.view.Today = today.Day
	a.view.TodayDate = today.Day.Date.String()
	a.view.Week = current.Week
	a.view.LastWeek = current.LastWeek
	a.view.Days = append([]model.DaySchedule(nil), current.Days...)
	a.view.TimetableSyncedAt = current.SyncedAt.Local().Format("2006-01-02 15:04")
	a.viewMu.Unlock()
	a.postMainUpdate()
	return nil
}

// selectTimetableWeek 只读缓存，即使反复切周也不触发 SyncTimetable。
func (a *desktopApp) selectTimetableWeek(week int) {
	a.viewMu.RLock()
	lastWeek := a.view.LastWeek
	a.viewMu.RUnlock()
	if lastWeek > 0 && week > lastWeek {
		return
	}
	generation := a.snapshotGenerations.current()
	if !a.beginJob("week") {
		return
	}
	a.viewMu.Lock()
	a.view.TimetableLoading = true
	a.viewMu.Unlock()
	a.postMainUpdate()

	go func() {
		defer a.finishJob("week")
		ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
		defer cancel()
		current, err := app.GetWeekSchedule(ctx, a.timetableDeps(generation),
			a.currentSettings().TimetableConfig(), week, app.CacheOnly)
		a.viewMu.Lock()
		if generation != a.snapshotGenerations.current() {
			a.viewMu.Unlock()
			return
		}
		if err != nil {
			a.view.TimetableError = model.MessageOf(err)
		} else {
			a.view.Week = current.Week
			a.view.LastWeek = current.LastWeek
			a.view.Days = append([]model.DaySchedule(nil), current.Days...)
			a.view.TimetableSyncedAt = current.SyncedAt.Local().Format("2006-01-02 15:04")
			a.view.TimetableError = ""
		}
		a.view.TimetableLoading = false
		a.viewMu.Unlock()
	}()
}

func cloneGradeReport(r model.GradeReport) model.GradeReport {
	out := r
	if r.Terms != nil {
		out.Terms = append([]string(nil), r.Terms...)
	}
	if r.Items != nil {
		out.Items = make([]model.GradeItem, len(r.Items))
		for i, item := range r.Items {
			out.Items[i] = item
			if item.Score != nil {
				v := *item.Score
				out.Items[i].Score = &v
			}
		}
	}
	return out
}

func (a *desktopApp) ensureGradesSync() *desktop.GradesSyncTracker {
	a.viewMu.Lock()
	defer a.viewMu.Unlock()
	if a.gradesSync == nil {
		var clk = a.engine.Deps().Clock
		a.gradesSync = desktop.NewGradesSyncTracker(clk, desktop.DefaultGradesSyncInterval)
	}
	return a.gradesSync
}

// loadCachedGradesSnapshot 仅在启动时读取本地成绩快照（CacheOnly，0 请求），
// 让「教务」功能入口卡展示已缓存的 GPA / 学分 / 同步时间摘要。
func (a *desktopApp) loadCachedGradesSnapshot() {
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	generation := a.snapshotGenerations.current()
	a.loadCachedGrades(ctx, a.currentSettings().TimetableConfig(), generation, "", false, false)
	a.postMainUpdate()
}

// enterGradesSubview 进入「课程成绩」子视图时立即以 CacheOnly 读取本地快照渲染，
// 若从未同步或距上次同步尝试已超过 5 分钟节流间隔，则在后台异步触发一次 SyncGrades。
func (a *desktopApp) enterGradesSubview(term string, onlyFailed bool) {
	a.viewMu.Lock()
	a.gradesTerm = term
	a.gradesOnlyFailed = onlyFailed
	a.viewMu.Unlock()

	generation := a.snapshotGenerations.current()
	go func() {
		ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
		cfg := a.currentSettings().TimetableConfig()
		a.loadCachedGrades(ctx, cfg, generation, term, onlyFailed, false)
		cancel()
		a.postMainUpdate()

		hasCreds := strings.TrimSpace(cfg.StudentID) != "" && cfg.EduPassword != ""
		syncGen, shouldSync := a.ensureGradesSync().TryBeginAuto(hasCreds)
		if !shouldSync {
			return
		}
		a.runGradesSync(generation, syncGen)
	}()
}

// refreshGrades 手动点击「刷新成绩」：永不受 5 分钟节流限制，只在已有同步在途时防并发。
func (a *desktopApp) refreshGrades(term string, onlyFailed bool) {
	a.viewMu.Lock()
	a.gradesTerm = term
	a.gradesOnlyFailed = onlyFailed
	a.viewMu.Unlock()

	syncGen, ok := a.ensureGradesSync().TryBeginManual()
	if !ok {
		return
	}
	generation := a.snapshotGenerations.current()
	go a.runGradesSync(generation, syncGen)
}

// filterGrades 切学期或切换「仅看不及格」：纯本地 CacheOnly（0 请求）。
func (a *desktopApp) filterGrades(term string, onlyFailed bool) {
	a.viewMu.Lock()
	a.gradesTerm = term
	a.gradesOnlyFailed = onlyFailed
	a.viewMu.Unlock()

	generation := a.snapshotGenerations.current()
	go func() {
		ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
		defer cancel()
		a.loadCachedGrades(ctx, a.currentSettings().TimetableConfig(), generation, term, onlyFailed, true)
		a.postMainUpdate()
	}()
}

func (a *desktopApp) loadCachedGrades(ctx context.Context, cfg model.Config, generation uint64, term string, onlyFailed, preserveErr bool) {
	res, err := app.GetGrades(ctx, a.timetableDeps(generation), cfg, app.GradesFilter{
		Term:       term,
		OnlyFailed: onlyFailed,
	}, app.CacheOnly)

	a.viewMu.Lock()
	defer a.viewMu.Unlock()
	if generation != a.snapshotGenerations.current() {
		return
	}
	if err != nil {
		// 3001 表示本地还没有成绩快照，交由空态引导呈现，不显示错误条；3003 等损坏错码需提示。
		if model.CodeOf(err) == model.CodeCredentialMissing {
			a.view.HasGrades = false
			a.view.GradesReport = model.GradeReport{}
			a.view.GradesSyncedAt = ""
			if !preserveErr {
				a.view.GradesError = ""
			}
			return
		}
		a.view.HasGrades = false
		a.view.GradesReport = model.GradeReport{}
		a.view.GradesSyncedAt = ""
		a.view.GradesError = model.MessageOf(err)
		return
	}
	a.view.GradesReport = cloneGradeReport(res.Report)
	a.view.HasGrades = true
	a.view.GradesSyncedAt = res.SyncedAt.Local().Format("2006-01-02 15:04")
	if !preserveErr {
		a.view.GradesError = ""
	}
}

func (a *desktopApp) runGradesSync(generation, syncGen uint64) {
	tracker := a.ensureGradesSync()
	ctx, cancel := a.commandContext()
	a.viewMu.Lock()
	if generation != a.snapshotGenerations.current() {
		a.viewMu.Unlock()
		cancel()
		tracker.Finish(syncGen)
		return
	}
	a.gradesInFlight = true
	a.gradesCancel = cancel
	a.view.GradesLoading = true
	a.view.GradesError = ""
	a.viewMu.Unlock()
	a.postMainUpdate()

	defer cancel()
	defer tracker.Finish(syncGen)
	defer func() {
		a.viewMu.Lock()
		if generation == a.snapshotGenerations.current() {
			a.gradesInFlight = false
			a.gradesCancel = nil
			a.view.GradesLoading = false
		}
		a.viewMu.Unlock()
		a.postMainUpdate()
	}()

	cfg := a.currentSettings().TimetableConfig()
	if _, err := app.SyncGrades(ctx, a.timetableDeps(generation), cfg); err != nil {
		a.viewMu.Lock()
		if generation == a.snapshotGenerations.current() {
			a.view.GradesError = model.MessageOf(err)
		}
		a.viewMu.Unlock()
		return
	}

	a.viewMu.RLock()
	term := a.gradesTerm
	onlyFailed := a.gradesOnlyFailed
	a.viewMu.RUnlock()

	res, err := app.GetGrades(ctx, a.timetableDeps(generation), cfg, app.GradesFilter{
		Term:       term,
		OnlyFailed: onlyFailed,
	}, app.CacheOnly)
	a.viewMu.Lock()
	if generation == a.snapshotGenerations.current() {
		if err != nil {
			a.view.GradesError = model.MessageOf(err)
		} else {
			a.view.GradesReport = cloneGradeReport(res.Report)
			a.view.HasGrades = true
			a.view.GradesSyncedAt = res.SyncedAt.Local().Format("2006-01-02 15:04")
			a.view.GradesError = ""
		}
	}
	a.viewMu.Unlock()
}

func (a *desktopApp) startElectricityQuery(month string) {
	if !a.beginJob("electricity") {
		return
	}
	generation := a.snapshotGenerations.current()
	a.viewMu.Lock()
	a.view.ElectricityLoading = true
	a.view.ElectricityError = ""
	a.viewMu.Unlock()
	a.postMainUpdate()
	go func() {
		defer a.finishJob("electricity")
		ctx, cancel := a.commandContext()
		defer cancel()
		err := a.engine.QueryElectricity(ctx, month)
		a.viewMu.Lock()
		// 换账号会推进代次并重置视图：旧查询的收尾不得污染新视图（同 refreshAll）。
		if generation == a.snapshotGenerations.current() {
			a.view.ElectricityLoading = false
			if err != nil {
				a.electricityErr = model.MessageOf(err)
			} else {
				a.electricityErr = ""
			}
		}
		a.viewMu.Unlock()
	}()
}

// startElectricityPoll 是电费页「立即查询电费」：走 PollOnce，
// 保留轮询告警与退避语义（docs/windows.md §3.3）；月份查询才走 QueryElectricity。
func (a *desktopApp) startElectricityPoll() {
	if !a.beginJob("electricity") {
		return
	}
	generation := a.snapshotGenerations.current()
	a.viewMu.Lock()
	a.view.ElectricityLoading = true
	a.view.ElectricityError = ""
	a.viewMu.Unlock()
	a.postMainUpdate()
	go func() {
		defer a.finishJob("electricity")
		ctx, cancel := a.commandContext()
		defer cancel()
		err := a.engine.PollOnce(ctx)
		a.viewMu.Lock()
		if generation == a.snapshotGenerations.current() {
			a.view.ElectricityLoading = false
			if err != nil {
				a.electricityErr = model.MessageOf(err)
			} else {
				a.electricityErr = ""
			}
		}
		a.viewMu.Unlock()
	}()
}

func (a *desktopApp) startCampusAction(action string) {
	if !a.beginJob("campus") {
		return
	}
	generation := a.snapshotGenerations.current()
	a.viewMu.Lock()
	a.view.CampusLoading = true
	a.view.CampusError = ""
	a.viewMu.Unlock()
	a.postMainUpdate()
	go func() {
		defer a.finishJob("campus")
		ctx, cancel := a.commandContext()
		defer cancel()
		var err error
		switch action {
		case "refresh":
			_, err = a.engine.ProbeCampus(ctx)
		case "login":
			err = a.engine.DoCampus(ctx, desktop.ActionLogin)
		case "logout":
			err = a.engine.DoCampus(ctx, desktop.ActionLogout)
		case "relogin":
			err = a.engine.DoCampus(ctx, desktop.ActionRelogin)
		default:
			err = model.NewError(model.CodeInvalidArgument, "未知校园网动作")
		}
		a.viewMu.Lock()
		if generation == a.snapshotGenerations.current() {
			a.view.CampusLoading = false
			if err != nil {
				a.campusErr = model.MessageOf(err)
			} else {
				a.campusErr = ""
			}
		}
		a.viewMu.Unlock()
	}()
}

// refreshAll 并行刷新三个独立域，不串行等待课表登录完成才查电费。
func (a *desktopApp) refreshAll() {
	a.viewMu.Lock()
	if a.view.Refreshing || a.timetableInFlight {
		a.viewMu.Unlock()
		return
	}
	a.view.Refreshing = true
	a.view.TimetableLoading = true
	a.view.ElectricityLoading = true
	a.view.CampusLoading = true
	a.view.TimetableError = ""
	a.view.ElectricityError = ""
	a.view.CampusError = ""
	a.electricityErr = ""
	a.campusErr = ""
	ctx, cancel := a.commandContext()
	a.timetableInFlight = true
	a.timetableCancel = cancel
	generation := a.snapshotGenerations.next()
	a.viewMu.Unlock()
	a.postMainUpdate()

	go func() {
		var wg sync.WaitGroup
		wg.Add(3)
		go func() {
			defer wg.Done()
			a.syncTimetable(ctx, a.currentSettings().TimetableConfig(), generation)
		}()
		go func() {
			defer wg.Done()
			err := a.engine.PollOnce(ctx)
			a.viewMu.Lock()
			if generation == a.snapshotGenerations.current() {
				if err != nil {
					a.electricityErr = model.MessageOf(err)
				} else {
					a.electricityErr = ""
				}
			}
			a.viewMu.Unlock()
		}()
		go func() {
			defer wg.Done()
			_, err := a.engine.ProbeCampus(ctx)
			a.viewMu.Lock()
			if generation == a.snapshotGenerations.current() {
				if err != nil {
					a.campusErr = model.MessageOf(err)
				} else {
					a.campusErr = ""
				}
			}
			a.viewMu.Unlock()
		}()
		wg.Wait()
		a.finishTimetable(cancel, generation)
		a.viewMu.Lock()
		// 换账号会重置视图并推进代次：旧刷新的收尾不得清掉新视图的加载态。
		if generation == a.snapshotGenerations.current() {
			a.view.Refreshing = false
			a.view.ElectricityLoading = false
			a.view.CampusLoading = false
		}
		a.viewMu.Unlock()
		a.postMainUpdate()
	}()
}

// startUpdateCheck 检查 GitHub Releases 是否有新版本（docs/windows.md §3.5）。
//
// manual=true 是设置页按钮：结果与失败都显示在页内；
// manual=false 是启动自动检查：失败静默，只有发现新版本才弹系统通知。
// 检查不自动下载、不自动安装，升级仍走 Releases 手动下载。
func (a *desktopApp) startUpdateCheck(manual bool) {
	if !a.beginJob("update") {
		return
	}
	a.viewMu.Lock()
	a.view.UpdateChecking = true
	if manual {
		a.view.UpdateHint = "正在检查…"
	}
	a.viewMu.Unlock()
	a.postMainUpdate()
	go func() {
		defer a.finishJob("update")
		ctx, cancel := context.WithTimeout(a.rootCtx, 20*time.Second)
		defer cancel()
		info, err := desktop.CheckUpdate(ctx, a.engine.Deps().HTTP, version)
		a.viewMu.Lock()
		a.view.UpdateChecking = false
		switch {
		case err != nil:
			if manual {
				a.view.UpdateHint = err.Error()
			}
		case info.HasUpdate:
			a.view.UpdateHint = "发现新版本 " + info.Latest + "，请到 GitHub Releases 下载更新"
		default:
			a.view.UpdateHint = "已是最新版本（" + version + "）"
		}
		a.viewMu.Unlock()
		if err == nil && info.HasUpdate && !manual && a.tray != nil {
			_ = a.tray.Notify(desktop.AppName, "发现新版本 "+info.Latest+"（当前 "+version+
				"），下载地址：https://github.com/EchoPing07/kemaolife/releases")
		}
	}()
}

func (a *desktopApp) beginJob(name string) bool {
	a.viewMu.Lock()
	defer a.viewMu.Unlock()
	if a.view.Refreshing || a.activeJobs[name] {
		return false
	}
	a.activeJobs[name] = true
	return true
}

func (a *desktopApp) finishJob(name string) {
	a.viewMu.Lock()
	delete(a.activeJobs, name)
	a.viewMu.Unlock()
	a.postMainUpdate()
}
