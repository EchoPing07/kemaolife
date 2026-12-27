//go:build windows || darwin || linux

package ui

import (
	"strconv"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core/model"
	myui "github.com/egoist/mygo/ui"
)

func (w *mainWindow) paintLibraryLoansTab(c *myui.Context) {
	myui.Column(c).Grow(1).Height(0).FillWidth().Padding(0, 24, 18, 24).Gap(10).Children(func() {
		if !w.state.LibraryConfigured && !w.state.HasLibraryLoans {
			w.paintLibraryNotConfiguredCard(c, "当前在借、在线续借与借阅历史")
			return
		}

		if !w.state.HasLibraryLoans {
			uiCard(c).Grow(1).FillWidth().Children(func() {
				myui.Column(c).Fill().Center().Padding(24).Children(func() {
					if !w.state.LibrarySyncLoading {
						uiEmptyState(
							c,
							mainIcons.bookOpen,
							"尚未同步图书馆借阅记录",
							"点击右上角「刷新」同步当前在借与借阅历史",
							nil,
						)
					}
				})
			})
			return
		}

		report := w.state.LibraryLoansReport
		// 子切换（实色 pill uiTabs）+ 汇总徽章 + 弹性历史筛选框。
		myui.Row(c).Shrink(0).FillWidth().Wrap().AlignItems(myui.Center).Gap(10).Children(func() {
			if uiTabs(c, "library-loans-sub", &w.libraryLoansSubIdx, "当前在借", "借阅历史").
				Label("借阅视图切换").Changed() {
				w.libraryLoansScroll.Y = 0
			}
			uiBadge(c, "在借 "+strconv.Itoa(report.LoanCount)+" 册", ToneOutline)
			uiBadge(c, "历史 "+strconv.Itoa(report.HistoryCount)+" 条", ToneDefault)

			if w.libraryLoansSubIdx == libraryLoansHistory {
				searchRow, filterInput := uiSearchInput(c, "library-history-filter", &w.libraryHistoryKeyword,
					"本地筛选题名、责任者、条码号或馆藏地")
				searchRow.Grow(1).MinWidth(160)
				filterInput.Label("筛选借阅历史")
			}
		})

		if w.libraryLoansSubIdx == libraryLoansCurrent {
			if len(report.Loans) == 0 {
				uiCard(c).Grow(1).FillWidth().Children(func() {
					myui.Column(c).Fill().Center().Padding(24).Children(func() {
						uiEmptyState(c, mainIcons.check, "当前没有在借图书", "借阅记录已同步，目前无待还图书", nil)
					})
				})
				return
			}
			w.paintLibraryCurrentLoansTable(c, report.Loans)
			return
		}

		// 借阅历史（本地关键词过滤，0 请求）。
		filtered := filterLibraryHistory(report.History, w.libraryHistoryKeyword)
		if len(report.History) == 0 {
			uiCard(c).Grow(1).FillWidth().Children(func() {
				myui.Column(c).Fill().Center().Padding(24).Children(func() {
					uiEmptyState(c, mainIcons.clock, "暂无借阅历史记录", "归还后的图书会展示在这里", nil)
				})
			})
			return
		}
		if len(filtered) == 0 {
			uiCard(c).Grow(1).FillWidth().Children(func() {
				myui.Column(c).Fill().Center().Padding(24).Children(func() {
					uiEmptyState(
						c,
						mainIcons.search,
						"没有匹配的借阅历史",
						"共 "+strconv.Itoa(len(report.History))+" 条历史记录，清空筛选词即可查看全部",
						func() {
							if uiButton(c, "lib-history-clear-kw", "清空筛选词", ButtonOpts{
								Variant: BtnOutline,
								Size:    SizeSm,
							}).Clicked() {
								w.libraryHistoryKeyword = ""
							}
						},
					)
				})
			})
			return
		}

		w.paintLibraryHistoryTable(c, filtered)
	})
}

