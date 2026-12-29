package electricity

import (
	"bytes"
	"compress/gzip"
	"context"
	"crypto/x509"
	"fmt"
	"net/http"
	"net/http/httptest"
	"net/url"
	"strings"
	"sync/atomic"
	"testing"

	"github.com/EchoPing07/kemaolife/internal/core/model"
)

type noRedirectClient struct {
	client *http.Client
}

func newTestNoRedirectClient(c *http.Client) *noRedirectClient {
	cp := *c
	cp.CheckRedirect = func(*http.Request, []*http.Request) error {
		return http.ErrUseLastResponse
	}
	return &noRedirectClient{client: &cp}
}

func (n *noRedirectClient) Do(req *http.Request) (*http.Response, error) {
	return n.client.Do(req)
}

func (n *noRedirectClient) DoNoRedirect(req *http.Request) (*http.Response, error) {
	return n.client.Do(req)
}

const fakeQydkczCASHTML = `<html><body>
<form action="/webvpn/cas/login?service=http%3A%2F%2Fqydkcz.gdkm.edu.cn%2F" method="post">
  <input type="hidden" name="__VIEWSTATE" value="VS_TOKEN" />
  <input type="hidden" name="__VIEWSTATEGENERATOR" value="GEN_TOKEN" />
  <input type="hidden" name="__EVENTVALIDATION" value="EV_TOKEN" />
  <input type="text" name="signupInputUserName" value="" />
  <input type="password" name="signupInputPassword" value="" />
  <input type="submit" name="btn_login" value="登录" />
</form>
</body></html>`

