// Package kemaolife 是移动端（Android / iOS）的唯一门面：只导出两个字符串入口
// Init / Call（docs/contract.md §6）。
//
// 为什么只有字符串：gobind 对导出类型限制很严（结构体切片、跨 JNI 接口都不行），
// 所以领域对象一律不跨边界，Go 内部保持强类型，只在边界付一次 JSON 编解码。
//
// 构建：
//
//	gomobile bind -target=android -androidapi 24 \
//	    -javapkg com.github.echoping07.kemaolife.bridge \
//	    -o android/app/libs/kemaolife.aar ./cmd/kemaolife-mobile
//
//	gomobile bind -target=ios,iossimulator -iosversion 17.0 \
//	    -o ios/Frameworks/Kemaolife.xcframework ./cmd/kemaolife-mobile
package kemaolife

import (
	"context"
	"encoding/json"
	"errors"
	"runtime/debug"
	"strings"
	"sync"
	"time"

	// Android 的 tzdata 在 /system/usr/share/zoneinfo，不在 Go 的默认查找路径里，
	// 不内嵌这份数据的话 time.Local 会退化成 UTC，所有时间戳都会差 8 小时
	// （「数据截至 22:48」显示成「14:48Z」）。内嵌约 450KB，换来时区确定可用。
	_ "time/tzdata"

	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/alert"
	"github.com/EchoPing07/kemaolife/internal/core/library"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/timetable"
	"github.com/EchoPing07/kemaolife/internal/platform"
	buildversion "github.com/EchoPing07/kemaolife/internal/version"
)

// defaultCustomerCode 是学校代码内置默认值（学校事实，非个人隐私）。
//
// 按 AGENTS §5.7 放在 cmd 层而不是 internal/core，用户可在设置页覆盖。
const defaultCustomerCode = "3126"

// defaultTimeout 是单次网络请求上限；课表同步含 CAS 登录 + 2 个请求，留足余量。
const defaultTimeout = 30 * time.Second

// mobileMemoryLimitBytes 与 mobileGCPercent 约束 Android 进程内 Go runtime 的软内存预算。
// 默认 GOGC=100 且无软上限，在移动端切换页面或批量请求时容易推高常驻堆；
// 24 MiB 软上限不会触发 OOM panic，只会在接近预算时更积极回收内存。
const (
	mobileMemoryLimitBytes = 24 << 20
	mobileGCPercent        = 50
)

// initConfig 是 Kotlin 通过 Init 传入的全部信息（凭据已由 Keystore 解密）。
//
// 凭据只存在于内存，Go 侧不落盘、不进日志（P5 / P2）。
type initConfig struct {
	// CacheDir 是应用私有目录下的可写目录，用于存快照（含 Cookie，等同凭据）。
	CacheDir string `json:"cacheDir"`

	// 教务：学号 + 密码（课表）。
	StudentID   string `json:"studentId"`
	EduPassword string `json:"eduPassword"`

	// 电费：楼栋体系（wanxiao / qydkcz）、独立认证开关、学校代码（仅 wanxiao）、独立学号 / 密码、房间号（仅 qydkcz）。
	ElectricityProvider     string `json:"electricityProvider"`
	ElectricitySeparateAuth bool   `json:"electricitySeparateAuth"`
	CustomerCode            string `json:"customerCode"`
	// ElectricityStudentID 仅在 ElectricitySeparateAuth=true 时生效；缺省继承教务学号与密码。
	ElectricityStudentID string `json:"electricityStudentId"`
	// ElectricityPassword 仅在 qydkcz 且 ElectricitySeparateAuth=true 时生效，绝不混用教务密码。
	ElectricityPassword string `json:"electricityPassword"`
	// ElectricityRoom 为 7–10 栋宿舍房间号（格式 <楼栋>-<房间>），只存在于内存、不落盘不进日志。
	// 留空时若 ElectricityWechatID 为含 meterId 的链接，由 app 层自动补全。
	ElectricityRoom string `json:"electricityRoom"`
	// ElectricityWechatID 为 7–10 栋微信电费凭证（完整链接 / openId / 24 位加密 wechatUserId），
	// 由 Kotlin 经 Keystore 加密落盘，Go 侧只存内存、不进日志（P5 / P2，docs/contract.md §6.2）。
	ElectricityWechatID string `json:"electricityWechatId"`

	// 图书馆：独立凭据，不复用教务密码（docs/contract.md §6.2）。
	LibraryUser     string `json:"libraryUser"`
	LibraryPassword string `json:"libraryPassword"`

	// 校园网：独立凭据，不复用教务密码。
	CampusUser        string `json:"campusUser"`
	CampusPassword    string `json:"campusPassword"`
	CampusFingerprint string `json:"campusFingerprint"`

	// TimeZone 是设备时区（Kotlin 的 TimeZone.getDefault().id，如 Asia/Shanghai）。
	// TimeZoneOffsetSeconds 是同一时刻的偏移秒数，作为 LoadLocation 失败时的兜底。
	//
	// 为什么必须由 Kotlin 传：Go 在 Android 上找不到 zoneinfo 目录，
	// time.Local 会退化成 UTC；而 core / app 的时间口径全部基于 time.Local（AGENTS §6）。
	TimeZone              string `json:"timeZone"`
	TimeZoneOffsetSeconds int    `json:"timeZoneOffsetSeconds"`

	// ResetSnapshot 为 true 时先删除本地教务与十项全能快照/会话及 qydkcz 电费会话再替换会话，不动图书馆数据：
	// 教务凭据身份变更时必须防止旧账号课表在 CacheOnly 路径先显示出来（docs/contract.md §6 规则 2）。
	ResetSnapshot bool `json:"resetSnapshot"`

	// ResetElectricitySession 为 true 时独立删除 7–10 栋电费网关会话与身份缓存
	//（electricity/qydkcz_session 与 electricity/qydkcz_identity）：
	// 变更电费账号 / 密码 / 楼栋 / 房间号 / 微信电费凭证时避免继续复用旧会话与密文（docs/contract.md §6.2）。
	ResetElectricitySession bool `json:"resetElectricitySession"`

	// ResetLibrarySnapshot 为 true 时独立删除本地图书馆快照与会话（library/snapshot 与 library/session），
	// 不动教务与十项全能数据（docs/contract.md §6.2）。
	ResetLibrarySnapshot bool `json:"resetLibrarySnapshot"`

	// ResetLibrarySession 为 true 时仅删除图书馆会话（library/session），保留本地快照：
	// 同账号修改图书馆密码后可避免继续复用旧会话（可选字段，零值无副作用）。
	ResetLibrarySession bool `json:"resetLibrarySession"`

	// RequestLog 为 true 时记录每次 HTTP 往返的方法 / URL / 标头 / 正文 / 响应元数据，
	// 供设置页「日志」查看（docs/android.md）。缺省 false = 不记录。
	//
	// 记录只存进程内存、不进 logcat；Cookie 与凭据类字段恒遮罩（P1 / P2 / P6）。
	RequestLog bool `json:"requestLog"`
}

