# 十项全能系统接口（第二课堂 / 五育十项）

> **状态**：已实测验证（2026-12-10）
> **更新**：2026-12-10
> **适用**：广东科贸职业学院「十项全能」学生端（`https://aic.gdkm.edu.cn/SXQN1/`）与融合门户 SSO（`https://aic.gdkm.edu.cn/xsgl/xs/`）
> **接入范围**：**本项目一期仅接入五育达标总览 + 五级排名 + 缺分与未修必修预警 + 五育加扣分/必修项目明细**（`Login/getUserMsg`、`Intergral/GetStuSchoolReportDetail`、`Intergral/GetStuWarningMsg`、`Intergral/GetBxDetail`）；不做 PNG 成图、活动列表与报名、Excel 导出，其余只读接口仅记录协议事实。

本文描述如何从 `aic` 统一身份认证与融合门户完成登录、经 `slogin.aspx` 单点登录进入「十项全能」系统，并调用学生侧只读 JSON 接口。

---

## 1. 门户登录与 SSO 鉴权链路（实测）

`aic.gdkm.edu.cn` 同时承载统一身份认证（`/cas_server/`）、融合门户（`/xsgl/xs/`）与十项全能（`/SXQN1/`）。不要直接从根路径 `https://aic.gdkm.edu.cn/` 开始登录（根路径会跳转到教师登录页静态 HTML）；程序应直接请求 `/cas_server/login`。

| 步骤 | 动作 | 产出 / 关键特征 |
|---|---|---|
| ⓪ | `GET https://aic.gdkm.edu.cn/cas_server/logout` | 销毁旧 `CAS_SessionId`，避免免密复用旧 SSO 会话换票；失败忽略并清空本地会话 |
| ① | `GET https://aic.gdkm.edu.cn/cas_server/login?service=https%3A%2F%2Faic.gdkm.edu.cn%2Fcas_server%2FAicLogin` | 门户登录页 HTML（约 14 KB，含 `signupInputUserName` 与 `__VIEWSTATE`、`__VIEWSTATEGENERATOR`、`__EVENTVALIDATION`） |
| ② | `POST` 同一 URL（带账号、明文密码、`btn_login=登录` 与三组隐藏域） | 成功下发 `CAS_SessionId` 并 `302` → `/cas_server/AicLogin?ticket=<CAS_TICKET>` |
| ③ | 手动跟随 `302`（禁自动重定向） | `/cas_server/AicLogin?ticket=...` → `302 /xsgl/xs/index/index.aspx`（下发 `Set-Cookie: ASP.NET_SessionId`）→ `302 /xsgl/xs/default/Default.aspx` |
| ④ | `GET https://aic.gdkm.edu.cn/xsgl/xs/index/ilogin/slogin.aspx?AppId=8f1ece2297af42e5b793063f35ee5627`（携带 `ASP.NET_SessionId`） | HTTP 200 HTML（约 1.9 KB），内含 `<meta http-equiv="refresh">` 与隐藏域 `txt_A8` |
| ⑤ | 提取并 `GET` 跳转 URL：`https://aic.gdkm.edu.cn/SXQN1/api/login/Page_Load?sid=<学号>&ticket=<TICKET>` | `302` → `../../studentSide/index.html`，响应头下发 `Set-Cookie: .AspNetCore.Session=<AspNetCore_Session>`（`path=/`） |
| ⑥ | 携带 `.AspNetCore.Session` 调用 `/SXQN1/api/...` | 正常返回十项全能 JSON 数据 |

> ⚠️ **`service` 与门户失效特征**：
> - 登录 `aic` 门户时，`service` 必须是 `https://aic.gdkm.edu.cn/cas_server/AicLogin`，指向其他 `aic` 路径会跳到 `/cas_server/error`。
> - 携带失效或过期的 `ASP.NET_SessionId` 请求 `/xsgl/xs/*` 时，服务端返回 **`302 Location: /xsgl/xs/error.aspx`**，但该 302 响应体本身仍附带未填充数据的页面模板（4 KB 以上）。客户端必须禁止自动跟随重定向并显式检查 `Location` 是否包含 `/xsgl/xs/error.aspx`。

