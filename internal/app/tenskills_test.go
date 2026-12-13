package app_test

import (
	"context"
	"fmt"
	"io"
	"net/http"
	"net/http/httptest"
	"net/url"
	"strings"
	"sync"
	"sync/atomic"
	"testing"
	"time"

	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core/jwauth"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/porttest"
	"github.com/EchoPing07/kemaolife/internal/core/tenskills"
)

type fakeTenSkillsServer struct {
	srv         *httptest.Server
	client      *fakeDoer
	loginCount  atomic.Int32
	userMsgHits atomic.Int32
	validSess   string
	userMsgHook func(w http.ResponseWriter, r *http.Request) bool
}

func newFakeTenSkillsServer(t *testing.T) *fakeTenSkillsServer {
	t.Helper()

	f := &fakeTenSkillsServer{
		validSess: "sxqn-sess-1",
	}
	mux := http.NewServeMux()
	mux.HandleFunc(tenskills.CASLogoutPath, func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusOK)
	})
	mux.HandleFunc(tenskills.CASLoginPath, func(w http.ResponseWriter, r *http.Request) {
		if r.Method == http.MethodGet {
			_, _ = io.WriteString(w, `<form><input id="__VIEWSTATE" value="vs"/><input id="__VIEWSTATEGENERATOR" value="vg"/><input id="__EVENTVALIDATION" value="ev"/><input name="signupInputUserName"/><input name="signupInputPassword"/></form>`)
			return
		}
		_ = r.ParseForm()
		if r.Form.Get(tenskills.CASFieldUser) != testAccount || r.Form.Get(tenskills.CASFieldPass) != testPass {
			_, _ = io.WriteString(w, `<title>统一身份认证平台</title><input name="signupInputUserName"/>`)
			return
		}
		f.loginCount.Add(1)
		http.SetCookie(w, &http.Cookie{Name: tenskills.CASSessionCookie, Value: "cas-1", Path: "/"})
		http.Redirect(w, r, "/cas_server/AicLogin?ticket=ST-TS-1", http.StatusFound)
	})
	mux.HandleFunc("/cas_server/AicLogin", func(w http.ResponseWriter, r *http.Request) {
		http.SetCookie(w, &http.Cookie{Name: tenskills.PortalSessionCookie, Value: "portal-1", Path: "/"})
		http.Redirect(w, r, tenskills.PortalHomePath, http.StatusFound)
	})
	mux.HandleFunc(tenskills.PortalHomePath, func(w http.ResponseWriter, r *http.Request) {
		_, _ = io.WriteString(w, `<html><body>门户首页</body></html>`)
	})
	mux.HandleFunc("/xsgl/xs/index/ilogin/slogin.aspx", func(w http.ResponseWriter, r *http.Request) {
		_, _ = fmt.Fprintf(w, `<html><head><meta http-equiv="refresh" content="0;URL=%s/SXQN1/api/login/Page_Load?sid=%s&amp;ticket=TK-1"/></head></html>`, f.srv.URL, url.QueryEscape(testAccount))
	})
	mux.HandleFunc("/SXQN1/api/login/Page_Load", func(w http.ResponseWriter, r *http.Request) {
		http.SetCookie(w, &http.Cookie{Name: tenskills.SessionCookie, Value: f.validSess, Path: "/"})
		http.Redirect(w, r, "../../studentSide/index.html", http.StatusFound)
	})
	mux.HandleFunc("/SXQN1/studentSide/index.html", func(w http.ResponseWriter, r *http.Request) {
		_, _ = io.WriteString(w, `<html><body>学生端</body></html>`)
	})
	mux.HandleFunc(tenskills.UserMsgPath, func(w http.ResponseWriter, r *http.Request) {
		f.userMsgHits.Add(1)
		if f.userMsgHook != nil && f.userMsgHook(w, r) {
			return
		}
		if ck, err := r.Cookie(tenskills.SessionCookie); err != nil || ck.Value != f.validSess {
			w.WriteHeader(http.StatusUnauthorized)
			_, _ = io.WriteString(w, `{"code":"1001","msg":"登录超时"}`)
			return
		}
		_, _ = fmt.Fprintf(w, `{"code":"200","msg":"ok","data":{"id":"<GUID>","cardNum":%q,"userName":"<姓名>"}}`, testAccount)
	})
	mux.HandleFunc(tenskills.SchoolReportDetailPath, func(w http.ResponseWriter, r *http.Request) {
		if ck, err := r.Cookie(tenskills.SessionCookie); err != nil || ck.Value != f.validSess {
			w.WriteHeader(http.StatusUnauthorized)
			return
		}
		_, _ = io.WriteString(w, `{
			"code": 200,
			"msg": "ok",
			"data": {
				"baseScore": 100,
				"totalScore": 148.5,
				"schoolSort": "80/5000",
				"dy": {"bonus": 36, "deduction": 0, "total": 36, "scoreLine": 32, "warning": "已满足置换学分",
				       "sxqnDetails": [{"type":"德育","boOrde":"加分","name":"志愿服务","activity":"校庆服务","score":4}]},
				"zy": {"bonus": 28, "deduction": 0, "total": 28, "scoreLine": 32, "warning": "还差4分",
				       "sxqnDetails": [{"type":"智育","boOrde":"加分","name":"技能竞赛","activity":"省赛","score":8}]},
				"ty": {"bonus": 32, "deduction": 0, "total": 32, "scoreLine": 32, "warning": "已满足置换学分", "sxqnDetails": []},
				"my": {"bonus": 20.5, "deduction": 0, "total": 20.5, "scoreLine": 32, "warning": "还差11.5分", "sxqnDetails": []},
				"ly": {"bonus": 32, "deduction": 0, "total": 32, "scoreLine": 32, "warning": "已满足置换学分", "sxqnDetails": []}
			}
		}`)
	})
	mux.HandleFunc(tenskills.WarningMsgPath, func(w http.ResponseWriter, r *http.Request) {
		_, _ = io.WriteString(w, `{"code":200,"data":{"msg":"截止<b>2026-12-10</b>，同班级已完成<b>10</b>人（<b>30%</b>），尚未完成的积分：<b>智育</b>还差<b>4</b>分。"}}`)
	})
	mux.HandleFunc(tenskills.BxDetailPath, func(w http.ResponseWriter, r *http.Request) {
		_, _ = io.WriteString(w, `{
			"code":"200",
			"count":1,
			"data":[
				{"类型":"德育","五育十项":"一次奉献","活动或比赛":"志愿行动","明细":"奉献达标","级别":"校级","获奖奖项":"优秀","分值":4,"获奖时间":"2026-10-01 12:00:00","数据来源":"系统"}
			]
		}`)
	})

	f.srv = httptest.NewServer(mux)
	t.Cleanup(f.srv.Close)
	f.client = &fakeDoer{client: &http.Client{}}
	return f
}

