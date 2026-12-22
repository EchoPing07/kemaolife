# 电费接口（qydkcz / 7-10 栋）

> **状态**：已验证（实测免微信 CAS + `my_client_ticket` 全链路查询）
> **更新**：2026-12-22
> **适用**：清远校区 7–10 栋宿舍电费系统（`qydkcz.gdkm.edu.cn`，前置网关 `Server: rump` / `webvpn.gdkm.edu.cn`）
> **对比说明**：1–6 栋与 11 栋宿舍使用完美校园 `SWAEServlet` 体系，见 [002-electricity](../002-electricity/README.md)；两套系统域名、协议与鉴权完全独立。

查询清远校区 7–10 栋宿舍的**剩余电量与累计用量**。

---

## 1. 概述

| 项 | 值 |
|---|---|
| 业务主机 | `http://qydkcz.gdkm.edu.cn`（**仅 HTTP 80**，HTTPS 443 直接断连；不可用 `qydkcz.gdkmxy.cn`） |
| 前置网关 | `Server: rump`（`webvpn.gdkm.edu.cn`），拦截未携带有效 `my_client_ticket` 的请求并 `302` 到登录页 |
| 统一认证 | 学校 ASP.NET WebForms CAS（经 WebVPN 代理，表单字段与 [001-timetable](../001-timetable/README.md) 相同） |
| 查询端点 | `POST /kddz/electricmeterpost/electricMeterQuery`（前端实际拼接出 `//kddz/...`，单斜杠 `/` 与双斜杠 `//` 均实测可用） |
| Content-Type | `application/x-www-form-urlencoded` |
| 鉴权最小集 | **仅网关 Cookie `my_client_ticket`**（`Domain=gdkm.edu.cn`）。后端 `kddz` 本身**无业务鉴权** |
| 微信 OAuth | **可完全跳过**（不需要 `JSESSIONID`、`openId`、`wechatUserId`、微信 `User-Agent`、`Origin`、`Referer`） |
| 数据格式 | 单层 JSON（`{"msg":"操作成功","code":0,"data":{...}}`） |
| 编码 | UTF-8 |

> 浏览器/微信内正常入口是 `http://qydkcz.gdkm.edu.cn/kddz/wechat/accredit/electricmeter`，完整页面流程会多走一串微信 OAuth2（`snsapi_userinfo`）用于换取 `openId` 和绑定列表；程序化查询仅需 **CAS → `loginFromCas` → `electricMeterQuery`** 三步。

---

## 2. 链路与最小鉴权

### 2.1 完整页面链路（抓包实测）

| 步骤 | 请求 | 产出 |
|---|---|---|
| ① | `GET http://qydkcz.gdkm.edu.cn/rump_frontend/login/?next=...` | 初始 `my_client_ticket` + 530B JS 跳转页（`id="url"` 的 `href` 指向 WebVPN 代理的 CAS 登录页） |
| ② | `GET <上述 CAS 登录 URL>`（携 `my_client_ticket`） | CAS 登录页 HTML（含 `__VIEWSTATE` 等隐藏域与 `signupInputUserName`） |
| ③ | `POST <form action>`（隐藏域 + 学号 + 密码） | `302` → `https://webvpn.gdkm.edu.cn/rump_frontend/loginFromCas/?ticket=<CAS票据>` |
| ④ | `GET <loginFromCas URL>` | 更新已认证的 **`my_client_ticket`**（`Domain=gdkm.edu.cn; HttpOnly; Path=/`）并 `302` 回业务站 |
| ⑤ | `GET /kddz/wechat/accredit/electricmeter` → 微信 OAuth → `/kddz/wechat/getInfo` → `/electricmeter/?openId=<...>` | `JSESSIONID` + `openId`（**可跳过**） |
| ⑥ | `POST /kddz/electricmeterpost/index` / `getBindList` | `wechatId` 与已绑定电表信息（**可跳过**） |
| ⑦ | `POST /kddz/electricmeterpost/electricMeterQuery` | 剩余电量与累计用量 JSON |

### 2.2 最短可执行链路（免微信）

仅执行 **① → ② → ③ → ④（停在 `loginFromCas/`，不再跟随跳转微信）→ ⑦**。

