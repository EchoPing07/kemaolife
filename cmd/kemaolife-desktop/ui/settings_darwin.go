//go:build darwin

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
	t := c.Theme()
	p := mainPalette(c)
	myui.Column(c).Fill().Children(func() {
		myui.Column(c).Shrink(0).FillWidth().Padding(22, 28, 12, 28).Children(func() {
			pageHeader(c, "设置", "外观、账号、认证、轮询与提醒；保存后立即生效", nil)
		})

		// 流式贴合内容区全宽，随窗口缩放自适应伸缩，左右与页眉及底栏严格对齐。
		myui.Scroll(c.Key("settings-scroll")).Grow(1).Height(0).FillWidth().Padding(2, 28, 22, 28).Children(func() {
			myui.Column(c).FillWidth().Gap(20).Children(func() {
				settingsGroup(c, "外观", func() {
					themeIdx := themeModeIndex(w.settings.ThemeMode)
					settingsRowCard(c, mainIcons.palette, "应用主题", "选择跟随 macOS 系统外观，或固定使用浅色 / 深色主题", func() {
						if macSegmented(c, "theme-mode", &themeIdx, "跟随系统", "浅色", "深色").Label("应用主题").Changed() {
							w.settings.ThemeMode = themeModeValues[themeIdx]
							w.settingsDirty = true
							w.settingsHint = ""
						}
					})
				})

				isQydkcz := desktop.NormalizeElectricityProvider(w.settings.ElectricityProvider) == model.ElectricityProviderQydkcz

				settingsGroup(c, "教务与电费", func() {
					w.settingsInputRow(c, mainIcons.user, "student-id", "学号", "用于课表、成绩、空教室、十项全能，以及继承模式下的电费查询", &w.settings.StudentID, "请输入学号", false, 240)
					w.settingsInputRow(c, mainIcons.key, "edu-password", "教务密码", "用于课表、成绩、空教室与十项全能同步（7–10 栋继承时同用），留空保持已保存密码不变", &w.settings.EduPassword, "留空保持不变", true, 240)

					providerIdx := electricityProviderIndex(w.settings.ElectricityProvider)
					settingsRowCard(c, mainIcons.electricity, "电费楼栋", "按宿舍楼栋选择电费系统；切换楼栋会清理旧电费会话与缓存", func() {
						if macSegmented(c, "electricity-provider", &providerIdx, "1–6 栋 / 11 栋", "7–10 栋").Label("电费楼栋").Changed() {
							w.settings.ElectricityProvider = electricityProviderValues[providerIdx]
							w.settingsDirty = true
							w.settingsHint = ""
						}
					})

					inheritEdu := !w.settings.ElectricitySeparateAuth
					inheritDesc := "默认开启，直接复用上方教务学号；关闭后可单独填写电费学号"
					if isQydkcz {
						inheritDesc = "默认开启，复用上方教务学号与教务密码；关闭后填写独立电费学号与密码，绝不混用"
					}
					w.settingsSwitchRow(c, mainIcons.user, "electricity-inherit-edu", "继承教务账号与密码", inheritDesc, &inheritEdu)
					if inheritEdu != !w.settings.ElectricitySeparateAuth {
						w.settings.ElectricitySeparateAuth = !inheritEdu
					}

					if w.settings.ElectricitySeparateAuth {
						w.settingsInputRow(c, mainIcons.user, "electricity-student-id", "独立电费学号", "仅用于电费查询，不覆盖上方教务学号", &w.settings.ElectricityStudentID, "请输入电费学号", false, 240)
						if isQydkcz {
							w.settingsInputRow(c, mainIcons.key, "electricity-password", "独立电费密码", "仅用于 7–10 栋电费认证，绝不混用教务密码；留空保持已保存密码不变", &w.settings.ElectricityPassword, "留空保持不变", true, 240)
						}
					}

					if isQydkcz {
						w.settingsInputRow(c, mainIcons.building, "electricity-room", "房间号", "7–10 栋宿舍房间号（格式 <楼栋>-<房间>），保存在本机私有目录，0600 权限", &w.settings.ElectricityRoom, "例如 7-1001", false, 240)
					} else {
						w.settingsInputRow(c, mainIcons.building, "customer-code", "学校代码", "留空使用内置默认 3126（仅 1–6 栋 / 11 栋完美校园使用）", &w.settings.CustomerCode, "默认 3126", false, 240)
					}
				})

				settingsGroup(c, "图书馆", func() {
					w.settingsInputRow(c, mainIcons.books, "library-user", "图书馆账号", "一般为学号，初始密码通常为身份证后 6 位；与教务账号独立", &w.settings.LibraryUser, "请输入图书馆账号", false, 240)
					w.settingsInputRow(c, mainIcons.key, "library-password", "图书馆密码", "仅用于借阅与个人书架，留空保持已保存密码不变", &w.settings.LibraryPassword, "留空保持不变", true, 240)
					probeDesc := "验证当前填写的图书馆账号密码是否可正常登录"
					if strings.TrimSpace(w.state.LibraryProbeHint) != "" {
						probeDesc = w.state.LibraryProbeHint
					}
					settingsRowCard(c, mainIcons.linkCheck, "账号连通性", probeDesc, func() {
						myui.Row(c).AlignItems(myui.Center).Gap(8).Children(func() {
							if strings.TrimSpace(w.state.LibraryProbeHint) != "" && !w.state.LibraryProbeLoading {
								if w.state.LibraryProbeOK {
									mainBadge(c, "连接正常", t.Success, p.successSoft, true)
								} else {
									mainBadge(c, "测试失败", t.Danger, p.dangerSoft, true)
								}
							}
							if macButton(c, "library-probe-btn", "测试连接").
								Disabled(w.state.LibraryProbeLoading).Clicked() && w.handler.OnLibraryProbe != nil {
								w.handler.OnLibraryProbe(strings.TrimSpace(w.settings.LibraryUser), w.settings.LibraryPassword)
							}
						})
					})
				})

				settingsGroup(c, "课表显示", func() {
					w.settingsSwitchRow(c, mainIcons.layout, "optimize-location-display", "课室显示优化", "在课表网格与今日课节精简冗长的课室名称，课程详情仍显示完整地点", &w.settings.OptimizeLocationDisplay)
					w.settingsSwitchRow(c, mainIcons.pin, "prefix-location-at", "课室前显示@", "在课表网格与今日课节的课室名称前加上 @ 符号，方便与课程名和教师区分", &w.settings.PrefixLocationAt)
					w.settingsSwitchRow(c, mainIcons.bookOpen, "hide-timetable-overflow", "过长隐藏", "开启后课表网格与今日课节按行数截断过长文本；关闭时完整换行展示", &w.settings.HideTimetableOverflow)
				})

				settingsGroup(c, "校园网认证", func() {
					w.settingsInputRow(c, mainIcons.user, "campus-user", "校园网账号", "独立凭据，不复用教务密码", &w.settings.CampusUser, "请输入校园网账号", false, 240)
					w.settingsInputRow(c, mainIcons.key, "campus-password", "校园网密码", "留空保持已保存密码不变", &w.settings.CampusPassword, "留空保持不变", true, 240)
					w.settingsInputRow(c, mainIcons.shield, "campus-fingerprint", "指纹参数", "可选参数，无特殊需要可留空", &w.settings.CampusFingerprint, "可留空", false, 240)
				})

				settingsGroup(c, "运行与启动", func() {
					w.settingsSwitchRow(c, mainIcons.network, "auto-mode", "未认证时自动登录", "默认手动；开启后每轮电费轮询前自动尝试校园网认证", &w.settings.AutoMode)
					w.settingsSwitchRow(c, mainIcons.cable, "wired-only", "自动认证仅限有线网络", "主出口为 Wi-Fi 时跳过自动前置，避免与宿舍路由器互顶", &w.settings.WiredOnly)
					w.settingsSwitchRow(c, mainIcons.power, "auto-start", "开机登录时自启动一次", "仅驻留菜单栏，不保活、不注册守护服务", &w.settings.AutoStart)
					w.settingsSwitchRow(c, mainIcons.update, "auto-update", "启动时自动检查更新", "仅查询公开 Releases 版本号，不自动下载或安装", &w.settings.AutoUpdateCheck)
				})

				settingsGroup(c, "轮询与提醒", func() {
					w.settingsInputRow(c, mainIcons.timer, "poll-seconds", "电费轮询间隔（秒）", "默认 14400 秒（4 小时），低于 600 秒会在保存时钳制", &w.settings.PollSeconds, "14400", false, 140)
					w.settingsInputRow(c, mainIcons.clock, "probe-seconds", "校园网探测间隔（秒）", "默认 120 秒，低于 30 秒会在保存时钳制", &w.settings.CampusProbeSecs, "120", false, 140)
					w.settingsInputRow(c, mainIcons.bell, "balance-threshold", "余额提醒阈值（度）", "剩余电费低于等于此值时触发系统通知，默认 10 度", &w.settings.BalanceThreshold, "10", false, 140)
					if isQydkcz {
						settingsRowCard(c, mainIcons.calendarEvent, "可用天数阈值（天）", "预计可用天数阈值仅 1–6/11 栋生效；当前 7–10 栋仅提供实时剩余电量，此项不生效", func() {
							myui.Row(c).AlignItems(myui.Center).Gap(8).Children(func() {
								mainBadge(c, "7–10 栋不生效", t.TextMuted, p.cardSubtle, false)
								w.settingsInputControl(c, "days-threshold", &w.settings.DaysThreshold, "3", false).Width(100).Disabled(true)
							})
						})
					} else {
						w.settingsInputRow(c, mainIcons.calendarEvent, "days-threshold", "可用天数阈值（天）", "预计可用天数低于等于此值时触发提醒，默认 3 天（预计可用天数阈值仅 1–6/11 栋生效）", &w.settings.DaysThreshold, "3", false, 140)
					}
					settingsRowCard(c, mainIcons.moonClock, "静默时段（时）", "静默时段内不发送通知，也不置位告警标记", func() {
						myui.Row(c).AlignItems(myui.Center).Gap(8).Children(func() {
							w.settingsInputControl(c, "quiet-from", &w.settings.QuietFrom, "23", false).Width(64)
							myui.Text(c, "至").FontSize(12).TextColor(t.TextMuted)
							w.settingsInputControl(c, "quiet-to", &w.settings.QuietTo, "7", false).Width(64)
						})
					})
				})
			})
		})

		// 固定底部操作栏：系统背景 + 细顶线，保存与还原始终可见。
		myui.Row(c).Shrink(0).FillWidth().Padding(12, 28).Gap(10).AlignItems(myui.Center).
			Background(p.shell).BorderWidth(1, 0, 0, 0).BorderColor(p.hairline).Children(func() {
			if macPrimaryButton(c, "settings-save", "保存").Clicked() {
				w.saveSettings()
			}
			if macButton(c, "settings-revert", "还原").Clicked() {
				w.setSettingsForm(w.state.SettingsForm)
			}
			if w.settingsDirty {
				mainBadge(c, "有未保存更改", t.Text, p.cardSubtle, true)
			}
			hint := w.settingsHint
			if hint == "" {
				hint = w.state.SettingsHint
			}
			if hint != "" {
				myui.Text(c, hint).FontSize(12).TextColor(t.TextMuted).Selectable().Grow(1).MinWidth(0).Padding(0, 4)
			}
		})
	})
}

