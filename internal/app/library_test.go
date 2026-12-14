package app

import (
	"context"
	"fmt"
	"net/http"
	"net/http/httptest"
	"strings"
	"sync"
	"sync/atomic"
	"testing"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/library"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/porttest"
)

type testLibHTTP struct {
	follow  *http.Client
	noRedir *http.Client
}

func newTestLibHTTP() *testLibHTTP {
	return &testLibHTTP{
		follow: &http.Client{Timeout: 5 * time.Second},
		noRedir: &http.Client{
			Timeout: 5 * time.Second,
			CheckRedirect: func(*http.Request, []*http.Request) error {
				return http.ErrUseLastResponse
			},
		},
	}
}

func (c *testLibHTTP) Do(req *http.Request) (*http.Response, error) {
	return c.follow.Do(req)
}

func (c *testLibHTTP) DoNoRedirect(req *http.Request) (*http.Response, error) {
	return c.noRedir.Do(req)
}

// fakeLibraryServer 在内存中模拟完整 OPAC 服务端状态（会话过期、续借与书架 CRUD）。
type fakeLibraryServer struct {
	mu           sync.Mutex
	validSession string
	loginCount   atomic.Int32
	renewed      bool
	shelves      []model.LibraryShelf
	nextShelfID  int
	nextItemID   int
}

func newFakeLibraryServer() (*fakeLibraryServer, *httptest.Server) {
	f := &fakeLibraryServer{
		validSession: "SESS_1",
		nextShelfID:  2,
		nextItemID:   2,
		shelves: []model.LibraryShelf{
			{
				ID:        "S1",
				Name:      "默认书架",
				CreatedAt: "2026-05-01",
				Remark:    "初始备注",
				Items: []model.LibraryShelfItem{
					{ItemID: "I1", BookRefcode: "B100", Title: "初始图书", Author: "作者甲", Publisher: "测试社", PubYear: "2024", CallNo: "TP312/1"},
				},
			},
		},
	}

	srv := httptest.NewServer(http.HandlerFunc(f.serve))
	return f, srv
}

func (f *fakeLibraryServer) expireSession() {
	f.mu.Lock()
	defer f.mu.Unlock()
	f.validSession = fmt.Sprintf("SESS_%d", f.loginCount.Load()+100)
}

func (f *fakeLibraryServer) isAuthed(r *http.Request) bool {
	ck, err := r.Cookie(library.SessionCookie)
	if err != nil || ck == nil {
		return false
	}
	f.mu.Lock()
	defer f.mu.Unlock()
	return ck.Value == f.validSession
}

