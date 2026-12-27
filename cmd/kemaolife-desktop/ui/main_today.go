//go:build windows || darwin || linux

package ui

import (
	"strconv"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core/model"
	myui "github.com/egoist/mygo/ui"
)

func (w *mainWindow) paintHome(c *myui.Context) {
	tk := tokens(c)
	windowW, _ := c.Size()
	qydkczMode := isQydkczElectricityView(w.state)

	myui.Column(c).Fill().Children(func() {
		w.paintInsetHeader(c, []BreadcrumbItem{
			{Label: "概览"},
			{Label: "首页"},
		}, func() {
			timetableBusy := w.state.Refreshing || w.state.TimetableLoading
			if uiButton(c, "today-refresh-timetable", "刷新课表", ButtonOpts{
				Variant:  BtnOutline,
				Size:     SizeSm,
				Icon:     mainIcons.calendar,
				Disabled: timetableBusy,
			}).Clicked() && w.handler.OnTimetableRefresh != nil {
				w.handler.OnTimetableRefresh()
			}
			if uiButton(c, "refresh-all", "刷新全部", ButtonOpts{
				Variant:  BtnPrimary,
				Size:     SizeSm,
				Icon:     mainIcons.refresh,
				Disabled: w.state.Refreshing,
				Loading:  w.state.Refreshing,
			}).Clicked() && w.handler.OnRefreshAll != nil {
				w.handler.OnRefreshAll()
			}
		})

		// 外层纵滚根治 960×640 含长 CampusError 时校园网按钮被窗口底边裁切。
		myui.Scroll(c.Key("home-scroll")).Grow(1).Height(0).FillWidth().Padding(18, 24, 24, 24).Gap(16).Children(func() {
			subtitle := mainTextOr(w.state.TodayDate, "校园信息一览")
			if w.state.HasToday {
				if w.state.Today.Week > 0 {
					subtitle += " · 第 " + strconv.Itoa(w.state.Today.Week) + " 周"
				}
				if w.state.Today.WeekdayCn != "" {
					subtitle += " · 星期" + w.state.Today.WeekdayCn
				}
				if !w.state.Today.InSemester {
					subtitle += " · 不在学期内"
				}
			}

			myui.Column(c).FillWidth().Gap(8).Children(func() {
				myui.Text(c, subtitle).FontSize(12).TextColor(tk.MutedForeground).FontFeatures("tnum")
				uiLoadingBanner(c, w.state.Refreshing, "正在刷新课表、电费与校园网…")
			})

			// 顶部 4 列 KPI 行（<1020px 自动 2×2 网格）。
			w.paintHomeKpiRow(c, windowW, qydkczMode)

			// 下方均衡 Bento：左今日课节扁平行 + 右趋势/说明与校园网快捷操作。
			paintBento := func() {
				w.paintHomeLessonsCard(c)
			}
			paintSide := func() {
				w.paintHomeElectricitySideCard(c, qydkczMode)
				w.paintHomeCampusSideCard(c)
			}

			if windowW >= 920 {
				sideW := float32(340)
				if windowW < 1060 {
					sideW = 304
				}
				myui.Row(c).FillWidth().Gap(16).AlignItems(myui.Start).Children(func() {
					myui.Column(c).Grow(1).MinWidth(0).Children(paintBento)
					myui.Column(c).Width(sideW).Shrink(0).Gap(14).Children(paintSide)
				})
			} else {
				myui.Column(c).FillWidth().Gap(14).Children(func() {
					paintBento()
					paintSide()
				})
			}
		})
	})
}

