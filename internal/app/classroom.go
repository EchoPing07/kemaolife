package app

import (
	"context"
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/classroom"
	"github.com/EchoPing07/kemaolife/internal/core/jwauth"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/timetable"
)

// classroomMetaTTL 控制空教室元数据（当前学期、默认节次模式、校区与教学楼字典）的本地缓存有效期。
const classroomMetaTTL = 7 * 24 * time.Hour

// GetClassroomMeta 获取空教室查询元数据（当前学期、默认节次模式、校区与大节列表）。
//
// forceRefresh 为 false 且本地 classroom/meta 有效未过期时直接返回缓存（0 请求）；
// 否则复用共享教务会话拉取 /jsxsd/kbxx/jsjy_query（合并同学期已有教学楼缓存），
// 并更新 classroom/meta 与共享教务会话 jw/session。
func GetClassroomMeta(ctx context.Context, d Deps, cfg model.Config, forceRefresh bool) (model.ClassroomMeta, error) {
	meta, err := loadOrRefreshClassroomMeta(ctx, d, cfg, forceRefresh)
	if err != nil {
		return model.ClassroomMeta{}, err
	}
	return meta.ToDTO(), nil
}

// GetClassroomBuildings 按校区获取教学楼列表（支持精确校区 ID 或名称唯一匹配）。
//
// forceRefresh 为 false 且 classroom/meta 已有该校区教学楼缓存时直接返回缓存（0 请求）；
// 否则复用共享教务会话拉取教学楼并回写 classroom/meta 与 jw/session。
func GetClassroomBuildings(ctx context.Context, d Deps, cfg model.Config, campusID string, forceRefresh bool) (model.ClassroomBuildingList, error) {
	campusInput := strings.TrimSpace(campusID)
	if campusInput == "" {
		return model.ClassroomBuildingList{}, model.NewError(model.CodeInvalidArgument, "缺少校区编号")
	}
	if err := ensureDeps(d, false, true); err != nil {
		return model.ClassroomBuildingList{}, err
	}

	now := d.Clock.Now()
	old, oldErr := classroom.LoadMeta(d.Store)
	metaFresh := oldErr == nil && isClassroomMetaFresh(old, now)

	var resolvedCampus string
	if metaFresh {
		id, _, matched, ambiguous := resolveOption(old.Campuses, campusInput)
		if ambiguous {
			return model.ClassroomBuildingList{}, model.NewError(model.CodeInvalidArgument,
				"校区名称匹配到多个结果，请提供更具体的名称或校区编号")
		}
		if !matched {
			return model.ClassroomBuildingList{}, model.NewError(model.CodeInvalidArgument,
				"未找到匹配的校区，请检查校区名称或编号")
		}
		resolvedCampus = id
		if !forceRefresh {
			if list, ok := old.BuildingsByCampus[resolvedCampus]; ok {
				return model.ClassroomBuildingList{
					CampusID:  resolvedCampus,
					Buildings: cloneClassroomOptions(list),
				}, nil
			}
		}
	}

	type fetchBuildingsResult struct {
		meta      *classroom.MetaCache
		campusID  string
		buildings []model.ClassroomOption
	}

	client := classroom.NewClient(d.HTTP, d.Clock, d.CASBaseURL, d.JSBBaseURL)
	res, err := runJWSync(ctx, d, cfg, client, func() (fetchBuildingsResult, error) {
		var meta *classroom.MetaCache
		targetCampus := resolvedCampus
		if !metaFresh {
			fetched, fetchErr := client.FetchMeta(ctx)
			if fetchErr != nil {
				return fetchBuildingsResult{}, fetchErr
			}
			mergeCachedBuildings(fetched, old)
			id, _, matched, ambiguous := resolveOption(fetched.Campuses, campusInput)
			if ambiguous {
				return fetchBuildingsResult{}, model.NewError(model.CodeInvalidArgument,
					"校区名称匹配到多个结果，请提供更具体的名称或校区编号")
			}
			if !matched {
				return fetchBuildingsResult{}, model.NewError(model.CodeInvalidArgument,
					"未找到匹配的校区，请检查校区名称或编号")
			}
			meta = fetched
			targetCampus = id
		} else {
			meta = cloneMetaCache(old)
		}

		buildings, fetchErr := client.FetchBuildings(ctx, targetCampus)
		if fetchErr != nil {
			return fetchBuildingsResult{}, fetchErr
		}
		if buildings == nil {
			buildings = []model.ClassroomOption{}
		}
		return fetchBuildingsResult{
			meta:      meta,
			campusID:  targetCampus,
			buildings: buildings,
		}, nil
	})
	if err != nil {
		return model.ClassroomBuildingList{}, err
	}

	if res.meta.BuildingsByCampus == nil {
		res.meta.BuildingsByCampus = map[string][]model.ClassroomOption{}
	}
	res.meta.BuildingsByCampus[res.campusID] = cloneClassroomOptions(res.buildings)
	if err := classroom.SaveMeta(d.Store, res.meta); err != nil {
		return model.ClassroomBuildingList{}, err
	}
	if err := jwauth.SaveSession(d.Store, d.Clock.Now(), client.Cookies()); err != nil {
		return model.ClassroomBuildingList{}, err
	}
	return model.ClassroomBuildingList{
		CampusID:  res.campusID,
		Buildings: cloneClassroomOptions(res.buildings),
	}, nil
}

