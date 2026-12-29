//go:build windows || darwin || linux

package main

import (
	"bytes"
	"context"
	"errors"
	"image"
	"image/color"
	"image/png"
	"net/http"
	"net/http/httptest"
	"sync"
	"sync/atomic"
	"testing"
	"time"

	"github.com/EchoPing07/kemaolife/cmd/kemaolife-desktop/ui"
	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core/classroom"
	"github.com/EchoPing07/kemaolife/internal/core/grades"
	"github.com/EchoPing07/kemaolife/internal/core/jwauth"
	"github.com/EchoPing07/kemaolife/internal/core/library"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/porttest"
	"github.com/EchoPing07/kemaolife/internal/core/tenskills"
	"github.com/EchoPing07/kemaolife/internal/core/timetable"
	"github.com/EchoPing07/kemaolife/internal/desktop"
)

// 设置页打开时必须回显当前生效配置（否则每次打开都是默认值），
// 且两类密码恒为空，不回显已保存凭据。
func TestMainStateWiresSettingsForm(t *testing.T) {
	settings := desktop.DefaultSettings()
	settings.StudentID = "<学号>"
	settings.EduPassword = "<教务密码>"
	settings.ElectricityProvider = model.ElectricityProviderQydkcz
	settings.ElectricitySeparateAuth = true
	settings.ElectricityStudentID = "<独立电费学号>"
	settings.ElectricityPassword = "<独立电费密码>"
	settings.ElectricityRoom = "<楼栋>-<房间>"
	settings.LibraryUser = "<图书馆账号>"
	settings.LibraryPassword = "<图书馆密码>"
	settings.CampusPassword = "<校园网密码>"
	settings.PollSeconds = 900
	settings.CampusWiredOnly = true

	a := &desktopApp{settings: settings}
	a.engine = desktop.NewEngine(app.Deps{
		Clock: porttest.NewFakeClock(time.Date(2026, 11, 18, 12, 0, 0, 0, time.Local)),
		Store: porttest.NewMemStore(),
	}, app.CampusDeps{}, nil, a.currentSettings, nil)

	state := a.mainState()
	form := state.SettingsForm
	if form.StudentID != settings.StudentID || form.LibraryUser != settings.LibraryUser || form.PollSeconds != settings.PollSeconds {
		t.Errorf("设置页未回显生效配置: %+v", form)
	}
	if !state.LibraryConfigured {
		t.Error("配置了图书馆账号密码时 LibraryConfigured 应为 true")
	}
	if !form.WiredOnly {
		t.Error("设置页应回显「仅有线自动认证」开关")
	}
	if form.EduPassword != "" || form.ElectricityPassword != "" || form.LibraryPassword != "" || form.CampusPassword != "" {
		t.Errorf("设置表单不得回显明文密码: edu=%q elec=%q lib=%q campus=%q",
			form.EduPassword, form.ElectricityPassword, form.LibraryPassword, form.CampusPassword)
	}
	if form.ElectricityProvider != model.ElectricityProviderQydkcz || !form.ElectricitySeparateAuth ||
		form.ElectricityStudentID != settings.ElectricityStudentID || form.ElectricityRoom != settings.ElectricityRoom {
		t.Errorf("设置页未回显电费配置: %+v", form)
	}
}

// blockingDoer 在 release 关闭前阻塞，模拟「查询在途时用户换了账号」。
type blockingDoer struct{ release chan struct{} }

func (d blockingDoer) Do(*http.Request) (*http.Response, error) {
	<-d.release
	return nil, errors.New("上游失败")
}

// blockingCampus 同上，用于校园网动作。
type blockingCampus struct{ release chan struct{} }

func (c blockingCampus) Status(context.Context) (model.CampusStatus, error) {
	<-c.release
	return model.CampusStatus{}, errors.New("判态失败")
}
func (c blockingCampus) Login(context.Context) error   { return nil }
func (c blockingCampus) Logout(context.Context) error  { return nil }
func (c blockingCampus) Relogin(context.Context) error { return nil }
func (c blockingCampus) EnsureCampusNetwork(context.Context) error {
	return nil
}

// 手动任务在途时换账号（代次推进 + 视图重置）：旧任务的收尾不得把
// 旧账号的错误写进新视图，也不得清掉新视图的加载态（同 refreshAll 的守卫）。
func TestManualJobsGuardGeneration(t *testing.T) {
	for _, tc := range []struct {
		name  string
		start func(a *desktopApp)
	}{
		{"立即查询电费", func(a *desktopApp) { a.startElectricityPoll() }},
		{"月份查询", func(a *desktopApp) { a.startElectricityQuery("2026-10") }},
		{"校园网判态", func(a *desktopApp) { a.startCampusAction("refresh") }},
	} {
		t.Run(tc.name, func(t *testing.T) {
			release := make(chan struct{})
			settings := desktop.DefaultSettings()
			settings.StudentID = "<学号>"
			a := &desktopApp{settings: settings, activeJobs: map[string]bool{}}
			clock := porttest.NewFakeClock(time.Date(2026, 11, 18, 12, 0, 0, 0, time.Local))
			campus := blockingCampus{release}
			a.engine = desktop.NewEngine(app.Deps{
				Clock:               clock,
				Store:               porttest.NewMemStore(),
				ConfigStore:         porttest.NewMemStore(),
				HTTP:                blockingDoer{release},
				DefaultCustomerCode: "3126",
				ElectricityEndpoint: "http://127.0.0.1:1",
			}, app.CampusDeps{Clock: clock, Net: campus, Ready: campus}, nil, a.currentSettings, nil)

			tc.start(a)
			// 模拟换账号：推进代次并重置视图，新视图进入加载态。
			a.snapshotGenerations.next()
			a.viewMu.Lock()
			a.view = ui.MainWindowState{ElectricityLoading: true, CampusLoading: true}
			a.viewMu.Unlock()
			close(release)

			deadline := time.Now().Add(2 * time.Second)
			for {
				a.viewMu.RLock()
				done := len(a.activeJobs) == 0
				a.viewMu.RUnlock()
				if done {
					break
				}
				if time.Now().After(deadline) {
					t.Fatal("手动任务未在期限内收尾")
				}
				time.Sleep(5 * time.Millisecond)
			}
			a.viewMu.RLock()
			defer a.viewMu.RUnlock()
			if a.electricityErr != "" || a.campusErr != "" {
				t.Errorf("旧任务错误污染了新视图: electricity=%q campus=%q", a.electricityErr, a.campusErr)
			}
			if !a.view.ElectricityLoading || !a.view.CampusLoading {
				t.Error("旧任务收尾不得清掉新视图的加载态")
			}
		})
	}
}

