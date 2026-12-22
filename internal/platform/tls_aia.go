package platform

import (
	"context"
	"crypto/tls"
	"crypto/x509"
	"encoding/pem"
	"errors"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/url"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"time"
)

const (
	aiaFetchTimeout    = 5 * time.Second
	aiaMaxDepth        = 2
	aiaMaxCertBytes    = 64 << 10 // 64 KiB，单张 X.509 中间证书远小于此上限
	aiaMaxRedirects    = 3
	aiaMaxCacheEntries = 32
)

// geoTrustG2TLSCNRSA4096SHA2562022CA1PEM 是公开 CA 中间证书
// （CN=GeoTrust G2 TLS CN RSA4096 SHA256 2022 CA1, O="DigiCert, Inc.", C=US，
// Issuer=DigiCert Global Root G2，NotAfter=2032-12-15）。
//
// webvpn.gdkm.edu.cn:443 服务端配置漏发该中间证书，Go crypto/x509（Android / Linux）
// 不做 AIA 自动补链会导致校验失败。该证书仅作为 Intermediates 参与建链，绝不加入 Roots，
// 最终仍须链到系统受信任的 Root CA（api-docs/010-electricity-qydkcz §6）。
const geoTrustG2TLSCNRSA4096SHA2562022CA1PEM = `-----BEGIN CERTIFICATE-----
MIIFxjCCBK6gAwIBAgIQDwa7CTBhSCZ/yhtxwduAfTANBgkqhkiG9w0BAQsFADBhMQswCQYDVQQG
EwJVUzEVMBMGA1UEChMMRGlnaUNlcnQgSW5jMRkwFwYDVQQLExB3d3cuZGlnaWNlcnQuY29tMSAw
HgYDVQQDExdEaWdpQ2VydCBHbG9iYWwgUm9vdCBHMjAeFw0yMjEyMTUwMDAwMDBaFw0zMjEyMTQy
MzU5NTlaMFsxCzAJBgNVBAYTAlVTMRcwFQYDVQQKEw5EaWdpQ2VydCwgSW5jLjEzMDEGA1UEAxMq
R2VvVHJ1c3QgRzIgVExTIENOIFJTQTQwOTYgU0hBMjU2IDIwMjIgQ0ExMIICIjANBgkqhkiG9w0B
AQEFAAOCAg8AMIICCgKCAgEAn1dxOo4OzYa4O1EJd0nhFI5QB/kXAJTHRI6C1J2Gz86BGe9+DD8R
4vexG7/QnUvV+5887o+G4enlkDwJV1Pehq4i0n+X6VKIPg5cThCx6/o03bUkLWld7slhi3Hli/Ma
osZZuytdU1uCzQlGpaLB2TiTZbDImiVaykdfwl8V6AXP0Ab4wIcvPggl4qlwyPsBY6NODbP884Bm
L1ntdXfzecGst30FnAtm4w+PTo0I1T3FITYXaNuIJnKonD1xXaN4Ar/rvcpKpntxVyZQ2T1Lb7vl
fYISqNF+1ugpTzKnI1z7xV7tSqXd2vs6Csy6yFN+QLWwMnGWuQkvrO1m+F7V85S9ECpbqn9qNtKl
8gIQ7JeZBmBdLroW+4j1PDzBWmSWKB+gvRubVSTuoDR3VCtlI4G/Uh+ObF4UStbhKjr1SNCWJcrB
1oF+wWBl8Bvozm4xflyyGDY47KCP/Fn9X5GHDNLQA9R0zqDKRumipp1UXswFuzH0I+gOuqSdZSsY
ID9XSVq6adcJ3rIMAcTuODcrPrJssOFKGFUbmY/VxbxMgYHI/07Zfdxoa+q0osWpofbMhLPZz9Uu
JFBCLsjgSckkSU02/4itmLm9e3lt6E/4q9McMCaS8+qrLWKG9wQtviC8zGynEXpxjEQE8WyrfeYK
yXwZFCPB4rpTw1joJmGFeLUCAwEAAaOCAX4wggF6MBIGA1UdEwEB/wQIMAYBAf8CAQAwHQYDVR0O
BBYEFEFOjmmd9G4l7HgUHH7XzR2Zz/lrMB8GA1UdIwQYMBaAFE4iVCAYlebjbuYP+vq5Eu0GF485
MA4GA1UdDwEB/wQEAwIBhjAdBgNVHSUEFjAUBggrBgEFBQcDAQYIKwYBBQUHAwIwdAYIKwYBBQUH
AQEEaDBmMCMGCCsGAQUFBzABhhdodHRwOi8vb2NzcC5kaWdpY2VydC5jbjA/BggrBgEFBQcwAoYz
aHR0cDovL2NhY2VydHMuZGlnaWNlcnQuY24vRGlnaUNlcnRHbG9iYWxSb290RzIuY3J0MEAGA1Ud
HwQ5MDcwNaAzoDGGL2h0dHA6Ly9jcmwuZGlnaWNlcnQuY24vRGlnaUNlcnRHbG9iYWxSb290RzIu
Y3JsMD0GA1UdIAQ2MDQwCwYJYIZIAYb9bAIBMAcGBWeBDAEBMAgGBmeBDAECATAIBgZngQwBAgIw
CAYGZ4EMAQIDMA0GCSqGSIb3DQEBCwUAA4IBAQAkpDVI+nCKnAEEpDfldytHXUYOr2ysaGeboE3d
1KAN4Gt+eioRvgNdmDKbVFCYY0C6ErIXIvSGXafsprU2dclka/kmH+9U4q3v5Acx6KwcnEuYLN0Q
OtrlQ9s3Z4IbIzdYUv8IauXC27a3x99x2WMVxNu1KGJy0r1Z+Xya1adf9/e1LFj1CGdq9HfQ/HFW
P2khzxQZ4u62sOHuZdPgtNidFOhQLC+25cNsPgqsaCrGLbSjzni7VN7NhAbTsLhA1oz41vHHB+q4
ZzNlC01elmPBOtupe2HM/lqMA/J/nTxc718THdxpszFllAET1/lFEolnqihpUFPaPjRwU7yZIseS
-----END CERTIFICATE-----`

