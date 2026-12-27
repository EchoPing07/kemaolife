//go:build windows || darwin || linux

package ui

import (
	"strconv"
	"strings"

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
	tk := tokens(c)
	report := w.state.TenSkillsReport

	myui.Column(c).Fill().Children(func() {
		w.paintInsetHeader(c, w.academicBreadcrumbs("十项全能"), func() {
			syncLabel := "尚未同步"
			if w.state.HasTenSkills && strings.TrimSpace(w.state.TenSkillsSyncedAt) != "" {
				syncLabel = "同步于 " + w.state.TenSkillsSyncedAt
			}
			myui.Text(c, syncLabel).FontSize(12).TextColor(tk.MutedForeground).
				FontFeatures("tnum").SingleLine().Shrink(0)

			if uiButton(c, "tenskills-refresh", "刷新", ButtonOpts{
				Variant:  BtnPrimary,
				Size:     SizeSm,
				Icon:     mainIcons.refresh,
				Disabled: w.state.TenSkillsLoading,
				Loading:  w.state.TenSkillsLoading,
			}).Clicked() && w.handler.OnTenSkillsRefresh != nil {
				w.handler.OnTenSkillsRefresh(w.tenSkillsModule, w.tenSkillsKind)
			}
		})

		if !w.state.HasTenSkills {
			myui.Column(c).Grow(1).Height(0).FillWidth().Padding(16, 24, 24, 24).Gap(10).Children(func() {
				uiLoadingBanner(c, w.state.TenSkillsLoading, "正在同步十项全能积分…")
				uiErrorBanner(c, w.state.TenSkillsError)
				uiCard(c).Grow(1).FillWidth().Center().Children(func() {
					if !w.state.TenSkillsLoading {
						uiEmptyState(c, mainIcons.trophy, "尚未同步十项全能",
							"点击右上角「刷新」获取第二课堂五育积分、排名与达标进度", nil)
					}
				})
			})
			return
		}

		myui.Scroll(c.Key("tenskills-page-scroll")).Grow(1).Height(0).FillWidth().
			TrackScroll(&w.tenSkillsScroll).Padding(16, 24, 24, 24).Gap(12).Children(func() {
			uiLoadingBanner(c, w.state.TenSkillsLoading, "正在同步十项全能积分…")
			uiErrorBanner(c, w.state.TenSkillsError)

			w.paintTenSkillsKpiAndRanks(c, report.Summary)
			w.paintTenSkillsWarningBanner(c, report.Summary, report.Warning)
			w.paintTenSkillsModulesGrid(c, report.Summary.Modules)
			w.paintTenSkillsDetailsTable(c, report)
		})
	})
}

func (w *mainWindow) paintTenSkillsKpiAndRanks(c *myui.Context, summary model.TenSkillsSummary) {
	tk := tokens(c)

	modCount := summary.ModuleCount
	if modCount <= 0 {
		modCount = 5
	}
	badgeTone := ToneWarning
	if summary.MetCount >= modCount {
		badgeTone = ToneSuccess
	}

	myui.Column(c).Shrink(0).FillWidth().Gap(8).Children(func() {
		myui.Grid(c).Columns(3).Gap(10).FillWidth().Children(func() {
			uiKpiCard(c, "第二课堂总分", mainIcons.trophy,
				formatCompactFloat(summary.TotalScore), "分", "", "", ToneDefault)
			uiKpiCard(c, "基础分", mainIcons.award,
				formatCompactFloat(summary.BaseScore), "分", "", "", ToneDefault)
			uiKpiCard(c, "五育达标", mainIcons.check,
				strconv.Itoa(summary.MetCount)+" / "+strconv.Itoa(modCount), "项", "",
				"达标 "+strconv.Itoa(summary.MetCount)+"/"+strconv.Itoa(modCount), badgeTone)
		})

		// 五级排名胶囊：严格遵循隐私原则，仅渲染非空项（绝不渲染空「年级」「专业」）。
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
		if len(ranks) > 0 {
			myui.Row(c).FillWidth().Wrap().Gap(6).AlignItems(myui.Center).Children(func() {
				myui.Text(c, "排名").FontSize(11).TextColor(tk.MutedForeground).SingleLine().Shrink(0)
				for _, rp := range ranks {
					myui.Row(c).Padding(4, 11).Gap(5).Radius(radiusFull).Background(tk.Muted).
						AlignItems(myui.Center).Shrink(0).Children(func() {
						myui.Text(c, rp.label).FontSize(11).TextColor(tk.MutedForeground).SingleLine()
						myui.Text(c, rp.value).FontSize(12).FontWeight(600).TextColor(tk.Foreground).
							FontFeatures("tnum").SingleLine()
					})
				}
			})
		}
	})
}

