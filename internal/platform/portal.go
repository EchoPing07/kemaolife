package platform

import (
	"context"
	"crypto/tls"
	"encoding/json"
	"io"
	"net"
	"net/http"
	"net/url"
	"strings"
	"sync"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/campusnet"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// Portal 端点（api-docs/003 §1）。属学校协议事实，允许入仓。
const (
	portalBase     = "https://10.0.128.3"
	portalProbeURL = "http://5.5.5.5/"
	portalLogin    = "/api/portal/webauth"
	portalDisconn  = "/api/portal/webdisconn"

	// probeTimeout 与 settleDelay 按实测设定：探测 5s 足够判「不在校园网」，
	// 登录 / 下线后 BRAS 需要约 2~3s 才生效（api-docs/003 §1「生效确认」）。
	probeTimeout  = 5 * time.Second
	portalTimeout = 15 * time.Second
	settleDelay   = 3 * time.Second
)

// localSourceDial 由 Windows 适配器注入（portal_bind_windows.go）：
// 代理 TUN 接管默认路由时，绑定物理网卡源地址可让探测 / 认证请求
// 绕过 TUN 直达 BRAS / Portal。其它平台为 nil，拨号行为不变。
var localSourceDial func(ctx context.Context, network, address string) (net.Conn, error)

// sourceAwareDial 先尝试绑定本机源地址，失败回落普通拨号。
func sourceAwareDial(timeout time.Duration) func(context.Context, string, string) (net.Conn, error) {
	plain := (&net.Dialer{Timeout: timeout}).DialContext
	if localSourceDial == nil {
		return plain
	}
	return func(ctx context.Context, network, address string) (net.Conn, error) {
		if conn, err := localSourceDial(ctx, network, address); err == nil {
			return conn, nil
		}
		return plain(ctx, network, address)
	}
}

// PortalCredential 是校园网凭据：独立字段，不复用教务密码。
//
// 只在内存里出现，落盘由调用方经 DPAPI 加密（P5）。
type PortalCredential struct {
	UserID      string `json:"userId"`
	Password    string `json:"password"`
	Fingerprint string `json:"fingerprint"` // browserFingerprint，配置项而非硬编码
}

// PortalNetwork 是 core.CampusNetwork + core.NetworkReady 的 Portal 实现（Windows / Android）。
//
// 平台细节集中在这里：探测用明文 HTTP、Portal 客户端用自签证书（仅该客户端
// 跳过校验）、探测禁跟随重定向。core 只拿到纯函数构造的表单与判态结果。
type PortalNetwork struct {
	probe  *http.Client
	portal *http.Client
	// probeTransport / portalTransport 保留未包装的 Transport，供 SetRequestLog 重新套一层记录器。
	probeTransport  http.RoundTripper
	portalTransport http.RoundTripper
	cred            func() PortalCredential
	sleep           func(context.Context, time.Duration) error
	// base 是 Portal 基地址；正常为 portalBase，测试覆盖为 httptest 地址。
	base string
	// ua 是 POST 时的 User-Agent（实测缺失会被拦）。
	ua string
	mu sync.Mutex
}

// NewPortalNetwork 构造适配器。cred 是凭据提供者（每轮重新读，支持设置窗口热更新）。
//
// userAgent 由调用方给出：实测缺 UA 会被拦（api-docs/003 §2 ②），但平台说法不同，
// 因此不在协议层硬编码；留空则用桌面形态的默认值。
func NewPortalNetwork(cred func() PortalCredential, userAgent string) *PortalNetwork {
	if strings.TrimSpace(userAgent) == "" {
		userAgent = defaultPortalUserAgent
	}
	probe := &http.Client{
		Timeout: probeTimeout,
		// 必须禁跟随：状态完全由 302 的 Location 决定（api-docs/003 §2 ①）。
		CheckRedirect: func(*http.Request, []*http.Request) error {
			return http.ErrUseLastResponse
		},
		Transport: &http.Transport{
			Proxy:       nil, // 探测必须直连校园网，不能被系统代理劫持
			DialContext: sourceAwareDial(probeTimeout),
			// 探测地址是内网，走代理会直接判 offline。
			DisableKeepAlives: true,
		},
	}

	portal := &http.Client{
		Timeout: portalTimeout,
		Transport: &http.Transport{
			Proxy:       nil,
			DialContext: sourceAwareDial(10 * time.Second),
			TLSClientConfig: &tls.Config{
				// 自签证书：**只**作用于 Portal 客户端（AGENTS §5.4）。
				// 教务 / 电费的 HTTPDoer 是另一个 client，绝不共享此配置。
				InsecureSkipVerify: true,
			},
			MaxIdleConnsPerHost: 2,
		},
	}

	return &PortalNetwork{
		probe:           probe,
		portal:          portal,
		probeTransport:  probe.Transport,
		portalTransport: portal.Transport,
		cred:            cred,
		sleep:           sleepCtx,
		base:            portalBase,
		ua:              userAgent,
	}
}

// SetRequestLog 安装请求记录器（nil 表示不记录），与 HTTPDoer 同一套口径。
//
// 两个客户端都要套：判态探测与登录 / 下线 POST 属于同一条排查链路。
// 登录表单里的密码 / 账号 / 指纹由记录器按字段名遮罩（P1）。
func (p *PortalNetwork) SetRequestLog(l *RequestLog) {
	p.mu.Lock()
	defer p.mu.Unlock()
	if p.probeTransport != nil {
		p.probe.Transport = l.Wrap(p.probeTransport)
	}
	if p.portalTransport != nil {
		p.portal.Transport = l.Wrap(p.portalTransport)
	}
}

// CloseIdleConnections 释放探测与认证客户端的空闲连接（重初始化 / 退后台时调用）。
func (p *PortalNetwork) CloseIdleConnections() {
	if p == nil {
		return
	}
	p.mu.Lock()
	transports := []http.RoundTripper{p.probeTransport, p.portalTransport}
	p.mu.Unlock()
	for _, tr := range transports {
		if ic, ok := tr.(interface{ CloseIdleConnections() }); ok {
			ic.CloseIdleConnections()
		}
	}
}

// Status 探测判态；探测失败归 offline，不返回错误（docs/contract.md §7.4）。
func (p *PortalNetwork) Status(ctx context.Context) (model.CampusStatus, error) {
	probe, err := p.probeOnce(ctx)
	if err != nil {
		return model.CampusStatus{State: model.CampusOffline}, nil
	}
	return model.CampusStatus{
		State:       probe.State,
		ErrorMsg:    probe.ErrorMsg,
		BrasName:    probe.Params.WlanAcName,
		BrasAddress: probe.Params.WlanAcIP,
		Vlan:        probe.Params.Vlan,
		DeviceIP:    probe.Params.WlanUserIP,
		Mac:         probe.Params.Mac,
	}, nil
}

// Login 登录。已在线 / 不在校园网时直接返回（不误报失败）。
func (p *PortalNetwork) Login(ctx context.Context) error {
	probe, err := p.probeOnce(ctx)
	if err != nil || probe.State == model.CampusOffline {
		return model.NewError(model.CodeNetworkDown, "不在校园网环境，无法认证")
	}
	if probe.State == model.CampusOnline {
		return nil // 已在线：重复认证无意义
	}

	cred := p.cred()
	if strings.TrimSpace(cred.UserID) == "" || cred.Password == "" {
		return model.NewError(model.CodeCredentialMissing, "未配置校园网账号或密码")
	}

	form := campusnet.BuildLoginForm(probe.Params, cred.UserID, cred.Password, cred.Fingerprint)
	ok, msg, err := p.post(ctx, portalLogin, form)
	if err != nil {
		return err
	}
	if !ok {
		// 上游文案先脱敏再进错误（AGENTS §5、P2）。
		return model.NewError(model.CodeUpstreamRejected, sanitizeError(msg))
	}
	return p.confirm(ctx, model.CampusOnline)
}

// Logout 下线。distoken 必须来自本次探测（api-docs/003 §2 ③）。
func (p *PortalNetwork) Logout(ctx context.Context) error {
	probe, err := p.probeOnce(ctx)
	if err != nil || probe.State == model.CampusOffline {
		return model.NewError(model.CodeNetworkDown, "不在校园网环境，无法下线")
	}
	if probe.State != model.CampusOnline || probe.Distoken == "" {
		return model.NewError(model.CodeUpstreamRejected, "当前未在线，无法下线")
	}

	form := campusnet.BuildLogoutForm(probe.Params, probe.Distoken)
	ok, msg, err := p.post(ctx, portalDisconn, form)
	if err != nil {
		return err
	}
	if !ok {
		return model.NewError(model.CodeUpstreamRejected, sanitizeError(msg))
	}
	// 下线后复探的期望是「不再在线」：未认证或不在校园网都算下线成功。
	return p.confirm(ctx, model.CampusUnauth)
}

// Relogin 重登：先判态；在线才下线并复探，未认证跳过下线；随后登录并复探确认。
func (p *PortalNetwork) Relogin(ctx context.Context) error {
	// 已在线才先下线；未认证态直接登录，避免无谓的下线请求。
	if probe, err := p.probeOnce(ctx); err == nil && probe.State == model.CampusOnline {
		if err := p.Logout(ctx); err != nil {
			return err
		}
	}
	// Login 内部已包含复探确认，这里不再重复。
	return p.Login(ctx)
}

// EnsureCampusNetwork 是自动模式下的电费轮询前置：已在线不动，未认证就登录，
// 不在校园网就返回错误；失败不阻断本轮电费查询，也不单独重试。
// 电费查询连续失败时的指数退避由 desktop.Engine.Run 统一接管。
func (p *PortalNetwork) EnsureCampusNetwork(ctx context.Context) error {
	probe, err := p.probeOnce(ctx)
	if err != nil || probe.State == model.CampusOffline {
		return model.NewError(model.CodeNetworkDown, "不在校园网环境")
	}
	if probe.State == model.CampusOnline {
		return nil
	}
	return p.Login(ctx)
}

// probeOnce 发一次探测请求，返回判态结果；只在网络层失败时返回错误。
func (p *PortalNetwork) probeOnce(ctx context.Context) (campusnet.Probe, error) {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, portalProbeURL, nil)
	if err != nil {
		return campusnet.Probe{State: model.CampusOffline}, err
	}
	resp, err := p.probe.Do(req)
	if err != nil {
		return campusnet.Probe{State: model.CampusOffline}, err
	}
	defer resp.Body.Close()
	_, _ = io.Copy(io.Discard, resp.Body)

	return campusnet.ParseProbe(resp.StatusCode, resp.Header.Get("Location")), nil
}

