//go:build linux

package platform

import (
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestLinuxAutoStartRoundTrip(t *testing.T) {
	home := t.TempDir()
	t.Setenv("HOME", home)
	t.Setenv("XDG_CONFIG_HOME", "")

	if AutoStartEnabled() {
		t.Fatal("尚未写入时不应视为已开启")
	}
	if err := SetAutoStart(true); err != nil {
		t.Fatal(err)
	}
	if !AutoStartEnabled() {
		t.Fatal("写入后应视为已开启")
	}

	path := filepath.Join(home, ".config", "autostart", "kemaolife-desktop.desktop")
	data, err := os.ReadFile(path)
	if err != nil {
		t.Fatal(err)
	}
	text := string(data)
	if !strings.Contains(text, "--background") {
		t.Fatalf("自启项应带 --background，got %q", text)
	}
	if !strings.Contains(text, "Exec=") {
		t.Fatal("自启项缺少 Exec")
	}

	if err := SetAutoStart(false); err != nil {
		t.Fatal(err)
	}
	if AutoStartEnabled() {
		t.Fatal("关闭后不应视为已开启")
	}
	if _, err := os.Stat(path); !os.IsNotExist(err) {
		t.Fatal("关闭后应删除自启项")
	}
}

func TestLinuxAutoStartDisabledByDesktop(t *testing.T) {
	home := t.TempDir()
	t.Setenv("HOME", home)
	t.Setenv("XDG_CONFIG_HOME", filepath.Join(home, "cfg"))

	path := filepath.Join(home, "cfg", "autostart", "kemaolife-desktop.desktop")
	if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(path, []byte("[Desktop Entry]\nHidden=true\n"), 0o644); err != nil {
		t.Fatal(err)
	}
	if AutoStartEnabled() {
		t.Fatal("Hidden=true 时应视为关闭")
	}
}

func TestLinuxDesktopExecArgQuotes(t *testing.T) {
	got := linuxDesktopExecArg(`/tmp/kemaolife desktop`)
	if got != `"/tmp/kemaolife desktop"` {
		t.Errorf("quoted path = %q", got)
	}
	got = linuxDesktopExecArg(`/tmp/ke"mao`)
	if got != `"/tmp/ke\"mao"` {
		t.Errorf("escaped quote = %q", got)
	}
}
