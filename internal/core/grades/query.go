package grades

import (
	"math"
	"sort"
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// Query 是纯函数：从本地成绩快照按学期与及格状态筛选并显式稳定排序。
//
// 排序规则：学期降序 → 课程编号升序 → 课程名升序 → 考试性质升序。
// Summary 始终保留教务官方全学期汇总；Terms 返回快照内全部去重学期（降序）。
// TermSummaries 按学期降序给出筛选后每个学期的门数与学分小计（列表分组头的唯一来源）。
//
// onlyFailed / onlyPassed 互斥（同时为 true 时两条件交集为空）；两者都跳过未评教条目
// （EvalRequired=true 的成绩与绩点已被屏蔽，既不算及格也不算不及格）。
// 互斥校验由调用方（app.GetGrades）负责并返回 2001，这里只做筛选。
func Query(snap *Snapshot, term string, onlyFailed, onlyPassed bool) model.GradeReport {
	term = strings.TrimSpace(term)
	report := model.GradeReport{
		Terms:         []string{},
		Term:          term,
		OnlyFailed:    onlyFailed,
		OnlyPassed:    onlyPassed,
		TermSummaries: []model.GradeTermSummary{},
		Items:         []model.GradeItem{},
	}
	if snap == nil {
		return report
	}
	if !snap.SyncedAt.IsZero() {
		report.SyncedAt = snap.SyncedAt.In(time.Local).Format(time.RFC3339)
	}
	report.Summary = snap.Summary

	termSet := make(map[string]struct{})
	items := make([]model.GradeItem, 0, len(snap.Items))
	var creditSum float64

	for _, it := range snap.Items {
		if it.Term != "" {
			termSet[it.Term] = struct{}{}
		}
		if term != "" && it.Term != term {
			continue
		}
		if onlyFailed && (it.Passed || it.EvalRequired) {
			continue
		}
		if onlyPassed && (!it.Passed || it.EvalRequired) {
			continue
		}
		cloned := it
		if it.Score != nil {
			v := *it.Score
			cloned.Score = &v
		}
		items = append(items, cloned)
		creditSum += cloned.Credit
	}

	terms := make([]string, 0, len(termSet))
	for t := range termSet {
		terms = append(terms, t)
	}
	sort.Slice(terms, func(i, j int) bool {
		return terms[i] > terms[j]
	})

	sort.SliceStable(items, func(i, j int) bool {
		a, b := items[i], items[j]
		if a.Term != b.Term {
			return a.Term > b.Term
		}
		if a.CourseCode != b.CourseCode {
			return a.CourseCode < b.CourseCode
		}
		if a.CourseName != b.CourseName {
			return a.CourseName < b.CourseName
		}
		return a.ExamNature < b.ExamNature
	})

	report.Terms = terms
	report.Items = items
	report.TermCourseCount = len(items)
	report.TermCredits = math.Round(creditSum*100) / 100
	report.TermSummaries = summarizeByTerm(items)
	return report
}

// summarizeByTerm 沿用 items 已排好的顺序合并相邻同学期块（学期降序），
// 因此不依赖 map 迭代顺序，也不会把不相邻的同学期块再合并一次。
func summarizeByTerm(items []model.GradeItem) []model.GradeTermSummary {
	summaries := make([]model.GradeTermSummary, 0, len(items))
	for _, it := range items {
		last := len(summaries) - 1
		if last >= 0 && summaries[last].Term == it.Term {
			summaries[last].CourseCount++
			summaries[last].Credits += it.Credit
			continue
		}
		summaries = append(summaries, model.GradeTermSummary{
			Term:        it.Term,
			CourseCount: 1,
			Credits:     it.Credit,
		})
	}
	for i := range summaries {
		summaries[i].Credits = math.Round(summaries[i].Credits*100) / 100
	}
	return summaries
}