type testStepClock struct {
	mu sync.Mutex
	t  time.Time
}

func (c *testStepClock) Now() time.Time {
	c.mu.Lock()
	defer c.mu.Unlock()
	return c.t
}

func (c *testStepClock) Advance(d time.Duration) {
	c.mu.Lock()
	defer c.mu.Unlock()
	c.t = c.t.Add(d)
}

type countingFailDoer struct {
	calls atomic.Int32
}

func (d *countingFailDoer) Do(*http.Request) (*http.Response, error) {
	d.calls.Add(1)
	return nil, errors.New("network down")
}

func waitUntil(t *testing.T, cond func() bool, msg string) {
	t.Helper()
	deadline := time.Now().Add(2 * time.Second)
	for !cond() {
		if time.Now().After(deadline) {
			t.Fatal(msg)
		}
		time.Sleep(5 * time.Millisecond)
	}
}

func TestGradesCacheOnlyFilterThrottleAndFailurePreservation(t *testing.T) {
	store := porttest.NewMemStore()
	clock := &testStepClock{t: time.Date(2026, 12, 10, 10, 0, 0, 0, time.Local)}
	score := 90.0
	if err := grades.SaveSnapshot(store, &grades.Snapshot{
		Version:  grades.SnapshotVersion,
		SyncedAt: clock.Now(),
		Summary: model.GradeSummary{
			CourseCount:  2,
			TotalCredits: 5.0,
			GPA:          3.5,
			StatsAt:      "2026-12-10 09:50:00",
		},
		Items: []model.GradeItem{
			{Term: "2025-2026-1", CourseCode: "C1", CourseName: "课程甲", Score: &score, ScoreText: "90", GPA: 4.0, Credit: 3.0, Passed: true},
			{Term: "2024-2025-2", CourseCode: "C2", CourseName: "课程乙", ScoreText: "不及格", GPA: 0, Credit: 2.0, Passed: false},
		},
	}); err != nil {
		t.Fatal(err)
	}

	doer := &countingFailDoer{}
	settings := desktop.DefaultSettings()
	settings.StudentID = "<学号>"
	settings.EduPassword = "<密码>"
	a := &desktopApp{
		settings:   settings,
		secure:     store,
		activeJobs: map[string]bool{},
		gradesSync: desktop.NewGradesSyncTracker(clock, desktop.DefaultGradesSyncInterval),
	}
	a.engine = desktop.NewEngine(app.Deps{
		Clock:      clock,
		Store:      store,
		HTTP:       doer,
		CASBaseURL: "http://127.0.0.1:1",
		JSBBaseURL: "http://127.0.0.1:1",
	}, app.CampusDeps{}, nil, a.currentSettings, nil)

	// 1. 启动缓存预加载：0 请求。
	a.loadCachedGradesSnapshot()
	if got := doer.calls.Load(); got != 0 {
		t.Fatalf("启动缓存读取不应发网络请求, got %d", got)
	}
	if !a.view.HasGrades || a.view.GradesReport.Summary.GPA != 3.5 {
		t.Fatalf("启动缓存读取未填充摘要: %+v", a.view)
	}

	// 2. 纯本地筛选：0 请求。
	a.filterGrades("2025-2026-1", false)
	waitUntil(t, func() bool {
		a.viewMu.RLock()
		defer a.viewMu.RUnlock()
		return a.view.GradesReport.Term == "2025-2026-1"
	}, "filterGrades 未更新筛选结果")
	if got := doer.calls.Load(); got != 0 {
		t.Fatalf("纯本地筛选不应发网络请求, got %d", got)
	}

	// 3. 首次进入「课程成绩」子视图：立即保留缓存，同时异步触发 1 次同步；同步失败保留旧数据并置错误。
	a.enterGradesSubview("2025-2026-1", false)
	waitUntil(t, func() bool {
		return doer.calls.Load() > 0 && !a.ensureGradesSync().InFlight()
	}, "首次进入应异步触发一次同步并结束")
	firstCalls := doer.calls.Load()

	a.viewMu.RLock()
	hasGrades := a.view.HasGrades
	errMsg := a.view.GradesError
	itemCount := len(a.view.GradesReport.Items)
	a.viewMu.RUnlock()
	if !hasGrades || itemCount != 1 || errMsg == "" {
		t.Fatalf("同步失败应保留旧缓存并展示错误: has=%v items=%d err=%q", hasGrades, itemCount, errMsg)
	}

	// 4. 5 分钟内再次进入：受节流限制，不发请求。
	clock.Advance(2 * time.Minute)
	a.enterGradesSubview("2025-2026-1", false)
	time.Sleep(30 * time.Millisecond)
	if got := doer.calls.Load(); got != firstCalls {
		t.Fatalf("5 分钟内再次进入应被节流: got=%d want=%d", got, firstCalls)
	}

	// 5. 手动刷新：永不受节流限制。
	a.refreshGrades("2025-2026-1", false)
	waitUntil(t, func() bool {
		return doer.calls.Load() > firstCalls && !a.ensureGradesSync().InFlight()
	}, "手动刷新应绕过节流触发同步")
}