func (w *mainWindow) paintHomeKpiRow(c *myui.Context, windowW float32, qydkczMode bool) {
	lessonVal, lessonUnit, lessonSub := "—", "", "暂无课表快照"
	if w.state.HasToday {
		lessonVal = strconv.Itoa(len(w.state.Today.Entries))
		lessonUnit = "节"
		switch {
		case !w.state.Today.InSemester:
			lessonSub = "当前不在学期内"
		case len(w.state.Today.Entries) == 0:
			lessonSub = "今日无课"
		case w.state.Today.Week > 0:
			lessonSub = "第 " + strconv.Itoa(w.state.Today.Week) + " 周 · 星期" + mainTextOr(w.state.Today.WeekdayCn, "—")
		default:
			lessonSub = "星期" + mainTextOr(w.state.Today.WeekdayCn, "—")
		}
	}

	balance, unit := "—", ""
	if w.state.HasReport {
		balance = mainFormatFloat(w.state.Report.Status.Balance)
		unit = mainTextOr(w.state.Report.Status.Unit, "度")
	}

	campusLabel := mainStateLabel(w.state.Campus.State)
	campusSub := "检查时间 " + mainTextOr(mainTimeText(w.state.Campus.CheckedAt), "尚未检查")
	campusBadge := mainBoolText(w.state.AutoMode, "自动模式", "手动模式")

	renderCard1 := func() {
		uiKpiCard(c, "今日课程", mainIcons.calendar, lessonVal, lessonUnit, lessonSub, "", ToneDefault)
	}
	renderCard2 := func() {
		if qydkczMode {
			sub := "尚未查询"
			if w.state.HasReport {
				sub = "查询于 " + mainTextOr(mainTimeText(w.state.Report.Status.CollectedAt), "—")
			}
			uiKpiCard(c, "剩余电量", mainIcons.electricity, balance, unit, sub, "", ToneDefault)
			return
		}
		sub := "尚未查询"
		badge := ""
		if w.state.HasReport {
			sub = "数据截至 " + mainTextOr(mainTimeText(w.state.Report.Status.CollectedAt), "—")
			if w.state.Report.Status.EstimatedDays != nil {
				badge = "预计可用 " + strconv.Itoa(*w.state.Report.Status.EstimatedDays) + " 天"
			}
		}
		uiKpiCard(c, "剩余电费", mainIcons.electricity, balance, unit, sub, badge, ToneDefault)
	}
	renderCard3 := func() {
		if qydkczMode {
			meterStatus := "—"
			if w.state.HasReport {
				meterStatus = mainTextOr(strings.TrimSpace(w.state.Report.Status.MeterStatus), "—")
			}
			uiKpiCard(c, "电表状态", mainIcons.info, meterStatus, "", "实时剩余电量", "7–10 栋", ToneDefault)
			return
		}
		avgVal, avgUnit := "—", ""
		if w.state.HasReport && w.state.Report.Status.DailyAvg != nil {
			avgVal = mainFormatFloat(*w.state.Report.Status.DailyAvg)
			avgUnit = unit
		}
		uiKpiCard(c, "近 7 日均量", mainIcons.chartBar, avgVal, avgUnit, "约有 1 天延迟", "", ToneDefault)
	}
	renderCard4 := func() {
		uiKpiCard(c, "校园网", mainIcons.network, campusLabel, "", campusSub, campusBadge, ToneOutline)
	}

	if windowW < 1020 {
		myui.Column(c).FillWidth().Gap(12).Children(func() {
			myui.Row(c).FillWidth().Gap(12).AlignItems(myui.Stretch).Children(func() {
				renderCard1()
				renderCard2()
			})
			myui.Row(c).FillWidth().Gap(12).AlignItems(myui.Stretch).Children(func() {
				renderCard3()
				renderCard4()
			})
		})
		return
	}

	myui.Row(c).FillWidth().Gap(12).AlignItems(myui.Stretch).Children(func() {
		renderCard1()
		renderCard2()
		renderCard3()
		renderCard4()
	})
}

