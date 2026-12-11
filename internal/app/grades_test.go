package app_test

import (
	"context"
	"io"
	"net/http"
	"strings"
	"testing"
	"time"

	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core/grades"
	"github.com/EchoPing07/kemaolife/internal/core/jwauth"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/porttest"
	"github.com/EchoPing07/kemaolife/internal/core/timetable"
)

func seedGradesSnapshot(t *testing.T, store *porttest.MemStore) {
	t.Helper()
	score := 72.0
	snap := &grades.Snapshot{
		Version:  grades.SnapshotVersion,
		SyncedAt: time.Date(2026, 12, 9, 18, 0, 0, 0, time.Local),
		Summary: model.GradeSummary{
			CourseCount:  2,
			TotalCredits: 5.0,
			GPA:          2.4,
		},
		Items: []model.GradeItem{
			{Term: "2025-2026-1", CourseCode: "OLD1", CourseName: "旧成绩甲", Score: &score, ScoreText: "72", GPA: 2.2, Credit: 3.0, Passed: true},
			{Term: "2024-2025-2", CourseCode: "OLD2", CourseName: "旧成绩乙", ScoreText: "不及格", GPA: 0, Credit: 2.0, Passed: false},
		},
	}
	if err := grades.SaveSnapshot(store, snap); err != nil {
		t.Fatal(err)
	}
}

func TestSyncGradesAndSharedJWSessionReuse(t *testing.T) {
	clock := testClock()
	deps, store, _ := testDeps(clock)
	fake := newFakeSchool(t)
	deps.HTTP = fake.client
	deps.CASBaseURL = fake.casURL
	deps.JSBBaseURL = fake.jsbURL

	// 1. 先同步课表：完成 1 次 CAS 登录，并写入共享会话 jw/session。
	if _, err := app.SyncTimetable(context.Background(), deps, testConfig()); err != nil {
		t.Fatalf("SyncTimetable: %v", err)
	}
	if got := fake.loginCount.Load(); got != 1 {
		t.Fatalf("SyncTimetable 后 loginCount = %d, want 1", got)
	}

	// 2. 紧接着同步成绩：复用共享会话，不应再走一次 CAS 登录。
	res, err := app.SyncGrades(context.Background(), deps, testConfig())
	if err != nil {
		t.Fatalf("SyncGrades: %v", err)
	}
	if got := fake.loginCount.Load(); got != 1 {
		t.Errorf("SyncGrades 应复用共享教务会话而不重新登录, loginCount = %d", got)
	}
	if res.ItemCount != 2 || res.CourseCount != 2 || res.TotalCredits != 5.0 || res.GPA != 3.6 {
		t.Errorf("GradeSyncResult = %+v", res)
	}

	// 3. 反向验证：清掉旧课表快照后只保留 jw/session，SyncTimetable 也应复用共享会话。
	if err := store.Delete(timetable.SnapshotStoreKey); err != nil {
		t.Fatal(err)
	}
	if _, err := app.SyncTimetable(context.Background(), deps, testConfig()); err != nil {
		t.Fatalf("SyncTimetable 复用 jw/session: %v", err)
	}
	if got := fake.loginCount.Load(); got != 1 {
		t.Errorf("SyncTimetable 应复用 jw/session 而不重新登录, loginCount = %d", got)
	}
}

func TestSyncGradesCompatWithLegacyTimetableSnapshotCookies(t *testing.T) {
	clock := testClock()
	deps, store, _ := testDeps(clock)
	fake := newFakeSchool(t)
	deps.HTTP = fake.client
	deps.CASBaseURL = fake.casURL
	deps.JSBBaseURL = fake.jsbURL

	// 只有旧课表快照里的有效 Cookie、尚未写入 jw/session 时，SyncGrades 应无缝复用。
	snap := &timetable.Snapshot{
		Version:     timetable.SnapshotVersion,
		SyncedAt:    clock.Now(),
		Week1Monday: model.Date{Year: 2026, Month: 8, Day: 31},
		SlotTimes:   timetable.SlotTimes,
		LastWeek:    16,
		Cookies:     map[string]string{timetable.SessionCookie: "sess-1", timetable.ServerCookie: "srv-1"},
	}
	if err := timetable.SaveSnapshot(store, snap); err != nil {
		t.Fatal(err)
	}

	if _, err := app.SyncGrades(context.Background(), deps, testConfig()); err != nil {
		t.Fatalf("SyncGrades: %v", err)
	}
	if got := fake.loginCount.Load(); got != 0 {
		t.Errorf("兼容复用旧课表快照 Cookie 不应触发 CAS 登录, loginCount = %d", got)
	}
	if cookies, err := jwauth.LoadSession(store); err != nil || cookies[jwauth.SessionCookie] != "sess-1" {
		t.Errorf("SyncGrades 成功后应补写 jw/session: cookies=%v err=%v", cookies, err)
	}
}

