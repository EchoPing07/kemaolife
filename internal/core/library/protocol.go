// Package library 提供广东科贸职业学院图书馆 OPAC 的公开检索、详情/复本、
// 封面占位图检测、DES-ECB 认证、独立会话与快照持久化，以及纯函数本地查询。
//
// 协议事实源自 api-docs/008-library/README.md。
package library

import "strings"

const (
	// OPACBase 是图书馆 OPAC 主服务基地址（api-docs/008 §1：公网域名校外不可达，直连 IP）。
	OPACBase = "http://125.216.195.70:8083"

	// CoverBase 是第三方图书封面代理入口（api-docs/008 §1 / §5）。
	CoverBase = "http://113.57.8.87:10018/requestroot/getfmbyis.ashx"

	// FallbackCoverMarker 是无封面或无效 ISBN 时封面网关 302 指向的占位图路径片段（api-docs/008 §5）。
	FallbackCoverMarker = "fengmian/index.jpg"

	// DesktopUserAgent 是 OPAC 强制要求的桌面浏览器 UA（api-docs/008 §1：非桌面 UA 会 302 跳 /Mobile/index）。
	DesktopUserAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

	// DESKey 与 DESPrefix 是 LoginWindow 的 DES/ECB/PKCS7 加密参数（api-docs/008 §3.1）。
	DESKey    = "EBOOKLIB"
	DESPrefix = "aaaa"

	// OPAC 接口路径（api-docs/008 §2）。
	LoginWindowPath   = "/WDTSG/LoginWindow"
	LoginPagePath     = "/WDTSG/Login"
	MobileIndexPath   = "/Mobile/index"
	SearchPath        = "/SMJS/tableResultDetail"
	HotKeywordsPath   = "/SMJS/recentT"
	DetailPath        = "/SJXQ/sjxq"
	HoldingsPath      = "/SJXQ/getallgc"
	LoansPath         = "/WDTSG/dqjy"
	HistoryPath       = "/WDTSG/jyls"
	ShelvesPath       = "/WDTSG/wdsj"
	ShelfItemsPath    = "/WDTSG/wdsjmx"
	DetailShelvesPath = "/SJXQ/getMySJ"
	InsertShelfPath   = "/SJXQ/insertMySJ"

	// SessionCookie 是 OPAC 维持登录态的唯一会话 Cookie（api-docs/008 §3.1）。
	SessionCookie = "ASP.NET_SessionId"

	// SessionStoreKey / SessionVersion 用于 KVStore 存储 library/session（含 Cookie，等同凭据，P6）。
	SessionStoreKey = "library/session"
	SessionVersion  = 1

	// SnapshotStoreKey / SnapshotVersion 用于 KVStore 存储 library/snapshot（不含 Cookie 与读者隐私）。
	SnapshotStoreKey = "library/snapshot"
	SnapshotVersion  = 1

	// 检索与分页默认值及安全上限。
	DefaultSearchField = "title"
	DefaultPageSize    = 20
	HistoryPageSize    = 500
	MaxHistoryPages    = 20
	MaxShelfPages      = 20
	MaxResponseBytes   = 4 << 20
	MaxCoverBytes      = 2 << 20

	// 写操作 action 枚举（docs/contract.md §7.8）。
	ActionRenew           = "renew"
	ActionShelfCreate     = "shelf.create"
	ActionShelfUpdate     = "shelf.update"
	ActionShelfDelete     = "shelf.delete"
	ActionShelfAddBook    = "shelf.addBook"
	ActionShelfRemoveBook = "shelf.removeBook"
)

// searchFieldMap 将契约字段名映射为 OPAC 服务端 SearchColunm（注意服务端原拼写）取值（api-docs/008 §4.1）。
var searchFieldMap = map[string]string{
	"title":     "grp_21",
	"any_title": "grp_02",
	"author":    "grp_03",
	"subject":   "grp_04",
	"isbn":      "grp_05",
	"call_no":   "grp_08",
	"class_no":  "grp_07",
	"barcode":   "grp_16",
}

// allowedPageSizes 是 OPAC tableResultDetail 允许的 SetTakeNum 取值（api-docs/008 §4.1）。
var allowedPageSizes = map[int]bool{
	20:  true,
	30:  true,
	50:  true,
	100: true,
	200: true,
	500: true,
}

// SearchFieldColumn 将检索字段名规范化并映射为 OPAC SearchColunm 参数值。
func SearchFieldColumn(field string) (canonical string, column string, ok bool) {
	f := strings.ToLower(strings.TrimSpace(field))
	if f == "" {
		f = DefaultSearchField
	}
	col, exists := searchFieldMap[f]
	if !exists {
		return "", "", false
	}
	return f, col, true
}

// IsAllowedPageSize 判断每页条数是否合法（0 表示使用默认值 20）。
func IsAllowedPageSize(size int) bool {
	return size == 0 || allowedPageSizes[size]
}
