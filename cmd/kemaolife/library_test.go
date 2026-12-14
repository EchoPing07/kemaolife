package main

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"net/url"
	"os"
	"path/filepath"
	"strings"
	"sync/atomic"
	"testing"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/library"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

type cliLibraryServer struct {
	srv        *httptest.Server
	httpDoer   *cliFakeDoer
	searchHits atomic.Int32
	detailHits atomic.Int32
	lastQuery  url.Values
	malformed  atomic.Bool
}

func startFakeCLILibraryServer(t *testing.T) *cliLibraryServer {
	t.Helper()
	s := &cliLibraryServer{}

	mux := http.NewServeMux()
	mux.HandleFunc(library.SearchPath, func(w http.ResponseWriter, r *http.Request) {
		s.searchHits.Add(1)
		if !strings.Contains(r.Header.Get("User-Agent"), "Mozilla/5.0") {
			http.Redirect(w, r, library.MobileIndexPath, http.StatusFound)
			return
		}
		if s.malformed.Load() {
			_, _ = w.Write([]byte(`<html><body>unexpected error page</body></html>`))
			return
		}
		q := r.URL.Query()
		s.lastQuery = q
		if q.Get("strText") == "无命中关键词" {
			_, _ = w.Write([]byte(`<div class="nofound_box"><h4>没有查到任何数据！</h4></div>`))
			return
		}
		_, _ = w.Write([]byte(`
<div class="book_list_info">
  <div class="bookface"><img src="http://113.57.8.87:10018/requestroot/getfmbyis.ashx?isbn=978-7-121-43089-3"></div>
  <h3><span style="margin-right:20px;">专著</span><a target="_blank" href="/SJXQ/sjxq?refcode=900141479">1.高阶Python.代码精进之路</a>&nbsp;&nbsp;TP312/75</h3>
  <p style="margin-top:5px;"><span>馆藏复本：3<br>可借复本：2</span>示例作者A 著<br />电子工业出版社&nbsp;&nbsp;2022</p>
</div>
<div class="book_list_info">
  <div class="bookface"><img src="http://113.57.8.87:10018/requestroot/getfmbyis.ashx?isbn=978-7-115-00000-0"></div>
  <h3><span>图书</span><a target="_blank" href="/SJXQ/sjxq?refcode=900141480">2.Go语言工程实践</a>&nbsp;&nbsp;TP312/88</h3>
  <p><span>馆藏复本：2<br/>可借复本：0</span>示例作者B 编<br/>人民邮电出版社&nbsp;&nbsp;2024</p>
</div>
<div class="pagelist">页码：<b>2</b>/<b>10</b>页</div>
`))
	})

	mux.HandleFunc(library.DetailPath, func(w http.ResponseWriter, r *http.Request) {
		s.detailHits.Add(1)
		if !strings.Contains(r.Header.Get("User-Agent"), "Mozilla/5.0") {
			http.Redirect(w, r, library.MobileIndexPath, http.StatusFound)
			return
		}
		if s.malformed.Load() {
			_, _ = w.Write([]byte(`<html><body>bad detail html</body></html>`))
			return
		}
		if r.URL.Query().Get("refcode") != "900141479" {
			http.NotFound(w, r)
			return
		}
		_, _ = w.Write([]byte(`
<div class="typeBox find_font">文献类型：<strong class="red">专著</strong>　浏览次数：<strong class="red">15</strong></div>
<img id="myimg" src="http://113.57.8.87:10018/requestroot/getfmbyis.ashx?isbn=978-7-121-43089-3" />
<ul id="marc11">
  <li><span>题名:</span><i>高阶Python.代码精进之路</i></li>
  <li><span>责任者:</span><i>示例作者A 著</i></li>
  <li><span>个人责任者:</span><i>示例作者A</i></li>
  <li><span>出版社</span><i>电子工业出版社</i></li>
  <li><span>出版年:</span><i>2022</i></li>
  <li><span>定价:</span><i>CNY99.00</i></li>
  <li><span>载体形态项:</span><i>320页;24cm</i></li>
  <li><span>学科主题:</span><i>软件工具-程序设计</i></li>
  <li><span>中图法分类号:</span><i>TP312</i></li>
  <li><span>提要文摘附注:</span><i>一本关于 Python 工程实践的图书。</i></li>
</ul>
<span id="totalCount">6</span>
`))
	})

	mux.HandleFunc(library.HoldingsPath, func(w http.ResponseWriter, r *http.Request) {
		if !strings.Contains(r.Header.Get("User-Agent"), "Mozilla/5.0") {
			http.Redirect(w, r, library.MobileIndexPath, http.StatusFound)
			return
		}
		_, _ = w.Write([]byte(`[
  {"SEARCHCODE":"TP312/75","BARCODE":"0934599","MAGAZINENUM":"-","BRANCHNAME":"清远开架书库2","SHFNUM":"2A-01","STATE":"可借","LTZT":"在馆","LTLX":"中文图书"},
  {"SEARCHCODE":"TP312/75","BARCODE":"0934600","MAGAZINENUM":"-","BRANCHNAME":"白云书库","SHFNUM":"3B-04","STATE":"可借","LTZT":"借出","LTLX":"中文图书"}
]`))
	})

	srv := httptest.NewServer(mux)
	t.Cleanup(srv.Close)
	s.srv = srv
	s.httpDoer = &cliFakeDoer{client: srv.Client()}
	return s
}