func (w *mainWindow) paintTenSkillsWarningBanner(c *myui.Context, summary model.TenSkillsSummary, warning model.TenSkillsWarning) {
	tk := tokens(c)

	hasMissingScores := len(warning.MissingScores) > 0
	hasMissingReq := len(warning.MissingRequired) > 0
	hasDeficit := hasMissingScores || hasMissingReq

	modCount := summary.ModuleCount
	if modCount <= 0 {
		modCount = 5
	}

	if !hasDeficit {
		if summary.MetCount >= modCount {
			desc := strings.TrimSpace(warning.SummaryText)
			if asOf := strings.TrimSpace(warning.AsOfDate); asOf != "" {
				if desc != "" {
					desc += " · 统计截至 " + asOf
				} else {
					desc = "统计截至 " + asOf
				}
			}
			uiAlert(c, ToneSuccess, mainIcons.check, "五育积分与必修项目均已达标", desc)
		} else if strings.TrimSpace(warning.SummaryText) != "" {
			uiAlert(c, ToneDefault, mainIcons.info, "", strings.TrimSpace(warning.SummaryText))
		}
		return
	}

	myui.Column(c).Shrink(0).FillWidth().Padding(12, 16).Gap(8).Radius(radiusMd).
		Background(tk.WarningSoft).Border(1, tk.WarningBorder).Children(func() {
		myui.Row(c).FillWidth().Wrap().AlignItems(myui.Center).Gap(8).Children(func() {
			myui.Row(c).AlignItems(myui.Center).Gap(6).Shrink(0).Children(func() {
				myui.Icon(c, mainIcons.alertTriangle).FontSize(15).TextColor(tk.Warning).Shrink(0)
				myui.Text(c, "达标预警提醒").FontSize(13).FontWeight(600).TextColor(tk.Warning).SingleLine()
				if strings.TrimSpace(warning.Stage) != "" {
					uiBadge(c, warning.Stage, ToneOutline)
				}
			})
			myui.Spacer(c)
			var meta []string
			if strings.TrimSpace(warning.ClassCompletedPercent) != "" {
				meta = append(meta, "班级达标 "+warning.ClassCompletedPercent)
			}
			if strings.TrimSpace(warning.AsOfDate) != "" {
				meta = append(meta, "截至 "+warning.AsOfDate)
			}
			if len(meta) > 0 {
				myui.Text(c, strings.Join(meta, " · ")).FontSize(11).
					TextColor(tk.MutedForeground).FontFeatures("tnum").SingleLine()
			}
		})

		if strings.TrimSpace(warning.SummaryText) != "" {
			myui.Text(c, warning.SummaryText).FontSize(12).TextColor(tk.Foreground).Selectable()
		}

		if hasMissingScores {
			myui.Row(c).FillWidth().Wrap().AlignItems(myui.Center).Gap(6).Children(func() {
				myui.Text(c, "缺分项").FontSize(11).FontWeight(600).TextColor(tk.Warning).
					SingleLine().Shrink(0)
				for _, ms := range warning.MissingScores {
					uiBadge(c, ms, ToneWarning)
				}
			})
		}

		if hasMissingReq {
			myui.Row(c).FillWidth().Wrap().AlignItems(myui.Center).Gap(6).Children(func() {
				myui.Text(c, "未修必修").FontSize(11).FontWeight(600).TextColor(tk.Destructive).
					SingleLine().Shrink(0)
				for _, mr := range warning.MissingRequired {
					uiBadge(c, mr, ToneDestructive)
				}
			})
		}
	})
}

func (w *mainWindow) paintTenSkillsModulesGrid(c *myui.Context, modules []model.TenSkillsModule) {
	if len(modules) == 0 {
		return
	}
	// 960×640 下也保持紧凑 5 列，避免 3+2 缺角。
	myui.Grid(c).Columns(5).Gap(8).FillWidth().Shrink(0).Children(func() {
		for _, mod := range modules {
			mod := mod
			paintTenSkillsModuleCard(c, mod)
		}
	})
}

