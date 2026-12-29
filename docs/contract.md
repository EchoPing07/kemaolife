# 对外契约参考

本文定义各端共享的**对外契约**：命名、CLI 命令、退出码、JSON 信封、门面 `op`、数据结构、错误码。实现必须与本文一致；协议细节见 [api-docs/](../api-docs/)，架构见 [architecture.md](architecture.md)。

契约变更纪律：改命令、退出码、信封字段、DTO 字段名、错误码、门面 `op` 时，**先改本文再改代码**，涉及端同步；新增字段必须可选（零值有明确语义）；快照结构变更必须升 `Version`，旧版本直接丢弃重拉，不做兼容迁移。

## 1. 命名基线

单仓库、单 `go.mod`、单二进制 + 子命令。Go module path 采用 GitHub 仓库地址作为权威命名，各端标识围绕 `kemaolife` 派生。

| 项 | 值 |
|---|---|
| Go module | `github.com/EchoPing07/kemaolife` |
| Go import 前缀 | `github.com/EchoPing07/kemaolife/...` |
| CLI 二进制 / 主命令 | `kemaolife`（单二进制 + 子命令） |
| CLI `cmd` 目录 | `cmd/kemaolife/` |
| CLI 配置 / 缓存（linux / darwin） | `~/.config/kemaolife/config.json`（`0600`）/ `~/.cache/kemaolife/`（遵循 `XDG_CACHE_HOME`） |
| CLI skill | `skills/kemaolife/SKILL.md` |
| Windows 二进制 / `cmd` 目录 | `kemaolife-desktop.exe` / `cmd/kemaolife-desktop/` |
| Windows 平台标识 | 自启值 `KemaolifeDesktop`、进程 AUMID `Kemaolife.Desktop`（用于归类托盘 `NIF_INFO` 通知）、数据目录 `%LOCALAPPDATA%\Kemaolife\` |
| Windows 启动参数 | `--background`：仅新实例初始驻留托盘、不显示主窗口；普通双击无参数时显示主窗口。注册表自启命令为 `"<kemaolife-desktop.exe 的绝对路径>" --background` |
| macOS 桌面 `cmd` 目录 | `cmd/kemaolife-desktop/`（与 Windows 共用；darwin 构建产物为 `kemaolife-desktop`，本机以 `.app` 运行） |
| macOS 桌面平台标识 | Bundle ID `com.github.echoping07.kemaolife.desktop`、数据目录 `~/Library/Application Support/Kemaolife/` |
| macOS 启动参数 | `--background`：仅新实例初始驻留菜单栏、不显示主窗口；普通启动显示主窗口。登录项启动命令带 `--background` |
| Linux 桌面 `cmd` 目录 | `cmd/kemaolife-desktop/`（与 Windows / macOS 共用；linux 构建产物为 `kemaolife-desktop`） |
| Linux 桌面平台标识 | 桌面项 `kemaolife-desktop.desktop`、数据目录 `$XDG_DATA_HOME/Kemaolife/`（未设置时 `~/.local/share/Kemaolife/`）；不与 CLI 的 `~/.config/kemaolife` 共享 |
| Linux 启动参数 | `--background`：仅新实例初始驻留托盘、不显示主窗口；普通启动显示主窗口。XDG 自启项命令带 `--background` |
| Android Go 门面 | `cmd/kemaolife-mobile/`，`package kemaolife`；`gomobile bind -target=android -androidapi 24 -javapkg com.github.echoping07.kemaolife.bridge -o android/app/libs/kemaolife.aar ./cmd/kemaolife-mobile` |
| Android app | applicationId / namespace / Kotlin 主包 `com.github.echoping07.kemaolife` |
| iOS Go 门面 | 复用 `cmd/kemaolife-mobile/`；`gomobile bind -target=ios,iossimulator -iosversion 17.0 -o ios/Frameworks/Kemaolife.xcframework ./cmd/kemaolife-mobile` |
| iOS app | Bundle ID `com.github.echoping07.kemaolife`；Widget Bundle ID `com.github.echoping07.kemaolife.widgets`；App Group `group.com.github.echoping07.kemaolife` |

约定：

1. Android 包名全小写：`EchoPing07` 在 applicationId 段小写化为 `echoping07`；`com.github.<user>.<repo>` 与 module path 的 `github.com/<user>/<repo>` 同源反向。
2. 生成 Java 类实测落在 `com.github.echoping07.kemaolife.bridge.kemaolife.Kemaolife`（`-javapkg` 只决定前缀，末段固定取 Go 包名）；Kotlin 调 `Kemaolife.init(...)` / `Kemaolife.call(...)`。改包名须同步 `android/.../data/Bridge.kt` 与 `android/README.md`。
3. 仓库与文档不出现任何凭据明文；学校代码属学校事实，可用内置默认值（当前 `3126`）；示例中的用户自填值写 `<学校代码>`。
4. CLI 支持 linux / darwin（源码构建 + 预编译产物），windows 为后续计划；桌面端支持 Windows、macOS 与 Linux、移动端为 Android 与 iOS。内部标识（`cmd` 目录名、二进制名、AUMID、Android 包名、iOS Bundle ID、产物名）冻结，不因支持平台扩展而改名。桌面端命名用 `desktop`：主窗口程序是给人的；`agent` 一词仅指 CLI 侧的 AI agent。
5. 桌面主窗口固定为首页 / 课表 / 教务 / 图书馆 / 电费 / 校园网 / 设置 / 关于八页；Android 与 iOS 固定为四 tab（`课表 / 速览 / 服务 / 设置`），其中「速览」包含今日概览、电费与校园网；「服务」为功能入口页，当前包含「课程成绩」「空教室」「十项全能」「图书馆」「身份码」与「NFC」。关闭 Windows 主窗口只隐藏到托盘；关闭 macOS 主窗口只隐藏，不退出；关闭 Linux 主窗口只隐藏到托盘，不退出。重复启动不带 `--background` 时唤起已有主窗口（已有实例仅驻留托盘或菜单栏、主窗口尚未创建时，通知其创建并显示）；重复启动带 `--background` 时直接退出，不改变已有实例的窗口状态。Windows 托盘左键、macOS 菜单栏左键、Linux 托盘激活均打开主窗口并定位「首页」。窗口行为与完整规则见 [windows.md](windows.md)、[macos.md](macos.md) 与 [linux.md](linux.md)。

## 2. CLI 命令

```bash
kemaolife --version                             # 版本号（源码常量，不联网）
kemaolife --help                                # 帮助
kemaolife help <command>                        # 子命令帮助

kemaolife config init                                   # 交互录入学号 + 教务密码（0600）
kemaolife config set customercode <学校代码>             # 覆盖学校代码内置默认值（默认 3126）
kemaolife config set electricity-provider <wanxiao|qydkcz> # 设置电费楼栋体系（默认 wanxiao）
kemaolife config set electricity-room <房间号>           # 设置 7–10 栋宿舍房间号（qydkcz 必填，格式 <楼栋>-<房间>；保存含 meterId 的链接时会覆盖该值）
kemaolife config set electricity-open-id <链接|openId>     # 设置 7–10 栋微信 OpenID（qydkcz 必填；粘贴微信电费链接或纯 openId，保存时提取纯 openId 并把链接 meterId 覆盖填入 electricityRoom；不传参数则交互输入，空值报 2001，退出码 2）
kemaolife config set electricity-account                 # 交互配置独立电费学号与密码，或恢复继承教务
kemaolife config show                                    # 展示配置状态；学号、密码、房间号与 electricityOpenId 恒脱敏

kemaolife timetable                             # 默认当日
kemaolife timetable sync                        # 登录并刷新快照（1 登录 + 2 请求）
kemaolife timetable today                       # 当日
kemaolife timetable week [N]                    # 省略 N = 当周；N = 指定周
kemaolife timetable date <YYYY-MM-DD>           # 指定日期

kemaolife grades [--term <YYYY-YYYY-N>] [--failed] # 课程成绩查询（RefreshFirst，默认全学期）
kemaolife grades sync                              # 刷新教务成绩快照（与课表共享教务会话）

kemaolife classroom [--campus <名/ID>] [--building <名/ID>] [--week <N>] [--weekday <1-7>] [--date <YYYY-MM-DD>] [--slots <0102,0304>] [--keyword <关键字>] # 空教室实时按需查询
kemaolife classroom meta [--campus <名/ID>]        # 查当前学期/默认节次模式/校区（带 --campus 附带教学楼列表）

kemaolife tenskills [--module <德育|智育|体育|美育|劳育>] [--kind <all|regular|required>] # 十项全能查询（RefreshFirst）
kemaolife tenskills sync                           # 刷新十项全能快照

kemaolife library search <关键词> [--field <title|any_title|author|subject|isbn|call_no|class_no|barcode>] [--available] [--branch <名称或代码>] [--page <N>] [--size <20|30|50|100|200|500>] # 图书馆公开馆藏检索
kemaolife library detail <refcode>                 # 图书馆公开书目详情与馆藏复本

