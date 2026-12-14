//go:build windows

package ui

import (
	"strconv"
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/library"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	myui "github.com/egoist/mygo/ui"
)

const (
	libraryTabSearch = iota
	libraryTabLoans
	libraryTabShelves
)

const (
	libraryLoansCurrent = iota
	libraryLoansHistory
)

var librarySearchFieldOptions = []fluentOption{
	{ID: "title", Label: "正题名"},
	{ID: "any_title", Label: "题名"},
	{ID: "author", Label: "责任者"},
	{ID: "subject", Label: "主题"},
	{ID: "isbn", Label: "ISBN"},
	{ID: "call_no", Label: "索书号"},
	{ID: "class_no", Label: "分类号"},
	{ID: "barcode", Label: "条码号"},
}

func (w *mainWindow) ensureLibraryDefaults() {
	if strings.TrimSpace(w.librarySearchField) == "" {
		w.librarySearchField = library.DefaultSearchField
	}
}

func (w *mainWindow) onEnterLibraryPage() {
	w.ensureLibraryDefaults()
	if w.handler.OnLibraryEnter != nil {
		w.handler.OnLibraryEnter()
	}
	if w.libraryTabIdx != libraryTabSearch && w.handler.OnLibraryAccountTabEnter != nil {
		w.handler.OnLibraryAccountTabEnter()
	}
}

func (w *mainWindow) closeLibraryDialogs() {
	w.libraryDetailOpen = false
	w.libraryShelfDialogOpen = false
	w.libraryConfirmOpen = false
	w.libraryConfirmAction = nil
}

func (w *mainWindow) syncLibraryViewState() {
	w.ensureLibraryDefaults()
	if w.state.LibraryAccountEpoch != w.libraryAccountEpoch {
		w.libraryAccountEpoch = w.state.LibraryAccountEpoch
		w.libraryHistoryKeyword = ""
		w.librarySelectedShelfID = ""
		w.libraryDetailShelfID = ""
		w.libraryLoansScroll.Y = 0
		w.libraryShelfListScroll.Y = 0
		w.libraryShelfBooksScroll.Y = 0
		w.libraryShelfDialogOpen = false
		w.libraryConfirmOpen = false
		w.libraryConfirmAction = nil
	}

	shelves := w.state.LibraryShelvesReport.Shelves
	if len(shelves) == 0 {
		w.librarySelectedShelfID = ""
		w.libraryDetailShelfID = ""
		return
	}
	if !libraryShelfExists(shelves, w.librarySelectedShelfID) {
		w.librarySelectedShelfID = shelves[0].ID
	}
	if !libraryShelfExists(shelves, w.libraryDetailShelfID) {
		w.libraryDetailShelfID = shelves[0].ID
	}
}

func libraryShelfExists(shelves []model.LibraryShelf, id string) bool {
	if id == "" {
		return false
	}
	for _, s := range shelves {
		if s.ID == id {
			return true
		}
	}
	return false
}

func (w *mainWindow) triggerLibrarySearch(page int) {
	w.ensureLibraryDefaults()
	kw := strings.TrimSpace(w.librarySearchKeyword)
	if kw == "" || w.handler.OnLibrarySearch == nil {
		return
	}
	if page <= 0 {
		page = 1
	}
	w.librarySearchScroll.Y = 0
	w.handler.OnLibrarySearch(LibrarySearchRequest{
		Keyword:       kw,
		Field:         w.librarySearchField,
		AvailableOnly: w.librarySearchAvailOnly,
		BranchID:      strings.TrimSpace(w.librarySearchBranchID),
		Page:          page,
	})
}

func (w *mainWindow) openLibraryDetail(refcode, title, isbn string) {
	code := strings.TrimSpace(refcode)
	if code == "" {
		return
	}
	w.libraryDetailOpen = true
	w.libraryDetailTitle = strings.TrimSpace(title)
	w.libraryDetailISBN = strings.TrimSpace(isbn)
	w.libraryDetailScroll.Y = 0
	if w.handler.OnLibraryDetail != nil {
		w.handler.OnLibraryDetail(code, w.libraryDetailISBN)
	}
}

func (w *mainWindow) openLibraryCreateShelfDialog() {
	w.libraryShelfEditID = ""
	w.libraryShelfNameInput = ""
	w.libraryShelfRemarkInput = ""
	w.libraryShelfFormErr = ""
	w.libraryShelfDialogOpen = true
}

func (w *mainWindow) openLibraryEditShelfDialog(shelf model.LibraryShelf) {
	w.libraryShelfEditID = shelf.ID
	w.libraryShelfNameInput = shelf.Name
	w.libraryShelfRemarkInput = shelf.Remark
	w.libraryShelfFormErr = ""
	w.libraryShelfDialogOpen = true
}

func (w *mainWindow) openLibraryConfirm(title, body, confirmLabel string, fn func()) {
	w.libraryConfirmTitle = title
	w.libraryConfirmBody = body
	w.libraryConfirmBtnLabel = confirmLabel
	w.libraryConfirmAction = fn
	w.libraryConfirmOpen = true
}

func (w *mainWindow) lookupLibraryCover(isbn string) (*myui.Bitmap, bool) {
	if w.handler.LookupLibraryCover == nil || strings.TrimSpace(isbn) == "" {
		return nil, false
	}
	return w.handler.LookupLibraryCover(isbn)
}

func (w *mainWindow) paintLibrary(c *myui.Context) {
	w.syncLibraryViewState()
	t := c.Theme()
	p := mainPalette(c)

	myui.Column(c).Fill().Children(func() {
		// 1. 顶部标题栏 + 三个平级页签（找书 / 借阅 / 书架，不设「我的图书馆」二级包装）。
		myui.Column(c).Shrink(0).FillWidth().Padding(22, 28, 10, 28).Gap(12).Children(func() {
			pageHeader(c, "图书馆", "馆藏书目检索、个人借阅与收藏书架", func() {
				if w.libraryTabIdx != libraryTabSearch {
					syncLabel := "尚未同步"
					if strings.TrimSpace(w.state.LibrarySyncedAt) != "" {
						syncLabel = "同步于 " + w.state.LibrarySyncedAt
					}
					myui.Text(c, syncLabel).FontSize(12).TextColor(t.TextMuted).
						FontFeatures("tnum").SingleLine()

					if fluentPrimaryButton(c, "library-refresh", "").
						Disabled(w.state.LibrarySyncLoading || w.state.LibraryActionLoading).
						Label("刷新").Children(func() {
						myui.Icon(c, mainIcons.refresh).FontSize(14)
						myui.Text(c, "刷新").FontSize(13).FontWeight(500).SingleLine()
					}).Clicked() && w.handler.OnLibraryRefresh != nil {
						w.handler.OnLibraryRefresh()
					}
				}
			})

			myui.Row(c).FillWidth().AlignItems(myui.Center).Gap(12).Children(func() {
				prevTab := w.libraryTabIdx
				if fluentSegmented(c, "library-top-tabs", &w.libraryTabIdx, "找书", "借阅", "书架").
					Label("图书馆功能切换").Changed() {
					if w.libraryTabIdx != prevTab && w.libraryTabIdx != libraryTabSearch &&
						w.handler.OnLibraryAccountTabEnter != nil {
						w.handler.OnLibraryAccountTabEnter()
					}
				}
				myui.Spacer(c)
				if w.libraryTabIdx == libraryTabShelves && w.state.LibraryConfigured {
					if fluentPrimaryButton(c, "library-new-shelf-btn", "").
						Disabled(w.state.LibraryActionLoading).Label("新建书架").Children(func() {
						myui.Icon(c, mainIcons.plus).FontSize(14)
						myui.Text(c, "新建书架").FontSize(13).FontWeight(500).SingleLine()
					}).Clicked() {
						w.openLibraryCreateShelfDialog()
					}
				}
			})

			if w.libraryTabIdx != libraryTabSearch {
				mainLoading(c, w.state.LibrarySyncLoading, "正在同步图书馆借阅与书架数据…")
				mainLoading(c, w.state.LibraryActionLoading, "正在提交操作并同步快照…")
				mainError(c, w.state.LibrarySyncError)
			}
			if !w.libraryDetailOpen {
				w.paintLibraryActionFeedback(c, p)
			}
		})

		// 2. 当前页签内容。
		switch w.libraryTabIdx {
		case libraryTabLoans:
			w.paintLibraryLoansTab(c)
		case libraryTabShelves:
			w.paintLibraryShelvesTab(c)
		default:
			w.paintLibrarySearchTab(c)
		}
	})
}

