//go:build darwin

// kemaolife-desktop 是 macOS 主窗口与菜单栏常驻程序。
//
// 职责边界与 Windows 端相同：本包只做触发器、呈现与平台组装；
// 业务逻辑来自 internal/app / internal/core / internal/desktop。
package main

import (
	"context"
	"fmt"
	"os"
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/cmd/kemaolife-desktop/ui"
	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/desktop"
	"github.com/EchoPing07/kemaolife/internal/platform"
	"github.com/egoist/mygo"
)

func main() {
	mygo.App.SetName(desktop.AppName)
	mygo.App.SetVersion(version)

	if !mygo.App.RequestSingleInstanceLock() {
		return
	}

	if err := runDarwin(); err != nil {
		ui.ShowError(desktop.AppName, "启动失败："+err.Error())
		os.Exit(1)
	}
}

func runDarwin() (err error) {
	defer func() {
		if r := recover(); r != nil {
			err = fmt.Errorf("启动异常: %v", r)
		}
	}()

	a := &desktopApp{
		wnd:           1,
		gradesSync:    desktop.NewGradesSyncTracker(platform.RealClock{}, desktop.DefaultGradesSyncInterval),
		tenSkillsSync: desktop.NewTenSkillsSyncTracker(platform.RealClock{}, desktop.DefaultTenSkillsSyncInterval),
		librarySync:   desktop.NewLibrarySyncTracker(platform.RealClock{}, desktop.DefaultLibrarySyncInterval),
		libraryCovers: newLibraryCoverCache(libraryCoverCacheCapacity),
		stop:          make(chan struct{}),
		activeJobs:    make(map[string]bool),
	}

	dataDir, err := platform.DarwinDataDir()
	if err != nil {
		return err
	}
	store, err := platform.NewFileStore(dataDir)
	if err != nil {
		return err
	}
	a.secure = store
	a.store = desktop.NewSettingsStore(store)

	loaded, loadErr := a.store.Load()
	a.settings = loaded
	ui.ApplyThemeMode(loaded.ThemeMode)

	doer := platform.NewHTTPDoer(30 * time.Second)
	defer doer.CloseIdleConnections()
	dualStackDoer := platform.NewDualStackHTTPDoer(30 * time.Second)
	defer dualStackDoer.CloseIdleConnections()

	deps := app.Deps{
		Clock:               platform.RealClock{},
		HTTP:                doer,
		DualStackHTTP:       dualStackDoer,
		Store:               store,
		ConfigStore:         store,
		DefaultCustomerCode: defaultCustomerCode,
	}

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

	ui.BindQueryDone(a.refreshMainWindow)
	ui.BindStatusText(func(text string) {
		if a.tip != nil {
			a.tip.Set(text)
		}
	})

	mygo.App.OnSecondInstance(func(args []string, _ string) {
		if secondInstanceBackground(args) {
			return
		}
		a.openMain()
	})
	mygo.App.OnActivate(func(hasVisibleWindows bool) {
		if !hasVisibleWindows {
			a.openMain()
		}
	})
	mygo.App.OnWindowAllClosed(func() {})
	mygo.App.OnBeforeQuit(func(*mygo.QuitEvent) {
		a.stopOnce.Do(func() { close(a.stop) })
		if a.cancel != nil {
			a.cancel()
		}
		if a.tray != nil {
			a.tray.Remove()
		}
	})

	return ui.Run(func() {
		tray, trayErr := ui.NewTray(desktop.AppName)
		if trayErr != nil {
			ui.ShowError(desktop.AppName, "菜单栏图标创建失败："+trayErr.Error())
			tray = &ui.Tray{}
		}
		a.tray = tray
		a.tip = ui.NewTipSetter(tray)
		tray.OnClick(a.openMain)
		tray.OnRightClick(func() {
			tray.PopupMenu(a.buildMenu(), a.handleCommand)
		})
		if loadErr != nil {
			a.tip.Set("配置损坏，已使用默认值：" + loadErr.Error())
		}

		a.engine = desktop.NewEngine(deps, campusDeps, a.tray, a.currentSettings, func(st desktop.Status) {
			ui.PostStatus(a.wnd, desktop.FormatStatus(st))
			ui.PostTrigger(a.wnd, ui.WM_QUERY_DONE)
		})

		go a.engine.Run(ctx, a.stop, func(error) {
			ui.PostTrigger(a.wnd, ui.WM_QUERY_DONE)
		})
		go a.bootstrapTimetable()
		go a.loadCachedGradesSnapshot()
		go a.loadCachedTenSkillsSnapshot()
		go a.loadCachedLibrarySnapshot()
		if a.currentSettings().AutoUpdateCheck {
			go a.startUpdateCheck(false)
		}

		background := backgroundStartup() || mygo.App.WasOpenedAtLogin()
		if !background {
			a.openMain()
			if strings.TrimSpace(a.currentSettings().StudentID) == "" {
				a.openSettings()
			}
		}
	})
}

func secondInstanceBackground(args []string) bool {
	for _, arg := range args {
		if arg == "--background" {
			return true
		}
	}
	return false
}
