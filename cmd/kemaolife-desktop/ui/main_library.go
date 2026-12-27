//go:build windows || darwin || linux

package ui

import (
	"strconv"
	"strings"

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

var librarySearchFieldOptions = []SelectOption{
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
	tk := tokens(c)

	myui.Column(c).Fill().Background(tk.Background).Children(func() {
		// 1. 统一 InsetHeader 面包屑顶栏与右侧上下文操作。
		w.paintInsetHeader(c, []BreadcrumbItem{{Label: "资源"}, {Label: "图书馆"}}, func() {
			if w.libraryTabIdx != libraryTabSearch {
				syncLabel := "尚未同步"
				if strings.TrimSpace(w.state.LibrarySyncedAt) != "" {
					syncLabel = "同步于 " + w.state.LibrarySyncedAt
				}
				myui.Text(c, syncLabel).FontSize(12).TextColor(tk.MutedForeground).
					FontFeatures("tnum").SingleLine().Shrink(0)

				if uiButton(c, "library-refresh", "刷新", ButtonOpts{
					Variant:  BtnOutline,
					Size:     SizeSm,
					Icon:     mainIcons.refresh,
					Disabled: w.state.LibrarySyncLoading || w.state.LibraryActionLoading,
					Loading:  w.state.LibrarySyncLoading,
				}).Clicked() && w.handler.OnLibraryRefresh != nil {
					w.handler.OnLibraryRefresh()
				}
			}
			if w.libraryTabIdx == libraryTabShelves && w.state.LibraryConfigured {
				if uiButton(c, "library-new-shelf-btn", "新建书架", ButtonOpts{
					Variant:  BtnPrimary,
					Size:     SizeSm,
					Icon:     mainIcons.plus,
					Disabled: w.state.LibraryActionLoading,
				}).Clicked() {
					w.openLibraryCreateShelfDialog()
				}
			}
		})

		// 2. 顶部实色 pill 页签栏（找书 / 借阅 / 书架，居左自然宽度，不设「我的图书馆」二级包装）。
		myui.Column(c).Shrink(0).FillWidth().Padding(14, 24, 10, 24).Gap(10).Children(func() {
			myui.Row(c).FillWidth().AlignItems(myui.Center).Wrap().Gap(10).Children(func() {
				prevTab := w.libraryTabIdx
				if uiTabs(c, "library-top-tabs", &w.libraryTabIdx, "找书", "借阅", "书架").
					Label("图书馆功能切换").Changed() {
					if w.libraryTabIdx != prevTab && w.libraryTabIdx != libraryTabSearch &&
						w.handler.OnLibraryAccountTabEnter != nil {
						w.handler.OnLibraryAccountTabEnter()
					}
				}
			})

			if w.libraryTabIdx != libraryTabSearch {
				uiLoadingBanner(c, w.state.LibrarySyncLoading, "正在同步图书馆借阅与书架数据…")
				uiLoadingBanner(c, w.state.LibraryActionLoading, "正在提交操作并同步快照…")
				uiErrorBanner(c, w.state.LibrarySyncError)
			}
			if !w.libraryDetailOpen {
				w.paintLibraryActionFeedback(c)
			}
		})

		// 3. 当前页签内容。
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

func (w *mainWindow) paintLibraryActionFeedback(c *myui.Context) {
	tk := tokens(c)
	if strings.TrimSpace(w.state.LibraryActionError) != "" {
		myui.Row(c).FillWidth().Padding(10, 14).Gap(10).Radius(radiusMd).
			Background(tk.DestructiveSoft).Border(1, tk.DestructiveBorder).AlignItems(myui.Center).Children(func() {
			myui.Icon(c, mainIcons.alert).FontSize(15).TextColor(tk.Destructive).Shrink(0)
			myui.Text(c, w.state.LibraryActionError).FontSize(12).TextColor(tk.Destructive).Selectable().Grow(1).MinWidth(0)
			if uiIconButton(c, "lib-err-dismiss", mainIcons.close, "关闭提示", BtnGhost, SizeSm).Clicked() &&
				w.handler.OnLibraryClearActionMsg != nil {
				w.handler.OnLibraryClearActionMsg()
			}
		})
	} else if strings.TrimSpace(w.state.LibraryActionMessage) != "" {
		myui.Row(c).FillWidth().Padding(10, 14).Gap(10).Radius(radiusMd).
			Background(tk.SuccessSoft).Border(1, tk.SuccessBorder).AlignItems(myui.Center).Children(func() {
			myui.Icon(c, mainIcons.check).FontSize(15).TextColor(tk.Success).Shrink(0)
			myui.Text(c, w.state.LibraryActionMessage).FontSize(12).TextColor(tk.Success).Selectable().Grow(1).MinWidth(0)
			if uiIconButton(c, "lib-msg-dismiss", mainIcons.close, "关闭提示", BtnGhost, SizeSm).Clicked() &&
				w.handler.OnLibraryClearActionMsg != nil {
				w.handler.OnLibraryClearActionMsg()
			}
		})
	}
}

// paintLibraryBookCover 渲染异步解码的图书封面位图；无封面/加载中/失败时渲染单色书脊占位封面。
func (w *mainWindow) paintLibraryBookCover(c *myui.Context, isbn string, width, height float32) {
	tk := tokens(c)
	bmp, loading := w.lookupLibraryCover(isbn)

	box := myui.Box(c).Size(width, height).Radius(radiusSm).Shrink(0).Clip().
		Background(tk.Muted).Border(1, tk.Border)
	if bmp != nil {
		box.Children(func() {
			myui.Image(c, bmp).Size(width, height).Fit(myui.Cover)
		})
		return
	}

	box.Children(func() {
		myui.Row(c).Fill().AlignItems(myui.Stretch).Children(func() {
			myui.Box(c).Width(4).FillHeight().Background(tk.BorderStrong).Shrink(0)
			myui.Column(c).Grow(1).FillHeight().Center().Gap(4).Children(func() {
				if loading {
					myui.Spinner(c).Label("封面加载中")
				} else {
					iconSize := float32(16)
					if width >= 80 {
						iconSize = 24
					}
					myui.Icon(c, mainIcons.bookOpen).FontSize(iconSize).TextColor(tk.MutedForeground)
				}
			})
		})
	})
}

func (w *mainWindow) paintLibraryNotConfiguredCard(c *myui.Context, feature string) {
	uiCard(c).Grow(1).FillWidth().Children(func() {
		myui.Column(c).Fill().Center().Padding(24).Children(func() {
			uiEmptyState(
				c,
				mainIcons.books,
				"尚未配置图书馆账号",
				"配置独立图书馆账号后即可查看"+feature+"（一般为学号，初始密码通常为身份证后 6 位）",
				func() {
					if uiButton(c, "library-go-settings", "前往设置", ButtonOpts{
						Variant: BtnPrimary,
						Size:    SizeMd,
					}).Clicked() {
						w.page = mainPageSettings
					}
				},
			)
		})
	})
}

func libraryCopiesLabel(available, total int) string {
	return "可借 " + strconv.Itoa(available) + " / 馆藏 " + strconv.Itoa(total)
}
