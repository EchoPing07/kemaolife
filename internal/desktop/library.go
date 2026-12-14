package desktop

import (
	"sync"
	"time"

	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/library"
)

// DefaultLibrarySyncInterval 是进入「借阅」或「书架」子视图时自动触发同步的内置节流间隔。
const DefaultLibrarySyncInterval = 5 * time.Minute

// LibrarySyncTracker 管理「图书馆（借阅 / 书架）」的按需自动同步节流、并发互斥与账号代次。
//
// 独立于 GradesSyncTracker / TenSkillsSyncTracker：不做后台轮询，也不弹系统通知；
// 仅在进入借阅 / 书架视图时按内置 5 分钟节流决定是否异步同步；手动「刷新」永不受节流限制，
// 只在已有同步在途时防并发。
type LibrarySyncTracker struct {
	mu          sync.Mutex
	clock       core.Clock
	interval    time.Duration
	inFlight    bool
	hasAttempt  bool
	lastAttempt time.Time
	generation  uint64
}

// NewLibrarySyncTracker 构造图书馆同步状态机。interval <= 0 时使用 DefaultLibrarySyncInterval。
func NewLibrarySyncTracker(clock core.Clock, interval time.Duration) *LibrarySyncTracker {
	if interval <= 0 {
		interval = DefaultLibrarySyncInterval
	}
	return &LibrarySyncTracker{
		clock:    clock,
		interval: interval,
	}
}

// TryBeginAuto 在进入「借阅」或「书架」子视图时判定是否应后台自动触发一次同步。
//
// 未配置图书馆凭据时跳过自动触发且不记录尝试时间；已有同步在途时跳过；
// 从未尝试过或距上次同步尝试已达节流间隔时放行，并记录本次尝试时刻与代次。
func (t *LibrarySyncTracker) TryBeginAuto(hasCredentials bool) (uint64, bool) {
	t.mu.Lock()
	defer t.mu.Unlock()

	if !hasCredentials || t.inFlight {
		return 0, false
	}

	now := t.now()
	if t.hasAttempt && now.Sub(t.lastAttempt) < t.interval {
		return 0, false
	}

	t.inFlight = true
	t.hasAttempt = true
	t.lastAttempt = now
	return t.generation, true
}

// TryBeginManual 在用户手动点击「刷新」时调用。
//
// 手动刷新永不受节流间隔限制；仅当已有同步在途时返回 false 防止并发重入。
func (t *LibrarySyncTracker) TryBeginManual() (uint64, bool) {
	t.mu.Lock()
	defer t.mu.Unlock()

	if t.inFlight {
		return 0, false
	}
	t.inFlight = true
	t.hasAttempt = true
	t.lastAttempt = t.now()
	return t.generation, true
}

// Finish 结束指定代次的在途同步。若期间已发生 Reset（换账号），旧代次不覆盖新代次状态。
func (t *LibrarySyncTracker) Finish(gen uint64) {
	t.mu.Lock()
	defer t.mu.Unlock()

	if gen == t.generation {
		t.inFlight = false
	}
}

// Reset 推进代次并清空在途与节流记录（用于切换图书馆账号、修改密码或清理缓存后重新允许自动同步）。
func (t *LibrarySyncTracker) Reset() uint64 {
	t.mu.Lock()
	defer t.mu.Unlock()

	t.generation++
	t.inFlight = false
	t.hasAttempt = false
	t.lastAttempt = time.Time{}
	return t.generation
}

// InFlight 返回当前是否有图书馆同步在途。
func (t *LibrarySyncTracker) InFlight() bool {
	t.mu.Lock()
	defer t.mu.Unlock()
	return t.inFlight
}

// LastAttempt 返回最近一次同步尝试时间与是否已尝试过。
func (t *LibrarySyncTracker) LastAttempt() (time.Time, bool) {
	t.mu.Lock()
	defer t.mu.Unlock()
	return t.lastAttempt, t.hasAttempt
}

func (t *LibrarySyncTracker) now() time.Time {
	if t.clock == nil {
		return time.Time{}
	}
	return t.clock.Now()
}

// ClearLibraryAccountData 在图书馆账号或密码变更时清理图书馆本地缓存/会话并重置节流跟踪器，
// 与教务数据（课表 / 成绩 / 空教室 / 十项全能）完全隔离。
//
//   - 图书馆账号变更（含清空）：调用 app.ClearLibraryData 删除 library/snapshot 与 library/session，并重置节流器；
//   - 仅图书馆密码变更：仅清理 library/session（保留已有快照），并重置节流器。
func ClearLibraryAccountData(
	store core.KVStore,
	libraryUserChanged, libraryPasswordChanged bool,
	libraryTracker *LibrarySyncTracker,
) {
	if libraryUserChanged {
		if libraryTracker != nil {
			libraryTracker.Reset()
		}
		if store != nil {
			_ = app.ClearLibraryData(store)
		}
		return
	}
	if libraryPasswordChanged {
		if store != nil {
			_ = library.ClearSession(store)
		}
		if libraryTracker != nil {
			libraryTracker.Reset()
		}
	}
}
