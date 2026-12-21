package jwauth

import (
	"context"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"regexp"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

const (
	// maxRedirects 是手动跟随的上限；CAS 正常链路是 3 跳。
	maxRedirects = 8

	// maxResponseBytes 限制单次教务响应读取上限（8 MiB）。
	maxResponseBytes = 8 << 20

	// jsRedirectStubLimit 是跳转桩页的长度上限（实测 168~188 字节，留 5 倍余量）。
	jsRedirectStubLimit = 1024

	// jsRealPageMinBytes 是「有真实内容」的最小长度：实测课表锚点页 50 KB、教务主页 100 KB 量级。
	jsRealPageMinBytes = 8 << 10
)

var (
	reViewState = regexp.MustCompile(`id="__VIEWSTATE"\s+value="([^"]*)"`)
	reVSGen     = regexp.MustCompile(`id="__VIEWSTATEGENERATOR"\s+value="([^"]*)"`)
	reEventVal  = regexp.MustCompile(`id="__EVENTVALIDATION"\s+value="([^"]*)"`)
)

// Client 管理教务 CAS 登录、会话 Cookie 吸收与会话判活。
type Client struct {
	doer    core.HTTPDoer
	casBase string
	jsbBase string
	cookies map[string]string
}

// NewClient 构造教务认证客户端；casBase / jsbBase 为空时用实测默认值。
func NewClient(doer core.HTTPDoer, casBase, jsbBase string) *Client {
	if casBase == "" {
		casBase = CASBase
	}
	if jsbBase == "" {
		jsbBase = JSBBase
	}
	return &Client{
		doer:    doer,
		casBase: strings.TrimRight(casBase, "/"),
		jsbBase: strings.TrimRight(jsbBase, "/"),
		cookies: map[string]string{},
	}
}

// CASBase 返回规范化后的 CAS 站点根地址。
func (c *Client) CASBase() string { return c.casBase }

// JSBBase 返回规范化后的教务 jsxsd 站点根地址。
func (c *Client) JSBBase() string { return c.jsbBase }

// SetCookies 注入已有会话 Cookie。
func (c *Client) SetCookies(cookies map[string]string) {
	c.cookies = make(map[string]string, len(cookies))
	for k, v := range cookies {
		if v != "" {
			c.cookies[k] = v
		}
	}
}

// Cookies 返回当前会话 Cookie 的副本；调用方按凭据对待（P6）。
func (c *Client) Cookies() map[string]string {
	out := make(map[string]string, len(c.cookies))
	for k, v := range c.cookies {
		out[k] = v
	}
	return out
}

// SessionCookieNames 仅返回 Cookie 名称列表（不含值，用于诊断）。
func (c *Client) SessionCookieNames() []string {
	out := make([]string, 0, len(c.cookies))
	for k := range c.cookies {
		out = append(out, k)
	}
	return out
}

// HasSession 判断 jsxsd 会话 Cookie 是否齐全（bzb_jsxsd + SERVERID_jsxsd 缺一不可）。
func (c *Client) HasSession() bool {
	return c.cookies[SessionCookie] != "" && c.cookies[ServerCookie] != ""
}

// Login 走统一 CAS 登录（先登出 CAS SSO 会话，再提交表单并吸收 jsxsd Cookie）。
func (c *Client) Login(ctx context.Context, user, password string) error {
	if strings.TrimSpace(user) == "" || password == "" {
		return model.NewError(model.CodeCredentialMissing, "学号或教务密码为空")
	}

	loginPath := CASLoginPath + "?service=" + url.QueryEscape(JSBService)
	loginURL := c.casBase + loginPath

	// 登录前必须先登出 CAS SSO 会话（api-docs/001 §1）：
	// 否则有效 CAS_SessionId 会让 /cas_server/login 直接 302 发 ticket 而不校验密码。
	c.logoutCAS(ctx)

	page, err := c.Get(ctx, c.casBase, loginPath)
	if err != nil {
		return err
	}
	if !looksLikeCASLoginForm(page) {
		return model.NewError(model.CodeMalformedResponse,
			"CAS 登录页结构不符合预期，可能接口已变更")
	}

	form := url.Values{
		CASFieldUser:            {user},
		CASFieldPass:            {password},
		CASFieldSubmit:          {"登录"},
		CASFieldViewState:       {firstMatch(reViewState, page)},
		CASFieldViewStateGen:    {firstMatch(reVSGen, page)},
		CASFieldEventValidation: {firstMatch(reEventVal, page)},
	}

	req, err := http.NewRequestWithContext(ctx, http.MethodPost, loginURL,
		strings.NewReader(form.Encode()))
	if err != nil {
		return model.WrapError(model.CodeNetworkDown, "构造登录请求失败", err)
	}
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	req.Header.Set("Referer", loginURL)
	req.Header.Set("User-Agent", "Mozilla/5.0")

	body, err := c.DoFollow(ctx, req)
	if err != nil {
		return err
	}

	// 凭据错误时 CAS 会把登录页原样返回（HTTP 200）。
	if !c.HasSession() && LooksLikeLoginPage(body) {
		return model.NewError(model.CodeUpstreamRejected, "教务账号或密码错误")
	}

	if !c.HasSession() {
		// HTTPDoer 不跟随重定向时，主动请求一次主页让其下发会话 Cookie。
		if _, err := c.GetAllowError(ctx, c.jsbBase, HomePath); err != nil {
			return err
		}
	}
	if !c.HasSession() {
		return model.NewError(model.CodeUpstreamRejected,
			"登录未取得教务会话 Cookie，请确认账号状态")
	}
	return nil
}

// IsAlive 探测教务会话是否仍然有效：会话失效也返回 200，判据为响应内容。
func (c *Client) IsAlive(ctx context.Context) (bool, error) {
	if !c.HasSession() {
		return false, nil
	}
	page, err := c.Get(ctx, c.jsbBase, HomePath)
	if err != nil {
		return false, err
	}
	return LooksLikeJsxsdPage(page), nil
}

// Get 发送 GET 请求并检查 HTTP 状态码（>=400 报错）。
func (c *Client) Get(ctx context.Context, base, path string) (string, error) {
	return c.getWith(ctx, base+path, nil, false)
}

// GetAllowError 发送 GET 请求但容忍 4xx/5xx 状态码（用于登出或补跳收 Cookie）。
func (c *Client) GetAllowError(ctx context.Context, base, path string) (string, error) {
	return c.getWith(ctx, base+path, nil, true)
}

// GetWithHeaders 发送带自定义请求头的 GET 请求。
func (c *Client) GetWithHeaders(ctx context.Context, base, path string, headers map[string]string) (string, error) {
	return c.getWith(ctx, base+path, headers, false)
}

// PostForm 发送 application/x-www-form-urlencoded POST 请求并跟随重定向吸收 Cookie。
func (c *Client) PostForm(ctx context.Context, base, path string, form url.Values, headers map[string]string) (string, error) {
	req, err := http.NewRequestWithContext(ctx, http.MethodPost, base+path, strings.NewReader(form.Encode()))
	if err != nil {
		return "", model.WrapError(model.CodeNetworkDown, "构造请求失败", err)
	}
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	req.Header.Set("User-Agent", "Mozilla/5.0")
	for k, v := range headers {
		req.Header.Set(k, v)
	}
	status, body, err := c.DoFollowStatus(ctx, req)
	if err != nil {
		return "", err
	}
	if status >= 400 {
		return "", model.NewError(model.CodeNetworkDown, fmt.Sprintf("教务接口返回 HTTP %d", status))
	}
	return body, nil
}

func (c *Client) getWith(ctx context.Context, target string, headers map[string]string, allowError bool) (string, error) {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, target, nil)
	if err != nil {
		return "", model.WrapError(model.CodeNetworkDown, "构造请求失败", err)
	}
	req.Header.Set("User-Agent", "Mozilla/5.0")
	for k, v := range headers {
		req.Header.Set(k, v)
	}

	status, body, err := c.DoFollowStatus(ctx, req)
	if err != nil {
		return "", err
	}
	if !allowError && status >= 400 {
		return "", model.NewError(model.CodeNetworkDown,
			fmt.Sprintf("教务接口返回 HTTP %d", status))
	}
	return body, nil
}

