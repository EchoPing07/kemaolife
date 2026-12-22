package platform

import (
	"context"
	"crypto/ecdsa"
	"crypto/elliptic"
	"crypto/rand"
	"crypto/tls"
	"crypto/x509"
	"crypto/x509/pkix"
	"encoding/pem"
	"errors"
	"fmt"
	"io"
	"math/big"
	"net"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"sync/atomic"
	"testing"
	"time"
)

type testPKI struct {
	rootCert *x509.Certificate
	rootKey  *ecdsa.PrivateKey
	rootPool *x509.CertPool

	interCert *x509.Certificate
	interKey  *ecdsa.PrivateKey
}

func newTestPKI(t *testing.T, now time.Time) *testPKI {
	t.Helper()
	rootKey, err := ecdsa.GenerateKey(elliptic.P256(), rand.Reader)
	if err != nil {
		t.Fatalf("GenerateKey root: %v", err)
	}
	rootTmpl := &x509.Certificate{
		SerialNumber:          big.NewInt(1),
		Subject:               pkix.Name{CommonName: "Test Root CA"},
		NotBefore:             now.Add(-time.Hour),
		NotAfter:              now.Add(24 * time.Hour),
		KeyUsage:              x509.KeyUsageCertSign | x509.KeyUsageCRLSign,
		BasicConstraintsValid: true,
		IsCA:                  true,
	}
	rootDER, err := x509.CreateCertificate(rand.Reader, rootTmpl, rootTmpl, &rootKey.PublicKey, rootKey)
	if err != nil {
		t.Fatalf("CreateCertificate root: %v", err)
	}
	rootCert, err := x509.ParseCertificate(rootDER)
	if err != nil {
		t.Fatalf("ParseCertificate root: %v", err)
	}

	interKey, err := ecdsa.GenerateKey(elliptic.P256(), rand.Reader)
	if err != nil {
		t.Fatalf("GenerateKey inter: %v", err)
	}
	interTmpl := &x509.Certificate{
		SerialNumber:          big.NewInt(2),
		Subject:               pkix.Name{CommonName: "Test Intermediate CA"},
		NotBefore:             now.Add(-time.Hour),
		NotAfter:              now.Add(24 * time.Hour),
		KeyUsage:              x509.KeyUsageCertSign | x509.KeyUsageCRLSign,
		BasicConstraintsValid: true,
		IsCA:                  true,
	}
	interDER, err := x509.CreateCertificate(rand.Reader, interTmpl, rootCert, &interKey.PublicKey, rootKey)
	if err != nil {
		t.Fatalf("CreateCertificate inter: %v", err)
	}
	interCert, err := x509.ParseCertificate(interDER)
	if err != nil {
		t.Fatalf("ParseCertificate inter: %v", err)
	}

	rootPool := x509.NewCertPool()
	rootPool.AddCert(rootCert)
	return &testPKI{
		rootCert:  rootCert,
		rootKey:   rootKey,
		rootPool:  rootPool,
		interCert: interCert,
		interKey:  interKey,
	}
}

func (p *testPKI) issueLeaf(t *testing.T, dnsNames []string, notBefore, notAfter time.Time, aiaURLs []string) (*x509.Certificate, *ecdsa.PrivateKey) {
	t.Helper()
	leafKey, err := ecdsa.GenerateKey(elliptic.P256(), rand.Reader)
	if err != nil {
		t.Fatalf("GenerateKey leaf: %v", err)
	}
	leafTmpl := &x509.Certificate{
		SerialNumber:          big.NewInt(3),
		Subject:               pkix.Name{CommonName: dnsNames[0]},
		DNSNames:              dnsNames,
		NotBefore:             notBefore,
		NotAfter:              notAfter,
		KeyUsage:              x509.KeyUsageDigitalSignature,
		ExtKeyUsage:           []x509.ExtKeyUsage{x509.ExtKeyUsageServerAuth},
		IssuingCertificateURL: aiaURLs,
	}
	leafDER, err := x509.CreateCertificate(rand.Reader, leafTmpl, p.interCert, &leafKey.PublicKey, p.interKey)
	if err != nil {
		t.Fatalf("CreateCertificate leaf: %v", err)
	}
	leafCert, err := x509.ParseCertificate(leafDER)
	if err != nil {
		t.Fatalf("ParseCertificate leaf: %v", err)
	}
	return leafCert, leafKey
}

