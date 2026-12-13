package app_test

import (
	"context"
	"fmt"
	"io"
	"net/http"
	"net/http/httptest"
	"net/url"
	"sync/atomic"
	"testing"
	"time"

	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core/classroom"
	"github.com/EchoPing07/kemaolife/internal/core/jwauth"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/porttest"
	"github.com/EchoPing07/kemaolife/internal/core/timetable"
)

type fakeClassroomSchool struct {
	casURL string
	jsbURL string
	client *fakeDoer

	loginCount     atomic.Int32
	metaHits       atomic.Int32
	buildingsHits  atomic.Int32
	queryHits      atomic.Int32
	lastQueryForm  url.Values
	metaTerm       string
	metaHandler    func(w http.ResponseWriter, r *http.Request)
	queryHandler   func(w http.ResponseWriter, r *http.Request)
	buildingByCamp map[string]string
}

const fakeClassroomMatrix1Slot = `[
	[{"djdymc":"第一大节","jcb1":"01","jcb2":"02","kssj":"08:30","jssj":"10:00"}],
	1,
	7,
	["一","星期一","星期二","星期三","星期四","星期五","星期六","星期日"],
	[
		["教学楼A101", null, "JS001", "(50/50)", "多媒体"],
		["教学楼A202", "<iconpark-icon name=\"shangke\"></iconpark-icon>", "JS002", "(60/60)", "多媒体"],
		["实训楼B301", "", "JS003", "(40/40)", "实训室"]
	],
	1,
	[""],
	"1"
]`

func newFakeClassroomSchool(t *testing.T) *fakeClassroomSchool {
	t.Helper()

	s := &fakeClassroomSchool{
		metaTerm: "2026-2027-1",
		buildingByCamp: map[string]string{
			"23500000000000001": `[{"dm":"BY-B1","dmmc":"白云教学楼"},{"dm":"BY-B2","dmmc":"白云实训楼"}]`,
			"23500000000000002": `[{"dm":"TH-B1","dmmc":"天河综合楼"}]`,
			"24590000000001602": `[{"dm":"QY-B1","dmmc":"清远教学楼"},{"dm":"QY-B2","dmmc":"清远图书馆"}]`,
		},
	}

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
		if !hasFakeSession(r) {
			_, _ = io.WriteString(w, expiredSessionStub)
			return
		}
		_, _ = io.WriteString(w, `<html><body><div class="jsxsd">教务首页</div></body></html>`)
	})
	jsbMux.HandleFunc(classroom.QueryPagePath, func(w http.ResponseWriter, r *http.Request) {
		s.metaHits.Add(1)
		if !hasFakeSession(r) {
			_, _ = io.WriteString(w, expiredSessionStub)
			return
		}
		if s.metaHandler != nil {
			s.metaHandler(w, r)
			return
		}
		_, _ = fmt.Fprintf(w, `<html><body>
<select id="xnxqh"><option value="%s" selected>%s</option></select>
<select id="kbjcmsid"><option value="MODE_TEST_01" selected>标准模式</option></select>
<select id="xqbh">
  <option value="">请选择</option>
  <option value="23500000000000001">白云校区</option>
  <option value="23500000000000002">天河校区</option>
  <option value="24590000000001602">清远校区</option>
</select></body></html>`, s.metaTerm, s.metaTerm)
	})
	jsbMux.HandleFunc(classroom.ProcessAjaxPath, func(w http.ResponseWriter, r *http.Request) {
		s.buildingsHits.Add(1)
		if !hasFakeSession(r) {
			_, _ = io.WriteString(w, expiredSessionStub)
			return
		}
		xqid := r.URL.Query().Get("xqid")
		payload, ok := s.buildingByCamp[xqid]
		if !ok {
			payload = `[]`
		}
		_, _ = io.WriteString(w, payload)
	})
	jsbMux.HandleFunc(classroom.QueryMatrixPath, func(w http.ResponseWriter, r *http.Request) {
		s.queryHits.Add(1)
		if !hasFakeSession(r) {
			_, _ = io.WriteString(w, expiredSessionStub)
			return
		}
		if s.queryHandler != nil {
			s.queryHandler(w, r)
			return
		}
		body, _ := io.ReadAll(r.Body)
		s.lastQueryForm, _ = url.ParseQuery(string(body))
		_, _ = io.WriteString(w, fakeClassroomMatrix1Slot)
	})

	jsb := httptest.NewServer(jsbMux)
	t.Cleanup(jsb.Close)

	casMux := http.NewServeMux()
	casMux.HandleFunc("/cas_server/logout", func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusOK)
	})
	casMux.HandleFunc("/cas_server/login", func(w http.ResponseWriter, r *http.Request) {
		if r.Method == http.MethodGet {
			_, _ = io.WriteString(w, `<title>统一身份认证平台</title>
<form><input id="__VIEWSTATE" value="vs"/><input id="__VIEWSTATEGENERATOR" value="vg"/><input id="__EVENTVALIDATION" value="ev"/>
<input name="signupInputUserName"/><input name="signupInputPassword"/></form>`)
			return
		}
		_ = r.ParseForm()
		if r.Form.Get(timetable.CASFieldUser) != testAccount || r.Form.Get(timetable.CASFieldPass) != testPass {
			_, _ = io.WriteString(w, `<title>统一身份认证平台</title><input name="signupInputUserName"/>`)
			return
		}
		s.loginCount.Add(1)
		http.Redirect(w, r, jsb.URL+"/jsxsd/?ticket=ST-CR-1", http.StatusFound)
	})

	cas := httptest.NewServer(casMux)
	t.Cleanup(cas.Close)

	s.casURL = cas.URL
	s.jsbURL = jsb.URL
	s.client = &fakeDoer{client: &http.Client{}}
	return s
}

