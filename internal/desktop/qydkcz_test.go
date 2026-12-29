package desktop_test

import (
	"context"
	"encoding/json"
	"fmt"
	"net/http"
	"net/http/httptest"
	"strings"
	"sync"
	"sync/atomic"
	"testing"

	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/porttest"
	"github.com/EchoPing07/kemaolife/internal/desktop"
)

// noRedirectTestDoer 让 httptest.Client 同时实现 core.NoRedirectDoer，
// 满足 qydkcz 协议逐跳控制与禁重定向要求。
type noRedirectTestDoer struct {
	base *http.Client
}

func newNoRedirectTestDoer(c *http.Client) *noRedirectTestDoer {
	cp := *c
	cp.CheckRedirect = func(*http.Request, []*http.Request) error {
		return http.ErrUseLastResponse
	}
	return &noRedirectTestDoer{base: &cp}
}

func (d *noRedirectTestDoer) Do(req *http.Request) (*http.Response, error) {
	return d.base.Do(req)
}

func (d *noRedirectTestDoer) DoNoRedirect(req *http.Request) (*http.Response, error) {
	return d.base.Do(req)
}

func TestSettingsStoreQydkczCompatibilityAndRoundTrip(t *testing.T) {
	inner := porttest.NewMemStore()
	// 老配置不含任何新电费字段：必须零值安全，默认 wanxiao 且继承教务凭据。
	if err := inner.Put(desktop.ConfigStoreKey, []byte(`{"studentId":"<学号>","eduPassword":"<教务密码>"}`)); err != nil {
		t.Fatal(err)
	}
	store := desktop.NewSettingsStore(inner)
	old, err := store.Load()
	if err != nil {
		t.Fatalf("Load old config: %v", err)
	}
	if old.NormalizedElectricityProvider() != model.ElectricityProviderWanxiao ||
		old.ElectricityProvider != model.ElectricityProviderWanxiao ||
		old.ElectricitySeparateAuth ||
		old.ElectricityStudentID != "" ||
		old.ElectricityPassword != "" ||
		old.ElectricityRoom != "" {
		t.Fatalf("老配置零值兼容异常: %+v", old)
	}

	// 新字段往返：切到 7–10 栋并开启独立电费凭据。
	res := validSettingsResult()
	res.ElectricityProvider = model.ElectricityProviderQydkcz
	res.ElectricitySeparateAuth = true
	res.ElectricityStudentID = " <电费学号> "
	res.ElectricityPassword = "<电费密码>"
	res.ElectricityRoom = " <楼栋>-<房间> "

	next, err := desktop.ParseSettingsResult(res, old)
	if err != nil {
		t.Fatalf("ParseSettingsResult: %v", err)
	}
	if _, err := store.Save(next); err != nil {
		t.Fatalf("Save: %v", err)
	}
	reloaded, err := store.Load()
	if err != nil {
		t.Fatalf("Load roundtrip: %v", err)
	}
	if reloaded.ElectricityProvider != model.ElectricityProviderQydkcz ||
		!reloaded.ElectricitySeparateAuth ||
		reloaded.ElectricityStudentID != "<电费学号>" ||
		reloaded.ElectricityPassword != "<电费密码>" ||
		reloaded.ElectricityRoom != "<楼栋>-<房间>" {
		t.Fatalf("7–10 栋配置往返不一致: %+v", reloaded)
	}

	// ToSettingsForm 不得回显电费密码明文。
	form := desktop.ToSettingsForm(reloaded)
	if form.ElectricityPassword != "" {
		t.Fatalf("ToSettingsForm 不得回显电费密码: %q", form.ElectricityPassword)
	}
	if form.ElectricityProvider != model.ElectricityProviderQydkcz ||
		!form.ElectricitySeparateAuth ||
		form.ElectricityStudentID != "<电费学号>" ||
		form.ElectricityRoom != "<楼栋>-<房间>" {
		t.Fatalf("ToSettingsForm 映射异常: %+v", form)
	}

	// 留空电费密码保存应保留原密码；清空独立电费学号时同步清空独立电费密码。
	resKeep := validSettingsResult()
	resKeep.ElectricityProvider = model.ElectricityProviderQydkcz
	resKeep.ElectricitySeparateAuth = true
	resKeep.ElectricityStudentID = "<电费学号>"
	resKeep.ElectricityRoom = "<楼栋>-<房间>"
	kept, err := desktop.ParseSettingsResult(resKeep, reloaded)
	if err != nil {
		t.Fatalf("ParseSettingsResult keep pass: %v", err)
	}
	if kept.ElectricityPassword != "<电费密码>" {
		t.Fatalf("留空独立电费密码应保留旧值, got %q", kept.ElectricityPassword)
	}

	resClear := resKeep
	resClear.ElectricityStudentID = ""
	cleared, err := desktop.ParseSettingsResult(resClear, kept)
	if err != nil {
		t.Fatalf("ParseSettingsResult clear student: %v", err)
	}
	if cleared.ElectricityPassword != "" {
		t.Fatalf("清空独立电费学号应同步清空独立电费密码, got %q", cleared.ElectricityPassword)
	}

	// 未知 provider 归一化为 wanxiao。
	if got := desktop.NormalizeElectricityProvider("unknown"); got != model.ElectricityProviderWanxiao {
		t.Fatalf("未知 provider 应回落 wanxiao, got %q", got)
	}
}