// DoFollow 手动跟随重定向并逐跳吸收 Set-Cookie 与路径参数 Cookie，返回最终响应体。
func (c *Client) DoFollow(ctx context.Context, req *http.Request) (string, error) {
	_, body, err := c.DoFollowStatus(ctx, req)
	return body, err
}

// DoFollowStatus 手动跟随重定向并逐跳吸收 Cookie，返回最终 HTTP 状态码与响应体。
func (c *Client) DoFollowStatus(ctx context.Context, req *http.Request) (int, string, error) {
	current := req
	for hop := 0; hop <= maxRedirects; hop++ {
		current = current.Clone(ctx)
		c.attachCookies(current)

		resp, err := c.do(current)
		if err != nil {
			return 0, "", model.WrapError(model.CodeNetworkDown, "请求教务接口失败", err)
		}
		body, err := c.readAll(resp)
		if err != nil {
			return 0, "", model.WrapError(model.CodeNetworkDown, "读取教务响应失败", err)
		}

		if !isRedirect(resp.StatusCode) {
			return resp.StatusCode, string(body), nil
		}
		location := resp.Header.Get("Location")
		if location == "" {
			return resp.StatusCode, string(body), nil
		}
		// 实测中间跳的 Location 形如 `/jsxsd/;<Cookie 名>=<会话值>`：
		// Cookie 被塞在路径参数里，必须自己抽取（api-docs/001 §1）。
		if strings.Contains(location, ";") {
			c.absorbPathCookies(location)
			location = stripPathParams(location)
		}

		next, err := current.URL.Parse(location)
		if err != nil {
			return 0, "", model.WrapError(model.CodeMalformedResponse, "重定向地址无法解析", err)
		}
		current = &http.Request{URL: next, Method: http.MethodGet, Header: http.Header{}}
		current.Header.Set("User-Agent", "Mozilla/5.0")
	}
	return 0, "", model.NewError(model.CodeNetworkDown, "教务登录重定向次数过多")
}