// session 是一次 Init 组装好的依赖；配置随 Init 更新，避免每次调用重复解析。
//
// ctx / cancel 绑定会话代次：设置页保存凭据后重新 Init 会取消上一代次的在途请求，
// 避免旧账号的响应覆盖新会话写出的快照（docs/contract.md §6 规则 9）。
type session struct {
	deps   app.Deps
	campus app.CampusDeps
	cfg    model.Config
	clock  platform.RealClock

	// doer / dualStackDoer / portal 保留具体适配器类型：
	// - Init 里安装请求记录器；
	// - 重 Init 时释放旧会话的空闲连接，避免连接池滞留内存；
	// - 测试也用 doer / dualStackDoer 验证「经真实适配器发出的请求确实被记录下来」。
	doer          *platform.HTTPDoer
	dualStackDoer *platform.HTTPDoer
	portal        *platform.PortalNetwork

	ctx    context.Context
	cancel context.CancelFunc
	gen    uint64
}

var (
	mu         sync.Mutex
	cur        *session
	generation uint64

	// sharedLog 是进程级请求记录器：设置页保存凭据会重新 Init，但已记录的内容
	// 不应因为「换了一代会话」就消失 —— 用户排查的是这段时间的全部请求。
	// 默认关闭；只有用户在设置页打开才记录（docs/android.md）。
	sharedLogOnce sync.Once
	sharedLog     *platform.RequestLog
)

// currentRequestLog 取得进程级记录器（首次调用时构造）。
func currentRequestLog() *platform.RequestLog {
	sharedLogOnce.Do(func() {
		sharedLog = platform.NewRequestLog(platform.RealClock{}.Now)
	})
	return sharedLog
}

// timeZoneOnce 保证 time.Local 只写一次。
//
// time.Local 是进程级全局变量，core 里的 model.NewDate / ParseInLocation 都以它为准；
// 保存设置时会再 Init 一次，若每次都写，就会与 IO 线程上正在格式化的 Call 形成数据竞争
// （go test -race 能抓到，但 CI 未开）。时区在进程启动后按设备值固定一次是安全的折衷：
// 设备时区变更由系统重建进程，App 内不动态跟随。
var (
	timeZoneOnce     sync.Once
	memoryBudgetOnce sync.Once
)

// applyMemoryBudget 在进程首次成功校验 Init 参数时设置一次 Go 移动端内存预算。
func applyMemoryBudget() {
	memoryBudgetOnce.Do(func() {
		debug.SetGCPercent(mobileGCPercent)
		debug.SetMemoryLimit(mobileMemoryLimitBytes)
	})
}

// Init is called by Kotlin once at startup and again after the settings page
// saves (docs/contract.md §6). It returns the §2 envelope as JSON.
//
// gobind copies exported doc comments into generated Java sources, and javac
// reads them with the platform default charset (GBK on the build machine).
// Keep every comment on an exported symbol ASCII-only, otherwise the AAR build
// fails on non-ASCII bytes. Chinese rationale stays on the unexported helpers.
//
// A failed Init keeps the previous session alive: one bad call must not brick
// a running app.
func Init(configJSON string) string {
	var cfg initConfig
	if err := json.Unmarshal([]byte(configJSON), &cfg); err != nil {
		return failure(model.WrapError(model.CodeInvalidArgument, "初始化参数无法解析", err))
	}
	cacheDir := strings.TrimSpace(cfg.CacheDir)
	if cacheDir == "" {
		return failure(model.NewError(model.CodeInvalidArgument, "初始化缺少可写目录"))
	}

	store, err := platform.NewFileStore(cacheDir)
	if err != nil {
		return failure(model.WrapError(model.CodeInvalidArgument, "无法使用缓存目录", err))
	}

	// 时区与内存预算配置放在目录校验之后：失败的 Init 不允许动进程级全局状态。
	applyTimeZone(cfg.TimeZone, cfg.TimeZoneOffsetSeconds)
	applyMemoryBudget()

	clock := platform.RealClock{}
	doer := platform.NewHTTPDoer(defaultTimeout)
	dualStackDoer := platform.NewDualStackHTTPDoer(defaultTimeout)
	reqLog := currentRequestLog()
	// `requestLog` 只用于「打开」：关闭由 `log.enable` 承担。
	// 否则改一次凭据（重新 Init）就会把用户刚打开的日志悄悄关掉。
	if cfg.RequestLog {
		reqLog.SetEnabled(true)
	}

	customerCode := strings.TrimSpace(cfg.CustomerCode)
	if customerCode == "" {
		customerCode = defaultCustomerCode
	}

	// 校园网凭据每轮现读：设置页保存后重新 Init 即生效，不需要重启 App。
	cred := cfg
	portal := platform.NewPortalNetwork(func() platform.PortalCredential {
		return platform.PortalCredential{
			UserID:      cred.CampusUser,
			Password:    cred.CampusPassword,
			Fingerprint: cred.CampusFingerprint,
		}
	}, "")
	doer.SetRequestLog(reqLog)
	dualStackDoer.SetRequestLog(reqLog)
	portal.SetRequestLog(reqLog)

	s := &session{
		deps: app.Deps{
			Clock:               clock,
			HTTP:                doer,
			DualStackHTTP:       dualStackDoer,
			DefaultCustomerCode: customerCode,
		},
		campus: app.CampusDeps{Clock: clock, Net: portal, Ready: portal},
		cfg: model.Config{
			StudentID:               strings.TrimSpace(cfg.StudentID),
			EduPassword:             cfg.EduPassword,
			CustomerCode:            customerCode,
			ElectricityProvider:     strings.TrimSpace(cfg.ElectricityProvider),
			ElectricitySeparateAuth: cfg.ElectricitySeparateAuth,
			ElectricityStudentID:    strings.TrimSpace(cfg.ElectricityStudentID),
			ElectricityPassword:     cfg.ElectricityPassword,
			ElectricityRoom:         strings.TrimSpace(cfg.ElectricityRoom),
			ElectricityWechatID:     strings.TrimSpace(cfg.ElectricityWechatID),
			LibraryUser:             strings.TrimSpace(cfg.LibraryUser),
			LibraryPassword:         cfg.LibraryPassword,
		},
		clock:         clock,
		doer:          doer,
		dualStackDoer: dualStackDoer,
		portal:        portal,
	}
	s.ctx, s.cancel = context.WithCancel(context.Background())

	var (
		prevCancel        context.CancelFunc
		prevDoer          *platform.HTTPDoer
		prevDualStackDoer *platform.HTTPDoer
		prevPortal        *platform.PortalNetwork
	)
	mu.Lock()
	generation++
	s.gen = generation
	// Store 必须在发布 cur 之前装好：另一个线程拿到新 session 时不能看到 nil Store。
	// 会话代次守卫让被取消的旧同步即使已拿到响应，也不能再写快照。
	s.deps.Store = newGenerationStore(store, s.gen)
	if cur != nil {
		prevCancel = cur.cancel
		prevDoer = cur.doer
		prevDualStackDoer = cur.dualStackDoer
		prevPortal = cur.portal
	}
	cur = s
	mu.Unlock()

	// 新一代次发布后再取消旧请求并关闭旧连接池；旧 Call 会拿到 context.Canceled 并收敛成失败信封。
	if prevCancel != nil {
		prevCancel()
	}
	if prevDoer != nil {
		prevDoer.CloseIdleConnections()
	}
	if prevDualStackDoer != nil {
		prevDualStackDoer.CloseIdleConnections()
	}
	if prevPortal != nil {
		prevPortal.CloseIdleConnections()
	}

	// 旧请求已被取消 / 写入已被拦住，这时删旧快照不会留下旧账号数据。
	if cfg.ResetSnapshot {
		if err := s.deps.Store.Delete(timetable.SnapshotStoreKey); err != nil {
			return failure(model.WrapError(model.CodeNetworkDown, "清理旧快照失败", err))
		}
		if err := app.ClearGradesData(s.deps.Store); err != nil {
			return failure(model.WrapError(model.CodeNetworkDown, "清理旧成绩快照失败", err))
		}
		if err := app.ClearClassroomMeta(s.deps.Store); err != nil {
			return failure(model.WrapError(model.CodeNetworkDown, "清理旧空教室元数据失败", err))
		}
		if err := app.ClearTenSkillsData(s.deps.Store); err != nil {
			return failure(model.WrapError(model.CodeNetworkDown, "清理旧十项全能数据失败", err))
		}
	}
	if cfg.ResetSnapshot || cfg.ResetElectricitySession {
		if err := app.ClearElectricitySession(s.deps); err != nil {
			return failure(model.WrapError(model.CodeNetworkDown, "清理旧电费会话失败", err))
		}
	}
	if cfg.ResetLibrarySnapshot {
		if err := app.ClearLibraryData(s.deps.Store); err != nil {
			return failure(model.WrapError(model.CodeNetworkDown, "清理旧图书馆数据失败", err))
		}
	} else if cfg.ResetLibrarySession {
		if err := library.ClearSession(s.deps.Store); err != nil {
			return failure(model.WrapError(model.CodeNetworkDown, "清理旧图书馆会话失败", err))
		}
	}

	return success(clock.Now(), map[string]any{
		"version": buildversion.Version,
	})
}

