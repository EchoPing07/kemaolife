//go:build android

package platform

import (
	"crypto/x509"
	"sync"
)

const androidApexCACertsDir = "/apex/com.android.conscrypt/cacerts"

var (
	androidRootsOnce sync.Once
	androidRootsPool *x509.CertPool
)

// defaultSystemRoots 在 Android 上合并 Go 默认系统根证书池与 Android 14+ APEX Conscrypt 根证书目录。
//
// Go 的 crypto/x509 在 Android 上仅扫描 /system/etc/security/cacerts 与 /data/misc/keychain/certs-added；
// 若学校后续续签改用仅存在于 APEX 更新包中的新根 CA，合并该目录可避免缺少根证书。
// 目录不存在或无新增证书时返回 nil，回落到 Go 默认行为。
func defaultSystemRoots() *x509.CertPool {
	androidRootsOnce.Do(func() {
		androidRootsPool = loadSystemRootsWithExtraDir(androidApexCACertsDir)
	})
	return androidRootsPool
}
