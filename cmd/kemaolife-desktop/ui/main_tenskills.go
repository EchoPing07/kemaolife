//go:build windows

package ui

import (
	"strconv"
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/tenskills"
	myui "github.com/egoist/mygo/ui"
)

var tenSkillsKindValues = []string{"", tenskills.KindRegular, tenskills.KindRequired}

type tenSkillsModuleFilterOpt struct {
	shortLabel string
	value      string
}

var tenSkillsModuleFilterOpts = []tenSkillsModuleFilterOpt{
	{shortLabel: "全部", value: ""},
	{shortLabel: "德", value: "德育"},
	{shortLabel: "智", value: "智育"},
	{shortLabel: "体", value: "体育"},
	{shortLabel: "美", value: "美育"},
	{shortLabel: "劳", value: "劳育"},
}

func (w *mainWindow) paintTenSkillsSubview(c *myui.Context) {
	t := c.Theme()
	windowW, _ := c.Size()
	contentW := windowW - w.sidebarWidth() - 56
	report := w.state.TenSkillsReport

	myui.Column(c).Fill().Children(func() {
		// 1. 顶部类 Win11 面包屑导航栏 + 同步时间与「刷新」按钮。
		myui.Column(c).Shrink(0).FillWidth().Padding(22, 28, 10, 28).Gap(10).Children(func() {
			w.paintAcademicBreadcrumb(c, "tenskills-back", "十项全能", func() {
				syncLabel := "尚未同步"
				if w.state.HasTenSkills && strings.TrimSpace(w.state.TenSkillsSyncedAt) != "" {
					syncLabel = "同步于 " + w.state.TenSkillsSyncedAt
				}
				myui.Text(c, syncLabel).FontSize(12).TextColor(t.TextMuted).
					FontFeatures("tnum").SingleLine()

				if fluentPrimaryButton(c, "tenskills-refresh", "").Disabled(w.state.TenSkillsLoading).
					Label("刷新").Children(func() {
					myui.Icon(c, mainIcons.refresh).FontSize(14)
					myui.Text(c, "刷新").FontSize(13).FontWeight(500).SingleLine()
				}).Clicked() && w.handler.OnTenSkillsRefresh != nil {
					w.handler.OnTenSkillsRefresh(w.tenSkillsModule, w.tenSkillsKind)
				}
			})

			mainLoading(c, w.state.TenSkillsLoading, "正在同步十项全能积分…")
			mainError(c, w.state.TenSkillsError)
		})

		if !w.state.HasTenSkills {
			myui.Column(c).Grow(1).Height(0).FillWidth().Padding(2, 28, 18, 28).Children(func() {
				mainCard(c).Grow(1).Children(func() {
					myui.Spacer(c)
					if !w.state.TenSkillsLoading {
						mainEmpty(c, "尚未同步十项全能", "点击右上角「刷新」获取第二课堂五育积分、排名与达标进度")
					}
					myui.Spacer(c)
				})
			})
			return
		}

		// 2. 主滚动区：总览汇总卡 + 预警横幅 + 五育进度卡 + 本地筛选明细。
		myui.Scroll(c.Key("tenskills-page-scroll")).Grow(1).Height(0).FillWidth().
			TrackScroll(&w.tenSkillsScroll).Padding(2, 28, 22, 28).Gap(14).Children(func() {
			w.paintTenSkillsSummaryCard(c, report.Summary)
			w.paintTenSkillsWarningBanner(c, report.Summary, report.Warning)
			w.paintTenSkillsModulesGrid(c, report.Summary.Modules, contentW)
			w.paintTenSkillsDetailsSection(c, report)
		})
	})
}

