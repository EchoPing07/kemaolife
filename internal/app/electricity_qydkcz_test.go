package app_test

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"net/http"
	"net/http/httptest"
	"strings"
	"sync/atomic"
	"testing"
	"time"

	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

type noRedirectDoer struct {
	c *http.Client
}

func wrapNoRedirect(c *http.Client) *noRedirectDoer {
	cp := *c
	cp.CheckRedirect = func(*http.Request, []*http.Request) error {
		return http.ErrUseLastResponse
	}
	return &noRedirectDoer{c: &cp}
}

func (n *noRedirectDoer) Do(req *http.Request) (*http.Response, error) {
	return n.c.Do(req)
}

func (n *noRedirectDoer) DoNoRedirect(req *http.Request) (*http.Response, error) {
	return n.c.Do(req)
}

type fakeQydkczServer struct {
	srv         *httptest.Server
	loginCount  atomic.Int32
	queryCount  atomic.Int32
	validTicket string
	expireMode  string // "", "302", "html200"
	wantUser    string
	wantPass    string
	wantRoom    string
	balance     string
}

func newFakeQydkczServer(t *testing.T, wantUser, wantPass, wantRoom, balance string) *fakeQydkczServer {
	t.Helper()
	f := &fakeQydkczServer{
		validTicket: "ticket-v1",
		wantUser:    wantUser,
		wantPass:    wantPass,
		wantRoom:    wantRoom,
		balance:     balance,
	}
	f.srv = httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch r.URL.Path {
		case "/rump_frontend/login/":
			http.SetCookie(w, &http.Cookie{Name: "my_client_ticket", Value: "init-ticket", Path: "/"})
			fmt.Fprintf(w, `<a id="url" href="%s/webvpn/cas/login">go</a>`, f.srv.URL)
		case "/webvpn/cas/login":
			if r.Method == http.MethodGet {
				http.SetCookie(w, &http.Cookie{Name: "CAS_SessionId", Value: "cas-secret-session", Path: "/"})
				w.Header()["Content-Encoding"] = []string{""}
				fmt.Fprint(w, `<form action="/webvpn/cas/login" method="post">
					<input type="hidden" name="__VIEWSTATE" value="vs1" />
					<input type="text" name="signupInputUserName" />
					<input type="password" name="signupInputPassword" />
					<input type="submit" name="btn_login" value="登录" />
				</form>`)
				return
			}
			f.loginCount.Add(1)
			_ = r.ParseForm()
			if r.Form.Get("signupInputUserName") != f.wantUser || r.Form.Get("signupInputPassword") != f.wantPass {
				fmt.Fprint(w, `<input type="text" name="signupInputUserName" />`)
				return
			}
			http.Redirect(w, r, "/rump_frontend/loginFromCas/?ticket=ST-ok", http.StatusFound)
		case "/rump_frontend/loginFromCas/":
			http.SetCookie(w, &http.Cookie{Name: "my_client_ticket", Value: f.validTicket, Path: "/"})
			http.Redirect(w, r, "/kddz/wechat/accredit/electricmeter", http.StatusFound)
		case "/kddz/electricmeterpost/electricMeterQuery":
			f.queryCount.Add(1)
			ck, err := r.Cookie("my_client_ticket")
			if err != nil || ck.Value != f.validTicket {
				if f.expireMode == "html200" {
					fmt.Fprint(w, `<html><script>location.href="/rump_frontend/login/";</script></html>`)
					return
				}
				http.Redirect(w, r, "/rump_frontend/login/?next=http%3A%2F%2Fqydkcz.gdkm.edu.cn%2F", http.StatusFound)
				return
			}
			_ = r.ParseForm()
			if r.Form.Get("electricUserUid") != f.wantRoom {
				fmt.Fprint(w, `{"msg":"未找到房间","code":0,"data":{"querycode":"0","querymsg":"房间不存在"}}`)
				return
			}
			fmt.Fprintf(w, `{"msg":"操作成功","code":0,"data":{"querycode":"1","shengyu":%q,"zhuangtai":"正常","leiji":"999.99","querymsg":"成功"}}`, f.balance)
		default:
			http.NotFound(w, r)
		}
	}))
	t.Cleanup(f.srv.Close)
	return f
}

