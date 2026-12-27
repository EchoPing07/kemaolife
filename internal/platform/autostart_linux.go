//go:build linux

package platform

import (
	"fmt"
	"os"
	"path/filepath"
	"strings"
)

// Linux 自启走 XDG autostart：登录时启动一次，不保活、不注册 systemd 服务。
const linuxAutoStartDesktop = "kemaolife-desktop.desktop"

// AutoStartSupported 说明本平台是否支持登录项自启。
func AutoStartSupported() bool { return true }

func linuxAutoStartPath() (string, error) {
	base := strings.TrimSpace(os.Getenv("XDG_CONFIG_HOME"))
	if base == "" || !filepath.IsAbs(base) {
		home, err := os.UserHomeDir()
		if err != nil {
			return "", fmt.Errorf("无法确定自启目录: %w", err)
		}
		if strings.TrimSpace(home) == "" {
			return "", fmt.Errorf("无法确定自启目录")
		}
		base = filepath.Join(home, ".config")
	}
	return filepath.Join(base, "autostart", linuxAutoStartDesktop), nil
}

func linuxDesktopExecArg(path string) string {
	var b strings.Builder
	b.WriteByte('"')
	for _, r := range path {
		switch r {
		case '\\', '"', '`', '$':
			b.WriteByte('\\')
		}
		b.WriteRune(r)
	}
	b.WriteByte('"')
	return b.String()
}

// SetAutoStart 打开 / 关闭登录自启。enable=false 时删除桌面项，不留空文件。
func SetAutoStart(enable bool) error {
	path, err := linuxAutoStartPath()
	if err != nil {
		return err
	}
	if !enable {
		if err := os.Remove(path); err != nil && !os.IsNotExist(err) {
			return fmt.Errorf("删除自启项失败: %w", err)
		}
		return nil
	}

	exe, err := os.Executable()
	if err != nil {
		return fmt.Errorf("无法确定程序路径: %w", err)
	}
	exe, err = filepath.Abs(exe)
	if err != nil {
		return fmt.Errorf("无法确定程序路径: %w", err)
	}
	if real, err := filepath.EvalSymlinks(exe); err == nil {
		exe = real
	}

	if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
		return fmt.Errorf("创建自启目录失败: %w", err)
	}
	entry := "[Desktop Entry]\n" +
		"Type=Application\n" +
		"Name=科贸生活\n" +
		"Exec=" + linuxDesktopExecArg(exe) + " --background\n" +
		"Terminal=false\n" +
		"X-GNOME-Autostart-enabled=true\n"
	if err := os.WriteFile(path, []byte(entry), 0o644); err != nil {
		return fmt.Errorf("写入自启项失败: %w", err)
	}
	return nil
}

// AutoStartEnabled 读回自启状态；桌面项存在且未被桌面环境关闭即视为开启。
func AutoStartEnabled() bool {
	path, err := linuxAutoStartPath()
	if err != nil {
		return false
	}
	data, err := os.ReadFile(path)
	if err != nil {
		return false
	}
	for _, line := range strings.Split(string(data), "\n") {
		switch strings.TrimSpace(line) {
		case "Hidden=true", "X-GNOME-Autostart-enabled=false":
			return false
		}
	}
	return true
}
