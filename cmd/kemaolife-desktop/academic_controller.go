//go:build windows || darwin || linux

package main

import (
	"context"
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/desktop"
)

func cloneClassroomMeta(m model.ClassroomMeta) model.ClassroomMeta {
	out := m
	if m.Campuses != nil {
		out.Campuses = append([]model.ClassroomOption(nil), m.Campuses...)
	}
	if m.Slots != nil {
		out.Slots = append([]model.ClassroomOption(nil), m.Slots...)
	}
	return out
}

func cloneClassroomReport(r model.ClassroomReport) model.ClassroomReport {
	out := r
	if r.Slots != nil {
		out.Slots = append([]model.ClassroomSlot(nil), r.Slots...)
	}
	if r.Items != nil {
		out.Items = append([]model.ClassroomItem(nil), r.Items...)
	}
	return out
}

func cloneTenSkillsReport(r model.TenSkillsReport) model.TenSkillsReport {
	out := r
	if r.Summary.Modules != nil {
		out.Summary.Modules = append([]model.TenSkillsModule(nil), r.Summary.Modules...)
	}
	if r.Warning.MissingScores != nil {
		out.Warning.MissingScores = append([]string(nil), r.Warning.MissingScores...)
	}
	if r.Warning.MissingRequired != nil {
		out.Warning.MissingRequired = append([]string(nil), r.Warning.MissingRequired...)
	}
	if r.Items != nil {
		out.Items = append([]model.TenSkillsItem(nil), r.Items...)
	}
	return out
}

func hasCampusOption(campuses []model.ClassroomOption, id string) bool {
	if id == "" {
		return false
	}
	for _, c := range campuses {
		if c.ID == id {
			return true
		}
	}
	return false
}

// enterClassroomSubview 进入「空教室」子视图：立即计算默认周次/星期/日期与大节，
// 再异步加载 classroom/meta（命中缓存 0 请求），并按需加载已选校区的教学楼列表。
func (a *desktopApp) enterClassroomSubview() {
	settings := a.currentSettings()
	defaults := desktop.ComputeClassroomDefaults(a.secure, a.engine.Deps().Clock)
	savedCampus := strings.TrimSpace(settings.ClassroomCampusID)
	savedBuilding := strings.TrimSpace(settings.ClassroomBuildingID)

	a.viewMu.Lock()
	a.view.ClassroomDefaults = defaults
	a.view.ClassroomSavedCampusID = savedCampus
	a.view.ClassroomSavedBuildingID = savedBuilding
	a.viewMu.Unlock()
	a.postMainUpdate()

	a.loadClassroomMeta(false, savedCampus)
}

func (a *desktopApp) refreshClassroomMeta(campusID string) {
	a.loadClassroomMeta(true, strings.TrimSpace(campusID))
}

func (a *desktopApp) loadClassroomMeta(forceRefresh bool, preferredCampus string) {
	generation := a.snapshotGenerations.current()
	ctx, cancel := a.commandContext()

	a.viewMu.Lock()
	if a.classroomMetaInFlight {
		a.viewMu.Unlock()
		cancel()
		return
	}
	a.classroomMetaInFlight = true
	a.classroomMetaCancel = cancel
	a.view.ClassroomMetaLoading = true
	a.view.ClassroomError = ""
	a.viewMu.Unlock()
	a.postMainUpdate()

	go func() {
		defer cancel()
		var targetCampus string
		var needBuildings bool

		cfg := a.currentSettings().TimetableConfig()
		meta, err := app.GetClassroomMeta(ctx, a.timetableDeps(generation), cfg, forceRefresh)

		a.viewMu.Lock()
		if generation == a.snapshotGenerations.current() {
			a.classroomMetaInFlight = false
			a.classroomMetaCancel = nil
			a.view.ClassroomMetaLoading = false
			if err != nil {
				a.view.ClassroomError = model.MessageOf(err)
			} else {
				a.view.ClassroomMeta = cloneClassroomMeta(meta)
				a.view.HasClassroomMeta = true
				a.view.ClassroomError = ""

				saved := strings.TrimSpace(preferredCampus)
				if saved == "" {
					saved = strings.TrimSpace(a.currentSettings().ClassroomCampusID)
				}
				switch {
				case hasCampusOption(meta.Campuses, saved):
					targetCampus = saved
				case saved == "" && len(meta.Campuses) > 0:
					targetCampus = meta.Campuses[0].ID
					a.view.ClassroomSavedCampusID = targetCampus
				}
				if targetCampus != "" && (forceRefresh || a.view.ClassroomBuildingsCampus != targetCampus || len(a.view.ClassroomBuildings) == 0) {
					needBuildings = true
				}
			}
		}
		a.viewMu.Unlock()
		a.postMainUpdate()

		if needBuildings && targetCampus != "" {
			a.loadClassroomBuildings(targetCampus, forceRefresh)
		}
	}()
}

