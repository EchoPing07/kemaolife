//go:build windows || darwin || linux

package ui

import (
	"github.com/EchoPing07/kemaolife/internal/desktop"
	"github.com/egoist/mygo"
	myui "github.com/egoist/mygo/ui"
)

// shadcn/ui (Luma / Rhea 柔和圆润桌面风格) 圆角与控件高度尺度。
const (
	radiusXs   float32 = 6
	radiusSm   float32 = 10
	radiusMd   float32 = 14
	radiusLg   float32 = 18
	radiusXl   float32 = 24
	radiusFull float32 = 999

	controlHSm float32 = 30
	controlHMd float32 = 34
	controlHLg float32 = 38
)

// ApplyThemeMode 将设置中的外观主题（system / light / dark）同步到 MyGo 全局主题源。
func ApplyThemeMode(mode string) {
	switch desktop.NormalizeThemeMode(mode) {
	case desktop.ThemeLight:
		mygo.Theme.SetSource(mygo.ThemeLight)
	case desktop.ThemeDark:
		mygo.Theme.SetSource(mygo.ThemeDark)
	default:
		mygo.Theme.SetSource(mygo.ThemeSystem)
	}
}

// uiTokens 为 shadcn/ui (Luma / Neutral) 实色柔和语义令牌集合。
type uiTokens struct {
	Background            myui.Color
	Sidebar               myui.Color
	Card                  myui.Color
	CardRing              myui.Color
	CardTopHighlight      myui.Color
	Popover               myui.Color
	TableHeader           myui.Color
	TableRowHover         myui.Color
	Primary               myui.Color
	PrimaryHover          myui.Color
	PrimaryPressed        myui.Color
	PrimaryForeground     myui.Color
	Secondary             myui.Color
	SecondaryHover        myui.Color
	SecondaryPressed      myui.Color
	SecondaryForeground   myui.Color
	Muted                 myui.Color
	MutedForeground       myui.Color
	Accent                myui.Color
	AccentPressed         myui.Color
	AccentForeground      myui.Color
	Foreground            myui.Color
	Border                myui.Color
	BorderStrong          myui.Color
	Input                 myui.Color
	InputBg               myui.Color
	InputHoverBg          myui.Color
	Ring                  myui.Color
	Destructive           myui.Color
	DestructiveHover      myui.Color
	DestructiveForeground myui.Color
	DestructiveSoft       myui.Color
	DestructiveBorder     myui.Color
	Success               myui.Color
	SuccessSoft           myui.Color
	SuccessBorder         myui.Color
	Warning               myui.Color
	WarningSoft           myui.Color
	WarningBorder         myui.Color
	Backdrop              myui.Color
	Shadow2xs             myui.Color
	ShadowXs              myui.Color
	ShadowSoft            myui.Color
	OverlayShadow         myui.Color
	ChartPrimary          myui.Color
	ChartSecondary        myui.Color
	ChartGrid             myui.Color
	Dark                  bool
}

