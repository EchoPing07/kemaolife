package tenskills

import (
	"context"
	"fmt"
	"html"
	"io"
	"net/http"
	"net/url"
	"regexp"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

const (
	// maxRedirects 限制手动跟随重定向的跳数；CAS -> AicLogin -> index -> Default 及 Page_Load 均在 6 跳内。
	maxRedirects = 12

	// maxResponseBytes 限制单次响应读取上限（4 MiB）。
	maxResponseBytes = 4 << 20
)

var (
	reViewState         = regexp.MustCompile(`id="__VIEWSTATE"\s+value="([^"]*)"`)
	reVSGen             = regexp.MustCompile(`id="__VIEWSTATEGENERATOR"\s+value="([^"]*)"`)
	reEventVal          = regexp.MustCompile(`id="__EVENTVALIDATION"\s+value="([^"]*)"`)
	reMetaTag           = regexp.MustCompile(`(?i)<meta\b[^>]*>`)
	reMetaRefresh       = regexp.MustCompile(`(?i)\bhttp-equiv\s*=\s*['"]?refresh['"]?`)
	reMetaContentDouble = regexp.MustCompile(`(?i)\bcontent\s*=\s*"([^"]*)"`)
	reMetaContentSingle = regexp.MustCompile(`(?i)\bcontent\s*=\s*'([^']*)'`)
	reContentURL        = regexp.MustCompile(`(?i)\burl\s*=\s*['"]?([^'"\s>]+)`)
)

// Login 走统一 CAS -> aic 门户 -> slogin.aspx -> Page_Load SSO 链路，兑换 .AspNetCore.Session。
//
// 链路要点（api-docs/007-ten-skills）：
//  1. 登录前先 GET /cas_server/logout 销毁旧 CAS_SessionId（404 等错误不阻断），防换账号串号；
//  2. GET/POST /cas_server/login?service=AicLogin 并逐跳吸收 Cookie；
//  3. 严检 302 Location 与最终落点不得是 /xsgl/xs/error.aspx 或登录页（防 302 附带 HTML 模板误判）；
//  4. GET slogin.aspx 解析 <meta http-equiv="refresh">（经 html.UnescapeString）并 GET Page_Load 兑换会话。
func (c *Client) Login(ctx context.Context, user, password string) error {
	if strings.TrimSpace(user) == "" || password == "" {
		return model.NewError(model.CodeCredentialMissing, "学号或教务密码为空")
	}

	c.logoutCAS(ctx)

	loginPath := CASLoginPath + "?service=" + url.QueryEscape(AicService)
	loginURL := c.casBase + loginPath

	loginReq, err := http.NewRequestWithContext(ctx, http.MethodGet, loginURL, nil)
	if err != nil {
		return model.WrapError(model.CodeNetworkDown, "构造登录页请求失败", err)
	}
	loginReq.Header.Set("User-Agent", defaultUserAgent)

	_, status, loginBytes, err := c.doFollow(ctx, loginReq)
	if err != nil {
		return err
	}
	if status >= 400 {
		return model.NewError(model.CodeNetworkDown, fmt.Sprintf("CAS 登录页返回 HTTP %d", status))
	}
	loginHTML := string(loginBytes)
	if !looksLikeCASLoginForm(loginHTML) {
		return model.NewError(model.CodeMalformedResponse, "CAS 登录页结构不符合预期，可能接口已变更")
	}

	form := url.Values{
		CASFieldUser:            {user},
		CASFieldPass:            {password},
		CASFieldSubmit:          {"登录"},
		CASFieldViewState:       {firstMatch(reViewState, loginHTML)},
		CASFieldViewStateGen:    {firstMatch(reVSGen, loginHTML)},
		CASFieldEventValidation: {firstMatch(reEventVal, loginHTML)},
	}
	postReq, err := http.NewRequestWithContext(ctx, http.MethodPost, loginURL, strings.NewReader(form.Encode()))
	if err != nil {
		return model.WrapError(model.CodeNetworkDown, "构造门户登录请求失败", err)
	}
	postReq.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	postReq.Header.Set("Referer", loginURL)
	postReq.Header.Set("User-Agent", defaultUserAgent)

	portalURL, status, portalBytes, err := c.doFollow(ctx, postReq)
	if err != nil {
		return err
	}
	portalBody := string(portalBytes)
	if LooksLikeLoginPage(portalBody) || isCASLoginURL(portalURL) {
		return model.NewError(model.CodeUpstreamRejected, "教务账号或密码错误")
	}
	if status >= 400 {
		return model.NewError(model.CodeNetworkDown, fmt.Sprintf("门户登录返回 HTTP %d", status))
	}
	if status != http.StatusOK || !strings.Contains(strings.ToLower(portalURL), "/xsgl/xs/") {
		return model.NewError(model.CodeUpstreamRejected, "门户登录未到达预期首页，请确认账号状态")
	}

	// 通过 slogin.aspx 获取十项全能 Page_Load 一次性票据并兑换 .AspNetCore.Session。
	sloginReqURL := c.casBase + SloginPath
	sloginReq, err := http.NewRequestWithContext(ctx, http.MethodGet, sloginReqURL, nil)
	if err != nil {
		return model.WrapError(model.CodeNetworkDown, "构造十项全能 SSO 请求失败", err)
	}
	sloginReq.Header.Set("User-Agent", defaultUserAgent)
	sloginReq.Header.Set("Referer", portalURL)

	sloginFinalURL, status, sloginBytes, err := c.doFollow(ctx, sloginReq)
	if err != nil {
		return err
	}
	if status >= 400 {
		return model.NewError(model.CodeNetworkDown, fmt.Sprintf("十项全能 SSO 入口返回 HTTP %d", status))
	}
	sloginHTML := string(sloginBytes)
	if LooksLikeLoginPage(sloginHTML) {
		return model.NewError(model.CodeSessionExpired, "门户会话无效，无法跳转十项全能")
	}
	pageLoadURL, ok := ExtractMetaRefreshURL(sloginHTML, sloginFinalURL)
	if !ok {
		return model.NewError(model.CodeMalformedResponse, "未从门户 SSO 页面提取到十项全能跳转地址")
	}

	pageLoadReq, err := http.NewRequestWithContext(ctx, http.MethodGet, pageLoadURL, nil)
	if err != nil {
		return model.WrapError(model.CodeNetworkDown, "构造十项全能票据兑换请求失败", err)
	}
	pageLoadReq.Header.Set("User-Agent", defaultUserAgent)
	pageLoadReq.Header.Set("Referer", sloginReqURL)

	_, status, _, err = c.doFollow(ctx, pageLoadReq)
	if err != nil {
		return err
	}
	if status >= 400 {
		return model.NewError(model.CodeNetworkDown, fmt.Sprintf("十项全能票据兑换返回 HTTP %d", status))
	}
	if !c.HasSession() {
		return model.NewError(model.CodeUpstreamRejected, "十项全能 SSO 登录未取得会话 Cookie")
	}
	return nil
}

// ExtractMetaRefreshURL 从 slogin.aspx HTML 中提取 <meta http-equiv="refresh"> 的目标地址并解码实体。
func ExtractMetaRefreshURL(doc, baseURL string) (string, bool) {
	for _, tag := range reMetaTag.FindAllString(doc, -1) {
		if !reMetaRefresh.MatchString(tag) {
			continue
		}
		var content string
		if m := reMetaContentDouble.FindStringSubmatch(tag); len(m) > 1 {
			content = m[1]
		} else if m := reMetaContentSingle.FindStringSubmatch(tag); len(m) > 1 {
			content = m[1]
		}
		if content == "" {
			continue
		}
		unescaped := html.UnescapeString(content)
		m := reContentURL.FindStringSubmatch(unescaped)
		if len(m) < 2 {
			continue
		}
		rawTarget := strings.TrimSpace(strings.TrimRight(m[1], `'"`))
		if rawTarget == "" {
			continue
		}
		if baseURL != "" {
			base, err1 := url.Parse(baseURL)
			ref, err2 := url.Parse(rawTarget)
			if err1 == nil && err2 == nil {
				return base.ResolveReference(ref).String(), true
			}
		}
		return rawTarget, true
	}
	return "", false
}

// doFollow 手动逐跳跟随重定向、吸收每跳 Set-Cookie，并拦截 /xsgl/xs/error.aspx 等失效跳转。
func (c *Client) doFollow(ctx context.Context, req *http.Request) (string, int, []byte, error) {
	current := req
	for hop := 0; hop <= maxRedirects; hop++ {
		current = current.Clone(ctx)
		if current.Header.Get("User-Agent") == "" {
			current.Header.Set("User-Agent", defaultUserAgent)
		}
		c.attachCookies(current)

		resp, err := c.do(current)
		if err != nil {
			return "", 0, nil, model.WrapError(model.CodeNetworkDown, "请求十项全能或门户接口失败", err)
		}
		body, err := c.readAll(resp)
		if err != nil {
			return "", 0, nil, model.WrapError(model.CodeNetworkDown, "读取十项全能响应失败", err)
		}

		curURL := current.URL.String()
		if resp.Request != nil && resp.Request.URL != nil {
			curURL = resp.Request.URL.String()
		}

		if isRedirect(resp.StatusCode) {
			location := resp.Header.Get("Location")
			if location == "" {
				if isPortalErrorURL(curURL) {
					return curURL, resp.StatusCode, nil, model.NewError(model.CodeSessionExpired, "门户会话失效，已跳转至错误页")
				}
				return curURL, resp.StatusCode, body, nil
			}
			next, err := current.URL.Parse(location)
			if err != nil {
				return "", 0, nil, model.WrapError(model.CodeMalformedResponse, "重定向地址无法解析", err)
			}
			// api-docs/007-ten-skills：302 -> /xsgl/xs/error.aspx 即使响应体带模板 HTML 也一律视作未登录/失效。
			if isPortalErrorURL(next.String()) {
				return next.String(), resp.StatusCode, nil, model.NewError(model.CodeSessionExpired, "门户会话失效，已重定向至错误页")
			}
			current = &http.Request{URL: next, Method: http.MethodGet, Header: http.Header{}}
			current.Header.Set("User-Agent", defaultUserAgent)
			continue
		}

		if isPortalErrorURL(curURL) {
			return curURL, resp.StatusCode, nil, model.NewError(model.CodeSessionExpired, "门户会话失效，已跳转至错误页")
		}
		return curURL, resp.StatusCode, body, nil
	}
	return "", 0, nil, model.NewError(model.CodeNetworkDown, "十项全能登录重定向次数过多")
}

func (c *Client) logoutCAS(ctx context.Context) {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, c.casBase+CASLogoutPath, nil)
	if err == nil {
		req.Header.Set("User-Agent", defaultUserAgent)
		_, _, _, _ = c.doFollow(ctx, req)
	}
	delete(c.cookies, CASSessionCookie)
	delete(c.cookies, PortalSessionCookie)
	delete(c.cookies, SessionCookie)
}