func (f *fakeLibraryServer) serve(w http.ResponseWriter, r *http.Request) {
	if !strings.Contains(r.Header.Get("User-Agent"), "Mozilla/5.0") {
		http.Redirect(w, r, library.MobileIndexPath, http.StatusFound)
		return
	}

	switch r.URL.Path {
	case library.HotKeywordsPath:
		_, _ = w.Write([]byte(`<div class="his_hot_s"><a attr="Python">Python (查询88次)</a></div>`))
		return
	case library.SearchPath:
		_, _ = w.Write([]byte(`
<div class="book_list_info">
  <div class="bookface"><img src="http://113.57.8.87:10018/requestroot/getfmbyis.ashx?isbn=978-7-121-00001-0"></div>
  <h3><span>专著</span><a target="_blank" href="/SJXQ/sjxq?refcode=B100">1.测试编程指南</a>&nbsp;&nbsp;TP312/1</h3>
  <p><span>馆藏复本：2<br>可借复本：1</span>示例作者<br/>示例出版社&nbsp;&nbsp;2025</p>
</div>
<div class="pagelist">页码：<b>1</b>/<b>1</b>页</div>`))
		return
	case library.DetailPath:
		_, _ = w.Write([]byte(`
<div class="typeBox">文献类型：<strong>专著</strong> 浏览次数：<strong>5</strong></div>
<ul id="marc11"><li><span>题名:</span><i>测试编程指南</i></li><li><span>出版社</span><i>示例出版社</i></li></ul>
<span id="totalCount">3</span>`))
		return
	case library.HoldingsPath:
		_, _ = w.Write([]byte(`[{"SEARCHCODE":"TP312/1","BARCODE":"BC100","MAGAZINENUM":"-","BRANCHNAME":"清远开架书库2","SHFNUM":"-","STATE":"可借","LTZT":"在馆","LTLX":"中文图书"}]`))
		return
	case library.LoginWindowPath:
		if r.Method == http.MethodGet && r.URL.Query().Get("action") == "getLoading" {
			if f.isAuthed(r) {
				_, _ = w.Write([]byte("1"))
			} else {
				_, _ = w.Write([]byte("0"))
			}
			return
		}
		if r.Method == http.MethodPost {
			_ = r.ParseForm()
			wantUser, _ := library.EncryptCredential("LIBUSER")
			wantPass, _ := library.EncryptCredential("LibPass123")
			if r.Form.Get("username") == wantUser && r.Form.Get("password") == wantPass && r.Form.Get("idType") == "1" {
				n := f.loginCount.Add(1)
				f.mu.Lock()
				f.validSession = fmt.Sprintf("SESS_NEW_%d", n)
				val := f.validSession
				f.mu.Unlock()
				http.SetCookie(w, &http.Cookie{Name: library.SessionCookie, Value: val, Path: "/"})
				return
			}
			_, _ = w.Write([]byte("密码错误"))
			return
		}
	}

	// /SJXQ/insertMySJ 复现未登录返回 200 "" 的协议陷阱
	if r.URL.Path == library.InsertShelfPath {
		if !f.isAuthed(r) {
			return
		}
		_ = r.ParseForm()
		sid := r.Form.Get("sjRefcode")
		bcode := r.Form.Get("refcode")
		f.mu.Lock()
		for i := range f.shelves {
			if f.shelves[i].ID == sid {
				id := fmt.Sprintf("I%d", f.nextItemID)
				f.nextItemID++
				f.shelves[i].Items = append(f.shelves[i].Items, model.LibraryShelfItem{
					ItemID:      id,
					BookRefcode: bcode,
					Title:       "新收藏书-" + bcode,
					CallNo:      "TP312/99",
				})
				break
			}
		}
		f.mu.Unlock()
		return
	}

	// 受保护页面未登录 302 -> /WDTSG/Login
	if !f.isAuthed(r) {
		http.Redirect(w, r, library.LoginPagePath, http.StatusFound)
		return
	}

	switch r.URL.Path {
	case library.LoansPath:
		if r.URL.Query().Get("action") == "xj" {
			f.mu.Lock()
			f.renewed = true
			f.mu.Unlock()
			return
		}
		f.mu.Lock()
		due := "2026-06-20"
		renewCount := 0
		actionCell := `<a onclick="xj('R100')">续借</a>`
		if f.renewed {
			due = "2026-07-20"
			renewCount = 1
			actionCell = `已续借`
		}
		f.mu.Unlock()
		_, _ = fmt.Fprintf(w, `
<table>
  <tr><th>序号</th><th>条码号</th><th>题名</th><th>责任者</th><th>借阅日期</th><th>应还时间</th><th>已续借次数</th><th>操作</th></tr>
  <tr><th>1</th><td>BC100</td><td><a href="/SJXQ/sjxq?refcode=B100">测试编程指南</a></td><td>示例作者</td><td>2026-05-20</td><td>%s</td><td>%d</td><td>%s</td></tr>
</table>`, due, renewCount, actionCell)
	case library.HistoryPath:
		_, _ = w.Write([]byte(`
<table>
  <tr><th>序号</th><th>条码号</th><th>题名</th><th>责任者</th><th>借阅日期</th><th>归还日期</th><th>馆藏地</th></tr>
  <tr><th>1</th><td>BC099</td><td><a href="/SJXQ/sjxq?refcode=B099">历史图书</a></td><td>作者乙</td><td>2026-01-10</td><td>2026-02-01</td><td>白云书库</td></tr>
</table>
<div class="pagelist">页码：<b>1</b>/<b>1</b>页</div>`))
	case library.ShelvesPath:
		if r.Method == http.MethodPost {
			_ = r.ParseForm()
			f.mu.Lock()
			switch r.Form.Get("action") {
			case "add":
				id := fmt.Sprintf("S%d", f.nextShelfID)
				f.nextShelfID++
				f.shelves = append(f.shelves, model.LibraryShelf{
					ID: id, Name: r.Form.Get("name"), Remark: r.Form.Get("cment"), CreatedAt: "2026-06-15",
				})
			case "edit":
				for i := range f.shelves {
					if f.shelves[i].ID == r.Form.Get("refcode") {
						f.shelves[i].Name = r.Form.Get("name")
						f.shelves[i].Remark = r.Form.Get("cment")
					}
				}
			case "del":
				out := make([]model.LibraryShelf, 0, len(f.shelves))
				for _, s := range f.shelves {
					if s.ID != r.Form.Get("refcode") {
						out = append(out, s)
					}
				}
				f.shelves = out
			}
			f.mu.Unlock()
			return
		}
		f.mu.Lock()
		var sb strings.Builder
		sb.WriteString(`<table><tr><th>序号</th><th>书架名称</th><th>书目数</th><th>创建日期</th><th>备注</th><th>操作</th></tr>`)
		for i, s := range f.shelves {
			fmt.Fprintf(&sb, `<tr><th>%d</th><td><a href="/WDTSG/wdsjmx?bsrefcode=%s">%s</a></td><td>%d</td><td>%s</td><td>%s</td><td><a onclick="edit('%s')">编辑</a><a onclick="del('%s')">删除</a></td></tr>`,
				i+1, s.ID, s.Name, len(s.Items), s.CreatedAt, s.Remark, s.ID, s.ID)
		}
		sb.WriteString(`</table>`)
		f.mu.Unlock()
		_, _ = w.Write([]byte(sb.String()))
	case library.ShelfItemsPath:
		sid := r.URL.Query().Get("bsrefcode")
		if r.Method == http.MethodPost {
			_ = r.ParseForm()
			if r.Form.Get("action") == "del" {
				itemID := r.Form.Get("refcode")
				f.mu.Lock()
				for i := range f.shelves {
					if f.shelves[i].ID == sid {
						out := make([]model.LibraryShelfItem, 0, len(f.shelves[i].Items))
						for _, it := range f.shelves[i].Items {
							if it.ItemID != itemID {
								out = append(out, it)
							}
						}
						f.shelves[i].Items = out
					}
				}
				f.mu.Unlock()
			}
			return
		}
		f.mu.Lock()
		var sb strings.Builder
		sb.WriteString(`<table><tr><th>序号</th><th>题名</th><th>责任者</th><th>出版社</th><th>出版年</th><th>索书号</th><th>操作</th></tr>`)
		for _, s := range f.shelves {
			if s.ID != sid {
				continue
			}
			for i, it := range s.Items {
				fmt.Fprintf(&sb, `<tr><th>%d</th><td><a href="/SJXQ/sjxq?refcode=%s">%s</a></td><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td><a onclick="del('%s')">删除</a></td></tr>`,
					i+1, it.BookRefcode, it.Title, it.Author, it.Publisher, it.PubYear, it.CallNo, it.ItemID)
			}
		}
		sb.WriteString(`</table><div class="pagelist">页码：<b>1</b>/<b>1</b>页</div>`)
		f.mu.Unlock()
		_, _ = w.Write([]byte(sb.String()))
	default:
		http.NotFound(w, r)
	}
}