func seedTenSkillsSnapshot(t *testing.T, store *porttest.MemStore) {
	t.Helper()
	snap := &tenskills.Snapshot{
		Version:  tenskills.SnapshotVersion,
		SyncedAt: time.Date(2026, 12, 9, 18, 0, 0, 0, time.Local),
		Summary: model.TenSkillsSummary{
			BaseScore:   100,
			TotalScore:  140,
			MetCount:    3,
			ModuleCount: 5,
			Modules: []model.TenSkillsModule{
				{Key: "dy", Name: "德育", Total: 34, ScoreLine: 32, Met: true},
				{Key: "zy", Name: "智育", Total: 28, ScoreLine: 32, Met: false, Deficit: 4},
			},
		},
		RegularCount:  1,
		RequiredCount: 1,
		Items: []model.TenSkillsItem{
			{Kind: tenskills.KindRegular, Module: "德育", Direction: "加分", Name: "旧志愿项", Score: 3},
			{Kind: tenskills.KindRequired, Module: "智育", Name: "旧必修项", Score: 2},
		},
	}
	if err := tenskills.SaveSnapshot(store, snap); err != nil {
		t.Fatal(err)
	}
}

func TestSyncTenSkillsSessionReuseAndAutoReloginOn3002(t *testing.T) {
	clock := testClock()
	deps, store, _ := testDeps(clock)
	fake := newFakeTenSkillsServer(t)
	deps.HTTP = fake.client
	deps.CASBaseURL = fake.srv.URL

	// 1. 首次同步：走 CAS 登录并保存快照与 sxqn/session。
	res, err := app.SyncTenSkills(context.Background(), deps, testConfig())
	if err != nil {
		t.Fatalf("SyncTenSkills: %v", err)
	}
	if res.TotalScore != 148.5 || res.BaseScore != 100 || res.MetCount != 3 || res.RegularCount != 2 || res.RequiredCount != 1 {
		t.Errorf("TenSkillsSyncResult = %+v", res)
	}
	if fake.loginCount.Load() != 1 {
		t.Fatalf("首次同步 loginCount = %d, want 1", fake.loginCount.Load())
	}

	// 2. 二次同步：复用 sxqn/session，不再触发 CAS 登录。
	if _, err := app.SyncTenSkills(context.Background(), deps, testConfig()); err != nil {
		t.Fatalf("二次 SyncTenSkills: %v", err)
	}
	if fake.loginCount.Load() != 1 {
		t.Errorf("复用会话不应触发 CAS 登录, loginCount = %d", fake.loginCount.Load())
	}

	// 3. 模拟会话失效（返回 401 -> 3002）：自动重登一次并成功。
	if err := tenskills.SaveSession(store, clock.Now(), map[string]string{
		tenskills.SessionCookie: "expired-sess",
	}); err != nil {
		t.Fatal(err)
	}
	if _, err := app.SyncTenSkills(context.Background(), deps, testConfig()); err != nil {
		t.Fatalf("3002 自动重登失败: %v", err)
	}
	if fake.loginCount.Load() != 2 {
		t.Errorf("失效后应自动重登一次, loginCount = %d, want 2", fake.loginCount.Load())
	}
}

