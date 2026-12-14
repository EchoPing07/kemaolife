package app

import (
	"context"
	"errors"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/library"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// libraryLoginSem 是进程内图书馆登录互斥信号量（容量 1），
// 防止并发登录互相覆盖刚获取的 ASP.NET_SessionId（与 casLoginSem 独立）。
var libraryLoginSem = make(chan struct{}, 1)

func withLibraryLoginLock(ctx context.Context, fn func() error) error {
	if ctx == nil {
		ctx = context.Background()
	}
	if err := ctx.Err(); err != nil {
		return model.WrapError(model.CodeNetworkDown, "图书馆登录已取消", err)
	}
	select {
	case libraryLoginSem <- struct{}{}:
	case <-ctx.Done():
		return model.WrapError(model.CodeNetworkDown, "图书馆登录已取消", ctx.Err())
	}
	defer func() { <-libraryLoginSem }()
	return fn()
}

// LibrarySearchQuery 是公开书目检索的查询条件（CLI 与 Android/Windows 共用）。
type LibrarySearchQuery struct {
	Keyword       string
	Field         string
	AvailableOnly bool
	BranchID      string
	Page          int
	PageSize      int
}

// ListLibraryBranches 返回 OPAC 公开馆藏地枚举列表（0 请求）。
func ListLibraryBranches() []model.LibraryBranchOption {
	return library.Branches()
}

// GetLibraryHotKeywords 获取近一月公开热门检索词（无需登录、不读凭据）。
func GetLibraryHotKeywords(ctx context.Context, d Deps) ([]model.LibraryHotKeyword, error) {
	if d.HTTP == nil {
		return nil, model.NewError(model.CodeInvalidArgument, "缺少 HTTP 端口")
	}
	client := library.NewClient(d.HTTP, d.Clock, d.LibraryBaseURL)
	return client.FetchHotKeywords(ctx)
}

// SearchLibraryBooks 执行公开书目实时检索（无需登录、不缓存结果、不读凭据）。
func SearchLibraryBooks(ctx context.Context, d Deps, q LibrarySearchQuery) (model.LibrarySearchResult, error) {
	if d.HTTP == nil {
		return model.LibrarySearchResult{}, model.NewError(model.CodeInvalidArgument, "缺少 HTTP 端口")
	}
	client := library.NewClient(d.HTTP, d.Clock, d.LibraryBaseURL)
	return client.Search(ctx, library.SearchParams{
		Keyword:       q.Keyword,
		Field:         q.Field,
		AvailableOnly: q.AvailableOnly,
		BranchID:      q.BranchID,
		Page:          q.Page,
		PageSize:      q.PageSize,
	})
}

// GetLibraryBookDetail 获取公开书目详情与全部分馆馆藏复本（无需登录、不缓存结果）。
func GetLibraryBookDetail(ctx context.Context, d Deps, refcode string) (model.LibraryBookDetail, error) {
	if d.HTTP == nil {
		return model.LibraryBookDetail{}, model.NewError(model.CodeInvalidArgument, "缺少 HTTP 端口")
	}
	client := library.NewClient(d.HTTP, d.Clock, d.LibraryBaseURL)
	return client.FetchBookDetail(ctx, refcode)
}

// ProbeLibrary 测试图书馆账号密码：重新登录并验证 getLoading == "1"（供设置页「测试」按钮使用）。
func ProbeLibrary(ctx context.Context, d Deps, cfg model.Config) error {
	user := strings.TrimSpace(cfg.LibraryUser)
	pass := strings.TrimSpace(cfg.LibraryPassword)
	if user == "" || pass == "" {
		return model.NewError(model.CodeCredentialMissing, "未配置图书馆账号，请先填写图书馆账号与密码")
	}
	if d.HTTP == nil {
		return model.NewError(model.CodeInvalidArgument, "缺少 HTTP 端口")
	}
	client := library.NewClient(d.HTTP, d.Clock, d.LibraryBaseURL)
	if err := withLibraryLoginLock(ctx, func() error {
		return client.Login(ctx, user, pass)
	}); err != nil {
		return err
	}
	alive, err := client.IsAlive(ctx)
	if err != nil {
		return err
	}
	if !alive {
		return model.NewError(model.CodeUpstreamRejected, "图书馆登录校验未通过，请确认账号和密码")
	}
	if d.Store != nil && d.Clock != nil {
		_ = library.SaveSession(d.Store, d.Clock.Now(), client.Cookies())
	}
	return nil
}

// SyncLibrary 复用独立图书馆会话（失效自动重登一次）同步当前在借、借阅历史与全部个人书架及架内书目，
// 并持久化 library/snapshot 与 library/session。
func SyncLibrary(ctx context.Context, d Deps, cfg model.Config) (model.LibrarySyncResult, error) {
	client := library.NewClient(d.HTTP, d.Clock, d.LibraryBaseURL)
	snap, err := runLibraryAuth(ctx, d, cfg, client, func() (*library.Snapshot, error) {
		return client.Sync(ctx)
	})
	if err != nil {
		return model.LibrarySyncResult{}, err
	}
	if err := library.SaveSnapshot(d.Store, snap); err != nil {
		return model.LibrarySyncResult{}, err
	}
	if err := library.SaveSession(d.Store, snap.SyncedAt, client.Cookies()); err != nil {
		return model.LibrarySyncResult{}, err
	}
	return buildLibrarySyncResult(snap), nil
}

// GetLibraryLoans 从本地快照读取当前在借与借阅历史（CacheOnly，0 请求，不要求 HTTP 端口）。
//
// 无快照映射 3001（引导首次同步），快照损坏 / 版本不匹配保留 3003（docs/contract.md §6 规则 6）。
func GetLibraryLoans(ctx context.Context, d Deps, mode CacheOption) (model.LibraryLoansReport, error) {
	if err := validCacheOption(mode); err != nil {
		return model.LibraryLoansReport{}, err
	}
	if mode != CacheOnly {
		return model.LibraryLoansReport{}, model.NewError(model.CodeInvalidArgument, "图书馆借阅查询仅支持 CacheOnly 模式")
	}
	if err := ensureDeps(d, false, true); err != nil {
		return model.LibraryLoansReport{}, err
	}
	snap, err := loadLibrarySnapshotForCacheOnly(d.Store)
	if err != nil {
		return model.LibraryLoansReport{}, err
	}
	return library.QueryLoans(snap, d.Clock.Now(), ""), nil
}

// GetLibraryShelves 从本地快照读取个人书架及架内书目（CacheOnly，0 请求，不要求 HTTP 端口）。
//
// 无快照映射 3001（引导首次同步），快照损坏 / 版本不匹配保留 3003（docs/contract.md §6 规则 6）。
func GetLibraryShelves(ctx context.Context, d Deps, mode CacheOption) (model.LibraryShelvesReport, error) {
	if err := validCacheOption(mode); err != nil {
		return model.LibraryShelvesReport{}, err
	}
	if mode != CacheOnly {
		return model.LibraryShelvesReport{}, model.NewError(model.CodeInvalidArgument, "图书馆书架查询仅支持 CacheOnly 模式")
	}
	if err := ensureDeps(d, false, true); err != nil {
		return model.LibraryShelvesReport{}, err
	}
	snap, err := loadLibrarySnapshotForCacheOnly(d.Store)
	if err != nil {
		return model.LibraryShelvesReport{}, err
	}
	return library.QueryShelves(snap, ""), nil
}

// RenewLibraryLoan 续借指定在借图书并在成功后自动回刷本地快照。
func RenewLibraryLoan(ctx context.Context, d Deps, cfg model.Config, renewRefcode string) (model.LibraryActionResult, error) {
	code := strings.TrimSpace(renewRefcode)
	if code == "" {
		return model.LibraryActionResult{}, model.NewError(model.CodeInvalidArgument, "缺少续借标识 refcode")
	}
	return runLibraryWrite(ctx, d, cfg, library.ActionRenew, "续借成功", func(c *library.Client) error {
		return c.RenewLoan(ctx, code)
	})
}

// CreateLibraryShelf 新建个人书架并在成功后自动回刷本地快照。
func CreateLibraryShelf(ctx context.Context, d Deps, cfg model.Config, name, remark string) (model.LibraryActionResult, error) {
	trimmedName := strings.TrimSpace(name)
	if trimmedName == "" {
		return model.LibraryActionResult{}, model.NewError(model.CodeInvalidArgument, "书架名称不能为空")
	}
	return runLibraryWrite(ctx, d, cfg, library.ActionShelfCreate, "书架已创建", func(c *library.Client) error {
		return c.CreateShelf(ctx, trimmedName, remark)
	})
}

// UpdateLibraryShelf 编辑个人书架名称与备注并在成功后自动回刷本地快照。
func UpdateLibraryShelf(ctx context.Context, d Deps, cfg model.Config, shelfID, name, remark string) (model.LibraryActionResult, error) {
	sid := strings.TrimSpace(shelfID)
	trimmedName := strings.TrimSpace(name)
	if sid == "" {
		return model.LibraryActionResult{}, model.NewError(model.CodeInvalidArgument, "缺少书架 ID")
	}
	if trimmedName == "" {
		return model.LibraryActionResult{}, model.NewError(model.CodeInvalidArgument, "书架名称不能为空")
	}
	return runLibraryWrite(ctx, d, cfg, library.ActionShelfUpdate, "书架已更新", func(c *library.Client) error {
		return c.UpdateShelf(ctx, sid, trimmedName, remark)
	})
}

// DeleteLibraryShelf 删除个人书架并在成功后自动回刷本地快照。
func DeleteLibraryShelf(ctx context.Context, d Deps, cfg model.Config, shelfID string) (model.LibraryActionResult, error) {
	sid := strings.TrimSpace(shelfID)
	if sid == "" {
		return model.LibraryActionResult{}, model.NewError(model.CodeInvalidArgument, "缺少书架 ID")
	}
	return runLibraryWrite(ctx, d, cfg, library.ActionShelfDelete, "书架已删除", func(c *library.Client) error {
		return c.DeleteShelf(ctx, sid)
	})
}

// AddBookToLibraryShelf 收藏书目至指定书架（前置 getLoading == "1" 判活）并在成功后自动回刷本地快照。
func AddBookToLibraryShelf(ctx context.Context, d Deps, cfg model.Config, shelfID, bookRefcode string) (model.LibraryActionResult, error) {
	sid := strings.TrimSpace(shelfID)
	bcode := strings.TrimSpace(bookRefcode)
	if sid == "" {
		return model.LibraryActionResult{}, model.NewError(model.CodeInvalidArgument, "缺少目标书架 ID")
	}
	if bcode == "" {
		return model.LibraryActionResult{}, model.NewError(model.CodeInvalidArgument, "缺少书目 refcode")
	}
	return runLibraryWrite(ctx, d, cfg, library.ActionShelfAddBook, "已收藏至书架", func(c *library.Client) error {
		return c.AddBookToShelf(ctx, sid, bcode)
	})
}

// RemoveBookFromLibraryShelf 从指定书架移出单本书并在成功后自动回刷本地快照。
func RemoveBookFromLibraryShelf(ctx context.Context, d Deps, cfg model.Config, shelfID, itemID string) (model.LibraryActionResult, error) {
	sid := strings.TrimSpace(shelfID)
	iid := strings.TrimSpace(itemID)
	if sid == "" {
		return model.LibraryActionResult{}, model.NewError(model.CodeInvalidArgument, "缺少书架 ID")
	}
	if iid == "" {
		return model.LibraryActionResult{}, model.NewError(model.CodeInvalidArgument, "缺少书架条目 ID")
	}
	return runLibraryWrite(ctx, d, cfg, library.ActionShelfRemoveBook, "已从书架移出", func(c *library.Client) error {
		return c.RemoveBookFromShelf(ctx, sid, iid)
	})
}

// ClearLibraryData 清理本地图书馆快照与独立会话（换图书馆账号或清空凭据时调用，不影响教务/十项全能）。
func ClearLibraryData(store core.KVStore) error {
	if err := library.ClearSnapshot(store); err != nil {
		return err
	}
	return library.ClearSession(store)
}

func loadLibrarySnapshotForCacheOnly(store core.KVStore) (*library.Snapshot, error) {
	snap, err := library.LoadSnapshot(store)
	if err != nil {
		if errors.Is(err, library.ErrSnapshotAbsent) {
			return nil, model.NewError(model.CodeCredentialMissing, "本地还没有图书馆记录，请先刷新一次")
		}
		return nil, err
	}
	return snap, nil
}

func runLibraryWrite(
	ctx context.Context,
	d Deps,
	cfg model.Config,
	action string,
	successMsg string,
	writeFn func(*library.Client) error,
) (model.LibraryActionResult, error) {
	client := library.NewClient(d.HTTP, d.Clock, d.LibraryBaseURL)
	_, err := runLibraryAuth(ctx, d, cfg, client, func() (struct{}, error) {
		return struct{}{}, writeFn(client)
	})
	if err != nil {
		return model.LibraryActionResult{}, err
	}

	// 写操作已在服务端提交成功：回刷本地快照并保存最新会话。
	// 回刷失败不掩盖已提交的写结果，SyncedAt 保持可选空串（docs/contract.md §7.8）。
	syncedAt := ""
	snap, syncErr := client.Sync(ctx)
	if syncErr != nil && model.CodeOf(syncErr) == model.CodeSessionExpired {
		user := strings.TrimSpace(cfg.LibraryUser)
		pass := strings.TrimSpace(cfg.LibraryPassword)
		if loginErr := withLibraryLoginLock(ctx, func() error {
			return client.Login(ctx, user, pass)
		}); loginErr == nil {
			snap, syncErr = client.Sync(ctx)
		}
	}
	if syncErr == nil && snap != nil {
		if saveErr := library.SaveSnapshot(d.Store, snap); saveErr == nil {
			syncedAt = formatRFC3339(snap.SyncedAt)
		}
		_ = library.SaveSession(d.Store, snap.SyncedAt, client.Cookies())
	} else {
		_ = library.SaveSession(d.Store, d.Clock.Now(), client.Cookies())
	}

	return model.LibraryActionResult{
		OK:       true,
		Action:   action,
		Message:  successMsg,
		SyncedAt: syncedAt,
	}, nil
}

func runLibraryAuth[T any](
	ctx context.Context,
	d Deps,
	cfg model.Config,
	client *library.Client,
	fn func() (T, error),
) (T, error) {
	var zero T
	user := strings.TrimSpace(cfg.LibraryUser)
	pass := strings.TrimSpace(cfg.LibraryPassword)
	if user == "" || pass == "" {
		return zero, model.NewError(model.CodeCredentialMissing,
			"未配置图书馆账号，请先填写图书馆账号与密码")
	}
	if err := ensureDeps(d, true, true); err != nil {
		return zero, err
	}

	// 优先加载 library/session 复用会话；仅在无会话或返回 3002 时触发登录。
	if cookies, err := library.LoadSession(d.Store); err == nil && len(cookies) > 0 {
		client.SetCookies(cookies)
		if client.HasSession() {
			res, opErr := fn()
			if opErr == nil {
				return res, nil
			}
			if model.CodeOf(opErr) != model.CodeSessionExpired {
				return zero, opErr
			}
		}
	}

	if loginErr := withLibraryLoginLock(ctx, func() error {
		return client.Login(ctx, user, pass)
	}); loginErr != nil {
		return zero, loginErr
	}

	res, err := fn()
	if err == nil {
		return res, nil
	}
	if model.CodeOf(err) != model.CodeSessionExpired {
		return zero, err
	}
	return zero, model.NewError(model.CodeSessionExpired,
		"图书馆会话失效且重新登录未成功，请确认账号密码后重试")
}

func buildLibrarySyncResult(snap *library.Snapshot) model.LibrarySyncResult {
	shelfBooks := 0
	for _, s := range snap.Shelves {
		shelfBooks += len(s.Items)
	}
	return model.LibrarySyncResult{
		SyncedAt:       formatRFC3339(snap.SyncedAt),
		LoanCount:      len(snap.Loans),
		HistoryCount:   len(snap.History),
		ShelfCount:     len(snap.Shelves),
		ShelfBookCount: shelfBooks,
	}
}
