package app

import (
	"context"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/jwauth"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/timetable"
)

// SyncResult 是一次同步的产出摘要；给调用方展示，不含 Cookie。
type SyncResult struct {
	SyncedAt    string `json:"syncedAt"`
	Week1Monday string `json:"week1Monday"`
	LastWeek    int    `json:"lastWeek"`
	LessonCount int    `json:"lessonCount"`
}

// jwSessionClient 抽象课表与成绩客户端共用的教务认证原语。
type jwSessionClient interface {
	SetCookies(cookies map[string]string)
	Cookies() map[string]string
	IsAlive(ctx context.Context) (bool, error)
	Login(ctx context.Context, user, password string) error
}

// SyncTimetable 登录并刷新快照（1 登录 + 2 请求）。
//
// 会话失效时内部自动重登一次（docs/contract.md §4「同步时会话失效」）；
// 仍失败返回 3002。同时更新共享教务会话 `jw/session`。
func SyncTimetable(ctx context.Context, d Deps, cfg model.Config) (SyncResult, error) {
	client := timetable.NewClient(d.HTTP, d.Clock, d.CASBaseURL, d.JSBBaseURL)
	snap, err := runJWSync(ctx, d, cfg, client, func() (*timetable.Snapshot, error) {
		return client.Sync(ctx)
	})
	if err != nil {
		return SyncResult{}, err
	}

	if err := timetable.SaveSnapshot(d.Store, snap); err != nil {
		return SyncResult{}, err
	}
	if err := jwauth.SaveSession(d.Store, snap.SyncedAt, client.Cookies()); err != nil {
		return SyncResult{}, err
	}
	return SyncResult{
		SyncedAt:    formatRFC3339(snap.SyncedAt),
		Week1Monday: snap.Week1Monday.String(),
		LastWeek:    snap.LastWeek,
		LessonCount: len(snap.Lessons),
	}, nil
}

// loadSharedJWSession 优先读取共享教务会话 `jw/session`，兼容旧课表快照里的 Cookie。
func loadSharedJWSession(store core.KVStore) map[string]string {
	if cookies, err := jwauth.LoadSession(store); err == nil && len(cookies) > 0 {
		return cookies
	}
	if old, err := timetable.LoadSnapshot(store); err == nil && len(old.Cookies) > 0 {
		return old.Cookies
	}
	return nil
}

// runJWSync 编排教务同步：校验凭据与端口 → 复用共享会话探活 → 同步并在 3002 时自动重登一次。
func runJWSync[T any](
	ctx context.Context,
	d Deps,
	cfg model.Config,
	client jwSessionClient,
	syncFn func() (T, error),
) (T, error) {
	var zero T
	if cfg.StudentID == "" || cfg.EduPassword == "" {
		return zero, model.NewError(model.CodeCredentialMissing,
			"未配置教务账号，请先填写学号与教务密码")
	}
	if err := ensureDeps(d, true, true); err != nil {
		return zero, err
	}

	hasSession := false
	if cookies := loadSharedJWSession(d.Store); len(cookies) > 0 {
		client.SetCookies(cookies)
		if alive, err := client.IsAlive(ctx); err == nil && alive {
			hasSession = true
		}
	}

	if !hasSession {
		if err := withCASLoginLock(ctx, func() error {
			return client.Login(ctx, cfg.StudentID, cfg.EduPassword)
		}); err != nil {
			return zero, err
		}
	}

	res, err := syncFn()
	if err == nil {
		return res, nil
	}
	if model.CodeOf(err) != model.CodeSessionExpired {
		return zero, err
	}

	// 会话在同步途中失效：在 CAS 互斥锁保护下重登一次。
	if loginErr := withCASLoginLock(ctx, func() error {
		return client.Login(ctx, cfg.StudentID, cfg.EduPassword)
	}); loginErr != nil {
		return zero, loginErr
	}
	if res, err = syncFn(); err == nil {
		return res, nil
	}
	if model.CodeOf(err) != model.CodeSessionExpired {
		return zero, err
	}
	return zero, model.NewError(model.CodeSessionExpired,
		"教务会话失效且重新登录未成功，请确认账号密码后重试")
}