func TestSettingsElectricityConfigNoCredentialMixing(t *testing.T) {
	// 1. 开启继承（ElectricitySeparateAuth=false）：即使残留了旧 ElectricityStudentID，
	//    也必须严格继承教务学号与教务密码。
	s := desktop.DefaultSettings()
	s.StudentID = "<教务学号>"
	s.EduPassword = "<教务密码>"
	s.ElectricityProvider = model.ElectricityProviderQydkcz
	s.ElectricitySeparateAuth = false
	s.ElectricityStudentID = "<残留电费学号>"
	s.ElectricityPassword = "<残留电费密码>"
	s.ElectricityRoom = "<楼栋>-<房间>"

	cfg := s.ElectricityConfig("3126")
	uid, pwd := cfg.ElectricityCredentials()
	if uid != "<教务学号>" || pwd != "<教务密码>" {
		t.Fatalf("继承模式应严格使用教务凭据, got uid=%q pwd=%q", uid, pwd)
	}
	if cfg.ElectricityProvider != model.ElectricityProviderQydkcz || cfg.ElectricityRoom != "<楼栋>-<房间>" {
		t.Fatalf("provider / room 未正确透传: %+v", cfg)
	}

	// 2. 关闭继承（ElectricitySeparateAuth=true）：严格使用独立电费学号与独立电费密码，
	//    即使独立密码为空也绝不混用教务密码。
	s.ElectricitySeparateAuth = true
	s.ElectricityStudentID = "<独立电费学号>"
	s.ElectricityPassword = ""
	cfg2 := s.ElectricityConfig("3126")
	uid2, pwd2 := cfg2.ElectricityCredentials()
	if uid2 != "<独立电费学号>" || pwd2 != "" {
		t.Fatalf("独立模式绝不可混用教务密码, got uid=%q pwd=%q", uid2, pwd2)
	}

	s.ElectricityPassword = "<独立电费密码>"
	cfg3 := s.ElectricityConfig("3126")
	uid3, pwd3 := cfg3.ElectricityCredentials()
	if uid3 != "<独立电费学号>" || pwd3 != "<独立电费密码>" {
		t.Fatalf("独立模式凭据透传异常, got uid=%q pwd=%q", uid3, pwd3)
	}
}

