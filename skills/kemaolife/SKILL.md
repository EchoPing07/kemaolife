---
name: kemaolife
description: 查询广东科贸职业学院课表（今日/某日/周课表）、课程成绩（全学期汇总/学期筛选/不及格/绩点）、空教室（按校区/楼栋/时段实时筛选）、十项全能（第二课堂五育积分/排名/预警/明细）、图书馆公开馆藏检索与书目详情，以及宿舍电费（余额/每日用量/月统计）。
---

# kemaolife CLI 指南

供 agent 调用的单二进制工具。支持**课表查询**、**课程成绩查询**、**空教室查询**、**十项全能查询**、**图书馆公开馆藏检索**与**电费查询**（无校园网、无图书馆个人借阅/续借/书架功能）。
**核心规范**：所有命令固定带 `--json`，只读取 `stdout`（退出码表达成败）。

## 1. 命令速查与映射

| 用户意图 | 执行命令 | 关键说明 |
|---|---|---|
| 今日课表 / 现在上什么 | `kemaolife --json timetable` | 默认 today；`entries: []` 表示无课 |
| 某日课表 | `kemaolife --json timetable date <YYYY-MM-DD>` | `inSemester: false` 为假期/非学期 |
| 指定周 / 本周课表 | `kemaolife --json timetable week [N]` | 省略 `N` 为当周；返回 `days` 7 天列表 |
| 全部成绩 / GPA / 绩点汇总 | `kemaolife --json grades` | 默认先刷新（`RefreshFirst`），含官方汇总与全部明细 |
| 某学期成绩 | `kemaolife --json grades --term <YYYY-YYYY-N>` | 按开课学期筛选（如 `2025-2026-1`） |
| 挂科 / 不及格课程 | `kemaolife --json grades --failed` | 仅看未通过课程（可叠加 `--term`，跳过未评教） |
| 刷新成绩快照 | `kemaolife --json grades sync` | 仅刷新教务成绩快照，与课表共享教务会话 |
| 查空教室 / 自习教室 | `kemaolife --json classroom [--campus <名/ID>] [--building <名/ID>] [--week <N> --weekday <1-7> \| --date <YYYY-MM-DD>] [--slots <0102,0304>] [--keyword <关键字>]` | 实时按需查询（不回落离线占座缓存）；省略时段自动取当天+当前/下一大节 |
| 查空教室校区与教学楼字典 | `kemaolife --json classroom meta [--campus <名/ID>] [--refresh]` | 返回学期/节次/校区列表，带 `--campus` 时同层附带 `campusId` 与 `buildings` |
| 十项全能 / 五育积分 / 排名 / 预警 | `kemaolife --json tenskills [--module <德育\|智育\|体育\|美育\|劳育>] [--kind <all\|regular\|required>]` | 默认先刷新（`RefreshFirst`），含总览、五级排名、预警与明细 |
| 刷新十项全能快照 | `kemaolife --json tenskills sync` | 仅刷新十项全能快照，失败直接报错（不回落） |
| 图书馆找书 / 馆藏检索 | `kemaolife --json library search <关键词> [--field <字段>] [--available] [--branch <馆藏地>] [--page <N>] [--size <N>]` | 公开实时检索（无需登录、不存图书馆凭据）；空结果返回 `items: []` |
| 图书馆书目详情与复本 | `kemaolife --json library detail <refcode>` | 公开实时查询书目元数据与全部分馆复本（`availableCopies` / `holdings`） |
| 电费余额 / 还能用多久 | `kemaolife --json electricity` | `wanxiao` 返回余额、今日已用与每日用量；`qydkcz`（7–10 栋）仅返回剩余电量（`usage: null`） |
| 某月用电统计 | `kemaolife --json electricity --month <YYYY-MM>` | 仅 `wanxiao` 支持；`qydkcz` 下报 `1001`（退出码 `1`） |
| 今日累计用电 | `kemaolife --json electricity today` | 仅 `wanxiao` 支持；`qydkcz` 下报 `1001`（退出码 `1`） |
| 首次使用 / 重新录入 | `kemaolife config init` | 交互式录入学号密码（0600 权限），并清理旧的 7–10 栋电费会话 |
| 配置学校代码 | `kemaolife config set customercode <代码>` | 覆盖内置默认值（默认 3126，仅 `wanxiao`） |
| 配置电费楼栋体系 | `kemaolife config set electricity-provider <wanxiao\|qydkcz>` | 默认 `wanxiao`（1–6 栋 / 11 栋）；`qydkcz` 为 7–10 栋，变更会清理旧电费会话 |
| 配置 7–10 栋宿舍房间号 | `kemaolife config set electricity-room <房间号>` | `qydkcz` 必填，格式 `<楼栋>-<房间>`；输出恒脱敏 |
| 配置独立电费账号 | `kemaolife config set electricity-account` | 交互录入独立学号与密码（不进命令行），留空恢复继承教务并清理旧会话 |
| 检查配置 | `kemaolife --json config show` | 确认凭据、学校代码、电费体系/账号来源与房间号状态（敏感值恒脱敏） |
| 同步课表快照 / 修复损坏 | `kemaolife --json timetable sync` | 向教务全量重拉并生成快照 |

