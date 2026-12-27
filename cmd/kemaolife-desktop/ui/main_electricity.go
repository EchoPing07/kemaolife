//go:build windows || darwin || linux

package ui

import (
	"math"
	"strconv"
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/desktop"
	myui "github.com/egoist/mygo/ui"
)

const (
	electricityChartBar = iota
	electricityChartLine
)

// isQydkczElectricityView 判断电费与首页摘要是否应按 7–10 栋（仅实时剩余电量）口径渲染：
// 当前配置为 qydkcz，或已返回报告的 provider 为 qydkcz / usage 为 nil 时均走简洁模式。
func isQydkczElectricityView(state MainWindowState) bool {
	if desktop.NormalizeElectricityProvider(state.SettingsForm.ElectricityProvider) == model.ElectricityProviderQydkcz {
		return true
	}
	if state.HasReport {
		if strings.ToLower(strings.TrimSpace(state.Report.Status.Provider)) == model.ElectricityProviderQydkcz {
			return true
		}
		if state.Report.Usage == nil {
			return true
		}
	}
	return false
}

func (w *mainWindow) paintElectricity(c *myui.Context) {
	if isQydkczElectricityView(w.state) {
		w.paintElectricityQydkcz(c)
		return
	}
	tk := tokens(c)
	windowW, _ := c.Size()
	contentW := windowW - w.sidebarWidth() - 48
	busy := w.state.ElectricityLoading || w.state.Refreshing

	usage := w.state.Report.Usage
	var usageDays []model.DayUsage
	usageMonth, usageDataUntil := "", ""
	if usage != nil {
		usageDays = usage.Days
		usageMonth = usage.YearMonth
		usageDataUntil = usage.DataUntil
	}

	unit := "度"
	balance, todayUse, monthUse, daily, daysLeft := "—", "—", "—", "—", "—"
	if w.state.HasReport {
		unit = mainTextOr(w.state.Report.Status.Unit, "度")
		balance = mainFormatFloat(w.state.Report.Status.Balance)
		if w.state.Report.Status.TodayUse != nil {
			todayUse = mainFormatFloat(*w.state.Report.Status.TodayUse)
		}
		if usage != nil {
			monthUse = mainFormatFloat(usage.MonthUse)
		}
		if w.state.Report.Status.DailyAvg != nil {
			daily = mainFormatFloat(*w.state.Report.Status.DailyAvg)
		}
		if w.state.Report.Status.EstimatedDays != nil {
			daysLeft = strconv.Itoa(*w.state.Report.Status.EstimatedDays)
		}
	}

	myui.Column(c).Fill().Children(func() {
		w.paintInsetHeader(c, []BreadcrumbItem{
			{Label: "资源"},
			{Label: "电费"},
		}, func() {
			if w.state.HasReport {
				myui.Text(c, "数据截至 "+mainTextOr(mainTimeText(w.state.Report.Status.CollectedAt), "—")).
					FontSize(11).TextColor(tk.MutedForeground).SingleLine().Shrink(0).FontFeatures("tnum")
			}
			if uiButton(c, "electricity-poll", "立即查询电费", ButtonOpts{
				Variant:  BtnPrimary,
				Size:     SizeSm,
				Icon:     mainIcons.refresh,
				Disabled: busy,
				Loading:  busy,
			}).Clicked() && w.handler.OnElectricityPoll != nil {
				w.handler.OnElectricityPoll()
			}
		})

		myui.Column(c).Grow(1).Height(0).FillWidth().Padding(16, 24, 18, 24).Gap(14).Children(func() {
			uiLoadingBanner(c, w.state.ElectricityLoading, "正在查询电费…")
			uiErrorBanner(c, w.state.ElectricityError)

			// 1. 电费摘要标题 + 5 张 KPI 卡（<980px 自动 3+2 折行，无重复双框）。
			myui.Column(c).Shrink(0).FillWidth().Gap(10).Children(func() {
				myui.Row(c).FillWidth().AlignItems(myui.Center).Gap(8).Wrap().Children(func() {
					myui.Icon(c, mainIcons.electricity).FontSize(14).TextColor(tk.Foreground).Shrink(0)
					myui.Text(c, "电费摘要").FontSize(13).FontWeight(600).TextColor(tk.Foreground)
					uiBadge(c, mainTextOr(usageMonth, "尚未查询"), ToneDefault)
					myui.Spacer(c)
					meta := "约有 1 天延迟"
					if usageDataUntil != "" {
						meta = "用量统计至 " + usageDataUntil + " · " + meta
					}
					myui.Text(c, meta).FontSize(11).TextColor(tk.MutedForeground).FontFeatures("tnum")
				})

				k1 := func() {
					uiKpiCard(c, "剩余电费", mainIcons.electricity, balance, unitIfVal(balance, unit), "", "", ToneDefault)
				}
				k2 := func() {
					uiKpiCard(c, "今日已用", mainIcons.clock, todayUse, unitIfVal(todayUse, unit), "", "", ToneDefault)
				}
				k3 := func() {
					uiKpiCard(c, "本月用量", mainIcons.chartBar, monthUse, unitIfVal(monthUse, unit), "", "", ToneDefault)
				}
				k4 := func() {
					uiKpiCard(c, "近 7 日均量", mainIcons.chartLine, daily, unitIfVal(daily, unit), "", "", ToneDefault)
				}
				k5 := func() {
					uiKpiCard(c, "预计可用", mainIcons.calendarEvent, daysLeft, unitIfVal(daysLeft, "天"), "", "", ToneDefault)
				}

				if windowW < 980 {
					myui.Column(c).FillWidth().Gap(10).Children(func() {
						myui.Row(c).FillWidth().Gap(10).AlignItems(myui.Stretch).Children(func() {
							k1()
							k2()
							k3()
						})
						myui.Row(c).FillWidth().Gap(10).AlignItems(myui.Stretch).Children(func() {
							k4()
							k5()
						})
					})
				} else {
					myui.Row(c).FillWidth().Gap(10).AlignItems(myui.Stretch).Children(func() {
						k1()
						k2()
						k3()
						k4()
						k5()
					})
				}
			})

			// 2. 主工作区：左侧趋势图 Card + 右侧每日明细 Data Table。
			sideListW := float32(300)
			if contentW < 820 {
				sideListW = 256
			}
			chartW := contentW - sideListW - 14

			myui.Row(c).Grow(1).Height(0).FillWidth().Gap(14).AlignItems(myui.Stretch).Children(func() {
				uiCard(c).Grow(1).MinWidth(0).Padding(16, 18).Gap(12).Children(func() {
					w.paintElectricityTrendHeader(c, unit, busy, chartW)

					if !w.state.HasReport {
						myui.Column(c).Grow(1).Center().FillWidth().Children(func() {
							uiEmptyState(c, mainIcons.chartBar, "暂无电费数据", "可选择右上角月份点击「查询」，或点页面右上角「立即查询电费」", nil)
						})
						return
					}
					if len(usageDays) == 0 {
						myui.Column(c).Grow(1).Center().FillWidth().Children(func() {
							uiEmptyState(c, mainIcons.chartLine, "该月暂无每日用量", "试试切换到其他月份查看历史记录", nil)
						})
						return
					}

					w.paintElectricityChart(c, unit)
					w.paintElectricityStatsFooter(c, unit)
				})

				w.paintElectricityDetailCard(c, sideListW, unit, monthUse)
			})
		})
	})
}