func TestPublicLibraryUseCasesWithoutCredentials(t *testing.T) {
	if got := ListLibraryBranches(); len(got) != 40 {
		t.Fatalf("ListLibraryBranches len = %d, want 40", len(got))
	}

	_, srv := newFakeLibraryServer()
	defer srv.Close()

	// 公开查询不要求 Store、Clock 或凭据
	deps := Deps{
		HTTP:           newTestLibHTTP(),
		LibraryBaseURL: srv.URL,
	}
	ctx := context.Background()

	hot, err := GetLibraryHotKeywords(ctx, deps)
	if err != nil || len(hot) != 1 || hot[0].Keyword != "Python" {
		t.Fatalf("GetLibraryHotKeywords = %+v, %v", hot, err)
	}

	searchRes, err := SearchLibraryBooks(ctx, deps, LibrarySearchQuery{Keyword: "测试"})
	if err != nil || len(searchRes.Items) != 1 || searchRes.Items[0].Refcode != "B100" {
		t.Fatalf("SearchLibraryBooks = %+v, %v", searchRes, err)
	}

	detail, err := GetLibraryBookDetail(ctx, deps, "B100")
	if err != nil || detail.Title != "测试编程指南" || detail.AvailableCopies != 1 {
		t.Fatalf("GetLibraryBookDetail = %+v, %v", detail, err)
	}
}

