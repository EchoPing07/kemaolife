package app

import (
	"context"

	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// casLoginSem 是进程内 CAS 登录互斥信号量（容量 1）。
//
// 教务 jwauth.Login 与十项全能 tenskills.Login 登录前都会调用 /cas_server/logout；
// 并发触发登录时会互相踢掉刚获取的 CAS_SessionId。用支持 ctx 取消的通道锁串行化
// 实际登录流程，既避免会话互相覆盖，也避免会话切换取消 context 时阻塞等待。
var casLoginSem = make(chan struct{}, 1)

// withCASLoginLock 在进程内 CAS 登录互斥锁保护下执行 fn；支持 ctx 取消。
func withCASLoginLock(ctx context.Context, fn func() error) error {
	if ctx == nil {
		ctx = context.Background()
	}
	if err := ctx.Err(); err != nil {
		return model.WrapError(model.CodeNetworkDown, "CAS 登录已取消", err)
	}
	select {
	case casLoginSem <- struct{}{}:
	case <-ctx.Done():
		return model.WrapError(model.CodeNetworkDown, "CAS 登录已取消", ctx.Err())
	}
	defer func() { <-casLoginSem }()
	return fn()
}
