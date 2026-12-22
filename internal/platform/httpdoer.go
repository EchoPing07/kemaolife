package platform

import (
	"context"
	"crypto/tls"
	"net"
	"net/http"
	"sync"
	"time"
)

// HTTPDoer 是「只用 IPv4」的 HTTP 客户端（api-docs/001-timetable §2、§7）。
//
// 教务 aic 服务器 DNS 返回 AAAA 记录但没有 IPv6 监听：双栈拨号会先试 IPv6，
// 连不上只能等超时（约 10s）再回退 —— 每次请求都白等 10 秒。
// 所以这里用 `tcp4` 网络**禁用** v6，而不是「优选 v4」。
//
// 该行为只在适配器里，core 不感知（AGENTS §5.3）。
type HTTPDoer struct {
	client  *http.Client
	noRedir *http.Client
	// base 保留未包装的 Transport：安装 / 卸载请求记录时在此之上重新套一层，
	// 不让「包装」与「拆包」互相嵌套（否则重复开关会套出多层记录器）。
	base   *http.Transport
	reqLog *RequestLog
	mu     sync.Mutex
}

// resolveHostIPv4 由 Windows 适配器注入（httptun_windows.go）：代理 TUN 的
// fake-ip DNS 会把域名解析成 198.18.x.x，按 fake-ip 拨号会被送去代理节点，
// 学校服务器拒绝非校园网来源。注入后先解析出真实 IPv4 再拨号。
// 其它平台为 nil，保持系统解析 + 直接拨号。
var resolveHostIPv4 func(ctx context.Context, host string) ([]net.IP, error)

// NewHTTPDoer 构造适配器；timeout<=0 时用 30s。
func NewHTTPDoer(timeout time.Duration) *HTTPDoer {
	if timeout <= 0 {
		timeout = 30 * time.Second
	}
	dialer := &net.Dialer{Timeout: 5 * time.Second, KeepAlive: 30 * time.Second}
	transport := &http.Transport{
		Proxy: http.ProxyFromEnvironment,
		DialContext: func(ctx context.Context, network, addr string) (net.Conn, error) {
			// 强制 IPv4：不是优选，是禁用 v6。
			if resolveHostIPv4 == nil && localSourceDial == nil {
				return dialer.DialContext(ctx, "tcp4", addr)
			}
			host, port, err := net.SplitHostPort(addr)
			if err != nil {
				return dialer.DialContext(ctx, "tcp4", addr)
			}
			ips, err := lookupIPv4(ctx, host)
			if err != nil || len(ips) == 0 {
				return dialer.DialContext(ctx, "tcp4", addr)
			}
			var lastErr error
			for _, ip := range ips {
				target := net.JoinHostPort(ip.String(), port)
				if localSourceDial != nil {
					if conn, e := localSourceDial(ctx, "tcp4", target); e == nil {
						return conn, nil
					}
				}
				conn, e := dialer.DialContext(ctx, "tcp4", target)
				if e == nil {
					return conn, nil
				}
				lastErr = e
			}
			return nil, lastErr
		},
		TLSHandshakeTimeout:   10 * time.Second,
		ResponseHeaderTimeout: timeout,
		IdleConnTimeout:       90 * time.Second,
		MaxIdleConnsPerHost:   2,
		ForceAttemptHTTP2:     true,
	}
	return &HTTPDoer{client: &http.Client{Timeout: timeout, Transport: transport}, base: transport}
}

// NewDualStackHTTPDoer 构造允许 IPv6 双栈、禁用自动解压且具备两级中间证书补链的
// HTTP 客户端（api-docs/010-electricity-qydkcz §6）。
//
// 7–10 栋电费前置网关 rump 在校园网 IPv4 回环不通时可经 IPv6 正常访问，
// 其返回的 CAS 登录页携带空 Content-Encoding 头会导致 Go 默认解压报 unexpected EOF，
// 且 webvpn.gdkm.edu.cn:443 服务端漏发中间证书会导致 Android / Linux 的 Go x509
// 校验失败；因此采用双栈拨号（tcp）、关闭 HTTP/2、设置 DisableCompression: true，
// 并挂载严格锚定系统根证书池的 VerifyConnection 两级补链校验器。
func NewDualStackHTTPDoer(timeout time.Duration) *HTTPDoer {
	return newDualStackHTTPDoerWithVerifier(timeout, newDefaultAIACertVerifier())
}

