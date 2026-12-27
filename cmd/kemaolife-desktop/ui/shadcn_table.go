//go:build windows || darwin || linux

package ui

import (
	myui "github.com/egoist/mygo/ui"
)

// DataTableColumn 定义 shadcn Data Table 列约束。
type DataTableColumn struct {
	Title    string
	Width    float32
	MinWidth float32
	Flex     float32
	Align    myui.Align
}

// DataTableSpec 定义 shadcn Data Table 渲染契约。
type DataTableSpec struct {
	Key        any
	Columns    []DataTableColumn
	RowCount   int
	RowHeight  float32
	MinTableW  float32
	Borderless bool
	Toolbar    func()
	RenderCell func(row, col int)
	OnRowClick func(row int)
	Footer     func()
	Empty      func()
}

type tableRowKey struct {
	table any
	row   int
}

type tableScrollKey struct {
	table any
	kind  string
}

// uiDataTable 渲染标准 shadcn Data Table：
// 可选 Toolbar + 单外框 rounded-md border + 36px TableHeader 表头 + 扁平 border-b 行 + 可选 Footer。
// 当 MinTableW 大于可用宽度时自动启用 ScrollHorizontal，杜绝文字压扁或溢出。
func uiDataTable(c *myui.Context, spec DataTableSpec) {
	tk := tokens(c)
	rowH := spec.RowHeight
	if rowH <= 0 {
		rowH = 44
	}

	tracks := make([]myui.Track, len(spec.Columns))
	for i, col := range spec.Columns {
		switch {
		case col.Flex > 0:
			tr := myui.Fr(col.Flex)
			if col.MinWidth > 0 {
				tr = tr.Min(col.MinWidth)
			}
			tracks[i] = tr
		case col.Width > 0:
			tracks[i] = myui.Fixed(col.Width)
		case col.MinWidth > 0:
			tracks[i] = myui.Fr(1).Min(col.MinWidth)
		default:
			tracks[i] = myui.Fr(1)
		}
	}

	myui.Column(c).FillWidth().Gap(10).Children(func() {
		if spec.Toolbar != nil {
			spec.Toolbar()
		}

		// 单外框表格容器；Borderless 为 true 时省略外框圆角，适合 Master-Detail 内嵌。
		tableBox := myui.Column(c.Key(tableScrollKey{table: spec.Key, kind: "box"})).
			FillWidth().Background(tk.Card).Clip()
		if !spec.Borderless {
			tableBox.Radius(radiusLg).Border(1, tk.CardRing)
			applyCardElevation(tableBox, tk)
		}
		innerW := tableBox.LayoutBounds().W
		if !spec.Borderless && innerW > 2 {
			innerW -= 2
		}
		// 仅在实际可用宽度明确小于 MinTableW 时启用横向滚动，并锁死精确宽度 Width(MinTableW)，
		// 防止 ScrollHorizontal 的无界约束导致表格右侧留空或 Fr 列失控挤出右侧列。
		needHScroll := spec.MinTableW > 0 && innerW > 0 && innerW < spec.MinTableW

		tableBox.Children(func() {
			renderInner := func() {
				// 36px 表头
				myui.Grid(c).FillWidth().Height(36).Padding(0, 12).Gap(12).
					ColumnTracks(tracks...).AlignItems(myui.Center).
					Background(tk.TableHeader).BorderWidth(0, 0, 1, 0).BorderColor(tk.Border).
					Children(func() {
						for _, col := range spec.Columns {
							myui.Row(c).FillWidth().MinWidth(0).AlignItems(myui.Center).
								Justify(col.Align).Children(func() {
								txt := myui.Text(c, col.Title).FontSize(12).FontWeight(500).
									TextColor(tk.MutedForeground).SingleLine().Ellipsis("…")
								if col.Align != 0 {
									txt.TextAlign(col.Align)
								}
							})
						}
					})

				// 数据行或空态
				if spec.RowCount <= 0 {
					if spec.Empty != nil {
						spec.Empty()
					} else {
						myui.Row(c).FillWidth().Padding(24, 16).Center().Children(func() {
							myui.Text(c, "暂无数据").FontSize(13).TextColor(tk.MutedForeground)
						})
					}
					return
				}

				for row := 0; row < spec.RowCount; row++ {
					row := row
					hasBottomBorder := row < spec.RowCount-1 || spec.Footer != nil

					renderCells := func() {
						for colIdx, col := range spec.Columns {
							colIdx := colIdx
							// 每个单元格固定包装为单个 Grid 子元素并约束 MinWidth(0)+Clip，
							// 避免 RenderCell 多节点或超长文本破坏列对齐与侵占邻列。
							myui.Row(c).FillWidth().MinWidth(0).AlignItems(myui.Center).
								Justify(col.Align).Clip().Children(func() {
								if spec.RenderCell != nil {
									spec.RenderCell(row, colIdx)
								}
							})
						}
					}

					if spec.OnRowClick != nil {
						btn := myui.ButtonBase(c.Key(tableRowKey{table: spec.Key, row: row})).
							FillWidth().MinHeight(rowH).Padding(0).Radius(0).
							AlignItems(myui.Stretch).Justify(myui.Start).
							FocusRing(true).FocusRingColor(tk.Ring.Alpha(0.30)).FocusRingOffset(-1)
						if hasBottomBorder {
							btn.BorderWidth(0, 0, 1, 0).BorderColor(tk.Border)
						}
						switch {
						case btn.Pressed():
							btn.Background(tk.AccentPressed)
						case btn.Hovered():
							btn.Background(tk.TableRowHover)
						}
						btn.Children(func() {
							myui.Grid(c).FillWidth().MinHeight(rowH).Padding(6, 12).Gap(12).
								ColumnTracks(tracks...).AlignItems(myui.Center).Children(renderCells)
						})
						if btn.Clicked() {
							spec.OnRowClick(row)
						}
					} else {
						el := myui.Grid(c.Key(tableRowKey{table: spec.Key, row: row})).
							FillWidth().MinHeight(rowH).Padding(6, 12).Gap(12).
							ColumnTracks(tracks...).AlignItems(myui.Center)
						if hasBottomBorder {
							el.BorderWidth(0, 0, 1, 0).BorderColor(tk.Border)
						}
						if el.Hovered() {
							el.Background(tk.TableRowHover)
						}
						el.Children(renderCells)
					}
				}
			}

			if needHScroll {
				myui.ScrollHorizontal(c.Key(tableScrollKey{table: spec.Key, kind: "hscroll"})).
					FillWidth().Children(func() {
					myui.Column(c).Width(spec.MinTableW).Children(renderInner)
				})
			} else {
				myui.Column(c).FillWidth().Children(renderInner)
			}

			if spec.Footer != nil {
				myui.Row(c).FillWidth().MinHeight(38).Padding(8, 12).Gap(12).
					AlignItems(myui.Center).Background(tk.TableHeader).Children(spec.Footer)
			}
		})
	})
}

// uiTableCellText 渲染带单行省略、Tooltip 与可选等宽数字的表格单元格文本。
func uiTableCellText(c *myui.Context, text string, muted bool, tabular bool, align ...myui.Align) myui.Element {
	tk := tokens(c)
	fg := tk.Foreground
	if muted {
		fg = tk.MutedForeground
	}
	el := myui.Text(c, text).FontSize(13).TextColor(fg).
		SingleLine().Ellipsis("…").MinWidth(0)
	if tabular {
		el.FontFeatures("tnum")
	}
	if len(align) > 0 && align[0] != 0 {
		el.TextAlign(align[0])
	}
	if text != "" {
		el.Tooltip(text)
	}
	return el
}