func TestHandleEduAccountChangeClearsGradesAndSharedSession(t *testing.T) {
	store := porttest.NewMemStore()
	clock := &testStepClock{t: time.Date(2026, 12, 10, 10, 0, 0, 0, time.Local)}
	if err := timetable.SaveSnapshot(store, &timetable.Snapshot{
		Version:     timetable.SnapshotVersion,
		SyncedAt:    clock.Now(),
		Week1Monday: model.Date{Year: 2026, Month: 9, Day: 1},
		SlotTimes:   timetable.SlotTimes,
		LastWeek:    16,
		Cookies:     map[string]string{timetable.SessionCookie: "old"},
	}); err != nil {
		t.Fatal(err)
	}
	if err := grades.SaveSnapshot(store, &grades.Snapshot{
		Version:  grades.SnapshotVersion,
		SyncedAt: clock.Now(),
		Items:    []model.GradeItem{},
	}); err != nil {
		t.Fatal(err)
	}
	if err := jwauth.SaveSession(store, clock.Now(), map[string]string{jwauth.SessionCookie: "old"}); err != nil {
		t.Fatal(err)
	}

	prev := desktop.DefaultSettings()
	prev.StudentID = "<旧学号>"
	next := prev
	next.StudentID = "<新学号>"

	a := &desktopApp{
		settings:         next,
		secure:           store,
		activeJobs:       map[string]bool{},
		gradesSync:       desktop.NewGradesSyncTracker(clock, desktop.DefaultGradesSyncInterval),
		gradesTerm:       "2025-2026-1",
		gradesOnlyFailed: true,
		view: ui.MainWindowState{
			HasGrades:      true,
			GradesSyncedAt: "2026-12-10 10:00",
		},
	}
	a.engine = desktop.NewEngine(app.Deps{Clock: clock, Store: store}, app.CampusDeps{}, nil, a.currentSettings, nil)
	_, _ = a.gradesSync.TryBeginManual() // 模拟刚发生过同步，换账号后应清零节流

	a.handleEduAccountChange(prev, next)

	if _, err := store.Get(timetable.SnapshotStoreKey); err == nil {
		t.Fatal("换学号后应删除旧课表快照")
	}
	if _, err := store.Get(grades.SnapshotStoreKey); err == nil {
		t.Fatal("换学号后应删除旧成绩快照")
	}
	if _, err := store.Get(jwauth.SessionStoreKey); err == nil {
		t.Fatal("换学号后应清理共享教务会话")
	}
	if a.view.HasGrades || a.view.GradesSyncedAt != "" || a.gradesTerm != "" || a.gradesOnlyFailed {
		t.Fatalf("换学号后应清空内存成绩状态: view=%+v term=%q failed=%v", a.view, a.gradesTerm, a.gradesOnlyFailed)
	}
	if _, attempted := a.gradesSync.LastAttempt(); attempted {
		t.Fatal("换学号后应重置成绩同步节流状态")
	}
}

func TestTenSkillsCacheOnlyFilterThrottleAndFailurePreservation(t *testing.T) {
	store := porttest.NewMemStore()
	clock := &testStepClock{t: time.Date(2026, 12, 10, 10, 0, 0, 0, time.Local)}
	if err := tenskills.SaveSnapshot(store, &tenskills.Snapshot{
		Version:  tenskills.SnapshotVersion,
		SyncedAt: clock.Now(),
		Summary: model.TenSkillsSummary{
			BaseScore:   60,
			TotalScore:  85.5,
			MetCount:    4,
			ModuleCount: 5,
			Modules: []model.TenSkillsModule{
				{Key: "dy", Name: "德育", Bonus: 15, Total: 35, ScoreLine: 32, Met: true},
				{Key: "zy", Name: "智育", Bonus: 10.5, Total: 20.5, ScoreLine: 25, Met: false, Deficit: 4.5},
			},
		},
		RegularCount:  1,
		RequiredCount: 1,
		Items: []model.TenSkillsItem{
			{Kind: tenskills.KindRegular, Module: "德育", Direction: "加分", Name: "志愿服务", Score: 5, AwardedAt: "2026-10-01"},
			{Kind: tenskills.KindRequired, Module: "智育", Direction: "加分", Name: "必修讲座", Score: 10, AwardedAt: "2026-10-02"},
		},
	}); err != nil {
		t.Fatal(err)
	}

	doer := &countingFailDoer{}
	settings := desktop.DefaultSettings()
	settings.StudentID = "<学号>"
	settings.EduPassword = "<密码>"
	a := &desktopApp{
		settings:      settings,
		secure:        store,
		activeJobs:    map[string]bool{},
		tenSkillsSync: desktop.NewTenSkillsSyncTracker(clock, desktop.DefaultTenSkillsSyncInterval),
	}
	a.engine = desktop.NewEngine(app.Deps{
		Clock:      clock,
		Store:      store,
		HTTP:       doer,
		CASBaseURL: "http://127.0.0.1:1",
	}, app.CampusDeps{}, nil, a.currentSettings, nil)

	// 1. 启动缓存预加载：0 请求。
	a.loadCachedTenSkillsSnapshot()
	if got := doer.calls.Load(); got != 0 {
		t.Fatalf("启动缓存读取不应发网络请求, got %d", got)
	}
	if !a.view.HasTenSkills || a.view.TenSkillsReport.Summary.TotalScore != 85.5 || a.view.TenSkillsReport.Summary.MetCount != 4 {
		t.Fatalf("启动缓存读取未填充十项全能摘要: %+v", a.view)
	}

	// 2. 纯本地筛选：0 请求。
	a.filterTenSkills("德育", tenskills.KindRegular)
	waitUntil(t, func() bool {
		a.viewMu.RLock()
		defer a.viewMu.RUnlock()
		return a.view.TenSkillsReport.ModuleFilter == "德育" && len(a.view.TenSkillsReport.Items) == 1
	}, "filterTenSkills 未更新筛选结果")
	if got := doer.calls.Load(); got != 0 {
		t.Fatalf("纯本地筛选不应发网络请求, got %d", got)
	}

	// 3. 首次进入子视图：立即保留缓存，异步触发 1 次同步；同步失败保留旧数据并置错误。
	a.enterTenSkillsSubview("德育", tenskills.KindRegular)
	waitUntil(t, func() bool {
		return doer.calls.Load() > 0 && !a.ensureTenSkillsSync().InFlight()
	}, "首次进入应异步触发一次十项全能同步并结束")
	firstCalls := doer.calls.Load()

	a.viewMu.RLock()
	hasTS := a.view.HasTenSkills
	errMsg := a.view.TenSkillsError
	itemCount := len(a.view.TenSkillsReport.Items)
	a.viewMu.RUnlock()
	if !hasTS || itemCount != 1 || errMsg == "" {
		t.Fatalf("同步失败应保留旧缓存并展示错误: has=%v items=%d err=%q", hasTS, itemCount, errMsg)
	}

	// 4. 5 分钟内再次进入：受节流限制，不发请求。
	clock.Advance(2 * time.Minute)
	a.enterTenSkillsSubview("德育", tenskills.KindRegular)
	time.Sleep(30 * time.Millisecond)
	if got := doer.calls.Load(); got != firstCalls {
		t.Fatalf("5 分钟内再次进入应被节流: got=%d want=%d", got, firstCalls)
	}

	// 5. 手动刷新：永不受节流限制。
	a.refreshTenSkills("德育", tenskills.KindRegular)
	waitUntil(t, func() bool {
		return doer.calls.Load() > firstCalls && !a.ensureTenSkillsSync().InFlight()
	}, "手动刷新应绕过节流触发十项全能同步")
}