func newDualStackHTTPDoerWithVerifier(timeout time.Duration, verifier *aiaCertVerifier) *HTTPDoer {
	if timeout <= 0 {
		timeout = 30 * time.Second
	}
	if verifier == nil {
		verifier = newDefaultAIACertVerifier()
	}
	dialer := &net.Dialer{Timeout: 8 * time.Second, KeepAlive: 30 * time.Second}
	transport := &http.Transport{
		Proxy: http.ProxyFromEnvironment,
		DialContext: func(ctx context.Context, _, addr string) (net.Conn, error) {
			return dialer.DialContext(ctx, "tcp", addr)
		},
		TLSClientConfig: &tls.Config{
			// 并非跳过证书校验：Go 标准库自定义中间证书补链须由 VerifyConnection 接管，
			// 回调内仍完整调用 leaf.Verify 锚定系统根证书池，严格校验域名、有效期与签名链。
			InsecureSkipVerify: true,
			VerifyConnection:   verifier.VerifyConnection,
		},
		TLSHandshakeTimeout:   10 * time.Second,
		ResponseHeaderTimeout: timeout,
		IdleConnTimeout:       90 * time.Second,
		MaxIdleConnsPerHost:   2,
		ForceAttemptHTTP2:     false,
		TLSNextProto:          map[string]func(string, *tls.Conn) http.RoundTripper{},
		DisableCompression:    true,
	}
	return &HTTPDoer{client: &http.Client{Timeout: timeout, Transport: transport}, base: transport}
}

// lookupIPv4 解析主机 IPv4；有注入解析器时用它（fake-ip 回落），否则系统解析。
func lookupIPv4(ctx context.Context, host string) ([]net.IP, error) {
	if resolveHostIPv4 != nil {
		return resolveHostIPv4(ctx, host)
	}
	addrs, err := net.DefaultResolver.LookupIPAddr(ctx, host)
	if err != nil {
		return nil, err
	}
	var out []net.IP
	for _, a := range addrs {
		if ip := a.IP.To4(); ip != nil {
			out = append(out, ip)
		}
	}
	return out, nil
}

// SetRequestLog 安装请求记录器（nil 表示不记录）。
//
// 记录器只在启用时读取正文，关闭时 RoundTrip 直通，正常查询不受影响。
func (h *HTTPDoer) SetRequestLog(l *RequestLog) {
	h.mu.Lock()
	defer h.mu.Unlock()
	h.reqLog = l
	if h.base != nil {
		h.client.Transport = l.Wrap(h.base)
	}
	// noRedir 是从 client 复制出来的：旧副本仍指向旧 Transport，必须重建。
	h.noRedir = nil
}

// Do 满足 core.HTTPDoer。
func (h *HTTPDoer) Do(req *http.Request) (*http.Response, error) {
	return h.client.Do(req)
}

// noRedirectClient 用于需要逐跳读取 Set-Cookie 的场景（CAS 跨主机登录链）。
// 懒初始化，避免每个进程都多带一份连接池。
func (h *HTTPDoer) noRedirect() *http.Client {
	h.mu.Lock()
	defer h.mu.Unlock()
	if h.noRedir == nil {
		c := *h.client
		c.CheckRedirect = func(*http.Request, []*http.Request) error {
			return http.ErrUseLastResponse
		}
		h.noRedir = &c
	}
	return h.noRedir
}

// DoNoRedirect 满足 core.NoRedirectDoer：发一次请求，不跟随重定向。
func (h *HTTPDoer) DoNoRedirect(req *http.Request) (*http.Response, error) {
	return h.noRedirect().Do(req)
}

// CloseIdleConnections 供长驻进程（Windows / Android）在空闲或重建会话时释放连接；
// CLI 秒级退出无需调用。
func (h *HTTPDoer) CloseIdleConnections() {
	if h == nil {
		return
	}
	h.mu.Lock()
	base, client := h.base, h.client
	h.mu.Unlock()
	if base != nil {
		base.CloseIdleConnections()
		return
	}
	if client != nil {
		client.CloseIdleConnections()
	}
}