var (
	bundledIntermediatesOnce sync.Once
	bundledIntermediatesList []*x509.Certificate
)

func defaultBundledIntermediates() []*x509.Certificate {
	bundledIntermediatesOnce.Do(func() {
		certs := parseCertsDEROrPEM([]byte(geoTrustG2TLSCNRSA4096SHA2562022CA1PEM))
		for _, c := range certs {
			if c.IsCA {
				bundledIntermediatesList = append(bundledIntermediatesList, c)
			}
		}
	})
	return bundledIntermediatesList
}

// aiaCertVerifier 实现两级中间证书补链校验：
//  1. 直接使用服务端下发链执行标准 x509.Verify（正常主机 0 额外开销）；
//  2. 仅当报 UnknownAuthorityError 时，补充内置中间证书 + 进程内已缓存的中间证书到 Intermediates 重验；
//  3. 仍报 UnknownAuthorityError 时，对白名单域名按 AIA IssuingCertificateURL 拉取中间证书并缓存后重验。
//
// 所有补齐证书仅进入 Intermediates，绝不加入 Roots；域名、有效期与根锚定均保持完整校验。
type aiaCertVerifier struct {
	roots                *x509.CertPool
	bundledIntermediates []*x509.Certificate
	allowAIAHost         func(host string) bool
	fetchURL             func(ctx context.Context, rawURL string) ([]byte, error)
	now                  func() time.Time

	mu    sync.Mutex
	cache map[string][]*x509.Certificate
}

func newDefaultAIACertVerifier() *aiaCertVerifier {
	return &aiaCertVerifier{
		bundledIntermediates: defaultBundledIntermediates(),
		allowAIAHost:         isGdkmDomain,
		fetchURL:             defaultFetchAIAURL,
		cache:                make(map[string][]*x509.Certificate),
	}
}

// VerifyConnection 供 tls.Config.VerifyConnection 使用。
func (v *aiaCertVerifier) VerifyConnection(cs tls.ConnectionState) error {
	if len(cs.PeerCertificates) == 0 {
		return errors.New("tls: server sent no certificates")
	}
	serverName := strings.TrimSpace(cs.ServerName)
	if serverName == "" {
		return errors.New("tls: missing server name for certificate verification")
	}

	leaf := cs.PeerCertificates[0]
	roots := v.roots
	if roots == nil {
		roots = defaultSystemRoots()
	}

	opts := x509.VerifyOptions{
		DNSName:       serverName,
		Roots:         roots,
		Intermediates: newCertPoolFrom(cs.PeerCertificates[1:]),
	}
	if v.now != nil {
		opts.CurrentTime = v.now()
	}

	// 第 1 层：标准校验。
	_, err := leaf.Verify(opts)
	if err == nil {
		return nil
	}
	var unknownAuth x509.UnknownAuthorityError
	if !errors.As(err, &unknownAuth) {
		return err
	}

	// 第 2 层：内置中间证书 + 进程内 AIA 缓存（仅入 Intermediates）。
	augmented := newCertPoolFrom(cs.PeerCertificates[1:])
	for _, c := range v.bundledIntermediates {
		augmented.AddCert(c)
	}
	for _, c := range v.cachedCerts() {
		augmented.AddCert(c)
	}
	opts.Intermediates = augmented
	if _, err2 := leaf.Verify(opts); err2 == nil {
		return nil
	} else if !errors.As(err2, &unknownAuth) {
		return err2
	}

	// 第 3 层：在线 AIA 补链兜底（仅受控白名单域名，防止 SSRF）。
	if v.fetchURL == nil || (v.allowAIAHost != nil && !v.allowAIAHost(serverName)) {
		return err
	}
	if added := v.fetchAIAChain(leaf, augmented); added == 0 {
		return err
	}
	if _, err3 := leaf.Verify(opts); err3 != nil {
		return err3
	}
	return nil
}

