//go:build darwin && !ios

package platform

import (
	"fmt"

	"github.com/egoist/mygo"
)

// AutoStartSupported 说明本平台是否支持登录项自启。
func AutoStartSupported() bool { return true }

// SetAutoStart 打开 / 关闭登录项。需要已打包的 .app；登录后只恢复常驻进程。
func SetAutoStart(enable bool) error {
	if err := mygo.App.SetOpenAtLogin(enable); err != nil {
		return fmt.Errorf("写入登录项失败: %w", err)
	}
	return nil
}

// AutoStartEnabled 读回登录项状态。
func AutoStartEnabled() bool {
	return mygo.App.OpenAtLogin()
}