> 从 ④ 返回 `302` 开始即已取得认证后的 `my_client_ticket`；不要继续跟随跳转，避免触发 `wechat/accredit` 和 `open.weixin.qq.com`。

### 2.3 最小鉴权实测矩阵

| Cookie / 参数组合 | HTTP 状态 | 结果 |
|---|---|---|
| **仅 `my_client_ticket` + 仅 `electricUserUid=<房间号>`** | **`200`** | `code=0`，正常返回 `shengyu` / `leiji`（最小可行组合） |
| 仅 `my_client_ticket` + `wechatUserId=0` + `electricUserUid` | `200` | `code=0`，不校验 `wechatUserId` |
| 仅 `my_client_ticket` + `wechatUserId=<值>` + `electricUserUid` | `200` | `code=0` |
| 仅 `JSESSIONID` + `wechatUserId=<值>` + `electricUserUid`（无 `my_client_ticket`） | **`302`** | 被 `rump` 拦截回 `/rump_frontend/login/` |
| 无 Cookie + 仅 `electricUserUid` | **`302`** | 被 `rump` 拦截回 `/rump_frontend/login/` |

结论：
- **外层网关（`rump`）**：强校验 `my_client_ticket`。
- **后端服务（`kddz`）**：不校验 `JSESSIONID`、`wechatUserId`、`openId`、微信 UA、`Origin`、`Referer`。

---

## 3. 快速验证

已持有有效 `my_client_ticket` 时：

```bash
curl -sS -X POST 'http://qydkcz.gdkm.edu.cn/kddz/electricmeterpost/electricMeterQuery' \
  -H 'Content-Type: application/x-www-form-urlencoded' \
  -H 'Cookie: my_client_ticket=<my_client_ticket>' \
  --data-urlencode 'electricUserUid=<房间号>'
```

返回：

```json
{
  "msg": "操作成功",
  "code": 0,
  "data": {
    "querycode": "1",
    "shengyu": "<剩余电量>",
    "zhuangtai": null,
    "leiji": "<累计用量>",
    "querymsg": "三回路特殊状态查询成功"
  }
}
```

未携带有效 `my_client_ticket` 时，`Server: rump` 返回 `302`：

```http
HTTP/1.1 302 Moved Temporarily
Server: rump
Set-Cookie: my_client_ticket=<新ticket>; Domain=gdkm.edu.cn; HttpOnly; Path=/
Location: /rump_frontend/login/?next=http%3A%2F%2Fqydkcz.gdkm.edu.cn%2Fkddz%2Felectricmeterpost%2FelectricMeterQuery
```

---

## 4. 请求约定

### 4.1 查询接口

- 方法与路径：`POST http://qydkcz.gdkm.edu.cn/kddz/electricmeterpost/electricMeterQuery`
- 请求头：
  - `Content-Type: application/x-www-form-urlencoded`
  - `Cookie: my_client_ticket=<my_client_ticket>`
- 表单字段：

| 字段 | 必填 | 说明 |
|---|---|---|
| `electricUserUid` | 是 | 宿舍电表编号 / 房间号（格式形如 `<楼栋>-<房间>`） |
| `wechatUserId` | 否 | 微信侧用户 ID，实测可省略或传 `0` |

### 4.2 其他已知端点（供排查，查询路径无需调用）

| 端点 | 方法 | 表单参数 | 作用 | 备注 |
|---|---|---|---|---|
| `/kddz/wechat/accredit/electricmeter` | `GET` | — | 入口，种 `JSESSIONID` 并 `302` 跳转微信 OAuth2 | `scope=snsapi_userinfo`，`state=electricmeter` |
| `/kddz/wechat/getInfo` | `GET` | Query: `code`, `state` | 微信回调换用户信息，再 `302` 到 `/electricmeter/?openId=<...>` | — |
| `/kddz/electricmeterpost/index` | `POST` | `openId` | 获取微信用户信息（含 `wechatId`） | 响应含微信 `AccessToken` / `RefreshToken`，敏感 |
| `/kddz/electricmeterpost/getBindList` | `POST` | `wechatUserId` | 获取已绑定电表列表（含 `electricUserInfo` 与 `wechatUser`） | 响应含微信 `AccessToken` / `RefreshToken` 及电表元信息，敏感 |
| `/kddz/electricmeterpost/getcompany` | `POST` | — | 获取单位与最低充值金额配置（`minMoney`、`eleMinMoney`、`waterMinMoney`） | — |
| `/kddz/wechat/getWxCodeConfig` | `POST` | `url` | 获取微信 JS-SDK 签名配置 | — |