func unitIfVal(value, unit string) string {
	if value == "—" {
		return ""
	}
	return unit
}

func (w *mainWindow) paintElectricityQydkcz(c *myui.Context) {
	tk := tokens(c)
	busy := w.state.ElectricityLoading || w.state.Refreshing

	unit := "度"
	balance := "—"
	meterStatus := ""
	queryTime := "尚未查询"
	if w.state.HasReport {
		unit = mainTextOr(w.state.Report.Status.Unit, "度")
		balance = mainFormatFloat(w.state.Report.Status.Balance)
		meterStatus = strings.TrimSpace(w.state.Report.Status.MeterStatus)
		queryTime = mainTextOr(mainTimeText(w.state.Report.Status.CollectedAt), "—")
	}

	myui.Column(c).Fill().Children(func() {
		w.paintInsetHeader(c, []BreadcrumbItem{
			{Label: "资源"},
			{Label: "电费"},
		}, func() {
			if w.state.HasReport {
				myui.Text(c, "查询于 "+queryTime).FontSize(11).TextColor(tk.MutedForeground).
					SingleLine().Shrink(0).FontFeatures("tnum")
			}
			if uiButton(c, "electricity-poll", "立即查询电费", ButtonOpts{
				Variant:  BtnPrimary,
				Size:     SizeSm,
				Icon:     mainIcons.refresh,
				Disabled: busy,
				Loading:  busy,
			}).Clicked() && w.handler.OnElectricityPoll != nil {
				w.handler.OnElectricityPoll()
			}
		})

		myui.Scroll(c.Key("electricity-qydkcz-scroll")).Grow(1).Height(0).FillWidth().Padding(16, 24, 24, 24).Gap(16).Children(func() {
			uiLoadingBanner(c, w.state.ElectricityLoading, "正在查询电费…")
			uiErrorBanner(c, w.state.ElectricityError)

			myui.Row(c).FillWidth().AlignItems(myui.Center).Gap(8).Children(func() {
				myui.Icon(c, mainIcons.electricity).FontSize(14).TextColor(tk.Foreground).Shrink(0)
				myui.Text(c, "电费摘要").FontSize(13).FontWeight(600).TextColor(tk.Foreground)
				uiBadge(c, "7–10 栋", ToneDefault)
				myui.Spacer(c)
				myui.Text(c, "实时剩余电量").FontSize(11).TextColor(tk.MutedForeground)
			})

			myui.Row(c).FillWidth().Gap(12).AlignItems(myui.Stretch).Children(func() {
				uiKpiCard(c, "剩余电量", mainIcons.electricity, balance, unitIfVal(balance, unit), "", "", ToneDefault)
				if meterStatus != "" {
					uiKpiCard(c, "电表状态", mainIcons.info, meterStatus, "", "", "", ToneDefault)
				}
				uiKpiCard(c, "查询时间", mainIcons.clock, queryTime, "", "", "", ToneDefault)
			})

			desc := "低电量余额提醒仍按设置页的余额阈值正常生效；如需查看 1–6 栋 / 11 栋历史记录，可在设置页切换电费楼栋。"
			if !w.state.HasReport {
				desc = "请先在「设置 → 账号与服务」确认 7–10 栋房间号与账号，再点击右上角「立即查询电费」。"
			}
			uiAlert(c, ToneDefault, mainIcons.info, "7–10 栋电表说明", desc)
			myui.Row(c).FillWidth().Justify(myui.End).Children(func() {
				if uiSubtleLink(c, "electricity-to-settings", "前往电费设置") {
					w.page = mainPageSettings
				}
			})
		})
	})
}