// post 发 Portal 表单；成败只看 body 的 success（HTTP 恒 200）。
func (p *PortalNetwork) post(ctx context.Context, path string, form url.Values) (bool, string, error) {
	body := form.Encode()
	req, err := http.NewRequestWithContext(ctx, http.MethodPost, p.base+path, strings.NewReader(body))
	if err != nil {
		return false, "", model.WrapError(model.CodeNetworkDown, "构造认证请求失败", err)
	}
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	req.Header.Set("Referer", p.base+"/portal/webauth")
	req.Header.Set("User-Agent", p.ua)

	resp, err := p.portal.Do(req)
	if err != nil {
		return false, "", model.WrapError(model.CodeNetworkDown, "认证请求失败", err)
	}
	defer resp.Body.Close()

	var out struct {
		Success bool            `json:"success"`
		Message string          `json:"message"`
		Code    int             `json:"code"`
		Result  json.RawMessage `json:"result"`
	}
	if err := json.NewDecoder(io.LimitReader(resp.Body, 64<<10)).Decode(&out); err != nil {
		return false, "", model.WrapError(model.CodeMalformedResponse, "认证响应无法解析", err)
	}

	msg := out.Message
	if msg == "" {
		// 登录的 result 是对象 {message,...}，下线的 result 是字符串「下线成功」，
		// 两种都要能解析，否则下线响应会 4002（api-docs/003 §2 ②③）。
		var obj struct {
			Message string `json:"message"`
		}
		if json.Unmarshal(out.Result, &obj) == nil && obj.Message != "" {
			msg = obj.Message
		} else {
			var s string
			if json.Unmarshal(out.Result, &s) == nil {
				msg = s
			}
		}
	}
	return out.Success, msg, nil
}

