//go:build windows

package main

import (
	"encoding/binary"
	"os"
	"testing"
)

// TestWindowsIconResourcesPresent 校验双架构 .syso 资源对象存在且格式完整，
// 防止更换 ui/assets/icon.ico 或清理目录时丢失 PE 内置图标资源。
func TestWindowsIconResourcesPresent(t *testing.T) {
	ico, err := os.ReadFile("ui/assets/icon.ico")
	if err != nil {
		t.Fatalf("读取 ui/assets/icon.ico 失败: %v", err)
	}
	if len(ico) < 6 {
		t.Fatalf("ui/assets/icon.ico 过短: %d", len(ico))
	}
	frameCount := int(binary.LittleEndian.Uint16(ico[4:6]))
	if frameCount == 0 {
		t.Fatal("ui/assets/icon.ico 帧数为 0")
	}

	cases := []struct {
		file      string
		machine   uint16
		relocType uint16
	}{
		{"rsrc_windows_amd64.syso", 0x8664, 0x0003},
		{"rsrc_windows_arm64.syso", 0xAA64, 0x0002},
	}

	for _, tc := range cases {
		raw, err := os.ReadFile(tc.file)
		if err != nil {
			t.Fatalf("读取 %s 失败（可运行 go generate ./cmd/kemaolife-desktop 重新生成）: %v", tc.file, err)
		}
		if len(raw) < 60 {
			t.Fatalf("%s 长度不足 COFF 头: %d", tc.file, len(raw))
		}
		gotMachine := binary.LittleEndian.Uint16(raw[0:2])
		if gotMachine != tc.machine {
			t.Errorf("%s Machine=0x%04x, want 0x%04x", tc.file, gotMachine, tc.machine)
		}
		secName := string(raw[20:25])
		if secName != ".rsrc" {
			t.Errorf("%s 节名=%q, want .rsrc", tc.file, secName)
		}
		relocOff := binary.LittleEndian.Uint32(raw[44:48])
		relocCount := int(binary.LittleEndian.Uint16(raw[52:54]))
		// N 帧 RT_ICON + 1 份 RT_GROUP_ICON = frameCount + 1 条重定位项。
		wantRelocs := frameCount + 1
		if relocCount != wantRelocs {
			t.Errorf("%s 重定位数=%d, want %d（与 icon.ico 不同步，请重新 go generate ./cmd/kemaolife-desktop）",
				tc.file, relocCount, wantRelocs)
		}
		if int(relocOff)+relocCount*10 > len(raw) {
			t.Fatalf("%s 重定位表越界", tc.file)
		}
		for i := 0; i < relocCount; i++ {
			gotType := binary.LittleEndian.Uint16(raw[int(relocOff)+i*10+8 : int(relocOff)+i*10+10])
			if gotType != tc.relocType {
				t.Errorf("%s reloc[%d] type=0x%04x, want 0x%04x", tc.file, i, gotType, tc.relocType)
			}
		}
	}
}