func TestElectricitySettingsChangesAndClearEduAccountData(t *testing.T) {
	base := desktop.DefaultSettings()
	base.StudentID = "<学号>"
	base.EduPassword = "<教务密码>"
	base.ElectricityProvider = model.ElectricityProviderQydkcz
	base.ElectricityRoom = "<楼栋>-<房间>"

	// 改主题：不动会话、不动报告。
	same := base
	same.ThemeMode = desktop.ThemeDark
	if cs, cr := desktop.ElectricitySettingsChanges(base, same); cs || cr {
		t.Fatalf("修改无关项不应清理会话或报告: cs=%v cr=%v", cs, cr)
	}

	// 切换楼栋：清会话且清报告。
	sw := base
	sw.ElectricityProvider = model.ElectricityProviderWanxiao
	if cs, cr := desktop.ElectricitySettingsChanges(base, sw); !cs || !cr {
		t.Fatalf("切换楼栋应清会话与报告: cs=%v cr=%v", cs, cr)
	}

	// 改房间号：清会话且清报告。
	rm := base
	rm.ElectricityRoom = "<楼栋>-<新房间>"
	if cs, cr := desktop.ElectricitySettingsChanges(base, rm); !cs || !cr {
		t.Fatalf("变更房间号应清会话与报告: cs=%v cr=%v", cs, cr)
	}

	// 仅改密码：清会话，不强清报告。
	pw := base
	pw.EduPassword = "<新教务密码>"
	if cs, cr := desktop.ElectricitySettingsChanges(base, pw); !cs || cr {
		t.Fatalf("仅改教务密码应清会话: cs=%v cr=%v", cs, cr)
	}

	// 改微信 OpenID：清会话（clearSession=true）且清报告；仅首尾空白差异不算变更。
	wx := base
	wx.ElectricityOpenID = "fake-open-id"
	if cs, cr := desktop.ElectricitySettingsChanges(base, wx); !cs || !cr {
		t.Fatalf("变更微信 OpenID 应清会话与报告: cs=%v cr=%v", cs, cr)
	}
	wxSpace := wx
	wxSpace.ElectricityOpenID = "  fake-open-id  "
	if cs, cr := desktop.ElectricitySettingsChanges(wx, wxSpace); cs || cr {
		t.Fatalf("微信 OpenID 仅首尾空白差异不应清理: cs=%v cr=%v", cs, cr)
	}

	// ClearEduAccountData 在换学号与改密码时都清理 electricity/qydkcz_session。
	for _, tc := range []struct {
		name           string
		studentChanged bool
		passChanged    bool
	}{
		{"student changed", true, false},
		{"password changed", false, true},
	} {
		t.Run(tc.name, func(t *testing.T) {
			store := porttest.NewMemStore()
			_ = store.Put(app.QydkczSessionKey, []byte(`{"version":1,"ticket":"<ticket>"}`))
			desktop.ClearEduAccountData(store, tc.studentChanged, tc.passChanged, nil, nil)
			if _, err := store.Get(app.QydkczSessionKey); err == nil {
				t.Fatalf("ClearEduAccountData(%s) 应清理 %s", tc.name, app.QydkczSessionKey)
			}
		})
	}
}

func TestQydkczOpenIDSettingsMapping(t *testing.T) {
	base := desktop.DefaultSettings()
	base.ElectricityProvider = model.ElectricityProviderQydkcz
	base.ElectricityRoom = "7-1001"
	base.ElectricityOpenID = "oid-old"

	// 纯 openId 去空白保存，并保留表单里的房间号。
	res := validSettingsResult()
	res.ElectricityProvider = model.ElectricityProviderQydkcz
	res.ElectricityRoom = " <楼栋>-<房间> "
	res.ElectricityOpenID = "  fake-open-id  "
	next, err := desktop.ParseSettingsResult(res, base)
	if err != nil {
		t.Fatalf("ParseSettingsResult: %v", err)
	}
	if next.ElectricityOpenID != "fake-open-id" {
		t.Fatalf("ParseSettingsResult 未归一化 ElectricityOpenID: %q", next.ElectricityOpenID)
	}
	if next.ElectricityRoom != "<楼栋>-<房间>" {
		t.Fatalf("纯 openId 不应覆盖房间号: %q", next.ElectricityRoom)
	}
	if form := desktop.ToSettingsForm(next); form.ElectricityOpenID != "fake-open-id" {
		t.Fatalf("ToSettingsForm 未透传 ElectricityOpenID: %q", form.ElectricityOpenID)
	}
	cfg := next.ElectricityConfig("3126")
	if cfg.ElectricityOpenID != "fake-open-id" {
		t.Fatalf("ElectricityConfig 未透传 ElectricityOpenID: %q", cfg.ElectricityOpenID)
	}

	// 完整链接提取纯 openId，并用链接里的 meterId 覆盖旧房间号。
	resLink := validSettingsResult()
	resLink.ElectricityProvider = model.ElectricityProviderQydkcz
	resLink.ElectricityRoom = "7-1001"
	resLink.ElectricityOpenID = "http://qydkcz.gdkm.edu.cn/electricmeter/pages/meterlist/meterquery?wechatUserOpenid=oid-abc&meterId=8-205"
	linked, err := desktop.ParseSettingsResult(resLink, base)
	if err != nil {
		t.Fatalf("ParseSettingsResult link: %v", err)
	}
	if linked.ElectricityOpenID != "oid-abc" || linked.ElectricityRoom != "8-205" {
		t.Fatalf("链接提取结果异常: openID=%q room=%q", linked.ElectricityOpenID, linked.ElectricityRoom)
	}

	// 传纯 openId（不同值）时保留表单中的旧房间号。
	resPure := validSettingsResult()
	resPure.ElectricityProvider = model.ElectricityProviderQydkcz
	resPure.ElectricityRoom = base.ElectricityRoom
	resPure.ElectricityOpenID = "oid-xyz"
	pure, err := desktop.ParseSettingsResult(resPure, base)
	if err != nil {
		t.Fatalf("ParseSettingsResult pure: %v", err)
	}
	if pure.ElectricityOpenID != "oid-xyz" || pure.ElectricityRoom != "7-1001" {
		t.Fatalf("纯 openId 保存结果异常: openID=%q room=%q", pure.ElectricityOpenID, pure.ElectricityRoom)
	}

	// 空字符串显式清空 OpenID。
	resEmpty := validSettingsResult()
	resEmpty.ElectricityProvider = model.ElectricityProviderQydkcz
	resEmpty.ElectricityOpenID = "  "
	cleared, err := desktop.ParseSettingsResult(resEmpty, base)
	if err != nil {
		t.Fatalf("ParseSettingsResult empty: %v", err)
	}
	if cleared.ElectricityOpenID != "" {
		t.Fatalf("空输入应清空 OpenID: %q", cleared.ElectricityOpenID)
	}

	// 无 openId 参数的 http(s) 链接报参数错误 2001，且不污染 base。
	for _, bad := range []string{
		"http://qydkcz.gdkm.edu.cn/electricmeter/pages/meterlist/meterquery?meterId=8-205",
		"https://example.com/page",
	} {
		resBad := validSettingsResult()
		resBad.ElectricityProvider = model.ElectricityProviderQydkcz
		resBad.ElectricityOpenID = bad
		got, err := desktop.ParseSettingsResult(resBad, base)
		if model.CodeOf(err) != model.CodeInvalidArgument {
			t.Fatalf("无效链接 %q 错误码 = %v (%v), want 2001", bad, model.CodeOf(err), err)
		}
		if got != base {
			t.Fatalf("校验失败不应修改设置: %+v", got)
		}
	}
}

