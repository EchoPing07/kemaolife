package desktop_test

import (
	"encoding/json"
	"testing"
	"time"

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

func TestLibrarySyncTrackerThrottleManualResetAndIndependence(t *testing.T) {
	clock := &stepClock{t: time.Date(2026, 12, 14, 10, 0, 0, 0, time.Local)}
	libTracker := desktop.NewLibrarySyncTracker(clock, 0)
	tsTracker := desktop.NewTenSkillsSyncTracker(clock, 0)

	// 1. 缺图书馆凭据时不触发，也不占用节流窗口。
	if _, ok := libTracker.TryBeginAuto(false); ok {
		t.Fatal("未配置图书馆凭据不应触发自动同步")
	}
	if _, attempted := libTracker.LastAttempt(); attempted {
		t.Fatal("跳过缺凭据时不应记录尝试时间")
	}

	// 2. 与十项全能节流器完全独立。
	tsGen, ok := tsTracker.TryBeginAuto(true)
	if !ok {
		t.Fatal("十项全能首次自动同步应放行")
	}
	tsTracker.Finish(tsGen)

	gen1, ok := libTracker.TryBeginAuto(true)
	if !ok {
		t.Fatal("图书馆首次进入应独立放行自动同步")
	}
	if !libTracker.InFlight() {
		t.Fatal("开始后应处于 InFlight")
	}

	// 3. 在途期间防并发。
	if _, ok := libTracker.TryBeginAuto(true); ok {
		t.Fatal("在途期间不应重复触发自动同步")
	}
	if _, ok := libTracker.TryBeginManual(); ok {
		t.Fatal("在途期间不应重复触发手动同步")
	}

	libTracker.Finish(gen1)
	if libTracker.InFlight() {
		t.Fatal("Finish 后应退出 InFlight")
	}

	// 4. 5 分钟内不重复自动触发。
	clock.Advance(4*time.Minute + 59*time.Second)
	if _, ok := libTracker.TryBeginAuto(true); ok {
		t.Fatal("未满 5 分钟不应再次自动触发")
	}

	// 5. 到达 5 分钟后恢复自动触发。
	clock.Advance(1 * time.Second)
	gen2, ok := libTracker.TryBeginAuto(true)
	if !ok || gen2 != gen1 {
		t.Fatalf("超过 5 分钟应允许自动同步, ok=%v gen=%d", ok, gen2)
	}
	libTracker.Finish(gen2)

	// 6. 手动刷新绕过节流，并刷新节流计时起点。
	clock.Advance(15 * time.Second)
	gen3, ok := libTracker.TryBeginManual()
	if !ok {
		t.Fatal("手动刷新不应受 5 分钟节流限制")
	}
	libTracker.Finish(gen3)

	clock.Advance(4 * time.Minute)
	if _, ok := libTracker.TryBeginAuto(true); ok {
		t.Fatal("手动刷新后 4 分钟内不应再自动触发")
	}

	// 7. Reset 推进代次并清零节流；旧代次 Finish 不清掉新代次 InFlight。
	gen4, ok := libTracker.TryBeginManual()
	if !ok {
		t.Fatal("手动刷新应放行")
	}
	newGen := libTracker.Reset()
	if newGen == gen4 {
		t.Fatal("Reset 应推进代次")
	}
	if libTracker.InFlight() {
		t.Fatal("Reset 后不应处于 InFlight")
	}
	if _, attempted := libTracker.LastAttempt(); attempted {
		t.Fatal("Reset 后应清空上次尝试时间")
	}
	gen5, ok := libTracker.TryBeginAuto(true)
	if !ok || gen5 != newGen {
		t.Fatalf("Reset 后应立即允许自动同步, ok=%v gen=%d want=%d", ok, gen5, newGen)
	}
	libTracker.Finish(gen4)
	if !libTracker.InFlight() {
		t.Fatal("旧代次 Finish 不得清掉新代次 InFlight")
	}
	libTracker.Finish(gen5)
	if libTracker.InFlight() {
		t.Fatal("当前代次 Finish 应清掉 InFlight")
	}
}

func seedLibraryCaches(t *testing.T, store *porttest.MemStore, now time.Time) {
	t.Helper()
	if err := library.SaveSnapshot(store, &library.Snapshot{
		Version:  library.SnapshotVersion,
		SyncedAt: now,
		Loans:    []model.LibraryLoan{},
		History:  []model.LibraryBorrowHistoryItem{},
		Shelves:  []model.LibraryShelf{},
	}); err != nil {
		t.Fatal(err)
	}
	if err := library.SaveSession(store, now, map[string]string{library.SessionCookie: "old-lib-sess"}); err != nil {
		t.Fatal(err)
	}
}

func TestClearLibraryAccountDataAndEduIsolation(t *testing.T) {
	now := time.Date(2026, 12, 14, 10, 0, 0, 0, time.Local)
	clock := &stepClock{t: now}

	t.Run("library user change clears library snapshot & session without touching edu data", func(t *testing.T) {
		store := porttest.NewMemStore()
		seedAcademicCaches(t, store, now)
		seedLibraryCaches(t, store, now)

		libTracker := desktop.NewLibrarySyncTracker(clock, 0)
		g, _ := libTracker.TryBeginManual()
		libTracker.Finish(g)

		desktop.ClearLibraryAccountData(store, true, false, libTracker)

		for _, key := range []string{library.SnapshotStoreKey, library.SessionStoreKey} {
			if _, err := store.Get(key); err == nil {
				t.Errorf("切换图书馆账号后应删除 %s", key)
			}
		}
		if _, attempted := libTracker.LastAttempt(); attempted {
			t.Error("切换图书馆账号后应重置图书馆节流器")
		}
		// 教务缓存全部完好。
		for _, eduKey := range []string{
			timetable.SnapshotStoreKey,
			grades.SnapshotStoreKey,
			jwauth.SessionStoreKey,
			classroom.MetaStoreKey,
			tenskills.SnapshotStoreKey,
			tenskills.SessionStoreKey,
		} {
			if _, err := store.Get(eduKey); err != nil {
				t.Errorf("修改图书馆账号不得清除教务键 %s: %v", eduKey, err)
			}
		}
	})

	t.Run("library password change clears only session and resets tracker", func(t *testing.T) {
		store := porttest.NewMemStore()
		seedAcademicCaches(t, store, now)
		seedLibraryCaches(t, store, now)

		libTracker := desktop.NewLibrarySyncTracker(clock, 0)
		g, _ := libTracker.TryBeginManual()
		libTracker.Finish(g)

		desktop.ClearLibraryAccountData(store, false, true, libTracker)

		if _, err := store.Get(library.SessionStoreKey); err == nil {
			t.Error("改图书馆密码后应删除 library/session")
		}
		if _, err := store.Get(library.SnapshotStoreKey); err != nil {
			t.Errorf("仅改图书馆密码应保留 library/snapshot: %v", err)
		}
		if _, attempted := libTracker.LastAttempt(); attempted {
			t.Error("改图书馆密码后应重置图书馆节流器")
		}
		if _, err := store.Get(jwauth.SessionStoreKey); err != nil {
			t.Errorf("改图书馆密码不得清除教务会话: %v", err)
		}
	})

	t.Run("edu student ID change does not wipe library data", func(t *testing.T) {
		store := porttest.NewMemStore()
		seedAcademicCaches(t, store, now)
		seedLibraryCaches(t, store, now)

		gr := desktop.NewGradesSyncTracker(clock, 0)
		ts := desktop.NewTenSkillsSyncTracker(clock, 0)

		desktop.ClearEduAccountData(store, true, false, gr, ts)

		for _, key := range []string{library.SnapshotStoreKey, library.SessionStoreKey} {
			if _, err := store.Get(key); err != nil {
				t.Errorf("换教务学号不得清除图书馆键 %s: %v", key, err)
			}
		}
	})
}

func TestSettingsLibraryCredentialsRoundTripAndFormMasking(t *testing.T) {
	inner := porttest.NewMemStore()
	if err := inner.Put(desktop.ConfigStoreKey, []byte(`{"studentId":"<学号>"}`)); err != nil {
		t.Fatal(err)
	}
	store := desktop.NewSettingsStore(inner)
	loaded, err := store.Load()
	if err != nil {
		t.Fatal(err)
	}
	if loaded.LibraryUser != "" || loaded.LibraryPassword != "" {
		t.Fatalf("老配置图书馆字段应为空: %+v", loaded)
	}

	// 保存独立图书馆凭据。
	loaded.LibraryUser = "<图书馆账号>"
	loaded.LibraryPassword = "<图书馆密码>"
	if _, err := store.Save(loaded); err != nil {
		t.Fatal(err)
	}
	reloaded, err := store.Load()
	if err != nil {
		t.Fatal(err)
	}
	if reloaded.LibraryUser != "<图书馆账号>" || reloaded.LibraryPassword != "<图书馆密码>" {
		t.Fatalf("图书馆凭据往返失败: %+v", reloaded)
	}

	cfg := reloaded.LibraryConfig()
	if cfg.LibraryUser != "<图书馆账号>" || cfg.LibraryPassword != "<图书馆密码>" {
		t.Fatalf("LibraryConfig() = %+v", cfg)
	}

	// ToSettingsForm 回显账号但不回显明文密码（P5）。
	form := desktop.ToSettingsForm(reloaded)
	if form.LibraryUser != "<图书馆账号>" || form.LibraryPassword != "" {
		t.Fatalf("ToSettingsForm 异常: user=%q pass=%q", form.LibraryUser, form.LibraryPassword)
	}

	// ParseSettingsResult: 密码留空保持原密码；非空则更新；清空账号时同步清密码。
	res := desktop.SettingsResult{
		StudentID:        reloaded.StudentID,
		LibraryUser:      "  <图书馆账号>  ",
		LibraryPassword:  "",
		PollSeconds:      "14400",
		CampusProbeSecs:  "120",
		BalanceThreshold: "10",
		DaysThreshold:    "3",
		QuietFrom:        "23",
		QuietTo:          "7",
	}
	next, err := desktop.ParseSettingsResult(res, reloaded)
	if err != nil {
		t.Fatal(err)
	}
	if next.LibraryUser != "<图书馆账号>" || next.LibraryPassword != "<图书馆密码>" {
		t.Fatalf("留空密码应保留原值: %+v", next)
	}

	res.LibraryPassword = "<新图书馆密码>"
	next2, err := desktop.ParseSettingsResult(res, next)
	if err != nil {
		t.Fatal(err)
	}
	if next2.LibraryPassword != "<新图书馆密码>" {
		t.Fatalf("填写新密码应覆盖: %q", next2.LibraryPassword)
	}

	res.LibraryUser = ""
	res.LibraryPassword = ""
	next3, err := desktop.ParseSettingsResult(res, next2)
	if err != nil {
		t.Fatal(err)
	}
	if next3.LibraryUser != "" || next3.LibraryPassword != "" {
		t.Fatalf("清空图书馆账号后应同步清空密码: user=%q pass=%q", next3.LibraryUser, next3.LibraryPassword)
	}

	// 空字段 JSON 省略，不污染旧配置键。
	if _, err := store.Save(next3); err != nil {
		t.Fatal(err)
	}
	raw, err := inner.Get(desktop.ConfigStoreKey)
	if err != nil {
		t.Fatal(err)
	}
	var fields map[string]json.RawMessage
	if err := json.Unmarshal(raw, &fields); err != nil {
		t.Fatal(err)
	}
	if _, ok := fields["libraryUser"]; ok {
		t.Errorf("空 libraryUser 应省略: %s", raw)
	}
	if _, ok := fields["libraryPassword"]; ok {
		t.Errorf("空 libraryPassword 应省略: %s", raw)
	}
}
