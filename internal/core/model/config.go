package model

import "strings"

const (
	// ElectricityProviderWanxiao 是 1–6 栋 / 11 栋完美校园电费体系（默认）。
	ElectricityProviderWanxiao = "wanxiao"
	// ElectricityProviderQydkcz 是 7–10 栋清远电控电费体系（qydkcz.gdkm.edu.cn）。
	ElectricityProviderQydkcz = "qydkcz"
)

// Config 是 CLI 版本地配置（docs/contract.md §2「配置分域」）。
//
// 敏感字段（学号 / 教务密码 / 电费独立密码 / 宿舍房间号）落盘必须是 0600 文件（P5）；展示时恒脱敏。
// 校园网凭据不在此结构里：CLI 版不做校园网（R3）。
type Config struct {
	StudentID   string `json:"studentId"`
	EduPassword string `json:"eduPassword"`
	// CustomerCode 是电费的学校代码，因校而异（api-docs/contract.md §10.2）。
	// 学校代码属学校事实，内置默认值写在 cmd 层（3126），不写成 core 包级常量。
	CustomerCode string `json:"customerCode,omitempty"`
	// ElectricityProvider 是电费楼栋体系："wanxiao"（默认）| "qydkcz"。
	ElectricityProvider string `json:"electricityProvider,omitempty"`
	// ElectricitySeparateAuth 为 true 时使用独立电费凭据，不继承教务学号与密码。
	ElectricitySeparateAuth bool `json:"electricitySeparateAuth,omitempty"`
	// ElectricityStudentID 是电费单独使用的学号；为空时回落 StudentID（除非显式开启独立认证）。
	//
	// 为什么允许与教务学号不同：两端设置页把「电费继承教务信息」做成开关，
	// 关掉后用户可以只填电费学号而不填教务密码（docs/android.md tab3）。
	ElectricityStudentID string `json:"electricityStudentId,omitempty"`
	// ElectricityPassword 是电费独立密码（仅 qydkcz 且独立认证时使用，绝不混用教务密码）。
	ElectricityPassword string `json:"electricityPassword,omitempty"`
	// ElectricityRoom 是 7–10 栋宿舍房间号（qydkcz 的 electricUserUid，格式 <楼栋>-<房间>），恒脱敏。
	ElectricityRoom string `json:"electricityRoom,omitempty"`
	// ElectricityWechatID 是 7–10 栋微信电费凭证（完整链接 / openId / 24 位加密 wechatUserId），恒脱敏。
	ElectricityWechatID string `json:"electricityWechatId,omitempty"`

	// LibraryUser / LibraryPassword 是图书馆独立凭据（一般为学号，初始密码通常为身份证后 6 位），
	// 不复用教务密码；CLI 不读写此字段（docs/contract.md §2 配置分域）。
	LibraryUser     string `json:"libraryUser,omitempty"`
	LibraryPassword string `json:"libraryPassword,omitempty"`
}

// NormalizedElectricityProvider 归一化电费楼栋体系：去空白转小写，仅 "qydkcz" 返回 "qydkcz"，
// 其余（含空串与未知值）一律返回 "wanxiao"。
func (c Config) NormalizedElectricityProvider() string {
	if strings.ToLower(strings.TrimSpace(c.ElectricityProvider)) == ElectricityProviderQydkcz {
		return ElectricityProviderQydkcz
	}
	return ElectricityProviderWanxiao
}

// ElectricityUsesSeparateAuth 判断电费是否使用独立认证凭据。
// 兼容老配置：仅填了 ElectricityStudentID 而未显式设置 ElectricitySeparateAuth 时也视为独立认证。
func (c Config) ElectricityUsesSeparateAuth() bool {
	return c.ElectricitySeparateAuth || strings.TrimSpace(c.ElectricityStudentID) != ""
}

// ElectricityCredentials 返回电费应使用的学号与密码。
// 开启独立认证时严格返回独立电费学号与独立电费密码，绝不混用教务密码；
// 否则继承教务学号与教务密码（docs/contract.md §2、§7.3）。
func (c Config) ElectricityCredentials() (studentID, password string) {
	if c.ElectricityUsesSeparateAuth() {
		return strings.TrimSpace(c.ElectricityStudentID), c.ElectricityPassword
	}
	return strings.TrimSpace(c.StudentID), c.EduPassword
}

// ElectricityStudent 返回电费应使用的学号，与 ElectricityCredentials 保持完全一致。
func (c Config) ElectricityStudent() string {
	id, _ := c.ElectricityCredentials()
	return id
}

// CustomerCodeSourceDefault / Custom 用于 config show 标注学校代码来源。
const (
	CustomerCodeSourceDefault = "default"
	CustomerCodeSourceCustom  = "custom"
)