func (w *mainWindow) paintTenSkillsSummaryCard(c *myui.Context, summary model.TenSkillsSummary) {
	t := c.Theme()
	p := mainPalette(c)

	modCount := summary.ModuleCount
	if modCount <= 0 {
		modCount = 5
	}
	allMet := summary.MetCount >= modCount
	badgeFg, badgeBg := t.Accent, p.accentSoft
	if allMet {
		badgeFg, badgeBg = t.Success, p.successSoft
	}

	type rankPill struct{ label, value string }
	var ranks []rankPill
	for _, rp := range []rankPill{
		{"全校", summary.Rank.School},
		{"学院", summary.Rank.College},
		{"年级", summary.Rank.Grade},
		{"专业", summary.Rank.Major},
		{"班级", summary.Rank.Class},
	} {
		if strings.TrimSpace(rp.value) != "" {
			ranks = append(ranks, rankPill{label: rp.label, value: strings.TrimSpace(rp.value)})
		}
	}

	myui.Column(c).Shrink(0).FillWidth().Radius(8).Background(p.card).
		Border(1, p.cardBorder).Shadow(0, 1, 2, 0, p.cardShadow).Children(func() {
		// 卡片顶栏。
		myui.Row(c).FillWidth().Padding(10, 18).AlignItems(myui.Center).Gap(10).
			BorderWidth(0, 0, 1, 0).BorderColor(p.hairline).Children(func() {
			myui.Icon(c, mainIcons.trophy).FontSize(15).TextColor(t.Text)
			myui.Text(c, "五育十项总览").FontSize(13).FontWeight(600).TextColor(t.Text)
			mainBadge(c, "达标 "+strconv.Itoa(summary.MetCount)+"/"+strconv.Itoa(modCount), badgeFg, badgeBg, true)
			myui.Spacer(c)
			myui.Text(c, "同步于 "+mainTextOr(w.state.TenSkillsSyncedAt, "—")).
				FontSize(11).TextColor(t.TextMuted).FontFeatures("tnum")
		})

		// 大号总分 + 基础分 + 达标计数。
		myui.Row(c).FillWidth().AlignItems(myui.Stretch).Children(func() {
			gradeMetricCell(c, "第二课堂总分", formatCompactFloat(summary.TotalScore), "分", "", true, true)
			gradeMetricCell(c, "基础分", formatCompactFloat(summary.BaseScore), "分", "", false, true)
			gradeMetricCell(c, "五育达标", strconv.Itoa(summary.MetCount)+" / "+strconv.Itoa(modCount), "项", "", false, false)
		})

		// 五级排名胶囊（非空才展示）。
		if len(ranks) > 0 {
			myui.Row(c).FillWidth().Wrap().Padding(10, 18).Gap(8).AlignItems(myui.Center).
				Background(p.cardSecondary).BorderWidth(1, 0, 0, 0).BorderColor(p.hairline).Children(func() {
				myui.Text(c, "排名").FontSize(11).TextColor(t.TextMuted).SingleLine()
				for _, rp := range ranks {
					myui.Row(c).Padding(3, 10).Gap(5).Radius(12).Background(p.card).
						Border(1, p.cardBorder).AlignItems(myui.Center).Children(func() {
						myui.Text(c, rp.label).FontSize(11).TextColor(t.TextMuted).SingleLine()
						myui.Text(c, rp.value).FontSize(12).FontWeight(600).TextColor(t.Text).FontFeatures("tnum").SingleLine()
					})
				}
			})
		}
	})
}