func TestSyncGradesReloginsOnMidSyncStub3002(t *testing.T) {
	clock := testClock()
	deps, store, _ := testDeps(clock)
	fake := newFakeSchool(t)
	deps.HTTP = fake.client
	deps.CASBaseURL = fake.casURL
	deps.JSBBaseURL = fake.jsbURL

	// 写入失效共享会话（探活时走 stub，或者 IsAlive 过后在 cjcx_list 刚好过期）
	calls := 0
	fake.gradesHandler = func(w http.ResponseWriter, r *http.Request) {
		calls++
		if calls == 1 {
			_, _ = io.WriteString(w, expiredSessionStub)
			return
		}
		_, _ = io.WriteString(w, fakeGradesJSON)
	}
	if err := jwauth.SaveSession(store, clock.Now(), map[string]string{
		jwauth.SessionCookie: "sess-1",
		jwauth.ServerCookie:  "srv-1",
	}); err != nil {
		t.Fatal(err)
	}

	res, err := app.SyncGrades(context.Background(), deps, testConfig())
	if err != nil {
		t.Fatalf("SyncGrades 遇到 3002 桩页应自动重登一次并成功: %v", err)
	}
	if res.ItemCount != 2 || fake.loginCount.Load() != 1 {
		t.Errorf("res=%+v loginCount=%d", res, fake.loginCount.Load())
	}
}

func TestGetGradesRefreshFirstFallsBackToOldSnapshot(t *testing.T) {
	clock := testClock()
	deps, store, _ := testDeps(clock)
	deps.HTTP = failingHTTP{}
	seedGradesSnapshot(t, store)

	res, err := app.GetGrades(context.Background(), deps, testConfig(), app.GradesFilter{}, app.RefreshFirst)
	if err != nil {
		t.Fatalf("有旧快照时 RefreshFirst 不应失败: %v", err)
	}
	if !res.Stale {
		t.Error("刷新失败时 Stale 必须为 true")
	}
	wantSynced := time.Date(2026, 12, 9, 18, 0, 0, 0, time.Local)
	if !res.SyncedAt.Equal(wantSynced) {
		t.Errorf("SyncedAt = %v, want %v", res.SyncedAt, wantSynced)
	}
	if res.Report.TermCourseCount != 2 || res.Report.Items[0].CourseName != "旧成绩甲" {
		t.Errorf("应返回旧快照数据: %+v", res.Report)
	}
}

func TestGetGradesRefreshFirstWithoutSnapshotFails(t *testing.T) {
	deps, _, _ := testDeps(testClock())
	deps.HTTP = failingHTTP{}

	_, err := app.GetGrades(context.Background(), deps, testConfig(), app.GradesFilter{}, app.RefreshFirst)
	if model.CodeOf(err) != model.CodeNetworkDown {
		t.Errorf("code = %d, want %d", model.CodeOf(err), model.CodeNetworkDown)
	}
}