// QueryEmptyClassrooms 实时按需查询空教室（不缓存占座结果）。
//
// 自动补齐默认条件：
//   - 缺少学期或节次模式时复用/拉取 classroom/meta；
//   - 未指定周次与日期时只读本地课表快照判定今天是否在本学期内：学期内自动按周+星期查询（jyms=0），
//     非学期内或无课表快照时自动按今天日期查询（jyms=1）；
//   - 指定周次未指定星期时默认取今天星期（1..7）；
//   - 未指定大节时按当前时间自动选当前/下一大节；
//   - 校区与教学楼支持精确 ID 或名称包含唯一匹配，匹配不到或歧义返回 2001。
func QueryEmptyClassrooms(ctx context.Context, d Deps, cfg model.Config, q model.ClassroomQuery) (model.ClassroomReport, error) {
	if err := ensureDeps(d, true, true); err != nil {
		return model.ClassroomReport{}, err
	}

	now := d.Clock.Now()
	today := model.NewDate(now)

	// 1. 静态参数前置校验（避免非法参数触发网络请求）。
	dateStr := strings.TrimSpace(q.Date)
	hasDate := dateStr != ""
	hasWeekInput := q.Week != 0 || q.Weekday != 0
	if hasDate && hasWeekInput {
		return model.ClassroomReport{}, model.NewError(model.CodeInvalidArgument,
			"按周查询与按日期查询不能同时指定")
	}
	if hasDate {
		parsedDate, parseErr := model.ParseDate(dateStr)
		if parseErr != nil {
			return model.ClassroomReport{}, model.NewError(model.CodeInvalidArgument,
				"日期格式应为 YYYY-MM-DD")
		}
		dateStr = parsedDate.String()
	}
	if q.Week < 0 || q.Week > 30 {
		return model.ClassroomReport{}, model.NewError(model.CodeInvalidArgument,
			"周次应在 1 到 30 之间")
	}
	if q.Weekday < 0 || q.Weekday > 7 {
		return model.ClassroomReport{}, model.NewError(model.CodeInvalidArgument,
			"星期应在 1 到 7 之间")
	}

	var (
		slots []string
		err   error
	)
	if len(q.Slots) == 0 {
		slots = []string{classroom.ResolveSlotByTime(now)}
	} else {
		slots, err = classroom.NormalizeSlots(q.Slots)
		if err != nil {
			return model.ClassroomReport{}, err
		}
	}

	// 2. 自动补齐查询模式（周次/星期或日期）。
	week := q.Week
	weekday := q.Weekday
	if !hasDate {
		if week <= 0 {
			if snap, loadErr := timetable.LoadSnapshot(d.Store); loadErr == nil {
				if curWeek := timetable.CurrentWeek(snap, today); curWeek > 0 {
					week = curWeek
					if weekday <= 0 {
						weekday = today.Weekday()
					}
				}
			}
			if week <= 0 {
				if weekday > 0 {
					return model.ClassroomReport{}, model.NewError(model.CodeInvalidArgument,
						"当前不在学期内或缺少本地课表快照，按星期查询时请同时指定周次")
				}
				dateStr = today.String()
			}
		} else if weekday <= 0 {
			weekday = today.Weekday()
		}
	}

	// 3. 获取元数据（命中本地缓存时 0 请求）并补齐学期、节次模式与校区/教学楼映射。
	meta, err := loadOrRefreshClassroomMeta(ctx, d, cfg, false)
	if err != nil {
		return model.ClassroomReport{}, err
	}

	term := strings.TrimSpace(q.Term)
	if term == "" {
		term = meta.Term
	}
	periodModeID := strings.TrimSpace(meta.PeriodModeID)
	if periodModeID == "" {
		periodModeID = classroom.DefaultPeriodModeID
	}

	var campusID, campusName string
	if campusInput := strings.TrimSpace(q.CampusID); campusInput != "" {
		id, name, matched, ambiguous := resolveOption(meta.Campuses, campusInput)
		if ambiguous {
			return model.ClassroomReport{}, model.NewError(model.CodeInvalidArgument,
				"校区名称匹配到多个结果，请提供更具体的名称或校区编号")
		}
		if !matched {
			return model.ClassroomReport{}, model.NewError(model.CodeInvalidArgument,
				"未找到匹配的校区，请检查校区名称或编号")
		}
		campusID = id
		campusName = name
	}

	var buildingID, buildingName string
	if buildingInput := strings.TrimSpace(q.BuildingID); buildingInput != "" {
		if campusID != "" {
			bList, bErr := GetClassroomBuildings(ctx, d, cfg, campusID, false)
			if bErr != nil {
				return model.ClassroomReport{}, bErr
			}
			id, name, matched, ambiguous := resolveOption(bList.Buildings, buildingInput)
			if ambiguous {
				return model.ClassroomReport{}, model.NewError(model.CodeInvalidArgument,
					"教学楼名称匹配到多个结果，请提供更具体的名称或教学楼编号")
			}
			if !matched {
				return model.ClassroomReport{}, model.NewError(model.CodeInvalidArgument,
					"未找到匹配的教学楼，请检查教学楼名称或编号")
			}
			buildingID = id
			buildingName = name
		} else {
			allBuildings := make([]model.ClassroomOption, 0)
			for _, c := range meta.Campuses {
				bList, bErr := GetClassroomBuildings(ctx, d, cfg, c.ID, false)
				if bErr != nil {
					return model.ClassroomReport{}, bErr
				}
				allBuildings = append(allBuildings, bList.Buildings...)
			}
			id, name, matched, ambiguous := resolveOption(allBuildings, buildingInput)
			if ambiguous {
				return model.ClassroomReport{}, model.NewError(model.CodeInvalidArgument,
					"教学楼名称匹配到多个结果，请同时指定校区或提供教学楼编号")
			}
			if !matched {
				return model.ClassroomReport{}, model.NewError(model.CodeInvalidArgument,
					"未找到匹配的教学楼，请检查教学楼名称或编号")
			}
			buildingID = id
			buildingName = name
		}
	}

	// 4. 实时查询占用矩阵并更新共享教务会话。
	client := classroom.NewClient(d.HTTP, d.Clock, d.CASBaseURL, d.JSBBaseURL)
	report, err := runJWSync(ctx, d, cfg, client, func() (model.ClassroomReport, error) {
		return client.QueryEmpty(ctx, classroom.QueryParams{
			Term:         term,
			PeriodModeID: periodModeID,
			CampusID:     campusID,
			CampusName:   campusName,
			BuildingID:   buildingID,
			BuildingName: buildingName,
			Week:         week,
			Weekday:      weekday,
			Date:         dateStr,
			Slots:        slots,
			Keyword:      strings.TrimSpace(q.Keyword),
		})
	})
	if err != nil {
		return model.ClassroomReport{}, err
	}
	if err := jwauth.SaveSession(d.Store, d.Clock.Now(), client.Cookies()); err != nil {
		return model.ClassroomReport{}, err
	}
	return report, nil
}