func TestDefaultBundledIntermediatesLoaded(t *testing.T) {
	certs := defaultBundledIntermediates()
	if len(certs) == 0 {
		t.Fatal("defaultBundledIntermediates 不应为空")
	}
	found := false
	for _, c := range certs {
		if strings.Contains(c.Subject.CommonName, "GeoTrust G2 TLS CN RSA4096 SHA256 2022 CA1") && c.IsCA {
			found = true
		}
	}
	if !found {
		t.Fatalf("内置中间证书缺少 GeoTrust G2 TLS CN RSA4096 SHA256 2022 CA1, got %v", certs[0].Subject)
	}
}

func TestAIACertVerifierThreeTiersAndSecurity(t *testing.T) {
	now := time.Date(2026, 12, 22, 12, 0, 0, 0, time.UTC)
	pki := newTestPKI(t, now)
	untrustedPKI := newTestPKI(t, now)

	t.Run("tier1_full_chain_passes_without_aia", func(t *testing.T) {
		var fetchCount atomic.Int32
		leaf, _ := pki.issueLeaf(t, []string{"*.gdkm.edu.cn"}, now.Add(-time.Hour), now.Add(time.Hour), []string{"http://ca.example/inter.crt"})
		v := &aiaCertVerifier{
			roots:        pki.rootPool,
			allowAIAHost: isGdkmDomain,
			fetchURL: func(ctx context.Context, rawURL string) ([]byte, error) {
				fetchCount.Add(1)
				return pki.interCert.Raw, nil
			},
			now:   func() time.Time { return now },
			cache: make(map[string][]*x509.Certificate),
		}
		err := v.VerifyConnection(tls.ConnectionState{
			ServerName:       "webvpn.gdkm.edu.cn",
			PeerCertificates: []*x509.Certificate{leaf, pki.interCert},
		})
		if err != nil {
			t.Fatalf("完整链应直接通过: %v", err)
		}
		if fetchCount.Load() != 0 {
			t.Errorf("完整链不应触发 AIA 拉取, got %d", fetchCount.Load())
		}
	})

	t.Run("tier2_bundled_intermediate_passes_without_aia", func(t *testing.T) {
		var fetchCount atomic.Int32
		leaf, _ := pki.issueLeaf(t, []string{"*.gdkm.edu.cn"}, now.Add(-time.Hour), now.Add(time.Hour), []string{"http://ca.example/inter.crt"})
		v := &aiaCertVerifier{
			roots:                pki.rootPool,
			bundledIntermediates: []*x509.Certificate{pki.interCert},
			allowAIAHost:         isGdkmDomain,
			fetchURL: func(ctx context.Context, rawURL string) ([]byte, error) {
				fetchCount.Add(1)
				return nil, errors.New("should not be called")
			},
			now:   func() time.Time { return now },
			cache: make(map[string][]*x509.Certificate),
		}
		// 服务端漏发中间证书，仅下发叶子证书。
		err := v.VerifyConnection(tls.ConnectionState{
			ServerName:       "webvpn.gdkm.edu.cn",
			PeerCertificates: []*x509.Certificate{leaf},
		})
		if err != nil {
			t.Fatalf("内置中间证书应直接补链通过: %v", err)
		}
		if fetchCount.Load() != 0 {
			t.Errorf("命中内置中间证书时不应发网络请求, got %d", fetchCount.Load())
		}
	})

	t.Run("tier3_online_aia_fetches_der_and_caches", func(t *testing.T) {
		var fetchCount atomic.Int32
		aiaSrv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			fetchCount.Add(1)
			if r.URL.Path == "/inter.pem" {
				_ = pem.Encode(w, &pem.Block{Type: "CERTIFICATE", Bytes: pki.interCert.Raw})
				return
			}
			_, _ = w.Write(pki.interCert.Raw)
		}))
		defer aiaSrv.Close()

		leaf, _ := pki.issueLeaf(t, []string{"*.gdkm.edu.cn"}, now.Add(-time.Hour), now.Add(time.Hour), []string{aiaSrv.URL + "/inter.crt"})
		v := &aiaCertVerifier{
			roots:        pki.rootPool,
			allowAIAHost: isGdkmDomain,
			fetchURL: func(ctx context.Context, rawURL string) ([]byte, error) {
				resp, err := aiaSrv.Client().Get(rawURL)
				if err != nil {
					return nil, err
				}
				defer resp.Body.Close()
				return io.ReadAll(resp.Body)
			},
			now:   func() time.Time { return now },
			cache: make(map[string][]*x509.Certificate),
		}

		// 第一次触发 AIA 拉取。
		if err := v.VerifyConnection(tls.ConnectionState{
			ServerName:       "webvpn.gdkm.edu.cn",
			PeerCertificates: []*x509.Certificate{leaf},
		}); err != nil {
			t.Fatalf("首次在线 AIA 补链应通过: %v", err)
		}
		if got := fetchCount.Load(); got != 1 {
			t.Fatalf("首次 AIA 拉取次数 = %d, want 1", got)
		}

		// 第二次命中内存缓存，不再请求 AIA 服务端。
		if err := v.VerifyConnection(tls.ConnectionState{
			ServerName:       "webvpn.gdkm.edu.cn",
			PeerCertificates: []*x509.Certificate{leaf},
		}); err != nil {
			t.Fatalf("二次校验应命中缓存通过: %v", err)
		}
		if got := fetchCount.Load(); got != 1 {
			t.Fatalf("二次校验不应重复拉取 AIA, got %d", got)
		}

		// PEM 格式同样可解析。
		leafPEM, _ := pki.issueLeaf(t, []string{"*.gdkm.edu.cn"}, now.Add(-time.Hour), now.Add(time.Hour), []string{aiaSrv.URL + "/inter.pem"})
		vPEM := &aiaCertVerifier{
			roots:        pki.rootPool,
			allowAIAHost: isGdkmDomain,
			fetchURL:     v.fetchURL,
			now:          func() time.Time { return now },
			cache:        make(map[string][]*x509.Certificate),
		}
		if err := vPEM.VerifyConnection(tls.ConnectionState{
			ServerName:       "webvpn.gdkm.edu.cn",
			PeerCertificates: []*x509.Certificate{leafPEM},
		}); err != nil {
			t.Fatalf("PEM 格式 AIA 中间证书应通过: %v", err)
		}
	})

	t.Run("reject_untrusted_root_even_with_aia", func(t *testing.T) {
		leaf, _ := untrustedPKI.issueLeaf(t, []string{"*.gdkm.edu.cn"}, now.Add(-time.Hour), now.Add(time.Hour), []string{"http://ca.example/fake.crt"})
		v := &aiaCertVerifier{
			roots:                pki.rootPool, // 信任 pki.root，不信任 untrustedPKI.root
			bundledIntermediates: []*x509.Certificate{untrustedPKI.interCert},
			allowAIAHost:         isGdkmDomain,
			fetchURL: func(ctx context.Context, rawURL string) ([]byte, error) {
				return untrustedPKI.interCert.Raw, nil
			},
			now:   func() time.Time { return now },
			cache: make(map[string][]*x509.Certificate),
		}
		err := v.VerifyConnection(tls.ConnectionState{
			ServerName:       "webvpn.gdkm.edu.cn",
			PeerCertificates: []*x509.Certificate{leaf},
		})
		if err == nil {
			t.Fatal("非受信 Root 签发的证书必须被拒绝")
		}
		var unknownAuth x509.UnknownAuthorityError
		if !errors.As(err, &unknownAuth) {
			t.Errorf("期望 UnknownAuthorityError, got %T: %v", err, err)
		}
	})

	t.Run("reject_hostname_mismatch_without_aia", func(t *testing.T) {
		var fetchCount atomic.Int32
		leaf, _ := pki.issueLeaf(t, []string{"*.other.edu.cn"}, now.Add(-time.Hour), now.Add(time.Hour), []string{"http://ca.example/inter.crt"})
		v := &aiaCertVerifier{
			roots:        pki.rootPool,
			allowAIAHost: isGdkmDomain,
			fetchURL: func(ctx context.Context, rawURL string) ([]byte, error) {
				fetchCount.Add(1)
				return pki.interCert.Raw, nil
			},
			now:   func() time.Time { return now },
			cache: make(map[string][]*x509.Certificate),
		}
		err := v.VerifyConnection(tls.ConnectionState{
			ServerName:       "webvpn.gdkm.edu.cn",
			PeerCertificates: []*x509.Certificate{leaf},
		})
		if err == nil {
			t.Fatal("域名不匹配的证书必须被拒绝")
		}
		var hostErr x509.HostnameError
		if !errors.As(err, &hostErr) {
			t.Errorf("期望 HostnameError, got %T: %v", err, err)
		}
		if fetchCount.Load() != 0 {
			t.Errorf("域名不匹配不应触发 AIA 拉取, got %d", fetchCount.Load())
		}
	})

	t.Run("reject_expired_leaf_without_aia", func(t *testing.T) {
		var fetchCount atomic.Int32
		leaf, _ := pki.issueLeaf(t, []string{"*.gdkm.edu.cn"}, now.Add(-48*time.Hour), now.Add(-time.Hour), []string{"http://ca.example/inter.crt"})
		v := &aiaCertVerifier{
			roots:        pki.rootPool,
			allowAIAHost: isGdkmDomain,
			fetchURL: func(ctx context.Context, rawURL string) ([]byte, error) {
				fetchCount.Add(1)
				return pki.interCert.Raw, nil
			},
			now:   func() time.Time { return now },
			cache: make(map[string][]*x509.Certificate),
		}
		err := v.VerifyConnection(tls.ConnectionState{
			ServerName:       "webvpn.gdkm.edu.cn",
			PeerCertificates: []*x509.Certificate{leaf},
		})
		if err == nil {
			t.Fatal("过期证书必须被拒绝")
		}
		var certInvalid x509.CertificateInvalidError
		if !errors.As(err, &certInvalid) {
			t.Errorf("期望 CertificateInvalidError, got %T: %v", err, err)
		}
		if fetchCount.Load() != 0 {
			t.Errorf("过期证书不应触发 AIA 拉取, got %d", fetchCount.Load())
		}
	})

	t.Run("reject_non_allowlisted_host_for_online_aia", func(t *testing.T) {
		var fetchCount atomic.Int32
		leaf, _ := pki.issueLeaf(t, []string{"example.com"}, now.Add(-time.Hour), now.Add(time.Hour), []string{"http://ca.example/inter.crt"})
		v := &aiaCertVerifier{
			roots:        pki.rootPool,
			allowAIAHost: isGdkmDomain,
			fetchURL: func(ctx context.Context, rawURL string) ([]byte, error) {
				fetchCount.Add(1)
				return pki.interCert.Raw, nil
			},
			now:   func() time.Time { return now },
			cache: make(map[string][]*x509.Certificate),
		}
		err := v.VerifyConnection(tls.ConnectionState{
			ServerName:       "example.com",
			PeerCertificates: []*x509.Certificate{leaf},
		})
		if err == nil {
			t.Fatal("非白名单主机不应触发在线 AIA 补链")
		}
		if fetchCount.Load() != 0 {
			t.Errorf("非白名单主机不应调用 fetchURL, got %d", fetchCount.Load())
		}
	})

	t.Run("reject_empty_server_name", func(t *testing.T) {
		leaf, _ := pki.issueLeaf(t, []string{"*.gdkm.edu.cn"}, now.Add(-time.Hour), now.Add(time.Hour), nil)
		v := &aiaCertVerifier{roots: pki.rootPool}
		if err := v.VerifyConnection(tls.ConnectionState{
			ServerName:       "",
			PeerCertificates: []*x509.Certificate{leaf, pki.interCert},
		}); err == nil {
			t.Fatal("缺少 ServerName 时必须拒绝，防止跳过主机名校验")
		}
	})
}

