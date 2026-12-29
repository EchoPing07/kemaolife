package electricity

import (
	"bytes"
	"compress/gzip"
	"context"
	"crypto/tls"
	"crypto/x509"
	"encoding/base64"
	"encoding/json"
	"errors"
	"fmt"
	"html"
	"io"
	"net"
	"net/http"
	"net/url"
	"regexp"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

const (
	// QydkczBaseURL 是清远校区 7–10 栋宿舍电费系统根地址（api-docs/010-electricity-qydkcz §1）。
	// 仅 HTTP 80 可用，HTTPS 443 直接断连。
	QydkczBaseURL = "http://qydkcz.gdkm.edu.cn"

	qydkczRumpLoginPath = "/rump_frontend/login/"
	qydkczQueryPath     = "/kddz/electricmeterpost/electricMeterQuery"
	qydkczIndexPath     = "/kddz/electricmeterpost/index"
	qydkczTicketCookie  = "my_client_ticket"
	qydkczMaxRedirects  = 8

	qydkczNetworkErrMsg = "7–10 栋电费接口连接失败，校园网纯 IPv4 环境可能不可达，可开启 IPv6 或切换移动网络重试"
	qydkczTLSErrMsg     = "7–10 栋电费统一认证安全连接校验失败，请检查设备时间或稍后重试"
	qydkczQueryFailMsg  = "7–10 栋电费查询失败，请确认宿舍房间号与微信电费凭证是否正确"
	qydkczWechatIDMsg   = "微信电费凭证链接或 openId 无效，请重新从微信电费页面复制链接"
)

var (
	reQydkczJumpHref = regexp.MustCompile(`(?is)<a[^>]+href=(?:"([^"]+)"|'([^']+)')[^>]*id=(?:"url"|'url')|<a[^>]+id=(?:"url"|'url')[^>]*href=(?:"([^"]+)"|'([^']+)')`)
	reQydkczFormAct  = regexp.MustCompile(`(?is)<form[^>]+action=(?:"([^"]*)"|'([^']*)')`)
	reQydkczInputTag = regexp.MustCompile(`(?is)<input\b[^>]*>`)
	reQydkczAttrName = regexp.MustCompile(`(?is)\bname=(?:"([^"]*)"|'([^']*)')`)
	reQydkczAttrVal  = regexp.MustCompile(`(?is)\bvalue=(?:"([^"]*)"|'([^']*)')`)
	reQydkczAttrType = regexp.MustCompile(`(?is)\btype=(?:"([^"]*)"|'([^']*)')`)
)

// QydkczClient 访问 7–10 栋清远电控电费系统（免微信 CAS + my_client_ticket）。
//
// 协议与网关陷阱见 api-docs/010-electricity-qydkcz/README.md §2、§6、§7：
//  1. 必须先访问 /rump_frontend/login/ 取得初始 my_client_ticket 与动态 CAS 跳转链接；
//  2. CAS 登录提交后仅跟随 1 跳至 loginFromCas/ 吸收更新后的 my_client_ticket 即停，绝不跟随微信 OAuth；
//  3. 仅返回剩余电量与电表状态，不新增 leiji / totalUse；上游 msg / querymsg 严禁原样透出。
type QydkczClient struct {
	doer    core.HTTPDoer
	baseURL string
}

// NewQydkczClient 构造 7–10 栋电费客户端；baseURL 为空时使用 QydkczBaseURL（单测可覆盖）。
func NewQydkczClient(doer core.HTTPDoer, baseURL string) *QydkczClient {
	if strings.TrimSpace(baseURL) == "" {
		baseURL = QydkczBaseURL
	}
	return &QydkczClient{
		doer:    doer,
		baseURL: strings.TrimRight(strings.TrimSpace(baseURL), "/"),
	}
}

// Login 走免微信 CAS 链路换取已认证的 my_client_ticket。
//
// 内部使用单次登录作用域的临时 Cookie 池（支持跨子域 Domain=gdkm.edu.cn 匹配），
// 绝不持久化 CAS_SessionId。
func (c *QydkczClient) Login(ctx context.Context, user, pass string) (string, error) {
	user = strings.TrimSpace(user)
	if user == "" || pass == "" {
		return "", model.NewError(model.CodeCredentialMissing, "电费学号或密码为空")
	}

	jar := newQydkczCookiePool()

	// ① GET /rump_frontend/login/?next=<baseURL>/（禁重定向，收初始 my_client_ticket）
	loginEntryURL := c.baseURL + qydkczRumpLoginPath + "?next=" + url.QueryEscape(c.baseURL+"/")
	entryReq, err := http.NewRequestWithContext(ctx, http.MethodGet, loginEntryURL, nil)
	if err != nil {
		return "", model.WrapError(model.CodeNetworkDown, qydkczNetworkErrMsg, err)
	}
	entryResp, entryBody, err := c.doSingle(entryReq, jar)
	if err != nil {
		return "", err
	}
	if entryResp.StatusCode >= 400 {
		return "", model.NewError(model.CodeNetworkDown,
			fmt.Sprintf("7–10 栋电费网关返回 HTTP %d", entryResp.StatusCode))
	}

	casRawURL := extractQydkczJumpURL(entryBody)
	if casRawURL == "" && isQydkczRedirect(entryResp.StatusCode) {
		casRawURL = strings.TrimSpace(entryResp.Header.Get("Location"))
	}
	if casRawURL == "" {
		return "", model.NewError(model.CodeMalformedResponse, "未提取到统一认证跳转链接")
	}
	casParsedURL, err := entryReq.URL.Parse(casRawURL)
	if err != nil {
		return "", model.WrapError(model.CodeMalformedResponse, "统一认证跳转链接格式异常", err)
	}

	// ② GET <casURL>（携 Cookie、Accept-Encoding: identity，按需逐跳跟 302 收 Cookie）
	finalCASURL, casStatus, casHTML, err := c.getFollowWithJar(ctx, casParsedURL.String(), jar)
	if err != nil {
		return "", err
	}
	if casStatus >= 400 {
		return "", model.NewError(model.CodeNetworkDown,
			fmt.Sprintf("统一认证页面返回 HTTP %d", casStatus))
	}
	if !strings.Contains(strings.ToLower(casHTML), "signupinputusername") {
		return "", model.NewError(model.CodeMalformedResponse, "未获取到统一认证登录表单")
	}

	// ③ POST <form action>（全量 hidden/submit 字段 + 账号密码，禁重定向）
	action := extractQydkczFormAction(casHTML, finalCASURL)
	form := extractQydkczFormFields(casHTML)
	form.Set("signupInputUserName", user)
	form.Set("signupInputPassword", pass)
	if form.Get("btn_login") == "" {
		form.Set("btn_login", "登录")
	}

	loginReq, err := http.NewRequestWithContext(ctx, http.MethodPost, action, strings.NewReader(form.Encode()))
	if err != nil {
		return "", model.WrapError(model.CodeNetworkDown, qydkczNetworkErrMsg, err)
	}
	loginReq.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	loginReq.Header.Set("Referer", finalCASURL.String())

	loginResp, loginBody, err := c.doSingle(loginReq, jar)
	if err != nil {
		return "", err
	}

	if isQydkczRedirect(loginResp.StatusCode) {
		loc := strings.TrimSpace(loginResp.Header.Get("Location"))
		if loc == "" {
			return "", model.NewError(model.CodeMalformedResponse, "统一认证响应缺少跳转地址")
		}
		nextURL, err := loginReq.URL.Parse(loc)
		if err != nil {
			return "", model.WrapError(model.CodeMalformedResponse, "统一认证回跳地址格式异常", err)
		}
		// 仅跟随 1 跳至 loginFromCas/?ticket=...，吸收更新后的 my_client_ticket 后立刻停住，
		// 绝不继续跳转微信 OAuth（api-docs/010-electricity-qydkcz §2.2、§6.4）。
		hopReq, err := http.NewRequestWithContext(ctx, http.MethodGet, nextURL.String(), nil)
		if err != nil {
			return "", model.WrapError(model.CodeNetworkDown, qydkczNetworkErrMsg, err)
		}
		hopResp, _, err := c.doSingle(hopReq, jar)
		if err != nil {
			return "", err
		}
		if hopResp.StatusCode >= 400 {
			return "", model.NewError(model.CodeNetworkDown,
				fmt.Sprintf("电费网关换票返回 HTTP %d", hopResp.StatusCode))
		}
	} else if strings.Contains(strings.ToLower(loginBody), "signupinputusername") {
		return "", model.NewError(model.CodeUpstreamRejected, "账号或密码错误")
	} else if loginResp.StatusCode >= 400 {
		return "", model.NewError(model.CodeNetworkDown,
			fmt.Sprintf("统一认证提交返回 HTTP %d", loginResp.StatusCode))
	} else {
		return "", model.NewError(model.CodeUpstreamRejected, "统一认证登录失败，请确认账号状态")
	}

	ticket := jar.ticket()
	if ticket == "" {
		return "", model.NewError(model.CodeUpstreamRejected, "登录未取得电费网关会话，请确认账号状态")
	}
	return ticket, nil
}

// Query 携带 my_client_ticket 与 wechatUserId 密文查询 7–10 栋宿舍剩余电量。
//
// 会话失效（301/302 跳转登录或 HTTP 200 非 JSON 响应）一律返回 3002；
// 业务错误返回脱敏的 1001，绝不透出上游 msg / querymsg；忽略 leiji。
func (c *QydkczClient) Query(ctx context.Context, ticket, meterUID, wechatUserID string) (model.ElectricityStatus, error) {
	ticket = strings.TrimSpace(ticket)
	if ticket == "" {
		return model.ElectricityStatus{}, model.NewError(model.CodeSessionExpired, "电费网关会话缺失，需重新登录")
	}
	meterUID = strings.TrimSpace(meterUID)
	if meterUID == "" {
		return model.ElectricityStatus{}, model.NewError(model.CodeCredentialMissing, "未配置宿舍房间号")
	}
	wechatUserID = strings.TrimSpace(wechatUserID)
	if wechatUserID == "" {
		return model.ElectricityStatus{}, model.NewError(model.CodeCredentialMissing, "缺少 7–10 栋微信电费凭证")
	}

	form := url.Values{
		"electricUserUid": {meterUID},
		"wechatUserId":    {wechatUserID},
	}
	req, err := http.NewRequestWithContext(ctx, http.MethodPost, c.baseURL+qydkczQueryPath,
		strings.NewReader(form.Encode()))
	if err != nil {
		return model.ElectricityStatus{}, model.WrapError(model.CodeNetworkDown, qydkczNetworkErrMsg, err)
	}
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	req.Header.Set("Accept-Encoding", "identity")
	req.Header.Set("User-Agent", "Mozilla/5.0")
	req.AddCookie(&http.Cookie{Name: qydkczTicketCookie, Value: ticket})

	resp, err := c.doNoRedirect(req)
	if err != nil {
		return model.ElectricityStatus{}, wrapQydkczTransportError(err)
	}
	defer resp.Body.Close()

	if isQydkczRedirect(resp.StatusCode) {
		return model.ElectricityStatus{}, model.NewError(model.CodeSessionExpired, "电费网关会话已失效，需重新登录")
	}
	if resp.StatusCode >= 400 {
		return model.ElectricityStatus{}, model.NewError(model.CodeNetworkDown,
			fmt.Sprintf("7–10 栋电费接口返回 HTTP %d", resp.StatusCode))
	}

	raw, err := readQydkczBody(resp)
	if err != nil {
		return model.ElectricityStatus{}, model.WrapError(model.CodeMalformedResponse, "7–10 栋电费响应读取或解压失败", err)
	}
	trimmed := strings.TrimSpace(string(raw))
	// HTTP 200 但响应体不是 JSON 对象（例如 rump 登录跳转 HTML）按会话失效处理（api-docs/010 §7）。
	if trimmed == "" || !strings.HasPrefix(trimmed, "{") {
		return model.ElectricityStatus{}, model.NewError(model.CodeSessionExpired, "电费网关会话已失效，需重新登录")
	}

	var parsed struct {
		Code int `json:"code"`
		Data *struct {
			QueryCode string `json:"querycode"`
			QueryMsg  string `json:"querymsg"`
			ShengYu   any    `json:"shengyu"`
			ZhuangTai any    `json:"zhuangtai"`
		} `json:"data"`
	}
	if err := json.Unmarshal([]byte(trimmed), &parsed); err != nil {
		return model.ElectricityStatus{}, model.WrapError(model.CodeMalformedResponse, "7–10 栋电费 JSON 解析失败", err)
	}

	// 上游 msg / querymsg 可能含内部或个人文案，严禁原样透出（P2），故不读取 parsed.Msg。
	if parsed.Code != 0 || parsed.Data == nil || strings.TrimSpace(parsed.Data.QueryCode) != "1" {
		return model.ElectricityStatus{}, model.NewError(model.CodeBusinessFailed, qydkczQueryFailMsg)
	}
	_ = parsed.Data.QueryMsg

	balance, err := parseFloat(parsed.Data.ShengYu)
	if err != nil {
		return model.ElectricityStatus{}, model.WrapError(model.CodeMalformedResponse, "剩余电量字段无法解析", err)
	}

	return model.ElectricityStatus{
		Provider:     model.ElectricityProviderQydkcz,
		RoomName:     meterUID,
		Balance:      balance,
		Unit:         "度",
		BusinessType: 0,
		MeterStatus:  asString(parsed.Data.ZhuangTai),
	}, nil
}

// ResolveWechatUserID 用网关 ticket 与本人 openId 调 index 换取加密 wechatId（api-docs/010 §4.2）。
//
// 只解析 data.wechatId，绝不读取响应中的微信 token、昵称等其他字段，也不透出上游 msg。
func (c *QydkczClient) ResolveWechatUserID(ctx context.Context, ticket, openID string) (string, error) {
	ticket = strings.TrimSpace(ticket)
	openID = strings.TrimSpace(openID)
	if ticket == "" || openID == "" {
		return "", model.NewError(model.CodeCredentialMissing, "换取微信电费密文需要网关会话与 openId")
	}

	form := url.Values{"openId": {openID}}
	req, err := http.NewRequestWithContext(ctx, http.MethodPost, c.baseURL+qydkczIndexPath,
		strings.NewReader(form.Encode()))
	if err != nil {
		return "", model.WrapError(model.CodeNetworkDown, qydkczNetworkErrMsg, err)
	}
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	req.Header.Set("Accept-Encoding", "identity")
	req.Header.Set("User-Agent", "Mozilla/5.0")
	req.AddCookie(&http.Cookie{Name: qydkczTicketCookie, Value: ticket})

	resp, err := c.doNoRedirect(req)
	if err != nil {
		return "", wrapQydkczTransportError(err)
	}
	defer resp.Body.Close()

	if isQydkczRedirect(resp.StatusCode) {
		return "", model.NewError(model.CodeSessionExpired, "电费网关会话已失效，需重新登录")
	}
	if resp.StatusCode >= 400 {
		return "", model.NewError(model.CodeNetworkDown,
			fmt.Sprintf("微信电费密文接口返回 HTTP %d", resp.StatusCode))
	}

	raw, err := readQydkczBody(resp)
	if err != nil {
		return "", model.WrapError(model.CodeMalformedResponse, "微信电费密文响应读取或解压失败", err)
	}
	trimmed := strings.TrimSpace(string(raw))
	if trimmed == "" || !strings.HasPrefix(trimmed, "{") {
		return "", model.NewError(model.CodeSessionExpired, "电费网关会话已失效，需重新登录")
	}

	var parsed struct {
		Code int `json:"code"`
		Data *struct {
			WechatID string `json:"wechatId"`
		} `json:"data"`
	}
	if err := json.Unmarshal([]byte(trimmed), &parsed); err != nil {
		return "", model.WrapError(model.CodeMalformedResponse, "微信电费密文 JSON 解析失败", err)
	}
	if parsed.Code != 0 || parsed.Data == nil || strings.TrimSpace(parsed.Data.WechatID) == "" {
		return "", model.NewError(model.CodeCredentialMissing, qydkczWechatIDMsg)
	}
	return strings.TrimSpace(parsed.Data.WechatID), nil
}

// ParseWechatCredential 解析用户输入的三种微信电费凭证形态（api-docs/010 §4.2）：
// 完整链接（query 取 openId / meterId）、24 位加密 wechatUserId 密文（Base64 解码 16 字节）或纯 openId。
func ParseWechatCredential(raw string) (wechatUserID, openID, meterID string) {
	raw = strings.TrimSpace(raw)
	if raw == "" {
		return "", "", ""
	}

	if strings.HasPrefix(raw, "http://") || strings.HasPrefix(raw, "https://") {
		u, err := url.Parse(raw)
		if err != nil {
			return "", "", ""
		}
		q := u.Query()
		openID = strings.TrimSpace(q.Get("wechatUserOpenid"))
		if openID == "" {
			openID = strings.TrimSpace(q.Get("openId"))
		}
		meterID = strings.TrimSpace(q.Get("meterId"))
		if openID == "" {
			if w := strings.TrimSpace(q.Get("wechatUserId")); w != "" {
				if b, err := base64.StdEncoding.DecodeString(w); err == nil && len(b) == 16 {
					wechatUserID = w
				} else {
					openID = w
				}
			}
		}
		return wechatUserID, openID, meterID
	}

	if b, err := base64.StdEncoding.DecodeString(raw); err == nil && len(b) == 16 {
		return raw, "", ""
	}
	return "", raw, ""
}

func (c *QydkczClient) doNoRedirect(req *http.Request) (*http.Response, error) {
	if nr, ok := c.doer.(core.NoRedirectDoer); ok {
		return nr.DoNoRedirect(req)
	}
	return c.doer.Do(req)
}

func (c *QydkczClient) doSingle(req *http.Request, jar *qydkczCookiePool) (*http.Response, string, error) {
	req.Header.Set("Accept-Encoding", "identity")
	req.Header.Set("User-Agent", "Mozilla/5.0")
	jar.attach(req)

	resp, err := c.doNoRedirect(req)
	if err != nil {
		return nil, "", wrapQydkczTransportError(err)
	}
	defer resp.Body.Close()

	jar.absorb(req.URL, resp.Cookies())
	body, err := readQydkczBody(resp)
	if err != nil {
		return nil, "", model.WrapError(model.CodeMalformedResponse, "7–10 栋电费响应读取或解压失败", err)
	}
	return resp, string(body), nil
}

// readQydkczBody 在 Transport DisableCompression 下自行解压 gzip：
// rump 网关的 CAS 登录页可能在 Z_SYNC_FLUSH 后截断、缺 gzip footer，正文完整读出时
// 仅报 io.ErrUnexpectedEOF，此时接受已读出内容（api-docs/010 §6.1）；空 Content-Encoding 按原文读取。
func readQydkczBody(resp *http.Response) ([]byte, error) {
	raw, err := io.ReadAll(io.LimitReader(resp.Body, maxResponseBytes))
	if err != nil {
		return nil, err
	}
	if !strings.Contains(strings.ToLower(resp.Header.Get("Content-Encoding")), "gzip") {
		return raw, nil
	}
	zr, err := gzip.NewReader(bytes.NewReader(raw))
	if err != nil {
		return nil, err
	}
	defer zr.Close()
	decoded, err := io.ReadAll(io.LimitReader(zr, maxResponseBytes))
	if err != nil && !(len(decoded) > 0 && errors.Is(err, io.ErrUnexpectedEOF)) {
		return nil, err
	}
	return decoded, nil
}

func (c *QydkczClient) getFollowWithJar(ctx context.Context, target string, jar *qydkczCookiePool) (*url.URL, int, string, error) {
	currentURL := target
	for hop := 0; hop <= qydkczMaxRedirects; hop++ {
		req, err := http.NewRequestWithContext(ctx, http.MethodGet, currentURL, nil)
		if err != nil {
			return nil, 0, "", model.WrapError(model.CodeNetworkDown, qydkczNetworkErrMsg, err)
		}
		resp, body, err := c.doSingle(req, jar)
		if err != nil {
			return nil, 0, "", err
		}
		if !isQydkczRedirect(resp.StatusCode) {
			return req.URL, resp.StatusCode, body, nil
		}
		loc := strings.TrimSpace(resp.Header.Get("Location"))
		if loc == "" {
			return req.URL, resp.StatusCode, body, nil
		}
		next, err := req.URL.Parse(loc)
		if err != nil {
			return nil, 0, "", model.WrapError(model.CodeMalformedResponse, "统一认证重定向地址无法解析", err)
		}
		currentURL = next.String()
	}
	return nil, 0, "", model.NewError(model.CodeNetworkDown, "统一认证重定向次数过多")
}

func isQydkczRedirect(status int) bool {
	switch status {
	case http.StatusMovedPermanently, http.StatusFound, http.StatusSeeOther,
		http.StatusTemporaryRedirect, http.StatusPermanentRedirect:
		return true
	}
	return false
}

func wrapQydkczTransportError(err error) error {
	if isQydkczTLSError(err) {
		return model.WrapError(model.CodeNetworkDown, qydkczTLSErrMsg, err)
	}
	return model.WrapError(model.CodeNetworkDown, qydkczNetworkErrMsg, err)
}

func isQydkczTLSError(err error) bool {
	if err == nil {
		return false
	}
	var (
		unknownAuth x509.UnknownAuthorityError
		certInvalid x509.CertificateInvalidError
		hostErr     x509.HostnameError
		sysRootsErr x509.SystemRootsError
		recHdrErr   tls.RecordHeaderError
	)
	return errors.As(err, &unknownAuth) ||
		errors.As(err, &certInvalid) ||
		errors.As(err, &hostErr) ||
		errors.As(err, &sysRootsErr) ||
		errors.As(err, &recHdrErr)
}

func firstNonEmptyGroup(m []string) string {
	for i := 1; i < len(m); i++ {
		if m[i] != "" {
			return m[i]
		}
	}
	return ""
}

func extractQydkczJumpURL(page string) string {
	m := reQydkczJumpHref.FindStringSubmatch(page)
	if m == nil {
		return ""
	}
	return html.UnescapeString(strings.TrimSpace(firstNonEmptyGroup(m)))
}

func extractQydkczFormAction(page string, base *url.URL) string {
	m := reQydkczFormAct.FindStringSubmatch(page)
	raw := ""
	if m != nil {
		raw = strings.TrimSpace(firstNonEmptyGroup(m))
	}
	if raw == "" {
		return base.String()
	}
	ref, err := url.Parse(html.UnescapeString(raw))
	if err != nil {
		return base.String()
	}
	return base.ResolveReference(ref).String()
}

func extractQydkczFormFields(page string) url.Values {
	v := url.Values{}
	for _, tag := range reQydkczInputTag.FindAllString(page, -1) {
		nm := reQydkczAttrName.FindStringSubmatch(tag)
		name := ""
		if nm != nil {
			name = firstNonEmptyGroup(nm)
		}
		if name == "" {
			continue
		}
		tp := ""
		if m := reQydkczAttrType.FindStringSubmatch(tag); m != nil {
			tp = strings.ToLower(firstNonEmptyGroup(m))
		}
		if tp != "hidden" && tp != "submit" {
			continue
		}
		val := ""
		if m := reQydkczAttrVal.FindStringSubmatch(tag); m != nil {
			val = html.UnescapeString(firstNonEmptyGroup(m))
		}
		v.Set(name, val)
	}
	return v
}

// qydkczCookieEntry 是单次登录临时 Cookie 池中的条目（绝不落盘，不导出 CAS_SessionId）。
type qydkczCookieEntry struct {
	name     string
	value    string
	domain   string
	path     string
	hostOnly bool
	seq      int
}

type qydkczCookiePool struct {
	entries []qydkczCookieEntry
	seq     int
}

func newQydkczCookiePool() *qydkczCookiePool {
	return &qydkczCookiePool{}
}

func (p *qydkczCookiePool) absorb(reqURL *url.URL, cookies []*http.Cookie) {
	if reqURL == nil {
		return
	}
	reqHost := strings.ToLower(reqURL.Hostname())
	for _, ck := range cookies {
		if ck == nil || ck.Name == "" {
			continue
		}
		domain := strings.ToLower(strings.TrimPrefix(strings.TrimSpace(ck.Domain), "."))
		hostOnly := domain == ""
		if hostOnly {
			domain = reqHost
		} else if !cookieDomainMatches(reqHost, domain) {
			if isLoopbackHost(reqHost) {
				// 允许 httptest 在 127.0.0.1 上原样返回 Domain=gdkm.edu.cn 的 Set-Cookie。
				domain = reqHost
				hostOnly = true
			} else {
				continue
			}
		}
		path := ck.Path
		if path == "" || !strings.HasPrefix(path, "/") {
			path = "/"
		}

		// 移除同 (name, domain, path) 旧条目。
		kept := p.entries[:0]
		for _, e := range p.entries {
			if e.name == ck.Name && e.domain == domain && e.path == path {
				continue
			}
			kept = append(kept, e)
		}
		p.entries = kept

		if ck.MaxAge < 0 || ck.Value == "" {
			continue
		}
		p.seq++
		p.entries = append(p.entries, qydkczCookieEntry{
			name:     ck.Name,
			value:    ck.Value,
			domain:   domain,
			path:     path,
			hostOnly: hostOnly,
			seq:      p.seq,
		})
	}
}

func (p *qydkczCookiePool) attach(req *http.Request) {
	if req == nil || req.URL == nil {
		return
	}
	reqHost := strings.ToLower(req.URL.Hostname())
	reqPath := req.URL.Path
	if reqPath == "" {
		reqPath = "/"
	}

	// 同名 Cookie 按最新吸收的条目生效，避免旧初始 ticket 与更新后 ticket 同时发出。
	chosen := make(map[string]qydkczCookieEntry)
	order := make([]string, 0, len(p.entries))
	for _, e := range p.entries {
		if e.hostOnly {
			if reqHost != e.domain {
				continue
			}
		} else if !cookieDomainMatches(reqHost, e.domain) {
			continue
		}
		if !cookiePathMatches(reqPath, e.path) {
			continue
		}
		if prev, ok := chosen[e.name]; !ok {
			order = append(order, e.name)
			chosen[e.name] = e
		} else if e.seq > prev.seq {
			chosen[e.name] = e
		}
	}
	for _, name := range order {
		e := chosen[name]
		req.AddCookie(&http.Cookie{Name: e.name, Value: e.value})
	}
}

func (p *qydkczCookiePool) ticket() string {
	var best qydkczCookieEntry
	for _, e := range p.entries {
		if e.name == qydkczTicketCookie && e.seq > best.seq {
			best = e
		}
	}
	return strings.TrimSpace(best.value)
}

func cookieDomainMatches(host, domain string) bool {
	if host == "" || domain == "" {
		return false
	}
	if host == domain {
		return true
	}
	if net.ParseIP(host) != nil {
		return false
	}
	return strings.HasSuffix(host, "."+domain)
}

func cookiePathMatches(reqPath, cookiePath string) bool {
	if cookiePath == "/" {
		return true
	}
	if reqPath == cookiePath {
		return true
	}
	if strings.HasPrefix(reqPath, cookiePath) {
		return strings.HasSuffix(cookiePath, "/") || reqPath[len(cookiePath)] == '/'
	}
	return false
}

func isLoopbackHost(host string) bool {
	if host == "localhost" {
		return true
	}
	ip := net.ParseIP(host)
	return ip != nil && ip.IsLoopback()
}