func TestClassroomCachedEnterPreferenceAndGenerationGuard(t *testing.T) {
	store := porttest.NewMemStore()
	now := time.Date(2026, 9, 16, 10, 30, 0, 0, time.Local)
	clock := &testStepClock{t: now}

	if err := timetable.SaveSnapshot(store, &timetable.Snapshot{
		Version:     timetable.SnapshotVersion,
		SyncedAt:    now,
		Week1Monday: model.Date{Year: 2026, Month: 9, Day: 7},
		SlotTimes:   timetable.SlotTimes,
		LastWeek:    18,
	}); err != nil {
		t.Fatal(err)
	}
	if err := classroom.SaveMeta(store, &classroom.MetaCache{
		Version:      classroom.MetaVersion,
		Term:         "2026-2027-1",
		PeriodModeID: classroom.DefaultPeriodModeID,
		Campuses: []model.ClassroomOption{
			{ID: "C1", Name: "白云校区"},
			{ID: "C2", Name: "天河校区"},
		},
		BuildingsByCampus: map[string][]model.ClassroomOption{
			"C1": {{ID: "B1", Name: "1号教学楼"}},
			"C2": {{ID: "B2", Name: "天河教学楼"}},
		},
		UpdatedAt: now,
	}); err != nil {
		t.Fatal(err)
	}

	doer := &countingFailDoer{}
	settings := desktop.DefaultSettings()
	settings.StudentID = "<学号>"
	settings.EduPassword = "<密码>"
	settingsStore := desktop.NewSettingsStore(store)
	a := &desktopApp{
		settings:   settings,
		store:      settingsStore,
		secure:     store,
		activeJobs: map[string]bool{},
	}
	a.engine = desktop.NewEngine(app.Deps{
		Clock:      clock,
		Store:      store,
		HTTP:       doer,
		CASBaseURL: "http://127.0.0.1:1",
		JSBBaseURL: "http://127.0.0.1:1",
	}, app.CampusDeps{}, nil, a.currentSettings, nil)

	// 1. 命中 classroom/meta 与教学楼缓存：进入子视图 0 网络请求，自动推导周次/节次并填充首个校区与楼栋。
	a.enterClassroomSubview()
	waitUntil(t, func() bool {
		a.viewMu.RLock()
		defer a.viewMu.RUnlock()
		return a.view.HasClassroomMeta && len(a.view.ClassroomBuildings) == 1 && !a.view.ClassroomMetaLoading && !a.view.ClassroomBuildingsLoading
	}, "进入空教室应从缓存加载元数据和默认校区楼栋")
	if got := doer.calls.Load(); got != 0 {
		t.Fatalf("命中空教室缓存不应发网络请求, got %d", got)
	}
	if a.view.ClassroomDefaults.Mode != classroom.ModeWeek || a.view.ClassroomDefaults.Week != 2 ||
		a.view.ClassroomDefaults.SlotCode != classroom.Slot0304 {
		t.Fatalf("默认查询条件异常: %+v", a.view.ClassroomDefaults)
	}

	// 2. 切换校区与楼栋应记忆到设置并自动切换楼栋列表（命中缓存仍为 0 请求）。
	a.changeClassroomCampus("C2")
	waitUntil(t, func() bool {
		a.viewMu.RLock()
		defer a.viewMu.RUnlock()
		return a.view.ClassroomBuildingsCampus == "C2" && len(a.view.ClassroomBuildings) == 1 && a.view.ClassroomBuildings[0].ID == "B2"
	}, "切换校区应更新楼栋列表")
	a.changeClassroomBuilding("C2", "B2")
	if cur := a.currentSettings(); cur.ClassroomCampusID != "C2" || cur.ClassroomBuildingID != "B2" {
		t.Fatalf("校区/楼栋偏好未记录到内存配置: %+v", cur)
	}
	if got := doer.calls.Load(); got != 0 {
		t.Fatalf("缓存内切换校区不应发网络请求, got %d", got)
	}

	// 3. 在途查询遇换账号（代次推进）：旧查询失败不得污染新状态。
	release := make(chan struct{})
	a.engine = desktop.NewEngine(app.Deps{
		Clock:      clock,
		Store:      store,
		HTTP:       blockingDoer{release},
		CASBaseURL: "http://127.0.0.1:1",
		JSBBaseURL: "http://127.0.0.1:1",
	}, app.CampusDeps{}, nil, a.currentSettings, nil)

	a.queryClassrooms(model.ClassroomQuery{CampusID: "C2", Week: 2, Weekday: 3, Slots: []string{classroom.Slot0304}})
	prev := a.currentSettings()
	next := prev
	next.StudentID = "<新学号>"
	a.handleEduAccountChange(prev, next)
	close(release)
	time.Sleep(40 * time.Millisecond)

	a.viewMu.RLock()
	crErr := a.view.ClassroomError
	hasMeta := a.view.HasClassroomMeta
	a.viewMu.RUnlock()
	if crErr != "" || hasMeta {
		t.Fatalf("换学号后旧空教室查询不得污染新状态: err=%q hasMeta=%v", crErr, hasMeta)
	}
}