> ⚠️ **十项全能会话失效特征（两种形态，必须同时识别）**：
> - `GET /SXQN1/api/Login/getUserMsg` 在未登录/会话失效时仍返回 **HTTP 200**，但业务体为 `{"code":"500","msg":"登陆失败,请校验卡号密码"}`；
> - `GET /SXQN1/api/Intergral/*` 在未登录/会话失效时返回 **HTTP 401**，业务体为 `{"code":"1001","msg":"登录超时！"}`。

> ⚠️ **路径拼写注意**：后端控制器路径拼写为 **`Intergral`**（多了一个 `r`），并非 `Integral`，请求时必须严格按 `Intergral` 拼写。

### 1.1 会话 Cookie 分工

| Cookie 名 | 所属路径 / 范围 | 作用 | 失效表现 |
|---|---|---|---|
| `CAS_SessionId` | `aic.gdkm.edu.cn` | CAS 统一认证 SSO 会话 | 有效时请求 `/cas_server/login` 直接 `302` 发 ticket |
| `ASP.NET_SessionId` | `aic.gdkm.edu.cn`（`/xsgl/xs/`） | 融合门户业务会话 | `/xsgl/xs/...` 返回 `302 Location: /xsgl/xs/error.aspx` |
| `.AspNetCore.Session` | `aic.gdkm.edu.cn`（`/SXQN1/`） | 十项全能业务会话（存于 `sxqn/session`） | `getUserMsg` 返回 `200 code="500"` 或 `Intergral/*` 返回 `401 code="1001"` |

---

## 2. 只读接口一览（实测）

基地址：`https://aic.gdkm.edu.cn/SXQN1/api/`，全部为 `GET` 请求，需携带 Cookie `.AspNetCore.Session`。

| 模块 | 接口路径 | 必填/常用查询参数 | 本项目接入状态 |
|---|---|---|---|
| 当前用户 | `Login/getUserMsg` | 无 | **已接入**（校验会话有效性并获取本人 `cardNum`） |
| 成绩单详情 | `Intergral/GetStuSchoolReportDetail` | `stuCard=<学号>` | **已接入**（五育总分/基础分/达标线、五级排名与加扣分明细 `sxqnDetails`） |
| 预警提示语 | `Intergral/GetStuWarningMsg` | `stuCard=<学号>` | **已接入**（同班达标进度、尚缺积分模块、尚未修读的必修项目） |
| 必修项目明细 | `Intergral/GetBxDetail` | `page`, `limit`；可选 `type`, `search` | **已接入**（分页查询必修项目修读与得分明细） |
| 五育十项明细 | `Intergral/GetStuDetail` | `page`, `limit`；可选 `status`, `type`, `search` | 未接入（仅记录协议事实） |
| 六维积分排名 | `Intergral/GetStuScoreScore` | `page`, `limit` | 未接入（仅记录协议事实） |
| 积分动态 | `Public/GetIntegralDynamics` | 无 | 未接入（仅记录协议事实） |
| 自画像总览 / 五维分 | `Intergral/portraitViewing` / `GetZHXData` | `page`, `limit` / `stuCard` | 未接入（仅记录协议事实） |
| 成长轨迹数据 | `Intergral/GetCZGJData` | `stuCard=<学号>` | 未接入（仅记录协议事实） |
| 成绩单概要 / 预警表 / 专项明细 | `Intergral/secondClassroom` / `warning` / `GetDetail` | 分页 / `stuCard` | 未接入（仅记录协议事实） |
| 成图 PNG | `Public/CreateZHX` / `CreateCZGJ` / `CreateNWSJ` | `stuCard` | 未接入（仅记录协议事实） |
| 活动与报名 | `Activity/getActivity` / `getPreRegistration` / `GetParticipatingActivities` | 无 / 分页 | 未接入（仅记录协议事实） |
| Excel 导出 | `Intergral/exportStuDetail` / `exportBxDetail` | 同列表参数 | 未接入（仅记录协议事实） |