func TestGetTenSkillsRefreshFirstFallbackAndCacheOnlySemantics(t *testing.T) {
	clock := testClock()
	deps, store, _ := testDeps(clock)
	spy := &countingFailHTTP{}
	deps.HTTP = spy

	// 1. 非法筛选参数在 RefreshFirst / CacheOnly 均直接报 2001 且不发网络请求。
	for _, f := range []app.TenSkillsFilter{
		{Module: "不存在模块"},
		{Kind: "invalid-kind"},
	} {
		if _, err := app.GetTenSkills(context.Background(), deps, testConfig(), f, app.RefreshFirst); model.CodeOf(err) != model.CodeInvalidArgument {
			t.Errorf("filter %+v RefreshFirst code = %d, want 2001", f, model.CodeOf(err))
		}
		if _, err := app.GetTenSkills(context.Background(), deps, testConfig(), f, app.CacheOnly); model.CodeOf(err) != model.CodeInvalidArgument {
			t.Errorf("filter %+v CacheOnly code = %d, want 2001", f, model.CodeOf(err))
		}
	}
	if spy.calls != 0 {
		t.Fatalf("非法筛选参数不应发请求, calls = %d", spy.calls)
	}
	if _, err := app.GetTenSkills(context.Background(), deps, testConfig(), app.TenSkillsFilter{}, app.CacheOption(99)); model.CodeOf(err) != model.CodeInvalidArgument {
		t.Errorf("非法 CacheOption code = %d, want 2001", model.CodeOf(err))
	}

	// 2. CacheOnly 无快照 -> 3001（引导刷新），0 请求。
	_, err := app.GetTenSkills(context.Background(), deps, testConfig(), app.TenSkillsFilter{}, app.CacheOnly)
	if model.CodeOf(err) != model.CodeCredentialMissing {
		t.Errorf("无快照 code = %d, want 3001", model.CodeOf(err))
	}
	if !strings.Contains(model.MessageOf(err), "请先刷新一次") {
		t.Errorf("无快照提示不符: %q", model.MessageOf(err))
	}
	if spy.calls != 0 {
		t.Errorf("CacheOnly 不应发请求, calls = %d", spy.calls)
	}

	// 3. CacheOnly 损坏快照 / 版本不匹配 -> 保留 3003。
	if err := store.Put(tenskills.SnapshotStoreKey, []byte("{bad")); err != nil {
		t.Fatal(err)
	}
	if _, err := app.GetTenSkills(context.Background(), deps, testConfig(), app.TenSkillsFilter{}, app.CacheOnly); model.CodeOf(err) != model.CodeSnapshotMissing {
		t.Errorf("损坏快照 code = %d, want 3003", model.CodeOf(err))
	}
	if err := tenskills.SaveSnapshot(store, &tenskills.Snapshot{
		Version:  tenskills.SnapshotVersion + 1,
		SyncedAt: clock.Now(),
		Items:    []model.TenSkillsItem{},
		Summary:  model.TenSkillsSummary{Modules: []model.TenSkillsModule{}},
	}); err != nil {
		t.Fatal(err)
	}
	if _, err := app.GetTenSkills(context.Background(), deps, testConfig(), app.TenSkillsFilter{}, app.CacheOnly); model.CodeOf(err) != model.CodeSnapshotMissing {
		t.Errorf("版本不匹配 code = %d, want 3003", model.CodeOf(err))
	}

	// 4. RefreshFirst 断网且无有效快照 -> 返回网络错误 4001。
	if err := tenskills.ClearSnapshot(store); err != nil {
		t.Fatal(err)
	}
	if _, err := app.GetTenSkills(context.Background(), deps, testConfig(), app.TenSkillsFilter{}, app.RefreshFirst); model.CodeOf(err) != model.CodeNetworkDown {
		t.Errorf("无快照断网 code = %d, want 4001", model.CodeOf(err))
	}

	// 5. RefreshFirst 断网但有旧快照 -> 回落旧快照并标 Stale=true。
	seedTenSkillsSnapshot(t, store)
	staleRes, err := app.GetTenSkills(context.Background(), deps, testConfig(), app.TenSkillsFilter{Module: "德育"}, app.RefreshFirst)
	if err != nil {
		t.Fatalf("有旧快照时 RefreshFirst 不应失败: %v", err)
	}
	if !staleRes.Stale {
		t.Error("断网回落时 Stale 必须为 true")
	}
	if len(staleRes.Report.Items) != 1 || staleRes.Report.Items[0].Name != "旧志愿项" {
		t.Errorf("旧快照筛选结果不对: %+v", staleRes.Report)
	}

	// 6. CacheOnly 有快照：不需要 HTTP 端口，Stale 恒 false，支持 kind 筛选。
	deps.HTTP = nil
	cachedRes, err := app.GetTenSkills(context.Background(), deps, testConfig(), app.TenSkillsFilter{Kind: tenskills.KindRequired}, app.CacheOnly)
	if err != nil {
		t.Fatalf("CacheOnly 查询失败: %v", err)
	}
	if cachedRes.Stale {
		t.Error("CacheOnly Stale 必须为 false")
	}
	if cachedRes.Report.RequiredCount != 1 || cachedRes.Report.RegularCount != 0 || len(cachedRes.Report.Items) != 1 {
		t.Errorf("kind=required 筛选不对: %+v", cachedRes.Report)
	}

	// 7. ClearTenSkillsData 同时清理 snapshot 与 session。
	if err := tenskills.SaveSession(store, clock.Now(), map[string]string{tenskills.SessionCookie: "s1"}); err != nil {
		t.Fatal(err)
	}
	if err := app.ClearTenSkillsData(store); err != nil {
		t.Fatalf("ClearTenSkillsData: %v", err)
	}
	if _, err := app.GetTenSkills(context.Background(), deps, testConfig(), app.TenSkillsFilter{}, app.CacheOnly); model.CodeOf(err) != model.CodeCredentialMissing {
		t.Errorf("清理后 GetTenSkills CacheOnly code = %d, want 3001", model.CodeOf(err))
	}
	if _, err := tenskills.LoadSession(store); err == nil {
		t.Error("清理后 sxqn/session 应已清空")
	}
}

