//go:build windows || darwin || linux

package ui

import (
	"strconv"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core/model"
	myui "github.com/egoist/mygo/ui"
)

func (w *mainWindow) paintLibraryDialogs(c *myui.Context) {
	w.paintLibraryDetailDialog(c)
	w.paintLibraryShelfFormDialog(c)
	w.paintLibraryConfirmDialog(c)
}

func (w *mainWindow) paintLibraryDetailDialog(c *myui.Context) {
	if !w.libraryDetailOpen {
		return
	}
	tk := tokens(c)
	detail := w.state.LibraryDetail
	title := mainTextOr(detail.Title, mainTextOr(w.libraryDetailTitle, "书目详情"))
	isbn := mainTextOr(detail.ISBN, w.libraryDetailISBN)
	desc := ""
	if strings.TrimSpace(detail.DocType) != "" {
		desc = detail.DocType
	}

	// 动态按窗口高度钳制内部滚动区最大高，配合 uiDialog (winH - 160) 彻底避免 640px 窗口越界裁切。
	_, winH := c.Size()
	scrollMaxH := winH - 310
	if winH <= 0 || scrollMaxH > 440 {
		scrollMaxH = 440
	} else if scrollMaxH < 200 {
		scrollMaxH = 200
	}

	uiDialog(c, &w.libraryDetailOpen, DialogSpec{
		Key:         "library-detail-dialog",
		Title:       title,
		Description: desc,
		Width:       700,
		Body: func() {
			myui.Scroll(c.Key("lib-detail-scroll")).MaxHeight(scrollMaxH).FillWidth().
				Padding(0, 12, 0, 0).TrackScroll(&w.libraryDetailScroll).Gap(14).Children(func() {
				uiLoadingBanner(c, w.state.LibraryDetailLoading, "正在加载书目详情与馆藏复本…")
				uiErrorBanner(c, w.state.LibraryDetailError)
				w.paintLibraryActionFeedback(c)

				if !w.state.HasLibraryDetail {
					return
				}

				// 封面 + 核心元数据网格。
				myui.Row(c).FillWidth().Gap(18).AlignItems(myui.Start).Children(func() {
					w.paintLibraryBookCover(c, isbn, 92, 128)

					myui.Column(c).Grow(1).MinWidth(0).Gap(10).Children(func() {
						myui.Row(c).Wrap().AlignItems(myui.Center).Gap(8).Children(func() {
							copyText := "可借 " + strconv.Itoa(detail.AvailableCopies) + " / 共 " + strconv.Itoa(detail.TotalCopies) + " 册"
							if detail.AvailableCopies > 0 {
								uiBadge(c, copyText, ToneSuccess, true)
							} else {
								uiBadge(c, copyText, ToneDefault)
							}
							if detail.Views > 0 {
								uiBadge(c, "浏览 "+strconv.Itoa(detail.Views), ToneOutline)
							}
						})

						pairs := make([][2]string, 0, 9)
						if strings.TrimSpace(detail.Author) != "" {
							pairs = append(pairs, [2]string{"责任者", detail.Author})
						}
						if strings.TrimSpace(detail.PersonalAuthor) != "" && detail.PersonalAuthor != detail.Author {
							pairs = append(pairs, [2]string{"个人著者", detail.PersonalAuthor})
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
							pairs = append(pairs, [2]string{"出版发行", pub})
						}
						pairs = append(pairs, [2]string{"索书号", mainTextOr(detail.CallNo, "—")})
						pairs = append(pairs, [2]string{"ISBN", mainTextOr(detail.ISBN, "—")})
						if strings.TrimSpace(detail.ClassNo) != "" {
							pairs = append(pairs, [2]string{"分类号", detail.ClassNo})
						}
						if strings.TrimSpace(detail.Price) != "" {
							pairs = append(pairs, [2]string{"定价", detail.Price})
						}
						if strings.TrimSpace(detail.Subject) != "" {
							pairs = append(pairs, [2]string{"学科主题", detail.Subject})
						}
						if strings.TrimSpace(detail.PhysicalDesc) != "" {
							pairs = append(pairs, [2]string{"载体形态", detail.PhysicalDesc})
						}
						uiDetailMetaGrid(c, pairs)
					})
				})

				if strings.TrimSpace(detail.Summary) != "" {
					myui.Column(c).FillWidth().Padding(10, 12).Gap(6).Radius(radiusSm).
						Background(tk.Muted).Children(func() {
						myui.Text(c, "内容提要").FontSize(12).FontWeight(600).TextColor(tk.MutedForeground)
						myui.Text(c, detail.Summary).FontSize(12).TextColor(tk.Foreground).Selectable()
					})
				}

				// 收藏到书架栏。
				w.paintLibraryCollectBar(c, detail.Refcode)

				uiSeparator(c)

				// 馆藏复本（紧凑扁平 Data Table，避免长状态徽章挤压左侧馆藏信息）。
				myui.Column(c).FillWidth().Gap(8).Children(func() {
					uiSectionTitle(c, "馆藏复本", "共 "+strconv.Itoa(len(detail.Holdings))+" 册")
					if len(detail.Holdings) == 0 {
						myui.Text(c, "暂无馆藏复本明细").FontSize(12).TextColor(tk.MutedForeground)
					} else {
						w.paintLibraryHoldingsTable(c, detail.Holdings)
					}
				})
			})
		},
	})
}