func qydkczTestServer(t *testing.T, balance float64, meterStatus string) (*httptest.Server, *atomic.Int32, *atomic.Int32) {
	t.Helper()
	var loginHits, queryHits atomic.Int32
	var srv *httptest.Server
	srv = httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch r.URL.Path {
		case "/rump_frontend/login/":
			loginHits.Add(1)
			http.SetCookie(w, &http.Cookie{Name: "my_client_ticket", Value: "init-ticket", Path: "/"})
			fmt.Fprintf(w, `<a id="url" href="%s/cas/login">go</a>`, srv.URL)
		case "/cas/login":
			if r.Method == http.MethodGet {
				w.Header().Set("Content-Encoding", "")
				fmt.Fprintf(w, `<form action="%s/cas/login" method="post"><input type="hidden" name="lt" value="1"><input name="signupInputUserName"><input name="signupInputPassword"></form>`, srv.URL)
				return
			}
			_ = r.ParseForm()
			if r.Form.Get("signupInputUserName") == "" || r.Form.Get("signupInputPassword") == "" {
				fmt.Fprint(w, `<form><input name="signupInputUserName"></form>`)
				return
			}
			w.Header().Set("Location", srv.URL+"/loginFromCas/?ticket=ST-1")
			w.WriteHeader(http.StatusFound)
		case "/loginFromCas/":
			http.SetCookie(w, &http.Cookie{Name: "my_client_ticket", Value: "authed-ticket", Path: "/"})
			w.Header().Set("Location", "https://open.weixin.qq.com/should-not-follow")
			w.WriteHeader(http.StatusFound)
		case "/kddz/electricmeterpost/index":
			w.Header().Set("Content-Type", "application/json")
			fmt.Fprint(w, `{"code":0,"data":{"wechatId":"QUFBQUFBQUFBQUFBQUFBQQ=="}}`)
		case "/kddz/electricmeterpost/electricMeterQuery":
			queryHits.Add(1)
			c, err := r.Cookie("my_client_ticket")
			if err != nil || c.Value != "authed-ticket" {
				w.Header().Set("Location", "/rump_frontend/login/")
				w.WriteHeader(http.StatusFound)
				return
			}
			w.Header().Set("Content-Type", "application/json")
			resp, _ := json.Marshal(map[string]any{
				"code": 0,
				"data": map[string]any{
					"querycode": "1",
					"shengyu":   fmt.Sprintf("%.2f", balance),
					"leiji":     "999.99",
					"zhuangtai": meterStatus,
				},
			})
			_, _ = w.Write(resp)
		default:
			http.NotFound(w, r)
		}
	}))
	t.Cleanup(srv.Close)
	return srv, &loginHits, &queryHits
}