kemaolife electricity [--month YYYY-MM]            # wanxiao 返回余额 + 每日用量；qydkcz 仅返回剩余电量（usage: null），传 --month 报 1001
kemaolife electricity today                        # 仅 wanxiao 支持（1 请求）；qydkcz 下报 1001
```

版本号取自 `internal/version.Version`（仓库唯一来源，各端共用），不由构建参数覆盖；`commit` 由编译期 `-ldflags "-X main.commit=<提交号>"` 注入。`--version` 不联网、不读配置；带 `--json` 时走 §5 信封，`data` 为 `{"version":"<版本号>","commit":"<提交号>"}`，否则输出一行纯文本。`--help` / `help` 输出纯文本帮助，不进信封。

**配置分域**

| 域 | 字段 | 来源 |
|---|---|---|
| 教务 | 学号、教务密码 | `config init` 交互录入（亦用于同源 CAS 认证的空教室与十项全能）；默认关闭回显（无法关闭时 `stderr` 明确警告并继续读取，输入可能被看到）、不进命令行参数、不写日志 |
| 电费 | 楼栋体系 `electricityProvider`（`"wanxiao"` 或 `"qydkcz"`）、继承开关、独立电费学号 / 密码（`electricityPassword`）、房间号（`electricityRoom`）、微信 OpenID（`electricityOpenId`，Go `model.Config.ElectricityOpenID` `json:"electricityOpenId,omitempty"`）、学校代码 `customercode` | `electricityProvider` 默认 `"wanxiao"`（1–6 栋 / 11 栋，完美校园），可选 `"qydkcz"`（7–10 栋，清远电控）。独立开关「继承教务账号与密码」默认开启：开启时复用教务学号（`qydkcz` 同时复用教务密码）；关闭时使用独立电费学号（`qydkcz` 同时使用独立电费密码），**绝不混用独立学号与教务密码**。`qydkcz` 需配置宿舍房间号 `electricityRoom`（对应 `electricUserUid`，格式 `<楼栋>-<房间>`）与微信 OpenID `electricityOpenId`（持久化值为**干净的 `openId`**，由保存入口从用户粘贴的链接或纯 `openId` 提取；不支持直接把 24 位加密 `wechatUserId` 密文作为配置输入，密文由客户端调 `index` 换取并缓存在 `electricity/qydkcz_identity`），二者均走平台加密存储（Windows DPAPI / Android Keystore / iOS Keychain / macOS 与 Linux 桌面及 CLI `0600`）；`electricityOpenId` 回显恒脱敏。链接输入归一化与房间号联动规则见 §7.3。学校代码仅用于 `wanxiao`（有内置默认值，支持覆盖）。CLI 通过 `config set electricity-provider` / `electricity-room` / `electricity-open-id` / `electricity-account` 配置（密码交互录入不进命令行参数；`electricity-open-id` 支持 `<链接|openId>` 参数，也支持不传参数走终端交互输入，空值报 `2001`、退出码 `2`）。设置 `electricity-open-id` 后同时清理 `electricity/qydkcz_session` |
| 图书馆 | 图书馆账号、密码（三桌面端、Android 与 iOS 各自独立配置，CLI 不存） | 独立凭据，不复用教务密码；CLI 的 `library search` / `detail` 为公开检索，不读取/写入图书馆凭据 |
| 校园网 | 不存 | CLI 无校园网功能 |

各端配置与 CLI 分域独立，不共享文件：

- **Windows 桌面**：学号、教务密码、学校代码、图书馆凭据、校园网独立凭据及轮询 / 告警设置统一经用户级 DPAPI 加密后存于 `%LOCALAPPDATA%\Kemaolife\`，课表快照、共享教务会话、十项全能会话与图书馆会话同样加密存储。
- **macOS 桌面**：同一套设置与快照存于 `~/Library/Application Support/Kemaolife/`（目录 `0700` / 文件 `0600`），不使用 Keychain。
- **Linux 桌面**：同一套设置与快照存于 `$XDG_DATA_HOME/Kemaolife/`（默认 `~/.local/share/Kemaolife/`，目录 `0700` / 文件 `0600`），不使用系统密钥环。
- **iOS**：凭据（教务 / 电费 / 图书馆 / 校园网）由 Swift 写入 Keychain，`Init` 时解密注入 Go 进程内存；Go 快照存 App Group 容器（`group.com.github.echoping07.kemaolife`）内私有目录。

桌面主窗口 / 托盘与移动端只消费本机状态和既有 DTO，不新增配置门面或对外字段。

学校代码默认值 **3126**（学校事实，非个人隐私），写在 `cmd` 层并支持 `-ldflags -X main.defaultCustomerCode=...` 覆盖；用户可 `config set customercode <学校代码>` 再覆盖。**禁止**写成 `internal/core` 包级常量或对外发布的通用常量。`config show` 用 `customerCodeSource: "default" | "custom" | "missing"` 标注来源；`missing` 仅在默认值与用户配置都为空时出现。

`config show` 输出（示例值为占位符；`electricityProvider` 取 `"wanxiao"`｜`"qydkcz"`，`electricityAccountSource` 取 `"inherit"`｜`"custom"`，`electricityRoom` 与学号 / 密码 / 学校代码保持同一脱敏口径，恒为 `"****"`；`electricityOpenId` 已配置非空时恒为 `"****"`、未配置时为 `""`，不回显 `openId` 或链接。人类可读表格另含「OpenID」一行，同源显示 `"****"` 或 `""`）：

```json
{
  "studentId": "****",
  "eduPassword": "****",
  "customerCode": "****",
  "customerCodeSource": "default",
  "electricityProvider": "wanxiao",
  "electricityAccountSource": "inherit",
  "electricityRoom": "****",
  "electricityOpenId": "****",
  "configPath": "<用户主目录>/.config/kemaolife/config.json"
}
```

**全局参数**

| 参数 | 语义 |
|---|---|
| `--json` | `stdout` 只输出 §5 信封；诊断信息全部走 `stderr` |
| `--config <path>` | 指定配置文件（默认 `~/.config/kemaolife/config.json`；有 `XDG_CONFIG_HOME` 时优先用之；macOS 同口径） |
| `--timeout <dur>` | 单次网络超时上限（默认 30s；也接受纯秒数） |
| `--verbose` | 诊断文本输出到 `stderr`（不含个人信息） |

全局参数可放在子命令之前或之后；支持 `--flag=value`、`-h` / `-v` 别名与 `--` 终止符。`--` 可放在第一个子命令之前或其参数之后：终止符之后的内容按子命令原样参数处理；`-v` / `--version` 在子命令前后均可生效，子命令之后同样可用 `--json` / `--verbose` / `--config` / `--timeout` / `-h` / `--help`。

**约定**

- 无 `--json` 时输出人类可读表格或单行状态文本，字段与 JSON 同源；允许额外的「数据时间 / 配置引导 / 权限」提示行，不输出 DTO 之外的业务数据。`--json` 时 `stdout` 恒只有信封（交互提示一律走 `stderr`）。
- agent 侧固定带 `--json`，只读 `stdout`。
- `kemaolife timetable` 无子命令等价于 `kemaolife timetable today`。
- `kemaolife grades` 默认使用 `RefreshFirst`：先联网刷新成绩快照，失败则回落旧快照并标 `stale:true` + `syncedAt`；`--term <YYYY-YYYY-N>` 按开课学期筛选，`--failed` 仅显示不及格 / 未通过课程（含「未认定」）；`kemaolife grades sync` 只刷新不查询，失败直接报错（不回落）。当前仅接入课程成绩查询，不做平时成绩明细与等级考试成绩。
- `kemaolife classroom` 实时按需查询（不回落离线占座缓存）：支持 `--week` + `--weekday`（按周）或 `--date`（按日期），二者互斥（同传回 `2001`）；未指定模式时默认查当天。`--campus` / `--building` 均支持传名称或 ID；`--slots` 为逗号分隔大节编码；`--keyword` 按教室名称或类型在本地做过滤。`kemaolife classroom meta` 查询当前学期、默认节次模式与校区列表，带 `--campus` 时附带该校区教学楼列表。一期仅做核心筛选查询（`jsjy_query` / `jsjy_processAjax` / `jsjy_query2`），不做全校授课安排、借用记录、调停课、单格详情。
- `kemaolife tenskills` 默认使用 `RefreshFirst`：先联网刷新十项全能快照，失败则回落旧快照并标 `stale:true` + `syncedAt`；`--module <德育|智育|体育|美育|劳育>` 按五育筛选，`--kind <all|regular|required>` 按加扣分/必修类别筛选（默认 `all`）；`kemaolife tenskills sync` 只刷新不查询，失败直接报错（不回落）。一期仅做五育达标总览 + 五级排名 + 缺分与未修必修预警 + 五育加扣分/必修项目明细（`getUserMsg` / `GetStuSchoolReportDetail` / `GetStuWarningMsg` / `GetBxDetail`），不做 PNG 成图、活动与 Excel 导出。
- `kemaolife library search` 与 `kemaolife library detail <refcode>` 均为公开实时查询（无需登录、不读取/写入图书馆凭据或个人借阅/书架信息；CLI 不提供借阅、续借与书架读写功能）。`--field` 取 `title`（正题名，默认）｜`any_title`（题名）｜`author`（责任者）｜`subject`（主题）｜`isbn`（标准号）｜`call_no`（索书号）｜`class_no`（分类号）｜`barcode`（条码号）；`--available` 仅看可借复本；`--branch` 支持传馆藏地名称或代码；`--page` 为正整数页码（默认 `1`）；`--size` 为每页条数，可选 `20`/`30`/`50`/`100`/`200`/`500`（默认 `20`）。
- 课表、成绩与十项全能查询类子命令每次都会先尝试联网刷新快照，语义见 §4。`sync` 只做刷新、不查询。
- `kemaolife electricity` 按 `electricityProvider` 分流：`wanxiao`（默认，1–6 栋 / 11 栋）一次调用内部发 2 个主请求（`getbindroom` + `getusedetail`），任一失败整体报错、不返回半份数据；两个主请求成功后还会发 1 个 `getstuindexpage` 取 `collecdate`（真实采集时刻）与 `todayuse`（当日截至采集时刻的累计用量），该请求失败或缺失时 `collecdate` 静默降级到 `opdtdate`（数据截止日）、`todayUse` 为 `null`，不影响整体成功，`--month` 省略时取当月；`kemaolife electricity today` 仅发 1 次 `getstuindexpage` 请求，返回 `ElectricityToday`（缺失 `todayuse` 时报 `4002`）。`qydkcz`（7–10 栋）不传 `--month` 时返回剩余电量（`usage: null`，字段语义见 §7.3）；在 `qydkcz` 下传 `--month` 或调用 `kemaolife electricity today` 一律报 `1001`（业务不支持，退出码 `1`）。
- 周次从 `1` 起；`week` 越界时返回 `inSemester:false` 而非报错。CLI 的 `timetable week [N]` 只接受正整数（负数周次是门面能力，见 §6 规则 7）。
- 查询指向非学期内日期时，一律返回**成功信封**（`ok:true`、退出码 `0`），由 `data.inSemester:false` + `entries:[]` 标记；不产生 `error`、不触发 `1002`。`timetable week` 省略 N 且当前日期不在学期内时同样按成功返回（7 天全部 `inSemester:false`），不猜周次、不报错。
- 区段查询不作为命令暴露（`QueryRange` 仅供 `core` 内部当周 7 日计算）。
- CLI 不提供校园网状态查询，不存校园网凭据；不做 GUI、常驻、定时提醒、导出命令。

## 3. 退出码

| 码 | 含义 | agent 应对 |
|---|---|---|
| `0` | 成功 | — |
| `1` | 业务失败（接口返回业务错误码等；`inSemester:false` 不属此类） | 读 `error.message` 说明原因 |
| `2` | 参数错误 | 修正命令后再试，不要重试 |
| `3` | 凭据缺失 / 会话失效 | 引导 `kemaolife config init`、`kemaolife timetable sync`、`kemaolife grades sync` 或 `kemaolife tenskills sync` |
| `4` | 网络或接口不可用 | 课表、成绩与十项全能刷新失败会自动回落旧快照（信封 `stale:true`）；仅当连旧快照都没有时才以 `4` 退出。电费、空教室与图书馆公开检索实时查询失败按 §8 错误码映射（可为 `1` / `3` / `4`），不使用占座/电费/检索业务缓存 |

退出码与 `error.code` 必须同域映射（§8），不得出现「退出码 0 但 `ok:false`」。

## 4. 刷新与降级（CLI）

查询类快照子命令每次都先刷新快照（`timetable` / `today` / `week` / `date` / `grades` / `tenskills`），刷新失败则回落旧快照。

| 场景 | 行为 |
|---|---|
| 课表 / 成绩 / 十项全能 · 刷新成功 | 用最新快照返回，`stale:false`，`syncedAt` 为本次同步时间 |
| 课表 / 成绩 / 十项全能 · 刷新失败但有旧快照 | 沿用旧快照返回，**`stale:true` + `syncedAt`（旧快照的同步时间）**，退出码仍 `0`；不重复报 `3002` |
| 课表 / 成绩 / 十项全能 · 刷新失败且无旧快照 | 退出码 `4`（`4001`，网络不可用）/ `3`（`3001`/`3002`/`3003`，凭据 / 会话 / 快照问题） |
| 课表 / 成绩 / 十项全能 · 会话失效 | 刷新内部自动重登一次；仍失败则按上一行处理（有旧快照就 `stale:true` 返回） |
| 课表查询 · 非学期内日期 | 成功信封 + `data.inSemester:false`，退出码 `0`（与刷新成败无关） |
| `timetable sync` / `grades sync` / `tenskills sync` | 只刷新不查询；失败直接报错（不回落），退出码按错误码映射 |
| `classroom` | 实时按需查询，不回落离线占座缓存；失败按 §8 映射退出码（可复用 `classroom/meta` 元数据） |
| `library search` / `library detail` | 实时公开检索，无需登录、不缓存检索与详情结果；失败按 §8 映射退出码 |
| 电费查询 | 2 个主请求 + 1 个采集时刻请求；主请求失败按 §8 映射退出码，采集时刻请求失败静默降级；不使用缓存冒充新数据 |

要点：

1. **刷新失败不阻塞查询**：断网时课表照常可查，但必须让 agent 看到 `stale:true`，以便向用户说明「数据时间」。
2. **刷新失败不等于命令失败**：只要还有旧快照，退出码就是 `0`；`stale` 是唯一「旧数据」标记。
3. **无旧快照时才失败**：这是唯一需要用户先手动 `sync` 的场景（首次使用 / 快照被清）。缺教务凭据但有旧快照时仍按 `stale:true` 返回，退出码 `0`。
4. `sync` 与查询不合并：`sync` 用于「只想刷新、不要结果」，也是首次使用的引导步骤。
5. **会话失效的判定靠响应内容，且失效形状有两种**：① CAS 登录页 HTML；② `jw` 在会话过期后返回 HTTP `200` + 168~188 字节的 JS 跳转桩页（跳回 `aic` 的 `cas_server`），里面不含 `signupInputUserName` / 「统一身份认证」/ `__VIEWSTATE`。判据必须是「是否拿到真实教务内容」，不能只看状态码或登录页标记。
   - 漏判的后果：探活一直返回「有效」，刷新跳过重登，随后以 `4002`（锚点页解析失败）失败；而重登只在 `3002` 时触发，于是会话过期后**永久无法自愈**。
   - 因此「会话失效」必须统一报 `3002`，不得降级成 `4002`；`4002` 留给真正的结构变更（上游改版）。协议事实见 `api-docs/001-timetable` §1。
6. **登录前必须先登出 CAS SSO 会话并清空本地旧 Cookie**：快照里的 `CAS_SessionId` 仍有效时，`GET /cas_server/login` 不给登录表单而是直接 `302` 发 ticket（不校验账号密码）；残留的旧 `bzb_jsxsd` / `SERVERID_jsxsd` 也会干扰 `/jsxsd/?ticket=...` 换票并导致 `3002` 死循环。必须先 `GET /cas_server/logout`（不需凭据，失败不阻断）并清空本地会话 Cookie，否则既可能误报 `4002` 或卡死 `3002`，又会在换账号时用旧账号的 SSO 会话换票。协议事实见 `api-docs/001-timetable` §1 / §2.1。

Android 与 iOS 的动作划分与 CLI 不同，Windows 桌面也采用缓存与刷新分离：**查询只读缓存**（`CacheOnly`，0 请求，`stale` 恒 `false`），**联网刷新是独立动作**（Android / iOS 经 `timetable.sync` / `grades.sync` / `tenskills.sync` / `library.sync`，Windows 直接调用 `SyncTimetable` / `SyncGrades` / `SyncTenSkills` / `SyncLibrary`）。Android 与 iOS 的离线标记是 UI 本地状态，只由 `*.sync` 的成败维护，不是信封 `stale` 字段；Windows 启动先读快照再后台同步，切周与本地筛选不联网，同步错误在页面单独显示。本节 `stale:true` 语义专指 CLI 的 `RefreshFirst` 链路。Android 触发策略见 [android.md](android.md)，iOS 触发策略见 [ios.md](ios.md)，Windows 触发策略见 [windows.md](windows.md)。

## 5. JSON 信封

CLI `--json` 与移动端门面共用同一信封，字段名一致。

成功：

```json
{
  "ok": true,
  "data": {},
  "ts": "<响应时间>",
  "stale": false,
  "syncedAt": "<快照同步时间>"
}
```

失败：

```json
{
  "ok": false,
  "error": {"code": 3002, "message": "会话失效，需重新同步"},
  "ts": "<响应时间>"
}
```

| 字段 | 类型 | 说明 |
|---|---|---|
| `ok` | bool | 是否成功 |
| `data` | object | 业务数据，`ok:false` 时缺省 |
| `error` | object | `{code, message}`，`ok:false` 时存在 |
| `ts` | string | 响应生成时间（RFC3339，本地时区） |
| `stale` | bool | 课表、成绩、十项全能与图书馆在借/书架查询恒给出。`RefreshFirst`（CLI）刷新失败沿用旧快照时为 `true`，否则 `false`；`CacheOnly`（三桌面端与 Android / iOS `timetable.*` / `grades.list` / `tenskills.report` / `library.loans` / `library.shelves`）**恒 `false`**——纯读缓存没有「本次刷新失败」这回事，各端页面与 UI 的同步错误依据独立刷新结果单独维护。非快照查询命令可缺省 |
| `syncedAt` | string | 快照同步时间；课表、成绩、十项全能与图书馆在借/书架查询恒给出（`RefreshFirst` 刷新成功时是本次时间、`stale:true` 或 `CacheOnly` 时是本地快照的同步时间）；`timetable.sync` / `grades.sync` / `tenskills.sync` / `library.sync` 与写入后回刷动作也给出 |

`error.code` 使用 §8 的 `1001`–`5001` 域；CLI 退出码 `0/1/2/3/4` 由该域映射得出，**JSON 信封内不出现退出码**。`ok:false` 时 `data` 缺省，`ok:true` 时 `error` 缺省。所有示例按 Go 强类型 DTO 编解码。

## 6. 移动端门面

`gomobile bind` 只导出字符串函数，Kotlin / Swift 不接触领域对象。Android 与 iOS 共用同一组 `Init` / `Call` 与同一套 `op`：

```go
// cmd/kemaolife-mobile/bridge.go —— 唯一导出入口
package kemaolife