func (w *mainWindow) paintTenSkillsWarningBanner(c *myui.Context, summary model.TenSkillsSummary, warning model.TenSkillsWarning) {
	t := c.Theme()
	p := mainPalette(c)

	hasMissingScores := len(warning.MissingScores) > 0
	hasMissingReq := len(warning.MissingRequired) > 0
	hasDeficit := hasMissingScores || hasMissingReq

	modCount := summary.ModuleCount
	if modCount <= 0 {
		modCount = 5
	}

	if !hasDeficit {
		// 全部达标时温和提示已达标。
		if summary.MetCount >= modCount {
			myui.Row(c).Shrink(0).FillWidth().Padding(12, 16).Gap(10).Radius(8).
				Background(p.successSoft).Border(1, p.successBorder).AlignItems(myui.Center).Children(func() {
				myui.Icon(c, mainIcons.check).FontSize(16).TextColor(t.Success).Shrink(0)
				myui.Column(c).Grow(1).MinWidth(0).Gap(3).Children(func() {
					myui.Text(c, "五育积分与必修项目均已达标").FontSize(13).FontWeight(600).TextColor(t.Success)
					if sub := strings.TrimSpace(warning.SummaryText); sub != "" {
						myui.Text(c, sub).FontSize(12).TextColor(t.Text).Selectable()
					}
				})
				if strings.TrimSpace(warning.AsOfDate) != "" {
					myui.Text(c, "统计截至 "+warning.AsOfDate).FontSize(11).TextColor(t.TextMuted).FontFeatures("tnum").SingleLine()
				}
			})
		} else if strings.TrimSpace(warning.SummaryText) != "" {
			mainInfoBar(c, mainIcons.info, warning.SummaryText, t.Accent, p.accentSoft, p.accentBorder)
		}
		return
	}

	// 有缺分或未修必修项：突出展示预警横幅卡片。
	myui.Column(c).Shrink(0).FillWidth().Padding(14, 16).Gap(10).Radius(8).
		Background(p.warningSoft).Border(1, p.warningBorder).Children(func() {
		myui.Row(c).FillWidth().AlignItems(myui.Center).Gap(8).Children(func() {
			myui.Icon(c, mainIcons.alertTriangle).FontSize(16).TextColor(t.Warning).Shrink(0)
			myui.Text(c, "达标预警提醒").FontSize(13).FontWeight(600).TextColor(t.Warning)
			if strings.TrimSpace(warning.Stage) != "" {
				mainBadge(c, warning.Stage, t.Warning, p.card, false)
			}
			myui.Spacer(c)
			var meta []string
			if strings.TrimSpace(warning.ClassCompletedPercent) != "" {
				meta = append(meta, "班级达标 "+warning.ClassCompletedPercent)
			}
			if strings.TrimSpace(warning.AsOfDate) != "" {
				meta = append(meta, "截至 "+warning.AsOfDate)
			}
			if len(meta) > 0 {
				myui.Text(c, strings.Join(meta, " · ")).FontSize(11).TextColor(t.TextMuted).FontFeatures("tnum").SingleLine()
			}
		})

		if strings.TrimSpace(warning.SummaryText) != "" {
			myui.Text(c, warning.SummaryText).FontSize(12).TextColor(t.Text).Selectable()
		}

		if hasMissingScores {
			myui.Row(c).FillWidth().Wrap().AlignItems(myui.Center).Gap(6).Children(func() {
				myui.Text(c, "缺分项").FontSize(11).FontWeight(600).TextColor(t.Warning).SingleLine()
				for _, ms := range warning.MissingScores {
					mainBadge(c, ms, t.Warning, p.card, false)
				}
			})
		}

		if hasMissingReq {
			myui.Row(c).FillWidth().Wrap().AlignItems(myui.Center).Gap(6).Children(func() {
				myui.Text(c, "未修必修").FontSize(11).FontWeight(600).TextColor(t.Danger).SingleLine()
				for _, mr := range warning.MissingRequired {
					mainBadge(c, mr, t.Danger, p.dangerSoft, false)
				}
			})
		}
	})
}

func (w *mainWindow) paintTenSkillsModulesGrid(c *myui.Context, modules []model.TenSkillsModule, contentW float32) {
	if len(modules) == 0 {
		return
	}
	cols := 5
	if contentW < 760 {
		cols = 3
	}

	myui.Grid(c).Columns(cols).Gap(10).FillWidth().Children(func() {
		for _, mod := range modules {
			mod := mod
			paintTenSkillsModuleCard(c, mod)
		}
	})
}