// generationStore 让旧会话的写盘失效，同时在当前会话内存里缓存已解析的课表快照。
//
// 为什么需要代次守卫：context 取消只能拦住还在等网络的请求；已经拿到响应的旧同步
// 仍会走到 SaveSnapshot。凭据变更后再 Init 时，旧会话写进来的 Cookie / 课表
// 会污染新账号的本地状态（docs/contract.md §6 规则 9）。
//
// 为什么缓存解析后的 *timetable.Snapshot：Android 课表页滑动切周 / 预取相邻周会连续
// 调 timetable.week；缓存命中时 0 次磁盘读、0 次整学期 JSON 反序列化，写入 / 删除 /
// 重 Init 时立即失效，避免读到旧数据。
type generationStore struct {
	inner core.KVStore
	gen   uint64

	cacheMu    sync.RWMutex
	cachedSnap *timetable.Snapshot
	snapSeq    uint64
}

func newGenerationStore(inner core.KVStore, gen uint64) *generationStore {
	return &generationStore{inner: inner, gen: gen}
}

func (g *generationStore) Get(key string) ([]byte, error) { return g.inner.Get(key) }

func (g *generationStore) Put(key string, v []byte) error {
	if !isCurrentGeneration(g.gen) {
		return model.NewError(model.CodeNetworkDown, "会话已更新，写入已取消")
	}
	if key == timetable.SnapshotStoreKey {
		g.invalidateSnapshot()
		defer g.invalidateSnapshot()
	}
	return g.inner.Put(key, v)
}

func (g *generationStore) Delete(key string) error {
	if !isCurrentGeneration(g.gen) {
		return model.NewError(model.CodeNetworkDown, "会话已更新，删除已取消")
	}
	if key == timetable.SnapshotStoreKey {
		g.invalidateSnapshot()
		defer g.invalidateSnapshot()
	}
	return g.inner.Delete(key)
}

func (g *generationStore) invalidateSnapshot() {
	g.cacheMu.Lock()
	g.snapSeq++
	g.cachedSnap = nil
	g.cacheMu.Unlock()
}

// loadSnapshot 优先返回已解析的内存快照；未命中时从底层存储读盘解析一次并写回缓存。
// 用版本号 snapSeq 防止并发 Put/Delete 与正在进行的读盘竞争把旧快照重新塞回缓存。
func (g *generationStore) loadSnapshot() (*timetable.Snapshot, error) {
	g.cacheMu.RLock()
	if g.cachedSnap != nil {
		snap := g.cachedSnap
		g.cacheMu.RUnlock()
		return snap, nil
	}
	seq := g.snapSeq
	g.cacheMu.RUnlock()

	snap, err := timetable.LoadSnapshot(g.inner)
	if err != nil {
		return nil, err
	}

	g.cacheMu.Lock()
	if g.snapSeq == seq {
		g.cachedSnap = snap
	}
	g.cacheMu.Unlock()
	return snap, nil
}

func isCurrentGeneration(gen uint64) bool {
	mu.Lock()
	defer mu.Unlock()
	return cur != nil && cur.gen == gen
}

