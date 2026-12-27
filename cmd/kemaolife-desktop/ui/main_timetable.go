//go:build windows || darwin || linux

package ui

import (
	"sort"
	"strconv"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core/model"
	coreTimetable "github.com/EchoPing07/kemaolife/internal/core/timetable"
	myui "github.com/egoist/mygo/ui"
)

func (w *mainWindow) paintTimetable(c *myui.Context) {
	tk := tokens(c)
	week := "本周"
	if w.state.Week > 0 {
		week = "第 " + strconv.Itoa(w.state.Week) + " 周"
		if w.state.LastWeek > 0 {
			week += " / 共 " + strconv.Itoa(w.state.LastWeek) + " 周"
		}
	}

	myui.Column(c).Fill().Children(func() {
		w.paintInsetHeader(c, []BreadcrumbItem{
			{Label: "概览"},
			{Label: "课表"},
		}, func() {
			busy := w.state.TimetableLoading || w.state.Refreshing
			myui.Text(c, week).FontSize(12).FontWeight(500).TextColor(tk.MutedForeground).
				SingleLine().Shrink(0).FontFeatures("tnum")
			myui.Row(c).AlignItems(myui.Center).Gap(2).Padding(2).Radius(radiusFull).
				Background(tk.Muted).Shrink(0).Children(func() {
				if uiIconButton(c, "week-prev", mainIcons.left, "上一周", BtnGhost, SizeSm).
					Disabled(w.state.Week <= 1 || busy).Clicked() {
					w.selectWeek(w.state.Week - 1)
				}
				if uiButton(c, "week-current", "当周", ButtonOpts{
					Variant:  BtnGhost,
					Size:     SizeSm,
					Disabled: busy,
				}).Clicked() {
					w.selectWeek(0)
				}
				if uiIconButton(c, "week-next", mainIcons.right, "下一周", BtnGhost, SizeSm).
					Disabled(busy || (w.state.LastWeek > 0 && w.state.Week >= w.state.LastWeek)).Clicked() {
					w.selectWeek(w.state.Week + 1)
				}
			})
			if uiButton(c, "week-refresh", "刷新课表", ButtonOpts{
				Variant:  BtnPrimary,
				Size:     SizeSm,
				Icon:     mainIcons.refresh,
				Disabled: busy,
				Loading:  busy,
			}).Clicked() && w.handler.OnTimetableRefresh != nil {
				w.handler.OnTimetableRefresh()
			}
		})

		myui.Column(c).Grow(1).Height(0).FillWidth().Padding(14, 20, 12, 20).Gap(10).Children(func() {
			uiLoadingBanner(c, w.state.TimetableLoading, "正在读取或同步课表…")
			uiErrorBanner(c, w.state.TimetableError)

			if len(w.state.Days) == 0 {
				uiCard(c).Grow(1).FillWidth().Center().Children(func() {
					if !w.state.TimetableLoading {
						uiEmptyState(c, mainIcons.calendar, "暂无课表", "点击「刷新课表」同步；已有快照时切周不会联网", nil)
					}
				})
				return
			}

			w.timetableGrid(c)

			footerParts := []string{"切周只读本地快照", "点击课程查看完整信息"}
			if w.state.TimetableSyncedAt != "" {
				footerParts = append(footerParts, "同步于 "+w.state.TimetableSyncedAt)
			}
			if w.state.TimetableOffline {
				footerParts = append(footerParts, "离线数据")
			}
			myui.Row(c).Shrink(0).FillWidth().Wrap().Gap(8).AlignItems(myui.Center).Children(func() {
				myui.Text(c, strings.Join(footerParts, " · ")).
					FontSize(11).TextColor(tk.MutedForeground).FontFeatures("tnum")
			})
		})
	})
}

func (w *mainWindow) selectWeek(week int) {
	if week < 0 || (week == 0 && w.state.Week == 0) {
		return
	}
	if w.handler.OnTimetableWeek != nil {
		w.handler.OnTimetableWeek(week)
	}
}

type mainCourseBlock struct {
	day             int
	entry           model.Entry
	from, to        int
	column, columns int
}

func mainEntryRuns(entry model.Entry) [][2]int {
	periods := coreTimetable.ExpandPeriods(entry.Periods)
	var runs [][2]int
	// DTO 的节次由 core 解析；UI 只把连续节号组成绘制用的区间。
	for start := 0; start < len(periods); {
		end := start
		for end+1 < len(periods) && periods[end+1] == periods[end]+1 {
			end++
		}
		from, to := max(periods[start], 1), min(periods[end], 12)
		if from <= to {
			runs = append(runs, [2]int{from, to})
		}
		start = end + 1
	}
	return runs
}