## 2. 字段契约与业务语义

### 课表（`timetable`）
- **数据结构**：
  - 单日（`timetable` / `today` / `date`）：`DaySchedule { date, week, weekday (1-7), weekdayCn, inSemester, entries: [{ name, periods, time, teacher, location, weeksText }] }`
  - 周课表（`timetable week [N]`）：`{ week, days: [DaySchedule], lastWeek }`
- **刷新机制**：每次查询默认先联网刷新。若返回 `stale: true`，说明联网失败但回退至旧快照，**回复必须明确注明「数据来源于 `<syncedAt>` 缓存」**。
- **正常状态**：`entries: []` 为当天无课；`inSemester: false` 为假期或非学期，退出码均为 `0`，非错误。
- **节次说明**：`periods` 为小节次（1-12），`time` 为对应大节时间；多门课按起始节次升序。

### 课程成绩（`grades`）
- **接入范围**：仅接入教务「课程成绩查询」（含官方全学期汇总与课程明细）；**不含**平时成绩明细与等级考试成绩。
- **数据结构**：
  - 查询（`grades`）：`GradeReport { syncedAt, summary: { courseCount, totalCredits, gpa, weightedAvg, avgScore, statsAt, gpaNote }, terms, term, onlyFailed, onlyPassed, termCourseCount, termCredits, termSummaries: [{ term, courseCount, credits }], items: [{ term, courseCode, courseName, department, score, scoreText, gpa, credit, hours, examMethod, examNature, courseAttr, courseNature, flag, retakeTerm, evalRequired, passed }] }`
  - 同步（`grades sync`）：`GradeSyncResult { syncedAt, itemCount, courseCount, totalCredits, gpa }`
- **刷新与回落**：`grades` 默认先联网刷新（与课表共享教务会话）；断网或刷新失败且有旧快照时回落旧快照并标 `stale: true`（退出码 `0`），**回复必须明确注明「数据来源于 `<syncedAt>` 缓存」**。`grades sync` 仅刷新不回落，失败直接报错。
- **总汇总 vs 筛选小计**：`summary` 始终是教务官方**全学期**统计汇总（带 `statsAt` 统计时间，不随 `--term`/`--failed` 改变）；`termCourseCount` 与 `termCredits` 才是当前筛选结果（如单学期或 `--failed`）的门数与学分小计，`termSummaries` 再把它按学期拆开，禁止混为一谈。
- **未评教屏蔽（`evalRequired`）**：`evalRequired: true` 表示未完成教学评价，此时 `score` 为 `null`、`scoreText` 为 `"请评教"`、`gpa` 为 `0`、`passed` 为 `false`；必须提示用户先去教务系统评教，严禁猜测或补充分数/绩点。
- **及格判定（`passed`）**：百分制 `>= 60` 为 `true`，等级制「优秀/良好/中等/及格/合格」为 `true`；「不及格/不合格」「未认定」及未评教为 `false`。`--failed` 筛选会跳过 `evalRequired: true` 的条目。

### 空教室（`classroom`）
- **数据结构**：
  - 查询（`classroom`）：`ClassroomReport { term, campusId, campusName, buildingId, buildingName, mode ("week"|"date"), week, weekday, date, slots: [{ code, name, startTime, endTime }], totalCount, freeCount, items: [{ id, name, seats, roomType }], checkedAt }`
  - 元数据（`classroom meta`）：`ClassroomMeta { term, periodModeId, campuses: [{ id, name }], slots: [{ id, name }], updatedAt }`；传 `--campus` 时同层附带 `campusId` 与 `buildings: [{ id, name }]`。