func (w *mainWindow) paintHomeLessonsCard(c *myui.Context) {
	uiCard(c).FillWidth().Padding(0).Gap(0).Clip().Children(func() {
		myui.Column(c).FillWidth().Padding(14, 18).Children(func() {
			uiCardHeader(c, "今日课节", homeLessonCountSubtitle(w.state), func() {
				if uiSubtleLink(c, "today-to-week", "查看完整课表") {
					w.page = mainPageTimetable
				}
			})
		})
		uiSeparator(c)

		switch {
		case !w.state.HasToday:
			uiEmptyState(c, mainIcons.calendar, "暂无今日课表", "点击右上角「刷新全部」同步本地课表快照", nil)
		case !w.state.Today.InSemester:
			uiEmptyState(c, mainIcons.calendarEvent, "不在学期内", "当前日期没有学期内课程安排", nil)
		case len(w.state.Today.Entries) == 0:
			uiEmptyState(c, mainIcons.check, "今天没有课", "好好安排今天的时间", nil)
		default:
			displayOpt := w.timetableDisplay()
			count := len(w.state.Today.Entries)
			myui.Column(c).FillWidth().Children(func() {
				for i, entry := range w.state.Today.Entries {
					entry := entry
					isLast := i == count-1
					w.paintHomeLessonFlatRow(c, i, entry, displayOpt, isLast, func() {
						w.openCourseDetail(w.state.Today, entry)
					})
				}
			})
		}
	})
}

func (w *mainWindow) paintHomeLessonFlatRow(c *myui.Context, key any, entry model.Entry, opt timetableDisplayOptions, isLast bool, onClick func()) {
	tk := tokens(c)
	shownLocation := mainEntryLocation(entry, opt)
	tip := mainDetailText(w.state.Today, entry)

	row := myui.ButtonBase(c.Key(key)).FillWidth().Padding(14, 20).Gap(14).
		Background(myui.Transparent).
		AlignItems(myui.Center).Justify(myui.Start).Tooltip(tip)
	if !isLast {
		row.BorderWidth(0, 0, 1, 0).BorderColor(tk.Border)
	}
	if row.Pressed() {
		row.Background(tk.AccentPressed)
	} else if row.Hovered() {
		row.Background(tk.TableRowHover)
	}
	row.Children(func() {
		myui.Box(c).Width(3).Height(30).Radius(1.5).Background(tk.Primary.Alpha(0.85)).Shrink(0)
		myui.Column(c).Width(92).Shrink(0).Gap(2).Children(func() {
			myui.Text(c, "第 "+mainTextOr(entry.Periods, "—")+" 节").FontSize(12).FontWeight(500).
				TextColor(tk.Foreground).SingleLine().FontFeatures("tnum")
			if entry.Time != "" {
				myui.Text(c, entry.Time).FontSize(11).TextColor(tk.MutedForeground).SingleLine().FontFeatures("tnum")
			}
		})
		myui.Column(c).Grow(1).MinWidth(0).Gap(2).Children(func() {
			nameText := myui.Text(c, mainTextOr(entry.Name, "未命名课程")).FontSize(13).FontWeight(600).
				TextColor(tk.Foreground)
			if opt.hideOverflow {
				nameText.MaxLines(1).Ellipsis("…")
			}
			details := make([]string, 0, 2)
			if shownLocation != "" {
				details = append(details, shownLocation)
			}
			if entry.Teacher != "" {
				details = append(details, entry.Teacher)
			}
			if len(details) > 0 {
				detailText := myui.Text(c, strings.Join(details, " · ")).FontSize(12).TextColor(tk.MutedForeground)
				if opt.hideOverflow {
					detailText.MaxLines(1).Ellipsis("…")
				}
			}
		})
		myui.Icon(c, mainIcons.chevronRight).FontSize(14).TextColor(tk.MutedForeground).Shrink(0)
	})
	if onClick != nil && row.Clicked() {
		onClick()
	}
}

