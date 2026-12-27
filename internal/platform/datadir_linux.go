//go:build linux

package platform

import (
	"fmt"
	"os"
	"path/filepath"
	"strings"
)

// LinuxDataDir 返回桌面端数据目录 $XDG_DATA_HOME/Kemaolife/。
//
// 未设置或非绝对路径时回落 ~/.local/share/Kemaolife/。
// 与 CLI 的 ~/.config/kemaolife 分开：桌面配置含校园网凭据，走独立目录。
// 权限口径与 DarwinDataDir 一致，创建时用 0700；落盘仍由 NewFileStore 收紧。
func LinuxDataDir() (string, error) {
	base := strings.TrimSpace(os.Getenv("XDG_DATA_HOME"))
	if base == "" || !filepath.IsAbs(base) {
		home, err := os.UserHomeDir()
		if err != nil {
			return "", fmt.Errorf("无法确定数据目录: %w", err)
		}
		if strings.TrimSpace(home) == "" {
			return "", fmt.Errorf("无法确定数据目录")
		}
		base = filepath.Join(home, ".local", "share")
	}
	dir := filepath.Join(base, "Kemaolife")
	if err := os.MkdirAll(dir, 0o700); err != nil {
		return "", fmt.Errorf("创建数据目录失败: %w", err)
	}
	return dir, nil
}