func TestNewDualStackHTTPDoerEndToEndMissingIntermediate(t *testing.T) {
	now := time.Now()
	pki := newTestPKI(t, now)

	aiaSrv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		_, _ = w.Write(pki.interCert.Raw)
	}))
	defer aiaSrv.Close()

	leaf, leafKey := pki.issueLeaf(t, []string{"*.gdkm.edu.cn"}, now.Add(-time.Hour), now.Add(time.Hour), []string{aiaSrv.URL + "/inter.crt"})

	// 服务端只发送叶子证书，复现 webvpn.gdkm.edu.cn:443 漏发中间证书的行为。
	tlsSrv := httptest.NewUnstartedServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		fmt.Fprint(w, "ok-from-webvpn")
	}))
	tlsSrv.TLS = &tls.Config{
		Certificates: []tls.Certificate{{
			Certificate: [][]byte{leaf.Raw},
			PrivateKey:  leafKey,
		}},
	}
	tlsSrv.StartTLS()
	defer tlsSrv.Close()

	verifier := &aiaCertVerifier{
		roots:        pki.rootPool,
		allowAIAHost: isGdkmDomain,
		fetchURL: func(ctx context.Context, rawURL string) ([]byte, error) {
			resp, err := aiaSrv.Client().Get(rawURL)
			if err != nil {
				return nil, err
			}
			defer resp.Body.Close()
			return io.ReadAll(resp.Body)
		},
		cache: make(map[string][]*x509.Certificate),
	}

	doer := newDualStackHTTPDoerWithVerifier(5*time.Second, verifier)
	defer doer.CloseIdleConnections()

	// 把 webvpn.gdkm.edu.cn:443 重定向到本地 httptest TLS 监听地址，保持 SNI 为真实域名。
	dialer := &net.Dialer{Timeout: 5 * time.Second}
	doer.base.DialContext = func(ctx context.Context, network, _ string) (net.Conn, error) {
		return dialer.DialContext(ctx, network, tlsSrv.Listener.Addr().String())
	}

	req, err := http.NewRequest(http.MethodGet, "https://webvpn.gdkm.edu.cn/cas_server/login", nil)
	if err != nil {
		t.Fatal(err)
	}
	resp, err := doer.DoNoRedirect(req)
	if err != nil {
		t.Fatalf("缺中间证书的 webvpn 端到端握手应通过补链成功: %v", err)
	}
	body, err := io.ReadAll(resp.Body)
	resp.Body.Close()
	if err != nil {
		t.Fatalf("ReadAll: %v", err)
	}
	if string(body) != "ok-from-webvpn" {
		t.Errorf("body = %q, want ok-from-webvpn", string(body))
	}
}