func TestGetClassroomMetaCacheHitForceRefreshAndTermMerge(t *testing.T) {
	clock := porttest.NewFakeClock(time.Date(2026, 11, 5, 8, 45, 0, 0, time.Local))
	deps, store, _ := testDeps(clock)
	fake := newFakeClassroomSchool(t)
	deps.HTTP = fake.client
	deps.CASBaseURL = fake.casURL
	deps.JSBBaseURL = fake.jsbURL

	// 1. 首次拉取：走 CAS 登录并缓存 classroom/meta 与 jw/session。
	meta, err := app.GetClassroomMeta(context.Background(), deps, testConfig(), false)
	if err != nil {
		t.Fatalf("GetClassroomMeta: %v", err)
	}
	if meta.Term != "2026-2027-1" || meta.PeriodModeID != "MODE_TEST_01" || len(meta.Campuses) != 3 {
		t.Fatalf("meta = %+v", meta)
	}
	if fake.metaHits.Load() != 1 || fake.loginCount.Load() != 1 {
		t.Fatalf("metaHits=%d loginCount=%d", fake.metaHits.Load(), fake.loginCount.Load())
	}

	// 写入一个教学楼缓存，验证同 term 强刷会保留已有 BuildingsByCampus。
	bList, err := app.GetClassroomBuildings(context.Background(), deps, testConfig(), "24590000000001602", false)
	if err != nil {
		t.Fatalf("GetClassroomBuildings: %v", err)
	}
	if len(bList.Buildings) != 2 || fake.buildingsHits.Load() != 1 {
		t.Fatalf("buildings = %+v hits=%d", bList, fake.buildingsHits.Load())
	}

	// 2. 二次读取且 forceRefresh=false：命中缓存（0 网络请求，甚至不依赖 HTTP 端口）。
	noNetDeps := deps
	noNetDeps.HTTP = nil
	cached, err := app.GetClassroomMeta(context.Background(), noNetDeps, testConfig(), false)
	if err != nil {
		t.Fatalf("缓存命中应无需 HTTP: %v", err)
	}
	if cached.Term != "2026-2027-1" || fake.metaHits.Load() != 1 {
		t.Errorf("缓存命中不应打网络: hits=%d meta=%+v", fake.metaHits.Load(), cached)
	}

	// 3. 强刷且学期未变：复用 jw/session（不重新登录），保留已有教学楼缓存。
	_, err = app.GetClassroomMeta(context.Background(), deps, testConfig(), true)
	if err != nil {
		t.Fatalf("forceRefresh GetClassroomMeta: %v", err)
	}
	if fake.metaHits.Load() != 2 || fake.loginCount.Load() != 1 {
		t.Errorf("强刷应命中共享会话不重登: metaHits=%d loginCount=%d", fake.metaHits.Load(), fake.loginCount.Load())
	}
	loadedMeta, err := classroom.LoadMeta(store)
	if err != nil || len(loadedMeta.BuildingsByCampus["24590000000001602"]) != 2 {
		t.Errorf("同学期强刷应保留已有教学楼缓存: err=%v map=%+v", err, loadedMeta)
	}

	// 4. 学期变更后强刷：不保留旧学期教学楼缓存。
	fake.metaTerm = "2026-2027-2"
	newMeta, err := app.GetClassroomMeta(context.Background(), deps, testConfig(), true)
	if err != nil {
		t.Fatalf("换学期强刷: %v", err)
	}
	if newMeta.Term != "2026-2027-2" {
		t.Errorf("term = %q, want 2026-2027-2", newMeta.Term)
	}
	loadedMeta, err = classroom.LoadMeta(store)
	if err != nil || len(loadedMeta.BuildingsByCampus) != 0 {
		t.Errorf("换学期强刷不应保留旧教学楼缓存: err=%v map=%+v", err, loadedMeta.BuildingsByCampus)
	}

	// 5. 缓存超过 TTL 后自动刷新。
	deps.Clock = porttest.NewFakeClock(clock.Now().Add(8 * 24 * time.Hour))
	_, err = app.GetClassroomMeta(context.Background(), deps, testConfig(), false)
	if err != nil {
		t.Fatalf("过期自动刷新: %v", err)
	}
	if fake.metaHits.Load() != 4 {
		t.Errorf("过期后应重新拉取 meta: hits=%d", fake.metaHits.Load())
	}
}