func TestQydkczLoginAndQuerySuccess(t *testing.T) {
	var wechatTouched atomic.Int32
	var srvURL string
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch r.URL.Path {
		case "/rump_frontend/login/":
			http.SetCookie(w, &http.Cookie{
				Name:     "my_client_ticket",
				Value:    "init-ticket",
				Domain:   "gdkm.edu.cn",
				Path:     "/",
				HttpOnly: true,
			})
			w.Header().Set("Content-Type", "text/html; charset=utf-8")
			fmt.Fprintf(w, `<html><body><a href="%s/webvpn/jump" id="url">redirect</a></body></html>`, srvURL)

		case "/webvpn/jump":
			ck, err := r.Cookie("my_client_ticket")
			if err != nil || ck.Value != "init-ticket" {
				t.Errorf("step 2 应携带初始 my_client_ticket, got %v %v", ck, err)
			}
			http.SetCookie(w, &http.Cookie{Name: "CAS_SessionId", Value: "cas-sso-1", Path: "/"})
			http.Redirect(w, r, "/webvpn/cas/login?service=http%3A%2F%2Fqydkcz.gdkm.edu.cn%2F", http.StatusFound)

		case "/webvpn/cas/login":
			if r.Method == http.MethodGet {
				if got := r.Header.Get("Accept-Encoding"); got != "identity" {
					t.Errorf("CAS GET 应携带 Accept-Encoding: identity, got %q", got)
				}
				// 模拟 rump 返回空 Content-Encoding 头（api-docs/010 §6.1）。
				w.Header()["Content-Encoding"] = []string{""}
				w.Header().Set("Content-Type", "text/html; charset=utf-8")
				fmt.Fprint(w, fakeQydkczCASHTML)
				return
			}
			if err := r.ParseForm(); err != nil {
				t.Fatalf("ParseForm: %v", err)
			}
			if r.Form.Get("__VIEWSTATE") != "VS_TOKEN" ||
				r.Form.Get("__VIEWSTATEGENERATOR") != "GEN_TOKEN" ||
				r.Form.Get("__EVENTVALIDATION") != "EV_TOKEN" ||
				r.Form.Get("signupInputUserName") != "<学号>" ||
				r.Form.Get("signupInputPassword") != "<密码>" ||
				r.Form.Get("btn_login") != "登录" {
				t.Errorf("CAS 表单字段不完整: %+v", r.Form)
			}
			ck, err := r.Cookie("CAS_SessionId")
			if err != nil || ck.Value != "cas-sso-1" {
				t.Errorf("CAS POST 应携带中间跳的 CAS_SessionId, got %v %v", ck, err)
			}
			http.Redirect(w, r, "/rump_frontend/loginFromCas/?ticket=ST-123", http.StatusFound)

		case "/rump_frontend/loginFromCas/":
			if r.URL.Query().Get("ticket") != "ST-123" {
				t.Errorf("ticket = %q", r.URL.Query().Get("ticket"))
			}
			http.SetCookie(w, &http.Cookie{
				Name:     "my_client_ticket",
				Value:    "authed-ticket-99",
				Domain:   "gdkm.edu.cn",
				Path:     "/",
				HttpOnly: true,
			})
			// 业务站会继续 302 到微信 OAuth，客户端必须在这里停住。
			http.Redirect(w, r, "/kddz/wechat/accredit/electricmeter", http.StatusFound)

		case "/kddz/wechat/accredit/electricmeter":
			wechatTouched.Add(1)
			http.Error(w, "should not touch wechat oauth", http.StatusInternalServerError)

		case "/kddz/electricmeterpost/electricMeterQuery":
			if r.Method != http.MethodPost {
				t.Errorf("method = %s", r.Method)
			}
			ck, err := r.Cookie("my_client_ticket")
			if err != nil || ck.Value != "authed-ticket-99" {
				t.Errorf("查询请求应仅携带已认证 my_client_ticket, got %v %v", ck, err)
			}
			if _, err := r.Cookie("CAS_SessionId"); err == nil {
				t.Error("查询请求不得携带 CAS_SessionId")
			}
			if err := r.ParseForm(); err != nil {
				t.Fatalf("ParseForm: %v", err)
			}
			if r.Form.Get("electricUserUid") != "<楼栋>-<房间>" {
				t.Errorf("electricUserUid = %q", r.Form.Get("electricUserUid"))
			}
			if r.Form.Get("wechatUserId") != "AAAAAAAAAAAAAAAAAAAAAA==" {
				t.Errorf("wechatUserId = %q", r.Form.Get("wechatUserId"))
			}
			w.Header().Set("Content-Type", "application/json;charset=UTF-8")
			fmt.Fprint(w, `{"msg":"操作成功","code":0,"data":{"querycode":"1","shengyu":"58.75","zhuangtai":null,"leiji":"1234.56","querymsg":"三回路特殊状态查询成功"}}`)

		default:
			http.NotFound(w, r)
		}
	}))
	defer srv.Close()
	srvURL = srv.URL

	c := NewQydkczClient(newTestNoRedirectClient(srv.Client()), srv.URL)
	ticket, err := c.Login(context.Background(), "<学号>", "<密码>")
	if err != nil {
		t.Fatalf("Login: %v", err)
	}
	if ticket != "authed-ticket-99" {
		t.Fatalf("ticket = %q, want authed-ticket-99", ticket)
	}
	if wechatTouched.Load() != 0 {
		t.Fatalf("登录流程绝不能跟随到微信 OAuth，实测触发 %d 次", wechatTouched.Load())
	}

	status, err := c.Query(context.Background(), ticket, "<楼栋>-<房间>", "AAAAAAAAAAAAAAAAAAAAAA==")
	if err != nil {
		t.Fatalf("Query: %v", err)
	}
	if status.Provider != model.ElectricityProviderQydkcz {
		t.Errorf("Provider = %q, want qydkcz", status.Provider)
	}
	if status.RoomName != "<楼栋>-<房间>" {
		t.Errorf("RoomName = %q", status.RoomName)
	}
	if status.Balance != 58.75 || status.Unit != "度" || status.BusinessType != 0 {
		t.Errorf("status = %+v", status)
	}
	if status.MeterStatus != "" {
		t.Errorf("null zhuangtai 应映射为空串, got %q", status.MeterStatus)
	}
	if status.TodayUse != nil || status.DailyAvg != nil || status.EstimatedDays != nil {
		t.Errorf("qydkcz 不应生成 todayUse/dailyAvg/estimatedDays: %+v", status)
	}
}

