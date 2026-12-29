//go:build windows || darwin || linux

package ui

import (
	"strconv"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/desktop"
	myui "github.com/egoist/mygo/ui"
)

var (
	themeModeValues           = []string{desktop.ThemeSystem, desktop.ThemeLight, desktop.ThemeDark}
	electricityProviderValues = []string{model.ElectricityProviderWanxiao, model.ElectricityProviderQydkcz}
	settingsAnchorLabels      = []string{"通用与外观", "账号与服务", "课表与显示", "轮询与提醒"}
)

func themeModeIndex(mode string) int {
	norm := desktop.NormalizeThemeMode(mode)
	for i, v := range themeModeValues {
		if v == norm {
			return i
		}
	}
	return 0
}

func electricityProviderIndex(provider string) int {
	if desktop.NormalizeElectricityProvider(provider) == model.ElectricityProviderQydkcz {
		return 1
	}
	return 0
}

func (w *mainWindow) setSettingsForm(form desktop.SettingsForm) {
	w.settingsBase = form
	w.settings = desktop.SettingsResult{
		StudentID:               form.StudentID,
		CustomerCode:            form.CustomerCode,
		ElectricityProvider:     desktop.NormalizeElectricityProvider(form.ElectricityProvider),
		ElectricitySeparateAuth: form.ElectricitySeparateAuth,
		ElectricityStudentID:    form.ElectricityStudentID,
		ElectricityRoom:         form.ElectricityRoom,
		ElectricityWechatID:     form.ElectricityWechatID,
		LibraryUser:             form.LibraryUser,
		CampusUser:              form.CampusUser,
		CampusFingerprint:       form.CampusFingerprint,
		AutoMode:                form.AutoMode,
		WiredOnly:               form.WiredOnly,
		AutoStart:               form.AutoStart,
		AutoUpdateCheck:         form.AutoUpdateCheck,
		ThemeMode:               desktop.NormalizeThemeMode(form.ThemeMode),
		OptimizeLocationDisplay: form.OptimizeLocationDisplay,
		PrefixLocationAt:        form.PrefixLocationAt,
		HideTimetableOverflow:   form.HideTimetableOverflow,
		PollSeconds:             strconv.Itoa(form.PollSeconds),
		CampusProbeSecs:         strconv.Itoa(form.CampusProbeSecs),
		BalanceThreshold:        form.BalanceThreshold,
		DaysThreshold:           strconv.Itoa(form.DaysThreshold),
		QuietFrom:               strconv.Itoa(form.QuietFrom),
		QuietTo:                 strconv.Itoa(form.QuietTo),
	}
	// 密码始终为空：留空表示保留已保存凭据。
	w.settings.EduPassword = ""
	w.settings.ElectricityPassword = ""
	w.settings.LibraryPassword = ""
	w.settings.CampusPassword = ""
	w.settingsDirty = false
	w.settingsHint = ""
}

