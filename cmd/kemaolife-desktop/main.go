//go:build windows

// kemaolife-desktop 是 Windows 原生主窗口与常驻托盘程序（docs/windows.md）。
//
// 职责边界（AGENTS §3）：
//   - 本包只做「触发器 + 呈现 + 平台组装」：主窗口、托盘菜单、设置窗口、轮询循环；
//   - 业务逻辑来自 internal/app / internal/core / internal/desktop；
//   - 平台能力（DPAPI / 注册表自启 / Portal 认证）来自 internal/platform。
//
// 明确不做：保活 / 守护、多账号、云端同步、浏览器内核。
//
//go:generate go run gen_rsrc.go
package main

import (
	"context"
	"fmt"
	"os"
	"runtime"
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/cmd/kemaolife-desktop/ui"
	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/desktop"
	"github.com/EchoPing07/kemaolife/internal/platform"
)

func main() {
	// 托盘程序不占控制台：构建成 GUI 子系统时这里是空操作，
	// 万一按 console 子系统构建，也能摘掉黑框而不是被黑框一起带走（见 console_windows.go）。
	detachConsole()

	// Win32 消息队列属于 OS 线程：必须锁住主 goroutine，
	// 否则 goroutine 迁移后 GetMessage 收不到自己的窗口消息（界面「假死」）。
	runtime.LockOSThread()
	defer runtime.UnlockOSThread()

	ui.EnablePerMonitorDPI()
	release, ok := ui.AcquireSingleInstance()
	if !ok {
		// 带 --background 的重复启动（如登录脚本再跑一次）静默退出，
		// 不打扰已有实例的窗口状态；普通重复启动才唤起主窗口（contract §1.5）。
		if !backgroundStartup() {
			ui.ShowExistingMainWindow()
		}
		return
	}
	defer release()

	// 系统通知渠道：进程级 AUMID 必须在托盘图标创建前设置一次，
	// 否则系统通知不会归到 Kemaolife.Desktop。具体呈现样式随 Windows 版本变化，
	// 不承诺 WinRT Toast 或操作中心归档；失败只降级提示，不阻断轮询。
	if err := ui.SetAppUserModelID(); err != nil {
		ui.MessageBox(desktop.AppName, "系统通知初始化失败，将使用降级提示："+err.Error(),
			ui.MB_OK|ui.MB_ICONWARNING)
	}

	if err := run(); err != nil {
		ui.MessageBox(desktop.AppName, "启动失败："+err.Error(), ui.MB_OK|ui.MB_ICONERROR)
		os.Exit(1)
	}
}

