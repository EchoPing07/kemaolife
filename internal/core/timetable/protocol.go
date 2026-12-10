package timetable

import "github.com/EchoPing07/kemaolife/internal/core/jwauth"

// 本文件集中放教务课表协议的事实（实测于 2026-11，见 api-docs/001-timetable）。
// 公共 CAS 认证常量统一复用 internal/core/jwauth，这里保留别名避免破坏现有调用方。

const (
	CASBase             = jwauth.CASBase
	JSBBase             = jwauth.JSBBase
	CASLoginPath        = jwauth.CASLoginPath
	CASLogoutPath       = jwauth.CASLogoutPath
	JSBTimetableService = jwauth.JSBService

	// Week1AnchorPath 取第 1 周 7 个日期的锚点（表格文本，形如 08-31）。
	Week1AnchorPath = "/jsxsd/framework/mainV_index_loadkb.htmlx?zc=1"
	// HomePath 是登录后的教务主页，用于探测会话是否有效。
	HomePath = jwauth.HomePath

	// CourseListPath 取课表 JSON（POST）。
	CourseListPath = "/jsxsd/xskb/xskb_list.do?viweType=1&needData=1"

	// CourseGridPath 取整学期课表网格 HTML（GET）。
	CourseGridPath = "/jsxsd/xskb/xskb_list.do?viweType=0"

	CASFieldUser            = jwauth.CASFieldUser
	CASFieldPass            = jwauth.CASFieldPass
	CASFieldSubmit          = jwauth.CASFieldSubmit
	CASFieldViewState       = jwauth.CASFieldViewState
	CASFieldViewStateGen    = jwauth.CASFieldViewStateGen
	CASFieldEventValidation = jwauth.CASFieldEventValidation

	SessionCookie    = jwauth.SessionCookie
	ServerCookie     = jwauth.ServerCookie
	CASSessionCookie = jwauth.CASSessionCookie

	formFieldViewType = "viweType"
	formFieldNeedData = "needData"
	formFieldBaseURL  = "baseUrl"
	formFieldSfykb    = "sfykb"
	formFieldXSFL     = "xsflMapListJsonStr"
	formFieldPageNum  = "pageNum"
	formFieldPageSize = "pageSize"
)

// Course JSON 字段名（实测）。
const (
	fieldCourseName    = "kc_mc"    // 课程名
	fieldCourseTime    = "sktime"   // 上课安排：`周三第1、2节{2,4,7-10}全周`
	fieldCourseTeacher = "jg0101mc" // 教师
	fieldCourseRoom    = "skddmc"   // 地点（多个用 ; 分隔）
)

// CourseListKeys 是可能承载课程行的顶层数组键。
var CourseListKeys = []string{"data", "rows"}

// SlotTimes 是 6 个大节时间（实测于 loadkb 表格，供时间展示）。
var SlotTimes = []string{
	"08:30~10:00",
	"10:20~11:50",
	"14:00~15:20",
	"15:30~16:50",
	"18:30~19:50",
	"20:00~21:20",
}
