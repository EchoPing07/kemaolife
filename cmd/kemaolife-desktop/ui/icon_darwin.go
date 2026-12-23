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