func run() (err error) {
	// 启动阶段的 panic 兜底：把初始化错误转成可见提示而不是静默消失。
	// 注意它接不住 Win32 回调里的 panic（syscall.NewCallback 不跨 C 边界传播），
	// 窗口过程必须自身保证不 panic。
	defer func() {
		if r := recover(); r != nil {
			err = fmt.Errorf("启动异常: %v", r)
		}
	}()

	icon, err := ui.AppIcon()
	if err != nil {
		return err
	}
	trayIcon, err := ui.TrayIcon()
	if err != nil {
		return err
	}

	if err := ui.RegisterClass(ui.TrayClass, ui.TrayProc, icon); err != nil {
		return err
	}
	// 托盘窗口是隐藏窗：不显示界面，只接收托盘图标回调与自定义消息。
	trayWnd, err := ui.CreateWindow(ui.TrayClass, desktop.AppName, 0, 0, 0, 0)
	if err != nil {
		return err
	}

	a := &desktopApp{
		tray:          ui.NewTray(trayWnd, trayIcon),
		wnd:           trayWnd,
		gradesSync:    desktop.NewGradesSyncTracker(platform.RealClock{}, desktop.DefaultGradesSyncInterval),
		tenSkillsSync: desktop.NewTenSkillsSyncTracker(platform.RealClock{}, desktop.DefaultTenSkillsSyncInterval),
		librarySync:   desktop.NewLibrarySyncTracker(platform.RealClock{}, desktop.DefaultLibrarySyncInterval),
		libraryCovers: newLibraryCoverCache(libraryCoverCacheCapacity),
		stop:          make(chan struct{}),
		activeJobs:    make(map[string]bool),
	}
	a.tip = ui.NewTipSetter(a.tray)

	// —— 平台组装 ——
	dataDir, err := platform.WindowsDataDir()
	if err != nil {
		return err
	}
	rawStore, err := platform.NewFileStore(dataDir)
	if err != nil {
		return err
	}
	// 配置含校园网凭据与学号，写盘前一律 DPAPI 加密（P5）。
	secure := platform.NewEncryptedStore(rawStore)
	a.secure = secure
	a.store = desktop.NewSettingsStore(secure)

	loaded, loadErr := a.store.Load()
	a.settings = loaded
	ui.ApplyThemeMode(loaded.ThemeMode)
	if loadErr != nil {
		// 配置损坏不阻断启动：用默认值继续，用户重新填一次即可。
		a.tip.Set("配置损坏，已使用默认值：" + loadErr.Error())
	}

	doer := platform.NewHTTPDoer(30 * time.Second)
	defer doer.CloseIdleConnections()
	dualStackDoer := platform.NewDualStackHTTPDoer(30 * time.Second)
	defer dualStackDoer.CloseIdleConnections()

	deps := app.Deps{
		Clock:               platform.RealClock{},
		HTTP:                doer,
		DualStackHTTP:       dualStackDoer,
		Store:               secure,
		ConfigStore:         secure,
		DefaultCustomerCode: defaultCustomerCode,
	}

	// 校园网凭据每轮现读：设置窗口保存后立即生效，不需要重启。
	portal := platform.NewPortalNetwork(func() platform.PortalCredential {
		s := a.currentSettings()
		return platform.PortalCredential{
			UserID:      s.CampusUser,
			Password:    s.CampusPassword,
			Fingerprint: s.CampusFingerprint,
		}
	}, "")
	campusDeps := app.CampusDeps{
		Clock: platform.RealClock{}, Net: portal, Ready: portal,
		Egress: platform.LocalEgress{},
	}

	ctx, cancel := context.WithCancel(context.Background())
	a.rootCtx = ctx
	a.cancel = cancel
	a.view.AutoMode = a.currentSettings().AutoMode

	a.engine = desktop.NewEngine(deps, campusDeps, a.tray, a.currentSettings, func(st desktop.Status) {
		// 回调来自引擎 goroutine：只把托盘文本与一次刷新请求投递回 UI 线程，
		// 主窗口的状态一律由 UI 线程从 Engine.Status() 重新合成。
		ui.PostStatus(trayWnd, desktop.FormatStatus(st))
		ui.PostTrigger(trayWnd, ui.WM_QUERY_DONE)
	})

	ui.BindTray(trayWnd, ui.TrayHandler{
		BuildMenu:    a.buildMenu,
		OnCommand:    a.handleCommand,
		OnTrayClick:  a.openMain,
		OnStatusText: a.tip.Set,
		OnQueryDone:  a.refreshMainWindow,
		OnEndSession: a.shutdown,
	})

	if err := a.tray.Add(desktop.AppName); err != nil {
		return err
	}
	defer a.tray.Remove()

	background := backgroundStartup()

	// 首轮立即查一次：开机自启后用户马上能看到数据，不必等一个轮询周期。
	go a.engine.Run(ctx, a.stop, func(error) {
		// 失败只更新托盘状态，不弹余额通知（docs/windows.md §6 规则 5）。
		ui.PostTrigger(trayWnd, ui.WM_QUERY_DONE)
	})

	go a.bootstrapTimetable()
	go a.loadCachedGradesSnapshot()
	go a.loadCachedTenSkillsSnapshot()
	go a.loadCachedLibrarySnapshot()

	// 自动检查更新默认关闭；开启后每次启动只查一次，失败静默（docs/windows.md §3.5）。
	if a.currentSettings().AutoUpdateCheck {
		go a.startUpdateCheck(false)
	}

	return ui.Run(func() {
		if !background {
			// 主窗口在首个网络动作前创建，后台同步时显示局部加载态。
			a.openMain()
			if strings.TrimSpace(a.currentSettings().StudentID) == "" {
				a.openSettings()
			}
		}
	})
}
