package desktop_test

import (
	"encoding/json"
	"testing"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/classroom"
	"github.com/EchoPing07/kemaolife/internal/core/grades"
	"github.com/EchoPing07/kemaolife/internal/core/jwauth"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/porttest"
	"github.com/EchoPing07/kemaolife/internal/core/tenskills"
	"github.com/EchoPing07/kemaolife/internal/core/timetable"
	"github.com/EchoPing07/kemaolife/internal/desktop"
)

func TestTenSkillsSyncTrackerAutoThrottleResetAndIndependence(t *testing.T) {
	clock := &stepClock{t: time.Date(2026, 12, 10, 9, 0, 0, 0, time.Local)}
	tsTracker := desktop.NewTenSkillsSyncTracker(clock, 0)
	grTracker := desktop.NewGradesSyncTracker(clock, 0)

	// 1. 缺凭据时不触发，也不占用节流窗口。
	if _, ok := tsTracker.TryBeginAuto(false); ok {
		t.Fatal("未配置教务凭据不应触发十项全能自动同步")
	}
	if _, attempted := tsTracker.LastAttempt(); attempted {
		t.Fatal("跳过缺凭据时不应记录尝试时间")
	}

	// 2. 与成绩节流器完全独立：触发成绩同步不得影响十项全能首次自动放行。
	grGen, ok := grTracker.TryBeginAuto(true)
	if !ok {
		t.Fatal("成绩首次自动同步应放行")
	}
	grTracker.Finish(grGen)

	gen1, ok := tsTracker.TryBeginAuto(true)
	if !ok {
		t.Fatal("十项全能首次进入应独立放行自动同步")
	}
	if !tsTracker.InFlight() {
		t.Fatal("开始后应处于 InFlight")
	}

	// 3. 在途期间防并发。
	if _, ok := tsTracker.TryBeginAuto(true); ok {
		t.Fatal("在途期间不应重复触发自动同步")
	}
	if _, ok := tsTracker.TryBeginManual(); ok {
		t.Fatal("在途期间不应重复触发手动同步")
	}

	tsTracker.Finish(gen1)
	if tsTracker.InFlight() {
		t.Fatal("Finish 后应退出 InFlight")
	}

	// 4. 未满 5 分钟节流窗口内不重复自动触发。
	clock.Advance(4*time.Minute + 59*time.Second)
	if _, ok := tsTracker.TryBeginAuto(true); ok {
		t.Fatal("未超过 5 分钟节流间隔不应自动触发")
	}

	// 5. 到达 5 分钟后恢复自动触发。
	clock.Advance(1 * time.Second)
	gen2, ok := tsTracker.TryBeginAuto(true)
	if !ok || gen2 != gen1 {
		t.Fatalf("超过 5 分钟应允许自动同步, ok=%v gen=%d", ok, gen2)
	}
	tsTracker.Finish(gen2)

	// 6. 手动刷新永不受节流限制，并刷新节流计时起点。
	clock.Advance(10 * time.Second)
	gen3, ok := tsTracker.TryBeginManual()
	if !ok {
		t.Fatal("手动刷新不应受 5 分钟节流限制")
	}
	tsTracker.Finish(gen3)

	clock.Advance(4 * time.Minute)
	if _, ok := tsTracker.TryBeginAuto(true); ok {
		t.Fatal("手动刷新后 4 分钟内不应再自动触发")
	}

	// 7. Reset 后旧代次 Finish 不影响新代次，且清零节流记录。
	gen4, ok := tsTracker.TryBeginManual()
	if !ok {
		t.Fatal("手动刷新应放行")
	}
	newGen := tsTracker.Reset()
	if newGen == gen4 {
		t.Fatal("Reset 应推进代次")
	}
	tsTracker.Finish(gen4)
	if tsTracker.InFlight() {
		t.Fatal("Reset 后不应处于 InFlight")
	}
	if _, attempted := tsTracker.LastAttempt(); attempted {
		t.Fatal("Reset 后应清空上次尝试时间")
	}
	gen5, ok := tsTracker.TryBeginAuto(true)
	if !ok || gen5 != newGen {
		t.Fatalf("Reset 后进入应立即允许自动同步, ok=%v gen=%d want=%d", ok, gen5, newGen)
	}
	tsTracker.Finish(gen4)
	if !tsTracker.InFlight() {
		t.Fatal("旧代次 Finish 不得清掉新代次 InFlight")
	}
	tsTracker.Finish(gen5)
	if tsTracker.InFlight() {
		t.Fatal("当前代次 Finish 应清掉 InFlight")
	}
}