func TestHelpIncludesLibraryAndHelpLibrary(t *testing.T) {
	code, out, _ := runCLI(t, nil, "", "--help")
	if code != 0 {
		t.Fatalf("exit = %d", code)
	}
	if !strings.Contains(out, "library search") || !strings.Contains(out, "library detail") {
		t.Errorf("--help 缺少 library 说明: %q", out)
	}

	code, out, _ = runCLI(t, nil, "", "--json", "help", "library")
	if code != 0 {
		t.Fatalf("help library exit = %d", code)
	}
	if strings.HasPrefix(strings.TrimSpace(out), "{") {
		t.Error("help library 不应进 JSON 信封")
	}
	for _, must := range []string{"library search", "library detail", "--field", "--available", "--branch", "--page", "--size"} {
		if !strings.Contains(out, must) {
			t.Errorf("help library 缺少 %q: %q", must, out)
		}
	}
}

func TestLibraryInvalidArgsExit2(t *testing.T) {
	cases := [][]string{
		{"--json", "library"},
		{"--json", "library", "loans"},
		{"--json", "library", "search"},
		{"--json", "library", "search", "   "},
		{"--json", "library", "search", "Python", "Go"},
		{"--json", "library", "search", "Python", "--unknown"},
		{"--json", "library", "search", "Python", "--", "--unknown"},
		{"--json", "library", "search", "Python", "--field", "bad"},
		{"--json", "library", "search", "Python", "--field="},
		{"--json", "library", "search", "Python", "--field"},
		{"--json", "library", "search", "Python", "--available=invalid"},
		{"--json", "library", "search", "Python", "--branch="},
		{"--json", "library", "search", "Python", "--branch"},
		{"--json", "library", "search", "Python", "--branch", "不存在的分馆"},
		{"--json", "library", "search", "Python", "--branch", "清远开架书库"},
		{"--json", "library", "search", "Python", "--page", "0"},
		{"--json", "library", "search", "Python", "--page", "-1"},
		{"--json", "library", "search", "Python", "--page", "abc"},
		{"--json", "library", "search", "Python", "--page"},
		{"--json", "library", "search", "Python", "--size", "15"},
		{"--json", "library", "search", "Python", "--size", "0"},
		{"--json", "library", "search", "Python", "--size", "abc"},
		{"--json", "library", "search", "Python", "--size"},
		{"--json", "library", "detail"},
		{"--json", "library", "detail", "   "},
		{"--json", "library", "detail", "900141479", "extra"},
		{"--json", "library", "detail", "900141479", "--unknown"},
	}

	for _, args := range cases {
		code, out, _ := runCLI(t, nil, "", args...)
		if code != 2 {
			t.Errorf("%v exit = %d, want 2; out=%s", args, code, out)
			continue
		}
		var env struct {
			OK    bool `json:"ok"`
			Error struct {
				Code int `json:"code"`
			} `json:"error"`
		}
		if err := json.Unmarshal([]byte(out), &env); err != nil {
			t.Errorf("%v stdout 不是合法 JSON: %v\n%s", args, err, out)
			continue
		}
		if env.OK || env.Error.Code != 2001 {
			t.Errorf("%v envelope = %+v, want code=2001", args, env)
		}
	}
}

