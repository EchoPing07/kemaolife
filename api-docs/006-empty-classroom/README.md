# 空教室查询接口（新教务系统）

> **状态**：已实测验证（2026-12-10）
> **更新**：2026-12-10
> **适用**：广东科贸职业学院新教务系统（`https://jw.gdkm.edu.cn/jsxsd/`）
> **前置认证**：需先完成统一身份认证并持有有效 `bzb_jsxsd` 与 `SERVERID_jsxsd` 会话 Cookie（见 [001-timetable](../001-timetable/README.md)，Go 实现共用 `internal/core/jwauth`）
> **接入范围**：**本项目一期仅接入空教室核心筛选查询**（`/jsxsd/kbxx/jsjy_query`、`/jsxsd/kbxx/jsjy_processAjax`、`/jsxsd/kbxx/jsjy_query2`）；单格占用详情、教室借用记录、全校授课安排、调停课明细暂不接入（仅记录协议事实）。

本文档说明新教务系统（jsxsd）中**空教室 / 教室使用情况查询**（含学期/节次模式元数据、校区/教学楼级联筛选、空教室占用矩阵）以及相关只读接口的协议事实。

---

## 1. 概述与接口一览

| 模块 | 接口路径 | 方法 | 返回格式 | 本项目接入状态 |
|---|---|---|---|---|
| 教室使用情况（查询页） | `/jsxsd/kbxx/jsjy_query` | `GET` | HTML | **已接入**（提取当前学期 `xnxqh`、默认 `kbjcmsid`、校区枚举与大节选项） |
| 校区/功能区/楼栋/教室联动 | `/jsxsd/kbxx/jsjy_processAjax` | `GET` | JSON | **已接入**（按 `xqid` 级联拉取教学楼 `jxl` 列表） |
| 空教室矩阵查询 | `/jsxsd/kbxx/jsjy_query2` | `POST` | JSON | **已接入**（按周次/日期、星期、节次、校区/教学楼筛选教室占用矩阵） |
| 节次数量查询 | `/jsxsd/kbxx/initJc` | `GET` | JSON | 未接入（仅记录协议事实，返回指定学期与节次模式的最大节次数 `mtdjs`） |
| 单格占用详情 | `/jsxsd/kbxx/jsjy_jszyqk` | `POST` | JSON | 未接入（仅记录协议事实，查询某教室某节次被占用原因） |
| 教室借用记录 | `/jsxsd/jsjynew/jsjyjl_list` | `GET` | JSON | 未接入（仅记录协议事实） |
| 授课安排查询 | `/jsxsd/xkgl/skjhxx` | `GET` | JSON | 未接入（仅记录协议事实） |
| 调停课明细查询 | `/jsxsd/xskb/loadTtkMxList` | `GET` | JSON | 未接入（仅记录协议事实） |

> 会话失效时，上述接口仍可能返回 **HTTP 200**，但响应体为 168–188 字节的 JS 跳转桩页（跳往 `aic.gdkm.edu.cn/cas_server/`）或 CAS 登录页 HTML。调用方必须先判活（`jwauth.LooksLoggedOut`）再解析 HTML / JSON，失效一律按 `3002` 处理以触发自动重登。

---

## 2. 查询页元数据与校区/教学楼级联

### 2.1 查询页元数据（`GET /jsxsd/kbxx/jsjy_query`）

请求需携带 `bzb_jsxsd`、`SERVERID_jsxsd` 与常规 `User-Agent`，返回查询页 HTML，包含：

- 当前学年学期 `xnxqh`（默认选中项 `<select id="xnxqh">` 的 `selected` 选项）；
- 默认课表节次模式 `kbjcmsid`（`<select id="kbjcmsid">` 的 `selected` 选项）；
- 校区枚举 `xqbh`（`<select id="xqbh">` 选项列表）；
- 大节多选值 `selectJc`（编码与名称，如 `24` 早、`0102` 第一大节、`0304` 第二大节、`25` 午、`0506` 第三大节、`0708` 第四大节、`26` 晚间前、`0910` 第五大节、`1112` 第六大节）。

### 2.2 校区代码（页面内置枚举）

| `xqbh` | 校区名称 |
|---|---|
| `23500000000000001` | 白云校区 |
| `23500000000000002` | 天河校区 |
| `24590000000001602` | 清远校区 |

### 2.3 级联下拉请求示例（`GET /jsxsd/kbxx/jsjy_processAjax`，脱敏）

