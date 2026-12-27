//go:build windows || darwin || linux

package ui

import (
	"strconv"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core/library"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	myui "github.com/egoist/mygo/ui"
)

func (w *mainWindow) paintLibrarySearchTab(c *myui.Context) {
	tk := tokens(c)

	branchOpts := make([]SelectOption, 0, len(w.state.LibraryBranches)+1)
	branchOpts = append(branchOpts, SelectOption{ID: "", Label: "全部馆藏地"})
	for _, b := range w.state.LibraryBranches {
		branchOpts = append(branchOpts, SelectOption{ID: b.ID, Label: b.Name})
	}

	myui.Column(c).Grow(1).Height(0).FillWidth().Padding(0, 24, 18, 24).Gap(10).Children(func() {
		// 1. 检索 Filter Card（公开，无需登录）。
		uiCardCompact(c).Shrink(0).FillWidth().Padding(14, 16).Gap(10).Children(func() {
			// 行 1：字段选择 + 搜索输入框 + 搜索按钮。
			myui.Row(c).FillWidth().AlignItems(myui.Center).Gap(8).Children(func() {
				uiSelect(c, "library-field-select", &w.librarySearchField, librarySearchFieldOptions, "正题名").
					Width(112).Shrink(0).Label("检索字段")

				searchRow, kwInput := uiSearchInput(c, "library-search-input", &w.librarySearchKeyword,
					"输入书名、责任者、主题、ISBN 或索书号，按回车检索")
				searchRow.Grow(1).MinWidth(160)
				kwInput.Label("书目关键词")
				if kwInput.Submitted() {
					w.triggerLibrarySearch(1)
				}

				if uiButton(c, "library-search-btn", "搜索", ButtonOpts{
					Variant:  BtnPrimary,
					Size:     SizeMd,
					Icon:     mainIcons.search,
					Disabled: w.state.LibrarySearchLoading || strings.TrimSpace(w.librarySearchKeyword) == "",
					Loading:  w.state.LibrarySearchLoading,
				}).Clicked() {
					w.triggerLibrarySearch(1)
				}
			})

			// 行 2：馆藏地弹性下拉（吃满右侧控件左侧全部宽度）+ 只看可借开关 + 重置条件。
			myui.Row(c).FillWidth().Wrap().AlignItems(myui.Center).Gap(12).Children(func() {
				myui.Row(c).Grow(1).MinWidth(180).AlignItems(myui.Center).Gap(8).Children(func() {
					myui.Text(c, "馆藏地").FontSize(12).TextColor(tk.MutedForeground).SingleLine().Shrink(0)
					uiSelect(c, "library-branch-select", &w.librarySearchBranchID, branchOpts, "全部馆藏地").
						Grow(1).MinWidth(140).Label("馆藏地筛选")
				})

				myui.Row(c).Shrink(0).AlignItems(myui.Center).Gap(8).Children(func() {
					uiSwitch(c, "library-avail-only", &w.librarySearchAvailOnly, "只看可借")
					myui.Text(c, "只看可借").FontSize(12).TextColor(tk.Foreground).SingleLine().Shrink(0)
				})

				if w.librarySearchKeyword != "" || w.librarySearchBranchID != "" || w.librarySearchAvailOnly {
					if uiButton(c, "library-clear-filters", "重置条件", ButtonOpts{
						Variant: BtnGhost,
						Size:    SizeSm,
					}).Clicked() {
						w.librarySearchKeyword = ""
						w.librarySearchField = library.DefaultSearchField
						w.librarySearchBranchID = ""
						w.librarySearchAvailOnly = false
					}
				}
			})

			// 行 3：热门检索词快捷芯片（点击立即检索）。
			if len(w.state.LibraryHotKeywords) > 0 {
				uiSeparator(c)
				myui.Row(c).FillWidth().Wrap().AlignItems(myui.Center).Gap(6).Children(func() {
					myui.Text(c, "热门检索").FontSize(11).FontWeight(500).TextColor(tk.MutedForeground).SingleLine().Shrink(0)
					limit := len(w.state.LibraryHotKeywords)
					if limit > 12 {
						limit = 12
					}
					for i := 0; i < limit; i++ {
						hk := w.state.LibraryHotKeywords[i]
						active := strings.TrimSpace(w.librarySearchKeyword) == hk.Keyword
						if uiToggleChip(c, "lib-hot-"+strconv.Itoa(i)+"-"+hk.Keyword, hk.Keyword, active).Clicked() {
							w.librarySearchKeyword = hk.Keyword
							w.librarySearchField = library.DefaultSearchField
							w.triggerLibrarySearch(1)
						}
					}
				})
			}
		})

		uiLoadingBanner(c, w.state.LibrarySearchLoading, "正在检索馆藏书目…")
		uiErrorBanner(c, w.state.LibrarySearchError)

		// 2. 检索结果区域。
		if !w.state.HasLibrarySearch {
			uiCard(c).Grow(1).FillWidth().Children(func() {
				myui.Column(c).Fill().Center().Padding(24).Children(func() {
					if !w.state.LibrarySearchLoading {
						uiEmptyState(
							c,
							mainIcons.search,
							"输入关键词搜索馆藏图书",
							"公开实时查询无需登录；支持正题名、责任者、ISBN、索书号检索及分馆复本查看",
							nil,
						)
					}
				})
			})
			return
		}

		res := w.state.LibrarySearchResult
		if len(res.Items) == 0 {
			uiCard(c).Grow(1).FillWidth().Children(func() {
				myui.Column(c).Fill().Center().Padding(24).Children(func() {
					uiEmptyState(
						c,
						mainIcons.bookOpen,
						"未找到匹配的馆藏书目",
						"尝试更换关键词、切换检索字段或关闭「只看可借」",
						nil,
					)
				})
			})
			return
		}

		// 单外框容器：表头摘要/分页条 + 扁平 border-b 书目列表 + 可选底部分页栏。
		searchBox := myui.Column(c).Grow(1).Height(0).FillWidth().Radius(radiusLg).
			Background(tk.Card).Border(1, tk.CardRing).Clip()
		applyCardElevation(searchBox, tk)
		searchBox.Children(func() {
			// 顶部结果摘要与分页控制条：关键词弹性省略，徽章/页码/按钮均不收缩。
			summaryText := "检索「" + res.Keyword + "」"
			myui.Row(c).Shrink(0).FillWidth().Padding(8, 14).Gap(8).
				Background(tk.TableHeader).BorderWidth(0, 0, 1, 0).BorderColor(tk.Border).
				AlignItems(myui.Center).Children(func() {
				myui.Text(c, summaryText).FontSize(13).FontWeight(600).TextColor(tk.Foreground).
					Grow(1).MinWidth(0).SingleLine().Ellipsis("…").Tooltip(summaryText)
				uiBadge(c, "本页 "+strconv.Itoa(len(res.Items))+" 条", ToneOutline)
				if res.TotalPages > 0 {
					myui.Text(c, "第 "+strconv.Itoa(res.Page)+" / "+strconv.Itoa(res.TotalPages)+" 页").
						FontSize(12).TextColor(tk.MutedForeground).FontFeatures("tnum").SingleLine().Shrink(0)
				}
				if res.TotalPages > 1 {
					w.paintLibraryPagination(c, "top", res)
				}
			})

			myui.Scroll(c.Key("library-search-scroll")).Grow(1).Height(0).FillWidth().
				TrackScroll(&w.librarySearchScroll).Gap(0).Children(func() {
				for i, item := range res.Items {
					item := item
					w.paintLibraryBookRow(c, i, item, i == len(res.Items)-1)
				}
			})

			if res.TotalPages > 1 {
				myui.Row(c).Shrink(0).FillWidth().Padding(8, 14).Gap(10).
					Background(tk.TableHeader).BorderWidth(1, 0, 0, 0).BorderColor(tk.Border).
					Justify(myui.Center).AlignItems(myui.Center).Children(func() {
					if uiButton(c, "lib-page-prev-btm", "上一页", ButtonOpts{
						Variant:  BtnOutline,
						Size:     SizeSm,
						Icon:     mainIcons.left,
						Disabled: w.state.LibrarySearchLoading || res.Page <= 1,
					}).Clicked() {
						w.triggerLibrarySearch(res.Page - 1)
					}
					myui.Text(c, "第 "+strconv.Itoa(res.Page)+" / "+strconv.Itoa(res.TotalPages)+" 页").
						FontSize(12).TextColor(tk.MutedForeground).FontFeatures("tnum").SingleLine().Shrink(0)
					if uiButton(c, "lib-page-next-btm", "下一页", ButtonOpts{
						Variant:  BtnOutline,
						Size:     SizeSm,
						Icon:     mainIcons.right,
						Disabled: w.state.LibrarySearchLoading || res.Page >= res.TotalPages,
					}).Clicked() {
						w.triggerLibrarySearch(res.Page + 1)
					}
				})
			}
		})
	})
}