func (w *mainWindow) paintLibraryCollectBar(c *myui.Context, bookRefcode string) {
	tk := tokens(c)

	myui.Row(c).FillWidth().Wrap().Padding(10, 12).Gap(10).Radius(radiusSm).
		Background(tk.Muted).AlignItems(myui.Center).Children(func() {
		myui.Icon(c, mainIcons.bookmark).FontSize(15).TextColor(tk.Foreground).Shrink(0)
		if !w.state.LibraryConfigured {
			myui.Text(c, "配置图书馆账号后可将图书收藏到个人书架").FontSize(12).TextColor(tk.MutedForeground).Grow(1).MinWidth(0)
			return
		}
		shelves := w.state.LibraryShelvesReport.Shelves
		if len(shelves) == 0 {
			myui.Text(c, "暂无已同步书架，请先到「书架」页签刷新或新建书架").FontSize(12).TextColor(tk.MutedForeground).Grow(1).MinWidth(0)
			if uiButton(c, "lib-detail-goto-shelves", "前往书架", ButtonOpts{
				Variant: BtnOutline,
				Size:    SizeSm,
			}).Clicked() {
				w.libraryDetailOpen = false
				w.libraryTabIdx = libraryTabShelves
				if w.handler.OnLibraryAccountTabEnter != nil {
					w.handler.OnLibraryAccountTabEnter()
				}
			}
			return
		}

		opts := make([]SelectOption, 0, len(shelves))
		for _, sh := range shelves {
			opts = append(opts, SelectOption{ID: sh.ID, Label: sh.Name})
		}
		myui.Row(c).Grow(1).MinWidth(180).AlignItems(myui.Center).Gap(8).Children(func() {
			myui.Text(c, "收藏到").FontSize(12).TextColor(tk.MutedForeground).SingleLine().Shrink(0)
			uiSelect(c, "lib-detail-shelf-select", &w.libraryDetailShelfID, opts, "选择书架").
				Grow(1).MinWidth(160).Label("目标书架")
		})
		if uiButton(c, "lib-detail-collect-btn", "收藏到书架", ButtonOpts{
			Variant:  BtnPrimary,
			Size:     SizeSm,
			Disabled: w.libraryDetailShelfID == "" || w.state.LibraryActionLoading,
			Loading:  w.state.LibraryActionLoading,
		}).Clicked() && w.handler.OnLibraryAddShelfBook != nil {
			w.handler.OnLibraryAddShelfBook(w.libraryDetailShelfID, bookRefcode)
		}
	})
}