---

## 3. 核心接入接口详述与脱敏样例

### 3.1 `Login/getUserMsg`（获取当前登录本人学号）

```bash
curl -4 -s 'https://aic.gdkm.edu.cn/SXQN1/api/Login/getUserMsg' \
  -H 'User-Agent: Mozilla/5.0' \
  -H 'Cookie: .AspNetCore.Session=<AspNetCore_Session>'
```

响应（已脱敏）：

```json
{
  "code": "200",
  "msg": "请求成功",
  "data": {
    "id": "<学生GUID>",
    "cardNum": "<学号>",
    "userName": "<姓名>",
    "departmentName": "<学院名称>"
  }
}
```

> **安全边界**：`id`（学生 GUID）、`cardNum`（学号）、`userName`（姓名）严禁进入 DTO、本地快照、展示镜像或日志；`cardNum` 只在同步请求链路内用于向本机已登录会话传递本人 `stuCard`，严禁把 `stuCard` 暴露为 CLI 或门面参数（防止 IDOR 代查，见 [隐私与合规](../../docs/privacy.md)）。

### 3.2 `Intergral/GetStuSchoolReportDetail`（第二课堂成绩单详情）

```bash
curl -4 -s 'https://aic.gdkm.edu.cn/SXQN1/api/Intergral/GetStuSchoolReportDetail?stuCard=<学号>' \
  -H 'User-Agent: Mozilla/5.0' \
  -H 'Cookie: .AspNetCore.Session=<AspNetCore_Session>'
```

响应节选（已脱敏，示例值均为占位符）：

```json
{
  "code": 200,
  "msg": "查询学生第二课堂成绩单",
  "data": {
    "stuCard": "<学号>",
    "stuName": "<姓名>",
    "className": "<班级名称>",
    "baseScore": "<基础分>",
    "totalScore": "<总分>",
    "classSort": "<班级排名/人数>",
    "majorSort": "<专业排名/人数>",
    "collegeSort": "<学院排名/人数>",
    "njSort": "<年级排名/人数>",
    "schoolSort": "<全校排名/人数>",
    "dy": {
      "bonus": "<加分>",
      "deduction": "<扣分>",
      "total": "<模块总分>",
      "scoreLine": 32,
      "warning": "已满足置换学分 / 距离学分置换要求还差<N>积分",
      "sxqnDetails": [
        {
          "type": "德育",
          "boOrde": "加分",
          "name": "<积分明细条目>",
          "activity": "<活动名称>",
          "note": "<活动或比赛说明>",
          "score": "<分值>"
        }
      ]
    },
    "zy": { "bonus": "<加分>", "deduction": "<扣分>", "total": "<模块总分>", "scoreLine": 32, "warning": "<达标提示>", "sxqnDetails": [] },
    "ty": { "bonus": "<加分>", "deduction": "<扣分>", "total": "<模块总分>", "scoreLine": 32, "warning": "<达标提示>", "sxqnDetails": [] },
    "my": { "bonus": "<加分>", "deduction": "<扣分>", "total": "<模块总分>", "scoreLine": 32, "warning": "<达标提示>", "sxqnDetails": [] },
    "ly": { "bonus": "<加分>", "deduction": "<扣分>", "total": "<模块总分>", "scoreLine": 32, "warning": "<达标提示>", "sxqnDetails": [] }
  }
}
```

### 3.3 `Intergral/GetStuWarningMsg`（学分置换缺分与必修未修提醒）

```bash
curl -4 -s 'https://aic.gdkm.edu.cn/SXQN1/api/Intergral/GetStuWarningMsg?stuCard=<学号>' \
  -H 'User-Agent: Mozilla/5.0' \
  -H 'Cookie: .AspNetCore.Session=<AspNetCore_Session>'
```

