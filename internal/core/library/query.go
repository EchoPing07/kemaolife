package library

import (
	"sort"
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// QueryLoans 是纯函数：从本地快照查询当前在借与借阅历史，基于注入时钟 now（本地时区，非 UTC）
// 计算每条在借记录的 DaysRemaining 与 Overdue，支持可选关键字筛选并做显式稳定排序。
func QueryLoans(snap *Snapshot, now time.Time, keyword string) model.LibraryLoansReport {
	report := model.LibraryLoansReport{
		Loans:   []model.LibraryLoan{},
		History: []model.LibraryBorrowHistoryItem{},
	}
	if snap == nil {
		return report
	}
	if !snap.SyncedAt.IsZero() {
		report.SyncedAt = snap.SyncedAt.In(time.Local).Format(time.RFC3339)
	}

	kw := strings.ToLower(strings.TrimSpace(keyword))
	hasNow := !now.IsZero()
	var today model.Date
	if hasNow {
		today = model.NewDate(now)
	}

	loans := make([]model.LibraryLoan, 0, len(snap.Loans))
	for _, loan := range snap.Loans {
		if kw != "" && !matchesLoanKeyword(loan, kw) {
			continue
		}
		item := loan
		item.Renewable = strings.TrimSpace(item.RenewRefcode) != ""
		item.DaysRemaining = nil
		item.Overdue = false
		if hasNow {
			if due, err := model.ParseDate(strings.TrimSpace(item.DueDate)); err == nil {
				days := due.DaysSince(today)
				item.DaysRemaining = &days
				item.Overdue = days < 0
			}
		}
		loans = append(loans, item)
	}

	sort.SliceStable(loans, func(i, j int) bool {
		a, b := loans[i], loans[j]
		if a.DueDate != b.DueDate {
			if a.DueDate == "" {
				return false
			}
			if b.DueDate == "" {
				return true
			}
			return a.DueDate < b.DueDate
		}
		if a.BorrowDate != b.BorrowDate {
			return a.BorrowDate < b.BorrowDate
		}
		if a.Title != b.Title {
			return a.Title < b.Title
		}
		return a.Barcode < b.Barcode
	})

	history := make([]model.LibraryBorrowHistoryItem, 0, len(snap.History))
	for _, h := range snap.History {
		if kw != "" && !matchesHistoryKeyword(h, kw) {
			continue
		}
		history = append(history, h)
	}

	sort.SliceStable(history, func(i, j int) bool {
		a, b := history[i], history[j]
		if a.BorrowDate != b.BorrowDate {
			return a.BorrowDate > b.BorrowDate
		}
		if a.ReturnDate != b.ReturnDate {
			return a.ReturnDate > b.ReturnDate
		}
		if a.Title != b.Title {
			return a.Title < b.Title
		}
		return a.Barcode < b.Barcode
	})

	report.Loans = loans
	report.History = history
	report.LoanCount = len(loans)
	report.HistoryCount = len(history)
	return report
}

// QueryShelves 是纯函数：从本地快照查询个人书架与架内书目，支持可选关键字筛选并做显式稳定排序。
func QueryShelves(snap *Snapshot, keyword string) model.LibraryShelvesReport {
	report := model.LibraryShelvesReport{
		Shelves: []model.LibraryShelf{},
	}
	if snap == nil {
		return report
	}
	if !snap.SyncedAt.IsZero() {
		report.SyncedAt = snap.SyncedAt.In(time.Local).Format(time.RFC3339)
	}

	kw := strings.ToLower(strings.TrimSpace(keyword))
	shelves := make([]model.LibraryShelf, 0, len(snap.Shelves))
	for _, s := range snap.Shelves {
		shelfMatches := kw == "" ||
			strings.Contains(strings.ToLower(s.Name), kw) ||
			strings.Contains(strings.ToLower(s.Remark), kw)

		items := make([]model.LibraryShelfItem, 0, len(s.Items))
		for _, it := range s.Items {
			if shelfMatches || matchesShelfItemKeyword(it, kw) {
				items = append(items, it)
			}
		}

		if !shelfMatches && len(items) == 0 {
			continue
		}

		sort.SliceStable(items, func(i, j int) bool {
			a, b := items[i], items[j]
			if a.Title != b.Title {
				return a.Title < b.Title
			}
			if a.CallNo != b.CallNo {
				return a.CallNo < b.CallNo
			}
			if a.BookRefcode != b.BookRefcode {
				return a.BookRefcode < b.BookRefcode
			}
			return a.ItemID < b.ItemID
		})

		cp := s
		cp.Items = items
		if kw != "" {
			cp.BookCount = len(items)
		} else if len(items) > 0 || cp.BookCount < 0 {
			cp.BookCount = len(items)
		}
		shelves = append(shelves, cp)
	}

	sort.SliceStable(shelves, func(i, j int) bool {
		a, b := shelves[i], shelves[j]
		if a.CreatedAt != b.CreatedAt {
			return a.CreatedAt > b.CreatedAt
		}
		if a.Name != b.Name {
			return a.Name < b.Name
		}
		return a.ID < b.ID
	})

	report.Shelves = shelves
	report.ShelfCount = len(shelves)
	return report
}

func matchesLoanKeyword(l model.LibraryLoan, kw string) bool {
	return strings.Contains(strings.ToLower(l.Title), kw) ||
		strings.Contains(strings.ToLower(l.Author), kw) ||
		strings.Contains(strings.ToLower(l.Barcode), kw)
}

func matchesHistoryKeyword(h model.LibraryBorrowHistoryItem, kw string) bool {
	return strings.Contains(strings.ToLower(h.Title), kw) ||
		strings.Contains(strings.ToLower(h.Author), kw) ||
		strings.Contains(strings.ToLower(h.Barcode), kw) ||
		strings.Contains(strings.ToLower(h.BranchName), kw)
}

func matchesShelfItemKeyword(it model.LibraryShelfItem, kw string) bool {
	return strings.Contains(strings.ToLower(it.Title), kw) ||
		strings.Contains(strings.ToLower(it.Author), kw) ||
		strings.Contains(strings.ToLower(it.Publisher), kw) ||
		strings.Contains(strings.ToLower(it.CallNo), kw)
}