func (w *mainWindow) paintLibraryCurrentLoansTable(c *myui.Context, loans []model.LibraryLoan) {
	tk := tokens(c)
	myui.Scroll(c.Key("library-current-loans-scroll")).Grow(1).Height(0).FillWidth().
		TrackScroll(&w.libraryLoansScroll).Children(func() {
		uiDataTable(c, DataTableSpec{
			Key: "library-loans-table",
			Columns: []DataTableColumn{
				{Title: "书名", Flex: 1, MinWidth: 220},
				{Title: "借出", Width: 96},
				{Title: "应还", Width: 96},
				{Title: "状态", Width: 112},
				{Title: "操作", Width: 96, Align: myui.End},
			},
			RowCount:  len(loans),
			RowHeight: 56,
			MinTableW: 620,
			RenderCell: func(row, col int) {
				loan := loans[row]
				title := mainTextOr(loan.Title, "未命名图书")
				switch col {
				case 0:
					myui.Column(c).FillWidth().MinWidth(0).Gap(3).Children(func() {
						if strings.TrimSpace(loan.BookRefcode) != "" {
							titleBtn := myui.ButtonBase(c.Key("loan-title-"+strconv.Itoa(row)+"-"+loan.Barcode)).
								Radius(radiusXs).Padding(0, 2).AlignItems(myui.Center).Justify(myui.Start).
								MinWidth(0).Label(title)
							if titleBtn.Hovered() {
								titleBtn.Background(tk.Accent)
							}
							titleBtn.Children(func() {
								myui.Text(c, title).FontSize(13).FontWeight(600).TextColor(tk.Foreground).
									MinWidth(0).SingleLine().Ellipsis("…").Tooltip(title)
							})
							if titleBtn.Clicked() {
								w.openLibraryDetail(loan.BookRefcode, title, "")
							}
						} else {
							myui.Text(c, title).FontSize(13).FontWeight(600).TextColor(tk.Foreground).
								MinWidth(0).SingleLine().Ellipsis("…").Tooltip(title)
						}
						meta := make([]string, 0, 3)
						if strings.TrimSpace(loan.Author) != "" {
							meta = append(meta, loan.Author)
						}
						if strings.TrimSpace(loan.Barcode) != "" {
							meta = append(meta, "条码 "+loan.Barcode)
						}
						meta = append(meta, "已续借 "+strconv.Itoa(loan.RenewCount)+" 次")
						metaLine := strings.Join(meta, " · ")
						myui.Text(c, metaLine).FontSize(11).TextColor(tk.MutedForeground).
							FontFeatures("tnum").MinWidth(0).SingleLine().Ellipsis("…").Tooltip(metaLine)
					})
				case 1:
					uiTableCellText(c, mainTextOr(loan.BorrowDate, "—"), true, true)
				case 2:
					uiTableCellText(c, mainTextOr(loan.DueDate, "—"), false, true)
				case 3:
					label, tone := libraryLoanStatusBadge(loan)
					if label != "" {
						uiBadge(c, label, tone, true)
					} else {
						uiTableCellText(c, "—", true, false)
					}
				case 4:
					renewLabel := "续借"
					variant := BtnOutline
					if !loan.Renewable {
						renewLabel = "不可续借"
						variant = BtnSecondary
					}
					if uiButton(c, "loan-renew-"+strconv.Itoa(row)+"-"+loan.Barcode, renewLabel, ButtonOpts{
						Variant:  variant,
						Size:     SizeSm,
						Disabled: !loan.Renewable || w.state.LibraryActionLoading || w.state.LibrarySyncLoading,
					}).Clicked() {
						ref := loan.RenewRefcode
						w.openLibraryConfirm(
							"确认续借图书",
							"确定要续借《"+title+"》吗？续借成功后将自动更新应还日期。",
							"确认续借",
							func() {
								if w.handler.OnLibraryRenew != nil {
									w.handler.OnLibraryRenew(ref)
								}
							},
						)
					}
				}
			},
		})
	})
}