响应（已脱敏，示例值均为占位符）：

```json
{
  "code": 200,
  "data": {
    "msg": "同学，你好。截止<b><YYYY-MM-DD></b>，同班级已完成<b><人数></b>人（<b><百分比>%</b>），你现在是<年级阶段>。<br/>尚未完成的积分：<缺分模块与差值HTML>。<br/>尚未修读的必修项目：<未修必修项目列表HTML>。"
  },
  "msg": "<同 data.msg>"
}
```

> ⚠️ **`stuCard` 不可传占位值 `_`**：实测传 `_` 会返回 **HTTP 500**；必须传入当前登录用户 `getUserMsg` 返回的本人 `cardNum`。上游 `data.msg` 含 `<b>`、`<br/>` 等 HTML 标签，落入 DTO 或展示前**必须剥离清洗 HTML 标签并做脱敏处理**。

### 3.4 `Intergral/GetBxDetail`（必修项目明细）

```bash
curl -4 -s 'https://aic.gdkm.edu.cn/SXQN1/api/Intergral/GetBxDetail?page=1&limit=100&type=&search=' \
  -H 'User-Agent: Mozilla/5.0' \
  -H 'Cookie: .AspNetCore.Session=<AspNetCore_Session>'
```

响应（已脱敏，示例值均为占位符）：

```json
{
  "code": "200",
  "msg": "查询到 <条数> 条数据",
  "count": 0,
  "data": [
    {
      "id": "<明细记录GUID>",
      "学号": "<学号>",
      "姓名": "<姓名>",
      "学生关键字": "<学生GUID>",
      "年级": "<年级>",
      "院系名称": "<学院名称>",
      "专业名称": "<专业名称>",
      "行政班名称": "<班级名称>",
      "类型": "德育",
      "五育十项": "<十项子项目>",
      "活动或比赛": "<活动或比赛名称>",
      "明细": "<必修明细条目>",
      "级别": "<级别>",
      "获奖奖项": "<奖项名称>",
      "分值": 0,
      "获奖时间": "<YYYY-MM-DD HH:MM:SS>",
      "数据来源": "<数据来源>",
      "状态": null
    }
  ]
}
```

> 翻页规则：按 `page=1, 2, ...` 与 `limit=100` 拉取，直到已拉取条数达到 `count` 或当页返回为空数组（并设页数上限防止异常死循环）。其中 `id`、`学号`、`姓名`、`学生关键字`、`年级`、`院系名称`、`专业名称`、`行政班名称` 等个人/身份字段在解析后直接丢弃，不进入 DTO 与快照。

---

## 4. 响应字段字典与踩坑点

### 4.1 五育模块与十项名称映射

| 五育模块 (`type`/`类型`) | 成绩单键名 | 对应「十项」子项目 |
|---|---|---|
| `德育` | `dy` | 一场洗礼、一次奉献 |
| `智育` | `zy` | 一门技能、一本好书 |
| `体育` | `ty` | 一项运动、一次挑战 |
| `美育` | `my` | 一份体验、一处发现 |
| `劳育` | `ly` | 一次实践、一番历练 |

### 4.2 踩坑点汇总

1. **`code` 字段类型不统一（字符串 `"200"` vs 数字 `200`）**：
   `getUserMsg`、`GetBxDetail` 返回 `"code": "200"`（字符串）；而 `GetStuSchoolReportDetail`、`GetStuWarningMsg` 返回 `"code": 200`（整数）。Go 反序列化必须使用自定义 `flexCode` 兼容字符串与数字。
