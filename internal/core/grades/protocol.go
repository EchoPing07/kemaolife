// Package grades 提供教务系统「课程成绩查询」的数据拉取、解析、快照与本地筛选计算。
//
// 协议事实源自 api-docs/005-grades；教务认证复用 internal/core/jwauth。
package grades

const (
	// ListPath 是教务课程成绩分页查询接口。
	ListPath = "/jsxsd/kscj/cjcx_list"

	// RefererPath 是请求头 Referer 使用的成绩查询页面入口。
	RefererPath = "/jsxsd/kscj/cjcx_frm"

	// DefaultPageSize 是单页拉取条数（非 Layui 默认 limit）。
	DefaultPageSize = 100

	// MaxPages 限制最大翻页数，防止上游 count 异常时死循环。
	MaxPages = 50
)