func TestHandleEduAccountChangeClearsClassroomAndTenSkills(t *testing.T) {
	now := time.Date(2026, 12, 10, 10, 0, 0, 0, time.Local)
	clock := &testStepClock{t: now}

	t.Run("student ID change clears classroom meta, tenskills data and resets trackers", func(t *testing.T) {
		store := porttest.NewMemStore()
		_ = classroom.SaveMeta(store, &classroom.MetaCache{
			Version:   classroom.MetaVersion,
			Term:      "2026-2027-1",
			Campuses:  []model.ClassroomOption{{ID: "C1", Name: "白云校区"}},
			UpdatedAt: now,
		})
		_ = tenskills.SaveSnapshot(store, &tenskills.Snapshot{
			Version:  tenskills.SnapshotVersion,
			SyncedAt: now,
			Summary:  model.TenSkillsSummary{Modules: []model.TenSkillsModule{}},
			Items:    []model.TenSkillsItem{},
		})
		_ = tenskills.SaveSession(store, now, map[string]string{tenskills.SessionCookie: "old"})

		prev := desktop.DefaultSettings()
		prev.StudentID = "<旧学号>"
		next := prev
		next.StudentID = "<新学号>"

		a := &desktopApp{
			settings:        next,
			secure:          store,
			activeJobs:      map[string]bool{},
			gradesSync:      desktop.NewGradesSyncTracker(clock, desktop.DefaultGradesSyncInterval),
			tenSkillsSync:   desktop.NewTenSkillsSyncTracker(clock, desktop.DefaultTenSkillsSyncInterval),
			tenSkillsModule: "德育",
			tenSkillsKind:   tenskills.KindRegular,
			view: ui.MainWindowState{
				HasClassroomMeta:   true,
				HasClassroomReport: true,
				HasTenSkills:       true,
				TenSkillsSyncedAt:  "2026-12-10 10:00",
			},
		}
		a.engine = desktop.NewEngine(app.Deps{Clock: clock, Store: store}, app.CampusDeps{}, nil, a.currentSettings, nil)
		_, _ = a.tenSkillsSync.TryBeginManual()

		a.handleEduAccountChange(prev, next)

		for _, key := range []string{classroom.MetaStoreKey, tenskills.SnapshotStoreKey, tenskills.SessionStoreKey} {
			if _, err := store.Get(key); err == nil {
				t.Errorf("换学号后应删除 %s", key)
			}
		}
		if a.view.HasClassroomMeta || a.view.HasClassroomReport || a.view.HasTenSkills ||
			a.view.TenSkillsSyncedAt != "" || a.tenSkillsModule != "" || a.tenSkillsKind != "" || a.accountEpoch == 0 {
			t.Fatalf("换学号后应清空空教室与十项全能内存状态: view=%+v mod=%q kind=%q epoch=%d",
				a.view, a.tenSkillsModule, a.tenSkillsKind, a.accountEpoch)
		}
		if _, attempted := a.tenSkillsSync.LastAttempt(); attempted {
			t.Fatal("换学号后应重置十项全能节流状态")
		}
	})

	t.Run("password change clears sxqn session and resets tenskills tracker", func(t *testing.T) {
		store := porttest.NewMemStore()
		_ = jwauth.SaveSession(store, now, map[string]string{jwauth.SessionCookie: "old"})
		_ = tenskills.SaveSession(store, now, map[string]string{tenskills.SessionCookie: "old"})

		prev := desktop.DefaultSettings()
		prev.StudentID = "<学号>"
		prev.EduPassword = "<旧密码>"
		next := prev
		next.EduPassword = "<新密码>"

		a := &desktopApp{
			settings:      next,
			secure:        store,
			activeJobs:    map[string]bool{},
			gradesSync:    desktop.NewGradesSyncTracker(clock, desktop.DefaultGradesSyncInterval),
			tenSkillsSync: desktop.NewTenSkillsSyncTracker(clock, desktop.DefaultTenSkillsSyncInterval),
		}
		a.engine = desktop.NewEngine(app.Deps{Clock: clock, Store: store}, app.CampusDeps{}, nil, a.currentSettings, nil)
		_, _ = a.tenSkillsSync.TryBeginManual()

		a.handleEduAccountChange(prev, next)

		if _, err := store.Get(jwauth.SessionStoreKey); err == nil {
			t.Fatal("改密码后应清理 jw/session")
		}
		if _, err := store.Get(tenskills.SessionStoreKey); err == nil {
			t.Fatal("改密码后应清理 sxqn/session")
		}
		if _, attempted := a.tenSkillsSync.LastAttempt(); attempted {
			t.Fatal("改密码后应重置十项全能节流器")
		}
	})
}