func TestProbeLibrary(t *testing.T) {
	_, srv := newFakeLibraryServer()
	defer srv.Close()

	store := porttest.NewMemStore()
	deps := Deps{
		Clock:          porttest.NewFakeClock(time.Date(2026, 6, 15, 9, 0, 0, 0, time.Local)),
		HTTP:           newTestLibHTTP(),
		Store:          store,
		LibraryBaseURL: srv.URL,
	}
	ctx := context.Background()

	if err := ProbeLibrary(ctx, deps, model.Config{}); model.CodeOf(err) != model.CodeCredentialMissing {
		t.Fatalf("ProbeLibrary missing creds = %v, want 3001", err)
	}
	if err := ProbeLibrary(ctx, deps, model.Config{LibraryUser: "libuser", LibraryPassword: "wrong"}); model.CodeOf(err) != model.CodeUpstreamRejected {
		t.Fatalf("ProbeLibrary wrong pass = %v, want 4003", err)
	}
	if err := ProbeLibrary(ctx, deps, model.Config{LibraryUser: "libuser", LibraryPassword: "LibPass123"}); err != nil {
		t.Fatalf("ProbeLibrary valid failed: %v", err)
	}
	if cookies, err := library.LoadSession(store); err != nil || cookies[library.SessionCookie] == "" {
		t.Fatalf("ProbeLibrary should persist fresh session: %v, %v", cookies, err)
	}
}