```bash
curl -4 -s -G 'https://jw.gdkm.edu.cn/jsxsd/kbxx/jsjy_processAjax' \
  -H 'User-Agent: Mozilla/5.0' \
  -H 'X-Requested-With: XMLHttpRequest' \
  -H 'Referer: https://jw.gdkm.edu.cn/jsxsd/kbxx/jsjy_query' \
  -b 'bzb_jsxsd=<bzb_jsxsd>; SERVERID_jsxsd=<SERVERID_jsxsd>' \
  --data-urlencode 'xqid=24590000000001602' \
  --data-urlencode 'requestType=jxl'
```

| `requestType` | 需传参数 | 返回数组项格式 | 用途 |
|---|---|---|---|
| `jxq` | `xqid` | `{"dm":"...","dmmc":"..."}` | 查询校区下功能区列表 |
| `jxl` | `xqid` | `{"dm":"...","dmmc":"..."}` | 查询校区下教学楼列表 |
| `gnq` | `xqid`, `gnqid` | `{"dm":"...","dmmc":"..."}` | 按功能区过滤教学楼列表 |
| `newjs` | `xqid`, `gnqid`, `jxlid` | `{"dm":"...","dmmc":"..."}` | 过滤具体教室列表（若需按 `jslx` 过滤则改调 `/jsxsd/jsjynew/jsjy_processAjax_new`） |

---

## 3. 空教室与占用矩阵查询（`POST /jsxsd/kbxx/jsjy_query2`）

### 3.1 请求示例（脱敏）

```bash
curl -4 -s -X POST 'https://jw.gdkm.edu.cn/jsxsd/kbxx/jsjy_query2' \
  -H 'User-Agent: Mozilla/5.0' \
  -H 'X-Requested-With: XMLHttpRequest' \
  -H 'Referer: https://jw.gdkm.edu.cn/jsxsd/kbxx/jsjy_query' \
  -b 'bzb_jsxsd=<bzb_jsxsd>; SERVERID_jsxsd=<SERVERID_jsxsd>' \
  --data-urlencode 'xnxqh=<YYYY-YYYY-N>' \
  --data-urlencode 'jyms=0' \
  --data-urlencode 'kbjcmsid=<节次模式ID>' \
  --data-urlencode 'xqbh=24590000000001602' \
  --data-urlencode 'jxqbh=' \
  --data-urlencode 'jxlbh=' \
  --data-urlencode 'jsbh=' \
  --data-urlencode 'jslx=' \
  --data-urlencode 'bjfh=PQ==' \
  --data-urlencode 'rnrs=' \
  --data-urlencode 'yx=' \
  --data-urlencode 'selectZc=<周次>' \
  --data-urlencode 'selectXq=<1-7>' \
  --data-urlencode 'selectJc=0102,0304' \
  --data-urlencode 'startdate=' \
  --data-urlencode 'enddate=' \
  --data-urlencode 'syjs0601id=' \
  --data-urlencode 'typewhere=jszq' \
  --data-urlencode 'qsxq=1'
```

### 3.2 请求参数字典

| 参数名 | 必填 | 说明 |
|---|---|---|
| `xnxqh` | 是 | 学年学期，如 `<YYYY-YYYY-N>` |
| `jyms` | 是 | 查询模式：`0` 按周次查询（配合 `selectZc`、`selectXq`），`1` 按时间日期查询（配合 `startdate`、`enddate`） |
| `kbjcmsid` | 是 | 课表节次模式 ID（可从 `jsjy_query` 页面提取，页面默认 `16FD8C2BE55E15F9E0630100007FF6B5`） |
| `xqbh` | 否 | 校区编号 |
| `jxqbh` / `jxlbh` / `jsbh` | 否 | 功能区编号 / 教学楼编号 / 教室编号 |
| `jslx` | 否 | 教室类型代码 |
| `bjfh` / `rnrs` | 否 | 座位数比较符（Base64：`PQ==` 为 `=`，`Jmd0Ow==` 为 `>`，`Jmd0Oz0=` 为 `>=`，`Jmx0Ow==` 为 `<`，`Jmx0Oz0=` 为 `<=`）与容纳人数 |
| `selectZc` | 按周时必填 | 逗号分隔周次，如 `15` 或 `15,16` |
| `selectXq` | 按周时必填 | 逗号分隔星期（`1`–`7`，周日传 `7`） |
| `startdate` / `enddate` | 按日期时必填 | `YYYY-MM-DD` 格式起止日期（单日查询时传同一天） |
| `selectJc` | 是 | 逗号分隔大节编码：早 `24`、第1大节 `0102`、第2大节 `0304`、午 `25`、第3大节 `0506`、第4大节 `0708`、晚间前 `26`、第5大节 `0910`、第6大节 `1112` |
| `typewhere` | 是 | 固定传 `jszq` |
| `qsxq` | 是 | 起始星期，默认 `1` |

