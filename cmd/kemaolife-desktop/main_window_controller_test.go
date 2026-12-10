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
	"github.com/EchoPing07/kemaolife/internal/core/grades"
	"github.com/EchoPing07/kemaolife/internal/core/jwauth"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/porttest"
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