func seedAcademicCaches(t *testing.T, store *porttest.MemStore, now time.Time) {
	t.Helper()
	if err := timetable.SaveSnapshot(store, &timetable.Snapshot{
		Version:     timetable.SnapshotVersion,
		SyncedAt:    now,
		Week1Monday: model.Date{Year: 2026, Month: 9, Day: 7},
		SlotTimes:   timetable.SlotTimes,
		LastWeek:    18,
		Cookies:     map[string]string{timetable.SessionCookie: "old"},
	}); err != nil {
		t.Fatal(err)
	}
	if err := grades.SaveSnapshot(store, &grades.Snapshot{
		Version:  grades.SnapshotVersion,
		SyncedAt: now,
		Items:    []model.GradeItem{},
	}); err != nil {
		t.Fatal(err)
	}
	if err := jwauth.SaveSession(store, now, map[string]string{jwauth.SessionCookie: "old"}); err != nil {
		t.Fatal(err)
	}
	if err := classroom.SaveMeta(store, &classroom.MetaCache{
		Version:   classroom.MetaVersion,
		Term:      "2026-2027-1",
		Campuses:  []model.ClassroomOption{{ID: "1", Name: "白云校区"}},
		UpdatedAt: now,
	}); err != nil {
		t.Fatal(err)
	}
	if err := tenskills.SaveSnapshot(store, &tenskills.Snapshot{
		Version:  tenskills.SnapshotVersion,
		SyncedAt: now,
		Summary:  model.TenSkillsSummary{Modules: []model.TenSkillsModule{}},
		Items:    []model.TenSkillsItem{},
	}); err != nil {
		t.Fatal(err)
	}
	if err := tenskills.SaveSession(store, now, map[string]string{tenskills.SessionCookie: "old-sxqn"}); err != nil {
		t.Fatal(err)
	}
}

func TestClearEduAccountDataStudentIDAndPasswordChanges(t *testing.T) {
	now := time.Date(2026, 12, 10, 10, 0, 0, 0, time.Local)
	clock := &stepClock{t: now}

	t.Run("student ID change clears all caches and resets trackers", func(t *testing.T) {
		store := porttest.NewMemStore()
		seedAcademicCaches(t, store, now)
		gr := desktop.NewGradesSyncTracker(clock, 0)
		ts := desktop.NewTenSkillsSyncTracker(clock, 0)
		g1, _ := gr.TryBeginManual()
		gr.Finish(g1)
		t1, _ := ts.TryBeginManual()
		ts.Finish(t1)

		desktop.ClearEduAccountData(store, true, false, gr, ts)

		for _, key := range []string{
			timetable.SnapshotStoreKey,
			grades.SnapshotStoreKey,
			jwauth.SessionStoreKey,
			classroom.MetaStoreKey,
			tenskills.SnapshotStoreKey,
			tenskills.SessionStoreKey,
		} {
			if _, err := store.Get(key); err == nil {
				t.Errorf("换学号后应删除 %s", key)
			}
		}
		if _, attempted := gr.LastAttempt(); attempted {
			t.Error("换学号后应重置成绩节流器")
		}
		if _, attempted := ts.LastAttempt(); attempted {
			t.Error("换学号后应重置十项全能节流器")
		}
	})

	t.Run("password change clears sessions and resets trackers while keeping snapshots", func(t *testing.T) {
		store := porttest.NewMemStore()
		seedAcademicCaches(t, store, now)
		gr := desktop.NewGradesSyncTracker(clock, 0)
		ts := desktop.NewTenSkillsSyncTracker(clock, 0)
		g1, _ := gr.TryBeginManual()
		gr.Finish(g1)
		t1, _ := ts.TryBeginManual()
		ts.Finish(t1)

		desktop.ClearEduAccountData(store, false, true, gr, ts)

		for _, key := range []string{jwauth.SessionStoreKey, tenskills.SessionStoreKey} {
			if _, err := store.Get(key); err == nil {
				t.Errorf("改教务密码后应清理会话 %s", key)
			}
		}
		for _, key := range []string{
			timetable.SnapshotStoreKey,
			grades.SnapshotStoreKey,
			classroom.MetaStoreKey,
			tenskills.SnapshotStoreKey,
		} {
			if _, err := store.Get(key); err != nil {
				t.Errorf("仅改教务密码不应删除快照/元数据 %s: %v", key, err)
			}
		}
		if _, attempted := gr.LastAttempt(); attempted {
			t.Error("改教务密码后应重置成绩节流器")
		}
		if _, attempted := ts.LastAttempt(); attempted {
			t.Error("改教务密码后应重置十项全能节流器")
		}
	})
}