func (w *mainWindow) paintSettings(c *myui.Context) {
	tk := tokens(c)
	windowW, _ := c.Size()
	navW := float32(164)
	if windowW < 920 {
		navW = 136
	}
	twoCol := windowW >= 980
	isQydkcz := desktop.NormalizeElectricityProvider(w.settings.ElectricityProvider) == model.ElectricityProviderQydkcz

	myui.Column(c).Fill().Children(func() {
		w.paintInsetHeader(c, []BreadcrumbItem{
			{Label: "系统"},
			{Label: "设置"},
		}, nil)

		// 主体双栏：左锚点导航 + 右充裕内边距单滚全量表单（绝不 0px 贴边，且保留全部测试节点）。
		myui.Row(c).Grow(1).Height(0).FillWidth().AlignItems(myui.Stretch).Children(func() {
			// 左锚点导航。
			myui.Column(c).Width(navW).Shrink(0).FillHeight().Padding(16, 12).Gap(2).
				BorderWidth(0, 1, 0, 0).BorderColor(tk.Border).Children(func() {
				for i, label := range settingsAnchorLabels {
					i := i
					active := w.settingsSection == i
					btn := myui.ButtonBase(c.Key("settings-nav-"+strconv.Itoa(i))).
						FillWidth().Height(34).Padding(0, 12).Radius(radiusSm).
						AlignItems(myui.Center).Justify(myui.Start)
					fg := tk.MutedForeground
					if active {
						btn.Background(tk.Card).Border(1, tk.CardRing)
						applyControlElevation(btn, tk)
						fg = tk.Foreground
					} else if btn.Hovered() {
						btn.Background(tk.Accent)
						fg = tk.Foreground
					}
					btn.Children(func() {
						txt := myui.Text(c, label).FontSize(13).TextColor(fg).SingleLine().Ellipsis("…")
						if active {
							txt.FontWeight(500)
						}
					})
					if btn.Clicked() {
						w.settingsSection = i
						w.settingsJumpTo = i
					}
				}
			})

			// 右栏单滚容器，内边距 Padding(18, 28, 28, 28)。
			myui.Scroll(c.Key("settings-scroll")).Grow(1).FillHeight().MinWidth(0).
				TrackScroll(&w.settingsScroll).Padding(18, 28, 28, 28).Children(func() {
				myui.Column(c).FillWidth().MaxWidth(820).Gap(20).Children(func() {
					// 0. 通用与外观
					w.paintSettingsSection(c, 0, "通用与外观", "外观主题、开机自启与更新检查", func() {
						uiFieldGroup(c, 12).Children(func() {
							themeIdx := themeModeIndex(w.settings.ThemeMode)
							uiField(c, "应用主题", settingsThemeDescription(), func() {
								myui.Row(c).FillWidth().AlignItems(myui.Center).Children(func() {
									if uiSegmented(c, "theme-mode", &themeIdx, "跟随系统", "浅色", "深色").Label("应用主题").Changed() {
										w.settings.ThemeMode = themeModeValues[themeIdx]
										w.settingsDirty = true
										w.settingsHint = ""
									}
								})
							})
							settingsResponsivePair(c, twoCol, func() {
								w.settingsSwitchRow(c, "auto-start", "开机登录时自启动一次", settingsAutoStartDescription(), &w.settings.AutoStart)
							}, func() {
								w.settingsSwitchRow(c, "auto-update", "启动时自动检查更新", "仅查询公开 Releases 版本号，不自动下载或安装", &w.settings.AutoUpdateCheck)
							})
						})
					})

					uiSeparator(c)

					// 1. 账号与服务
					w.paintSettingsSection(c, 1, "账号与服务", "教务、电费楼栋、图书馆与校园网独立凭据", func() {
						uiFieldGroup(c, 12).Children(func() {
							myui.Text(c, "教务与电费").FontSize(13).FontWeight(600).TextColor(tk.Foreground)

							settingsResponsivePair(c, twoCol, func() {
								w.settingsTextField(c, "student-id", "学号", "用于课表、成绩、空教室、十项全能，以及继承模式下的电费查询", &w.settings.StudentID, "请输入学号", false, false)
							}, func() {
								w.settingsTextField(c, "edu-password", "教务密码", "用于教务同步（7–10 栋继承时同用），留空保持已保存密码不变", &w.settings.EduPassword, "留空保持不变", true, false)
							})

							providerIdx := electricityProviderIndex(w.settings.ElectricityProvider)
							uiField(c, "电费楼栋", "按宿舍楼栋选择电费系统；切换楼栋会清理旧电费会话与缓存", func() {
								myui.Row(c).FillWidth().AlignItems(myui.Center).Children(func() {
									if uiSegmented(c, "electricity-provider", &providerIdx, "1–6 栋 / 11 栋", "7–10 栋").Label("电费楼栋").Changed() {
										w.settings.ElectricityProvider = electricityProviderValues[providerIdx]
										w.settingsDirty = true
										w.settingsHint = ""
									}
								})
							})

							inheritEdu := !w.settings.ElectricitySeparateAuth
							inheritDesc := "默认开启，直接复用上方教务学号；关闭后可单独填写电费学号"
							if isQydkcz {
								inheritDesc = "默认开启，复用上方教务学号与教务密码；关闭后填写独立电费学号与密码，绝不混用"
							}
							w.settingsSwitchRow(c, "electricity-inherit-edu", "继承教务账号与密码", inheritDesc, &inheritEdu)
							if inheritEdu != !w.settings.ElectricitySeparateAuth {
								w.settings.ElectricitySeparateAuth = !inheritEdu
							}

							if w.settings.ElectricitySeparateAuth {
								if isQydkcz {
									settingsResponsivePair(c, twoCol, func() {
										w.settingsTextField(c, "electricity-student-id", "独立电费学号", "仅用于电费查询，不覆盖上方教务学号", &w.settings.ElectricityStudentID, "请输入电费学号", false, false)
									}, func() {
										w.settingsTextField(c, "electricity-password", "独立电费密码", "仅用于 7–10 栋电费认证，绝不混用教务密码；留空保持不变", &w.settings.ElectricityPassword, "留空保持不变", true, false)
									})
								} else {
									w.settingsTextField(c, "electricity-student-id", "独立电费学号", "仅用于电费查询，不覆盖上方教务学号", &w.settings.ElectricityStudentID, "请输入电费学号", false, false)
								}
							}

							if isQydkcz {
								w.settingsTextField(c, "electricity-room", "房间号", "7–10 栋宿舍房间号（格式 <楼栋>-<房间>），本地加密存储；链接含 meterId 时可留空自动补全", &w.settings.ElectricityRoom, "例如 7-1001", false, false)
								w.settingsTextField(c, "electricity-wechat-id", "微信电费凭证", "粘贴微信电费页面链接、openId 或 24 位凭证串（本地 DPAPI 加密存储，链接含 meterId 时可自动补全房间号）", &w.settings.ElectricityWechatID, "粘贴微信电费页面链接", false, false)
							} else {
								w.settingsTextField(c, "customer-code", "学校代码", "留空使用内置默认 3126（仅 1–6 栋 / 11 栋完美校园使用）", &w.settings.CustomerCode, "默认 3126", false, true)
							}

							uiSeparator(c)
							myui.Text(c, "图书馆").FontSize(13).FontWeight(600).TextColor(tk.Foreground)

							settingsResponsivePair(c, twoCol, func() {
								w.settingsTextField(c, "library-user", "图书馆账号", "一般为学号，初始密码通常为身份证后 6 位；与教务账号独立", &w.settings.LibraryUser, "请输入图书馆账号", false, false)
							}, func() {
								w.settingsTextField(c, "library-password", "图书馆密码", "仅用于借阅与个人书架，留空保持已保存密码不变", &w.settings.LibraryPassword, "留空保持不变", true, false)
							})

							probeDesc := "验证当前填写的图书馆账号密码是否可正常登录"
							if strings.TrimSpace(w.state.LibraryProbeHint) != "" {
								probeDesc = w.state.LibraryProbeHint
							}
							uiField(c, "账号连通性", probeDesc, func() {
								myui.Row(c).AlignItems(myui.Center).Wrap().Gap(8).Children(func() {
									if uiButton(c, "library-probe-btn", "测试连接", ButtonOpts{
										Variant:  BtnOutline,
										Size:     SizeMd,
										Disabled: w.state.LibraryProbeLoading,
										Loading:  w.state.LibraryProbeLoading,
									}).Clicked() && w.handler.OnLibraryProbe != nil {
										w.handler.OnLibraryProbe(strings.TrimSpace(w.settings.LibraryUser), w.settings.LibraryPassword)
									}
									if strings.TrimSpace(w.state.LibraryProbeHint) != "" && !w.state.LibraryProbeLoading {
										if w.state.LibraryProbeOK {
											uiBadge(c, "连接正常", ToneSuccess, true)
										} else {
											uiBadge(c, "测试失败", ToneDestructive, true)
										}
									}
								})
							})

							uiSeparator(c)
							myui.Text(c, "校园网认证").FontSize(13).FontWeight(600).TextColor(tk.Foreground)

							settingsResponsivePair(c, twoCol, func() {
								w.settingsTextField(c, "campus-user", "校园网账号", "独立凭据，不复用教务密码", &w.settings.CampusUser, "请输入校园网账号", false, false)
							}, func() {
								w.settingsTextField(c, "campus-password", "校园网密码", "留空保持已保存密码不变", &w.settings.CampusPassword, "留空保持不变", true, false)
							})
							w.settingsTextField(c, "campus-fingerprint", "指纹参数", "可选参数，无特殊需要可留空", &w.settings.CampusFingerprint, "可留空", false, false)
							w.settingsSwitchRow(c, "auto-mode", "未认证时自动登录", "默认手动；开启后每轮电费轮询前自动尝试校园网认证", &w.settings.AutoMode)
							w.settingsSwitchRow(c, "wired-only", "自动认证仅限有线网络", "主出口为 Wi-Fi 时跳过自动前置，避免与宿舍路由器互顶", &w.settings.WiredOnly)
						})
					})

					uiSeparator(c)

					// 2. 课表与显示
					w.paintSettingsSection(c, 2, "课表与显示", "课表网格与今日课节文本展示规则", func() {
						uiFieldGroup(c, 12).Children(func() {
							w.settingsSwitchRow(c, "optimize-location-display", "课室显示优化", "在课表网格与今日课节精简冗长的课室名称，课程详情仍显示完整地点", &w.settings.OptimizeLocationDisplay)
							w.settingsSwitchRow(c, "prefix-location-at", "课室前显示@", "在课表网格与今日课节的课室名称前加上 @ 符号，方便与课程名和教师区分", &w.settings.PrefixLocationAt)
							w.settingsSwitchRow(c, "hide-timetable-overflow", "过长隐藏", "开启后课表网格与今日课节按行数截断过长文本；关闭时完整换行展示", &w.settings.HideTimetableOverflow)
						})
					})

					uiSeparator(c)

					// 3. 轮询与提醒
					w.paintSettingsSection(c, 3, "轮询与提醒", "轮询频率、低电费阈值与静默时段", func() {
						uiFieldGroup(c, 16).Children(func() {
							settingsResponsivePair(c, twoCol, func() {
								w.settingsTextField(c, "poll-seconds", "电费轮询间隔（秒）", "默认 14400 秒（4 小时），低于 600 秒会在保存时钳制", &w.settings.PollSeconds, "14400", false, true)
							}, func() {
								w.settingsTextField(c, "probe-seconds", "校园网探测间隔（秒）", "默认 120 秒，低于 30 秒会在保存时钳制", &w.settings.CampusProbeSecs, "120", false, true)
							})

							settingsResponsivePair(c, twoCol, func() {
								w.settingsTextField(c, "balance-threshold", "余额提醒阈值（度）", "剩余电费低于等于此值时触发系统通知，默认 10 度", &w.settings.BalanceThreshold, "10", false, true)
							}, func() {
								if isQydkcz {
									uiField(c, "可用天数阈值（天）", "预计可用天数阈值仅 1–6/11 栋生效；当前 7–10 栋仅提供实时剩余电量，此项不生效", func() {
										myui.Row(c).FillWidth().AlignItems(myui.Center).Gap(8).Children(func() {
											w.settingsInputControl(c, "days-threshold", &w.settings.DaysThreshold, "3", false, true, true)
											uiBadge(c, "7–10 栋不生效", ToneDefault)
										})
									})
								} else {
									w.settingsTextField(c, "days-threshold", "可用天数阈值（天）", "预计可用天数低于等于此值时触发提醒，默认 3 天（预计可用天数阈值仅 1–6/11 栋生效）", &w.settings.DaysThreshold, "3", false, true)
								}
							})

							uiField(c, "静默时段（时）", "静默时段内不发送通知，也不置位告警标记", func() {
								myui.Row(c).AlignItems(myui.Center).Gap(8).Children(func() {
									w.settingsInputControlWidth(c, "quiet-from", &w.settings.QuietFrom, "23", false, false, 72, true)
									myui.Text(c, "至").FontSize(12).TextColor(tk.MutedForeground)
									w.settingsInputControlWidth(c, "quiet-to", &w.settings.QuietTo, "7", false, false, 72, true)
								})
							})
						})
					})
				})
			})
		})

		// 底部固定实色操作栏。
		myui.Row(c).Shrink(0).FillWidth().Padding(14, 28).Gap(10).AlignItems(myui.Center).
			Background(tk.Background).BorderWidth(1, 0, 0, 0).BorderColor(tk.Border).Children(func() {
			if uiButton(c, "settings-save", "保存", ButtonOpts{
				Variant: BtnPrimary,
				Size:    SizeMd,
			}).Clicked() {
				w.saveSettings()
			}
			if uiButton(c, "settings-revert", "还原", ButtonOpts{
				Variant: BtnOutline,
				Size:    SizeMd,
			}).Clicked() {
				w.setSettingsForm(w.state.SettingsForm)
			}
			if w.settingsDirty {
				uiBadge(c, "有未保存更改", ToneWarning, true)
			}
			hint := w.settingsHint
			if hint == "" {
				hint = w.state.SettingsHint
			}
			if hint != "" {
				myui.Text(c, hint).FontSize(12).TextColor(tk.MutedForeground).Selectable().Grow(1).MinWidth(0).Padding(0, 4)
			}
		})
	})
}