func electricityUsageDays(u *model.ElectricityUsage) []model.DayUsage {
	if u == nil {
		return nil
	}
	return u.Days
}

func (w *mainWindow) paintElectricityTrendHeader(c *myui.Context, unit string, busy bool, cardW float32) {
	tk := tokens(c)
	days := electricityUsageDays(w.state.Report.Usage)
	hoverIdx := w.electricityHover - 1
	hasHover := hoverIdx >= 0 && hoverIdx < len(days)

	var dailyAvg float64
	hasAvg := w.state.Report.Status.DailyAvg != nil && *w.state.Report.Status.DailyAvg > 0
	if hasAvg {
		dailyAvg = *w.state.Report.Status.DailyAvg
	}

	renderTitle := func() {
		myui.Row(c).Shrink(0).AlignItems(myui.Center).Gap(10).Wrap().Children(func() {
			myui.Text(c, "每日用电趋势").FontSize(14).FontWeight(600).TextColor(tk.Foreground).SingleLine()
			if hasHover {
				d := days[hoverIdx]
				myui.Text(c, d.Date+" "+dateWeekdayCn(d.Date)+" · "+mainFormatFloat(d.Use)+" "+unit).
					FontSize(12).FontWeight(600).TextColor(tk.Foreground).SingleLine().FontFeatures("tnum")
			} else if hasAvg {
				myui.Row(c).AlignItems(myui.Center).Gap(5).Shrink(0).Children(func() {
					myui.Box(c).Width(12).Height(1.5).Radius(1).Background(tk.ChartSecondary).Shrink(0)
					myui.Text(c, "近 7 日均 "+mainFormatFloat(dailyAvg)+" "+unit).
						FontSize(11).TextColor(tk.MutedForeground).SingleLine().FontFeatures("tnum")
				})
			}
		})
	}

	renderMonthControls := func() {
		myui.Row(c).Shrink(0).AlignItems(myui.Center).Gap(6).Children(func() {
			if uiIconButton(c, "month-prev", mainIcons.left, "上一月", BtnOutline, SizeSm).Disabled(busy).Clicked() {
				w.shiftElectricityMonth(-1)
			}
			if uiInput(c, "electricity-month", &w.month, InputOpts{
				Placeholder: "YYYY-MM",
				Width:       86,
				Height:      controlHSm,
				Disabled:    w.state.ElectricityLoading,
			}).Label("电费月份").FontFeatures("tnum").Changed() {
				w.monthDirty = true
			}
			if uiIconButton(c, "month-next", mainIcons.right, "下一月", BtnOutline, SizeSm).Disabled(busy).Clicked() {
				w.shiftElectricityMonth(1)
			}
			if uiButton(c, "month-query", "查询", ButtonOpts{
				Variant:  BtnOutline,
				Size:     SizeSm,
				Disabled: busy,
			}).Clicked() && w.handler.OnElectricityMonth != nil {
				w.handler.OnElectricityMonth(strings.TrimSpace(w.month))
			}
		})
	}

	renderChartMode := func() {
		if w.state.HasReport && len(days) > 0 {
			uiTabs(c, "electricity-chart-mode", &w.electricityChart, "柱形图", "折线图").
				Label("图表样式")
		}
	}

	if cardW < 680 {
		myui.Column(c).Shrink(0).FillWidth().Gap(8).Children(func() {
			renderTitle()
			myui.Row(c).FillWidth().Wrap().AlignItems(myui.Center).Gap(8).Children(func() {
				renderMonthControls()
				myui.Spacer(c)
				renderChartMode()
			})
		})
		return
	}
	myui.Row(c).Shrink(0).FillWidth().AlignItems(myui.Center).Gap(10).Children(func() {
		renderTitle()
		myui.Spacer(c)
		myui.Row(c).Shrink(0).AlignItems(myui.Center).Gap(8).Children(func() {
			renderMonthControls()
			renderChartMode()
		})
	})
}