// callRequest 是门面请求（docs/contract.md §6）。op 之外的字段按 op 取用。
type callRequest struct {
	Op    string `json:"op"`
	Week  int    `json:"week"`
	Date  string `json:"date"`
	Month string `json:"month"`
	// Seq 是 `log.detail` 的条目序号，其余 op 忽略。
	Seq int64 `json:"seq"`
	// Limit / Enabled 分别给 `log.list` 与 `log.enable` 用；其余 op 忽略。
	Limit   int  `json:"limit"`
	Enabled bool `json:"enabled"`
	// OptimizeLocation 给 `timetable.export` 用，缺省 false（导出原始课室名）。
	OptimizeLocation bool `json:"optimizeLocation"`
	// Term / OnlyFailed / OnlyPassed 给 `grades.list`（及 `classroom.query` 的 term）用，其余 op 忽略。
	Term       string `json:"term"`
	OnlyFailed bool   `json:"onlyFailed"`
	OnlyPassed bool   `json:"onlyPassed"`
	// 以下字段给 `classroom.*` 用，其余 op 忽略。
	ForceRefresh bool     `json:"forceRefresh"`
	CampusID     string   `json:"campusId"`
	BuildingID   string   `json:"buildingId"`
	Weekday      int      `json:"weekday"`
	Slots        []string `json:"slots"`
	Keyword      string   `json:"keyword"`
	// Module / Kind 给 `tenskills.report` 用，其余 op 忽略。
	Module string `json:"module"`
	Kind   string `json:"kind"`
	// 以下字段给 `library.*` 用（`Keyword` 与 `classroom.query` 共用），其余 op 忽略。
	Field         string `json:"field"`
	AvailableOnly bool   `json:"availableOnly"`
	BranchID      string `json:"branchId"`
	Page          int    `json:"page"`
	PageSize      int    `json:"pageSize"`
	Refcode       string `json:"refcode"`
	Name          string `json:"name"`
	Remark        string `json:"remark"`
	ShelfID       string `json:"shelfId"`
	BookRefcode   string `json:"bookRefcode"`
	ItemID        string `json:"itemId"`
	// 以下五个字段仅给 `electricity.alert` 用（纯本地判定，0 请求；docs/contract.md §6）。
	AlertStatus      *model.ElectricityStatus `json:"status"`
	AlertMode        string                   `json:"mode"`
	BalanceThreshold float64                  `json:"balanceThreshold"`
	DaysThreshold    int                      `json:"daysThreshold"`
	AlertState       alert.State              `json:"state"`
}

// Call takes a request JSON and returns a response JSON. Unknown op yields
// error code 2001 instead of an empty success (docs/contract.md §6 rule 5).
//
// ASCII-only comment on purpose: see Init.
func Call(reqJSON string) string {
	var req callRequest
	if err := json.Unmarshal([]byte(reqJSON), &req); err != nil {
		return failure(model.WrapError(model.CodeInvalidArgument, "请求无法解析", err))
	}

	s := currentSession()
	if s == nil {
		return failure(model.NewError(model.CodeInvalidArgument, "门面尚未初始化"))
	}
	op := strings.TrimSpace(req.Op)

	switch op {
	case "ping":
		return success(s.clock.Now(), map[string]any{
			"pong":    true,
			"version": buildversion.Version,
		})
	case "timetable.sync":
		return s.timetableSync()
	case "timetable.today":
		return s.timetableDate(model.NewDate(s.clock.Now()))
	case "timetable.date":
		date, err := model.ParseDate(strings.TrimSpace(req.Date))
		if err != nil {
			return failure(model.WrapError(model.CodeInvalidArgument, "日期格式应为 YYYY-MM-DD", err))
		}
		return s.timetableDate(date)
	case "timetable.week":
		return s.timetableWeek(req.Week)
	case "timetable.export":
		// 导出整学期课表（WakeUp 课程表 CSV）：只读缓存，0 请求（docs/contract.md §6）。
		return s.timetableExport(req.OptimizeLocation)
	case "timetable.probe":
		// 设置页测试按钮：同步一次并回报耗时与课时数（docs/android.md）。
		return s.timetableProbe()
	case "grades.sync":
		return s.gradesSync()
	case "grades.list":
		return s.gradesList(req.Term, req.OnlyFailed, req.OnlyPassed)
	case "classroom.meta":
		return s.classroomMeta(req.ForceRefresh)
	case "classroom.buildings":
		return s.classroomBuildings(req.CampusID, req.ForceRefresh)
	case "classroom.query":
		return s.classroomQuery(req)
	case "tenskills.sync":
		return s.tenskillsSync()
	case "tenskills.report":
		return s.tenskillsReport(req.Module, req.Kind)
	case "library.branches":
		return s.libraryBranches()
	case "library.hotwords":
		return s.libraryHotwords()
	case "library.search":
		return s.librarySearch(req)
	case "library.detail":
		return s.libraryDetail(req.Refcode)
	case "library.sync":
		return s.librarySync()
	case "library.probe":
		return s.libraryProbe()
	case "library.loans":
		return s.libraryLoans()
	case "library.shelves":
		return s.libraryShelves()
	case "library.loan.renew":
		return s.libraryLoanRenew(req.Refcode)
	case "library.shelf.create":
		return s.libraryShelfCreate(req.Name, req.Remark)
	case "library.shelf.update":
		return s.libraryShelfUpdate(req.ShelfID, req.Name, req.Remark)
	case "library.shelf.delete":
		return s.libraryShelfDelete(req.ShelfID)
	case "library.shelf.addBook":
		return s.libraryShelfAddBook(req.ShelfID, req.BookRefcode)
	case "library.shelf.removeBook":
		return s.libraryShelfRemoveBook(req.ShelfID, req.ItemID)
	case "electricity.report":
		return s.electricityReport(req.Month)
	case "electricity.probe":
		return s.electricityProbe(req.Month)
	case "electricity.alert":
		return s.electricityAlert(req)
	case "campusnet.status":
		return s.campusStatus()
	case "campusnet.probe":
		return s.campusProbe()
	case "campusnet.login":
		return s.campusAction(app.LoginCampusNetwork)
	case "campusnet.logout":
		return s.campusAction(app.LogoutCampusNetwork)
	case "campusnet.relogin":
		return s.campusAction(app.ReloginCampusNetwork)
	case "log.enable":
		return s.logEnable(req.Enabled)
	case "log.list":
		return s.logList(req.Limit)
	case "log.detail":
		return s.logDetail(req.Seq)
	case "log.clear":
		return s.logClear()
	}
	return failure(model.NewError(model.CodeInvalidArgument, "未知 op"))
}

func currentSession() *session {
	mu.Lock()
	defer mu.Unlock()
	return cur
}

