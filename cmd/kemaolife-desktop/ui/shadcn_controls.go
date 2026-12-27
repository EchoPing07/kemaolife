//go:build windows || darwin || linux

package ui

import (
	"time"

	myui "github.com/egoist/mygo/ui"
)

// ButtonVariant 定义 shadcn/ui 按钮语义变体。
type ButtonVariant uint8

const (
	BtnOutline ButtonVariant = iota
	BtnPrimary
	BtnSecondary
	BtnGhost
	BtnDestructive
	BtnLink
)

// ButtonSize 定义 nova 紧凑按钮尺寸。
type ButtonSize uint8

const (
	SizeMd ButtonSize = iota
	SizeSm
	SizeLg
)

// ButtonOpts 配置 uiButton 的变体、尺寸、图标与禁用/加载态。
type ButtonOpts struct {
	Variant  ButtonVariant
	Size     ButtonSize
	Icon     *myui.SVG
	Disabled bool
	Loading  bool
}

func buttonMetrics(size ButtonSize) (height, padX, fontSize, iconSize float32) {
	switch size {
	case SizeSm:
		return controlHSm, 13, 12, 13
	case SizeLg:
		return controlHLg, 20, 14, 16
	default:
		return controlHMd, 16, 13, 14
	}
}

func buttonColors(tk uiTokens, variant ButtonVariant, hovered, pressed bool) (bg, fg, border myui.Color, hasBorder bool) {
	switch variant {
	case BtnPrimary:
		bg = tk.Primary
		if pressed {
			bg = tk.PrimaryPressed
		} else if hovered {
			bg = tk.PrimaryHover
		}
		return bg, tk.PrimaryForeground, myui.Transparent, false
	case BtnSecondary:
		bg = tk.Secondary
		if pressed {
			bg = tk.SecondaryPressed
		} else if hovered {
			bg = tk.SecondaryHover
		}
		return bg, tk.SecondaryForeground, myui.Transparent, false
	case BtnGhost:
		bg = myui.Transparent
		if pressed {
			bg = tk.AccentPressed
		} else if hovered {
			bg = tk.Accent
		}
		return bg, tk.Foreground, myui.Transparent, false
	case BtnDestructive:
		bg = tk.Destructive
		if pressed || hovered {
			bg = tk.DestructiveHover
		}
		return bg, tk.DestructiveForeground, myui.Transparent, false
	case BtnLink:
		return myui.Transparent, tk.Foreground, myui.Transparent, false
	default: // BtnOutline
		bg = tk.Card
		border = tk.Border
		if pressed {
			bg = tk.AccentPressed
			border = tk.BorderStrong
		} else if hovered {
			bg = tk.Secondary
			border = tk.BorderStrong
		}
		return bg, tk.Foreground, border, true
	}
}

// uiButton 构建基于 MyGo ButtonBase 的 shadcn/ui Luma 胶囊按钮。
// Loading 为 true 时渲染 Spinner 并自动禁用点击。
func uiButton(c *myui.Context, key any, label string, opts ...ButtonOpts) myui.Element {
	var opt ButtonOpts
	if len(opts) > 0 {
		opt = opts[0]
	}
	tk := tokens(c)
	height, padX, fontSize, iconSize := buttonMetrics(opt.Size)

	btn := myui.ButtonBase(c.Key(key)).Height(height).Padding(0, padX).Gap(6).
		Radius(radiusFull).Center().Shrink(0).
		FocusRing(true).FocusRingColor(tk.Ring.Alpha(0.30)).FocusRingOffset(2)
	if opt.Variant == BtnLink {
		btn.Padding(0, 6)
	}
	disabled := opt.Disabled || opt.Loading
	if disabled {
		btn.Disabled(true)
	}

	hovered := !disabled && btn.Hovered()
	pressed := !disabled && btn.Pressed()
	bg, fg, border, hasBorder := buttonColors(tk, opt.Variant, hovered, pressed)
	btn.Background(bg).TextColor(fg)
	if opt.Variant == BtnPrimary && !disabled {
		if tk.Dark {
			btn.Shadow(0, 2, 8, -2, tk.ShadowSoft)
		} else {
			btn.Shadow(0, 1, 2, 0, myui.RGBA(9, 9, 11, 0.14)).
				Shadow(0, 4, 10, -3, myui.RGBA(9, 9, 11, 0.20))
		}
	}
	if hasBorder {
		btn.Border(1, border)
		if !disabled {
			applyControlElevation(btn, tk)
		}
	}

	if opt.Loading || opt.Icon != nil || label != "" {
		btn.Children(func() {
			if opt.Loading {
				myui.Spinner(c).Size(iconSize, iconSize).TextColor(fg).Shrink(0)
			} else if opt.Icon != nil {
				myui.Icon(c, opt.Icon).FontSize(iconSize).TextColor(fg).Shrink(0)
			}
			if label != "" {
				txt := myui.Text(c, label).FontSize(fontSize).FontWeight(500).TextColor(fg).SingleLine()
				if opt.Variant == BtnLink && (hovered || pressed) {
					txt.Underline().UnderlineOffset(2)
				}
			}
		})
	}
	return btn
}

