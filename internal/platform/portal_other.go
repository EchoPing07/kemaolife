//go:build !windows && !android && !ios && !darwin && !linux

package platform

// defaultPortalUserAgent 只用于「能编译」：非 Windows/Android/macOS/Linux 桌面的 CLI 平台
// 不实现校园网认证（docs/cli.md），真正被调用的是 campusnet_stub.go 里返回 2001 的桩。
// darwin 桌面 UA 见 portal_darwin.go；linux 桌面 UA 见 portal_linux.go；CLI 仍不装配 PortalNetwork。

// 保留一个默认值是为了让 portal.go 在所有平台都能通过 go vet ./...。
const defaultPortalUserAgent = "Mozilla/5.0"
