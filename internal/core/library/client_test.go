package library

import (
	"bytes"
	"context"
	"crypto/des"
	"encoding/base64"
	"encoding/json"
	"errors"
	"image"
	"image/png"
	"net/http"
	"net/http/httptest"
	"strings"
	"sync/atomic"
	"testing"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/porttest"
)

// noRedirectHTTPClient 实现 core.HTTPDoer 与 core.NoRedirectDoer，复现真实适配器行为。
type noRedirectHTTPClient struct {
	follow   *http.Client
	noRedir  *http.Client
	reqCount atomic.Int32
}

func newTestHTTPClient() *noRedirectHTTPClient {
	return &noRedirectHTTPClient{
		follow: &http.Client{Timeout: 5 * time.Second},
		noRedir: &http.Client{
			Timeout: 5 * time.Second,
			CheckRedirect: func(*http.Request, []*http.Request) error {
				return http.ErrUseLastResponse
			},
		},
	}
}

func (c *noRedirectHTTPClient) Do(req *http.Request) (*http.Response, error) {
	c.reqCount.Add(1)
	return c.follow.Do(req)
}

func (c *noRedirectHTTPClient) DoNoRedirect(req *http.Request) (*http.Response, error) {
	c.reqCount.Add(1)
	return c.noRedir.Do(req)
}

func desECBDecryptForTest(t *testing.T, b64 string) string {
	t.Helper()
	raw, err := base64.StdEncoding.DecodeString(b64)
	if err != nil {
		t.Fatalf("base64 decode failed: %v", err)
	}
	block, err := des.NewCipher([]byte(DESKey))
	if err != nil {
		t.Fatalf("des cipher failed: %v", err)
	}
	bs := block.BlockSize()
	if len(raw) == 0 || len(raw)%bs != 0 {
		t.Fatalf("invalid cipher length: %d", len(raw))
	}
	plain := make([]byte, len(raw))
	for off := 0; off < len(raw); off += bs {
		block.Decrypt(plain[off:off+bs], raw[off:off+bs])
	}
	pad := int(plain[len(plain)-1])
	if pad <= 0 || pad > bs || pad > len(plain) {
		t.Fatalf("invalid PKCS7 pad: %d", pad)
	}
	for i := len(plain) - pad; i < len(plain); i++ {
		if int(plain[i]) != pad {
			t.Fatalf("corrupt PKCS7 padding byte at %d", i)
		}
	}
	return string(plain[:len(plain)-pad])
}

func TestEncryptCredential(t *testing.T) {
	cases := []struct {
		in   string
		want string
	}{
		{"20260001", "aaaa20260001"},
		{"ABCD", "aaaaABCD"},       // 8 字节对齐，必须补完整 8 字节 0x08 填充
		{"Pass#01", "aaaaPass#01"}, // 密码保留大小写
	}
	for _, tc := range cases {
		enc, err := EncryptCredential(tc.in)
		if err != nil {
			t.Fatalf("EncryptCredential(%q) error: %v", tc.in, err)
		}
		got := desECBDecryptForTest(t, enc)
		if got != tc.want {
			t.Errorf("decrypted %q = %q, want %q", tc.in, got, tc.want)
		}
	}
}

func TestBranchesAndResolveBranch(t *testing.T) {
	list := Branches()
	if len(list) != 40 {
		t.Fatalf("Branches() len = %d, want 40", len(list))
	}
	// 防御性拷贝测试
	list[0].Name = "MUTATED"
	if Branches()[0].Name == "MUTATED" {
		t.Fatal("Branches() returned non-defensive slice")
	}

	b, err := ResolveBranch("")
	if err != nil || b.ID != "" {
		t.Fatalf("empty ResolveBranch = %+v, %v", b, err)
	}
	b, err = ResolveBranch("D001")
	if err != nil || b.ID != "D001" || b.Name != "清远开架书库1" {
		t.Fatalf("ResolveBranch(D001) = %+v, %v", b, err)
	}
	b, err = ResolveBranch("d001")
	if err != nil || b.ID != "D001" {
		t.Fatalf("ResolveBranch(d001) = %+v, %v", b, err)
	}
	b, err = ResolveBranch("清远开架书库2")
	if err != nil || b.ID != "000211" {
		t.Fatalf("ResolveBranch(exact name) = %+v, %v", b, err)
	}
	b, err = ResolveBranch("智谷书吧")
	if err != nil || b.ID != "000222" {
		t.Fatalf("ResolveBranch(partial unique) = %+v, %v", b, err)
	}
	if _, err := ResolveBranch("清远开架书库"); model.CodeOf(err) != model.CodeInvalidArgument {
		t.Fatalf("ambiguous ResolveBranch err = %v, want 2001", err)
	}
	if _, err := ResolveBranch("不存在的分馆"); model.CodeOf(err) != model.CodeInvalidArgument {
		t.Fatalf("unknown ResolveBranch err = %v, want 2001", err)
	}
}

