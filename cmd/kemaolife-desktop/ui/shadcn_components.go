//go:build windows || darwin || linux

package ui

import (
	"strconv"
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/desktop"
	myui "github.com/egoist/mygo/ui"
)

// SemanticTone 定义徽章、提示条与进度条的语义色调。
type SemanticTone uint8

const (
	ToneDefault SemanticTone = iota
	TonePrimary
	ToneOutline
	ToneSuccess
	ToneWarning
	ToneDestructive
)

func toneColors(tk uiTokens, tone SemanticTone) (fg, bg, border myui.Color) {
	switch tone {
	case TonePrimary:
		return tk.PrimaryForeground, tk.Primary, tk.Primary
	case ToneOutline:
		return tk.Foreground, tk.Background, tk.Border
	case ToneSuccess:
		return tk.Success, tk.SuccessSoft, tk.SuccessBorder
	case ToneWarning:
		return tk.Warning, tk.WarningSoft, tk.WarningBorder
	case ToneDestructive:
		return tk.Destructive, tk.DestructiveSoft, tk.DestructiveBorder
	default: // ToneDefault
		return tk.SecondaryForeground, tk.Secondary, tk.Border
	}
}

func uiPageHeader(c *myui.Context, title, subtitle string, actions func()) {
	tk := tokens(c)
	myui.Row(c).FillWidth().AlignItems(myui.Center).Gap(16).Children(func() {
		myui.Column(c).Grow(1).MinWidth(0).Gap(2).Children(func() {
			myui.Text(c, title).FontSize(22).FontWeight(600).TextColor(tk.Foreground)
			if subtitle != "" {
				myui.Text(c, subtitle).FontSize(12).TextColor(tk.MutedForeground)
			}
		})
		if actions != nil {
			myui.Row(c).Shrink(0).AlignItems(myui.Center).Gap(8).Children(actions)
		}
	})
}

func uiBreadcrumbHeader(c *myui.Context, backKey, parentLabel, currentTitle string, onBack func(), rightActions func()) {
	tk := tokens(c)
	myui.Row(c).FillWidth().AlignItems(myui.Center).Gap(12).Children(func() {
		myui.Row(c).Grow(1).MinWidth(0).AlignItems(myui.Center).Gap(6).Children(func() {
			backBtn := uiButton(c, backKey, parentLabel, ButtonOpts{
				Variant: BtnGhost,
				Size:    SizeSm,
				Icon:    mainIcons.arrowLeft,
			}).Label("返回" + parentLabel).Tooltip("返回" + parentLabel)
			if backBtn.Clicked() && onBack != nil {
				onBack()
			}
			myui.Text(c, "/").FontSize(13).TextColor(tk.MutedForeground).Shrink(0)
			myui.Text(c, currentTitle).FontSize(16).FontWeight(600).TextColor(tk.Foreground).
				SingleLine().Ellipsis("…").Grow(1).MinWidth(0).Tooltip(currentTitle)
		})
		if rightActions != nil {
			myui.Row(c).Shrink(0).AlignItems(myui.Center).Gap(8).Children(rightActions)
		}
	})
}

func uiCard(c *myui.Context) myui.Element {
	tk := tokens(c)
	card := myui.Column(c).Padding(18, 20).Gap(12).Radius(radiusLg).
		Background(tk.Card).Border(1, tk.CardRing)
	return applyCardElevation(card, tk)
}

func uiCardCompact(c *myui.Context) myui.Element {
	tk := tokens(c)
	card := myui.Column(c).Padding(14, 16).Gap(8).Radius(radiusLg).
		Background(tk.Card).Border(1, tk.CardRing)
	return applyCardElevation(card, tk)
}

