# 架构设计

本文回答：**各端形态与功能不同，如何只写一遍核心逻辑。** 对外契约（命令、信封、DTO、错误码、门面 `op`）见 [contract.md](contract.md)，构建与发布见 [release.md](release.md)。

## 1. 结论

**一份 `core`；差异用「端口 + 适配器」隔离；平台优化只发生在最外层。**

判断标准：`core` 不应知道自己跑在哪个平台。出现 `runtime.GOOS`，说明这段逻辑放错层了。

约 80% 代码只写一次（HTTP、解析、快照、周次计算、DTO、错误码、告警判定、用例编排、单测）；各端只写「触发器 + 呈现 + 平台能力」。

| 一份（`core` / `app`） | 各端各自实现 |
|---|---|
| CAS 登录、`Sync()`、快照编解码 | **谁触发**：进程调用 / ticker / 用户点击 |
| `Query(snapshot, date/week)` 纯计算 | **结果给谁**：stdout / 系统通知 / 屏幕 |
| 电费 `getbindroom` / `getusedetail` 请求与解析 | **存哪儿**：`0600` 文件 / DPAPI / Keystore / Keychain |
| 校园网判态与登录/下线表单构造（纯函数） | **网络 I/O**：探测 302 与 POST 由 `internal/platform` 适配器执行 |
| 共享 DTO、统一错误码、快照版本 | **UI**：无 / 原生主窗口 + 托盘或菜单栏 / Compose / SwiftUI |
| 可用天数估算、告警去重判定 | **平台优化**：连接池、退避、缓存镜像等 |

「为平台单独优化」不是改核心，而是同一组用例的不同组合方式，外加一层平台适配器。

## 2. 分层

```
┌───────────────── 触发 / 呈现层（各端独有，全部原生） ─────────────────┐
│ Android：Compose（四 tab：课表 / 速览 / 服务 / 设置，缓存优先）        │
│ iOS：SwiftUI（四 tab：课表 / 速览 / 服务 / 设置，缓存优先）            │
│ Windows：八页主窗口 + 开机自启 + ticker + 托盘                          │
│ macOS：八页主窗口 + 登录项 + ticker + 菜单栏                            │
│ Linux：八页主窗口 + XDG 自启 + ticker + 托盘                             │
│ CLI（linux / darwin）：`kemaolife timetable` 单次进程 / stdout / 退出码│
└───────────────────────────────┬───────────────────────────────────────┘
                                │ 调用同一组用例
┌───────────────────────────────▼───────────────────────────────────────┐
│ internal/app · 用例编排                                    【100% 复用】│
│ SyncTimetable / GetSchedule / GetWeekSchedule / ExportTimetableCSV     │
│ SyncGrades / GetGrades / ClearGradesData                               │
│ GetClassroomMeta / GetClassroomBuildings / QueryEmptyClassrooms        │
│ SyncTenSkills / GetTenSkills / ClearTenSkillsData（含 CAS 登录互斥锁） │
│ ListLibraryBranches / GetLibraryHotKeywords / SearchLibraryBooks /     │
│   GetLibraryBookDetail / SyncLibrary / GetLibraryLoans /               │
│   GetLibraryShelves / RenewLibraryLoan / CreateLibraryShelf / ...      │
│ CheckElectricity                                                       │
│ EnsureCampusNetwork / GetCampusNetworkStatus                           │
│ LoginCampusNetwork / LogoutCampusNetwork / ReloginCampusNetwork        │
│ （告警判定不在 app：core/alert.Evaluate 纯函数，由 desktop.Engine 调）  │
├────────────────────────────────────────────────────────────────────────┤
│ internal/core · 纯领域逻辑                                 【100% 复用】│
│ jwauth: CAS 登录 / 路径 Cookie 吸收 / 假 200 判活 / 共享会话 `jw/session`│
│ timetable: client / snapshot / parse / query(纯函数) / export(纯函数)  │
│ grades: client / protocol / parse / snapshot / query(纯函数)           │
│ classroom: client / protocol / parse / cache(`classroom/meta`)         │
│ tenskills: auth(slogin) / session(`sxqn/session`) / client / parse /   │
│            snapshot / query(纯函数)                                     │
│ library: auth(DES-ECB + getLoading) / session(`library/session`) /     │
│          protocol / parse / client / snapshot(`library/snapshot`) /    │
│          cover(占位图检测)                                             │
│ electricity: client / protocol / flexjson / estimate                  │
│ campusnet: status 判定 / auth 表单构造（纯函数）                        │
│ alert: evaluate(纯函数)                                                │
│ model: DTO + 错误码 + 快照版本                                          │
└───────────────────────────────┬────────────────────────────────────────┘
                                │ 只依赖端口接口，不依赖实现
┌───────────────────────────────▼────────────────────────────────────────┐
│ core/ports: KVStore / HTTPDoer / NoRedirectDoer / Clock / Notifier    │
│             / NetworkReady / CampusNetwork / WiredEgress              │
└───────────────────────────────┬────────────────────────────────────────┘
┌───────────────────────────────▼────────────────────────────────────────┐
│ internal/platform · 适配器（build tags / 注入）                         │
│ CLI（linux / darwin）：0700 目录 / 0600 文件 / 原子写 + XDG 口径        │
│ windows：DPAPI + Portal 认证（主窗口 / 托盘 / 通知在 cmd）             │
│ macos 桌面：Application Support 下 0700/0600 文件 + Portal 认证        │
│ linux 桌面：XDG_DATA_HOME 下 0700/0600 文件 + Portal 认证              │
│ android / ios：快照复用私有目录文件存储，凭据加密留在 Kotlin / Swift   │
└────────────────────────────────────────────────────────────────────────┘
```