func (a *desktopApp) changeClassroomCampus(campusID string) {
	campusID = strings.TrimSpace(campusID)
	a.saveClassroomPreference(campusID, "")

	a.viewMu.Lock()
	a.view.ClassroomSavedCampusID = campusID
	a.view.ClassroomSavedBuildingID = ""
	if campusID == "" {
		if a.classroomBuildingsCancel != nil {
			a.classroomBuildingsCancel()
			a.classroomBuildingsCancel = nil
		}
		a.classroomBuildingsSeq++
		a.view.ClassroomBuildingsCampus = ""
		a.view.ClassroomBuildings = nil
		a.view.ClassroomBuildingsLoading = false
		a.viewMu.Unlock()
		a.postMainUpdate()
		return
	}
	a.viewMu.Unlock()
	a.postMainUpdate()

	a.loadClassroomBuildings(campusID, false)
}

func (a *desktopApp) changeClassroomBuilding(campusID, buildingID string) {
	campusID = strings.TrimSpace(campusID)
	buildingID = strings.TrimSpace(buildingID)
	a.saveClassroomPreference(campusID, buildingID)

	a.viewMu.Lock()
	a.view.ClassroomSavedCampusID = campusID
	a.view.ClassroomSavedBuildingID = buildingID
	a.viewMu.Unlock()
}

func (a *desktopApp) loadClassroomBuildings(campusID string, forceRefresh bool) {
	campusID = strings.TrimSpace(campusID)
	if campusID == "" {
		return
	}
	generation := a.snapshotGenerations.current()
	ctx, cancel := a.commandContext()

	a.viewMu.Lock()
	prevCancel := a.classroomBuildingsCancel
	a.classroomBuildingsSeq++
	seq := a.classroomBuildingsSeq
	a.classroomBuildingsCancel = cancel
	a.view.ClassroomBuildingsLoading = true
	a.viewMu.Unlock()
	if prevCancel != nil {
		prevCancel()
	}
	a.postMainUpdate()

	go func() {
		defer cancel()
		cfg := a.currentSettings().TimetableConfig()
		bList, err := app.GetClassroomBuildings(ctx, a.timetableDeps(generation), cfg, campusID, forceRefresh)

		a.viewMu.Lock()
		if generation == a.snapshotGenerations.current() && seq == a.classroomBuildingsSeq {
			a.classroomBuildingsCancel = nil
			a.view.ClassroomBuildingsLoading = false
			if err != nil {
				a.view.ClassroomError = model.MessageOf(err)
			} else {
				a.view.ClassroomBuildingsCampus = bList.CampusID
				a.view.ClassroomBuildings = append([]model.ClassroomOption(nil), bList.Buildings...)
				a.view.ClassroomError = ""
			}
		}
		a.viewMu.Unlock()
		a.postMainUpdate()
	}()
}

