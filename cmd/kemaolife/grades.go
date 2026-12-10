package main

import (
	"context"
	"fmt"
	"strconv"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// cmdGrades 实现 `grades [--term <YYYY-YYYY-N>] [--failed]` 与 `grades sync`（docs/contract.md §2）。
//
// 查询类命令走 RefreshFirst：每次先联网刷新成绩快照（复用共享教务会话），
// 刷新失败且有旧快照时回落旧快照并标 stale:true + syncedAt；grades sync 只刷新不回落。
func cmdGrades(ctx context.Context, opts options, rt *session, args []string) error {
	if len(args) > 0 && args[0] == "sync" {
		if len(args) > 1 {
			return model.NewError(model.CodeInvalidArgument,
				"grades sync 不接受额外参数 "+quote(args[1]))
		}
		return gradesSync(ctx, opts, rt)
	}

	filter, err := parseGradesFilter(args)
	if err != nil {
		return err
	}
	return gradesList(ctx, opts, rt, filter)
}

func parseGradesFilter(args []string) (app.GradesFilter, error) {
	var filter app.GradesFilter
	for i := 0; i < len(args); i++ {
		name, value, hasValue := splitFlag(args[i])
		switch name {
		case "--term":
			if !hasValue {
				if i+1 >= len(args) {
					return filter, model.NewError(model.CodeInvalidArgument,
						"--term 缺少取值，示例：--term 2025-2026-1")
				}
				i++
				value = args[i]
			}
			term, err := parseTerm(value)
			if err != nil {
				return filter, err
			}
			filter.Term = term
		case "--failed":
			if hasValue {
				b, err := strconv.ParseBool(value)
				if err != nil {
					return filter, model.NewError(model.CodeInvalidArgument,
						"--failed 取值无效 "+quote(value))
				}
				filter.OnlyFailed = b
				continue
			}
			filter.OnlyFailed = true
		default:
			return filter, model.NewError(model.CodeInvalidArgument,
				"未知参数 "+quote(args[i])+"，可用：kemaolife grades [--term <YYYY-YYYY-N>] [--failed] 或 kemaolife grades sync")
		}
	}
	return filter, nil
}

func parseTerm(raw string) (string, error) {
	s := strings.TrimSpace(raw)
	if s == "" {
		return "", model.NewError(model.CodeInvalidArgument,
			"--term 取值不能为空，示例：--term 2025-2026-1")
	}
	parts := strings.Split(s, "-")
	if len(parts) != 3 || !isDigits(parts[0], 4) || !isDigits(parts[1], 4) || len(parts[2]) == 0 || !isDigits(parts[2], len(parts[2])) {
		return "", model.NewError(model.CodeInvalidArgument,
			fmt.Sprintf("--term 格式应为 YYYY-YYYY-N: %q（示例：2025-2026-1）", raw))
	}
	n, err := strconv.Atoi(parts[2])
	if err != nil || n < 1 {
		return "", model.NewError(model.CodeInvalidArgument,
			fmt.Sprintf("--term 格式应为 YYYY-YYYY-N: %q（示例：2025-2026-1）", raw))
	}
	return s, nil
}

func isDigits(s string, n int) bool {
	if len(s) != n {
		return false
	}
	for i := 0; i < len(s); i++ {
		if s[i] < '0' || s[i] > '9' {
			return false
		}
	}
	return true
}

func gradesSync(ctx context.Context, opts options, rt *session) error {
	cfg, err := app.LoadConfig(rt.deps)
	if err != nil {
		return err
	}
	result, err := app.SyncGrades(ctx, rt.deps, cfg)
	if err != nil {
		return err
	}
	return envelope(opts, model.Envelope{
		OK:       true,
		Data:     result,
		TS:       formatNow(rt),
		SyncedAt: result.SyncedAt,
	}, func() {
		writeStdout(renderGradesSync(result))
	})
}

func gradesList(ctx context.Context, opts options, rt *session, filter app.GradesFilter) error {
	cfg, err := app.LoadConfig(rt.deps)
	if err != nil {
		return err
	}
	result, err := app.GetGrades(ctx, rt.deps, cfg, filter, app.RefreshFirst)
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
		writeStdout(renderGrades(result.Report, result.Stale, syncedAt))
	})
}

func renderGradesSync(r app.GradeSyncResult) string {
	var b strings.Builder
	b.WriteString("同步完成：" + r.SyncedAt + "\n")
	b.WriteString(fmt.Sprintf("成绩记录 %d 条，官方汇总 %d 门，总学分 %s，平均学分绩点 %.2f\n",
		r.ItemCount, r.CourseCount, formatFloatTrim(r.TotalCredits), r.GPA))
	return b.String()
}

func renderGrades(r model.GradeReport, stale bool, syncedAt string) string {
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
	b.WriteString(fmt.Sprintf(
		"教务官方全学期汇总：平均学分绩点 %.2f  平均成绩 %.2f  平均学分绩 %.2f  所修总学分 %s  所修门数 %d\n",
		s.GPA, s.AvgScore, s.WeightedAvg, formatFloatTrim(s.TotalCredits), s.CourseCount,
	))
	b.WriteString("统计时间：" + orDefault(s.StatsAt, "（未返回）") + "\n")
	if strings.TrimSpace(s.GPANote) != "" {
		b.WriteString("说明：" + strings.TrimSpace(s.GPANote) + "\n")
	}

	if r.Term != "" || r.OnlyFailed {
		var filters []string
		if r.Term != "" {
			filters = append(filters, "学期 "+r.Term)
		}
		if r.OnlyFailed {
			filters = append(filters, "仅不及格/未通过")
		}
		b.WriteString(fmt.Sprintf("筛选结果小计（%s）：%d 门  学分合计 %s\n",
			strings.Join(filters, "，"), r.TermCourseCount, formatFloatTrim(r.TermCredits)))
	}

	if len(r.Items) == 0 {
		b.WriteString("暂无符合条件的成绩记录\n")
		return b.String()
	}

	b.WriteString("\n")
	rows := make([][]string, 0, len(r.Items))
	for _, it := range r.Items {
		scoreCol := formatGradeScore(it)
		gpaCol := fmt.Sprintf("%.2f", it.GPA)
		if it.EvalRequired {
			scoreCol = "请评教"
			gpaCol = "-"
		}
		rows = append(rows, []string{
			orDefault(it.Term, "-"),
			orDefault(it.CourseName, "-"),
			scoreCol,
			formatFloatTrim(it.Credit),
			gpaCol,
			orDefault(it.CourseAttr, "-"),
			orDefault(it.ExamNature, "-"),
		})
	}
	b.WriteString(renderTable([]string{"学期", "课程名称", "成绩", "学分", "绩点", "属性", "考试性质"}, rows))
	return b.String()
}

func formatGradeScore(it model.GradeItem) string {
	if it.EvalRequired {
		return "请评教"
	}
	if strings.TrimSpace(it.ScoreText) != "" {
		return it.ScoreText
	}
	if it.Score != nil {
		return formatFloatTrim(*it.Score)
	}
	return "-"
}

func formatFloatTrim(v float64) string {
	if v == 0 {
		return "0"
	}
	return strconv.FormatFloat(v, 'f', -1, 64)
}
