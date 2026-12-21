# 成绩查询接口（新教务系统）

> **状态**：已实测验证（2026-12-10）
> **更新**：2026-12-10
> **适用**：广东科贸职业学院新教务系统（`https://jw.gdkm.edu.cn/jsxsd/`）
> **前置认证**：需先完成统一身份认证并持有有效 `bzb_jsxsd` 与 `SERVERID_jsxsd` 会话 Cookie（见 [001-timetable](../001-timetable/README.md)，Go 实现共用 `internal/core/jwauth`）
> **接入范围**：**本项目当前仅接入「课程成绩查询」（`/jsxsd/kscj/cjcx_list`）**；不做平时成绩明细（`/jsxsd/kscj/pscj_list.do`），不做等级考试成绩（`/jsxsd/kscj/djkscj_list`）。

---

## 1. 接口一览

| 模块 | 页面入口 | 数据接口 | 方法 | 返回格式 | 本项目接入状态 |
|---|---|---|---|---|---|
| 课程成绩查询 | `/jsxsd/kscj/cjcx_frm` | `/jsxsd/kscj/cjcx_list` | `GET` | JSON | **已接入**（返回各学期课程成绩列表及 GPA / 平均分汇总） |
| 平时成绩明细 | 成绩单元格弹窗 | `/jsxsd/kscj/pscj_list.do` | `GET` | HTML | 未接入（仅记录协议事实） |
| 等级考试成绩 | `/jsxsd/kscj/djkscj_list` | `/jsxsd/kscj/djkscj_list?type=listData` | `GET` | JSON | 未接入（仅记录协议事实） |

> 会话失效时，上述接口仍可能返回 **HTTP 200**，但响应体为 168–188 字节的 JS 跳转桩页（跳往 `aic.gdkm.edu.cn/cas_server/`）或 CAS 登录页 HTML。调用方必须先判活（`jwauth.LooksLoggedOut`）再解析 JSON，失效一律按 `3002` 处理以触发自动重登。

---

## 2. 课程成绩查询（`/jsxsd/kscj/cjcx_list`）

### 2.1 请求示例（脱敏）

```bash
curl -4 -s -G 'https://jw.gdkm.edu.cn/jsxsd/kscj/cjcx_list' \
  -H 'User-Agent: Mozilla/5.0' \
  -H 'X-Requested-With: XMLHttpRequest' \
  -H 'Referer: https://jw.gdkm.edu.cn/jsxsd/kscj/cjcx_frm' \
  -b 'bzb_jsxsd=<bzb_jsxsd>; SERVERID_jsxsd=<SERVERID_jsxsd>' \
  --data-urlencode 'kksj=' \
  --data-urlencode 'kcxz=' \
  --data-urlencode 'kcsx=' \
  --data-urlencode 'kcmc=' \
  --data-urlencode 'xsfs=all' \
  --data-urlencode 'sfxsbcxq=1' \
  --data-urlencode 'pageNum=1' \
  --data-urlencode 'pageSize=100'
```

### 2.2 请求参数

| 参数名 | 必填 | 示例值 | 说明 |
|---|---|---|---|
| `kksj` | 否 | `""` 或 `<YYYY-YYYY-N>` | 开课学期；空字符串表示查询全部学期（客户端拉全量后在本地筛选） |
| `kcxz` | 否 | `""` 或 `01`..`09` | 课程性质代码 |
| `kcsx` | 否 | `""` 或 `1`/`2`/`4`/`5`/`9` | 课程属性（`1` 必修、`2` 限选、`4` 公选、`5` 选修、`9` 其它） |
| `kcmc` | 否 | `""` | 课程名称模糊筛选 |
| `xsfs` | 否 | `all` / `max` | 显示方式：`all` 显示全部成绩，`max` 显示最好成绩 |
| `sfxsbcxq` | 否 | `1` / `""` | 是否显示补重学期（默认 `1`） |
| `fxkcmc` | 否 | `1` / `""` | 辅修课程标识 |
| `zxsbjg` | 否 | `1` / `""` | 只显示不及格成绩 |
| `pageNum` | 是 | `1` | 页码（从 `1` 开始，非 Layui 默认 `page`） |
| `pageSize` | 是 | `100` | 每页条数（页面默认 `20`，非 Layui 默认 `limit`） |

### 2.3 响应样例（脱敏）