// uiIconButton 构建基于 MyGo ButtonBase 的圆形纯图标按钮。
func uiIconButton(c *myui.Context, key any, icon *myui.SVG, tooltip string, variant ButtonVariant, size ...ButtonSize) myui.Element {
	sz := SizeMd
	if len(size) > 0 {
		sz = size[0]
	}
	tk := tokens(c)
	height, _, _, iconSize := buttonMetrics(sz)

	btn := myui.ButtonBase(c.Key(key)).Size(height, height).Radius(radiusFull).Center().Shrink(0).
		FocusRing(true).FocusRingColor(tk.Ring.Alpha(0.30)).FocusRingOffset(2)
	if tooltip != "" {
		btn.Label(tooltip).Tooltip(tooltip)
	}

	bg, fg, border, hasBorder := buttonColors(tk, variant, btn.Hovered(), btn.Pressed())
	btn.Background(bg).TextColor(fg)
	if hasBorder {
		btn.Border(1, border)
		applyControlElevation(btn, tk)
	}
	btn.Children(func() {
		myui.Icon(c, icon).FontSize(iconSize).TextColor(fg)
	})
	return btn
}

// InputOpts 配置 uiInput。
type InputOpts struct {
	Placeholder string
	Password    bool
	Disabled    bool
	Invalid     bool
	Width       float32
	Height      float32
}

// uiInput 构建基于 MyGo TextInputBase 的 Luma 柔底圆角单行输入框，支持焦点过渡、FocusRing 与 Invalid 校验态。
func uiInput(c *myui.Context, key any, value *string, opts ...InputOpts) myui.Element {
	var opt InputOpts
	if len(opts) > 0 {
		opt = opts[0]
	}
	tk := tokens(c)
	h := opt.Height
	if h <= 0 {
		h = controlHMd
	}

	in := myui.TextInputBase(c.Key(key), value).Height(h).Padding(0, 12).Radius(radiusMd).
		TextColor(tk.Foreground)
	if opt.Width > 0 {
		in.Width(opt.Width)
	}
	if opt.Placeholder != "" {
		in.Placeholder(opt.Placeholder)
	}
	if opt.Password {
		in.Password()
	}
	if opt.Disabled {
		in.Disabled(true)
	}

	bg := tk.InputBg
	borderColor := myui.Transparent
	if tk.Dark {
		borderColor = myui.RGBA(255, 255, 255, 0.06)
	}
	ringColor := tk.Ring.Alpha(0.22)
	switch {
	case opt.Invalid:
		bg = tk.Card
		borderColor = tk.Destructive
		ringColor = tk.Destructive.Alpha(0.25)
	case !opt.Disabled && in.Focused():
		bg = tk.Card
		borderColor = tk.BorderStrong
	case !opt.Disabled && in.Hovered():
		bg = tk.InputHoverBg
		borderColor = tk.Border
	}
	in.Background(bg).Border(1, borderColor).FocusRing(true).FocusRingColor(ringColor).FocusRingOffset(1)
	return in
}

