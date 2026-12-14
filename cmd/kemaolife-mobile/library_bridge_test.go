package kemaolife

import (
	"encoding/json"
	"errors"
	"fmt"
	"net/http"
	"net/http/httptest"
	"path/filepath"
	"strings"
	"sync"
	"sync/atomic"
	"testing"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/grades"
	"github.com/EchoPing07/kemaolife/internal/core/library"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/timetable"
)

func TestLibraryOpsViaMobileBridge(t *testing.T) {
	var (
		httpHits atomic.Int64
		stateMu  sync.Mutex
		renewed  bool
		shelves  = []struct {
			id      string
			name    string
			remark  string
			created string
		}{
			{id: "SH01", name: "常读", remark: "专业书", created: "2026-10-01"},
		}
		shelfItems = map[string][]struct {
			itemID  string
			refcode string
			title   string
		}{
			"SH01": {
				{itemID: "IT01", refcode: "B100", title: "算法导论"},
			},
		}
	)

	hasLibSession := func(r *http.Request) bool {
		c, err := r.Cookie(library.SessionCookie)
		return err == nil && c.Value == "lib-sess-1"
	}

	mux := http.NewServeMux()
	mux.HandleFunc(library.HotKeywordsPath, func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		fmt.Fprint(w, `<div class="his_hot_s"><a attr="算法">算法&nbsp;&nbsp;(查询120次)</a><a attr="历史">历史&nbsp;&nbsp;(查询80次)</a></div>`)
	})
	mux.HandleFunc(library.SearchPath, func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		fmt.Fprint(w, `
<div class="book_list_info">
  <img src="http://113.57.8.87:10018/requestroot/getfmbyis.ashx?isbn=9787111407010" />
  <h3><span>中文图书</span><a href="/SJXQ/sjxq?refcode=B100">1.算法导论</a> TP301/1</h3>
  <p>馆藏复本：3<br>可借复本：2</p>
  <p>作者甲 著</p>
  <p>机械工业出版社 2020</p>
</div>
<div class="pagelist">页码：<b>1</b>/<b>2</b>页</div>`)
	})
	mux.HandleFunc(library.DetailPath, func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		fmt.Fprint(w, `
<div class="typeBox">中文图书 浏览：99次</div>
<img id="myimg" src="http://113.57.8.87:10018/requestroot/getfmbyis.ashx?isbn=9787111407010" />
<ul id="marc11">
  <li><span>题名：</span><i>算法导论</i></li>
  <li><span>责任者：</span><i>作者甲</i></li>
  <li><span>出版社</span><i>机械工业出版社</i></li>
  <li><span>出版年：</span><i>2020</i></li>
  <li><span>标准号：</span><i>9787111407010</i></li>
  <li><span>索书号：</span><i>TP301/1</i></li>
</ul>`)
	})
	mux.HandleFunc(library.HoldingsPath, func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		fmt.Fprint(w, `[{"SEARCHCODE":"TP301/1","BARCODE":"BC1001","MAGAZINENUM":"","BRANCHNAME":"白云校区图书馆","SHFNUM":"A1-02","STATE":"可借","LTZT":"在馆","LTLX":"中文图书"}]`)
	})
	mux.HandleFunc(library.LoginWindowPath, func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		action := r.URL.Query().Get("action")
		if r.Method == http.MethodPost {
			_ = r.ParseForm()
			if action == "" {
				action = r.Form.Get("action")
			}
		}
		switch action {
		case "login":
			http.SetCookie(w, &http.Cookie{Name: library.SessionCookie, Value: "lib-sess-1", Path: "/"})
			w.WriteHeader(http.StatusOK)
		case "getLoading":
			if hasLibSession(r) {
				fmt.Fprint(w, "1")
			} else {
				fmt.Fprint(w, "0")
			}
		default:
			w.WriteHeader(http.StatusOK)
		}
	})
	mux.HandleFunc(library.LoansPath, func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		if !hasLibSession(r) {
			http.Redirect(w, r, library.LoginPagePath, http.StatusFound)
			return
		}
		if r.URL.Query().Get("action") == "xj" {
			stateMu.Lock()
			renewed = true
			stateMu.Unlock()
			w.WriteHeader(http.StatusOK)
			return
		}
		stateMu.Lock()
		cnt := 0
		if renewed {
			cnt = 1
		}
		stateMu.Unlock()
		fmt.Fprintf(w, `<table><tr><th>1</th><td>BC1001</td><td><a href="/SJXQ/sjxq?refcode=B100">算法导论</a></td><td>作者甲</td><td>2026-11-01</td><td>2026-12-31</td><td>%d</td><td><a onclick="xj('RN01')">续借</a></td></tr></table>`, cnt)
	})
	mux.HandleFunc(library.HistoryPath, func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		if !hasLibSession(r) {
			http.Redirect(w, r, library.LoginPagePath, http.StatusFound)
			return
		}
		fmt.Fprint(w, `<table><tr><th>1</th><td>BC0999</td><td><a href="/SJXQ/sjxq?refcode=B099">计算机网络</a></td><td>作者乙</td><td>2026-09-01</td><td>2026-09-20</td><td>白云校区图书馆</td></tr></table><div class="pagelist">页码：<b>1</b>/<b>1</b>页</div>`)
	})
	mux.HandleFunc(library.ShelvesPath, func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		if !hasLibSession(r) {
			http.Redirect(w, r, library.LoginPagePath, http.StatusFound)
			return
		}
		if r.Method == http.MethodPost {
			_ = r.ParseForm()
			stateMu.Lock()
			switch r.Form.Get("action") {
			case "add":
				shelves = append(shelves, struct {
					id      string
					name    string
					remark  string
					created string
				}{id: "SH02", name: r.Form.Get("name"), remark: r.Form.Get("cment"), created: "2026-12-10"})
			case "edit":
				for i := range shelves {
					if shelves[i].id == r.Form.Get("refcode") {
						shelves[i].name = r.Form.Get("name")
						shelves[i].remark = r.Form.Get("cment")
					}
				}
			case "del":
				target := r.Form.Get("refcode")
				kept := shelves[:0]
				for _, sh := range shelves {
					if sh.id != target {
						kept = append(kept, sh)
					}
				}
				shelves = kept
				delete(shelfItems, target)
			}
			stateMu.Unlock()
			w.WriteHeader(http.StatusOK)
			return
		}
		stateMu.Lock()
		var b strings.Builder
		b.WriteString(`<table>`)
		for i, sh := range shelves {
			cnt := len(shelfItems[sh.id])
			fmt.Fprintf(&b, `<tr><th>%d</th><td><a href="/WDTSG/wdsjmx?bsrefcode=%s">%s</a></td><td>%d</td><td>%s</td><td>%s</td><td><a onclick="edit('%s')">编辑</a><a onclick="del('%s')">删除</a></td></tr>`,
				i+1, sh.id, sh.name, cnt, sh.created, sh.remark, sh.id, sh.id)
		}
		b.WriteString(`</table>`)
		stateMu.Unlock()
		fmt.Fprint(w, b.String())
	})
	mux.HandleFunc(library.ShelfItemsPath, func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		if !hasLibSession(r) {
			http.Redirect(w, r, library.LoginPagePath, http.StatusFound)
			return
		}
		bsID := r.URL.Query().Get("bsrefcode")
		if r.Method == http.MethodPost {
			_ = r.ParseForm()
			if r.Form.Get("action") == "del" {
				target := r.Form.Get("refcode")
				stateMu.Lock()
				list := shelfItems[bsID]
				kept := list[:0]
				for _, it := range list {
					if it.itemID != target {
						kept = append(kept, it)
					}
				}
				shelfItems[bsID] = kept
				stateMu.Unlock()
			}
			w.WriteHeader(http.StatusOK)
			return
		}
		stateMu.Lock()
		var b strings.Builder
		b.WriteString(`<table>`)
		for i, it := range shelfItems[bsID] {
			fmt.Fprintf(&b, `<tr><th>%d</th><td><a href="/SJXQ/sjxq?refcode=%s">%s</a></td><td>作者甲</td><td>出版社</td><td>2020</td><td>TP301/1</td><td><a onclick="del('%s')">删除</a></td></tr>`,
				i+1, it.refcode, it.title, it.itemID)
		}
		b.WriteString(`</table><div class="pagelist">页码：<b>1</b>/<b>1</b>页</div>`)
		stateMu.Unlock()
		fmt.Fprint(w, b.String())
	})
	mux.HandleFunc(library.InsertShelfPath, func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		_ = r.ParseForm()
		sid := r.Form.Get("sjRefcode")
		bcode := r.Form.Get("refcode")
		stateMu.Lock()
		shelfItems[sid] = append(shelfItems[sid], struct {
			itemID  string
			refcode string
			title   string
		}{itemID: "IT02", refcode: bcode, title: "新收藏书目"})
		stateMu.Unlock()
		w.WriteHeader(http.StatusOK)
	})

	srv := httptest.NewServer(mux)
	defer srv.Close()

	// 1. 无图书馆凭据时 probe 返回 ok:true + data.ok:false + code=3001。
	s0 := testSession(t, initConfig{CustomerCode: "3126"})
	s0.deps.LibraryBaseURL = srv.URL
	s0.deps.HTTP = localHTTPDoer{}
	probeNoCred := decode(t, Call(`{"op":"library.probe"}`))
	if probeNoCred["ok"] != true {
		t.Fatalf("library.probe 必须回结构化成功信封: %v", probeNoCred)
	}
	pData := probeNoCred["data"].(map[string]any)
	if pData["ok"] != false || int(pData["code"].(float64)) != 3001 {
		t.Fatalf("无凭据 library.probe 应回 data.ok=false code=3001: %v", pData)
	}

	// 2. 配置独立图书馆凭据（教务为空，验证解耦）。
	s := testSession(t, initConfig{
		LibraryUser:     "<学号>",
		LibraryPassword: "<密码>",
	})
	s.deps.LibraryBaseURL = srv.URL
	s.deps.HTTP = localHTTPDoer{}

	// 2.1 library.branches (0 requests)
	hitsBefore := httpHits.Load()
	brEnv := decode(t, Call(`{"op":"library.branches"}`))
	if httpHits.Load() != hitsBefore {
		t.Fatal("library.branches 不应发网络请求")
	}
	if brEnv["ok"] != true {
		t.Fatalf("library.branches 失败: %v", brEnv)
	}
	branches := brEnv["data"].(map[string]any)["branches"].([]any)
	if len(branches) == 0 {
		t.Fatal("library.branches 不能为空")
	}

	// 2.2 library.hotwords
	hwEnv := decode(t, Call(`{"op":"library.hotwords"}`))
	if hwEnv["ok"] != true {
		t.Fatalf("library.hotwords 失败: %v", hwEnv)
	}
	hwItems := hwEnv["data"].(map[string]any)["items"].([]any)
	if len(hwItems) != 2 {
		t.Fatalf("hotwords len = %d, want 2", len(hwItems))
	}

	// 2.3 library.search
	searchEnv := decode(t, Call(`{"op":"library.search","keyword":"算法","field":"title","availableOnly":true,"page":1,"pageSize":20}`))
	if searchEnv["ok"] != true {
		t.Fatalf("library.search 失败: %v", searchEnv)
	}
	searchData := searchEnv["data"].(map[string]any)
	if int(searchData["totalPages"].(float64)) != 2 || len(searchData["items"].([]any)) != 1 {
		t.Fatalf("searchData = %v", searchData)
	}

	// 2.4 library.detail
	detEnv := decode(t, Call(`{"op":"library.detail","refcode":"B100"}`))
	if detEnv["ok"] != true {
		t.Fatalf("library.detail 失败: %v", detEnv)
	}
	detData := detEnv["data"].(map[string]any)
	if detData["title"] != "算法导论" || len(detData["holdings"].([]any)) != 1 {
		t.Fatalf("detailData = %v", detData)
	}

	// 2.5 library.probe 成功
	probeOK := decode(t, Call(`{"op":"library.probe"}`))
	if probeOK["ok"] != true || probeOK["data"].(map[string]any)["ok"] != true {
		t.Fatalf("library.probe 应成功: %v", probeOK)
	}

	// 2.6 同步前 library.loans / library.shelves 回 3001
	absentLoans := decode(t, Call(`{"op":"library.loans"}`))
	if absentLoans["ok"] != false || int(absentLoans["error"].(map[string]any)["code"].(float64)) != 3001 {
		t.Fatalf("无快照 library.loans 应回 3001: %v", absentLoans)
	}
	absentShelves := decode(t, Call(`{"op":"library.shelves"}`))
	if absentShelves["ok"] != false || int(absentShelves["error"].(map[string]any)["code"].(float64)) != 3001 {
		t.Fatalf("无快照 library.shelves 应回 3001: %v", absentShelves)
	}

	// 2.7 library.sync
	syncEnv := decode(t, Call(`{"op":"library.sync"}`))
	if syncEnv["ok"] != true || syncEnv["syncedAt"] == "" {
		t.Fatalf("library.sync 失败: %v", syncEnv)
	}
	syncData := syncEnv["data"].(map[string]any)
	if int(syncData["loanCount"].(float64)) != 1 || int(syncData["shelfCount"].(float64)) != 1 {
		t.Fatalf("syncData = %v", syncData)
	}

	// 2.8 library.loans & library.shelves (CacheOnly, 0 requests, stale:false)
	hitsBeforeCache := httpHits.Load()
	loansEnv := decode(t, Call(`{"op":"library.loans"}`))
	shelvesEnv := decode(t, Call(`{"op":"library.shelves"}`))
	if httpHits.Load() != hitsBeforeCache {
		t.Fatal("library.loans / library.shelves 不得发网络请求")
	}
	if loansEnv["ok"] != true || loansEnv["stale"] != false || loansEnv["syncedAt"] == "" {
		t.Fatalf("library.loans 信封异常: %v", loansEnv)
	}
	if shelvesEnv["ok"] != true || shelvesEnv["stale"] != false || shelvesEnv["syncedAt"] == "" {
		t.Fatalf("library.shelves 信封异常: %v", shelvesEnv)
	}

	// 2.9 写操作 6 个 op + 回刷一致性
	renewEnv := decode(t, Call(`{"op":"library.loan.renew","refcode":"RN01"}`))
	if renewEnv["ok"] != true || renewEnv["syncedAt"] == "" {
		t.Fatalf("library.loan.renew 失败: %v", renewEnv)
	}
	if renewEnv["data"].(map[string]any)["action"] != library.ActionRenew {
		t.Errorf("renew action = %v", renewEnv["data"])
	}

	createEnv := decode(t, Call(`{"op":"library.shelf.create","name":"新书架","remark":"备注"}`))
	if createEnv["ok"] != true || createEnv["syncedAt"] == "" {
		t.Fatalf("library.shelf.create 失败: %v", createEnv)
	}
	updateEnv := decode(t, Call(`{"op":"library.shelf.update","shelfId":"SH02","name":"已改名","remark":"新备注"}`))
	if updateEnv["ok"] != true || updateEnv["syncedAt"] == "" {
		t.Fatalf("library.shelf.update 失败: %v", updateEnv)
	}
	addEnv := decode(t, Call(`{"op":"library.shelf.addBook","shelfId":"SH02","bookRefcode":"B200"}`))
	if addEnv["ok"] != true || addEnv["syncedAt"] == "" {
		t.Fatalf("library.shelf.addBook 失败: %v", addEnv)
	}
	remEnv := decode(t, Call(`{"op":"library.shelf.removeBook","shelfId":"SH02","itemId":"IT02"}`))
	if remEnv["ok"] != true || remEnv["syncedAt"] == "" {
		t.Fatalf("library.shelf.removeBook 失败: %v", remEnv)
	}
	delEnv := decode(t, Call(`{"op":"library.shelf.delete","shelfId":"SH02"}`))
	if delEnv["ok"] != true || delEnv["syncedAt"] == "" {
		t.Fatalf("library.shelf.delete 失败: %v", delEnv)
	}

	// 2.10 损坏快照返回 3003
	if err := s.deps.Store.Put(library.SnapshotStoreKey, []byte(`{"version":999}`)); err != nil {
		t.Fatal(err)
	}
	corruptLoans := decode(t, Call(`{"op":"library.loans"}`))
	if corruptLoans["ok"] != false || int(corruptLoans["error"].(map[string]any)["code"].(float64)) != 3003 {
		t.Fatalf("损坏图书馆快照应回 3003: %v", corruptLoans)
	}
}

