package main

import (
	"context"
	"fmt"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// cmdTenSkills 实现 `tenskills [--module <德育|智育|体育|美育|劳育>] [--kind <all|regular|required>]`
// 与 `tenskills sync`（docs/contract.md §2 / §7.7）。
//
// 查询类命令走 RefreshFirst：每次先联网刷新十项全能快照，刷新失败且有旧快照时
// 回落旧快照并标 stale:true + syncedAt（退出码 0）；tenskills sync 只刷新不回落。
func cmdTenSkills(ctx context.Context, opts options, rt *session, args []string) error {
	if len(args) > 0 && args[0] == "sync" {
		if len(args) > 1 {
			return model.NewError(model.CodeInvalidArgument,
				"tenskills sync 不接受额外参数 "+quote(args[1]))
		}
		return tenSkillsSync(ctx, opts, rt)
	}

	filter, err := parseTenSkillsFilter(args)
	if err != nil {
		return err
	}
	return tenSkillsReport(ctx, opts, rt, filter)
}

func parseTenSkillsFilter(args []string) (app.TenSkillsFilter, error) {
	var filter app.TenSkillsFilter
	for i := 0; i < len(args); i++ {
		name, value, hasValue := splitFlag(args[i])
		switch name {
		case "--module":
			v, err := flagValue(name, value, hasValue, args, &i)
			if err != nil {
				return filter, err
			}
			m := strings.TrimSpace(v)
			switch m {
			case "德育", "智育", "体育", "美育", "劳育":
				filter.Module = m
			default:
				return filter, model.NewError(model.CodeInvalidArgument,
					"无效的五育模块 "+quote(v)+"，仅支持：德育、智育、体育、美育、劳育")
			}
		case "--kind":
			v, err := flagValue(name, value, hasValue, args, &i)
			if err != nil {
				return filter, err
			}
			k := strings.ToLower(strings.TrimSpace(v))
			switch k {
			case "all", "regular", "required":
				filter.Kind = k
			default:
				return filter, model.NewError(model.CodeInvalidArgument,
					"无效的明细类别 "+quote(v)+"，仅支持：all、regular、required")
			}
		default:
			return filter, model.NewError(model.CodeInvalidArgument,
				"未知参数 "+quote(args[i])+"，可用：kemaolife tenskills [--module <德育|智育|体育|美育|劳育>] [--kind <all|regular|required>] 或 kemaolife tenskills sync")
		}
	}
	return filter, nil
}

func tenSkillsSync(ctx context.Context, opts options, rt *session) error {
	cfg, err := app.LoadConfig(rt.deps)
	if err != nil {
		return err
	}
	result, err := app.SyncTenSkills(ctx, rt.deps, cfg)
	if err != nil {
		return err
	}
	return envelope(opts, model.Envelope{
		OK:       true,
		Data:     result,
		TS:       formatNow(rt),
		SyncedAt: result.SyncedAt,
	}, func() {
		writeStdout(renderTenSkillsSync(result))
	})
}

func tenSkillsReport(ctx context.Context, opts options, rt *session, filter app.TenSkillsFilter) error {
	cfg, err := app.LoadConfig(rt.deps)
	if err != nil {
		return err
	}
	result, err := app.GetTenSkills(ctx, rt.deps, cfg, filter, app.RefreshFirst)
	if err != nil {
		return err
	}
	syncedAt := formatSyncedAt(result.SyncedAt)
	if syncedAt == "" {
		syncedAt = result.Report.SyncedAt
	}
	env := model.Envelope{
		OK:       true,
		Data:     result.Report,
		TS:       formatNow(rt),
		Stale:    model.BoolPtr(result.Stale),
		SyncedAt: syncedAt,
	}
	return envelope(opts, env, func() {
		writeStdout(renderTenSkills(result.Report, result.Stale, syncedAt))
	})
}

func renderTenSkillsSync(r model.TenSkillsSyncResult) string {
	var b strings.Builder
	b.WriteString("同步完成：" + r.SyncedAt + "\n")
	b.WriteString(fmt.Sprintf("总分 %s，基础分 %s，达标 %d/5 项，常规明细 %d 条，必修项目 %d 条\n",
		formatFloatTrim(r.TotalScore), formatFloatTrim(r.BaseScore), r.MetCount, r.RegularCount, r.RequiredCount))
	return b.String()
}

func renderTenSkills(r model.TenSkillsReport, stale bool, syncedAt string) string {
	var b strings.Builder
	if stale {
		if syncedAt != "" {
			b.WriteString("刷新失败，以下为旧快照（同步时间：" + syncedAt + "）\n")
		} else {
			b.WriteString("刷新失败，以下为旧快照\n")
		}
	} else if syncedAt != "" {
		b.WriteString("同步时间：" + syncedAt + "\n")
	}

	s := r.Summary
	moduleTotal := s.ModuleCount
	if moduleTotal <= 0 {
		moduleTotal = len(s.Modules)
	}
	b.WriteString(fmt.Sprintf("十项全能总览：总分 %s  基础分 %s  达标 %d/%d 项\n",
		formatFloatTrim(s.TotalScore), formatFloatTrim(s.BaseScore), s.MetCount, moduleTotal))

	if rankText := formatTenSkillsRank(s.Rank); rankText != "" {
		b.WriteString("五级排名：" + rankText + "\n")
	}

	if len(s.Modules) > 0 {
		b.WriteString("\n")
		modRows := make([][]string, 0, len(s.Modules))
		for _, m := range s.Modules {
			status := strings.TrimSpace(m.StatusText)
			if status == "" {
				if m.Met {
					status = "已达标"
				} else {
					status = "差 " + formatFloatTrim(m.Deficit) + " 分"
				}
			}
			modRows = append(modRows, []string{
				orDefault(m.Name, m.Key),
				formatFloatTrim(m.Total),
				formatFloatTrim(m.ScoreLine),
				formatFloatTrim(m.Bonus),
				formatFloatTrim(m.Deduction),
				status,
			})
		}
		b.WriteString(renderTable([]string{"模块", "当前分", "达标线", "加分", "扣分", "状态"}, modRows))
	}

	if warnText := renderTenSkillsWarning(r.Warning); warnText != "" {
		b.WriteString("\n" + warnText)
	}

	b.WriteString("\n")
	var filters []string
	if r.ModuleFilter != "" {
		filters = append(filters, "模块 "+r.ModuleFilter)
	}
	if r.KindFilter != "" && r.KindFilter != "all" {
		filters = append(filters, "类别 "+tenSkillsKindLabel(r.KindFilter))
	}
	if len(filters) > 0 {
		b.WriteString(fmt.Sprintf("筛选结果（%s）：常规 %d 条  必修 %d 条  共 %d 条\n",
			strings.Join(filters, "，"), r.RegularCount, r.RequiredCount, len(r.Items)))
	} else {
		b.WriteString(fmt.Sprintf("明细记录：常规 %d 条  必修 %d 条  共 %d 条\n",
			r.RegularCount, r.RequiredCount, len(r.Items)))
	}

	if len(r.Items) == 0 {
		b.WriteString("暂无符合条件的十项全能记录\n")
		return b.String()
	}

	b.WriteString("\n")
	rows := make([][]string, 0, len(r.Items))
	for _, it := range r.Items {
		kindCol := tenSkillsItemKindCol(it)
		nameCol := orDefault(it.Name, orDefault(it.SubCategory, "-"))
		detailCol := formatTenSkillsItemDetail(it)
		rows = append(rows, []string{
			kindCol,
			orDefault(it.Module, "-"),
			nameCol,
			detailCol,
			formatFloatTrim(it.Score),
			orDefault(it.AwardedAt, "-"),
		})
	}
	b.WriteString(renderTable([]string{"类别", "模块", "项目名称", "活动/说明", "分值", "获得时间"}, rows))
	return b.String()
}

func formatTenSkillsRank(rank model.TenSkillsRank) string {
	var parts []string
	if strings.TrimSpace(rank.School) != "" {
		parts = append(parts, "全校 "+strings.TrimSpace(rank.School))
	}
	if strings.TrimSpace(rank.College) != "" {
		parts = append(parts, "学院 "+strings.TrimSpace(rank.College))
	}
	if strings.TrimSpace(rank.Grade) != "" {
		parts = append(parts, "年级 "+strings.TrimSpace(rank.Grade))
	}
	if strings.TrimSpace(rank.Major) != "" {
		parts = append(parts, "专业 "+strings.TrimSpace(rank.Major))
	}
	if strings.TrimSpace(rank.Class) != "" {
		parts = append(parts, "班级 "+strings.TrimSpace(rank.Class))
	}
	return strings.Join(parts, "  ")
}

func renderTenSkillsWarning(w model.TenSkillsWarning) string {
	hasMissing := len(w.MissingScores) > 0 || len(w.MissingRequired) > 0
	if !hasMissing && strings.TrimSpace(w.SummaryText) == "" {
		return ""
	}
	var b strings.Builder
	var meta []string
	if strings.TrimSpace(w.AsOfDate) != "" {
		meta = append(meta, "截至 "+strings.TrimSpace(w.AsOfDate))
	}
	if strings.TrimSpace(w.Stage) != "" {
		meta = append(meta, strings.TrimSpace(w.Stage))
	}
	if w.ClassCompletedCount > 0 || strings.TrimSpace(w.ClassCompletedPercent) != "" {
		classInfo := fmt.Sprintf("同班已完成 %d 人", w.ClassCompletedCount)
		if strings.TrimSpace(w.ClassCompletedPercent) != "" {
			classInfo += "（" + strings.TrimSpace(w.ClassCompletedPercent) + "）"
		}
		meta = append(meta, classInfo)
	}
	if len(meta) > 0 {
		b.WriteString("预警提醒（" + strings.Join(meta, " · ") + "）：\n")
	} else {
		b.WriteString("预警提醒：\n")
	}
	if len(w.MissingScores) > 0 {
		b.WriteString("  缺分模块：" + strings.Join(w.MissingScores, "、") + "\n")
	}
	if len(w.MissingRequired) > 0 {
		b.WriteString("  未修必修：" + strings.Join(w.MissingRequired, "、") + "\n")
	}
	if !hasMissing && strings.TrimSpace(w.SummaryText) != "" {
		b.WriteString("  " + strings.TrimSpace(w.SummaryText) + "\n")
	}
	return b.String()
}

func tenSkillsKindLabel(kind string) string {
	switch kind {
	case "regular":
		return "常规加扣分"
	case "required":
		return "必修项目"
	default:
		return "全部"
	}
}

func tenSkillsItemKindCol(it model.TenSkillsItem) string {
	if it.Kind == "required" {
		return "必修"
	}
	if strings.TrimSpace(it.Direction) != "" {
		return strings.TrimSpace(it.Direction)
	}
	return "常规"
}

func formatTenSkillsItemDetail(it model.TenSkillsItem) string {
	var parts []string
	for _, s := range []string{it.Activity, it.Level, it.Award, it.Note} {
		s = strings.TrimSpace(s)
		if s != "" {
			parts = append(parts, s)
		}
	}
	if len(parts) == 0 {
		return "-"
	}
	return strings.Join(parts, " / ")
}
