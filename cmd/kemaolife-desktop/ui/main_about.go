//go:build windows

package ui

import (
	"github.com/egoist/mygo"
	myui "github.com/egoist/mygo/ui"
)

const (
	aboutRepoURL     = "https://github.com/EchoPing07/kemaolife"
	aboutReleasesURL = "https://github.com/EchoPing07/kemaolife/releases"
	aboutQQGroupURL  = "https://qm.qq.com/q/rf4PfFM5RA"
)

func (w *mainWindow) paintAbout(c *myui.Context) {
	tk := tokens(c)
	ver := mainTextOr(w.state.Version, "开发版")

	myui.Column(c).Fill().Children(func() {
		w.paintInsetHeader(c, []BreadcrumbItem{
			{Label: "系统"},
			{Label: "关于"},
		}, nil)

		myui.Scroll(c.Key("about-scroll")).Grow(1).Height(0).FillWidth().Padding(24, 28, 28, 28).Children(func() {
			// 居中 max-w-2xl (672px) 容器
			myui.Row(c).FillWidth().Justify(myui.Center).Children(func() {
				myui.Column(c).FillWidth().MaxWidth(672).Gap(16).Children(func() {
					// 品牌标识与版本更新主卡
					uiCard(c).FillWidth().Padding(20, 22).Gap(14).Children(func() {
						myui.Row(c).FillWidth().AlignItems(myui.Center).Gap(14).Children(func() {
							myui.Box(c).Size(48, 48).Radius(radiusLg).Center().
								Background(tk.Muted).Shrink(0).Children(func() {
								if img := appTitleBarIcon(); img != nil {
									myui.Image(c, img).Size(30, 30)
								} else {
									myui.Icon(c, mainIcons.app).FontSize(22).TextColor(tk.Foreground)
								}
							})

							myui.Column(c).Grow(1).MinWidth(0).Gap(4).Children(func() {
								myui.Row(c).AlignItems(myui.Center).Gap(8).Wrap().Children(func() {
									myui.Text(c, "科贸生活").FontSize(18).FontWeight(600).
										TextColor(tk.Foreground).SingleLine()
									uiBadge(c, ver, ToneDefault)
								})
								myui.Text(c, "课表查询 · 宿舍电费 · 校园网认证 · 原生 Windows 桌面端").
									FontSize(13).TextColor(tk.MutedForeground)
								myui.Text(c, "非学校官方产品 · 仅查询本人数据 · 凭据经 Windows DPAPI 本地加密").
									FontSize(11).TextColor(tk.MutedForeground)
							})

							label := "检查更新"
							if w.state.UpdateChecking {
								label = "检查中…"
							}
							if uiButton(c, "about-check-update", label, ButtonOpts{
								Variant:  BtnPrimary,
								Icon:     mainIcons.update,
								Loading:  w.state.UpdateChecking,
								Disabled: w.state.UpdateChecking,
							}).Clicked() && w.handler.OnCheckUpdate != nil {
								w.handler.OnCheckUpdate()
							}
						})

						if w.state.UpdateHint != "" {
							uiSeparator(c)
							uiAlert(c, ToneDefault, mainIcons.info, "", w.state.UpdateHint)
						}
					})

					// 扁平 border-b 链接表 Card
					myui.Column(c).FillWidth().Gap(8).Children(func() {
						uiSectionTitle(c, "项目与交流", "")
						linkCard := myui.Column(c).FillWidth().Radius(radiusLg).Background(tk.Card).
							Border(1, tk.CardRing).Clip()
						applyCardElevation(linkCard, tk)
						linkCard.Children(func() {
							w.aboutLinkRow(c, "about-repo", mainIcons.github, "开源仓库", "github.com/EchoPing07/kemaolife", "打开仓库", aboutRepoURL, true)
							w.aboutLinkRow(c, "about-releases", mainIcons.tag, "版本发布", "从 GitHub Releases 查看更新说明与安装包", "查看发布", aboutReleasesURL, true)
							w.aboutLinkRow(c, "about-qq", mainIcons.usersGroup, "QQ 交流群", "群号 1126474633 · 请勿在群内发送学号、密码或课表快照", "加入群聊", aboutQQGroupURL, false)
						})
					})

					// 许可与隐私说明 Card
					myui.Column(c).FillWidth().Gap(8).Children(func() {
						uiSectionTitle(c, "许可与说明", "")
						infoCard := myui.Column(c).FillWidth().Radius(radiusLg).Background(tk.Card).
							Border(1, tk.CardRing).Clip()
						applyCardElevation(infoCard, tk)
						infoCard.Children(func() {
							aboutInfoRow(c, mainIcons.scale, "开源许可", "MIT License · 欢迎提交 Issue 与 Pull Request", "MIT", true)
							aboutInfoRow(c, mainIcons.shield, "隐私边界", "仅查询本人数据，不上传凭据或课表快照；本机配置与快照均通过 Windows DPAPI 加密", "仅本地", false)
						})
					})
				})
			})
		})
	})
}

func (w *mainWindow) aboutLinkRow(c *myui.Context, key string, icon *myui.SVG, title, desc, btnLabel, url string, hasBorder bool) {
	tk := tokens(c)
	row := myui.Row(c).FillWidth().MinHeight(54).Padding(12, 18).Gap(14).AlignItems(myui.Center)
	if hasBorder {
		row.BorderWidth(0, 0, 1, 0).BorderColor(tk.Border)
	}
	if row.Hovered() {
		row.Background(tk.TableRowHover)
	}
	row.Children(func() {
		myui.Icon(c, icon).FontSize(16).TextColor(tk.MutedForeground).Shrink(0)
		myui.Column(c).Grow(1).MinWidth(0).Gap(2).Children(func() {
			myui.Text(c, title).FontSize(13).FontWeight(500).TextColor(tk.Foreground).SingleLine().Ellipsis("…")
			myui.Text(c, desc).FontSize(12).TextColor(tk.MutedForeground)
		})
		if uiButton(c, key, btnLabel, ButtonOpts{
			Variant: BtnOutline,
			Size:    SizeSm,
			Icon:    mainIcons.externalLink,
		}).Clicked() {
			w.openExternalURL(url)
		}
	})
}

func aboutInfoRow(c *myui.Context, icon *myui.SVG, title, desc, badgeLabel string, hasBorder bool) {
	tk := tokens(c)
	row := myui.Row(c).FillWidth().MinHeight(54).Padding(12, 18).Gap(14).AlignItems(myui.Center)
	if hasBorder {
		row.BorderWidth(0, 0, 1, 0).BorderColor(tk.Border)
	}
	row.Children(func() {
		myui.Icon(c, icon).FontSize(16).TextColor(tk.MutedForeground).Shrink(0)
		myui.Column(c).Grow(1).MinWidth(0).Gap(2).Children(func() {
			myui.Text(c, title).FontSize(13).FontWeight(500).TextColor(tk.Foreground).SingleLine().Ellipsis("…")
			myui.Text(c, desc).FontSize(12).TextColor(tk.MutedForeground)
		})
		uiBadge(c, badgeLabel, ToneOutline)
	})
}

func (w *mainWindow) openExternalURL(url string) {
	if w.handler.OnOpenURL != nil {
		w.handler.OnOpenURL(url)
		return
	}
	go func() {
		_ = mygo.Shell.OpenExternal(url)
	}()
}