func TestLibraryCacheOnlyThrottleRefreshAndFailurePreservation(t *testing.T) {
	store := porttest.NewMemStore()
	clock := &testStepClock{t: time.Date(2026, 12, 14, 10, 0, 0, 0, time.Local)}
	if err := library.SaveSnapshot(store, &library.Snapshot{
		Version:  library.SnapshotVersion,
		SyncedAt: clock.Now(),
		Loans: []model.LibraryLoan{
			{RenewRefcode: "R1", BookRefcode: "9001", Barcode: "<条码号>", Title: "示例图书", BorrowDate: "2026-12-01", DueDate: "2026-12-25", Renewable: true},
		},
		History: []model.LibraryBorrowHistoryItem{
			{BookRefcode: "9002", Barcode: "<历史条码>", Title: "历史示例书", BorrowDate: "2026-10-01", ReturnDate: "2026-10-20"},
		},
		Shelves: []model.LibraryShelf{
			{ID: "S1", Name: "专业书架", BookCount: 1, Items: []model.LibraryShelfItem{{ItemID: "I1", BookRefcode: "9001", Title: "示例图书"}}},
		},
	}); err != nil {
		t.Fatal(err)
	}

	doer := &countingFailDoer{}
	settings := desktop.DefaultSettings()
	settings.LibraryUser = "<图书馆账号>"
	settings.LibraryPassword = "<图书馆密码>"
	a := &desktopApp{
		settings:    settings,
		secure:      store,
		activeJobs:  map[string]bool{},
		librarySync: desktop.NewLibrarySyncTracker(clock, desktop.DefaultLibrarySyncInterval),
	}
	a.engine = desktop.NewEngine(app.Deps{
		Clock:          clock,
		Store:          store,
		HTTP:           doer,
		LibraryBaseURL: "http://127.0.0.1:1",
	}, app.CampusDeps{}, nil, a.currentSettings, nil)

	// 1. 启动只读预加载：0 请求。
	a.loadCachedLibrarySnapshot()
	if got := doer.calls.Load(); got != 0 {
		t.Fatalf("启动缓存预加载不应发网络请求, got %d", got)
	}
	if !a.view.HasLibraryLoans || !a.view.HasLibraryShelves || a.view.LibraryLoansReport.LoanCount != 1 {
		t.Fatalf("启动缓存预加载未填充借阅与书架: %+v", a.view)
	}

	// 2. 首次进入借阅/书架页签：立即保留缓存，异步触发 1 次同步；失败保留旧缓存并置脱敏错误。
	a.enterLibraryAccountTab()
	waitUntil(t, func() bool {
		return doer.calls.Load() > 0 && !a.ensureLibrarySync().InFlight()
	}, "首次进入应异步触发一次图书馆同步并结束")
	firstCalls := doer.calls.Load()

	a.viewMu.RLock()
	hasLoans := a.view.HasLibraryLoans
	hasShelves := a.view.HasLibraryShelves
	syncErr := a.view.LibrarySyncError
	a.viewMu.RUnlock()
	if !hasLoans || !hasShelves || syncErr == "" {
		t.Fatalf("同步失败应保留旧缓存并展示错误: loans=%v shelves=%v err=%q", hasLoans, hasShelves, syncErr)
	}

	// 3. 5 分钟内再次进入受节流，不发请求。
	clock.Advance(3 * time.Minute)
	a.enterLibraryAccountTab()
	time.Sleep(30 * time.Millisecond)
	if got := doer.calls.Load(); got != firstCalls {
		t.Fatalf("5 分钟内再次进入应被节流: got=%d want=%d", got, firstCalls)
	}

	// 4. 手动刷新绕过 5 分钟节流。
	a.refreshLibrary()
	waitUntil(t, func() bool {
		return doer.calls.Load() > firstCalls && !a.ensureLibrarySync().InFlight()
	}, "手动刷新应绕过节流触发同步")
}