func TestComputeClassroomDefaults(t *testing.T) {
	// 2026-09-07 是周一（第 1 周），2026-09-16 是第 2 周周三 10:30（第二大节 0304）。
	now := time.Date(2026, 9, 16, 10, 30, 0, 0, time.Local)
	clock := &stepClock{t: now}

	t.Run("in semester uses week mode", func(t *testing.T) {
		store := porttest.NewMemStore()
		if err := timetable.SaveSnapshot(store, &timetable.Snapshot{
			Version:     timetable.SnapshotVersion,
			SyncedAt:    now,
			Week1Monday: model.Date{Year: 2026, Month: 9, Day: 7},
			SlotTimes:   timetable.SlotTimes,
			LastWeek:    18,
		}); err != nil {
			t.Fatal(err)
		}

		got := desktop.ComputeClassroomDefaults(store, clock)
		if got.Mode != classroom.ModeWeek || got.Week != 2 || got.LastWeek != 18 ||
			got.Weekday != 3 || got.Date != "2026-09-16" || got.SlotCode != classroom.Slot0304 {
			t.Fatalf("学期内默认值异常: %+v", got)
		}
	})

	t.Run("without snapshot falls back to date mode", func(t *testing.T) {
		store := porttest.NewMemStore()
		got := desktop.ComputeClassroomDefaults(store, clock)
		if got.Mode != classroom.ModeDate || got.Week != 1 || got.Weekday != 3 ||
			got.Date != "2026-09-16" || got.SlotCode != classroom.Slot0304 {
			t.Fatalf("无课表快照默认值异常: %+v", got)
		}
	})
}

func TestSettingsStoreClassroomPreferenceRoundTrip(t *testing.T) {
	inner := porttest.NewMemStore()
	if err := inner.Put(desktop.ConfigStoreKey, []byte(`{"studentId":"<学号>"}`)); err != nil {
		t.Fatal(err)
	}
	store := desktop.NewSettingsStore(inner)
	loaded, err := store.Load()
	if err != nil {
		t.Fatal(err)
	}
	if loaded.ClassroomCampusID != "" || loaded.ClassroomBuildingID != "" {
		t.Fatalf("老配置空教室偏好应为空: %+v", loaded)
	}

	loaded.ClassroomCampusID = "23500000000000001"
	loaded.ClassroomBuildingID = "JXL01"
	if _, err := store.Save(loaded); err != nil {
		t.Fatal(err)
	}
	reloaded, err := store.Load()
	if err != nil {
		t.Fatal(err)
	}
	if reloaded.ClassroomCampusID != "23500000000000001" || reloaded.ClassroomBuildingID != "JXL01" {
		t.Fatalf("空教室偏好往返失败: %+v", reloaded)
	}

	// 空值省略，不影响老配置 JSON 集合。
	reloaded.ClassroomCampusID = ""
	reloaded.ClassroomBuildingID = ""
	if _, err := store.Save(reloaded); err != nil {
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
	if _, ok := fields["classroomCampusId"]; ok {
		t.Errorf("空 classroomCampusId 应省略: %s", raw)
	}
	if _, ok := fields["classroomBuildingId"]; ok {
		t.Errorf("空 classroomBuildingId 应省略: %s", raw)
	}
}