// timetableSync 对应 CLI 的 `timetable sync`：只刷新、不查询。
//
// data.syncedAt 由用例给出；信封层 syncedAt 也必须给出，保持与 CLI 同构（docs/contract.md §5）。
func (s *session) timetableSync() string {
	result, err := app.SyncTimetable(s.ctx, s.deps, s.cfg)
	if err != nil {
		return failure(err)
	}
	env := model.Success(s.clock.Now(), result)
	env.SyncedAt = result.SyncedAt
	return encode(env)
}

// loadCachedSnapshot 按 CacheOnly 口径读取快照：命中会话内存缓存时跳过读盘与 JSON 反序列化。
// 只有 ErrSnapshotAbsent（从未同步过）映射为 3001，损坏 / 版本不匹配仍保留 3003（docs/contract.md §6 规则 6）。
func (s *session) loadCachedSnapshot() (*timetable.Snapshot, error) {
	if s.deps.Store == nil {
		return nil, model.NewError(model.CodeInvalidArgument, "缺少存储端口")
	}
	var (
		snap *timetable.Snapshot
		err  error
	)
	if gs, ok := s.deps.Store.(*generationStore); ok {
		snap, err = gs.loadSnapshot()
	} else {
		snap, err = timetable.LoadSnapshot(s.deps.Store)
	}
	if err != nil {
		if errors.Is(err, timetable.ErrSnapshotAbsent) {
			return nil, model.NewError(model.CodeCredentialMissing, "本地还没有课表，请先刷新一次")
		}
		return nil, err
	}
	return snap, nil
}

// timetableDate 是 `timetable date` 的门面口径：**只读缓存**。
//
// 为什么与 CLI 不同：CLI 的查询动作自带刷新（docs/contract.md §4），而 Android 的
// 刷新是 UI 另起的独立动作 `timetable.sync`（docs/android.md）。查询直接读缓存，
// 切周、选日期、每次打开都不再联网，联网失败也照常出旧课表。
//
// 纯读缓存没有「刷新失败」这回事，所以 `stale` 恒为 false；
// 数据时间仍由信封的 `syncedAt` 给出，UI 据此显示「同步于」。
func (s *session) timetableDate(date model.Date) string {
	snap, err := s.loadCachedSnapshot()
	if err != nil {
		return failure(err)
	}
	day := timetable.Query(snap, date)
	return envelopeWithStale(s.clock.Now(), day, false, snap.SyncedAt)
}

// timetableWeek 查询指定周；week == 0 表示当周，负数也是显式周次（学期前的周）。
func (s *session) timetableWeek(week int) string {
	snap, err := s.loadCachedSnapshot()
	if err != nil {
		return failure(err)
	}
	resolved := week
	outsideSemester := false
	if resolved == 0 {
		today := model.NewDate(s.clock.Now())
		if w := timetable.CurrentWeek(snap, today); w > 0 {
			resolved = w
		} else {
			outsideSemester = true
			resolved = floorDiv(today.DaysSince(snap.Week1Monday), 7) + 1
		}
	}
	days := timetable.QueryWeek(snap, resolved)
	if outsideSemester {
		for i := range days {
			days[i].InSemester = false
			days[i].Entries = []model.Entry{}
		}
	}
	data := map[string]any{"week": resolved, "days": days}
	// lastWeek 是可选字段（0 = 未知）：Android 翻页容器用它确定翻页边界，
	// 老客户端忽略即可（docs/contract.md §7.1）。
	if snap.LastWeek > 0 {
		data["lastWeek"] = snap.LastWeek
	}
	return envelopeWithStale(s.clock.Now(), data, false, snap.SyncedAt)
}

// floorDiv 是数学意义上的整除（向负无穷取整），与 internal/app/schedule.go 同口径。
func floorDiv(a, b int) int {
	q := a / b
	if a%b != 0 && (a < 0) != (b < 0) {
		q--
	}
	return q
}

// timetableExport 导出整学期课表为 WakeUp 课程表可导入的 CSV。
//
// 与 timetable.week 同属 CacheOnly：导出的是「本机已有的课表」，不联网；
// 数据时间由信封 syncedAt 给出，UI 必须一并展示——不能让用户误以为
// 导出的是刚从教务拉下来的数据（docs/android.md）。
func (s *session) timetableExport(optimizeLocation bool) string {
	result, err := app.ExportTimetableCSV(s.ctx, s.deps, s.cfg, app.ExportOptions{
		OptimizeLocation: optimizeLocation,
	})
	if err != nil {
		return failure(err)
	}
	// 文件名与数据时间一并回带：三端不再各自拼文件名，避免出现三种命名。
	env := model.Success(s.clock.Now(), result)
	env.SyncedAt = result.SyncedAt
	return encode(env)
}

// gradesSync 对应 CLI 的 `grades sync`：联网刷新成绩快照并返回摘要，信封带 syncedAt（docs/contract.md §5 / §6）。
func (s *session) gradesSync() string {
	result, err := app.SyncGrades(s.ctx, s.deps, s.cfg)
	if err != nil {
		return failure(err)
	}
	env := model.Success(s.clock.Now(), result)
	env.SyncedAt = result.SyncedAt
	return encode(env)
}

// gradesList 对应 `grades.list`：纯读本地成绩快照（CacheOnly，0 请求，stale 恒 false；docs/contract.md §6）。
// 无快照映射 3001，损坏 / 版本不匹配保留 3003，均由 app.GetGrades 保证。
func (s *session) gradesList(term string, onlyFailed, onlyPassed bool) string {
	res, err := app.GetGrades(s.ctx, s.deps, s.cfg, app.GradesFilter{
		Term:       strings.TrimSpace(term),
		OnlyFailed: onlyFailed,
		OnlyPassed: onlyPassed,
	}, app.CacheOnly)
	if err != nil {
		return failure(err)
	}
	return envelopeWithStale(s.clock.Now(), res.Report, false, res.SyncedAt)
}

// classroomMeta 对应 `classroom.meta`：获取空教室查询元数据（支持复用/强刷 classroom/meta）。
func (s *session) classroomMeta(forceRefresh bool) string {
	meta, err := app.GetClassroomMeta(s.ctx, s.deps, s.cfg, forceRefresh)
	if err != nil {
		return failure(err)
	}
	return success(s.clock.Now(), meta)
}

// classroomBuildings 对应 `classroom.buildings`：按校区获取教学楼列表。
func (s *session) classroomBuildings(campusID string, forceRefresh bool) string {
	list, err := app.GetClassroomBuildings(s.ctx, s.deps, s.cfg, campusID, forceRefresh)
	if err != nil {
		return failure(err)
	}
	return success(s.clock.Now(), list)
}