// uiSearchInput 构建带前导搜索图标的 Luma 柔底胶囊搜索框。
func uiSearchInput(c *myui.Context, key any, value *string, placeholder string) (row myui.Element, input myui.Element) {
	tk := tokens(c)
	row = myui.Row(c.Key(struct {
		k any
		s string
	}{key, "search-group"})).Height(controlHMd).Padding(0, 14).Gap(8).
		Radius(radiusFull).AlignItems(myui.Center)
	row.Children(func() {
		myui.Icon(c, mainIcons.search).FontSize(14).TextColor(tk.MutedForeground).Shrink(0)
		input = myui.TextInputBase(c.Key(key), value).Grow(1).MinWidth(0).FillHeight().
			Background(myui.Transparent).TextColor(tk.Foreground).FocusRing(false)
		if placeholder != "" {
			input.Placeholder(placeholder)
		}
	})
	bg := tk.InputBg
	borderColor := myui.Transparent
	if tk.Dark {
		borderColor = myui.RGBA(255, 255, 255, 0.06)
	}
	switch {
	case input.Focused():
		bg = tk.Card
		borderColor = tk.BorderStrong
	case input.Hovered() || row.Hovered():
		bg = tk.InputHoverBg
		borderColor = tk.Border
	}
	row.Background(bg).Border(1, borderColor)
	return row, input
}

// uiSwitch 构建基于 MyGo SwitchBase 的 shadcn Luma 长胶囊滑块开关。
func uiSwitch(c *myui.Context, key any, on *bool, label string) myui.Element {
	tk := tokens(c)
	sw := myui.SwitchBase(c.Key(key), on).Size(42, 22).Radius(11).Shrink(0).
		FocusRing(true).FocusRingColor(tk.Ring.Alpha(0.30)).FocusRingOffset(2)
	if label != "" {
		sw.Label(label)
	}
	pos := sw.Animate("knob", boolFloat(*on), 160*time.Millisecond)

	offBg := tk.SecondaryHover
	onBg := tk.Primary
	if sw.Hovered() {
		onBg = tk.PrimaryHover
	}
	bg := offBg.Mix(onBg, pos)
	sw.Background(bg)

	knobOff := tk.Card
	if tk.Dark {
		knobOff = tk.Foreground
	}
	knobColor := knobOff.Mix(tk.PrimaryForeground, pos)
	shadowCol := myui.RGBA(9, 9, 11, 0.16)
	if tk.Dark {
		shadowCol = myui.RGBA(0, 0, 0, 0.40)
	}

	sw.Draw(func(pt *myui.Painter, r myui.Rect) {
		const (
			knobW float32 = 20
			knobH float32 = 16
		)
		pad := (r.H - knobH) / 2
		x := r.X + pad + pos*(r.W-2*pad-knobW)
		y := r.Y + pad
		pt.Fill(myui.Rect{X: x, Y: y + 1, W: knobW, H: knobH}, shadowCol, knobH/2)
		pt.Fill(myui.Rect{X: x, Y: y, W: knobW, H: knobH}, knobColor, knobH/2)
	})
	return sw
}

// SelectOption 定义下拉选择项。
type SelectOption struct {
	ID    string
	Label string
}