// Init 由 Kotlin / Swift 传入可写目录与解密后的凭据（不落盘、不进日志）。
func Init(configJSON string) string { /* ... */ }

// Call 请求 JSON 进，响应 JSON 出。
func Call(reqJSON string) string { /* ... */ }
```

### 6.1 op 基线

| op | 参数 | 对应 CLI | 说明 |
|---|---|---|---|
| `ping` | — | — | 自检，返回 `data{pong,version}` |
| `timetable.sync` | — | `kemaolife timetable sync` | 联网刷新快照 |
| `timetable.today` | — | `kemaolife timetable` | `CacheOnly` |
| `timetable.week` | `week`（可选，省略 = 当周） | `kemaolife timetable week [N]` | `CacheOnly` |
| `timetable.date` | `date`（`YYYY-MM-DD`） | `kemaolife timetable date` | `CacheOnly` |
| `timetable.probe` | — | — | 设置页「教务」详情页「测试」 |
| `timetable.export` | `optimizeLocation`（可选 bool，缺省 `false`） | — | 课表页「导出课表」（WakeUp CSV，见 §7.2） |
| `grades.sync` | — | `kemaolife grades sync` | 联网刷新成绩快照（与课表共享教务会话） |
| `grades.list` | `term`（可选）、`onlyFailed`（可选 bool，缺省 `false`）、`onlyPassed`（可选 bool，缺省 `false`；仅移动端门面使用，CLI 未暴露） | `kemaolife grades` | `CacheOnly`（0 请求，纯读本地成绩快照） |
| `classroom.meta` | `forceRefresh`（可选 bool，缺省 `false`） | `kemaolife classroom meta` | 返回 `ClassroomMeta`（可选复用/刷新 `classroom/meta`） |
| `classroom.buildings` | `campusId` | `kemaolife classroom meta --campus` | 返回 `ClassroomBuildingList` |
| `classroom.query` | `term`（可选）、`campusId`（可选）、`buildingId`（可选）、`week`（可选）、`weekday`（可选）、`date`（可选）、`slots`（可选）、`keyword`（可选） | `kemaolife classroom` | 实时查询空教室，返回 `ClassroomReport` |
| `tenskills.sync` | — | `kemaolife tenskills sync` | 联网刷新十项全能快照，返回 `TenSkillsSyncResult` |
| `tenskills.report` | `module`（可选）、`kind`（可选，`all`/`regular`/`required`） | `kemaolife tenskills` | `CacheOnly`（0 请求，纯读本地十项全能快照），返回 `TenSkillsReport` |
| `library.branches` | — | — | 返回 `{ "branches": [<LibraryBranchOption>] }`（门面支持；iOS 当前 UI 未调用） |
| `library.hotwords` | — | — | 返回 `{ "items": [<LibraryHotKeyword>] }`（门面支持；iOS 当前 UI 未调用） |
| `library.search` | `keyword`、`field`（可选，默认 `title`）、`availableOnly`（可选 bool，缺省 `false`）、`branchId`（可选）、`page`（可选，默认 `1`）、`pageSize`（可选，默认 `20`） | `kemaolife library search` | 实时公开馆藏检索，返回 `LibrarySearchResult` |
| `library.detail` | `refcode` | `kemaolife library detail` | 实时公开查询书目详情与全部馆藏复本，返回 `LibraryBookDetail`（门面支持；iOS 当前 UI 未调用） |
| `library.sync` | — | — | 登录并同步在借、借阅历史与书架明细至 `library/snapshot`，返回 `LibrarySyncResult` |
| `library.probe` | — | — | 设置页「图书馆」详情页「测试」（验证账号密码与 `getLoading`） |
| `library.loans` | — | — | `CacheOnly`（0 请求，纯读本地 `library/snapshot`），返回 `LibraryLoansReport` |
| `library.shelves` | — | — | `CacheOnly`（0 请求，纯读本地 `library/snapshot`），返回 `LibraryShelvesReport` |
| `library.loan.renew` | `refcode`（在借记录的 `renewRefcode`） | — | 续借指定图书并回刷快照，返回 `LibraryActionResult` |
| `library.shelf.create` | `name`、`remark`（可选） | — | 新建个人书架并回刷快照，返回 `LibraryActionResult` |
| `library.shelf.update` | `shelfId`、`name`、`remark`（可选） | — | 编辑个人书架名称与备注并回刷快照，返回 `LibraryActionResult`（门面支持；iOS 当前 UI 未调用） |
| `library.shelf.delete` | `shelfId` | — | 删除个人书架并回刷快照，返回 `LibraryActionResult`（门面支持；iOS 当前 UI 未调用） |
| `library.shelf.addBook` | `shelfId`、`bookRefcode` | — | 收藏书目至指定书架（前置 `getLoading == "1"` 判活）并回刷快照，返回 `LibraryActionResult`（门面支持；iOS 当前 UI 未调用） |
| `library.shelf.removeBook` | `shelfId`、`itemId` | — | 从指定书架移出单本书并回刷快照，返回 `LibraryActionResult`（门面支持；iOS 当前 UI 未调用） |
| `electricity.report` | `month`（`YYYY-MM`，可选） | `kemaolife electricity` | `qydkcz` 下不传 `month` 返回剩余电量（`usage: null`）；传 `month` 报 `1001` |
| `electricity.probe` | `month`（可选） | — | 设置页「电费」详情页「测试」 |
| `electricity.alert` | `status`、`mode`（可选）、`balanceThreshold`、`daysThreshold`、`state`（可选） | — | 电费低阈值提醒判定（纯计算，0 请求，复用 `core/alert.Evaluate`） |
| `campusnet.status` | — | — | |
| `campusnet.probe` | — | — | 设置页「校园网」详情页「测试」 |
| `campusnet.login` | — | — | |
| `campusnet.logout` | — | — | |
| `campusnet.relogin` | — | — | |
| `log.enable` | `enabled`（bool） | — | 设置页「日志」开关 |
| `log.list` | `limit`（可选，默认 100） | — | 设置页「日志」列表 |
| `log.detail` | `seq`（int） | — | 设置页「日志」单条详情（门面支持；iOS 当前 UI 未调用） |
| `log.clear` | — | — | 设置页「日志」清空（门面支持；iOS 当前 UI 未调用） |

### 6.2 Init 字段

`Init(configJSON)` 字段（`cmd/kemaolife-mobile/bridge.go` 的 `initConfig`；新增字段均可选，零值有明确语义）。Android（Kotlin）与 iOS（Swift 经 `GoBridge`）共用同一组字段名与口径：

| 字段 | 语义 |
|---|---|
| `cacheDir` | 应用私有可写目录，用于存快照（含 Cookie） |
| `studentId` / `eduPassword` | 教务凭据，只存在于 Go 进程内存 |
| `customerCode` / `electricityStudentId` | 电费学校代码（空则取 `cmd` 层内置默认值，仅 `wanxiao`）与可选独立电费学号（仅在 `electricitySeparateAuth=true` 时生效） |
| `electricityProvider` | 可选，`"wanxiao"`（默认，1–6 栋 / 11 栋）｜`"qydkcz"`（7–10 栋）；缺省/空视同 `"wanxiao"` |
| `electricitySeparateAuth` | 可选 bool，缺省 `false`（表示继承教务学号与密码；`true` 时改用 `electricityStudentId` 与 `electricityPassword`，绝不混用独立学号与教务密码） |
| `electricityPassword` | 可选，独立电费密码（仅 `qydkcz` 且 `electricitySeparateAuth=true` 时使用，只存在于 Go 进程内存） |
| `electricityRoom` | 可选，`qydkcz` 宿舍房间号（对应 `electricUserUid`，格式 `<楼栋>-<房间>`，只存在于 Go 进程内存；保存含 `meterId` 的链接输入时会以链接中的 `meterId` 覆盖该值） |
| `electricityOpenId` | 可选 string，默认 `""`，`qydkcz` 必填的微信 OpenID（Go `model.Config.ElectricityOpenID`，桌面 `Settings.ElectricityOpenID` `json:"electricityOpenId,omitempty"`）；持久化语义为干净的 `openId`（保存入口从链接提取纯 `openId` 或取去空白纯 `openId` 字符串；仅兼容未预解析调用方在查询时传入链接），不支持 24 位加密 `wechatUserId` 密文作为配置输入；非空时由平台加密存储（Android Keystore / iOS Keychain / Windows DPAPI / macOS 与 Linux 桌面及 CLI `0600`）落盘，配置展示恒不回显明文 |
| `libraryUser` / `libraryPassword` | 图书馆独立凭据（一般为学号，初始密码通常为身份证后 6 位），不复用教务密码，只存在于 Go 进程内存 |
| `campusUser` / `campusPassword` / `campusFingerprint` | 校园网独立凭据，不复用教务密码 |
| `timeZone` / `timeZoneOffsetSeconds` | 设备时区名与偏移兜底；`time.Local` 只在进程内校准一次 |
| `resetSnapshot` | 可选 bool，缺省 `false`（变更教务身份时置 `true`，清理教务、十项全能快照/会话与 `electricity/qydkcz_session`，不动图书馆数据） |
| `resetElectricitySession` | 可选 bool，缺省 `false`（变更电费账号 / 密码 / 楼栋，或变更 `electricityOpenId` / `electricityRoom` 时置 `true`，同时清理 `electricity/qydkcz_session` 与 `electricity/qydkcz_identity`） |
| `resetLibrarySnapshot` | 可选 bool，缺省 `false`（重设或清空图书馆账号时置 `true`，删除 `library/snapshot` 与 `library/session`） |
| `resetLibrarySession` | 可选 bool，缺省 `false`（同账号仅修改图书馆密码时置 `true`，仅删除 `library/session` 而保留 `library/snapshot`） |
| `requestLog` | 可选 bool，缺省 `false`；为 `true` 时打开请求记录 |

`cacheDir` 为空时 `Init` 回 `2001`；`customerCode` 为空时回落 `cmd` 层内置默认值；`electricityProvider` 为空视同 `"wanxiao"`；`electricitySeparateAuth` 为 `false` 时复用教务学号（`qydkcz` 同时复用教务密码），为 `true` 时仅用独立电费凭据（`electricityStudentId` / `electricityPassword`）；其余字段缺省为空串 / `0` / `false`，由对应动作自行判断凭据与能力是否可用。`Init` 成功返回 `data.version`；`ping` 与 `Init` 都只读版本常量、不联网。

### 6.3 规则

1. `op` 统一功能域命名（`timetable.*` / `grades.*` / `classroom.*` / `tenskills.*` / `library.*` / `electricity.*` / `campusnet.*` / `log.*`），不使用别名。
2. 不提供 `config.*`：Android 设置页由 Kotlin 直接写 Keystore、iOS 设置页由 Swift 直接写 Keychain 后重新 `Init(configJSON)`，凭据不经过门面回传。`resetSnapshot=true` 时在新会话发布、旧请求取消之后同时删除本地课表快照、成绩快照（`grades/snapshot`）、共享教务会话（`jw/session`）、空教室元数据（`classroom/meta`）、十项全能快照（`tenskills/snapshot`）、十项全能会话（`sxqn/session`）与 `electricity/qydkcz_session`；`resetElectricitySession=true` 时独立同时删除 `electricity/qydkcz_session` 与 `electricity/qydkcz_identity`（用于变更电费账号 / 密码 / 楼栋、`electricityOpenId` 或 `electricityRoom` 场景；`ClearElectricitySession` 与桌面 `Settings.ElectricityShouldResetSession` 同口径同时清理这两个键）；`resetLibrarySnapshot=true` 时独立删除本地图书馆快照（`library/snapshot`）与图书馆会话（`library/session`），两域身份互不干扰；`resetLibrarySession=true` 时仅删除图书馆会话（`library/session`）并保留本地快照，用于同账号改密场景。
3. 校园网 `op` **全部手动触发**；不提供自动登录 `op`（自动模式仅三桌面端 Windows / macOS / Linux）。探测失败属正常 `offline` 状态（§7.4），不是错误。
4. 响应一律使用 §5 信封；`error.code` 取 `1001`–`5001`，不输出 CLI 退出码。
5. 未实现 / 未知 `op` 返回参数错误 `2001`，不得静默返回空数据。
6. **课表、成绩、十项全能与图书馆在借/书架查询类 `op` 只读本地快照**（`CacheOnly`，0 请求，`stale` 恒 `false`）：刷新分别是独立动作 `timetable.sync`、`grades.sync`、`tenskills.sync` 与 `library.sync`。查询不要求 HTTP 端口，只依赖 `Clock` / `KVStore`；`timetable.export` 同理。`CacheOption` 只接受 `RefreshFirst` / `CacheOnly`，其他值返回 `2001`。无快照时：仅「快照文件不存在 / 无内容」映射 `3001`（文案为「先刷新一次」）以引导首次同步；快照损坏、版本不匹配、内容不完整或读取失败仍保留 `3003`（文案提示「请重新同步」），不压成配置问题。`timetable.week` 的 `week=0`（或省略）表示当周；正 / 负整数均表示显式周次，负数用于学期开始前的周，Java/Kotlin 侧切周不会跳回当周。空教室 `classroom.query` 与图书馆公开检索/详情（`library.search` / `library.detail` / `library.hotwords`）为按需实时查询（不缓存结果）。
7. `*.probe` 四个 `op` 是「测试」按钮专用：动作本身的成败放在 `data.ok`，外层信封恒 `ok:true`，始终带 `elapsedMs` 与脱敏后的 `message`；失败时另给 `code`（取 §8 错误码）。`message` 只按错误码映射为固定中文文案，不带上游原文、用户输入或内部错误文本。回报只含可展示摘要，不含 `roomName` / `roomVerify` / Cookie；`data.detail` 是白名单字段，未知字段不展示。`electricity.probe` 成功时另给可选 `data.report`（`ElectricityReport`，其中 `roomName` 恒为空、`roomVerify` 恒脱敏），`campusnet.probe` 成功时另给可选 `data.campusStatus`，供 UI 用同一次请求的结果刷新卡片，不再二次联网；老客户端忽略这两个可选字段即可。`library.probe` 使用独立的 `libraryUser` / `libraryPassword` 验证登录并校验 `getLoading == "1"`。
8. **会话代次**：每次成功 `Init` 递增会话代次并取消上一代次的请求上下文；在途旧 `Call` 可以继续跑完，但不得覆盖新一代次写出的快照（由会话绑定的 `context` 与代次守卫 KVStore 共同实现）。`time.Local` 只在进程内校准一次，重复 `Init` 不再写全局时区。
9. **请求记录**（设置页「日志」）：`log.enable` 打开 / 关闭记录，打开时清空旧条目；`log.list` 返回最近 `limit` 条摘要（新的在前，环形窗口默认 100 条）；`log.detail` 返回单条完整记录，序号已被丢弃时回 `2001`；`log.clear` 清空并回报清掉的条数。记录内容为该次 HTTP 往返的方法 / URL / 标头 / 请求正文 / 响应状态与标头、正文 / 耗时，标头与正文按原始字节保留，不做字段级遮罩。隐私约束（默认关闭、只存进程内存、不入仓、64 KiB 截断、关闭即清空）见 [privacy.md §7](privacy.md)。`Init` 的 `requestLog` 只用于「恢复上次打开的开关」，关闭一律走 `log.enable`（否则保存凭据触发的重新 `Init` 会静默关掉记录）。
10. **电费低阈值判定**（`electricity.alert`）：纯本地评估（0 请求），直接复用 `core/alert.Evaluate`，不设静默时段。请求须给 `status`（`ElectricityStatus` 必要展示字段：可选 `provider` 及 `balance` / `unit` / `collectedAt` / `estimatedDays`，不含 `roomName` / `roomVerify` / `electricityRoom`），可选 `mode`（`"balance"`｜`"days"`，省略默认 `"balance"`；未知取值回 `2001`）、`balanceThreshold`（正数，默认 `10`）、`daysThreshold`（正整数，默认 `3`）、`state`（`{balanceAlerted, daysAlerted}`）。响应 `data` 为 `{notify, title, body, reason, state}`，其中 `reason` 取 `""` / `"balance"` / `"days"`，`body` 不含宿舍标识：若 `status.provider == "qydkcz"`，正文结尾写「查询于 `<时间>`」（不含「电表约 1 天延迟」）；否则（`"wanxiao"` 或缺省）恒包含「数据截至 `<collectedAt>`」。

## 7. 数据结构

### 7.1 课表

各命令 / `op` 的 `data` 结构（字段名稳定，新增字段必须可选）：

| 命令 / op | `data` 结构 |
|---|---|
| `timetable` / `today` / `date` | `DaySchedule`（本节） |
| `timetable week [N]` | `{ "week": <int>, "days": [<DaySchedule> × 7], "lastWeek": <int> }`（`lastWeek` 为可选字段；字段缺省视为 `0` = 未知） |
| `timetable sync` | `{ "syncedAt", "week1Monday", "lastWeek", "lessonCount" }`（不含 Cookie） |
| `timetable.export` | `{ "csv", "filename", "syncedAt", "lessonCount" }`（仅移动端门面，见 §7.2） |
| `grades` / `grades.list` | `GradeReport`（§7.5） |
| `grades sync` / `grades.sync` | `GradeSyncResult`（`{ "syncedAt", "itemCount", "courseCount", "totalCredits", "gpa" }`） |
| `classroom meta` / `classroom.meta` | `ClassroomMeta`（§7.6；CLI 带 `--campus` 时同层附带可选字段 `campusId`、`buildings`） |
| `classroom.buildings` | `ClassroomBuildingList`（§7.6） |
| `classroom` / `classroom.query` | `ClassroomReport`（§7.6） |
| `tenskills` / `tenskills.report` | `TenSkillsReport`（§7.7） |
| `tenskills sync` / `tenskills.sync` | `TenSkillsSyncResult`（§7.7） |
| `library.branches` | `{ "branches": [<LibraryBranchOption>] }`（§7.8） |
| `library.hotwords` | `{ "items": [<LibraryHotKeyword>] }`（§7.8） |
| `library search` / `library.search` | `LibrarySearchResult`（§7.8） |
| `library detail` / `library.detail` | `LibraryBookDetail`（§7.8） |
| `library.sync` | `LibrarySyncResult`（§7.8） |
| `library.loans` | `LibraryLoansReport`（§7.8） |
| `library.shelves` | `LibraryShelvesReport`（§7.8） |
| `library.loan.renew` / `library.shelf.*` | `LibraryActionResult`（§7.8） |
| `electricity` / `electricity.report` | `ElectricityReport`（§7.3） |
| `config init` | `{ "studentId": "****", "eduPassword": "****", "configPath" }` |
| `config set customercode` | `{ "customerCode": "****", "customerCodeSource" }` |
| `config set electricity-provider` | `{ "electricityProvider" }` |
| `config set electricity-room` | `{ "electricityRoom": "****" }` |
| `config set electricity-open-id` | `{ "electricityOpenId": "****" }`（入参 `<链接\|openId>` 或省略走交互输入；保存时提取干净 `openId` 写入 `electricityOpenId`，链接含非空 `meterId` 时覆盖写入 `electricityRoom`；输入为空字符串时报 `2001`，退出码 `2`；成功后清理 `electricity/qydkcz_session`） |
| `config set electricity-account` | `{ "electricityAccountSource" }` |
| `config show` | `{ "studentId", "eduPassword", "customerCode", "customerCodeSource", "electricityProvider", "electricityAccountSource", "electricityRoom", "electricityOpenId", "configPath" }`（`electricityOpenId` 非空为 `"****"`、未配置为 `""`；人类可读表格行为「OpenID」） |
| `--version --json` | `{ "version", "commit" }` |

Windows 端不暴露 CLI / JSON 信封，八页主窗口、托盘菜单、悬浮提示与设置页只消费本机状态与 DTO，不新增对外字段。Windows 的 `GetSchedule` / `GetWeekSchedule` / `GetGrades` / `GetTenSkills` / `GetLibraryLoans` / `GetLibraryShelves` 使用 `CacheOnly`，`SyncTimetable` / `SyncGrades` / `SyncTenSkills` / `SyncLibrary` 独立刷新；电费完整报告使用既有 `ElectricityReport`，不另设 Windows DTO。

`DaySchedule` 示例为字段示意；`<...>` 是占位符字符串，实际数值字段按字段表编码。

```json
{
  "date": "<YYYY-MM-DD>",
  "week": "<周次>",
  "weekday": "<1-7>",
  "weekdayCn": "<一/二/…/日>",
  "inSemester": true,
  "entries": [
    {
      "name": "<课程名>",
      "periods": "<起始小节>-<结束小节>",
      "time": "<上课时间>",
      "teacher": "<教师>",
      "location": "<地点>",
      "shortLocation": "<精简地点，可选>",
      "weeksText": "<周次文本>"
    }
  ]
}
```

| 字段 | 说明 |
|---|---|
| `date` | `YYYY-MM-DD` |
| `week` | 周次，从 1 起 |
| `weekday` | 周一 = 1 … 周日 = 7 |
| `weekdayCn` | 一 / 二 / … / 日 |
| `inSemester` | 是否在本学期范围 |
| `entries[]` | 当天课节；空数组 = 当天没课 |

`entries[].time` 覆盖 `periods` 的全部小节：取起始小节所在大节的开始时间与结束小节所在大节的结束时间，连上多个大节时自动跨越（如 `5-8` → `14:00~16:50`）；不连续节次取首尾小节的覆盖区间，节次超出作息表时为空串。`entries[]` 按 `periods` 起始节次升序；同一节次多门课按课程名排序，保证输出稳定可 diff。`entries[].teacher` 是该课节所属时段的实际任课教师（多教师分周/分时段授课时由教务网格页按课节补全，不沿用整门课合并名单；补全请求失败时降级保留原值）。`entries[].location` 是该课节所属时段的真实地点，不是整门课所有地点的汇总；多个时段的同地点重复项不得跨时段去重。`entries[].shortLocation` 是可选字段，由 `core` 按课室命名规则由 `location` 纯函数精简得出（如去掉括号挂牌名与房号后的实训室后缀；无法精简时等于 `location`，原始地点为空时省略），供紧凑网格视图按需展示，不修改快照原文、不升快照 `Version`，老客户端忽略即可。`entries[].weeksText` 同样按所属时段生成。上游时间与地点片段无法可靠配对时，同步按 `4002` 报错，不返回地点不可信的快照。

快照结构：

| 字段 | 说明 |
|---|---|
| `version` | 快照格式版本，当前 `3`；版本不匹配即丢弃重拉 |
| `syncedAt` | 同步时间 |
| `week1Monday` | 第 1 周周一（日期锚点） |
| `week1Dates` | 第 1 周 7 个日期 |
| `slotTimes` | 6 个大节时间，如 `08:30~10:00` |
| `lastWeek` | 由课程推断的学期最后一周 |
| `lessons` | 展开后的课节（`weeks` 为数组） |
| `cookies` | 会话 Cookie，**敏感**，加密或 `0600` 存储 |

### 7.2 课表导出（WakeUp 课程表 CSV）

`timetable.export`（Android 门面，无 CLI 对应）把本地快照里的**整学期**课节导出为 WakeUp 课程表可导入的 CSV；只读缓存（`CacheOnly`，0 请求），不联网、不触发刷新。支持可选参数 `optimizeLocation`（bool，缺省 `false`）：为 `true` 时「地点」列写入 `core` 精简后的课室名，排序与去重随之按写入地点计算；为 `false`（或缺省）时保留原始地点。

格式以 WakeUp 官方文档为准（<https://wakeup.fun/doc/import_from_csv.html> 「五、课表正确填写示范」）：

| 项 | 规则 |
|---|---|
| 编码 / 行尾 | UTF-8 **带 BOM** + **CRLF**（与官方模板一致，否则 WPS 打开中文乱码） |
| 表头 | 固定为 `课程名称,星期,开始节数,结束节数,老师,地点,周数`，顺序不可变 |
| `星期` / `开始节数` / `结束节数` | 各是**一个具体数字**，不能是中文、不能带分隔符 |
| 老师 / 地点 | 可为空内容，但**必须写「无」**；留空会导致导入失败 |
| 周数 | 连续写 `1-16`；隔周写 `7-11单` / `12-16双`；间断用中文顿号分隔，如 `1-5、7-11单` |
| 行数 | 一门课多时段 / 不连续节次（`1,3`）各占一行，不压成一个区间；完全相同的行去重 |
| 输入过滤 | 跳过星期不在 1..7、课程名为空、周次为空的课节，周次只保留 1..60；隔周写法仅在同奇偶且连续 3 周以上时使用 |
| 排序 | 星期 → 开始节数 → 结束节数 → 课程名 → 地点；同一快照导出的文件逐字节一致 |
| 含逗号 / 引号的值 | 用双引号包裹并翻倍内部引号（CSV 标准转义），不破坏列结构 |
| 文件末尾 | 最后一条数据行也以 CRLF 结束；快照时间零值不可用时文件名回落 `kemaolife-timetable.csv` |

`data`：`{ "csv", "filename", "syncedAt", "lessonCount" }`。`csv` 是完整正文（含 BOM 与表头），`filename` 由 Go 侧按快照同步时间生成（如 `kemaolife-timetable-<YYYYMMDD>-<HHmm>.csv`），UI 不自己拼文件名；`syncedAt` 是快照同步时间，导出弹层必须与 CSV 一同展示该时间；`lessonCount` 是课节行数（不含表头）。CSV 经系统文件选择器（SAF）落盘，不申请存储权限。

无快照时回 `3001`（引导先刷新一次）；快照损坏 / 版本不匹配 / 内容不完整 / 读取失败，以及快照里没有可导出的课节，一律回 `3003`（提示重新同步），不返回只有表头的「成功」文件。

### 7.3 电费

`kemaolife electricity` 与 `electricity.report` 统一返回 **`ElectricityReport`**，内嵌两个 DTO。示例为字段示意；`<...>` 是占位符字符串，实际数值字段按字段表编码（数值或 `null`）。

```json
{
  "status": {
    "provider": "wanxiao",
    "roomName": "<校区>_<楼栋>_<楼层>_<房间>",
    "roomVerify": "<已脱敏>",
    "balance": "<剩余量>",
    "unit": "度",
    "businessType": 0,
    "meterStatus": "<状态>",
    "collectedAt": "<采集时间>",
    "todayUse": "<今日截至采集时刻的累计用量或 null>",
    "dailyAvg": "<近七日均量或 null>",
    "estimatedDays": "<估算天数或 null>"
  },
  "usage": {
    "yearMonth": "<YYYY-MM>",
    "monthUse": "<当月累计>",
    "dataUntil": "<YYYY-MM-DD>",
    "days": [
      {"date": "<YYYY-MM-DD>", "use": "<当日用量>"}
    ]
  }
}
```

`status`（`ElectricityStatus`）：

| 字段 | 说明 |
|---|---|
| `provider` | 可选，`"wanxiao"`（1–6 栋 / 11 栋，完美校园）｜`"qydkcz"`（7–10 栋，清远电控）；缺省/空视同 `"wanxiao"` |
| `balance` | 剩余量（度）；`qydkcz` 来自 `data.shengyu` |
| `unit` | `度` / `吨`；`qydkcz` 固定为 `"度"` |
| `businessType` | `0` 电，`1` 水；`qydkcz` 固定为 `0` |
| `meterStatus` | 电表状态；`qydkcz` 来自 `data.zhuangtai`（空则 `""`） |
| `collectedAt` | `wanxiao` 为数据采集时间（电表约 1 天延迟，展示口径见 [privacy.md §5](privacy.md)）；`qydkcz` 为本次查询时间（RFC3339，无 1 天延迟） |
| `todayUse` | 可选。`wanxiao` 为当天截至 `collectedAt` 的累计用量（度），来自 `getstuindexpage.modlist[0].todayuse`；未返回、请求失败或 `qydkcz` 时为 `null`（不混入 `usage.days[]`） |
| `dailyAvg` | `wanxiao` 取 `days[]` 最后 7 条的均值（不含 `todayUse`）；无数据时为 `null`，不足 7 日按实际天数计算；均量 ≤ 0 时为 `0`（`estimatedDays` 为 `null`）。`qydkcz` 恒为 `null` |
| `estimatedDays` | `wanxiao` 为 `floor(balance / dailyAvg)`（`dailyAvg` 为 `null` 或 ≤ 0 时为 `null`）；`qydkcz` 恒为 `null` |

> **不**新增 `leiji` / `totalUse` 字段。

`usage`（`*ElectricityUsage`，可选指针）：`wanxiao` 返回完整对象（`yearMonth`、`monthUse`、`dataUntil`、`days[]`；`days[]` 按日期**升序**输出，`core` 显式排序，不依赖上游返回顺序，仅包含已结束的完整日）；`qydkcz` 恒为 `null`。

`qydkcz`（7–10 栋，协议见 [api-docs/010-electricity-qydkcz](../api-docs/010-electricity-qydkcz/README.md)）返回语义汇总：

- `status`：`provider` 为 `"qydkcz"`，`balance` 来自 `data.shengyu`，`unit` 为 `"度"`，`businessType` 为 `0`，`meterStatus` 来自 `data.zhuangtai`（空则 `""`），`collectedAt` 为本次查询时间（RFC3339），`todayUse` / `dailyAvg` / `estimatedDays` 均为 `null`。
- `usage`：`null`。
- 会话与缓存键：
  - `electricity/qydkcz_session`（`Version=1`，存网关 Cookie `my_client_ticket`，**等同凭据**，按 [privacy.md §3](privacy.md) 加密或 `0600` 存储）。
  - `electricity/qydkcz_identity`（JSON `{"version":1,"wechatUserId":"...","updatedAt":"..."}`，`version` 不匹配直接丢弃重换）：缓存 `index` 换取的加密 `wechatUserId` 密文；不等同 CAS Cookie 但仍属身份凭据，只存平台加密 `KVStore`，不进日志或错误信息。
- **`electricityOpenId` 输入归一化与解析分层**（用户配置只接受两种形态：① 微信电费页面完整链接，query 含 `wechatUserOpenid` 或 `openId`；② 纯 `openId` 字符串。**不支持直接拿 24 位加密 `wechatUserId` 密文作为配置输入**，密文只由程序内部用 `openId` 调 `index` 换取并缓存在 `electricity/qydkcz_identity`）：
  - **core 纯解析函数**：`internal/core/electricity` 提供纯函数 `ParseOpenIDInput(raw string) (openID, meterID string)`（不发请求、不读写存储）：先去首尾空白；若以 `http://` / `https://` 开头则解析 URL query，取 `wechatUserOpenid`（为空再取 `openId`）作为 `openID`、取 `meterId` 作为 `meterID`（均去空白）；否则把去空白后的字符串原样作为 `openID` 返回，`meterID` 为 `""`。提取不到合法 `openId` 时 `openID` 返回 `""`。
  - **保存入口提取与房间号联动**：持久化字段 `electricityOpenId` 的语义为「干净的 `openId`」。各端在配置保存入口调用同一规则：CLI `config set electricity-open-id`（`cmd`）与 Windows `desktop.ParseSettingsResult`（写 `Settings.ElectricityOpenID` `json:"electricityOpenId,omitempty"`）调用 core `ParseOpenIDInput`，把提取出的 `openID` 字符串（而非整条链接）写入 `electricityOpenId`（纯 `openId` 输入去空白后原样保存）；若输入链接 query 含非空 `meterId`（格式 `<楼栋>-<房间>`），则**覆盖填入 `electricityRoom`**（以链接中的房间号为准），链接没有 `meterId` 则保留原 `electricityRoom`。Android 侧为遵守 A3（UI 不重写业务逻辑）且不新增 `op`，由 Kotlin 设置存储层 `CredentialStore.mergeForSave` 负责从链接 query 提取 `openId` 与 `meterId`（与其现有 `trim`、密码保留合并同属设置存取职责，不做协议请求或业务计算）：将干净 `openId` 写入 `Credentials.electricityOpenId`，`meterId` 非空时覆盖 `electricityRoom`、无 `meterId` 时保留原值；保存后经 Keystore 加密落盘并在重新 `Init(configJSON)` 时以 `electricityOpenId` 传给 Go。`app.CheckElectricity` 在每次查询入口也对 `cfg.ElectricityOpenID` 调 `ParseOpenIDInput` 做一次兜底提取（防止调用方绕过保存层直接传链接），查询时若 `electricityRoom` 为空且输入链接带 `meterId` 则临时用其补全本次查询（不回写持久化），因此无论保存层是否预解析，查询都能正常工作。
  - **校验失败口径**：`electricityOpenId` 经提取后 `openId` 为空（未配置、链接不含 `wechatUserOpenid` / `openId` 参数、或输入为无法解析的内容）一律报 `3001`（凭据缺失 / 无效，提示重新粘贴微信电费页面链接或 OpenID）；直接把 24 位密文粘进配置同样无法换取有效身份，按无效 `openId` 口径由 `index` 失败归 `3001`。