2. **中英混用与数值类型混杂**：`GetBxDetail` `data[]` 使用中文 JSON 键名（如 `"类型"`、`"分值"`、`"五育十项"`）；`GetStuSchoolReportDetail` 中 `baseScore`、`totalScore`、`bonus`、`deduction`、`total`、`score` 等字段可能出现数值或字符串形式，解析时需同时兼容字符串与浮点数。
3. **日期时间格式差异**：`GetBxDetail.获奖时间` 常见 `"YYYY-MM-DD HH:MM:SS"` 格式，部分历史接口也可能出现美式 `"MM/DD/YYYY HH:MM:SS"` 或 ISO8601 格式，解析时建议兼容常见格式并在无法解析时保留清洗后的原字符串或置空。
4. **强制 IPv4 与 CAS 先登出**：`aic.gdkm.edu.cn` DNS 返回 AAAA 记录但未监听 IPv6，必须强制 `"tcp4"`；每次完整重新登录前须先 `GET /cas_server/logout` 清除旧 `CAS_SessionId`。
5. **个人隐私与防代查**：返回体中含学生 GUID、学号、姓名、专业、班级及老师工号/姓名，严禁写入 DTO、快照、展示镜像与日志；上游错误 `msg` 须脱敏后才能进入 `error.message`。

---

## 5. 示例代码（Go）

仅使用 Go 标准库，强制 IPv4（`tcp4`），通过环境变量 `GDKM_USER` / `GDKM_PASS` 读取凭据，完成 CAS → `aic` 门户 → `slogin` SSO 跳转，并调用一期接入的 4 个接口：

```go
package main

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"html"
	"io"
	"log"
	"net"
	"net/http"
	"net/http/cookiejar"
	"net/url"
	"os"
	"regexp"
	"strings"
	"time"
)

const (
	casBase    = "https://aic.gdkm.edu.cn"
	aicService = "https://aic.gdkm.edu.cn/cas_server/AicLogin"
	sxqnAppURL = "https://aic.gdkm.edu.cn/xsgl/xs/index/ilogin/slogin.aspx?AppId=8f1ece2297af42e5b793063f35ee5627"
	userAgent  = "Mozilla/5.0"
)

var (
	reViewState = regexp.MustCompile(`id="__VIEWSTATE"\s+value="([^"]*)"`)
	reVSGen     = regexp.MustCompile(`id="__VIEWSTATEGENERATOR"\s+value="([^"]*)"`)
	reEventVal  = regexp.MustCompile(`id="__EVENTVALIDATION"\s+value="([^"]*)"`)
	reMetaURL   = regexp.MustCompile(`(?i)<meta[^>]+http-equiv\s*=\s*['"]?refresh['"]?[^>]+content\s*=\s*['"][^'"]*URL=['"]?([^'">\s]+)`)
	reHTMLTag   = regexp.MustCompile(`<[^>]+>`)
)

// flexCode 兼容上游返回 "200" 或 200 的情况。
type flexCode string

func (c *flexCode) UnmarshalJSON(b []byte) error {
	b = bytes.TrimSpace(b)
	if len(b) >= 2 && b[0] == '"' && b[len(b)-1] == '"' {
		var s string
		if err := json.Unmarshal(b, &s); err != nil {
			return err
		}
		*c = flexCode(s)
		return nil
	}
	*c = flexCode(string(b))
	return nil
}

func newIPv4Client() *http.Client {
	jar, _ := cookiejar.New(nil)
	dialer := &net.Dialer{Timeout: 15 * time.Second}
	tr := &http.Transport{
		DialContext: func(ctx context.Context, _, addr string) (net.Conn, error) {
			return dialer.DialContext(ctx, "tcp4", addr)
		},
	}
	return &http.Client{
		Transport: tr,
		Jar:       jar,
		Timeout:   30 * time.Second,
		CheckRedirect: func(_ *http.Request, _ []*http.Request) error {
			return http.ErrUseLastResponse
		},
	}
}

