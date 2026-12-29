# CLI 手册（linux / darwin）

`kemaolife` 是给 agent 用的单二进制命令行工具：**课表查询**、**课程成绩查询**、**空教室查询**、**十项全能查询**、**图书馆公开馆藏检索**与**电费查询**。CLI 被问、三桌面端（Windows / macOS / Linux）主动提醒、Android / iOS 随手看——各端共用一份 Go 核心，CLI 是其中「被问」的形态。

CLI **没有校园网能力**：不判态、不认证、不存校园网凭据；图书馆仅提供公开馆藏检索与详情查询，不存图书馆凭据、不做借阅与书架读写。命令、退出码与字段的完整契约见 [contract.md](contract.md)。

## 1. 安装

### 一键安装脚本（推荐）

Linux 与 macOS 通用，集**安装、更新、切换版本、卸载**于一体。自动识别系统与 CPU 架构（Apple Silicon 在 Rosetta 2 终端下优先安装原生 `arm64`）、检测本机已有安装位置与版本、从 Releases 下载并校验 `SHA256SUMS`（网络抖动自动重试 3 次）：

```bash
curl -fsSL https://raw.githubusercontent.com/EchoPing07/kemaolife/main/install.sh | sh
```

- **交互模式**：在终端直接执行上述命令会拉起交互菜单，可按提示选择「安装 / 更新到最新版」「切换指定版本」「卸载（可选同时清理配置与缓存）」，并支持回车确认默认目录（沿用已有安装位置；未安装时普通用户默认 `~/.local/bin`，root 默认 `/usr/local/bin`）与可选 GitHub 镜像前缀。
- **非交互模式**（CI / 自动化或传入动作参数时自动跳过菜单）：

```bash
# 直接安装或更新到最新版（不弹菜单）
curl -fsSL https://raw.githubusercontent.com/EchoPing07/kemaolife/main/install.sh | sh -s -- --yes

# 检查更新（已是最新版则跳过下载；加 --force 强制重装）
curl -fsSL https://raw.githubusercontent.com/EchoPing07/kemaolife/main/install.sh | sh -s -- --update

# 指定版本（支持 vX.Y.Z 或 X.Y.Z）
curl -fsSL https://raw.githubusercontent.com/EchoPing07/kemaolife/main/install.sh | sh -s -- --version v0.7.3

# 自定义安装目录
curl -fsSL https://raw.githubusercontent.com/EchoPing07/kemaolife/main/install.sh | sh -s -- --yes --dir /usr/local/bin

# 校园网或国内网络访问 GitHub 较慢时，指定加速镜像前缀（将拼接在 GitHub URL 前）
curl -fsSL https://raw.githubusercontent.com/EchoPing07/kemaolife/main/install.sh | KEMAOLIFE_MIRROR=https://mirror.example.com sh -s -- --yes

# 卸载二进制（默认保留 ~/.config/kemaolife 与 ~/.cache/kemaolife；加 --purge 一并删除）
curl -fsSL https://raw.githubusercontent.com/EchoPing07/kemaolife/main/install.sh | sh -s -- --uninstall
```