- **前置条件与检查顺序**（`qydkcz`）：先检查 `yearMonth` / `--month` / `today`（传了即报 `1001`）→ 再判 `electricityRoom`（查询入口兜底提取出链接 `meterId` 时先补全本次查询，仍为空报 `3001`，提示填写宿舍房间号）→ 再判 `electricityOpenId` 提取出的 `openId`（为空报 `3001`，提示重新粘贴微信电费页面链接或 OpenID）→ 最后判电费学号密码（缺失报 `3001`）。
- **`wechatUserId` 换取与复用**（协议见 [api-docs/010-electricity-qydkcz §4](../api-docs/010-electricity-qydkcz/README.md)）：
  - 客户端始终用提取出的干净 `openId`：先查 `electricity/qydkcz_identity`（须匹配该 `openId` 的来源哈希），命中有效缓存直接复用（**0 次 `index` 请求**，仅 1 次 `electricMeterQuery`）；未命中则携 `my_client_ticket` 调 `POST /kddz/electricmeterpost/index`（表单 `openId`）取 `data.wechatId`（其余字段严禁读取落盘）并写入 `electricity/qydkcz_identity` 缓存。`electricMeterQuery` 只使用加密后的 `wechatUserId`，缓存键 `electricity/qydkcz_session` 与 `electricity/qydkcz_identity` 及内部密文缓存结构均不变。
  - `electricMeterQuery` 遇 `302 /rump_frontend/login/` 或非 JSON 登录页（`3002`）沿用 CAS 重登一次逻辑；遇 `code != 0`（如缓存的 `wechatUserId` 失效或密文不匹配）时，自动用 `openId` 调 `index` 重换一次 `wechatUserId` 并重试查询**一次**；若 `index` 换取失败（含 `openId` 无效），报脱敏 `3001`（提示 OpenID 或链接无效，需重新从微信复制链接）；重试后仍失败报脱敏 `1001`「7–10 栋电费查询失败，请确认宿舍房间号与 OpenID 是否正确」。上游 `msg` 绝不原样透出。
  - 变更 `electricityOpenId` 或 `electricityRoom` 时，`resetElectricitySession=true`、`ClearElectricitySession` 与桌面 `Settings.ElectricityShouldResetSession` 同时清理 `electricity/qydkcz_session` 与 `electricity/qydkcz_identity`。