---

## 5. 响应结构与字段字典

### 5.1 `electricMeterQuery` 响应

```json
{
  "msg": "操作成功",
  "code": 0,
  "data": {
    "querycode": "1",
    "shengyu": "<剩余电量>",
    "zhuangtai": null,
    "leiji": "<累计用量>",
    "querymsg": "三回路特殊状态查询成功"
  }
}
```

| 字段 | 类型 | 含义 |
|---|---|---|
| `code` | int | `0` = 业务成功 |
| `msg` | string | 外层状态文案（如 `"操作成功"`）；错误时不要原样透出未脱敏文案 |
| `data.querycode` | string | 电表查询状态码（实测成功为 `"1"`） |
| `data.querymsg` | string | 电表查询状态说明（实测 `"三回路特殊状态查询成功"`） |
| `data.shengyu` | string | **剩余电量**（字符串小数，单位：度） |
| `data.leiji` | string | **累计用电量**（字符串小数，单位：度） |
| `data.zhuangtai` | `*string` / null | 电表状态（实测可为 `null`） |

### 5.2 `index` 响应字段（排查用，脱敏）

含 `wechatId`、`wechatUserOpenid`、`wechatUserNickname`、`wechatUserCity`、`wechatUserProvince`、`wechatUserSex`、`wechatUserHeadimgurl`、`wechatUserAccessToken`、`wechatUserRefreshToken`、`wechatUserAccessTokenDate`。

> 注意：该接口与 `getBindList` 会直接下发微信 `AccessToken` 与 `RefreshToken`，属高敏凭据，**严禁落盘进仓库或日志**。

### 5.3 `getBindList` 的 `data[].electricUserInfo` 字段（排查用）

含 `electricmeterId`、`electricmeterUid`、`electricmeterUname`、`electricmeterPhone`、`electricmeterEpid`、`electricmeterAddress`、`electricmeterXnum`、`electricmeterComnum`、`electricmeterBlv`、`electricmeterPrice`、`electricmeterPiece`、`electricmeterIp`；均为电表/宿舍元信息，不入仓、不写日志。

### 5.4 `getcompany` 响应字段

含 `companyName`、`compayPhone`（上游拼写如此）、`minMoney`、`eleMinMoney`、`waterMinMoney`。

---

## 6. 网关与协议陷阱

1. **`Content-Encoding:` 空值导致 Go `unexpected EOF`**：
   `Server: rump` 在返回 WebVPN 代理的 CAS 登录页（`Content-Length: 15100`）时携带空的 `Content-Encoding: ` 头；Go 默认自动附加 `Accept-Encoding: gzip` 并尝试解压时会出现 `unexpected EOF`。必须在 `http.Transport` 上设置 `DisableCompression: true`（或显式发送 `Accept-Encoding: identity`）。
2. **不要硬编码 WebVPN 的 Base64 路径**：
   `GET /rump_frontend/login/` 返回的 HTML 含 `<a href="https://webvpn.gdkm.edu.cn:443/webvpn/.../cas_server/login?service=..." id="url">`，应动态提取 `id="url"` 的 `href`，避免上游变更代理路径导致失效。
3. **无 Cookie 直接请求 WebVPN 登录页会 `301` 死循环**：
   必须先访问 `http://qydkcz.gdkm.edu.cn/rump_frontend/login/`（或 `webvpn` 登录页）拿到初始 `my_client_ticket`，并在后续 `GET` CAS 登录页时携带同一 CookieJar。
4. **必须禁用第 3 步之后的自动重定向**：
   提交 CAS 表单后只跟随 1 跳到达 `https://webvpn.gdkm.edu.cn/rump_frontend/loginFromCas/?ticket=<...>` 即可完成 `my_client_ticket` 认证；继续跟随会跳到 `wechat/accredit` 和 `open.weixin.qq.com`。
