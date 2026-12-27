//go:build linux

package platform

import (
	"net"
	"os"
	"path/filepath"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core"
)

// LocalEgress 实现 core.WiredEgress：判断当前主出口是否为有线网卡。
//
// 不猜用户可改的网卡名（eth0 / wlan0 / enp*）：先用 UDP connect 取路由表
// 选定的源 IP（不发任何报文），再读 sysfs 判断介质。
// 任一步失败都返回 false —— 该端口服务于「避免顶掉宿舍路由器账号」，
// 无法确认有线时保守跳过自动认证（core.WiredEgress 注释）。
type LocalEgress struct{}

// linuxSysfsRoot 可在测试中替换。
var linuxSysfsRoot = "/sys"

const arphrdEther = "1"

// IsWired 仅当主出口源地址落在物理以太网卡上时返回 true。
func (LocalEgress) IsWired() bool {
	ip := egressSourceIPv4()
	if ip == nil {
		return false
	}
	ifaces, err := net.Interfaces()
	if err != nil {
		return false
	}
	return wiredEgressFor(ip, collectIfaceAddrs(ifaces), ifaceWiredMap(ifaces))
}

// egressSourceIPv4 用 UDP connect 取主出口源地址：connect 只查路由表，
// 不发送任何数据包。目标取学校探测地址（学校协议事实，api-docs/003），
// 与判态探测同一路由口径；强制 udp4，校园网链路没有 IPv6。
func egressSourceIPv4() net.IP {
	conn, err := net.Dial("udp4", "5.5.5.5:80")
	if err != nil {
		return nil
	}
	defer conn.Close()
	if addr, ok := conn.LocalAddr().(*net.UDPAddr); ok {
		return addr.IP
	}
	return nil
}

// ifaceAddr 是「网卡序号 / 名称 → 本机 IPv4 地址」的最小记录，
// 与 sysfs 查询解耦，便于纯函数单测。
type ifaceAddr struct {
	index int
	name  string
	ips   []net.IP
}

func collectIfaceAddrs(ifaces []net.Interface) []ifaceAddr {
	var out []ifaceAddr
	for _, ifi := range ifaces {
		if ifi.Flags&net.FlagUp == 0 || ifi.Flags&net.FlagLoopback != 0 {
			continue
		}
		addrs, err := ifi.Addrs()
		if err != nil {
			continue
		}
		rec := ifaceAddr{index: ifi.Index, name: ifi.Name}
		for _, addr := range addrs {
			if ipNet, ok := addr.(*net.IPNet); ok {
				if ip4 := ipNet.IP.To4(); ip4 != nil {
					rec.ips = append(rec.ips, ip4)
				}
			}
		}
		if len(rec.ips) > 0 {
			out = append(out, rec)
		}
	}
	return out
}

// wiredEgressFor 是纯判定：源 IP 命中哪块网卡，就看那块网卡是否明确有线。
// 无线、TUN、虚拟网卡、sysfs 失败、未知类型一律按非有线处理。
func wiredEgressFor(ip net.IP, ifaces []ifaceAddr, wired map[int]bool) bool {
	if ip == nil {
		return false
	}
	for _, ifi := range ifaces {
		for _, addr := range ifi.ips {
			if addr.Equal(ip) {
				return wired[ifi.index]
			}
		}
	}
	return false
}

func ifaceWiredMap(ifaces []net.Interface) map[int]bool {
	out := make(map[int]bool, len(ifaces))
	for _, ifi := range ifaces {
		out[ifi.Index] = ifaceIsWired(linuxSysfsRoot, ifi.Name)
	}
	return out
}

// ifaceIsWired 只认：ARPHRD_ETHER、有物理 device、不是无线、不是 tun/tap。
func ifaceIsWired(sysRoot, name string) bool {
	if name == "" || strings.Contains(name, "/") || strings.Contains(name, "..") {
		return false
	}
	base := filepath.Join(sysRoot, "class", "net", name)
	typ, err := os.ReadFile(filepath.Join(base, "type"))
	if err != nil || strings.TrimSpace(string(typ)) != arphrdEther {
		return false
	}
	if dirExists(filepath.Join(base, "wireless")) || dirExists(filepath.Join(base, "phy80211")) {
		return false
	}
	if fileExists(filepath.Join(base, "tun_flags")) {
		return false
	}
	return dirExists(filepath.Join(base, "device"))
}

func dirExists(path string) bool {
	info, err := os.Stat(path)
	return err == nil && info.IsDir()
}

func fileExists(path string) bool {
	_, err := os.Stat(path)
	return err == nil
}

var _ core.WiredEgress = LocalEgress{}