func (w *mainWindow) courseBlocks() []mainCourseBlock {
	var all []mainCourseBlock
	for dayIndex := 0; dayIndex < 7 && dayIndex < len(w.state.Days); dayIndex++ {
		var blocks []mainCourseBlock
		for _, entry := range w.state.Days[dayIndex].Entries {
			for _, run := range mainEntryRuns(entry) {
				blocks = append(blocks, mainCourseBlock{day: dayIndex, entry: entry, from: run[0], to: run[1]})
			}
		}
		sort.SliceStable(blocks, func(i, j int) bool {
			if blocks[i].from != blocks[j].from {
				return blocks[i].from < blocks[j].from
			}
			return blocks[i].to < blocks[j].to
		})
		// 重叠课程组成一个连通分量，在分量内复用最早空闲的列。
		for start := 0; start < len(blocks); {
			end, clusterEnd := start+1, blocks[start].to
			for end < len(blocks) && blocks[end].from <= clusterEnd {
				clusterEnd = max(clusterEnd, blocks[end].to)
				end++
			}
			var columnEnds []int
			for i := start; i < end; i++ {
				column := -1
				for j, last := range columnEnds {
					if blocks[i].from > last {
						column = j
						break
					}
				}
				if column < 0 {
					column = len(columnEnds)
					columnEnds = append(columnEnds, blocks[i].to)
				} else {
					columnEnds[column] = blocks[i].to
				}
				blocks[i].column = column
			}
			for i := start; i < end; i++ {
				blocks[i].columns = len(columnEnds)
			}
			start = end
		}
		all = append(all, blocks...)
	}
	return all
}

