//go:build windows || darwin || linux

package ui

import (
	"strconv"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core/model"
	myui "github.com/egoist/mygo/ui"
)

func (w *mainWindow) paintGradesSubview(c *myui.Context) {
	tk := tokens(c)
	windowW, _ := c.Size()
	report := w.state.GradesReport
	summary := report.Summary

	myui.Column(c).Fill().Children(func() {
		w.paintInsetHeader(c, w.academicBreadcrumbs("课程成绩"), func() {
			syncLabel := "尚未同步"
			if w.state.HasGrades && strings.TrimSpace(w.state.GradesSyncedAt) != "" {
				syncLabel = "同步于 " + w.state.GradesSyncedAt
			}
			myui.Text(c, syncLabel).FontSize(12).TextColor(tk.MutedForeground).
				FontFeatures("tnum").SingleLine().Shrink(0)

			if uiButton(c, "grades-refresh", "刷新成绩", ButtonOpts{
				Variant:  BtnPrimary,
				Size:     SizeSm,
				Icon:     mainIcons.refresh,
				Disabled: w.state.GradesLoading,
				Loading:  w.state.GradesLoading,
			}).Clicked() && w.handler.OnGradesRefresh != nil {
				w.handler.OnGradesRefresh(w.gradeTerm, w.gradeOnlyFailed)
			}
		})

		if !w.state.HasGrades {
			myui.Column(c).Grow(1).Height(0).FillWidth().Padding(16, 24, 24, 24).Gap(10).Children(func() {
				uiLoadingBanner(c, w.state.GradesLoading, "正在同步课程成绩…")
				uiErrorBanner(c, w.state.GradesError)
				uiCard(c).Grow(1).FillWidth().Center().Children(func() {
					if !w.state.GradesLoading {
						uiEmptyState(c, mainIcons.award, "尚未同步成绩",
							"尚未同步成绩，点击「刷新成绩」获取课程成绩与官方 GPA 汇总", nil)
					}
				})
			})
			return
		}

		myui.Scroll(c.Key("grades-list-scroll")).Grow(1).Height(0).FillWidth().
			TrackScroll(&w.gradeScroll).Padding(16, 24, 24, 24).Gap(12).Children(func() {
			uiLoadingBanner(c, w.state.GradesLoading, "正在同步课程成绩…")
			uiErrorBanner(c, w.state.GradesError)

			// 1. 顶部紧凑 4 列 KPI 指标行（窗口宽度 <980px 自动降为 2×2）。
			kpiCols := 4
			if windowW < 980 {
				kpiCols = 2
			}
			avgSub := ""
			if summary.WeightedAvg > 0 {
				avgSub = "加权均分 " + formatGradeFloat(summary.WeightedAvg, 2)
			}
			myui.Grid(c).Columns(kpiCols).Gap(10).FillWidth().Shrink(0).Children(func() {
				uiKpiCard(c, "平均学分绩点 GPA", mainIcons.award,
					formatGradeFloat(summary.GPA, 2), "", "", "", ToneDefault)
				uiKpiCard(c, "平均成绩", mainIcons.chartBar,
					formatGradeFloat(summary.AvgScore, 2), "分", avgSub, "", ToneDefault)
				uiKpiCard(c, "所修总学分", mainIcons.bookOpen,
					formatCompactFloat(summary.TotalCredits), "学分", "", "", ToneDefault)
				uiKpiCard(c, "所修门数", mainIcons.tag,
					strconv.Itoa(summary.CourseCount), "门", "", "", ToneDefault)
			})

			// 2. 紧凑 GPANote + 统计时间提示（不重复页头「同步于」）。
			noteText := strings.TrimSpace(summary.GPANote)
			statsText := ""
			if strings.TrimSpace(summary.StatsAt) != "" {
				statsText = "统计于 " + summary.StatsAt
			}
			alertDesc := noteText
			if statsText != "" {
				if alertDesc != "" {
					alertDesc += " · " + statsText
				} else {
					alertDesc = statsText
				}
			}
			if alertDesc != "" {
				uiAlert(c, ToneDefault, mainIcons.info, "", alertDesc)
			}

			// 3. Filter Toolbar + 扁平 Data Table。
			columns := []DataTableColumn{
				{Title: "课程名称", Flex: 1, MinWidth: 220, Align: myui.Start},
				{Title: "学期", Width: 104, Align: myui.Start},
				{Title: "学分", Width: 58, Align: myui.End},
				{Title: "绩点", Width: 58, Align: myui.End},
				{Title: "成绩", Width: 88, Align: myui.End},
			}

			items := report.Items
			uiDataTable(c, DataTableSpec{
				Key:       "grades-data-table",
				Columns:   columns,
				RowCount:  len(items),
				RowHeight: 54,
				MinTableW: 560,
				Toolbar: func() {
					myui.Column(c).FillWidth().Gap(8).Children(func() {
						myui.Row(c).FillWidth().AlignItems(myui.Start).Gap(10).Children(func() {
							myui.Row(c).Grow(1).MinWidth(0).Wrap().Gap(6).AlignItems(myui.Center).Children(func() {
								if uiToggleChip(c, "term-all", "全部学期", w.gradeTerm == "").Clicked() {
									w.applyGradeFilter("", w.gradeOnlyFailed)
								}
								for _, term := range report.Terms {
									term := term
									if uiToggleChip(c, "term-"+term, term, w.gradeTerm == term).Clicked() {
										w.applyGradeFilter(term, w.gradeOnlyFailed)
									}
								}
							})

							myui.Row(c).Shrink(0).AlignItems(myui.Center).Gap(8).Children(func() {
								if uiToggleChip(c, "grade-only-failed", "仅看不及格", w.gradeOnlyFailed, true).Clicked() {
									w.applyGradeFilter(w.gradeTerm, !w.gradeOnlyFailed)
								}
							})
						})

						if w.gradeTerm != "" || w.gradeOnlyFailed {
							myui.Row(c).FillWidth().AlignItems(myui.Center).Gap(6).Children(func() {
								myui.Icon(c, mainIcons.filter).FontSize(12).TextColor(tk.MutedForeground).Shrink(0)
								sub := "当前筛选 " + strconv.Itoa(report.TermCourseCount) + " 门 · 共 " +
									formatCompactFloat(report.TermCredits) + " 学分"
								myui.Text(c, sub).FontSize(12).TextColor(tk.MutedForeground).FontFeatures("tnum")
							})
						}
					})
				},
				RenderCell: func(row, col int) {
					item := items[row]
					switch col {
					case 0:
						myui.Column(c).Grow(1).MinWidth(0).Gap(3).Children(func() {
							myui.Row(c).FillWidth().AlignItems(myui.Center).Gap(6).Children(func() {
								courseName := mainTextOr(item.CourseName, "未命名课程")
								myui.Text(c, courseName).FontSize(13).FontWeight(500).
									TextColor(tk.Foreground).SingleLine().Ellipsis("…").
									Tooltip(courseName).Shrink(1).MinWidth(0)
								if strings.TrimSpace(item.CourseAttr) != "" {
									uiBadge(c, item.CourseAttr, ToneDefault)
								}
								if strings.TrimSpace(item.ExamNature) != "" {
									if isMakeupOrRetake(item) {
										uiBadge(c, item.ExamNature, ToneWarning)
									} else {
										uiBadge(c, item.ExamNature, ToneOutline)
									}
								}
								if strings.TrimSpace(item.Flag) != "" {
									uiBadge(c, item.Flag, ToneWarning)
								}
							})

							var meta []string
							if strings.TrimSpace(item.CourseCode) != "" {
								meta = append(meta, item.CourseCode)
							}
							if strings.TrimSpace(item.Department) != "" {
								meta = append(meta, item.Department)
							}
							if len(meta) > 0 {
								metaStr := strings.Join(meta, " · ")
								myui.Text(c, metaStr).FontSize(11).TextColor(tk.MutedForeground).
									FontFeatures("tnum").SingleLine().Ellipsis("…").Tooltip(metaStr)
							}
						})
					case 1:
						uiTableCellText(c, mainTextOr(item.Term, "—"), true, true)
					case 2:
						uiTableCellText(c, formatCompactFloat(item.Credit), false, true, myui.End)
					case 3:
						// 未评教严格屏蔽绩点，遵循 P2。
						gpaText := formatGradeFloat(item.GPA, 2)
						if item.EvalRequired {
							gpaText = "—"
						}
						uiTableCellText(c, gpaText, item.EvalRequired, true, myui.End)
					case 4:
						switch {
						case item.EvalRequired:
							uiBadge(c, "请评教", ToneWarning, true)
						case !item.Passed:
							uiBadge(c, mainTextOr(item.ScoreText, "不及格"), ToneDestructive, true)
						default:
							myui.Text(c, mainTextOr(item.ScoreText, "—")).FontSize(13).FontWeight(600).
								TextColor(tk.Foreground).FontFeatures("tnum").SingleLine()
						}
					}
				},
				OnRowClick: func(row int) {
					w.openGradeDetail(items[row])
				},
				Footer: func() {
					foot := "共 " + strconv.Itoa(len(items)) + " 门课程"
					if w.gradeTerm != "" || w.gradeOnlyFailed {
						foot = "共 " + strconv.Itoa(len(items)) + " 门 · 合计 " +
							formatCompactFloat(report.TermCredits) + " 学分"
					}
					myui.Text(c, foot).FontSize(12).TextColor(tk.MutedForeground).
						FontFeatures("tnum").SingleLine()
				},
				Empty: func() {
					uiEmptyState(c, mainIcons.filter, "没有符合条件的课程成绩",
						"尝试切换学期或取消「仅看不及格」筛选", nil)
				},
			})
		})
	})
}