func TestSearchBooksAndEmptyAndDesktopUA(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if !strings.Contains(r.Header.Get("User-Agent"), "Mozilla/5.0") {
			http.Redirect(w, r, MobileIndexPath, http.StatusFound)
			return
		}
		if r.URL.Path != SearchPath {
			http.NotFound(w, r)
			return
		}
		q := r.URL.Query()
		if q.Get("strText") == "空结果词" {
			_, _ = w.Write([]byte(`<div class="nofound_box"><h4>没有查到任何数据！</h4></div>`))
			return
		}
		if q.Get("strText") == "坏页面" {
			_, _ = w.Write([]byte(`<html><body>unexpected error page</body></html>`))
			return
		}
		// 校验关键协议参数（含服务端原拼写 SearchColunm）
		if q.Get("SearchColunm") != "grp_03" || q.Get("ltzt") != "0" || q.Get("branchid") != "000211" ||
			q.Get("PageIndex") != "2" || q.Get("SetTakeNum") != "30" || q.Get("js") != "0" {
			http.Error(w, "bad query: "+r.URL.RawQuery, http.StatusBadRequest)
			return
		}
		_, _ = w.Write([]byte(`
<div class="book_list_info">
  <div class="bookface"><img src="http://113.57.8.87:10018/requestroot/getfmbyis.ashx?isbn=978-7-121-43089-3"></div>
  <h3><span style="margin-right:20px;">专著</span><a target="_blank" href="/SJXQ/sjxq?refcode=900141479">23.高阶Python.代码精进之路</a>&nbsp;&nbsp;     TP312/75  </h3>
  <p style="margin-top:5px;"><span class="fr">馆藏复本：3<br>可借复本：2</span>示例作者 著<br />电子工业出版社&nbsp;&nbsp;2022</p>
</div>
<div class="book_list_info">
  <div class="bookface"><img src="http://113.57.8.87:10018/requestroot/getfmbyis.ashx?isbn="></div>
  <h3><span>图书</span><a target="_blank" href="/SJXQ/sjxq?refcode=900141480">24.Go语言实战</a>&nbsp;&nbsp;TP312/88</h3>
  <p><span>馆藏复本：1<br/>可借复本：0</span>作者甲, 作者乙<br/>人民邮电出版社&nbsp;&nbsp;2023</p>
</div>
<div class="pagelist">页码：<b>2</b>/<b>15</b>页</div>
`))
	}))
	defer srv.Close()

	cli := NewClient(newTestHTTPClient(), porttest.NewFakeClock(time.Date(2026, 6, 15, 10, 0, 0, 0, time.Local)), srv.URL)

	res, err := cli.Search(context.Background(), SearchParams{
		Keyword:       "Python",
		Field:         "author",
		AvailableOnly: true,
		BranchID:      "清远开架书库2",
		Page:          2,
		PageSize:      30,
	})
	if err != nil {
		t.Fatalf("Search failed: %v", err)
	}
	if res.Field != "author" || res.BranchID != "000211" || res.Page != 2 || res.TotalPages != 15 || res.PageSize != 30 {
		t.Fatalf("unexpected search metadata: %+v", res)
	}
	if len(res.Items) != 2 {
		t.Fatalf("len(items) = %d, want 2", len(res.Items))
	}
	it0 := res.Items[0]
	if it0.Refcode != "900141479" || it0.DocType != "专著" || it0.Title != "高阶Python.代码精进之路" ||
		it0.CallNo != "TP312/75" || it0.Author != "示例作者 著" || it0.Publisher != "电子工业出版社" ||
		it0.PubYear != "2022" || it0.ISBN != "978-7-121-43089-3" || it0.TotalCopies != 3 || it0.AvailableCopies != 2 {
		t.Fatalf("unexpected first search item: %+v", it0)
	}

	// 空结果返回 totalPages=0 与空切片，不报错
	emptyRes, err := cli.Search(context.Background(), SearchParams{Keyword: "空结果词"})
	if err != nil {
		t.Fatalf("empty Search returned error: %v", err)
	}
	if emptyRes.TotalPages != 0 || emptyRes.Items == nil || len(emptyRes.Items) != 0 {
		t.Fatalf("unexpected empty search result: %+v", emptyRes)
	}

	// 结构异常页返回 4002
	if _, err := cli.Search(context.Background(), SearchParams{Keyword: "坏页面"}); model.CodeOf(err) != model.CodeMalformedResponse {
		t.Fatalf("malformed search err = %v, want 4002", err)
	}

	// 参数校验返回 2001
	if _, err := cli.Search(context.Background(), SearchParams{Keyword: "   "}); model.CodeOf(err) != model.CodeInvalidArgument {
		t.Fatalf("blank keyword err = %v, want 2001", err)
	}
	if _, err := cli.Search(context.Background(), SearchParams{Keyword: "Go", Field: "unknown"}); model.CodeOf(err) != model.CodeInvalidArgument {
		t.Fatalf("invalid field err = %v, want 2001", err)
	}
	if _, err := cli.Search(context.Background(), SearchParams{Keyword: "Go", PageSize: 25}); model.CodeOf(err) != model.CodeInvalidArgument {
		t.Fatalf("invalid pageSize err = %v, want 2001", err)
	}
	if _, err := cli.Search(context.Background(), SearchParams{Keyword: "Go", Page: -1}); model.CodeOf(err) != model.CodeInvalidArgument {
		t.Fatalf("negative page err = %v, want 2001", err)
	}
}