// classroomQuery 对应 `classroom.query`：实时查询空教室（不缓存占座结果）。
func (s *session) classroomQuery(req callRequest) string {
	report, err := app.QueryEmptyClassrooms(s.ctx, s.deps, s.cfg, model.ClassroomQuery{
		Term:       req.Term,
		CampusID:   req.CampusID,
		BuildingID: req.BuildingID,
		Week:       req.Week,
		Weekday:    req.Weekday,
		Date:       req.Date,
		Slots:      req.Slots,
		Keyword:    req.Keyword,
	})
	if err != nil {
		return failure(err)
	}
	return success(s.clock.Now(), report)
}

// tenskillsSync 对应 `tenskills.sync`：联网刷新十项全能快照并返回摘要，信封带 syncedAt（docs/contract.md §5 / §6）。
func (s *session) tenskillsSync() string {
	result, err := app.SyncTenSkills(s.ctx, s.deps, s.cfg)
	if err != nil {
		return failure(err)
	}
	env := model.Success(s.clock.Now(), result)
	env.SyncedAt = result.SyncedAt
	return encode(env)
}

// tenskillsReport 对应 `tenskills.report`：纯读本地十项全能快照（CacheOnly，0 请求，stale 恒 false；docs/contract.md §6）。
// 无快照映射 3001，损坏 / 版本不匹配保留 3003，均由 app.GetTenSkills 保证。
func (s *session) tenskillsReport(module, kind string) string {
	res, err := app.GetTenSkills(s.ctx, s.deps, s.cfg, app.TenSkillsFilter{
		Module: strings.TrimSpace(module),
		Kind:   strings.TrimSpace(kind),
	}, app.CacheOnly)
	if err != nil {
		return failure(err)
	}
	return envelopeWithStale(s.clock.Now(), res.Report, false, res.SyncedAt)
}

// libraryBranches 对应 `library.branches`：返回公开馆藏地枚举列表（0 请求）。
func (s *session) libraryBranches() string {
	return success(s.clock.Now(), map[string]any{
		"branches": app.ListLibraryBranches(),
	})
}

// libraryHotwords 对应 `library.hotwords`：获取公开热门检索词（无需登录）。
func (s *session) libraryHotwords() string {
	items, err := app.GetLibraryHotKeywords(s.ctx, s.deps)
	if err != nil {
		return failure(err)
	}
	return success(s.clock.Now(), map[string]any{
		"items": items,
	})
}

// librarySearch 对应 `library.search`：实时公开馆藏检索（无需登录、不缓存结果）。
func (s *session) librarySearch(req callRequest) string {
	result, err := app.SearchLibraryBooks(s.ctx, s.deps, app.LibrarySearchQuery{
		Keyword:       req.Keyword,
		Field:         req.Field,
		AvailableOnly: req.AvailableOnly,
		BranchID:      req.BranchID,
		Page:          req.Page,
		PageSize:      req.PageSize,
	})
	if err != nil {
		return failure(err)
	}
	return success(s.clock.Now(), result)
}

// libraryDetail 对应 `library.detail`：实时公开查询书目详情与全部馆藏复本（无需登录）。
func (s *session) libraryDetail(refcode string) string {
	detail, err := app.GetLibraryBookDetail(s.ctx, s.deps, refcode)
	if err != nil {
		return failure(err)
	}
	return success(s.clock.Now(), detail)
}

// librarySync 对应 `library.sync`：登录并同步在借、借阅历史与个人书架至 library/snapshot。
func (s *session) librarySync() string {
	result, err := app.SyncLibrary(s.ctx, s.deps, s.cfg)
	if err != nil {
		return failure(err)
	}
	env := model.Success(s.clock.Now(), result)
	env.SyncedAt = result.SyncedAt
	return encode(env)
}

// libraryProbe 对应 `library.probe`：设置页「图书馆」详情页「测试」（验证账号密码与 getLoading == "1"）。
func (s *session) libraryProbe() string {
	return s.timed(func() (probeOutcome, error) {
		if err := app.ProbeLibrary(s.ctx, s.deps, s.cfg); err != nil {
			return probeOutcome{}, err
		}
		return probeOutcome{
			Detail: map[string]any{
				"checkedAt": formatRFC3339(s.clock.Now()),
			},
		}, nil
	})
}

// libraryLoans 对应 `library.loans`：纯读本地图书馆快照（CacheOnly，0 请求，stale 恒 false）。
func (s *session) libraryLoans() string {
	report, err := app.GetLibraryLoans(s.ctx, s.deps, app.CacheOnly)
	if err != nil {
		return failure(err)
	}
	return envelopeWithStaleString(s.clock.Now(), report, false, report.SyncedAt)
}

// libraryShelves 对应 `library.shelves`：纯读本地图书馆快照（CacheOnly，0 请求，stale 恒 false）。
func (s *session) libraryShelves() string {
	report, err := app.GetLibraryShelves(s.ctx, s.deps, app.CacheOnly)
	if err != nil {
		return failure(err)
	}
	return envelopeWithStaleString(s.clock.Now(), report, false, report.SyncedAt)
}

func (s *session) libraryActionEnvelope(result model.LibraryActionResult, err error) string {
	if err != nil {
		return failure(err)
	}
	env := model.Success(s.clock.Now(), result)
	if result.SyncedAt != "" {
		env.SyncedAt = result.SyncedAt
	}
	return encode(env)
}

func (s *session) libraryLoanRenew(refcode string) string {
	res, err := app.RenewLibraryLoan(s.ctx, s.deps, s.cfg, refcode)
	return s.libraryActionEnvelope(res, err)
}

func (s *session) libraryShelfCreate(name, remark string) string {
	res, err := app.CreateLibraryShelf(s.ctx, s.deps, s.cfg, name, remark)
	return s.libraryActionEnvelope(res, err)
}

func (s *session) libraryShelfUpdate(shelfID, name, remark string) string {
	res, err := app.UpdateLibraryShelf(s.ctx, s.deps, s.cfg, shelfID, name, remark)
	return s.libraryActionEnvelope(res, err)
}

func (s *session) libraryShelfDelete(shelfID string) string {
	res, err := app.DeleteLibraryShelf(s.ctx, s.deps, s.cfg, shelfID)
	return s.libraryActionEnvelope(res, err)
}