// uiSelect 构建基于 MyGo SelectBase 的 shadcn 下拉选择器，浮层为实色 Popover + 1px Border + OverlayShadow。
func uiSelect(c *myui.Context, key any, selected *string, options []SelectOption, placeholder string) myui.Element {
	tk := tokens(c)
	display := placeholder
	hasChoice := false
	for _, opt := range options {
		if opt.ID == *selected {
			display = opt.Label
			hasChoice = true
			break
		}
	}

	sel := myui.SelectBase(c.Key(key), selected)
	sel.Trigger.Height(controlHMd).Padding(0, 12).Gap(8).Radius(radiusMd).
		AlignItems(myui.Center).Justify(myui.SpaceBetween).
		FocusRing(true).FocusRingColor(tk.Ring.Alpha(0.26)).FocusRingOffset(1)
	bg := tk.InputBg
	borderColor := myui.Transparent
	if tk.Dark {
		borderColor = myui.RGBA(255, 255, 255, 0.06)
	}
	switch {
	case sel.Open():
		bg = tk.Card
		borderColor = tk.BorderStrong
	case sel.Trigger.Hovered():
		bg = tk.InputHoverBg
		borderColor = tk.Border
	}
	sel.Trigger.Background(bg).Border(1, borderColor)
	sel.Trigger.Children(func() {
		fg := tk.Foreground
		if !hasChoice {
			fg = tk.MutedForeground
		}
		txt := myui.Text(c, display).FontSize(13).TextColor(fg).SingleLine().Ellipsis("…").Grow(1).MinWidth(0)
		if display != "" {
			txt.Tooltip(display)
		}
		myui.Icon(c, mainIcons.chevronDown).FontSize(14).TextColor(tk.MutedForeground).Shrink(0)
	})

	sel.Popup(func(panel myui.Element) {
		panel.Padding(6).Radius(radiusLg).Background(tk.Popover).Border(1, tk.CardRing).MinWidth(168)
		applyOverlayElevation(panel, tk)
		renderItems := func() {
			for _, opt := range options {
				opt := opt
				active := *selected == opt.ID
				item := sel.Item(opt.ID).FillWidth().Height(32).Padding(0, 10).Gap(8).Radius(radiusSm).
					AlignItems(myui.Center).Justify(myui.SpaceBetween)
				if item.Highlighted() || active {
					item.Background(tk.Accent)
				}
				item.Children(func() {
					lbl := myui.Text(c, opt.Label).FontSize(13).TextColor(tk.Foreground).
						SingleLine().Ellipsis("…").Grow(1).MinWidth(0)
					if active {
						lbl.FontWeight(500)
						myui.Icon(c, mainIcons.check).FontSize(14).TextColor(tk.Foreground).Shrink(0)
					}
				})
			}
		}
		if len(options) > 8 {
			myui.Scroll(c.Key(struct {
				k any
				s string
			}{key, "popup-scroll"})).MaxHeight(260).FillWidth().Gap(2).Children(renderItems)
		} else {
			myui.Column(c).FillWidth().Gap(2).Children(renderItems)
		}
	})

	return sel.Trigger
}

// uiSegmented 构建基于 MyGo SegmentedBase 的 shadcn Luma 胶囊分段切换器。
func uiSegmented(c *myui.Context, key any, selected *int, labels ...string) myui.Element {
	tk := tokens(c)
	parts := myui.SegmentedBase(c.Key(key), selected, len(labels))
	track := parts.Track
	track.AlignItems(myui.Stretch).Padding(3).Gap(2).Radius(radiusFull).
		Background(tk.Muted)
	if !tk.Dark {
		track.InsetShadow(0, 1, 2, 0, myui.RGBA(9, 9, 11, 0.04))
	}

	track.Children(func() {
		for i, label := range labels {
			active := *selected == i
			seg := parts.Segment(i).Height(28).Padding(0, 12).Radius(radiusFull).Center().Shrink(0)
			fg := tk.MutedForeground
			if active {
				fg = tk.Foreground
				if tk.Dark {
					seg.Background(tk.Popover).Border(1, tk.CardRing)
				} else {
					seg.Background(tk.Card).Border(1, tk.CardRing)
				}
				applyControlElevation(seg, tk)
			} else if seg.Pressed() {
				fg = tk.Foreground
				seg.Background(tk.AccentPressed)
			} else if seg.Hovered() {
				fg = tk.Foreground
			}
			seg.Children(func() {
				lbl := myui.Text(c, label).FontSize(12).TextColor(fg).SingleLine()
				if active {
					lbl.FontWeight(500)
				}
			})
		}
	})
	return track
}

// uiTabs 构建基于 MyGo TabsBase 的 shadcn Luma 全胶囊 TabsList，返回 tabs.List。
func uiTabs(c *myui.Context, key any, selected *int, labels ...string) myui.Element {
	tk := tokens(c)
	parts := myui.TabsBase(c.Key(key), selected, len(labels))
	list := parts.List
	list.AlignItems(myui.Center).Padding(3).Gap(2).Radius(radiusFull).
		Background(tk.Muted).Shrink(0)
	if !tk.Dark {
		list.InsetShadow(0, 1, 2, 0, myui.RGBA(9, 9, 11, 0.04))
	}

	list.Children(func() {
		for i, label := range labels {
			active := *selected == i
			tab := parts.Tab(i).Height(controlHSm).Padding(0, 14).Radius(radiusFull).
				Center().Shrink(0).
				FocusRing(true).FocusRingColor(tk.Ring.Alpha(0.28)).FocusRingOffset(0)
			fg := tk.MutedForeground
			if active {
				fg = tk.Foreground
				if tk.Dark {
					tab.Background(tk.Popover).Border(1, tk.CardRing)
				} else {
					tab.Background(tk.Card).Border(1, tk.CardRing)
				}
				applyControlElevation(tab, tk)
			} else if tab.Hovered() {
				fg = tk.Foreground
			}
			tab.Children(func() {
				myui.Text(c, label).FontSize(13).FontWeight(500).TextColor(fg).SingleLine()
			})
		}
	})
	return list
}