func (w *mainWindow) timetableGrid(c *myui.Context) {
	tk := tokens(c)
	windowW, windowH := c.Size()
	sidebarW := w.sidebarWidth()
	availW := windowW - sidebarW - 44
	if windowW >= 1080 {
		availW -= 10
	}
	availH := windowH - 48 - 72

	blocks := w.courseBlocks()
	var dayMaxCols [7]int
	for i := range dayMaxCols {
		dayMaxCols[i] = 1
	}
	for _, b := range blocks {
		if b.day >= 0 && b.day < 7 && b.columns > dayMaxCols[b.day] {
			dayMaxCols[b.day] = b.columns
		}
	}

	const (
		headerH      float32 = 56
		timeW        float32 = 48
		minDayW      float32 = 118
		minOverlapCW float32 = 96
		minSlotH     float32 = 46
	)

	// 根治 P0：保证每天最小宽度 >=118px，重叠并发列每列 >=96px，超宽时由 ScrollBoth 横向滚动承接。
	var dayW [7]float32
	minTotalW := timeW
	for i := 0; i < 7; i++ {
		dayW[i] = maxFloat(minDayW, float32(dayMaxCols[i])*minOverlapCW)
		minTotalW += dayW[i]
	}
	if availW > minTotalW {
		extra := (availW - minTotalW) / 7
		for i := 0; i < 7; i++ {
			dayW[i] += extra
		}
	}
	var dayX [7]float32
	gridW := timeW
	for i := 0; i < 7; i++ {
		dayX[i] = gridW
		gridW += dayW[i]
	}

	slotH := maxFloat(minSlotH, (availH-headerH)/12)
	gridH := headerH + slotH*12

	// 单一 rounded-lg 柔框网格容器，无多余套娃卡。
	gridBox := myui.Box(c).Grow(1).Height(0).FillWidth().Radius(radiusLg).Border(1, tk.CardRing).
		Background(tk.Card).Clip()
	applyCardElevation(gridBox, tk)
	gridBox.Children(func() {
		myui.ScrollBoth(c.Key("timetable-grid-scroll")).Fill().TrackScroll(&w.timetableScroll).Children(func() {
			myui.Box(c).Width(gridW).Height(gridH).Background(tk.Card).Children(func() {
				// 顶部表头底色条。
				myui.Box(c).Absolute().Left(0).Top(0).Width(gridW).Height(headerH).Background(tk.TableHeader)

				// 今天列使用一条连续的极浅柔和底色贯穿表头与节次区，避免生硬切块。
				todayTint := myui.RGBA(9, 9, 11, 0.022)
				if tk.Dark {
					todayTint = myui.RGBA(255, 255, 255, 0.028)
				}
				for i := 0; i < 7 && i < len(w.state.Days); i++ {
					if !w.state.Days[i].Date.IsZero() && w.state.Days[i].Date.String() == w.state.TodayDate {
						myui.Box(c).Absolute().Left(dayX[i]).Top(0).
							Width(dayW[i]).Height(gridH).Background(todayTint)
					}
				}

				// 水平与纵向 1px hairline 网格线。
				myui.Box(c).Absolute().Left(0).Top(headerH).Width(gridW).Height(1).Background(tk.Border)
				for period := 0; period < 12; period++ {
					y := headerH + float32(period)*slotH
					myui.Text(c, strconv.Itoa(period+1)).Absolute().Left(0).Top(y + slotH/2 - 8).
						Width(timeW).TextAlign(myui.Center).FontSize(11).TextColor(tk.MutedForeground).FontFeatures("tnum")
					if period > 0 {
						lineColor := tk.Border.Alpha(0.7)
						if period == 4 || period == 8 {
							lineColor = tk.BorderStrong
						}
						myui.Box(c).Absolute().Left(timeW).Top(y).Width(gridW - timeW).Height(1).Background(lineColor)
					}
				}
				for i := 0; i < 7; i++ {
					myui.Box(c).Absolute().Left(dayX[i]).Top(headerH).Width(1).Height(gridH - headerH).Background(tk.Border.Alpha(0.7))
				}
				myui.Text(c, "节次").Absolute().Left(0).Top(20).Width(timeW).TextAlign(myui.Center).
					FontSize(11).TextColor(tk.MutedForeground)

				weekdays := []string{"一", "二", "三", "四", "五", "六", "日"}
				for i := 0; i < 7; i++ {
					day := model.DaySchedule{WeekdayCn: weekdays[i]}
					if i < len(w.state.Days) {
						day = w.state.Days[i]
					}
					today := !day.Date.IsZero() && day.Date.String() == w.state.TodayDate
					x := dayX[i]
					dw := dayW[i]
					date := day.Date.String()
					if len(date) >= 10 {
						date = date[5:]
					}
					weekdayLabel := "周" + mainTextOr(day.WeekdayCn, "—")

					myui.Column(c).Absolute().Left(x).Top(0).Width(dw).Height(headerH).
						AlignItems(myui.Center).Justify(myui.Center).Gap(3).Children(func() {
						weekdayColor := tk.MutedForeground
						weekdayWeight := 500
						if today {
							weekdayColor = tk.Foreground
							weekdayWeight = 600
						}
						myui.Text(c, weekdayLabel).FontSize(11).FontWeight(weekdayWeight).
							TextColor(weekdayColor).SingleLine()

						if date == "" {
							return
						}
						if today {
							pill := myui.Row(c).Height(22).Padding(0, 10).Radius(radiusFull).
								Background(tk.Primary).Center().Shrink(0)
							if !tk.Dark {
								pill.Shadow(0, 1, 3, 0, myui.RGBA(9, 9, 11, 0.16))
							}
							pill.Children(func() {
								myui.Text(c, date).FontSize(11).FontWeight(600).
									TextColor(tk.PrimaryForeground).FontFeatures("tnum").SingleLine()
							})
						} else {
							myui.Row(c).Height(22).Center().Shrink(0).Children(func() {
								myui.Text(c, date).FontSize(12).FontWeight(500).
									TextColor(tk.Foreground).FontFeatures("tnum").SingleLine()
							})
						}
					})
				}

				displayOpt := w.timetableDisplay()
				for blockIndex, block := range blocks {
					block := block
					columnW := dayW[block.day] / float32(block.columns)
					x := dayX[block.day] + float32(block.column)*columnW + 3
					y := headerH + float32(block.from-1)*slotH + 3
					width := columnW - 6
					height := float32(block.to-block.from+1)*slotH - 6
					spanRows := block.to - block.from + 1
					cc := courseColorFor(block.entry.Name, tk.Dark)
					detail := mainDetailText(w.state.Days[block.day], block.entry)
					shownLocation := mainEntryLocation(block.entry, displayOpt)
					teacher := strings.TrimSpace(block.entry.Teacher)
					padV := float32(5)
					if spanRows < 2 {
						padV = 3
					}
					course := myui.ButtonBase(c.Key(struct{ day, from, column, index int }{
						block.day, block.from, block.column, blockIndex,
					})).Absolute().
						Left(x).Top(y).Width(width).Height(height).Column().
						AlignItems(myui.Start).Justify(myui.Start).
						Padding(padV, 8, padV, 12).Gap(2).Radius(radiusSm).
						Border(1, cc.border).
						Clip().Label(detail).Tooltip(detail)
					if course.Hovered() {
						course.Background(cc.hover).BorderColor(tk.BorderStrong)
					} else {
						course.Background(cc.fill)
					}
					accentStrip := cc.accent
					course.DrawOver(func(pt *myui.Painter, r myui.Rect) {
						barH := maxFloat(8, r.H-12)
						pt.Fill(myui.Rect{X: r.X + 4, Y: r.Y + 6, W: 3, H: barH}, accentStrip, 1.5)
					})
					innerH := height - padV*2
					course.Children(func() {
						nameText := myui.Text(c, mainTextOr(block.entry.Name, "未命名课程")).
							FontSize(12).FontWeight(600).TextColor(cc.text)
						if displayOpt.hideOverflow || innerH < 72 {
							maxNameLines := 2
							switch {
							case spanRows < 2 || innerH < 52:
								maxNameLines = 1
							case spanRows >= 4 && innerH >= 140:
								maxNameLines = 4
							case spanRows >= 3 && innerH >= 100:
								maxNameLines = 3
							}
							nameText.MaxLines(maxNameLines).Ellipsis("…")
						}
						if spanRows < 2 {
							metaText := myui.Text(c, mainCompactCourseMeta(block.entry, shownLocation, teacher)).
								FontSize(10).TextColor(cc.text.Alpha(0.76)).FontFeatures("tnum")
							metaText.MaxLines(1).Ellipsis("…")
							return
						}
						metaLine := mainTextOr(block.entry.Periods, "—") + " 节"
						if teacher != "" {
							metaLine += " · " + teacher
						}
						metaText := myui.Text(c, metaLine).
							FontSize(10).TextColor(cc.text.Alpha(0.76)).FontFeatures("tnum")
						if displayOpt.hideOverflow || innerH < 96 {
							metaLines := 1
							if spanRows >= 4 && innerH >= 140 {
								metaLines = 2
							}
							metaText.MaxLines(metaLines).Ellipsis("…")
						}
						if shownLocation != "" {
							locText := myui.Text(c, shownLocation).
								FontSize(10).TextColor(cc.text.Alpha(0.72))
							if displayOpt.hideOverflow || innerH < 96 {
								locLines := 1
								if spanRows >= 4 && innerH >= 140 {
									locLines = 2
								}
								locText.MaxLines(locLines).Ellipsis("…")
							}
						}
					})
					if course.Clicked() {
						w.openCourseDetail(w.state.Days[block.day], block.entry)
					}
				}
			})
		})
	})
}