func TestLibraryAndEduAccountChangeMutualIsolation(t *testing.T) {
	now := time.Date(2026, 12, 14, 10, 0, 0, 0, time.Local)
	clock := &testStepClock{t: now}

	t.Run("edu student ID change preserves library cache and view state", func(t *testing.T) {
		store := porttest.NewMemStore()
		_ = library.SaveSnapshot(store, &library.Snapshot{
			Version: library.SnapshotVersion, SyncedAt: now,
			Loans: []model.LibraryLoan{{Title: "保留图书"}}, History: []model.LibraryBorrowHistoryItem{}, Shelves: []model.LibraryShelf{},
		})
		_ = library.SaveSession(store, now, map[string]string{library.SessionCookie: "keep-lib"})

		prev := desktop.DefaultSettings()
		prev.StudentID = "<旧学号>"
		prev.LibraryUser = "<图书馆账号>"
		prev.LibraryPassword = "<图书馆密码>"
		next := prev
		next.StudentID = "<新学号>"

		a := &desktopApp{
			settings:    next,
			secure:      store,
			activeJobs:  map[string]bool{},
			librarySync: desktop.NewLibrarySyncTracker(clock, desktop.DefaultLibrarySyncInterval),
			view: ui.MainWindowState{
				HasLibraryLoans:   true,
				HasLibraryShelves: true,
				LibrarySyncedAt:   "2026-12-14 10:00",
				LibraryLoansReport: model.LibraryLoansReport{
					LoanCount: 1,
					Loans:     []model.LibraryLoan{{Title: "保留图书"}},
				},
			},
		}
		a.engine = desktop.NewEngine(app.Deps{Clock: clock, Store: store}, app.CampusDeps{}, nil, a.currentSettings, nil)

		a.handleEduAccountChange(prev, next)

		if _, err := store.Get(library.SnapshotStoreKey); err != nil {
			t.Fatalf("换教务学号不得删除图书馆快照: %v", err)
		}
		if _, err := store.Get(library.SessionStoreKey); err != nil {
			t.Fatalf("换教务学号不得删除图书馆会话: %v", err)
		}
		if !a.view.HasLibraryLoans || len(a.view.LibraryLoansReport.Loans) != 1 {
			t.Fatalf("换教务学号不得清空内存图书馆视图状态: %+v", a.view)
		}
	})

	t.Run("library user change clears library state without touching edu caches", func(t *testing.T) {
		store := porttest.NewMemStore()
		_ = timetable.SaveSnapshot(store, &timetable.Snapshot{
			Version: timetable.SnapshotVersion, SyncedAt: now,
			Week1Monday: model.Date{Year: 2026, Month: 9, Day: 7}, SlotTimes: timetable.SlotTimes, LastWeek: 18,
		})
		_ = jwauth.SaveSession(store, now, map[string]string{jwauth.SessionCookie: "keep-jw"})
		_ = library.SaveSnapshot(store, &library.Snapshot{
			Version: library.SnapshotVersion, SyncedAt: now,
			Loans: []model.LibraryLoan{}, History: []model.LibraryBorrowHistoryItem{}, Shelves: []model.LibraryShelf{},
		})
		_ = library.SaveSession(store, now, map[string]string{library.SessionCookie: "old-lib"})

		prev := desktop.DefaultSettings()
		prev.StudentID = "<学号>"
		prev.LibraryUser = "<旧图书馆账号>"
		next := prev
		next.LibraryUser = "<新图书馆账号>"

		a := &desktopApp{
			settings:    next,
			secure:      store,
			activeJobs:  map[string]bool{},
			librarySync: desktop.NewLibrarySyncTracker(clock, desktop.DefaultLibrarySyncInterval),
			view: ui.MainWindowState{
				HasToday:          true,
				HasLibraryLoans:   true,
				HasLibraryShelves: true,
				LibrarySyncedAt:   "2026-12-14 10:00",
			},
		}
		a.engine = desktop.NewEngine(app.Deps{Clock: clock, Store: store}, app.CampusDeps{}, nil, a.currentSettings, nil)
		_, _ = a.librarySync.TryBeginManual()

		a.handleLibraryAccountChange(prev, next)

		if _, err := store.Get(library.SnapshotStoreKey); err == nil {
			t.Fatal("换图书馆账号应删除 library/snapshot")
		}
		if _, err := store.Get(library.SessionStoreKey); err == nil {
			t.Fatal("换图书馆账号应删除 library/session")
		}
		if _, err := store.Get(timetable.SnapshotStoreKey); err != nil {
			t.Fatalf("换图书馆账号不得删除课表快照: %v", err)
		}
		if _, err := store.Get(jwauth.SessionStoreKey); err != nil {
			t.Fatalf("换图书馆账号不得删除教务会话: %v", err)
		}
		if !a.view.HasToday || a.view.HasLibraryLoans || a.view.HasLibraryShelves || a.libraryAccountEpoch == 0 {
			t.Fatalf("换图书馆账号视图状态异常: today=%v loans=%v epoch=%d", a.view.HasToday, a.view.HasLibraryLoans, a.libraryAccountEpoch)
		}
		if _, attempted := a.librarySync.LastAttempt(); attempted {
			t.Fatal("换图书馆账号应重置图书馆节流器")
		}
	})
}

type localNoRedirectDoer struct {
	client  *http.Client
	noRedir *http.Client
}

func newLocalNoRedirectDoer(c *http.Client) *localNoRedirectDoer {
	nr := *c
	nr.CheckRedirect = func(*http.Request, []*http.Request) error {
		return http.ErrUseLastResponse
	}
	return &localNoRedirectDoer{client: c, noRedir: &nr}
}

func (d *localNoRedirectDoer) Do(req *http.Request) (*http.Response, error) {
	return d.client.Do(req)
}

func (d *localNoRedirectDoer) DoNoRedirect(req *http.Request) (*http.Response, error) {
	return d.noRedir.Do(req)
}

func TestLibraryCoverCacheFetchDecodeAndFallbackInterception(t *testing.T) {
	var pngBuf bytes.Buffer
	img := image.NewRGBA(image.Rect(0, 0, 8, 12))
	img.Set(0, 0, color.RGBA{R: 20, G: 100, B: 200, A: 255})
	if err := png.Encode(&pngBuf, img); err != nil {
		t.Fatal(err)
	}

	var fallbackHits atomic.Int32
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch r.URL.Path {
		case "/cover":
			switch r.URL.Query().Get("isbn") {
			case "978-7-000-00001-1":
				http.Redirect(w, r, "/img/ok.png", http.StatusFound)
			default:
				http.Redirect(w, r, "/images/fengmian/index.jpg", http.StatusFound)
			}
		case "/img/ok.png":
			w.Header().Set("Content-Type", "image/png")
			_, _ = w.Write(pngBuf.Bytes())
		case "/images/fengmian/index.jpg":
			fallbackHits.Add(1)
			w.WriteHeader(http.StatusOK)
		default:
			http.NotFound(w, r)
		}
	}))
	defer srv.Close()

	a := &desktopApp{
		activeJobs:       map[string]bool{},
		libraryCovers:    newLibraryCoverCache(8),
		libraryCoverBase: srv.URL + "/cover",
	}
	a.engine = desktop.NewEngine(app.Deps{
		Clock: porttest.NewFakeClock(time.Date(2026, 12, 14, 10, 0, 0, 0, time.Local)),
		HTTP:  newLocalNoRedirectDoer(srv.Client()),
	}, app.CampusDeps{}, nil, a.currentSettings, nil)

	a.requestLibraryCover("978-7-000-00001-1")
	a.requestLibraryCover("000-0-000-00000-0")

	waitUntil(t, func() bool {
		bmp1, loading1 := a.lookupLibraryCover("978-7-000-00001-1")
		_, loading2 := a.lookupLibraryCover("000-0-000-00000-0")
		return !loading1 && bmp1 != nil && !loading2
	}, "有效封面应解码为 Bitmap 且无封面应结束加载")

	if bmp2, loading2 := a.lookupLibraryCover("000-0-000-00000-0"); bmp2 != nil || loading2 {
		t.Fatalf("fengmian/index.jpg 占位图应回落原生封面: bmp=%v loading=%v", bmp2 != nil, loading2)
	}
	if fallbackHits.Load() != 0 {
		t.Fatalf("命中 fengmian/index.jpg 后不得跟随请求占位图, hits=%d", fallbackHits.Load())
	}
}

