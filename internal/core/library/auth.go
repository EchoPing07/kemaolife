package library

import (
	"context"
	"crypto/des"
	"encoding/base64"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// EncryptCredential 按 OPAC LoginWindow 协议对明文做 DES/ECB/PKCS7 加密并输出标准 Base64。
//
// 密钥固定为 8 字节 "EBOOKLIB"，明文前拼接 "aaaa"（api-docs/008 §3.1）。
func EncryptCredential(plain string) (string, error) {
	block, err := des.NewCipher([]byte(DESKey))
	if err != nil {
		return "", model.WrapError(model.CodeMalformedResponse, "初始化图书馆加密器失败", err)
	}
	src := []byte(DESPrefix + plain)
	bs := block.BlockSize()
	pad := bs - len(src)%bs
	padded := make([]byte, len(src)+pad)
	copy(padded, src)
	for i := len(src); i < len(padded); i++ {
		padded[i] = byte(pad)
	}
	out := make([]byte, len(padded))
	for off := 0; off < len(padded); off += bs {
		block.Encrypt(out[off:off+bs], padded[off:off+bs])
	}
	return base64.StdEncoding.EncodeToString(out), nil
}

// Login 通过 POST /WDTSG/LoginWindow 登录 OPAC 并保存 ASP.NET_SessionId 会话 Cookie。
//
// 协议要点（api-docs/008 §3.1）：
//   - username 须先 TrimSpace + ToUpper 再加密；password 仅 TrimSpace（不大写化）；
//   - idType=1 表示证件号；
//   - HTTP 200 且正文为空串 "" 表示登录成功，否则按脱敏错误表映射为 4003 / 1001。
func (c *Client) Login(ctx context.Context, user, password string) error {
	trimmedUser := strings.TrimSpace(user)
	trimmedPass := strings.TrimSpace(password)
	if trimmedUser == "" || trimmedPass == "" {
		return model.NewError(model.CodeCredentialMissing, "未配置图书馆账号或密码")
	}
	if c.doer == nil {
		return model.NewError(model.CodeInvalidArgument, "缺少 HTTP 端口")
	}

	encUser, err := EncryptCredential(strings.ToUpper(trimmedUser))
	if err != nil {
		return err
	}
	encPass, err := EncryptCredential(trimmedPass)
	if err != nil {
		return err
	}

	// 清空本地旧会话，确保服务端重新下发新的 ASP.NET_SessionId。
	c.cookies = map[string]string{}

	form := url.Values{
		"action":   {"login"},
		"username": {encUser},
		"password": {encPass},
		"idType":   {"1"},
	}
	req, err := http.NewRequestWithContext(ctx, http.MethodPost, c.opacBase+LoginWindowPath,
		strings.NewReader(form.Encode()))
	if err != nil {
		return model.WrapError(model.CodeNetworkDown, "构造图书馆登录请求失败", err)
	}
	req.Header.Set("User-Agent", DesktopUserAgent)
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")

	resp, err := c.do(req)
	if err != nil {
		return model.WrapError(model.CodeNetworkDown, "请求图书馆登录接口失败", err)
	}
	bodyBytes, err := c.readAll(resp)
	if err != nil {
		return model.WrapError(model.CodeNetworkDown, "读取图书馆登录响应失败", err)
	}
	if isRedirect(resp.StatusCode) {
		loc := resp.Header.Get("Location")
		if isMobileRedirect(loc) {
			return model.NewError(model.CodeMalformedResponse, "图书馆登录接口重定向至移动版页面")
		}
		return model.NewError(model.CodeUpstreamRejected, "图书馆登录未成功，请检查账号状态")
	}
	if resp.StatusCode >= 400 {
		return model.NewError(model.CodeNetworkDown, fmt.Sprintf("图书馆登录接口返回 HTTP %d", resp.StatusCode))
	}

	body := strings.TrimSpace(string(bodyBytes))
	if body != "" {
		return sanitizeLoginError(body)
	}
	if !c.HasSession() {
		return model.NewError(model.CodeUpstreamRejected, "图书馆登录未取得会话 Cookie")
	}
	return nil
}

// IsAlive 调用 GET /WDTSG/LoginWindow?action=getLoading 校验当前会话是否有效（严格等于 "1"）。
//
// 调用 /SJXQ/getMySJ 与 /SJXQ/insertMySJ 前必须先通过本方法判活（api-docs/008 §3.2）。
func (c *Client) IsAlive(ctx context.Context) (bool, error) {
	if !c.HasSession() {
		return false, nil
	}
	if c.doer == nil {
		return false, model.NewError(model.CodeInvalidArgument, "缺少 HTTP 端口")
	}

	req, err := http.NewRequestWithContext(ctx, http.MethodGet,
		c.opacBase+LoginWindowPath+"?action=getLoading", nil)
	if err != nil {
		return false, model.WrapError(model.CodeNetworkDown, "构造图书馆判活请求失败", err)
	}
	req.Header.Set("User-Agent", DesktopUserAgent)
	c.attachCookies(req)

	resp, err := c.do(req)
	if err != nil {
		return false, model.WrapError(model.CodeNetworkDown, "请求图书馆判活接口失败", err)
	}
	bodyBytes, err := c.readAll(resp)
	if err != nil {
		return false, model.WrapError(model.CodeNetworkDown, "读取图书馆判活响应失败", err)
	}
	if isRedirect(resp.StatusCode) {
		loc := resp.Header.Get("Location")
		if isMobileRedirect(loc) {
			return false, model.NewError(model.CodeMalformedResponse, "图书馆接口重定向至移动版页面")
		}
		if isLoginRedirect(loc) {
			return false, nil
		}
		return false, nil
	}
	if resp.StatusCode >= 400 {
		return false, model.NewError(model.CodeNetworkDown, fmt.Sprintf("图书馆判活接口返回 HTTP %d", resp.StatusCode))
	}
	return strings.TrimSpace(string(bodyBytes)) == "1", nil
}

// Logout 注销当前 OPAC 会话并清理本地 Cookie（失败不阻断）。
func (c *Client) Logout(ctx context.Context) {
	if c.doer != nil && c.HasSession() {
		req, err := http.NewRequestWithContext(ctx, http.MethodGet,
			c.opacBase+LoginWindowPath+"?action=logout", nil)
		if err == nil {
			req.Header.Set("User-Agent", DesktopUserAgent)
			c.attachCookies(req)
			if resp, err := c.do(req); err == nil {
				_, _ = io.Copy(io.Discard, io.LimitReader(resp.Body, 4096))
				_ = resp.Body.Close()
			}
		}
	}
	c.cookies = map[string]string{}
}

// doPublic 发送公开 OPAC 请求（强制桌面 UA，不携带个人会话 Cookie）。
func (c *Client) doPublic(ctx context.Context, req *http.Request) (string, error) {
	if c.doer == nil {
		return "", model.NewError(model.CodeInvalidArgument, "缺少 HTTP 端口")
	}
	req = req.Clone(ctx)
	req.Header.Set("User-Agent", DesktopUserAgent)

	resp, err := c.do(req)
	if err != nil {
		return "", model.WrapError(model.CodeNetworkDown, "请求图书馆接口失败", err)
	}
	defer resp.Body.Close()
	bodyBytes, err := io.ReadAll(io.LimitReader(resp.Body, MaxResponseBytes))
	if err != nil {
		return "", model.WrapError(model.CodeNetworkDown, "读取图书馆响应失败", err)
	}

	if isRedirect(resp.StatusCode) {
		loc := resp.Header.Get("Location")
		if isMobileRedirect(loc) {
			return "", model.NewError(model.CodeMalformedResponse, "图书馆接口重定向至移动版页面")
		}
		return "", model.NewError(model.CodeMalformedResponse, "图书馆公开接口返回异常重定向")
	}
	if resp.Request != nil && resp.Request.URL != nil && isMobileRedirect(resp.Request.URL.Path) {
		return "", model.NewError(model.CodeMalformedResponse, "图书馆接口重定向至移动版页面")
	}
	if resp.StatusCode >= 400 {
		return "", model.NewError(model.CodeNetworkDown, fmt.Sprintf("图书馆接口返回 HTTP %d", resp.StatusCode))
	}
	return string(bodyBytes), nil
}

// doProtected 发送受保护的个人中心/写操作请求，拦截 302 -> /WDTSG/Login 并统一映射为 3002（api-docs/008 §3.2）。
func (c *Client) doProtected(ctx context.Context, req *http.Request) (string, error) {
	if c.doer == nil {
		return "", model.NewError(model.CodeInvalidArgument, "缺少 HTTP 端口")
	}
	if !c.HasSession() {
		return "", model.NewError(model.CodeSessionExpired, "图书馆会话不存在，需要重新登录")
	}
	req = req.Clone(ctx)
	req.Header.Set("User-Agent", DesktopUserAgent)
	c.attachCookies(req)

	resp, err := c.do(req)
	if err != nil {
		return "", model.WrapError(model.CodeNetworkDown, "请求图书馆接口失败", err)
	}
	bodyBytes, err := c.readAll(resp)
	if err != nil {
		return "", model.WrapError(model.CodeNetworkDown, "读取图书馆响应失败", err)
	}

	if isRedirect(resp.StatusCode) {
		loc := resp.Header.Get("Location")
		if isLoginRedirect(loc) {
			return "", model.NewError(model.CodeSessionExpired, "图书馆会话已失效，请重新登录")
		}
		if isMobileRedirect(loc) {
			return "", model.NewError(model.CodeMalformedResponse, "图书馆接口重定向至移动版页面")
		}
		return "", model.NewError(model.CodeMalformedResponse, "图书馆接口返回异常重定向")
	}

	// 兜底：若注入的 HTTPDoer 未实现 NoRedirectDoer 且自动跟随了 302，根据最终落点与页面内容识别登录页。
	if resp.Request != nil && resp.Request.URL != nil {
		finalPath := resp.Request.URL.Path
		if isLoginRedirect(finalPath) {
			return "", model.NewError(model.CodeSessionExpired, "图书馆会话已失效，请重新登录")
		}
		if isMobileRedirect(finalPath) {
			return "", model.NewError(model.CodeMalformedResponse, "图书馆接口重定向至移动版页面")
		}
	}
	if resp.StatusCode >= 400 {
		return "", model.NewError(model.CodeNetworkDown, fmt.Sprintf("图书馆接口返回 HTTP %d", resp.StatusCode))
	}

	body := string(bodyBytes)
	if looksLikeLibraryLoginPage(body) {
		return "", model.NewError(model.CodeSessionExpired, "图书馆会话已失效，请重新登录")
	}
	return body, nil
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
	return io.ReadAll(io.LimitReader(resp.Body, MaxResponseBytes))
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

func isLoginRedirect(loc string) bool {
	lower := strings.ToLower(strings.TrimSpace(loc))
	if lower == "" {
		return false
	}
	// /WDTSG/Login 是登录页跳转落点；排除 /WDTSG/LoginWindow 弹窗接口。
	if strings.Contains(lower, "/wdtsg/loginwindow") {
		return false
	}
	return strings.Contains(lower, "/wdtsg/login")
}

func isMobileRedirect(loc string) bool {
	lower := strings.ToLower(strings.TrimSpace(loc))
	return strings.Contains(lower, "/mobile/")
}

// looksLikeLibraryLoginPage 兜底识别已被跟随重定向后的 OPAC 登录页（api-docs/008 §3.2）。
//
// 已登录的个人中心页（/WDTSG/dqjy、jyls、wdsj、wdsjmx）共用的页面骨架与脚本也包含
// location.href = "/WDTSG/Login" 与顶栏「读者登录」/「修改密码」字样，不能作为登录页判据；
// 已登录页带个人中心侧栏 #usercentertd1，真实登录页带 newlogin / checkCode / idType。
func looksLikeLibraryLoginPage(body string) bool {
	lower := strings.ToLower(body)
	if strings.Contains(lower, "usercentertd1") {
		return false
	}
	if strings.Contains(lower, "newlogin") || strings.Contains(lower, "checkcode") {
		return true
	}
	return strings.Contains(lower, "/wdtsg/login") && strings.Contains(lower, "idtype")
}

// sanitizeLoginError 把上游非空登录响应脱敏映射为固定领域错误（P2 / api-docs/008 §3.1）。
func sanitizeLoginError(raw string) error {
	s := strings.TrimSpace(raw)
	switch s {
	case "4":
		return model.NewError(model.CodeBusinessFailed, "请先在图书馆官方系统完成入馆教育后再登录")
	case "7":
		return model.NewError(model.CodeBusinessFailed, "请先在图书馆官方系统完成邮箱验证后再登录")
	}
	switch {
	case containsAny(s, "挂失", "注销", "停用", "冻结", "禁止"):
		return model.NewError(model.CodeUpstreamRejected, "图书馆读者证状态异常，无法登录")
	case containsAny(s, "密码", "不存在", "错误", "不正确", "证件", "账号", "用户"):
		return model.NewError(model.CodeUpstreamRejected, "图书馆账号或密码错误")
	case containsAny(s, "验证码"):
		return model.NewError(model.CodeUpstreamRejected, "图书馆登录校验未通过，请稍后重试")
	default:
		return model.NewError(model.CodeUpstreamRejected, "图书馆账号或密码错误，或账号状态异常")
	}
}

// sanitizeRenewError 把上游续借失败正文脱敏映射为固定领域错误（P2 / api-docs/008 §6.1）。
func sanitizeRenewError(raw string) error {
	s := strings.TrimSpace(raw)
	switch {
	case containsAny(s, "登录", "超时", "失效"):
		return model.NewError(model.CodeSessionExpired, "图书馆会话已失效，请重新登录")
	case containsAny(s, "最大", "上限", "次数", "已续借", "不能再续"):
		return model.NewError(model.CodeBusinessFailed, "该书已达到最大续借次数，无法继续续借")
	case containsAny(s, "超期", "逾期", "违章", "欠款", "罚款"):
		return model.NewError(model.CodeBusinessFailed, "存在超期或违章记录，暂无法续借")
	case containsAny(s, "预约"):
		return model.NewError(model.CodeBusinessFailed, "该书已被其他读者预约，无法续借")
	case containsAny(s, "未到", "提前", "时间", "期限", "天内"):
		return model.NewError(model.CodeBusinessFailed, "当前不在允许续借的时间范围内")
	default:
		return model.NewError(model.CodeBusinessFailed, "续借失败，请确认借阅状态后重试")
	}
}

// sanitizeShelfError 把上游书架操作失败正文脱敏映射为固定领域错误（P2 / api-docs/008 §6.3）。
func sanitizeShelfError(raw string) error {
	s := strings.TrimSpace(raw)
	switch {
	case containsAny(s, "登录", "超时", "失效"):
		return model.NewError(model.CodeSessionExpired, "图书馆会话已失效，请重新登录")
	case containsAny(s, "已存在", "重复", "同名"):
		return model.NewError(model.CodeBusinessFailed, "书架名称已存在，请更换名称")
	case containsAny(s, "为空", "必填", "不能为空"):
		return model.NewError(model.CodeInvalidArgument, "书架名称不能为空")
	case containsAny(s, "不存在", "未找到"):
		return model.NewError(model.CodeBusinessFailed, "目标书架或书目不存在，请刷新后重试")
	default:
		return model.NewError(model.CodeBusinessFailed, "书架操作失败，请稍后重试")
	}
}

func containsAny(s string, subs ...string) bool {
	for _, sub := range subs {
		if strings.Contains(s, sub) {
			return true
		}
	}
	return false
}
