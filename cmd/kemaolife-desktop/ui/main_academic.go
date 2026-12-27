//go:build windows || darwin || linux

package ui

import (
	"strconv"
	"strings"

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

func (w *mainWindow) academicBreadcrumbs(title string) []BreadcrumbItem {
	return []BreadcrumbItem{
		{
			Label:       "教务",
			AccessLabel: "返回教务",
			OnClick: func() {
				w.academicSubPage = academicSubOverview
				w.gradeDialogOpen = false
				w.tenSkillsDialogOpen = false
			},
		},
		{Label: title},
	}
}

func (w *mainWindow) paintAcademicOverview(c *myui.Context) {
	gradeSummary := w.state.GradesReport.Summary
	tsSummary := w.state.TenSkillsReport.Summary
	tsModCount := tsSummary.ModuleCount
	if tsModCount <= 0 {
		tsModCount = 5
	}

	myui.Column(c).Fill().Children(func() {
		w.paintInsetHeader(c, []BreadcrumbItem{{Label: "教务"}}, nil)

		myui.Scroll(c.Key("academic-hub-scroll")).Grow(1).Height(0).FillWidth().
			Padding(20, 24, 24, 24).Children(func() {
			myui.Column(c).FillWidth().Gap(14).Children(func() {
				uiSectionTitle(c, "可用功能", "点击卡片进入对应教务子视图")

				// 960×640 最小窗口下仍保持 3 列齐整，避免 2+1 孤卡失衡。
				myui.Grid(c).Columns(3).Gap(12).FillWidth().Children(func() {
					// 1. 课程成绩
					gradeBadgeText := "未同步"
					gradeBadgeTone := ToneDefault
					gradeSubtitle := "查看各学期课程成绩、官方 GPA 汇总与单科修读明细"
					gradeHighlight := ""
					gradeHint := "点击进入后读取本地快照，并按需同步最新成绩"
					if w.state.HasGrades {
						gradeBadgeText = strconv.Itoa(gradeSummary.CourseCount) + " 门课程"
						gradeBadgeTone = ToneOutline
						gradeSubtitle = "GPA " + formatGradeFloat(gradeSummary.GPA, 2) +
							" · 总学分 " + formatCompactFloat(gradeSummary.TotalCredits)
						gradeHighlight = "同步于 " + mainTextOr(w.state.GradesSyncedAt, "—")
						gradeHint = ""
					}
					if academicEntryCard(c, "academic-entry-grades", academicCardSpec{
						icon:          mainIcons.award,
						iconTone:      ToneDefault,
						title:         "课程成绩",
						badgeText:     gradeBadgeText,
						badgeTone:     gradeBadgeTone,
						subtitle:      gradeSubtitle,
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
					crBadgeTone := ToneDefault
					if w.state.HasClassroomMeta && strings.TrimSpace(w.state.ClassroomMeta.Term) != "" {
						crBadgeText = w.state.ClassroomMeta.Term
						crBadgeTone = ToneOutline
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
						iconTone:      ToneDefault,
						title:         "空教室",
						badgeText:     crBadgeText,
						badgeTone:     crBadgeTone,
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
					tsBadgeTone := ToneDefault
					tsIconTone := ToneDefault
					tsSubtitle := "第二课堂五育积分与达标进度"
					tsHighlight := ""
					tsHint := "点击进入后读取本地快照，并按需同步最新积分"
					if w.state.HasTenSkills {
						tsBadgeText = "达标 " + strconv.Itoa(tsSummary.MetCount) + "/" + strconv.Itoa(tsModCount)
						if tsSummary.MetCount >= tsModCount {
							tsBadgeTone = ToneSuccess
							tsIconTone = ToneSuccess
						} else {
							tsBadgeTone = ToneWarning
						}
						tsSubtitle = "总分 " + formatCompactFloat(tsSummary.TotalScore) +
							" · 达标 " + strconv.Itoa(tsSummary.MetCount) + "/" + strconv.Itoa(tsModCount)
						tsHighlight = "同步于 " + mainTextOr(w.state.TenSkillsSyncedAt, "—")
						tsHint = ""
					}
					if academicEntryCard(c, "academic-entry-tenskills", academicCardSpec{
						icon:          mainIcons.trophy,
						iconTone:      tsIconTone,
						title:         "十项全能",
						badgeText:     tsBadgeText,
						badgeTone:     tsBadgeTone,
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
}

type academicCardSpec struct {
	icon          *myui.SVG
	iconTone      SemanticTone
	title         string
	badgeText     string
	badgeTone     SemanticTone
	subtitle      string
	highlightText string
	hintText      string
	actionLabel   string
}

func academicEntryCard(c *myui.Context, key string, spec academicCardSpec) myui.Element {
	tk := tokens(c)

	iconBg, iconFg := tk.Muted, tk.Foreground
	if spec.iconTone == ToneSuccess {
		iconBg, iconFg = tk.SuccessSoft, tk.Success
	}

	card := myui.ButtonBase(c.Key(key)).FillWidth().MinHeight(184).Padding(0).Radius(radiusLg).
		Background(tk.Card).Border(1, tk.CardRing).
		AlignItems(myui.Stretch).Justify(myui.Start).Label(spec.title).
		FocusRing(true).FocusRingColor(tk.Ring.Alpha(0.28)).FocusRingOffset(2)
	applyCardElevation(card, tk)
	if card.Pressed() {
		card.Background(tk.AccentPressed).BorderColor(tk.BorderStrong)
	} else if card.Hovered() {
		card.Background(tk.TableRowHover).BorderColor(tk.BorderStrong)
	}

	card.Children(func() {
		myui.Column(c).FillWidth().Grow(1).Children(func() {
			// CardHeader：图标 + 标题 + 右侧状态徽章（无内层嵌套边框）。
			myui.Column(c).FillWidth().Padding(18, 18, 8, 18).Gap(12).Children(func() {
				myui.Row(c).FillWidth().AlignItems(myui.Center).Justify(myui.SpaceBetween).Gap(8).Children(func() {
					myui.Box(c).Size(36, 36).Radius(radiusMd).Center().Shrink(0).
						Background(iconBg).Children(func() {
						myui.Icon(c, spec.icon).FontSize(17).TextColor(iconFg)
					})
					if spec.badgeText != "" {
						uiBadge(c, spec.badgeText, spec.badgeTone)
					}
				})
				myui.Text(c, spec.title).FontSize(15).FontWeight(600).TextColor(tk.Foreground).
					SingleLine().Ellipsis("…").Tooltip(spec.title)
			})

			// CardContent：关键摘要与同步信息。
			myui.Column(c).FillWidth().Grow(1).Padding(0, 16, 12, 16).Gap(5).Children(func() {
				if spec.subtitle != "" {
					myui.Text(c, spec.subtitle).FontSize(12).TextColor(tk.MutedForeground).
						FontFeatures("tnum")
				}
				if spec.highlightText != "" {
					myui.Text(c, spec.highlightText).FontSize(12).FontWeight(500).
						TextColor(tk.Foreground).FontFeatures("tnum")
				} else if spec.hintText != "" {
					myui.Text(c, spec.hintText).FontSize(11).TextColor(tk.MutedForeground)
				}
			})

			uiSeparator(c)

			// CardFooter：底部统一动作出口。
			myui.Row(c).FillWidth().Padding(10, 16).AlignItems(myui.Center).
				Justify(myui.SpaceBetween).Gap(8).Children(func() {
				myui.Text(c, spec.actionLabel).FontSize(12).FontWeight(500).
					TextColor(tk.Foreground).SingleLine().Grow(1).MinWidth(0)
				myui.Icon(c, mainIcons.chevronRight).FontSize(14).
					TextColor(tk.MutedForeground).Shrink(0)
			})
		})
	})
	return card
}