// uiToggleChip 构建基于 MyGo ButtonBase 的多选/过滤全胶囊按钮。
func uiToggleChip(c *myui.Context, key any, label string, active bool, dangerTone ...bool) myui.Element {
	tk := tokens(c)
	danger := len(dangerTone) > 0 && dangerTone[0]
	btn := myui.ButtonBase(c.Key(key)).Height(controlHSm).Padding(0, 12).Radius(radiusFull).
		Center().Shrink(0).
		FocusRing(true).FocusRingColor(tk.Ring.Alpha(0.30)).FocusRingOffset(1)

	var bg, fg, border myui.Color
	hasBorder := false
	switch {
	case active && danger:
		bg = tk.DestructiveSoft
		border = tk.DestructiveBorder
		fg = tk.Destructive
		hasBorder = true
	case active:
		bg = tk.Primary
		fg = tk.PrimaryForeground
		if btn.Hovered() {
			bg = tk.PrimaryHover
		}
	default:
		bg = tk.Card
		border = tk.Border
		fg = tk.Foreground
		hasBorder = true
		if btn.Pressed() {
			bg = tk.AccentPressed
			border = tk.BorderStrong
		} else if btn.Hovered() {
			bg = tk.Secondary
			border = tk.BorderStrong
		}
	}

	btn.Background(bg)
	if hasBorder {
		btn.Border(1, border)
	}
	btn.Children(func() {
		lbl := myui.Text(c, label).FontSize(12).TextColor(fg).SingleLine()
		if active {
			lbl.FontWeight(500)
		}
	})
	return btn
}

// uiFieldGroup 构建 shadcn 垂直表单分组容器。
func uiFieldGroup(c *myui.Context, gap ...float32) myui.Element {
	g := float32(16)
	if len(gap) > 0 && gap[0] >= 0 {
		g = gap[0]
	}
	return myui.Column(c).FillWidth().Gap(g)
}

// uiField 构建 shadcn 垂直表单字段：FieldLabel (13px w500) + 控件 + FieldDescription (12px muted)。
func uiField(c *myui.Context, label, description string, control func()) {
	tk := tokens(c)
	myui.Column(c).FillWidth().Gap(6).Children(func() {
		if label != "" {
			myui.Text(c, label).FontSize(13).FontWeight(500).TextColor(tk.Foreground)
		}
		if control != nil {
			control()
		}
		if description != "" {
			myui.Text(c, description).FontSize(12).TextColor(tk.MutedForeground)
		}
	})
}

// uiFieldSwitch 构建带充裕内边距的 Luma 柔和开关表单行（绝不 0px 贴边），返回底层 Switch 元素。
func uiFieldSwitch(c *myui.Context, label, description string, on *bool, key any) myui.Element {
	tk := tokens(c)
	var sw myui.Element
	row := myui.Row(c).FillWidth().Padding(12, 16).Gap(16).Radius(radiusMd).
		Background(tk.Card).Border(1, tk.CardRing).AlignItems(myui.Center)
	applyCardElevation(row, tk)
	row.Children(func() {
		myui.Column(c).Grow(1).MinWidth(0).Gap(2).Children(func() {
			if label != "" {
				myui.Text(c, label).FontSize(13).FontWeight(500).TextColor(tk.Foreground)
			}
			if description != "" {
				myui.Text(c, description).FontSize(12).TextColor(tk.MutedForeground)
			}
		})
		sw = uiSwitch(c, key, on, label)
	})
	return sw
}

func boolFloat(b bool) float32 {
	if b {
		return 1
	}
	return 0
}