func (a *desktopApp) queryClassrooms(q model.ClassroomQuery) {
	generation := a.snapshotGenerations.current()
	ctx, cancel := a.commandContext()

	a.viewMu.Lock()
	if a.classroomQueryInFlight {
		a.viewMu.Unlock()
		cancel()
		return
	}
	a.classroomQueryInFlight = true
	a.classroomQueryCancel = cancel
	a.view.ClassroomQueryLoading = true
	a.view.ClassroomError = ""
	a.viewMu.Unlock()
	a.postMainUpdate()

	go func() {
		defer cancel()
		cfg := a.currentSettings().TimetableConfig()
		report, err := app.QueryEmptyClassrooms(ctx, a.timetableDeps(generation), cfg, q)

		a.viewMu.Lock()
		if generation == a.snapshotGenerations.current() {
			a.classroomQueryInFlight = false
			a.classroomQueryCancel = nil
			a.view.ClassroomQueryLoading = false
			if err != nil {
				a.view.ClassroomError = model.MessageOf(err)
			} else {
				a.view.ClassroomReport = cloneClassroomReport(report)
				a.view.HasClassroomReport = true
				a.view.ClassroomError = ""
			}
		}
		a.viewMu.Unlock()
		a.postMainUpdate()
	}()
}

// saveClassroomPreference 异步保存用户上次选择的校区与楼栋偏好，不阻塞 UI 消息循环。
func (a *desktopApp) saveClassroomPreference(campusID, buildingID string) {
	a.settingsMu.Lock()
	if a.settings.ClassroomCampusID == campusID && a.settings.ClassroomBuildingID == buildingID {
		a.settingsMu.Unlock()
		return
	}
	a.settings.ClassroomCampusID = campusID
	a.settings.ClassroomBuildingID = buildingID
	next := a.settings
	store := a.store
	a.settingsMu.Unlock()

	if store != nil {
		go func() {
			_, _ = store.Save(next)
		}()
	}
}

func (a *desktopApp) ensureTenSkillsSync() *desktop.TenSkillsSyncTracker {
	a.viewMu.Lock()
	defer a.viewMu.Unlock()
	if a.tenSkillsSync == nil {
		clk := a.engine.Deps().Clock
		a.tenSkillsSync = desktop.NewTenSkillsSyncTracker(clk, desktop.DefaultTenSkillsSyncInterval)
	}
	return a.tenSkillsSync
}

// loadCachedTenSkillsSnapshot 仅在启动时读取本地十项全能快照（CacheOnly，0 请求），
// 让「教务」总览页展示已缓存的总分、达标数与同步时间摘要。
func (a *desktopApp) loadCachedTenSkillsSnapshot() {
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	generation := a.snapshotGenerations.current()
	a.loadCachedTenSkills(ctx, a.currentSettings().TimetableConfig(), generation, "", "", false)
	a.postMainUpdate()
}

// enterTenSkillsSubview 进入「十项全能」子视图时立即以 CacheOnly 读取本地快照渲染，
// 若尚未同步或距上次同步尝试已超过 5 分钟节流间隔，则在后台异步触发一次 SyncTenSkills。
func (a *desktopApp) enterTenSkillsSubview(module, kind string) {
	a.viewMu.Lock()
	a.tenSkillsModule = module
	a.tenSkillsKind = kind
	a.viewMu.Unlock()

	generation := a.snapshotGenerations.current()
	go func() {
		ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
		cfg := a.currentSettings().TimetableConfig()
		a.loadCachedTenSkills(ctx, cfg, generation, module, kind, false)
		cancel()
		a.postMainUpdate()

		hasCreds := strings.TrimSpace(cfg.StudentID) != "" && cfg.EduPassword != ""
		syncGen, shouldSync := a.ensureTenSkillsSync().TryBeginAuto(hasCreds)
		if !shouldSync {
			return
		}
		a.runTenSkillsSync(generation, syncGen)
	}()
}

// refreshTenSkills 手动点击「刷新」：永不受 5 分钟节流限制，只在已有同步在途时防并发。
func (a *desktopApp) refreshTenSkills(module, kind string) {
	a.viewMu.Lock()
	a.tenSkillsModule = module
	a.tenSkillsKind = kind
	a.viewMu.Unlock()

	syncGen, ok := a.ensureTenSkillsSync().TryBeginManual()
	if !ok {
		return
	}
	generation := a.snapshotGenerations.current()
	go a.runTenSkillsSync(generation, syncGen)
}