func (v *aiaCertVerifier) cachedCerts() []*x509.Certificate {
	v.mu.Lock()
	defer v.mu.Unlock()
	if len(v.cache) == 0 {
		return nil
	}
	out := make([]*x509.Certificate, 0, len(v.cache))
	for _, list := range v.cache {
		out = append(out, list...)
	}
	return out
}

func (v *aiaCertVerifier) getCached(u string) ([]*x509.Certificate, bool) {
	v.mu.Lock()
	defer v.mu.Unlock()
	certs, ok := v.cache[u]
	return certs, ok
}

func (v *aiaCertVerifier) putCached(u string, certs []*x509.Certificate) {
	if len(certs) == 0 {
		return
	}
	v.mu.Lock()
	defer v.mu.Unlock()
	if v.cache == nil {
		v.cache = make(map[string][]*x509.Certificate)
	}
	if _, exists := v.cache[u]; !exists && len(v.cache) >= aiaMaxCacheEntries {
		return
	}
	v.cache[u] = certs
}

// fetchAIAChain 沿证书的 IssuingCertificateURL 最多追 aiaMaxDepth 层，将合法 CA 证书加入 pool 并缓存。
func (v *aiaCertVerifier) fetchAIAChain(leaf *x509.Certificate, pool *x509.CertPool) int {
	frontier := []*x509.Certificate{leaf}
	seenURL := make(map[string]struct{})
	added := 0

	for depth := 0; depth < aiaMaxDepth && len(frontier) > 0; depth++ {
		var nextFrontier []*x509.Certificate
		for _, cert := range frontier {
			for _, rawURL := range cert.IssuingCertificateURL {
				u := strings.TrimSpace(rawURL)
				if u == "" {
					continue
				}
				if _, seen := seenURL[u]; seen {
					continue
				}
				seenURL[u] = struct{}{}

				parsed, err := url.Parse(u)
				if err != nil || (parsed.Scheme != "http" && parsed.Scheme != "https") || parsed.Hostname() == "" {
					continue
				}

				if cached, ok := v.getCached(u); ok {
					nextFrontier = append(nextFrontier, cached...)
					continue
				}

				ctx, cancel := context.WithTimeout(context.Background(), aiaFetchTimeout)
				raw, err := v.fetchURL(ctx, u)
				cancel()
				if err != nil || len(raw) == 0 {
					continue
				}

				parsedCerts := parseCertsDEROrPEM(raw)
				var caCerts []*x509.Certificate
				for _, c := range parsedCerts {
					if c.IsCA {
						caCerts = append(caCerts, c)
						pool.AddCert(c)
						added++
					}
				}
				if len(caCerts) > 0 {
					v.putCached(u, caCerts)
					nextFrontier = append(nextFrontier, caCerts...)
				}
			}
		}
		frontier = nextFrontier
	}
	return added
}

func newCertPoolFrom(certs []*x509.Certificate) *x509.CertPool {
	pool := x509.NewCertPool()
	for _, c := range certs {
		if c != nil {
			pool.AddCert(c)
		}
	}
	return pool
}

func isGdkmDomain(host string) bool {
	h := strings.ToLower(strings.TrimSuffix(strings.TrimSpace(host), "."))
	return h == "gdkm.edu.cn" || strings.HasSuffix(h, ".gdkm.edu.cn")
}