```json
{
  "code": 0,
  "msg": "",
  "count": 38,
  "sxms": "<所修门数>",
  "sxzxf": "<所修总学分>",
  "pjxfjd": "<平均学分绩点>",
  "pjxfj": "<平均学分绩>",
  "pjcj": "<平均成绩>",
  "tjsj": "<YYYY-MM-DD HH:MM:SS>",
  "pjxfjdts": "<平均学分绩点说明文案>",
  "isXsckpscj": 0,
  "data": [
    {
      "cj0708id": "<成绩记录ID>",
      "xs0101id": "<学生内部ID>",
      "jx0404id": "<教学班ID>",
      "xnxqid": "<YYYY-YYYY-N>",
      "xqmc": "<YYYY-YYYY-N>",
      "xqstr": "<YYYY-YYYY-N>",
      "kch": "<课程编号>",
      "kc_mc": "<课程名称>",
      "ksdw": "<开课单位>",
      "zcj": 85,
      "zcjstr": "<总成绩文本>",
      "jd": 3.5,
      "xf": 2.0,
      "zxs": 32,
      "ksfs": "考试",
      "ksxz": "正常考试",
      "kcsx": "必修",
      "kcxzmc": "公共必修课",
      "cjbs": "",
      "bcxq": "",
      "txklb": "",
      "kz": 0,
      "rownum_": 1
    }
  ]
}
```

### 2.4 响应字段字典

| 字段 | 类型 | 说明 |
|---|---|---|
| `code` | `int` | 业务状态码，`0` 表示成功，非 `0` 为异常提示（见 `msg`，须脱敏后再暴露） |
| `count` | `int` | 符合条件的总记录数；当已拉取条数 `< count` 时自动翻页 |
| `sxms` | `string/number` | 统计汇总：所修门数（条件过滤无统计时可能缺失） |
| `sxzxf` | `string/number` | 统计汇总：所修总学分 |
| `pjxfjd` | `string/number` | 统计汇总：平均学分绩点（GPA） |
| `pjxfj` | `string/number` | 统计汇总：平均学分绩 |
| `pjcj` | `string/number` | 统计汇总：平均成绩 |
| `tjsj` | `string` | 统计时间 |
| `pjxfjdts` | `string` | 平均学分绩点说明文案 |
| `isXsckpscj` | `int` | 是否开放学生查看平时成绩明细 |
| `data[].xnxqid` | `string` | 开课学期（`YYYY-YYYY-N`） |
| `data[].kch` | `string` | 课程编号 |
| `data[].kc_mc` | `string` | 课程名称 |
| `data[].ksdw` | `string` | 开课单位 |
| `data[].zcj` | `float/int` | 数值成绩（用于及格判断；`1` 且未认定时前端展示「未认定」） |
| `data[].zcjstr` | `string` | 展示用总成绩（含等级制如「良好」「合格」「优秀」「中等」「及格」「不及格」「不合格」、百分制字符串或「未认定」） |
| `data[].jd` | `float` | 该课程绩点 |
| `data[].xf` | `float` | 学分 |
| `data[].zxs` | `float/int` | 总学时 |
| `data[].ksfs` | `string` | 考核方式（如考试/考查） |
| `data[].ksxz` | `string` | 考试性质（如正常考试/补考/重修） |
| `data[].kcsx` | `string` | 课程属性（必修/限选/公选等） |
| `data[].kcxzmc` | `string` | 课程性质名称 |
| `data[].kz` | `int/string` | 评教控制标记：`0` 正常显示，非 `0`（如 `1`）表示未完成评教（屏蔽分数与绩点，展示「请评教」） |
| `data[].cjbs` | `string` | 成绩标识（如缓考、缺考等） |
| `data[].bcxq` | `string` | 补重学期 |

> **内部 ID 禁止外传**：`xs0101id`、`cj0708id`、`jx0404id` 属教务系统内部标识符，不得存入 DTO、本地快照或日志。

---

## 3. 踩坑与注意事项

1. **分页参数名非标准 Layui**：全局封装将分页字段命名为 `pageNum` 与 `pageSize`（而非 `page` / `limit`）。翻页条件为 `len(已拉记录) < count` 且当页非空，并设置最大页数上限防止异常响应死循环。
2. **必须携带 `X-Requested-With` 与 `Referer`**：请求头需含 `X-Requested-With: XMLHttpRequest` 与 `Referer: https://jw.gdkm.edu.cn/jsxsd/kscj/cjcx_frm`。
3. **未评教屏蔽**：`kz != 0` 时，应标记 `evalRequired: true` 并屏蔽原始分数与绩点（`scoreText="请评教"`、`score=nil`、`gpa=0`），避免下游误露出分数。
4. **及格判定口径**：
   - 百分制按 `>= 60` 为及格；
   - 等级制「优秀 / 良好 / 中等 / 及格 / 合格」为通过，「不及格 / 不合格」为未通过；
   - 「未认定」固定判定为未通过（即使上游 `zcj` 为 `1`），且不输出 `1` 作为数值分数。