func TestFetchHotKeywordsAndBookDetail(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if !strings.Contains(r.Header.Get("User-Agent"), "Mozilla/5.0") {
			http.Redirect(w, r, MobileIndexPath, http.StatusFound)
			return
		}
		switch r.URL.Path {
		case HotKeywordsPath:
			_, _ = w.Write([]byte(`
<div class="his_hot_s">
  <div class="layui-input-inline "><a onclick="javascript:searchT($(this));" attr="东野圭吾" title="东野圭吾">东野圭吾&nbsp;&nbsp;(查询314次)</a></div>
  <div class="layui-input-inline "><a onclick="javascript:searchT($(this));" attr="高等数学">高等数学 (查询128次)</a></div>
</div>`))
		case DetailPath:
			if r.URL.Query().Get("refcode") != "900141479" {
				http.NotFound(w, r)
				return
			}
			_, _ = w.Write([]byte(`
<div class="typeBox find_font">文献类型：<strong class="red">专著</strong>　浏览次数：<strong class="red">7</strong></div>
<img id="myimg" src="http://113.57.8.87:10018/requestroot/getfmbyis.ashx?isbn=978-7-121-43089-3" />
<ul id="marc11">
  <li><span>题名:</span><i>高阶Python.代码精进之路</i></li>
  <li><span>责任者:</span><i>示例作者 著</i></li>
  <li><span>个人责任者:</span><i>示例作者</i></li>
  <li><span>出版社</span><i>电子工业出版社</i></li>
  <li><span>出版年:</span><i>2022</i></li>
  <li><span>定价:</span><i>CNY99.00</i></li>
  <li><span>载体形态项:</span><i>320页;24cm</i></li>
  <li><span>学科主题:</span><i>软件工具-程序设计</i></li>
  <li><span>中图法分类号:</span><i>TP312</i></li>
  <li><span>提要文摘附注:</span><i>一本关于 Python 工程实践的图书。</i></li>
</ul>
<span id="totalCount">12</span>`))
		case HoldingsPath:
			_, _ = w.Write([]byte(`[
  {"SEARCHCODE":"TP312/75","BARCODE":"0934599","MAGAZINENUM":"-","BRANCHNAME":"清远开架书库2","SHFNUM":"-","STATE":"可借","LTZT":"在馆","LTLX":"中文图书"},
  {"SEARCHCODE":"TP312/75","BARCODE":"0934600","MAGAZINENUM":"-","BRANCHNAME":"白云书库","SHFNUM":"3A-02","STATE":"可借","LTZT":"借出","LTLX":"中文图书"}
]`))
		default:
			http.NotFound(w, r)
		}
	}))
	defer srv.Close()

	cli := NewClient(newTestHTTPClient(), porttest.NewFakeClock(time.Date(2026, 6, 15, 10, 0, 0, 0, time.Local)), srv.URL)

	hot, err := cli.FetchHotKeywords(context.Background())
	if err != nil {
		t.Fatalf("FetchHotKeywords failed: %v", err)
	}
	if len(hot) != 2 || hot[0].Keyword != "东野圭吾" || hot[0].Count != 314 || hot[1].Keyword != "高等数学" || hot[1].Count != 128 {
		t.Fatalf("unexpected hot keywords: %+v", hot)
	}

	detail, err := cli.FetchBookDetail(context.Background(), "900141479")
	if err != nil {
		t.Fatalf("FetchBookDetail failed: %v", err)
	}
	if detail.Refcode != "900141479" || detail.DocType != "专著" || detail.Views != 7 ||
		detail.Title != "高阶Python.代码精进之路" || detail.Publisher != "电子工业出版社" ||
		detail.ISBN != "978-7-121-43089-3" || detail.CallNo != "TP312/75" || detail.RatingVotes != 12 ||
		detail.TotalCopies != 2 || detail.AvailableCopies != 1 {
		t.Fatalf("unexpected book detail: %+v", detail)
	}
	if len(detail.Holdings) != 2 || !detail.Holdings[0].Available || detail.Holdings[1].Available ||
		detail.Holdings[0].ShelfNo != "" || detail.Holdings[1].ShelfNo != "3A-02" {
		t.Fatalf("unexpected holdings: %+v", detail.Holdings)
	}
}

func TestCoverHelper(t *testing.T) {
	if got := CoverURL("   "); got != "" {
		t.Fatalf("CoverURL blank = %q, want empty", got)
	}
	if got := CoverURL("978-7-121-43089-3"); !strings.Contains(got, "isbn=978-7-121-43089-3") {
		t.Fatalf("CoverURL = %q", got)
	}
	if !IsFallbackCoverLocation("http://www.cxznlibwx.com:8084/images/fengmian/index.jpg") {
		t.Fatal("expected fengmian/index.jpg to be detected as fallback")
	}
	if !IsFallbackCoverLocation("") {
		t.Fatal("expected empty location to be detected as fallback")
	}
	if IsFallbackCoverLocation("https://newcover.ytzhihui.com/cover/123.jpg") {
		t.Fatal("valid cover URL wrongly detected as fallback")
	}

	var fallbackHits atomic.Int32
	fallbackSrv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		fallbackHits.Add(1)
		w.WriteHeader(http.StatusOK)
	}))
	defer fallbackSrv.Close()

	// 构造真实 1x1 PNG 字节
	var pngBuf bytes.Buffer
	if err := png.Encode(&pngBuf, image.NewRGBA(image.Rect(0, 0, 1, 1))); err != nil {
		t.Fatal(err)
	}
	validPNG := pngBuf.Bytes()

	imgSrv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch r.URL.Path {
		case "/ok.png":
			w.Header().Set("Content-Type", "image/png")
			_, _ = w.Write(validPNG)
		case "/huge.png":
			w.Header().Set("Content-Type", "image/png")
			big := make([]byte, MaxCoverBytes+16)
			copy(big, validPNG)
			_, _ = w.Write(big)
		case "/html":
			w.Header().Set("Content-Type", "text/html")
			_, _ = w.Write([]byte("<html>not an image</html>"))
		}
	}))
	defer imgSrv.Close()

	gatewaySrv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch r.URL.Query().Get("isbn") {
		case "000-0-000-00000-0":
			http.Redirect(w, r, fallbackSrv.URL+"/images/fengmian/index.jpg", http.StatusFound)
		case "978-valid":
			http.Redirect(w, r, imgSrv.URL+"/ok.png", http.StatusFound)
		case "978-huge":
			http.Redirect(w, r, imgSrv.URL+"/huge.png", http.StatusFound)
		case "978-html":
			http.Redirect(w, r, imgSrv.URL+"/html", http.StatusFound)
		default:
			w.WriteHeader(http.StatusNotFound)
		}
	}))
	defer gatewaySrv.Close()

	httpCli := newTestHTTPClient()
	ctx := context.Background()

	// 空 URL 0 请求
	data, ct, err := FetchCover(ctx, httpCli, httpCli, "")
	if err != nil || data != nil || ct != "" || httpCli.reqCount.Load() != 0 {
		t.Fatalf("empty FetchCover = %v, %q, %v, reqs=%d", data, ct, err, httpCli.reqCount.Load())
	}

	// 占位图拦截：必须返回空且绝不请求 fallbackSrv
	data, ct, err = FetchCover(ctx, httpCli, httpCli, CoverURLWithBase(gatewaySrv.URL, "000-0-000-00000-0"))
	if err != nil || data != nil || ct != "" {
		t.Fatalf("fallback FetchCover = len(%d), %q, %v", len(data), ct, err)
	}
	if fallbackHits.Load() != 0 {
		t.Fatalf("fallback server was hit %d times, must be 0", fallbackHits.Load())
	}

	// 真实封面拉取成功
	data, ct, err = FetchCover(ctx, httpCli, httpCli, CoverURLWithBase(gatewaySrv.URL, "978-valid"))
	if err != nil || !bytes.Equal(data, validPNG) || ct != "image/png" {
		t.Fatalf("valid FetchCover = len(%d), %q, %v", len(data), ct, err)
	}

	// 超出 2 MiB 拒绝
	data, ct, err = FetchCover(ctx, httpCli, httpCli, CoverURLWithBase(gatewaySrv.URL, "978-huge"))
	if err != nil || data != nil || ct != "" {
		t.Fatalf("oversized FetchCover = len(%d), %q, %v", len(data), ct, err)
	}

	// HTML 非图片拒绝
	data, ct, err = FetchCover(ctx, httpCli, httpCli, CoverURLWithBase(gatewaySrv.URL, "978-html"))
	if err != nil || data != nil || ct != "" {
		t.Fatalf("html FetchCover = len(%d), %q, %v", len(data), ct, err)
	}
}