func TestCheckElectricityQydkczLoginReuseAndSelfHeal(t *testing.T) {
	clock := testClock()
	fake := newFakeQydkczServer(t, "<学号>", "<密码>", "<楼栋>-<房间>", "66.80")

	deps, store, _ := testDeps(clock)
	// 验证优先使用 DualStackHTTP，即使 HTTP 为 nil 也可正常执行。
	deps.HTTP = nil
	deps.DualStackHTTP = wrapNoRedirect(fake.srv.Client())
	deps.QydkczBaseURL = fake.srv.URL

	cfg := model.Config{
		StudentID:           "<学号>",
		EduPassword:         "<密码>",
		ElectricityProvider: model.ElectricityProviderQydkcz,
		ElectricityRoom:     "<楼栋>-<房间>",
	}

	// 1. 首次查询：无缓存会话 → 登录 + 保存会话 + 查询。
	rep, err := app.CheckElectricity(context.Background(), deps, cfg, "")
	if err != nil {
		t.Fatalf("首次 CheckElectricity: %v", err)
	}
	if rep.Status.Provider != model.ElectricityProviderQydkcz || rep.Status.Balance != 66.80 || rep.Status.Unit != "度" {
		t.Errorf("status = %+v", rep.Status)
	}
	if rep.Usage != nil {
		t.Errorf("qydkcz 的 Usage 必须为 nil, got %+v", rep.Usage)
	}
	if rep.Status.TodayUse != nil || rep.Status.DailyAvg != nil || rep.Status.EstimatedDays != nil {
		t.Errorf("qydkcz 估算与今日用量字段应均为 nil: %+v", rep.Status)
	}
	wantAt := clock.Now().In(time.Local).Format(time.RFC3339)
	if rep.Status.CollectedAt != wantAt {
		t.Errorf("collectedAt = %q, want %q", rep.Status.CollectedAt, wantAt)
	}
	if fake.loginCount.Load() != 1 || fake.queryCount.Load() != 1 {
		t.Fatalf("login=%d query=%d, want 1/1", fake.loginCount.Load(), fake.queryCount.Load())
	}

	// 检查持久化会话内容：仅存 version / ticket / updatedAt，不含明文凭据与 CAS_SessionId。
	rawSess, err := store.Get(app.QydkczSessionKey)
	if err != nil {
		t.Fatalf("应保存 %s: %v", app.QydkczSessionKey, err)
	}
	if strings.Contains(string(rawSess), "<密码>") || strings.Contains(string(rawSess), "<学号>") || strings.Contains(string(rawSess), "cas-secret-session") {
		t.Errorf("会话存储不得含明文凭据或 CAS_SessionId: %s", string(rawSess))
	}
	if rawJSON, err := json.Marshal(rep); err != nil || !strings.Contains(string(rawJSON), `"usage":null`) {
		t.Errorf("JSON 应含 usage:null: %s, err=%v", string(rawJSON), err)
	}

	// 2. 二次查询：复用缓存会话，0 次登录。
	if _, err := app.CheckElectricity(context.Background(), deps, cfg, ""); err != nil {
		t.Fatalf("二次 CheckElectricity: %v", err)
	}
	if fake.loginCount.Load() != 1 || fake.queryCount.Load() != 2 {
		t.Fatalf("二次查询应复用会话: login=%d query=%d, want 1/2", fake.loginCount.Load(), fake.queryCount.Load())
	}

	// 3. 302 过期自愈：服务端换新 ticket，客户端收到 302 后自动重登一次并更新会话。
	fake.validTicket = "ticket-v2"
	fake.expireMode = "302"
	if _, err := app.CheckElectricity(context.Background(), deps, cfg, ""); err != nil {
		t.Fatalf("302 过期自愈失败: %v", err)
	}
	if fake.loginCount.Load() != 2 {
		t.Fatalf("302 过期应触发重登: login=%d, want 2", fake.loginCount.Load())
	}

	// 4. 假 200 HTML 过期自愈：服务端换新 ticket 并对旧 ticket 返回 200 HTML。
	fake.validTicket = "ticket-v3"
	fake.expireMode = "html200"
	if _, err := app.CheckElectricity(context.Background(), deps, cfg, ""); err != nil {
		t.Fatalf("假 200 HTML 自愈失败: %v", err)
	}
	if fake.loginCount.Load() != 3 {
		t.Fatalf("假 200 过期应触发重登: login=%d, want 3", fake.loginCount.Load())
	}

	// 5. 版本不匹配的旧会话直接丢弃并重登。
	if err := store.Put(app.QydkczSessionKey, []byte(`{"version":99,"ticket":"ticket-v3"}`)); err != nil {
		t.Fatal(err)
	}
	if _, err := app.CheckElectricity(context.Background(), deps, cfg, ""); err != nil {
		t.Fatalf("版本不匹配应丢弃重登: %v", err)
	}
	if fake.loginCount.Load() != 4 {
		t.Fatalf("版本不匹配应触发重登: login=%d, want 4", fake.loginCount.Load())
	}

	// 6. ClearElectricitySession 删除会话；重复删除（键不存在）视为成功。
	if err := app.ClearElectricitySession(deps); err != nil {
		t.Fatalf("ClearElectricitySession: %v", err)
	}
	if _, err := store.Get(app.QydkczSessionKey); !errors.Is(err, core.ErrKeyNotFound) {
		t.Errorf("清理后会话应不存在, got err=%v", err)
	}
	if err := app.ClearElectricitySession(deps); err != nil {
		t.Fatalf("键不存在时 ClearElectricitySession 应成功: %v", err)
	}
}

