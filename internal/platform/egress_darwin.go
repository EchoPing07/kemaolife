//go:build darwin

package platform

import (
	"encoding/binary"
	"net"
	"syscall"
	"unsafe"

	"github.com/EchoPing07/kemaolife/internal/core"
)

// LocalEgress 实现 core.WiredEgress：判断当前主出口是否为有线网卡。
//
// 不猜用户可改的显示名（「以太网 / Wi-Fi」），也不用 en0 这类 BSD 名推断介质：
// 同一名字在不同机型上可能是 Wi-Fi 或以太网。先用 UDP connect 取路由表
// 选定的源 IP（不发任何报文），再对该网卡做 SIOCGIFMEDIA，只认 IFM_ETHER。
// 任一步失败都返回 false —— 该端口服务于「避免顶掉宿舍路由器账号」，
// 无法确认有线时保守跳过自动认证（core.WiredEgress 注释）。
type LocalEgress struct{}

// IsWired 仅当主出口源地址落在 media 类型为以太网的网卡上时返回 true。
func (LocalEgress) IsWired() bool {
	ip := egressSourceIPv4()
	if ip == nil {
		return false
	}
	ifaces, err := net.Interfaces()
	if err != nil {
		return false
	}
	collected := collectIfaceAddrs(ifaces)
	return wiredEgressFor(ip, collected, ifaceMediaTypes(collected))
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

// ifaceAddr 是「网卡序号 / BSD 名 → 本机 IPv4 地址」的最小记录，
// 与 ioctl 查询解耦，便于纯函数单测。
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

// wiredEgressFor 是纯判定：源 IP 命中哪块网卡，就看那块网卡的 media 类型。
// 只有明确识别为以太网（IFM_ETHER）才放行；
// 无线（IFM_IEEE80211）、TUN、ioctl 失败、未知类型一律按非有线处理。
func wiredEgressFor(ip net.IP, ifaces []ifaceAddr, mediaTypes map[int]uint32) bool {
	if ip == nil {
		return false
	}
	for _, ifi := range ifaces {
		for _, addr := range ifi.ips {
			if addr.Equal(ip) {
				return mediaTypes[ifi.index] == ifmEther
			}
		}
	}
	return false
}

const (
	ifNameSize     = 16
	ifMediaReqSize = 44 // Darwin #pragma pack(4) 下的 struct ifmediareq
	ifMediaOffCurr = 16
	ifmNMask       = 0x000000e0
	ifmEther       = 0x00000020
	ifmIEEE80211   = 0x00000080
)

// ifaceMediaTypes 枚举网卡 Index → IFM_TYPE(ifm_current)。
// 查询失败的网卡不写入 map，判定侧按缺记录保守跳过。
func ifaceMediaTypes(ifaces []ifaceAddr) map[int]uint32 {
	out := make(map[int]uint32, len(ifaces))
	for _, ifi := range ifaces {
		media, ok := ifaceMediaType(ifi.name)
		if !ok {
			continue
		}
		out[ifi.index] = media
	}
	return out
}

// ifaceMediaType 对 BSD 网卡名做 SIOCGIFMEDIA，返回 IFM_TYPE。
// utun 等不支持该 ioctl 的接口返回 false。
func ifaceMediaType(name string) (uint32, bool) {
	if name == "" || len(name) >= ifNameSize {
		return 0, false
	}
	fd, err := syscall.Socket(syscall.AF_INET, syscall.SOCK_DGRAM, 0)
	if err != nil {
		return 0, false
	}
	defer syscall.Close(fd)

	var buf [ifMediaReqSize]byte
	copy(buf[:ifNameSize], name)
	_, _, errno := syscall.Syscall(syscall.SYS_IOCTL, uintptr(fd),
		uintptr(syscall.SIOCGIFMEDIA), uintptr(unsafe.Pointer(&buf[0])))
	if errno != 0 {
		return 0, false
	}
	current := binary.LittleEndian.Uint32(buf[ifMediaOffCurr : ifMediaOffCurr+4])
	return current & ifmNMask, true
}

var _ core.WiredEgress = LocalEgress{}