func TestSyncLibraryAndCacheOnlyAndAutoRelogin(t *testing.T) {
	fake, srv := newFakeLibraryServer()
	defer srv.Close()

	now := time.Date(2026, 6, 15, 10, 0, 0, 0, time.Local)
	store := porttest.NewMemStore()
	deps := Deps{
		Clock:          porttest.NewFakeClock(now),
		HTTP:           newTestLibHTTP(),
		Store:          store,
		LibraryBaseURL: srv.URL,
	}
	cfg := model.Config{LibraryUser: "libuser", LibraryPassword: "LibPass123"}
	ctx := context.Background()

	// CacheOnly 无快照 -> 3001（不要求 HTTP）
	cacheDeps := Deps{Clock: deps.Clock, Store: store}
	if _, err := GetLibraryLoans(ctx, cacheDeps, CacheOnly); model.CodeOf(err) != model.CodeCredentialMissing {
		t.Fatalf("GetLibraryLoans absent = %v, want 3001", err)
	}
	if _, err := GetLibraryShelves(ctx, cacheDeps, CacheOnly); model.CodeOf(err) != model.CodeCredentialMissing {
		t.Fatalf("GetLibraryShelves absent = %v, want 3001", err)
	}
	if _, err := GetLibraryLoans(ctx, cacheDeps, RefreshFirst); model.CodeOf(err) != model.CodeInvalidArgument {
		t.Fatalf("GetLibraryLoans RefreshFirst = %v, want 2001", err)
	}

	// 首次同步：触发登录 1 次
	res, err := SyncLibrary(ctx, deps, cfg)
	if err != nil {
		t.Fatalf("SyncLibrary #1 failed: %v", err)
	}
	if res.LoanCount != 1 || res.HistoryCount != 1 || res.ShelfCount != 1 || res.ShelfBookCount != 1 {
		t.Fatalf("unexpected sync result: %+v", res)
	}
	if fake.loginCount.Load() != 1 {
		t.Fatalf("loginCount = %d, want 1", fake.loginCount.Load())
	}

	// 二次同步：复用 library/session，不重新登录
	if _, err := SyncLibrary(ctx, deps, cfg); err != nil {
		t.Fatalf("SyncLibrary #2 failed: %v", err)
	}
	if fake.loginCount.Load() != 1 {
		t.Fatalf("loginCount after session reuse = %d, want 1", fake.loginCount.Load())
	}

	// 会话失效 -> 自动重登一次并成功
	fake.expireSession()
	if _, err := SyncLibrary(ctx, deps, cfg); err != nil {
		t.Fatalf("SyncLibrary #3 after expiry failed: %v", err)
	}
	if fake.loginCount.Load() != 2 {
		t.Fatalf("loginCount after auto-relogin = %d, want 2", fake.loginCount.Load())
	}

	// CacheOnly 读取（HTTP 为 nil，0 请求）
	loansRep, err := GetLibraryLoans(ctx, cacheDeps, CacheOnly)
	if err != nil {
		t.Fatalf("GetLibraryLoans failed: %v", err)
	}
	if loansRep.LoanCount != 1 || loansRep.Loans[0].DaysRemaining == nil || *loansRep.Loans[0].DaysRemaining != 5 || loansRep.Loans[0].Overdue {
		t.Fatalf("unexpected loans report: %+v", loansRep)
	}
	shelvesRep, err := GetLibraryShelves(ctx, cacheDeps, CacheOnly)
	if err != nil || shelvesRep.ShelfCount != 1 || len(shelvesRep.Shelves[0].Items) != 1 {
		t.Fatalf("unexpected shelves report: %+v, %v", shelvesRep, err)
	}

	// 损坏快照 -> 保留 3003（不压成 3001）
	_ = store.Put(library.SnapshotStoreKey, []byte(`{"version":99}`))
	if _, err := GetLibraryLoans(ctx, cacheDeps, CacheOnly); model.CodeOf(err) != model.CodeSnapshotMissing {
		t.Fatalf("corrupt GetLibraryLoans = %v, want 3003", err)
	}
}