func (w *mainWindow) paintLibraryHoldingsTable(c *myui.Context, holdings []model.LibraryHolding) {
	tk := tokens(c)
	uiDataTable(c, DataTableSpec{
		Key: "lib-detail-holdings-table",
		Columns: []DataTableColumn{
			{Title: "分馆与架位", Flex: 1, MinWidth: 140},
			{Title: "索书号 / 条码", Width: 156},
			{Title: "状态", Width: 168, Align: myui.End},
		},
		RowCount:  len(holdings),
		RowHeight: 54,
		MinTableW: 464,
		RenderCell: func(row, col int) {
			h := holdings[row]
			switch col {
			case 0:
				myui.Column(c).FillWidth().MinWidth(0).Gap(2).Children(func() {
					branch := mainTextOr(h.BranchName, "未知分馆")
					myui.Text(c, branch).FontSize(13).FontWeight(500).TextColor(tk.Foreground).
						MinWidth(0).SingleLine().Ellipsis("…").Tooltip(branch)
					sub := make([]string, 0, 2)
					if strings.TrimSpace(h.ShelfNo) != "" {
						sub = append(sub, "架位 "+h.ShelfNo)
					}
					if strings.TrimSpace(h.DocType) != "" {
						sub = append(sub, h.DocType)
					}
					if len(sub) > 0 {
						subLine := strings.Join(sub, " · ")
						myui.Text(c, subLine).FontSize(11).TextColor(tk.MutedForeground).
							MinWidth(0).SingleLine().Ellipsis("…").Tooltip(subLine)
					}
				})
			case 1:
				myui.Column(c).FillWidth().MinWidth(0).Gap(2).Children(func() {
					callNo := mainTextOr(h.CallNo, "—")
					myui.Text(c, callNo).FontSize(12).TextColor(tk.Foreground).
						FontFeatures("tnum").MinWidth(0).SingleLine().Ellipsis("…").Tooltip(callNo)
					sub := make([]string, 0, 2)
					if strings.TrimSpace(h.Barcode) != "" {
						sub = append(sub, "条码 "+h.Barcode)
					}
					if strings.TrimSpace(h.MagazineNo) != "" {
						sub = append(sub, "刊期 "+h.MagazineNo)
					}
					if len(sub) > 0 {
						subLine := strings.Join(sub, " · ")
						myui.Text(c, subLine).FontSize(11).TextColor(tk.MutedForeground).
							FontFeatures("tnum").MinWidth(0).SingleLine().Ellipsis("…").Tooltip(subLine)
					}
				})
			case 2:
				badgeLabel, noteLabel := splitLibraryHoldingStatus(h)
				myui.Column(c).FillWidth().MinWidth(0).AlignItems(myui.End).Gap(2).Children(func() {
					if h.Available {
						uiBadge(c, badgeLabel, ToneSuccess, true)
					} else {
						uiBadge(c, badgeLabel, ToneDefault)
					}
					if noteLabel != "" {
						myui.Text(c, noteLabel).FontSize(11).TextColor(tk.MutedForeground).
							MaxWidth(164).SingleLine().Ellipsis("…").TextAlign(myui.End).Tooltip(noteLabel)
					}
				})
			}
		},
	})
}

// splitLibraryHoldingStatus 将复本状态拆为核心短态徽章与补充说明副行，避免长状态挤在窄徽章内被截断。
func splitLibraryHoldingStatus(h model.LibraryHolding) (badge, note string) {
	rawState := strings.TrimSpace(h.State)
	rawCirc := strings.TrimSpace(h.Circulation)

	notes := make([]string, 0, 2)
	core := rawState
	for _, pair := range [][2]string{{"（", "）"}, {"(", ")"}} {
		if idx := strings.Index(core, pair[0]); idx > 0 {
			extra := strings.TrimSpace(core[idx:])
			extra = strings.TrimPrefix(extra, pair[0])
			extra = strings.TrimSuffix(extra, pair[1])
			extra = strings.TrimSpace(extra)
			if extra != "" {
				notes = append(notes, extra)
			}
			core = strings.TrimSpace(core[:idx])
			break
		}
	}
	if rawCirc != "" && rawCirc != rawState && rawCirc != core {
		notes = append(notes, rawCirc)
	}
	if core == "" {
		if h.Available {
			core = "可借"
		} else {
			core = "暂不可借"
		}
	}
	return core, strings.Join(notes, " · ")
}