var shadcnLightTokens = uiTokens{
	Background:            myui.Hex("#fbfbfc"),
	Sidebar:               myui.Hex("#f4f4f5"),
	Card:                  myui.Hex("#ffffff"),
	CardRing:              myui.RGBA(9, 9, 11, 0.07),
	CardTopHighlight:      myui.RGBA(255, 255, 255, 0.80),
	Popover:               myui.Hex("#ffffff"),
	TableHeader:           myui.Hex("#f7f7f8"),
	TableRowHover:         myui.RGBA(9, 9, 11, 0.03),
	Primary:               myui.Hex("#18181b"),
	PrimaryHover:          myui.Hex("#27272a"),
	PrimaryPressed:        myui.Hex("#09090b"),
	PrimaryForeground:     myui.Hex("#fafafa"),
	Secondary:             myui.Hex("#f1f1f4"),
	SecondaryHover:        myui.Hex("#e6e6eb"),
	SecondaryPressed:      myui.Hex("#dadce2"),
	SecondaryForeground:   myui.Hex("#18181b"),
	Muted:                 myui.Hex("#f2f2f5"),
	MutedForeground:       myui.Hex("#71717a"),
	Accent:                myui.RGBA(9, 9, 11, 0.055),
	AccentPressed:         myui.RGBA(9, 9, 11, 0.095),
	AccentForeground:      myui.Hex("#18181b"),
	Foreground:            myui.Hex("#09090b"),
	Border:                myui.RGBA(9, 9, 11, 0.08),
	BorderStrong:          myui.RGBA(9, 9, 11, 0.16),
	Input:                 myui.RGBA(9, 9, 11, 0.10),
	InputBg:               myui.RGBA(9, 9, 11, 0.045),
	InputHoverBg:          myui.RGBA(9, 9, 11, 0.068),
	Ring:                  myui.Hex("#18181b"),
	Destructive:           myui.Hex("#dc2626"),
	DestructiveHover:      myui.Hex("#b91c1c"),
	DestructiveForeground: myui.Hex("#fafafa"),
	DestructiveSoft:       myui.RGBA(220, 38, 38, 0.09),
	DestructiveBorder:     myui.RGBA(220, 38, 38, 0.20),
	Success:               myui.Hex("#15803d"),
	SuccessSoft:           myui.RGBA(21, 128, 61, 0.10),
	SuccessBorder:         myui.RGBA(21, 128, 61, 0.22),
	Warning:               myui.Hex("#b45309"),
	WarningSoft:           myui.RGBA(180, 83, 9, 0.10),
	WarningBorder:         myui.RGBA(180, 83, 9, 0.22),
	Backdrop:              myui.RGBA(9, 9, 11, 0.42),
	Shadow2xs:             myui.RGBA(9, 9, 11, 0.035),
	ShadowXs:              myui.RGBA(9, 9, 11, 0.055),
	ShadowSoft:            myui.RGBA(9, 9, 11, 0.05),
	OverlayShadow:         myui.RGBA(9, 9, 11, 0.14),
	ChartPrimary:          myui.Hex("#18181b"),
	ChartSecondary:        myui.Hex("#71717a"),
	ChartGrid:             myui.RGBA(9, 9, 11, 0.055),
	Dark:                  false,
}

var shadcnDarkTokens = uiTokens{
	Background:            myui.Hex("#111114"),
	Sidebar:               myui.Hex("#09090b"),
	Card:                  myui.Hex("#18181c"),
	CardRing:              myui.RGBA(255, 255, 255, 0.085),
	CardTopHighlight:      myui.RGBA(255, 255, 255, 0.06),
	Popover:               myui.Hex("#1e1e23"),
	TableHeader:           myui.Hex("#141418"),
	TableRowHover:         myui.RGBA(255, 255, 255, 0.04),
	Primary:               myui.Hex("#fafafa"),
	PrimaryHover:          myui.Hex("#e4e4e7"),
	PrimaryPressed:        myui.Hex("#d4d4d8"),
	PrimaryForeground:     myui.Hex("#18181b"),
	Secondary:             myui.Hex("#26262b"),
	SecondaryHover:        myui.Hex("#323238"),
	SecondaryPressed:      myui.Hex("#3f3f46"),
	SecondaryForeground:   myui.Hex("#fafafa"),
	Muted:                 myui.Hex("#202025"),
	MutedForeground:       myui.Hex("#a1a1aa"),
	Accent:                myui.RGBA(255, 255, 255, 0.075),
	AccentPressed:         myui.RGBA(255, 255, 255, 0.12),
	AccentForeground:      myui.Hex("#fafafa"),
	Foreground:            myui.Hex("#fafafa"),
	Border:                myui.RGBA(255, 255, 255, 0.085),
	BorderStrong:          myui.RGBA(255, 255, 255, 0.16),
	Input:                 myui.RGBA(255, 255, 255, 0.11),
	InputBg:               myui.RGBA(255, 255, 255, 0.075),
	InputHoverBg:          myui.RGBA(255, 255, 255, 0.105),
	Ring:                  myui.Hex("#d4d4d8"),
	Destructive:           myui.Hex("#ef4444"),
	DestructiveHover:      myui.Hex("#dc2626"),
	DestructiveForeground: myui.Hex("#fafafa"),
	DestructiveSoft:       myui.RGBA(239, 68, 68, 0.15),
	DestructiveBorder:     myui.RGBA(239, 68, 68, 0.30),
	Success:               myui.Hex("#4ade80"),
	SuccessSoft:           myui.RGBA(74, 222, 128, 0.13),
	SuccessBorder:         myui.RGBA(74, 222, 128, 0.26),
	Warning:               myui.Hex("#fbbf24"),
	WarningSoft:           myui.RGBA(251, 191, 36, 0.13),
	WarningBorder:         myui.RGBA(251, 191, 36, 0.26),
	Backdrop:              myui.RGBA(0, 0, 0, 0.66),
	Shadow2xs:             myui.RGBA(0, 0, 0, 0.24),
	ShadowXs:              myui.RGBA(0, 0, 0, 0.32),
	ShadowSoft:            myui.RGBA(0, 0, 0, 0.40),
	OverlayShadow:         myui.RGBA(0, 0, 0, 0.56),
	ChartPrimary:          myui.Hex("#fafafa"),
	ChartSecondary:        myui.Hex("#a1a1aa"),
	ChartGrid:             myui.RGBA(255, 255, 255, 0.06),
	Dark:                  true,
}