5. **强制 IPv4 与 CAS 先登出**：与课表共用 `aic` / `jw` 认证链路（禁用 IPv6、登录前先 `GET /cas_server/logout`、手动跟随 302 吸收 `;bzb_jsxsd=` 路径参数、假 200 跳转桩页判活，见 [001-timetable](../001-timetable/README.md)）。
6. **隐私与脱敏**：课程成绩、绩点、学号、内部 ID 均属个人敏感信息；上游 `msg` 必须脱敏后再进入 `error.message`，不得原样透传。

---

## 4. 示例代码（Go）

仅使用 Go 标准库，强制 IPv4（`tcp4`），通过 `GDKM_USER` / `GDKM_PASS` 读取凭据并拉取全部课程成绩分页：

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
	"strconv"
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
			val := strings.SplitN(ck.Value, ";", 2)[0]
			c.cookies[ck.Name] = val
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

func looksLoggedOut(raw []byte) bool {
	s := strings.ToLower(string(raw))
	if strings.Contains(s, "signupinputusername") || strings.Contains(s, "__viewstate") {
		return true
	}
	return len(raw) < 1024 && strings.Contains(s, "cas_server") &&
		(strings.Contains(s, "window.location") || strings.Contains(s, "location.href"))
}

type GradeResp struct {
	Code   int    `json:"code"`
	Count  int    `json:"count"`
	Sxms   string `json:"sxms"`
	Sxzxf  string `json:"sxzxf"`
	Pjxfjd string `json:"pjxfjd"`
	Pjcj   string `json:"pjcj"`
	Tjsj   string `json:"tjsj"`
	Data   []struct {
		Term   string  `json:"xnxqid"`
		Code   string  `json:"kch"`
		Name   string  `json:"kc_mc"`
		Score  string  `json:"zcjstr"`
		Credit float64 `json:"xf"`
		GPA    float64 `json:"jd"`
		Kz     int     `json:"kz"`
	} `json:"data"`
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

	var totalCount int
	fetched := 0
	for pageNum := 1; pageNum <= 50; pageNum++ {
		q := url.Values{
			"kksj":     {""},
			"xsfs":     {"all"},
			"sfxsbcxq": {"1"},
			"pageNum":  {strconv.Itoa(pageNum)},
			"pageSize": {"100"},
		}
		req, _ := http.NewRequestWithContext(ctx, http.MethodGet, jwBase+"/jsxsd/kscj/cjcx_list?"+q.Encode(), nil)
		req.Header.Set("User-Agent", userAgent)
		req.Header.Set("X-Requested-With", "XMLHttpRequest")
		req.Header.Set("Referer", jwBase+"/jsxsd/kscj/cjcx_frm")

		raw, err := cli.doFollow(req)
		if err != nil {
			log.Fatalf("查询成绩失败: %v", err)
		}
		if looksLoggedOut(raw) {
			log.Fatal("会话已失效")
		}
		var out GradeResp
		if err := json.Unmarshal(raw, &out); err != nil {
			log.Fatalf("解析响应失败: %v", err)
		}
		if out.Code != 0 {
			log.Fatalf("业务失败: code=%d", out.Code)
		}
		if pageNum == 1 {
			totalCount = out.Count
			fmt.Printf("共 %d 条成绩 | 所修门数=%s 总学分=%s 平均绩点=%s 平均分=%s (统计时间 %s)\n",
				out.Count, out.Sxms, out.Sxzxf, out.Pjxfjd, out.Pjcj, out.Tjsj)
		}
		for _, item := range out.Data {
			score := item.Score
			gpa := item.GPA
			if item.Kz != 0 {
				score = "请评教"
				gpa = 0
			}
			fmt.Printf("[%s] %s (%s) | 成绩=%s 学分=%.1f 绩点=%.2f\n",
				item.Term, item.Name, item.Code, score, item.Credit, gpa)
		}
		fetched += len(out.Data)
		if len(out.Data) == 0 || fetched >= totalCount {
			break
		}
	}
}
```