func (w *mainWindow) shiftElectricityMonth(delta int) {
	base := strings.TrimSpace(w.month)
	if base == "" {
		base = mainDisplayMonth(w.state)
	}
	parsed, err := time.Parse("2006-01", base)
	if err != nil {
		return
	}
	next := parsed.AddDate(0, delta, 0).Format("2006-01")
	w.month = next
	w.monthDirty = true
	if w.handler.OnElectricityMonth != nil {
		w.handler.OnElectricityMonth(next)
	}
}

func (w *mainWindow) paintElectricityChart(c *myui.Context, unit string) {
	tk := tokens(c)
	days := electricityUsageDays(w.state.Report.Usage)
	hoverIdx := w.electricityHover - 1
	if hoverIdx < 0 || hoverIdx >= len(days) {
		hoverIdx = -1
	}

	maxUse := 0.0
	for _, d := range days {
		if d.Use > maxUse {
			maxUse = d.Use
		}
	}
	var dailyAvg float64
	hasAvg := w.state.Report.Status.DailyAvg != nil && *w.state.Report.Status.DailyAvg > 0
	if hasAvg {
		dailyAvg = *w.state.Report.Status.DailyAvg
		if dailyAvg > maxUse {
			maxUse = dailyAvg
		}
	}
	yMax, ticks := niceIntegerTicks(maxUse)

	const (
		padL float32 = 40
		padR float32 = 12
		padT float32 = 20
		padB float32 = 24
	)

	hoveredNow := 0
	chartMode := w.electricityChart
	activeHover := hoverIdx

	primaryColor := tk.ChartPrimary
	secondaryColor := tk.ChartSecondary
	gridColor := tk.ChartGrid
	axisLineColor := tk.Border
	cardBg := tk.Card
	textMuted := tk.MutedForeground
	textColor := tk.Foreground
	hoverSlotBg := tk.Muted

	myui.Box(c).Grow(1).MinHeight(140).FillWidth().Draw(func(pt *myui.Painter, r myui.Rect) {
		plotX := r.X + padL
		plotY := r.Y + padT
		plotW := r.W - padL - padR
		plotH := r.H - padT - padB
		if plotW <= 20 || plotH <= 20 || len(days) == 0 {
			return
		}

		for i, val := range ticks {
			frac := float32(val / yMax)
			y := plotY + plotH*(1-frac)
			lineC := gridColor
			if i == 0 {
				lineC = axisLineColor
			}
			pt.Line(plotX, y, plotX+plotW, y, 1, lineC)
			lbl := formatAxisValue(val)
			tw, _ := pt.MeasureText(padL-6, myui.Span{Text: lbl, Size: 10})
			pt.Text(plotX-tw-6, y-6, lbl, 10, textMuted)
		}

		var avgY float32
		drawAvg := hasAvg && dailyAvg <= yMax
		if drawAvg {
			avgY = plotY + plotH*(1-float32(dailyAvg/yMax))
			var dash myui.Path
			dash.MoveTo(plotX, avgY).LineTo(plotX+plotW, avgY).Dash(0, 4, 4)
			pt.StrokePath(&dash, 1.2, secondaryColor)
		}

		n := len(days)
		slotW := plotW / float32(n)
		points := make([][2]float32, n)
		for i, d := range days {
			cx := plotX + (float32(i)+0.5)*slotW
			ratio := float32(math.Max(0, math.Min(1, d.Use/yMax)))
			cy := plotY + plotH*(1-ratio)
			points[i] = [2]float32{cx, cy}
		}

		if chartMode == electricityChartBar {
			drawElectricityBars(pt, days, points, plotY, plotH, slotW, activeHover, drawAvg, avgY, primaryColor, hoverSlotBg, textColor)
		} else {
			drawElectricityLine(pt, days, points, plotY, plotH, slotW, activeHover, drawAvg, avgY, primaryColor, cardBg, textColor, tk.BorderStrong)
		}

		maxLabels := max(2, int(plotW/54))
		step := max(1, (n+maxLabels-1)/maxLabels)
		lastRight := plotX - 100
		for i, d := range days {
			if i%step != 0 && i != n-1 {
				continue
			}
			lbl := shortChartDate(d.Date)
			tw, _ := pt.MeasureText(50, myui.Span{Text: lbl, Size: 10})
			cx := points[i][0]
			lx := cx - tw/2
			if lx < plotX {
				lx = plotX
			}
			if lx+tw > plotX+plotW {
				lx = plotX + plotW - tw
			}
			if lx < lastRight+10 {
				continue
			}
			lastRight = lx + tw
			lblColor := textMuted
			if i == activeHover {
				lblColor = textColor
			}
			pt.Text(lx, plotY+plotH+6, lbl, 10, lblColor)
		}
	}).Children(func() {
		myui.Row(c).Absolute().Left(padL).Right(padR).Top(padT).Bottom(padB).Children(func() {
			for i, d := range days {
				tip := d.Date + " " + dateWeekdayCn(d.Date) + "：" + mainFormatFloat(d.Use) + " " + unit
				slot := myui.Box(c.Key(struct {
					k string
					i int
				}{"chart-slot", i})).
					Grow(1).FillHeight().Tooltip(tip)
				if slot.Hovered() {
					hoveredNow = i + 1
				}
			}
		})
	})
	w.electricityHover = hoveredNow
}