依赖方向恒向下：`core` 不 import `app`，`app` 不 import `cmd`，`core` 绝不 import `platform` 实现。

`internal/desktop` 是**三桌面端共用**的常驻编排（轮询 / 告警 / 窗口状态机 / 节流追踪），只依赖 `core` + ports + `app`，无平台调用，可跨平台单测。`Engine.Deps()` 向 `cmd` 暴露课表用例所需的端口副本；`Engine.QueryElectricity` 提供指定月份的手动查询，不触发告警、不修改轮询退避。主窗口、托盘/菜单栏与通知属呈现层，归 `cmd/kemaolife-desktop/ui`，不进 `internal/platform`。三桌面端主窗口统一使用 MyGo 原生 UI（构建加 `-tags=mygo_nowebview` 去掉网页加载路径）：Windows 的托盘、菜单与通知保留手写 Win32 实现并与主窗口共用桌面消息循环；macOS 与 Linux 的托盘/菜单栏、系统通知与登录项走 MyGo 桌面 API（底层分别为系统原生接口与 AppIndicator / libnotify）。

## 3. 目录结构

```
kemaolife/                         # GitHub: EchoPing07/kemaolife
├── go.mod                         # module github.com/EchoPing07/kemaolife（单 module）
├── internal/
│   ├── core/
│   │   ├── model/                 # DaySchedule / GradeReport / ClassroomReport / TenSkillsReport / Library* / ElectricityReport / CampusStatus / ErrorCode
│   │   ├── jwauth/                # 共享教务认证：CAS 登录、路径 Cookie 吸收、假 200 判活、jw/session
│   │   ├── timetable/
│   │   │   ├── client.go          # fetchWeek1 / fetchCourses（复用 jwauth）
│   │   │   ├── snapshot.go        # 快照结构、version=3、编解码
│   │   │   ├── parse.go           # expandWeeks / parseSktime / slotTimes
│   │   │   ├── query.go           # ★ 纯函数：Query / QueryRange（后者仅内部用于当周 7 日）
│   │   │   └── export.go          # ★ 纯函数：WakeUp 课程表 CSV（BOM + CRLF、显式排序）
│   │   ├── grades/
│   │   │   ├── client.go          # cjcx_list 分页拉取（复用 jwauth）与解析
│   │   │   ├── protocol.go        # 成绩接口路径与常量
│   │   │   ├── snapshot.go        # 成绩快照（grades/snapshot, version=1，无 Cookie/内部 ID）
│   │   │   └── query.go           # ★ 纯函数：Query(snap, term, onlyFailed) + 显式稳定排序
│   │   ├── classroom/
│   │   │   ├── protocol.go        # jsjy_* 路径、大节编码与校区常量
│   │   │   ├── cache.go           # 元数据缓存（classroom/meta, version=1，无 Cookie/占座结果）
│   │   │   ├── parse.go           # 查询页 HTML、教学楼 JSON、8 元矩阵与 Fastjson $ref 解析
│   │   │   └── client.go          # FetchMeta / FetchBuildings / QueryEmpty（复用 jwauth）
│   │   ├── tenskills/
│   │   │   ├── protocol.go        # aic 门户 slogin 与 /SXQN1/api/ 常量
│   │   │   ├── auth.go            # CAS → AicLogin → slogin → Page_Load 登录链路
│   │   │   ├── session.go         # sxqn/session（version=1，含 Cookie 等同凭据）
│   │   │   ├── parse.go           # flexCode / flexFloat / HTML 预警剥离 / 隐私字段剔除
│   │   │   ├── client.go          # Sync（getUserMsg 校验本人学号 + 成绩单 + 预警 + 必修明细）
│   │   │   ├── snapshot.go        # 十项全能快照（tenskills/snapshot, version=1，无 Cookie/隐私 ID）
│   │   │   └── query.go           # ★ 纯函数：Query(snap, module, kind) + 显式稳定排序
│   │   ├── library/
│   │   │   ├── protocol.go        # OPAC 基地址、桌面 UA、40 馆藏地枚举与封面网关常量
│   │   │   ├── auth.go            # DES-ECB LoginWindow 登录、getLoading 判活与 302 拦截
│   │   │   ├── session.go         # library/session（version=1，含 ASP.NET_SessionId 等同凭据）
│   │   │   ├── parse.go           # 检索卡片、热门词、#marc11、在借/历史/书架 HTML 解析
│   │   │   ├── snapshot.go        # 图书馆快照（library/snapshot, version=1，无 Cookie）
│   │   │   └── client.go          # 公开检索/详情/封面探测与个人借阅/续借/书架读写
│   │   ├── electricity/
│   │   │   ├── client.go          # SWAEServlet 表单 + 双层 JSON
│   │   │   ├── protocol.go        # 命令名与字段常量
│   │   │   ├── flexjson.go        # 外层 result_/body/code_ 的实测形状兼容
│   │   │   └── estimate.go        # 近 7 日均量 → 可用天数
│   │   ├── campusnet/
│   │   │   └── campusnet.go       # ★ 纯函数：302 Location 判态 + 登录/下线表单构造
│   │   ├── alert/evaluate.go      # ★ 纯函数：阈值判定 + 去重 + 充值后重置
│   │   ├── porttest/              # 端口内存 fake（KVStore / Clock / Notifier / HTTPDoer）
│   │   └── ports.go               # 只定义接口
│   ├── desktop/                   # 三桌面端共用编排（轮询 / 告警 / 窗口状态机 / 节流追踪 / 空教室默认条件，无平台调用）
│   ├── app/                       # 用例编排
│   │   ├── deps.go                # Deps：组装平台实现
│   │   ├── cas_lock.go            # 进程内 CAS 登录互斥锁（防并发 logout 互踢会话）
│   │   ├── timetable.go           # SyncTimetable（共享 jw/session）
│   │   ├── schedule.go            # GetSchedule / GetWeekSchedule（含 CacheOption）
│   │   ├── grades.go              # SyncGrades / GetGrades / ClearGradesData
│   │   ├── classroom.go           # GetClassroomMeta / GetClassroomBuildings / QueryEmptyClassrooms / ClearClassroomMeta
│   │   ├── tenskills.go           # SyncTenSkills / GetTenSkills / ClearTenSkillsData
│   │   ├── library.go             # 图书馆公开检索/详情、SyncLibrary / GetLibraryLoans / GetLibraryShelves / 续借与书架 CRUD
│   │   ├── electricity.go         # CheckElectricity（2 主请求 + 首页采集时刻/今日用量请求）/ CheckElectricityToday（1 请求）
│   │   ├── export.go              # ExportTimetableCSV（只读快照、0 请求）
│   │   ├── config.go / timefmt.go # 配置读写与本地时区格式化
│   │   └── campusnet.go           # 校园网用例（GetCampusNetworkStatus / Login / Logout / Relogin / Ensure）
│   ├── version/                   # 仓库级发布版本号（各端共用唯一来源，见 release.md）
│   └── platform/                  # 各端适配器
│       ├── store_file.go          # KVStore：0700 目录 / 0600 文件 / 原子写（Android 复用私有目录）
│       ├── store_singlefile.go    # 整份配置文件（config.json）
│       ├── httpdoer.go            # 强制 tcp4 + DoNoRedirect
│       ├── paths.go / atomic.go   # XDG 目录与原子写（linux / darwin 同口径）
│       ├── clock.go               # RealClock
│       ├── terminal.go            # 默认关闭回显；失败时 stderr 警告后继续读
│       ├── termios_{linux,darwin,other}.go  # 按平台选 termios 实现
│       ├── notify_stub.go         # !windows && !android → NoopNotifier（CLI 不发系统通知；桌面通知由 ui.Tray 实现）
│       ├── campusnet_stub.go      # !windows && !android && !ios → StubCampusNetwork（备用 CLI 桩，返回 2001，当前无装配点）
│       ├── dpapi_windows.go / datadir_windows.go / autostart_windows.go
│       ├── datadir_darwin.go / autostart_darwin.go / egress_darwin.go
│       ├── datadir_linux.go / autostart_linux.go / egress_linux.go
│       ├── portal.go / portal_{windows,android,darwin,ios,linux,other}.go  # Portal 探测 / 登录 / 下线 / 重登（darwin 排除 ios）
│       └── requestlog.go          # Android / iOS 移动端请求记录（包在既有 Transport 外层，见 privacy.md §7）
├── cmd/
│   ├── kemaolife/                 # CLI（linux / darwin）：单二进制 + 子命令
│   ├── kemaolife-desktop/         # Windows / macOS / Linux：八页主窗口 + 常驻 + 自启 + ticker
│   │   ├── console_windows.go     # FreeConsole 兜底
│   │   ├── academic_controller.go # 教务子视图异步控制（课程成绩 / 空教室 / 十项全能）
│   │   └── ui/                    # MyGo 主窗口；Windows / Linux 托盘 / macOS 菜单栏；UI 只消费 DTO
│   └── kemaolife-mobile/          # Android / iOS：gomobile bind 薄门面（§6）
├── android/                       # Kotlin + Compose，四 tab（课表 / 速览 / 服务 / 设置）与服务二级页渲染、展示镜像与门面调用（构建见 android/README.md）
├── ios/                           # Swift + SwiftUI，四 tab 与 WidgetKit / NFC / 快捷指令（构建见 ios/README.md）
├── skills/kemaolife/SKILL.md      # agent skill
├── packaging/windows/             # Windows 便携包的安装 / 卸载脚本与 INSTALL.txt
├── packaging/macos/               # macOS .app 构建与 ad-hoc 签名打包脚本（本地与 Release 共用）
├── packaging/linux/               # Linux 桌面端安装 / 卸载 / 打包脚本与 INSTALL.txt
├── packaging/cli/                 # CLI 包 INSTALL.txt 模板
├── packaging/make_zip.py          # 保留 Unix 权限位、无资源叉的 zip / IPA 打包脚本
├── .github/workflows/             # ci.yml / ci-android.yml / release.yml（见 release.md）
├── api-docs/                      # 协议事实（唯一来源）
└── docs/                          # 本文及其余文档
```