func TestGetGradesCacheOnlySemantics(t *testing.T) {
	deps, store, _ := testDeps(testClock())
	spy := &countingFailHTTP{}
	deps.HTTP = spy

	// 1. 无快照 -> 3001（先刷新一次）
	_, err := app.GetGrades(context.Background(), deps, testConfig(), app.GradesFilter{}, app.CacheOnly)
	if model.CodeOf(err) != model.CodeCredentialMissing {
		t.Errorf("无快照 code = %d, want %d", model.CodeOf(err), model.CodeCredentialMissing)
	}
	if spy.calls != 0 {
		t.Errorf("CacheOnly 不应发请求: calls=%d", spy.calls)
	}

	// 2. 损坏快照 -> 3003
	if err := store.Put(grades.SnapshotStoreKey, []byte("not json")); err != nil {
		t.Fatal(err)
	}
	_, err = app.GetGrades(context.Background(), deps, testConfig(), app.GradesFilter{}, app.CacheOnly)
	if model.CodeOf(err) != model.CodeSnapshotMissing {
		t.Errorf("损坏快照 code = %d, want %d", model.CodeOf(err), model.CodeSnapshotMissing)
	}
	if !strings.Contains(model.MessageOf(err), "重新同步") {
		t.Errorf("应提示重新同步: %q", model.MessageOf(err))
	}

	// 3. 版本不匹配 -> 3003
	if err := grades.SaveSnapshot(store, &grades.Snapshot{
		Version:  grades.SnapshotVersion + 1,
		SyncedAt: testClock().Now(),
		Items:    []model.GradeItem{},
	}); err != nil {
		t.Fatal(err)
	}
	_, err = app.GetGrades(context.Background(), deps, testConfig(), app.GradesFilter{}, app.CacheOnly)
	if model.CodeOf(err) != model.CodeSnapshotMissing {
		t.Errorf("版本不匹配 code = %d, want %d", model.CodeOf(err), model.CodeSnapshotMissing)
	}

	// 4. 正常快照：不要求 HTTP 端口，支持按学期与及格状态筛选，Stale 恒 false
	seedGradesSnapshot(t, store)
	deps.HTTP = nil
	res, err := app.GetGrades(context.Background(), deps, testConfig(), app.GradesFilter{OnlyFailed: true}, app.CacheOnly)
	if err != nil {
		t.Fatalf("CacheOnly 查询失败: %v", err)
	}
	if res.Stale {
		t.Error("CacheOnly 的 Stale 必须为 false")
	}
	if res.Report.TermCourseCount != 1 || res.Report.Items[0].CourseName != "旧成绩乙" {
		t.Errorf("筛选结果不符: %+v", res.Report)
	}

	// 仅看及格：只留通过课程
	passed, err := app.GetGrades(context.Background(), deps, testConfig(), app.GradesFilter{OnlyPassed: true}, app.CacheOnly)
	if err != nil {
		t.Fatalf("仅看及格查询失败: %v", err)
	}
	if passed.Report.TermCourseCount != 1 || passed.Report.Items[0].CourseName != "旧成绩甲" {
		t.Errorf("仅看及格筛选结果不符: %+v", passed.Report)
	}
	if !passed.Report.OnlyPassed || passed.Report.OnlyFailed {
		t.Errorf("筛选标记未回显: %+v", passed.Report)
	}

	// 两个互斥筛选同时开启 -> 2001
	_, err = app.GetGrades(context.Background(), deps, testConfig(),
		app.GradesFilter{OnlyFailed: true, OnlyPassed: true}, app.CacheOnly)
	if model.CodeOf(err) != model.CodeInvalidArgument {
		t.Errorf("互斥筛选 code = %d, want %d", model.CodeOf(err), model.CodeInvalidArgument)
	}

	// 5. 非法 CacheOption -> 2001
	if _, err := app.GetGrades(context.Background(), deps, testConfig(), app.GradesFilter{}, app.CacheOption(99)); model.CodeOf(err) != model.CodeInvalidArgument {
		t.Errorf("非法 CacheOption code = %d, want 2001", model.CodeOf(err))
	}
}

func TestClearGradesDataClearsSnapshotAndSession(t *testing.T) {
	deps, store, _ := testDeps(testClock())
	seedGradesSnapshot(t, store)
	if err := jwauth.SaveSession(store, testClock().Now(), map[string]string{jwauth.SessionCookie: "s1"}); err != nil {
		t.Fatal(err)
	}

	if err := app.ClearGradesData(store); err != nil {
		t.Fatalf("ClearGradesData: %v", err)
	}
	if _, err := app.GetGrades(context.Background(), deps, testConfig(), app.GradesFilter{}, app.CacheOnly); model.CodeOf(err) != model.CodeCredentialMissing {
		t.Errorf("清理后 GetGrades CacheOnly code = %d, want 3001", model.CodeOf(err))
	}
	if _, err := jwauth.LoadSession(store); err == nil {
		t.Error("清理后共享会话应已被清空")
	}
}