func (w *mainWindow) paintLibraryActionFeedback(c *myui.Context, p mainColors) {
	t := c.Theme()
	if strings.TrimSpace(w.state.LibraryActionError) != "" {
		myui.Row(c).FillWidth().Padding(8, 12).Gap(10).Radius(6).
			Background(p.dangerSoft).Border(1, p.dangerBorder).AlignItems(myui.Center).Children(func() {
			myui.Icon(c, mainIcons.alert).FontSize(15).TextColor(t.Danger).Shrink(0)
			myui.Text(c, w.state.LibraryActionError).FontSize(12).TextColor(t.Text).Selectable().Grow(1).MinWidth(0)
			if fluentIconButton(c, "lib-err-dismiss", mainIcons.close, "关闭提示", true).Clicked() &&
				w.handler.OnLibraryClearActionMsg != nil {
				w.handler.OnLibraryClearActionMsg()
			}
		})
	} else if strings.TrimSpace(w.state.LibraryActionMessage) != "" {
		myui.Row(c).FillWidth().Padding(8, 12).Gap(10).Radius(6).
			Background(p.successSoft).Border(1, p.successBorder).AlignItems(myui.Center).Children(func() {
			myui.Icon(c, mainIcons.check).FontSize(15).TextColor(t.Success).Shrink(0)
			myui.Text(c, w.state.LibraryActionMessage).FontSize(12).TextColor(t.Text).Selectable().Grow(1).MinWidth(0)
			if fluentIconButton(c, "lib-msg-dismiss", mainIcons.close, "关闭提示", true).Clicked() &&
				w.handler.OnLibraryClearActionMsg != nil {
				w.handler.OnLibraryClearActionMsg()
			}
		})
	}
}

func (w *mainWindow) paintLibrarySearchTab(c *myui.Context) {
	t := c.Theme()
	p := mainPalette(c)

	branchOpts := make([]fluentOption, 0, len(w.state.LibraryBranches)+1)
	branchOpts = append(branchOpts, fluentOption{ID: "", Label: "全部馆藏地"})
	for _, b := range w.state.LibraryBranches {
		branchOpts = append(branchOpts, fluentOption{ID: b.ID, Label: b.Name})
	}

	myui.Column(c).Grow(1).Height(0).FillWidth().Padding(2, 28, 20, 28).Gap(12).Children(func() {
		// 1. 检索表单卡片（公开，无需登录）。
		mainCard(c).Shrink(0).FillWidth().Padding(14, 18).Gap(10).Children(func() {
			// 行 1：字段选择 + 关键词输入 + 搜索按钮。
			myui.Row(c).FillWidth().AlignItems(myui.Center).Gap(8).Children(func() {
				fluentSelect(c, "library-field-select", &w.librarySearchField, librarySearchFieldOptions, "正题名").
					Width(112).Label("检索字段")

				kwInput := fluentTextInput(c, "library-search-input", &w.librarySearchKeyword).
					Placeholder("输入书名、责任者、主题、ISBN 或索书号，按回车检索").
					Label("书目关键词").Grow(1).MinWidth(200)
				if kwInput.Submitted() {
					w.triggerLibrarySearch(1)
				}

				if fluentPrimaryButton(c, "library-search-btn", "").
					Disabled(w.state.LibrarySearchLoading || strings.TrimSpace(w.librarySearchKeyword) == "").
					Label("搜索").Children(func() {
					myui.Icon(c, mainIcons.search).FontSize(14)
					myui.Text(c, "搜索").FontSize(13).FontWeight(500).SingleLine()
				}).Clicked() {
					w.triggerLibrarySearch(1)
				}
			})

			// 行 2：馆藏地筛选 + 只看可借开关。
			myui.Row(c).FillWidth().Wrap().AlignItems(myui.Center).Gap(12).Children(func() {
				myui.Row(c).AlignItems(myui.Center).Gap(8).Children(func() {
					myui.Text(c, "馆藏地").FontSize(12).TextColor(t.TextMuted).SingleLine()
					fluentSelect(c, "library-branch-select", &w.librarySearchBranchID, branchOpts, "全部馆藏地").
						Width(230).Label("馆藏地筛选")
				})

				myui.Row(c).AlignItems(myui.Center).Gap(8).Children(func() {
					fluentSwitch(c, "library-avail-only", &w.librarySearchAvailOnly, "只看可借")
					myui.Text(c, "只看可借").FontSize(12).TextColor(t.Text).SingleLine()
				})

				if w.librarySearchKeyword != "" || w.librarySearchBranchID != "" || w.librarySearchAvailOnly {
					myui.Spacer(c)
					if fluentSubtleButton(c, "library-clear-filters", "重置条件").Clicked() {
						w.librarySearchKeyword = ""
						w.librarySearchField = library.DefaultSearchField
						w.librarySearchBranchID = ""
						w.librarySearchAvailOnly = false
					}
				}
			})

			// 行 3：热门检索词快捷芯片（点击立即检索）。
			if len(w.state.LibraryHotKeywords) > 0 {
				myui.Row(c).FillWidth().Wrap().AlignItems(myui.Center).Gap(6).
					Padding(6, 0, 0, 0).BorderWidth(1, 0, 0, 0).BorderColor(p.hairline).Children(func() {
					myui.Text(c, "热门检索").FontSize(11).TextColor(t.TextMuted).SingleLine()
					limit := len(w.state.LibraryHotKeywords)
					if limit > 12 {
						limit = 12
					}
					for i := 0; i < limit; i++ {
						hk := w.state.LibraryHotKeywords[i]
						if gradeFilterPill(c, "lib-hot-"+strconv.Itoa(i)+"-"+hk.Keyword, hk.Keyword, false, false).Clicked() {
							w.librarySearchKeyword = hk.Keyword
							w.librarySearchField = library.DefaultSearchField
							w.triggerLibrarySearch(1)
						}
					}
				})
			}
		})

		mainLoading(c, w.state.LibrarySearchLoading, "正在检索馆藏书目…")
		mainError(c, w.state.LibrarySearchError)

		// 2. 检索结果区域。
		if !w.state.HasLibrarySearch {
			mainCard(c).Grow(1).FillWidth().Children(func() {
				myui.Spacer(c)
				if !w.state.LibrarySearchLoading {
					mainEmpty(c, "输入关键词搜索馆藏图书", "公开实时查询无需登录；支持正题名、责任者、ISBN、索书号检索及分馆复本查看")
				}
				myui.Spacer(c)
			})
			return
		}

		res := w.state.LibrarySearchResult
		if len(res.Items) == 0 {
			mainCard(c).Grow(1).FillWidth().Children(func() {
				myui.Spacer(c)
				mainEmpty(c, "未找到匹配的馆藏书目", "尝试更换关键词、切换检索字段或关闭「只看可借」")
				myui.Spacer(c)
			})
			return
		}

		// 顶部结果摘要与分页控制条。
		myui.Row(c).Shrink(0).FillWidth().Padding(8, 14).Gap(10).Radius(8).
			Background(p.card).Border(1, p.cardBorder).AlignItems(myui.Center).Children(func() {
			myui.Text(c, "检索「"+res.Keyword+"」").FontSize(13).FontWeight(600).TextColor(t.Text).SingleLine()
			mainBadge(c, "本页 "+strconv.Itoa(len(res.Items))+" 条", t.Accent, p.accentSoft, false)
			if res.TotalPages > 0 {
				myui.Text(c, "第 "+strconv.Itoa(res.Page)+" / "+strconv.Itoa(res.TotalPages)+" 页").
					FontSize(12).TextColor(t.TextMuted).FontFeatures("tnum").SingleLine()
			}
			myui.Spacer(c)
			if res.TotalPages > 1 {
				if fluentButton(c, "lib-page-prev-top", "上一页").
					Disabled(w.state.LibrarySearchLoading || res.Page <= 1).Clicked() {
					w.triggerLibrarySearch(res.Page - 1)
				}
				if fluentButton(c, "lib-page-next-top", "下一页").
					Disabled(w.state.LibrarySearchLoading || res.Page >= res.TotalPages).Clicked() {
					w.triggerLibrarySearch(res.Page + 1)
				}
			}
		})

		myui.Scroll(c.Key("library-search-scroll")).Grow(1).Height(0).FillWidth().
			TrackScroll(&w.librarySearchScroll).Gap(8).Children(func() {
			for i, item := range res.Items {
				item := item
				w.paintLibraryBookCard(c, i, item)
			}
			if res.TotalPages > 1 {
				myui.Row(c).FillWidth().Padding(6, 0).Justify(myui.Center).AlignItems(myui.Center).Gap(10).Children(func() {
					if fluentButton(c, "lib-page-prev-btm", "上一页").
						Disabled(w.state.LibrarySearchLoading || res.Page <= 1).Clicked() {
						w.triggerLibrarySearch(res.Page - 1)
					}
					myui.Text(c, "第 "+strconv.Itoa(res.Page)+" / "+strconv.Itoa(res.TotalPages)+" 页").
						FontSize(12).TextColor(t.TextMuted).FontFeatures("tnum")
					if fluentButton(c, "lib-page-next-btm", "下一页").
						Disabled(w.state.LibrarySearchLoading || res.Page >= res.TotalPages).Clicked() {
						w.triggerLibrarySearch(res.Page + 1)
					}
				})
			}
		})
	})
}