func uiCardHeader(c *myui.Context, title, description string, trailing func()) {
	tk := tokens(c)
	myui.Row(c).FillWidth().AlignItems(myui.Center).Gap(12).Children(func() {
		myui.Column(c).Grow(1).MinWidth(0).Gap(2).Children(func() {
			myui.Text(c, title).FontSize(14).FontWeight(600).TextColor(tk.Foreground).
				SingleLine().Ellipsis("…")
			if description != "" {
				myui.Text(c, description).FontSize(12).TextColor(tk.MutedForeground)
			}
		})
		if trailing != nil {
			myui.Row(c).Shrink(0).AlignItems(myui.Center).Gap(8).Children(trailing)
		}
	})
}

// uiCardFooter 构建卡片底部操作栏（顶部细分隔线，不嵌套子边框）。
func uiCardFooter(c *myui.Context) myui.Element {
	tk := tokens(c)
	return myui.Row(c).FillWidth().Padding(10, 0, 0, 0).Gap(8).
		AlignItems(myui.Center).Justify(myui.SpaceBetween).
		BorderWidth(1, 0, 0, 0).BorderColor(tk.Border)
}

// uiKpiCard 构建标准 shadcn Luma 指标卡：
// 顶行小标题 + 右上柔和图标；中行 24px semibold tnum + 紧缩字距；底行 11px muted 或无框胶囊徽章。
func uiKpiCard(c *myui.Context, title string, icon *myui.SVG, value, unit, sublabel string, badgeText string, badgeTone SemanticTone) {
	tk := tokens(c)
	card := myui.Column(c).Grow(1).MinWidth(0).Padding(16, 18).Gap(10).
		Radius(radiusLg).Background(tk.Card).Border(1, tk.CardRing)
	applyCardElevation(card, tk)
	card.Children(func() {
		myui.Row(c).FillWidth().AlignItems(myui.Center).Gap(8).Children(func() {
			myui.Text(c, title).FontSize(12).FontWeight(500).TextColor(tk.MutedForeground).
				SingleLine().Ellipsis("…").Grow(1).MinWidth(0).Tooltip(title)
			if icon != nil {
				myui.Icon(c, icon).FontSize(15).TextColor(tk.MutedForeground).Shrink(0)
			}
		})
		myui.Row(c).FillWidth().AlignItems(myui.End).Gap(4).MinWidth(0).Children(func() {
			val := mainTextOr(value, "—")
			myui.Text(c, val).FontSize(24).FontWeight(600).LetterSpacing(-0.4).TextColor(tk.Foreground).
				FontFeatures("tnum").SingleLine().Ellipsis("…").Shrink(1).MinWidth(0).Tooltip(val)
			if unit != "" {
				myui.Text(c, unit).FontSize(12).TextColor(tk.MutedForeground).
					Padding(0, 0, 3, 0).SingleLine().Shrink(0)
			}
		})
		if badgeText != "" || sublabel != "" {
			myui.Row(c).FillWidth().AlignItems(myui.Center).Gap(6).Wrap().Children(func() {
				if badgeText != "" {
					uiBadge(c, badgeText, badgeTone)
				}
				if sublabel != "" {
					myui.Text(c, sublabel).FontSize(11).TextColor(tk.MutedForeground).
						FontFeatures("tnum").SingleLine().Ellipsis("…").Tooltip(sublabel).
						Shrink(1).MinWidth(0)
				}
			})
		}
	})
}

func uiSeparator(c *myui.Context, vertical ...bool) myui.Element {
	tk := tokens(c)
	if len(vertical) > 0 && vertical[0] {
		return myui.Box(c).Width(1).FillHeight().Background(tk.Border).Shrink(0)
	}
	return myui.Box(c).Height(1).FillWidth().Background(tk.Border).Shrink(0)
}

func uiSectionTitle(c *myui.Context, title, detail string) {
	tk := tokens(c)
	myui.Row(c).FillWidth().AlignItems(myui.Center).Gap(10).Children(func() {
		myui.Text(c, title).FontSize(13).FontWeight(600).TextColor(tk.Foreground)
		myui.Spacer(c)
		if detail != "" {
			myui.Text(c, detail).FontSize(11).TextColor(tk.MutedForeground).FontFeatures("tnum")
		}
	})
}