### 3.3 响应结构（8 元 JSON 数组，脱敏）

服务端返回固定长度为 **8** 的 JSON 数组 `[jx0411s, startXq, endXq, xqlist, kxxx, xqjg, argList, qsxq]`：

```json
[
  [
    {
      "djdymc": "第一大节",
      "jcb1": "01",
      "jcb2": "02",
      "kssj": "08:30",
      "jssj": "10:00",
      "strPK": {"jx0415zbid": "String"}
    },
    {
      "djdymc": "第二大节",
      "jcb1": "03",
      "jcb2": "04",
      "kssj": "10:20",
      "jssj": "11:50",
      "strPK": {"$ref": "$[0][0].strPK"}
    }
  ],
  1,
  7,
  ["一", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日"],
  [
    [
      "<教室名称>",
      null,
      "<iconpark-icon name=\"shangke\"></iconpark-icon>",
      "<jsbh>",
      "(50/50)",
      "<教室类型>"
    ]
  ],
  1,
  ["", ""],
  "1"
]
```

**矩阵下标解析规则**（设 `N = xqjg * len(jx0411s)`，即 `len(argList)`）：

| 位置 | 含义 | 说明 |
|---|---|---|
| `d[0]` | `jx0411s` | 所选大节列表，含大节名称 `djdymc`、编码 `jcb1+jcb2` 与起止时间 `kssj`/`jssj` |
| `d[4][i][0]` | 教室名称 | 教学楼内具体教室名 |
| `d[4][i][1 .. N]` | 对应时间槽状态 | **`null` 或 `""` 表示该节次空闲**；非空为 `<iconpark-icon name="...">` 占用标签（实测见 `shangke` 上课、`jieyong` 借用，多条占用会拼接多个图标） |
| `d[4][i][N+1]` | `jsbh` | 教室唯一编码 |
| `d[4][i][N+2]` | 座位数 | 字符串，格式如 `"(50/50)"`（有效座位/考试座位） |
| `d[4][i][N+3]` | 教室类型 | 如 `多媒体`、`实验室`、`体育`、或空串 |

---

## 4. 未接入接口协议事实（仅作记录）

1. **调停课明细（`GET /jsxsd/xskb/loadTtkMxList`）**：入参 `xnxqid`、`pageNum`、`pageSize`，返回 `{"code":0,"msg":"0","count":<数量>,"data":[...]}`。
2. **授课安排查询（`GET /jsxsd/xkgl/skjhxx`）**：入参 `xnxqid`、`kkyx`、`kcmc`、`skjs`、`pageNum`、`pageSize`，返回课程与上课班级列表。
3. **教室借用记录（`GET /jsxsd/jsjynew/jsjyjl_list`）**：入参 `xnxqh`、`xqid`、`gnqid`、`zcid`、`jsid`、`sqrq`、`jylb`、`shzt`、`pageNum`、`pageSize`。
4. **单格占用详情（`POST /jsxsd/kbxx/jsjy_jszyqk`）**：查询指定教室与时间槽的具体占用课程/考试/借用说明。

---

## 5. 踩坑与注意事项

1. **Fastjson `$ref` 引用**：`jsjy_query2` 的 JSON 中会出现 `{"$ref":"$[0][0].strPK"}` 占位对象，解析 `data[0]` 时只需读取 `djdymc`/`jcb1`/`jcb2`/`kssj`/`jssj` 等标量字段即可忽略 `$ref`。
2. **只选定所需星期与节次**：若传入 `selectXq=1..7` 全周且 `selectJc` 全选，每行数组会膨胀至 60+ 元素；客户端应按目标星期（或单日）与选定节次传参。
3. **空教室判定**：当且仅当所查全部目标槽位值均为 `null` 或空字符串 `""` 时判定为空闲；查询结果应按实时请求返回，不回落离线占座缓存。
4. **必须携带 `X-Requested-With` 与 `Referer`**：异步接口建议固定携带 `X-Requested-With: XMLHttpRequest` 与 `Referer: https://jw.gdkm.edu.cn/jsxsd/kbxx/jsjy_query`。
5. **强制 IPv4 与会话判活**：与课表、成绩共用 `aic` / `jw` 认证链路（禁用 IPv6 `tcp4`、登录前先 `GET /cas_server/logout`、手动跟随 302 吸收 `;bzb_jsxsd=` 路径参数、假 200 跳转桩页判活报 `3002`，见 [001-timetable](../001-timetable/README.md)）。

---

## 6. 示例代码（Go）