// confirm 等 BRAS 生效后复探一次，把「受理成功」变成「状态已按预期改变」。
//
// want 是期望状态：登录后期望在线，下线后期望不在线（未认证）。
// 只信 HTTP 200 + success:true 是不够的 —— 认证受理后 BRAS 仍可能失败。
func (p *PortalNetwork) confirm(ctx context.Context, want model.CampusState) error {
	if err := p.sleep(ctx, settleDelay); err != nil {
		return err
	}
	probe, err := p.probeOnce(ctx)
	if err != nil {
		return model.WrapError(model.CodeNetworkDown, "认证后复探失败", err)
	}

	if want == model.CampusOnline {
		switch probe.State {
		case model.CampusOnline:
			return nil
		case model.CampusUnauth:
			return model.NewError(model.CodeUpstreamRejected, "认证未生效，请稍后重试")
		default:
			return model.NewError(model.CodeNetworkDown, "认证后不在校园网环境")
		}
	}

	// 下线：未认证即成功；已在线说明下线没生效。探测彻底失败时无法判断，
	// 按「不在校园网」处理（用户已经离开校园网，目标已达成）。
	if probe.State == model.CampusOnline {
		return model.NewError(model.CodeUpstreamRejected, "下线未生效，请稍后重试")
	}
	return nil
}

// sanitizeError 把上游失败文案收敛成对外错误：已知安全短语由
// core/campusnet.SanitizeMessage 统一过滤，其余一律用中性提示（P2）。
func sanitizeError(msg string) string {
	if s := campusnet.SanitizeMessage(msg); s != "" {
		return s
	}
	return "认证被拒绝"
}

// sleepCtx 是可中断的等待（测试里替换成立即返回）。
func sleepCtx(ctx context.Context, d time.Duration) error {
	if d <= 0 {
		return nil
	}
	t := time.NewTimer(d)
	defer t.Stop()
	select {
	case <-ctx.Done():
		return ctx.Err()
	case <-t.C:
		return nil
	}
}

var (
	_ core.CampusNetwork = (*PortalNetwork)(nil)
	_ core.NetworkReady  = (*PortalNetwork)(nil)
)
