//go:build darwin

package ui

import (
	_ "embed"
)

//go:embed assets/icon.png
var iconPNG []byte

// IconPNG 返回内嵌应用图标，供窗口、菜单栏与打包脚本使用。
func IconPNG() []byte { return iconPNG }

// AppIcon 在 darwin 上没有 Win32 HICON；窗口图标由 MyGo 直接吃 PNG。
func AppIcon() (uintptr, error) { return 0, nil }