仅使用 Go 标准库，强制 IPv4（`tcp4`），通过环境变量 `GDKM_USER` / `GDKM_PASS` 读取凭据，查询指定校区在指定周次、星期、节次的全部空闲教室：

```go
package main

import (
	"context"
	"encoding/json"
	"fmt"
	"io"
	"log"
	"net"
	"net/http"
	"net/url"
	"os"
	"regexp"
	"strings"
	"time"
)

const (
	casBase   = "https://aic.gdkm.edu.cn"
	jwBase    = "https://jw.gdkm.edu.cn"
	jwService = "http://jw.gdkm.edu.cn/jsxsd/"
	userAgent = "Mozilla/5.0"
)

var (
	reVS  = regexp.MustCompile(`id="__VIEWSTATE"\s+value="([^"]*)"`)
	reVSG = regexp.MustCompile(`id="__VIEWSTATEGENERATOR"\s+value="([^"]*)"`)
	reEV  = regexp.MustCompile(`id="__EVENTVALIDATION"\s+value="([^"]*)"`)
)

type jwClient struct {
	http    *http.Client
	cookies map[string]string
}

func newJWClient() *jwClient {
	dialer := &net.Dialer{Timeout: 15 * time.Second}
	tr := &http.Transport{
		DialContext: func(ctx context.Context, _, addr string) (net.Conn, error) {
			return dialer.DialContext(ctx, "tcp4", addr)
		},
	}
	return &jwClient{
		http: &http.Client{
			Transport: tr,
			Timeout:   30 * time.Second,
			CheckRedirect: func(*http.Request, []*http.Request) error {
				return http.ErrUseLastResponse
			},
		},
		cookies: map[string]string{},
	}
}

func looksLoggedOut(raw []byte) bool {
	s := strings.ToLower(string(raw))
	if strings.Contains(s, "signupinputusername") || strings.Contains(s, "__viewstate") {
		return true
	}
	return len(raw) < 1024 && strings.Contains(s, "cas_server") &&
		(strings.Contains(s, "window.location") || strings.Contains(s, "location.href"))
}

func (c *jwClient) doFollow(req *http.Request) ([]byte, error) {
	cur := req
	for hop := 0; hop <= 10; hop++ {
		host := cur.URL.Hostname()
		for k, v := range c.cookies {
			if v == "" {
				continue
			}
			if (host == "aic.gdkm.edu.cn" && k == "CAS_SessionId") ||
				(host == "jw.gdkm.edu.cn" && (k == "bzb_jsxsd" || k == "SERVERID_jsxsd")) {
				cur.AddCookie(&http.Cookie{Name: k, Value: v})
			}
		}
		resp, err := c.http.Do(cur)
		if err != nil {
			return nil, err
		}
		for _, ck := range resp.Cookies() {
			c.cookies[ck.Name] = strings.SplitN(ck.Value, ";", 2)[0]
		}
		body, err := io.ReadAll(io.LimitReader(resp.Body, 8<<20))
		resp.Body.Close()
		if err != nil {
			return nil, err
		}
		if resp.StatusCode < 300 || resp.StatusCode >= 400 {
			return body, nil
		}
		loc := resp.Header.Get("Location")
		if loc == "" {
			return body, nil
		}
		if strings.Contains(loc, ";") {
			for _, seg := range strings.Split(loc, ";") {
				if kv := strings.SplitN(strings.TrimSpace(seg), "=", 2); len(kv) == 2 {
					if kv[0] == "bzb_jsxsd" || kv[0] == "SERVERID_jsxsd" {
						val := kv[1]
						if cut := strings.IndexAny(val, "&?#/"); cut >= 0 {
							val = val[:cut]
						}
						c.cookies[kv[0]] = val
					}
				}
			}
			loc = strings.SplitN(loc, ";", 2)[0]
		}
		next, err := cur.URL.Parse(loc)
		if err != nil {
			return nil, err
		}
		cur, _ = http.NewRequestWithContext(req.Context(), http.MethodGet, next.String(), nil)
		cur.Header.Set("User-Agent", userAgent)
	}
	return nil, fmt.Errorf("redirect loop")
}

