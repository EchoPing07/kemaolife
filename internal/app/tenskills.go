package app

import (
	"context"
	"errors"
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/tenskills"
)

// TenSkillsSyncResult 是一次十项全能同步的产出摘要；不含 Cookie 与个人隐私字段。
type TenSkillsSyncResult = model.TenSkillsSyncResult

// TenSkillsFilter 描述本地十项全能筛选条件。
type TenSkillsFilter struct {
	Module string
	Kind   string
}

// TenSkillsResult 是一次十项全能查询的完整结果：报告 + 快照状态。
type TenSkillsResult struct {
	Report   model.TenSkillsReport
	Stale    bool
	SyncedAt time.Time
}

// SyncTenSkills 复用独立十项全能会话（失效时在 CAS 互斥锁下自动重登一次）
// 拉取五育总览、排名、预警与全部明细，保存 tenskills/snapshot 与 sxqn/session。
func SyncTenSkills(ctx context.Context, d Deps, cfg model.Config) (model.TenSkillsSyncResult, error) {
	client := tenskills.NewClient(d.HTTP, d.Clock, d.CASBaseURL)
	snap, err := runTenSkillsSync(ctx, d, cfg, client)
	if err != nil {
		return model.TenSkillsSyncResult{}, err
	}

	if err := tenskills.SaveSnapshot(d.Store, snap); err != nil {
		return model.TenSkillsSyncResult{}, err
	}
	if err := tenskills.SaveSession(d.Store, snap.SyncedAt, client.Cookies()); err != nil {
		return model.TenSkillsSyncResult{}, err
	}

	return model.TenSkillsSyncResult{
		SyncedAt:      formatRFC3339(snap.SyncedAt),
		TotalScore:    snap.Summary.TotalScore,
		BaseScore:     snap.Summary.BaseScore,
		MetCount:      snap.Summary.MetCount,
		RegularCount:  snap.RegularCount,
		RequiredCount: snap.RequiredCount,
	}, nil
}

// GetTenSkills 查询十项全能报告。
//
// RefreshFirst（CLI）：先联网刷新十项全能快照，失败回落旧快照并标 Stale=true；无旧快照返回错误。
// CacheOnly（Windows / Android）：0 请求纯读本地快照，Stale 恒 false；
// 无快照映射 3001，快照损坏 / 版本不匹配保留 3003。
func GetTenSkills(ctx context.Context, d Deps, cfg model.Config, filter TenSkillsFilter, mode CacheOption) (TenSkillsResult, error) {
	if err := validCacheOption(mode); err != nil {
		return TenSkillsResult{}, err
	}
	// 先校验筛选参数（复用 core 纯函数），非法 module / kind 直接报 2001，不触发联网。
	if _, err := tenskills.Query(nil, filter.Module, filter.Kind); err != nil {
		return TenSkillsResult{}, err
	}
	if err := ensureDeps(d, mode == RefreshFirst, true); err != nil {
		return TenSkillsResult{}, err
	}

	var refreshErr error
	if mode == RefreshFirst {
		refreshErr = refreshTenSkillsSnapshot(ctx, d, cfg)
	}

	snap, loadErr := tenskills.LoadSnapshot(d.Store)
	if loadErr != nil {
		if refreshErr != nil {
			return TenSkillsResult{}, refreshErr
		}
		if mode == CacheOnly && errors.Is(loadErr, tenskills.ErrSnapshotAbsent) {
			return TenSkillsResult{}, model.NewError(model.CodeCredentialMissing,
				"本地还没有十项全能记录，请先刷新一次")
		}
		return TenSkillsResult{}, loadErr
	}

	report, err := tenskills.Query(snap, filter.Module, filter.Kind)
	if err != nil {
		return TenSkillsResult{}, err
	}
	return TenSkillsResult{
		Report:   report,
		Stale:    refreshErr != nil,
		SyncedAt: snap.SyncedAt,
	}, nil
}

// ClearTenSkillsData 清理本地十项全能快照与独立会话（供换账号 / 重置快照时调用）。
func ClearTenSkillsData(store core.KVStore) error {
	if err := tenskills.ClearSnapshot(store); err != nil {
		return err
	}
	return tenskills.ClearSession(store)
}

func runTenSkillsSync(ctx context.Context, d Deps, cfg model.Config, client *tenskills.Client) (*tenskills.Snapshot, error) {
	studentID := strings.TrimSpace(cfg.StudentID)
	if studentID == "" || cfg.EduPassword == "" {
		return nil, model.NewError(model.CodeCredentialMissing,
			"未配置教务账号，请先填写学号与教务密码")
	}
	if err := ensureDeps(d, true, true); err != nil {
		return nil, err
	}

	// 优先加载 sxqn/session 复用会话；仅在无会话或返回 3002 时触发 CAS 重登。
	if cookies, err := tenskills.LoadSession(d.Store); err == nil && len(cookies) > 0 {
		client.SetCookies(cookies)
		if client.HasSession() {
			snap, syncErr := client.Sync(ctx, studentID)
			if syncErr == nil {
				return snap, nil
			}
			if model.CodeOf(syncErr) != model.CodeSessionExpired {
				return nil, syncErr
			}
		}
	}

	if loginErr := withCASLoginLock(ctx, func() error {
		return client.Login(ctx, studentID, cfg.EduPassword)
	}); loginErr != nil {
		return nil, loginErr
	}

	snap, err := client.Sync(ctx, studentID)
	if err == nil {
		return snap, nil
	}
	if model.CodeOf(err) != model.CodeSessionExpired {
		return nil, err
	}
	return nil, model.NewError(model.CodeSessionExpired,
		"十项全能会话失效且重新登录未成功，请确认账号密码后重试")
}

func refreshTenSkillsSnapshot(ctx context.Context, d Deps, cfg model.Config) error {
	if strings.TrimSpace(cfg.StudentID) == "" || cfg.EduPassword == "" {
		return model.NewError(model.CodeCredentialMissing, "未配置教务账号")
	}
	_, err := SyncTenSkills(ctx, d, cfg)
	return err
}