func TestLibrarySearchJSONTableFiltersEmptyAndNoAuthRequired(t *testing.T) {
	srv := startFakeCLILibraryServer(t)
	now := time.Date(2026, 12, 14, 15, 30, 0, 0, time.Local)
	withSessionHook(t, func(rt *session) {
		rt.deps.Clock = fakeCLIClock{now: now}
		rt.deps.HTTP = srv.httpDoer
		rt.deps.LibraryBaseURL = srv.srv.URL
	})

	env := newCLIEnv(t)

	// 1. 无需 config init / 无需登录：带全参数 + 全局参数在命令后（--json --verbose --timeout）
	code, out, errOut := runCLI(t, env, "",
		"library", "search", "Python",
		"--field", "author",
		"--available",
		"--branch", "清远开架书库2",
		"--page", "2",
		"--size", "30",
		"--json", "--verbose", "--timeout", "10s")
	if code != 0 {
		t.Fatalf("library search json exit = %d, stderr = %s, out = %s", code, errOut, out)
	}
	if !strings.Contains(errOut, "诊断") {
		t.Errorf("--verbose 应写入 stderr: %q", errOut)
	}
	if srv.lastQuery.Get("SearchColunm") != "grp_03" ||
		srv.lastQuery.Get("ltzt") != "0" ||
		srv.lastQuery.Get("branchid") != "000211" ||
		srv.lastQuery.Get("PageIndex") != "2" ||
		srv.lastQuery.Get("SetTakeNum") != "30" ||
		srv.lastQuery.Get("strText") != "Python" {
		t.Errorf("OPAC 查询参数异常: %v", srv.lastQuery)
	}

	var searchEnv struct {
		OK   bool                      `json:"ok"`
		TS   string                    `json:"ts"`
		Data model.LibrarySearchResult `json:"data"`
	}
	if err := json.Unmarshal([]byte(out), &searchEnv); err != nil {
		t.Fatalf("invalid json: %v\n%s", err, out)
	}
	if !searchEnv.OK || searchEnv.TS == "" {
		t.Fatalf("envelope header invalid: %+v", searchEnv)
	}
	got := searchEnv.Data
	if got.Keyword != "Python" || got.Field != "author" || !got.AvailableOnly ||
		got.BranchID != "000211" || got.Page != 2 || got.TotalPages != 10 || got.PageSize != 30 ||
		len(got.Items) != 2 {
		t.Fatalf("unexpected search data: %+v", got)
	}
	if got.Items[0].Refcode != "900141479" || got.Items[0].Title != "高阶Python.代码精进之路" ||
		got.Items[0].AvailableCopies != 2 || got.Items[0].TotalCopies != 3 {
		t.Errorf("unexpected first item: %+v", got.Items[0])
	}

	// 2. 通过分馆代码（大小写不敏感）与部分唯一名称解析 --branch
	code, out, errOut = runCLI(t, env, "", "--json", "library", "search", "Go", "--branch", "d001")
	if code != 0 {
		t.Fatalf("branch ID exit = %d, stderr = %s, out = %s", code, errOut, out)
	}
	if srv.lastQuery.Get("branchid") != "D001" {
		t.Errorf("branchid = %q, want D001", srv.lastQuery.Get("branchid"))
	}

	code, out, errOut = runCLI(t, env, "", "--json", "library", "search", "Go", "--branch", "智谷书吧")
	if code != 0 {
		t.Fatalf("partial branch name exit = %d, stderr = %s, out = %s", code, errOut, out)
	}
	if srv.lastQuery.Get("branchid") != "000222" {
		t.Errorf("branchid = %q, want 000222", srv.lastQuery.Get("branchid"))
	}

	// 3. 无 --json 时输出人类可读中文表格（全局参数前置）
	code, out, errOut = runCLI(t, env, "",
		"library", "search", "Python", "--available", "--branch", "000211", "--page", "2", "--size", "30")
	if code != 0 {
		t.Fatalf("library search table exit = %d, stderr = %s, out = %s", code, errOut, out)
	}
	for _, must := range []string{
		"检索：Python",
		"字段：正题名",
		"仅看可借",
		"馆藏地：清远开架书库2（000211）",
		"页码：2/10（每页 30 条，本页 2 条）",
		"refcode", "题名", "责任者", "索书号", "可借/馆藏",
		"900141479", "高阶Python.代码精进之路", "2/3", "电子工业出版社 2022", "978-7-121-43089-3",
		"900141480", "Go语言工程实践", "0/2",
	} {
		if !strings.Contains(out, must) {
			t.Errorf("search 表格输出缺少 %q:\n%s", must, out)
		}
	}

	// 4. 空结果返回成功（JSON totalPages=0/items=[] + 表格提示）
	code, out, errOut = runCLI(t, env, "", "--json", "library", "search", "无命中关键词")
	if code != 0 {
		t.Fatalf("empty search json exit = %d, stderr = %s, out = %s", code, errOut, out)
	}
	if err := json.Unmarshal([]byte(out), &searchEnv); err != nil {
		t.Fatal(err)
	}
	if !searchEnv.OK || searchEnv.Data.TotalPages != 0 || searchEnv.Data.Items == nil || len(searchEnv.Data.Items) != 0 {
		t.Errorf("empty search json data = %+v", searchEnv.Data)
	}

	code, out, errOut = runCLI(t, env, "", "library", "search", "无命中关键词")
	if code != 0 {
		t.Fatalf("empty search plain exit = %d, stderr = %s, out = %s", code, errOut, out)
	}
	if !strings.Contains(out, "页码：0/0（无匹配结果）") || !strings.Contains(out, "未找到符合条件的书目") {
		t.Errorf("empty search plain out = %q", out)
	}

	// 5. 不应创建配置文件、图书馆快照或会话文件
	for _, unexpected := range []string{
		filepath.Join(env["XDG_CONFIG_HOME"], "kemaolife", "config.json"),
		filepath.Join(env["XDG_CACHE_HOME"], "kemaolife", "library", "snapshot.json"),
		filepath.Join(env["XDG_CACHE_HOME"], "kemaolife", "library", "session.json"),
	} {
		if _, err := os.Stat(unexpected); !os.IsNotExist(err) {
			t.Errorf("公开检索不应读写 %s", unexpected)
		}
	}
}

