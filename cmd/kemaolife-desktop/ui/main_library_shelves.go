//go:build windows || darwin || linux

package ui

import (
	"strconv"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core/model"
	myui "github.com/egoist/mygo/ui"
)

func (w *mainWindow) paintLibraryShelvesTab(c *myui.Context) {
	tk := tokens(c)

	myui.Column(c).Grow(1).Height(0).FillWidth().Padding(0, 24, 18, 24).Gap(10).Children(func() {
		if !w.state.LibraryConfigured && !w.state.HasLibraryShelves {
			w.paintLibraryNotConfiguredCard(c, "个人书架与收藏书目")
			return
		}

		if !w.state.HasLibraryShelves {
			uiCard(c).Grow(1).FillWidth().Children(func() {
				myui.Column(c).Fill().Center().Padding(24).Children(func() {
					if !w.state.LibrarySyncLoading {
						uiEmptyState(
							c,
							mainIcons.bookmark,
							"尚未同步个人书架",
							"点击右上角「刷新」同步个人书架与收藏书目",
							nil,
						)
					}
				})
			})
			return
		}

		shelves := w.state.LibraryShelvesReport.Shelves
		if len(shelves) == 0 {
			uiCard(c).Grow(1).FillWidth().Children(func() {
				myui.Column(c).Fill().Center().Padding(24).Children(func() {
					uiEmptyState(
						c,
						mainIcons.bookmark,
						"还没有个人书架",
						"点击右上角「新建书架」创建你的第一个收藏书架",
						func() {
							if uiButton(c, "library-empty-new-shelf", "新建书架", ButtonOpts{
								Variant:  BtnPrimary,
								Size:     SizeMd,
								Icon:     mainIcons.plus,
								Disabled: w.state.LibraryActionLoading,
							}).Clicked() {
								w.openLibraryCreateShelfDialog()
							}
						},
					)
				})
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

		// 响应式左栏宽度：<1040px 收窄至 208px，宽屏 240px。
		leftW := float32(240)
		if winW, _ := c.Size(); winW > 0 && winW < 1040 {
			leftW = 208
		}

		// 单一外框 Master-Detail 双栏：仅 1 条竖 Separator 分隔，消除三层嵌套边框。
		shelvesBox := myui.Row(c).Grow(1).Height(0).FillWidth().Radius(radiusLg).
			Background(tk.Card).Border(1, tk.CardRing).Clip().AlignItems(myui.Stretch)
		applyCardElevation(shelvesBox, tk)
		shelvesBox.Children(func() {
			// 左栏：个人书架扁平列表。
			myui.Column(c).Width(leftW).Shrink(0).FillHeight().Children(func() {
				myui.Row(c).Shrink(0).FillWidth().Height(40).Padding(0, 12).
					Background(tk.TableHeader).AlignItems(myui.Center).Gap(6).Children(func() {
					myui.Icon(c, mainIcons.bookmark).FontSize(14).TextColor(tk.Foreground).Shrink(0)
					myui.Text(c, "个人书架").FontSize(13).FontWeight(600).TextColor(tk.Foreground).
						Grow(1).MinWidth(0).SingleLine()
					uiBadge(c, strconv.Itoa(len(shelves))+" 个", ToneDefault)
				})
				uiSeparator(c)

				myui.Scroll(c.Key("library-shelves-list")).Grow(1).Height(0).FillWidth().
					TrackScroll(&w.libraryShelfListScroll).Padding(6).Gap(2).Children(func() {
					for _, sh := range shelves {
						sh := sh
						w.paintLibraryShelfItem(c, sh)
					}
				})
			})

			uiSeparator(c, true)

			// 右栏：双行弹性头部（根治长书架名被按钮挤成 4 窄行）+ 无外框扁平 border-b 书目表。
			myui.Column(c).Grow(1).MinWidth(0).FillHeight().Children(func() {
				shelfName := mainTextOr(selectedShelf.Name, "未命名书架")
				myui.Column(c).Shrink(0).FillWidth().Padding(14, 18, 12, 18).Gap(8).Children(func() {
					// 上行：书架标题占满宽（最多 2 行 + Ellipsis + Tooltip）+ 计数 Badge。
					myui.Row(c).FillWidth().AlignItems(myui.Start).Gap(8).Children(func() {
						myui.Text(c, shelfName).FontSize(16).FontWeight(600).TextColor(tk.Foreground).
							Grow(1).MinWidth(0).MaxLines(2).Ellipsis("…").Tooltip(shelfName)
						uiBadge(c, strconv.Itoa(len(selectedShelf.Items))+" 本", ToneOutline)
					})

					// 下行：创建日期/备注 + 右侧操作按钮，不挤压上行标题。
					myui.Row(c).FillWidth().Wrap().AlignItems(myui.Center).Gap(8).Children(func() {
						var sub []string
						if strings.TrimSpace(selectedShelf.CreatedAt) != "" {
							sub = append(sub, "创建于 "+selectedShelf.CreatedAt)
						}
						if strings.TrimSpace(selectedShelf.Remark) != "" {
							sub = append(sub, selectedShelf.Remark)
						}
						if len(sub) > 0 {
							subLine := strings.Join(sub, " · ")
							myui.Text(c, subLine).FontSize(12).TextColor(tk.MutedForeground).
								FontFeatures("tnum").Grow(1).MinWidth(100).SingleLine().Ellipsis("…").Tooltip(subLine)
						} else {
							myui.Spacer(c)
						}

						myui.Row(c).Shrink(0).AlignItems(myui.Center).Gap(6).Children(func() {
							if uiButton(c, "shelf-edit-btn", "编辑书架", ButtonOpts{
								Variant:  BtnOutline,
								Size:     SizeSm,
								Icon:     mainIcons.edit,
								Disabled: w.state.LibraryActionLoading,
							}).Clicked() {
								w.openLibraryEditShelfDialog(selectedShelf)
							}

							if uiButton(c, "shelf-delete-btn", "删除书架", ButtonOpts{
								Variant:  BtnDestructive,
								Size:     SizeSm,
								Icon:     mainIcons.trash,
								Disabled: w.state.LibraryActionLoading,
							}).Clicked() {
								sid := selectedShelf.ID
								w.openLibraryConfirm(
									"确认删除书架",
									"确定要删除书架「"+shelfName+"」吗？删除后该书架内的收藏列表将被移除且不可恢复。",
									"确认删除",
									func() {
										if w.handler.OnLibraryDeleteShelf != nil {
											w.handler.OnLibraryDeleteShelf(sid)
										}
									},
								)
							}
						})
					})
				})
				uiSeparator(c)

				if len(selectedShelf.Items) == 0 {
					myui.Column(c).Grow(1).FillWidth().Center().Padding(24).Children(func() {
						uiEmptyState(
							c,
							mainIcons.bookOpen,
							"该书架暂无收藏图书",
							"在「找书」中点击任意图书打开详情即可收藏到此书架",
							nil,
						)
					})
					return
				}

				w.paintLibraryShelfBooksTable(c, selectedShelf.ID, selectedShelf.Items)
			})
		})
	})
}

func (w *mainWindow) paintLibraryShelfItem(c *myui.Context, sh model.LibraryShelf) {
	tk := tokens(c)
	active := w.librarySelectedShelfID == sh.ID
	name := mainTextOr(sh.Name, "未命名书架")

	btn := myui.ButtonBase(c.Key("shelf-item-"+sh.ID)).FillWidth().Padding(8, 10, 8, 6).Gap(8).Radius(radiusSm).
		AlignItems(myui.Center).Justify(myui.Start).Label(name).Tooltip(name)
	switch {
	case btn.Pressed():
		btn.Background(tk.AccentPressed)
	case active:
		btn.Background(tk.Accent)
	case btn.Hovered():
		btn.Background(tk.TableRowHover)
	}

	btn.Children(func() {
		indColor := myui.Transparent
		if active {
			indColor = tk.Primary
		}
		myui.Box(c).Width(3).Height(18).Radius(2).Background(indColor).Shrink(0)
		myui.Column(c).Grow(1).MinWidth(0).Gap(2).Children(func() {
			lbl := myui.Text(c, name).FontSize(13).TextColor(tk.Foreground).
				MinWidth(0).SingleLine().Ellipsis("…")
			if active {
				lbl.FontWeight(600)
			}
			if strings.TrimSpace(sh.Remark) != "" {
				myui.Text(c, sh.Remark).FontSize(11).TextColor(tk.MutedForeground).
					MinWidth(0).SingleLine().Ellipsis("…")
			}
		})
		uiBadge(c, strconv.Itoa(len(sh.Items)), ToneDefault)
	})

	if btn.Clicked() {
		w.librarySelectedShelfID = sh.ID
		w.libraryShelfBooksScroll.Y = 0
	}
}

func (w *mainWindow) paintLibraryShelfBooksTable(c *myui.Context, shelfID string, items []model.LibraryShelfItem) {
	tk := tokens(c)
	myui.Scroll(c.Key("library-shelf-books")).Grow(1).Height(0).FillWidth().
		TrackScroll(&w.libraryShelfBooksScroll).Children(func() {
		uiDataTable(c, DataTableSpec{
			Key: "shelf-books-table-" + shelfID,
			Columns: []DataTableColumn{
				{Title: "书名", Flex: 1, MinWidth: 160},
				{Title: "索书号", Width: 108},
				{Title: "操作", Width: 64, Align: myui.End},
			},
			RowCount:   len(items),
			RowHeight:  54,
			MinTableW:  0,
			Borderless: true,
			RenderCell: func(row, col int) {
				item := items[row]
				title := mainTextOr(item.Title, "未命名图书")
				switch col {
				case 0:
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
					pubLine := strings.Join(pubMeta, " · ")

					renderBookInfo := func() {
						myui.Column(c).FillWidth().MinWidth(0).Gap(2).Children(func() {
							myui.Text(c, title).FontSize(13).FontWeight(500).TextColor(tk.Foreground).
								FillWidth().MinWidth(0).SingleLine().Ellipsis("…").Tooltip(title)
							if pubLine != "" {
								myui.Text(c, pubLine).FontSize(11).TextColor(tk.MutedForeground).
									FillWidth().MinWidth(0).SingleLine().Ellipsis("…").Tooltip(pubLine)
							}
						})
					}

					if strings.TrimSpace(item.BookRefcode) != "" {
						titleBtn := myui.ButtonBase(c.Key("shelf-book-open-"+item.ItemID+"-"+strconv.Itoa(row))).
							FillWidth().MinWidth(0).Shrink(1).Radius(radiusXs).Padding(2, 4).
							AlignItems(myui.Stretch).Justify(myui.Start).Label(title)
						if titleBtn.Hovered() {
							titleBtn.Background(tk.Accent)
						}
						titleBtn.Children(renderBookInfo)
						if titleBtn.Clicked() {
							w.openLibraryDetail(item.BookRefcode, title, "")
						}
					} else {
						renderBookInfo()
					}
				case 1:
					uiTableCellText(c, mainTextOr(item.CallNo, "—"), true, true)
				case 2:
					if uiButton(c, "shelf-book-rm-"+item.ItemID+"-"+strconv.Itoa(row), "移出", ButtonOpts{
						Variant:  BtnGhost,
						Size:     SizeSm,
						Disabled: w.state.LibraryActionLoading,
					}).Clicked() && w.handler.OnLibraryRemoveShelfBook != nil {
						w.handler.OnLibraryRemoveShelfBook(shelfID, item.ItemID)
					}
				}
			},
		})
	})
}