func doFollow(ctx context.Context, client *http.Client, method, startURL, bodyStr, referer string) (string, int, []byte, error) {
	curr, curMethod, curBody, curRef := startURL, method, bodyStr, referer
	for hop := 0; hop < 12; hop++ {
		var r io.Reader
		if curBody != "" {
			r = strings.NewReader(curBody)
		}
		req, err := http.NewRequestWithContext(ctx, curMethod, curr, r)
		if err != nil {
			return "", 0, nil, err
		}
		req.Header.Set("User-Agent", userAgent)
		if curBody != "" {
			req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
		}
		if curRef != "" {
			req.Header.Set("Referer", curRef)
		}
		resp, err := client.Do(req)
		if err != nil {
			return "", 0, nil, err
		}
		raw, readErr := io.ReadAll(io.LimitReader(resp.Body, 4<<20))
		resp.Body.Close()
		if readErr != nil {
			return "", 0, nil, readErr
		}
		if resp.StatusCode >= 300 && resp.StatusCode < 400 {
			loc := resp.Header.Get("Location")
			if loc == "" {
				return curr, resp.StatusCode, raw, nil
			}
			if strings.Contains(loc, "/xsgl/xs/error.aspx") {
				return curr, resp.StatusCode, nil, fmt.Errorf("门户会话失效")
			}
			base, _ := url.Parse(curr)
			ref, err := url.Parse(loc)
			if err != nil {
				return "", 0, nil, err
			}
			curr = base.ResolveReference(ref).String()
			curMethod, curBody, curRef = http.MethodGet, "", ""
			continue
		}
		return curr, resp.StatusCode, raw, nil
	}
	return "", 0, nil, fmt.Errorf("重定向过多")
}

func matchOne(re *regexp.Regexp, s string) string {
	if m := re.FindStringSubmatch(s); len(m) > 1 {
		return m[1]
	}
	return ""
}

func loginSXQN(ctx context.Context, client *http.Client, user, pass string) error {
	_, _, _, _ = doFollow(ctx, client, http.MethodGet, casBase+"/cas_server/logout", "", "")

	loginURL := casBase + "/cas_server/login?service=" + url.QueryEscape(aicService)
	_, _, loginBytes, err := doFollow(ctx, client, http.MethodGet, loginURL, "", "")
	if err != nil {
		return err
	}
	loginHTML := string(loginBytes)
	if !strings.Contains(loginHTML, "signupInputUserName") {
		return fmt.Errorf("未获取到 CAS 登录表单")
	}
	form := url.Values{
		"__VIEWSTATE":          {matchOne(reViewState, loginHTML)},
		"__VIEWSTATEGENERATOR": {matchOne(reVSGen, loginHTML)},
		"__EVENTVALIDATION":    {matchOne(reEventVal, loginHTML)},
		"signupInputUserName":  {user},
		"signupInputPassword":  {pass},
		"btn_login":            {"登录"},
	}
	finalURL, status, _, err := doFollow(ctx, client, http.MethodPost, loginURL, form.Encode(), loginURL)
	if err != nil || status != http.StatusOK || !strings.Contains(finalURL, "Default.aspx") {
		return fmt.Errorf("门户登录失败: status=%d err=%v", status, err)
	}

	_, status, sloginBytes, err := doFollow(ctx, client, http.MethodGet, sxqnAppURL, "", finalURL)
	if err != nil || status != http.StatusOK {
		return fmt.Errorf("访问 slogin 失败: status=%d err=%v", status, err)
	}
	m := reMetaURL.FindStringSubmatch(string(sloginBytes))
	if len(m) < 2 {
		return fmt.Errorf("未从 slogin 页面提取到十项全能跳转地址")
	}
	pageLoadURL := html.UnescapeString(m[1])
	landedURL, status, _, err := doFollow(ctx, client, http.MethodGet, pageLoadURL, "", sxqnAppURL)
	if err != nil || status != http.StatusOK || !strings.Contains(landedURL, "/SXQN1/") {
		return fmt.Errorf("十项全能 SSO 兑换失败: status=%d err=%v", status, err)
	}
	return nil
}