func paintTenSkillsModuleCard(c *myui.Context, mod model.TenSkillsModule) {
	t := c.Theme()
	p := mainPalette(c)

	ratio := float32(0)
	if mod.ScoreLine > 0 {
		ratio = float32(mod.Total / mod.ScoreLine)
		if ratio < 0 {
			ratio = 0
		}
		if ratio > 1 {
			ratio = 1
		}
	} else if mod.Met {
		ratio = 1
	}

	barColor := t.Accent
	badgeFg, badgeBg := t.Warning, p.warningSoft
	statusLabel := mainTextOr(mod.StatusText, "未达标")
	if mod.Met {
		barColor = t.Success
		badgeFg, badgeBg = t.Success, p.successSoft
		statusLabel = mainTextOr(mod.StatusText, "已达标")
	} else if mod.Deficit > 0 {
		statusLabel = "差 " + formatCompactFloat(mod.Deficit)
	}

	myui.Column(c.Key("ts-mod-"+mod.Key)).FillWidth().Padding(13, 14).Gap(9).Radius(8).
		Background(p.card).Border(1, p.cardBorder).Shadow(0, 1, 2, 0, p.cardShadow).Children(func() {
		myui.Row(c).FillWidth().AlignItems(myui.Center).Justify(myui.SpaceBetween).Gap(4).Children(func() {
			myui.Text(c, mainTextOr(mod.Name, mod.Key)).FontSize(14).FontWeight(600).TextColor(t.Text).SingleLine()
			mainBadge(c, statusLabel, badgeFg, badgeBg, false)
		})

		myui.Row(c).AlignItems(myui.Baseline).Gap(4).Children(func() {
			myui.Text(c, formatCompactFloat(mod.Total)).FontSize(20).FontWeight(600).
				TextColor(t.Text).FontFeatures("tnum").SingleLine()
			myui.Text(c, "/ "+formatCompactFloat(mod.ScoreLine)).FontSize(12).
				TextColor(t.TextMuted).FontFeatures("tnum").SingleLine()
		})

		// Fluent 圆角进度条。
		trackBg := p.cardSubtle
		fillRatio := ratio
		fillFg := barColor
		myui.Box(c).FillWidth().Height(6).Radius(3).Draw(func(pt *myui.Painter, r myui.Rect) {
			pt.Fill(r, trackBg, 3)
			if fillRatio > 0 && r.W > 0 {
				w := r.W * fillRatio
				if w < 6 {
					w = 6
				}
				if w > r.W {
					w = r.W
				}
				pt.Fill(myui.Rect{X: r.X, Y: r.Y, W: w, H: r.H}, fillFg, 3)
			}
		})

		myui.Row(c).FillWidth().AlignItems(myui.Center).Justify(myui.SpaceBetween).Gap(4).Children(func() {
			myui.Text(c, "加 +"+formatCompactFloat(mod.Bonus)).FontSize(11).TextColor(t.TextMuted).FontFeatures("tnum").SingleLine()
			dedText := "扣 0"
			if mod.Deduction != 0 {
				dedText = "扣 -" + formatCompactFloat(absFloat(mod.Deduction))
			}
			myui.Text(c, dedText).FontSize(11).TextColor(t.TextMuted).FontFeatures("tnum").SingleLine()
		})
	})
}

func (w *mainWindow) paintTenSkillsDetailsSection(c *myui.Context, report model.TenSkillsReport) {
	t := c.Theme()

	// 1. 筛选栏：分段切换（全部 / 五育明细 / 必修项目）+ 五育模块过滤（全部 / 德 / 智 / 体 / 美 / 劳）。
	myui.Column(c).Shrink(0).FillWidth().Gap(8).Children(func() {
		myui.Row(c).FillWidth().Wrap().AlignItems(myui.Center).Gap(10).Children(func() {
			if fluentSegmented(c, "tenskills-kind-seg", &w.tenSkillsKindIdx, "全部", "五育明细", "必修项目").
				Label("明细类别").Changed() {
				kind := ""
				if w.tenSkillsKindIdx >= 0 && w.tenSkillsKindIdx < len(tenSkillsKindValues) {
					kind = tenSkillsKindValues[w.tenSkillsKindIdx]
				}
				w.applyTenSkillsFilter(w.tenSkillsModule, kind)
			}

			myui.Spacer(c)

			myui.Row(c).Wrap().AlignItems(myui.Center).Gap(6).Children(func() {
				for _, opt := range tenSkillsModuleFilterOpts {
					opt := opt
					active := w.tenSkillsModule == opt.value
					if gradeFilterPill(c, "ts-mod-filter-"+opt.shortLabel, opt.shortLabel, active, false).Clicked() {
						w.applyTenSkillsFilter(opt.value, w.tenSkillsKind)
					}
				}
			})
		})

		myui.Row(c).FillWidth().Padding(0, 2).AlignItems(myui.Center).Gap(6).Children(func() {
			myui.Icon(c, mainIcons.filter).FontSize(12).TextColor(t.TextMuted).Shrink(0)
			summaryLine := "共 " + strconv.Itoa(len(report.Items)) + " 条明细 · 五育明细 " +
				strconv.Itoa(report.RegularCount) + " 条 · 必修项目 " + strconv.Itoa(report.RequiredCount) + " 条"
			myui.Text(c, summaryLine).FontSize(12).TextColor(t.TextMuted).FontFeatures("tnum")
		})
	})

	// 2. 明细列表。
	if len(report.Items) == 0 {
		mainCard(c).FillWidth().MinHeight(160).Children(func() {
			myui.Spacer(c)
			mainEmpty(c, "暂无符合条件的十项全能明细", "尝试切换类别或五育模块筛选条件")
			myui.Spacer(c)
		})
		return
	}

	myui.Column(c).FillWidth().Gap(6).Children(func() {
		for i, item := range report.Items {
			item := item
			w.paintTenSkillsRow(c, i, item)
		}
	})
}