// filterTenSkills 切换类别（全部/五育明细/必修项目）或五育模块：纯本地 CacheOnly（0 请求）。
func (a *desktopApp) filterTenSkills(module, kind string) {
	a.viewMu.Lock()
	a.tenSkillsModule = module
	a.tenSkillsKind = kind
	a.viewMu.Unlock()

	generation := a.snapshotGenerations.current()
	go func() {
		ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
		defer cancel()
		a.loadCachedTenSkills(ctx, a.currentSettings().TimetableConfig(), generation, module, kind, true)
		a.postMainUpdate()
	}()
}

func (a *desktopApp) loadCachedTenSkills(ctx context.Context, cfg model.Config, generation uint64, module, kind string, preserveErr bool) {
	res, err := app.GetTenSkills(ctx, a.timetableDeps(generation), cfg, app.TenSkillsFilter{
		Module: module,
		Kind:   kind,
	}, app.CacheOnly)

	a.viewMu.Lock()
	defer a.viewMu.Unlock()
	if generation != a.snapshotGenerations.current() {
		return
	}
	if err != nil {
		// 3001 表示本地还没有十项全能快照，交由空态引导呈现，不显示错误条；3003 等损坏错码需提示。
		if model.CodeOf(err) == model.CodeCredentialMissing {
			a.view.HasTenSkills = false
			a.view.TenSkillsReport = model.TenSkillsReport{}
			a.view.TenSkillsSyncedAt = ""
			if !preserveErr {
				a.view.TenSkillsError = ""
			}
			return
		}
		a.view.HasTenSkills = false
		a.view.TenSkillsReport = model.TenSkillsReport{}
		a.view.TenSkillsSyncedAt = ""
		a.view.TenSkillsError = model.MessageOf(err)
		return
	}
	a.view.TenSkillsReport = cloneTenSkillsReport(res.Report)
	a.view.HasTenSkills = true
	a.view.TenSkillsSyncedAt = res.SyncedAt.Local().Format("2006-01-02 15:04")
	if !preserveErr {
		a.view.TenSkillsError = ""
	}
}

func (a *desktopApp) runTenSkillsSync(generation, syncGen uint64) {
	tracker := a.ensureTenSkillsSync()
	ctx, cancel := a.commandContext()
	a.viewMu.Lock()
	if generation != a.snapshotGenerations.current() {
		a.viewMu.Unlock()
		cancel()
		tracker.Finish(syncGen)
		return
	}
	a.tenSkillsInFlight = true
	a.tenSkillsCancel = cancel
	a.view.TenSkillsLoading = true
	a.view.TenSkillsError = ""
	a.viewMu.Unlock()
	a.postMainUpdate()

	defer cancel()
	defer tracker.Finish(syncGen)
	defer func() {
		a.viewMu.Lock()
		if generation == a.snapshotGenerations.current() {
			a.tenSkillsInFlight = false
			a.tenSkillsCancel = nil
			a.view.TenSkillsLoading = false
		}
		a.viewMu.Unlock()
		a.postMainUpdate()
	}()

	cfg := a.currentSettings().TimetableConfig()
	if _, err := app.SyncTenSkills(ctx, a.timetableDeps(generation), cfg); err != nil {
		a.viewMu.Lock()
		if generation == a.snapshotGenerations.current() {
			a.view.TenSkillsError = model.MessageOf(err)
		}
		a.viewMu.Unlock()
		return
	}

	a.viewMu.RLock()
	module := a.tenSkillsModule
	kind := a.tenSkillsKind
	a.viewMu.RUnlock()

	res, err := app.GetTenSkills(ctx, a.timetableDeps(generation), cfg, app.TenSkillsFilter{
		Module: module,
		Kind:   kind,
	}, app.CacheOnly)
	a.viewMu.Lock()
	if generation == a.snapshotGenerations.current() {
		if err != nil {
			a.view.TenSkillsError = model.MessageOf(err)
		} else {
			a.view.TenSkillsReport = cloneTenSkillsReport(res.Report)
			a.view.HasTenSkills = true
			a.view.TenSkillsSyncedAt = res.SyncedAt.Local().Format("2006-01-02 15:04")
			a.view.TenSkillsError = ""
		}
	}
	a.viewMu.Unlock()
}