func TestLoginSanitizationAndProtectedRedirectAndGetLoadingTrap(t *testing.T) {
	const validSession = "SESSION_TOKEN_PLACEHOLDER"
	var (
		insertHits atomic.Int32
		getMyHits  atomic.Int32
	)

	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if !strings.Contains(r.Header.Get("User-Agent"), "Mozilla/5.0") {
			http.Redirect(w, r, MobileIndexPath, http.StatusFound)
			return
		}
		ck, _ := r.Cookie(SessionCookie)
		authed := ck != nil && ck.Value == validSession

		switch r.URL.Path {
		case LoginWindowPath:
			if r.Method == http.MethodGet && r.URL.Query().Get("action") == "getLoading" {
				if authed {
					_, _ = w.Write([]byte("1"))
				} else {
					_, _ = w.Write([]byte("0"))
				}
				return
			}
			if r.Method == http.MethodPost {
				_ = r.ParseForm()
				if r.Form.Get("action") != "login" || r.Form.Get("idType") != "1" {
					http.Error(w, "bad form", http.StatusBadRequest)
					return
				}
				decUser := desECBDecryptForTest(t, r.Form.Get("username"))
				decPass := desECBDecryptForTest(t, r.Form.Get("password"))
				switch decUser {
				case "aaaaUSER_OK":
					if decPass == "aaaaPass#123" {
						http.SetCookie(w, &http.Cookie{Name: SessionCookie, Value: validSession, Path: "/"})
						return
					}
					_, _ = w.Write([]byte("密码错误：敏感内部信息_SECRET_LEAK"))
				case "aaaaUSER_EDU":
					_, _ = w.Write([]byte("4"))
				case "aaaaUSER_MAIL":
					_, _ = w.Write([]byte("7"))
				default:
					_, _ = w.Write([]byte("证件号不存在_RAW_DETAIL"))
				}
				return
			}
		case LoansPath:
			if !authed {
				http.Redirect(w, r, LoginPagePath, http.StatusFound)
				return
			}
			_, _ = w.Write([]byte(`<table><tr><th>选</th><th>条码号</th><th>题名</th><th>责任者</th><th>借阅日期</th><th>应还时间</th><th>已续借次数</th><th>操作</th></tr></table>`))
		case LoginPagePath:
			_, _ = w.Write([]byte(`<html><body><form action="/WDTSG/Login">读者登录 idType 密码</form></body></html>`))
		case DetailShelvesPath:
			getMyHits.Add(1)
			// 复现真实协议陷阱：未登录也返回 200 []
			if !authed {
				_, _ = w.Write([]byte(`[]`))
				return
			}
			_, _ = w.Write([]byte(`[{"REFCODE":101,"NAME":"计算机必读"}]`))
		case InsertShelfPath:
			insertHits.Add(1)
			// 复现真实协议陷阱：未登录也返回 200 ""
			_, _ = w.Write([]byte(``))
		default:
			http.NotFound(w, r)
		}
	}))
	defer srv.Close()

	ctx := context.Background()
	fixedNow := time.Date(2026, 6, 15, 10, 0, 0, 0, time.Local)
	cli := NewClient(newTestHTTPClient(), porttest.NewFakeClock(fixedNow), srv.URL)

	// 1. 登录失败脱敏校验
	err := cli.Login(ctx, "user_ok", "wrong")
	if model.CodeOf(err) != model.CodeUpstreamRejected {
		t.Fatalf("wrong pass code = %d, want 4003", model.CodeOf(err))
	}
	if strings.Contains(err.Error(), "SECRET_LEAK") {
		t.Fatalf("raw upstream text leaked in error: %v", err)
	}
	if err := cli.Login(ctx, "user_edu", "pass"); model.CodeOf(err) != model.CodeBusinessFailed {
		t.Fatalf("code 4 err = %v, want 1001", err)
	}
	if err := cli.Login(ctx, "user_mail", "pass"); model.CodeOf(err) != model.CodeBusinessFailed {
		t.Fatalf("code 7 err = %v, want 1001", err)
	}

	// 2. 过期会话访问受保护页 -> 302 /WDTSG/Login -> 3002（无重定向客户端）
	cli.SetCookies(map[string]string{SessionCookie: "EXPIRED_SESSION"})
	if _, err := cli.FetchLoans(ctx); model.CodeOf(err) != model.CodeSessionExpired {
		t.Fatalf("expired FetchLoans (NoRedirect) = %v, want 3002", err)
	}

	// 2b. 即便注入普通会跟随重定向的 http.Client，也必须识别 /WDTSG/Login 报 3002
	plainCli := NewClient(&http.Client{Timeout: 5 * time.Second}, porttest.NewFakeClock(fixedNow), srv.URL)
	plainCli.SetCookies(map[string]string{SessionCookie: "EXPIRED_SESSION"})
	if _, err := plainCli.FetchLoans(ctx); model.CodeOf(err) != model.CodeSessionExpired {
		t.Fatalf("expired FetchLoans (auto-follow fallback) = %v, want 3002", err)
	}

	// 3. 陷阱验证：过期会话调 FetchDetailShelves 与 AddBookToShelf 必须前置拦截 getLoading=="0"，绝不发出 POST
	if _, err := cli.FetchDetailShelves(ctx); model.CodeOf(err) != model.CodeSessionExpired {
		t.Fatalf("expired FetchDetailShelves = %v, want 3002", err)
	}
	if err := cli.AddBookToShelf(ctx, "101", "900141479"); model.CodeOf(err) != model.CodeSessionExpired {
		t.Fatalf("expired AddBookToShelf = %v, want 3002", err)
	}
	if getMyHits.Load() != 0 || insertHits.Load() != 0 {
		t.Fatalf("trap violated: getMySJ hits=%d, insertMySJ hits=%d, both must be 0 when getLoading==0",
			getMyHits.Load(), insertHits.Load())
	}

	// 4. 正常登录（小写用户名自动转大写，密码保持原大小写）
	if err := cli.Login(ctx, "user_ok", "Pass#123"); err != nil {
		t.Fatalf("valid Login failed: %v", err)
	}
	if !cli.HasSession() {
		t.Fatal("expected HasSession() == true after login")
	}
	alive, err := cli.IsAlive(ctx)
	if err != nil || !alive {
		t.Fatalf("IsAlive = %v, %v, want true", alive, err)
	}

	// 5. 登录后 FetchDetailShelves 与 AddBookToShelf 成功通过 getLoading 校验并提交
	shelves, err := cli.FetchDetailShelves(ctx)
	if err != nil || len(shelves) != 1 || shelves[0].ID != "101" || shelves[0].Name != "计算机必读" {
		t.Fatalf("FetchDetailShelves = %+v, %v", shelves, err)
	}
	if err := cli.AddBookToShelf(ctx, "101", "900141479"); err != nil {
		t.Fatalf("AddBookToShelf failed: %v", err)
	}
	if getMyHits.Load() != 1 || insertHits.Load() != 1 {
		t.Fatalf("expected 1 hit each after login, got getMySJ=%d insertMySJ=%d", getMyHits.Load(), insertHits.Load())
	}
}