func (w *mainWindow) applyTenSkillsFilter(module, kind string) {
	if w.tenSkillsModule == module && w.tenSkillsKind == kind {
		return
	}
	w.tenSkillsModule = module
	w.tenSkillsKind = kind
	switch kind {
	case tenskills.KindRegular:
		w.tenSkillsKindIdx = 1
	case tenskills.KindRequired:
		w.tenSkillsKindIdx = 2
	default:
		w.tenSkillsKindIdx = 0
	}
	if w.handler.OnTenSkillsFilter != nil {
		w.handler.OnTenSkillsFilter(module, kind)
	}
}

func (w *mainWindow) paintTenSkillsRow(c *myui.Context, idx int, item model.TenSkillsItem) {
	p := mainPalette(c)
	t := c.Theme()

	isDeduction := item.Score < 0 || strings.Contains(item.Direction, "扣")
	stripColor := t.Accent.Alpha(0.75)
	if isDeduction {
		stripColor = t.Danger
	} else if item.Kind == tenskills.KindRequired {
		stripColor = t.Success.Alpha(0.85)
	}

	title := mainTextOr(item.Name, mainTextOr(item.Activity, "未命名条目"))
	row := myui.ButtonBase(c.Key(struct {
		idx    int
		kind   string
		module string
		name   string
	}{idx, item.Kind, item.Module, title})).FillWidth().Padding(12, 16).Gap(14).Radius(8).
		Background(p.card).Border(1, p.cardBorder).
		AlignItems(myui.Center).Justify(myui.Start).Label(title)
	if row.Pressed() {
		row.Background(p.navPressed)
	} else if row.Hovered() {
		row.Background(p.cardHover)
	}

	row.Children(func() {
		myui.Box(c).Width(3).Height(34).Radius(1.5).Background(stripColor).Shrink(0)

		myui.Column(c).Grow(1).MinWidth(0).Gap(5).Children(func() {
			myui.Row(c).AlignItems(myui.Center).Wrap().Gap(6).Children(func() {
				if strings.TrimSpace(item.Module) != "" {
					mainBadge(c, item.Module, t.Accent, p.accentSoft, false)
				}
				if item.Kind == tenskills.KindRequired {
					mainBadge(c, "必修", t.Success, p.successSoft, false)
				}
				myui.Text(c, title).FontSize(14).FontWeight(600).TextColor(t.Text)
				if strings.TrimSpace(item.Level) != "" {
					mainBadge(c, item.Level, t.TextMuted, p.cardSubtle, false)
				}
				if strings.TrimSpace(item.Award) != "" {
					mainBadge(c, item.Award, t.Warning, p.warningSoft, false)
				}
			})

			var meta []string
			if act := strings.TrimSpace(item.Activity); act != "" && act != title {
				meta = append(meta, act)
			}
			if sub := strings.TrimSpace(item.SubCategory); sub != "" {
				meta = append(meta, sub)
			}
			if at := strings.TrimSpace(item.AwardedAt); at != "" {
				meta = append(meta, at)
			}
			if src := strings.TrimSpace(item.Source); src != "" {
				meta = append(meta, src)
			}
			if len(meta) > 0 {
				myui.Text(c, strings.Join(meta, " · ")).FontSize(12).
					TextColor(t.TextMuted).FontFeatures("tnum")
			}
		})

		myui.Row(c).Shrink(0).AlignItems(myui.Center).Gap(12).Children(func() {
			scoreText := formatTenSkillsScore(item)
			scoreColor := t.Text
			if isDeduction {
				scoreColor = t.Danger
			} else if item.Score > 0 {
				scoreColor = t.Success
			}
			myui.Text(c, scoreText).FontSize(15).FontWeight(600).TextColor(scoreColor).
				FontFeatures("tnum").SingleLine()
			myui.Icon(c, mainIcons.chevronRight).FontSize(14).TextColor(t.TextMuted).Shrink(0)
		})
	})

	if row.Clicked() {
		w.openTenSkillsDetail(item)
	}
}

