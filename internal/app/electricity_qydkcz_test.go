package app_test

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"net/http"
	"net/http/httptest"
	"strconv"
	"strings"
	"sync"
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
	indexCount  atomic.Int32
	validTicket string
	expireMode  string // "", "302", "html200"
	wantUser    string
	wantPass    string
	wantRoom    string
	wantWID     string
	balance     string
	indexCode   int
	indexWID    string
	indexMsg    string
	queryCode   int   // 非 0 时强制返回业务错误（优先级低于 index/query 次数序列）
	queryCodes  []int // 按查询次数依次返回的 code，用尽后回落 queryCode
	mu          sync.Mutex
}

func newFakeQydkczServer(t *testing.T, wantUser, wantPass, wantRoom, balance string) *fakeQydkczServer {
	t.Helper()
	f := &fakeQydkczServer{
		validTicket: "ticket-v1",
		wantUser:    wantUser,
		wantPass:    wantPass,
		wantRoom:    wantRoom,
		balance:     balance,
		wantWID:     "AQEBAQEBAQEBAQEBAQEBAQ==",
		indexWID:    "AQEBAQEBAQEBAQEBAQEBAQ==",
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
		case "/kddz/electricmeterpost/index":
			n := f.indexCount.Add(1)
			_ = n
			ck, err := r.Cookie("my_client_ticket")
			if err != nil || ck.Value != f.validTicket {
				http.Redirect(w, r, "/rump_frontend/login/", http.StatusFound)
				return
			}
			_ = r.ParseForm()
			if r.Form.Get("openId") == "" || r.Header.Get("X-Wechat-Token") != "" {
				t.Errorf("index 请求不应依赖微信会话头: %q", r.Form.Get("openId"))
			}
			f.mu.Lock()
			code, wid, msg := f.indexCode, f.indexWID, f.indexMsg
			f.mu.Unlock()
			if code == 0 {
				code = 0
				if wid == "" {
					wid = f.wantWID
				}
				fmt.Fprintf(w, `{"msg":"操作成功","code":0,"data":{"wechatId":%q,"wechatUserAccessToken":"token-secret"}}`, wid)
				return
			}
			if msg == "" {
				msg = "获取用户失败请重新打开!"
			}
			fmt.Fprintf(w, `{"msg":%q,"code":%d}`, msg, code)
		case "/kddz/electricmeterpost/electricMeterQuery":
			n := int(f.queryCount.Add(1))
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
			wid := r.Form.Get("wechatUserId")
			f.mu.Lock()
			qcode := f.queryCode
			if len(f.queryCodes) >= n {
				qcode = f.queryCodes[n-1]
			}
			wantWID := f.wantWID
			f.mu.Unlock()
			if qcode != 0 {
				fmt.Fprint(w, `{"msg":"运行时异常:null","code":`+strconv.Itoa(qcode)+`}`)
				return
			}
			if wid == "" || (wantWID != "" && wid != wantWID) {
				fmt.Fprint(w, `{"msg":"运行时异常:null","code":500}`)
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
		ElectricityWechatID: "<openId>",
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
	if _, err := store.Get(app.QydkczIdentityKey); !errors.Is(err, core.ErrKeyNotFound) {
		t.Errorf("清理后身份缓存应不存在, got err=%v", err)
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
		ElectricityWechatID: "<openId>",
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

func TestQydkczWechatCredentialFlows(t *testing.T) {
	const (
		encA   = "AQEBAQEBAQEBAQEBAQEBAQ=="
		encB   = "AgICAgICAgICAgICAgICAg=="
		openID = "<openId>"
		room   = "<楼栋>-<房间>"
	)

	baseCfg := func(wechatCred string) model.Config {
		return model.Config{
			StudentID:           "<学号>",
			EduPassword:         "<密码>",
			ElectricityProvider: model.ElectricityProviderQydkcz,
			ElectricityWechatID: wechatCred,
		}
	}

	t.Run("link with meterId auto fills room and caches identity", func(t *testing.T) {
		fake := newFakeQydkczServer(t, "<学号>", "<密码>", room, "66.80")
		deps, store, _ := testDeps(testClock())
		deps.HTTP = nil
		deps.DualStackHTTP = wrapNoRedirect(fake.srv.Client())
		deps.QydkczBaseURL = fake.srv.URL

		linkMeter := "7-101"
		fake.wantRoom = linkMeter
		cfg := baseCfg("http://qydkcz.gdkm.edu.cn/electricmeter/pages/meterlist/meterquery?wechatUserOpenid=" + openID + "&meterId=" + linkMeter)

		rep, err := app.CheckElectricity(context.Background(), deps, cfg, "")
		if err != nil || rep.Status.Balance != 66.80 || rep.Usage != nil {
			t.Fatalf("首次查询失败: err=%v, rep=%+v", err, rep)
		}
		if fake.indexCount.Load() != 1 || fake.queryCount.Load() != 1 || fake.loginCount.Load() != 1 {
			t.Fatalf("首次应为 1 次 index + 1 次查询 + 1 次登录, got index=%d query=%d login=%d",
				fake.indexCount.Load(), fake.queryCount.Load(), fake.loginCount.Load())
		}
		rawIdent, err := store.Get(app.QydkczIdentityKey)
		if err != nil {
			t.Fatalf("应写入身份缓存: %v", err)
		}
		if strings.Contains(string(rawIdent), openID) || !strings.Contains(string(rawIdent), encA) {
			t.Errorf("身份缓存只存密文与 sourceHash，不落 openId 原文: %s", rawIdent)
		}

		// 第二次命中缓存：0 次 index、复用会话 0 次登录。
		if _, err := app.CheckElectricity(context.Background(), deps, cfg, ""); err != nil {
			t.Fatalf("第二次查询失败: %v", err)
		}
		if fake.indexCount.Load() != 1 || fake.queryCount.Load() != 2 || fake.loginCount.Load() != 1 {
			t.Fatalf("第二次应命中缓存与网关会话: index=%d query=%d login=%d",
				fake.indexCount.Load(), fake.queryCount.Load(), fake.loginCount.Load())
		}
	})

	t.Run("direct 24-char ciphertext skips index", func(t *testing.T) {
		fake := newFakeQydkczServer(t, "<学号>", "<密码>", room, "31.50")
		fake.wantWID = encB
		deps, _, _ := testDeps(testClock())
		deps.DualStackHTTP = wrapNoRedirect(fake.srv.Client())
		deps.QydkczBaseURL = fake.srv.URL

		cfg := baseCfg(encB)
		cfg.ElectricityRoom = room
		rep, err := app.CheckElectricity(context.Background(), deps, cfg, "")
		if err != nil || rep.Status.Balance != 31.50 {
			t.Fatalf("查询失败: %v (%+v)", err, rep)
		}
		if fake.indexCount.Load() != 0 || fake.queryCount.Load() != 1 {
			t.Fatalf("纯密文应 0 次 index 直接查询: index=%d query=%d", fake.indexCount.Load(), fake.queryCount.Load())
		}
	})

	t.Run("missing wechat credential or room returns 3001", func(t *testing.T) {
		fake := newFakeQydkczServer(t, "<学号>", "<密码>", room, "10.00")
		deps, _, _ := testDeps(testClock())
		deps.DualStackHTTP = wrapNoRedirect(fake.srv.Client())
		deps.QydkczBaseURL = fake.srv.URL

		// 未配 ElectricityWechatID
		noWechat := baseCfg("")
		noWechat.ElectricityRoom = room
		if _, err := app.CheckElectricity(context.Background(), deps, noWechat, ""); model.CodeOf(err) != model.CodeCredentialMissing {
			t.Errorf("未配微信凭证 code = %d, want 3001", model.CodeOf(err))
		}

		// 房间号与链接 meterId 均为空
		noRoom := baseCfg("<openId-only>")
		if _, err := app.CheckElectricity(context.Background(), deps, noRoom, ""); model.CodeOf(err) != model.CodeCredentialMissing {
			t.Errorf("缺房间号 code = %d, want 3001", model.CodeOf(err))
		}
		if fake.loginCount.Load() != 0 || fake.queryCount.Load() != 0 || fake.indexCount.Load() != 0 {
			t.Errorf("前置校验失败不应发请求")
		}
	})

	t.Run("invalid openId returns sanitized 3001", func(t *testing.T) {
		fake := newFakeQydkczServer(t, "<学号>", "<密码>", room, "10.00")
		fake.indexCode = 500
		fake.indexMsg = "获取用户失败请重新打开!<隐私>"
		deps, _, _ := testDeps(testClock())
		deps.DualStackHTTP = wrapNoRedirect(fake.srv.Client())
		deps.QydkczBaseURL = fake.srv.URL

		cfg := baseCfg("<bad-openId>")
		cfg.ElectricityRoom = room
		_, err := app.CheckElectricity(context.Background(), deps, cfg, "")
		if model.CodeOf(err) != model.CodeCredentialMissing {
			t.Fatalf("code = %d, want 3001 (%v)", model.CodeOf(err), err)
		}
		if strings.Contains(model.MessageOf(err), "获取用户失败") || strings.Contains(model.MessageOf(err), "隐私") || strings.Contains(err.Error(), "隐私") {
			t.Errorf("上游 msg 不得泄露: %q / %v", model.MessageOf(err), err)
		}
		if fake.queryCount.Load() != 0 {
			t.Errorf("index 换取失败不应继续查询")
		}
	})

	t.Run("stale cached wechatUserId auto refreshes once and recovers", func(t *testing.T) {
		fake := newFakeQydkczServer(t, "<学号>", "<密码>", room, "77.00")
		fake.queryCodes = []int{500, 0}
		deps, _, _ := testDeps(testClock())
		deps.DualStackHTTP = wrapNoRedirect(fake.srv.Client())
		deps.QydkczBaseURL = fake.srv.URL

		cfg := baseCfg(openID)
		cfg.ElectricityRoom = room
		rep, err := app.CheckElectricity(context.Background(), deps, cfg, "")
		if err != nil || rep.Status.Balance != 77.00 {
			t.Fatalf("重换密文后应成功: %v (%+v)", err, rep)
		}
		// 首次缓存未命中 1 次 index，查询 500 后重换再 1 次 index，共 2 次查询。
		if fake.indexCount.Load() != 2 || fake.queryCount.Load() != 2 {
			t.Fatalf("index=%d query=%d, want 2/2", fake.indexCount.Load(), fake.queryCount.Load())
		}
	})

	t.Run("refresh still failing returns sanitized 1001", func(t *testing.T) {
		fake := newFakeQydkczServer(t, "<学号>", "<密码>", room, "10.00")
		fake.queryCode = 500 // 持续 500，上游 msg 为「运行时异常:null」
		deps, _, _ := testDeps(testClock())
		deps.DualStackHTTP = wrapNoRedirect(fake.srv.Client())
		deps.QydkczBaseURL = fake.srv.URL

		cfg := baseCfg(openID)
		cfg.ElectricityRoom = room
		_, err := app.CheckElectricity(context.Background(), deps, cfg, "")
		if model.CodeOf(err) != model.CodeBusinessFailed {
			t.Fatalf("code = %d, want 1001 (%v)", model.CodeOf(err), err)
		}
		if !strings.Contains(model.MessageOf(err), "微信电费凭证") || strings.Contains(model.MessageOf(err), "运行时异常") {
			t.Errorf("应返回脱敏 1001 文案: %q", model.MessageOf(err))
		}
		if fake.indexCount.Load() != 2 || fake.queryCount.Load() != 2 {
			t.Errorf("应只重换一次密文与重试一次查询: index=%d query=%d", fake.indexCount.Load(), fake.queryCount.Load())
		}
	})

	t.Run("direct ciphertext code 500 returns 1001 without index", func(t *testing.T) {
		fake := newFakeQydkczServer(t, "<学号>", "<密码>", room, "10.00")
		fake.queryCode = 500
		deps, _, _ := testDeps(testClock())
		deps.DualStackHTTP = wrapNoRedirect(fake.srv.Client())
		deps.QydkczBaseURL = fake.srv.URL

		cfg := baseCfg(encA)
		cfg.ElectricityRoom = room
		_, err := app.CheckElectricity(context.Background(), deps, cfg, "")
		if model.CodeOf(err) != model.CodeBusinessFailed {
			t.Fatalf("code = %d, want 1001 (%v)", model.CodeOf(err), err)
		}
		if fake.indexCount.Load() != 0 || fake.queryCount.Load() != 1 {
			t.Errorf("纯密文 1001 不应调 index: index=%d query=%d", fake.indexCount.Load(), fake.queryCount.Load())
		}
	})

	t.Run("ClearElectricitySession clears both keys", func(t *testing.T) {
		fake := newFakeQydkczServer(t, "<学号>", "<密码>", room, "10.00")
		deps, store, _ := testDeps(testClock())
		deps.DualStackHTTP = wrapNoRedirect(fake.srv.Client())
		deps.QydkczBaseURL = fake.srv.URL

		cfg := baseCfg(openID)
		cfg.ElectricityRoom = room
		if _, err := app.CheckElectricity(context.Background(), deps, cfg, ""); err != nil {
			t.Fatal(err)
		}
		if _, err := store.Get(app.QydkczSessionKey); err != nil {
			t.Fatal("会话应已保存")
		}
		if _, err := store.Get(app.QydkczIdentityKey); err != nil {
			t.Fatal("身份缓存应已保存")
		}
		if err := app.ClearElectricitySession(deps); err != nil {
			t.Fatal(err)
		}
		if _, err := store.Get(app.QydkczSessionKey); !errors.Is(err, core.ErrKeyNotFound) {
			t.Error("会话未清除")
		}
		if _, err := store.Get(app.QydkczIdentityKey); !errors.Is(err, core.ErrKeyNotFound) {
			t.Error("身份缓存未清除")
		}
	})

	t.Run("sourceHash mismatch never reuses other openId cache", func(t *testing.T) {
		fake := newFakeQydkczServer(t, "<学号>", "<密码>", room, "88.00")
		fake.wantWID = encB
		fake.indexWID = encB
		deps, store, _ := testDeps(testClock())
		deps.DualStackHTTP = wrapNoRedirect(fake.srv.Client())
		deps.QydkczBaseURL = fake.srv.URL

		// 预置属于其他 openId 的旧缓存（sourceHash 不匹配当前 openID，且密文不是服务端认可的 encB）。
		_ = store.Put(app.QydkczIdentityKey, []byte(`{"version":1,"wechatUserId":"AwMDAwMDAwMDAwMDAwMDAwMw==","sourceHash":"deadbeef","updatedAt":"2026-01-01T00:00:00Z"}`))
		fake.indexWID = encB
		fake.wantWID = encB

		cfg := baseCfg(openID)
		cfg.ElectricityRoom = room
		rep, err := app.CheckElectricity(context.Background(), deps, cfg, "")
		if err != nil || rep.Status.Balance != 88.00 {
			t.Fatalf("切换 openId 后查询失败: %v", err)
		}
		// 旧密文若是被拿去查询，fake 会返回 500（wantWID=encB），所以成功本身即证明没用旧密文。
		if fake.indexCount.Load() != 1 || fake.queryCount.Load() != 1 {
			t.Fatalf("应重换密文而非复用旧缓存: index=%d query=%d", fake.indexCount.Load(), fake.queryCount.Load())
		}
	})
}
