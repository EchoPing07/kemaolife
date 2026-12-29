package desktop

import (
	"encoding/json"
	"errors"
	"fmt"
	"strconv"
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/alert"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// ConfigStoreKey 是 Windows 侧配置在 KVStore 中的键。
const ConfigStoreKey = "desktop/config"

// ErrSettingsClamped 表示设置已保存并生效，但有间隔被下限钳制。
// 它不是失败：UI 要显示提示，不能按「保存失败」把窗口留在错误态。
var ErrSettingsClamped = errors.New("设置间隔已钳制")

// Settings 是 Windows 端的全部可配置项（docs/windows.md）。
//
// 与 CLI 版的 model.Config 分开：Windows 额外需要校园网独立凭据
// 与轮询 / 告警参数；教务密码是可选的新增字段，老配置可继续读取。
// 落盘前由 DPAPI 加密（P5）。
type Settings struct {
	// 电费与教务：学号、教务密码与电费双体系配置（docs/windows.md §3.7、docs/contract.md §7.3）。
	// ElectricityProvider 取 "" / "wanxiao"（1–6 栋 / 11 栋，默认）或 "qydkcz"（7–10 栋）。
	// ElectricitySeparateAuth 为 false 时继承教务学号与密码；为 true 时使用独立电费学号与密码，绝不混用。
	// ElectricityPassword、ElectricityRoom 与 ElectricityWechatID 经 DPAPI 加密落盘，绝不进日志、通知或错误信息（P1/P2/P5）。
	StudentID               string `json:"studentId"`
	CustomerCode            string `json:"customerCode,omitempty"`
	ElectricityProvider     string `json:"electricityProvider,omitempty"`
	ElectricitySeparateAuth bool   `json:"electricitySeparateAuth,omitempty"`
	ElectricityStudentID    string `json:"electricityStudentId,omitempty"`
	ElectricityPassword     string `json:"electricityPassword,omitempty"`
	ElectricityRoom         string `json:"electricityRoom,omitempty"`
	ElectricityWechatID     string `json:"electricityWechatId,omitempty"`

	// 教务：可选；留空时仍能使用完美校园电费与校园网功能。
	EduPassword string `json:"eduPassword,omitempty"`

	// 图书馆：独立凭据，不复用教务密码或校园网密码（docs/windows.md §3.7）。
	LibraryUser     string `json:"libraryUser,omitempty"`
	LibraryPassword string `json:"libraryPassword,omitempty"`

	// 校园网：独立凭据，不复用教务 / 电费账号。
	CampusUser        string `json:"campusUser"`
	CampusPassword    string `json:"campusPassword"`
	CampusFingerprint string `json:"campusFingerprint"`

	// 模式：默认手动（docs/windows.md）。
	AutoMode bool `json:"autoMode"`

	// CampusWiredOnly 限制自动认证只在有线出口发起（docs/windows.md §5.1）。
	// 宿舍路由器已认证时，从 Wi-Fi 出口登录个人账号会顶掉路由器账号。
	// 默认 false 不限制；老配置无此字段，升级后行为不变。
	CampusWiredOnly bool `json:"campusWiredOnly,omitempty"`

	// AutoStart 与轮询 / 告警参数。
	AutoStart        bool    `json:"autoStart"`
	PollSeconds      int     `json:"pollSeconds"`
	CampusProbeSecs  int     `json:"campusProbeSeconds,omitempty"`
	BalanceThreshold float64 `json:"balanceThreshold"`
	DaysThreshold    int     `json:"daysThreshold"`
	QuietStartHour   int     `json:"quietStartHour"`
	QuietEndHour     int     `json:"quietEndHour"`

	// AutoUpdateCheck 开启后每次启动后台检查一次新版本（docs/windows.md §3.5）。
	// 默认 false；老配置无此字段，升级后行为不变。
	AutoUpdateCheck bool `json:"autoUpdateCheck,omitempty"`

	// ThemeMode 控制主窗口外观主题：system（跟随系统，默认）/ light / dark。
	// 可选字段，老配置缺省按 system 处理（docs/windows.md §3.5）。
	ThemeMode string `json:"themeMode,omitempty"`

	// 课表显示选项（docs/windows.md §3.2 / §3.5）。
	// 不加 omitempty：前两项默认 true，关闭时必须显式写入 false 才能覆盖
	// Load() 的默认值；老配置缺字段时反序列化自动保持默认值。
	OptimizeLocationDisplay bool `json:"optimizeLocationDisplay"`
	PrefixLocationAt        bool `json:"prefixLocationAt"`
	HideTimetableOverflow   bool `json:"hideTimetableOverflow"`

	// 空教室上次选择的校区与教学楼偏好（可选，老配置缺省为空串）。
	ClassroomCampusID   string `json:"classroomCampusId,omitempty"`
	ClassroomBuildingID string `json:"classroomBuildingId,omitempty"`
}

// 主窗口外观主题取值（docs/windows.md §3.5）。
const (
	ThemeSystem = "system"
	ThemeLight  = "light"
	ThemeDark   = "dark"
)

// NormalizeThemeMode 将外部输入的主题模式归一化为 system / light / dark。
func NormalizeThemeMode(mode string) string {
	switch strings.ToLower(strings.TrimSpace(mode)) {
	case ThemeLight:
		return ThemeLight
	case ThemeDark:
		return ThemeDark
	default:
		return ThemeSystem
	}
}

// 校园网状态探测间隔的默认值与下限（docs/windows.md）。
//
// 下限取 30s 而不是 0：每次探测都是一次真实 HTTP 请求，间隔过小等于
// 持续打 Portal，既没必要也容易被判异常。与电费轮询的 600s 硬下限无关 ——
// 那一条约束的是电费接口（AGENTS §5.5）。
const (
	DefaultCampusProbeSeconds = 120
	CampusProbeFloorSeconds   = 30
)

// NormalizeElectricityProvider 归一化电费楼栋体系：仅 "qydkcz" 返回 "qydkcz"，
// 其余（含空串与未知值）一律返回 "wanxiao"。
func NormalizeElectricityProvider(provider string) string {
	if strings.ToLower(strings.TrimSpace(provider)) == model.ElectricityProviderQydkcz {
		return model.ElectricityProviderQydkcz
	}
	return model.ElectricityProviderWanxiao
}

// NormalizedElectricityProvider 返回当前设置归一化后的电费楼栋体系。
func (s Settings) NormalizedElectricityProvider() string {
	return NormalizeElectricityProvider(s.ElectricityProvider)
}

// DefaultSettings 返回首次启动的默认值（轮询 4 小时、阈值 10 度 / 3 天、静默 23–07）。
func DefaultSettings() Settings {
	return Settings{
		ElectricityProvider:     model.ElectricityProviderWanxiao,
		AutoMode:                false, // 默认手动
		AutoStart:               true,  // 登录时自启一次
		AutoUpdateCheck:         false, // 默认不自动检查更新
		ThemeMode:               ThemeSystem,
		OptimizeLocationDisplay: true,  // 默认开启课室显示优化
		PrefixLocationAt:        true,  // 默认课室前显示 @
		HideTimetableOverflow:   false, // 默认完整换行，不截断
		PollSeconds:             int(alert.DefaultPollInterval / time.Second),
		CampusProbeSecs:         DefaultCampusProbeSeconds,
		BalanceThreshold:        alert.DefaultBalanceThreshold,
		DaysThreshold:           alert.DefaultDaysThreshold,
		QuietStartHour:          alert.DefaultQuietStartHour,
		QuietEndHour:            alert.DefaultQuietEndHour,
	}
}

// normalize 补齐 / 钳制非法值，返回是否发生了钳制（供 UI 提示）。
//
// 轮询间隔低于 600s 一律钳制（AGENTS §5.5：不可放行）。
func (s *Settings) normalize() (clamped bool) {
	def := DefaultSettings()
	s.ElectricityProvider = NormalizeElectricityProvider(s.ElectricityProvider)
	s.ThemeMode = NormalizeThemeMode(s.ThemeMode)
	if s.PollSeconds <= 0 {
		s.PollSeconds = def.PollSeconds
	}
	if d, c := alert.NormalizePollInterval(time.Duration(s.PollSeconds) * time.Second); c {
		s.PollSeconds = int(d / time.Second)
		clamped = true
	}
	if d, c := NormalizeCampusProbeInterval(secondsDuration(s.CampusProbeSecs)); c {
		s.CampusProbeSecs = int(d / time.Second)
		clamped = true
	}
	if s.BalanceThreshold <= 0 {
		s.BalanceThreshold = def.BalanceThreshold
	}
	if s.DaysThreshold <= 0 {
		s.DaysThreshold = def.DaysThreshold
	}
	// 静默时段允许 0–23；越界按默认。
	if s.QuietStartHour < 0 || s.QuietStartHour > 23 {
		s.QuietStartHour = def.QuietStartHour
	}
	if s.QuietEndHour < 0 || s.QuietEndHour > 23 {
		s.QuietEndHour = def.QuietEndHour
	}
	return clamped
}

// PollInterval 返回已钳制的轮询间隔。
func (s Settings) PollInterval() time.Duration {
	d, _ := alert.NormalizePollInterval(time.Duration(s.PollSeconds) * time.Second)
	return d
}

// CampusProbeInterval 返回已钳制的校园网探测间隔。
func (s Settings) CampusProbeInterval() time.Duration {
	d, _ := NormalizeCampusProbeInterval(secondsDuration(s.CampusProbeSecs))
	return d
}

// NormalizeCampusProbeInterval 把探测间隔钳制进 [30s, ∞)，零值取默认 120s。
//
// 零值取默认而不是报错：老配置里没有这个字段（omitempty），
// 升级后必须能继续用默认 120s 跑起来（契约纪律：新增字段必须可选，见 docs/contract.md 开头）。
func NormalizeCampusProbeInterval(d time.Duration) (time.Duration, bool) {
	floor := CampusProbeFloorSeconds * time.Second
	if d <= 0 {
		return DefaultCampusProbeSeconds * time.Second, false
	}
	if d < floor {
		return floor, true
	}
	return d, false
}

// AlertConfig 把设置里的告警参数转成 core/alert 的配置。
func (s Settings) AlertConfig() alert.Config {
	return alert.Config{
		BalanceThreshold: s.BalanceThreshold,
		DaysThreshold:    s.DaysThreshold,
		QuietStartHour:   s.QuietStartHour,
		QuietEndHour:     s.QuietEndHour,
	}
}

// TimetableConfig 转成 app 课表用例需要的 model.Config。
func (s Settings) TimetableConfig() model.Config {
	return model.Config{
		StudentID:    s.StudentID,
		EduPassword:  s.EduPassword,
		CustomerCode: s.CustomerCode,
	}
}

// LibraryConfig 转成 app 图书馆用例需要的 model.Config。
func (s Settings) LibraryConfig() model.Config {
	return model.Config{
		LibraryUser:     s.LibraryUser,
		LibraryPassword: s.LibraryPassword,
	}
}

// ElectricityConfig 转成 app.CheckElectricity 需要的 model.Config。
//
// 开启独立认证（ElectricitySeparateAuth=true）时严格透传独立电费学号与独立电费密码，
// 绝不混用教务密码；关闭独立认证时省略独立字段，由 model.Config.ElectricityCredentials 继承教务凭据。
func (s Settings) ElectricityConfig(defaultCustomerCode string) model.Config {
	code := strings.TrimSpace(s.CustomerCode)
	if code == "" {
		code = defaultCustomerCode
	}
	cfg := model.Config{
		StudentID:               strings.TrimSpace(s.StudentID),
		EduPassword:             s.EduPassword,
		CustomerCode:            code,
		ElectricityProvider:     s.NormalizedElectricityProvider(),
		ElectricitySeparateAuth: s.ElectricitySeparateAuth,
		ElectricityRoom:         strings.TrimSpace(s.ElectricityRoom),
		ElectricityWechatID:     strings.TrimSpace(s.ElectricityWechatID),
	}
	if s.ElectricitySeparateAuth {
		cfg.ElectricityStudentID = strings.TrimSpace(s.ElectricityStudentID)
		cfg.ElectricityPassword = s.ElectricityPassword
	}
	return cfg
}

// ElectricitySettingsChanges 判断设置变更后是否需要清理 qydkcz 会话或清空内存中的旧电费报告。
//
//   - clearSession：楼栋体系、继承开关、独立电费账号/密码、教务账号/密码、房间号或微信电费凭证任一变更；
//   - clearReport：切换楼栋、房间号、继承开关、微信电费凭证变更，或当前生效的电费学号变更，避免旧数据残留。
func ElectricitySettingsChanges(prev, next Settings) (clearSession, clearReport bool) {
	providerChanged := prev.NormalizedElectricityProvider() != next.NormalizedElectricityProvider()
	separateChanged := prev.ElectricitySeparateAuth != next.ElectricitySeparateAuth
	elecStudentChanged := strings.TrimSpace(prev.ElectricityStudentID) != strings.TrimSpace(next.ElectricityStudentID)
	elecPassChanged := prev.ElectricityPassword != next.ElectricityPassword
	eduStudentChanged := strings.TrimSpace(prev.StudentID) != strings.TrimSpace(next.StudentID)
	eduPassChanged := prev.EduPassword != next.EduPassword
	roomChanged := strings.TrimSpace(prev.ElectricityRoom) != strings.TrimSpace(next.ElectricityRoom)
	wechatIDChanged := strings.TrimSpace(prev.ElectricityWechatID) != strings.TrimSpace(next.ElectricityWechatID)

	clearSession = providerChanged || separateChanged || elecStudentChanged || elecPassChanged ||
		eduStudentChanged || eduPassChanged || roomChanged || wechatIDChanged
	effectiveStudentChanged := (next.ElectricitySeparateAuth && elecStudentChanged) ||
		(!next.ElectricitySeparateAuth && eduStudentChanged)
	clearReport = providerChanged || roomChanged || separateChanged || effectiveStudentChanged || wechatIDChanged
	return clearSession, clearReport
}

// SettingsStore 负责配置的读写与加密（加密由传入的 Store 装饰器完成）。
type SettingsStore struct {
	store core.KVStore
}

// NewSettingsStore 包装一个已加密的 KVStore。
func NewSettingsStore(store core.KVStore) *SettingsStore {
	return &SettingsStore{store: store}
}

// Load 读配置；缺失时返回默认值而不是错误（首次启动是正常路径）。
func (s *SettingsStore) Load() (Settings, error) {
	cfg := DefaultSettings()
	raw, err := s.store.Get(ConfigStoreKey)
	if err != nil || len(raw) == 0 {
		return cfg, nil
	}
	if err := json.Unmarshal(raw, &cfg); err != nil {
		// 配置损坏不阻断启动：回到默认值，让用户重新填一次。
		return DefaultSettings(), fmt.Errorf("配置无法解析，已回到默认值: %w", err)
	}
	cfg.normalize()
	return cfg, nil
}

// SettingsWereClamped 判断用户填的间隔是否被硬下限改写。
//
// ParseSettingsResult 已把 next 钳成合法值，SettingsStore.Save 再 normalize
// 时已看不到越界输入，所以钳制提示必须拿「表单原文 vs 生效值」比较；
// 否则低于下限会被静默改写（AGENTS §5.5 要求「钳制并提示」）。
func SettingsWereClamped(res SettingsResult, next Settings) bool {
	poll, err := strconv.Atoi(strings.TrimSpace(res.PollSeconds))
	if err == nil && poll > 0 && poll < int(next.PollInterval()/time.Second) {
		return true
	}
	probe, err := strconv.Atoi(strings.TrimSpace(res.CampusProbeSecs))
	return err == nil && probe > 0 && probe < int(next.CampusProbeInterval()/time.Second)
}

// ClampedSettingsHint 是成功保存后在设置窗口底部展示的钳制说明。
func ClampedSettingsHint(s Settings) string {
	return fmt.Sprintf("低于下限，已按电费 %d 秒 / 探测 %d 秒执行",
		int(s.PollInterval()/time.Second),
		int(s.CampusProbeInterval()/time.Second))
}

// Save 规范化后写盘；返回是否因下限被钳制。
func (s *SettingsStore) Save(cfg Settings) (bool, error) {
	clamped := cfg.normalize()
	raw, err := json.Marshal(cfg)
	if err != nil {
		return clamped, fmt.Errorf("配置编码失败: %w", err)
	}
	if err := s.store.Put(ConfigStoreKey, raw); err != nil {
		return clamped, fmt.Errorf("配置写入失败: %w", err)
	}
	return clamped, nil
}
