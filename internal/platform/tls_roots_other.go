//go:build !android

package platform

import "crypto/x509"

// defaultSystemRoots 在非 Android 平台返回 nil，让 x509.Certificate.Verify
// 直接走平台原生校验（Windows CryptoAPI / macOS Security.framework / Linux 系统根池）。
func defaultSystemRoots() *x509.CertPool {
	return nil
}