等价环境变量：`KEMAOLIFE_VERSION`、`KEMAOLIFE_INSTALL_DIR`、`KEMAOLIFE_MIRROR`、`KEMAOLIFE_BASE_URL`（自建镜像替换仓库根地址）。脚本同时兼容 `wget`。macOS 包仍未经 Apple 签名与公证、未经过实机测试，见 [§6](#6-macos-注意事项试验性支持)。

### 手动下载预编译包

从 [Releases](https://github.com/EchoPing07/kemaolife/releases) 下载对应平台的 `tar.gz`（产物清单见 [release.md](release.md)），解压后安装：

```bash
# Linux
tar -xzf kemaolife-cli_<版本>_linux_amd64.tar.gz
install -m 0755 kemaolife ~/.local/bin/kemaolife

# macOS：Apple Silicon 用 arm64，Intel Mac 用 amd64
tar -xzf kemaolife-cli_<版本>_darwin_arm64.tar.gz
xattr -d com.apple.quarantine kemaolife        # 解压后、首次运行前，见 §6
install -m 0755 kemaolife ~/.local/bin/kemaolife
```

包内含 `kemaolife` / `LICENSE` / `INSTALL.txt`。下载后先核对 `SHA256SUMS`（Linux 用 `sha256sum -c SHA256SUMS --ignore-missing`，macOS 用 `shasum -a 256 <压缩包>` 与对应行比对）。

### 源码构建

```bash
go build -o kemaolife ./cmd/kemaolife

# macOS 交叉编译
GOOS=darwin GOARCH=amd64 go build -o kemaolife ./cmd/kemaolife
GOOS=darwin GOARCH=arm64 go build -o kemaolife ./cmd/kemaolife
```

学校代码内置默认值 `3126`（学校事实，非个人隐私），可用 `kemaolife config set customercode <学校代码>` 或构建期 `-ldflags "-X main.defaultCustomerCode=<学校代码>"` 覆盖。

## 2. 配置

```bash
kemaolife config init                                   # 交互录入学号与教务密码（0600）
kemaolife config show                                    # 确认配置状态（学号、密码、房间号与 OpenID 恒脱敏）
kemaolife config set customercode <学校代码>             # 需要时覆盖学校代码（仅 wanxiao）
kemaolife config set electricity-provider <wanxiao|qydkcz> # 设置电费楼栋体系（默认 wanxiao）
kemaolife config set electricity-room <房间号>           # 7–10 栋必填（保存含 meterId 的链接时会以链接房间号覆盖）
kemaolife config set electricity-open-id <链接|openId>     # 设置 7–10 栋微信 OpenID（粘贴链接或纯 openId；保存时提取纯 openId，链接 meterId 覆盖填入房间号；不传参数走终端交互输入，空值报 2001，退出码 2）
kemaolife config set electricity-account                 # 交互配置独立电费学号与密码，或恢复继承教务
```

- 凭据存 `~/.config/kemaolife/config.json`（目录 `0700` / 文件 `0600` / 原子写，`XDG_CONFIG_HOME` 优先），快照缓存存 `~/.cache/kemaolife/`（`XDG_CACHE_HOME` 优先）。macOS 与 Linux 同口径，不用 Keychain。
- `config init` 默认关闭密码回显；终端不支持关闭回显时，会先在 `stderr` 明确警告「输入可能被看到」再继续读取，不静默降级。
- 不要把凭据写进命令行参数（会进 shell 历史）。

## 3. 日常使用

```bash
kemaolife --json timetable                     # 今天什么课（默认当日）
kemaolife --json timetable week [N]            # 当周 / 第 N 周
kemaolife --json timetable date <YYYY-MM-DD>   # 指定日期
kemaolife --json timetable sync                # 只刷新课表快照，不查询
kemaolife --json grades                        # 全部课程成绩与官方汇总（先联网刷新）
kemaolife --json grades --term <YYYY-YYYY-N>   # 按开课学期筛选成绩
kemaolife --json grades --failed               # 仅看挂科 / 未通过课程
kemaolife --json grades sync                   # 只刷新成绩快照，不查询
kemaolife --json classroom                     # 实时查询空教室（默认按当前时段）
kemaolife --json classroom --campus <名/ID> --building <名/ID> --week <N> --weekday <1-7> --slots <0102,0304> --keyword <关键字>
kemaolife --json classroom --date <YYYY-MM-DD> --slots <0102>
kemaolife --json classroom meta [--campus <名/ID>] [--refresh] # 查学期/节次/校区（带 --campus 附带教学楼）
kemaolife --json tenskills                     # 十项全能总览、排名、预警与明细（先联网刷新）
kemaolife --json tenskills --module <德育|智育|体育|美育|劳育> --kind <all|regular|required>
kemaolife --json tenskills sync                # 只刷新十项全能快照，不查询
kemaolife --json library search <关键词> [--field <title|any_title|author|subject|isbn|call_no|class_no|barcode>] [--available] [--branch <名称或代码>] [--page <N>] [--size <20|30|50|100|200|500>]
kemaolife --json library detail <refcode>      # 公开查询书目详情与全部分馆复本
kemaolife --json electricity                   # wanxiao: 余额 + 今日已用 + 每日用量；qydkcz: 仅剩余电量
kemaolife --json electricity --month <YYYY-MM> # 指定月份用量（qydkcz 下报 1001）
kemaolife --json electricity today             # 仅查今日截至采集时刻的累计用量（qydkcz 下报 1001）
```

**每次课表、成绩与十项全能查询都会先联网刷新一次**（课表与成绩共享教务会话 `jw/session`，十项全能使用 `sxqn/session`，有效时省掉登录），成功直接给最新数据；断网或会话失效时自动回落旧快照并标 `stale:true` + `syncedAt`，查询照常成功（退出码 `0`）。飞行模式下也能查已缓存的整学期课表、成绩与十项全能。`sync` 只在首次使用或快照被清时需要。**空教室查询（`classroom`）与图书馆公开检索（`library search` / `detail`）每次实时按需请求，不回落离线占座/检索缓存**（`classroom meta` 可复用/刷新 `classroom/meta` 字典）。

agent 固定带 `--json`、只解析 `stdout`；`stderr` 只有诊断与交互提示。全局参数（`--json` / `--config` / `--timeout` / `--verbose`）可放在子命令前后，详见 [contract.md §2](contract.md#2-cli-命令)。

## 4. 输出怎么读

字段定义见 [contract.md §7](contract.md#7-数据结构)，这里只列解读要点：

**课表**

- `entries: []` 表示当天没课，不是查询失败。
- `inSemester: false` 表示该日期不在本学期范围（假期 / 越界周次），这是**成功**（退出码 `0`），不是错误。
- **`stale: true` 表示本次刷新失败、返回的是旧快照**：必须告诉用户数据时间（`syncedAt`），不要说成「最新课表」。
- `periods` 是小节节次（1..12），`time` 已按大节换算好；`location` 是该课节所属时段的真实地点，不是整门课所有地点的汇总。
- `timetable week [N]` 的 `lastWeek` 是可选字段（学期最后一周），缺省视为 `0` = 未知。

**课程成绩**

- 当前仅接入教务「课程成绩查询」，不含平时成绩明细与等级考试成绩。
- `summary` 是教务官方全学期汇总（含 `statsAt` 统计时间），不随 `--term` / `--failed` 筛选改变；筛选结果的门数与学分见 `termCourseCount` / `termCredits`，`termSummaries` 是同一口径按学期拆开的小计（降序，只含筛选后仍有课程的学期）。
- **`stale: true` 表示本次刷新失败、返回的是旧快照**：人类可读输出会提示「刷新失败，以下为旧快照」，回答用户时须注明同步时间（`syncedAt`）。
- **`evalRequired: true` 表示课程尚未评教**：此时 `score` 为 `null`、`scoreText` 为 `"请评教"`、`gpa` 为 `0`、`passed` 为 `false`，无 `--json` 表格在绩点列显示 `-`，不暴露原始分数或绩点；`--failed` 筛选会跳过未评教条目。
- `passed` 同时覆盖百分制（`>= 60`）与等级制（「优秀 / 良好 / 中等 / 及格 / 合格」为 `true`，「不及格 / 不合格」与「未认定」为 `false`）。

**空教室**

- 实时按需查询，不回落离线占座缓存；`checkedAt` 为本次查询时刻。
- `totalCount` 是上游匹配范围的教室总数，`freeCount` 是关键字过滤前所选全部 `slots` 均空闲的教室总数，`items[]` 为按 `--keyword` 过滤并按教室名与编号稳定排序后的空闲列表。
- `--week` / `--weekday` 与 `--date` 互斥（同传返回退出码 `2`）；省略 `--campus` / `--building` / `--slots` / 日期时自动按元数据、课表快照与当前时间补齐默认条件；`--campus` 与 `--building` 均支持传名称或 ID。
- `classroom meta` 优先读 `classroom/meta` 字典缓存（加 `--refresh` 强刷），带 `--campus` 时同层附带 `campusId` 与 `buildings`。

**十项全能**

- 一期包含五育达标总览 + 五级排名（`summary`）+ 缺分与未修必修预警（`warning`）+ 常规加扣分/必修明细（`items`），不做 PNG 成图、活动报名与 Excel 导出。
- `summary` 是全量五育总览与五级排名，不随 `--module` / `--kind` 筛选改变；`regularCount` / `requiredCount` 统计当前筛选落入 `items` 的对应条数。
- **`stale: true` 表示本次刷新失败、返回的是旧快照**：人类可读输出会提示旧快照与同步时间，回答用户时须注明 `syncedAt`。
- `warning` 已在核心层剥离上游 HTML 标签，可直接按纯文本向用户转述；所有数据仅限本人，不传 `stuCard`。

**图书馆（公开检索）**

- `library search` 与 `library detail` 为公开实时查询，不需要配置账号密码，也不读写图书馆个人借阅或书架。
- `library search` 无命中结果时返回成功信封：`totalPages: 0`、`items: []`，不是错误。
- `library detail` 返回 `holdings[]` 全部分馆复本，`availableCopies` 为 `available == true`（`state == "可借"` 且 `circulation == "在馆"`）的复本计数。

**电费**

- 完整契约见 [contract.md §2 / §7.3](contract.md#73-电费)。`electricityProvider` 默认 `"wanxiao"`（1–6 栋 / 11 栋），`config set electricity-provider qydkcz` 切换至 7–10 栋（需配 `electricity-room`，默认继承教务账号与密码，或经 `config set electricity-account` 交互配置独立凭据，绝不混用）。
- **`wanxiao`**：一次调用同时返回余额（`status`）与每日用量（`usage`），任一主请求失败整体报错，此时不要用上一次的数字冒充本次结果。`collectedAt` 是数据采集时刻，`dataUntil` 是数据截止日，电表约有 1 天延迟，回答时必须写明「数据截至」。`status.todayUse`（及 `kemaolife electricity today`）是当天截至 `collectedAt` 的累计用量（未结束，不混入 `usage.days[]`，也不参与 `dailyAvg` / `estimatedDays` 估算）；`days[]` 仅包含已结束完整日并按日期升序。`dailyAvg` / `estimatedDays` 为 `null` 表示数据不足，不要编造可用天数。
- **`qydkcz`（7–10 栋）**：`status.provider` 为 `"qydkcz"`，仅返回剩余电量与本次查询时间（`collectedAt` 为 RFC3339 查询时刻，无 1 天延迟，回答时写「查询于」而非「数据截至」）；`todayUse` / `dailyAvg` / `estimatedDays` 与 `usage` 均为 `null`（不返回累计/本月/趋势）。传 `--month` 或调用 `electricity today` 返回 `1001`（业务不支持，退出码 `1`）。除 `electricityRoom` 外，还需配置 `electricityOpenId`：执行 `kemaolife config set electricity-open-id <链接|openId>` 粘贴微信电费页面完整链接或纯 `openId`（仅这两种形态，不支持直接填 24 位加密 `wechatUserId` 密文）。保存时工具解析输入：链接提取 query 中的 `openId`（`wechatUserOpenid` 或 `openId`）后以**纯 `openId`** 写入配置持久化，纯 `openId` 去空白后原样保存；链接含非空 `meterId` 时覆盖填入 `electricityRoom`，无 `meterId` 则保留原房间号。配置以 `0600` 加密口径保护；`config show` 脱敏项包含 `electricityOpenId`，非空恒为 `"****"`、未配置为 `""`，人类可读表格行叫「OpenID」。查询入口仍会兜底解析一次链接输入；`electricityRoom` 为空、`electricityOpenId` 未配置或提取后 `openId` 为空（如链接不含 openId 参数、内容乱码）时返回 `3001` 并引导重新粘贴链接或 OpenID。换取加密 `wechatUserId` 由程序内部调 `index` 完成并缓存在 `electricity/qydkcz_identity`；上游 `code != 0` 时自动重换密文并重试一次，仍失败报脱敏 `1001`（若 `openId` 无效报 `3001`，引导重新从微信复制链接），细节见 [contract.md §7.3](contract.md#73-电费)。

## 5. 失败怎么办

先看退出码，再看 `error.code`（完整映射见 [contract.md §8](contract.md#8-错误码)）：

| 退出码 | 含义 | 应对 |
|---|---|---|
| `0` | 成功 | 读 `data` |
| `1` | 业务失败 | 读脱敏后的 `error.message`，向用户说明 |
| `2` | 参数错误 | 修正命令后重试，不要原样重跑 |
| `3` | 凭据缺失 / 会话失效 / 快照缺失 | 引导 `config init`、`timetable sync`、`grades sync` 或 `tenskills sync` |
| `4` | 网络或接口不可用 | 课表、成绩与十项全能通常已自动回落旧快照（看 `stale`）；电费、空教室与图书馆公开检索明确报错，不用占座/电费/检索业务缓存 |

常见错误码：`3001` 凭据缺失（引导配置）；`3002` 会话失效（刷新内部会重登一次，仍失败且有旧快照时按 `stale:true` 返回，不要把它当 `4002`）；`3003` 快照或元数据缺失 / 损坏（引导 `timetable sync`、`grades sync`、`tenskills sync` 或 `classroom meta --refresh`）；`4001` 网络不可达；`4002` 响应格式异常（上游可能改版，如实告知，不要自己修正协议）；`4003` 账号密码错误；`1001` 业务失败（含 `qydkcz` 下不支持的 `--month` / `electricity today`）；`5001` 未绑定房间（需先在 H5 页面绑定，本工具不做绑定）。

## 6. macOS 注意事项（试验性支持）

**macOS CLI 未经过实机测试。** macOS CLI 的 darwin amd64 / arm64 二进制在 Linux CI 交叉编译 + 静态审查 + 自动化单测通过，未在真实 Mac 上运行。以下五项均未实机确认：

1. 真实终端 `TIOCGETA` / `TIOCSETA` 回显控制与恢复；
2. Gatekeeper `com.apple.quarantine` 拦截与 `xattr -d` 处理；
3. 系统根证书链下的 HTTPS 请求；
4. `time.Local` 取到本地时区；
5. Apple Silicon 上 arm64 二进制首次执行不被系统拦截。

**预编译包未经 Apple Developer ID 签名、未经 Apple 公证（notarization）**：macOS 二进制由 Linux CI 交叉编译，无 Apple 付费账号证书、不做公证；arm64 二进制带 Go 链接器自动生成的 ad-hoc 代码签名（Apple Silicon 要求），这不等于 Apple 签名。浏览器下载解压后二进制可能带 `com.apple.quarantine`，首次运行被 Gatekeeper 拦截，需在解压后、首次运行前手动执行：

```bash
xattr -d com.apple.quarantine kemaolife        # 或 xattr -r -d com.apple.quarantine <目录>
```

仍不做 Developer ID 签名 / 公证 / Keychain / 第三方依赖。命令、输出与退出码和 Linux 一致。请按试验性支持使用，遇到问题带 macOS 版本与现象提 Issue。

## 7. Agent skill

[`skills/kemaolife/SKILL.md`](../skills/kemaolife/SKILL.md) 是配套 skill，复制到 agent 的 skill 目录即可使用，Release 也提供单独的 skill zip。skill 必须写明：

1. **触发场景**：今天有什么课 / 第 N 周课表 / 某天有没有课 / 查成绩 / 查某学期成绩 / 挂科情况 / GPA / 查空教室 / 哪间教室没课 / 十项全能积分 / 第二课堂五育还差多少 / 图书馆找书 / 某本书还有没有可借复本 / 电费还剩多少 / 版本与帮助。不含「能不能上网」与图书馆个人借阅/续借/书架——CLI 无校园网与图书馆个人账户能力。
2. **命令速查**：`kemaolife` 前缀、子命令含义、`timetable` 默认当日、`grades` 支持 `--term <YYYY-YYYY-N>` / `--failed` 与 `grades sync`、`classroom` 支持 `--campus` / `--building` / `--week` / `--weekday` / `--date` / `--slots` / `--keyword` 与 `classroom meta`、`tenskills` 支持 `--module` / `--kind` 与 `tenskills sync`、`library search`（`--field` / `--available` / `--branch` / `--page` / `--size`）与 `library detail <refcode>`、`electricity` 一条命令同时给余额与用量、周次与 `weekdayCn` 口径、`periods` 与 `time` 的含义。
3. **输出解读**：见 §4；`stale:true` 必须向用户说明数据时间；成绩需区分官方全学期汇总（`summary` + `statsAt`）与筛选小计，遇到 `evalRequired:true` 提示先评教；空教室须明确是实时查询、`freeCount` 为关键字过滤前总数；十项全能区分全量 `summary` 与筛选后 `regularCount` / `requiredCount`。
4. **失败处理**：见 §5。
5. **隐私约束**：不复述密码、学号与宿舍房间号；不把姓名、宿舍号、`roomVerify`、教务内部 ID、学生 GUID、专业、班级、教师工号姓名拼进回复或日志，不把个人成绩单 / 绩点记录 / 十项全能个人档案写入日志或仓库；不代查他人（十项全能不传 `stuCard`）；`config show` 中学号、密码、学校代码与 `electricityRoom` 恒 `****`，`electricityOpenId` 非空恒 `****`（未配置为 `""`）；`qydkcz` 电费回答写「查询于」而非「数据截至」。完整规则见 [privacy.md](privacy.md)。
6. **固定用法**：所有命令带 `--json`，只解析 `stdout`。

## 8. 不做的事

GUI / TUI / 富文本输出、常驻、定时提醒、系统通知、区段查询、课表导出命令、校园网状态查询与凭据存储、图书馆个人借阅/续借/书架读写与凭据存储、Developer ID 签名 / 公证 / Keychain / 第三方依赖。windows CLI 为后续计划。