func getJSON(ctx context.Context, client *http.Client, apiURL string, dst any) error {
	_, status, raw, err := doFollow(ctx, client, http.MethodGet, apiURL, "", "")
	if err != nil {
		return err
	}
	if status == http.StatusUnauthorized {
		return fmt.Errorf("十项全能会话超时 (HTTP 401)")
	}
	if status != http.StatusOK {
		return fmt.Errorf("接口返回 HTTP %d", status)
	}
	return json.Unmarshal(raw, dst)
}

func stripHTML(s string) string {
	s = strings.ReplaceAll(s, "<br/>", "\n")
	s = strings.ReplaceAll(s, "<br>", "\n")
	return strings.TrimSpace(html.UnescapeString(reHTMLTag.ReplaceAllString(s, "")))
}

func main() {
	user, pass := os.Getenv("GDKM_USER"), os.Getenv("GDKM_PASS")
	if user == "" || pass == "" {
		log.Fatal("请设置环境变量 GDKM_USER 和 GDKM_PASS")
	}
	ctx, cancel := context.WithTimeout(context.Background(), 60*time.Second)
	defer cancel()

	client := newIPv4Client()
	if err := loginSXQN(ctx, client, user, pass); err != nil {
		log.Fatal(err)
	}

	var userResp struct {
		Code flexCode `json:"code"`
		Data struct {
			CardNum string `json:"cardNum"`
		} `json:"data"`
	}
	if err := getJSON(ctx, client, casBase+"/SXQN1/api/Login/getUserMsg", &userResp); err != nil {
		log.Fatal(err)
	}
	if userResp.Code != "200" || userResp.Data.CardNum == "" {
		log.Fatalf("getUserMsg 会话校验失败: code=%s", userResp.Code)
	}

	type modSummary struct {
		Total     float64 `json:"total"`
		ScoreLine float64 `json:"scoreLine"`
		Warning   string  `json:"warning"`
	}
	var reportResp struct {
		Code flexCode `json:"code"`
		Data struct {
			BaseScore  float64    `json:"baseScore"`
			TotalScore float64    `json:"totalScore"`
			Dy         modSummary `json:"dy"`
			Zy         modSummary `json:"zy"`
			Ty         modSummary `json:"ty"`
			My         modSummary `json:"my"`
			Ly         modSummary `json:"ly"`
		} `json:"data"`
	}
	reportURL := casBase + "/SXQN1/api/Intergral/GetStuSchoolReportDetail?stuCard=" + url.QueryEscape(userResp.Data.CardNum)
	if err := getJSON(ctx, client, reportURL, &reportResp); err != nil {
		log.Fatal(err)
	}
	d := reportResp.Data
	fmt.Printf("第二课堂总分: %.2f（基础分 %.2f）\n", d.TotalScore, d.BaseScore)
	fmt.Printf("五育进度(线 %.0f): 德育 %.1f | 智育 %.1f | 体育 %.1f | 美育 %.1f | 劳育 %.1f\n",
		d.Dy.ScoreLine, d.Dy.Total, d.Zy.Total, d.Ty.Total, d.My.Total, d.Ly.Total)

	var warnResp struct {
		Code flexCode `json:"code"`
		Data struct {
			Msg string `json:"msg"`
		} `json:"data"`
	}
	warnURL := casBase + "/SXQN1/api/Intergral/GetStuWarningMsg?stuCard=" + url.QueryEscape(userResp.Data.CardNum)
	if err := getJSON(ctx, client, warnURL, &warnResp); err != nil {
		log.Fatal(err)
	}
	fmt.Printf("预警摘要: %s\n", stripHTML(warnResp.Data.Msg))

	var bxResp struct {
		Code  flexCode         `json:"code"`
		Count int              `json:"count"`
		Data  []map[string]any `json:"data"`
	}
	if err := getJSON(ctx, client, casBase+"/SXQN1/api/Intergral/GetBxDetail?page=1&limit=100", &bxResp); err != nil {
		log.Fatal(err)
	}
	fmt.Printf("必修项目明细总条数: %d（本页返回 %d 条）\n", bxResp.Count, len(bxResp.Data))
}
```