func TestCheckElectricityQydkczUnsupportedAndValidation(t *testing.T) {
	clock := testClock()
	fake := newFakeQydkczServer(t, "<独立学号>", "<独立密码>", "<楼栋>-<房间>", "20.00")

	deps, _, _ := testDeps(clock)
	deps.HTTP = wrapNoRedirect(fake.srv.Client())
	deps.QydkczBaseURL = fake.srv.URL

	baseCfg := model.Config{
		StudentID:           "<教务学号>",
		EduPassword:         "<教务密码>",
		ElectricityProvider: model.ElectricityProviderQydkcz,
		ElectricityRoom:     "<楼栋>-<房间>",
	}

	// 1. qydkcz 传 yearMonth 报 1001，不发请求。
	if _, err := app.CheckElectricity(context.Background(), deps, baseCfg, "2026-12"); model.CodeOf(err) != model.CodeBusinessFailed {
		t.Errorf("qydkcz + yearMonth code = %d, want %d", model.CodeOf(err), model.CodeBusinessFailed)
	}

	// 2. CheckElectricityToday 在 qydkcz 下报 1001，不发请求。
	if _, err := app.CheckElectricityToday(context.Background(), deps, baseCfg); model.CodeOf(err) != model.CodeBusinessFailed {
		t.Errorf("qydkcz CheckElectricityToday code = %d, want %d", model.CodeOf(err), model.CodeBusinessFailed)
	}

	// 3. 缺房间号报 3001。
	noRoom := baseCfg
	noRoom.ElectricityRoom = ""
	if _, err := app.CheckElectricity(context.Background(), deps, noRoom, ""); model.CodeOf(err) != model.CodeCredentialMissing {
		t.Errorf("缺房间号 code = %d, want %d", model.CodeOf(err), model.CodeCredentialMissing)
	}

	// 4. 开启独立认证但缺独立密码（即使填了教务密码）报 3001，绝不混用教务密码。
	sepNoPass := baseCfg
	sepNoPass.ElectricitySeparateAuth = true
	sepNoPass.ElectricityStudentID = "<独立学号>"
	sepNoPass.ElectricityPassword = ""
	if _, err := app.CheckElectricity(context.Background(), deps, sepNoPass, ""); model.CodeOf(err) != model.CodeCredentialMissing {
		t.Errorf("独立认证缺密码 code = %d, want %d", model.CodeOf(err), model.CodeCredentialMissing)
	} else if !strings.Contains(model.MessageOf(err), "密码") {
		t.Errorf("应明确提示缺少密码: %q", model.MessageOf(err))
	}

	// 5. 老配置（只填 ElectricityStudentID、未置 ElectricitySeparateAuth）缺独立密码同样报 3001，不混用教务密码。
	legacyNoPass := baseCfg
	legacyNoPass.ElectricityStudentID = "<独立学号>"
	if _, err := app.CheckElectricity(context.Background(), deps, legacyNoPass, ""); model.CodeOf(err) != model.CodeCredentialMissing {
		t.Errorf("老配置独立学号缺密码 code = %d, want %d", model.CodeOf(err), model.CodeCredentialMissing)
	}

	// 以上校验全部未发出任何网络请求。
	if fake.loginCount.Load() != 0 || fake.queryCount.Load() != 0 {
		t.Fatalf("校验拦截不应触发网络请求: login=%d query=%d", fake.loginCount.Load(), fake.queryCount.Load())
	}

	// 6. 填全独立凭据后（回落 d.HTTP）可正常登录并查询。
	sepOK := sepNoPass
	sepOK.ElectricityPassword = "<独立密码>"
	rep, err := app.CheckElectricity(context.Background(), deps, sepOK, "")
	if err != nil {
		t.Fatalf("独立凭据查询失败: %v", err)
	}
	if rep.Status.Balance != 20.00 || rep.Usage != nil {
		t.Errorf("rep = %+v", rep)
	}
}
