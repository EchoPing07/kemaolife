//go:build windows || darwin

package ui

import (
	"fmt"

	myui "github.com/egoist/mygo/ui"
)

// BreadcrumbItem 定义 InsetHeader 面包屑条目。
type BreadcrumbItem struct {
	Label       string
	OnClick     func()
	AccessLabel string
}

type navItem struct {
	page int
	name string
	icon *myui.SVG
}

type navGroup struct {
	label string
	items []navItem
}

var sidebarNavGroups = []navGroup{
	{
		label: "概览",
		items: []navItem{
			{mainPageHome, "首页", mainIcons.home},
			{mainPageTimetable, "课表", mainIcons.calendar},
		},
	},
	{
		label: "学业",
		items: []navItem{
			{mainPageAcademic, "教务", mainIcons.app},
		},
	},
	{
		label: "资源",
		items: []navItem{
			{mainPageLibrary, "图书馆", mainIcons.books},
			{mainPageElectricity, "电费", mainIcons.electricity},
			{mainPageCampus, "校园网", mainIcons.network},
		},
	},
	{
		label: "系统",
		items: []navItem{
			{mainPageSettings, "设置", mainIcons.settings},
			{mainPageAbout, "关于", mainIcons.info},
		},
	},
}

// paintSidebar 渲染 sidebar-07 风格分组侧栏（Header 品牌 + 4 组导航）。
func (w *mainWindow) paintSidebar(c *myui.Context) {
	tk := tokens(c)
	padX := float32(10)
	if w.sidebarCompact {
		padX = 8
	}

	myui.Column(c).Width(w.sidebarWidth()).Shrink(0).FillHeight().
		Background(tk.Sidebar).Children(func() {
		// SidebarHeader：与 InsetHeader 等高（48px），承载品牌标识并作为窗口拖拽区。
		leftPad := sidebarHeaderLeftPad(c, padX)
		header := myui.Row(c).FillWidth().Height(titleBarDefaultH).Padding(0, padX, 0, leftPad).
			AlignItems(myui.Center).Gap(8).DragWindow()
		if w.sidebarCompact && leftPad == padX {
			header.Justify(myui.Center)
		}
		header.Children(func() {
			if !sidebarShowsBrand(w.sidebarCompact, c) {
				return
			}
			iconColor := tk.Foreground
			if !c.WindowActive() {
				iconColor = tk.MutedForeground
			}
			brandBox := myui.Box(c).Size(28, 28).Radius(radiusSm).Center().
				Background(tk.Card).Border(1, tk.CardRing).Shrink(0)
			applyControlElevation(brandBox, tk)
			brandBox.Children(func() {
				if img := appTitleBarIcon(); img != nil {
					el := myui.Image(c, img).Size(19, 19)
					if !c.WindowActive() {
						el.Opacity(0.65)
					}
				} else {
					myui.Icon(c, mainIcons.app).FontSize(15).TextColor(iconColor)
				}
			})
			if !w.sidebarCompact {
				myui.Text(c, "科贸生活").FontSize(13).FontWeight(600).TextColor(iconColor).
					SingleLine().Ellipsis("…").Grow(1).MinWidth(0)
			}
		})

		// 分组导航区：内容超出小窗口高度时允许纵向滚动。
		myui.Scroll(c.Key("sidebar-nav-scroll")).Grow(1).Height(0).FillWidth().
			Padding(4, padX, 8, padX).Gap(10).Children(func() {
			for gi, group := range sidebarNavGroups {
				if w.sidebarCompact {
					if gi > 0 {
						myui.Box(c).Height(1).FillWidth().Background(tk.Border).Margin(0, 4)
					}
				} else {
					myui.Text(c, group.label).FontSize(11).FontWeight(500).
						TextColor(tk.MutedForeground).Padding(4, 8, 2, 8).SingleLine()
				}
				myui.Column(c).FillWidth().Gap(2).Children(func() {
					for _, item := range group.items {
						w.paintNavButton(c, item, tk)
					}
				})
			}
		})
	})
}