func TestGetClassroomBuildingsCacheAndValidation(t *testing.T) {
	clock := porttest.NewFakeClock(time.Date(2026, 11, 5, 9, 0, 0, 0, time.Local))
	deps, store, _ := testDeps(clock)
	fake := newFakeClassroomSchool(t)
	deps.HTTP = fake.client
	deps.CASBaseURL = fake.casURL
	deps.JSBBaseURL = fake.jsbURL

	// 空 campusID -> 2001，不触发联网。
	if _, err := app.GetClassroomBuildings(context.Background(), deps, testConfig(), "  ", false); model.CodeOf(err) != model.CodeInvalidArgument {
		t.Fatalf("空 campusID code = %d, want 2001", model.CodeOf(err))
	}
	if fake.metaHits.Load() != 0 || fake.buildingsHits.Load() != 0 {
		t.Fatalf("参数错误不应触发网络请求")
	}

	// 冷缓存直接用校区简称查教学楼：自动 FetchMeta 解析名称并拉取教学楼、回写缓存。
	list, err := app.GetClassroomBuildings(context.Background(), deps, testConfig(), "清远", false)
	if err != nil {
		t.Fatalf("冷缓存按名称拉教学楼: %v", err)
	}
	if list.CampusID != "24590000000001602" || len(list.Buildings) != 2 {
		t.Fatalf("list = %+v", list)
	}
	if fake.metaHits.Load() != 1 || fake.buildingsHits.Load() != 1 {
		t.Errorf("metaHits=%d buildingsHits=%d", fake.metaHits.Load(), fake.buildingsHits.Load())
	}

	// 再次查询命中缓存（0 请求，HTTP=nil 也可查）。
	noNetDeps := deps
	noNetDeps.HTTP = nil
	cached, err := app.GetClassroomBuildings(context.Background(), noNetDeps, testConfig(), "24590000000001602", false)
	if err != nil {
		t.Fatalf("缓存命中失败: %v", err)
	}
	if len(cached.Buildings) != 2 || fake.buildingsHits.Load() != 1 {
		t.Errorf("缓存命中不应发请求: cached=%+v hits=%d", cached, fake.buildingsHits.Load())
	}

	// forceRefresh=true 强制刷新教学楼但不重复 FetchMeta。
	_, err = app.GetClassroomBuildings(context.Background(), deps, testConfig(), "24590000000001602", true)
	if err != nil {
		t.Fatalf("forceRefresh buildings: %v", err)
	}
	if fake.metaHits.Load() != 1 || fake.buildingsHits.Load() != 2 {
		t.Errorf("强刷教学楼应只重拉 buildings: metaHits=%d buildingsHits=%d", fake.metaHits.Load(), fake.buildingsHits.Load())
	}

	// 清理元数据缓存。
	if err := app.ClearClassroomMeta(store); err != nil {
		t.Fatalf("ClearClassroomMeta: %v", err)
	}
	if _, err := classroom.LoadMeta(store); err == nil {
		t.Error("ClearClassroomMeta 后 classroom/meta 应已清空")
	}
}

