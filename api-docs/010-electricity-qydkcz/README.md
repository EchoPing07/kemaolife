# 电费接口（qydkcz / 7-10 栋）

> **状态**：已验证（CAS `my_client_ticket` + `openId` 换取加密 `wechatId` + `electricMeterQuery` 全链路查询）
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
| 鉴权最小集 | 网关 Cookie `my_client_ticket`（`Domain=gdkm.edu.cn`）+ 表单 `electricUserUid` + 表单 `wechatUserId`（24 字符加密 `wechatId`）。不需要 `JSESSIONID` |
| 微信 OAuth | **无需微信 OAuth 会话**：用户配置提供链接或 `openId`，客户端提取 `openId` 后调 `/kddz/electricmeterpost/index` 换取加密 `wechatUserId` 并缓存；不需要微信会话 / 微信 token 有效，也不需要微信 `User-Agent`、`Origin`、`Referer` |
| 数据格式 | 单层 JSON（`{"msg":"操作成功","code":0,"data":{...}}`） |
| 编码 | UTF-8 |

> 浏览器/微信内正常入口是 `http://qydkcz.gdkm.edu.cn/kddz/wechat/accredit/electricmeter`，完整页面流程会多走一串微信 OAuth2（`snsapi_userinfo`）用于换取 `openId` 和绑定列表；程序化查询跳过微信 OAuth2，链路为 **CAS → `loginFromCas` →（必要时 `index` 用 `openId` 换 `wechatId`）→ `electricMeterQuery`**。

---

## 2. 链路与最小鉴权

### 2.1 完整页面链路（抓包实测）

| 步骤 | 请求 | 产出 |
|---|---|---|
| ① | `GET http://qydkcz.gdkm.edu.cn/rump_frontend/login/?next=...` | 初始 `my_client_ticket` + 530B JS 跳转页（`id="url"` 的 `href` 指向 WebVPN 代理的 CAS 登录页） |
| ② | `GET <上述 CAS 登录 URL>`（携 `my_client_ticket`） | CAS 登录页 HTML（含 `__VIEWSTATE` 等隐藏域与 `signupInputUserName`） |
| ③ | `POST <form action>`（隐藏域 + 学号 + 密码） | `302` → `https://webvpn.gdkm.edu.cn/rump_frontend/loginFromCas/?ticket=<CAS票据>` |
| ④ | `GET <loginFromCas URL>` | 更新已认证的 **`my_client_ticket`**（`Domain=gdkm.edu.cn; HttpOnly; Path=/`）并 `302` 回业务站 |
| ⑤ | `GET /kddz/wechat/accredit/electricmeter` → 微信 OAuth → `/kddz/wechat/getInfo` → `/electricmeter/?openId=<openId>` | `JSESSIONID` 与微信侧 `openId`（程序化查询跳过；`openId` 由用户从微信电费页面链接提供） |
| ⑥ | `POST /kddz/electricmeterpost/index`（表单 `openId=<openId>`） | 换取加密的 `data.wechatId`（仅首次或 `wechatUserId` 失效时需要；`getBindList` 无需调用） |
| ⑦ | `POST /kddz/electricmeterpost/electricMeterQuery` | 剩余电量与累计用量 JSON |

### 2.2 最短可执行链路（免微信 OAuth 会话）

执行 **① → ② → ③ → ④（停在 `loginFromCas/`，不再跟随跳转微信）→ ⑥（首次或缓存的 `wechatUserId` 失效时）→ ⑦**。

- 从 ④ 返回 `302` 开始即已取得认证后的 `my_client_ticket`；不要继续跟随跳转，避免触发 `wechat/accredit` 和 `open.weixin.qq.com`。
- ⑥ 仅携带 CAS 拿到的 `my_client_ticket` 与表单 `openId` 即可换取 `data.wechatId`，无需 `JSESSIONID` 或有效微信 token。若缓存 `electricity/qydkcz_identity` 中已有该 `openId` 对应的有效密文，则跳过 ⑥，仅发 ⑦（1 次请求）。

