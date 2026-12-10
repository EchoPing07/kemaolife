// Package jwauth 提供教务系统（aic CAS + jw jsxsd）的共享认证、重定向吸收与会话判活。
//
// 由 timetable 与 grades 共同复用；所有协议细节源自 api-docs/001-timetable。
package jwauth

const (
	// CASBase 是统一身份认证站点（实测：aic 主机）。
	CASBase = "https://aic.gdkm.edu.cn"

	// JSBBase 是教务 jsxsd 站点（实测：与 CAS 不同主机）。
	JSBBase = "https://jw.gdkm.edu.cn"

	// CASLoginPath 是 CAS 登录端点，service 参数指向 JSBService。
	CASLoginPath = "/cas_server/login"

	// CASLogoutPath 是 CAS 的 SSO 登出端点（不需要凭据）。
	//
	// 实测：带旧 `CAS_SessionId` 请求 `/cas_server/login` 不会给登录表单，而是直接
	// 302 发一个 ticket；先打这个端点把 SSO 会话销毁，login 才会回表单。
	CASLogoutPath = "/cas_server/logout"

	// JSBService 是 CAS 登录成功后回跳的教务入口。
	//
	// 必须是 http（实测为明文 http），且主机是 jw 而不是 aic：
	// 用 https 或 aic 主机会被 CAS 跳到 /cas_server/error。
	JSBService = "http://jw.gdkm.edu.cn/jsxsd/"

	// HomePath 是登录后的教务主页，用于探测会话是否有效。
	HomePath = "/jsxsd/framework/xsMainV.htmlx"

	// CAS 表单字段名（ASP.NET WebForms，实测）。
	CASFieldUser            = "signupInputUserName"
	CASFieldPass            = "signupInputPassword"
	CASFieldSubmit          = "btn_login"
	CASFieldViewState       = "__VIEWSTATE"
	CASFieldViewStateGen    = "__VIEWSTATEGENERATOR"
	CASFieldEventValidation = "__EVENTVALIDATION"

	// SessionCookie / ServerCookie 是 jsxsd 的两个会话 Cookie（实测，缺一不可）。
	SessionCookie = "bzb_jsxsd"
	ServerCookie  = "SERVERID_jsxsd"

	// CASSessionCookie 是 CAS 侧的 SSO 会话 Cookie（实测）。
	CASSessionCookie = "CAS_SessionId"

	// SessionStoreKey 是共享教务会话在 KVStore 中的键（含 Cookie，等同凭据，P6）。
	SessionStoreKey = "jw/session"

	// SessionVersion 是共享会话格式版本。
	SessionVersion = 1
)