func settingsGroup(c *myui.Context, title string, items func()) {
	p := mainPalette(c)
	myui.Column(c).FillWidth().Gap(6).Children(func() {
		myui.Text(c, title).FontSize(12).FontWeight(600).TextColor(c.Theme().TextMuted).Padding(0, 0, 2, 8)
		myui.Column(c).FillWidth().Radius(10).Background(p.card).Border(1, p.cardBorder).Clip().Children(items)
	})
}

func settingsRowCard(c *myui.Context, icon *myui.SVG, title, desc string, control func()) {
	p := mainPalette(c)
	t := c.Theme()
	row := myui.Row(c).FillWidth().MinHeight(52).Padding(10, 16).Gap(12).
		BorderWidth(0, 0, 1, 0).BorderColor(p.hairline).AlignItems(myui.Center)
	row.Children(func() {
		if icon != nil {
			myui.Icon(c, icon).FontSize(16).TextColor(t.Accent).Shrink(0)
		}
		myui.Column(c).Grow(1).MinWidth(0).Gap(2).Children(func() {
			myui.Text(c, title).FontSize(13).TextColor(t.Text)
			if desc != "" {
				myui.Text(c, desc).FontSize(11).TextColor(t.TextMuted)
			}
		})
		if control != nil {
			myui.Row(c).Shrink(0).AlignItems(myui.Center).Children(control)
		}
	})
}

