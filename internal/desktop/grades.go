package desktop

import (
	"sync"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core"
)

// DefaultGradesSyncInterval 是进入「课程成绩」子视图时自动触发同步的内置节流间隔。
const DefaultGradesSyncInterval = 5 * time.Minute

// GradesSyncTracker 管理「课程成绩」子视图的按需自动同步节流、并发互斥与账号代次。
//
// 不做后台轮询，也不弹系统通知：仅在进入子视图时按内置 5 分钟节流决定是否异步同步；
// 手动「刷新成绩」永不受节流限制，只在已有同步在途时防并发。
type GradesSyncTracker struct {
	mu          sync.Mutex
	clock       core.Clock
	interval    time.Duration
	inFlight    bool
	hasAttempt  bool
	lastAttempt time.Time
	generation  uint64
}

// NewGradesSyncTracker 构造成绩同步状态机。interval <= 0 时使用 DefaultGradesSyncInterval。
func NewGradesSyncTracker(clock core.Clock, interval time.Duration) *GradesSyncTracker {
	if interval <= 0 {
		interval = DefaultGradesSyncInterval
	}
	return &GradesSyncTracker{
		clock:    clock,
		interval: interval,
	}
}

// TryBeginAuto 在进入「课程成绩」子视图时判定是否应后台自动触发一次同步。
//
// 未配置教务凭据时跳过自动触发且不记录尝试时间；已有同步在途时跳过；
// 从未尝试过或距上次同步尝试已达节流间隔时放行，并记录本次尝试时刻与代次。
func (t *GradesSyncTracker) TryBeginAuto(hasCredentials bool) (uint64, bool) {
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

// TryBeginManual 在用户手动点击「刷新成绩」时调用。
//
// 手动刷新永不受节流间隔限制；仅当已有同步在途时返回 false 防止并发重入。
func (t *GradesSyncTracker) TryBeginManual() (uint64, bool) {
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
func (t *GradesSyncTracker) Finish(gen uint64) {
	t.mu.Lock()
	defer t.mu.Unlock()

	if gen == t.generation {
		t.inFlight = false
	}
}

// Reset 推进代次并清空在途与节流记录（用于切换学号或清理成绩缓存后重新允许自动同步）。
func (t *GradesSyncTracker) Reset() uint64 {
	t.mu.Lock()
	defer t.mu.Unlock()

	t.generation++
	t.inFlight = false
	t.hasAttempt = false
	t.lastAttempt = time.Time{}
	return t.generation
}

// InFlight 返回当前是否有成绩同步在途。
func (t *GradesSyncTracker) InFlight() bool {
	t.mu.Lock()
	defer t.mu.Unlock()
	return t.inFlight
}

// LastAttempt 返回最近一次同步尝试时间与是否已尝试过。
func (t *GradesSyncTracker) LastAttempt() (time.Time, bool) {
	t.mu.Lock()
	defer t.mu.Unlock()
	return t.lastAttempt, t.hasAttempt
}

func (t *GradesSyncTracker) now() time.Time {
	if t.clock == nil {
		return time.Time{}
	}
	return t.clock.Now()
}