// 验证教务与图书馆清理严格隔离：
// - resetSnapshot=true 不得清图书馆数据；
// - resetLibrarySnapshot=true 只清图书馆快照与会话，不动教务/成绩快照；
// - resetLibrarySession=true 只清 library/session，保留 library/snapshot。
func TestInitResetLibraryIsolation(t *testing.T) {
	dir := filepath.ToSlash(t.TempDir())
	resetTimeZoneForTest()
	t.Cleanup(func() { resetTimeZoneForTest() })

	first, _ := json.Marshal(initConfig{CacheDir: dir})
	if env := decode(t, Init(string(first))); env["ok"] != true {
		t.Fatalf("Init 失败: %v", env)
	}
	s := currentSession()
	now := time.Date(2026, 12, 10, 12, 0, 0, 0, time.Local)

	// 写入教务快照 + 成绩快照 + 图书馆快照 + 图书馆会话。
	if err := timetable.SaveSnapshot(s.deps.Store, &timetable.Snapshot{
		Version:     timetable.SnapshotVersion,
		SyncedAt:    now,
		Week1Monday: model.Date{Year: 2026, Month: 8, Day: 31},
		SlotTimes:   []string{"08:30~10:00"},
		LastWeek:    16,
	}); err != nil {
		t.Fatal(err)
	}
	if err := grades.SaveSnapshot(s.deps.Store, &grades.Snapshot{
		Version:  grades.SnapshotVersion,
		SyncedAt: now,
		Summary:  model.GradeSummary{CourseCount: 1, TotalCredits: 2, GPA: 3.5},
		Items:    []model.GradeItem{},
	}); err != nil {
		t.Fatal(err)
	}
	if err := library.SaveSnapshot(s.deps.Store, &library.Snapshot{
		Version:  library.SnapshotVersion,
		SyncedAt: now,
		Loans:    []model.LibraryLoan{},
		History:  []model.LibraryBorrowHistoryItem{},
		Shelves:  []model.LibraryShelf{},
	}); err != nil {
		t.Fatal(err)
	}
	if err := library.SaveSession(s.deps.Store, now, map[string]string{
		library.SessionCookie: "lib-sess-keep",
	}); err != nil {
		t.Fatal(err)
	}

	// 1. resetSnapshot=true（换教务账号）：教务清空，图书馆快照与会话必须保留。
	eduReset, _ := json.Marshal(initConfig{CacheDir: dir, ResetSnapshot: true})
	if env := decode(t, Init(string(eduReset))); env["ok"] != true {
		t.Fatalf("resetSnapshot Init 失败: %v", env)
	}
	s2 := currentSession()
	if env := decode(t, Call(`{"op":"timetable.week"}`)); env["ok"] != false {
		t.Fatalf("课表快照应已清除: %v", env)
	}
	if env := decode(t, Call(`{"op":"library.loans"}`)); env["ok"] != true {
		t.Fatalf("resetSnapshot 不得清除图书馆快照: %v", env)
	}
	if _, err := library.LoadSession(s2.deps.Store); err != nil {
		t.Fatalf("resetSnapshot 不得清除图书馆会话: %v", err)
	}

	// 2. 重新写入教务快照后执行 resetLibrarySession=true：只清 library/session，保留 library/snapshot。
	if err := timetable.SaveSnapshot(s2.deps.Store, &timetable.Snapshot{
		Version:     timetable.SnapshotVersion,
		SyncedAt:    now,
		Week1Monday: model.Date{Year: 2026, Month: 8, Day: 31},
		SlotTimes:   []string{"08:30~10:00"},
		LastWeek:    16,
	}); err != nil {
		t.Fatal(err)
	}
	libSessReset, _ := json.Marshal(initConfig{CacheDir: dir, ResetLibrarySession: true})
	if env := decode(t, Init(string(libSessReset))); env["ok"] != true {
		t.Fatalf("resetLibrarySession Init 失败: %v", env)
	}
	s3 := currentSession()
	if _, err := library.LoadSession(s3.deps.Store); !errors.Is(err, core.ErrKeyNotFound) {
		t.Errorf("resetLibrarySession 应清除 library/session, got err=%v", err)
	}
	if env := decode(t, Call(`{"op":"library.loans"}`)); env["ok"] != true {
		t.Fatalf("resetLibrarySession 不应清除 library/snapshot: %v", env)
	}

	// 3. resetLibrarySnapshot=true：清除图书馆快照与会话，教务快照必须保留。
	if err := library.SaveSession(s3.deps.Store, now, map[string]string{
		library.SessionCookie: "lib-sess-2",
	}); err != nil {
		t.Fatal(err)
	}
	libFullReset, _ := json.Marshal(initConfig{CacheDir: dir, ResetLibrarySnapshot: true})
	if env := decode(t, Init(string(libFullReset))); env["ok"] != true {
		t.Fatalf("resetLibrarySnapshot Init 失败: %v", env)
	}
	s4 := currentSession()
	if env := decode(t, Call(`{"op":"library.loans"}`)); env["ok"] != false ||
		int(env["error"].(map[string]any)["code"].(float64)) != 3001 {
		t.Fatalf("resetLibrarySnapshot 应清除 library/snapshot 并回 3001: %v", env)
	}
	if _, err := library.LoadSession(s4.deps.Store); !errors.Is(err, core.ErrKeyNotFound) {
		t.Errorf("resetLibrarySnapshot 应清除 library/session, got err=%v", err)
	}
	if env := decode(t, Call(`{"op":"timetable.week"}`)); env["ok"] != true {
		t.Fatalf("resetLibrarySnapshot 不得清除课表快照: %v", env)
	}
}

func TestGenerationStoreRejectsStaleLibraryWrite(t *testing.T) {
	old := testSession(t, initConfig{})
	_ = testSession(t, initConfig{})

	if err := old.deps.Store.Put(library.SnapshotStoreKey, []byte("stale")); err == nil {
		t.Fatal("旧会话仍能写图书馆快照")
	}
	if err := old.deps.Store.Put(library.SessionStoreKey, []byte("stale")); err == nil {
		t.Fatal("旧会话仍能写图书馆会话")
	}
}