func TestQueryEmptyClassroomsAutoDefaultsAndNameResolution(t *testing.T) {
	// 2026-11-05 是周四（weekday=4），09:10 落在第一大节 0102。
	clock := porttest.NewFakeClock(time.Date(2026, 11, 5, 9, 10, 0, 0, time.Local))
	deps, store, _ := testDeps(clock)
	fake := newFakeClassroomSchool(t)
	deps.HTTP = fake.client
	deps.CASBaseURL = fake.casURL
	deps.JSBBaseURL = fake.jsbURL

	// 1. 种子本地课表快照（week1Monday=2026-08-31，2026-11-05 对应第 10 周周四）。
	seedSnapshot(t, store)

	report, err := app.QueryEmptyClassrooms(context.Background(), deps, testConfig(), model.ClassroomQuery{
		CampusID:   "清远",
		BuildingID: "教学楼",
		Keyword:    "A101",
	})
	if err != nil {
		t.Fatalf("QueryEmptyClassrooms (week auto): %v", err)
	}
	if report.Mode != classroom.ModeWeek || report.Week != 10 || report.Weekday != 4 || report.Date != "" {
		t.Errorf("学期内应自动按周模式查询: mode=%q week=%d weekday=%d date=%q",
			report.Mode, report.Week, report.Weekday, report.Date)
	}
	if report.Term != "2026-2027-1" || report.CampusID != "24590000000001602" || report.CampusName != "清远校区" {
		t.Errorf("校区解析/回填错误: %+v", report)
	}
	if report.BuildingID != "QY-B1" || report.BuildingName != "清远教学楼" {
		t.Errorf("教学楼解析/回填错误: %+v", report)
	}
	if fake.lastQueryForm.Get("jyms") != classroom.JYMSWeek ||
		fake.lastQueryForm.Get("selectZc") != "10" ||
		fake.lastQueryForm.Get("selectXq") != "4" ||
		fake.lastQueryForm.Get("selectJc") != classroom.Slot0102 ||
		fake.lastQueryForm.Get("kbjcmsid") != "MODE_TEST_01" {
		t.Errorf("POST 表单不符预期: %v", fake.lastQueryForm)
	}
	if report.TotalCount != 3 || report.FreeCount != 2 || len(report.Items) != 1 || report.Items[0].ID != "JS001" {
		t.Errorf("查询结果过滤不符: %+v", report)
	}

	// 2. 删除本地课表快照后不传 week/date：自动回落今天日期模式（jyms=1）。
	if err := store.Delete(timetable.SnapshotStoreKey); err != nil {
		t.Fatal(err)
	}
	dateReport, err := app.QueryEmptyClassrooms(context.Background(), deps, testConfig(), model.ClassroomQuery{})
	if err != nil {
		t.Fatalf("QueryEmptyClassrooms (date auto): %v", err)
	}
	if dateReport.Mode != classroom.ModeDate || dateReport.Date != "2026-11-05" || dateReport.Week != 0 || dateReport.Weekday != 0 {
		t.Errorf("无课表快照应自动走日期模式: %+v", dateReport)
	}
	if fake.lastQueryForm.Get("jyms") != classroom.JYMSDate ||
		fake.lastQueryForm.Get("startdate") != "2026-11-05" ||
		fake.lastQueryForm.Get("enddate") != "2026-11-05" {
		t.Errorf("日期模式表单不符: %v", fake.lastQueryForm)
	}

	// 3. 仅传 week 未传 weekday：自动补齐今天星期（4）。
	weekOnly, err := app.QueryEmptyClassrooms(context.Background(), deps, testConfig(), model.ClassroomQuery{
		Week:  12,
		Slots: []string{classroom.Slot0506},
	})
	if err != nil {
		t.Fatalf("QueryEmptyClassrooms (week only): %v", err)
	}
	if weekOnly.Mode != classroom.ModeWeek || weekOnly.Week != 12 || weekOnly.Weekday != 4 {
		t.Errorf("缺 weekday 应自动补齐今天星期: %+v", weekOnly)
	}

	// 4. 校验错误路径：week+date 互斥 / 未知校区 / 歧义校区 / 未知教学楼 均返回 2001。
	hitsBefore := fake.queryHits.Load()
	for name, q := range map[string]model.ClassroomQuery{
		"week+date互斥": {Week: 10, Date: "2026-11-05"},
		"非法日期":        {Date: "2026/11/05"},
		"非法大节":        {Date: "2026-11-05", Slots: []string{"9999"}},
		"未知校区":        {Date: "2026-11-05", CampusID: "不存在校区"},
		"歧义校区":        {Date: "2026-11-05", CampusID: "校区"},
		"未知教学楼":       {Date: "2026-11-05", CampusID: "清远", BuildingID: "火星楼"},
	} {
		_, err := app.QueryEmptyClassrooms(context.Background(), deps, testConfig(), q)
		if model.CodeOf(err) != model.CodeInvalidArgument {
			t.Errorf("%s: code = %d (%v), want 2001", name, model.CodeOf(err), err)
		}
	}
	if fake.queryHits.Load() != hitsBefore {
		t.Errorf("参数校验失败不应触发 jsjy_query2 请求")
	}
}