func TestLibraryWriteOpsAutoResyncAndClearIsolation(t *testing.T) {
	fake, srv := newFakeLibraryServer()
	defer srv.Close()

	now := time.Date(2026, 6, 15, 11, 0, 0, 0, time.Local)
	store := porttest.NewMemStore()
	deps := Deps{
		Clock:          porttest.NewFakeClock(now),
		HTTP:           newTestLibHTTP(),
		Store:          store,
		LibraryBaseURL: srv.URL,
	}
	cfg := model.Config{LibraryUser: "libuser", LibraryPassword: "LibPass123"}
	ctx := context.Background()

	// 1. 续借 + 自动回刷快照
	act, err := RenewLibraryLoan(ctx, deps, cfg, "R100")
	if err != nil || !act.OK || act.Action != library.ActionRenew || act.SyncedAt == "" {
		t.Fatalf("RenewLibraryLoan = %+v, %v", act, err)
	}
	loans, err := GetLibraryLoans(ctx, Deps{Clock: deps.Clock, Store: store}, CacheOnly)
	if err != nil || loans.Loans[0].DueDate != "2026-07-20" || loans.Loans[0].Renewable {
		t.Fatalf("snapshot not refreshed after renew: %+v, %v", loans, err)
	}

	// 2. 新建书架 + 编辑书架
	act, err = CreateLibraryShelf(ctx, deps, cfg, "考研资料", "2026备考")
	if err != nil || !act.OK || act.Action != library.ActionShelfCreate || act.SyncedAt == "" {
		t.Fatalf("CreateLibraryShelf = %+v, %v", act, err)
	}
	act, err = UpdateLibraryShelf(ctx, deps, cfg, "S2", "考研数学", "更新备注")
	if err != nil || !act.OK || act.Action != library.ActionShelfUpdate {
		t.Fatalf("UpdateLibraryShelf = %+v, %v", act, err)
	}

	// 3. 故意让会话过期，验证 AddBookToLibraryShelf 通过 getLoading=="0" 发现失效、自动重登并真正写入！
	fake.expireSession()
	loginsBefore := fake.loginCount.Load()
	act, err = AddBookToLibraryShelf(ctx, deps, cfg, "S2", "B200")
	if err != nil || !act.OK || act.Action != library.ActionShelfAddBook {
		t.Fatalf("AddBookToLibraryShelf after expiry = %+v, %v", act, err)
	}
	if fake.loginCount.Load() != loginsBefore+1 {
		t.Fatalf("expected auto-relogin on AddBookToLibraryShelf when getLoading==0")
	}
	shelves, err := GetLibraryShelves(ctx, Deps{Clock: deps.Clock, Store: store}, CacheOnly)
	if err != nil || shelves.ShelfCount != 2 {
		t.Fatalf("shelves after addBook = %+v, %v", shelves, err)
	}
	var foundItemID string
	for _, s := range shelves.Shelves {
		if s.ID == "S2" && s.Name == "考研数学" && len(s.Items) == 1 && s.Items[0].BookRefcode == "B200" {
			foundItemID = s.Items[0].ItemID
		}
	}
	if foundItemID == "" {
		t.Fatalf("added book B200 not found in shelf S2: %+v", shelves.Shelves)
	}

	// 4. 移出书架单本书 + 删除书架
	act, err = RemoveBookFromLibraryShelf(ctx, deps, cfg, "S2", foundItemID)
	if err != nil || !act.OK || act.Action != library.ActionShelfRemoveBook {
		t.Fatalf("RemoveBookFromLibraryShelf = %+v, %v", act, err)
	}
	act, err = DeleteLibraryShelf(ctx, deps, cfg, "S2")
	if err != nil || !act.OK || act.Action != library.ActionShelfDelete {
		t.Fatalf("DeleteLibraryShelf = %+v, %v", act, err)
	}
	shelves, err = GetLibraryShelves(ctx, Deps{Clock: deps.Clock, Store: store}, CacheOnly)
	if err != nil || shelves.ShelfCount != 1 {
		t.Fatalf("shelves after delete = %+v, %v", shelves, err)
	}

	// 5. ClearLibraryData 只清图书馆数据，不影响教务/十项全能存储键
	_ = store.Put("jw/session", []byte("keep-jw"))
	_ = store.Put("tenskills/snapshot", []byte("keep-ts"))
	if err := ClearLibraryData(store); err != nil {
		t.Fatalf("ClearLibraryData failed: %v", err)
	}
	if _, err := library.LoadSnapshot(store); err == nil {
		t.Fatal("expected library snapshot to be cleared")
	}
	if _, err := library.LoadSession(store); err == nil {
		t.Fatal("expected library session to be cleared")
	}
	if v, err := store.Get("jw/session"); err != nil || string(v) != "keep-jw" {
		t.Fatalf("ClearLibraryData touched jw/session: %q, %v", string(v), err)
	}
	if v, err := store.Get("tenskills/snapshot"); err != nil || string(v) != "keep-ts" {
		t.Fatalf("ClearLibraryData touched tenskills/snapshot: %q, %v", string(v), err)
	}
}