单 module 的理由：各端共用 `model` 与错误码，拆 module 后改一次 DTO 要同步多处，必然漂移；交叉编译只需 `GOOS=... go build ./cmd/...`。

## 4. 端口

```go
// internal/core/ports.go —— 只定义，不实现
package core

type KVStore interface {
    Get(key string) ([]byte, error)
    Put(key string, v []byte) error // 实现方负责权限 / 加密 / 原子写
    Delete(key string) error
}

type HTTPDoer interface {
    Do(*http.Request) (*http.Response, error)
}

// 可选能力：CAS 跨主机登录需逐跳吸收 Cookie。
type NoRedirectDoer interface {
    DoNoRedirect(*http.Request) (*http.Response, error)
}

type Clock interface {
    Now() time.Time
}

type Notifier interface {
    Notify(title, body string) error
}

// 校园网：自动模式只问「在不在校园网、要不要先认证」。
type NetworkReady interface {
    EnsureCampusNetwork(ctx context.Context) error
}

// 校园网：Windows 手动模式与 Android 手动动作共用的原始操作。
// 纯函数（ParseProbe / 表单构造）留在 core/campusnet，I/O 由平台适配器实现。
type CampusNetwork interface {
    Status(ctx context.Context) (CampusStatus, error)
    Login(ctx context.Context) error
    Logout(ctx context.Context) error
    Relogin(ctx context.Context) error // 先判态：在线则下线 → 复探；未认证跳过下线；随后登录 → 复探确认
}

// Windows「仅有线自动认证」：主出口是否有线网卡。无法确认时返回 false（保守跳过）。
type WiredEgress interface {
    IsWired() bool
}
```