func (w *mainWindow) paintElectricityStatsFooter(c *myui.Context, unit string) {
	tk := tokens(c)
	days := electricityUsageDays(w.state.Report.Usage)
	if len(days) == 0 {
		return
	}
	minDay, maxDay := days[0], days[0]
	for _, d := range days[1:] {
		if d.Use < minDay.Use {
			minDay = d
		}
		if d.Use > maxDay.Use {
			maxDay = d
		}
	}
	uiSeparator(c)
	myui.Row(c).Shrink(0).FillWidth().Wrap().Gap(8).AlignItems(myui.Center).Children(func() {
		myui.Text(c, "峰值 "+mainFormatFloat(maxDay.Use)+" "+unit+"（"+shortChartDate(maxDay.Date)+"）").
			FontSize(11).TextColor(tk.MutedForeground).FontFeatures("tnum")
		myui.Text(c, "·").FontSize(11).TextColor(tk.MutedForeground)
		myui.Text(c, "最低 "+mainFormatFloat(minDay.Use)+" "+unit+"（"+shortChartDate(minDay.Date)+"）").
			FontSize(11).TextColor(tk.MutedForeground).FontFeatures("tnum")
		myui.Spacer(c)
		myui.Text(c, "共 "+strconv.Itoa(len(days))+" 天记录").FontSize(11).TextColor(tk.MutedForeground).
			Shrink(0).FontFeatures("tnum")
	})
}