func TestLibraryDetailJSONAndTable(t *testing.T) {
	srv := startFakeCLILibraryServer(t)
	now := time.Date(2026, 12, 14, 15, 35, 0, 0, time.Local)
	withSessionHook(t, func(rt *session) {
		rt.deps.Clock = fakeCLIClock{now: now}
		rt.deps.HTTP = srv.httpDoer
		rt.deps.LibraryBaseURL = srv.srv.URL
	})

	env := newCLIEnv(t)

	// 1. --json 输出完整 LibraryBookDetail 与 Holdings
	code, out, errOut := runCLI(t, env, "", "library", "detail", "900141479", "--json")
	if code != 0 {
		t.Fatalf("library detail json exit = %d, stderr = %s, out = %s", code, errOut, out)
	}
	var detailEnv struct {
		OK   bool                    `json:"ok"`
		TS   string                  `json:"ts"`
		Data model.LibraryBookDetail `json:"data"`
	}
	if err := json.Unmarshal([]byte(out), &detailEnv); err != nil {
		t.Fatalf("invalid json: %v\n%s", err, out)
	}
	d := detailEnv.Data
	if !detailEnv.OK || d.Refcode != "900141479" || d.Title != "高阶Python.代码精进之路" ||
		d.DocType != "专著" || d.Views != 15 || d.RatingVotes != 6 ||
		d.TotalCopies != 2 || d.AvailableCopies != 1 || len(d.Holdings) != 2 {
		t.Fatalf("unexpected detail data: %+v", d)
	}
	if !d.Holdings[0].Available || d.Holdings[0].Barcode != "0934599" || d.Holdings[0].ShelfNo != "2A-01" ||
		d.Holdings[1].Available || d.Holdings[1].Circulation != "借出" {
		t.Errorf("unexpected holdings: %+v", d.Holdings)
	}

	// 2. 无 --json 输出人类可读元信息表与馆藏复本表
	code, out, errOut = runCLI(t, env, "", "library", "detail", "900141479")
	if code != 0 {
		t.Fatalf("library detail plain exit = %d, stderr = %s, out = %s", code, errOut, out)
	}
	for _, must := range []string{
		"900141479", "高阶Python.代码精进之路", "电子工业出版社", "978-7-121-43089-3",
		"1 / 2", "15 次浏览 / 6 票",
		"馆藏复本（可借 1 / 共 2 册）：",
		"条码号", "索书号", "馆藏地", "架位号", "可借",
		"0934599", "清远开架书库2", "2A-01", "是",
		"0934600", "白云书库", "3B-04", "否",
	} {
		if !strings.Contains(out, must) {
			t.Errorf("detail 表格输出缺少 %q:\n%s", must, out)
		}
	}
}

