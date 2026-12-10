package grades

import (
	"math"
	"sort"
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// Query 是纯函数：从本地成绩快照按学期与仅看不及格条件筛选并显式稳定排序。
//
// 排序规则：学期降序 → 课程编号升序 → 课程名升序 → 考试性质升序。
// Summary 始终保留教务官方全学期汇总；Terms 返回快照内全部去重学期（降序）。
func Query(snap *Snapshot, term string, onlyFailed bool) model.GradeReport {
	term = strings.TrimSpace(term)
	report := model.GradeReport{
		Terms:      []string{},
		Term:       term,
		OnlyFailed: onlyFailed,
		Items:      []model.GradeItem{},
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
	return report
}
