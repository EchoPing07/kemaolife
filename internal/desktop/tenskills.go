package desktop

import (
	"sync"
	"time"

	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/jwauth"
	"github.com/EchoPing07/kemaolife/internal/core/tenskills"
	"github.com/EchoPing07/kemaolife/internal/core/timetable"
)

// DefaultTenSkillsSyncInterval 是进入「十项全能」子视图时自动触发同步的内置节流间隔。
const DefaultTenSkillsSyncInterval = 5 * time.Minute

// TenSkillsSyncTracker 管理「十项全能」子视图的按需自动同步节流、并发互斥与账号代次。
//
// 独立于 GradesSyncTracker：不做后台轮询，也不弹系统通知；仅在进入子视图时按内置 5 分钟
// 节流决定是否异步同步；手动「刷新」永不受节流限制，只在已有同步在途时防并发。
type TenSkillsSyncTracker struct {
	mu          sync.Mutex
	clock       core.Clock
	interval    time.Duration
	inFlight    bool
	hasAttempt  bool
	lastAttempt time.Time
	generation  uint64
}

// NewTenSkillsSyncTracker 构造十项全能同步状态机。interval <= 0 时使用 DefaultTenSkillsSyncInterval。
func NewTenSkillsSyncTracker(clock core.Clock, interval time.Duration) *TenSkillsSyncTracker {
	if interval <= 0 {
		interval = DefaultTenSkillsSyncInterval
	}
	return &TenSkillsSyncTracker{
		clock:    clock,
		interval: interval,
	}
}

// TryBeginAuto 在进入「十项全能」子视图时判定是否应后台自动触发一次同步。
//
// 未配置教务凭据时跳过自动触发且不记录尝试时间；已有同步在途时跳过；
// 从未尝试过或距上次同步尝试已达节流间隔时放行，并记录本次尝试时刻与代次。
func (t *TenSkillsSyncTracker) TryBeginAuto(hasCredentials bool) (uint64, bool) {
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
func (t *TenSkillsSyncTracker) TryBeginManual() (uint64, bool) {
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
func (t *TenSkillsSyncTracker) Finish(gen uint64) {
	t.mu.Lock()
	defer t.mu.Unlock()

	if gen == t.generation {
		t.inFlight = false
	}
}

// Reset 推进代次并清空在途与节流记录（用于切换学号、修改教务密码或清理缓存后重新允许自动同步）。
func (t *TenSkillsSyncTracker) Reset() uint64 {
	t.mu.Lock()
	defer t.mu.Unlock()

	t.generation++
	t.inFlight = false
	t.hasAttempt = false
	t.lastAttempt = time.Time{}
	return t.generation
}

// InFlight 返回当前是否有十项全能同步在途。
func (t *TenSkillsSyncTracker) InFlight() bool {
	t.mu.Lock()
	defer t.mu.Unlock()
	return t.inFlight
}

// LastAttempt 返回最近一次同步尝试时间与是否已尝试过。
func (t *TenSkillsSyncTracker) LastAttempt() (time.Time, bool) {
	t.mu.Lock()
	defer t.mu.Unlock()
	return t.lastAttempt, t.hasAttempt
}

func (t *TenSkillsSyncTracker) now() time.Time {
	if t.clock == nil {
		return time.Time{}
	}
	return t.clock.Now()
}

// ClearEduAccountData 在学号或教务密码变更时统一清理相关本地缓存、会话并重置节流跟踪器。
//
//   - 学号变更：删除课表快照，清理成绩快照与共享教务会话（jw/session）、空教室元数据（classroom/meta）、
//     十项全能快照（tenskills/snapshot）、十项全能独立会话（sxqn/session）与 7–10 栋电费会话
//     （electricity/qydkcz_session），并重置成绩与十项全能节流器；
//   - 仅教务密码变更：清理共享教务会话（jw/session）、十项全能独立会话（sxqn/session）与
//     7–10 栋电费会话（electricity/qydkcz_session），保留已有快照并重置成绩与十项全能节流器。
func ClearEduAccountData(
	store core.KVStore,
	studentIDChanged, eduPasswordChanged bool,
	gradesTracker *GradesSyncTracker,
	tenSkillsTracker *TenSkillsSyncTracker,
) {
	if studentIDChanged {
		if gradesTracker != nil {
			gradesTracker.Reset()
		}
		if tenSkillsTracker != nil {
			tenSkillsTracker.Reset()
		}
		if store != nil {
			_ = store.Delete(timetable.SnapshotStoreKey)
			_ = app.ClearGradesData(store)
			_ = app.ClearClassroomMeta(store)
			_ = app.ClearTenSkillsData(store)
			_ = app.ClearElectricitySession(app.Deps{Store: store})
		}
		return
	}
	if eduPasswordChanged {
		if store != nil {
			_ = jwauth.ClearSession(store)
			_ = tenskills.ClearSession(store)
			_ = app.ClearElectricitySession(app.Deps{Store: store})
		}
		if gradesTracker != nil {
			gradesTracker.Reset()
		}
		if tenSkillsTracker != nil {
			tenSkillsTracker.Reset()
		}
	}
}