// uiStatTile 保留供兼容，去除旧版双框嵌套。
func uiStatTile(c *myui.Context, label, value, unit, sublabel string, emphasize bool) {
	tk := tokens(c)
	tile := myui.Column(c).Grow(1).MinWidth(0).Padding(10, 12).Gap(4).Radius(radiusMd).
		Background(tk.Muted)
	tile.Children(func() {
		myui.Text(c, label).FontSize(12).TextColor(tk.MutedForeground).SingleLine().Ellipsis("…")
		myui.Row(c).AlignItems(myui.End).Gap(4).MinWidth(0).Children(func() {
			valSize := float32(18)
			if emphasize {
				valSize = 22
			}
			myui.Text(c, value).FontSize(valSize).FontWeight(600).TextColor(tk.Foreground).
				FontFeatures("tnum").SingleLine().Ellipsis("…").Shrink(1).MinWidth(0)
			if unit != "" {
				myui.Text(c, unit).FontSize(11).TextColor(tk.MutedForeground).Padding(0, 0, 2, 0).SingleLine().Shrink(0)
			}
		})
		if sublabel != "" {
			myui.Text(c, sublabel).FontSize(11).TextColor(tk.MutedForeground).
				FontFeatures("tnum").SingleLine().Ellipsis("…")
		}
	})
}

func uiBadge(c *myui.Context, label string, tone SemanticTone, withDot ...bool) {
	tk := tokens(c)
	fg, bg, border := toneColors(tk, tone)
	dot := len(withDot) > 0 && withDot[0]
	el := myui.Row(c).Padding(3, 9).Gap(5).Radius(radiusFull).MaxWidth(220).MaxWidthPercent(100).MinWidth(0).
		Background(bg).AlignItems(myui.Center).Shrink(0)
	if tone == ToneOutline {
		el.Border(1, border)
	}
	el.Children(func() {
		if dot {
			myui.Box(c).Size(6, 6).Radius(3).Background(fg).Shrink(0)
		}
		txt := myui.Text(c, label).FontSize(11).FontWeight(500).TextColor(fg).
			SingleLine().Ellipsis("…").Shrink(1).MinWidth(0)
		if label != "" {
			txt.Tooltip(label)
		}
	})
}

func uiAlert(c *myui.Context, tone SemanticTone, icon *myui.SVG, title, description string) {
	if strings.TrimSpace(title) == "" && strings.TrimSpace(description) == "" {
		return
	}
	tk := tokens(c)
	fg, bg, border := toneColors(tk, tone)
	if tone == ToneDefault || tone == ToneOutline {
		fg = tk.Foreground
		bg = tk.Muted
		border = tk.Border
	}
	myui.Row(c).FillWidth().Padding(12, 16).Gap(10).Radius(radiusMd).
		Background(bg).Border(1, border).AlignItems(myui.Start).Children(func() {
		if icon != nil {
			myui.Icon(c, icon).FontSize(15).TextColor(fg).Margin(1, 0, 0, 0).Shrink(0)
		}
		myui.Column(c).Grow(1).MinWidth(0).Gap(2).Children(func() {
			if strings.TrimSpace(title) != "" {
				titleColor := fg
				if tone == ToneDefault || tone == ToneOutline {
					titleColor = tk.Foreground
				}
				myui.Text(c, title).FontSize(12).FontWeight(600).TextColor(titleColor).Selectable()
			}
			if strings.TrimSpace(description) != "" {
				descColor := tk.Foreground
				if strings.TrimSpace(title) != "" && (tone == ToneDefault || tone == ToneOutline) {
					descColor = tk.MutedForeground
				}
				myui.Text(c, description).FontSize(12).TextColor(descColor).Selectable()
			}
		})
	})
}

func uiErrorBanner(c *myui.Context, text string) {
	if strings.TrimSpace(text) == "" {
		return
	}
	uiAlert(c, ToneDestructive, mainIcons.alert, "", text)
}