func TestSyncPaginationAndWriteOpsAndSanitization(t *testing.T) {
	const sess = "VALID_SESS"
	now := time.Date(2026, 6, 15, 10, 30, 0, 0, time.Local)

	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		ck, _ := r.Cookie(SessionCookie)
		if ck == nil || ck.Value != sess {
			http.Redirect(w, r, LoginPagePath, http.StatusFound)
			return
		}
		switch r.URL.Path {
		case LoginWindowPath:
			_, _ = w.Write([]byte("1"))
		case LoansPath:
			if r.URL.Query().Get("action") == "xj" {
				switch r.URL.Query().Get("refcode") {
				case "R001":
					return
				case "R_MAX":
					_, _ = w.Write([]byte("超过最大续借次数_RAW_INTERNAL_ID"))
					return
				default:
					_, _ = w.Write([]byte("未知服务端原始异常_RAW_TRACE"))
					return
				}
			}
			_, _ = w.Write([]byte(`
<table>
  <tr><th>序号</th><th>条码号</th><th>题名</th><th>责任者</th><th>借阅日期</th><th>应还时间</th><th>已续借次数</th><th>操作</th></tr>
  <tr><th>1</th><td>BC001</td><td><a href="/SJXQ/sjxq?refcode=B001">编译原理</a></td><td>作者A</td><td>2026-05-01</td><td>2026-06-20</td><td>0</td><td><a onclick="xj('R001')">续借</a></td></tr>
  <tr><th>2</th><td>BC002</td><td><a href="/SJXQ/sjxq?refcode=B002">算法导论</a></td><td>作者B</td><td>2026-04-01</td><td>2026-06-10</td><td>1</td><td>不可续借</td></tr>
</table>`))
		case HistoryPath:
			page := r.URL.Query().Get("PageIndex")
			if page == "1" {
				_, _ = w.Write([]byte(`
<table>
  <tr><th>序号</th><th>条码号</th><th>题名</th><th>责任者</th><th>借阅日期</th><th>归还日期</th><th>馆藏地</th></tr>
  <tr><th>1</th><td>HB001</td><td><a href="/SJXQ/sjxq?refcode=B101">操作系统</a></td><td>作者C</td><td>2026/01/05</td><td>2026/02/01</td><td>清远开架书库2</td></tr>
</table>
<div class="pagelist">页码：<b>1</b>/<b>2</b>页</div>`))
				return
			}
			_, _ = w.Write([]byte(`
<table>
  <tr><th>序号</th><th>条码号</th><th>题名</th><th>责任者</th><th>借阅日期</th><th>归还日期</th><th>馆藏地</th></tr>
  <tr><th>2</th><td>HB002</td><td><a href="/SJXQ/sjxq?refcode=B102">计算机网络</a></td><td>作者D</td><td>2025-11-10</td><td>2025-12-01</td><td>白云书库</td></tr>
</table>
<div class="pagelist">页码：<b>2</b>/<b>2</b>页</div>`))
		case ShelvesPath:
			if r.Method == http.MethodPost {
				_ = r.ParseForm()
				if r.Form.Get("name") == "重复书架" {
					_, _ = w.Write([]byte("书架名称已存在_SQL_TRACE"))
					return
				}
				return
			}
			_, _ = w.Write([]byte(`
<table>
  <tr><th>序号</th><th>书架名称</th><th>书目数</th><th>创建日期</th><th>备注</th><th>操作</th></tr>
  <tr><th>1</th><td><a href="/WDTSG/wdsjmx?bsrefcode=S001">技术书单</a></td><td>1</td><td>2026-05-20</td><td>常用参考</td><td><a onclick="edit('S001')">编辑</a> <a onclick="del('S001')">删除</a></td></tr>
</table>`))
		case ShelfItemsPath:
			if r.Method == http.MethodPost {
				_ = r.ParseForm()
				if r.Form.Get("action") == "del" && r.Form.Get("refcode") == "I001" {
					return
				}
				_, _ = w.Write([]byte("删除失败_RAW"))
				return
			}
			_, _ = w.Write([]byte(`
<table>
  <tr><th>序号</th><th>题名</th><th>责任者</th><th>出版社</th><th>出版年</th><th>索书号</th><th>操作</th></tr>
  <tr><th>1</th><td><a href="/SJXQ/sjxq?refcode=B001">编译原理</a></td><td>作者A</td><td>机械工业出版社</td><td>2021</td><td>TP314/12</td><td><a onclick="del('I001')">删除</a></td></tr>
</table>
<div class="pagelist">页码：<b>1</b>/<b>1</b>页</div>`))
		default:
			http.NotFound(w, r)
		}
	}))
	defer srv.Close()

	ctx := context.Background()
	cli := NewClient(newTestHTTPClient(), porttest.NewFakeClock(now), srv.URL)
	cli.SetCookies(map[string]string{SessionCookie: sess})

	snap, err := cli.Sync(ctx)
	if err != nil {
		t.Fatalf("Sync failed: %v", err)
	}
	if snap.Version != SnapshotVersion || !snap.SyncedAt.Equal(now) {
		t.Fatalf("unexpected snap meta: %+v", snap)
	}
	if len(snap.Loans) != 2 || !snap.Loans[0].Renewable || snap.Loans[0].RenewRefcode != "R001" ||
		snap.Loans[1].Renewable || snap.Loans[1].RenewRefcode != "" {
		t.Fatalf("unexpected loans: %+v", snap.Loans)
	}
	if len(snap.History) != 2 || snap.History[0].BorrowDate != "2026-01-05" || snap.History[1].Barcode != "HB002" {
		t.Fatalf("unexpected paginated history: %+v", snap.History)
	}
	if len(snap.Shelves) != 1 || snap.Shelves[0].ID != "S001" || len(snap.Shelves[0].Items) != 1 ||
		snap.Shelves[0].Items[0].ItemID != "I001" {
		t.Fatalf("unexpected shelves: %+v", snap.Shelves)
	}

	// 写操作与脱敏校验
	if err := cli.RenewLoan(ctx, "R001"); err != nil {
		t.Fatalf("RenewLoan R001 failed: %v", err)
	}
	err = cli.RenewLoan(ctx, "R_MAX")
	if model.CodeOf(err) != model.CodeBusinessFailed || strings.Contains(err.Error(), "RAW_INTERNAL_ID") {
		t.Fatalf("RenewLoan R_MAX = %v, expected sanitized 1001", err)
	}
	err = cli.RenewLoan(ctx, "R_OTHER")
	if model.CodeOf(err) != model.CodeBusinessFailed || strings.Contains(err.Error(), "RAW_TRACE") {
		t.Fatalf("RenewLoan R_OTHER = %v, expected sanitized 1001", err)
	}

	if err := cli.CreateShelf(ctx, "新书架", "备注"); err != nil {
		t.Fatalf("CreateShelf failed: %v", err)
	}
	err = cli.CreateShelf(ctx, "重复书架", "")
	if model.CodeOf(err) != model.CodeBusinessFailed || strings.Contains(err.Error(), "SQL_TRACE") {
		t.Fatalf("CreateShelf duplicate = %v, expected sanitized 1001", err)
	}
	if err := cli.UpdateShelf(ctx, "S001", "新名", "新备注"); err != nil {
		t.Fatalf("UpdateShelf failed: %v", err)
	}
	if err := cli.DeleteShelf(ctx, "S001"); err != nil {
		t.Fatalf("DeleteShelf failed: %v", err)
	}
	if err := cli.RemoveBookFromShelf(ctx, "S001", "I001"); err != nil {
		t.Fatalf("RemoveBookFromShelf failed: %v", err)
	}
}

