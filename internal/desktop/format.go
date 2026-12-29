package desktop

import (
	"fmt"
	"strconv"
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/alert"
	"github.com/EchoPing07/kemaolife/internal/core/electricity"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// AppName 是三端共用的展示名（窗口标题 / 通知标题 / 托盘提示）。
const AppName = "科贸生活"

// FormatStatus 把引擎状态渲染成托盘悬浮提示的文本。
//
// 只放用户能行动的信息：校园网状态、剩余电费、最近一次错误。
// 每行都短，换行分条展示（悬浮提示宽度有限，过长会在末尾被截断）；
// 不放 roomName / roomVerify（P2）。
//
// 不展示「数据截至」：托盘两处 UI 只给当前值，采集时刻不进提示；
// 告警通知仍会写明数据截至（core/alert），那里需要它来判断数据新鲜度。
func FormatStatus(s Status) string {
	campus, power := TrayLine(s)
	lines := []string{AppName, campus, power}
	if s.CampusAutoSkipped {
		lines = append(lines, "自动认证已跳过：当前出口非有线")
	}
	if l := errorLine(s); l != "" {
		lines = append(lines, l)
	}
	return strings.Join(lines, "\n")
}

// ToSettingsForm 把持久化设置转成 UI 表单初始值。
// 各类密码恒为空：留空即「保留已保存密码」，表单不回显明文凭据（P5）。
func ToSettingsForm(s Settings) SettingsForm {
	return SettingsForm{
		StudentID:               s.StudentID,
		CustomerCode:            s.CustomerCode,
		ElectricityProvider:     s.NormalizedElectricityProvider(),
		ElectricitySeparateAuth: s.ElectricitySeparateAuth,
		ElectricityStudentID:    s.ElectricityStudentID,
		ElectricityRoom:         s.ElectricityRoom,
		ElectricityOpenID:       s.ElectricityOpenID,
		LibraryUser:             s.LibraryUser,
		CampusUser:              s.CampusUser,
		CampusFingerprint:       s.CampusFingerprint,
		AutoMode:                s.AutoMode,
		WiredOnly:               s.CampusWiredOnly,
		AutoStart:               s.AutoStart,
		AutoUpdateCheck:         s.AutoUpdateCheck,
		ThemeMode:               NormalizeThemeMode(s.ThemeMode),
		OptimizeLocationDisplay: s.OptimizeLocationDisplay,
		PrefixLocationAt:        s.PrefixLocationAt,
		HideTimetableOverflow:   s.HideTimetableOverflow,
		PollSeconds:             s.PollSeconds,
		CampusProbeSecs:         s.CampusProbeSecs,
		BalanceThreshold:        strconv.FormatFloat(s.BalanceThreshold, 'f', -1, 64),
		DaysThreshold:           s.DaysThreshold,
		QuietFrom:               s.QuietStartHour,
		QuietTo:                 s.QuietEndHour,
	}
}

// ParseSettingsResult 校验设置窗口回传的原文，转成持久化设置。
//
// 校验集中在这一处：UI 层只管收字符串，业务规则（下限、范围）只在这里定，
// 避免「设置窗口一套规则、命令行另一套」的漂移。
func ParseSettingsResult(res SettingsResult, base Settings) (Settings, error) {
	next := base
	next.StudentID = strings.TrimSpace(res.StudentID)
	next.CustomerCode = strings.TrimSpace(res.CustomerCode)
	next.ElectricityProvider = NormalizeElectricityProvider(res.ElectricityProvider)
	next.ElectricitySeparateAuth = res.ElectricitySeparateAuth
	next.ElectricityStudentID = strings.TrimSpace(res.ElectricityStudentID)
	if res.ElectricityPassword != "" {
		next.ElectricityPassword = res.ElectricityPassword
	} else if next.ElectricityStudentID == "" && strings.TrimSpace(base.ElectricityStudentID) != "" {
		// 显式清空独立电费学号时同步清除旧密码，避免残留孤立凭据。
		next.ElectricityPassword = ""
	}
	next.ElectricityRoom = strings.TrimSpace(res.ElectricityRoom)
	// 持久化只存干净的 openId；链接带 meterId 时以链接中的房间号覆盖表单值。
	openID, meterID := electricity.ParseOpenIDInput(res.ElectricityOpenID)
	if openID == "" && (strings.HasPrefix(strings.TrimSpace(res.ElectricityOpenID), "http://") ||
		strings.HasPrefix(strings.TrimSpace(res.ElectricityOpenID), "https://")) {
		return base, model.NewError(model.CodeInvalidArgument, "未能从链接中提取 OpenID，请确认粘贴的是微信电费页面链接")
	}
	next.ElectricityOpenID = openID
	if meterID != "" {
		next.ElectricityRoom = meterID
	}
	// 密码输入留空表示不修改。旧版设置窗口没有教务密码控件，保存时也会
	// 回传空字符串，因此必须保留 base 中的密码，不能意外清空。
	if res.EduPassword != "" {
		next.EduPassword = res.EduPassword
	}
	next.LibraryUser = strings.TrimSpace(res.LibraryUser)
	if res.LibraryPassword != "" {
		next.LibraryPassword = res.LibraryPassword
	} else if next.LibraryUser == "" && strings.TrimSpace(base.LibraryUser) != "" {
		// 显式清空图书馆账号时同步清除旧密码，避免残留孤立凭据。
		next.LibraryPassword = ""
	}
	next.CampusUser = strings.TrimSpace(res.CampusUser)
	if res.CampusPassword != "" {
		next.CampusPassword = res.CampusPassword
	}
	next.CampusFingerprint = strings.TrimSpace(res.CampusFingerprint)
	next.AutoMode = res.AutoMode
	next.CampusWiredOnly = res.WiredOnly
	next.AutoStart = res.AutoStart
	next.AutoUpdateCheck = res.AutoUpdateCheck
	next.ThemeMode = NormalizeThemeMode(res.ThemeMode)
	next.OptimizeLocationDisplay = res.OptimizeLocationDisplay
	next.PrefixLocationAt = res.PrefixLocationAt
	next.HideTimetableOverflow = res.HideTimetableOverflow

	poll, err := strconv.Atoi(strings.TrimSpace(res.PollSeconds))
	if err != nil || poll <= 0 {
		return base, fmt.Errorf("轮询间隔必须是正整数（秒）")
	}
	// 低于 600 秒一律钳制，不拒绝保存（AGENTS §5.5：钳制到 600s 并提示）。
	if d, clamped := alert.NormalizePollInterval(secondsDuration(poll)); clamped {
		poll = int(d.Seconds())
	}
	next.PollSeconds = poll

	probe, err := strconv.Atoi(strings.TrimSpace(res.CampusProbeSecs))
	if err != nil || probe <= 0 {
		return base, fmt.Errorf("校园网探测间隔必须是正整数（秒）")
	}
	// 低于下限钳制而非拒绝，与轮询间隔同一套口径（钳制要提示，不能静默改）。
	if d, clamped := NormalizeCampusProbeInterval(secondsDuration(probe)); clamped {
		probe = int(d.Seconds())
	}
	next.CampusProbeSecs = probe

	balance, err := strconv.ParseFloat(strings.TrimSpace(res.BalanceThreshold), 64)
	if err != nil || balance <= 0 {
		return base, fmt.Errorf("余额阈值必须是正数（度）")
	}
	next.BalanceThreshold = balance

	days, err := strconv.Atoi(strings.TrimSpace(res.DaysThreshold))
	if err != nil || days <= 0 {
		return base, fmt.Errorf("可用天数阈值必须是正整数")
	}
	next.DaysThreshold = days

	from, err := strconv.Atoi(strings.TrimSpace(res.QuietFrom))
	if err != nil || from < 0 || from > 23 {
		return base, fmt.Errorf("静默起点必须是 0–23 的整数（时）")
	}
	to, err := strconv.Atoi(strings.TrimSpace(res.QuietTo))
	if err != nil || to < 0 || to > 23 {
		return base, fmt.Errorf("静默终点必须是 0–23 的整数（时）")
	}
	next.QuietStartHour = from
	next.QuietEndHour = to

	return next, nil
}

// CampusStateText 把三态转成适合主窗口与托盘展示的中文短语。
func CampusStateText(s model.CampusState) string {
	switch s {
	case model.CampusOnline:
		return "已在线"
	case model.CampusUnauth:
		return "未认证"
	default:
		return "不在校园网"
	}
}

// secondsDuration 把秒数转成 Duration（避免在多个文件里重复写 time.Second）。
func secondsDuration(secs int) time.Duration {
	return time.Duration(secs) * time.Second
}

// SettingsForm 是设置窗口的初始值（与 internal/desktop.Settings 同构，
// 数值以字符串传，便于窗口控件直接填充）。
type SettingsForm struct {
	StudentID               string
	CustomerCode            string
	ElectricityProvider     string
	ElectricitySeparateAuth bool
	ElectricityStudentID    string
	ElectricityPassword     string
	ElectricityRoom         string
	ElectricityOpenID       string `json:"electricityOpenId,omitempty"`
	EduPassword             string
	LibraryUser             string
	LibraryPassword         string
	CampusUser              string
	CampusPassword          string
	CampusFingerprint       string
	AutoMode                bool
	WiredOnly               bool
	AutoStart               bool
	AutoUpdateCheck         bool
	ThemeMode               string
	OptimizeLocationDisplay bool
	PrefixLocationAt        bool
	HideTimetableOverflow   bool
	PollSeconds             int
	CampusProbeSecs         int
	BalanceThreshold        string
	DaysThreshold           int
	QuietFrom               int
	QuietTo                 int
}

// SettingsResult 是设置窗口保存时回传的原文，校验由 ParseSettingsResult 负责。
type SettingsResult struct {
	StudentID               string
	CustomerCode            string
	ElectricityProvider     string
	ElectricitySeparateAuth bool
	ElectricityStudentID    string
	ElectricityPassword     string
	ElectricityRoom         string
	ElectricityOpenID       string `json:"electricityOpenId,omitempty"`
	EduPassword             string
	LibraryUser             string
	LibraryPassword         string
	CampusUser              string
	CampusPassword          string
	CampusFingerprint       string
	AutoMode                bool
	WiredOnly               bool
	AutoStart               bool
	AutoUpdateCheck         bool
	ThemeMode               string
	OptimizeLocationDisplay bool
	PrefixLocationAt        bool
	HideTimetableOverflow   bool
	PollSeconds             string
	CampusProbeSecs         string
	BalanceThreshold        string
	DaysThreshold           string
	QuietFrom               string
	QuietTo                 string
}