func (w *mainWindow) paintNavButton(c *myui.Context, item navItem, tk uiTokens) {
	active := w.page == item.page
	button := myui.ButtonBase(c.Key(item.name)).FillWidth().Height(34).Radius(radiusSm).
		AlignItems(myui.Center).Label(item.name).
		FocusRing(true).FocusRingColor(tk.Ring.Alpha(0.28)).FocusRingOffset(-1)
	if w.sidebarCompact {
		button.Padding(0, 0).Justify(myui.Center).Tooltip(item.name)
	} else {
		button.Padding(0, 10).Gap(9).Justify(myui.Start)
	}

	iconColor := tk.MutedForeground
	textColor := tk.MutedForeground
	switch {
	case active:
		button.Background(tk.Card).Border(1, tk.CardRing)
		applyControlElevation(button, tk)
		iconColor = tk.AccentForeground
		textColor = tk.AccentForeground
		if !c.WindowActive() {
			iconColor = tk.MutedForeground
			textColor = tk.MutedForeground
		}
	case button.Pressed():
		button.Background(tk.AccentPressed)
		iconColor = tk.Foreground
		textColor = tk.Foreground
	case button.Hovered():
		button.Background(tk.Accent)
		iconColor = tk.Foreground
		textColor = tk.Foreground
	}

	button.Children(func() {
		myui.Icon(c, item.icon).FontSize(16).TextColor(iconColor).Shrink(0)
		if !w.sidebarCompact {
			lbl := myui.Text(c, item.name).FontSize(13).TextColor(textColor).
				SingleLine().Ellipsis("…")
			if active {
				lbl.FontWeight(600)
			} else {
				lbl.FontWeight(500)
			}
		}
	})

	if button.Clicked() {
		w.navigateToPage(item.page)
	}
}

// paintInsetHeader 渲染 SidebarInset 顶部 48px 一体化顶栏：
// PanelLeft 折叠按钮 | 竖 Separator | 面包屑 | 弹性 DragWindow 空白 | trailing + 系统控制按钮安全区。
func (w *mainWindow) paintInsetHeader(c *myui.Context, crumbs []BreadcrumbItem, trailing func()) {
	tk := tokens(c)
	bar := c.TitleBar()
	headerH := maxFloat(bar.Height, titleBarDefaultH)

	// 折叠态侧栏隐藏了品牌文字，在面包屑首位补「科贸生活」保证品牌始终可见且兼容既有测试。
	displayCrumbs := crumbs
	if w.sidebarCompact && (len(crumbs) == 0 || crumbs[0].Label != "科贸生活") {
		displayCrumbs = make([]BreadcrumbItem, 0, len(crumbs)+1)
		displayCrumbs = append(displayCrumbs, BreadcrumbItem{
			Label:       "科贸生活",
			AccessLabel: "返回首页",
			OnClick:     func() { w.navigateToPage(mainPageHome) },
		})
		displayCrumbs = append(displayCrumbs, crumbs...)
	}

	rightPad := float32(10)
	if bar.Right > 0 {
		rightPad = bar.Right + 12
	}

	myui.Row(c).FillWidth().Height(headerH).Shrink(0).
		Padding(0, rightPad, 0, 12).AlignItems(myui.Center).Gap(8).
		Background(tk.Background).BorderWidth(0, 0, 1, 0).BorderColor(tk.Border).
		Children(func() {
			toggleTip := "折叠导航栏"
			if w.sidebarCompact {
				toggleTip = "展开导航栏"
			}
			if uiIconButton(c, "sidebar-toggle", mainIcons.panelLeft, toggleTip, BtnGhost, SizeSm).Clicked() {
				w.sidebarCompact = !w.sidebarCompact
			}

			myui.Box(c).Width(1).Height(16).Background(tk.Border).Shrink(0)

			// 面包屑导航（允许在窄宽下收缩省略，不挤出右侧操作区）
			myui.Row(c).Shrink(1).MinWidth(0).AlignItems(myui.Center).Gap(4).Children(func() {
				lastIdx := len(displayCrumbs) - 1
				for i, item := range displayCrumbs {
					item := item
					isLast := i == lastIdx
					if i > 0 {
						myui.Icon(c, mainIcons.chevronRight).FontSize(13).TextColor(tk.MutedForeground).Shrink(0)
					}
					if item.OnClick != nil && !isLast {
						access := item.AccessLabel
						if access == "" {
							access = item.Label
						}
						btn := myui.ButtonBase(c.Key(fmt.Sprintf("crumb-%d-%s", i, item.Label))).
							Height(26).Padding(0, 8).Radius(radiusFull).Center().Shrink(0).
							Label(access).Tooltip(access).
							FocusRing(true).FocusRingColor(tk.Ring.Alpha(0.28)).FocusRingOffset(0)
						fg := tk.MutedForeground
						if btn.Pressed() {
							btn.Background(tk.AccentPressed)
							fg = tk.Foreground
						} else if btn.Hovered() {
							btn.Background(tk.Accent)
							fg = tk.Foreground
						}
						btn.Children(func() {
							myui.Text(c, item.Label).FontSize(13).FontWeight(500).TextColor(fg).SingleLine()
						})
						if btn.Clicked() {
							item.OnClick()
						}
					} else {
						txt := myui.Text(c, item.Label).FontSize(13).SingleLine().Ellipsis("…")
						if isLast {
							txt.FontWeight(600).TextColor(tk.Foreground).MinWidth(0)
						} else {
							txt.FontWeight(400).TextColor(tk.MutedForeground).Shrink(0)
						}
						if item.Label != "" {
							txt.Tooltip(item.Label)
						}
					}
				}
			})

			// 弹性拖拽区域：把面包屑与右侧动作隔开，提供稳定窗口拖动热区。
			myui.Box(c).Grow(1).MinWidth(16).FillHeight().DragWindow()

			if trailing != nil {
				myui.Row(c).Shrink(0).AlignItems(myui.Center).Gap(8).Children(trailing)
			}

			// Windows 隐藏系统按钮后，在顶栏右侧渲染圆形窗口控制按钮；macOS 保留交通灯。
			if desktopUsesCustomWindowControls() && bar.Right == 0 {
				if trailing != nil {
					myui.Box(c).Width(1).Height(16).Background(tk.Border).Margin(0, 2).Shrink(0)
				}
				w.paintWindowControls(c)
			}
		})
}