func (w *mainWindow) paintSettingsSection(c *myui.Context, idx int, title, description string, content func()) {
	tk := tokens(c)
	myui.Column(c).FillWidth().Gap(12).Children(func() {
		heading := myui.Column(c.Key("settings-sec-" + strconv.Itoa(idx))).FillWidth().Gap(2).Children(func() {
			myui.Text(c, title).FontSize(16).FontWeight(600).TextColor(tk.Foreground)
			if description != "" {
				myui.Text(c, description).FontSize(12).TextColor(tk.MutedForeground)
			}
		})
		if w.settingsJumpTo == idx {
			heading.ScrollIntoView(myui.ScrollIntoViewOptions{
				Block:     myui.ScrollStart,
				Animation: &myui.Smooth,
			})
			w.settingsJumpTo = -1
		}
		content()
	})
}

func settingsResponsivePair(c *myui.Context, twoCol bool, left, right func()) {
	if twoCol {
		myui.Row(c).FillWidth().Gap(16).AlignItems(myui.Start).Children(func() {
			myui.Column(c).Grow(1).MinWidth(0).Children(left)
			myui.Column(c).Grow(1).MinWidth(0).Children(right)
		})
		return
	}
	myui.Column(c).FillWidth().Gap(14).Children(func() {
		left()
		right()
	})
}