### 2.3 最小鉴权矩阵

| Cookie / 参数组合 | HTTP 状态 | 结果 |
|---|---|---|
| **`my_client_ticket` + `wechatUserId=<24位加密wechatId>` + `electricUserUid=<楼栋>-<房间>`** | **`200`** | `code=0`，正常返回 `shengyu` / `leiji`（最小可行组合，无需 `JSESSIONID`） |
| 仅 `my_client_ticket` + `electricUserUid`（缺 `wechatUserId`） | `200` | `code=500`，`msg` 为 `"运行时异常:null"` |
| `my_client_ticket` + 非合法密文的 `wechatUserId` + `electricUserUid` | `200` | `code=500`，`msg` 为 AES / Base64 解密异常文案 |
| 仅 `index`（携 `my_client_ticket` + `openId=<openId>`） | `200` | `openId` 有效时 `code=0` 返回 `data.wechatId`；`openId` 无效时 `code=500`，`msg` 为 `"获取用户失败请重新打开!"` |
| 仅 `JSESSIONID` + `wechatUserId` + `electricUserUid`（无 `my_client_ticket`） | **`302`** | 被 `rump` 拦截回 `/rump_frontend/login/` |
| 无 Cookie + `electricUserUid` | **`302`** | 被 `rump` 拦截回 `/rump_frontend/login/` |

结论：
- **外层网关（`rump`）**：强校验 `my_client_ticket`。
- **后端服务（`kddz`）**：不校验 `JSESSIONID`、微信 UA、`Origin`、`Referer` 或微信会话有效性，但 `electricMeterQuery` **强制校验 `wechatUserId` 为服务端可解密的 `wechatId` 密文**。

---

## 3. 快速验证

已持有有效 `my_client_ticket` 时：

```bash
# 如需先用 openId 换取 wechatUserId（24 位加密 wechatId）：
curl -sS -X POST 'http://qydkcz.gdkm.edu.cn/kddz/electricmeterpost/index' \
  -H 'Content-Type: application/x-www-form-urlencoded' \
  -H 'Cookie: my_client_ticket=<my_client_ticket>' \
  --data-urlencode 'openId=<openId>'

curl -sS -X POST 'http://qydkcz.gdkm.edu.cn/kddz/electricmeterpost/electricMeterQuery' \
  -H 'Content-Type: application/x-www-form-urlencoded' \
  -H 'Cookie: my_client_ticket=<my_client_ticket>' \
  --data-urlencode 'electricUserUid=<楼栋>-<房间>' \
  --data-urlencode 'wechatUserId=<wechatUserId>'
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
| `wechatUserId` | 是 | 加密的 `wechatId`（24 字符 Base64，解码为 16 字节 AES 密文），由 §4.2 `index` 接口用 `openId` 换取 |

### 4.2 换取加密 `wechatId` 接口（`index`）

- 方法与路径：`POST http://qydkcz.gdkm.edu.cn/kddz/electricmeterpost/index`
- 请求头：`Content-Type: application/x-www-form-urlencoded`、`Cookie: my_client_ticket=<my_client_ticket>`
- 表单字段：`openId=<openId>`（本人微信电费入口的 `openId`，长期有效不过期；只需 `my_client_ticket`，无需 `JSESSIONID` 或有效微信 token）
- 成功响应：`{"msg":"操作成功","code":0,"data":{"wechatId":"<24字符密文>", ...}}`
  - 客户端**只读取 `data.wechatId`**；`data` 中其余昵称、头像、`wechatUserAccessToken` / `wechatUserRefreshToken` 等字段严禁读取落盘、写日志或透出。
  - `openId` 无效时返回 `HTTP 200` + `code:500`，`msg` 为 `"获取用户失败请重新打开!"`（客户端映射为凭据/配置缺失类错误，提示重新从微信复制链接，不透出原始 `msg`）。