type chartLabelBox struct {
	x1, y1, x2, y2 float32
}

func (b chartLabelBox) overlaps(other chartLabelBox) bool {
	return b.x1 < other.x2 && b.x2 > other.x1 && b.y1 < other.y2 && b.y2 > other.y1
}

// 根治 P0：仅 len(days)<=10 && slotW>=38 且柱顶数值距 7 日均线 >=16px、不撞相邻标签时才常显数值，均线文字放图例。
func drawElectricityBars(pt *myui.Painter, days []model.DayUsage, points [][2]float32, plotY, plotH, slotW float32, hover int, drawAvg bool, avgY float32, primaryColor, hoverSlotBg, textColor myui.Color) {
	barW := minFloat(28, maxFloat(5, slotW*0.56))
	bottomY := plotY + plotH
	showAllValues := len(days) <= 10 && slotW >= 38
	var placed []chartLabelBox

	for i, d := range days {
		cx, cy := points[i][0], points[i][1]
		if i == hover {
			pt.Fill(myui.Rect{X: cx - slotW/2 + 1, Y: plotY, W: maxFloat(1, slotW-2), H: plotH}, hoverSlotBg, 4)
		}
		barH := maxFloat(2, bottomY-cy)
		if d.Use <= 0 {
			barH = 2
			cy = bottomY - 2
		}
		fill := primaryColor.Alpha(0.82)
		if i == hover {
			fill = primaryColor
		}
		radius := minFloat(6, barW/2)
		pt.FillRadii(myui.Rect{X: cx - barW/2, Y: cy, W: barW, H: barH}, [4]float32{radius, radius, 2, 2}, fill)

		isHover := i == hover
		if !showAllValues && !isHover {
			continue
		}
		lbl := mainFormatFloat(d.Use)
		tw, _ := pt.MeasureText(56, myui.Span{Text: lbl, Size: 10})
		ty := maxFloat(plotY-15, cy-15)
		centerY := ty + 5
		if !isHover {
			if drawAvg && math.Abs(float64(centerY-avgY)) < 18 {
				continue
			}
			box := chartLabelBox{x1: cx - tw/2 - 3, y1: ty - 1, x2: cx + tw/2 + 3, y2: ty + 13}
			hit := false
			for _, prev := range placed {
				if box.overlaps(prev) {
					hit = true
					break
				}
			}
			if hit {
				continue
			}
			placed = append(placed, box)
		}
		cVal := textColor.Alpha(0.75)
		if isHover {
			cVal = textColor
		}
		pt.Text(cx-tw/2, ty, lbl, 10, cVal)
	}
}