func (s *session) libraryShelfAddBook(shelfID, bookRefcode string) string {
	res, err := app.AddBookToLibraryShelf(s.ctx, s.deps, s.cfg, shelfID, bookRefcode)
	return s.libraryActionEnvelope(res, err)
}

func (s *session) libraryShelfRemoveBook(shelfID, itemID string) string {
	res, err := app.RemoveBookFromLibraryShelf(s.ctx, s.deps, s.cfg, shelfID, itemID)
	return s.libraryActionEnvelope(res, err)
}

// electricityReport 对应 `kemaolife electricity`（ElectricityReport）。
func (s *session) electricityReport(month string) string {
	report, err := app.CheckElectricity(s.ctx, s.deps, s.cfg, month)
	if err != nil {
		return failure(err)
	}
	return success(s.clock.Now(), report)
}

// electricityAlert 复用 core/alert.Evaluate 判定是否需要发低电费提醒（0 请求）。
//
// 业务判定必须留在 Go core（AGENTS A3），Kotlin 只把查询结果与去重状态传进来，
// 拿到脱敏后的标题 / 正文与新状态后再决定是否投递系统通知。Android 只在用户主动
// 打开 / 查询时评估，不设静默时段（QuietStartHour == QuietEndHour == 0）。
func (s *session) electricityAlert(req callRequest) string {
	if req.AlertStatus == nil {
		return failure(model.NewError(model.CodeInvalidArgument, "缺少电费状态"))
	}
	var mode alert.Mode
	switch strings.ToLower(strings.TrimSpace(req.AlertMode)) {
	case "", "balance":
		mode = alert.ModeBalance
	case "days":
		mode = alert.ModeDays
	default:
		return failure(model.NewError(model.CodeInvalidArgument, "不支持的通知方式"))
	}
	status := *req.AlertStatus
	// 归一化 provider 透传给 core/alert.Evaluate（7–10 栋文案结尾为「查询于 <时间>」，无 1 天延迟）。
	if strings.EqualFold(strings.TrimSpace(status.Provider), model.ElectricityProviderQydkcz) {
		status.Provider = model.ElectricityProviderQydkcz
	} else if strings.TrimSpace(status.Provider) != "" {
		status.Provider = model.ElectricityProviderWanxiao
	}
	// 防御性清空个人宿舍标识：通知正文不该依赖它（P2）。
	status.RoomName = ""
	status.RoomVerify = ""
	now := s.clock.Now()
	dec, next := alert.Evaluate(req.AlertState, status, now, alert.Config{
		Mode:             mode,
		BalanceThreshold: req.BalanceThreshold,
		DaysThreshold:    req.DaysThreshold,
	})
	return success(now, map[string]any{
		"notify": dec.Notify,
		"title":  dec.Title,
		"body":   dec.Body,
		"reason": dec.Reason.String(),
		"state":  next,
	})
}

// campusStatus 判态；offline 是正常状态，不是错误（docs/contract.md §7.4）。
func (s *session) campusStatus() string {
	status, err := app.GetCampusNetworkStatus(s.ctx, s.campus)
	if err != nil {
		return failure(err)
	}
	return success(s.clock.Now(), status)
}

// campusAction 执行手动登录 / 下线 / 重登，成功后回带最新判态。
//
// 回带判态的理由：动作本身可能「受理成功但未生效」，UI 需要立刻看到真实状态。
func (s *session) campusAction(action func(ctx context.Context, d app.CampusDeps) error) string {
	if err := action(s.ctx, s.campus); err != nil {
		return failure(err)
	}
	status, err := app.GetCampusNetworkStatus(s.ctx, s.campus)
	if err != nil {
		return failure(err)
	}
	return success(s.clock.Now(), status)
}

// probeResult 是「测试」按钮的统一回报（docs/android.md tab1 / tab2）。
//
// 测试动作一定会有个结果，所以这里刻意让信封 `ok:true`、成败放在 `data.ok`：
// 失败时也要能看到耗时与脱敏后的原因，才能在设置页判断是网络慢还是凭据错。
//
// Report / CampusStatus 是可选字段：让 UI 用**同一次请求**的结果刷新卡片，
// 不再二次联网；老客户端忽略即可（docs/contract.md §6 规则 7）。
type probeResult struct {
	OK           bool                     `json:"ok"`
	ElapsedMs    int64                    `json:"elapsedMs"`
	Code         model.ErrorCode          `json:"code,omitempty"`
	Message      string                   `json:"message"`
	Detail       map[string]any           `json:"detail,omitempty"`
	Report       *model.ElectricityReport `json:"report,omitempty"`
	CampusStatus *model.CampusStatus      `json:"campusStatus,omitempty"`
}

// probeOutcome 是一次测试动作的可展示产出。
type probeOutcome struct {
	Detail       map[string]any
	Report       *model.ElectricityReport
	CampusStatus *model.CampusStatus
}

// timed 跑一次测试动作，记录耗时并把错误收敛成 probeResult。
//
// 信封时间走注入的 Clock：与其它 op 同一口径，不在这里再读一次系统时钟。
// 失败 message 一律按错误码映射固定中文文案，绝不透传上游原文 / 用户输入（P2）。
func (s *session) timed(run func() (probeOutcome, error)) string {
	start := s.clock.Now()
	outcome, err := run()
	out := probeResult{OK: err == nil, ElapsedMs: s.clock.Now().Sub(start).Milliseconds()}
	if err != nil {
		out.Code = model.CodeOf(err)
		out.Message = model.CodeMessage(out.Code)
	} else {
		out.Detail = outcome.Detail
		out.Report = outcome.Report
		out.CampusStatus = outcome.CampusStatus
	}
	return success(s.clock.Now(), out)
}

// timetableProbe 同步一次教务并回报耗时与快照摘要。
func (s *session) timetableProbe() string {
	return s.timed(func() (probeOutcome, error) {
		result, err := app.SyncTimetable(s.ctx, s.deps, s.cfg)
		if err != nil {
			return probeOutcome{}, err
		}
		return probeOutcome{Detail: map[string]any{
			"syncedAt":    result.SyncedAt,
			"week1Monday": result.Week1Monday,
			"lastWeek":    result.LastWeek,
			"lessonCount": result.LessonCount,
		}}, nil
	})
}

