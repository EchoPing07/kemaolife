---
name: kemaolife
description: 查询广东科贸职业学院课表（今日/某日/周课表）、课程成绩（全学期汇总/学期筛选/不及格/绩点）与宿舍电费（余额/每日用量/月统计）。
---

# kemaolife CLI 指南

供 agent 调用的单二进制工具。支持**课表查询**、**课程成绩查询**与**电费查询**（无校园网功能）。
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
| 电费余额 / 还能用多久 | `kemaolife --json electricity` | 当前余额与近 7 日每日用量 |
| 某月用电统计 | `kemaolife --json electricity --month <YYYY-MM>` | 指定月份累计用量与逐日明细 |
| 首次使用 / 重新录入 | `kemaolife config init` | 交互式录入学号密码（0600 权限） |
| 配置学校代码 | `kemaolife config set customercode <代码>` | 覆盖内置默认值（默认 3126） |
| 检查配置 | `kemaolife --json config show` | 确认凭据与学校代码状态（学号密码恒脱敏） |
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
- **及格判定（`passed`）**：百分制 `>= 60` 与等级制「优秀/良好/中等/及格/合格」为 `true`；「不及格/不合格」「未认定」及未评教为 `false`。`--failed` 筛选会跳过 `evalRequired: true` 的条目。

### 电费（`electricity`）
- **数据结构**：`ElectricityReport { status: { balance, unit, dailyAvg, estimatedDays, collectedAt, roomName }, usage: { yearMonth, monthUse, dataUntil, days: [{ date, use }] } }`
- **延迟标注**：电表数据非实时（约 1 天延迟），**回复必须明确注明「数据截至 `<collectedAt 或 dataUntil>`」**。
- **严禁臆测**：`dailyAvg` 或 `estimatedDays` 为 `null` 时表示数据不足，严禁虚构可用天数；主请求任一失败即报错，严禁复用旧值冒充本次结果。
- **单位与排序**：`balance` 单位为度；`days[]` 按日期升序。

## 3. 错误决策与恢复矩阵

| 退出码 | `error.code` | 场景分类 | Agent 应对动作 |
|---|---|---|---|
| `0` | - | 成功 | 解析 `data`；若含 `stale: true` 须附带缓存时间说明。 |
| `1` | `1001` | 业务失败 | 上游业务错误，读取 `error.message` 如实向用户说明。 |
| `1` | `5001` | 未绑定房间 | 提示用户需先在学校智慧宿管 H5 页面绑定房间。 |
| `2` | `2001` | 参数错误 | 检查日期/周次/学期（`YYYY-YYYY-N`）格式修正后重试（禁止原样重试）。 |
| `3` | `3001` | 凭据缺失 | 引导用户执行 `kemaolife config init` 录入凭据。 |
| `3` | `3002` | 会话过期且无快照 | 提示用户重新登录或执行 `kemaolife --json timetable sync` / `grades sync`。 |
| `3` | `3003` | 快照缺失或损坏 | 引导用户执行 `kemaolife --json timetable sync` 或 `kemaolife --json grades sync`。 |
| `4` | `4001` | 网络不可达 | 课表与成绩通常已回落旧快照；电费如实告知网络失败，不伪造数据。 |
| `4` | `4002` | 上游接口异常 | 如实告知上游可能改版，不要推测或建议修改协议。 |
| `4` | `4003` | 账号密码错误 | 提示密码错误，引导重新执行 `kemaolife config init`。 |

## 4. 隐私安全与回复风格（硬性）

1. **隐私禁入回复与日志**：严禁在回复、思考或日志中输出学号、密码、宿舍房间全名（`roomName`）、Cookie、Token、教务内部 ID（`xs0101id` / `cj0708id` / `jx0404id`），也不得把个人成绩单或绩点记录写入日志或长期文件。若用户在对话中发送密码，提示其通过 `kemaolife config init` 交互录入，严禁拼入命令行参数。只查本人数据，不代查他人。
2. **高效回复风格（零冗余）**：
   - 禁止未经请求的客套、寒暄与结束语（如「好的，为您查询到...」、「祝您生活愉快」）。
   - 直接输出核心结果：
     - **课表**：列出上课时间、课程名、教室、节次；若无课直接说明「今日无课」。
     - **成绩**：先报官方全学期汇总（GPA、总学分、门数、`statsAt`）或当前筛选小计，再列课程名、成绩、学分、绩点、考试性质；遇到 `evalRequired: true` 注明「需先评教」。
     - **电费**：列出剩余度数与数据截至时间；若有预估天数一并列出，否则仅报余额。