- 返回 DTO `ElectricityReport` 字段完全不变。

`kemaolife electricity today` 单独返回 **`ElectricityToday`**（仅 `wanxiao` 支持；`qydkcz` 下报 `1001`）：

```json
{
  "todayUse": "<今日截至采集时刻的累计用量>",
  "unit": "度",
  "collectedAt": "<采集时间>"
}
```

约定：`wanxiao` 的 `status` 与 `usage` 分别来自 `getbindroom` / `getusedetail` 两个主请求，**任一失败整体返回错误信封，不返回半份数据**；`collectedAt` 优先取 `getstuindexpage.modlist[0].collecdate`（失败或缺失时降级到 `getusedetail.opdtdate`），`todayUse` 取 `getstuindexpage.modlist[0].todayuse`（失败或缺失时为 `null`）。凭据选择由默认开启的「继承教务账号与密码」开关（Android 门面 `electricitySeparateAuth`）决定：继承时复用教务学号（`qydkcz` 同时复用教务密码），关闭时使用独立电费学号（`qydkcz` 同时使用独立电费密码 `electricityPassword`），**绝不混用独立学号与教务密码**。`roomName` 是本人宿舍标识，允许在本机 CLI 输出，但不进日志 / 错误信息 / agent 复述；`roomVerify` 与 `electricityRoom` 恒脱敏。

