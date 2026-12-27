//go:build windows || darwin || linux

package ui

import (
	myui "github.com/egoist/mygo/ui"
)

// DialogSpec 配置统一的 shadcn/ui 对话框。
// Footer 为 nil 时默认渲染右对齐的「关闭」按钮。
type DialogSpec struct {
	Key         any
	Title       string
	Description string
	Width       float32
	MaxHeight   float32
	Body        func()
	Footer      func()
}

// uiDialog 基于 MyGo DialogBase 渲染纯 Popover 实色浮层弹窗（无灰底 Footer 带与重分隔线）。
// 高度自动按当前窗口高度 - 160 钳制，防止 640px 窗口裁切。
func uiDialog(c *myui.Context, open *bool, spec DialogSpec) {
	if open == nil || !*open {
		return
	}
	tk := tokens(c)
	winW, winH := c.Size()

	width := spec.Width
	if width <= 0 {
		width = 520
	}
	if winW > 0 && width > winW-48 {
		width = winW - 48
	}

	maxH := winH - 160
	if winH <= 0 || maxH < 240 {
		maxH = 480
	}
	if spec.MaxHeight > 0 && spec.MaxHeight < maxH {
		maxH = spec.MaxHeight
	}

	myui.DialogBase(c.Key(spec.Key), open, func(backdrop, panel myui.Element) {
		backdrop.Background(tk.Backdrop).Padding(24)
		panel.Width(width).MaxHeight(maxH).Radius(radiusXl).Background(tk.Popover).
			Border(1, tk.CardRing).Clip()
		applyOverlayElevation(panel, tk)

		myui.Column(c).FillWidth().Padding(22, 26).Gap(16).Children(func() {
			// 顶栏：标题 + 可选描述 + 右上角 ghost 关闭按钮
			myui.Row(c).FillWidth().Gap(12).AlignItems(myui.Start).Children(func() {
				myui.Column(c).Grow(1).MinWidth(0).Gap(4).Children(func() {
					myui.Text(c, spec.Title).FontSize(16).FontWeight(600).TextColor(tk.Foreground)
					if spec.Description != "" {
						myui.Text(c, spec.Description).FontSize(12).TextColor(tk.MutedForeground)
					}
				})
				if uiIconButton(c, struct {
					k any
					s string
				}{spec.Key, "close"}, mainIcons.close, "关闭", BtnGhost, SizeSm).Clicked() {
					*open = false
				}
			})

			if spec.Body != nil {
				myui.Column(c).FillWidth().Shrink(1).Gap(12).Children(spec.Body)
			}

			// Footer 透明底右对齐，与 Popover 面融为一体。
			myui.Row(c).FillWidth().Gap(8).AlignItems(myui.Center).Justify(myui.End).Children(func() {
				if spec.Footer != nil {
					spec.Footer()
					return
				}
				if uiButton(c, struct {
					k any
					s string
				}{spec.Key, "default-close"}, "关闭", ButtonOpts{
					Variant: BtnOutline,
				}).Clicked() {
					*open = false
				}
			})
		})
	})
}

// ConfirmDialogSpec 配置统一的确认对话框。
type ConfirmDialogSpec struct {
	Key          any
	Title        string
	Description  string
	ConfirmLabel string
	CancelLabel  string
	Destructive  bool
	Busy         bool
	OnConfirm    func()
}

// uiConfirmDialog 基于 uiDialog 渲染确认/危险操作弹窗。
func uiConfirmDialog(c *myui.Context, open *bool, spec ConfirmDialogSpec) {
	cancelLabel := spec.CancelLabel
	if cancelLabel == "" {
		cancelLabel = "取消"
	}
	confirmLabel := spec.ConfirmLabel
	if confirmLabel == "" {
		confirmLabel = "确认"
	}
	variant := BtnPrimary
	if spec.Destructive {
		variant = BtnDestructive
	}

	uiDialog(c, open, DialogSpec{
		Key:         spec.Key,
		Title:       spec.Title,
		Description: spec.Description,
		Width:       420,
		Footer: func() {
			if uiButton(c, struct {
				k any
				s string
			}{spec.Key, "cancel"}, cancelLabel, ButtonOpts{
				Variant:  BtnOutline,
				Disabled: spec.Busy,
			}).Clicked() {
				*open = false
			}
			if uiButton(c, struct {
				k any
				s string
			}{spec.Key, "confirm"}, confirmLabel, ButtonOpts{
				Variant:  variant,
				Loading:  spec.Busy,
				Disabled: spec.Busy,
			}).Clicked() && spec.OnConfirm != nil {
				spec.OnConfirm()
			}
		},
	})
}

// uiDetailMetaGrid 以无嵌套外框的扁平双列网格渲染只读元数据键值对。
func uiDetailMetaGrid(c *myui.Context, pairs [][2]string) {
	if len(pairs) == 0 {
		return
	}
	tk := tokens(c)
	myui.Column(c).FillWidth().Gap(0).Children(func() {
		for i := 0; i < len(pairs); i += 2 {
			row := myui.Row(c).FillWidth().Padding(8, 0).Gap(16).AlignItems(myui.Start)
			if i+2 < len(pairs) {
				row.BorderWidth(0, 0, 1, 0).BorderColor(tk.Border)
			}
			row.Children(func() {
				for j := 0; j < 2; j++ {
					if i+j >= len(pairs) {
						myui.Box(c).Grow(1).MinWidth(0)
						continue
					}
					pair := pairs[i+j]
					myui.Column(c).Grow(1).MinWidth(0).Gap(2).Children(func() {
						myui.Text(c, pair[0]).FontSize(11).TextColor(tk.MutedForeground).SingleLine().Ellipsis("…")
						myui.Text(c, mainTextOr(pair[1], "—")).FontSize(13).FontWeight(500).
							TextColor(tk.Foreground).FontFeatures("tnum").Selectable()
					})
				}
			})
		}
	})
}

// uiDetailMetaRow 以扁平水平键值行渲染只读详情字段。
func uiDetailMetaRow(c *myui.Context, label, value string) {
	tk := tokens(c)
	myui.Row(c).FillWidth().Padding(6, 0).Gap(12).AlignItems(myui.Start).Children(func() {
		myui.Text(c, label).FontSize(12).TextColor(tk.MutedForeground).Width(84).Shrink(0)
		myui.Text(c, mainTextOr(value, "—")).FontSize(13).TextColor(tk.Foreground).
			FontFeatures("tnum").Selectable().Grow(1).MinWidth(0)
	})
}