// electricityProbe 查询一次电费并回报耗时与摘要（不含 roomName / roomVerify / 房间号，P2）。
func (s *session) electricityProbe(month string) string {
	return s.timed(func() (probeOutcome, error) {
		report, err := app.CheckElectricity(s.ctx, s.deps, s.cfg, month)
		if err != nil {
			return probeOutcome{}, err
		}
		// 缓存用的副本不带宿舍标识：roomName 是个人隐私，UI 也不需要它。
		report.Status.RoomName = ""
		report.Status.RoomVerify = "已脱敏"
		provider := report.Status.Provider
		if provider == "" {
			provider = s.cfg.NormalizedElectricityProvider()
		}
		detail := map[string]any{
			"provider":    provider,
			"balance":     report.Status.Balance,
			"unit":        report.Status.Unit,
			"collectedAt": report.Status.CollectedAt,
		}
		if strings.TrimSpace(report.Status.MeterStatus) != "" {
			detail["meterStatus"] = report.Status.MeterStatus
		}
		if report.Usage != nil {
			detail["monthUse"] = report.Usage.MonthUse
			detail["dataUntil"] = report.Usage.DataUntil
			detail["dayCount"] = len(report.Usage.Days)
		}
		if provider != model.ElectricityProviderQydkcz {
			if report.Status.EstimatedDays != nil {
				detail["estimatedDays"] = *report.Status.EstimatedDays
			} else {
				detail["estimatedDays"] = "" // 让 UI 显示「—」，不要序列化成字面量 null
			}
		}
		return probeOutcome{Detail: detail, Report: &report}, nil
	})
}

// campusProbe 探测一次校园网判态并回报耗时与三态。
func (s *session) campusProbe() string {
	return s.timed(func() (probeOutcome, error) {
		status, err := app.GetCampusNetworkStatus(s.ctx, s.campus)
		if err != nil {
			return probeOutcome{}, err
		}
		return probeOutcome{
			Detail: map[string]any{
				"state":     status.State,
				"checkedAt": status.CheckedAt,
			},
			CampusStatus: &status,
		}, nil
	})
}

// —— 请求记录（设置页「日志」） ——
//
// 四个 op 只为 Android 设置页服务（docs/android.md）：开关、列表（新的在前）、
// 单条详情（含已脱敏的标头与正文）、清空。数据全部来自进程内存，不落盘。

// logEnable 打开 / 关闭记录。打开时清空旧内容：
// 「开启后记录」意味着窗口从这个时刻开始，不应混入上一次留下的条目。
func (s *session) logEnable(enabled bool) string {
	l := currentRequestLog()
	if enabled && !l.Enabled() {
		l.Clear()
	}
	l.SetEnabled(enabled)
	return encode(model.Success(s.clock.Now(), map[string]any{
		"enabled": l.Enabled(),
		"count":   l.Count(),
	}))
}

// logList 返回最近 limit 条摘要（新的在前）；limit<=0 使用默认窗口。
func (s *session) logList(limit int) string {
	if limit <= 0 || limit > platform.DefaultLogEntries {
		limit = platform.DefaultLogEntries
	}
	l := currentRequestLog()
	return encode(model.Success(s.clock.Now(), map[string]any{
		"enabled": l.Enabled(),
		"count":   l.Count(),
		"entries": l.Summaries(limit),
	}))
}

// logDetail 返回一条完整记录；序号已过期（被环形窗口丢弃）时回 2001。
func (s *session) logDetail(seq int64) string {
	l := currentRequestLog()
	entry, ok := l.Find(seq)
	if !ok {
		return failure(model.NewError(model.CodeInvalidArgument, "日志条目已不存在"))
	}
	return encode(model.Success(s.clock.Now(), entry))
}

// logClear 清空记录，返回清掉的条数。
func (s *session) logClear() string {
	l := currentRequestLog()
	removed := l.Clear()
	return encode(model.Success(s.clock.Now(), map[string]any{
		"removed": removed,
		"count":   l.Count(),
	}))
}

// envelopeWithStale 组装带 stale / syncedAt 的快照信封（docs/contract.md §5）。
func envelopeWithStale(now time.Time, data any, stale bool, syncedAt time.Time) string {
	return envelopeWithStaleString(now, data, stale, formatRFC3339(syncedAt))
}

func envelopeWithStaleString(now time.Time, data any, stale bool, syncedAt string) string {
	env := model.Success(now, data)
	env.Stale = model.BoolPtr(stale)
	env.SyncedAt = syncedAt
	return encode(env)
}

func success(now time.Time, data any) string { return encode(model.Success(now, data)) }

func failure(err error) string {
	// 时间用固定语义即可：失败信封的 ts 只用于展示，不必读时钟端口。
	return encode(model.Failure(time.Now(), sanitize(err)))
}

// sanitize 保证进信封的文案不带上游原文（P2：上游文案脱敏后才可输出）。
func sanitize(err error) error {
	return model.NewError(model.CodeOf(err), model.MessageOf(err))
}

func encode(env model.Envelope) string {
	var b strings.Builder
	enc := json.NewEncoder(&b)
	enc.SetEscapeHTML(false)
	if err := enc.Encode(env); err != nil {
		// 编码失败是内部错误：返回一个手工构造的最小失败信封，绝不返回空串。
		return `{"ok":false,"error":{"code":2001,"message":"响应编码失败"}}`
	}
	return strings.TrimRight(b.String(), "\n")
}

// formatRFC3339 与 app 层同口径：本地时区，零值输出空串。
func formatRFC3339(t time.Time) string {
	if t.IsZero() {
		return ""
	}
	return t.In(time.Local).Format(time.RFC3339)
}

// applyTimeZone 把进程的本地时区设定为设备时区，且只在进程内生效一次。
//
// 优先级：按名字加载成功 > 按偏移构造固定时区。前者能自动处理夏令时，
// 后者退化为固定偏移（中国大陆无夏令时，实际等价）。
//
// 只做一次是为了避免与在途 Call 并发写 time.Local（见 timeZoneOnce 注释）；
// 失败 Init 不会走到这里（目录校验在前）。
func applyTimeZone(name string, offsetSeconds int) {
	timeZoneOnce.Do(func() { applyTimeZoneOnce(name, offsetSeconds) })
}

func applyTimeZoneOnce(name string, offsetSeconds int) {
	name = strings.TrimSpace(name)
	if name != "" {
		if loc, err := time.LoadLocation(name); err == nil {
			time.Local = loc
			return
		}
	}
	if offsetSeconds != 0 {
		zone := name
		if zone == "" {
			zone = "Local"
		}
		time.Local = time.FixedZone(zone, offsetSeconds)
	}
}

// resetTimeZoneForTest 只给本包单测重置 once，生产代码不会调用。
// 单测之间串行运行，重置后立刻由被测路径取值，不构成生产侧的数据竞争。
func resetTimeZoneForTest() { timeZoneOnce = sync.Once{} }
