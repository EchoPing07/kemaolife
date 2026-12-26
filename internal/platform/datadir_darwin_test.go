//go:build darwin

package platform

import (
	"os"
	"path/filepath"
	"testing"
)

func TestDarwinDataDir(t *testing.T) {
	home := t.TempDir()
	t.Setenv("HOME", home)

	dir, err := DarwinDataDir()
	if err != nil {
		t.Fatal(err)
	}
	want := filepath.Join(home, "Library", "Application Support", "Kemaolife")
	if dir != want {
		t.Errorf("DarwinDataDir = %q, want %q", dir, want)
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

func TestDarwinDataDirMissingHome(t *testing.T) {
	t.Setenv("HOME", "")
	if _, err := DarwinDataDir(); err == nil {
		t.Fatal("HOME 为空时应返回错误")
	}
}
