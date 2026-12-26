//go:build windows

package ui

import myui "github.com/egoist/mygo/ui"

func desktopUsesCustomWindowControls() bool { return true }

func sidebarHeaderLeftPad(c *myui.Context, padX float32) float32 {
	_ = c
	return padX
}

func sidebarShowsBrand(compact bool, c *myui.Context) bool {
	_ = compact
	_ = c
	return true
}

func aboutPlatformSubtitle() string {
	return "课表查询 · 宿舍电费 · 校园网认证 · 原生 Windows 桌面端"
}

func aboutCredentialNote() string {
	return "非学校官方产品 · 仅查询本人数据 · 凭据经 Windows DPAPI 本地加密"
}

func aboutPrivacyNote() string {
	return "仅查询本人数据，不上传凭据或课表快照；本机配置与快照均通过 Windows DPAPI 加密"
}

func settingsThemeDescription() string {
	return "选择跟随 Windows 系统外观，或固定使用浅色 / 深色主题"
}

func settingsAutoStartDescription() string {
	return "仅驻留系统托盘，不保活、不注册守护服务"
}