func (w *mainWindow) paintHomeElectricitySideCard(c *myui.Context, qydkczMode bool) {
	tk := tokens(c)
	uiCard(c).FillWidth().Padding(16, 18).Gap(12).Children(func() {
		if qydkczMode {
			uiCardHeader(c, "7–10 栋电表", "", func() {
				if uiSubtleLink(c, "today-to-electricity", "电费详情") {
					w.page = mainPageElectricity
				}
			})
			myui.Text(c, "当前为 7–10 栋电表，仅提供实时剩余电量，无每日用量数据。").
				FontSize(12).TextColor(tk.MutedForeground)
			if w.state.HasReport {
				myui.Row(c).AlignItems(myui.Center).Gap(8).Wrap().Children(func() {
					uiBadge(c, "7–10 栋", ToneDefault)
					myui.Text(c, "查询于 "+mainTextOr(mainTimeText(w.state.Report.Status.CollectedAt), "—")).
						FontSize(11).TextColor(tk.MutedForeground).FontFeatures("tnum")
				})
			}
			uiLoadingBanner(c, w.state.ElectricityLoading && !w.state.Refreshing, "电费查询中…")
			uiErrorBanner(c, w.state.ElectricityError)
			return
		}

		sub := "近期每日用电"
		if w.state.HasReport && w.state.Report.Status.DailyAvg != nil {
			unit := mainTextOr(w.state.Report.Status.Unit, "度")
			sub = "近 7 日均 " + mainFormatFloat(*w.state.Report.Status.DailyAvg) + " " + unit
		}
		uiCardHeader(c, "近 7 日用电趋势", sub, func() {
			if uiSubtleLink(c, "today-to-electricity", "电费详情") {
				w.page = mainPageElectricity
			}
		})

		if w.state.HasReport && w.state.Report.Usage != nil && len(w.state.Report.Usage.Days) > 0 {
			paintTodayMiniBars(c, w.state.Report.Usage.Days, mainTextOr(w.state.Report.Status.Unit, "度"))
		} else {
			myui.Text(c, "暂无每日用量记录").FontSize(12).TextColor(tk.MutedForeground)
		}

		uiLoadingBanner(c, w.state.ElectricityLoading && !w.state.Refreshing, "电费查询中…")
		uiErrorBanner(c, w.state.ElectricityError)
	})
}

func (w *mainWindow) paintHomeCampusSideCard(c *myui.Context) {
	tk := tokens(c)
	stateColor := campusStateColor(c, w.state.Campus.State)
	uiCard(c).FillWidth().Padding(16, 18).Gap(12).Children(func() {
		uiCardHeader(c, "校园网快捷操作", "", func() {
			if uiSubtleLink(c, "today-to-campus", "连接详情") {
				w.page = mainPageCampus
			}
		})

		myui.Row(c).AlignItems(myui.Center).Gap(8).Children(func() {
			myui.Box(c).Size(8, 8).Radius(4).Background(stateColor).Shrink(0)
			myui.Text(c, mainStateLabel(w.state.Campus.State)).FontSize(16).FontWeight(600).TextColor(tk.Foreground)
			myui.Spacer(c)
			uiBadge(c, mainBoolText(w.state.AutoMode, "自动模式", "手动模式"), ToneOutline)
		})

		myui.Text(c, "检查时间 "+mainTextOr(mainTimeText(w.state.Campus.CheckedAt), "尚未检查")).
			FontSize(11).TextColor(tk.MutedForeground).FontFeatures("tnum")

		uiLoadingBanner(c, w.state.CampusLoading && !w.state.Refreshing, "状态检查中…")
		uiErrorBanner(c, w.state.CampusError)

		ready := !w.state.CampusLoading && !w.state.Refreshing
		canAuth := ready && w.state.Campus.State != model.CampusOffline
		// 按校园网状态语义反转主次按钮层级，已在线时不把「登录」画成实心主按钮。
		myui.Row(c).FillWidth().Wrap().Gap(8).AlignItems(myui.Center).Children(func() {
			switch w.state.Campus.State {
			case model.CampusOnline:
				if uiButton(c, "today-campus-logout", "下线", ButtonOpts{
					Variant:  BtnSecondary,
					Size:     SizeSm,
					Disabled: !canAuth,
				}).Clicked() {
					w.campusAction("logout")
				}
				if !w.state.AutoMode {
					if uiButton(c, "today-campus-login", "登录", ButtonOpts{
						Variant:  BtnOutline,
						Size:     SizeSm,
						Disabled: !canAuth,
					}).Clicked() {
						w.campusAction("login")
					}
				}
				if uiButton(c, "today-campus-probe", "立即探测", ButtonOpts{
					Variant:  BtnOutline,
					Size:     SizeSm,
					Disabled: !ready,
				}).Clicked() {
					w.campusAction("refresh")
				}
			case model.CampusUnauth:
				if !w.state.AutoMode {
					if uiButton(c, "today-campus-login", "登录", ButtonOpts{
						Variant:  BtnPrimary,
						Size:     SizeSm,
						Disabled: !canAuth,
					}).Clicked() {
						w.campusAction("login")
					}
				}
				if uiButton(c, "today-campus-probe", "立即探测", ButtonOpts{
					Variant:  BtnOutline,
					Size:     SizeSm,
					Disabled: !ready,
				}).Clicked() {
					w.campusAction("refresh")
				}
			default:
				if !w.state.AutoMode {
					if uiButton(c, "today-campus-login", "登录", ButtonOpts{
						Variant:  BtnOutline,
						Size:     SizeSm,
						Disabled: !canAuth,
					}).Clicked() {
						w.campusAction("login")
					}
				}
				if uiButton(c, "today-campus-probe", "立即探测", ButtonOpts{
					Variant:  BtnPrimary,
					Size:     SizeSm,
					Disabled: !ready,
				}).Clicked() {
					w.campusAction("refresh")
				}
			}
		})
	})
}

