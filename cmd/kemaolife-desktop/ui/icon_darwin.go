//go:build darwin

package ui

import (
	_ "embed"
	"sync"

	myui "github.com/egoist/mygo/ui"
)

//go:embed assets/icon.png
var iconPNG []byte

var (
	titleBarIconOnce sync.Once
	titleBarIconImg  myui.ImageSource
)

func appTitleBarIcon() myui.ImageSource {
	titleBarIconOnce.Do(func() {
		if img, err := myui.DecodeImage(iconPNG); err == nil {
			titleBarIconImg = img
		}
	})
	return titleBarIconImg
}

// IconPNG 返回内嵌应用图标，供窗口、菜单栏与打包脚本使用。
func IconPNG() []byte { return iconPNG }

// AppIcon 在 darwin 上没有 Win32 HICON；窗口图标由 MyGo 直接吃 PNG。
func AppIcon() (uintptr, error) { return 0, nil }