func TestSessionAndSnapshotStore(t *testing.T) {
	store := porttest.NewMemStore()
	now := time.Date(2026, 6, 15, 12, 0, 0, 0, time.Local)

	// 会话缺失 -> ErrKeyNotFound
	if _, err := LoadSession(store); !errors.Is(err, core.ErrKeyNotFound) {
		t.Fatalf("absent session err = %v, want ErrKeyNotFound", err)
	}
	if err := SaveSession(store, now, map[string]string{SessionCookie: "TOKEN_A"}); err != nil {
		t.Fatalf("SaveSession failed: %v", err)
	}
	cookies, err := LoadSession(store)
	if err != nil || cookies[SessionCookie] != "TOKEN_A" {
		t.Fatalf("LoadSession = %v, %v", cookies, err)
	}
	// 版本不匹配 -> 3003
	_ = store.Put(SessionStoreKey, []byte(`{"version":99,"cookies":{"ASP.NET_SessionId":"X"}}`))
	if _, err := LoadSession(store); model.CodeOf(err) != model.CodeSnapshotMissing {
		t.Fatalf("session version mismatch err = %v, want 3003", err)
	}
	if err := ClearSession(store); err != nil {
		t.Fatalf("ClearSession failed: %v", err)
	}

	// 快照缺失 -> ErrSnapshotAbsent
	if _, err := LoadSnapshot(store); !errors.Is(err, ErrSnapshotAbsent) {
		t.Fatalf("absent snapshot err = %v, want ErrSnapshotAbsent", err)
	}

	snap := &Snapshot{
		Version:  SnapshotVersion,
		SyncedAt: now,
		Loans:    []model.LibraryLoan{{Barcode: "BC1", Title: "书一"}},
		History:  []model.LibraryBorrowHistoryItem{},
		Shelves:  []model.LibraryShelf{{ID: "S1", Name: "书架一"}},
	}
	if err := SaveSnapshot(store, snap); err != nil {
		t.Fatalf("SaveSnapshot failed: %v", err)
	}
	raw, _ := store.Get(SnapshotStoreKey)
	if strings.Contains(string(raw), SessionCookie) || strings.Contains(string(raw), "TOKEN_A") {
		t.Fatalf("snapshot must not contain session cookie: %s", string(raw))
	}
	loaded, err := LoadSnapshot(store)
	if err != nil || len(loaded.Loans) != 1 || loaded.Shelves[0].Items == nil {
		t.Fatalf("LoadSnapshot = %+v, %v", loaded, err)
	}

	// 版本不匹配 -> 3003（非 ErrSnapshotAbsent）
	_ = store.Put(SnapshotStoreKey, []byte(`{"version":2,"syncedAt":"2026-06-15T12:00:00+08:00","loans":[],"history":[],"shelves":[]}`))
	_, err = LoadSnapshot(store)
	if model.CodeOf(err) != model.CodeSnapshotMissing || errors.Is(err, ErrSnapshotAbsent) {
		t.Fatalf("snapshot version mismatch err = %v, want 3003 (not ErrSnapshotAbsent)", err)
	}

	// 损坏 JSON -> 3003
	_ = store.Put(SnapshotStoreKey, []byte(`{bad json`))
	if _, err := LoadSnapshot(store); model.CodeOf(err) != model.CodeSnapshotMissing {
		t.Fatalf("corrupt snapshot err = %v, want 3003", err)
	}

	// 内容不完整（缺少 shelves） -> 3003
	incomplete, _ := json.Marshal(map[string]any{"version": 1, "syncedAt": now, "loans": []any{}, "history": []any{}})
	_ = store.Put(SnapshotStoreKey, incomplete)
	if _, err := LoadSnapshot(store); model.CodeOf(err) != model.CodeSnapshotMissing {
		t.Fatalf("incomplete snapshot err = %v, want 3003", err)
	}
}