func paintTenSkillsModuleCard(c *myui.Context, mod model.TenSkillsModule) {
	tk := tokens(c)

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

	barTone := ToneWarning
	badgeTone := ToneWarning
	statusLabel := mainTextOr(mod.StatusText, "未达标")
	if mod.Met {
		barTone = ToneSuccess
		badgeTone = ToneSuccess
		statusLabel = mainTextOr(mod.StatusText, "已达标")
	} else if mod.Deficit > 0 {
		statusLabel = "差 " + formatCompactFloat(mod.Deficit)
	}

	uiCardCompact(c).Key("ts-mod-"+mod.Key).FillWidth().Padding(10, 12).Gap(7).Children(func() {
		myui.Row(c).FillWidth().AlignItems(myui.Center).Justify(myui.SpaceBetween).Gap(4).Children(func() {
			myui.Text(c, mainTextOr(mod.Name, mod.Key)).FontSize(13).FontWeight(600).
				TextColor(tk.Foreground).SingleLine().Ellipsis("…").Shrink(1).MinWidth(0)
			uiBadge(c, statusLabel, badgeTone)
		})

		myui.Row(c).AlignItems(myui.Baseline).Gap(3).Children(func() {
			myui.Text(c, formatCompactFloat(mod.Total)).FontSize(18).FontWeight(600).
				TextColor(tk.Foreground).FontFeatures("tnum").SingleLine()
			myui.Text(c, "/ "+formatCompactFloat(mod.ScoreLine)).FontSize(11).
				TextColor(tk.MutedForeground).FontFeatures("tnum").SingleLine()
		})

		uiProgressBar(c, ratio, barTone, 5)

		myui.Row(c).FillWidth().AlignItems(myui.Center).Justify(myui.SpaceBetween).Gap(4).Children(func() {
			myui.Text(c, "加 +"+formatCompactFloat(mod.Bonus)).FontSize(10).
				TextColor(tk.MutedForeground).FontFeatures("tnum").SingleLine()
			dedText := "扣 0"
			if mod.Deduction != 0 {
				dedText = "扣 -" + formatCompactFloat(absFloat(mod.Deduction))
			}
			myui.Text(c, dedText).FontSize(10).TextColor(tk.MutedForeground).
				FontFeatures("tnum").SingleLine()
		})
	})
}