func uiLoadingBanner(c *myui.Context, loading bool, text string) {
	if !loading {
		return
	}
	tk := tokens(c)
	myui.Row(c).FillWidth().Padding(9, 14).Gap(8).Radius(radiusMd).
		Background(tk.Muted).Border(1, tk.Border).AlignItems(myui.Center).Children(func() {
		myui.Spinner(c).Size(14, 14).TextColor(tk.Foreground).Label(text)
		myui.Text(c, text).FontSize(12).TextColor(tk.Foreground)
	})
}

func uiEmptyState(c *myui.Context, icon *myui.SVG, title, description string, action func()) {
	tk := tokens(c)
	myui.Column(c).FillWidth().Padding(32, 20).Gap(10).AlignItems(myui.Center).Children(func() {
		if icon != nil {
			myui.Box(c).Size(44, 44).Radius(radiusFull).Center().
				Background(tk.Muted).Children(func() {
				myui.Icon(c, icon).FontSize(19).TextColor(tk.MutedForeground)
			})
		}
		myui.Column(c).Gap(4).AlignItems(myui.Center).Children(func() {
			myui.Text(c, title).FontSize(14).FontWeight(600).TextColor(tk.Foreground).TextAlign(myui.Center)
			if description != "" {
				myui.Text(c, description).FontSize(12).TextColor(tk.MutedForeground).TextAlign(myui.Center)
			}
		})
		if action != nil {
			myui.Row(c).Padding(4, 0, 0, 0).Gap(8).Center().Children(action)
		}
	})
}

func uiProgressBar(c *myui.Context, ratio float32, tone SemanticTone, height ...float32) {
	tk := tokens(c)
	h := float32(6)
	if len(height) > 0 && height[0] > 0 {
		h = height[0]
	}
	if ratio < 0 {
		ratio = 0
	}
	if ratio > 1 {
		ratio = 1
	}
	fill := tk.Primary
	switch tone {
	case ToneSuccess:
		fill = tk.Success
	case ToneWarning:
		fill = tk.Warning
	case ToneDestructive:
		fill = tk.Destructive
	}
	r := h / 2
	myui.Box(c).FillWidth().Height(h).Radius(r).Background(tk.Secondary).Clip().
		Draw(func(pt *myui.Painter, rect myui.Rect) {
			if ratio <= 0 || rect.W <= 0 {
				return
			}
			w := rect.W * ratio
			if w < h {
				w = h
			}
			if w > rect.W {
				w = rect.W
			}
			pt.Fill(myui.Rect{X: rect.X, Y: rect.Y, W: w, H: rect.H}, fill, r)
		})
}

func uiSubtleLink(c *myui.Context, key, label string) bool {
	tk := tokens(c)
	btn := myui.ButtonBase(c.Key(key)).Height(28).Padding(0, 10).Gap(4).Radius(radiusFull).
		AlignItems(myui.Center).Justify(myui.Center).Shrink(0)
	hovered := btn.Hovered()
	pressed := btn.Pressed()
	switch {
	case pressed:
		btn.Background(tk.AccentPressed)
	case hovered:
		btn.Background(tk.Accent)
	}
	btn.Children(func() {
		fg := tk.MutedForeground
		if hovered || pressed {
			fg = tk.Foreground
		}
		myui.Text(c, label).FontSize(12).FontWeight(500).TextColor(fg).SingleLine()
		myui.Icon(c, mainIcons.chevronRight).FontSize(13).TextColor(fg)
	})
	return btn.Clicked()
}

func uiFieldHorizontal(c *myui.Context, icon *myui.SVG, label, description string, control func()) {
	tk := tokens(c)
	myui.Row(c).FillWidth().MinHeight(48).Padding(10, 0).Gap(16).AlignItems(myui.Center).Children(func() {
		myui.Row(c).Grow(1).MinWidth(0).Gap(12).AlignItems(myui.Center).Children(func() {
			if icon != nil {
				myui.Icon(c, icon).FontSize(16).TextColor(tk.MutedForeground).Shrink(0)
			}
			myui.Column(c).Grow(1).MinWidth(0).Gap(2).Children(func() {
				myui.Text(c, label).FontSize(13).FontWeight(500).TextColor(tk.Foreground)
				if description != "" {
					myui.Text(c, description).FontSize(12).TextColor(tk.MutedForeground)
				}
			})
		})
		if control != nil {
			myui.Row(c).Shrink(0).AlignItems(myui.Center).Gap(8).Children(control)
		}
	})
}