func (c *Client) logoutCAS(ctx context.Context) {
	_, _ = c.GetAllowError(ctx, c.casBase, CASLogoutPath)
	// 重登必须从空白会话开始：不能只删 CAS_SessionId，否则残留的失效
	// bzb_jsxsd / SERVERID_jsxsd 会被带到 /jsxsd/?ticket=... 导致教务拒发新会话，
	// 且 HasSession() 会被旧 Cookie 误判为登录成功，最终卡死在 3002。
	c.cookies = map[string]string{}
}

func (c *Client) do(req *http.Request) (*http.Response, error) {
	if nr, ok := c.doer.(core.NoRedirectDoer); ok {
		return nr.DoNoRedirect(req)
	}
	return c.doer.Do(req)
}

func (c *Client) absorbPathCookies(location string) {
	for _, seg := range strings.Split(location, ";") {
		seg = strings.TrimSpace(seg)
		idx := strings.IndexByte(seg, '=')
		if idx <= 0 {
			continue
		}
		name := seg[:idx]
		value := seg[idx+1:]
		if cut := strings.IndexAny(value, "&?#/"); cut >= 0 {
			value = value[:cut]
		}
		if name == SessionCookie || name == ServerCookie {
			c.cookies[name] = value
		}
	}
}

func stripPathParams(location string) string {
	parts := strings.Split(location, ";")
	if len(parts) == 0 {
		return location
	}
	return parts[0]
}

func isRedirect(status int) bool {
	switch status {
	case http.StatusMovedPermanently, http.StatusFound, http.StatusSeeOther,
		http.StatusTemporaryRedirect, http.StatusPermanentRedirect:
		return true
	}
	return false
}

func (c *Client) readAll(resp *http.Response) ([]byte, error) {
	defer resp.Body.Close()
	c.absorbCookies(resp)
	return io.ReadAll(io.LimitReader(resp.Body, maxResponseBytes))
}

func (c *Client) absorbCookies(resp *http.Response) {
	for _, ck := range resp.Cookies() {
		if ck.Name == "" {
			continue
		}
		value := ck.Value
		if idx := strings.IndexByte(value, ';'); idx >= 0 {
			value = value[:idx]
		}
		if ck.MaxAge < 0 || value == "" {
			delete(c.cookies, ck.Name)
			continue
		}
		c.cookies[ck.Name] = value
	}
}

func (c *Client) attachCookies(req *http.Request) {
	for name, value := range c.cookies {
		if value == "" {
			continue
		}
		req.AddCookie(&http.Cookie{Name: name, Value: value})
	}
}

func looksLikeCASLoginForm(page string) bool {
	return strings.Contains(page, CASFieldUser) || strings.Contains(strings.ToLower(page), "signupinputusername")
}

// LooksLikeLoginPage 判断响应内容是否是 CAS 登录页。
func LooksLikeLoginPage(body string) bool {
	if strings.Contains(body, "jsxsd") && strings.Contains(body, "课表") {
		return false
	}
	lower := strings.ToLower(body)
	for _, marker := range []string{
		"signupinputusername", "统一身份认证", "casloginform", "__viewstate",
	} {
		if strings.Contains(lower, marker) {
			return true
		}
	}
	return false
}

// LooksLoggedOut 判断响应体是否说明「会话已失效、但 HTTP 仍是 200」。
//
// 识别两种失效形状：CAS 登录页 HTML 与 168~188 字节的 JS 跳转桩页（api-docs/001 §1）。
func LooksLoggedOut(body string) bool {
	if LooksLikeLoginPage(body) {
		return true
	}
	return strings.Contains(strings.ToLower(body), "cas_server") && LooksLikeJsRedirect(body)
}

// LooksLikeJsRedirect 判断页面是不是「只做跳转」的一层皮（不含真实内容）。
func LooksLikeJsRedirect(body string) bool {
	lower := strings.ToLower(body)
	if !strings.Contains(lower, "window.location") && !strings.Contains(lower, "location.href") {
		return false
	}
	return len(body) < jsRedirectStubLimit
}

// LooksLikeJsxsdPage 判断响应体是不是真实的教务内页（先排除跳转桩页与登录页）。
func LooksLikeJsxsdPage(body string) bool {
	if body == "" || LooksLikeLoginPage(body) || LooksLikeJsRedirect(body) {
		return false
	}
	lower := strings.ToLower(body)
	for _, marker := range []string{"qz-weeklytable", "jsxsd", "xsmainv"} {
		if strings.Contains(lower, marker) {
			return true
		}
	}
	return len(body) >= jsRealPageMinBytes
}

func firstMatch(re *regexp.Regexp, s string) string {
	if m := re.FindStringSubmatch(s); m != nil {
		return m[1]
	}
	return ""
}