// ClearClassroomMeta 清理本地空教室元数据缓存（供换账号 / 重置快照时调用）。
func ClearClassroomMeta(store core.KVStore) error {
	return classroom.ClearMeta(store)
}

func loadOrRefreshClassroomMeta(ctx context.Context, d Deps, cfg model.Config, forceRefresh bool) (*classroom.MetaCache, error) {
	if err := ensureDeps(d, false, true); err != nil {
		return nil, err
	}
	old, oldErr := classroom.LoadMeta(d.Store)
	if !forceRefresh && oldErr == nil && isClassroomMetaFresh(old, d.Clock.Now()) {
		return old, nil
	}

	client := classroom.NewClient(d.HTTP, d.Clock, d.CASBaseURL, d.JSBBaseURL)
	meta, err := runJWSync(ctx, d, cfg, client, func() (*classroom.MetaCache, error) {
		return client.FetchMeta(ctx)
	})
	if err != nil {
		return nil, err
	}

	if oldErr == nil {
		mergeCachedBuildings(meta, old)
	}
	if err := classroom.SaveMeta(d.Store, meta); err != nil {
		return nil, err
	}
	if err := jwauth.SaveSession(d.Store, d.Clock.Now(), client.Cookies()); err != nil {
		return nil, err
	}
	return meta, nil
}