func TestQydkczLoginWrongPassword(t *testing.T) {
	var srvURL string
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch r.URL.Path {
		case "/rump_frontend/login/":
			http.SetCookie(w, &http.Cookie{Name: "my_client_ticket", Value: "init", Path: "/"})
			fmt.Fprintf(w, `<a id="url" href="%s/webvpn/cas/login">go</a>`, srvURL)
		case "/webvpn/cas/login":
			// GET 与密码错误后的 POST 都返回含 signupInputUserName 的登录页。
			fmt.Fprint(w, fakeQydkczCASHTML)
		}
	}))
	defer srv.Close()
	srvURL = srv.URL

	c := NewQydkczClient(newTestNoRedirectClient(srv.Client()), srv.URL)
	_, err := c.Login(context.Background(), "<学号>", "<错误密码>")
	if model.CodeOf(err) != model.CodeUpstreamRejected {
		t.Fatalf("code = %d, want %d (%v)", model.CodeOf(err), model.CodeUpstreamRejected, err)
	}
}

func TestQydkczQueryExpiredOn302AndFake200HTML(t *testing.T) {
	t.Run("302 redirect to rump login", func(t *testing.T) {
		srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			http.Redirect(w, r, "/rump_frontend/login/?next=http%3A%2F%2Fqydkcz.gdkm.edu.cn%2F", http.StatusFound)
		}))
		defer srv.Close()

		c := NewQydkczClient(newTestNoRedirectClient(srv.Client()), srv.URL)
		_, err := c.Query(context.Background(), "expired-ticket", "<楼栋>-<房间>", "AAAAAAAAAAAAAAAAAAAAAA==")
		if model.CodeOf(err) != model.CodeSessionExpired {
			t.Fatalf("code = %d, want %d (%v)", model.CodeOf(err), model.CodeSessionExpired, err)
		}
	})

	t.Run("HTTP 200 HTML login page", func(t *testing.T) {
		srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			w.Header().Set("Content-Type", "text/html")
			fmt.Fprint(w, `<html><script>location.href="/rump_frontend/login/";</script></html>`)
		}))
		defer srv.Close()

		c := NewQydkczClient(newTestNoRedirectClient(srv.Client()), srv.URL)
		_, err := c.Query(context.Background(), "expired-ticket", "<楼栋>-<房间>", "AAAAAAAAAAAAAAAAAAAAAA==")
		if model.CodeOf(err) != model.CodeSessionExpired {
			t.Fatalf("code = %d, want %d (%v)", model.CodeOf(err), model.CodeSessionExpired, err)
		}
	})
}

func TestQydkczQuerySanitizesUpstreamBusinessErrors(t *testing.T) {
	cases := []struct {
		name string
		body string
	}{
		{
			name: "nonzero code",
			body: `{"msg":"内部错误：房间<隐私敏感词>不存在","code":500,"data":null}`,
		},
		{
			name: "querycode not 1",
			body: `{"msg":"操作成功","code":0,"data":{"querycode":"0","shengyu":"","zhuangtai":null,"querymsg":"未找到用户<隐私敏感词>"}}`,
		},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
				fmt.Fprint(w, tc.body)
			}))
			defer srv.Close()

			c := NewQydkczClient(newTestNoRedirectClient(srv.Client()), srv.URL)
			_, err := c.Query(context.Background(), "valid-ticket", "<楼栋>-<房间>", "AAAAAAAAAAAAAAAAAAAAAA==")
			if model.CodeOf(err) != model.CodeBusinessFailed {
				t.Fatalf("code = %d, want %d (%v)", model.CodeOf(err), model.CodeBusinessFailed, err)
			}
			if strings.Contains(err.Error(), "隐私敏感词") || strings.Contains(model.MessageOf(err), "隐私敏感词") {
				t.Errorf("上游 msg / querymsg 严禁透出: %v", err)
			}
		})
	}
}

func TestQydkczQueryInvalidShengyuAndMeterStatus(t *testing.T) {
	t.Run("invalid shengyu returns 4002", func(t *testing.T) {
		srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			fmt.Fprint(w, `{"msg":"操作成功","code":0,"data":{"querycode":"1","shengyu":"not-a-number","zhuangtai":"正常"}}`)
		}))
		defer srv.Close()

		c := NewQydkczClient(newTestNoRedirectClient(srv.Client()), srv.URL)
		_, err := c.Query(context.Background(), "valid-ticket", "<楼栋>-<房间>", "AAAAAAAAAAAAAAAAAAAAAA==")
		if model.CodeOf(err) != model.CodeMalformedResponse {
			t.Fatalf("code = %d, want %d (%v)", model.CodeOf(err), model.CodeMalformedResponse, err)
		}
	})

	t.Run("string zhuangtai preserved", func(t *testing.T) {
		srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			fmt.Fprint(w, `{"msg":"操作成功","code":0,"data":{"querycode":"1","shengyu":"12.50","zhuangtai":"合闸"}}`)
		}))
		defer srv.Close()

		c := NewQydkczClient(newTestNoRedirectClient(srv.Client()), srv.URL)
		st, err := c.Query(context.Background(), "valid-ticket", "<楼栋>-<房间>", "AAAAAAAAAAAAAAAAAAAAAA==")
		if err != nil {
			t.Fatalf("Query: %v", err)
		}
		if st.Balance != 12.50 || st.MeterStatus != "合闸" {
			t.Errorf("status = %+v", st)
		}
	})
}

