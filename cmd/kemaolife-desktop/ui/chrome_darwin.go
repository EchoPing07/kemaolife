//go:build darwin

package ui

import myui "github.com/egoist/mygo/ui"

func desktopUsesCustomWindowControls() bool { return false }

func sidebarHeaderLeftPad(c *myui.Context, padX float32) float32 {
	if left := c.TitleBar().Left; left > padX {
		return left
	}
	return padX
}

func sidebarShowsBrand(compact bool, c *myui.Context) bool {
	// 折叠侧栏宽度留给交通灯，品牌改由顶栏面包屑补齐。
	return !(compact && c.TitleBar().Left > 0)
}

func aboutPlatformSubtitle() string {
	return "课表查询 · 宿舍电费 · 校园网认证 · 原生 macOS 桌面端"
}

func aboutCredentialNote() string {
	return "非学校官方产品 · 仅查询本人数据 · 凭据保存在本机私有目录，0600 权限"
}

func aboutPrivacyNote() string {
	return "仅查询本人数据，不上传凭据或课表快照；本机配置与快照保存在 ~/Library/Application Support/Kemaolife/，文件权限 0600"
}

func settingsThemeDescription() string {
	return "选择跟随 macOS 系统外观，或固定使用浅色 / 深色主题"
}

func settingsAutoStartDescription() string {
	return "仅驻留菜单栏，不保活、不注册守护服务"
}