`CampusNetwork` 与 `NetworkReady` 并列，不是别名：后者是「自动恢复」的组合用例入口。

| 端口 | 隔离的差异 | 额外收益 |
|---|---|---|
| `KVStore` | `0600` 文件 / DPAPI |（移动端 Go 侧快照用应用私有目录 `0600` 文件，凭据加密留在 Kotlin Keystore / Swift Keychain） 快照可用内存实现做单测 |
| `NoRedirectDoer` | CAS 跨主机逐跳重定向 | 手动吸收路径参数里的 Cookie，避免自动跟随丢会话 |
| `HTTPDoer` | 代理、TLS、强制 IPv4、超时 | `httptest` 可模拟「会话失效返回 200」、双层 JSON、业务错误码 |
| `Clock` | 时区 | 周次、学期边界、`inSemester`、告警去重可注入任意日期做单测 |
| `Notifier` | 桌面系统通知 / no-op | 告警判定纯函数化；三桌面端实现是 `cmd/kemaolife-desktop/ui.Tray.Notify`（桌面端平台通知 API），非桌面用 `NoopNotifier` |
| `NetworkReady` | Portal / 其他认证方式 | `core` 只放纯函数；探测 / 登录的 HTTP I/O 与自签证书策略锁在平台层 |
| `CampusNetwork` | 手动判态 / 登录 / 下线 / 重登 | 三桌面端与 Android / iOS 共用 `portal.go` + 各平台 `portal_*.go` 原语，CLI 无装配点 |
| `WiredEgress` | 主出口网卡类型查询（Windows `GetAdaptersAddresses` / darwin / linux 实现） | 「仅有线自动认证」判定（三桌面端）；nil 注入表示不限制 |

**强制 IPv4**：教务 CAS 域名解析出了 AAAA 记录，但 aic 服务器没有 IPv6 监听。默认双栈拨号会先试 IPv6，连不上只能等超时（约 10 秒）再回退 IPv4。所以这里要的是**禁用 IPv6**，而不是「优选」：

```go
// internal/platform/httpdoer.go
dialer := &net.Dialer{Timeout: 5 * time.Second}
transport := &http.Transport{
    DialContext: func(ctx context.Context, network, addr string) (net.Conn, error) {
        return dialer.DialContext(ctx, "tcp4", addr) // 强制 IPv4；Windows 另叠加源地址绑定 / fake-ip 回落（见下）
    },
    TLSHandshakeTimeout: 10 * time.Second,
}
```

`Deps.HTTP` 是教务与电费共用的单一 `HTTPDoer`，`tcp4` 同时作用于两者；Portal 为独立平台适配器，不在此客户端内。

**代理 TUN 环境（Windows）**：Clash / Mihomo 等以 TUN 接管默认路由并把 DNS 劫持成
fake-ip（198.18.0.0/15）时，探测地址会被送去代理节点而非被 BRAS 拦截，学校服务器也
拒绝非校园网来源，表现为「人在校园网却判 offline / 教务同步失败」。Windows 适配器
（`portal_bind_windows.go` / `httptun_windows.go`）对此做两件事：拨号优先绑定物理网卡
源地址（数据包不经过 TUN），失败回落普通拨号；系统解析落在 fake-ip 段时改用绑定源地址
的 UDP 向公共 DNS 复核真实 IPv4。198.18.0.0/15 是基准测试保留段，不会与真实校园网地址
冲突；其它平台不注入这两个钩子，行为不变。

## 5. 用例层：触发器留在外面