func TestEngineQydkczPollQueryAlertAndClearReport(t *testing.T) {
	srv, loginHits, queryHits := qydkczTestServer(t, 6.50, "正常")
	clock := testClock()
	store := porttest.NewMemStore()
	rec := &porttest.Recorder{}

	var mu sync.Mutex
	cur := desktop.DefaultSettings()
	cur.StudentID = "<学号>"
	cur.EduPassword = "<教务密码>"
	cur.ElectricityProvider = model.ElectricityProviderQydkcz
	cur.ElectricityRoom = "<楼栋>-<房间>"
	cur.ElectricityOpenID = "fake-open-id"
	cur.BalanceThreshold = 10

	eng := desktop.NewEngine(app.Deps{
		Clock:         clock,
		HTTP:          newNoRedirectTestDoer(srv.Client()),
		DualStackHTTP: newNoRedirectTestDoer(srv.Client()),
		Store:         store,
		ConfigStore:   porttest.NewMemStore(),
		QydkczBaseURL: srv.URL,
	}, app.CampusDeps{Clock: clock, Net: newFakeCampus(model.CampusOnline)}, rec, func() desktop.Settings {
		mu.Lock()
		defer mu.Unlock()
		return cur
	}, nil)

	// 1. 首次轮询：免微信 CAS 登录 + 查余额 + 落盘会话 + 余额阈值告警（不含 1 天延迟和房间号）。
	if err := eng.PollOnce(context.Background()); err != nil {
		t.Fatalf("qydkcz PollOnce 1: %v", err)
	}
	if loginHits.Load() != 1 || queryHits.Load() != 1 {
		t.Fatalf("首次请求次数异常: login=%d query=%d", loginHits.Load(), queryHits.Load())
	}
	st := eng.Status()
	if !st.HasReport || st.Report.Usage != nil ||
		st.Report.Status.Provider != model.ElectricityProviderQydkcz ||
		st.Report.Status.Balance != 6.50 ||
		st.Report.Status.MeterStatus != "正常" ||
		st.Report.Status.EstimatedDays != nil ||
		st.Report.Status.TodayUse != nil {
		t.Fatalf("qydkcz 报告字段异常: %+v", st.Report)
	}
	if rec.Count() != 1 {
		t.Fatalf("低于余额阈值应告警 1 次, got %d", rec.Count())
	}
	notif, _ := rec.Last()
	if !strings.Contains(notif.Body, "查询于") ||
		strings.Contains(notif.Body, "延迟") ||
		strings.Contains(notif.Body, "数据截至") ||
		strings.Contains(notif.Body, "<楼栋>") {
		t.Fatalf("qydkcz 通知正文不符合口径: %q", notif.Body)
	}

	// 托盘行与悬浮提示：无可用天数、无 1 天延迟、无房间号。
	_, powerLine := desktop.TrayLine(st)
	tip := desktop.FormatStatus(st)
	if powerLine != "剩余电费：6.50 度" || strings.Contains(tip, "延迟") || strings.Contains(tip, "可用") || strings.Contains(tip, "<楼栋>") {
		t.Fatalf("qydkcz 托盘文案异常: power=%q tip=%q", powerLine, tip)
	}

	// 2. 第二次轮询：复用 electricity/qydkcz_session，不重复登录；同阈值不重复告警。
	if err := eng.PollOnce(context.Background()); err != nil {
		t.Fatalf("qydkcz PollOnce 2: %v", err)
	}
	if loginHits.Load() != 1 || queryHits.Load() != 2 {
		t.Fatalf("二次轮询应复用会话: login=%d query=%d", loginHits.Load(), queryHits.Load())
	}
	if rec.Count() != 1 {
		t.Fatalf("同阈值不应重复告警, got %d", rec.Count())
	}

	// 3. QueryElectricity 在 qydkcz 模式下忽略月份（传 ""）而不是报 1001。
	if err := eng.QueryElectricity(context.Background(), "2026-11"); err != nil {
		t.Fatalf("qydkcz QueryElectricity 不应因月份报错: %v", err)
	}

	// 4. ClearElectricityReport 清空内存报告并重置告警状态，再次轮询可重新触发低余额提醒。
	eng.ClearElectricityReport()
	cleared := eng.Status()
	if cleared.HasReport || cleared.Report.Status.Balance != 0 || cleared.ElectricityError != "" {
		t.Fatalf("ClearElectricityReport 未清空报告: %+v", cleared)
	}
	if err := eng.PollOnce(context.Background()); err != nil {
		t.Fatalf("清空后重新轮询: %v", err)
	}
	if rec.Count() != 2 {
		t.Fatalf("ClearElectricityReport 重置告警状态后应可再次提醒, got %d", rec.Count())
	}
}