func tokens(c *myui.Context) uiTokens {
	if c.Theme().Dark {
		return shadcnDarkTokens
	}
	return shadcnLightTokens
}

// applyCardElevation 为卡片、表格与模块容器赋予 Luma 双层柔和浮起阴影与深色顶部微高光。
func applyCardElevation(el myui.Element, tk uiTokens) myui.Element {
	if tk.Dark {
		return el.
			Shadow(0, 4, 14, -2, tk.ShadowSoft).
			InsetShadow(0, 1, 0, 0, tk.CardTopHighlight)
	}
	return el.
		Shadow(0, 1, 2, 0, tk.Shadow2xs).
		Shadow(0, 4, 14, -4, tk.ShadowSoft)
}

// applyInsetElevation 为右侧悬浮 SidebarInset 画布赋予柔和层次阴影。
func applyInsetElevation(el myui.Element, tk uiTokens) myui.Element {
	if tk.Dark {
		return el.
			Shadow(0, 8, 24, -4, tk.ShadowSoft).
			InsetShadow(0, 1, 0, 0, tk.CardTopHighlight)
	}
	return el.
		Shadow(0, 1, 3, 0, tk.Shadow2xs).
		Shadow(0, 10, 28, -6, tk.ShadowSoft)
}

// applyControlElevation 为轮廓按钮、激活页签胶囊与侧栏选中项赋予轻巧立体感。
func applyControlElevation(el myui.Element, tk uiTokens) myui.Element {
	if tk.Dark {
		return el.
			Shadow(0, 1, 3, 0, tk.ShadowXs).
			InsetShadow(0, 1, 0, 0, tk.CardTopHighlight)
	}
	return el.
		Shadow(0, 1, 2, 0, tk.ShadowXs).
		Shadow(0, 2, 6, -2, tk.Shadow2xs)
}

// applyOverlayElevation 为 Popover、下拉菜单与弹窗赋予通透的深层浮空阴影。
func applyOverlayElevation(el myui.Element, tk uiTokens) myui.Element {
	if tk.Dark {
		return el.
			Shadow(0, 14, 38, -4, tk.OverlayShadow).
			InsetShadow(0, 1, 0, 0, myui.RGBA(255, 255, 255, 0.08))
	}
	return el.
		Shadow(0, 4, 12, -2, myui.RGBA(9, 9, 11, 0.07)).
		Shadow(0, 18, 42, -6, tk.OverlayShadow)
}