### 7.4 校园网

```json
{
  "state": "online",
  "errorMsg": "<已知安全提示，可为空>",
  "checkedAt": "<检查时间>",
  "brasName": "<BRAS名称，可为空>",
  "brasAddress": "<BRAS地址，可为空>",
  "vlan": "<VLAN，可为空>",
  "deviceIp": "<本机内网IP，可为空>",
  "mac": "<本机MAC，可为空>"
}
```

`state`：`online`（已在线）｜`unauth`（未认证）｜`offline`（不在校园网 / 探测失败）。

- 该 DTO 供 **三桌面端主窗口与托盘/菜单栏**及 **Android / iOS「速览」页**使用；**CLI 不暴露**。`checkedAt` 由 `app.GetCampusNetworkStatus` 用注入的 `Clock` 补齐；托盘/菜单栏 UI 本身不展示该时刻。`errorMsg` 来自上游 `Location`，必须经已知安全短语白名单过滤后才进入 DTO，未命中时置空；该字段是历史提示，不参与三态判定，桌面主窗口 / 托盘菜单与 Android / iOS「速览」页校园网卡片均不渲染它，手动判态 / 动作失败原因另由各端错误提示呈现；自动判态失败归 `offline`，不展示失败原因。
- `brasName` / `brasAddress` / `vlan` 是可选的学校侧接入信息，`deviceIp` / `mac` 是可选的本机探测详情，旧客户端可忽略；展示与隐私边界见 [privacy.md §4](privacy.md)。
- 探测失败（超时 / 非 302 / 无 `Location`）返回 `ok:true` + `state:"offline"`，**不是错误**；`campusnet.login` / `logout` / `relogin` 在 `offline` 态调用返回 `4001`。三桌面端主窗口与托盘的手动动作绕过门面直接调 `app` 用例，仍按同一语义处理。
- 「下线」为统一术语（`api-docs/003`），不写「登出」；「重登」= 先探测判态，若已在线则下线并复探（约 2~3s 生效等待），若原本未认证则跳过下线；随后登录并复探确认。`distoken` 由每次下线前的探测现取。

### 7.5 课程成绩

`kemaolife grades` 与 `grades.list` 统一返回 **`GradeReport`**，内部包含官方全学期汇总 `GradeSummary` 与课程明细 `[]GradeItem`。当前仅接入教务「课程成绩查询」（`/jsxsd/kscj/cjcx_list`），不含平时成绩明细与等级考试成绩。

`GradeReport`：

```json
{
  "syncedAt": "<快照同步时间>",
  "summary": {
    "courseCount": 0,
    "totalCredits": 0,
    "gpa": 0,
    "weightedAvg": 0,
    "avgScore": 0,
    "statsAt": "<YYYY-MM-DD HH:MM:SS>",
    "gpaNote": "<说明文案，可选>"
  },
  "terms": ["<YYYY-YYYY-N>"],
  "term": "<当前筛选学期，空串表示全部>",
  "onlyFailed": false,
  "onlyPassed": false,
  "termCourseCount": 0,
  "termCredits": 0,
  "termSummaries": [
    {
      "term": "<YYYY-YYYY-N>",
      "courseCount": 0,
      "credits": 0
    }
  ],
  "items": [
    {
      "term": "<YYYY-YYYY-N>",
      "courseCode": "<课程编号>",
      "courseName": "<课程名称>",
      "department": "<开课单位，可选>",
      "score": 85,
      "scoreText": "<展示成绩>",
      "gpa": 3.5,
      "credit": 2.0,
      "hours": 32,
      "examMethod": "考试",
      "examNature": "正常考试",
      "courseAttr": "必修",
      "courseNature": "公共必修课",
      "flag": "",
      "retakeTerm": "",
      "evalRequired": false,
      "passed": true
    }
  ]
}
```

