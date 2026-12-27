//go:build windows || darwin || linux

package ui

import (
	"github.com/EchoPing07/kemaolife/internal/core/model"
	myui "github.com/egoist/mygo/ui"
)

func (w *mainWindow) paintCampus(c *myui.Context) {
	tk := tokens(c)
	ready := !w.state.CampusLoading && !w.state.Refreshing
	isOffline := w.state.Campus.State == model.CampusOffline
	isOnline := w.state.Campus.State == model.CampusOnline
	canAuthenticate := ready && !isOffline
	stateColor := campusStateColor(c, w.state.Campus.State)
	windowW, _ := c.Size()
	contentW := windowW - w.sidebarWidth() - 56
	compactActions := contentW < 720

	// 按钮语义按当前网络状态反转：
	// 在线时弱化「登录校园网」，以「下线」(Secondary) 为主操作；
	// 离线/不在校园网时禁用三动作，将「立即探测」升为 Primary。
	probeVariant := BtnOutline
	loginVariant := BtnPrimary
	logoutVariant := BtnOutline
	if isOffline {
		probeVariant = BtnPrimary
		loginVariant = BtnOutline
	} else if isOnline {
		loginVariant = BtnOutline
		logoutVariant = BtnSecondary
	}

	myui.Column(c).Fill().Children(func() {
		w.paintInsetHeader(c, []BreadcrumbItem{
			{Label: "资源"},
			{Label: "校园网"},
		}, func() {
			if uiButton(c, "campus-refresh", "立即探测", ButtonOpts{
				Variant:  probeVariant,
				Size:     SizeSm,
				Icon:     mainIcons.refresh,
				Disabled: !ready,
				Loading:  w.state.CampusLoading,
			}).Clicked() {
				w.campusAction("refresh")
			}
		})

		myui.Scroll(c.Key("campus-scroll")).Grow(1).Height(0).FillWidth().Padding(20, 28, 24, 28).Children(func() {
			myui.Column(c).FillWidth().Gap(16).Children(func() {
				// 认证状态主卡
				uiCard(c).FillWidth().Padding(18, 20).Gap(14).Children(func() {
					renderActions := func() {
						myui.Row(c).Gap(8).AlignItems(myui.Center).Wrap().Shrink(0).Children(func() {
							if !w.state.AutoMode {
								if uiButton(c, "campus-login", "登录校园网", ButtonOpts{
									Variant:  loginVariant,
									Disabled: !canAuthenticate,
								}).Clicked() {
									w.campusAction("login")
								}
								if uiButton(c, "campus-logout", "下线", ButtonOpts{
									Variant:  logoutVariant,
									Disabled: !canAuthenticate,
								}).Clicked() {
									w.campusAction("logout")
								}
							}
							if uiButton(c, "campus-relogin", "重登", ButtonOpts{
								Variant:  BtnOutline,
								Disabled: !canAuthenticate,
							}).Clicked() {
								w.campusAction("relogin")
							}
						})
					}

					myui.Row(c).FillWidth().AlignItems(myui.Center).Gap(14).Children(func() {
						myui.Box(c).Size(42, 42).Radius(radiusFull).Center().
							Background(tk.Muted).Shrink(0).Children(func() {
							myui.Icon(c, mainIcons.network).FontSize(18).TextColor(tk.Foreground)
						})
						myui.Column(c).Grow(1).MinWidth(0).Gap(4).Children(func() {
							myui.Row(c).AlignItems(myui.Center).Gap(8).Wrap().Children(func() {
								myui.Box(c).Size(8, 8).Radius(4).Background(stateColor).Shrink(0)
								myui.Text(c, mainStateLabel(w.state.Campus.State)).FontSize(18).FontWeight(600).
									TextColor(tk.Foreground).SingleLine()
								uiBadge(c, mainBoolText(w.state.AutoMode, "自动模式", "手动模式"), ToneDefault)
							})
							checked := "检查时间：" + mainTextOr(mainTimeText(w.state.Campus.CheckedAt), "尚未检查")
							myui.Text(c, checked).FontSize(12).TextColor(tk.MutedForeground).
								FontFeatures("tnum").SingleLine().Ellipsis("…").Tooltip(checked)
						})
						if !compactActions {
							renderActions()
						}
					})

					if compactActions {
						myui.Row(c).FillWidth().Padding(0, 0, 0, 54).Children(renderActions)
					}

					if w.state.CampusLoading || w.state.CampusError != "" || w.state.CampusAutoSkipped {
						uiSeparator(c)
						uiLoadingBanner(c, w.state.CampusLoading, "正在执行，请稍候…")
						if !w.state.CampusLoading {
							uiErrorBanner(c, w.state.CampusError)
							if w.state.CampusError == "" && w.state.CampusAutoSkipped {
								uiAlert(c, ToneDefault, mainIcons.info, "", "自动认证已跳过：当前出口非有线")
							}
						}
					}
				})

				// 当前认证行为说明卡
				modeDesc := "全手动认证，不在后台自动登录。账号、认证与轮询选项在设置中修改。"
				if w.state.AutoMode {
					modeDesc = "未认证时按轮询策略自动登录。仅有线限制与独立凭据在设置中修改。"
				}
				uiCard(c).FillWidth().Padding(6, 18).Gap(0).Children(func() {
					uiFieldHorizontal(c, mainIcons.shield, "当前认证行为", modeDesc, func() {
						if uiButton(c, "campus-to-settings", "认证设置", ButtonOpts{
							Variant: BtnOutline,
							Size:    SizeSm,
						}).Clicked() {
							w.navigateToPage(mainPageSettings)
						}
					})
				})

				// 3 列紧凑状态图例卡
				myui.Column(c).FillWidth().Gap(8).Children(func() {
					uiSectionTitle(c, "状态说明", "")
					myui.Row(c).FillWidth().Gap(10).AlignItems(myui.Stretch).Children(func() {
						campusLegendCard(c, model.CampusOnline, "已认证，可以访问网络")
						campusLegendCard(c, model.CampusUnauth, "在校园网内，但尚未认证")
						campusLegendCard(c, model.CampusOffline, "不在校园网或探测失败")
					})
					myui.Text(c, "探测失败归为「不在校园网」是正常状态，不进行失败退避。").
						FontSize(11).TextColor(tk.MutedForeground).Padding(2, 0, 0, 2)
				})
			})
		})
	})
}

func campusLegendCard(c *myui.Context, state model.CampusState, detail string) {
	tk := tokens(c)
	uiCardCompact(c).Grow(1).MinWidth(0).Padding(12, 14).Gap(4).Children(func() {
		myui.Row(c).AlignItems(myui.Center).Gap(7).Children(func() {
			myui.Box(c).Size(7, 7).Radius(4).Background(campusStateColor(c, state)).Shrink(0)
			myui.Text(c, mainStateLabel(state)).FontSize(13).FontWeight(600).
				TextColor(tk.Foreground).SingleLine().Ellipsis("…")
		})
		myui.Text(c, detail).FontSize(12).TextColor(tk.MutedForeground)
	})
}

func (w *mainWindow) campusAction(action string) {
	if w.handler.OnCampusAction != nil {
		w.handler.OnCampusAction(action)
	}
}