func homeLessonCountSubtitle(state MainWindowState) string {
	if !state.HasToday {
		return ""
	}
	return strconv.Itoa(len(state.Today.Entries)) + " 节课"
}

func paintTodayMiniBars(c *myui.Context, days []model.DayUsage, unit string) {
	tk := tokens(c)
	start := max(0, len(days)-7)
	recent := days[start:]
	maxUse := 0.0
	for _, d := range recent {
		if d.Use > maxUse {
			maxUse = d.Use
		}
	}
	if maxUse <= 0 {
		maxUse = 1
	}

	barPrimary := tk.ChartPrimary
	barMuted := tk.ChartSecondary.Alpha(0.55)
	baseline := tk.Border

	myui.Column(c).FillWidth().Gap(6).Children(func() {
		myui.Row(c).FillWidth().AlignItems(myui.Center).Children(func() {
			myui.Text(c, shortChartDate(recent[0].Date)+" – "+shortChartDate(recent[len(recent)-1].Date)).
				FontSize(11).TextColor(tk.MutedForeground).FontFeatures("tnum")
			myui.Spacer(c)
			last := recent[len(recent)-1]
			myui.Text(c, shortChartDate(last.Date)+" · "+mainFormatFloat(last.Use)+" "+unit).
				FontSize(11).FontWeight(500).TextColor(tk.Foreground).FontFeatures("tnum")
		})
		myui.Box(c).Height(64).FillWidth().Draw(func(pt *myui.Painter, r myui.Rect) {
			n := len(recent)
			if n == 0 || r.W <= 0 {
				return
			}
			gap := float32(8)
			barW := (r.W - gap*float32(max(0, n-1))) / float32(n)
			if barW < 6 {
				barW = 6
			}
			plotH := r.H - 2
			pt.Line(r.X, r.Y+plotH, r.X+r.W, r.Y+plotH, 1, baseline)
			for i, d := range recent {
				x := r.X + float32(i)*(barW+gap)
				h := float32(d.Use/maxUse) * (plotH - 4)
				if h < 3 && d.Use > 0 {
					h = 3
				}
				if h > plotH-4 {
					h = plotH - 4
				}
				col := barMuted
				if i == n-1 {
					col = barPrimary
				}
				if h > 0 {
					pt.FillRadii(myui.Rect{X: x, Y: r.Y + plotH - h, W: barW, H: h}, [4]float32{6, 6, 2, 2}, col)
				}
			}
		})
		myui.Row(c).FillWidth().Gap(8).Children(func() {
			for _, d := range recent {
				myui.Text(c, shortChartDate(d.Date)).Grow(1).MinWidth(0).
					TextAlign(myui.Center).FontSize(10).TextColor(tk.MutedForeground).
					SingleLine().FontFeatures("tnum")
			}
		})
	})
}