func (w *mainWindow) paintLibraryBookCard(c *myui.Context, idx int, item model.LibraryBookSummary) {
	t := c.Theme()
	p := mainPalette(c)

	card := myui.ButtonBase(c.Key(struct {
		idx     int
		refcode string
	}{idx, item.Refcode})).FillWidth().Padding(12, 16).Gap(14).Radius(8).
		Background(p.card).Border(1, p.cardBorder).Shadow(0, 1, 2, 0, p.cardShadow).
		AlignItems(myui.Center).Justify(myui.Start).Label(mainTextOr(item.Title, "未命名图书"))
	if card.Pressed() {
		card.Background(p.navPressed)
	} else if card.Hovered() {
		card.Background(p.cardHover)
	}

	card.Children(func() {
		w.paintLibraryBookCover(c, item.ISBN, 56, 78)

		myui.Column(c).Grow(1).MinWidth(0).Gap(5).Children(func() {
			myui.Row(c).AlignItems(myui.Center).Wrap().Gap(6).Children(func() {
				myui.Text(c, mainTextOr(item.Title, "未命名图书")).FontSize(14).FontWeight(600).TextColor(t.Text)
				if strings.TrimSpace(item.DocType) != "" {
					mainBadge(c, item.DocType, t.Accent, p.accentSoft, false)
				}
			})

			var pubMeta []string
			if strings.TrimSpace(item.Author) != "" {
				pubMeta = append(pubMeta, item.Author)
			}
			if strings.TrimSpace(item.Publisher) != "" {
				pubMeta = append(pubMeta, item.Publisher)
			}
			if strings.TrimSpace(item.PubYear) != "" {
				pubMeta = append(pubMeta, item.PubYear)
			}
			if len(pubMeta) > 0 {
				myui.Text(c, strings.Join(pubMeta, " · ")).FontSize(12).TextColor(t.TextMuted)
			}

			var codeMeta []string
			if strings.TrimSpace(item.CallNo) != "" {
				codeMeta = append(codeMeta, "索书号 "+item.CallNo)
			}
			if strings.TrimSpace(item.ISBN) != "" {
				codeMeta = append(codeMeta, "ISBN "+item.ISBN)
			}
			if len(codeMeta) > 0 {
				myui.Text(c, strings.Join(codeMeta, " · ")).FontSize(11).TextColor(t.TextMuted).FontFeatures("tnum")
			}
		})

		myui.Row(c).Shrink(0).AlignItems(myui.Center).Gap(10).Children(func() {
			copyLabel := "可借 " + strconv.Itoa(item.AvailableCopies) + " / 馆藏 " + strconv.Itoa(item.TotalCopies)
			if item.AvailableCopies > 0 {
				mainBadge(c, copyLabel, t.Success, p.successSoft, true)
			} else {
				mainBadge(c, copyLabel, t.TextMuted, p.cardSubtle, false)
			}
			myui.Icon(c, mainIcons.chevronRight).FontSize(14).TextColor(t.TextMuted).Shrink(0)
		})
	})

	if card.Clicked() {
		w.openLibraryDetail(item.Refcode, item.Title, item.ISBN)
	}
}

// paintLibraryBookCover 渲染异步解码的图书封面位图；无封面/加载中/失败时渲染原生 Fluent 书脊兜底封面。
func (w *mainWindow) paintLibraryBookCover(c *myui.Context, isbn string, width, height float32) {
	t := c.Theme()
	p := mainPalette(c)
	bmp, loading := w.lookupLibraryCover(isbn)

	box := myui.Box(c).Size(width, height).Radius(5).Shrink(0).Clip().
		Background(p.cardSecondary).Border(1, p.cardBorder)
	if bmp != nil {
		box.Children(func() {
			myui.Image(c, bmp).Size(width, height).Fit(myui.Cover)
		})
		return
	}

	box.Children(func() {
		myui.Row(c).Fill().AlignItems(myui.Stretch).Children(func() {
			// 细微书脊装饰条 + 居中图标，无闪烁且兼容深浅色主题。
			myui.Box(c).Width(4).FillHeight().Background(t.Accent.Alpha(0.32)).Shrink(0)
			myui.Column(c).Grow(1).FillHeight().Center().Gap(4).Children(func() {
				if loading {
					myui.Spinner(c).Label("封面加载中")
				} else {
					iconSize := float32(18)
					if width >= 80 {
						iconSize = 26
					}
					myui.Icon(c, mainIcons.bookOpen).FontSize(iconSize).TextColor(t.TextMuted.Alpha(0.75))
				}
			})
		})
	})
}