| 结构 | 字段 | 说明 |
|---|---|---|
| `GradeReport` | `syncedAt` | 成绩快照同步时间（RFC3339，本地时区） |
| `GradeReport` | `summary` | `GradeSummary`：教务官方全学期统计汇总（不随本地筛选变化） |
| `GradeReport` | `terms` | 快照内全部可用学期去重列表，按学期**降序**排列 |
| `GradeReport` | `term` | 当前筛选的开课学期；空串表示全部学期 |
| `GradeReport` | `onlyFailed` | 是否仅筛选不及格 / 未通过课程（跳过未评教条目） |
| `GradeReport` | `onlyPassed` | 是否仅筛选及格 / 已通过课程（跳过未评教条目；与 `onlyFailed` 同时为 `true` 时返回 `2001`） |
| `GradeReport` | `termCourseCount` | 当前筛选结果条数 |
| `GradeReport` | `termCredits` | 当前筛选结果的学分合计 |
| `GradeReport` | `termSummaries` | `[]GradeTermSummary`，按学期**降序**给出当前筛选结果里每个学期的门数与学分小计；仅覆盖筛选后仍有课程的学期（`term` / `onlyFailed` / `onlyPassed` 都会影响它），是列表分组头小计的唯一来源，客户端不得自行累加 `items[].credit` |
| `GradeReport` | `items` | `[]GradeItem`，按 `term` 降序 → `courseCode` 升序 → `courseName` 升序 → `examNature` 升序显式稳定排序 |
| `GradeSummary` | `courseCount` / `totalCredits` / `gpa` / `weightedAvg` / `avgScore` / `statsAt` / `gpaNote` | 分别对应上游 `sxms` / `sxzxf` / `pjxfjd` / `pjxfj` / `pjcj` / `tjsj` / `pjxfjdts` |
| `GradeItem` | `score` / `scoreText` / `gpa` | `score` 为数值成绩（`*float64`，无数值、未认定或未评教时为 `null`）；`scoreText` 为展示文本 |
| `GradeItem` | `evalRequired` | 上游 `kz != 0` 时为 `true`，同时强制屏蔽 `score: null`、`scoreText: "请评教"`、`gpa: 0`、`passed: false` |
| `GradeItem` | `passed` | 及格判定：百分制 `>= 60` 为 `true`；等级制「优秀 / 良好 / 中等 / 及格 / 合格」为 `true`、「不及格 / 不合格」为 `false`；「未认定」与未评教均为 `false`（`onlyFailed` / `onlyPassed` 筛选都跳过 `evalRequired: true` 的条目） |
| `GradeTermSummary` | `term` / `courseCount` / `credits` | 单学期小计：学期标识、该学期门数、该学期学分合计（两位小数） |
| `GradeSyncResult` | `syncedAt` / `itemCount` / `courseCount` / `totalCredits` / `gpa` | `grades sync` / `grades.sync` 返回摘要 |
| `GradeSnapshot` | `version` / `syncedAt` / `summary` / `items` | 存 `grades/snapshot` 键（`Version=1`），**不含 Cookie、不含 `xs0101id` / `cj0708id` / `jx0404id` 等内部 ID** |

共享教务会话：教务 CAS 会话 Cookie 独立存于 `jw/session` 键（兼容读取旧 `timetable/snapshot` 里的 Cookie）；同步课表、成绩或查询空教室都会更新共享会话，避免重复 CAS 登录。

### 7.6 空教室

一期仅接入核心筛选查询（`jsjy_query` / `jsjy_processAjax` / `jsjy_query2`），不做全校授课安排、借用记录、调停课与单格占用详情；`classroom.query` / `kemaolife classroom` 每次实时查，不缓存占座结果。

`ClassroomMeta`（`classroom.meta` / `kemaolife classroom meta`，元数据缓存于 `classroom/meta`，`Version=1`，不含 Cookie）：

```json
{
  "term": "<YYYY-YYYY-N>",
  "periodModeId": "<默认节次模式ID>",
  "campuses": [
    {"id": "<校区ID>", "name": "<校区名称>"}
  ],
  "slots": [
    {"id": "0102", "name": "第一大节"}
  ],
  "updatedAt": "<更新时间>"
}
```

`ClassroomBuildingList`（`classroom.buildings`）：

```json
{
  "campusId": "<校区ID>",
  "buildings": [
    {"id": "<教学楼ID>", "name": "<教学楼名称>"}
  ]
}
```

`ClassroomReport`（`classroom` / `classroom.query`）：

```json
{
  "term": "<YYYY-YYYY-N>",
  "campusId": "<校区ID，可选>",
  "campusName": "<校区名称，可选>",
  "buildingId": "<教学楼ID，可选>",
  "buildingName": "<教学楼名称，可选>",
  "mode": "week",
  "week": 1,
  "weekday": 1,
  "date": "<YYYY-MM-DD，mode=date 时给出>",
  "slots": [
    {"code": "0102", "name": "第一大节", "startTime": "08:30", "endTime": "10:00"}
  ],
  "totalCount": 0,
  "freeCount": 0,
  "items": [
    {
      "id": "<jsbh>",
      "name": "<教室名称>",
      "seats": "(50/50)",
      "roomType": "<教室类型，可选>"
    }
  ],
  "checkedAt": "<查询时间>"
}
```

| 结构 | 字段 | 说明 |
|---|---|---|
| `ClassroomOption` | `id` / `name` | 通用选项项（校区 / 教学楼 / 默认大节编码与名称） |
| `ClassroomSlot` | `code` / `name` / `startTime` / `endTime` | 节次编码、展示名称；`startTime` / `endTime` 为可选字段（可由默认作息或 `jsjy_query2` 补全） |
| `ClassroomMeta` | `term` / `periodModeId` / `campuses` / `slots` / `updatedAt` | 当前学期、默认节次模式 ID、校区列表（`[]ClassroomOption`）、大节列表（`[]ClassroomOption`）、元数据更新时间（RFC3339，本地时区） |
| `ClassroomBuildingList` | `campusId` / `buildings` | 所属校区 ID 与 `[]ClassroomOption` 教学楼列表；CLI `classroom meta --campus` 时同层附带 `campusId`、`buildings`（可选） |
| `ClassroomItem` | `id` / `name` / `seats` / `roomType` | 教室编码 `jsbh`、教室名称；`seats`（如 `"(50/50)"`）与 `roomType` 为可选字段 |
| `ClassroomReport` | `term` / `campusId` / `campusName` / `buildingId` / `buildingName` / `mode` / `week` / `weekday` / `date` / `slots` / `totalCount` / `freeCount` / `items` / `checkedAt` | `mode` 取 `"week"`｜`"date"`；`week` / `weekday` 仅 `"week"` 态给出，`date` 仅 `"date"` 态给出；`slots` 为 `[]ClassroomSlot`；`totalCount` 为上游匹配范围的教室总数，`freeCount` 为关键字过滤前的空闲教室总数，`items` 为按 `keyword` 过滤后所选全部节次均空闲的教室列表（按 `name` 升序、`id` 升序显式稳定排序） |

### 7.7 十项全能

一期接入五育达标总览 + 五级排名 + 缺分与未修必修预警 + 五育加扣分/必修项目明细（`Login/getUserMsg`、`Intergral/GetStuSchoolReportDetail`、`Intergral/GetStuWarningMsg`、`Intergral/GetBxDetail`），不做 PNG 成图、活动列表/报名与 Excel 导出。十项全能严禁暴露 `stuCard` 参数（必须由当前登录会话的 `getUserMsg` 取得本人学号）；学生 GUID、学号、姓名、专业、班级名称、教师工号姓名严禁进入 DTO 与快照。

`TenSkillsSyncResult`（`tenskills sync` / `tenskills.sync`）：

```json
{
  "syncedAt": "<快照同步时间>",
  "totalScore": 0,
  "baseScore": 0,
  "metCount": 0,
  "regularCount": 0,
  "requiredCount": 0
}
```

`TenSkillsReport`（`tenskills` / `tenskills.report`）：

```json
{
  "syncedAt": "<快照同步时间>",
  "summary": {
    "baseScore": 0,
    "totalScore": 0,
    "metCount": 0,
    "moduleCount": 5,
    "rank": {
      "school": "<全校排名/人数，可选>",
      "college": "<学院排名/人数，可选>",
      "grade": "<年级排名/人数，可选>",
      "major": "<专业排名/人数，可选>",
      "class": "<班级排名/人数，可选>"
    },
    "modules": [
      {
        "key": "dy",
        "name": "德育",
        "bonus": 0,
        "deduction": 0,
        "total": 0,
        "scoreLine": 32,
        "met": false,
        "deficit": 0,
        "statusText": "<达标状态文本，可选>"
      }
    ]
  },
  "warning": {
    "asOfDate": "<YYYY-MM-DD，可选>",
    "classCompletedCount": 0,
    "classCompletedPercent": "<百分比，可选>",
    "stage": "<年级阶段，可选>",
    "missingScores": ["<缺分模块与差值，可选>"],
    "missingRequired": ["<未修必修项目，可选>"],
    "summaryText": "<清洗 HTML 后的纯文本预警摘要，可选>"
  },
  "moduleFilter": "<当前筛选模块，可选>",
  "kindFilter": "all",
  "regularCount": 0,
  "requiredCount": 0,
  "items": [
    {
      "kind": "regular",
      "module": "德育",
      "subCategory": "<十项子项目，可选>",
      "direction": "加分",
      "name": "<明细条目>",
      "activity": "<活动名称，可选>",
      "level": "<级别，可选>",
      "award": "<奖项，可选>",
      "note": "<说明，可选>",
      "score": 0,
      "awardedAt": "<获得时间，可选>",
      "source": "<数据来源，可选>"
    }
  ]
}
```

| 结构 | 字段 | 说明 |
|---|---|---|
| `TenSkillsRank` | `school` / `college` / `grade` / `major` / `class` | 五级排名（可选字符串，对应全校/学院/年级/专业/班级排名，来自 `GetStuSchoolReportDetail`） |
| `TenSkillsModule` | `key` / `name` / `bonus` / `deduction` / `total` / `scoreLine` / `met` / `deficit` / `statusText` | `key` 取 `"dy"`｜`"zy"`｜`"ty"`｜`"my"`｜`"ly"`；`name` 对应 `德育` / `智育` / `体育` / `美育` / `劳育`；`met` 为达标标志，`deficit` 为尚缺积分（达标为 `0`） |
| `TenSkillsWarning` | `asOfDate` / `classCompletedCount` / `classCompletedPercent` / `stage` / `missingScores` / `missingRequired` / `summaryText` | 全部字段可选（`classCompletedPercent` 为 `string`）；来自 `GetStuWarningMsg` 并已剥离清洗 HTML 标签与个人隐私 |
| `TenSkillsItem` | `kind` / `module` / `subCategory` / `direction` / `name` / `activity` / `level` / `award` / `note` / `score` / `awardedAt` / `source` | `kind` 取 `"regular"`（常规加扣分，来自 `sxqnDetails`）｜`"required"`（必修项目，来自 `GetBxDetail`）；按模块顺序与时间/名称稳定排序 |
| `TenSkillsSummary` | `baseScore` / `totalScore` / `metCount` / `moduleCount` / `rank` / `modules` | 五育总览（不随本地筛选变化）；`modules` 固定按 `dy` / `zy` / `ty` / `my` / `ly` 顺序输出 |
| `TenSkillsReport` | `syncedAt` / `summary` / `warning` / `moduleFilter` / `kindFilter` / `regularCount` / `requiredCount` / `items` | `regularCount` / `requiredCount` 为当前筛选结果中 `regular` / `required` 条目数；`moduleFilter` / `kindFilter` 为当前生效筛选条件（可选） |
| `TenSkillsSyncResult` | `syncedAt` / `totalScore` / `baseScore` / `metCount` / `regularCount` / `requiredCount` | `tenskills sync` / `tenskills.sync` 返回摘要 |