func (w *mainWindow) paintLibraryHistoryTable(c *myui.Context, items []model.LibraryBorrowHistoryItem) {
	tk := tokens(c)
	myui.Scroll(c.Key("library-history-scroll")).Grow(1).Height(0).FillWidth().
		TrackScroll(&w.libraryLoansScroll).Children(func() {
		uiDataTable(c, DataTableSpec{
			Key: "library-history-table",
			Columns: []DataTableColumn{
				{Title: "书名", Flex: 1, MinWidth: 220},
				{Title: "馆藏地", Width: 140},
				{Title: "借阅", Width: 96},
				{Title: "归还", Width: 96},
			},
			RowCount:  len(items),
			RowHeight: 54,
			MinTableW: 552,
			OnRowClick: func(row int) {
				item := items[row]
				if strings.TrimSpace(item.BookRefcode) != "" {
					w.openLibraryDetail(item.BookRefcode, mainTextOr(item.Title, "未命名图书"), "")
				}
			},
			RenderCell: func(row, col int) {
				item := items[row]
				title := mainTextOr(item.Title, "未命名图书")
				switch col {
				case 0:
					myui.Column(c).FillWidth().MinWidth(0).Gap(3).Children(func() {
						myui.Text(c, title).FontSize(13).FontWeight(600).TextColor(tk.Foreground).
							MinWidth(0).SingleLine().Ellipsis("…").Tooltip(title)
						meta := make([]string, 0, 2)
						if strings.TrimSpace(item.Author) != "" {
							meta = append(meta, item.Author)
						}
						if strings.TrimSpace(item.Barcode) != "" {
							meta = append(meta, "条码 "+item.Barcode)
						}
						if len(meta) > 0 {
							metaLine := strings.Join(meta, " · ")
							myui.Text(c, metaLine).FontSize(11).TextColor(tk.MutedForeground).
								FontFeatures("tnum").MinWidth(0).SingleLine().Ellipsis("…").Tooltip(metaLine)
						}
					})
				case 1:
					uiTableCellText(c, mainTextOr(item.BranchName, "—"), true, false)
				case 2:
					uiTableCellText(c, mainTextOr(item.BorrowDate, "—"), true, true)
				case 3:
					uiTableCellText(c, mainTextOr(item.ReturnDate, "—"), true, true)
				}
			},
		})
	})
}

func libraryLoanStatusBadge(loan model.LibraryLoan) (string, SemanticTone) {
	switch {
	case loan.Overdue:
		if loan.DaysRemaining != nil && *loan.DaysRemaining < 0 {
			return "已逾期 " + strconv.Itoa(-*loan.DaysRemaining) + " 天", ToneDestructive
		}
		return "已逾期", ToneDestructive
	case loan.DaysRemaining != nil && *loan.DaysRemaining == 0:
		return "今日到期", ToneWarning
	case loan.DaysRemaining != nil && *loan.DaysRemaining <= 5:
		return "剩余 " + strconv.Itoa(*loan.DaysRemaining) + " 天", ToneWarning
	case loan.DaysRemaining != nil:
		return "剩余 " + strconv.Itoa(*loan.DaysRemaining) + " 天", ToneSuccess
	default:
		return "", ToneDefault
	}
}

func filterLibraryHistory(items []model.LibraryBorrowHistoryItem, keyword string) []model.LibraryBorrowHistoryItem {
	kw := strings.ToLower(strings.TrimSpace(keyword))
	if kw == "" {
		return items
	}
	out := make([]model.LibraryBorrowHistoryItem, 0, len(items))
	for _, item := range items {
		if strings.Contains(strings.ToLower(item.Title), kw) ||
			strings.Contains(strings.ToLower(item.Author), kw) ||
			strings.Contains(strings.ToLower(item.Barcode), kw) ||
			strings.Contains(strings.ToLower(item.BranchName), kw) {
			out = append(out, item)
		}
	}
	return out
}