```go
func SyncTimetable(ctx context.Context, d Deps, cfg model.Config) (SyncResult, error)  // 含共享会话探活
func GetSchedule(ctx context.Context, d Deps, cfg model.Config, date model.Date, mode CacheOption) (ScheduleResult, error)
func GetWeekSchedule(ctx context.Context, d Deps, cfg model.Config, week int, mode CacheOption) (WeekResult, error)
func ExportTimetableCSV(ctx context.Context, d Deps, cfg model.Config) (ExportResult, error) // 只读快照、0 请求
func SyncGrades(ctx context.Context, d Deps, cfg model.Config) (GradeSyncResult, error)    // 复用共享教务会话
func GetGrades(ctx context.Context, d Deps, cfg model.Config, filter GradesFilter, mode CacheOption) (GradesResult, error)
func ClearGradesData(store core.KVStore) error                                              // 清理成绩快照与共享教务会话
func GetClassroomMeta(ctx context.Context, d Deps, cfg model.Config, forceRefresh bool) (model.ClassroomMeta, error)
func GetClassroomBuildings(ctx context.Context, d Deps, cfg model.Config, campusID string, forceRefresh bool) (model.ClassroomBuildingList, error)
func QueryEmptyClassrooms(ctx context.Context, d Deps, cfg model.Config, q model.ClassroomQuery) (model.ClassroomReport, error)
func ClearClassroomMeta(store core.KVStore) error
func SyncTenSkills(ctx context.Context, d Deps, cfg model.Config) (model.TenSkillsSyncResult, error)
func GetTenSkills(ctx context.Context, d Deps, cfg model.Config, filter TenSkillsFilter, mode CacheOption) (TenSkillsResult, error)
func ClearTenSkillsData(store core.KVStore) error                                           // 清理十项全能快照与 sxqn/session
func ListLibraryBranches() []model.LibraryBranchOption                                      // 公开馆藏地枚举
func GetLibraryHotKeywords(ctx context.Context, d Deps) ([]model.LibraryHotKeyword, error)  // 公开热门检索词
func SearchLibraryBooks(ctx context.Context, d Deps, q LibrarySearchQuery) (model.LibrarySearchResult, error) // 公开实时检索
func GetLibraryBookDetail(ctx context.Context, d Deps, refcode string) (model.LibraryBookDetail, error)       // 公开详情与复本
func SyncLibrary(ctx context.Context, d Deps, cfg model.Config) (model.LibrarySyncResult, error)              // 登录并同步在借/历史/书架
func GetLibraryLoans(ctx context.Context, d Deps, mode CacheOption) (model.LibraryLoansReport, error)         // CacheOnly 读在借与历史
func GetLibraryShelves(ctx context.Context, d Deps, mode CacheOption) (model.LibraryShelvesReport, error)     // CacheOnly 读书架与书目
func RenewLibraryLoan(ctx context.Context, d Deps, cfg model.Config, renewRefcode string) (model.LibraryActionResult, error)
func CreateLibraryShelf(ctx context.Context, d Deps, cfg model.Config, name, remark string) (model.LibraryActionResult, error)
func UpdateLibraryShelf(ctx context.Context, d Deps, cfg model.Config, shelfID, name, remark string) (model.LibraryActionResult, error)
func DeleteLibraryShelf(ctx context.Context, d Deps, cfg model.Config, shelfID string) (model.LibraryActionResult, error)
func AddBookToLibraryShelf(ctx context.Context, d Deps, cfg model.Config, shelfID, bookRefcode string) (model.LibraryActionResult, error)
func RemoveBookFromLibraryShelf(ctx context.Context, d Deps, cfg model.Config, shelfID, itemID string) (model.LibraryActionResult, error)
func ClearLibraryData(store core.KVStore) error                                             // 清理图书馆快照与 library/session
// CacheOption：RefreshFirst = 先刷新再计算（CLI）；CacheOnly = 只读本地快照、0 请求、stale 恒 false（三桌面端 / Android / iOS）
func CheckElectricity(ctx context.Context, d Deps, cfg model.Config, yearMonth string) (model.ElectricityReport, error)
func alert.Evaluate(prev alert.State, cur model.ElectricityStatus, now time.Time, cfg alert.Config) (alert.Decision, alert.State) // ★ 纯函数
func EnsureCampusNetwork(ctx context.Context, d CampusDeps) error                    // 仅桌面端自动模式（Windows / macOS / Linux）
func GetCampusNetworkStatus(ctx context.Context, d CampusDeps) (model.CampusStatus, error)
func LoginCampusNetwork(ctx context.Context, d CampusDeps) error
func LogoutCampusNetwork(ctx context.Context, d CampusDeps) error
func ReloginCampusNetwork(ctx context.Context, d CampusDeps) error
```

差异只体现在「谁来调、多久调、结果去哪、活多久」：

桌面三端（Windows / macOS / Linux）在 `internal/desktop` 层共享同一套触发器，合并为一列；iOS 与 Android 同走门面但节流与导出细节略有差异。

