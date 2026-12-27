//go:build linux

package platform

import (
	"net"
	"os"
	"path/filepath"
	"testing"
)

func TestWiredEgressForLinux(t *testing.T) {
	ip := net.ParseIP("10.0.0.2")
	ifaces := []ifaceAddr{
		{index: 3, name: "wlan0", ips: []net.IP{net.ParseIP("192.168.1.2")}},
		{index: 7, name: "eth0", ips: []net.IP{net.ParseIP("10.0.0.2")}},
	}
	wired := map[int]bool{3: false, 7: true}

	if !wiredEgressFor(ip, ifaces, wired) {
		t.Error("源 IP 命中有线网卡应判定为有线")
	}
	if wiredEgressFor(net.ParseIP("192.168.1.2"), ifaces, wired) {
		t.Error("源 IP 命中无线网卡应判定为非有线")
	}
	if wiredEgressFor(net.ParseIP("10.0.0.99"), ifaces, wired) {
		t.Error("源 IP 未命中任何网卡应判定为非有线")
	}
	if wiredEgressFor(ip, ifaces, map[int]bool{3: false}) {
		t.Error("缺少有线记录时应保守判定为非有线")
	}
	if wiredEgressFor(nil, ifaces, wired) {
		t.Error("无源地址应判定为非有线")
	}
}

func TestIfaceIsWiredSysfs(t *testing.T) {
	root := t.TempDir()
	writeNet := func(name, typ string, dirs ...string) {
		base := filepath.Join(root, "class", "net", name)
		if err := os.MkdirAll(base, 0o755); err != nil {
			t.Fatal(err)
		}
		if err := os.WriteFile(filepath.Join(base, "type"), []byte(typ+"\n"), 0o644); err != nil {
			t.Fatal(err)
		}
		for _, d := range dirs {
			if err := os.MkdirAll(filepath.Join(base, d), 0o755); err != nil {
				t.Fatal(err)
			}
		}
	}

	writeNet("eth0", "1", "device")
	writeNet("wlan0", "1", "device", "wireless")
	writeNet("docker0", "1")
	writeNet("tun0", "1", "device")
	if err := os.WriteFile(filepath.Join(root, "class", "net", "tun0", "tun_flags"), []byte("0x1002\n"), 0o644); err != nil {
		t.Fatal(err)
	}
	writeNet("lo", "772", "device")

	if !ifaceIsWired(root, "eth0") {
		t.Error("物理以太网应判定为有线")
	}
	if ifaceIsWired(root, "wlan0") {
		t.Error("无线网卡不应判定为有线")
	}
	if ifaceIsWired(root, "docker0") {
		t.Error("无物理 device 的网桥不应判定为有线")
	}
	if ifaceIsWired(root, "tun0") {
		t.Error("tun 不应判定为有线")
	}
	if ifaceIsWired(root, "lo") {
		t.Error("回环不应判定为有线")
	}
	if ifaceIsWired(root, "../eth0") {
		t.Error("非法网卡名应判定为非有线")
	}
}
