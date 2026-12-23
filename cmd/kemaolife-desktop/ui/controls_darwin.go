//go:build darwin

package ui

import (
	"time"

	myui "github.com/egoist/mygo/ui"
)

func macButton(c *myui.Context, key any, label string) myui.Element {
	p := mainPalette(c)
	t := c.Theme()
	btn := myui.ButtonBase(c.Key(key)).Height(28).Padding(0, 12).Gap(6).Radius(8).
		Center().Background(p.controlBg).TextColor(t.Text).Border(1, p.cardBorder)
	if btn.Pressed() {
		btn.Background(p.controlPressed)
	} else if btn.Hovered() {
		btn.Background(p.controlHover)
	}
	if label != "" {
		btn.Children(func() {
			myui.Text(c, label).FontSize(13).TextColor(t.Text).SingleLine()
		})
	}
	return btn
}

func macPrimaryButton(c *myui.Context, key any, label string) myui.Element {
	p := mainPalette(c)
	t := c.Theme()
	bg := t.Accent
	fg := t.AccentText
	if bg == myui.Transparent {
		bg = myui.Hex("#007aff")
	}
	if fg == myui.Transparent {
		fg = myui.RGB(255, 255, 255)
	}
	btn := myui.ButtonBase(c.Key(key)).Height(28).Padding(0, 14).Gap(6).Radius(8).
		Center().Background(bg).TextColor(fg)
	if btn.Pressed() {
		btn.Background(p.accentPressed)
	} else if btn.Hovered() {
		btn.Background(p.accentHover)
	}
	if label != "" {
		btn.Children(func() {
			myui.Text(c, label).FontSize(13).FontWeight(500).TextColor(fg).SingleLine()
		})
	}
	return btn
}

func macSubtleButton(c *myui.Context, key any, label string) myui.Element {
	p := mainPalette(c)
	t := c.Theme()
	btn := myui.ButtonBase(c.Key(key)).Height(28).Padding(0, 10).Gap(6).Radius(8).
		Center().TextColor(t.Text)
	if btn.Pressed() {
		btn.Background(p.navPressed)
	} else if btn.Hovered() {
		btn.Background(p.navHover)
	}
	if label != "" {
		btn.Children(func() {
			myui.Text(c, label).FontSize(13).TextColor(t.Text).SingleLine()
		})
	}
	return btn
}

func macIconButton(c *myui.Context, key any, icon *myui.SVG, label string, subtle bool) myui.Element {
	p := mainPalette(c)
	t := c.Theme()
	btn := myui.ButtonBase(c.Key(key)).Size(28, 28).Radius(8).Center().Label(label).Tooltip(label)
	if !subtle {
		btn.Background(p.controlBg).Border(1, p.cardBorder)
		if btn.Pressed() {
			btn.Background(p.controlPressed)
		} else if btn.Hovered() {
			btn.Background(p.controlHover)
		}
	} else if btn.Pressed() {
		btn.Background(p.navPressed)
	} else if btn.Hovered() {
		btn.Background(p.navHover)
	}
	btn.Children(func() {
		myui.Icon(c, icon).FontSize(15).TextColor(t.Text)
	})
	return btn
}

func macTextInput(c *myui.Context, key any, value *string) myui.Element {
	p := mainPalette(c)
	in := myui.TextInputBase(c.Key(key), value).Height(28).Padding(5, 10).Radius(8).
		Background(p.inputBg).Border(1, p.inputBorder)
	if in.Focused() {
		in.Background(p.inputFocus).Border(1, c.Theme().Accent)
	} else if in.Hovered() {
		in.Background(p.inputHover)
	}
	return in
}

