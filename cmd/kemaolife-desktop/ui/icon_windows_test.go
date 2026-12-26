//go:build windows

package ui

import "testing"

func assertNativeIcons(t *testing.T) {
	t.Helper()
	defer CleanupIcon()
	appH, err := AppIcon()
	if err != nil || appH == 0 {
		t.Fatalf("AppIcon() 失败: handle=%v err=%v", appH, err)
	}
	trayH, err := TrayIcon()
	if err != nil || trayH == 0 {
		t.Fatalf("TrayIcon() 失败: handle=%v err=%v", trayH, err)
	}
}
