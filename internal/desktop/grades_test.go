package desktop_test

import (
	"sync"
	"testing"
	"time"

	"github.com/EchoPing07/kemaolife/internal/desktop"
)

type stepClock struct {
	mu sync.Mutex
	t  time.Time
}

func (c *stepClock) Now() time.Time {
	c.mu.Lock()
	defer c.mu.Unlock()
	return c.t
}

func (c *stepClock) Advance(d time.Duration) {
	c.mu.Lock()
	defer c.mu.Unlock()
	c.t = c.t.Add(d)
}

func TestGradesSyncTrackerAutoThrottleAndReset(t *testing.T) {
	clock := &stepClock{t: time.Date(2026, 12, 10, 9, 0, 0, 0, time.Local)}
	tracker := desktop.NewGradesSyncTracker(clock, 0)

	// 1. 缺凭据时不触发，也不占用节流窗口。
	if _, ok := tracker.TryBeginAuto(false); ok {
		t.Fatal("未配置教务凭据不应触发自动同步")
	}
	if _, attempted := tracker.LastAttempt(); attempted {
		t.Fatal("跳过缺凭据时不应记录尝试时间")
	}

	// 2. 首次进入（有凭据）立即放行。
	gen1, ok := tracker.TryBeginAuto(true)
	if !ok {
		t.Fatal("首次进入应触发自动同步")
	}
	if !tracker.InFlight() {
		t.Fatal("开始后应处于 InFlight")
	}

	// 3. 在途期间不可重复并发进入或手动触发。
	if _, ok := tracker.TryBeginAuto(true); ok {
		t.Fatal("在途期间不应重复触发自动同步")
	}
	if _, ok := tracker.TryBeginManual(); ok {
		t.Fatal("在途期间不应重复触发手动同步")
	}

	tracker.Finish(gen1)
	if tracker.InFlight() {
		t.Fatal("Finish 后应退出 InFlight")
	}

	// 4. 未满 5 分钟节流窗口内不重复自动触发。
	clock.Advance(4*time.Minute + 59*time.Second)
	if _, ok := tracker.TryBeginAuto(true); ok {
		t.Fatal("未超过 5 分钟节流间隔不应自动触发")
	}

	// 5. 到达 5 分钟后恢复自动触发。
	clock.Advance(1 * time.Second)
	gen2, ok := tracker.TryBeginAuto(true)
	if !ok || gen2 != gen1 {
		t.Fatalf("超过 5 分钟应允许自动同步, ok=%v gen=%d", ok, gen2)
	}
	tracker.Finish(gen2)

	// 6. 手动刷新永不受节流限制，并刷新节流计时起点。
	clock.Advance(10 * time.Second)
	gen3, ok := tracker.TryBeginManual()
	if !ok {
		t.Fatal("手动刷新不应受 5 分钟节流限制")
	}
	tracker.Finish(gen3)

	clock.Advance(4 * time.Minute)
	if _, ok := tracker.TryBeginAuto(true); ok {
		t.Fatal("手动刷新后 4 分钟内不应再自动触发")
	}

	// 7. Reset 后旧代次 Finish 不影响新代次，且清零节流记录。
	gen4, ok := tracker.TryBeginManual()
	if !ok {
		t.Fatal("手动刷新应放行")
	}
	newGen := tracker.Reset()
	if newGen == gen4 {
		t.Fatal("Reset 应推进代次")
	}
	tracker.Finish(gen4) // 旧代次收尾不得影响新代次
	if tracker.InFlight() {
		t.Fatal("Reset 后不应处于 InFlight")
	}
	if _, attempted := tracker.LastAttempt(); attempted {
		t.Fatal("Reset 后应清空上次尝试时间")
	}
	gen5, ok := tracker.TryBeginAuto(true)
	if !ok || gen5 != newGen {
		t.Fatalf("Reset 后进入应立即允许自动同步, ok=%v gen=%d want=%d", ok, gen5, newGen)
	}
	tracker.Finish(gen4)
	if !tracker.InFlight() {
		t.Fatal("旧代次 Finish 不得清掉新代次 InFlight")
	}
	tracker.Finish(gen5)
	if tracker.InFlight() {
		t.Fatal("当前代次 Finish 应清掉 InFlight")
	}
}