func TestClassroomReloginsOnMidSyncStub3002(t *testing.T) {
	clock := porttest.NewFakeClock(time.Date(2026, 11, 5, 9, 10, 0, 0, time.Local))
	deps, store, _ := testDeps(clock)
	fake := newFakeClassroomSchool(t)
	deps.HTTP = fake.client
	deps.CASBaseURL = fake.casURL
	deps.JSBBaseURL = fake.jsbURL

	// 先预置有效 meta 和看似有效的共享会话，但 jsjy_query2 第一次返回 168-188B JS 跳转桩页。
	if err := classroom.SaveMeta(store, &classroom.MetaCache{
		Version:      classroom.MetaVersion,
		Term:         "2026-2027-1",
		PeriodModeID: "MODE_TEST_01",
		Campuses:     classroom.FallbackCampuses(),
		UpdatedAt:    clock.Now(),
	}); err != nil {
		t.Fatal(err)
	}
	if err := jwauth.SaveSession(store, clock.Now(), map[string]string{
		jwauth.SessionCookie: "sess-1",
		jwauth.ServerCookie:  "srv-1",
	}); err != nil {
		t.Fatal(err)
	}

	var calls atomic.Int32
	fake.queryHandler = func(w http.ResponseWriter, r *http.Request) {
		if calls.Add(1) == 1 {
			_, _ = io.WriteString(w, expiredSessionStub)
			return
		}
		_, _ = io.WriteString(w, fakeClassroomMatrix1Slot)
	}

	report, err := app.QueryEmptyClassrooms(context.Background(), deps, testConfig(), model.ClassroomQuery{
		Date:  "2026-11-05",
		Slots: []string{classroom.Slot0102},
	})
	if err != nil {
		t.Fatalf("遇到 3002 桩页应自动重登并成功: %v", err)
	}
	if report.FreeCount != 2 || fake.loginCount.Load() != 1 || calls.Load() != 2 {
		t.Errorf("freeCount=%d loginCount=%d calls=%d", report.FreeCount, fake.loginCount.Load(), calls.Load())
	}
}