func uiFieldVertical(c *myui.Context, label, description string, control func()) {
	tk := tokens(c)
	myui.Column(c).FillWidth().Gap(6).Children(func() {
		if label != "" {
			myui.Text(c, label).FontSize(12).FontWeight(500).TextColor(tk.Foreground)
		}
		if control != nil {
			control()
		}
		if description != "" {
			myui.Text(c, description).FontSize(11).TextColor(tk.MutedForeground)
		}
	})
}

// --- 以下为领域共享辅助 ---

type timetableDisplayOptions struct {
	optimizeLocation bool
	prefixLocationAt bool
	hideOverflow     bool
}

func (w *mainWindow) timetableDisplay() timetableDisplayOptions {
	return timetableDisplayOptions{
		optimizeLocation: w.state.SettingsForm.OptimizeLocationDisplay,
		prefixLocationAt: w.state.SettingsForm.PrefixLocationAt,
		hideOverflow:     w.state.SettingsForm.HideTimetableOverflow,
	}
}

// mainEntryLocation 返回课表网格与今日课节展示用的课室名：
// 开启优化且 core 提供了 ShortLocation 时使用精简名，否则回退原始地点（AGENTS A3）；
// 开启 prefixAt 时在非空课室前加 @，已有 @ 前缀不重复加。
func mainEntryLocation(entry model.Entry, opt timetableDisplayOptions) string {
	raw := strings.TrimSpace(entry.Location)
	if opt.optimizeLocation && strings.TrimSpace(entry.ShortLocation) != "" {
		raw = strings.TrimSpace(entry.ShortLocation)
	}
	if raw == "" {
		return ""
	}
	if opt.prefixLocationAt && !strings.HasPrefix(raw, "@") {
		return "@" + raw
	}
	return raw
}

func mainLessonRow(c *myui.Context, key any, entry model.Entry, opt timetableDisplayOptions, onClick func()) {
	tk := tokens(c)
	shownLocation := mainEntryLocation(entry, opt)
	row := myui.ButtonBase(c.Key(key)).FillWidth().Padding(10, 12).Gap(12).Radius(radiusMd).
		Background(tk.Card).Border(1, tk.Border).
		AlignItems(myui.Center).Justify(myui.Start)
	if row.Pressed() {
		row.Background(tk.AccentPressed).BorderColor(tk.BorderStrong)
	} else if row.Hovered() {
		row.Background(tk.Accent).BorderColor(tk.BorderStrong)
	}
	row.Children(func() {
		myui.Box(c).Width(2).Height(30).Radius(1).Background(tk.Primary).Shrink(0)
		myui.Column(c).Width(84).Shrink(0).Gap(2).Children(func() {
			myui.Text(c, "第 "+mainTextOr(entry.Periods, "—")+" 节").FontSize(12).FontWeight(500).
				TextColor(tk.Foreground).FontFeatures("tnum")
			if entry.Time != "" {
				myui.Text(c, entry.Time).FontSize(11).TextColor(tk.MutedForeground).FontFeatures("tnum")
			}
		})
		myui.Column(c).Grow(1).MinWidth(0).Gap(2).Children(func() {
			nameText := myui.Text(c, mainTextOr(entry.Name, "未命名课程")).FontSize(13).FontWeight(600).
				TextColor(tk.Foreground)
			if opt.hideOverflow {
				nameText.MaxLines(1).Ellipsis("…")
			}
			details := make([]string, 0, 2)
			if shownLocation != "" {
				details = append(details, shownLocation)
			}
			if entry.Teacher != "" {
				details = append(details, entry.Teacher)
			}
			if len(details) > 0 {
				detailText := myui.Text(c, strings.Join(details, " · ")).FontSize(12).TextColor(tk.MutedForeground)
				if opt.hideOverflow {
					detailText.MaxLines(1).Ellipsis("…")
				}
			}
		})
		if onClick != nil {
			myui.Icon(c, mainIcons.chevronRight).FontSize(14).TextColor(tk.MutedForeground).Shrink(0)
		}
	})
	if onClick != nil && row.Clicked() {
		onClick()
	}
}

