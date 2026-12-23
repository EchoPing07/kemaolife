//go:build darwin

package platform

import "github.com/EchoPing07/kemaolife/internal/core"

// LocalEgress 是 darwin 上的有线出口判定桩。
//
// 平台代理尚未提供正式实现时，无法确认有线一律返回 false：
// 「仅有线自动认证」会保守跳过，避免 Wi-Fi 出口顶掉宿舍路由器账号。
type LocalEgress struct{}

// IsWired 在缺少网卡类型探测时保守返回 false。
func (LocalEgress) IsWired() bool { return false }

var _ core.WiredEgress = LocalEgress{}