func (w *mainWindow) settingsTextField(c *myui.Context, key, label, desc string, value *string, placeholder string, password, numeric bool) {
	uiField(c, label, desc, func() {
		in := uiInput(c, key, value, InputOpts{
			Placeholder: placeholder,
			Password:    password,
		}).FillWidth()
		if numeric {
			in = in.FontFeatures("tnum")
		}
		if in.Changed() {
			w.settingsDirty = true
			w.settingsHint = ""
		}
	})
}

func (w *mainWindow) settingsInputControl(c *myui.Context, key string, value *string, placeholder string, password, disabled, numeric bool) myui.Element {
	return w.settingsInputControlWidth(c, key, value, placeholder, password, disabled, 104, numeric)
}

func (w *mainWindow) settingsInputControlWidth(c *myui.Context, key string, value *string, placeholder string, password, disabled bool, width float32, numeric bool) myui.Element {
	input := uiInput(c, key, value, InputOpts{
		Placeholder: placeholder,
		Password:    password,
		Disabled:    disabled,
		Width:       width,
	})
	if numeric {
		input = input.FontFeatures("tnum")
	}
	if input.Changed() {
		w.settingsDirty = true
		w.settingsHint = ""
	}
	return input
}

func (w *mainWindow) settingsSwitchRow(c *myui.Context, key, label, desc string, value *bool) {
	prev := *value
	uiFieldSwitch(c, label, desc, value, key)
	if *value != prev {
		w.settingsDirty = true
		w.settingsHint = ""
	}
}