func TestHandleElectricitySettingsChangeClearsSessionAndReport(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch r.URL.Path {
		case "/kddz/electricmeterpost/index":
			w.Header().Set("Content-Type", "application/json")
			_, _ = w.Write([]byte(`{"code":0,"data":{"wechatId":"QUFBQUFBQUFBQUFBQUFBQQ=="}}`))
		case "/kddz/electricmeterpost/electricMeterQuery":
			w.Header().Set("Content-Type", "application/json")
			_, _ = w.Write([]byte(`{"code":0,"data":{"querycode":"1","shengyu":"33.00","zhuangtai":"正常"}}`))
		default:
			http.NotFound(w, r)
		}
	}))
	defer srv.Close()

	clock := &testStepClock{t: time.Date(2026, 12, 22, 12, 0, 0, 0, time.Local)}
	seed := func(t *testing.T, s desktop.Settings) (*desktopApp, *porttest.MemStore) {
		t.Helper()
		store := porttest.NewMemStore()
		if err := store.Put(app.QydkczSessionKey, []byte(`{"version":1,"ticket":"<ticket>"}`)); err != nil {
			t.Fatal(err)
		}
		a := &desktopApp{
			settings:       s,
			secure:         store,
			activeJobs:     map[string]bool{},
			electricityErr: "旧错误",
		}
		a.engine = desktop.NewEngine(app.Deps{
			Clock:         clock,
			HTTP:          newLocalNoRedirectDoer(srv.Client()),
			DualStackHTTP: newLocalNoRedirectDoer(srv.Client()),
			Store:         store,
			QydkczBaseURL: srv.URL,
		}, app.CampusDeps{Clock: clock}, nil, a.currentSettings, nil)
		if err := a.engine.PollOnce(context.Background()); err != nil {
			t.Fatalf("预置旧电费报告失败: %v", err)
		}
		if !a.engine.Status().HasReport {
			t.Fatal("应已产生旧电费报告")
		}
		return a, store
	}

	base := desktop.DefaultSettings()
	base.StudentID = "<学号>"
	base.EduPassword = "<教务密码>"
	base.ElectricityProvider = model.ElectricityProviderQydkcz
	base.ElectricityRoom = "<楼栋>-<房间>"
	base.ElectricityOpenID = "fake-open-id"

	t.Run("wechat credential change clears session and identity cache and report", func(t *testing.T) {
		a, store := seed(t, base)
		if err := store.Put(app.QydkczIdentityKey, []byte(`{"version":1,"wechatUserId":"AAAAAAAAAAAAAAAAAAAAAA=="}`)); err != nil {
			t.Fatal(err)
		}
		next := base
		next.ElectricityOpenID = "fake-open-id-2"
		a.handleElectricitySettingsChange(base, next)

		if _, err := store.Get(app.QydkczSessionKey); err == nil {
			t.Fatal("变更微信 OpenID应清理 electricity/qydkcz_session")
		}
		if _, err := store.Get(app.QydkczIdentityKey); err == nil {
			t.Fatal("变更微信 OpenID应清理 electricity/qydkcz_identity")
		}
		if a.engine.Status().HasReport || a.electricityErr != "" {
			t.Fatalf("变更微信 OpenID应清空旧电费报告与错误: status=%+v err=%q", a.engine.Status(), a.electricityErr)
		}
	})

	t.Run("provider switch clears session and memory report", func(t *testing.T) {
		a, store := seed(t, base)
		next := base
		next.ElectricityProvider = model.ElectricityProviderWanxiao
		a.handleElectricitySettingsChange(base, next)

		if _, err := store.Get(app.QydkczSessionKey); err == nil {
			t.Fatal("切换电费楼栋应清理 electricity/qydkcz_session")
		}
		if a.engine.Status().HasReport || a.electricityErr != "" {
			t.Fatalf("切换电费楼栋应清空旧电费报告与错误: status=%+v err=%q", a.engine.Status(), a.electricityErr)
		}
	})

	t.Run("room change clears session and memory report", func(t *testing.T) {
		a, store := seed(t, base)
		next := base
		next.ElectricityRoom = "<楼栋>-<新房间>"
		a.handleElectricitySettingsChange(base, next)

		if _, err := store.Get(app.QydkczSessionKey); err == nil {
			t.Fatal("变更房间号应清理 electricity/qydkcz_session")
		}
		if a.engine.Status().HasReport {
			t.Fatal("变更房间号应清空内存旧电费报告")
		}
	})

	t.Run("unrelated setting keeps session and report", func(t *testing.T) {
		a, store := seed(t, base)
		next := base
		next.ThemeMode = desktop.ThemeDark
		a.handleElectricitySettingsChange(base, next)

		if _, err := store.Get(app.QydkczSessionKey); err != nil {
			t.Fatalf("修改主题不应清理 qydkcz 会话: %v", err)
		}
		if !a.engine.Status().HasReport {
			t.Fatal("修改主题不应清空电费报告")
		}
	})
}