5. **Cookie 作用域跨子域**：
   `my_client_ticket` 的 `Domain=gdkm.edu.cn; HttpOnly; Path=/`，同时覆盖 `webvpn.gdkm.edu.cn` 与 `qydkcz.gdkm.edu.cn`。
6. **必须用 HTTP 80 与 `gdkm.edu.cn` 域名**：
   `qydkcz.gdkmxy.cn`（网关未绑定）与 `https://qydkcz.gdkm.edu.cn`（443 未开放）均直接返回 `Empty reply`。
7. **HTTP/1.1 与双栈建议**：
   `http.Transport` 建议关闭 HTTP/2（`ForceAttemptHTTP2: false`、`TLSNextProto` 置空）。校园网 IPv4 对 `183.63.189.238` 出口回环不通，若存在可用 IPv6，`AAAA`（`240e:6b0:700::30`）可绕开故障，因此**不要像教务 `aic`/`jw` 那样一刀切强制 `tcp4`**。
8. **双斜杠路径兼容**：
   抓包中前端发起的是 `POST //kddz/electricmeterpost/electricMeterQuery`，后端同时接受单斜杠 `/kddz/electricmeterpost/electricMeterQuery`，代码应使用标准单斜杠。
9. **`webvpn.gdkm.edu.cn:443` 漏发中间证书**：
   实测 `webvpn.gdkm.edu.cn:443` TLS 握手仅返回叶子证书 `*.gdkm.edu.cn`，未附带中间证书（如 `GeoTrust G2 TLS CN RSA4096 SHA256 2022 CA1`）。Windows 平台会按 AIA 自动补链，但 Go `crypto/x509`（Android / Linux）不做 AIA 补链，直接报 `x509: certificate signed by unknown authority`。客户端应通过 `VerifyConnection` 接管校验，在仍锚定系统根证书池的前提下补充中间证书（内置已知中间证书 + 仅限白名单域名的在线 AIA 补链兜底），绝不可跳过证书校验。

---

## 7. 会话失效判定

- `POST /kddz/electricmeterpost/electricMeterQuery` 若使用**禁重定向客户端**，遇到 `302`（或 `301`）且 `Location` 含 `/rump_frontend/login/`，即判定为 `my_client_ticket` 缺失或已失效（对应错误域 `3002`）。
- 遇到 `HTTP 200` 但响应体不是 JSON（如登录跳转 HTML），同样按会话失效处理，不得按解析成功放行。
- 提交 CAS 登录表单后若响应体仍含 `signupInputUserName`，判定为账号或密码错误（或页面变更）。

---

## 8. 参考实现（Go）

纯标准库骨架（凭据与房间号由调用方注入，严禁硬编码；本示例不包含错误处理以外的日志打印）：

```go
package kddz

import (
	"context"
	"crypto/tls"
	"encoding/json"
	"fmt"
	"html"
	"io"
	"net"
	"net/http"
	"net/http/cookiejar"
	"net/url"
	"regexp"
	"strings"
	"time"
)

const (
	rumpLoginURL = "http://qydkcz.gdkm.edu.cn/rump_frontend/login/?next=http%3A%2F%2Fqydkcz.gdkm.edu.cn%2F"
	queryURL     = "http://qydkcz.gdkm.edu.cn/kddz/electricmeterpost/electricMeterQuery"
)

var (
	reJumpHref = regexp.MustCompile(`(?is)<a[^>]+href="([^"]+)"[^>]*id="url"|<a[^>]+id="url"[^>]*href="([^"]+)"`)
	reFormAct  = regexp.MustCompile(`(?is)<form[^>]+action="([^"]*)"`)
	reInputTag = regexp.MustCompile(`(?is)<input\b[^>]*>`)
	reAttrName = regexp.MustCompile(`(?is)\bname="([^"]*)"`)
	reAttrVal  = regexp.MustCompile(`(?is)\bvalue="([^"]*)"`)
	reAttrType = regexp.MustCompile(`(?is)\btype="([^"]*)"`)
)

type MeterResult struct {
	QueryCode string
	QueryMsg  string
	ShengYu   string
	LeiJi     string
}

