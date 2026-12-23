//go:build darwin

package ui

import (
	"fmt"
	"strconv"
	"sync"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/egoist/mygo"
)

// 菜单栏右键菜单的菜单项 ID，与 Windows 托盘及 cmd 层命令分派一一对应。
const (
	IDStatusCampus = 1001
	IDStatusPower  = 1002

	IDLogin   = 1101
	IDLogout  = 1102
	IDRelogin = 1103
	IDProbe   = 1104

	IDRefresh  = 1201
	IDOpenMain = 1300
	IDSettings = 1301
	IDExit     = 1401
)

// MenuItem 是一个菜单项：标题 + 命令 ID；Grayed 表示只读展示项。
type MenuItem struct {
	Title  string
	ID     int
	Grayed bool
	Sep    bool
	Check  *bool
}

// Tray 是菜单栏图标，同时满足 core.Notifier。
type Tray struct {
	mu     sync.Mutex
	native *mygo.Tray
	tip    string
}

// NewTray 在应用就绪后创建菜单栏图标。左键打开主窗口，右键弹出菜单。
func NewTray(tip string) (*Tray, error) {
	t := &Tray{tip: tip}
	native, err := mygo.NewTray(mygo.TrayOptions{
		ID:      "kemaolife",
		Icon:    iconPNG,
		ToolTip: tip,
	})
	if err != nil {
		return nil, err
	}
	t.native = native
	return t, nil
}

// OnClick 注册菜单栏左键。
func (t *Tray) OnClick(fn func()) {
	if t == nil || t.native == nil || fn == nil {
		return
	}
	t.native.OnClick(fn)
}

// OnRightClick 注册菜单栏右键 / Control-点击。
func (t *Tray) OnRightClick(fn func()) {
	if t == nil || t.native == nil || fn == nil {
		return
	}
	t.native.OnRightClick(fn)
}

// PopupMenu 按当前状态弹出与 Windows 托盘相同的动作菜单。
func (t *Tray) PopupMenu(items []MenuItem, onCommand func(int)) {
	if t == nil || t.native == nil {
		return
	}
	t.native.SetMenu(buildNativeMenu(items, onCommand))
	t.native.PopUpMenu()
}

func buildNativeMenu(items []MenuItem, onCommand func(int)) *mygo.Menu {
	out := make([]*mygo.MenuItem, 0, len(items))
	for _, it := range items {
		if it.Sep {
			out = append(out, mygo.Separator())
			continue
		}
		id := it.ID
		item := &mygo.MenuItem{
			ID:       strconv.Itoa(id),
			Label:    it.Title,
			Disabled: it.Grayed,
		}
		if it.Check != nil {
			item.Type = mygo.MenuItemCheckbox
			item.Checked = *it.Check
		}
		if !it.Grayed && onCommand != nil {
			item.Click = func(*mygo.MenuItem, *mygo.Window) { onCommand(id) }
		}
		out = append(out, item)
	}
	return mygo.NewMenu(out)
}

// Add 更新悬浮提示。图标在 NewTray 时已经加入菜单栏。
func (t *Tray) Add(tip string) error {
	return t.SetTip(tip)
}

// SetTip 更新菜单栏悬浮提示。
func (t *Tray) SetTip(tip string) error {
	if t == nil {
		return nil
	}
	t.mu.Lock()
	t.tip = tip
	native := t.native
	t.mu.Unlock()
	if native != nil {
		native.SetToolTip(tip)
	}
	return nil
}

// Notify 弹出系统通知。未打包成 .app 时 MyGo 会返回错误。
func (t *Tray) Notify(title, body string) error {
	n := mygo.NewNotification(mygo.NotificationOptions{Title: title, Body: body})
	if err := n.Show(); err != nil {
		return fmt.Errorf("弹出通知失败: %w", err)
	}
	return nil
}

// Remove 摘掉菜单栏图标。
func (t *Tray) Remove() {
	if t == nil {
		return
	}
	t.mu.Lock()
	native := t.native
	t.native = nil
	t.mu.Unlock()
	if native != nil {
		native.Destroy()
	}
}

// TipSetter 在 UI 线程更新菜单栏提示。
type TipSetter struct {
	tray *Tray
}

// NewTipSetter 绑定菜单栏对象。
func NewTipSetter(t *Tray) *TipSetter { return &TipSetter{tray: t} }

// Set 更新菜单栏悬浮提示。
func (t *TipSetter) Set(text string) {
	if t == nil || t.tray == nil {
		return
	}
	_ = t.tray.SetTip(text)
}

var _ core.Notifier = (*Tray)(nil)