func (w *mainWindow) applyGradeFilter(term string, onlyFailed bool) {
	if w.gradeTerm == term && w.gradeOnlyFailed == onlyFailed {
		return
	}
	w.gradeTerm = term
	w.gradeOnlyFailed = onlyFailed
	w.gradeScroll.Y = 0
	if w.handler.OnGradesFilter != nil {
		w.handler.OnGradesFilter(term, onlyFailed)
	}
}

func (w *mainWindow) openGradeDetail(item model.GradeItem) {
	w.gradeDialogItem = item
	w.gradeDialogOpen = true
}

func (w *mainWindow) paintGradeDialog(c *myui.Context) {
	if !w.gradeDialogOpen {
		return
	}
	tk := tokens(c)
	item := w.gradeDialogItem

	// 关键成绩指标（未评教严格屏蔽分数与绩点，遵循 P2）。
	scoreDisplay := mainTextOr(item.ScoreText, "—")
	gpaDisplay := formatGradeFloat(item.GPA, 2)
	statusLabel := mainTextOr(item.ScoreText, "—")
	statusTone := ToneSuccess
	statusDot := false
	switch {
	case item.EvalRequired:
		scoreDisplay = "请评教"
		gpaDisplay = "—"
		statusLabel = "请评教"
		statusTone = ToneWarning
		statusDot = true
	case !item.Passed:
		statusLabel = mainTextOr(item.ScoreText, "不及格")
		statusTone = ToneDestructive
		statusDot = true
	}

	hoursText := "—"
	if item.Hours > 0 {
		hoursText = formatCompactFloat(item.Hours) + " 学时"
	}

	var descParts []string
	if strings.TrimSpace(item.Term) != "" {
		descParts = append(descParts, item.Term)
	}
	if strings.TrimSpace(item.CourseCode) != "" {
		descParts = append(descParts, item.CourseCode)
	}

	_, winH := c.Size()
	bodyMaxH := winH - 310
	if bodyMaxH < 180 {
		bodyMaxH = 180
	}
	if bodyMaxH > 420 {
		bodyMaxH = 420
	}

	uiDialog(c, &w.gradeDialogOpen, DialogSpec{
		Key:         "grade-detail-dialog",
		Title:       mainTextOr(item.CourseName, "未命名课程"),
		Description: strings.Join(descParts, " · "),
		Width:       480,
		Body: func() {
			myui.Scroll(c.Key("grade-detail-scroll")).FillWidth().MaxHeight(bodyMaxH).
				Padding(0, 6, 0, 0).Gap(14).Children(func() {
				myui.Row(c).FillWidth().Wrap().AlignItems(myui.Center).Gap(6).Children(func() {
					uiBadge(c, statusLabel, statusTone, statusDot)
					if strings.TrimSpace(item.CourseAttr) != "" {
						uiBadge(c, item.CourseAttr, ToneDefault)
					}
					if strings.TrimSpace(item.ExamNature) != "" && isMakeupOrRetake(item) {
						uiBadge(c, item.ExamNature, ToneWarning)
					}
				})

				// 无嵌套外框的紧凑 KPI 摘要带。
				myui.Row(c).FillWidth().Padding(10, 14).Gap(12).Radius(radiusMd).
					Background(tk.Muted).AlignItems(myui.Stretch).Children(func() {
					gradeDialogStat(c, "总成绩", scoreDisplay)
					uiSeparator(c, true)
					gradeDialogStat(c, "学分", formatCompactFloat(item.Credit))
					uiSeparator(c, true)
					gradeDialogStat(c, "绩点", gpaDisplay)
				})

				// 完整非敏感课程明细（严禁包含任何教务内部 ID，遵循 P2）。
				uiDetailMetaGrid(c, [][2]string{
					{"开课学期", mainTextOr(item.Term, "—")},
					{"课程编号", mainTextOr(item.CourseCode, "—")},
					{"总学时", hoursText},
					{"考核方式", mainTextOr(item.ExamMethod, "—")},
					{"考试性质", mainTextOr(item.ExamNature, "—")},
					{"课程属性", mainTextOr(item.CourseAttr, "—")},
					{"成绩标识", mainTextOr(item.Flag, "—")},
					{"补重学期", mainTextOr(item.RetakeTerm, "—")},
				})

				uiSeparator(c)
				myui.Column(c).FillWidth().Gap(2).Children(func() {
					uiDetailMetaRow(c, "开课单位", mainTextOr(item.Department, "—"))
					uiDetailMetaRow(c, "课程性质", mainTextOr(item.CourseNature, "—"))
				})
			})
		},
	})
}

func gradeDialogStat(c *myui.Context, label, value string) {
	tk := tokens(c)
	myui.Column(c).Grow(1).MinWidth(0).Gap(2).Children(func() {
		myui.Text(c, label).FontSize(11).TextColor(tk.MutedForeground).SingleLine()
		myui.Text(c, value).FontSize(18).FontWeight(600).TextColor(tk.Foreground).
			FontFeatures("tnum").SingleLine()
	})
}

func isMakeupOrRetake(item model.GradeItem) bool {
	if strings.TrimSpace(item.RetakeTerm) != "" {
		return true
	}
	nature := strings.TrimSpace(item.ExamNature)
	return nature != "" && nature != "正常考试"
}

func formatGradeFloat(v float64, decimals int) string {
	return strconv.FormatFloat(v, 'f', decimals, 64)
}

func formatCompactFloat(v float64) string {
	s := strconv.FormatFloat(v, 'f', 2, 64)
	s = strings.TrimRight(s, "0")
	s = strings.TrimRight(s, ".")
	return s
}