| 用例 / 动作 | Android | iOS | 桌面端（Windows / macOS / Linux） | CLI（linux / darwin） |
|---|---|---|---|---|
| `GetSchedule` / `GetWeekSchedule` | `CacheOnly`：只读本地快照 | `CacheOnly`：门面 `timetable.today` / `timetable.week` 只读快照 | 首页 / 课表页与切周均 `CacheOnly`：只读本地快照，不联网 | 每次进程调用一次，`RefreshFirst`：内部先刷新 |
| `SyncTimetable` | 打开 App（不受最小查询间隔约束）、切回课表 tab（按间隔）、手动刷新 / 设置页「测试」 | 打开 / 回前台与切回课表 tab（按间隔）、手动刷新 | 启动读快照后后台同步一次；「刷新课表」独立触发，不与切周合并 | 显式 `timetable sync`（只刷新不查询） |
| `GetGrades` | 「服务 → 课程成绩」`CacheOnly` | 「服务 → 课程成绩」`grades.list` `CacheOnly` | 「教务 → 课程成绩」`CacheOnly` | 每次进程调用一次，`RefreshFirst`：先刷新再按 `--term` / `--failed` 过滤 |
| `SyncGrades` | 成绩页按间隔节流与手动刷新（共享教务会话） | 成绩页按最小查询间隔节流与手动刷新 | 教务页进入按 5 分钟节流与手动刷新 | 显式 `grades sync`（只刷新不查询） |
| `GetClassroomMeta` / `GetClassroomBuildings` / `QueryEmptyClassrooms` | 「服务 → 空教室」复用元数据并实时查询 | 「服务 → 空教室」`classroom.meta` / `buildings` / `query` 实时查询 | 「教务 → 空教室」复用元数据并实时查询 | `classroom meta`（复用元数据）与 `classroom`（实时按需查，不缓存占座） |
| `GetTenSkills` | 「服务 → 十项全能」`CacheOnly` | 「服务 → 十项全能」`tenskills.report` `CacheOnly` | 「教务 → 十项全能」`CacheOnly` | 每次进程调用一次，`RefreshFirst`：先刷新再按 `--module` / `--kind` 过滤 |
| `SyncTenSkills` | 「服务 → 十项全能」进入子视图按间隔节流与手动刷新 | 进入子视图按最小查询间隔节流（无单独节流字段） | 「教务 → 十项全能」进入子视图 5 分钟节流与手动刷新 | 显式 `tenskills sync`（只刷新不查询） |
| `SearchLibraryBooks` / `GetLibraryBookDetail` | 「找书」实时公开检索与详情（支持热门词与馆藏地） | 实时公开检索 `library.search`（仅按关键词；详情/热门词/馆藏地列表未接 UI） | 「图书馆 → 找书」实时公开检索与详情 | `library search` / `library detail`（公开实时查，无凭据） |
| `SyncLibrary` / `GetLibraryLoans` / `GetLibraryShelves` / 写操作 | 借阅与书架 `CacheOnly` + 节流/手动同步与完整续借/书架管理 | `library.loans` / `shelves` `CacheOnly` + 节流/手动同步 + 续借与新建书架（编辑/删除/加减书目未接 UI） | 「图书馆」借阅与书架 `CacheOnly` + 5 分钟节流/手动同步与完整续借/书架管理 | 不调（CLI 无图书馆个人借阅/书架） |
| `ExportTimetableCSV` | 课表页「导出课表」：只读快照，SAF 落盘 | 课表页 `timetable.export`：只读快照，经系统分享面板导出 CSV | 不调 | 不调 |
| `CheckElectricity` | 打开 App + 进入速览按间隔 + 手动刷新 | 打开 App（无条件）+ 进入速览按间隔 + 手动刷新 | `PollOnce` 启动立即查一次，之后 ticker 默认 4 小时（≥600s）；`QueryElectricity` 支持月份手动查询且不告警、不改退避 | 显式 `kemaolife electricity` |
| `CheckElectricityToday` | 不调 | 不调 | 不调（界面展示 `CheckElectricity` 报告中的 `todayUse`） | 显式 `kemaolife electricity today`（1 次首页请求） |
| `alert.Evaluate` | `electricity.alert` 调用，传入并保存 `state` 去重 | `electricity.alert` 调用，当前未传 `state`（低阈值期间可能重复通知） | 仅 `PollOnce` 电费成功后由 `desktop.Engine` 调用；月份手动查询不调 | 不调 |
| `EnsureCampusNetwork` | 不调 | 不调 | 仅自动模式，每轮电费轮询前置（可选「仅有线自动认证」） | 不调 |
| `GetCampusNetworkStatus` 等 | 「速览」页 / 手动动作前（默认仅 Wi-Fi 下探测） | 「速览」页 / 手动动作前（默认仅 Wi-Fi 下探测，经 `campusnet.status` 等手动 `op`） | 启动立即判态一次，之后独立 ticker 默认 120s（≥30s）；主窗口 / 托盘手动按钮用 `CampusNetwork` | 不调 |
| 结果去向 | Compose 四 tab + 桌面小组件 | SwiftUI 四 tab + WidgetKit 小组件 | 八页主窗口 + 托盘/菜单栏状态 + 系统通知 | stdout（`--json` 只出数据） |
| 进程生命 | 分钟级，随时被杀 | 分钟级，随时被杀 | 天级（登录时 `--background` 自启仅托盘/菜单栏，普通启动显示主窗口，不保活） | 秒级 |