func isClassroomMetaFresh(meta *classroom.MetaCache, now time.Time) bool {
	if meta == nil || meta.Term == "" || len(meta.Campuses) == 0 {
		return false
	}
	if meta.UpdatedAt.IsZero() {
		return false
	}
	return now.Sub(meta.UpdatedAt) < classroomMetaTTL
}

func mergeCachedBuildings(dst, old *classroom.MetaCache) {
	if dst == nil || old == nil || old.Term != dst.Term || len(old.BuildingsByCampus) == 0 {
		return
	}
	if dst.BuildingsByCampus == nil {
		dst.BuildingsByCampus = make(map[string][]model.ClassroomOption, len(old.BuildingsByCampus))
	}
	for campusID, list := range old.BuildingsByCampus {
		if _, exists := dst.BuildingsByCampus[campusID]; !exists {
			dst.BuildingsByCampus[campusID] = cloneClassroomOptions(list)
		}
	}
}

func cloneMetaCache(src *classroom.MetaCache) *classroom.MetaCache {
	if src == nil {
		return nil
	}
	cp := *src
	cp.Campuses = cloneClassroomOptions(src.Campuses)
	cp.BuildingsByCampus = make(map[string][]model.ClassroomOption, len(src.BuildingsByCampus))
	for k, v := range src.BuildingsByCampus {
		cp.BuildingsByCampus[k] = cloneClassroomOptions(v)
	}
	return &cp
}

func cloneClassroomOptions(in []model.ClassroomOption) []model.ClassroomOption {
	out := make([]model.ClassroomOption, len(in))
	copy(out, in)
	return out
}

// resolveOption 按「精确 ID → 精确名称 → 名称包含」优先级在候选列表中解析唯一项。
func resolveOption(options []model.ClassroomOption, raw string) (id, name string, matched, ambiguous bool) {
	query := strings.TrimSpace(raw)
	if query == "" {
		return "", "", false, false
	}

	var exactID []model.ClassroomOption
	var exactName []model.ClassroomOption
	var partialName []model.ClassroomOption
	lowerQuery := strings.ToLower(query)

	for _, opt := range options {
		if opt.ID == query {
			exactID = append(exactID, opt)
			continue
		}
		if strings.EqualFold(opt.Name, query) {
			exactName = append(exactName, opt)
			continue
		}
		if strings.Contains(strings.ToLower(opt.Name), lowerQuery) {
			partialName = append(partialName, opt)
		}
	}

	for _, bucket := range [][]model.ClassroomOption{exactID, exactName, partialName} {
		if len(bucket) == 1 {
			return bucket[0].ID, bucket[0].Name, true, false
		}
		if len(bucket) > 1 {
			return "", "", false, true
		}
	}
	return "", "", false, false
}
