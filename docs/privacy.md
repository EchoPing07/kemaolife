# 隐私与合规

本文是项目隐私规则的**唯一来源**。AGENTS.md、CONTRIBUTING.md、SECURITY.md 与各端文档只引用本文，不重复全文。

## 1. 只查本人数据

电费接口**无鉴权**（IDOR），身份凭证只有学号。因此：

- 只允许查询账号本人数据；不实现多账号、批量遍历、代查他人。十项全能严禁暴露 `stuCard` 参数（必须由当前已登录会话通过 `Login/getUserMsg` 获取本人学号，防 IDOR 代查）；图书馆在借、借阅历史与书架操作仅访问本人已认证会话（`libraryUser` / `libraryPassword`），CLI 不提供图书馆账号或个人数据查询。
- 不把电费 / 教务 / 图书馆 / Portal 接口包装成对外服务（HTTP API、公开脚本、SaaS）。
- 不做电费充值、绑房间、解绑房间。

这是法律边界，不是功能取舍。

## 2. 个人隐私禁止入仓

真实学号、姓名、密码、Cookie、会话值、`roomverify`、`distoken`、指纹值、课表快照内容、个人成绩单 / 绩点记录、十项全能个人积分档案（含学生 GUID `id` / `学生关键字`、专业、班级名称、教师工号与姓名）、图书馆个人借阅 / 催还 / 借阅历史 / 个人书架记录（含 `ASP.NET_SessionId`）、教务内部 ID（`xs0101id`、`cj0708id`、`jx0404id`），以及**用户本机**内网 IP / MAC / 宿舍房间号，禁止出现在仓库任何文件：代码、注释、测试夹具、文档、提交信息、Issue、PR。

示例一律用占位符：`<学号>`、`<密码>`、`<roomverify>`、`<校区>_<楼栋>_<楼层>_<房间>`。

**学校事实允许入仓**：学校代码 `customercode`（内置默认 `3126`）、学校公开的 Portal / 探测 IP、BRAS 名称属学校与协议事实，不算个人隐私。学校代码可作 `cmd` 层内置默认值并支持覆盖，但不得写成 `internal/core` 包级常量或对外发布的通用常量。

## 3. 凭据与快照存储

凭据只能存进平台加密存储，禁止明文落盘、写进配置示例或 README：

| 平台 | 方式 |
|---|---|
| CLI（linux / darwin） | 目录 `0700` / 文件 `0600`，原子写，XDG 路径优先 |
| Windows 桌面 | 用户级 DPAPI 加密 |
| macOS 桌面 | 目录 `0700` / 文件 `0600`，原子写，数据目录 `~/Library/Application Support/Kemaolife/`；不使用 Keychain，不与 CLI 共享配置 |
| Linux 桌面 | 目录 `0700` / 文件 `0600`，原子写，数据目录 `$XDG_DATA_HOME/Kemaolife/`（默认 `~/.local/share/Kemaolife/`）；不与 CLI 共享配置 |
| Android | Keystore 加密，凭据解密后只存在于 Go 进程内存 |
| iOS | Keychain（`kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`：本机首次解锁后可读、不随备份迁机），凭据解密后只存在于 Go 进程内存；快照存 App Group 容器内私有目录 |

课表快照、共享教务会话（`jw/session`）、十项全能会话（`sxqn/session`）与图书馆会话（`library/session`）含会话 Cookie，**等同凭据**：同样加密或 `0600` 存储，禁止把快照或会话内容粘贴进对话、Issue 或文档。成绩快照（`grades/snapshot`）、十项全能快照（`tenskills/snapshot`）、图书馆快照（`library/snapshot`）与空教室元数据（`classroom/meta`）不含 Cookie 与隐私 ID，仍仅存本机私有 / 加密存储，禁止外传或入仓。图书馆凭据与校园网凭据均为独立字段，不复用教务密码。

## 4. 日志与错误输出