func TestQueryLoansAndShelves(t *testing.T) {
	// 选取本地时间 2026-06-15 23:30，确保按本地日历日而非 UTC 计算剩余天数。
	now := time.Date(2026, 6, 15, 23, 30, 0, 0, time.Local)
	snap := &Snapshot{
		Version:  SnapshotVersion,
		SyncedAt: now,
		Loans: []model.LibraryLoan{
			{Barcode: "BC3", Title: "未来到期", BorrowDate: "2026-05-20", DueDate: "2026-06-20", RenewRefcode: "R3"},
			{Barcode: "BC1", Title: "已逾期书", BorrowDate: "2026-05-01", DueDate: "2026-06-12"},
			{Barcode: "BC2", Title: "今天到期", BorrowDate: "2026-05-15", DueDate: "2026-06-15", RenewRefcode: "R2"},
			{Barcode: "BC4", Title: "无日期书", BorrowDate: "2026-05-10", DueDate: ""},
		},
		History: []model.LibraryBorrowHistoryItem{
			{Barcode: "H1", Title: "旧历史", BorrowDate: "2025-10-01", ReturnDate: "2025-10-20", BranchName: "白云书库"},
			{Barcode: "H2", Title: "新历史Python", BorrowDate: "2026-03-01", ReturnDate: "2026-03-20", BranchName: "清远开架书库2"},
		},
		Shelves: []model.LibraryShelf{
			{
				ID: "S1", Name: "早建书架", CreatedAt: "2026-01-01",
				Items: []model.LibraryShelfItem{
					{ItemID: "I2", BookRefcode: "B2", Title: "Z书", CallNo: "TP312/2"},
					{ItemID: "I1", BookRefcode: "B1", Title: "A书Python", CallNo: "TP312/1"},
				},
			},
			{
				ID: "S2", Name: "新建书架", CreatedAt: "2026-05-01",
				Items: []model.LibraryShelfItem{},
			},
		},
	}

	rep := QueryLoans(snap, now, "")
	if rep.LoanCount != 4 || rep.HistoryCount != 2 {
		t.Fatalf("unexpected counts: %+v", rep)
	}
	// 排序：到期日升序（逾期最前，空日期最后）
	if rep.Loans[0].Barcode != "BC1" || rep.Loans[1].Barcode != "BC2" ||
		rep.Loans[2].Barcode != "BC3" || rep.Loans[3].Barcode != "BC4" {
		t.Fatalf("unexpected loan order: %+v", rep.Loans)
	}
	if rep.Loans[0].DaysRemaining == nil || *rep.Loans[0].DaysRemaining != -3 || !rep.Loans[0].Overdue {
		t.Fatalf("BC1 days/overdue wrong: %+v", rep.Loans[0])
	}
	if rep.Loans[1].DaysRemaining == nil || *rep.Loans[1].DaysRemaining != 0 || rep.Loans[1].Overdue {
		t.Fatalf("BC2 days/overdue wrong: %+v", rep.Loans[1])
	}
	if rep.Loans[2].DaysRemaining == nil || *rep.Loans[2].DaysRemaining != 5 || rep.Loans[2].Overdue || !rep.Loans[2].Renewable {
		t.Fatalf("BC3 days/overdue wrong: %+v", rep.Loans[2])
	}
	if rep.Loans[3].DaysRemaining != nil || rep.Loans[3].Overdue {
		t.Fatalf("BC4 empty dueDate should have nil daysRemaining: %+v", rep.Loans[3])
	}
	// 历史排序：借阅日降序
	if rep.History[0].Barcode != "H2" || rep.History[1].Barcode != "H1" {
		t.Fatalf("unexpected history order: %+v", rep.History)
	}

	// 关键字筛选
	filtered := QueryLoans(snap, now, "python")
	if filtered.LoanCount != 0 || filtered.HistoryCount != 1 || filtered.History[0].Barcode != "H2" {
		t.Fatalf("unexpected keyword filter result: %+v", filtered)
	}

	// 书架查询与排序：创建日期降序，架内按题名升序
	shRep := QueryShelves(snap, "")
	if shRep.ShelfCount != 2 || shRep.Shelves[0].ID != "S2" || shRep.Shelves[1].ID != "S1" {
		t.Fatalf("unexpected shelf order: %+v", shRep)
	}
	if shRep.Shelves[1].Items[0].ItemID != "I1" || shRep.Shelves[1].Items[1].ItemID != "I2" {
		t.Fatalf("unexpected shelf items order: %+v", shRep.Shelves[1].Items)
	}

	shFiltered := QueryShelves(snap, "python")
	if shFiltered.ShelfCount != 1 || shFiltered.Shelves[0].ID != "S1" || len(shFiltered.Shelves[0].Items) != 1 {
		t.Fatalf("unexpected filtered shelves: %+v", shFiltered)
	}
}