func (w *mainWindow) paintLibraryNotConfiguredCard(c *myui.Context, feature string) {
	mainCard(c).Grow(1).FillWidth().Children(func() {
		myui.Spacer(c)
		mainEmpty(c, "尚未配置图书馆账号", "配置独立图书馆账号后即可查看"+feature+"（一般为学号，初始密码通常为身份证后 6 位）")
		myui.Row(c).Justify(myui.Center).Children(func() {
			if fluentPrimaryButton(c, "library-go-settings", "前往设置").Clicked() {
				w.page = mainPageSettings
			}
		})
		myui.Spacer(c)
	})
}

func (w *mainWindow) paintLibraryLoansTab(c *myui.Context) {
	t := c.Theme()
	p := mainPalette(c)

	myui.Column(c).Grow(1).Height(0).FillWidth().Padding(2, 28, 20, 28).Gap(12).Children(func() {
		if !w.state.LibraryConfigured && !w.state.HasLibraryLoans {
			w.paintLibraryNotConfiguredCard(c, "当前在借、在线续借与借阅历史")
			return
		}

		if !w.state.HasLibraryLoans {
			mainCard(c).Grow(1).FillWidth().Children(func() {
				myui.Spacer(c)
				if !w.state.LibrarySyncLoading {
					mainEmpty(c, "尚未同步图书馆借阅记录", "点击右上角「刷新」同步当前在借与借阅历史")
				}
				myui.Spacer(c)
			})
			return
		}

		report := w.state.LibraryLoansReport
		// 子切换：当前在借 / 借阅历史 + 汇总徽标。
		myui.Row(c).Shrink(0).FillWidth().Wrap().AlignItems(myui.Center).Gap(10).Children(func() {
			if fluentSegmented(c, "library-loans-sub", &w.libraryLoansSubIdx, "当前在借", "借阅历史").
				Label("借阅视图切换").Changed() {
				w.libraryLoansScroll.Y = 0
			}
			mainBadge(c, "在借 "+strconv.Itoa(report.LoanCount)+" 册", t.Accent, p.accentSoft, false)
			mainBadge(c, "历史 "+strconv.Itoa(report.HistoryCount)+" 条", t.TextMuted, p.cardSubtle, false)

			if w.libraryLoansSubIdx == libraryLoansHistory {
				myui.Spacer(c)
				fluentTextInput(c, "library-history-filter", &w.libraryHistoryKeyword).
					Placeholder("本地筛选题名、责任者、条码号或馆藏地").
					Label("筛选借阅历史").Width(260)
			}
		})

		if w.libraryLoansSubIdx == libraryLoansCurrent {
			if len(report.Loans) == 0 {
				mainCard(c).Grow(1).FillWidth().Children(func() {
					myui.Spacer(c)
					mainEmpty(c, "当前没有在借图书", "借阅记录已同步，目前无待还图书")
					myui.Spacer(c)
				})
				return
			}
			myui.Scroll(c.Key("library-current-loans-scroll")).Grow(1).Height(0).FillWidth().
				TrackScroll(&w.libraryLoansScroll).Gap(8).Children(func() {
				for i, loan := range report.Loans {
					loan := loan
					w.paintLibraryLoanRow(c, i, loan)
				}
			})
			return
		}

		// 借阅历史（本地关键词过滤，0 请求）。
		filtered := filterLibraryHistory(report.History, w.libraryHistoryKeyword)
		if len(report.History) == 0 {
			mainCard(c).Grow(1).FillWidth().Children(func() {
				myui.Spacer(c)
				mainEmpty(c, "暂无借阅历史记录", "归还后的图书会展示在这里")
				myui.Spacer(c)
			})
			return
		}
		if len(filtered) == 0 {
			mainCard(c).Grow(1).FillWidth().Children(func() {
				myui.Spacer(c)
				mainEmpty(c, "没有匹配的借阅历史", "共 "+strconv.Itoa(len(report.History))+" 条历史记录，清空筛选词即可查看全部")
				myui.Row(c).Justify(myui.Center).Children(func() {
					if fluentButton(c, "lib-history-clear-kw", "清空筛选词").Clicked() {
						w.libraryHistoryKeyword = ""
					}
				})
				myui.Spacer(c)
			})
			return
		}

		myui.Scroll(c.Key("library-history-scroll")).Grow(1).Height(0).FillWidth().
			TrackScroll(&w.libraryLoansScroll).Gap(6).Children(func() {
			for i, item := range filtered {
				item := item
				w.paintLibraryHistoryRow(c, i, item)
			}
		})
	})
}