func Query(ctx context.Context, user, pass, meterUID string) (*MeterResult, error) {
	jar, _ := cookiejar.New(nil)
	dialer := &net.Dialer{Timeout: 8 * time.Second}
	tr := &http.Transport{
		DialContext: func(ctx context.Context, _, addr string) (net.Conn, error) {
			return dialer.DialContext(ctx, "tcp", addr)
		},
		ForceAttemptHTTP2:  false,
		TLSNextProto:       map[string]func(string, *tls.Conn) http.RoundTripper{},
		DisableKeepAlives:  true,
		DisableCompression: true, // rump 返回空 Content-Encoding 头，避免 Go 报 unexpected EOF
	}

	// 禁自动重定向：用于第 1/3/4 步精确控制跳转与判活
	noRedir := &http.Client{
		Jar:       jar,
		Transport: tr,
		Timeout:   15 * time.Second,
		CheckRedirect: func(*http.Request, []*http.Request) error {
			return http.ErrUseLastResponse
		},
	}
	follow := &http.Client{
		Jar:       jar,
		Transport: tr,
		Timeout:   15 * time.Second,
	}

	// 1. 取初始 my_client_ticket 与 CAS 跳转链接
	_, body, err := doGet(ctx, noRedir, rumpLoginURL)
	if err != nil {
		return nil, err
	}
	casURL := extractJumpURL(body)
	if casURL == "" {
		return nil, fmt.Errorf("未提取到 CAS 跳转链接")
	}

	// 2. 取 CAS 登录表单
	casResp, casHTML, err := doGet(ctx, follow, casURL)
	if err != nil {
		return nil, err
	}
	if !strings.Contains(casHTML, "signupInputUserName") {
		return nil, fmt.Errorf("未拿到 CAS 登录表单")
	}

	// 3. 提交 CAS 登录，只跟随 1 跳到 rump_frontend/loginFromCas/
	action := extractFormAction(casHTML, casResp.Request.URL)
	form := extractFormFields(casHTML)
	form.Set("signupInputUserName", user)
	form.Set("signupInputPassword", pass)
	if form.Get("btn_login") == "" {
		form.Set("btn_login", "登录")
	}

	loginReq, err := http.NewRequestWithContext(ctx, http.MethodPost, action, strings.NewReader(form.Encode()))
	if err != nil {
		return nil, err
	}
	loginReq.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	loginReq.Header.Set("Referer", casResp.Request.URL.String())

	loginResp, err := noRedir.Do(loginReq)
	if err != nil {
		return nil, err
	}
	loginBody, _ := io.ReadAll(loginResp.Body)
	loginResp.Body.Close()

	if loginResp.StatusCode == http.StatusFound || loginResp.StatusCode == http.StatusMovedPermanently {
		next, err := loginResp.Request.URL.Parse(loginResp.Header.Get("Location"))
		if err != nil {
			return nil, err
		}
		if _, _, err := doGet(ctx, noRedir, next.String()); err != nil {
			return nil, err
		}
	} else if strings.Contains(string(loginBody), "signupInputUserName") {
		return nil, fmt.Errorf("CAS 登录失败")
	}

	// 4. 仅携 my_client_ticket + electricUserUid 查询电费
	qForm := url.Values{"electricUserUid": {meterUID}}
	qReq, err := http.NewRequestWithContext(ctx, http.MethodPost, queryURL, strings.NewReader(qForm.Encode()))
	if err != nil {
		return nil, err
	}
	qReq.Header.Set("Content-Type", "application/x-www-form-urlencoded")

	qResp, err := noRedir.Do(qReq)
	if err != nil {
		return nil, err
	}
	defer qResp.Body.Close()
	if qResp.StatusCode == http.StatusFound || qResp.StatusCode == http.StatusMovedPermanently {
		return nil, fmt.Errorf("my_client_ticket 已失效")
	}

	var parsed struct {
		Code int `json:"code"`
		Data struct {
			QueryCode string `json:"querycode"`
			QueryMsg  string `json:"querymsg"`
			ShengYu   string `json:"shengyu"`
			LeiJi     string `json:"leiji"`
		} `json:"data"`
	}
	if err := json.NewDecoder(qResp.Body).Decode(&parsed); err != nil {
		return nil, fmt.Errorf("电费 JSON 解析失败: %w", err)
	}
	if parsed.Code != 0 {
		return nil, fmt.Errorf("电费业务失败")
	}
	return &MeterResult{
		QueryCode: parsed.Data.QueryCode,
		QueryMsg:  parsed.Data.QueryMsg,
		ShengYu:   parsed.Data.ShengYu,
		LeiJi:     parsed.Data.LeiJi,
	}, nil
}