func TestQydkczNetworkErrorIncludesHint(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {}))
	deadURL := srv.URL
	srv.Close()

	c := NewQydkczClient(newTestNoRedirectClient(srv.Client()), deadURL)
	_, err := c.Query(context.Background(), "ticket", "<楼栋>-<房间>", "AAAAAAAAAAAAAAAAAAAAAA==")
	if model.CodeOf(err) != model.CodeNetworkDown {
		t.Fatalf("code = %d, want %d", model.CodeOf(err), model.CodeNetworkDown)
	}
	if !strings.Contains(model.MessageOf(err), "IPv6") {
		t.Errorf("网络错误应含 IPv6 提示: %q", model.MessageOf(err))
	}
}

type failingDoer struct{ err error }

func (f failingDoer) Do(*http.Request) (*http.Response, error)           { return nil, f.err }
func (f failingDoer) DoNoRedirect(*http.Request) (*http.Response, error) { return nil, f.err }

func TestQydkczTLSErrorUsesDedicatedHint(t *testing.T) {
	c := NewQydkczClient(failingDoer{
		err: &url.Error{Op: "Get", URL: "https://webvpn.gdkm.edu.cn/cas", Err: x509.UnknownAuthorityError{}},
	}, "http://qydkcz.gdkm.edu.cn")

	_, err := c.Login(context.Background(), "<学号>", "<密码>")
	if model.CodeOf(err) != model.CodeNetworkDown {
		t.Fatalf("code = %d, want %d", model.CodeOf(err), model.CodeNetworkDown)
	}
	msg := model.MessageOf(err)
	if !strings.Contains(msg, "安全连接校验失败") {
		t.Errorf("TLS 校验失败应提示安全连接校验失败: %q", msg)
	}
	if strings.Contains(msg, "IPv6") || strings.Contains(msg, "x509") {
		t.Errorf("TLS 校验失败不应混用 IPv6 文案或透出底层原文: %q", msg)
	}
}

func TestQydkczCookiePoolCrossSubdomain(t *testing.T) {
	pool := newQydkczCookiePool()
	u1, _ := url.Parse("http://qydkcz.gdkm.edu.cn/rump_frontend/login/")
	pool.absorb(u1, []*http.Cookie{
		{Name: "my_client_ticket", Value: "init-1", Domain: "gdkm.edu.cn", Path: "/"},
	})

	u2, _ := url.Parse("https://webvpn.gdkm.edu.cn/webvpn/cas/login")
	req2, _ := http.NewRequest(http.MethodGet, u2.String(), nil)
	pool.attach(req2)
	if ck, err := req2.Cookie("my_client_ticket"); err != nil || ck.Value != "init-1" {
		t.Fatalf("Domain=gdkm.edu.cn 应跨子域匹配 webvpn.gdkm.edu.cn, got %v %v", ck, err)
	}

	// webvpn 写入 host-only CAS_SessionId 与更新后的跨子域 my_client_ticket。
	pool.absorb(u2, []*http.Cookie{
		{Name: "CAS_SessionId", Value: "sso-only-webvpn", Path: "/"},
		{Name: "my_client_ticket", Value: "authed-2", Domain: ".gdkm.edu.cn", Path: "/"},
	})

	req3, _ := http.NewRequest(http.MethodGet, "http://qydkcz.gdkm.edu.cn/kddz/", nil)
	pool.attach(req3)
	if ck, err := req3.Cookie("my_client_ticket"); err != nil || ck.Value != "authed-2" {
		t.Fatalf("更新后的 ticket 应生效, got %v %v", ck, err)
	}
	if _, err := req3.Cookie("CAS_SessionId"); err == nil {
		t.Error("host-only CAS_SessionId 不得泄漏到 qydkcz.gdkm.edu.cn")
	}
	if pool.ticket() != "authed-2" {
		t.Errorf("pool.ticket() = %q, want authed-2", pool.ticket())
	}
}