func drawElectricityLine(pt *myui.Painter, days []model.DayUsage, points [][2]float32, plotY, plotH, slotW float32, hover int, drawAvg bool, avgY float32, primaryColor, cardBg, textColor, crosshairColor myui.Color) {
	bottomY := plotY + plotH
	n := len(points)
	if n >= 2 {
		var area myui.Path
		area.MoveTo(points[0][0], bottomY)
		for _, ptXY := range points {
			area.LineTo(ptXY[0], ptXY[1])
		}
		area.LineTo(points[n-1][0], bottomY).Close()
		pt.FillPathGradient(&area, myui.LinearGradient{
			From:  primaryColor.Alpha(0.14),
			To:    primaryColor.Alpha(0.0),
			Angle: 180,
		})

		var line myui.Path
		line.Cap(myui.RoundCap).Join(myui.RoundJoin)
		line.MoveTo(points[0][0], points[0][1])
		for i := 1; i < n; i++ {
			line.LineTo(points[i][0], points[i][1])
		}
		pt.StrokePath(&line, 2, primaryColor)
	}

	if hover >= 0 && hover < n {
		hx := points[hover][0]
		pt.Line(hx, plotY, hx, bottomY, 1, crosshairColor)
	}

	showAllValues := n <= 10 && slotW >= 38
	var placed []chartLabelBox
	for i, ptXY := range points {
		cx, cy := ptXY[0], ptXY[1]
		if i == hover {
			var outer myui.Path
			outer.Circle(cx, cy, 6.5)
			pt.FillPath(&outer, primaryColor.Alpha(0.18))
			var dot myui.Path
			dot.Circle(cx, cy, 4)
			pt.FillPath(&dot, primaryColor)
		} else if n <= 20 || i == 0 || i == n-1 {
			var dot myui.Path
			dot.Circle(cx, cy, 3)
			pt.FillPath(&dot, cardBg)
			pt.StrokePath(&dot, 1.8, primaryColor)
		}

		isHover := i == hover
		if !showAllValues && !isHover {
			continue
		}
		lbl := mainFormatFloat(days[i].Use)
		tw, _ := pt.MeasureText(56, myui.Span{Text: lbl, Size: 10})
		ty := maxFloat(plotY-15, cy-17)
		centerY := ty + 5
		if !isHover {
			if drawAvg && math.Abs(float64(centerY-avgY)) < 18 {
				continue
			}
			box := chartLabelBox{x1: cx - tw/2 - 3, y1: ty - 1, x2: cx + tw/2 + 3, y2: ty + 13}
			hit := false
			for _, prev := range placed {
				if box.overlaps(prev) {
					hit = true
					break
				}
			}
			if hit {
				continue
			}
			placed = append(placed, box)
		}
		cVal := textColor.Alpha(0.75)
		if isHover {
			cVal = textColor
		}
		pt.Text(cx-tw/2, ty, lbl, 10, cVal)
	}
}

