//go:build darwin

package ui

import "testing"

func assertNativeIcons(t *testing.T) {
	t.Helper()
	if len(IconPNG()) == 0 {
		t.Fatal("内嵌 PNG 图标为空")
	}
}