CLI 不调用校园网用例。校园网用例用独立的 `app.CampusDeps`（`Clock` / `Net` / `Ready` / `Egress`），不挂在 `app.Deps` 下；`platform/campusnet_stub.go`（返回 `2001`）是备用桩，当前无装配点；`notify_stub.go` 的 `NoopNotifier` 供无桌面托盘实现的非 Windows/Android 调用点使用（三桌面端均注入各自的 `ui.Tray`）。

**移动端与三桌面端查询都走 `CacheOnly`**：课表、成绩、十项全能与图书馆在借/书架查询只读本地快照、0 请求、`stale` 恒 `false`；联网刷新是独立动作（Android / iOS 经 `timetable.sync` / `grades.sync` / `tenskills.sync` / `library.sync`，桌面端直接调用 `SyncTimetable` / `SyncGrades` / `SyncTenSkills` / `SyncLibrary`），成功后 UI 回读缓存覆盖界面。空教室 `QueryEmptyClassrooms` 与图书馆公开检索/详情在各端均按需实时查询，不缓存结果（空教室仅复用 `classroom/meta` 字典）。两者不合并的原因很直接：切周、切换标签或本地筛选如果走「查询即刷新」，等于每次操作都白打一次接口。桌面端启动先显示已有快照再后台同步课表；Android 与 iOS 触发时机的完整规则分别见 [android.md](android.md) 与 [ios.md](ios.md)。

**课表查询 = 刷新 + 计算（CLI）**：`GetSchedule` 内部先调 `SyncTimetable`，成功后用新快照计算；刷新失败则回落旧快照并置 `stale:true + syncedAt`。刷新与查询是同一个用例内的两步。

这些优化没有一个需要改 `core`：Android / iOS「不做后台」与三桌面端「常驻」只是分别调用同一组用例；告警判定走 `core/alert.Evaluate`，只写一份、只测一份。

## 6. 移动端复用：gomobile 字符串门面

`gomobile bind` 产出 Android `.aar` 与 iOS `.xcframework`，Go 只导出字符串函数；UI 分别用 Kotlin / Compose 与 Swift / SwiftUI 原生写。

- `core` / `app` 100% 复用，JNI / C 边界最窄：`gobind` 只允许导出字符串等受限类型，Go 侧只保留 `Init` / `Call` 两个字符串入口，DTO 不跨边界。
- 代价：Android 需要 SDK / NDK；iOS 需要 macOS + Xcode；`x/mobile` 非官方正式支持。Android 构建见 [android/README.md](../android/README.md)，iOS 构建见 [ios/README.md](../ios/README.md)。
- 已排除的替代方案：Go 本地服务 + WebView（浏览器内核）、Kotlin / Swift 重写查询（周次算法漂移）、Gio 全 Go UI（违背各端差异定位）。