用户配置（`electricityOpenId`）对外输入**只支持两种形态**：

1. **完整链接**：形如 `http://qydkcz.gdkm.edu.cn/electricmeter/pages/meterlist/meterquery?wechatUserOpenid=<openId>&meterId=<楼栋>-<房间>`。query 中 `wechatUserOpenid` 或 `openId` 任一含 `openId` 即可识别；若含非空 `meterId` 参数，保存时**覆盖填入 `electricityRoom`**（以链接房间号为准），无 `meterId` 则保留原房间号。
2. **纯 `openId` 字符串**：去首尾空白后作为 `index` 的 `openId` 参数。

配置输入**不支持直接拿 24 位加密 `wechatUserId` 密文作为配置值**。统一链路为：**客户端在保存入口用 `ParseOpenIDInput` 从输入中提取干净 `openId` 写入 `electricityOpenId`（查询入口再兜底提取一次）→ 用 `openId` 调 `index` 换取加密 `wechatUserId` 并缓存到 `electricity/qydkcz_identity` → `electricMeterQuery` 只使用加密 `wechatUserId` 发起查询**。提取后 `openId` 为空（链接不含 openId 参数或乱码输入）时报 `3001`，提示重新粘贴链接或 OpenID。

### 4.3 其他已知端点（供排查，查询路径无需调用）

| 端点 | 方法 | 表单参数 | 作用 | 备注 |
|---|---|---|---|---|
| `/kddz/wechat/accredit/electricmeter` | `GET` | — | 入口，种 `JSESSIONID` 并 `302` 跳转微信 OAuth2 | `scope=snsapi_userinfo`，`state=electricmeter` |
| `/kddz/wechat/getInfo` | `GET` | Query: `code`, `state` | 微信回调换用户信息，再 `302` 到 `/electricmeter/?openId=<openId>` | — |
| `/kddz/electricmeterpost/index` | `POST` | `openId` | 用 `openId` 换取加密 `wechatId`（见 §4.2） | **换取加密 `wechatId` 使用（仅取 `data.wechatId`）**；其余字段含微信 token，严禁落盘 |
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