存储键：十项全能快照存于 `tenskills/snapshot` 键（`Version=1`，不含 Cookie 与隐私 ID）；十项全能会话 Cookie（`.AspNetCore.Session` 与门户会话）独立存于 `sxqn/session` 键（`Version=1`，**等同凭据**，按 [privacy.md §3](privacy.md) 加密或 `0600` 存储）。

### 7.8 图书馆

图书馆领域完整能力直接分为**找书 / 借阅（在借 + 续借 + 借阅历史） / 书架（列表 + 架内书目 + 新建/编辑/删除 + 收藏/移出）**三块，不设「我的图书馆」二级包装（各端实际开放范围不同：Android 与三桌面端完整开放；iOS 开放找书检索、借阅续借、书架列表与新建，差异见 [ios.md §4](ios.md#4-tab3-服务与-tab4-设置)）。**找书**（检索、热门词、分馆列表、书目详情与复本）为公开实时查询，无需登录；**借阅与书架**使用独立的图书馆凭据（`libraryUser` / `libraryPassword`，一般为学号，初始密码通常为身份证后 6 位），不复用教务密码。

- 会话与快照存储：`library/session`（`Version=1`，含 `ASP.NET_SessionId`，**等同凭据**）与 `library/snapshot`（`Version=1`，含在借、借阅历史、个人书架及架内书目与 `syncedAt`，**不含 Cookie 与读者个人资料**）。
- 写操作（`library.loan.renew`、`library.shelf.*`）在服务端提交成功（`200 ""`）后，自动刷新并回写本地 `library/snapshot`，确保切回 `CacheOnly` 页面即刻一致；涉及 `/SJXQ/getMySJ` 或 `/SJXQ/insertMySJ` 前必须先调用 `/WDTSG/LoginWindow?action=getLoading` 校验结果为 `"1"`。
- 封面图片网关（`http://113.57.8.87:10018/requestroot/getfmbyis.ashx?isbn=<isbn>`）：仅在 `isbn` 非空时由客户端UI图片加载器请求；必须拦截首跳 `302` 响应，遇到 `fengmian/index.jpg` 视为「无封面」并渲染原生兜底封面，不将其作为真实封面展示。

`LibraryBranchOption`（`library.branches` 每项）：

```json
{
  "id": "<馆藏地代码>",
  "name": "<馆藏地名称>"
}
```

`LibraryHotKeyword`（`library.hotwords` 每项）：

```json
{
  "keyword": "<热门检索词>",
  "count": 0
}
```

`LibrarySearchResult`（`kemaolife library search` / `library.search`，元素类型为 `LibraryBookSummary`）：

```json
{
  "keyword": "<检索词>",
  "field": "title",
  "availableOnly": false,
  "branchId": "<馆藏地代码，可选>",
  "page": 1,
  "totalPages": 1,
  "pageSize": 20,
  "items": [
    {
      "refcode": "<书目refcode>",
      "docType": "<文献类型，可选>",
      "title": "<题名>",
      "callNo": "<索书号，可选>",
      "author": "<责任者，可选>",
      "publisher": "<出版社，可选>",
      "pubYear": "<出版年，可选>",
      "isbn": "<ISBN，可选>",
      "totalCopies": 0,
      "availableCopies": 0
    }
  ]
}
```

`LibraryBookDetail`（`kemaolife library detail` / `library.detail`，内嵌 `[]LibraryHolding`）：

```json
{
  "refcode": "<书目refcode>",
  "docType": "<文献类型，可选>",
  "views": 0,
  "title": "<题名>",
  "author": "<责任者，可选>",
  "personalAuthor": "<个人责任者，可选>",
  "publisher": "<出版社，可选>",
  "pubYear": "<出版年，可选>",
  "isbn": "<ISBN，可选>",
  "price": "<定价，可选>",
  "physicalDesc": "<载体形态项，可选>",
  "subject": "<学科主题，可选>",
  "classNo": "<中图法分类号，可选>",
  "summary": "<提要文摘附注，可选>",
  "callNo": "<主索书号，可选>",
  "ratingVotes": 0,
  "totalCopies": 0,
  "availableCopies": 0,
  "holdings": [
    {
      "barcode": "<条码号>",
      "callNo": "<索书号>",
      "branchName": "<馆藏地名称>",
      "shelfNo": "<架位号，可选>",
      "magazineNo": "<刊期号，可选>",
      "state": "可借",
      "circulation": "在馆",
      "docType": "<流通文献类型，可选>",
      "available": true
    }
  ]
}
```

`LibraryLoansReport`（`library.loans`、`CacheOnly`，内嵌 `[]LibraryLoan` 与 `[]LibraryBorrowHistoryItem`）：

```json
{
  "syncedAt": "<快照同步时间>",
  "loanCount": 0,
  "historyCount": 0,
  "loans": [
    {
      "renewRefcode": "<续借标识，不可续借时为空>",
      "bookRefcode": "<书目refcode，可选>",
      "barcode": "<条码号>",
      "title": "<题名>",
      "author": "<责任者，可选>",
      "borrowDate": "<YYYY-MM-DD>",
      "dueDate": "<YYYY-MM-DD>",
      "renewCount": 0,
      "renewable": true
    }
  ],
  "history": [
    {
      "bookRefcode": "<书目refcode，可选>",
      "barcode": "<条码号>",
      "title": "<题名>",
      "author": "<责任者，可选>",
      "borrowDate": "<YYYY-MM-DD>",
      "returnDate": "<YYYY-MM-DD，可选>",
      "branchName": "<馆藏地，可选>"
    }
  ]
}
```

`LibraryShelvesReport`（`library.shelves`、`CacheOnly`，内嵌 `[]LibraryShelf` 与 `[]LibraryShelfItem`）：

```json
{
  "syncedAt": "<快照同步时间>",
  "shelfCount": 0,
  "shelves": [
    {
      "id": "<书架bsrefcode>",
      "name": "<书架名称>",
      "bookCount": 0,
      "createdAt": "<创建日期，可选>",
      "remark": "<备注，可选>",
      "items": [
        {
          "itemId": "<架内条目删除标识>",
          "bookRefcode": "<书目refcode>",
          "title": "<题名>",
          "author": "<责任者，可选>",
          "publisher": "<出版社，可选>",
          "pubYear": "<出版年，可选>",
          "callNo": "<索书号，可选>"
        }
      ]
    }
  ]
}
```

`LibrarySyncResult`（`library.sync`）：

```json
{
  "syncedAt": "<本次同步时间>",
  "loanCount": 0,
  "historyCount": 0,
  "shelfCount": 0,
  "shelfBookCount": 0
}
```

`LibraryActionResult`（`library.loan.renew`、`library.shelf.create`、`library.shelf.update`、`library.shelf.delete`、`library.shelf.addBook`、`library.shelf.removeBook`）：

```json
{
  "ok": true,
  "action": "<操作标识>",
  "message": "<脱敏结果说明>",
  "syncedAt": "<操作后回刷快照时间，可选>"
}
```

| 结构 | 字段与排序 / 语义约定 |
|---|---|
| `LibraryBranchOption` | `id` / `name`：馆藏地代码与名称；与 `api-docs/008` §4.2 一致 |
| `LibraryHotKeyword` | `keyword` / `count`：按上游排序返回近一月热门检索词及次数 |
| `LibraryBookSummary` | `refcode` / `docType` / `title` / `callNo` / `author` / `publisher` / `pubYear` / `isbn` / `totalCopies` / `availableCopies`：`title` 已剥离服务端列表前缀序号（`N.`） |
| `LibrarySearchResult` | `keyword` / `field` / `availableOnly` / `branchId` / `page` / `totalPages` / `pageSize` / `items`：空结果返回 `totalPages: 0`、`items: []`，不报错 |
| `LibraryHolding` | `barcode` / `callNo` / `branchName` / `shelfNo` / `magazineNo` / `state` / `circulation` / `docType` / `available`：`available` 为 `state == "可借" && circulation == "在馆"` |
| `LibraryBookDetail` | `refcode` / `docType` / `views` / `title` / `author` / `personalAuthor` / `publisher` / `pubYear` / `isbn` / `price` / `physicalDesc` / `subject` / `classNo` / `summary` / `callNo` / `ratingVotes` / `totalCopies` / `availableCopies` / `holdings` |
| `LibraryLoan` | `renewRefcode` / `bookRefcode` / `barcode` / `title` / `author` / `borrowDate` / `dueDate` / `renewCount` / `renewable`：`renewable` 为 `renewRefcode != ""` |
| `LibraryBorrowHistoryItem` | `bookRefcode` / `barcode` / `title` / `author` / `borrowDate` / `returnDate` / `branchName` |
| `LibraryLoansReport` | `syncedAt` / `loanCount` / `historyCount` / `loans` / `history` |
| `LibraryShelfItem` | `itemId` / `bookRefcode` / `title` / `author` / `publisher` / `pubYear` / `callNo`：`itemId` 用于 `library.shelf.removeBook` |
| `LibraryShelf` | `id` / `name` / `bookCount` / `createdAt` / `remark` / `items` |
| `LibraryShelvesReport` | `syncedAt` / `shelfCount` / `shelves` |
| `LibrarySyncResult` | `syncedAt` / `loanCount` / `historyCount` / `shelfCount` / `shelfBookCount` |
| `LibraryActionResult` | `ok` / `action` / `message` / `syncedAt`：`action` 取 `"renew"` / `"shelf.create"` / `"shelf.update"` / `"shelf.delete"` / `"shelf.addBook"` / `"shelf.removeBook"` |

## 8. 错误码

`error.code` 与 CLI 退出码同域，便于 agent 直接判断。

| code | CLI 码 | 含义 |
|---|---|---|
| `0` | 0 | 成功（仅内部枚举；成功信封不出现 `error`，故 `code:0` 不出现在 JSON 中） |
| `1001` | 1 | 业务失败（上游 `body.result != "0"`、教务成绩/课表 `code != 0`、十项全能业务返回非 `200`，或 `qydkcz` 下不支持的 `--month` / `electricity today`；参数缺失 / 学号无效细分见下） |
| `1002` | 1 | 不在本学期范围（保留码位；常规越界查询按 `data.inSemester:false` 返回成功，不产生本码） |
| `2001` | 2 | 参数错误 |
| `3001` | 3 | 凭据缺失 |
| `3002` | 3 | 会话失效，需重新同步（含教务 `jw/session` 假 200、十项全能 `sxqn/session` 的 `200 code="500"` / `401 code="1001"` / 门户 `error.aspx`、图书馆 `library/session` 的 `302 /WDTSG/Login` / `getLoading != "1"` 与 `electricity/qydkcz_session` 的 `302 /rump_frontend/login/` / 非 JSON 登录页） |
| `3003` | 3 | 快照或元数据缺失、读取 / 解析失败、版本不匹配、内容不完整，或本地快照没有可导出的课节 |
| `4001` | 4 | 网络不可达 / 超时（含 `offline` 态调用校园网动作） |
| `4002` | 4 | 响应格式异常（含双层 JSON 解析失败、空教室矩阵或 HTML 结构异常） |
| `4003` | 4 | 上游拒绝（认证失败、账号或密码错误，含教务、十项全能与图书馆登录拒绝） |
| `5001` | 1 | 未绑定房间（电费） |

细分口径：`body.result = -20003` / `-1`（必填参数缺失或学号无效）按 `3001`（凭据 / 配置问题，退出码 3）；外层 `result_ != "true"` 按 `code_` 与脱敏后的文案映射为 `3001`（配置可自行修正）或 `4001`（上游未开通 / 网络不可用）。上游文案一律脱敏后才进入 `error.message`，不得原样透传。