func applyShadcnTheme(c *myui.Context) {
	base := c.Theme()
	tk := shadcnLightTokens
	if base.Dark {
		tk = shadcnDarkTokens
	}

	t := *base
	// 留空跟随系统字体：Windows 为 Segoe UI，macOS 为系统界面字体。
	t.Font = ""
	t.FontSize = 14
	t.Radius = radiusMd
	t.Spacing = 4

	t.Background = tk.Background
	t.Surface = tk.Card
	t.SurfaceHover = tk.Accent
	t.SurfacePressed = tk.AccentPressed
	t.Border = tk.Border
	t.Text = tk.Foreground
	t.TextMuted = tk.MutedForeground
	t.Accent = tk.Primary
	t.AccentHover = tk.PrimaryHover
	t.AccentPressed = tk.PrimaryPressed
	t.AccentText = tk.PrimaryForeground
	t.InactiveAccent = tk.Primary
	t.Success = tk.Success
	t.Warning = tk.Warning
	t.Danger = tk.Destructive

	if tk.Dark {
		t.ScrollbarStyle = myui.ScrollbarStyle{
			TrackWidth: 10,
			ThumbWidth: 4,
			Radius:     2,
			MinLength:  28,
			Thumb:      myui.RGBA(250, 250, 250, 0.16),
			Hover:      myui.RGBA(250, 250, 250, 0.28),
			Active:     myui.RGBA(250, 250, 250, 0.42),
		}
	} else {
		t.ScrollbarStyle = myui.ScrollbarStyle{
			TrackWidth: 10,
			ThumbWidth: 4,
			Radius:     2,
			MinLength:  28,
			Thumb:      myui.RGBA(9, 9, 11, 0.14),
			Hover:      myui.RGBA(9, 9, 11, 0.26),
			Active:     myui.RGBA(9, 9, 11, 0.40),
		}
	}

	c.SetTheme(&t)
}

type mainIconSet struct {
	app, home, calendar, calendarEvent, electricity, network, settings *myui.SVG
	refresh, left, right, arrowLeft, chevronRight, close               *myui.SVG
	alert, info, clock, pin, user, update                              *myui.SVG
	menu, panelLeft, sun, moon, monitor, palette, key, building        *myui.SVG
	layout, shield, cable, power, bell, timer, moonClock               *myui.SVG
	bookOpen, check, externalLink, github, usersGroup                  *myui.SVG
	scale, tag, chartBar, chartLine, award, filter                     *myui.SVG
	chevronDown, search, trophy, alertTriangle                         *myui.SVG
	books, bookmark, plus, edit, trash, linkCheck                      *myui.SVG
	winMinimize, winMaximize, winRestore                               *myui.SVG
}

