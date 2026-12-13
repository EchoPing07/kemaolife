//go:build windows

package ui

import (
	"strconv"
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/model"
	myui "github.com/egoist/mygo/ui"
)

func (w *mainWindow) paintAcademic(c *myui.Context) {
	switch w.academicSubPage {
	case academicSubGrades:
		w.paintGradesSubview(c)
	case academicSubClassroom:
		w.paintClassroomSubview(c)
	case academicSubTenSkills:
		w.paintTenSkillsSubview(c)
	default:
		w.paintAcademicOverview(c)
	}
}

func (w *mainWindow) paintAcademicOverview(c *myui.Context) {
	t := c.Theme()
	p := mainPalette(c)
	windowW, _ := c.Size()
	contentW := windowW - w.sidebarWidth() - 56
	cols := 3
	if contentW < 780 {
		cols = 2
	}

	gradeSummary := w.state.GradesReport.Summary
	tsSummary := w.state.TenSkillsReport.Summary
	tsModCount := tsSummary.ModuleCount
	if tsModCount <= 0 {
		tsModCount = 5
	}

	myui.Column(c).Fill().Children(func() {
		myui.Column(c).Shrink(0).FillWidth().Padding(22, 28, 12, 28).Children(func() {
			pageHeader(c, "教务", "课程成绩、空教室查询与第二课堂十项全能", nil)
		})

		myui.Scroll(c.Key("academic-hub-scroll")).Grow(1).Height(0).FillWidth().Padding(4, 28, 24, 28).Children(func() {
			myui.Column(c).FillWidth().Gap(16).Children(func() {
				settingsGroup(c, "可用功能", func() {
					myui.Grid(c).Columns(cols).Gap(14).FillWidth().Children(func() {
						// 1. 课程成绩
						gradeBadgeText := "未同步"
						gradeBadgeFg, gradeBadgeBg := t.TextMuted, p.cardSubtle
						gradeHighlight := ""
						gradeHint := "点击进入后读取本地快照，并按需同步最新成绩"
						if w.state.HasGrades {
							gradeBadgeText = strconv.Itoa(gradeSummary.CourseCount) + " 门课程"
							gradeBadgeFg, gradeBadgeBg = t.Accent, p.accentSoft
							gradeHighlight = "GPA " + formatGradeFloat(gradeSummary.GPA, 2) +
								" · 总学分 " + formatCompactFloat(gradeSummary.TotalCredits) +
								" · 同步于 " + mainTextOr(w.state.GradesSyncedAt, "—")
							gradeHint = ""
						}
						if academicEntryCard(c, "academic-entry-grades", academicCardSpec{
							icon:          mainIcons.award,
							iconFg:        t.Accent,
							iconBg:        p.accentSoft,
							iconBorder:    p.accentBorder,
							title:         "课程成绩",
							badgeText:     gradeBadgeText,
							badgeFg:       gradeBadgeFg,
							badgeBg:       gradeBadgeBg,
							subtitle:      "查看各学期课程成绩、官方 GPA 汇总与单科修读明细",
							highlightText: gradeHighlight,
							hintText:      gradeHint,
							actionLabel:   "查看成绩",
						}).Clicked() {
							w.academicSubPage = academicSubGrades
							w.gradeDialogOpen = false
							w.tenSkillsDialogOpen = false
							if w.handler.OnGradesEnter != nil {
								w.handler.OnGradesEnter(w.gradeTerm, w.gradeOnlyFailed)
							}
						}

						// 2. 空教室
						crBadgeText := "实时查询"
						crBadgeFg, crBadgeBg := t.TextMuted, p.cardSubtle
						if w.state.HasClassroomMeta && strings.TrimSpace(w.state.ClassroomMeta.Term) != "" {
							crBadgeText = w.state.ClassroomMeta.Term
							crBadgeFg, crBadgeBg = t.Accent, p.accentSoft
						}
						crHighlight := ""
						crHint := "支持按周次或日期筛选、多节连查与关键词过滤"
						if w.state.HasClassroomReport {
							crHighlight = "上次查询：空闲 " + strconv.Itoa(w.state.ClassroomReport.FreeCount) +
								" / 共 " + strconv.Itoa(w.state.ClassroomReport.TotalCount) + " 间"
							crHint = ""
						}
						if academicEntryCard(c, "academic-entry-classroom", academicCardSpec{
							icon:          mainIcons.building,
							iconFg:        t.Accent,
							iconBg:        p.accentSoft,
							iconBorder:    p.accentBorder,
							title:         "空教室",
							badgeText:     crBadgeText,
							badgeFg:       crBadgeFg,
							badgeBg:       crBadgeBg,
							subtitle:      "按校区与节次查询空闲教室",
							highlightText: crHighlight,
							hintText:      crHint,
							actionLabel:   "查询空教室",
						}).Clicked() {
							w.academicSubPage = academicSubClassroom
							w.gradeDialogOpen = false
							w.tenSkillsDialogOpen = false
							if w.handler.OnClassroomEnter != nil {
								w.handler.OnClassroomEnter()
							}
						}

						// 3. 十项全能
						tsBadgeText := "未同步"
						tsBadgeFg, tsBadgeBg := t.TextMuted, p.cardSubtle
						tsIconFg, tsIconBg, tsIconBorder := t.Accent, p.accentSoft, p.accentBorder
						tsSubtitle := "第二课堂五育积分与达标进度"
						tsHighlight := ""
						tsHint := "点击进入后读取本地快照，并按需同步最新积分"
						if w.state.HasTenSkills {
							tsBadgeText = "达标 " + strconv.Itoa(tsSummary.MetCount) + "/" + strconv.Itoa(tsModCount)
							if tsSummary.MetCount >= tsModCount {
								tsBadgeFg, tsBadgeBg = t.Success, p.successSoft
								tsIconFg, tsIconBg, tsIconBorder = t.Success, p.successSoft, p.successBorder
							} else {
								tsBadgeFg, tsBadgeBg = t.Accent, p.accentSoft
							}
							tsSubtitle = "总分 " + formatCompactFloat(tsSummary.TotalScore) +
								" · 达标 " + strconv.Itoa(tsSummary.MetCount) + "/" + strconv.Itoa(tsModCount)
							tsHighlight = "同步于 " + mainTextOr(w.state.TenSkillsSyncedAt, "—")
							tsHint = ""
						}
						if academicEntryCard(c, "academic-entry-tenskills", academicCardSpec{
							icon:          mainIcons.trophy,
							iconFg:        tsIconFg,
							iconBg:        tsIconBg,
							iconBorder:    tsIconBorder,
							title:         "十项全能",
							badgeText:     tsBadgeText,
							badgeFg:       tsBadgeFg,
							badgeBg:       tsBadgeBg,
							subtitle:      tsSubtitle,
							highlightText: tsHighlight,
							hintText:      tsHint,
							actionLabel:   "查看积分",
						}).Clicked() {
							w.academicSubPage = academicSubTenSkills
							w.gradeDialogOpen = false
							w.tenSkillsDialogOpen = false
							if w.handler.OnTenSkillsEnter != nil {
								w.handler.OnTenSkillsEnter(w.tenSkillsModule, w.tenSkillsKind)
							}
						}
					})
				})
			})
		})
	})
}