// 验证进程内 CAS 登录互斥锁：并发触发教务与十项全能登录时严格串行，不会因 /cas_server/logout 互踢或死锁，
// 且等待锁期间支持 ctx 取消。
func TestCASLoginMutexSerializesConcurrentJWAndTenSkillsAndRespectsCancel(t *testing.T) {
	var inLogin atomic.Int32
	var overlapDetected atomic.Bool
	loginStarted := make(chan struct{}, 2)
	releaseFirst := make(chan struct{})

	var casSrv, jsbSrv *httptest.Server

	jsbMux := http.NewServeMux()
	jsbMux.HandleFunc("/jsxsd/", func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Query().Get("ticket") != "" {
			http.SetCookie(w, &http.Cookie{Name: jwauth.SessionCookie, Value: "sess-1"})
			http.SetCookie(w, &http.Cookie{Name: jwauth.ServerCookie, Value: "srv-1"})
			http.Redirect(w, r, "/jsxsd/framework/xsMainV.htmlx", http.StatusFound)
			return
		}
		w.WriteHeader(http.StatusNotFound)
	})
	jsbMux.HandleFunc("/jsxsd/framework/xsMainV.htmlx", func(w http.ResponseWriter, r *http.Request) {
		_, _ = io.WriteString(w, `<html><body><div class="jsxsd">教务首页</div></body></html>`)
	})
	jsbMux.HandleFunc("/jsxsd/framework/mainV_index_loadkb.htmlx", func(w http.ResponseWriter, r *http.Request) {
		_, _ = io.WriteString(w, fakeAnchorHTML)
	})
	jsbMux.HandleFunc("/jsxsd/xskb/xskb_list.do", func(w http.ResponseWriter, r *http.Request) {
		_, _ = io.WriteString(w, fakeCoursesJSON)
	})
	jsbSrv = httptest.NewServer(jsbMux)
	t.Cleanup(jsbSrv.Close)

	casMux := http.NewServeMux()
	casMux.HandleFunc(tenskills.CASLogoutPath, func(w http.ResponseWriter, r *http.Request) {
		// 若已有另一条登录链路正在进行，说明互斥失效。
		if inLogin.Load() > 0 {
			overlapDetected.Store(true)
		}
		w.WriteHeader(http.StatusOK)
	})
	casMux.HandleFunc(tenskills.CASLoginPath, func(w http.ResponseWriter, r *http.Request) {
		if r.Method == http.MethodGet {
			if cur := inLogin.Add(1); cur > 1 {
				overlapDetected.Store(true)
			}
			select {
			case loginStarted <- struct{}{}:
			default:
			}
			<-releaseFirst
			_, _ = io.WriteString(w, `<form><input id="__VIEWSTATE" value="vs"/><input id="__VIEWSTATEGENERATOR" value="vg"/><input id="__EVENTVALIDATION" value="ev"/><input name="signupInputUserName"/><input name="signupInputPassword"/></form>`)
			return
		}
		defer inLogin.Add(-1)
		service := r.URL.Query().Get("service")
		if strings.Contains(service, "AicLogin") {
			http.Redirect(w, r, "/cas_server/AicLogin?ticket=ST-TS-LOCK", http.StatusFound)
			return
		}
		http.Redirect(w, r, jsbSrv.URL+"/jsxsd/?ticket=ST-JW-LOCK", http.StatusFound)
	})
	casMux.HandleFunc("/cas_server/AicLogin", func(w http.ResponseWriter, r *http.Request) {
		http.SetCookie(w, &http.Cookie{Name: tenskills.PortalSessionCookie, Value: "portal-lock", Path: "/"})
		http.Redirect(w, r, tenskills.PortalHomePath, http.StatusFound)
	})
	casMux.HandleFunc(tenskills.PortalHomePath, func(w http.ResponseWriter, r *http.Request) {
		_, _ = io.WriteString(w, `<html><body>门户首页</body></html>`)
	})
	casMux.HandleFunc("/xsgl/xs/index/ilogin/slogin.aspx", func(w http.ResponseWriter, r *http.Request) {
		_, _ = fmt.Fprintf(w, `<html><head><meta http-equiv="refresh" content="0;URL=%s/SXQN1/api/login/Page_Load?sid=%s&amp;ticket=TK-LOCK"/></head></html>`, casSrv.URL, url.QueryEscape(testAccount))
	})
	casMux.HandleFunc("/SXQN1/api/login/Page_Load", func(w http.ResponseWriter, r *http.Request) {
		http.SetCookie(w, &http.Cookie{Name: tenskills.SessionCookie, Value: "sxqn-lock", Path: "/"})
		http.Redirect(w, r, "../../studentSide/index.html", http.StatusFound)
	})
	casMux.HandleFunc("/SXQN1/studentSide/index.html", func(w http.ResponseWriter, r *http.Request) {
		_, _ = io.WriteString(w, `<html><body>ok</body></html>`)
	})
	casMux.HandleFunc(tenskills.UserMsgPath, func(w http.ResponseWriter, r *http.Request) {
		_, _ = fmt.Fprintf(w, `{"code":"200","data":{"cardNum":%q}}`, testAccount)
	})
	casMux.HandleFunc(tenskills.SchoolReportDetailPath, func(w http.ResponseWriter, r *http.Request) {
		_, _ = io.WriteString(w, `{"code":200,"data":{"baseScore":100,"totalScore":100,"dy":{"total":32,"scoreLine":32},"zy":{"total":32,"scoreLine":32},"ty":{"total":32,"scoreLine":32},"my":{"total":32,"scoreLine":32},"ly":{"total":32,"scoreLine":32}}}`)
	})
	casMux.HandleFunc(tenskills.WarningMsgPath, func(w http.ResponseWriter, r *http.Request) {
		_, _ = io.WriteString(w, `{"code":200,"data":{"msg":""}}`)
	})
	casMux.HandleFunc(tenskills.BxDetailPath, func(w http.ResponseWriter, r *http.Request) {
		_, _ = io.WriteString(w, `{"code":"200","count":0,"data":[]}`)
	})
	casSrv = httptest.NewServer(casMux)
	t.Cleanup(casSrv.Close)

	clock := testClock()
	deps1, _, _ := testDeps(clock)
	deps1.HTTP = &fakeDoer{client: &http.Client{}}
	deps1.CASBaseURL = casSrv.URL
	deps1.JSBBaseURL = jsbSrv.URL

	deps2, _, _ := testDeps(clock)
	deps2.HTTP = &fakeDoer{client: &http.Client{}}
	deps2.CASBaseURL = casSrv.URL
	deps2.JSBBaseURL = jsbSrv.URL

	var wg sync.WaitGroup
	var err1, err2 error

	wg.Add(1)
	go func() {
		defer wg.Done()
		_, err1 = app.SyncTimetable(context.Background(), deps1, testConfig())
	}()

	// 等第一条登录真正进入 CAS 临界区后再并发发起第二条与一条会取消的请求。
	<-loginStarted

	// 验证 ctx 取消的请求不会死等在 CAS 锁上。
	cancelCtx, cancel := context.WithTimeout(context.Background(), 40*time.Millisecond)
	defer cancel()
	_, cancelErr := app.SyncTenSkills(cancelCtx, deps2, testConfig())
	if cancelErr == nil {
		t.Fatal("已取消的 ctx 在等待 CAS 锁时应返回错误")
	}

	// 启动第二条正常的并发同步，然后放行。
	wg.Add(1)
	go func() {
		defer wg.Done()
		_, err2 = app.SyncTenSkills(context.Background(), deps2, testConfig())
	}()

	close(releaseFirst)
	wg.Wait()

	if err1 != nil {
		t.Fatalf("并发 SyncTimetable 失败: %v", err1)
	}
	if err2 != nil {
		t.Fatalf("并发 SyncTenSkills 失败: %v", err2)
	}
	if overlapDetected.Load() {
		t.Error("检测到教务与十项全能并发重叠进入 CAS 登录临界区")
	}
}
