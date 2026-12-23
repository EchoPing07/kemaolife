//go:build darwin

package platform

import (
	"net"
	"syscall"
	"testing"
	"unsafe"
)

// 主出口源 IP 命中以太网 media 才放行；无线 / 未知类型 / 未命中一律跳过。
func TestWiredEgressForDarwin(t *testing.T) {
	ip := net.ParseIP("10.0.0.2")
	ifaces := []ifaceAddr{
		{index: 3, name: "en0", ips: []net.IP{net.ParseIP("192.168.1.2")}}, // Wi-Fi
		{index: 7, name: "en1", ips: []net.IP{net.ParseIP("10.0.0.2")}},    // 以太网
	}
	types := map[int]uint32{3: ifmIEEE80211, 7: ifmEther}

	if !wiredEgressFor(ip, ifaces, types) {
		t.Error("源 IP 命中以太网 media 应判定为有线")
	}
	if wiredEgressFor(net.ParseIP("192.168.1.2"), ifaces, types) {
		t.Error("源 IP 命中无线 media 应判定为非有线")
	}
	if wiredEgressFor(net.ParseIP("10.0.0.99"), ifaces, types) {
		t.Error("源 IP 未命中任何网卡应判定为非有线")
	}
	if wiredEgressFor(ip, ifaces, map[int]uint32{3: ifmIEEE80211}) {
		t.Error("缺少 media 记录时应保守判定为非有线")
	}
	if wiredEgressFor(ip, ifaces, nil) {
		t.Error("media 查询失败时应保守判定为非有线")
	}
	if wiredEgressFor(nil, ifaces, types) {
		t.Error("无源地址应判定为非有线")
	}
	tun := []ifaceAddr{{index: 9, name: "utun0", ips: []net.IP{net.ParseIP("198.18.0.1")}}}
	if wiredEgressFor(net.ParseIP("198.18.0.1"), tun, map[int]uint32{9: 0}) {
		t.Error("TUN 出口不应判定为有线")
	}
}

func TestIfMediaTypeMask(t *testing.T) {
	// en0 实测 current=0x500020，IFM_TYPE 后应为以太网。
	if got := uint32(0x00500020) & ifmNMask; got != ifmEther {
		t.Errorf("IFM_TYPE(0x500020) = %#x, want IFM_ETHER", got)
	}
	if got := uint32(0x00000080) & ifmNMask; got != ifmIEEE80211 {
		t.Errorf("IFM_TYPE(IEEE80211) = %#x", got)
	}
}

// Darwin ifmediareq 在 pack(4) 下为 44 字节：current 在 16，指针在 36。
// 布局错了 ioctl 会读到垃圾，可能把无线判成有线。
func TestIfMediaReqLayout(t *testing.T) {
	if ifMediaReqSize != 44 {
		t.Errorf("ifmediareq 尺寸应为 44, got %d", ifMediaReqSize)
	}
	if ifMediaOffCurr != 16 {
		t.Errorf("ifm_current 偏移应为 16, got %d", ifMediaOffCurr)
	}
	if syscall.SIOCGIFMEDIA != 0xc02c6938 {
		t.Errorf("SIOCGIFMEDIA = %#x, want 0xc02c6938", syscall.SIOCGIFMEDIA)
	}
	if unsafe.Sizeof(uintptr(0)) != 8 {
		t.Skip("本布局断言针对 darwin amd64/arm64")
	}
}

func TestIfaceMediaTypeRejectsBadName(t *testing.T) {
	if _, ok := ifaceMediaType(""); ok {
		t.Error("空网卡名应失败")
	}
	if _, ok := ifaceMediaType("this-name-is-too-long"); ok {
		t.Error("超长网卡名应失败")
	}
}
