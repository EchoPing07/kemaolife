package app

import (
	"context"
	"errors"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/grades"
	"github.com/EchoPing07/kemaolife/internal/core/jwauth"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// GradeSyncResult 是一次成绩同步的产出摘要；不含 Cookie 与内部 ID。
type GradeSyncResult = model.GradeSyncResult

// GradesFilter 描述本地成绩筛选条件。
type GradesFilter struct {
	Term string
	// OnlyFailed / OnlyPassed 互斥：同时为 true 时返回 2001（两个条件交集为空）。
	OnlyFailed bool
	OnlyPassed bool
}

// GradesResult 是一次课程成绩查询的完整结果：报告 + 快照状态。
type GradesResult struct {
	Report   model.GradeReport
	Stale    bool
	SyncedAt time.Time
}

// SyncGrades 复用共享教务会话（失效自动重登一次）拉取全量成绩并保存快照与共享会话。
func SyncGrades(ctx context.Context, d Deps, cfg model.Config) (GradeSyncResult, error) {
	client := grades.NewClient(d.HTTP, d.Clock, d.CASBaseURL, d.JSBBaseURL)
	snap, err := runJWSync(ctx, d, cfg, client, func() (*grades.Snapshot, error) {
		return client.Sync(ctx)
	})
	if err != nil {
		return GradeSyncResult{}, err
	}

	if err := grades.SaveSnapshot(d.Store, snap); err != nil {
		return GradeSyncResult{}, err
	}
	if err := jwauth.SaveSession(d.Store, snap.SyncedAt, client.Cookies()); err != nil {
		return GradeSyncResult{}, err
	}

	courseCount := snap.Summary.CourseCount
	if courseCount == 0 {
		courseCount = len(snap.Items)
	}
	return GradeSyncResult{
		SyncedAt:     formatRFC3339(snap.SyncedAt),
		ItemCount:    len(snap.Items),
		CourseCount:  courseCount,
		TotalCredits: snap.Summary.TotalCredits,
		GPA:          snap.Summary.GPA,
	}, nil
}

// GetGrades 查询课程成绩。
//
// RefreshFirst（CLI）：先联网刷新成绩快照，失败回落旧快照并标 Stale=true。
// CacheOnly（Windows / Android）：0 请求纯读本地成绩快照，Stale 恒 false；
// 无快照映射 3001，快照损坏 / 版本不匹配保留 3003。
func GetGrades(ctx context.Context, d Deps, cfg model.Config, filter GradesFilter, mode CacheOption) (GradesResult, error) {
	if err := validCacheOption(mode); err != nil {
		return GradesResult{}, err
	}
	if filter.OnlyFailed && filter.OnlyPassed {
		return GradesResult{}, model.NewError(model.CodeInvalidArgument,
			"仅看不及格与仅看及格不能同时开启")
	}
	if err := ensureDeps(d, mode == RefreshFirst, true); err != nil {
		return GradesResult{}, err
	}

	var refreshErr error
	if mode == RefreshFirst {
		refreshErr = refreshGradesSnapshot(ctx, d, cfg)
	}

	snap, loadErr := grades.LoadSnapshot(d.Store)
	if loadErr != nil {
		if refreshErr != nil {
			return GradesResult{}, refreshErr
		}
		if mode == CacheOnly && errors.Is(loadErr, grades.ErrSnapshotAbsent) {
			return GradesResult{}, model.NewError(model.CodeCredentialMissing, "本地还没有成绩记录，请先刷新一次")
		}
		return GradesResult{}, loadErr
	}

	return GradesResult{
		Report:   grades.Query(snap, filter.Term, filter.OnlyFailed, filter.OnlyPassed),
		Stale:    refreshErr != nil,
		SyncedAt: snap.SyncedAt,
	}, nil
}

// ClearGradesData 清理本地成绩快照与共享教务会话（供换账号 / 重置快照时调用）。
func ClearGradesData(store core.KVStore) error {
	if err := grades.ClearSnapshot(store); err != nil {
		return err
	}
	return jwauth.ClearSession(store)
}

func refreshGradesSnapshot(ctx context.Context, d Deps, cfg model.Config) error {
	if cfg.StudentID == "" || cfg.EduPassword == "" {
		return model.NewError(model.CodeCredentialMissing, "未配置教务账号")
	}
	_, err := SyncGrades(ctx, d, cfg)
	return err
}