func TestLooksLikeLibraryLoginPageRegression(t *testing.T) {
	const (
		sess         = "VALID_SESS"
		sharedChrome = `<div class="top_nav"><a href="/WDTSG/Login">读者登录</a><a href="/WDTSG/xgmm">修改密码</a></div>` +
			`<script>function guard(){ if (!CheckLogin()) { location.href = "/WDTSG/Login"; } }</script>`
	)
	wrapPersonalCenter := func(content string) string {
		return `<html><body>` + sharedChrome + `<td id="usercentertd1">个人中心</td>` + content + `</body></html>`
	}

	// 1. 已登录个人中心页（dqjy / jyls / wdsj / wdsjmx）同时含 #usercentertd1、/WDTSG/Login 脚本与「读者登录」/「修改密码」，
	//    Sync 全链路必须成功，不得误判为 3002。
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		ck, _ := r.Cookie(SessionCookie)
		if ck == nil || ck.Value != sess {
			http.Redirect(w, r, LoginPagePath, http.StatusFound)
			return
		}
		switch r.URL.Path {
		case LoansPath:
			_, _ = w.Write([]byte(wrapPersonalCenter(`
<table>
  <tr><th>序号</th><th>条码号</th><th>题名</th><th>责任者</th><th>借阅日期</th><th>应还时间</th><th>已续借次数</th><th>操作</th></tr>
  <tr><th>1</th><td>BC001</td><td><a href="/SJXQ/sjxq?refcode=B001">编译原理</a></td><td>作者A</td><td>2026-05-01</td><td>2026-06-20</td><td>0</td><td><a onclick="xj('R001')">续借</a></td></tr>
</table>`)))
		case HistoryPath:
			_, _ = w.Write([]byte(wrapPersonalCenter(`
<table>
  <tr><th>序号</th><th>条码号</th><th>题名</th><th>责任者</th><th>借阅日期</th><th>归还日期</th><th>馆藏地</th></tr>
  <tr><th>1</th><td>HB001</td><td><a href="/SJXQ/sjxq?refcode=B101">操作系统</a></td><td>作者C</td><td>2026-01-05</td><td>2026-02-01</td><td>清远开架书库2</td></tr>
</table>
<div class="pagelist">页码：<b>1</b>/<b>1</b>页</div>`)))
		case ShelvesPath:
			_, _ = w.Write([]byte(wrapPersonalCenter(`
<table>
  <tr><th>序号</th><th>书架名称</th><th>书目数</th><th>创建日期</th><th>备注</th><th>操作</th></tr>
  <tr><th>1</th><td><a href="/WDTSG/wdsjmx?bsrefcode=S001">技术书单</a></td><td>1</td><td>2026-05-20</td><td>常用参考</td><td><a onclick="edit('S001')">编辑</a></td></tr>
</table>`)))
		case ShelfItemsPath:
			_, _ = w.Write([]byte(wrapPersonalCenter(`
<table>
  <tr><th>序号</th><th>题名</th><th>责任者</th><th>出版社</th><th>出版年</th><th>索书号</th><th>操作</th></tr>
  <tr><th>1</th><td><a href="/SJXQ/sjxq?refcode=B001">编译原理</a></td><td>作者A</td><td>机械工业出版社</td><td>2021</td><td>TP314/12</td><td><a onclick="del('I001')">删除</a></td></tr>
</table>
<div class="pagelist">页码：<b>1</b>/<b>1</b>页</div>`)))
		default:
			http.NotFound(w, r)
		}
	}))
	defer srv.Close()

	now := time.Date(2026, 6, 15, 10, 30, 0, 0, time.Local)
	cli := NewClient(newTestHTTPClient(), porttest.NewFakeClock(now), srv.URL)
	cli.SetCookies(map[string]string{SessionCookie: sess})

	snap, err := cli.Sync(context.Background())
	if err != nil {
		t.Fatalf("Sync on realistic personal center HTML failed: %v", err)
	}
	if len(snap.Loans) != 1 || len(snap.History) != 1 || len(snap.Shelves) != 1 || len(snap.Shelves[0].Items) != 1 {
		t.Fatalf("unexpected sync result: %+v", snap)
	}

	// 2. 不含 usercentertd1 但含 location.href = "/WDTSG/Login" 与「读者登录」/「修改密码」的已登录页，同样不得误判 3002。
	noSidebarSrv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		_, _ = w.Write([]byte(`<html><body>` + sharedChrome + `
<table>
  <tr><th>序号</th><th>条码号</th><th>题名</th><th>责任者</th><th>借阅日期</th><th>应还时间</th><th>已续借次数</th><th>操作</th></tr>
</table></body></html>`))
	}))
	defer noSidebarSrv.Close()

	noSidebarCli := NewClient(newTestHTTPClient(), porttest.NewFakeClock(now), noSidebarSrv.URL)
	noSidebarCli.SetCookies(map[string]string{SessionCookie: sess})
	loans, err := noSidebarCli.FetchLoans(context.Background())
	if err != nil {
		t.Fatalf("FetchLoans without usercentertd1 should not fail with 3002, got: %v", err)
	}
	if len(loans) != 0 {
		t.Fatalf("expected 0 loans, got %d", len(loans))
	}

	// 3. 真实形态的 /WDTSG/Login 页面（含 newlogin / checkCode / idType）经 200 返回时仍必须判 3002。
	loginCases := []struct {
		name string
		html string
	}{
		{
			name: "full_login_page",
			html: `<html><body><div class="newlogin"><select id="idType"><option value="2">证件号</option></select><input id="checkCode" /></div></body></html>`,
		},
		{
			name: "newlogin_only",
			html: `<html><body><div class="newlogin">读者登录</div></body></html>`,
		},
		{
			name: "checkcode_only",
			html: `<html><body><input name="checkCode" /></body></html>`,
		},
		{
			name: "login_path_and_idtype",
			html: `<html><body><form action="/WDTSG/Login"><select name="idType"></select></form></body></html>`,
		},
	}
	for _, tc := range loginCases {
		t.Run(tc.name, func(t *testing.T) {
			loginSrv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
				_, _ = w.Write([]byte(tc.html))
			}))
			defer loginSrv.Close()

			loginCli := NewClient(newTestHTTPClient(), porttest.NewFakeClock(now), loginSrv.URL)
			loginCli.SetCookies(map[string]string{SessionCookie: sess})
			if _, err := loginCli.FetchLoans(context.Background()); model.CodeOf(err) != model.CodeSessionExpired {
				t.Fatalf("case %s: FetchLoans err = %v, want 3002", tc.name, err)
			}
		})
	}
}