type academicCardSpec struct {
	icon          *myui.SVG
	iconFg        myui.Color
	iconBg        myui.Color
	iconBorder    myui.Color
	title         string
	badgeText     string
	badgeFg       myui.Color
	badgeBg       myui.Color
	subtitle      string
	highlightText string
	hintText      string
	actionLabel   string
}

func academicEntryCard(c *myui.Context, key string, spec academicCardSpec) myui.Element {
	t := c.Theme()
	p := mainPalette(c)

	card := myui.ButtonBase(c.Key(key)).FillWidth().MinHeight(176).Padding(18, 20).Radius(8).
		Background(p.card).Border(1, p.cardBorder).Shadow(0, 1, 2, 0, p.cardShadow).
		AlignItems(myui.Stretch).Justify(myui.Start).Label(spec.title)
	if card.Pressed() {
		card.Background(p.navPressed)
	} else if card.Hovered() {
		card.Background(p.cardHover)
	}

	card.Children(func() {
		myui.Column(c).FillWidth().Grow(1).Gap(12).Children(func() {
			myui.Row(c).FillWidth().AlignItems(myui.Center).Justify(myui.SpaceBetween).Gap(8).Children(func() {
				myui.Box(c).Size(42, 42).Radius(8).Center().Shrink(0).
					Background(spec.iconBg).Border(1, spec.iconBorder).Children(func() {
					myui.Icon(c, spec.icon).FontSize(20).TextColor(spec.iconFg)
				})
				if spec.badgeText != "" {
					mainBadge(c, spec.badgeText, spec.badgeFg, spec.badgeBg, false)
				}
			})

			myui.Column(c).FillWidth().Gap(5).Children(func() {
				myui.Text(c, spec.title).FontSize(16).FontWeight(600).TextColor(t.Text)
				if spec.subtitle != "" {
					myui.Text(c, spec.subtitle).FontSize(12).TextColor(t.TextMuted).FontFeatures("tnum")
				}
				if spec.highlightText != "" {
					myui.Text(c, spec.highlightText).FontSize(12).FontWeight(500).
						TextColor(t.Text).FontFeatures("tnum")
				} else if spec.hintText != "" {
					myui.Text(c, spec.hintText).FontSize(11).TextColor(t.TextMuted)
				}
			})

			myui.Spacer(c)

			myui.Row(c).FillWidth().AlignItems(myui.Center).Justify(myui.SpaceBetween).
				Padding(8, 0, 0, 0).BorderWidth(1, 0, 0, 0).BorderColor(p.hairline).Children(func() {
				myui.Text(c, spec.actionLabel).FontSize(12).FontWeight(500).TextColor(t.Accent).SingleLine()
				myui.Icon(c, mainIcons.chevronRight).FontSize(15).TextColor(t.TextMuted).Shrink(0)
			})
		})
	})
	return card
}

