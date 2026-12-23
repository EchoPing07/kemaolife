//go:build darwin

package main

import (
	"fmt"
	"os"
	"path/filepath"
)

// desktopDataDir 返回 macOS 桌面端数据目录。
//
// 平台代理合入 DarwinDataDir 后应改为调用它。当前树没有该函数，
// 这里使用同一路径 ~/Library/Application Support/Kemaolife/，不走 CLI 的 ~/.config。
func desktopDataDir() (string, error) {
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