func (w *mainWindow) paintWindowControls(c *myui.Context) {
	tk := tokens(c)
	inactive := !c.WindowActive()

	renderCtrl := func(key string, icon *myui.SVG, label, tip string, isClose, isMaximize bool, onClick func()) {
		btn := myui.ButtonBase(c.Key(key)).Size(28, 28).Radius(radiusFull).Center().Shrink(0).
			Label(label).Tooltip(tip).
			FocusRing(true).FocusRingColor(tk.Ring.Alpha(0.28)).FocusRingOffset(1)
		if isMaximize {
			btn.MaximizeButton()
		}
		fg := tk.MutedForeground
		if inactive {
			fg = tk.MutedForeground.Alpha(0.6)
		}
		switch {
		case btn.Pressed():
			if isClose {
				btn.Background(tk.DestructiveHover)
				fg = tk.DestructiveForeground
			} else {
				btn.Background(tk.AccentPressed)
				fg = tk.Foreground
			}
		case btn.Hovered():
			if isClose {
				btn.Background(tk.Destructive)
				fg = tk.DestructiveForeground
			} else {
				btn.Background(tk.Accent)
				fg = tk.Foreground
			}
		}
		btn.Children(func() {
			myui.Icon(c, icon).FontSize(14).TextColor(fg)
		})
		if btn.Clicked() && onClick != nil {
			onClick()
		}
	}

	myui.Row(c).Shrink(0).AlignItems(myui.Center).Gap(4).Children(func() {
		renderCtrl("win-minimize", mainIcons.winMinimize, "最小化窗口", "最小化", false, false, func() {
			if w.native != nil {
				w.native.Minimize()
			}
		})
		maxIcon := mainIcons.winMaximize
		maxLabel := "最大化窗口"
		maxTip := "最大化"
		if w.maximized {
			maxIcon = mainIcons.winRestore
			maxLabel = "恢复窗口"
			maxTip = "向下还原"
		}
		renderCtrl("win-maximize", maxIcon, maxLabel, maxTip, false, true, func() {
			if w.native != nil {
				w.native.ToggleMaximize()
			}
		})
		renderCtrl("win-close", mainIcons.close, "关闭窗口", "隐藏到托盘", true, false, func() {
			if w.native != nil {
				w.native.Close()
			}
		})
	})
}

func (w *mainWindow) navigateToPage(page int) {
	w.page = page
	if page == mainPageAcademic {
		w.academicSubPage = academicSubOverview
	}
	w.courseDialogOpen = false
	w.gradeDialogOpen = false
	w.tenSkillsDialogOpen = false
	w.closeLibraryDialogs()
	if page == mainPageLibrary {
		w.onEnterLibraryPage()
	}
}
