//go:build windows

package main

import (
	"context"
	"errors"
	"net/http"
	"sync"
	"sync/atomic"
	"testing"
	"time"

	"github.com/EchoPing07/kemaolife/cmd/kemaolife-desktop/ui"
	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core/classroom"
	"github.com/EchoPing07/kemaolife/internal/core/grades"
	"github.com/EchoPing07/kemaolife/internal/core/jwauth"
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
	if form.StudentID != settings.StudentID || form.PollSeconds != settings.PollSeconds {
		t.Errorf("设置页未回显生效配置: %+v", form)
	}
	if !form.WiredOnly {
		t.Error("设置页应回显「仅有线自动认证」开关")
	}
	if form.EduPassword != "" || form.CampusPassword != "" {
		t.Errorf("设置表单不得回显明文密码: edu=%q campus=%q", form.EduPassword, form.CampusPassword)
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