func (w *mainWindow) paintLibraryPagination(c *myui.Context, slot string, res model.LibrarySearchResult) {
	if uiButton(c, "lib-page-prev-"+slot, "上一页", ButtonOpts{
		Variant:  BtnOutline,
		Size:     SizeSm,
		Icon:     mainIcons.left,
		Disabled: w.state.LibrarySearchLoading || res.Page <= 1,
	}).Clicked() {
		w.triggerLibrarySearch(res.Page - 1)
	}
	if uiButton(c, "lib-page-next-"+slot, "下一页", ButtonOpts{
		Variant:  BtnOutline,
		Size:     SizeSm,
		Icon:     mainIcons.right,
		Disabled: w.state.LibrarySearchLoading || res.Page >= res.TotalPages,
	}).Clicked() {
		w.triggerLibrarySearch(res.Page + 1)
	}
}

func (w *mainWindow) paintLibraryBookRow(c *myui.Context, idx int, item model.LibraryBookSummary, isLast bool) {
	tk := tokens(c)
	title := mainTextOr(item.Title, "未命名图书")

	row := myui.ButtonBase(c.Key(struct {
		idx     int
		refcode string
	}{idx, item.Refcode})).FillWidth().Padding(12, 16).Gap(14).
		Background(tk.Card).AlignItems(myui.Center).Justify(myui.Start).Label(title)
	if !isLast {
		row.BorderWidth(0, 0, 1, 0).BorderColor(tk.Border)
	}
	if row.Pressed() {
		row.Background(tk.AccentPressed)
	} else if row.Hovered() {
		row.Background(tk.TableRowHover)
	}

	row.Children(func() {
		w.paintLibraryBookCover(c, item.ISBN, 46, 64)

		myui.Column(c).Grow(1).MinWidth(0).Gap(4).Children(func() {
			myui.Row(c).FillWidth().AlignItems(myui.Center).Gap(6).Children(func() {
				myui.Text(c, title).FontSize(14).FontWeight(600).TextColor(tk.Foreground).
					Shrink(1).MinWidth(0).SingleLine().Ellipsis("…").Tooltip(title)
				if strings.TrimSpace(item.DocType) != "" {
					uiBadge(c, item.DocType, ToneOutline)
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
				pubLine := strings.Join(pubMeta, " · ")
				myui.Text(c, pubLine).FontSize(12).TextColor(tk.MutedForeground).
					MinWidth(0).SingleLine().Ellipsis("…").Tooltip(pubLine)
			}

			var codeMeta []string
			if strings.TrimSpace(item.CallNo) != "" {
				codeMeta = append(codeMeta, "索书号 "+item.CallNo)
			}
			if strings.TrimSpace(item.ISBN) != "" {
				codeMeta = append(codeMeta, "ISBN "+item.ISBN)
			}
			if len(codeMeta) > 0 {
				codeLine := strings.Join(codeMeta, " · ")
				myui.Text(c, codeLine).FontSize(11).TextColor(tk.MutedForeground).
					FontFeatures("tnum").MinWidth(0).SingleLine().Ellipsis("…").Tooltip(codeLine)
			}
		})

		myui.Row(c).Shrink(0).AlignItems(myui.Center).Gap(10).Children(func() {
			copyLabel := libraryCopiesLabel(item.AvailableCopies, item.TotalCopies)
			if item.AvailableCopies > 0 {
				uiBadge(c, copyLabel, ToneSuccess, true)
			} else {
				uiBadge(c, copyLabel, ToneDefault)
			}
			myui.Icon(c, mainIcons.chevronRight).FontSize(14).TextColor(tk.MutedForeground).Shrink(0)
		})
	})

	if row.Clicked() {
		w.openLibraryDetail(item.Refcode, item.Title, item.ISBN)
	}
}