func (w *mainWindow) paintTenSkillsDetailsTable(c *myui.Context, report model.TenSkillsReport) {
	tk := tokens(c)
	items := report.Items

	columns := []DataTableColumn{
		{Title: "项目名称", Flex: 1, MinWidth: 210, Align: myui.Start},
		{Title: "类别", Width: 82, Align: myui.Start},
		{Title: "获得时间", Width: 96, Align: myui.Start},
		{Title: "分值", Width: 84, Align: myui.End},
	}

	uiDataTable(c, DataTableSpec{
		Key:       "tenskills-data-table",
		Columns:   columns,
		RowCount:  len(items),
		RowHeight: 54,
		MinTableW: 540,
		Toolbar: func() {
			myui.Column(c).FillWidth().Gap(8).Children(func() {
				myui.Row(c).FillWidth().Wrap().AlignItems(myui.Center).Gap(8).Children(func() {
					prevIdx := w.tenSkillsKindIdx
					tabList := uiTabs(c, "tenskills-kind-tabs", &w.tenSkillsKindIdx, "全部", "五育明细", "必修项目")
					if tabList.Changed() || w.tenSkillsKindIdx != prevIdx {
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
							if uiToggleChip(c, "ts-mod-filter-"+opt.shortLabel, opt.shortLabel, active).Clicked() {
								w.applyTenSkillsFilter(opt.value, w.tenSkillsKind)
							}
						}
					})
				})
			})
		},
		RenderCell: func(row, col int) {
			item := items[row]
			title := mainTextOr(item.Name, mainTextOr(item.Activity, "未命名条目"))
			isDeduction := item.Score < 0 || strings.Contains(item.Direction, "扣")

			switch col {
			case 0:
				myui.Column(c).Grow(1).MinWidth(0).Gap(3).Children(func() {
					myui.Row(c).FillWidth().AlignItems(myui.Center).Gap(6).Children(func() {
						myui.Text(c, title).FontSize(13).FontWeight(500).TextColor(tk.Foreground).
							SingleLine().Ellipsis("…").Tooltip(title).Shrink(1).MinWidth(0)
						if strings.TrimSpace(item.Module) != "" {
							uiBadge(c, item.Module, ToneOutline)
						}
						if strings.TrimSpace(item.Level) != "" {
							uiBadge(c, item.Level, ToneDefault)
						}
						if strings.TrimSpace(item.Award) != "" {
							uiBadge(c, item.Award, ToneWarning)
						}
					})

					var meta []string
					if act := strings.TrimSpace(item.Activity); act != "" && act != title {
						meta = append(meta, act)
					}
					if sub := strings.TrimSpace(item.SubCategory); sub != "" {
						meta = append(meta, sub)
					}
					if src := strings.TrimSpace(item.Source); src != "" {
						meta = append(meta, src)
					}
					if len(meta) > 0 {
						metaStr := strings.Join(meta, " · ")
						myui.Text(c, metaStr).FontSize(11).TextColor(tk.MutedForeground).
							SingleLine().Ellipsis("…").Tooltip(metaStr)
					}
				})
			case 1:
				if item.Kind == tenskills.KindRequired {
					uiBadge(c, "必修", ToneSuccess)
				} else {
					uiTableCellText(c, "五育明细", true, false)
				}
			case 2:
				uiTableCellText(c, mainTextOr(item.AwardedAt, "—"), true, true)
			case 3:
				scoreText := formatTenSkillsScore(item)
				scoreColor := tk.Foreground
				if isDeduction {
					scoreColor = tk.Destructive
				} else if item.Score > 0 {
					scoreColor = tk.Success
				}
				myui.Text(c, scoreText).FontSize(13).FontWeight(600).TextColor(scoreColor).
					FontFeatures("tnum").SingleLine()
			}
		},
		OnRowClick: func(row int) {
			w.openTenSkillsDetail(items[row])
		},
		Footer: func() {
			summaryLine := "共 " + strconv.Itoa(len(items)) + " 条明细 · 五育明细 " +
				strconv.Itoa(report.RegularCount) + " 条 · 必修项目 " + strconv.Itoa(report.RequiredCount) + " 条"
			myui.Text(c, summaryLine).FontSize(12).TextColor(tk.MutedForeground).
				FontFeatures("tnum").SingleLine()
		},
		Empty: func() {
			uiEmptyState(c, mainIcons.filter, "暂无符合条件的十项全能明细",
				"尝试切换类别或五育模块筛选条件", nil)
		},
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

func (w *mainWindow) openTenSkillsDetail(item model.TenSkillsItem) {
	w.tenSkillsDialogItem = item
	w.tenSkillsDialogOpen = true
}

func (w *mainWindow) paintTenSkillsDialog(c *myui.Context) {
	if !w.tenSkillsDialogOpen {
		return
	}
	tk := tokens(c)
	item := w.tenSkillsDialogItem
	title := mainTextOr(item.Name, mainTextOr(item.Activity, "十项全能明细"))
	kindLabel := "五育明细"
	if item.Kind == tenskills.KindRequired {
		kindLabel = "必修项目"
	}

	desc := kindLabel
	if mod := strings.TrimSpace(item.Module); mod != "" {
		desc = mod + " · " + kindLabel
	}

	_, winH := c.Size()
	bodyMaxH := winH - 310
	if bodyMaxH < 180 {
		bodyMaxH = 180
	}
	if bodyMaxH > 420 {
		bodyMaxH = 420
	}

	uiDialog(c, &w.tenSkillsDialogOpen, DialogSpec{
		Key:         "tenskills-detail-dialog",
		Title:       title,
		Description: desc,
		Width:       480,
		Body: func() {
			myui.Scroll(c.Key("tenskills-detail-scroll")).FillWidth().MaxHeight(bodyMaxH).
				Padding(0, 6, 0, 0).Gap(14).Children(func() {
				// 无嵌套外框的紧凑摘要带。
				myui.Row(c).FillWidth().Padding(10, 14).Gap(12).Radius(radiusMd).
					Background(tk.Muted).AlignItems(myui.Stretch).Children(func() {
					gradeDialogStat(c, "分值", formatTenSkillsScore(item))
					uiSeparator(c, true)
					gradeDialogStat(c, "类别", kindLabel)
					uiSeparator(c, true)
					gradeDialogStat(c, "方向", mainTextOr(item.Direction, "—"))
				})

				uiDetailMetaGrid(c, [][2]string{
					{"所属模块", mainTextOr(item.Module, "—")},
					{"子项目", mainTextOr(item.SubCategory, "—")},
					{"级别", mainTextOr(item.Level, "—")},
					{"奖项", mainTextOr(item.Award, "—")},
					{"获得时间", mainTextOr(item.AwardedAt, "—")},
					{"数据来源", mainTextOr(item.Source, "—")},
				})

				if strings.TrimSpace(item.Activity) != "" || strings.TrimSpace(item.Note) != "" {
					uiSeparator(c)
					myui.Column(c).FillWidth().Gap(2).Children(func() {
						if strings.TrimSpace(item.Activity) != "" {
							uiDetailMetaRow(c, "活动名称", item.Activity)
						}
						if strings.TrimSpace(item.Note) != "" {
							uiDetailMetaRow(c, "说明", item.Note)
						}
					})
				}
			})
		},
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
