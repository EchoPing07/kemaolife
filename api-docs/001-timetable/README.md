# 课表接口（教务系统）

> **状态**：已验证（2026-12，实测补全多教师网格页协议）
> **更新**：2026-12-03
> **适用**：广东科贸职业学院教务系统（jsxsd）
> **实现参考**：[架构设计](../../docs/architecture.md)、`internal/core/timetable/protocol.go`

本文描述如何从教务系统拿到课表数据并在本地计算。**1 次 CAS 登录 + 2 个数据请求**（若存在多教师课程，按需追加 1 次网格页请求补全任课教师）产出快照；`Query` 本身是纯函数（0 请求）。CLI 每次课表查询会先刷新快照（含 1 次可选的会话探活），刷新失败才回落旧快照；Android 查询纯读缓存，刷新是独立动作（见 [docs/contract.md §4](../../docs/contract.md#4-刷新与降级cli)）。

---

## 1. 链路（实测）

| 步骤 | 动作 | 产出 |
|---|---|---|
| ⓪ | `GET https://aic.gdkm.edu.cn/cas_server/logout`（不带凭据） | 销毁 CAS SSO 会话，并清空本地全部 Cookie；失败忽略 |
| ① | `GET https://aic.gdkm.edu.cn/cas_server/login?service=<见下>` | 登录页 HTML（ASP.NET WebForms 隐藏域） |
| ② | `POST` 同一 URL（带隐藏域 + 账号密码） | 302 → `http://jw.gdkm.edu.cn/jsxsd/?ticket=...` |
| ③ | 跟随 302 → `/jsxsd/` | 302 → `/jsxsd/;bzb_jsxsd=...` 再 302 → 主页 |
| ④ | `GET /jsxsd/framework/mainV_index_loadkb.htmlx?zc=1` | 第 1 周 7 个日期（`MM-DD`）+ 6 个大节时间 |
| ⑤ | `POST /jsxsd/xskb/xskb_list.do?viweType=1&needData=1` | 课表 JSON（`{"code":0,"data":[...]}`） |
| ⑤b | `GET /jsxsd/xskb/xskb_list.do?viweType=0`（按需） | 整学期网格 HTML；仅当 ⑤ 中存在多教师课程时拉取，按课节回填真实任课教师；失败静默降级 |
| ⑥ | 本地计算 | `week = floor((目标日 − 第 1 周周一) / 7) + 1`，按「星期 + 周次」过滤 |

**两个主机，不是同一个**：

| 主机 | 作用 |
|---|---|
| `aic.gdkm.edu.cn` | 统一身份认证（CAS）。登录页、`POST /cas_server/login` |
| `jw.gdkm.edu.cn` | 教务 jsxsd。所有课表数据接口 |

> `service` 参数必须是 **`http://jw.gdkm.edu.cn/jsxsd/`**：
> 用 `https` 或指向 `aic` 主机会被 CAS 直接跳到 `/cas_server/error?host=...`。

> ⚠️ **登录前必须先登出 CAS SSO 会话**（实测 2026-11）：
> CAS 侧的会话 Cookie 是 `CAS_SessionId`，它同样会被存进快照。带着它请求 `/cas_server/login`
> **不会返回登录表单**，而是直接 `302` 跳转到 `http://jw.gdkm.edu.cn/jsxsd/?ticket=...` —— 即
> **不校验账号密码就发一个 ticket**。两个后果：
>
> 1. 严格校验「必须拿到登录表单」的实现会误报 `4002`，把 CAS 的正常行为当成上游改版；
> 2. 更危险：换账号时拿**旧账号的 SSO 会话**换票，写出别人的课表。
>
> 因此 `Login` 的第一步是 `GET /cas_server/logout`（不需要凭据）把 SSO 会话销毁，随后**清空本地全部会话 Cookie**（包括旧 `CAS_SessionId` 与失效的 `bzb_jsxsd` / `SERVERID_jsxsd`），再取登录页。
> 若只删 `CAS_SessionId` 而保留旧的 `bzb_jsxsd` / `SERVERID_jsxsd`，换票请求 `/jsxsd/?ticket=...` 会携带旧 Cookie 导致教务拒发新会话，且本地存在旧 Cookie 会误判为登录成功，最终卡死在 `3002`。
> 登出失败（404 / 网络错）**不阻断**登录，由后续「是否拿到登录表单」给出结论。
> 登出后同一请求即可拿到 14 KB 量级的登录表单（含三组隐藏域）。

**会话 Cookie 有两个，缺一不可**：`bzb_jsxsd`（业务会话）、`SERVERID_jsxsd`（后端粘性）。
只有前者时，后续所有请求都会被回退成登录页（HTTP 200，约 179 字节）。

> ⚠️ **会话失效返回 200 + JS 跳转桩页，不是登录页 HTML**（实测 2026-11）：
> 失效后请求任何 `jw` 页面都会得到 168~188 字节的
> `<script languge='javascript'>window.location.href='https://aic.../cas_server/?service=...'</script>`，
> 里面**既没有** `signupInputUserName`、也**没有**「统一身份认证」、也**没有** `__VIEWSTATE`。
> 只看登录页标记会把这种响应误判成「会话仍有效」，进而跳过重登 —— 而重登只在 `3002` 时触发，
> 结果是会话过期后**永久无法自愈**（只能改凭据触发一次清快照）。
> 判据必须是「拿到了真实教务内容」：排除跳转桩页后，页面含 `qz-weeklyTable` / `jsxsd` / `xsMainV`
> 等标记，或体量达到整页级别（锚点页约 50 KB、主页约 100 KB）。
> 跳转桩页的 `service` 参数里恰好也含 `jsxsd` / `xsMainV` 字样，所以**不能**直接用它判活。
> 实现见 `internal/core/timetable/client.go` 的 `looksLoggedOut` / `looksLikeJsxsdPage`。

> ⚠️ 中间跳 `GET /jsxsd/` 的 `Location` 把 Cookie 拼在**路径参数**里：
> `/jsxsd/;<Cookie 名>=<会话值>`。标准 `Set-Cookie` 头里也有一份，但若 HTTP 客户端
> 自动跟随重定向，中间那一跳的头会被丢弃 —— 必须**手动跟随**并逐跳吸收 Cookie，
> 同时把 `;name=value` 路径参数也当 Cookie 解析。文档与代码注释不复述真实会话值。

---

## 2. 前置条件

- 学号 + 教务密码。密码**明文提交、无验证码**，不得写入仓库或日志。
- 客户端须**禁用 IPv6**：`aic` 与 `jw` 的 DNS 都返回 AAAA 记录，但服务器没有 IPv6 监听，走 v6 只能等连接超时（约 10s）再回退，每次请求都白等。
- **User-Agent 必须设置**（实测缺失会被拦）。
- 登录前须先登出 CAS SSO 会话（见 §1 的 ⚠️），否则拿不到登录表单。
- 当前 CLI / Android 的 `Deps.HTTP` 是教务与电费共用的单一 `HTTPDoer`，强制 IPv4 的 `tcp4` 会同时作用于两者；Portal 探测 / 认证使用独立平台适配器，不在此客户端内。
- 会话 Cookie 可复用；快照内含 Cookie，视同凭据。

---

### 2.1 三个会话 Cookie 的分工

| Cookie | 所属 | 作用 | 失效表现 |
|---|---|---|---|
| `bzb_jsxsd` | jsxsd | 业务会话 | `jw` 页面回 188 字节 JS 跳转桩页 |
| `SERVERID_jsxsd` | jsxsd | 后端粘性 | 同上（缺一个就失配） |
| `CAS_SessionId` | CAS | SSO 会话 | `aic` 的 `login` 给登录表单；**有效时反而直接发 ticket** |

三者都会进快照。**CAS 会话可能比 jsxsd 活得久**（反之亦然），所以「重新登录」必须先登出 CAS 再清空本地全部三类 Cookie，避免旧 `CAS_SessionId` 跳过表单或旧 `bzb_jsxsd` / `SERVERID_jsxsd` 干扰换票。

---

## 3. 构造与方法

```go
client := timetable.NewClient(httpDoer, clock, casBase, jsbBase) // 后两个留空即用实测默认

err := client.Login(ctx, user, pass)   // 失败返回 4003
alive, err := client.IsAlive(ctx)      // 探测 Cookie 是否仍有效
snap, err := client.Sync(ctx)          // 2 个数据请求
day := timetable.Query(snap, date)     // 纯函数，0 请求
```

| 方法 | 输入 | 输出 |
|---|---|---|
| `Login(ctx, user, pass)` | 学号、密码 | 成功返回 nil；失败区分凭据错误（4003）与网络错误（4001） |
| `IsAlive(ctx)` | — | `bool`；会话失效也返回 200，判据是响应内容 |
| `Sync(ctx)` | — | `*Snapshot` |
| `Query(snap, date)` | 快照、`Date` | `DaySchedule` |
| `QueryRange(snap, from, to)` | 快照、起止日期 | `[]DaySchedule`（含首含尾） |
| `QueryWeek(snap, n)` | 快照、周次 | 7 天 `[]DaySchedule` |

---

## 4. 数据结构

### 4.1 `Snapshot`

| 字段 | 类型 | 说明 |
|---|---|---|
| `Version` | `int` | 快照格式版本，当前 `3`；不匹配即丢弃重拉 |
| `SyncedAt` | `time.Time` | 同步时间 |
| `Week1Monday` | `Date` | 第 1 周周一（日期锚点） |
| `Week1Dates` | `[]Date` | 第 1 周 7 个日期 |
| `SlotTimes` | `[]string` | 6 个大节时间，如 `08:30~10:00` |
| `LastWeek` | `int` | 由课程推断的学期最后一周 |
| `Lessons` | `[]Lesson` | 展开后的课节（一条课程可能展开成多条） |
| `Cookies` | `map[string]string` | 会话 Cookie，**敏感** |

### 4.2 `Lesson`

| 字段 | 类型 | 说明 |
|---|---|---|
| `Name` | `string` | 课程名 |
| `Periods` | `string` | **小节**节次，如 `1-2`、`7-8`、`11-12` |
| `Weekday` | `int` | 周一 = 1 … 周日 = 7 |
| `Weeks` | `[]int` | 上课周次（升序） |
| `Teacher` | `string` | 该 `Lesson` 对应时段的实际任课教师（多教师分周/分时段授课时由网格页补全，不再沿用整门课合并名单） |
| `Location` | `string` | 该 `Lesson` 对应时段的真实上课地点；一个课节只写一个地点 |
| `WeeksText` | `string` | 该 `Lesson` 对应时段的周次文本，如 `1-16周`、`2-4,7-8,10-19周` |

### 4.3 `DaySchedule`

| 字段 | 类型 | 说明 |
|---|---|---|
| `Date` | `Date` | `YYYY-MM-DD` |
| `Week` | `int` | 周次，从 1 起 |
| `Weekday` | `int` | 周一 = 1 … 周日 = 7 |
| `WeekdayCn` | `string` | 一 / 二 / … / 日 |
| `InSemester` | `bool` | 是否在本学期范围 |
| `Entries` | `[]Entry` | 当天课节，空数组表示没课 |

`Entry` 字段：`Name`、`Periods`、`Time`、`Teacher`、`Location`、`WeeksText`。

---

## 5. 协议字段（实测）

### 5.1 CAS 登录表单

ASP.NET WebForms，三组隐藏域必须原样回传：

| 字段 | 说明 |
|---|---|
| `__VIEWSTATE` | 从登录页 HTML 提取 |
| `__VIEWSTATEGENERATOR` | 同上 |
| `__EVENTVALIDATION` | 同上 |
| `signupInputUserName` | 学号 |
| `signupInputPassword` | 密码（明文） |
| `btn_login` | 常量 `登录` |

请求头需带 `Content-Type: application/x-www-form-urlencoded`、`Referer`（登录页 URL）、常规 `User-Agent`。

**成败判定**：不看状态码（凭据错误时也可能 200），看是否拿到两个会话 Cookie。

### 5.2 周锚点页 `mainV_index_loadkb.htmlx?zc=1`

教务只渲染表格，日期是 **`MM-DD`**（如 `08-31`），**没有年份**。

- 表格第一列的标签是「第一大节 … 第六大节」，共 **6 个大节**；
- 时间以 `HH:MM-HH:MM` 形式出现在表中。

年份推断：用当前年份与上一年各试一次，取能拼出「连续 7 天且首日为周一」的那组。

### 5.3 课表 JSON `xskb_list.do`（POST）

表单字段（固定）：

```
viweType=1&needData=1&baseUrl=/jsxsd&sfykb=2
&xsflMapListJsonStr=理论学时,实践学时,&pageNum=1&pageSize=300
```

响应：

```json
{"msg":"","code":0,"count":14,"data":[ ... ]}
```

`code != 0` 为业务失败。`data[]` 是课程行。

### 5.4 课程行字段

| 字段 | 含义 |
|---|---|
| `kc_mc` | 课程名 |
| `sktime` | 上课安排，见下 |
| `jg0101mc` | 教师；**课程级合并字段**，一门课由多位教师分周或分时段授课时用逗号拼接（如 `<教师A>,<教师B>`），不与 `sktime` 分段对应 |
| `skddmc` | 地点；非空片段数通常与 `sktime` 的非空片段数相等，按下标一一对应。实测同一地点会在多个时段重复出现，片段本身可能带首尾空白 |
| `skxqmc` | 校区 |
| `kch` | 课程号 |
| `kt_mc` | 教学班 |

### 5.5 `sktime` 语法

**星期 + 节次 + 周次压在一个字段里**，多条用 `;` 分隔：

```
周三第1、2节{2,4,7-10}全周
周二第5-8节{19}全周
周四第5、6节{9}全周
周三第3、4节{19}全周;周四第5、6节{9}全周
```

| 片段 | 含义 |
|---|---|
| `周三` | 星期（周一 … 周日） |
| `第1、2节` / `第5-8节` | **小节**节次，取值 1..12 |
| `{2,4,7-10}` | 周次集合，逗号分隔，支持区间 |
| `全周` / `单周` / `双周` | 单双周标记 |

> ⚠️ **地点按时段配对**：`sktime` 与 `skddmc` 都按 `;` 切成非空片段，第 `i` 个地点属于第 `i` 个上课时段。实测全部课程行的两者片段数相等；同一地点可在多个时段重复，不能做跨时段去重。片段数无法可靠配对时按响应格式异常处理，不猜地点、不静默丢课。
>
> ⚠️ **小节 vs 大节**：教务只有 6 个大节，但 `sktime` 用的是**小节号 1..12**。
> 换算：`大节序号 = ceil(小节号 / 2)`，即
> `1-2 → 第1大节, 3-4 → 第2, 5-6 → 第3, 7-8 → 第4, 9-10 → 第5, 11-12 → 第6`。
> 直接拿小节号当大节下标，会让第 7 节以后的课拿不到时间。

> ⚠️ **教师按网格页补全（`viweType=0`）**：`viweType=1` 列表接口把整门课的任课教师合并在 `jg0101mc`（逗号分隔），无法区分不同周次或不同时段的实际授课教师。当课程行中出现多教师时，按需请求 `GET /jsxsd/xskb/xskb_list.do?viweType=0`（「个人课表信息」整学期网格 HTML）：
> - 6 大节 × 7 天表格单元格均标记 `name="kbDataTd"`，跨大节课程通过 `rowspan` 占位，按 HTML 行列占位推算星期 `1..7`；
> - 每条课节由 `<div class="qz-hasCourse-title">`（课程名）与 `<span class="qz-hasCourse-detailitem qz-hasCourse-abbrinfo">`（形如 `老师:<教师>;时间:<周次>周[<节次>节];地点:<楼栋>(<教室>)`）给出单一时段的真实教师；
> - 按 `(课程名, 星期, 节次, 周次)` 回填 `Lesson.Teacher`（若同一 `sktime` 片段内不同周次由不同教师授课则自动拆分课节）；网格页请求失败或无法匹配时静默保留原合并教师，不阻断同步。
> - 网格页的地点会附加教学楼前缀，因此仍以 `viweType=1` 的 `skddmc` 为地点主源。

### 5.6 大节时间

教务不下发「大节时间表」字段，只在表格里渲染。实测值：

| 大节 | 时间 |
|---|---|
| 第 1 大节 | `08:30~10:00` |
| 第 2 大节 | `10:20~11:50` |
| 第 3 大节 | `14:00~15:20` |
| 第 4 大节 | `15:30~16:50` |
| 第 5 大节 | `18:30~19:50` |
| 第 6 大节 | `20:00~21:20` |

若学校调整作息，需要更新 `internal/core/timetable/protocol.go` 的 `SlotTimes`。

---

## 6. 示例代码（Go）

### 6.1 登录并同步

```go
package main

import (
	"context"
	"log"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/timetable"
	"github.com/EchoPing07/kemaolife/internal/platform"
)

func main() {
	ctx, cancel := context.WithTimeout(context.Background(), 90*time.Second)
	defer cancel()

	// casBase / jsbBase 传空即用实测默认值（aic + jw）。
	client := timetable.NewClient(
		platform.NewHTTPDoer(60*time.Second), // 强制 IPv4 + 超时
		platform.RealClock{},
		"", "",
	)

	if err := client.Login(ctx, "<学号>", "<密码>"); err != nil {
		log.Fatalf("登录失败: %v", err)
	}

	snap, err := client.Sync(ctx) // 2 个数据请求
	if err != nil {
		log.Fatalf("同步失败: %v", err)
	}
	log.Printf("快照已生成：第 1 周周一 %s，最后一周 %d，课节 %d 条",
		snap.Week1Monday, snap.LastWeek, len(snap.Lessons))
}
```

### 6.2 查询单日（`Query` 纯函数，0 请求）

```go
day := timetable.Query(snap, model.NewDate(time.Now()))
log.Printf("第 %d 周 星期%s", day.Week, day.WeekdayCn)
for _, e := range day.Entries {
	log.Printf("第%s节 %s | %s | %s | %s", e.Periods, e.Time, e.Name, e.Location, e.Teacher)
}
if len(day.Entries) == 0 {
	log.Println("当天没课")
}
if !day.InSemester {
	log.Println("该日期不在本学期范围")
}
```

### 6.3 查询指定周

```go
week := timetable.QueryWeek(snap, 10) // 7 天
for _, d := range week {
	for _, e := range d.Entries {
		log.Printf("%s 星期%s 第%s节 %s", d.Date, d.WeekdayCn, e.Periods, e.Name)
	}
}
```

### 6.4 复用快照（离线）

```go
snap, err := timetable.LoadSnapshot(store) // 从 KVStore 读并校验 Version
if err != nil {
	return err // 3003：快照缺失，提示用户执行 sync
}

// 无网络也可查询。
day := timetable.Query(snap, model.Date{Year: 2026, Month: 11, Day: 5})
```

### 6.5 会话失效后重登

```go
alive, _ := client.IsAlive(ctx)
if !alive {
	if err := client.Login(ctx, "<学号>", "<密码>"); err != nil {
		return err
	}
}
```

---

## 7. 必须记住的七条

1. **两个主机 + 先登出并清本地 Cookie** —— CAS 在 `aic`，教务在 `jw`；`service` 必须是 `http://jw.gdkm.edu.cn/jsxsd/`（http，不是 https）；**登录前先 `GET /cas_server/logout` 再清空本地全部 Cookie**，否则旧 `CAS_SessionId` 会跳过登录表单、旧 `bzb_jsxsd` / `SERVERID_jsxsd` 会导致换票失败卡死 `3002`。
2. **两个 Cookie** —— `bzb_jsxsd` + `SERVERID_jsxsd`，缺一不可。
3. **手动跟随重定向** —— 中间跳把 Cookie 塞在 `Location` 的路径参数里（`/jsxsd/;bzb_jsxsd=...`）；自动跟随会丢掉它。
4. **小节 ≠ 大节** —— `sktime` 用 1..12 小节号，教务只有 6 个大节，要 `ceil(n/2)` 换算。
5. **地点与教师 ≠ 整门课汇总** —— `skddmc` 的非空片段与 `sktime` 的非空时段按下标配对，重复地点必须保留到各自课节；`jg0101mc` 是整门课合并名单，含多位教师时须按需用 `viweType=0` 网格页按课节回填真实教师。
6. **会话失效也返回 200** —— 并且失效形状是「JS 跳转桩页（168~188 字节）」，**不含**登录页标记；判据要看「是否拿到真实教务内容」，不能只看状态码，也不能只找登录页标记。
7. **强制 IPv4 + 设 UA** —— 两台服务器都没监听 v6；缺 UA 会被拦。共用 `HTTPDoer` 时该客户端发出的电费请求也走 `tcp4`。

---

## 8. 待验证

| 项 | 说明 |
|---|---|
| 学期切换判定 | 用 `Week1Monday` + `SyncedAt` 双重判断；校历变更时的容忍度需实测 |
| 作息时间表 | `SlotTimes` 目前是实测常量，学校调整作息需同步 |
| 校外可达性 | 教务网关是否必须校园网，需实测（影响 Android 刷新时机，不影响离线查询） |
| 会话探活 | 复用快照 Cookie 时先发 1 次 `IsAlive` 判断会话是否有效；有效可省掉完整 CAS 登录 |
| 其他校区 | 本文覆盖清远校区；其他校区若主机不同需另行实测 |

---

## 9. 变更记录

| 日期 | 内容 |
|---|---|
| 2026-11-05 | 重写为实测协议：CAS 在 aic、jsxsd 在 jw，`service` 必须指向 jw；两个会话 Cookie；手动跟随重定向并解析 `;name=value` 路径参数；课表改 `xskb_list.do` POST；`sktime` 语法与小节/大节换算；锚点页只有 `MM-DD`；补 6 个大节实测时间 |
| 2026-11-14 | 协议实测确认 `sktime` / `skddmc` 的非空片段按下标一一对应；`Lesson.Location` 改为该课节的单一真实地点，`WeeksText` 改为该课节所属时段；片段数无法配对时按 `4002` 处理。快照 `Version` 升为 `2`，旧快照直接丢弃重拉。验证只记录片段数与结构，不保留响应正文、Cookie 或凭据 |
| 2026-11-16 | 补记会话失效的实测形状：`jw` 在会话失效时返回 HTTP 200 + 168~188 字节 JS 跳转桩页，**不含** `signupInputUserName` / 「统一身份认证」/ `__VIEWSTATE`；因此判据改为「是否拿到真实教务内容」（排除桩页 + 内容标记或整页体量）。只记录字节数与标记存在性，不保留响应正文与会话值 |
| 2026-12-03 | 协议实测确认 `viweType=1` 的 `jg0101mc` 为整门课合并教师（逗号拼接），分周/分时段由不同教师授课时无法直接区分；新增按需拉取 `GET /jsxsd/xskb/xskb_list.do?viweType=0` 网格页回填每课节真实教师，失败静默降级。快照 `Version` 升为 `3`，旧快照直接丢弃重拉。文档不保留真实教师、课程或会话内容 |
