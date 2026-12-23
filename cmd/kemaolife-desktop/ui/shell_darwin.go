//go:build darwin

package ui

import (
	"fmt"
	"os"
	"sync"

	"github.com/egoist/mygo"
)

const (
	// WM_QUERY_DONE 与 Windows 自定义消息同名，darwin 上只作为 PostTrigger 的哑元。
	WM_QUERY_DONE = 0x8003

	MB_OK          = 0x00000000
	MB_ICONERROR   = 0x00000010
	MB_ICONINFO    = 0x00000040
	MB_ICONWARNING = 0x00000030
)

var (
	queryDoneMu      sync.Mutex
	queryDoneHandler func()
	statusMu         sync.Mutex
	statusHandler    func(string)
)

// BindQueryDone 把后台刷新请求接到 UI 线程上的主窗口 / 菜单栏更新。
func BindQueryDone(fn func()) {
	queryDoneMu.Lock()
	queryDoneHandler = fn
	queryDoneMu.Unlock()
}

// BindStatusText 把引擎状态文本接到菜单栏提示。
func BindStatusText(fn func(string)) {
	statusMu.Lock()
	statusHandler = fn
	statusMu.Unlock()
}

func dispatchMain(fn func()) {
	if fn == nil {
		return
	}
	go mygo.RunOnMain(fn)
}

// PostStatus 从任意 goroutine 把状态文本送回 UI 线程。
func PostStatus(_ uintptr, text string) {
	statusMu.Lock()
	fn := statusHandler
	statusMu.Unlock()
	if fn == nil {
		return
	}
	dispatchMain(func() { fn(text) })
}

// PostTrigger 从任意 goroutine 请求 UI 线程刷新主窗口与菜单栏。
func PostTrigger(_ uintptr, _ uint32) {
	queryDoneMu.Lock()
	fn := queryDoneHandler
	queryDoneMu.Unlock()
	if fn == nil {
		return
	}
	dispatchMain(fn)
}

// WhenReady 把窗口操作调度到框架完成初始化之后。
func WhenReady(fn func()) { mygo.App.WhenReady(fn) }

// Run 进入 MyGo 主循环。
func Run(ready func()) error {
	mygo.App.SetName("科贸生活")
	if ready != nil {
		mygo.App.WhenReady(ready)
	}
	return mygo.App.Run()
}

// Quit 允许主窗口真正关闭，并结束整个应用。
func Quit() {
	mainMu.Lock()
	mainQuitting = true
	mainMu.Unlock()
	mygo.App.Quit()
}

// ShowError 弹出错误提示；应用尚未就绪时退回标准错误。
func ShowError(title, text string) {
	if !mygo.App.IsReady() {
		fmt.Fprintf(os.Stderr, "%s: %s\n", title, text)
		return
	}
	mygo.Dialog.Error(title, text)
}

// MessageBox 保持与 Windows 控制器相同的签名；flags 在 darwin 上忽略。
func MessageBox(title, text string, flags uint32) {
	_ = flags
	ShowError(title, text)
}

// OpenExternalURL 用系统默认应用打开链接。
func OpenExternalURL(raw string) {
	go func() {
		_ = mygo.Shell.OpenExternal(raw)
	}()
}