func TestIsPublicUnicastIP(t *testing.T) {
	cases := []struct {
		ip   string
		want bool
	}{
		{"127.0.0.1", false},
		{"10.0.128.3", false},
		{"172.16.0.1", false},
		{"192.168.1.1", false},
		{"169.254.169.254", false},
		{"0.0.0.0", false},
		{"::1", false},
		{"fe80::1", false},
		{"fc00::1", false},
		{"224.0.0.1", false},
		{"8.8.8.8", true},
		{"183.63.189.238", true},
		{"240e:6b0:700::30", true},
	}
	for _, tc := range cases {
		ip := net.ParseIP(tc.ip)
		if got := isPublicUnicastIP(ip); got != tc.want {
			t.Errorf("isPublicUnicastIP(%q) = %v, want %v", tc.ip, got, tc.want)
		}
	}
}

func TestLoadSystemRootsWithExtraDir(t *testing.T) {
	if pool := loadSystemRootsWithExtraDir(filepath.Join(t.TempDir(), "non-existent")); pool != nil {
		t.Fatal("不存在的目录应返回 nil")
	}

	now := time.Now()
	pki := newTestPKI(t, now)
	dir := t.TempDir()

	// 模拟 Android cacerts 文件：带 OpenSSL 文本前缀的 PEM + 一个非法噪声文件。
	pemBytes := pem.EncodeToMemory(&pem.Block{Type: "CERTIFICATE", Bytes: pki.rootCert.Raw})
	content := append([]byte("Certificate:\n    Data:\n        Subject: CN=Test Root CA\n"), pemBytes...)
	if err := os.WriteFile(filepath.Join(dir, "12345678.0"), content, 0o600); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(filepath.Join(dir, "garbage.0"), []byte("not-a-cert"), 0o600); err != nil {
		t.Fatal(err)
	}

	pool := loadSystemRootsWithExtraDir(dir)
	if pool == nil {
		t.Fatal("存在合法根证书的目录应返回合并后的 CertPool")
	}

	leaf, _ := pki.issueLeaf(t, []string{"apex-test.gdkm.edu.cn"}, now.Add(-time.Hour), now.Add(time.Hour), nil)
	if _, err := leaf.Verify(x509.VerifyOptions{
		DNSName:       "apex-test.gdkm.edu.cn",
		Roots:         pool,
		Intermediates: newCertPoolFrom([]*x509.Certificate{pki.interCert}),
		CurrentTime:   now,
	}); err != nil {
		t.Fatalf("合并后的根池应能校验新加入的 Root CA: %v", err)
	}
}