func (w *mainWindow) paintLibraryLoanRow(c *myui.Context, idx int, loan model.LibraryLoan) {
	t := c.Theme()
	p := mainPalette(c)

	stripColor := t.Accent
	badgeLabel := ""
	badgeFg, badgeBg := t.Success, p.successSoft
	switch {
	case loan.Overdue:
		stripColor = t.Danger
		badgeFg, badgeBg = t.Danger, p.dangerSoft
		if loan.DaysRemaining != nil && *loan.DaysRemaining < 0 {
			badgeLabel = "已逾期 " + strconv.Itoa(-*loan.DaysRemaining) + " 天"
		} else {
			badgeLabel = "已逾期"
		}
	case loan.DaysRemaining != nil && *loan.DaysRemaining == 0:
		stripColor = t.Warning
		badgeFg, badgeBg = t.Warning, p.warningSoft
		badgeLabel = "今日到期"
	case loan.DaysRemaining != nil && *loan.DaysRemaining <= 5:
		stripColor = t.Warning
		badgeFg, badgeBg = t.Warning, p.warningSoft
		badgeLabel = "剩余 " + strconv.Itoa(*loan.DaysRemaining) + " 天"
	case loan.DaysRemaining != nil:
		stripColor = t.Success
		badgeFg, badgeBg = t.Success, p.successSoft
		badgeLabel = "剩余 " + strconv.Itoa(*loan.DaysRemaining) + " 天"
	}

	myui.Row(c.Key(struct {
		idx     int
		barcode string
	}{idx, loan.Barcode})).FillWidth().Padding(14, 16).Gap(14).Radius(8).
		Background(p.card).Border(1, p.cardBorder).Shadow(0, 1, 2, 0, p.cardShadow).
		AlignItems(myui.Center).Children(func() {
		myui.Box(c).Width(3).Height(42).Radius(1.5).Background(stripColor).Shrink(0)

		myui.Column(c).Grow(1).MinWidth(0).Gap(5).Children(func() {
			myui.Row(c).AlignItems(myui.Center).Wrap().Gap(8).Children(func() {
				title := mainTextOr(loan.Title, "未命名图书")
				if strings.TrimSpace(loan.BookRefcode) != "" {
					titleBtn := myui.ButtonBase(c.Key("loan-title-"+strconv.Itoa(idx)+"-"+loan.Barcode)).
						Radius(4).Padding(1, 4).Label(title)
					if titleBtn.Hovered() {
						titleBtn.Background(p.navHover)
					}
					titleBtn.Children(func() {
						myui.Text(c, title).FontSize(14).FontWeight(600).TextColor(t.Text)
					})
					if titleBtn.Clicked() {
						w.openLibraryDetail(loan.BookRefcode, title, "")
					}
				} else {
					myui.Text(c, title).FontSize(14).FontWeight(600).TextColor(t.Text)
				}
				if badgeLabel != "" {
					mainBadge(c, badgeLabel, badgeFg, badgeBg, true)
				}
				mainBadge(c, "已续借 "+strconv.Itoa(loan.RenewCount)+" 次", t.TextMuted, p.cardSubtle, false)
			})

			var meta []string
			if strings.TrimSpace(loan.Author) != "" {
				meta = append(meta, loan.Author)
			}
			if strings.TrimSpace(loan.Barcode) != "" {
				meta = append(meta, "条码 "+loan.Barcode)
			}
			if strings.TrimSpace(loan.BorrowDate) != "" {
				meta = append(meta, "借出 "+loan.BorrowDate)
			}
			if strings.TrimSpace(loan.DueDate) != "" {
				meta = append(meta, "应还 "+loan.DueDate)
			}
			if len(meta) > 0 {
				myui.Text(c, strings.Join(meta, " · ")).FontSize(12).TextColor(t.TextMuted).FontFeatures("tnum")
			}
		})

		myui.Row(c).Shrink(0).AlignItems(myui.Center).Gap(8).Children(func() {
			renewLabel := "续借"
			if !loan.Renewable {
				renewLabel = "不可续借"
			}
			if fluentButton(c, "loan-renew-"+strconv.Itoa(idx)+"-"+loan.Barcode, renewLabel).
				Disabled(!loan.Renewable || w.state.LibraryActionLoading || w.state.LibrarySyncLoading).
				Clicked() {
				ref := loan.RenewRefcode
				title := mainTextOr(loan.Title, "该图书")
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
		})
	})
}

func (w *mainWindow) paintLibraryHistoryRow(c *myui.Context, idx int, item model.LibraryBorrowHistoryItem) {
	t := c.Theme()
	p := mainPalette(c)
	clickable := strings.TrimSpace(item.BookRefcode) != ""
	title := mainTextOr(item.Title, "未命名图书")

	row := myui.ButtonBase(c.Key(struct {
		idx     int
		barcode string
		borrow  string
	}{idx, item.Barcode, item.BorrowDate})).FillWidth().Padding(11, 16).Gap(12).Radius(8).
		Background(p.card).Border(1, p.cardBorder).
		AlignItems(myui.Center).Justify(myui.Start).Label(title).Disabled(!clickable)
	if clickable {
		if row.Pressed() {
			row.Background(p.navPressed)
		} else if row.Hovered() {
			row.Background(p.cardHover)
		}
	}

	row.Children(func() {
		myui.Column(c).Grow(1).MinWidth(0).Gap(4).Children(func() {
			myui.Row(c).AlignItems(myui.Center).Wrap().Gap(6).Children(func() {
				myui.Text(c, title).FontSize(14).FontWeight(600).TextColor(t.Text)
				if strings.TrimSpace(item.BranchName) != "" {
					mainBadge(c, item.BranchName, t.TextMuted, p.cardSubtle, false)
				}
			})
			var meta []string
			if strings.TrimSpace(item.Author) != "" {
				meta = append(meta, item.Author)
			}
			if strings.TrimSpace(item.Barcode) != "" {
				meta = append(meta, "条码 "+item.Barcode)
			}
			if strings.TrimSpace(item.BorrowDate) != "" {
				meta = append(meta, "借阅 "+item.BorrowDate)
			}
			if strings.TrimSpace(item.ReturnDate) != "" {
				meta = append(meta, "归还 "+item.ReturnDate)
			}
			if len(meta) > 0 {
				myui.Text(c, strings.Join(meta, " · ")).FontSize(12).TextColor(t.TextMuted).FontFeatures("tnum")
			}
		})
		if clickable {
			myui.Icon(c, mainIcons.chevronRight).FontSize(14).TextColor(t.TextMuted).Shrink(0)
		}
	})

	if clickable && row.Clicked() {
		w.openLibraryDetail(item.BookRefcode, title, "")
	}
}

func (w *mainWindow) paintLibraryShelvesTab(c *myui.Context) {
	t := c.Theme()
	p := mainPalette(c)

	myui.Column(c).Grow(1).Height(0).FillWidth().Padding(2, 28, 20, 28).Gap(12).Children(func() {
		if !w.state.LibraryConfigured && !w.state.HasLibraryShelves {
			w.paintLibraryNotConfiguredCard(c, "个人书架与收藏书目")
			return
		}

		if !w.state.HasLibraryShelves {
			mainCard(c).Grow(1).FillWidth().Children(func() {
				myui.Spacer(c)
				if !w.state.LibrarySyncLoading {
					mainEmpty(c, "尚未同步个人书架", "点击右上角「刷新」同步个人书架与收藏书目")
				}
				myui.Spacer(c)
			})
			return
		}

		shelves := w.state.LibraryShelvesReport.Shelves
		if len(shelves) == 0 {
			mainCard(c).Grow(1).FillWidth().Children(func() {
				myui.Spacer(c)
				mainEmpty(c, "还没有个人书架", "点击上方「新建书架」创建你的第一个收藏书架")
				myui.Spacer(c)
			})
			return
		}

		var selectedShelf model.LibraryShelf
		for _, sh := range shelves {
			if sh.ID == w.librarySelectedShelfID {
				selectedShelf = sh
				break
			}
		}

		// 左右分栏：左侧书架列表 + 右侧当前书架架内书目。
		myui.Row(c).Grow(1).Height(0).FillWidth().Gap(14).AlignItems(myui.Stretch).Children(func() {
			// 左：书架列表。
			myui.Column(c).Width(280).Shrink(0).FillHeight().Radius(8).
				Background(p.card).Border(1, p.cardBorder).Shadow(0, 1, 2, 0, p.cardShadow).Children(func() {
				myui.Row(c).Shrink(0).FillWidth().Padding(10, 14).AlignItems(myui.Center).
					BorderWidth(0, 0, 1, 0).BorderColor(p.hairline).Children(func() {
					myui.Icon(c, mainIcons.bookmark).FontSize(14).TextColor(t.Text)
					myui.Text(c, "个人书架").FontSize(13).FontWeight(600).TextColor(t.Text).Padding(0, 0, 0, 6)
					myui.Spacer(c)
					mainBadge(c, strconv.Itoa(len(shelves))+" 个", t.TextMuted, p.cardSubtle, false)
				})

				myui.Scroll(c.Key("library-shelves-list")).Grow(1).Height(0).FillWidth().
					TrackScroll(&w.libraryShelfListScroll).Padding(8).Gap(6).Children(func() {
					for _, sh := range shelves {
						sh := sh
						w.paintLibraryShelfItem(c, sh)
					}
				})
			})

			// 右：选中书架详情与架内书目。
			myui.Column(c).Grow(1).MinWidth(0).FillHeight().Radius(8).
				Background(p.card).Border(1, p.cardBorder).Shadow(0, 1, 2, 0, p.cardShadow).Children(func() {
				// 书架头信息与编辑/删除操作。
				myui.Row(c).Shrink(0).FillWidth().Padding(14, 18).Gap(10).AlignItems(myui.Center).
					BorderWidth(0, 0, 1, 0).BorderColor(p.hairline).Children(func() {
					myui.Column(c).Grow(1).MinWidth(0).Gap(3).Children(func() {
						myui.Row(c).AlignItems(myui.Center).Gap(8).Children(func() {
							myui.Text(c, mainTextOr(selectedShelf.Name, "未命名书架")).FontSize(16).FontWeight(600).TextColor(t.Text)
							mainBadge(c, strconv.Itoa(len(selectedShelf.Items))+" 本", t.Accent, p.accentSoft, false)
						})
						var sub []string
						if strings.TrimSpace(selectedShelf.CreatedAt) != "" {
							sub = append(sub, "创建于 "+selectedShelf.CreatedAt)
						}
						if strings.TrimSpace(selectedShelf.Remark) != "" {
							sub = append(sub, selectedShelf.Remark)
						}
						if len(sub) > 0 {
							myui.Text(c, strings.Join(sub, " · ")).FontSize(12).TextColor(t.TextMuted)
						}
					})

					if fluentButton(c, "shelf-edit-btn", "").Disabled(w.state.LibraryActionLoading).Label("编辑书架").
						Children(func() {
							myui.Icon(c, mainIcons.edit).FontSize(14).TextColor(t.Text)
							myui.Text(c, "编辑").FontSize(12).TextColor(t.Text).SingleLine()
						}).Clicked() {
						w.openLibraryEditShelfDialog(selectedShelf)
					}

					if fluentButton(c, "shelf-delete-btn", "").Disabled(w.state.LibraryActionLoading).Label("删除书架").
						Children(func() {
							myui.Icon(c, mainIcons.trash).FontSize(14).TextColor(t.Danger)
							myui.Text(c, "删除").FontSize(12).TextColor(t.Danger).SingleLine()
						}).Clicked() {
						sid := selectedShelf.ID
						name := mainTextOr(selectedShelf.Name, "该书架")
						w.openLibraryConfirm(
							"确认删除书架",
							"确定要删除书架「"+name+"」吗？删除后该书架内的收藏列表将被移除且不可恢复。",
							"确认删除",
							func() {
								if w.handler.OnLibraryDeleteShelf != nil {
									w.handler.OnLibraryDeleteShelf(sid)
								}
							},
						)
					}
				})

				// 架内书目列表。
				if len(selectedShelf.Items) == 0 {
					myui.Column(c).Grow(1).FillWidth().Center().Children(func() {
						mainEmpty(c, "该书架暂无收藏图书", "在「找书」中点击任意图书打开详情即可收藏到此书架")
					})
					return
				}

				myui.Scroll(c.Key("library-shelf-books")).Grow(1).Height(0).FillWidth().
					TrackScroll(&w.libraryShelfBooksScroll).Padding(12, 16).Gap(8).Children(func() {
					for i, item := range selectedShelf.Items {
						item := item
						w.paintLibraryShelfBookRow(c, i, selectedShelf.ID, item)
					}
				})
			})
		})
	})
}

func (w *mainWindow) paintLibraryShelfItem(c *myui.Context, sh model.LibraryShelf) {
	t := c.Theme()
	p := mainPalette(c)
	active := w.librarySelectedShelfID == sh.ID

	btn := myui.ButtonBase(c.Key("shelf-item-"+sh.ID)).FillWidth().Padding(10, 12, 10, 6).Gap(8).Radius(6).
		AlignItems(myui.Center).Justify(myui.Start).Label(sh.Name)
	switch {
	case btn.Pressed():
		btn.Background(p.navPressed)
	case active:
		btn.Background(p.navActive)
	case btn.Hovered():
		btn.Background(p.navHover)
	}

	btn.Children(func() {
		indColor := myui.Transparent
		if active {
			indColor = t.Accent
		}
		myui.Box(c).Width(3).Height(22).Radius(1.5).Background(indColor).Shrink(0)
		myui.Column(c).Grow(1).MinWidth(0).Gap(2).Children(func() {
			lbl := myui.Text(c, mainTextOr(sh.Name, "未命名书架")).FontSize(13).TextColor(t.Text).SingleLine()
			if active {
				lbl.FontWeight(600)
			}
			if strings.TrimSpace(sh.Remark) != "" {
				myui.Text(c, sh.Remark).FontSize(11).TextColor(t.TextMuted).MaxLines(1)
			}
		})
		mainBadge(c, strconv.Itoa(len(sh.Items)), t.TextMuted, p.cardSubtle, false)
	})

	if btn.Clicked() {
		w.librarySelectedShelfID = sh.ID
		w.libraryShelfBooksScroll.Y = 0
	}
}

func (w *mainWindow) paintLibraryShelfBookRow(c *myui.Context, idx int, shelfID string, item model.LibraryShelfItem) {
	t := c.Theme()
	p := mainPalette(c)
	title := mainTextOr(item.Title, "未命名图书")

	myui.Row(c.Key("shelf-book-"+shelfID+"-"+item.ItemID+"-"+strconv.Itoa(idx))).FillWidth().
		Padding(10, 14).Gap(12).Radius(6).Background(p.cardSecondary).Border(1, p.hairline).
		AlignItems(myui.Center).Children(func() {
		infoBtn := myui.ButtonBase(c.Key("shelf-book-open-"+item.ItemID+"-"+strconv.Itoa(idx))).
			Grow(1).MinWidth(0).Radius(4).Padding(2, 4).AlignItems(myui.Stretch).Justify(myui.Start).
			Label(title).Disabled(strings.TrimSpace(item.BookRefcode) == "")
		if infoBtn.Hovered() && strings.TrimSpace(item.BookRefcode) != "" {
			infoBtn.Background(p.navHover)
		}
		infoBtn.Children(func() {
			myui.Column(c).FillWidth().Gap(3).Children(func() {
				myui.Text(c, title).FontSize(14).FontWeight(600).TextColor(t.Text)
				var meta []string
				if strings.TrimSpace(item.Author) != "" {
					meta = append(meta, item.Author)
				}
				if strings.TrimSpace(item.Publisher) != "" {
					meta = append(meta, item.Publisher)
				}
				if strings.TrimSpace(item.PubYear) != "" {
					meta = append(meta, item.PubYear)
				}
				if strings.TrimSpace(item.CallNo) != "" {
					meta = append(meta, "索书号 "+item.CallNo)
				}
				if len(meta) > 0 {
					myui.Text(c, strings.Join(meta, " · ")).FontSize(12).TextColor(t.TextMuted).FontFeatures("tnum")
				}
			})
		})
		if infoBtn.Clicked() {
			w.openLibraryDetail(item.BookRefcode, title, "")
		}

		if fluentSubtleButton(c, "shelf-book-rm-"+item.ItemID+"-"+strconv.Itoa(idx), "移出").
			Disabled(w.state.LibraryActionLoading).Clicked() && w.handler.OnLibraryRemoveShelfBook != nil {
			w.handler.OnLibraryRemoveShelfBook(shelfID, item.ItemID)
		}
	})
}

func (w *mainWindow) paintLibraryDialogs(c *myui.Context) {
	w.paintLibraryDetailDialog(c)
	w.paintLibraryShelfFormDialog(c)
	w.paintLibraryConfirmDialog(c)
}

func (w *mainWindow) paintLibraryDetailDialog(c *myui.Context) {
	if !w.libraryDetailOpen {
		return
	}
	t := c.Theme()
	p := mainPalette(c)
	detail := w.state.LibraryDetail
	title := mainTextOr(detail.Title, mainTextOr(w.libraryDetailTitle, "书目详情"))
	isbn := mainTextOr(detail.ISBN, w.libraryDetailISBN)

	myui.DialogBase(c.Key("library-detail-dialog"), &w.libraryDetailOpen, func(backdrop, panel myui.Element) {
		backdrop.Background(p.backdrop)
		panel.Width(660).MaxHeight(600).Radius(8).Background(p.card).
			Border(1, p.cardBorder).Shadow(0, 16, 40, 0, myui.RGBA(0, 0, 0, 0.26)).Clip().
			Transition(myui.ElementTransition{
				Duration: 150 * time.Millisecond,
				Enter:    &myui.Motion{Scale: 0.96, Opacity: 0},
			}).Children(func() {
			// 顶栏。
			myui.Row(c).Shrink(0).FillWidth().Padding(16, 22).Gap(10).AlignItems(myui.Center).
				BorderWidth(0, 0, 1, 0).BorderColor(p.hairline).Children(func() {
				myui.Text(c, title).FontSize(17).FontWeight(600).TextColor(t.Text).Grow(1).MinWidth(0)
				if strings.TrimSpace(detail.DocType) != "" {
					mainBadge(c, detail.DocType, t.Accent, p.accentSoft, false)
				}
				if fluentIconButton(c, "lib-detail-x", mainIcons.close, "关闭详情", true).Clicked() {
					w.libraryDetailOpen = false
				}
			})

			// 滚动主体（使用 MaxHeight 而非 Height(0)，避免自适应高度弹窗将滚动区折叠为 0）。
			myui.Scroll(c.Key("lib-detail-scroll")).MaxHeight(460).FillWidth().
				TrackScroll(&w.libraryDetailScroll).Padding(16, 22).Gap(14).Children(func() {
				mainLoading(c, w.state.LibraryDetailLoading, "正在加载书目详情与馆藏复本…")
				mainError(c, w.state.LibraryDetailError)
				w.paintLibraryActionFeedback(c, p)

				if !w.state.HasLibraryDetail {
					return
				}

				// 顶部封面 + 核心元数据。
				myui.Row(c).FillWidth().Gap(18).AlignItems(myui.Start).Children(func() {
					w.paintLibraryBookCover(c, isbn, 96, 134)

					myui.Column(c).Grow(1).MinWidth(0).Gap(6).Children(func() {
						myui.Row(c).Wrap().AlignItems(myui.Center).Gap(8).Children(func() {
							copyText := "可借 " + strconv.Itoa(detail.AvailableCopies) + " / 共 " + strconv.Itoa(detail.TotalCopies) + " 册"
							if detail.AvailableCopies > 0 {
								mainBadge(c, copyText, t.Success, p.successSoft, true)
							} else {
								mainBadge(c, copyText, t.TextMuted, p.cardSubtle, false)
							}
							if detail.Views > 0 {
								mainBadge(c, "浏览 "+strconv.Itoa(detail.Views), t.TextMuted, p.cardSubtle, false)
							}
						})

						if strings.TrimSpace(detail.Author) != "" {
							gradeMetaSingle(c, "责任者", detail.Author)
						}
						if strings.TrimSpace(detail.PersonalAuthor) != "" && detail.PersonalAuthor != detail.Author {
							gradeMetaSingle(c, "个人著者", detail.PersonalAuthor)
						}
						pub := strings.TrimSpace(detail.Publisher)
						if strings.TrimSpace(detail.PubYear) != "" {
							if pub != "" {
								pub += " · " + detail.PubYear
							} else {
								pub = detail.PubYear
							}
						}
						if pub != "" {
							gradeMetaSingle(c, "出版发行", pub)
						}
						gradeMetaPair(c, "索书号", mainTextOr(detail.CallNo, "—"), "ISBN", mainTextOr(detail.ISBN, "—"))
						if strings.TrimSpace(detail.ClassNo) != "" || strings.TrimSpace(detail.Price) != "" {
							gradeMetaPair(c, "分类号", mainTextOr(detail.ClassNo, "—"), "定价", mainTextOr(detail.Price, "—"))
						}
						if strings.TrimSpace(detail.Subject) != "" {
							gradeMetaSingle(c, "学科主题", detail.Subject)
						}
						if strings.TrimSpace(detail.PhysicalDesc) != "" {
							gradeMetaSingle(c, "载体形态", detail.PhysicalDesc)
						}
					})
				})

				if strings.TrimSpace(detail.Summary) != "" {
					myui.Column(c).FillWidth().Padding(12, 14).Gap(6).Radius(6).
						Background(p.cardSecondary).Border(1, p.hairline).Children(func() {
						myui.Text(c, "内容提要").FontSize(12).FontWeight(600).TextColor(t.TextMuted)
						myui.Text(c, detail.Summary).FontSize(12).TextColor(t.Text).Selectable()
					})
				}

				// 收藏到书架栏。
				w.paintLibraryCollectBar(c, detail.Refcode)

				// 馆藏复本列表。
				myui.Column(c).FillWidth().Gap(8).Children(func() {
					mainSectionTitle(c, "馆藏复本", "共 "+strconv.Itoa(len(detail.Holdings))+" 册")
					if len(detail.Holdings) == 0 {
						myui.Text(c, "暂无馆藏复本明细").FontSize(12).TextColor(t.TextMuted)
					} else {
						for i, h := range detail.Holdings {
							h := h
							w.paintLibraryHoldingRow(c, i, h)
						}
					}
				})
			})

			// 底栏。
			myui.Row(c).Shrink(0).FillWidth().Padding(12, 22).Justify(myui.End).Background(p.dialogFooter).
				BorderWidth(1, 0, 0, 0).BorderColor(p.hairline).Children(func() {
				if fluentPrimaryButton(c, "lib-detail-close", "关闭").Clicked() {
					w.libraryDetailOpen = false
				}
			})
		})
	})
}

func (w *mainWindow) paintLibraryCollectBar(c *myui.Context, bookRefcode string) {
	t := c.Theme()
	p := mainPalette(c)

	myui.Row(c).FillWidth().Wrap().Padding(10, 14).Gap(10).Radius(6).
		Background(p.cardSecondary).Border(1, p.hairline).AlignItems(myui.Center).Children(func() {
		myui.Icon(c, mainIcons.bookmark).FontSize(15).TextColor(t.Accent).Shrink(0)
		if !w.state.LibraryConfigured {
			myui.Text(c, "配置图书馆账号后可将图书收藏到个人书架").FontSize(12).TextColor(t.TextMuted).Grow(1)
			return
		}
		shelves := w.state.LibraryShelvesReport.Shelves
		if len(shelves) == 0 {
			myui.Text(c, "暂无已同步书架，请先到「书架」页签刷新或新建书架").FontSize(12).TextColor(t.TextMuted).Grow(1)
			if fluentButton(c, "lib-detail-goto-shelves", "前往书架").Clicked() {
				w.libraryDetailOpen = false
				w.libraryTabIdx = libraryTabShelves
				if w.handler.OnLibraryAccountTabEnter != nil {
					w.handler.OnLibraryAccountTabEnter()
				}
			}
			return
		}

		opts := make([]fluentOption, 0, len(shelves))
		for _, sh := range shelves {
			opts = append(opts, fluentOption{ID: sh.ID, Label: sh.Name})
		}
		myui.Text(c, "收藏到").FontSize(12).TextColor(t.TextMuted).SingleLine()
		fluentSelect(c, "lib-detail-shelf-select", &w.libraryDetailShelfID, opts, "选择书架").
			Width(200).Label("目标书架")
		myui.Spacer(c)
		if fluentPrimaryButton(c, "lib-detail-collect-btn", "收藏到书架").
			Disabled(w.libraryDetailShelfID == "" || w.state.LibraryActionLoading).Clicked() &&
			w.handler.OnLibraryAddShelfBook != nil {
			w.handler.OnLibraryAddShelfBook(w.libraryDetailShelfID, bookRefcode)
		}
	})
}

func (w *mainWindow) paintLibraryHoldingRow(c *myui.Context, idx int, h model.LibraryHolding) {
	t := c.Theme()
	p := mainPalette(c)

	myui.Row(c.Key("holding-"+strconv.Itoa(idx)+"-"+h.Barcode)).FillWidth().
		Padding(10, 12).Gap(10).Radius(6).Background(p.cardSecondary).Border(1, p.hairline).
		AlignItems(myui.Center).Children(func() {
		myui.Column(c).Grow(1).MinWidth(0).Gap(3).Children(func() {
			myui.Row(c).AlignItems(myui.Center).Wrap().Gap(6).Children(func() {
				myui.Text(c, mainTextOr(h.BranchName, "未知分馆")).FontSize(13).FontWeight(600).TextColor(t.Text)
				if strings.TrimSpace(h.ShelfNo) != "" {
					mainBadge(c, "架位 "+h.ShelfNo, t.TextMuted, p.cardSubtle, false)
				}
				if strings.TrimSpace(h.DocType) != "" {
					mainBadge(c, h.DocType, t.TextMuted, p.cardSubtle, false)
				}
			})
			var meta []string
			if strings.TrimSpace(h.CallNo) != "" {
				meta = append(meta, "索书号 "+h.CallNo)
			}
			if strings.TrimSpace(h.Barcode) != "" {
				meta = append(meta, "条码 "+h.Barcode)
			}
			if strings.TrimSpace(h.MagazineNo) != "" {
				meta = append(meta, "刊期 "+h.MagazineNo)
			}
			if len(meta) > 0 {
				myui.Text(c, strings.Join(meta, " · ")).FontSize(11).TextColor(t.TextMuted).FontFeatures("tnum")
			}
		})

		statusParts := make([]string, 0, 2)
		if strings.TrimSpace(h.State) != "" {
			statusParts = append(statusParts, h.State)
		}
		if strings.TrimSpace(h.Circulation) != "" && h.Circulation != h.State {
			statusParts = append(statusParts, h.Circulation)
		}
		statusLabel := strings.Join(statusParts, " · ")
		if statusLabel == "" {
			if h.Available {
				statusLabel = "可借"
			} else {
				statusLabel = "暂不可借"
			}
		}
		if h.Available {
			mainBadge(c, statusLabel, t.Success, p.successSoft, true)
		} else {
			mainBadge(c, statusLabel, t.TextMuted, p.cardSubtle, false)
		}
	})
}

func (w *mainWindow) paintLibraryShelfFormDialog(c *myui.Context) {
	if !w.libraryShelfDialogOpen {
		return
	}
	t := c.Theme()
	p := mainPalette(c)
	isEdit := w.libraryShelfEditID != ""
	dialogTitle := "新建书架"
	submitLabel := "创建"
	if isEdit {
		dialogTitle = "编辑书架"
		submitLabel = "保存"
	}

	myui.DialogBase(c.Key("library-shelf-form-dialog"), &w.libraryShelfDialogOpen, func(backdrop, panel myui.Element) {
		backdrop.Background(p.backdrop)
		panel.Width(440).Radius(8).Background(p.card).
			Border(1, p.cardBorder).Shadow(0, 16, 40, 0, myui.RGBA(0, 0, 0, 0.26)).Clip().
			Transition(myui.ElementTransition{
				Duration: 150 * time.Millisecond,
				Enter:    &myui.Motion{Scale: 0.96, Opacity: 0},
			}).Children(func() {
			myui.Column(c).Padding(20, 22).Gap(14).Children(func() {
				myui.Row(c).AlignItems(myui.Center).Gap(8).Children(func() {
					myui.Text(c, dialogTitle).FontSize(17).FontWeight(600).Grow(1)
					if fluentIconButton(c, "lib-shelf-form-x", mainIcons.close, "关闭弹窗", true).Clicked() {
						w.libraryShelfDialogOpen = false
					}
				})

				myui.Column(c).FillWidth().Gap(6).Children(func() {
					myui.Text(c, "书架名称").FontSize(12).TextColor(t.TextMuted)
					fluentTextInput(c, "lib-shelf-name", &w.libraryShelfNameInput).
						Placeholder("请输入书架名称").Label("书架名称").FillWidth()
				})

				myui.Column(c).FillWidth().Gap(6).Children(func() {
					myui.Text(c, "备注（可选）").FontSize(12).TextColor(t.TextMuted)
					fluentTextInput(c, "lib-shelf-remark", &w.libraryShelfRemarkInput).
						Placeholder("可留空").Label("书架备注").FillWidth()
				})

				if strings.TrimSpace(w.libraryShelfFormErr) != "" {
					myui.Text(c, w.libraryShelfFormErr).FontSize(12).TextColor(t.Danger)
				}
			})

			myui.Row(c).Padding(12, 22).Justify(myui.End).Gap(8).Background(p.dialogFooter).
				BorderWidth(1, 0, 0, 0).BorderColor(p.hairline).Children(func() {
				if fluentButton(c, "lib-shelf-cancel", "取消").Clicked() {
					w.libraryShelfDialogOpen = false
				}
				if fluentPrimaryButton(c, "lib-shelf-submit", submitLabel).Clicked() {
					name := strings.TrimSpace(w.libraryShelfNameInput)
					if name == "" {
						w.libraryShelfFormErr = "书架名称不能为空"
						return
					}
					remark := strings.TrimSpace(w.libraryShelfRemarkInput)
					editID := w.libraryShelfEditID
					w.libraryShelfDialogOpen = false
					w.libraryShelfFormErr = ""
					if editID != "" {
						if w.handler.OnLibraryUpdateShelf != nil {
							w.handler.OnLibraryUpdateShelf(editID, name, remark)
						}
					} else {
						if w.handler.OnLibraryCreateShelf != nil {
							w.handler.OnLibraryCreateShelf(name, remark)
						}
					}
				}
			})
		})
	})
}

func (w *mainWindow) paintLibraryConfirmDialog(c *myui.Context) {
	if !w.libraryConfirmOpen {
		return
	}
	t := c.Theme()
	p := mainPalette(c)

	myui.DialogBase(c.Key("library-confirm-dialog"), &w.libraryConfirmOpen, func(backdrop, panel myui.Element) {
		backdrop.Background(p.backdrop)
		panel.Width(420).Radius(8).Background(p.card).
			Border(1, p.cardBorder).Shadow(0, 16, 40, 0, myui.RGBA(0, 0, 0, 0.26)).Clip().
			Transition(myui.ElementTransition{
				Duration: 150 * time.Millisecond,
				Enter:    &myui.Motion{Scale: 0.96, Opacity: 0},
			}).Children(func() {
			myui.Column(c).Padding(20, 22).Gap(12).Children(func() {
				myui.Text(c, mainTextOr(w.libraryConfirmTitle, "请确认")).FontSize(17).FontWeight(600).TextColor(t.Text)
				myui.Text(c, w.libraryConfirmBody).FontSize(13).TextColor(t.TextMuted)
			})
			myui.Row(c).Padding(12, 22).Justify(myui.End).Gap(8).Background(p.dialogFooter).
				BorderWidth(1, 0, 0, 0).BorderColor(p.hairline).Children(func() {
				if fluentButton(c, "lib-confirm-cancel", "取消").Clicked() {
					w.libraryConfirmOpen = false
					w.libraryConfirmAction = nil
				}
				if fluentPrimaryButton(c, "lib-confirm-ok", mainTextOr(w.libraryConfirmBtnLabel, "确认")).Clicked() {
					fn := w.libraryConfirmAction
					w.libraryConfirmOpen = false
					w.libraryConfirmAction = nil
					if fn != nil {
						fn()
					}
				}
			})
		})
	})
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
