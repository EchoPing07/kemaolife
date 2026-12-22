package main

import (
	"context"
	"fmt"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// cmdElectricity 实现 `electricity [--month YYYY-MM]` 与 `electricity today`（docs/contract.md §2）。
//
// 按 electricityProvider 分流：
//   - wanxiao（默认，1–6 栋 / 11 栋）：2 个主请求 + 1 个首页采集时刻/今日用量请求；主请求任一失败整体报错。
//     人类可读输出必须标注「数据截至」：电表约 1 天延迟，不能当实时值。
//   - qydkcz（7–10 栋）：仅返回剩余电量与本次查询时间（Usage 为 nil），不输出「今日已用 / 近 7 日均量 /
//     预计可用」与每日用量表；传 --month 或调用 today 均透传 1001（退出码 1）。
func cmdElectricity(ctx context.Context, opts options, rt *session, args []string) error {
	if len(args) > 0 && args[0] == "today" {
		return cmdElectricityToday(ctx, opts, rt, args[1:])
	}

	yearMonth := ""
	for i := 0; i < len(args); i++ {
		name, value, hasValue := splitFlag(args[i])
		switch name {
		case "--month":
			if hasValue {
				yearMonth = value
				continue
			}
			if i+1 >= len(args) {
				return model.NewError(model.CodeInvalidArgument, "--month 缺少取值，示例：--month 2026-11")
			}
			i++
			yearMonth = args[i]
		default:
			return model.NewError(model.CodeInvalidArgument,
				"未知参数 "+quote(name)+"，electricity 只接受 today 或 --month")
		}
	}

	cfg, err := app.LoadConfig(rt.deps)
	if err != nil {
		return err
	}
	report, err := app.CheckElectricity(ctx, rt.deps, cfg, yearMonth)
	if err != nil {
		return err
	}

	return envelope(opts, model.Envelope{
		OK:   true,
		Data: report,
		TS:   formatNow(rt),
	}, func() {
		writeStdout(renderElectricity(report))
	})
}

func cmdElectricityToday(ctx context.Context, opts options, rt *session, args []string) error {
	if len(args) > 0 {
		return model.NewError(model.CodeInvalidArgument,
			"electricity today 不接受额外参数："+quote(args[0]))
	}
	cfg, err := app.LoadConfig(rt.deps)
	if err != nil {
		return err
	}
	today, err := app.CheckElectricityToday(ctx, rt.deps, cfg)
	if err != nil {
		return err
	}
	return envelope(opts, model.Envelope{
		OK:   true,
		Data: today,
		TS:   formatNow(rt),
	}, func() {
		writeStdout(renderElectricityToday(today))
	})
}

func renderElectricityToday(t model.ElectricityToday) string {
	return renderTable([]string{"项", "值"}, [][]string{
		{"今日已用", fmt.Sprintf("%.2f %s（未结束）", t.TodayUse, orDefault(t.Unit, "度"))},
		{"数据截至", orDefault(t.CollectedAt, "（未返回）")},
	})
}

func renderElectricity(r model.ElectricityReport) string {
	var b strings.Builder
	s := r.Status
	unit := orDefault(s.Unit, "度")

	if s.Provider == model.ElectricityProviderQydkcz || r.Usage == nil {
		summary := [][]string{
			{"剩余电量", fmt.Sprintf("%.2f %s", s.Balance, unit)},
			{"宿舍", orDefault(s.RoomName, "（未返回）")},
		}
		if strings.TrimSpace(s.MeterStatus) != "" {
			summary = append(summary, []string{"电表状态", s.MeterStatus})
		}
		summary = append(summary, []string{"查询时间", orDefault(s.CollectedAt, "（未返回）")})
		return renderTable([]string{"项", "值"}, summary)
	}

	summary := [][]string{
		{"剩余电量", fmt.Sprintf("%.2f %s", s.Balance, unit)},
		{"宿舍", orDefault(s.RoomName, "（未返回）")},
		{"电表状态", orDefault(s.MeterStatus, "（未返回）")},
		{"数据截至", orDefault(s.CollectedAt, "（未返回）")},
	}
	if s.TodayUse != nil {
		summary = append(summary, []string{"今日已用", fmt.Sprintf("%.2f %s（未结束）", *s.TodayUse, unit)})
	}
	summary = append(summary,
		[]string{"近 7 日均量", formatFloatPtr(s.DailyAvg, "度/天")},
		[]string{"预计可用", formatIntPtr(s.EstimatedDays, "天")},
	)
	b.WriteString(renderTable([]string{"项", "值"}, summary))

	u := r.Usage
	b.WriteString(fmt.Sprintf("\n%s 每日用量（数据截至 %s，当月累计 %.2f 度）\n",
		u.YearMonth, orDefault(u.DataUntil, "未知"), u.MonthUse))
	if len(u.Days) == 0 {
		b.WriteString("暂无每日用量数据\n")
		return b.String()
	}
	rows := make([][]string, 0, len(u.Days))
	for _, d := range u.Days {
		rows = append(rows, []string{d.Date, fmt.Sprintf("%.2f", d.Use)})
	}
	b.WriteString(renderTable([]string{"日期", "用量（度）"}, rows))
	return b.String()
}

func orDefault(v, fallback string) string {
	if strings.TrimSpace(v) == "" {
		return fallback
	}
	return v
}

func formatFloatPtr(v *float64, unit string) string {
	if v == nil {
		return "无法估算"
	}
	return fmt.Sprintf("%.2f %s", *v, unit)
}

func formatIntPtr(v *int, unit string) string {
	if v == nil {
		return "无法估算"
	}
	return fmt.Sprintf("%d %s", *v, unit)
}