func (c *Client) do(req *http.Request) (*http.Response, error) {
	if nr, ok := c.doer.(core.NoRedirectDoer); ok {
		return nr.DoNoRedirect(req)
	}
	return c.doer.Do(req)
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

func isRedirect(status int) bool {
	switch status {
	case http.StatusMovedPermanently, http.StatusFound, http.StatusSeeOther,
		http.StatusTemporaryRedirect, http.StatusPermanentRedirect:
		return true
	}
	return false
}

func isPortalErrorURL(rawURL string) bool {
	u, err := url.Parse(rawURL)
	if err != nil {
		lower := strings.ToLower(rawURL)
		return strings.Contains(lower, strings.ToLower(PortalErrorPath)) ||
			strings.Contains(lower, "/log/")
	}
	lowerPath := strings.ToLower(u.Path)
	return strings.Contains(lowerPath, strings.ToLower(PortalErrorPath)) ||
		strings.HasPrefix(lowerPath, "/log/")
}

func isCASLoginURL(rawURL string) bool {
	u, err := url.Parse(rawURL)
	if err != nil {
		return strings.Contains(strings.ToLower(rawURL), CASLoginPath)
	}
	return strings.Contains(strings.ToLower(u.Path), CASLoginPath)
}

func looksLikeCASLoginForm(page string) bool {
	return strings.Contains(page, CASFieldUser) || strings.Contains(strings.ToLower(page), "signupinputusername")
}

// LooksLikeLoginPage 判断响应内容是否是 CAS 登录页。
func LooksLikeLoginPage(body string) bool {
	lower := strings.ToLower(body)
	for _, marker := range []string{
		"signupinputusername", "统一身份认证", "casloginform",
	} {
		if strings.Contains(lower, marker) {
			return true
		}
	}
	return false
}

func firstMatch(re *regexp.Regexp, s string) string {
	if m := re.FindStringSubmatch(s); len(m) > 1 {
		return m[1]
	}
	return ""
}