- **实时机制（不回落占座缓存）**：`classroom` 每次实时向教务查询所选全部节次均空闲的教室，**不缓存占座结果、断网不回落旧数据**；失败直接报错，严禁拿历史空闲教室充当当前可用教室。`classroom meta` 可复用本地字典缓存（`--refresh` 强制刷新）。
- **参数与统计口径**：`--week`/`--weekday` 与 `--date` 互斥；`--slots` 支持标准大节码（`0102`/`0304`/`0506`/`0708`/`0910`/`1112`）、逗号分隔、重复传参与简写（`1-6` / `1-2..11-12`）。`totalCount` 是查询范围教室总数，`freeCount` 是关键字过滤前的空闲教室总数，`items` 是 `--keyword` 过滤后的结果。

### 十项全能（`tenskills`）
- **数据结构**：
  - 查询（`tenskills`）：`TenSkillsReport { syncedAt, summary: { baseScore, totalScore, metCount, moduleCount, rank: { school, college, grade, major, class }, modules: [{ key, name, bonus, deduction, total, scoreLine, met, deficit, statusText }] }, warning: { asOfDate, classCompletedCount, classCompletedPercent, stage, missingScores, missingRequired, summaryText }, moduleFilter, kindFilter, regularCount, requiredCount, items: [{ kind ("regular"|"required"), module, subCategory, direction, name, activity, level, award, note, score, awardedAt, source }] }`
  - 同步（`tenskills sync`）：`TenSkillsSyncResult { syncedAt, totalScore, baseScore, metCount, regularCount, requiredCount }`
- **刷新与回落**：`tenskills` 默认先联网刷新（`RefreshFirst`）；刷新失败且有旧快照时自动回落旧快照并标 `stale: true` + `syncedAt`（退出码 `0`），**回复必须明确注明「数据来源于 `<syncedAt>` 缓存」**。`tenskills sync` 仅刷新不回落，失败直接报错。
- **总览与筛选口径**：`summary`（总分/基础分/达标数/五级排名/五育各模块进度）与 `warning` 始终反映**全量快照**，不随 `--module` / `--kind` 筛选变化；`regularCount`、`requiredCount` 与 `items` 则是当前筛选条件下的明细统计。`met: false` 时以 `deficit`（尚缺分）和 `warning.missingScores` / `warning.missingRequired` 为准，严禁自行编造置换规则或缺失项目。

### 图书馆公开检索（`library`）
- **接入范围**：仅提供公开实时**馆藏检索**（`library search`）与**书目详情/馆藏复本**（`library detail`），**无需登录、不配置图书馆凭据**，也不提供个人在借、续借、借阅历史或书架读写。
- **数据结构**：
  - 检索（`library search`）：`LibrarySearchResult { keyword, field, availableOnly, branchId, page, totalPages, pageSize, items: [{ refcode, docType, title, callNo, author, publisher, pubYear, isbn, totalCopies, availableCopies }] }`
  - 详情（`library detail <refcode>`）：`LibraryBookDetail { refcode, docType, views, title, author, personalAuthor, publisher, pubYear, isbn, price, physicalDesc, subject, classNo, summary, callNo, ratingVotes, totalCopies, availableCopies, holdings: [{ barcode, callNo, branchName, shelfNo, magazineNo, state, circulation, docType, available }] }`
- **参数口径**：`--field` 取 `title`（正题名，默认）/`any_title`（题名）/`author`（责任者）/`subject`（主题）/`isbn`（标准号）/`call_no`（索书号）/`class_no`（分类号）/`barcode`（条码号）；`--available` 仅看有可借复本的书目；`--branch` 支持馆藏地代码或名称（含唯一部分名称）；`--page` 为正整数页码（默认 `1`）；`--size` 仅支持 `20`/`30`/`50`/`100`/`200`/`500`（默认 `20`）。
- **空结果与可借判定**：检索无命中时返回成功信封（`totalPages: 0`、`items: []`，退出码 `0`）；详情中复本 `available: true` 当且仅当 `state == "可借"` 且 `circulation == "在馆"`。

### 电费（`electricity`）
- **数据结构**：`ElectricityReport { status: { provider, balance, unit, businessType, meterStatus, collectedAt, todayUse, dailyAvg, estimatedDays, roomName }, usage: { yearMonth, monthUse, dataUntil, days: [{ date, use }] } | null }`
- **体系分流（`status.provider`）**：
  - **`wanxiao`（默认，1–6 栋 / 11 栋）**：返回余额、今日已用（`todayUse`，未结束、不混入 `usage.days[]`）与每日用量（`usage`）。电表数据非实时（约 1 天延迟），**回复必须明确注明「数据截至 `<collectedAt 或 dataUntil>`」**。`dailyAvg` 或 `estimatedDays` 为 `null` 时表示数据不足，严禁虚构可用天数。
  - **`qydkcz`（7–10 栋）**：仅返回剩余电量、`meterStatus` 与本次查询时间（无 1 天延迟），`todayUse` / `dailyAvg` / `estimatedDays` 与 `usage` 均为 `null`。**回复须写「查询于 `<collectedAt>`」而非「数据截至」**，且不要声称有每日用量或预计可用天数。`qydkcz` 下传 `--month` 或调用 `electricity today` 返回 `1001`（退出码 `1`）。
