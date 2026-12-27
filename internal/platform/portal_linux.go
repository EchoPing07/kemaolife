//go:build linux && !android

package platform

// defaultPortalUserAgent 是 Linux 桌面端 POST Portal 时使用的 UA。
//
// 实测缺 UA 会被拦（api-docs/003 §2 ②），所以沿用与桌面浏览器一致的形态。
// 版本号固定，不带发行版 / 内核 / 机型，避免把设备指纹写进仓库（P1）。
const defaultPortalUserAgent = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