func macSwitch(c *myui.Context, key any, on *bool, label string) myui.Element {
	t := c.Theme()
	sw := myui.SwitchBase(c.Key(key), on).Size(42, 24).Radius(12).Label(label)
	pos := sw.Animate("knob", boolFloat(*on), 140*time.Millisecond)
	offBg := myui.RGBA(120, 120, 128, 0.32)
	if t.Dark {
		offBg = myui.RGBA(120, 120, 128, 0.36)
	}
	onBg := t.Accent
	if sw.Pressed() {
		onBg = t.AccentPressed
	}
	sw.Background(offBg.Mix(onBg, pos))
	knob := myui.RGB(255, 255, 255)
	sw.Draw(func(pt *myui.Painter, r myui.Rect) {
		diameter := float32(20)
		pad := (r.H - diameter) / 2
		x := r.X + pad + pos*(r.W-2*pad-diameter)
		y := r.Y + pad
		pt.Fill(myui.Rect{X: x, Y: y, W: diameter, H: diameter}, knob, diameter/2)
	})
	return sw
}

func macSegmented(c *myui.Context, key any, selected *int, labels ...string) myui.Element {
	p := mainPalette(c)
	t := c.Theme()
	parts := myui.SegmentedBase(c.Key(key), selected, len(labels))
	track := parts.Track
	track.AlignItems(myui.Stretch).Padding(2).Gap(2).Radius(8).
		Background(p.cardSubtle).Border(1, p.hairline)

	track.Children(func() {
		for i, label := range labels {
			active := *selected == i
			seg := parts.Segment(i).Height(24).Padding(0, 12).Radius(8)
			fg := t.TextMuted
			if active {
				fg = t.Text
				seg.Background(p.card).Shadow(0, 1, 2, 0, p.cardShadow)
			} else if seg.Pressed() {
				seg.Background(p.navPressed)
				fg = t.Text
			} else if seg.Hovered() {
				seg.Background(p.navHover)
				fg = t.Text
			}
			seg.Children(func() {
				lbl := myui.Text(c, label).FontSize(12).TextColor(fg).SingleLine()
				if active {
					lbl.FontWeight(600)
				}
			})
		}
	})
	return track
}

func boolFloat(b bool) float32 {
	if b {
		return 1
	}
	return 0
}

type macOption struct {
	ID    string
	Label string
}

func macSelect(c *myui.Context, key any, selected *string, options []macOption, placeholder string) myui.Element {
	p := mainPalette(c)
	t := c.Theme()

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
	sel.Trigger.Height(28).Padding(0, 10).Gap(8).Radius(8).
		AlignItems(myui.Center).Justify(myui.SpaceBetween).
		Background(p.controlBg).Border(1, p.cardBorder)
	if sel.Trigger.Pressed() {
		sel.Trigger.Background(p.controlPressed)
	} else if sel.Trigger.Hovered() || sel.Open() {
		sel.Trigger.Background(p.controlHover)
	}
	sel.Trigger.Children(func() {
		fg := t.Text
		if !hasChoice {
			fg = t.TextMuted
		}
		myui.Text(c, display).FontSize(13).TextColor(fg).SingleLine().Grow(1).MinWidth(0)
		myui.Icon(c, mainIcons.chevronDown).FontSize(13).TextColor(t.TextMuted).Shrink(0)
	})

	sel.Popup(func(panel myui.Element) {
		panel.Padding(4).Radius(10).Background(t.Surface).Border(1, p.cardBorder).
			Shadow(0, 10, 28, 0, myui.RGBA(0, 0, 0, 0.22)).MinWidth(160)
		renderItems := func() {
			for _, opt := range options {
				opt := opt
				active := *selected == opt.ID
				item := sel.Item(opt.ID).FillWidth().Height(28).Padding(0, 10).Gap(8).Radius(8).
					AlignItems(myui.Center).Justify(myui.Start)
				switch {
				case item.Highlighted():
					item.Background(p.navHover)
				case active:
					item.Background(p.navActive)
				}
				item.Children(func() {
					lbl := myui.Text(c, opt.Label).FontSize(13).TextColor(t.Text).SingleLine()
					if active {
						lbl.FontWeight(600)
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