// 全部图标取自 Tabler Icons outline v3.35.0（24×24 viewBox，统一 1.5px 线条）。
var mainIcons = mainIconSet{
	app:           mainIcon(`<path d="M22 9l-10 -4l-10 4l10 4l10 -4v6"/><path d="M6 10.6v5.4a6 3 0 0 0 12 0v-5.4"/>`),
	home:          mainIcon(`<path d="M5 12l-2 0l9 -9l9 9l-2 0"/><path d="M5 12v7a2 2 0 0 0 2 2h10a2 2 0 0 0 2 -2v-7"/><path d="M9 21v-6a2 2 0 0 1 2 -2h2a2 2 0 0 1 2 2v6"/>`),
	calendar:      mainIcon(`<path d="M4 7a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-12z"/><path d="M16 3v4"/><path d="M8 3v4"/><path d="M4 11h16"/><path d="M7 14h.013"/><path d="M10.01 14h.005"/><path d="M13.01 14h.005"/><path d="M16.015 14h.005"/><path d="M13.015 17h.005"/><path d="M7.01 17h.005"/><path d="M10.01 17h.005"/>`),
	calendarEvent: mainIcon(`<path d="M4 5m0 2a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2z"/><path d="M16 3l0 4"/><path d="M8 3l0 4"/><path d="M4 11l16 0"/><path d="M8 15h2v2h-2z"/>`),
	electricity:   mainIcon(`<path d="M13 3l0 7l6 0l-8 11l0 -7l-6 0l8 -11"/>`),
	network:       mainIcon(`<path d="M12 18l.01 0"/><path d="M9.172 15.172a4 4 0 0 1 5.656 0"/><path d="M6.343 12.343a8 8 0 0 1 11.314 0"/><path d="M3.515 9.515c4.686 -4.687 12.284 -4.687 17 0"/>`),
	settings:      mainIcon(`<path d="M10.325 4.317c.426 -1.756 2.924 -1.756 3.35 0a1.724 1.724 0 0 0 2.573 1.066c1.543 -.94 3.31 .826 2.37 2.37a1.724 1.724 0 0 0 1.065 2.572c1.756 .426 1.756 2.924 0 3.35a1.724 1.724 0 0 0 -1.066 2.573c.94 1.543 -.826 3.31 -2.37 2.37a1.724 1.724 0 0 0 -2.572 1.065c-.426 1.756 -2.924 1.756 -3.35 0a1.724 1.724 0 0 0 -2.573 -1.066c-1.543 .94 -3.31 -.826 -2.37 -2.37a1.724 1.724 0 0 0 -1.065 -2.572c-1.756 -.426 -1.756 -2.924 0 -3.35a1.724 1.724 0 0 0 1.066 -2.573c-.94 -1.543 .826 -3.31 2.37 -2.37c1 .608 2.296 .07 2.572 -1.065z"/><path d="M9 12a3 3 0 1 0 6 0a3 3 0 0 0 -6 0"/>`),
	refresh:       mainIcon(`<path d="M20 11a8.1 8.1 0 0 0 -15.5 -2m-.5 -4v4h4"/><path d="M4 13a8.1 8.1 0 0 0 15.5 2m.5 4v-4h-4"/>`),
	left:          mainIcon(`<path d="M15 6l-6 6l6 6"/>`),
	right:         mainIcon(`<path d="M9 6l6 6l-6 6"/>`),
	arrowLeft:     mainIcon(`<path d="M5 12l14 0"/><path d="M5 12l6 6"/><path d="M5 12l6 -6"/>`),
	chevronRight:  mainIcon(`<path d="M9 6l6 6l-6 6"/>`),
	close:         mainIcon(`<path d="M18 6l-12 12"/><path d="M6 6l12 12"/>`),
	alert:         mainIcon(`<path d="M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0"/><path d="M12 8v4"/><path d="M12 16h.01"/>`),
	info:          mainIcon(`<path d="M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0"/><path d="M12 9h.01"/><path d="M11 12h1v4h1"/>`),
	clock:         mainIcon(`<path d="M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0"/><path d="M12 7v5l3 3"/>`),
	pin:           mainIcon(`<path d="M9 11a3 3 0 1 0 6 0a3 3 0 0 0 -6 0"/><path d="M17.657 16.657l-4.243 4.243a2 2 0 0 1 -2.827 0l-4.244 -4.243a8 8 0 1 1 11.314 0z"/>`),
	user:          mainIcon(`<path d="M8 7a4 4 0 1 0 8 0a4 4 0 0 0 -8 0"/><path d="M6 21v-2a4 4 0 0 1 4 -4h4a4 4 0 0 1 4 4v2"/>`),
	update:        mainIcon(`<path d="M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2 -2v-2"/><path d="M7 11l5 5l5 -5"/><path d="M12 4l0 12"/>`),
	menu:          mainIcon(`<path d="M4 6l16 0"/><path d="M4 12l16 0"/><path d="M4 18l16 0"/>`),
	panelLeft:     mainIcon(`<path d="M4 4m0 2a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2z"/><path d="M9 4v16"/>`),
	sun:           mainIcon(`<path d="M12 12m-4 0a4 4 0 1 0 8 0a4 4 0 1 0 -8 0"/><path d="M3 12h1m8 -9v1m8 8h1m-9 8v1m-6.4 -15.4l.7 .7m12.1 -.7l-.7 .7m0 11.4l.7 .7m-12.1 -.7l-.7 .7"/>`),
	moon:          mainIcon(`<path d="M12 3c.132 0 .263 0 .393 0a7.5 7.5 0 0 0 7.92 12.446a9 9 0 1 1 -8.313 -12.454z"/>`),
	monitor:       mainIcon(`<path d="M3 5a1 1 0 0 1 1 -1h16a1 1 0 0 1 1 1v10a1 1 0 0 1 -1 1h-16a1 1 0 0 1 -1 -1v-10z"/><path d="M7 20h10"/><path d="M9 16v4"/><path d="M15 16v4"/>`),
	palette:       mainIcon(`<path d="M12 21a9 9 0 0 1 0 -18c4.97 0 9 3.582 9 8c0 1.06 -.474 2.078 -1.318 2.828c-.844 .75 -1.989 1.172 -3.182 1.172h-2.5a2 2 0 0 0 -1 3.75a1.3 1.3 0 0 1 -1 2.25"/><path d="M8.5 10.5m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0"/><path d="M12.5 7.5m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0"/><path d="M16.5 10.5m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0"/>`),
	key:           mainIcon(`<path d="M16.555 3.843l3.602 3.602a2.877 2.877 0 0 1 0 4.069l-2.643 2.643a2.877 2.877 0 0 1 -4.069 0l-.301 -.301l-6.558 6.558a2 2 0 0 1 -1.239 .578l-.175 .008h-1.172a1 1 0 0 1 -.993 -.883l-.007 -.117v-1.172a2 2 0 0 1 .467 -1.284l.119 -.13l.414 -.414h2v-2h2v-2l2.144 -2.144l-.301 -.301a2.877 2.877 0 0 1 0 -4.069l2.643 -2.643a2.877 2.877 0 0 1 4.069 0z"/><path d="M15 9h.01"/>`),
	building:      mainIcon(`<path d="M3 21l18 0"/><path d="M9 8l1 0"/><path d="M9 12l1 0"/><path d="M9 16l1 0"/><path d="M14 8l1 0"/><path d="M14 12l1 0"/><path d="M14 16l1 0"/><path d="M5 21v-16a2 2 0 0 1 2 -2h10a2 2 0 0 1 2 2v16"/>`),
	layout:        mainIcon(`<path d="M4 4m0 1a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z"/><path d="M14 4m0 1a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z"/><path d="M4 14m0 1a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z"/><path d="M14 14m0 1a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z"/>`),
	shield:        mainIcon(`<path d="M12 3a12 12 0 0 0 8.5 3a12 12 0 0 1 -8.5 15a12 12 0 0 1 -8.5 -15a12 12 0 0 0 8.5 -3"/>`),
	cable:         mainIcon(`<path d="M9.785 6l8.215 8.215l-2.054 2.054a5.81 5.81 0 1 1 -8.215 -8.215l2.054 -2.054z"/><path d="M4 20l3.5 -3.5"/><path d="M15 4l-3.5 3.5"/><path d="M20 9l-3.5 3.5"/>`),
	power:         mainIcon(`<path d="M7 6a7.75 7.75 0 1 0 10 0"/><path d="M12 4l0 8"/>`),
	bell:          mainIcon(`<path d="M10 5a2 2 0 1 1 4 0a7 7 0 0 1 4 6v3a4 4 0 0 0 2 3h-16a4 4 0 0 0 2 -3v-3a7 7 0 0 1 4 -6"/><path d="M9 17v1a3 3 0 0 0 6 0v-1"/>`),
	timer:         mainIcon(`<path d="M6.5 7h11"/><path d="M6.5 17h11"/><path d="M6 20v-2a6 6 0 1 1 12 0v2a1 1 0 0 1 -1 1h-10a1 1 0 0 1 -1 -1z"/><path d="M6 4v2a6 6 0 1 0 12 0v-2a1 1 0 0 0 -1 -1h-10a1 1 0 0 0 -1 1z"/>`),
	moonClock:     mainIcon(`<path d="M12 3c.132 0 .263 0 .393 0a7.5 7.5 0 0 0 7.92 12.446a9 9 0 1 1 -8.313 -12.454z"/>`),
	bookOpen:      mainIcon(`<path d="M3 19a9 9 0 0 1 9 0a9 9 0 0 1 9 0"/><path d="M3 6a9 9 0 0 1 9 0a9 9 0 0 1 9 0"/><path d="M3 6l0 13"/><path d="M12 6l0 13"/><path d="M21 6l0 13"/>`),
	check:         mainIcon(`<path d="M5 12l5 5l10 -10"/>`),
	externalLink:  mainIcon(`<path d="M12 6h-6a2 2 0 0 0 -2 2v10a2 2 0 0 0 2 2h10a2 2 0 0 0 2 -2v-6"/><path d="M11 13l9 -9"/><path d="M15 4h5v5"/>`),
	github:        mainIcon(`<path d="M9 19c-4.3 1.4 -4.3 -2.5 -6 -3m12 5v-3.5c0 -1 .1 -1.4 -.5 -2c2.8 -.3 5.5 -1.4 5.5 -6a4.6 4.6 0 0 0 -1.3 -3.2a4.2 4.2 0 0 0 -.1 -3.2s-1.1 -.3 -3.5 1.3a12.3 12.3 0 0 0 -6.2 0c-2.4 -1.6 -3.5 -1.3 -3.5 -1.3a4.2 4.2 0 0 0 -.1 3.2a4.6 4.6 0 0 0 -1.3 3.2c0 4.6 2.7 5.7 5.5 6c-.6 .6 -.6 1.2 -.5 2v3.5"/>`),
	usersGroup:    mainIcon(`<path d="M10 13a2 2 0 1 0 4 0a2 2 0 0 0 -4 0"/><path d="M8 21v-1a2 2 0 0 1 2 -2h4a2 2 0 0 1 2 2v1"/><path d="M15 5a2 2 0 1 0 4 0a2 2 0 0 0 -4 0"/><path d="M17 10h2a2 2 0 0 1 2 2v1"/><path d="M5 5a2 2 0 1 0 4 0a2 2 0 0 0 -4 0"/><path d="M3 13v-1a2 2 0 0 1 2 -2h2"/>`),
	scale:         mainIcon(`<path d="M7 20l10 0"/><path d="M6 6l6 -1l6 1"/><path d="M12 3l0 17"/><path d="M9 12l-3 -6l-3 6a3 3 0 0 0 6 0"/><path d="M21 12l-3 -6l-3 6a3 3 0 0 0 6 0"/>`),
	tag:           mainIcon(`<path d="M7.5 7.5m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0"/><path d="M3 6v5.172a2 2 0 0 0 .586 1.414l7.71 7.71a2.41 2.41 0 0 0 3.408 0l5.592 -5.592a2.41 2.41 0 0 0 0 -3.408l-7.71 -7.71a2 2 0 0 0 -1.414 -.586h-5.172a3 3 0 0 0 -3 3z"/>`),
	chartBar:      mainIcon(`<path d="M3 13a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v6a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z"/><path d="M15 9a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v10a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z"/><path d="M9 5a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v14a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1z"/><path d="M4 20h14"/>`),
	chartLine:     mainIcon(`<path d="M4 19l16 0"/><path d="M4 15l4 -6l4 2l4 -5l4 4"/>`),
	award:         mainIcon(`<path d="M12 9m-6 0a6 6 0 1 0 12 0a6 6 0 1 0 -12 0"/><path d="M12 15l3.4 5.89l1.598 -3.233l3.598 .232l-3.4 -5.889"/><path d="M6.802 12l-3.4 5.89l3.598 -.233l1.598 3.232l3.4 -5.889"/>`),
	filter:        mainIcon(`<path d="M4 4h16v2.172a2 2 0 0 1 -.586 1.414l-4.414 4.414v7l-6 2v-8.5l-4.48 -4.928a2 2 0 0 1 -.52 -1.345v-2.227z"/>`),
	chevronDown:   mainIcon(`<path d="M6 9l6 6l6 -6"/>`),
	search:        mainIcon(`<path d="M10 10m-7 0a7 7 0 1 0 14 0a7 7 0 1 0 -14 0"/><path d="M21 21l-6 -6"/>`),
	trophy:        mainIcon(`<path d="M8 21l8 0"/><path d="M12 17l0 4"/><path d="M7 4l10 0"/><path d="M17 4v8a5 5 0 0 1 -10 0v-8"/><path d="M5 9m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0"/><path d="M19 9m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0"/>`),
	alertTriangle: mainIcon(`<path d="M12 9v4"/><path d="M10.363 3.591l-8.106 13.534a1.914 1.914 0 0 0 1.636 2.871h16.214a1.914 1.914 0 0 0 1.636 -2.87l-8.106 -13.536a1.914 1.914 0 0 0 -3.274 0z"/><path d="M12 16h.01"/>`),
	books:         mainIcon(`<path d="M5 4m0 1a1 1 0 0 1 1 -1h2a1 1 0 0 1 1 1v14a1 1 0 0 1 -1 1h-2a1 1 0 0 1 -1 -1z"/><path d="M9 4m0 1a1 1 0 0 1 1 -1h2a1 1 0 0 1 1 1v14a1 1 0 0 1 -1 1h-2a1 1 0 0 1 -1 -1z"/><path d="M5 8h4"/><path d="M9 16h4"/><path d="M13.803 4.56l2.184 -.53c.562 -.135 1.133 .19 1.282 .732l3.695 13.418a1.02 1.02 0 0 1 -.634 1.219l-.133 .041l-2.184 .53c-.562 .135 -1.133 -.19 -1.282 -.732l-3.695 -13.418a1.02 1.02 0 0 1 .634 -1.219l.133 -.041z"/><path d="M14 9l4 -1"/><path d="M16 16l3.923 -.98"/>`),
	bookmark:      mainIcon(`<path d="M18 7v14l-6 -4l-6 4v-14a4 4 0 0 1 4 -4h4a4 4 0 0 1 4 4z"/>`),
	plus:          mainIcon(`<path d="M12 5l0 14"/><path d="M5 12l14 0"/>`),
	edit:          mainIcon(`<path d="M7 7h-1a2 2 0 0 0 -2 2v9a2 2 0 0 0 2 2h9a2 2 0 0 0 2 -2v-1"/><path d="M20.385 6.585a2.1 2.1 0 0 0 -2.97 -2.97l-8.415 8.385v3h3l8.385 -8.415z"/><path d="M16 5l3 3"/>`),
	trash:         mainIcon(`<path d="M4 7l16 0"/><path d="M10 11l0 6"/><path d="M14 11l0 6"/><path d="M5 7l1 12a2 2 0 0 0 2 2h8a2 2 0 0 0 2 -2l1 -12"/><path d="M9 7v-3a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v3"/>`),
	linkCheck:     mainIcon(`<path d="M9 15l6 -6"/><path d="M11 6l.463 -.536a5 5 0 0 1 7.071 7.072l-.534 .464"/><path d="M13 18l-.397 .534a5.068 5.068 0 0 1 -7.127 0a4.972 4.972 0 0 1 0 -7.071l.524 -.463"/>`),
	winMinimize:   mainIcon(`<path d="M5 12h14"/>`),
	winMaximize:   mainIcon(`<rect x="5" y="5" width="14" height="14" rx="2.5"/>`),
	winRestore:    mainIcon(`<rect x="5" y="8" width="11" height="11" rx="2"/><path d="M9 8V6.5A1.5 1.5 0 0 1 10.5 5H17.5A1.5 1.5 0 0 1 19 6.5V13.5A1.5 1.5 0 0 1 17.5 15H16"/>`),
}

func mainIcon(shapes string) *myui.SVG {
	return myui.MustParseSVG([]byte(`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round">` + shapes + `</svg>`))
}