// paintAcademicBreadcrumb 绘制教务子视图统一的 Win11 顶部面包屑导航栏（← 教务 / <title>）。
func (w *mainWindow) paintAcademicBreadcrumb(c *myui.Context, backKey, title string, rightActions func()) {
	t := c.Theme()
	p := mainPalette(c)

	myui.Row(c).FillWidth().AlignItems(myui.Center).Gap(12).Children(func() {
		myui.Row(c).Grow(1).MinWidth(0).AlignItems(myui.Center).Gap(6).Children(func() {
			backBtn := myui.ButtonBase(c.Key(backKey)).Height(32).Padding(0, 10, 0, 8).
				Gap(6).Radius(4).AlignItems(myui.Center).Justify(myui.Center).
				Label("返回教务").Tooltip("返回教务")
			if backBtn.Pressed() {
				backBtn.Background(p.navPressed)
			} else if backBtn.Hovered() {
				backBtn.Background(p.navHover)
			}
			backFg := t.TextMuted
			if backBtn.Hovered() || backBtn.Pressed() {
				backFg = t.Text
			}
			backBtn.Children(func() {
				myui.Icon(c, mainIcons.arrowLeft).FontSize(15).TextColor(backFg)
				myui.Text(c, "教务").FontSize(18).FontWeight(500).TextColor(backFg).SingleLine()
			})
			if backBtn.Clicked() {
				w.academicSubPage = academicSubOverview
				w.gradeDialogOpen = false
				w.tenSkillsDialogOpen = false
			}

			myui.Text(c, "/").FontSize(18).TextColor(t.TextMuted)
			myui.Text(c, title).FontSize(22).FontWeight(600).TextColor(t.Text).SingleLine()
		})

		if rightActions != nil {
			myui.Row(c).Shrink(0).AlignItems(myui.Center).Gap(10).Children(rightActions)
		}
	})
}