`code != 0`（如 `code: 500`）时，`data` 缺失或为 `null`，`msg` 为 `"运行时异常:null"`、AES/Base64 解密异常文案或 `"获取用户失败请重新打开!"` 等运行时文案。`msg` 可能包含个人或内部信息，**绝不原样透出到对外错误消息或日志**（按 [contract.md §8](../../docs/contract.md#8-错误码) 映射为固定脱敏文案）。

### 5.2 `index` 响应字段（排查用，脱敏）

含 `wechatId`、`wechatUserOpenid`、`wechatUserNickname`、`wechatUserCity`、`wechatUserProvince`、`wechatUserSex`、`wechatUserHeadimgurl`、`wechatUserAccessToken`、`wechatUserRefreshToken`、`wechatUserAccessTokenDate`。

> 注意：该接口与 `getBindList` 会直接下发微信 `AccessToken` 与 `RefreshToken`，属高敏凭据，客户端只取 `data.wechatId`，其余字段**严禁读取落盘、写进仓库或日志**。

### 5.3 `getBindList` 的 `data[].electricUserInfo` 字段（排查用）

含 `electricmeterId`、`electricmeterUid`、`electricmeterUname`、`electricmeterPhone`、`electricmeterEpid`、`electricmeterAddress`、`electricmeterXnum`、`electricmeterComnum`、`electricmeterBlv`、`electricmeterPrice`、`electricmeterPiece`、`electricmeterIp`；均为电表/宿舍元信息，不入仓、不写日志。

### 5.4 `getcompany` 响应字段

含 `companyName`、`compayPhone`（上游拼写如此）、`minMoney`、`eleMinMoney`、`waterMinMoney`。

---

## 6. 网关与协议陷阱

1. **CAS 登录页的 `Content-Encoding` 空值与截断 gzip 并存**：
   `Server: rump` 返回 CAS 登录页时，可能携带空的 `Content-Encoding: ` 头，也可能**无视 `Accept-Encoding: identity` 返回 `Content-Encoding: gzip`**；且该 gzip 流在 Z_SYNC_FLUSH 后结束、**缺少 gzip footer**，标准 `gzip.Reader` 在正文完整读出后会返回 `io.ErrUnexpectedEOF`。必须在 `http.Transport` 上设置 `DisableCompression: true`（关闭 Go 自动解压），由客户端检查响应 `Content-Encoding` 含 `gzip` 时自行用 `gzip.Reader` 解压，并**容忍正文已读出后的 `io.ErrUnexpectedEOF`**；空 `Content-Encoding` 直接按原文读取。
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

纯标准库骨架（凭据、`openId` / `wechatUserId` 与房间号由调用方注入，严禁硬编码；本示例只取 `index` 响应的 `data.wechatId`，不记录任何上游敏感文案）：

```go
package kddz

import (
	"bytes"
	"compress/gzip"
	"context"
	"crypto/tls"
	"encoding/base64"
	"encoding/json"
	"errors"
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
	indexURL     = "http://qydkcz.gdkm.edu.cn/kddz/electricmeterpost/index"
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

// Query 中 credential 支持完整链接 / 纯 openId 两种形态（配置字段 electricityOpenId 持久化干净 openId）；cachedWechatID 为已缓存的加密密文（可为空）。
func Query(ctx context.Context, user, pass, meterUID, credential, cachedWechatID string) (*MeterResult, error) {
	jar, _ := cookiejar.New(nil)
	dialer := &net.Dialer{Timeout: 8 * time.Second}
	tr := &http.Transport{
		DialContext: func(ctx context.Context, _, addr string) (net.Conn, error) {
			return dialer.DialContext(ctx, "tcp", addr)
		},
		ForceAttemptHTTP2:  false,
		TLSNextProto:       map[string]func(string, *tls.Conn) http.RoundTripper{},
		DisableKeepAlives:  true,
		DisableCompression: true, // 关闭自动解压：rump 有空 Content-Encoding 与缺 footer 的 gzip 两种形态，由 readBody 自行处理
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

	// 4. 提取干净 openId（链接含 meterId 时以其为准），优先复用有效缓存密文，否则用 openId 调 index 换取
	openID, linkMeterID := parseOpenIDInput(credential)
	if linkMeterID != "" {
		meterUID = linkMeterID
	}
	if meterUID == "" {
		return nil, fmt.Errorf("宿舍房间号缺失，请填写或粘贴带房间号的链接")
	}
	wechatUserID, openID, err := resolveWechatID(ctx, noRedir, openID, cachedWechatID)
	if err != nil {
		return nil, err
	}

	// 5. 查询电费；若业务 code != 0 且有 openId 来源，重换一次 wechatUserId 并重试一次
	parsed, status, err := queryMeter(ctx, noRedir, meterUID, wechatUserID)
	if err != nil {
		return nil, err
	}
	if status == http.StatusOK && parsed.Code != 0 && openID != "" {
		wechatUserID, err = exchangeWechatID(ctx, noRedir, openID)
		if err != nil {
			return nil, err
		}
		parsed, status, err = queryMeter(ctx, noRedir, meterUID, wechatUserID)
		if err != nil {
			return nil, err
		}
	}
	if status == http.StatusFound || status == http.StatusMovedPermanently {
		return nil, fmt.Errorf("my_client_ticket 已失效")
	}
	if parsed.Code != 0 {
		// 不透出上游 msg，由上层映射为固定脱敏文案
		return nil, fmt.Errorf("电费查询失败，请确认宿舍房间号与 OpenID 是否正确")
	}
	return &MeterResult{
		QueryCode: parsed.Data.QueryCode,
		QueryMsg:  parsed.Data.QueryMsg,
		ShengYu:   parsed.Data.ShengYu,
		LeiJi:     parsed.Data.LeiJi,
	}, nil
}

type meterEnvelope struct {
	Code int `json:"code"`
	Data struct {
		QueryCode string `json:"querycode"`
		QueryMsg  string `json:"querymsg"`
		ShengYu   string `json:"shengyu"`
		LeiJi     string `json:"leiji"`
	} `json:"data"`
}

func queryMeter(ctx context.Context, client *http.Client, meterUID, wechatUserID string) (meterEnvelope, int, error) {
	var out meterEnvelope
	qForm := url.Values{
		"electricUserUid": {meterUID},
		"wechatUserId":    {wechatUserID},
	}
	qReq, err := http.NewRequestWithContext(ctx, http.MethodPost, queryURL, strings.NewReader(qForm.Encode()))
	if err != nil {
		return out, 0, err
	}
	qReq.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	qResp, err := client.Do(qReq)
	if err != nil {
		return out, 0, err
	}
	defer qResp.Body.Close()
	if qResp.StatusCode == http.StatusFound || qResp.StatusCode == http.StatusMovedPermanently {
		return out, qResp.StatusCode, nil
	}
	body, err := readBody(qResp)
	if err != nil {
		return out, qResp.StatusCode, err
	}
	if err := json.Unmarshal(body, &out); err != nil {
		return out, qResp.StatusCode, fmt.Errorf("电费 JSON 解析失败: %w", err)
	}
	return out, qResp.StatusCode, nil
}

// parseOpenIDInput 只解析两种配置输入形态：完整链接（query 取 wechatUserOpenid / openId 与 meterId）或纯 openId。
// 不接受 24 位加密 wechatUserId 密文作为输入（密文只由 exchangeWechatID 换取后写入缓存）。
func parseOpenIDInput(raw string) (openID, meterID string) {
	raw = strings.TrimSpace(raw)
	if raw == "" {
		return "", ""
	}
	if strings.HasPrefix(raw, "http://") || strings.HasPrefix(raw, "https://") {
		u, err := url.Parse(raw)
		if err != nil {
			return "", ""
		}
		q := u.Query()
		openID = strings.TrimSpace(q.Get("wechatUserOpenid"))
		if openID == "" {
			openID = strings.TrimSpace(q.Get("openId"))
		}
		return openID, strings.TrimSpace(q.Get("meterId"))
	}
	return raw, ""
}

// resolveWechatID 用已提取的 openID 返回（密文, 来源 openId, 错误）。
// 生产实现应把换得的密文缓存进加密 KVStore（键 electricity/qydkcz_identity，Version=1），缓存命中时 0 次 index 请求。
func resolveWechatID(ctx context.Context, client *http.Client, openID, cachedWechatID string) (string, string, error) {
	openID = strings.TrimSpace(openID)
	if openID == "" {
		return "", "", fmt.Errorf("OpenID 缺失或无效，请重新粘贴微信电费页面链接或 OpenID")
	}
	if cachedWechatID != "" && isEncryptedWechatID(cachedWechatID) {
		return cachedWechatID, openID, nil
	}
	id, err := exchangeWechatID(ctx, client, openID)
	return id, openID, err
}

func isEncryptedWechatID(s string) bool {
	if len(s) != 24 {
		return false
	}
	b, err := base64.StdEncoding.DecodeString(s)
	return err == nil && len(b) == 16
}

func exchangeWechatID(ctx context.Context, client *http.Client, openID string) (string, error) {
	form := url.Values{"openId": {openID}}
	req, err := http.NewRequestWithContext(ctx, http.MethodPost, indexURL, strings.NewReader(form.Encode()))
	if err != nil {
		return "", err
	}
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	resp, err := client.Do(req)
	if err != nil {
		return "", err
	}
	defer resp.Body.Close()
	if resp.StatusCode == http.StatusFound || resp.StatusCode == http.StatusMovedPermanently {
		return "", fmt.Errorf("my_client_ticket 已失效")
	}
	body, err := readBody(resp)
	if err != nil {
		return "", err
	}
	// 仅解码 wechatId 字段，绝不读取或落盘昵称、头像、AccessToken 等其他字段
	var parsed struct {
		Code int `json:"code"`
		Data struct {
			WechatID string `json:"wechatId"`
		} `json:"data"`
	}
	if err := json.Unmarshal(body, &parsed); err != nil || parsed.Code != 0 || parsed.Data.WechatID == "" {
		return "", fmt.Errorf("OpenID 无效，请重新从微信复制链接或 OpenID")
	}
	return parsed.Data.WechatID, nil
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
	b, err := readBody(resp)
	return resp, string(b), err
}

// readBody 在 DisableCompression 下自行处理 gzip，并容忍截断流末尾的 io.ErrUnexpectedEOF。
func readBody(resp *http.Response) ([]byte, error) {
	raw, err := io.ReadAll(resp.Body)
	if err != nil {
		return nil, err
	}
	if !strings.Contains(strings.ToLower(resp.Header.Get("Content-Encoding")), "gzip") || len(raw) == 0 {
		return raw, nil
	}
	zr, err := gzip.NewReader(bytes.NewReader(raw))
	if err != nil {
		return nil, err
	}
	defer zr.Close()
	decoded, err := io.ReadAll(zr)
	if err != nil && !errors.Is(err, io.ErrUnexpectedEOF) {
		return nil, err
	}
	return decoded, nil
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

1. **仅查本人宿舍（IDOR 红线）**：虽然 `electricMeterQuery` 要求 `wechatUserId` 密文，但持有有效 `my_client_ticket` 与本人 `wechatUserId` 时篡改 `electricUserUid` 仍存在越权读取风险。按 [docs/privacy.md](../../docs/privacy.md)，仅可用于查询**本人**宿舍；严禁批量遍历、代查或封装成对外服务。
2. **敏感数据严禁入仓与入日志**：抓包 HAR 文件含 CAS 明文密码、`my_client_ticket`、`openId`、`wechatUserId`、微信 `AccessToken`/`RefreshToken`、房间号与电量，排查完应立即删除；`electricity/qydkcz_identity` 缓存的 `wechatUserId` 密文与 `openId` 只存平台加密存储，不进日志；错误输出不得原样透出上游 `msg`。
3. **无历史每日用量与采集时刻**：当前已验证的 `electricMeterQuery` 仅返回 `shengyu`（剩余）与 `leiji`（累计），不返回 `dayuselist` 或 `collecdate`；与 [002-electricity](../002-electricity/README.md) 的 DTO 合并与降级口径见 [docs/contract.md §7.3](../../docs/contract.md#73-电费)。
4. **公网 vs 校园网差异**：在校园网 IPv4 下访问 `qydkcz.gdkm.edu.cn` 会因缺少内网 DNS 视图与 NAT 回环而超时，外网 / 手机流量或可用 IPv6（`240e:6b0:700::30`）可正常访问。
5. **与 `002-electricity` 的分工**：1–6 栋与 11 栋走 `xqh5.17wanxiao.com`（`SWAEServlet`），7–10 栋走 `qydkcz.gdkm.edu.cn`（`kddz`）。两套系统的楼栋分流、凭据继承开关与会话存储契约见 [docs/contract.md §2 / §7.3](../../docs/contract.md#73-电费)，严禁混用独立学号与教务密码。
6. **调用频率**：实测单次全链路约 1.95s；未见频控不代表无审计日志，建议复用已认证的 `my_client_ticket`，仅在 `302` 失效时重新登录，并保持与现有电费轮询一致的节流策略（≥ 600s）。