func TestQydkczLoginGzipVariants(t *testing.T) {
	compress := func(s string, truncated bool) []byte {
		var buf bytes.Buffer
		zw := gzip.NewWriter(&buf)
		_, _ = zw.Write([]byte(s))
		_ = zw.Flush()
		if truncated {
			// Z_SYNC_FLUSH 后未 Close，缺 gzip footer（api-docs/010 §6.1）。
			return append([]byte(nil), buf.Bytes()...)
		}
		_ = zw.Close()
		return append([]byte(nil), buf.Bytes()...)
	}

	cases := []struct {
		name     string
		encoding string
		body     []byte
		wantCode model.ErrorCode
	}{
		{
			name:     "truncated gzip login page",
			encoding: "gzip",
			body:     compress(fakeQydkczCASHTML, true),
			wantCode: model.CodeOK,
		},
		{
			name:     "complete gzip login page",
			encoding: "GZIP",
			body:     compress(fakeQydkczCASHTML, false),
			wantCode: model.CodeOK,
		},
		{
			name:     "empty Content-Encoding plain text",
			encoding: "",
			body:     []byte(fakeQydkczCASHTML),
			wantCode: model.CodeOK,
		},
		{
			name:     "corrupted gzip stream",
			encoding: "gzip",
			body:     []byte("not-a-valid-gzip-stream-at-all"),
			wantCode: model.CodeMalformedResponse,
		},
	}

	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			var srvURL string
			srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
				switch r.URL.Path {
				case "/rump_frontend/login/":
					http.SetCookie(w, &http.Cookie{Name: "my_client_ticket", Value: "init-ticket", Path: "/"})
					fmt.Fprintf(w, `<a id="url" href="%s/webvpn/cas/login">go</a>`, srvURL)
				case "/webvpn/cas/login":
					if r.Method == http.MethodGet {
						w.Header()["Content-Encoding"] = []string{tc.encoding}
						_, _ = w.Write(tc.body)
						return
					}
					http.Redirect(w, r, "/rump_frontend/loginFromCas/?ticket=ST-gzip", http.StatusFound)
				case "/rump_frontend/loginFromCas/":
					http.SetCookie(w, &http.Cookie{Name: "my_client_ticket", Value: "authed-gzip-ticket", Path: "/"})
					http.Redirect(w, r, "/kddz/wechat/accredit/electricmeter", http.StatusFound)
				}
			}))
			defer srv.Close()
			srvURL = srv.URL

			c := NewQydkczClient(newTestNoRedirectClient(srv.Client()), srv.URL)
			ticket, err := c.Login(context.Background(), "<学号>", "<密码>")
			if tc.wantCode == model.CodeOK {
				if err != nil || ticket != "authed-gzip-ticket" {
					t.Fatalf("Login = (%q, %v), want success", ticket, err)
				}
			} else if model.CodeOf(err) != tc.wantCode {
				t.Fatalf("Login code = %d, want %d (%v)", model.CodeOf(err), tc.wantCode, err)
			}
		})
	}
}

func TestQydkczQueryEmptyWechatUserID(t *testing.T) {
	c := NewQydkczClient(nil, "http://127.0.0.1:1")
	_, err := c.Query(context.Background(), "ticket", "<楼栋>-<房间>", "")
	if model.CodeOf(err) != model.CodeCredentialMissing {
		t.Fatalf("code = %d, want %d", model.CodeOf(err), model.CodeCredentialMissing)
	}
}

