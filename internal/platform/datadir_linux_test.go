//go:build linux

package platform

import (
	"os"
	"path/filepath"
	"testing"
)

func TestLinuxDataDirDefault(t *testing.T) {
	home := t.TempDir()
	t.Setenv("HOME", home)
	t.Setenv("XDG_DATA_HOME", "")

	dir, err := LinuxDataDir()
	if err != nil {
		t.Fatal(err)
	}
	want := filepath.Join(home, ".local", "share", "Kemaolife")
	if dir != want {
		t.Errorf("LinuxDataDir = %q, want %q", dir, want)
	}

	info, err := os.Stat(dir)
	if err != nil {
		t.Fatal(err)
	}
	if !info.IsDir() {
		t.Fatal("数据目录应为目录")
	}
	if perm := info.Mode().Perm(); perm != 0o700 {
		t.Errorf("数据目录权限 = %o, want 0700", perm)
	}

	cliConfig := filepath.Join(home, ".config", "kemaolife")
	if _, err := os.Stat(cliConfig); err == nil {
		t.Error("桌面数据目录不应创建 CLI 配置目录")
	}
}

func TestLinuxDataDirXDG(t *testing.T) {
	home := t.TempDir()
	xdg := filepath.Join(home, "xdg-data")
	t.Setenv("HOME", home)
	t.Setenv("XDG_DATA_HOME", xdg)

	dir, err := LinuxDataDir()
	if err != nil {
		t.Fatal(err)
	}
	want := filepath.Join(xdg, "Kemaolife")
	if dir != want {
		t.Errorf("LinuxDataDir = %q, want %q", dir, want)
	}
}

func TestLinuxDataDirIgnoresRelativeXDG(t *testing.T) {
	home := t.TempDir()
	t.Setenv("HOME", home)
	t.Setenv("XDG_DATA_HOME", "relative-data")

	dir, err := LinuxDataDir()
	if err != nil {
		t.Fatal(err)
	}
	want := filepath.Join(home, ".local", "share", "Kemaolife")
	if dir != want {
		t.Errorf("相对 XDG_DATA_HOME 应忽略，got %q want %q", dir, want)
	}
}

func TestLinuxDataDirMissingHome(t *testing.T) {
	t.Setenv("HOME", "")
	t.Setenv("XDG_DATA_HOME", "")
	if _, err := LinuxDataDir(); err == nil {
		t.Fatal("HOME 为空时应返回错误")
	}
}