func (w *mainWindow) settingsInputRow(c *myui.Context, icon *myui.SVG, key, title, desc string, value *string, placeholder string, password bool, width float32) {
	windowW, _ := c.Size()
	contentW := windowW - w.sidebarWidth() - 56
	if contentW < 740 && width > 200 {
		width = 200
	}
	settingsRowCard(c, icon, title, desc, func() {
		w.settingsInputControl(c, key, value, placeholder, password).Width(width)
	})
}

func (w *mainWindow) settingsInputControl(c *myui.Context, key string, value *string, placeholder string, password bool) myui.Element {
	input := macTextInput(c, key, value).Placeholder(placeholder)
	if password {
		input = input.Password()
	}
	if input.Changed() {
		w.settingsDirty = true
		w.settingsHint = ""
	}
	return input
}

func (w *mainWindow) settingsSwitchRow(c *myui.Context, icon *myui.SVG, key, title, desc string, value *bool) {
	t := c.Theme()
	settingsRowCard(c, icon, title, desc, func() {
		myui.Row(c).AlignItems(myui.Center).Gap(10).Children(func() {
			myui.Text(c, mainBoolText(*value, "开", "关")).FontSize(12).TextColor(t.TextMuted)
			if macSwitch(c, key, value, title).Changed() {
				w.settingsDirty = true
				w.settingsHint = ""
			}
		})
	})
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
