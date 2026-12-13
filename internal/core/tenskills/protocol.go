// Package tenskills 提供「十项全能」（第二课堂 / 五育十项）的 SSO 认证、
// 数据拉取、脱敏解析、独立会话与快照持久化，以及纯函数本地筛选查询。
//
// 协议事实源自 api-docs/007-ten-skills。
package tenskills

const (
	// CASBase 是统一身份认证与 aic 门户及十项全能子系统的统一站点根地址。
	CASBase = "https://aic.gdkm.edu.cn"

	// CASLoginPath 是 CAS 登录端点。
	CASLoginPath = "/cas_server/login"

	// CASLogoutPath 是 CAS 的 SSO 登出端点（不需要凭据；登录前先调用以清旧 CAS_SessionId）。
	CASLogoutPath = "/cas_server/logout"

	// AicService 是 CAS 登录后跳回 aic 门户的 service 参数（api-docs/007-ten-skills）。
	AicService = "https://aic.gdkm.edu.cn/cas_server/AicLogin"

	// PortalHomePath 是 aic 门户首页路径。
	PortalHomePath = "/xsgl/xs/default/Default.aspx"

	// PortalErrorPath 是 aic 门户会话失效时的 302 重定向落点（api-docs/007-ten-skills）。
	// 该 302 响应体可能附带 4 KB 以上 HTML 模板，不能凭响应体判活。
	PortalErrorPath = "/xsgl/xs/error.aspx"

	// SloginPath 是门户向十项全能分发一次性票据的 SSO 入口（api-docs/007-ten-skills）。
	SloginPath = "/xsgl/xs/index/ilogin/slogin.aspx?AppId=8f1ece2297af42e5b793063f35ee5627"

	// SXQNPrefix 是十项全能子系统路径前缀。
	SXQNPrefix = "/SXQN1/"

	// API 路径：后端控制器实测拼写为 Intergral（多一个 r），必须严格按此拼写（api-docs/007-ten-skills）。
	UserMsgPath            = "/SXQN1/api/Login/getUserMsg"
	SchoolReportDetailPath = "/SXQN1/api/Intergral/GetStuSchoolReportDetail"
	WarningMsgPath         = "/SXQN1/api/Intergral/GetStuWarningMsg"
	BxDetailPath           = "/SXQN1/api/Intergral/GetBxDetail"

	// CAS 表单字段名（ASP.NET WebForms，实测）。
	CASFieldUser            = "signupInputUserName"
	CASFieldPass            = "signupInputPassword"
	CASFieldSubmit          = "btn_login"
	CASFieldViewState       = "__VIEWSTATE"
	CASFieldViewStateGen    = "__VIEWSTATEGENERATOR"
	CASFieldEventValidation = "__EVENTVALIDATION"

	// Cookie 名称。
	CASSessionCookie    = "CAS_SessionId"
	PortalSessionCookie = "ASP.NET_SessionId"
	SessionCookie       = ".AspNetCore.Session"

	// SessionStoreKey 是十项全能独立会话在 KVStore 中的键（含 Cookie，等同凭据，P6）。
	SessionStoreKey = "sxqn/session"
	// SessionVersion 是十项全能会话存储格式版本。
	SessionVersion = 1

	// SnapshotStoreKey 是十项全能快照在 KVStore 中的键（不含 Cookie 与个人隐私）。
	SnapshotStoreKey = "tenskills/snapshot"
	// SnapshotVersion 是十项全能快照格式版本；不匹配即丢弃重拉（AGENTS §4.3）。
	SnapshotVersion = 1

	// DefaultPageSize 是 GetBxDetail 单页拉取条数。
	DefaultPageSize = 100
	// MaxBxPages 是 GetBxDetail 最大翻页上限，防止上游 count 异常时死循环。
	MaxBxPages = 20

	// Kind 取值定义。
	KindAll      = "all"
	KindRegular  = "regular"
	KindRequired = "required"

	// defaultUserAgent 避免被 aic 门户因缺常规 UA 拦截（api-docs/007-ten-skills）。
	defaultUserAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
)

type moduleDef struct {
	key  string
	name string
}

// canonicalModules 定义五育模块的固定输出与排序顺序（api-docs/007-ten-skills）。
var canonicalModules = []moduleDef{
	{key: "dy", name: "德育"},
	{key: "zy", name: "智育"},
	{key: "ty", name: "体育"},
	{key: "my", name: "美育"},
	{key: "ly", name: "劳育"},
}
