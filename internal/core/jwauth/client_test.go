package jwauth

import (
	"context"
	"fmt"
	"io"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/porttest"
)

const (
	testUser = "<学号>"
	testPass = "<密码>"
)

type noRedirDoer struct{ Client *http.Client }

func (d noRedirDoer) Do(req *http.Request) (*http.Response, error) { return d.Client.Do(req) }

func (d noRedirDoer) DoNoRedirect(req *http.Request) (*http.Response, error) {
	c := *d.Client
	c.CheckRedirect = func(*http.Request, []*http.Request) error { return http.ErrUseLastResponse }
	return c.Do(req)
}

func TestSessionStoreRoundTripAndClear(t *testing.T) {
	store := porttest.NewMemStore()
	now := time.Date(2026, 12, 10, 10, 0, 0, 0, time.Local)
	want := map[string]string{
		SessionCookie:    "sess-1",
		ServerCookie:     "srv-1",
		CASSessionCookie: "cas-1",
	}
	if err := SaveSession(store, now, want); err != nil {
		t.Fatalf("SaveSession: %v", err)
	}
	got, err := LoadSession(store)
	if err != nil {
		t.Fatalf("LoadSession: %v", err)
	}
	for k, v := range want {
		if got[k] != v {
			t.Errorf("cookie %s = %q, want %q", k, got[k], v)
		}
	}
	if err := ClearSession(store); err != nil {
		t.Fatalf("ClearSession: %v", err)
	}
	if _, err := LoadSession(store); err == nil {
		t.Fatal("清理后 LoadSession 应返回错误")
	}
}

func TestLoginPathCookieAndLogoutBeforeLogin(t *testing.T) {
	var casMux http.ServeMux
	var jsbSrv *httptest.Server

	jsbMux := http.NewServeMux()
	jsbMux.HandleFunc("/jsxsd/", func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Query().Get("ticket") != "" {
			w.Header().Add("Set-Cookie", ServerCookie+"=srv-1;path=/")
			http.Redirect(w, r, "/jsxsd/framework/xsMainV.htmlx;"+SessionCookie+"=sess-path", http.StatusFound)
			return
		}
		w.WriteHeader(http.StatusNotFound)
	})
	jsbMux.HandleFunc(HomePath, func(w http.ResponseWriter, r *http.Request) {
		a, e1 := r.Cookie(SessionCookie)
		b, e2 := r.Cookie(ServerCookie)
		if e1 != nil || e2 != nil || a.Value != "sess-path" || b.Value != "srv-1" {
			_, _ = io.WriteString(w, `<script languge='javascript'>window.location.href='https://aic.gdkm.edu.cn/cas_server/?service=http%3A%2F%2Fjw.gdkm.edu.cn%2Fjsxsd%2Fframework%2FxsMainV.htmlx'</script>`)
			return
		}
		fmt.Fprint(w, `<html><body><div class="jsxsd">教务首页</div></body></html>`)
	})
	jsbSrv = httptest.NewServer(jsbMux)
	defer jsbSrv.Close()

	casMux.HandleFunc(CASLogoutPath, func(w http.ResponseWriter, r *http.Request) {
		http.SetCookie(w, &http.Cookie{Name: CASSessionCookie, Value: "", Path: "/", MaxAge: -1})
		w.WriteHeader(http.StatusNotFound) // 登出端点 404 不应阻断登录
	})
	casMux.HandleFunc(CASLoginPath, func(w http.ResponseWriter, r *http.Request) {
		if r.Method == http.MethodGet {
			if ck, err := r.Cookie(CASSessionCookie); err == nil && ck.Value != "" {
				http.Redirect(w, r, jsbSrv.URL+"/jsxsd/?ticket=ST-SSO", http.StatusFound)
				return
			}
			fmt.Fprint(w, `<form><input id="__VIEWSTATE" value="vs"/><input id="__VIEWSTATEGENERATOR" value="vg"/><input id="__EVENTVALIDATION" value="ev"/><input name="signupInputUserName"/><input name="signupInputPassword"/></form>`)
			return
		}
		_ = r.ParseForm()
		if r.Form.Get(CASFieldUser) != testUser || r.Form.Get(CASFieldPass) != testPass {
			fmt.Fprint(w, `<title>统一身份认证平台</title><input name="signupInputUserName"/>`)
			return
		}
		http.SetCookie(w, &http.Cookie{Name: CASSessionCookie, Value: "cas-1", Path: "/"})
		http.Redirect(w, r, jsbSrv.URL+"/jsxsd/?ticket=ST-1", http.StatusFound)
	})
	casSrv := httptest.NewServer(&casMux)
	defer casSrv.Close()

	c := NewClient(noRedirDoer{Client: &http.Client{}}, casSrv.URL, jsbSrv.URL)
	c.SetCookies(map[string]string{CASSessionCookie: "cas-stale"})

	if err := c.Login(context.Background(), testUser, testPass); err != nil {
		t.Fatalf("Login: %v", err)
	}
	if !c.HasSession() || c.Cookies()[SessionCookie] != "sess-path" {
		t.Fatalf("未吸收路径参数 Cookie: %v", c.SessionCookieNames())
	}
	alive, err := c.IsAlive(context.Background())
	if err != nil || !alive {
		t.Fatalf("登录后 IsAlive = %v, err = %v", alive, err)
	}

	// 错误密码报 4003
	c2 := NewClient(noRedirDoer{Client: &http.Client{}}, casSrv.URL, jsbSrv.URL)
	if err := c2.Login(context.Background(), testUser, "wrong"); model.CodeOf(err) != model.CodeUpstreamRejected {
		t.Errorf("错误密码 code = %d, want %d", model.CodeOf(err), model.CodeUpstreamRejected)
	}
}

func TestLooksLoggedOutAndJsxsdPage(t *testing.T) {
	stub188 := `<script languge='javascript'>window.location.href='https://aic.gdkm.edu.cn/cas_server/?service=http%3A%2F%2Fjw.gdkm.edu.cn%2Fjsxsd%2Fframework%2FxsMainV.htmlx'</script>`
	if !LooksLoggedOut(stub188) {
		t.Error("188 字节跳转桩页应判为已登出")
	}
	if LooksLikeJsxsdPage(stub188) {
		t.Error("188 字节跳转桩页不得判为教务内页")
	}
	if !LooksLoggedOut(`<title>统一身份认证平台</title><input name="signupInputUserName" />`) {
		t.Error("CAS 登录页应判为已登出")
	}
	if !LooksLikeJsxsdPage(`<html><body>` + strings.Repeat("a", 9000) + `</body></html>`) {
		t.Error("大体积教务页应判为有效")
	}
}