- **严禁臆测**：主请求任一失败即报错，严禁复用旧值冒充本次结果。
- **单位与排序**：`balance` 单位为度；`wanxiao` 的 `days[]` 按日期升序。

## 3. 错误决策与恢复矩阵

| 退出码 | `error.code` | 场景分类 | Agent 应对动作 |
|---|---|---|---|
| `0` | - | 成功 | 解析 `data`；若含 `stale: true` 须附带缓存时间说明。 |
| `1` | `1001` | 业务失败 | 上游业务错误或不支持的操作（如 `qydkcz` 下传 `--month` / 调用 `electricity today`），读取 `error.message` 如实向用户说明。 |
| `1` | `5001` | 未绑定房间 | 提示用户需先在学校智慧宿管 H5 页面绑定房间。 |
| `2` | `2001` | 参数错误 | 检查日期/周次/星期/大节/学期/模块/类别格式修正后重试（禁止原样重试）。 |
| `3` | `3001` | 凭据缺失 | 引导用户执行 `kemaolife config init` 录入凭据。 |
| `3` | `3002` | 会话过期且无快照 | 提示用户重新登录或执行 `timetable sync` / `grades sync` / `tenskills sync`。 |
| `3` | `3003` | 快照或元数据缺失/损坏 | 引导执行 `timetable sync` / `grades sync` / `tenskills sync` 或 `classroom meta --refresh`。 |
| `4` | `4001` | 网络不可达 | 课表/成绩/十项全能通常已回落旧快照；空教室与电费如实告知网络失败，不伪造数据。 |
| `4` | `4002` | 上游接口异常 | 如实告知上游可能改版，不要推测或建议修改协议。 |
| `4` | `4003` | 账号密码错误 | 提示密码错误，引导重新执行 `kemaolife config init`。 |

## 4. 隐私安全与回复风格（硬性）

1. **隐私禁入回复与日志**：严禁在回复、思考或日志中输出学号、密码、宿舍房间全名（`roomName` / `electricityRoom`）、Cookie、Token、教务内部 ID（`xs0101id` / `cj0708id` / `jx0404id`）及十项全能学生 GUID、姓名、专业、班级、指导教师工号姓名，也不得把个人成绩单、绩点记录或十项全能明细写入日志或长期文件。若用户在对话中发送密码，提示其通过 `kemaolife config init` 或 `kemaolife config set electricity-account` 交互录入，严禁拼入命令行参数。只查本人数据，不代查他人。
2. **高效回复风格（零冗余）**：
   - 禁止未经请求的客套、寒暄与结束语（如「好的，为您查询到...」、「祝您生活愉快」）。
   - 直接输出核心结果：
     - **课表**：列出上课时间、课程名、教室、节次；若无课直接说明「今日无课」。
     - **成绩**：先报官方全学期汇总（GPA、总学分、门数、`statsAt`）或当前筛选小计，再列课程名、成绩、学分、绩点、考试性质；遇到 `evalRequired: true` 注明「需先评教」。
     - **空教室**：先说明查询范围（校区/楼栋/时段）与空闲数量（`freeCount / totalCount`），再列空闲教室名、座位数与类型；无空闲直接说明「该时段暂无空闲教室」。
     - **十项全能**：先报总分、基础分、达标数与五级排名，列出五育各模块分值与达标/缺分状态，有预警时点明缺分模块与未修必修，再按需列出筛选后的明细；若为 `stale: true` 须注明缓存同步时间。
     - **图书馆**：检索列出匹配书名、责任者、索书号、`availableCopies / totalCopies` 与 `refcode`（空结果直接说明「未找到相关图书」）；详情列出书目信息与分馆复本馆藏地、索书号、架位及可借状态。
     - **电费**：`wanxiao` 列出剩余度数与「数据截至」时间（若有预估天数一并列出）；`qydkcz` 列出剩余度数与「查询于」时间（无每日用量与预估天数）。