门面的 `op` 基线、`Init` 字段与响应规则是对外契约，见 [contract.md §6](contract.md#6-移动端门面)。平台能力分工：

- 原生层启动时通过 `Init(configJSON)` 把「可写目录 + 解密后的凭据 + 设备时区」交给 Go；Go 用 `platform.NewFileStore(cacheDir)` 把快照留在应用私有目录，凭据只存在于进程内存。
- **加密与持久化留在原生层，Go 只处理内存中的凭据。**Android 设置页写 Keystore，iOS 设置页写 Keychain，保存后重新 `Init`，门面不提供 `config.*` op。
- 会话代次由 `generationStore` 守卫 `KVStore`：换账号后旧请求不能覆盖新会话快照；这不是新端口。
- 非敏感偏好、主题、课表展示镜像与小组件快照、启动时序、横向翻页、系统分享、QQ 交流群跳转、身份码跳转、NFC 记录、检查更新都留在呈现层，不重新实现业务计算，也不新增端口或门面 `op`。
- `CampusNetwork` 与封面网关：校园网探测地址与图书封面网关（`113.57.8.87`）均为 HTTP 明文。Android 用 `network_security_config.xml` 只对白名单地址放行；iOS 用 ATS 例外域只对 `5.5.5.5`、`113.57.8.87`、`qydkcz.gdkm.edu.cn` 放行明文，不设全局任意加载。封面加载器首跳禁跟随重定向，拦截 `fengmian/index.jpg` 占位图回落原生封面；Portal 自签证书跳过校验由 Go 侧 Portal 专用 HTTPS 客户端完成，不全局 `InsecureSkipVerify`。
- 时区必须由原生层传给 Go（Android 的 zoneinfo 不在 Go 默认查找路径；iOS 同样传入设备时区以保持同一口径），见 [android/README.md §6](../android/README.md)。

## 7. 桌面原生层（Windows / macOS / Linux）

三桌面端共用 `cmd/kemaolife-desktop`（按 build tag 拆 `main.go`（`windows`）/ `main_darwin.go` / `main_linux.go` 与 `ui/*_{windows,darwin,linux}.go`）和 `internal/desktop` 编排，全部是原生主窗口，不是浏览器套壳。三桌面构建（Windows / macOS / Linux Release 包与本地构建）统一加 `-tags=mygo_nowebview` 移除网页加载路径，单二进制、免 .NET。

- **Windows**：主窗口 MyGo 原生 UI（Direct3D 11 + DirectWrite），托盘、菜单与通知保留标准库 `syscall` 的 Win32 实现，自启注册表项与凭据加密继续使用 advapi32 / crypt32（DPAPI）。通知由托盘 `NIF_INFO` 承载。通知由托盘 `NIF_INFO` 承载，进程启动时设置 `Kemaolife.Desktop` AUMID 用于归类；不承诺 WinRT Toast 或操作中心归档。

主窗口固定为首页 / 课表 / 教务 / 图书馆 / 电费 / 校园网 / 设置 / 关于八页。首页、完整周课表、教务课程成绩、十项全能与图书馆在借/书架均通过 `CacheOnly` 读取快照，切周、切换页签与本地筛选不联网；空教室与图书馆找书/详情按需实时查询（空教室仅复用 `classroom/meta` 字典）；启动先读快照再后台 `SyncTimetable`，其余教务与图书馆子视图手动或进入节流刷新走各自独立用例。Windows 保存的教务密码、图书馆密码与校园网凭据均经用户级 DPAPI 加密存储。

普通启动显示主窗口；自启注册表命令带 `--background`，新实例只驻留托盘。关闭主窗口只隐藏到托盘，重复启动唤起已有主窗口，托盘左键定位「首页」。校园网页展示三态与对应动作，不展示接入详情；电费页展示完整报告和按日期升序的每日明细，月份查询使用 `Engine.QueryElectricity`，不改变默认轮询的告警与退避。

校园网默认手动模式，自动模式才做轮询前置：

```
自动模式：启动 → EnsureCampusNetwork() → CheckElectricity() → alert.Evaluate() → Notifier
手动模式：启动 → CheckElectricity() ───────────────────────────────────→ alert.Evaluate() → Notifier
                          │（前置认证失败只更新托盘状态，不阻断本轮电费，也不自动登录）
```

- **macOS**：主窗口 MyGo 原生 UI（Metal），保留交通灯标题栏，关闭只隐藏不退出；菜单栏图标左键打开「首页」、右键打开状态与动作菜单，同时出现在 Dock 与菜单栏；菜单栏、系统通知（`mygo.NewNotification`）与登录项（`mygo.App.SetOpenAtLogin`）走 MyGo 桌面 API。数据目录 `~/Library/Application Support/Kemaolife/`（`0700` / `0600`），不使用 Keychain。本机构建与 Release 打包共用 `packaging/macos/build-local-app.sh`（在 macOS 上 ad-hoc 签名并 `--verify`，Release 以 zip 发布、未经 Developer ID 签名与公证）。行为规则见 [macos.md](macos.md)。
- **Linux**：主窗口 MyGo 原生 UI（GTK 3，运行依赖系统 GTK 3），托盘走 AppIndicator（缺 `libayatana-appindicator3-1` 时仅托盘不可用，不阻断主窗口），通知走 libnotify；托盘、通知与登录项通过 MyGo 桌面 API 接入，自启写 `$XDG_CONFIG_HOME/autostart/kemaolife-desktop.desktop`（未设置时 `~/.config/autostart/`）。数据目录 `$XDG_DATA_HOME/Kemaolife/`（默认 `~/.local/share/Kemaolife/`，`0700` / `0600`）。便携包脚本在 `packaging/linux/`。行为规则见 [linux.md](linux.md)。

三桌面端行为规则的共性口径（八页主窗口、缓存与刷新分离、窗口生命周期、`--background` 自启参数、电费 ≥600s 与校园网判态 ≥30s 轮询下限、告警、设置项与关于页）以 [windows.md](windows.md) 为基准，平台差异见各自文档。

## 8. 依赖约束

| 目录 | 允许 | 禁止 |
|---|---|---|
| `internal/core/**` | 标准库、`encoding/json`、`http.Request`（经接口）、`time.Time`（经接口） | 路径、`syscall`、平台包、UI 库、全局可变状态、直接 `time.Now()`、`fmt.Print*` |
| `internal/app/**` | `core` + ports | 平台包、UI、直接文件 I/O |
| `internal/desktop/**` | `core` + ports + `app` | 平台包、UI、`runtime.GOOS`、直接 `time.Now()`、`fmt.Print*` |
| `internal/platform/**` | 平台 API、build tags、cgo/purego | 业务逻辑、DTO 定义 |
| `cmd/**` | 参数解析、输出格式、触发循环、原生 UI、组装 `Deps` | 业务逻辑、协议解析、浏览器内核 |
| `android/**` | Compose UI、渲染、凭据加密、生命周期 | 课表/电费/认证计算、浏览器内核 |
| `ios/**` | SwiftUI UI、渲染、Keychain、生命周期 | 课表/电费/认证计算、浏览器内核 |

新增平台差异时：先加端口（`internal/core/ports.go`），再写适配器；禁止在 `core` 里加 `if isWindows` 分支。每个新端口实现都要有内存 fake。

可执行的自检命令清单见 [CONTRIBUTING.md §5](../CONTRIBUTING.md)，CI 权威清单是 `.github/workflows/ci.yml`。

## 9. 复用收益

1. **周次计算只写一次只测一次**：`week1Monday` 锚点、跨周、`inSemester:false`、空课、越界周——各端不会出现「安卓算错一周」。
2. **接口变更只改一处**：网关加签名 / 改字段，改 `core` 各端同步受益。
3. **坑只踩一次**：「会话失效返回 200」、电费缺 `account` 外层仍成功、数据延迟等，全部有 `httptest` 回归。
4. **无版本漂移**：单 module + 交叉编译。