func (w *mainWindow) paintCourseDialog(c *myui.Context) {
	if !w.courseDialogOpen {
		return
	}
	entry := w.courseDialogItem
	day := w.courseDialogDay

	pairs := make([][2]string, 0, 6)
	if !day.Date.IsZero() {
		pairs = append(pairs, [2]string{"日期", day.Date.String() + "  星期" + mainTextOr(day.WeekdayCn, "—")})
	}
	pairs = append(pairs, [2]string{"节次", "第 " + mainTextOr(entry.Periods, "—") + " 节"})
	if entry.Time != "" {
		pairs = append(pairs, [2]string{"时间", entry.Time})
	}
	if entry.WeeksText != "" {
		pairs = append(pairs, [2]string{"周次", entry.WeeksText})
	}
	pairs = append(pairs,
		[2]string{"教师", mainTextOr(entry.Teacher, "—")},
		[2]string{"地点", mainTextOr(entry.Location, "—")},
	)

	uiDialog(c, &w.courseDialogOpen, DialogSpec{
		Key:         "course-detail-dialog",
		Title:       mainTextOr(entry.Name, "未命名课程"),
		Description: "第 " + mainTextOr(entry.Periods, "—") + " 节",
		Width:       440,
		Body: func() {
			myui.Column(c).FillWidth().Gap(12).Children(func() {
				myui.Row(c).AlignItems(myui.Center).Wrap().Gap(8).Children(func() {
					uiBadge(c, "第 "+mainTextOr(entry.Periods, "—")+" 节", ToneDefault)
					if entry.Time != "" {
						uiBadge(c, entry.Time, ToneOutline)
					}
				})
				uiDetailMetaGrid(c, pairs)
			})
		},
	})
}

func mainCompactCourseMeta(entry model.Entry, shownLocation, teacher string) string {
	switch {
	case shownLocation != "" && teacher != "":
		return shownLocation + " · " + teacher
	case shownLocation != "":
		return shownLocation
	case teacher != "":
		return teacher
	default:
		return mainTextOr(entry.Periods, "—") + " 节"
	}
}

func mainDetailText(day model.DaySchedule, entry model.Entry) string {
	lines := []string{mainTextOr(entry.Name, "未命名课程")}
	if !day.Date.IsZero() {
		lines = append(lines, "日期："+day.Date.String()+"  星期"+day.WeekdayCn)
	}
	lines = append(lines, "节次：第 "+mainTextOr(entry.Periods, "—")+" 节")
	if entry.Time != "" {
		lines = append(lines, "时间："+entry.Time)
	}
	if entry.WeeksText != "" {
		lines = append(lines, "周次："+entry.WeeksText)
	}
	lines = append(lines, "教师："+mainTextOr(entry.Teacher, "—"), "地点："+mainTextOr(entry.Location, "—"))
	return strings.Join(lines, "\n")
}
