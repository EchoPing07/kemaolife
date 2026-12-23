//go:build darwin

package platform

import (
	"fmt"
	"os"
	"path/filepath"
)

// DarwinDataDir 返回桌面端数据目录 ~/Library/Application Support/Kemaolife/。
//
// 与 CLI 的 ~/.config/kemaolife 分开：桌面配置含校园网凭据，走独立目录。
// 权限口径与 WindowsDataDir 一致，创建时用 0700；落盘仍由 NewFileStore 收紧。
func DarwinDataDir() (string, error) {
	home, err := os.UserHomeDir()
	if err != nil {
		return "", fmt.Errorf("无法确定数据目录: %w", err)
	}
	dir := filepath.Join(home, "Library", "Application Support", "Kemaolife")
	if err := os.MkdirAll(dir, 0o700); err != nil {
		return "", fmt.Errorf("创建数据目录失败: %w", err)
	}
	return dir, nil
}
