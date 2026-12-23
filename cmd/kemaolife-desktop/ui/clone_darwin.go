//go:build darwin

package ui

import "github.com/EchoPing07/kemaolife/internal/core/model"

func cloneMainState(s MainWindowState) MainWindowState {
	out := s
	out.Today.Entries = append([]model.Entry(nil), s.Today.Entries...)
	out.Days = make([]model.DaySchedule, len(s.Days))
	for i, day := range s.Days {
		out.Days[i] = day
		out.Days[i].Entries = append([]model.Entry(nil), day.Entries...)
	}
	if s.GradesReport.Terms != nil {
		out.GradesReport.Terms = append([]string(nil), s.GradesReport.Terms...)
	}
	if s.GradesReport.Items != nil {
		out.GradesReport.Items = make([]model.GradeItem, len(s.GradesReport.Items))
		for i, item := range s.GradesReport.Items {
			out.GradesReport.Items[i] = item
			if item.Score != nil {
				v := *item.Score
				out.GradesReport.Items[i].Score = &v
			}
		}
	}
	if s.GradesReport.TermSummaries != nil {
		out.GradesReport.TermSummaries = append([]model.GradeTermSummary(nil), s.GradesReport.TermSummaries...)
	}
	if s.ClassroomMeta.Campuses != nil {
		out.ClassroomMeta.Campuses = append([]model.ClassroomOption(nil), s.ClassroomMeta.Campuses...)
	}
	if s.ClassroomMeta.Slots != nil {
		out.ClassroomMeta.Slots = append([]model.ClassroomOption(nil), s.ClassroomMeta.Slots...)
	}
	if s.ClassroomBuildings != nil {
		out.ClassroomBuildings = append([]model.ClassroomOption(nil), s.ClassroomBuildings...)
	}
	if s.ClassroomReport.Slots != nil {
		out.ClassroomReport.Slots = append([]model.ClassroomSlot(nil), s.ClassroomReport.Slots...)
	}
	if s.ClassroomReport.Items != nil {
		out.ClassroomReport.Items = append([]model.ClassroomItem(nil), s.ClassroomReport.Items...)
	}
	if s.TenSkillsReport.Summary.Modules != nil {
		out.TenSkillsReport.Summary.Modules = append([]model.TenSkillsModule(nil), s.TenSkillsReport.Summary.Modules...)
	}
	if s.TenSkillsReport.Warning.MissingScores != nil {
		out.TenSkillsReport.Warning.MissingScores = append([]string(nil), s.TenSkillsReport.Warning.MissingScores...)
	}
	if s.TenSkillsReport.Warning.MissingRequired != nil {
		out.TenSkillsReport.Warning.MissingRequired = append([]string(nil), s.TenSkillsReport.Warning.MissingRequired...)
	}
	if s.TenSkillsReport.Items != nil {
		out.TenSkillsReport.Items = append([]model.TenSkillsItem(nil), s.TenSkillsReport.Items...)
	}
	if s.LibraryBranches != nil {
		out.LibraryBranches = append([]model.LibraryBranchOption(nil), s.LibraryBranches...)
	}
	if s.LibraryHotKeywords != nil {
		out.LibraryHotKeywords = append([]model.LibraryHotKeyword(nil), s.LibraryHotKeywords...)
	}
	if s.LibrarySearchResult.Items != nil {
		out.LibrarySearchResult.Items = append([]model.LibraryBookSummary(nil), s.LibrarySearchResult.Items...)
	}
	if s.LibraryDetail.Holdings != nil {
		out.LibraryDetail.Holdings = append([]model.LibraryHolding(nil), s.LibraryDetail.Holdings...)
	}
	if s.LibraryLoansReport.Loans != nil {
		out.LibraryLoansReport.Loans = make([]model.LibraryLoan, len(s.LibraryLoansReport.Loans))
		for i, l := range s.LibraryLoansReport.Loans {
			out.LibraryLoansReport.Loans[i] = l
			if l.DaysRemaining != nil {
				v := *l.DaysRemaining
				out.LibraryLoansReport.Loans[i].DaysRemaining = &v
			}
		}
	}
	if s.LibraryLoansReport.History != nil {
		out.LibraryLoansReport.History = append([]model.LibraryBorrowHistoryItem(nil), s.LibraryLoansReport.History...)
	}
	if s.LibraryShelvesReport.Shelves != nil {
		out.LibraryShelvesReport.Shelves = make([]model.LibraryShelf, len(s.LibraryShelvesReport.Shelves))
		for i, sh := range s.LibraryShelvesReport.Shelves {
			out.LibraryShelvesReport.Shelves[i] = sh
			if sh.Items != nil {
				out.LibraryShelvesReport.Shelves[i].Items = append([]model.LibraryShelfItem(nil), sh.Items...)
			}
		}
	}
	if s.Report.Usage != nil {
		u := *s.Report.Usage
		u.Days = append([]model.DayUsage(nil), s.Report.Usage.Days...)
		out.Report.Usage = &u
	}
	if s.Report.Status.TodayUse != nil {
		v := *s.Report.Status.TodayUse
		out.Report.Status.TodayUse = &v
	}
	if s.Report.Status.DailyAvg != nil {
		v := *s.Report.Status.DailyAvg
		out.Report.Status.DailyAvg = &v
	}
	if s.Report.Status.EstimatedDays != nil {
		v := *s.Report.Status.EstimatedDays
		out.Report.Status.EstimatedDays = &v
	}
	return out
}