func TestParseOpenIDInput(t *testing.T) {
	cases := []struct {
		name      string
		raw       string
		wantOpen  string
		wantMeter string
	}{
		{
			name:      "url with wechatUserOpenid and meterId",
			raw:       "http://qydkcz.gdkm.edu.cn/electricmeter/pages/meterlist/meterquery?wechatUserOpenid=<openId>&meterId=7-101",
			wantOpen:  "<openId>",
			wantMeter: "7-101",
		},
		{
			name:      "url prefers wechatUserOpenid over openId",
			raw:       "https://qydkcz.gdkm.edu.cn/pages?wechatUserOpenid=%20<openId-main>%20&openId=<openId-2>&meterId=%208-205%20",
			wantOpen:  "<openId-main>",
			wantMeter: "8-205",
		},
		{
			name:      "url with openId and meterId",
			raw:       "https://qydkcz.gdkm.edu.cn/pages?openId=<openId-2>&meterId=8-205",
			wantOpen:  "<openId-2>",
			wantMeter: "8-205",
		},
		{
			name:      "url without openId still extracts meterId",
			raw:       "http://qydkcz.gdkm.edu.cn/?meterId=7-102",
			wantOpen:  "",
			wantMeter: "7-102",
		},
		{
			name:     "bare url returns empty openId not url text",
			raw:      "http://qydkcz.gdkm.edu.cn/",
			wantOpen: "",
		},
		{
			name:     "plain openId",
			raw:      "  <openId-plain>  ",
			wantOpen: "<openId-plain>",
		},
		{
			name:     "24-char base64 treated as plain text not direct credential",
			raw:      "AAAAAAAAAAAAAAAAAAAAAA==",
			wantOpen: "AAAAAAAAAAAAAAAAAAAAAA==",
		},
		{
			name: "empty",
			raw:  "   ",
		},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			open, meter := ParseOpenIDInput(tc.raw)
			if open != tc.wantOpen || meter != tc.wantMeter {
				t.Errorf("ParseOpenIDInput(%q) = (%q, %q), want (%q, %q)",
					tc.raw, open, meter, tc.wantOpen, tc.wantMeter)
			}
		})
	}
}

func TestResolveWechatUserID(t *testing.T) {
	const encrypted = "AAAAAAAAAAAAAAAAAAAAAA=="
	cases := []struct {
		name     string
		status   int
		body     string
		wantID   string
		wantCode model.ErrorCode
	}{
		{
			name:     "code 0 returns wechatId",
			status:   http.StatusOK,
			body:     `{"code":0,"data":{"wechatId":"` + encrypted + `","wechatUserAccessToken":"super-secret-token"}}`,
			wantID:   encrypted,
			wantCode: model.CodeOK,
		},
		{
			name:     "code 500 returns 3001 without upstream msg",
			status:   http.StatusOK,
			body:     `{"code":500,"msg":"获取用户失败请重新打开!<敏感>"}`,
			wantCode: model.CodeCredentialMissing,
		},
		{
			name:     "302 returns 3002",
			status:   http.StatusFound,
			wantCode: model.CodeSessionExpired,
		},
		{
			name:     "non JSON 200 returns 3002",
			status:   http.StatusOK,
			body:     `<html>login</html>`,
			wantCode: model.CodeSessionExpired,
		},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
				if r.URL.Path != "/kddz/electricmeterpost/index" || r.Method != http.MethodPost {
					t.Errorf("unexpected request %s %s", r.Method, r.URL.Path)
				}
				ck, err := r.Cookie("my_client_ticket")
				if err != nil || ck.Value != "gw-ticket" {
					t.Errorf("my_client_ticket cookie = %v %v", ck, err)
				}
				_ = r.ParseForm()
				if r.Form.Get("openId") != "<openId>" {
					t.Errorf("form openId = %q", r.Form.Get("openId"))
				}
				if tc.status == http.StatusFound {
					w.Header().Set("Location", "/rump_frontend/login/")
				}
				w.WriteHeader(tc.status)
				_, _ = fmt.Fprint(w, tc.body)
			}))
			defer srv.Close()

			c := NewQydkczClient(newTestNoRedirectClient(srv.Client()), srv.URL)
			got, err := c.ResolveWechatUserID(context.Background(), "gw-ticket", "<openId>")
			if model.CodeOf(err) != tc.wantCode {
				t.Fatalf("code = %d, want %d (%v)", model.CodeOf(err), tc.wantCode, err)
			}
			if tc.wantCode == model.CodeOK && got != tc.wantID {
				t.Errorf("wechatId = %q, want %q", got, tc.wantID)
			}
			if err != nil && (strings.Contains(err.Error(), "获取用户失败") || strings.Contains(err.Error(), "敏感") || strings.Contains(err.Error(), "super-secret-token")) {
				t.Errorf("错误不得泄露上游 msg 或其他字段: %v", err)
			}
		})
	}
}
