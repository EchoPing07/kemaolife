//go:build darwin && !ios

package platform

// defaultPortalUserAgent 是 macOS 桌面端 POST Portal 时使用的 UA。
//
// 实测缺 UA 会被拦（api-docs/003 §2 ②），所以沿用与桌面 Safari 一致的形态。
// 版本号固定，不带机型 / 芯片 / 系统小版本，避免把设备指纹写进仓库（P1）。
const defaultPortalUserAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15"