func (w *mainWindow) paintGradesSubview(c *myui.Context) {
	t := c.Theme()
	p := mainPalette(c)
	report := w.state.GradesReport
	summary := report.Summary

	myui.Column(c).Fill().Children(func() {
		// 顶部类 Win11 面包屑导航栏 + 同步时间与「刷新成绩」操作区。
		myui.Column(c).Shrink(0).FillWidth().Padding(22, 28, 10, 28).Gap(10).Children(func() {
			w.paintAcademicBreadcrumb(c, "grades-back", "课程成绩", func() {
				syncLabel := "尚未同步"
				if w.state.HasGrades && strings.TrimSpace(w.state.GradesSyncedAt) != "" {
					syncLabel = "同步于 " + w.state.GradesSyncedAt
				}
				myui.Text(c, syncLabel).FontSize(12).TextColor(t.TextMuted).
					FontFeatures("tnum").SingleLine()

				if fluentPrimaryButton(c, "grades-refresh", "").Disabled(w.state.GradesLoading).
					Label("刷新成绩").Children(func() {
					myui.Icon(c, mainIcons.refresh).FontSize(14)
					myui.Text(c, "刷新成绩").FontSize(13).FontWeight(500).SingleLine()
				}).Clicked() && w.handler.OnGradesRefresh != nil {
					w.handler.OnGradesRefresh(w.gradeTerm, w.gradeOnlyFailed)
				}
			})

			mainLoading(c, w.state.GradesLoading, "正在同步课程成绩…")
			mainError(c, w.state.GradesError)
		})

		myui.Column(c).Grow(1).Height(0).FillWidth().Padding(2, 28, 18, 28).Gap(12).Children(func() {
			if !w.state.HasGrades {
				mainCard(c).Grow(1).Children(func() {
					myui.Spacer(c)
					if !w.state.GradesLoading {
						mainEmpty(c, "尚未同步成绩", "尚未同步成绩，点击「刷新成绩」获取课程成绩与官方 GPA 汇总")
					}
					myui.Spacer(c)
				})
				return
			}

			// 1. 顶部官方全学期汇总卡片（4 个 KPI 指标卡 + 统计于 / 同步于 + 可选 gpaNote）。
			myui.Column(c).Shrink(0).FillWidth().Radius(8).Background(p.card).
				Border(1, p.cardBorder).Shadow(0, 1, 2, 0, p.cardShadow).Children(func() {
				myui.Row(c).FillWidth().Padding(10, 18).AlignItems(myui.Center).Gap(10).
					BorderWidth(0, 0, 1, 0).BorderColor(p.hairline).Children(func() {
					myui.Icon(c, mainIcons.award).FontSize(15).TextColor(t.Text)
					myui.Text(c, "官方全学期汇总").FontSize(13).FontWeight(600).TextColor(t.Text)
					mainBadge(c, strconv.Itoa(summary.CourseCount)+" 门", t.TextMuted, p.cardSubtle, false)
					myui.Spacer(c)
					meta := "统计于 " + mainTextOr(summary.StatsAt, "—") +
						" · 同步于 " + mainTextOr(w.state.GradesSyncedAt, "—")
					myui.Text(c, meta).FontSize(11).TextColor(t.TextMuted).FontFeatures("tnum")
				})

				myui.Row(c).FillWidth().AlignItems(myui.Stretch).Children(func() {
					gradeMetricCell(c, "平均学分绩点 GPA", formatGradeFloat(summary.GPA, 2), "", "", true, true)
					avgSub := ""
					if summary.WeightedAvg > 0 {
						avgSub = "加权均分 " + formatGradeFloat(summary.WeightedAvg, 2)
					}
					gradeMetricCell(c, "平均成绩", formatGradeFloat(summary.AvgScore, 2), "分", avgSub, false, true)
					gradeMetricCell(c, "所修总学分", formatCompactFloat(summary.TotalCredits), "学分", "", false, true)
					gradeMetricCell(c, "所修门数", strconv.Itoa(summary.CourseCount), "门", "", false, false)
				})

				if strings.TrimSpace(summary.GPANote) != "" {
					myui.Row(c).FillWidth().Padding(8, 18).Gap(8).AlignItems(myui.Center).
						Background(p.cardSecondary).BorderWidth(1, 0, 0, 0).BorderColor(p.hairline).Children(func() {
						myui.Icon(c, mainIcons.info).FontSize(13).TextColor(t.TextMuted).Shrink(0)
						myui.Text(c, summary.GPANote).FontSize(11).TextColor(t.TextMuted).Grow(1)
					})
				}
			})

			// 2. 本地筛选条：学期切换（全部学期 + 降序学期）+ 仅看不及格胶囊。
			myui.Column(c).Shrink(0).FillWidth().Gap(8).Children(func() {
				myui.Row(c).FillWidth().AlignItems(myui.Start).Gap(10).Children(func() {
					myui.Row(c).Grow(1).MinWidth(0).Wrap().Gap(6).AlignItems(myui.Center).Children(func() {
						if gradeFilterPill(c, "term-all", "全部学期", w.gradeTerm == "", false).Clicked() {
							w.applyGradeFilter("", w.gradeOnlyFailed)
						}
						for _, term := range report.Terms {
							term := term
							if gradeFilterPill(c, "term-"+term, term, w.gradeTerm == term, false).Clicked() {
								w.applyGradeFilter(term, w.gradeOnlyFailed)
							}
						}
					})

					if gradeFilterPill(c, "grade-only-failed", "仅看不及格", w.gradeOnlyFailed, true).Clicked() {
						w.applyGradeFilter(w.gradeTerm, !w.gradeOnlyFailed)
					}
				})

				if w.gradeTerm != "" || w.gradeOnlyFailed {
					myui.Row(c).FillWidth().Padding(0, 2).AlignItems(myui.Center).Gap(6).Children(func() {
						myui.Icon(c, mainIcons.filter).FontSize(12).TextColor(t.TextMuted).Shrink(0)
						sub := "当前筛选 " + strconv.Itoa(report.TermCourseCount) + " 门 · 共 " +
							formatCompactFloat(report.TermCredits) + " 学分"
						myui.Text(c, sub).FontSize(12).TextColor(t.TextMuted).FontFeatures("tnum")
					})
				}
			})

			// 3. 成绩列表。
			if len(report.Items) == 0 {
				mainCard(c).Grow(1).Children(func() {
					myui.Spacer(c)
					mainEmpty(c, "没有符合条件的课程成绩", "尝试切换学期或取消「仅看不及格」筛选")
					myui.Spacer(c)
				})
				return
			}

			myui.Scroll(c.Key("grades-list-scroll")).Grow(1).Height(0).FillWidth().
				TrackScroll(&w.gradeScroll).Gap(6).Children(func() {
				for i, item := range report.Items {
					item := item
					w.paintGradeRow(c, i, item)
				}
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

func gradeMetricCell(c *myui.Context, label, value, unit, sublabel string, emphasize, dividerRight bool) {
	p := mainPalette(c)
	t := c.Theme()
	cell := myui.Column(c).Grow(1).MinWidth(0).Padding(14, 18).Gap(4)
	if dividerRight {
		cell.BorderWidth(0, 1, 0, 0).BorderColor(p.hairline)
	}
	cell.Children(func() {
		myui.Text(c, label).FontSize(11).TextColor(t.TextMuted)
		myui.Row(c).AlignItems(myui.Baseline).Gap(4).Children(func() {
			valSize := float32(22)
			valColor := t.Text
			if emphasize {
				valSize = 26
				valColor = t.Accent
			}
			myui.Text(c, value).FontSize(valSize).FontWeight(600).TextColor(valColor).FontFeatures("tnum")
			if value != "—" && unit != "" {
				myui.Text(c, unit).FontSize(11).TextColor(t.TextMuted)
			}
		})
		if sublabel != "" {
			myui.Text(c, sublabel).FontSize(11).TextColor(t.TextMuted).FontFeatures("tnum")
		}
	})
}

func gradeFilterPill(c *myui.Context, key, label string, active, dangerTone bool) myui.Element {
	p := mainPalette(c)
	t := c.Theme()
	pill := myui.ButtonBase(c.Key(key)).Height(28).Padding(0, 12).Gap(6).Radius(14).
		Center().Label(label)

	fg := t.TextMuted
	switch {
	case active && dangerTone:
		fg = t.Danger
		pill.Background(p.dangerSoft).Border(1, p.dangerBorder)
	case active:
		fg = t.Accent
		pill.Background(p.accentSoft).Border(1, p.accentBorder)
	case pill.Pressed():
		fg = t.Text
		pill.Background(p.navPressed).Border(1, p.cardBorder)
	case pill.Hovered():
		fg = t.Text
		pill.Background(p.cardHover).Border(1, p.cardBorder)
	default:
		pill.Background(p.card).Border(1, p.cardBorder)
	}

	pill.Children(func() {
		if active && dangerTone {
			myui.Box(c).Size(6, 6).Radius(3).Background(t.Danger).Shrink(0)
		}
		txt := myui.Text(c, label).FontSize(12).TextColor(fg).FontFeatures("tnum").SingleLine()
		if active {
			txt.FontWeight(600)
		}
	})
	return pill
}

func (w *mainWindow) paintGradeRow(c *myui.Context, idx int, item model.GradeItem) {
	p := mainPalette(c)
	t := c.Theme()

	stripColor := t.Accent.Alpha(0.75)
	switch {
	case item.EvalRequired:
		stripColor = t.Warning
	case !item.Passed:
		stripColor = t.Danger
	case isMakeupOrRetake(item):
		stripColor = t.Warning
	}

	row := myui.ButtonBase(c.Key(struct {
		idx  int
		code string
		term string
	}{idx, item.CourseCode, item.Term})).FillWidth().Padding(12, 16).Gap(14).Radius(8).
		Background(p.card).Border(1, p.cardBorder).
		AlignItems(myui.Center).Justify(myui.Start).Label(mainTextOr(item.CourseName, "未命名课程"))
	if row.Pressed() {
		row.Background(p.navPressed)
	} else if row.Hovered() {
		row.Background(p.cardHover)
	}

	row.Children(func() {
		myui.Box(c).Width(3).Height(34).Radius(1.5).Background(stripColor).Shrink(0)

		myui.Column(c).Grow(1).MinWidth(0).Gap(5).Children(func() {
			myui.Row(c).AlignItems(myui.Center).Wrap().Gap(6).Children(func() {
				myui.Text(c, mainTextOr(item.CourseName, "未命名课程")).FontSize(14).FontWeight(600).
					TextColor(t.Text)
				if strings.TrimSpace(item.CourseAttr) != "" {
					mainBadge(c, item.CourseAttr, t.TextMuted, p.cardSubtle, false)
				}
				if strings.TrimSpace(item.ExamNature) != "" {
					if isMakeupOrRetake(item) {
						mainBadge(c, item.ExamNature, t.Warning, p.warningSoft, false)
					} else {
						mainBadge(c, item.ExamNature, t.TextMuted, p.cardSubtle, false)
					}
				}
				if strings.TrimSpace(item.Flag) != "" {
					mainBadge(c, item.Flag, t.Warning, p.warningSoft, false)
				}
			})

			var meta []string
			if strings.TrimSpace(item.Term) != "" {
				meta = append(meta, item.Term)
			}
			if strings.TrimSpace(item.CourseCode) != "" {
				meta = append(meta, item.CourseCode)
			}
			if strings.TrimSpace(item.Department) != "" {
				meta = append(meta, item.Department)
			}
			if len(meta) > 0 {
				myui.Text(c, strings.Join(meta, " · ")).FontSize(12).
					TextColor(t.TextMuted).FontFeatures("tnum")
			}
		})

		myui.Row(c).Shrink(0).AlignItems(myui.Center).Gap(16).Children(func() {
			myui.Column(c).Width(50).AlignItems(myui.End).Gap(2).Children(func() {
				myui.Text(c, "学分").FontSize(10).TextColor(t.TextMuted)
				myui.Text(c, formatCompactFloat(item.Credit)).FontSize(13).FontWeight(500).
					TextColor(t.Text).FontFeatures("tnum")
			})

			myui.Column(c).Width(52).AlignItems(myui.End).Gap(2).Children(func() {
				myui.Text(c, "绩点").FontSize(10).TextColor(t.TextMuted)
				gpaText := formatGradeFloat(item.GPA, 2)
				if item.EvalRequired {
					gpaText = "—"
				}
				myui.Text(c, gpaText).FontSize(13).FontWeight(500).
					TextColor(t.Text).FontFeatures("tnum")
			})

			myui.Row(c).Width(84).Justify(myui.End).AlignItems(myui.Center).Children(func() {
				switch {
				case item.EvalRequired:
					mainBadge(c, "请评教", t.Warning, p.warningSoft, true)
				case !item.Passed:
					myui.Row(c).Padding(3, 10).Radius(4).Background(p.dangerSoft).
						Border(1, p.dangerBorder).AlignItems(myui.Center).Children(func() {
						myui.Text(c, mainTextOr(item.ScoreText, "不及格")).FontSize(13).FontWeight(600).
							TextColor(t.Danger).FontFeatures("tnum").SingleLine()
					})
				default:
					myui.Text(c, mainTextOr(item.ScoreText, "—")).FontSize(16).FontWeight(600).
						TextColor(t.Text).FontFeatures("tnum").SingleLine()
				}
			})

			myui.Icon(c, mainIcons.chevronRight).FontSize(14).TextColor(t.TextMuted).Shrink(0)
		})
	})

	if row.Clicked() {
		w.openGradeDetail(item)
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
	p := mainPalette(c)
	t := c.Theme()
	item := w.gradeDialogItem

	myui.DialogBase(c.Key("grade-detail-dialog"), &w.gradeDialogOpen, func(backdrop, panel myui.Element) {
		backdrop.Background(p.backdrop)
		panel.Width(480).Radius(8).Background(p.card).
			Border(1, p.cardBorder).Shadow(0, 16, 40, 0, myui.RGBA(0, 0, 0, 0.26)).Clip().
			Transition(myui.ElementTransition{
				Duration: 150 * time.Millisecond,
				Enter:    &myui.Motion{Scale: 0.96, Opacity: 0},
			}).Children(func() {
			myui.Column(c).Padding(22, 24).Gap(16).Children(func() {
				myui.Row(c).AlignItems(myui.Center).Gap(10).Children(func() {
					myui.Text(c, mainTextOr(item.CourseName, "未命名课程")).FontSize(18).FontWeight(600).Grow(1)
					switch {
					case item.EvalRequired:
						mainBadge(c, "请评教", t.Warning, p.warningSoft, true)
					case !item.Passed:
						mainBadge(c, mainTextOr(item.ScoreText, "不及格"), t.Danger, p.dangerSoft, true)
					default:
						mainBadge(c, mainTextOr(item.ScoreText, "—"), t.Success, p.successSoft, false)
					}
					if fluentIconButton(c, "grade-dialog-x", mainIcons.close, "关闭弹窗", true).Clicked() {
						w.gradeDialogOpen = false
					}
				})

				// 关键成绩指标卡（未评教屏蔽分数与绩点，P2）。
				scoreDisplay := mainTextOr(item.ScoreText, "—")
				gpaDisplay := formatGradeFloat(item.GPA, 2)
				if item.EvalRequired {
					scoreDisplay = "请评教"
					gpaDisplay = "—"
				}
				myui.Row(c).FillWidth().Radius(6).Background(p.cardSecondary).Border(1, p.hairline).Children(func() {
					gradeDialogStat(c, "总成绩", scoreDisplay, true)
					gradeDialogStat(c, "学分", formatCompactFloat(item.Credit), true)
					gradeDialogStat(c, "绩点", gpaDisplay, false)
				})

				// 完整非敏感课程明细（不含任何教务内部 ID）。
				hoursText := "—"
				if item.Hours > 0 {
					hoursText = formatCompactFloat(item.Hours) + " 学时"
				}
				myui.Column(c).Padding(12, 14).Gap(10).Radius(6).Background(p.cardSecondary).
					Border(1, p.hairline).Children(func() {
					gradeMetaPair(c, "开课学期", mainTextOr(item.Term, "—"), "课程编号", mainTextOr(item.CourseCode, "—"))
					gradeMetaSingle(c, "开课单位", mainTextOr(item.Department, "—"))
					gradeMetaPair(c, "总学时", hoursText, "考核方式", mainTextOr(item.ExamMethod, "—"))
					gradeMetaPair(c, "考试性质", mainTextOr(item.ExamNature, "—"), "课程属性", mainTextOr(item.CourseAttr, "—"))
					gradeMetaSingle(c, "课程性质", mainTextOr(item.CourseNature, "—"))
					gradeMetaPair(c, "成绩标识", mainTextOr(item.Flag, "—"), "补重学期", mainTextOr(item.RetakeTerm, "—"))
				})
			})

			myui.Row(c).Padding(14, 24).Justify(myui.End).Background(p.dialogFooter).
				BorderWidth(1, 0, 0, 0).BorderColor(p.hairline).Children(func() {
				if fluentPrimaryButton(c, "grade-dialog-close", "关闭").Clicked() {
					w.gradeDialogOpen = false
				}
			})
		})
	})
}

func gradeDialogStat(c *myui.Context, label, value string, dividerRight bool) {
	p := mainPalette(c)
	t := c.Theme()
	cell := myui.Column(c).Grow(1).MinWidth(0).Padding(10, 14).Gap(2)
	if dividerRight {
		cell.BorderWidth(0, 1, 0, 0).BorderColor(p.hairline)
	}
	cell.Children(func() {
		myui.Text(c, label).FontSize(11).TextColor(t.TextMuted)
		myui.Text(c, value).FontSize(18).FontWeight(600).TextColor(t.Text).FontFeatures("tnum")
	})
}

func gradeMetaPair(c *myui.Context, k1, v1, k2, v2 string) {
	myui.Row(c).FillWidth().Gap(16).Children(func() {
		gradeMetaField(c, k1, v1).Grow(1).MinWidth(0)
		gradeMetaField(c, k2, v2).Grow(1).MinWidth(0)
	})
}

func gradeMetaSingle(c *myui.Context, k, v string) {
	gradeMetaField(c, k, v).FillWidth()
}

func gradeMetaField(c *myui.Context, label, value string) myui.Element {
	t := c.Theme()
	return myui.Row(c).AlignItems(myui.Start).Gap(8).Children(func() {
		myui.Text(c, label).Width(60).Shrink(0).FontSize(12).TextColor(t.TextMuted)
		myui.Text(c, value).FontSize(13).TextColor(t.Text).Selectable().Grow(1).MinWidth(0).FontFeatures("tnum")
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