func (w *mainWindow) paintElectricityDetailCard(c *myui.Context, width float32, unit, monthUse string) {
	tk := tokens(c)
	days := electricityUsageDays(w.state.Report.Usage)
	tracks := []myui.Track{
		myui.Fr(1.35).Min(88),
		myui.Fixed(44),
		myui.Fixed(76),
	}

	uiCard(c).Width(width).Shrink(0).FillHeight().Padding(0).Gap(0).Clip().Children(func() {
		// 1. 固定顶栏：与左侧趋势卡标题齐平，不随列表滚动。
		myui.Row(c).Shrink(0).FillWidth().Padding(14, 18).AlignItems(myui.Center).Gap(8).Children(func() {
			myui.Text(c, "每日明细").FontSize(14).FontWeight(600).TextColor(tk.Foreground).SingleLine()
			if w.state.HasReport {
				uiBadge(c, strconv.Itoa(len(days))+" 天", ToneDefault)
			}
		})

		// 2. 固定表头栏：将单位并入列标题，避免右上角散落单字撞滚动条。
		myui.Grid(c).Shrink(0).FillWidth().Height(32).Padding(0, 18).Gap(8).
			ColumnTracks(tracks...).AlignItems(myui.Center).
			Background(tk.TableHeader).BorderWidth(1, 0, 1, 0).BorderColor(tk.Border).
			Children(func() {
				myui.Text(c, "日期").FontSize(11).FontWeight(500).TextColor(tk.MutedForeground).SingleLine()
				myui.Text(c, "星期").FontSize(11).FontWeight(500).TextColor(tk.MutedForeground).
					TextAlign(myui.Center).SingleLine()
				myui.Text(c, "用量 ("+unit+")").FontSize(11).FontWeight(500).TextColor(tk.MutedForeground).
					TextAlign(myui.End).SingleLine()
			})

		// 3. 仅中间明细行区域独立纵滚，右侧保留 18px 呼吸留白，滚动条绝不压住数字。
		if len(days) == 0 {
			myui.Column(c).Grow(1).Height(0).FillWidth().Center().Padding(24).Children(func() {
				myui.Text(c, "暂无记录").FontSize(12).TextColor(tk.MutedForeground)
			})
		} else {
			myui.Scroll(c.Key("electricity-detail-scroll")).Grow(1).Height(0).FillWidth().Children(func() {
				for i, day := range days {
					row := myui.Grid(c.Key(struct {
						k string
						i int
					}{"elec-detail-row", i})).
						FillWidth().Height(36).Padding(0, 18).Gap(8).
						ColumnTracks(tracks...).AlignItems(myui.Center)
					if i < len(days)-1 {
						row.BorderWidth(0, 0, 1, 0).BorderColor(tk.Border.Alpha(0.75))
					}
					if row.Hovered() {
						row.Background(tk.TableRowHover)
					}
					row.Children(func() {
						uiTableCellText(c, day.Date, false, true, myui.Start)
						uiTableCellText(c, dateWeekdayCn(day.Date), true, false, myui.Center)
						myui.Text(c, mainFormatFloat(day.Use)).FontSize(13).FontWeight(500).
							TextColor(tk.Foreground).TextAlign(myui.End).
							FontFeatures("tnum").SingleLine()
					})
				}
			})
		}

		// 4. 固定底栏：本月合计常驻卡底，圆角与底边完整收口。
		myui.Row(c).Shrink(0).FillWidth().Height(42).Padding(0, 18).AlignItems(myui.Center).
			Background(tk.TableHeader).BorderWidth(1, 0, 0, 0).BorderColor(tk.Border).Children(func() {
			myui.Text(c, "本月合计").FontSize(12).FontWeight(600).TextColor(tk.Foreground).SingleLine()
			myui.Spacer(c)
			myui.Text(c, monthUse+" "+unit).FontSize(13).FontWeight(600).TextColor(tk.Foreground).
				SingleLine().FontFeatures("tnum")
		})
	})
}

// niceIntegerTicks 计算规整整数 Y 轴刻度，避免出现 6.7 / 13.3 / 67 / 133 等非整刻度。
func niceIntegerTicks(maxVal float64) (float64, []float64) {
	if maxVal <= 0 {
		return 4, []float64{0, 1, 2, 3, 4}
	}
	target := maxVal * 1.12
	// 目标步长约为 target / 4，取规整的 1/2/5×10^k 整数步长。
	rawStep := target / 4
	exp := math.Pow(10, math.Floor(math.Log10(rawStep)))
	norm := rawStep / exp
	var step float64
	switch {
	case norm <= 1:
		step = 1 * exp
	case norm <= 2:
		step = 2 * exp
	case norm <= 2.5:
		step = 2.5 * exp
	case norm <= 5:
		step = 5 * exp
	default:
		step = 10 * exp
	}
	if step < 1 && maxVal >= 2 {
		step = 1
	} else if step >= 1 {
		step = math.Ceil(step)
	}
	count := int(math.Ceil(target / step))
	if count < 2 {
		count = 2
	}
	if count > 5 {
		count = 5
	}
	ticks := make([]float64, 0, count+1)
	for i := 0; i <= count; i++ {
		ticks = append(ticks, step*float64(i))
	}
	return step * float64(count), ticks
}

func formatAxisValue(v float64) string {
	if v == 0 {
		return "0"
	}
	if math.Abs(v-math.Round(v)) < 0.01 {
		return strconv.FormatFloat(math.Round(v), 'f', 0, 64)
	}
	return strconv.FormatFloat(v, 'f', 1, 64)
}

func shortChartDate(ymd string) string {
	s := strings.TrimSpace(ymd)
	if len(s) >= 10 {
		return s[5:10]
	}
	return s
}

func minFloat(a, b float32) float32 {
	if a < b {
		return a
	}
	return b
}

func dateWeekdayCn(ymd string) string {
	parsed, err := time.Parse("2006-01-02", strings.TrimSpace(ymd))
	if err != nil {
		return "—"
	}
	names := []string{"周日", "周一", "周二", "周三", "周四", "周五", "周六"}
	return names[parsed.Weekday()]
}