func TestLibraryNetworkAndMalformedErrorsExit4(t *testing.T) {
	srv := startFakeCLILibraryServer(t)
	now := time.Date(2026, 12, 14, 15, 40, 0, 0, time.Local)
	var failNet atomic.Bool
	withSessionHook(t, func(rt *session) {
		rt.deps.Clock = fakeCLIClock{now: now}
		if failNet.Load() {
			rt.deps.HTTP = failingCLIDoer{}
		} else {
			rt.deps.HTTP = srv.httpDoer
		}
		rt.deps.LibraryBaseURL = srv.srv.URL
	})

	env := newCLIEnv(t)

	// 1. 上游页面结构异常 -> 4002（退出码 4）
	srv.malformed.Store(true)
	for _, args := range [][]string{
		{"--json", "library", "search", "Python"},
		{"--json", "library", "detail", "900141479"},
	} {
		code, out, _ := runCLI(t, env, "", args...)
		if code != 4 {
			t.Fatalf("%v exit = %d, want 4; out=%s", args, code, out)
		}
		var envResp struct {
			OK    bool `json:"ok"`
			Error struct {
				Code int `json:"code"`
			} `json:"error"`
		}
		if err := json.Unmarshal([]byte(out), &envResp); err != nil {
			t.Fatal(err)
		}
		if envResp.OK || envResp.Error.Code != 4002 {
			t.Errorf("%v error code = %+v, want 4002", args, envResp)
		}
	}

	// 2. 断网 -> 4001（退出码 4）
	srv.malformed.Store(false)
	failNet.Store(true)
	for _, args := range [][]string{
		{"--json", "library", "search", "Python"},
		{"--json", "library", "detail", "900141479"},
	} {
		code, out, _ := runCLI(t, env, "", args...)
		if code != 4 {
			t.Fatalf("%v exit = %d, want 4; out=%s", args, code, out)
		}
		var envResp struct {
			OK    bool `json:"ok"`
			Error struct {
				Code int `json:"code"`
			} `json:"error"`
		}
		if err := json.Unmarshal([]byte(out), &envResp); err != nil {
			t.Fatal(err)
		}
		if envResp.OK || envResp.Error.Code != 4001 {
			t.Errorf("%v error code = %+v, want 4001", args, envResp)
		}
	}
}