func (w *mainWindow) paintLibraryShelfFormDialog(c *myui.Context) {
	if !w.libraryShelfDialogOpen {
		return
	}
	tk := tokens(c)
	isEdit := w.libraryShelfEditID != ""
	dialogTitle := "新建书架"
	dialogDesc := "创建一个个人收藏书架，用于整理感兴趣的馆藏书目"
	submitLabel := "创建"
	if isEdit {
		dialogTitle = "编辑书架"
		dialogDesc = "修改书架名称与备注信息"
		submitLabel = "保存"
	}

	uiDialog(c, &w.libraryShelfDialogOpen, DialogSpec{
		Key:         "library-shelf-form-dialog",
		Title:       dialogTitle,
		Description: dialogDesc,
		Width:       440,
		Body: func() {
			uiFieldGroup(c).Children(func() {
				uiField(c, "书架名称", "", func() {
					input := uiInput(c, "lib-shelf-name", &w.libraryShelfNameInput, InputOpts{
						Placeholder: "请输入书架名称",
						Invalid:     strings.TrimSpace(w.libraryShelfFormErr) != "",
					}).FillWidth().Label("书架名称")
					if input.Changed() && strings.TrimSpace(w.libraryShelfFormErr) != "" {
						w.libraryShelfFormErr = ""
					}
				})

				uiField(c, "备注（可选）", "", func() {
					uiInput(c, "lib-shelf-remark", &w.libraryShelfRemarkInput, InputOpts{
						Placeholder: "可留空",
					}).FillWidth().Label("书架备注")
				})

				if strings.TrimSpace(w.libraryShelfFormErr) != "" {
					myui.Text(c, w.libraryShelfFormErr).FontSize(12).TextColor(tk.Destructive)
				}
			})
		},
		Footer: func() {
			if uiButton(c, "lib-shelf-cancel", "取消", ButtonOpts{
				Variant: BtnOutline,
				Size:    SizeMd,
			}).Clicked() {
				w.libraryShelfDialogOpen = false
			}
			if uiButton(c, "lib-shelf-submit", submitLabel, ButtonOpts{
				Variant: BtnPrimary,
				Size:    SizeMd,
			}).Clicked() {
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
		},
	})
}

func (w *mainWindow) paintLibraryConfirmDialog(c *myui.Context) {
	if !w.libraryConfirmOpen {
		return
	}
	confirmLabel := mainTextOr(w.libraryConfirmBtnLabel, "确认")
	destructive := strings.Contains(confirmLabel, "删除") || strings.Contains(w.libraryConfirmTitle, "删除")
	fn := w.libraryConfirmAction

	uiConfirmDialog(c, &w.libraryConfirmOpen, ConfirmDialogSpec{
		Key:          "library-confirm-dialog",
		Title:        mainTextOr(w.libraryConfirmTitle, "请确认"),
		Description:  w.libraryConfirmBody,
		ConfirmLabel: confirmLabel,
		CancelLabel:  "取消",
		Destructive:  destructive,
		Busy:         w.state.LibraryActionLoading,
		OnConfirm: func() {
			w.libraryConfirmOpen = false
			w.libraryConfirmAction = nil
			if fn != nil {
				fn()
			}
		},
	})
	if !w.libraryConfirmOpen {
		w.libraryConfirmAction = nil
	}
}