func doGet(ctx context.Context, client *http.Client, rawURL string) (*http.Response, string, error) {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, rawURL, nil)
	if err != nil {
		return nil, "", err
	}
	resp, err := client.Do(req)
	if err != nil {
		return nil, "", err
	}
	defer resp.Body.Close()
	b, err := io.ReadAll(resp.Body)
	return resp, string(b), err
}

func extractJumpURL(page string) string {
	m := reJumpHref.FindStringSubmatch(page)
	if m == nil {
		return ""
	}
	raw := m[1]
	if raw == "" {
		raw = m[2]
	}
	return html.UnescapeString(strings.TrimSpace(raw))
}

func extractFormAction(page string, base *url.URL) string {
	m := reFormAct.FindStringSubmatch(page)
	if m == nil || strings.TrimSpace(m[1]) == "" {
		return base.String()
	}
	ref, err := url.Parse(html.UnescapeString(strings.TrimSpace(m[1])))
	if err != nil {
		return base.String()
	}
	return base.ResolveReference(ref).String()
}

func extractFormFields(page string) url.Values {
	v := url.Values{}
	for _, tag := range reInputTag.FindAllString(page, -1) {
		nm := reAttrName.FindStringSubmatch(tag)
		if nm == nil || nm[1] == "" {
			continue
		}
		tp := ""
		if m := reAttrType.FindStringSubmatch(tag); m != nil {
			tp = strings.ToLower(m[1])
		}
		if tp != "hidden" && tp != "submit" {
			continue
		}
		val := ""
		if m := reAttrVal.FindStringSubmatch(tag); m != nil {
			val = html.UnescapeString(m[1])
		}
		v.Set(nm[1], val)
	}
	return v
}
```

---

## 9. 注意事项

1. **后端无业务鉴权（IDOR 风险）**：一旦持有 `my_client_ticket`，修改 `electricUserUid` 即可读取任意房间电表。按 [docs/privacy.md](../../docs/privacy.md)，仅可用于查询**本人**宿舍；严禁批量遍历、代查或封装成对外服务。
2. **敏感数据严禁入仓与入日志**：抓包 HAR 文件含 CAS 明文密码、`my_client_ticket`、`JSESSIONID`、微信 `AccessToken`/`RefreshToken`/`openId`、房间号与电量，排查完应立即删除；错误输出不得原样透出上游文案。
3. **无历史每日用量与采集时刻**：当前已验证的 `electricMeterQuery` 仅返回 `shengyu`（剩余）与 `leiji`（累计），不返回 `dayuselist` 或 `collecdate`；与 [002-electricity](../002-electricity/README.md) 的 DTO 合并与降级口径见 [docs/contract.md §7.3](../../docs/contract.md#73-电费)。
4. **公网 vs 校园网差异**：在校园网 IPv4 下访问 `qydkcz.gdkm.edu.cn` 会因缺少内网 DNS 视图与 NAT 回环而超时，外网 / 手机流量或可用 IPv6（`240e:6b0:700::30`）可正常访问。
5. **与 `002-electricity` 的分工**：1–6 栋与 11 栋走 `xqh5.17wanxiao.com`（`SWAEServlet`），7–10 栋走 `qydkcz.gdkm.edu.cn`（`kddz`）。两套系统的楼栋分流、凭据继承开关与会话存储契约见 [docs/contract.md §2 / §7.3](../../docs/contract.md#73-电费)，严禁混用独立学号与教务密码。
6. **调用频率**：实测单次全链路约 1.95s；未见频控不代表无审计日志，建议复用已认证的 `my_client_ticket`，仅在 `302` 失效时重新登录，并保持与现有电费轮询一致的节流策略（≥ 600s）。