- 日志只允许记录错误类别、耗时、状态码。
- 上游错误文案（`message_` / `exception_` / `body.message`、成绩接口 `msg`、十项全能 `msg`、图书馆登录/续借/书架接口返回正文等）必须先脱敏再输出，不得原样透传；十项全能上游预警 HTML（如 `GetStuWarningMsg`）必须剥离清洗 HTML 标签后再进入 DTO 与输出。
- 教务成绩内部 ID（`xs0101id` / `cj0708id` / `jx0404id`）与十项全能学生 GUID（`id` / `学生关键字`）、学号、姓名、专业、班级名、教师工号姓名严禁进入 DTO、本地快照、展示镜像或日志；未评教课程（`kz != 0`）必须屏蔽分数与绩点。图书馆个人资料页（`/WDTSG/zjxx`）的姓名、邮箱、住址等读者字段不拉取、不进 DTO 或快照。
- 本人查询结果的 `roomName` 允许在本机 CLI 输出（DTO 字段），但不进日志、错误信息或 agent 复述；`roomVerify` 恒脱敏。
- 校园网探测下发的六参数只在内存构造表单，不落仓库 / 日志 / 错误信息 / 对外分享；`brasName` / `brasAddress` / `vlan` / `deviceIp` / `mac` 仅在本人设备 Android「速览」页按需展开（折叠或底部弹层）展示；iOS、macOS 桌面与 Linux 桌面不展示这组接入详情；`distoken` 不进 DTO 或 UI。

## 5. 数据时效标注

电表数据约有 **1 天延迟**，不是实时值。CLI 人类可读输出、各桌面端（Windows / macOS / Linux）与 Android / iOS 的告警通知正文、电费页（`wanxiao` 体系）必须标注「数据截至 `<collectedAt>`」；`qydkcz` 体系无 1 天延迟，标注「查询于 `<collectedAt>`」。桌面端托盘 / 菜单栏菜单与悬浮提示只显示当前值，不展示采集时刻。

## 6. 移动端本机缓存最小化

- **Android（Kotlin）与 iOS（Swift）**的课表展示镜像、成绩展示镜像、十项全能展示镜像、图书馆展示镜像（仅含在借与书架白名单展示字段）与电费缓存只写 UI 必需字段，不含 Cookie / 凭据 / 学号 / `roomName` / `roomVerify`。iOS 展示镜像与 WidgetKit 小组件快照存放在 App Group 容器（`group.com.github.echoping07.kemaolife`）下，Go 快照存于该容器 `go-cache/` 目录；当前代码未设置 `isExcludedFromBackupKey`，这些私有容器文件随系统本机 / iCloud 备份策略处理（Keychain 凭据因 `ThisDeviceOnly` 属性不会随备份迁机恢复）。
- Android `allowBackup=false`，Android 12+ 的 `dataExtractionRules` 排除全部私有数据。
- 教务凭据身份变更（`resetSnapshot=true`）时清教务 / 十项全能展示镜像与缓存，并让 Go 删除旧课表快照、成绩快照、共享教务会话（`jw/session`）、空教室元数据（`classroom/meta`）、十项全能快照（`tenskills/snapshot`）、十项全能会话（`sxqn/session`）与 `electricity/qydkcz_session`；电费身份或楼栋 / 房间 / OpenID 变更（`resetElectricitySession=true`）时清理电费缓存（iOS 同时清内存与展示镜像中的电费数据）并让 Go 删除 `electricity/qydkcz_session` 与 `electricity/qydkcz_identity`；图书馆账号变更或清空（`resetLibrarySnapshot=true`）时独立清图书馆展示镜像并让 Go 删除 `library/snapshot` 与 `library/session`（同账号仅改密码走 `resetLibrarySession=true`，只删会话保留快照）。

## 7. 请求日志（移动端设置页「日志」）

请求记录是排查能力，不是对外契约：

- 默认关闭，只有用户显式打开才记录（门面 `log.enable` 打开时清空旧条目）。
- 只存 Go 进程内存，不落盘、不进 logcat / 系统日志，进程结束即消失。Android 侧可查看单条详情（`log.detail`）、清空（`log.clear`）并在用户点击保存时经 SAF 主动导出 zip；iOS 当前界面只展示最近条目的方法 / URL / 状态码 / 耗时列表摘要，未提供详情查看、清空按钮与导出。
- 标头与正文按原始字节保留（含 Cookie 与表单字段），不做字段级遮罩——排查协议需要看清真实报文。因此**记录内容一律不得进入仓库、文档、测试夹具或 Issue**；本人设备上的日志由用户自行决定不外发。
- 单段正文超过 64 KiB 时截断并标注（内存保护，非脱敏）。

## 8. 误提交处置

发现敏感信息被误提交时，不要公开引用原文，按 [SECURITY.md](../SECURITY.md) 走私有渠道报告。