func (c *jwClient) login(ctx context.Context, user, pass string) error {
	reqOut, _ := http.NewRequestWithContext(ctx, http.MethodGet, casBase+"/cas_server/logout", nil)
	reqOut.Header.Set("User-Agent", userAgent)
	_, _ = c.doFollow(reqOut)
	c.cookies = map[string]string{} // 清空旧 CAS / jsxsd Cookie，避免残留 Cookie 干扰换票

	loginURL := casBase + "/cas_server/login?service=" + url.QueryEscape(jwService)
	reqGet, _ := http.NewRequestWithContext(ctx, http.MethodGet, loginURL, nil)
	reqGet.Header.Set("User-Agent", userAgent)
	pageBytes, err := c.doFollow(reqGet)
	if err != nil {
		return err
	}
	page := string(pageBytes)
	if !strings.Contains(page, "signupInputUserName") {
		return fmt.Errorf("未获取到 CAS 登录表单")
	}
	match := func(re *regexp.Regexp) string {
		if m := re.FindStringSubmatch(page); m != nil {
			return m[1]
		}
		return ""
	}
	form := url.Values{
		"signupInputUserName":  {user},
		"signupInputPassword":  {pass},
		"btn_login":            {"登录"},
		"__VIEWSTATE":          {match(reVS)},
		"__VIEWSTATEGENERATOR": {match(reVSG)},
		"__EVENTVALIDATION":    {match(reEV)},
	}
	reqPost, _ := http.NewRequestWithContext(ctx, http.MethodPost, loginURL, strings.NewReader(form.Encode()))
	reqPost.Header.Set("User-Agent", userAgent)
	reqPost.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	reqPost.Header.Set("Referer", loginURL)
	if _, err := c.doFollow(reqPost); err != nil {
		return err
	}
	if c.cookies["bzb_jsxsd"] == "" || c.cookies["SERVERID_jsxsd"] == "" {
		reqHome, _ := http.NewRequestWithContext(ctx, http.MethodGet, jwBase+"/jsxsd/framework/xsMainV.htmlx", nil)
		reqHome.Header.Set("User-Agent", userAgent)
		_, _ = c.doFollow(reqHome)
	}
	if c.cookies["bzb_jsxsd"] == "" || c.cookies["SERVERID_jsxsd"] == "" {
		return fmt.Errorf("登录未取得教务会话 Cookie")
	}
	return nil
}

func main() {
	user, pass := os.Getenv("GDKM_USER"), os.Getenv("GDKM_PASS")
	if user == "" || pass == "" {
		log.Fatal("请先设置环境变量 GDKM_USER 和 GDKM_PASS")
	}
	ctx, cancel := context.WithTimeout(context.Background(), 60*time.Second)
	defer cancel()

	cli := newJWClient()
	if err := cli.login(ctx, user, pass); err != nil {
		log.Fatalf("登录失败: %v", err)
	}

	form := url.Values{
		"xnxqh":     {"2026-2027-1"},
		"jyms":      {"0"},
		"kbjcmsid":  {"16FD8C2BE55E15F9E0630100007FF6B5"},
		"xqbh":      {"24590000000001602"}, // 清远校区
		"bjfh":      {"PQ=="},
		"selectZc":  {"15"},
		"selectXq":  {"1"},
		"selectJc":  {"0102"},
		"typewhere": {"jszq"},
		"qsxq":      {"1"},
	}
	req, _ := http.NewRequestWithContext(ctx, http.MethodPost, jwBase+"/jsxsd/kbxx/jsjy_query2", strings.NewReader(form.Encode()))
	req.Header.Set("User-Agent", userAgent)
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
	req.Header.Set("X-Requested-With", "XMLHttpRequest")
	req.Header.Set("Referer", jwBase+"/jsxsd/kbxx/jsjy_query")

	raw, err := cli.doFollow(req)
	if err != nil {
		log.Fatalf("查询空教室失败: %v", err)
	}
	if looksLoggedOut(raw) {
		log.Fatal("教务会话已失效")
	}
	var matrix []json.RawMessage
	if err := json.Unmarshal(raw, &matrix); err != nil || len(matrix) < 7 {
		log.Fatalf("解析矩阵失败: %v", err)
	}
	var argList []string
	var rows [][]any
	_ = json.Unmarshal(matrix[6], &argList)
	_ = json.Unmarshal(matrix[4], &rows)

	nSlots := len(argList)
	emptyCount := 0
	for _, r := range rows {
		if len(r) < 1+nSlots+3 {
			continue
		}
		allFree := true
		for i := 1; i <= nSlots; i++ {
			if r[i] != nil && fmt.Sprint(r[i]) != "" {
				allFree = false
				break
			}
		}
		if allFree {
			emptyCount++
			if emptyCount <= 20 {
				fmt.Printf("空闲教室: %s | 座位=%s | 类型=%s\n", r[0], r[nSlots+2], r[nSlots+3])
			}
		}
	}
	fmt.Printf("第15周星期一第1-2节 共 %d 间教室，其中空闲 %d 间\n", len(rows), emptyCount)
}
```