type courseColor struct{ fill, hover, border, accent, text myui.Color }

// courseColorFor 使用克制的单色 zinc/slate 色阶区分课程块，避免旧版高饱和渐变。
func courseColorFor(name string, dark bool) courseColor {
	light := []courseColor{
		{myui.Hex("#ffffff"), myui.Hex("#f4f4f5"), myui.Hex("#e4e4e7"), myui.Hex("#18181b"), myui.Hex("#09090b")},
		{myui.Hex("#fafafa"), myui.Hex("#f4f4f5"), myui.Hex("#e4e4e7"), myui.Hex("#3f3f46"), myui.Hex("#09090b")},
		{myui.Hex("#f4f4f5"), myui.Hex("#e4e4e7"), myui.Hex("#d4d4d8"), myui.Hex("#52525b"), myui.Hex("#09090b")},
		{myui.Hex("#f8fafc"), myui.Hex("#f1f5f9"), myui.Hex("#e2e8f0"), myui.Hex("#475569"), myui.Hex("#0f172a")},
	}
	darkColors := []courseColor{
		{myui.Hex("#18181b"), myui.Hex("#27272a"), myui.Hex("#27272a"), myui.Hex("#fafafa"), myui.Hex("#fafafa")},
		{myui.Hex("#141417"), myui.Hex("#222226"), myui.Hex("#27272a"), myui.Hex("#d4d4d8"), myui.Hex("#fafafa")},
		{myui.Hex("#1c1c20"), myui.Hex("#27272a"), myui.Hex("#3f3f46"), myui.Hex("#a1a1aa"), myui.Hex("#fafafa")},
		{myui.Hex("#13151a"), myui.Hex("#1e232b"), myui.Hex("#27272a"), myui.Hex("#94a3b8"), myui.Hex("#f8fafc")},
	}
	colors := light
	if dark {
		colors = darkColors
	}
	if name == "" {
		return colors[0]
	}
	sum := 0
	for _, r := range name {
		sum += int(r)
	}
	return colors[sum%len(colors)]
}

func campusStateTone(state model.CampusState) SemanticTone {
	switch state {
	case model.CampusOnline:
		return ToneSuccess
	case model.CampusUnauth:
		return ToneWarning
	default:
		return ToneDefault
	}
}

func campusStateColor(c *myui.Context, state model.CampusState) myui.Color {
	tk := tokens(c)
	switch state {
	case model.CampusOnline:
		return tk.Success
	case model.CampusUnauth:
		return tk.Warning
	default:
		return tk.MutedForeground
	}
}

func mainStateLabel(state model.CampusState) string {
	if state == "" {
		return "尚未检查"
	}
	return desktop.CampusStateText(state)
}

func mainTextOr(value, fallback string) string {
	if strings.TrimSpace(value) == "" {
		return fallback
	}
	return value
}

func mainTimeText(value string) string {
	if t, err := time.Parse(time.RFC3339, strings.TrimSpace(value)); err == nil {
		return t.Local().Format("2006-01-02 15:04")
	}
	return value
}

func mainFormatFloat(v float64) string { return strconv.FormatFloat(v, 'f', 2, 64) }

func mainBoolText(v bool, yes, no string) string {
	if v {
		return yes
	}
	return no
}

func maxFloat(a, b float32) float32 {
	if a > b {
		return a
	}
	return b
}