func (w *mainWindow) openTenSkillsDetail(item model.TenSkillsItem) {
	w.tenSkillsDialogItem = item
	w.tenSkillsDialogOpen = true
}

func (w *mainWindow) paintTenSkillsDialog(c *myui.Context) {
	if !w.tenSkillsDialogOpen {
		return
	}
	p := mainPalette(c)
	t := c.Theme()
	item := w.tenSkillsDialogItem
	title := mainTextOr(item.Name, mainTextOr(item.Activity, "十项全能明细"))
	kindLabel := "五育明细"
	if item.Kind == tenskills.KindRequired {
		kindLabel = "必修项目"
	}

	myui.DialogBase(c.Key("tenskills-detail-dialog"), &w.tenSkillsDialogOpen, func(backdrop, panel myui.Element) {
		backdrop.Background(p.backdrop)
		panel.Width(480).Radius(8).Background(p.card).
			Border(1, p.cardBorder).Shadow(0, 16, 40, 0, myui.RGBA(0, 0, 0, 0.26)).Clip().
			Transition(myui.ElementTransition{
				Duration: 150 * time.Millisecond,
				Enter:    &myui.Motion{Scale: 0.96, Opacity: 0},
			}).Children(func() {
			myui.Column(c).Padding(22, 24).Gap(16).Children(func() {
				myui.Row(c).AlignItems(myui.Center).Gap(10).Children(func() {
					myui.Text(c, title).FontSize(18).FontWeight(600).Grow(1)
					if strings.TrimSpace(item.Module) != "" {
						mainBadge(c, item.Module, t.Accent, p.accentSoft, false)
					}
					if fluentIconButton(c, "tenskills-dialog-x", mainIcons.close, "关闭弹窗", true).Clicked() {
						w.tenSkillsDialogOpen = false
					}
				})

				myui.Row(c).FillWidth().Radius(6).Background(p.cardSecondary).Border(1, p.hairline).Children(func() {
					gradeDialogStat(c, "分值", formatTenSkillsScore(item), true)
					gradeDialogStat(c, "类别", kindLabel, true)
					gradeDialogStat(c, "方向", mainTextOr(item.Direction, "—"), false)
				})

				myui.Column(c).Padding(12, 14).Gap(10).Radius(6).Background(p.cardSecondary).
					Border(1, p.hairline).Children(func() {
					gradeMetaPair(c, "所属模块", mainTextOr(item.Module, "—"), "子项目", mainTextOr(item.SubCategory, "—"))
					if strings.TrimSpace(item.Activity) != "" {
						gradeMetaSingle(c, "活动名称", item.Activity)
					}
					gradeMetaPair(c, "级别", mainTextOr(item.Level, "—"), "奖项", mainTextOr(item.Award, "—"))
					gradeMetaPair(c, "获得时间", mainTextOr(item.AwardedAt, "—"), "数据来源", mainTextOr(item.Source, "—"))
					if strings.TrimSpace(item.Note) != "" {
						gradeMetaSingle(c, "说明", item.Note)
					}
				})
			})

			myui.Row(c).Padding(14, 24).Justify(myui.End).Background(p.dialogFooter).
				BorderWidth(1, 0, 0, 0).BorderColor(p.hairline).Children(func() {
				if fluentPrimaryButton(c, "tenskills-dialog-close", "关闭").Clicked() {
					w.tenSkillsDialogOpen = false
				}
			})
		})
	})
}

func formatTenSkillsScore(item model.TenSkillsItem) string {
	val := formatCompactFloat(absFloat(item.Score))
	if item.Score < 0 || strings.Contains(item.Direction, "扣") {
		return "-" + val + " 分"
	}
	if item.Score > 0 {
		return "+" + val + " 分"
	}
	return val + " 分"
}

func absFloat(v float64) float64 {
	if v < 0 {
		return -v
	}
	return v
}