// parseCertsDEROrPEM 解析 DER 或 PEM（含带文本头的 OpenSSL PEM）编码的 X.509 证书。
func parseCertsDEROrPEM(raw []byte) []*x509.Certificate {
	if len(raw) == 0 {
		return nil
	}
	if cert, err := x509.ParseCertificate(raw); err == nil {
		return []*x509.Certificate{cert}
	}
	var out []*x509.Certificate
	rest := raw
	for len(rest) > 0 {
		var block *pem.Block
		block, rest = pem.Decode(rest)
		if block == nil {
			break
		}
		if block.Type != "CERTIFICATE" {
			continue
		}
		if cert, err := x509.ParseCertificate(block.Bytes); err == nil {
			out = append(out, cert)
		}
	}
	return out
}

// defaultFetchAIAURL 以受限客户端下载 AIA 中间证书：
// 仅允许 http/https、拒绝私网/回环 IP、限制跳转次数与体积，防止 SSRF 与大包滥用。
func defaultFetchAIAURL(ctx context.Context, rawURL string) ([]byte, error) {
	dialer := &net.Dialer{Timeout: aiaFetchTimeout}
	tr := &http.Transport{
		Proxy: nil,
		DialContext: func(ctx context.Context, _, addr string) (net.Conn, error) {
			host, port, err := net.SplitHostPort(addr)
			if err != nil {
				return nil, err
			}
			ips, err := net.DefaultResolver.LookupIPAddr(ctx, host)
			if err != nil {
				return nil, err
			}
			var lastErr error
			for _, ipAddr := range ips {
				if !isPublicUnicastIP(ipAddr.IP) {
					lastErr = fmt.Errorf("aia: blocked non-public address")
					continue
				}
				conn, err := dialer.DialContext(ctx, "tcp", net.JoinHostPort(ipAddr.IP.String(), port))
				if err == nil {
					return conn, nil
				}
				lastErr = err
			}
			if lastErr == nil {
				lastErr = errors.New("aia: no usable address")
			}
			return nil, lastErr
		},
		DisableKeepAlives:     true,
		TLSHandshakeTimeout:   aiaFetchTimeout,
		ResponseHeaderTimeout: aiaFetchTimeout,
	}
	defer tr.CloseIdleConnections()

	client := &http.Client{
		Transport: tr,
		Timeout:   aiaFetchTimeout,
		CheckRedirect: func(req *http.Request, via []*http.Request) error {
			if len(via) >= aiaMaxRedirects {
				return errors.New("aia: too many redirects")
			}
			if req.URL.Scheme != "http" && req.URL.Scheme != "https" {
				return errors.New("aia: unsupported redirect scheme")
			}
			return nil
		},
	}

	req, err := http.NewRequestWithContext(ctx, http.MethodGet, rawURL, nil)
	if err != nil {
		return nil, err
	}
	req.Header.Set("User-Agent", "Mozilla/5.0")

	resp, err := client.Do(req)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		return nil, fmt.Errorf("aia: unexpected status %d", resp.StatusCode)
	}
	raw, err := io.ReadAll(io.LimitReader(resp.Body, aiaMaxCertBytes+1))
	if err != nil {
		return nil, err
	}
	if len(raw) > aiaMaxCertBytes {
		return nil, errors.New("aia: certificate response too large")
	}
	return raw, nil
}

func isPublicUnicastIP(ip net.IP) bool {
	if ip == nil {
		return false
	}
	if ip.IsLoopback() || ip.IsPrivate() || ip.IsLinkLocalUnicast() ||
		ip.IsLinkLocalMulticast() || ip.IsMulticast() || ip.IsUnspecified() {
		return false
	}
	return ip.IsGlobalUnicast()
}

// loadSystemRootsWithExtraDir 将系统根证书池与指定目录中的附加 CA 证书合并。
// 仅在目录下确实读取到合法 CA 证书时返回新池；目录不存在或无新增证书时返回 nil。
func loadSystemRootsWithExtraDir(extraDir string) *x509.CertPool {
	entries, err := os.ReadDir(extraDir)
	if err != nil || len(entries) == 0 {
		return nil
	}
	var extra []*x509.Certificate
	for _, entry := range entries {
		if entry.IsDir() {
			continue
		}
		raw, err := os.ReadFile(filepath.Join(extraDir, entry.Name()))
		if err != nil || len(raw) == 0 {
			continue
		}
		extra = append(extra, parseCertsDEROrPEM(raw)...)
	}
	if len(extra) == 0 {
		return nil
	}
	pool, err := x509.SystemCertPool()
	if err != nil || pool == nil {
		pool = x509.NewCertPool()
	}
	for _, c := range extra {
		pool.AddCert(c)
	}
	return pool
}