func (w *mainWindow) saveSettings() {
	if w.handler.OnSaveSettings == nil {
		return
	}
	result := w.settings
	result.StudentID = strings.TrimSpace(result.StudentID)
	result.CustomerCode = strings.TrimSpace(result.CustomerCode)
	result.ElectricityProvider = desktop.NormalizeElectricityProvider(result.ElectricityProvider)
	result.ElectricityStudentID = strings.TrimSpace(result.ElectricityStudentID)
	result.ElectricityRoom = strings.TrimSpace(result.ElectricityRoom)
	result.ElectricityWechatID = strings.TrimSpace(result.ElectricityWechatID)
	result.LibraryUser = strings.TrimSpace(result.LibraryUser)
	result.CampusUser = strings.TrimSpace(result.CampusUser)
	result.CampusFingerprint = strings.TrimSpace(result.CampusFingerprint)
	result.ThemeMode = desktop.NormalizeThemeMode(result.ThemeMode)
	result.PollSeconds = strings.TrimSpace(result.PollSeconds)
	result.CampusProbeSecs = strings.TrimSpace(result.CampusProbeSecs)
	result.BalanceThreshold = strings.TrimSpace(result.BalanceThreshold)
	result.DaysThreshold = strings.TrimSpace(result.DaysThreshold)
	result.QuietFrom = strings.TrimSpace(result.QuietFrom)
	result.QuietTo = strings.TrimSpace(result.QuietTo)
	hint, form, saved := w.handler.OnSaveSettings(result)
	w.settingsHint = hint
	if saved {
		w.setSettingsForm(form)
		w.settingsHint = hint
	}
}
